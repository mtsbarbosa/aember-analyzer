#!/usr/bin/env bash
# Publish the ladder artifacts for a completed multi-deck batch:
#   1. standings table   -> docs/deck-pool/<pool>-ladder.md     (tools/ladder-report.py)
#   2. comparison table  -> docs/fidelity/<stamp>-ladder-<pool>-vs-<prev8>.txt
#                                                          (tools/ladder-compare.py, tiers included)
#   3. interactive page  -> docs/deck-pool/<pool>-ladder.html (tools/ladder-html.py:
#                          standings, movement, charts, deck finder, h2h matrix — embedded data;
#                          the shared ladder.css / ladder.js live next to the pages, so a page
#                          needs them in its directory);
#                          the stamped copy (yyyyMMdd__HH_mm_ss-<pool>-ladder.html) is kept as an
#                          archive, one per run (until rotated out), plus a stable "latest" copy without the stamp
#   4. baseline          -> baselines/<pool>/ (tools/ladder-baseline.py: a tracked, trimmed copy of this
#                          batch, replacing the pool's last one; the next publish on any machine compares to it)
#   5. rotation          -> tools/ladder-rotate.py: of every pool, only the newest stamped pages and comparison
#                          tables are kept (older ones stay in git history)
#
# Usage:
#   tools/ladder-publish.sh [batchUuid] [prevBatchUuid] [pool]
#
# With no arguments it publishes the latest COMPLETED multi-deck batch on disk whose decks are the
# pool's (.simulations/pools/<pool>.json, else <pool>-pool.txt; any batch when neither lists it) and that
# is no older than the pool's tracked baseline, and runs one first (tools/rerun-ladder.sh, app running)
# when there is none. A previous ladder not given
# is auto-detected: the pool's tracked baseline if it is no newer than the batch, else the latest other
# COMPLETED multi-deck batch on disk, in both cases with the same deck pool and
# configuration (deckPool set, matchesPerPairing, ai, seatAlternation). When there is none, the batch
# is published as the baseline: standings and page, no comparison. Batches with failed matches are
# never picked. pool defaults to "cota"; to name it without batch ids: ladder-publish.sh "" "" aoa.
# The comparison/stamp naming follows the docs/fidelity convention (yyyyMMdd__HH_mm_ss-*.txt from the
# new batch's completion time, added by ladder-compare.py).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

BATCH="${1:-}"
PREV="${2:-}"
POOL="${3:-cota}"

# tracked baselines that are not on this disk, e.g. after a pull from another machine
python3 tools/ladder-baseline.py restore

if [ -z "$BATCH" ]; then
  BATCH="$(python3 - "$POOL" <<'EOF'
import glob, json, os, sys
def members(pool):
    stored = os.path.join('.simulations', 'pools', pool + '.json')
    if os.path.exists(stored):
        return set(json.load(open(stored))['deckUuids'])
    seed = pool + '-pool.txt'
    if os.path.exists(seed):
        return set(line.strip() for line in open(seed) if line.strip() and not line.startswith('#'))
    return set()
pool = sys.argv[1]
# `all` is not stored: it is the union of the set pools.
wanted = set().union(*(members(p) for p in (['cota', 'aoa', 'wc', 'mm'] if pool == 'all' else [pool])))
# a run older than the published ladder is stale, e.g. after pulling a baseline from another machine
stored = os.path.join('baselines', pool, 'batch.json')
published = (json.load(open(stored)).get('completedAt') or '') if os.path.exists(stored) else ''
cands = []
for path in glob.glob(os.path.join('.simulations', '*', 'batch.json')):
    try:
        m = json.load(open(path))
    except Exception:
        continue
    if m.get('status') != 'COMPLETED' or m.get('batchType') != 'MULTI_DECK':
        continue
    if m.get('failedCount'):
        continue
    # a restored baseline has no match results: it can be compared against, not published
    if not any(os.path.exists(os.path.join(os.path.dirname(path), n))
               for n in ('matches.jsonl.gz', 'matches.jsonl', 'matches')):
        continue
    if wanted and set(d['uuid'] for d in (m.get('deckPool') or [])) != wanted:
        continue
    if (m.get('completedAt') or '') < published:
        continue
    cands.append((m.get('completedAt') or '', m['uuid']))
if cands:
    print(max(cands)[1])
EOF
)"
  if [ -z "$BATCH" ]; then
    echo "no $POOL ladder on disk: running one first" >&2
    BATCH="$(POOL="$POOL" bash tools/rerun-ladder.sh | python3 -c '
