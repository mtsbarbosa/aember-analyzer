#!/usr/bin/env python3
"""Interactive HTML analysis page for a multi-deck ladder batch (data embedded).

Usage:
  python3 tools/ladder-html.py <batchUuid> [prevBatchUuid]
                               [--tiers docs/deck-pool/cota-tiers.json]
                               [--out docs/deck-pool/<pool>-ladder.html]

The page embeds only the data of ONE simulation batch as JSON; everything else is
rendered client-side. The template's stylesheet and app script are the same for
every ladder, so they are written once as ladder.css / ladder.js next to the page
(shared by all ladders in that directory; re-running skips identical writes) and
the page references them relatively. Sections: overview + insights, standings
(sortable, filterable by set/tier/search), charts (score, movement vs the previous
ladder, win rate vs SOS, tier averages), a deck finder with per-matchup detail,
and the head-to-head matrix. A pool with several sets (`all`) also gets their average win rate over the last
published ladders with the same decks and settings, read from the stamped pages next to the output. Deviations listed in docs/deck-pool/matchup-discounts.json are counted less (with a
switch to see them in full) and marked.

When not given, the previous ladder is the latest completed multi-deck batch on
disk with the same pool/config and no failed matches (tools/ladder-publish.sh
prefers the tracked baseline and passes it in). Head-to-heads read `.simulations/<uuid>/matches.jsonl.gz` (or the legacy
per-match result.json files) directly
(NOT pairAggregates, which counts wins by seat on seat-alternated batches).
"""
import argparse
import glob
import importlib.util
import json
import os
import re
import sys
from collections import defaultdict

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import matchup_discounts  # noqa: E402
from ratings_io import ROOT, load_batch, load_names, load_ratings, load_sets  # noqa: E402
from sim_results_io import iter_results  # noqa: E402

_spec = importlib.util.spec_from_file_location(
    "ladder_report", os.path.join(os.path.dirname(os.path.abspath(__file__)), "ladder-report.py"))
_mod = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_mod)
TIER_LABELS, load_tiers = _mod.TIER_LABELS, _mod.load_tiers

TEMPLATE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "ladder-html.template.html")
CSS_BLOCK = re.compile(r"<style>(.*?)</style>", re.S)
JS_BLOCK = re.compile(r"<script>(.*?)</script>", re.S)
DATA_BLOCK = re.compile(r'<script id="data" type="application/json">(.*?)</script>', re.S)
HISTORY_LENGTH = 15


def write_if_changed(path, text):
    """Write only when the content differs (keeps repeated runs and shared dirs quiet)."""
    try:
        if open(path, encoding="utf-8").read() == text:
            return
    except FileNotFoundError:
        pass
    open(path, "w", encoding="utf-8").write(text)


def externalize(html, out):
    """Move the template's inline <style>/<script> blocks to shared ladder.css/ladder.js
    next to the page (identical for every ladder) and link them instead."""
    dirn = os.path.dirname(out) or "."
    css = CSS_BLOCK.search(html).group(1).strip("\n") + "\n"
    js = JS_BLOCK.findall(html)[-1]   # the app script; the data script carries attributes
    write_if_changed(os.path.join(dirn, "ladder.css"), css)
    write_if_changed(os.path.join(dirn, "ladder.js"), js)
    html = CSS_BLOCK.sub('<link rel="stylesheet" href="ladder.css">', html, count=1)
    return JS_BLOCK.sub('<script src="ladder.js"></script>', html, count=1)


def detect_prev(batch):
    """Latest completed multi-deck batch with the same pool/config, no failures."""
    def pool_ids(m):
        return sorted(d["uuid"] for d in (m.get("deckPool") or []))
    meta = load_batch(batch)
    pool_set, config = pool_ids(meta), (meta.get("matchesPerPairing"), meta.get("ai"), meta.get("seatAlternation"))
    best = None
    for path in glob.glob(os.path.join(ROOT, ".simulations", "*", "batch.json")):
        if os.path.abspath(path) == os.path.abspath(os.path.join(ROOT, ".simulations", batch, "batch.json")):
            continue
        try:
            m = json.load(open(path))
        except Exception:
            continue
        if (m.get("status") != "COMPLETED" or m.get("batchType") != "MULTI_DECK"
                or m.get("failedCount") or pool_ids(m) != pool_set
                or (m.get("matchesPerPairing"), m.get("ai"), m.get("seatAlternation")) != config):
            continue
        ts = m.get("completedAt") or ""
        if best is None or ts > best[0]:
            best = (ts, m["uuid"])
    return best[1] if best else None


def set_point(data):
    """One ladder of the set history: each set's average win rate and Aember Score."""
    by_set = defaultdict(list)
    for deck in data["decks"]:
        if deck.get("set"):
            by_set[deck["set"]].append(deck)
    return {"batch": data["batchUuid"], "completedAt": data["completedAt"],
            "sets": {name: {"decks": len(decks),
                            "winRate": sum(d["winRate"] for d in decks) / len(decks),
                            "score": sum(d["score"] for d in decks) / len(decks)}
                     for name, decks in by_set.items()}}


