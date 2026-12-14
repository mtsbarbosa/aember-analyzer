#!/usr/bin/env python3
"""Clean up stored simulation batches under .simulations/.

Keeps, for each ladder deck pool, the newest N batches that produced a fidelity report (``fidelity-cards.json``
next to ``batch.json`` — i.e. completed ladder/measure runs) and deletes every
other batch directory, including stale ``RUNNING``/``FAILED`` leftovers that never
produced a report. The ``ai-trace/`` directory (decision-trace baselines) and the ``pools/`` directory (rating snapshots and pool history)
is never touched, and the kept batches' files — including their fidelity
reports — are left exactly as they are.

Usage:
    python3 tools/clean-simulations.py [--keep 5] [--root .simulations] [--dry-run]
"""
import argparse
import json
import os
import shutil
import sys


def batch_key(path):
    """Sort key = the batch's completion (fallback creation) timestamp."""
    batch_json = os.path.join(path, "batch.json")
    try:
        with open(batch_json) as f:
            batch = json.load(f)
    except (OSError, json.JSONDecodeError):
        return ""
    return batch.get("completedAt") or batch.get("createdAt") or ""


def deck_set(path):
    """The ladder's deck pool; batches without one (two-deck runs) share a single group."""
    try:
        with open(os.path.join(path, "batch.json")) as f:
            batch = json.load(f)
    except (OSError, json.JSONDecodeError):
        return frozenset()
    return frozenset(d["uuid"] for d in (batch.get("deckPool") or []))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--keep", type=int, default=5, help="report-bearing batches to keep per deck pool (default 5)")
    parser.add_argument("--root", default=".simulations", help="simulations directory (default .simulations)")
    parser.add_argument("--dry-run", action="store_true", help="only print what would be deleted")
    args = parser.parse_args()

    if not os.path.isdir(args.root):
        print(f"no {args.root} directory, nothing to clean", file=sys.stderr)
        return 0

    entries = sorted(
        e for e in os.listdir(args.root)
        if os.path.isdir(os.path.join(args.root, e)) and e not in ("pools", "ai-trace")
    )

    with_report = [e for e in entries if os.path.exists(os.path.join(args.root, e, "fidelity-cards.json"))]
    with_report.sort(key=lambda e: batch_key(os.path.join(args.root, e)), reverse=True)
    # The newest N per ladder pool (deck set), so reruns of one pool never drop another pool's baseline.
    keep = set()
    kept_per_set = {}
    for name in with_report:
        key = deck_set(os.path.join(args.root, name))
        if kept_per_set.get(key, 0) < args.keep:
            kept_per_set[key] = kept_per_set.get(key, 0) + 1
            keep.add(name)

    delete = [e for e in entries if e not in keep]

    freed = 0
    for name in keep:
        print(f"keep    {name}  ({batch_key(os.path.join(args.root, name))[:19]})")
    for name in delete:
        path = os.path.join(args.root, name)
        status = "unknown"
        try:
            with open(os.path.join(path, "batch.json")) as f:
                status = json.load(f).get("status", "?")
        except (OSError, json.JSONDecodeError):
            pass
        size = dir_size(path)
        print(f"delete  {name}  (status={status}, {size / 1024 / 1024:.1f} MB)")
        freed += size
        if not args.dry_run:
            shutil.rmtree(path)

    print(f"\n{len(keep)} kept, {len(delete)} deleted, {freed / 1024 / 1024 / 1024:.2f} GB freed"
          + (" (dry run)" if args.dry_run else ""))
    return 0


def dir_size(path):
    total = 0
    for dirpath, _, filenames in os.walk(path):
        for fn in filenames:
            try:
                total += os.path.getsize(os.path.join(dirpath, fn))
            except OSError:
                pass
    return total


if __name__ == "__main__":
    sys.exit(main())