import json, sys
text = sys.stdin.read()
try:
    r = json.loads(text)
    ok = r["status"] == "COMPLETED" and not r.get("timedOut") and not r.get("failedCount")
except (ValueError, KeyError):
    ok = False
if not ok:
    sys.exit("the ladder run did not complete: " + (text[:500] or "no response (is the app running?)"))
print(r["batchUuid"])
')"
  fi
  echo "publishing latest ladder: $BATCH"
fi

if [ ! -f ".simulations/$BATCH/batch.json" ]; then
  echo "no batch.json for $BATCH (has it completed?)" >&2
  exit 1
fi

if [ -n "$PREV" ] && [ ! -f ".simulations/$PREV/batch.json" ]; then
  echo "no batch.json for previous ladder $PREV (leave it empty to auto-detect one)" >&2
  exit 1
fi

if [ -z "$PREV" ]; then
  PREV="$(python3 - "$BATCH" "$POOL" <<'EOF'
import glob, json, os, sys
batch, pool = sys.argv[1:3]
meta = json.load(open(os.path.join('.simulations', batch, 'batch.json')))
def pool_ids(m):
    return sorted(d['uuid'] for d in (m.get('deckPool') or []))
pool_set = pool_ids(meta)
config = (meta.get('matchesPerPairing'), meta.get('ai'), meta.get('seatAlternation'))
def comparable(m):
    return (m.get('status') == 'COMPLETED' and m.get('batchType') == 'MULTI_DECK' and not m.get('failedCount')
            and m.get('uuid') != batch and pool_ids(m) == pool_set
            and (m.get('matchesPerPairing'), m.get('ai'), m.get('seatAlternation')) == config)
# The tracked baseline is the last published ladder; newer batches on disk may be rejected experiments.
stored = os.path.join('baselines', pool, 'batch.json')
if os.path.exists(stored):
    m = json.load(open(stored))
    if comparable(m) and (m.get('completedAt') or '') <= (meta.get('completedAt') or ''):
        print(m['uuid'])
        sys.exit()
best = None
for path in glob.glob(os.path.join('.simulations', '*', 'batch.json')):
    if os.path.abspath(path) == os.path.abspath(os.path.join('.simulations', batch, 'batch.json')):
        continue
    try:
        m = json.load(open(path))
    except Exception:
        continue
    if not comparable(m):
        continue
    ts = m.get('completedAt') or ''
    if best is None or ts > best[0]:
        best = (ts, m['uuid'])
if best:
    print(best[1])
EOF
)"
  if [ -n "$PREV" ]; then
    echo "previous ladder auto-detected: $PREV"
  else
    echo "no earlier ladder with the same pool/config: publishing the baseline (no comparison)"
  fi
fi

TIERS="docs/deck-pool/$POOL-tiers.json"
# `all-tiers.json` is not stored: both report scripts merge the set files for it.
[ -f "$TIERS" ] || [ "$POOL" = all ] || TIERS=""

python3 tools/ladder-report.py "$BATCH" ${TIERS:+--tiers "$TIERS"} --out "docs/deck-pool/$POOL-ladder.md"

COMPARISON=""
if [ -n "$PREV" ]; then
  PREV8="${PREV%%-*}"
  python3 tools/ladder-compare.py "$PREV" "$BATCH" ${TIERS:+--tiers "$TIERS"} \
    --out "docs/fidelity/ladder-$POOL-vs-$PREV8.txt"
  COMPARISON="$(ls docs/fidelity/*ladder-"$POOL"-vs-"$PREV8".txt | tail -1)"
fi

python3 tools/ladder-html.py "$BATCH" ${PREV:+"$PREV"} ${TIERS:+--tiers "$TIERS"} \
  --out "docs/deck-pool/$POOL-ladder.html" --stamp
# the stamped file is the archive (one per run); keep a stable "latest" copy for the docs
LATEST_HTML="$(ls docs/deck-pool/*-"$POOL"-ladder.html | tail -1)"
cp "$LATEST_HTML" "docs/deck-pool/$POOL-ladder.html"

python3 tools/ladder-baseline.py save "$BATCH" "$POOL"

echo "published:"
echo "  docs/deck-pool/$POOL-ladder.md"
echo "  $LATEST_HTML"
echo "  docs/deck-pool/$POOL-ladder.html (latest copy of the same page)"
echo "  baselines/$POOL/"
if [ -n "$COMPARISON" ]; then
  echo "  $COMPARISON"
fi

python3 tools/ladder-rotate.py