def load_set_history(directory, data, limit=HISTORY_LENGTH):
    """The last [limit] published ladders up to [data] with the same decks and settings, oldest first.

    Read from the stamped pages: they are tracked, while .simulations/ is per machine and gets cleaned.
    Empty for a pool of one set, whose average win rate is always 50%.
    """
    current = set_point(data)
    if len(current["sets"]) < 2:
        return []
    decks = {d["uuid"] for d in data["decks"]}
    points = {data["batchUuid"]: current}
    pages = glob.glob(os.path.join(directory, f"[0-9]*__*-{data['pool']}-ladder.html"))
    for path in sorted(pages, key=os.path.basename, reverse=True):
        if len(points) >= limit:
            break
        with open(path, encoding="utf-8") as f:
            block = DATA_BLOCK.search(f.read())
        old = json.loads(block.group(1)) if block else None
        if (not old or old["batchUuid"] in points or old["completedAt"] > data["completedAt"]
                or old.get("config") != data["config"] or {d["uuid"] for d in old["decks"]} != decks):
            continue
        points[old["batchUuid"]] = set_point(old)
    return sorted(points.values(), key=lambda p: p["completedAt"])


def load_h2h(batch, order, rank):
    """{wins[deckA][deckB]} from the stored match results; returns matrix aligned to order."""
    wins = defaultdict(dict)
    draws = defaultdict(int)
    results = list(iter_results(batch, ROOT))
    if not results:
        sys.exit(f"No matches found for batch {batch} under .simulations/{batch}")
    for m in results:
        a, b, w = m.get("deckUuidA"), m.get("deckUuidB"), m.get("winnerIndex")
        if a not in rank or b not in rank:
            continue
        if w == 0:
            wins[a][b] = wins[a].get(b, 0) + 1
        elif w == 1:
            wins[b][a] = wins[b].get(a, 0) + 1
        else:
            draws[a] += 1
            draws[b] += 1
    idx = {u: i for i, u in enumerate(order)}
    matrix = [[None if i == j else [wins[row].get(col, 0), wins[col].get(row, 0)]
               for j, col in enumerate(order)] for i, row in enumerate(order)]
    return matrix, draws


def spearman(a, b):
    common = sorted(set(a) & set(b))
    n = len(common)
    if n < 2:
        return None

    def rank(xs):
        order = sorted(range(len(xs)), key=lambda i: xs[i])
        ranks, i = [0.0] * len(xs), 0
        while i < len(order):
            j = i
            while j + 1 < len(order) and xs[order[j + 1]] == xs[order[i]]:
                j += 1
            for k in range(i, j + 1):
                ranks[order[k]] = (i + j) / 2 + 1
            i = j + 1
        return ranks
    ra, rb = rank([a[k] for k in common]), rank([b[k] for k in common])
    ma, mb = sum(ra) / n, sum(rb) / n
    num = sum((x - ma) * (y - mb) for x, y in zip(ra, rb))
    den = (sum((x - ma) ** 2 for x in ra) * sum((y - mb) ** 2 for y in rb)) ** 0.5
    return num / den if den else None


