#!/usr/bin/env python3
"""Clean up stored simulation batches under .simulations/.

Keeps, for each ladder deck pool, the newest N batches that produced a fidelity report (``fidelity-cards.json``
next to ``batch.json`` — i.e. completed ladder/measure runs) and deletes every
other batch directory, including stale ``FAILED`` leftovers that never
produced a report. A round-robin whose deck set no pool has any more (the pool has
changed since) is retired and deleted too. Batches that are still ``RUNNING``/``PENDING``
are never touched — the app writes into them as they run, and deleting one corrupts the
run. The ``ai-trace/`` directory (decision-trace baselines) and the ``pools/`` directory (rating snapshots and pool history)
is never touched, and the kept batches' files — including their fidelity
reports — are left exactly as they are.

The listing is grouped by pool; batches are named by when they ran and what they were, and --ids adds the
8-character batch id that ladder-compare and the docs use.

Usage:
    python3 tools/clean-simulations.py [--keep 5] [--root .simulations] [--dry-run] [--ids]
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


def current_pools(root):
    """Deck set -> name, for the stored pools and their union (the derived `all` pool). Empty when no pool is stored."""
    pools = os.path.join(root, "pools")
    named = {}
    if os.path.isdir(pools):
        for name in sorted(os.listdir(pools)):
            if name.endswith(".json"):
                with open(os.path.join(pools, name)) as f:
                    named[frozenset(json.load(f)["deckUuids"])] = name[: -len(".json")]
    if named:
        named.setdefault(frozenset().union(*named), "all")
    return named


def read_batch(path):
    try:
        with open(os.path.join(path, "batch.json")) as f:
            return json.load(f)
    except (OSError, json.JSONDecodeError):
        return {}


def group_of(path, pools):
    """The listing's heading for a batch."""
    batch = read_batch(path)
    if not batch:
        return "unreadable"
    decks = deck_set(path)
    if not decks:
        return "two-deck runs"
    return f"{pools[decks]} ({len(decks)} decks)" if decks in pools else f"retired pool ({len(decks)} decks)"


def describe(path, show_id):
    batch = read_batch(path)
    when = batch_key(path)[:16].replace("T", " ") or "unknown time    "
    parts = [f"{batch.get('matchCount', 0):,} matches"]
    if batch.get("batchType") == "MULTI_DECK":
        parts.append(f"{batch.get('matchesPerPairing')} per pairing")
    elif batch.get("deckNameA"):
        parts.append(f"{batch['deckNameA']} vs {batch.get('deckNameB')}")
    if batch.get("status") not in (None, "COMPLETED"):
        parts.append(f"status={batch['status']}")
    if show_id or not batch:
        parts.append(os.path.basename(path)[:8])
    return f"{when}  " + ", ".join(parts)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--keep", type=int, default=5, help="report-bearing batches to keep per deck pool (default 5)")
    parser.add_argument("--root", default=".simulations", help="simulations directory (default .simulations)")
    parser.add_argument("--dry-run", action="store_true", help="only print what would be deleted")
    parser.add_argument("--ids", action="store_true", help="also print each batch's short id")
    args = parser.parse_args()

    if not os.path.isdir(args.root):
        print(f"no {args.root} directory, nothing to clean", file=sys.stderr)
        return 0

    entries = sorted(
        e for e in os.listdir(args.root)
        if os.path.isdir(os.path.join(args.root, e)) and e not in ("pools", "ai-trace", "positions")
    )

    # Statuses are read before reports are looked for: the app writes a batch's report before marking it completed, so
    # a batch seen as unfinished here is protected, and one seen as finished has its report below.
    active = {e for e in entries if read_batch(os.path.join(args.root, e)).get("status") in ("RUNNING", "PENDING")}
    with_report = [e for e in entries if os.path.exists(os.path.join(args.root, e, "fidelity-cards.json"))]
    with_report.sort(key=lambda e: batch_key(os.path.join(args.root, e)), reverse=True)
    # The newest N per ladder pool (deck set), so reruns of one pool never drop another pool's baseline.
    # Batches that are still running (or waiting to start) are never deleted, report or not.
    pools = current_pools(args.root)
    keep = set()
    kept_per_set = {}
    for name in with_report:
        key = deck_set(os.path.join(args.root, name))
        # Two-deck runs have no pool; without stored pools nothing can be judged retired.
        retired = key and pools and key not in pools
        if not retired and kept_per_set.get(key, 0) < args.keep:
            kept_per_set[key] = kept_per_set.get(key, 0) + 1
            keep.add(name)

    delete = [e for e in entries if e not in keep and e not in active]

    # Grouped by pool: current pools first, newest batch first inside each group.
    groups = {}
    for name in sorted(entries, key=lambda e: batch_key(os.path.join(args.root, e)), reverse=True):
        groups.setdefault(group_of(os.path.join(args.root, name), pools), []).append(name)

    order = list(pools.values())
    def rank(group):
        head = group.split(" (")[0]
        return (order.index(head) if head in order else len(order), group)

    freed = 0
    for group in sorted(groups, key=rank):
        names = groups[group]
        kept = sum(n in keep for n in names)
        skipped = sum(n in active for n in names)
        print(f"\n{group}: {kept} kept, {len(names) - kept - skipped} {'to delete' if args.dry_run else 'deleted'}"
              + (f", {skipped} running skipped" if skipped else ""))
        for name in names:
            path = os.path.join(args.root, name)
            line = describe(path, args.ids)
            if name in active:
                print(f"  running {line}  (not touched)")
                continue
            if name in keep:
                print(f"  keep    {line}")
                continue
            size = dir_size(path)
            print(f"  delete  {line}  ({size / 1024 / 1024:.1f} MB)")
            freed += size
            if not args.dry_run:
                # The status can flip to RUNNING between the scan and now; never
                # delete an active batch, and tolerate a writer racing the walk.
                if read_batch(path).get("status") in ("RUNNING", "PENDING"):
                    print(f"  running {line}  (not touched)")
                    continue
                try:
                    shutil.rmtree(path)
                except OSError as e:
                    print(f"  delete  {line}  failed: {e}", file=sys.stderr)

    print(f"\n{len(keep) + len(active)} kept ({len(active)} running), {len(delete)} deleted, {freed / 1024 / 1024 / 1024:.2f} GB freed"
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
