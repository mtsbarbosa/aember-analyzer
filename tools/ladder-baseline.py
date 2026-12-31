#!/usr/bin/env python3
"""The tracked copy of each pool's latest published ladder: baselines/<pool>/{batch,ratings}.json.

`.simulations/` is gitignored and per machine; these copies travel with the repository, so another machine has a
previous ladder to compare against. Only what a *previous* ladder needs is kept: the ratings, and batch.json without
the per-deck and per-pair totals. Match results and logs are not copied (rerun the seed to get them back).

  python3 tools/ladder-baseline.py save <batchUuid> <pool>   replace the pool's baseline (ladder-publish.sh does this)
  python3 tools/ladder-baseline.py restore                   copy the baselines missing from .simulations/ into it
                                                             (ladder-publish.sh and rerun-ladder.sh do this)
"""
import glob
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TRIMMED = ("deckAggregates", "pairAggregates")


def read_json(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def write_json(path, data):
    """Minified, and renamed into place so that a reader never sees half a file."""
    with open(path + ".tmp", "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")
    os.replace(path + ".tmp", path)


def copy_batch(source, target, meta):
    """batch.json goes last: a directory without it is not taken for a batch."""
    os.makedirs(target, exist_ok=True)
    write_json(os.path.join(target, "ratings.json"), read_json(os.path.join(source, "ratings.json")))
    write_json(os.path.join(target, "batch.json"), meta)


def save(batch, pool):
    source = os.path.join(ROOT, ".simulations", batch)
    meta = read_json(os.path.join(source, "batch.json"))
    if meta.get("status") != "COMPLETED" or meta.get("failedCount"):
        print(f"baseline of {pool} kept: {batch} is not a completed ladder without failed matches")
        return
    target = os.path.join(ROOT, "baselines", pool)
    stored = os.path.join(target, "batch.json")
    if os.path.exists(stored):
        old = read_json(stored)
        if (old.get("completedAt") or "") > (meta.get("completedAt") or ""):
            print(f"baseline of {pool} kept: {old['uuid']} is newer than {batch}")
            return
    copy_batch(source, target, {k: v for k, v in meta.items() if k not in TRIMMED})
    print(f"baseline of {pool}: {batch}")


def restore():
    for path in sorted(glob.glob(os.path.join(ROOT, "baselines", "*", "batch.json"))):
        meta = read_json(path)
        target = os.path.join(ROOT, ".simulations", meta["uuid"])
        if os.path.exists(os.path.join(target, "batch.json")):
            continue  # the full batch, or an earlier restore
        copy_batch(os.path.dirname(path), target, meta)
        # stderr: rerun-ladder.sh's stdout is JSON
        print(f"restored the {os.path.basename(os.path.dirname(path))} baseline {meta['uuid']}", file=sys.stderr)


if __name__ == "__main__":
    args = sys.argv[1:]
    if args[:1] == ["save"] and len(args) == 3:
        save(args[1], args[2])
    elif args == ["restore"]:
        restore()
    else:
        sys.exit(__doc__)