def pairwise_agreement(a, b):
    common = sorted(set(a) & set(b))
    total, agree = 0, 0.0
    for i, x in enumerate(common):
        for y in common[i + 1:]:
            if b[x] == b[y]:
                continue
            total += 1
            p = (a[x] - a[y]) * (b[x] - b[y])
            agree += 1.0 if p > 0 else (0.5 if p == 0 else 0.0)
    return agree / total if total else None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("batch")
    ap.add_argument("prev", nargs="?", default=None)
    ap.add_argument("--tiers", default="")
    ap.add_argument("--out", default=None)
    ap.add_argument("--stamp", action="store_true",
                    help="prefix the --out basename with the batch's completion time "
                         "(yyyyMMdd__HH_mm_ss, like ladder-compare.py) so each published "
                         "run keeps its own file")
    args = ap.parse_args()

    meta = load_batch(args.batch)
    if not meta:
        sys.exit(f"No batch.json for batch {args.batch} (has it completed?)")
    ratings = sorted(load_ratings(args.batch), key=lambda r: -r["aemberScore"])
    order = [r["deckUuid"] for r in ratings]
    rank = {u: i + 1 for i, u in enumerate(order)}
    names = load_names(args.batch)
    sets = load_sets()
    tiers = load_tiers(args.tiers) if args.tiers else {}

    prev_uuid = args.prev or detect_prev(args.batch)
    prev_scores, prev_ranks = {}, {}
    if prev_uuid:
        prev_r = load_ratings(prev_uuid)
        ordered = sorted(prev_r, key=lambda r: -r["aemberScore"])
        prev_scores = {r["deckUuid"]: r["aemberScore"] for r in prev_r}
        prev_ranks = {r["deckUuid"]: i + 1 for i, r in enumerate(ordered)}
        prev_meta = load_batch(prev_uuid)
        new_s = {u: r["aemberScore"] for u, r in zip(order, ratings)}
        corr = {
            "rankCorrelation": spearman({u: rank[u] for u in order if u in prev_ranks},
                                        {u: prev_ranks[u] for u in order if u in prev_ranks}),
            "pairwiseAgreement": pairwise_agreement(new_s, prev_scores),
        }
    else:
        corr, prev_meta = None, None

    labelled = [r for r in ratings if r["deckUuid"] in tiers]
    tier_validation = None
    if len(labelled) >= 3:
        s = spearman({r["deckUuid"]: r["aemberScore"] for r in labelled},
                     {u: tiers[u] for u in (r["deckUuid"] for r in labelled)})
        ag = pairwise_agreement({r["deckUuid"]: r["aemberScore"] for r in labelled},
                                {u: tiers[u] for u in (r["deckUuid"] for r in labelled)})
        tier_validation = {"spearman": s, "agreement": ag, "decks": len(labelled)}

    matrix, draws = load_h2h(args.batch, order, rank)

    decks = []
    for r in ratings:
        u = r["deckUuid"]
        p = prev_scores.get(u)
        decks.append({
            "uuid": u,
            "name": names.get(u, r.get("deckName", u)),
            "set": sets.get(u, ""),
            "tier": int(tiers[u]) if u in tiers else None,
            "rank": rank[u],
            "score": r["aemberScore"],
            "lo": r.get("aemberScoreLow"),
            "hi": r.get("aemberScoreHigh"),
            "wins": r["wins"], "losses": r["losses"], "draws": r["draws"],
            "matches": r["matches"], "winRate": r["winRate"], "sos": r["sos"],
            "bradleyTerry": r.get("bradleyTerry"),
            "prevRank": prev_ranks.get(u), "prevScore": p,
            "delta": (r["aemberScore"] - p) if p is not None else None,
            "deltaRank": (prev_ranks[u] - rank[u]) if u in prev_ranks else None,
        })

    pool = os.path.basename(args.tiers).removesuffix("-tiers.json") if args.tiers else "cota"
    title_map = {"cota": "CotA", "aoa": "AoA", "wc": "WC", "mm": "MM", "all": "All sets"}
    data = {
        "title": f"{title_map.get(pool, pool)} ladder — {len(decks)} decks",
        "pool": pool,
        "batchUuid": args.batch,
        "completedAt": (meta.get("completedAt") or "").split(".")[0],
        "matches": meta.get("completedCount") or 0,
        "draws": sum(draws.values()) // 2,
        "avgRounds": meta.get("avgRounds"),
        "avgFidelity": meta.get("avgFidelity"),
        "config": {"ai": meta.get("ai"), "matchesPerPairing": meta.get("matchesPerPairing"),
                   "seatAlternation": meta.get("seatAlternation")},
        "prev": {"uuid": prev_uuid, "completedAt": (prev_meta or {}).get("completedAt", "")} if prev_uuid else None,
        "corr": corr,
        "tierValidation": tier_validation,
        "decks": decks,
        "h2h": matrix,
        "discounts": [{k: e.get(k) for k in ("over", "against", "points", "reason", "date", "gapWhenEntered", "batch")}
                      for e in matchup_discounts.for_pool(matchup_discounts.load(ROOT), pool)
                      if e["over"] in rank and e["against"] in rank],
    }

    out = args.out or os.path.join(ROOT, "docs", "deck-pool", f"{pool}-ladder.html")
    if args.stamp:
        ts = (meta.get("completedAt") or "")[:19]
        if ts:
            stamp = ts.replace("-", "").replace("T", "__").replace(":", "_")
            dirn, base = os.path.split(out)
            if not re.match(r"\d{8}__\d{2}_\d{2}_\d{2}", base):
                base = f"{stamp}-{base}"
            out = os.path.join(dirn, base) if dirn else base

    data["setHistory"] = load_set_history(os.path.dirname(out) or ".", data)

    html = open(TEMPLATE, encoding="utf-8").read()
    payload = json.dumps(data, ensure_ascii=False).replace("<", "\\u003c")
    html = html.replace("__TITLE__", data["title"]).replace("__DATA__", payload)
    html = externalize(html, out)
    os.makedirs(os.path.dirname(out) or ".", exist_ok=True)
    open(out, "w", encoding="utf-8").write(html)
    print(f"wrote {out}" + (f" (vs previous {prev_uuid[:8]})" if prev_uuid else " (no previous ladder)"))


if __name__ == "__main__":
    sys.exit(main())
