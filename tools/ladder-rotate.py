#!/usr/bin/env python3
"""Keep only the newest published ladder files: per pool, the last KEEP stamped pages and comparison tables.

Run by tools/ladder-publish.sh after every publish, for all pools. Git history holds what was committed
before: `git log --all --diff-filter=D -- <path>` finds the commit that removed a file,
`git show <commit>^:<path>` prints it. A file that was never committed is gone once rotated out.

Rotated, by the batch time in the file name:
  docs/deck-pool/yyyyMMdd__HH_mm_ss-<pool>-ladder.html
  docs/fidelity/yyyyMMdd__HH_mm_ss-ladder-<pool>-vs-*.txt
A comparison without a pool in its name counts as `cota` (they date from when it was the only pool).
The latest pages (<pool>-ladder.html / .md), baselines/ and every other file are never touched.

  python3 tools/ladder-rotate.py [--keep N] [--dry-run]
"""
import argparse
import glob
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# Not below HISTORY_LENGTH of ladder-html.py: its per-set chart reads the kept pages.
KEEP = 15

STAMP = r"\d{8}__\d{2}_\d{2}_\d{2}"
PAGE = re.compile(rf"^{STAMP}-(?P<pool>[a-z0-9]+)-ladder\.html$")
COMPARISON = re.compile(rf"^{STAMP}-ladder-(?P<rest>.+)\.txt$")


def known_pools():
    seeds = glob.glob(os.path.join(ROOT, "*-pool.txt"))
    return {"cota", "all"} | {os.path.basename(path)[:-len("-pool.txt")] for path in seeds}


def stamped_files():
    """{(kind, pool): [paths, oldest first]}."""
    groups = {}
    for path in glob.glob(os.path.join(ROOT, "docs", "deck-pool", "*.html")):
        page = PAGE.match(os.path.basename(path))
        if page:
            groups.setdefault(("page", page["pool"]), []).append(path)
    pools = known_pools()
    for path in glob.glob(os.path.join(ROOT, "docs", "fidelity", "*.txt")):
        comparison = COMPARISON.match(os.path.basename(path))
        if comparison:
            name = comparison["rest"]
            pool = next((p for p in pools if name.startswith(p + "-vs-")), "cota")
            groups.setdefault(("comparison", pool), []).append(path)
    return {key: sorted(paths, key=os.path.basename) for key, paths in groups.items()}


def surplus(keep=KEEP):
    """The files to delete, as (kind, path)."""
    return [(kind, path) for (kind, _), paths in sorted(stamped_files().items()) for path in paths[:-keep]]


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--keep", type=int, default=KEEP, help=f"files of each kind kept per pool (default {KEEP})")
    ap.add_argument("--dry-run", action="store_true", help="list what would be deleted, delete nothing")
    args = ap.parse_args()
    if args.keep < 1:
        sys.exit("--keep must be at least 1")

    old = surplus(args.keep)
    for _, path in old:
        if args.dry_run:
            print(os.path.relpath(path, ROOT))
        else:
            os.remove(path)
    pages = sum(kind == "page" for kind, _ in old)
    print(f"{'would delete' if args.dry_run else 'deleted'} {pages} old ladder pages and "
          f"{len(old) - pages} old comparison tables (keeping {args.keep} of each per pool)")


if __name__ == "__main__":
    main()
