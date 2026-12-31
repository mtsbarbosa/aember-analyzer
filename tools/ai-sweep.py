#!/usr/bin/env python3
"""Screen every numeric AI setting at a lower and a higher value with `ai-ab.py --stop --touched` (app running).
How to run one and judge the results: docs/ai-sweep.md.

  tools/ai-sweep.py --out docs/fidelity/ai-sweep.tsv
  tools/ai-sweep.py --out FILE --only reapWeight,fightWeight
  tools/ai-sweep.py --list
  tools/ai-sweep.py --confirm docs/fidelity/ai-sweep.tsv --out docs/fidelity/ai-sweep-confirm.tsv

One row per variant is appended to --out as soon as its setting is done; settings already there are skipped, so an
interrupted sweep goes on where it stopped. This is a screen over hundreds of variants: some "gain" rows are chance.
Confirm a winner on fresh seeds before changing a default: --confirm FILE reruns every "gain" row of a sweep with
other seeds and no early stopping. It still picks decks with --touched, from a longer pilot: the pick asks only whether
a game changed, not who won, so it does not favour the variant.
"""
import argparse, glob, os, re, subprocess, sys, time

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
SETTINGS = os.path.join(ROOT, "src/main/kotlin/com/aember/analyzer/domain/ai/settings")
ORDER = ["CoreWeights", "HouseSettings", "CombatSettings", "ChoiceSettings", "WipeSettings", "KeyRaceSettings",
         "CardRuleSettings"]

def settings():
    """(group, name, type, default) of every numeric setting, in ORDER."""
    out = []
    for group in ORDER:
        text = open(os.path.join(SETTINGS, group + ".kt")).read()
        out += [(group, n, t, float(d) if t == "Double" else int(d))
                for n, t, d in re.findall(r"\bval (\w+): (Double|Int) = ([0-9.]+)", text)]
    return out


def variants(name, kind, default):
    """A lower and a higher value: half and double, one step for whole numbers; shares and factors stop at 1."""
    if kind == "Int":
        return [v for v in (default - 1, default + 1) if v >= 0]
    if default == 0:
        return [0.3, 1.0]
    high = default * 2
    if ("Share" in name or "Factor" in name) and default <= 1: high = min(high, 1.0)
    return [round(v, 4) for v in (default / 2, high) if v != default]


def run(name, values, a):
    cmd = [sys.executable, os.path.join(ROOT, "tools/ai-ab.py"), "--pool", a.pool, "--top-burst", "999", "--games", str(a.games),
           "--seed", str(a.seed), "--touched", str(a.touched)]
    if a.stop: cmd += ["--stop", str(a.stop)]
    for v in values: cmd += ["--b", f"tactical:{name}={v}"]
    p = subprocess.run(cmd, capture_output=True, text=True)
    if p.returncode != 0:
        raise RuntimeError((p.stderr.strip().splitlines() or ["ai-ab failed"])[-1])
    touched = re.search(r"touched: (\d+) of (\d+) decks", p.stdout)
    found = {int(m[0]): m[1:] for m in re.findall(
        r"^\[B(\d+)\] .*?: all (\d+) decks, (\d+) of \d+ paired games: B - A = ([+-][\d.]+)% ±([\d.]+) \((.*?);",
        p.stdout, re.M)}
    decks = int(touched[1])
    if not a.stop:  # one variant a call: no verdict or label in the result line
        full = re.search(r"all (\d+) decks, (\d+) paired games: B - A = ([+-][\d.]+)% ±([\d.]+)", p.stdout)
        if full:
            mean, half = float(full[3]), float(full[4])
            verdict = "gain" if mean > half else "loss" if mean < -half else "not confirmed"
            found = {1: (full[1], full[2], full[3], full[4], verdict)}
    rows = []
    for i, v in enumerate(values, 1):
        if i in found:
            _, games, mean, half, verdict = found[i]
            rows.append((v, decks, games, mean, half, verdict))
        elif decks == 0:
            rows.append((v, 0, 0, "+0.00", "0.00", "changes no game"))
        else:
            raise RuntimeError("no result line for " + name)
    return rows


def confirm(a):
    rows = [line.rstrip("\n").split("\t") for line in open(a.confirm)]
    gains = [(r[0], r[1], r[2], r[3]) for r in rows[1:] if r[8] == "gain"]
    done = set()
    if os.path.exists(a.out):
        done = {tuple(line.split("\t")[1:4:2]) for line in open(a.out)}
    else:
        with open(a.out, "w") as f: f.write("\t".join(rows[0]) + "\n")
    for k, (group, name, default, value) in enumerate(gains, 1):
        if (name, value) in done: continue
        start = time.time()
        v, decks, games, mean, half, verdict = run(name, [value], a)[0]
        seconds = round(time.time() - start)
        with open(a.out, "a") as f:
            f.write(f"{group}\t{name}\t{default}\t{v}\t{decks}\t{games}\t{mean}\t{half}\t{verdict}\t{seconds}\n")
        print(f"{k}/{len(gains)} {name}={value} ({seconds} s): {mean}±{half} {verdict} [{decks} decks, {games} games]", flush=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", help="TSV the results are appended to")
    ap.add_argument("--only", help="comma-separated setting names")
    ap.add_argument("--list", action="store_true", help="print the settings and values, run nothing")
    ap.add_argument("--pool", default="all")
    ap.add_argument("--games", type=int, default=800, help="paired games per deck and variant")
    ap.add_argument("--confirm", metavar="SWEEP_TSV", help="rerun the gain rows of a sweep (other defaults: see above)")
    ap.add_argument("--seed", type=int, default=5000)
    ap.add_argument("--stop", type=float, default=0.5)
    ap.add_argument("--touched", type=int, default=20)
    a = ap.parse_args()
    if a.confirm:
        ap.set_defaults(games=1600, seed=300_000, stop=0.0, touched=100)
        a = ap.parse_args()
        return confirm(a) if a.out else ap.error("--out is required")
    todo = settings()
    if a.only:
        wanted = a.only.split(",")
        unknown = set(wanted) - {s[1] for s in todo}
        if unknown: ap.error("unknown setting " + ", ".join(sorted(unknown)))
        todo = [s for s in todo if s[1] in wanted]
    if a.list:
        for group, name, kind, default in todo:
            print(f"{group:18} {name:30} {default}  ->  {variants(name, kind, default)}")
        print(len(todo), "settings,", sum(len(variants(n, k, d)) for _, n, k, d in todo), "variants")
        return
    if not a.out: ap.error("--out is required")
    done = set()
    if os.path.exists(a.out):
        done = {line.split("\t")[1] for line in open(a.out) if line.count("\t") >= 8}
    else:
        with open(a.out, "w") as f:
            f.write("group\tsetting\tdefault\tvalue\tdecks\tpaired_games\tdiff_pct\tci_pct\tverdict\tseconds\n")
    failures = 0
    for k, (group, name, kind, default) in enumerate(todo, 1):
        if name in done: continue
        start = time.time()
        try:
            rows = run(name, variants(name, kind, default), a)
            failures = 0
        except RuntimeError as e:
            print(f"{k}/{len(todo)} {name}: ERROR {e}", flush=True)
            failures += 1
            if failures >= 3: raise SystemExit("three settings in a row failed: stopping")
            continue
        seconds = round(time.time() - start)
        with open(a.out, "a") as f:
            for v, decks, games, mean, half, verdict in rows:
                f.write(f"{group}\t{name}\t{default}\t{v}\t{decks}\t{games}\t{mean}\t{half}\t{verdict}\t{seconds}\n")
        print(f"{k}/{len(todo)} {name} ({seconds} s): " + "; ".join(
            f"{v}: {mean}±{half} {verdict} [{decks} decks]" for v, decks, _, mean, half, verdict in rows), flush=True)


if __name__ == "__main__":
    main()
