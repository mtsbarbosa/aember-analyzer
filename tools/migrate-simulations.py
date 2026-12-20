#!/usr/bin/env python3
"""One-time migration of stored simulation batches to the journal layout.

Converts every batch under `.simulations/`:

  * legacy per-match layout (`matches/<id>-<ts>-<seed>/result.json`, optional
    `log.json`) -> `matches.jsonl.gz` / `logs.jsonl.gz` (one minified JSON line
    per match/log, the `batchUuid` dropped — it is the directory name), then the
    `matches/` directory is removed;
  * a plain `matches.jsonl` / `logs.jsonl` (a batch that completed before
    compression, or was interrupted) -> recompressed to `.gz`.

Idempotent: batches already in the journal format are left untouched. The
`pools/` and `ai-trace/` directories are never touched.

Run while the app is stopped (or idle) so no read races the removal of a
legacy `matches/` directory.

Usage:
    python3 tools/migrate-simulations.py [--root .simulations] [--dry-run] [--batch UUID]
"""
import argparse
import gzip
import json
import os
import shutil
import sys

SKIP_DIRS = ("pools", "ai-trace")
JOURNAL_FIELDS = ["id", "seed", "winnerIndex", "endCause", "turns", "rounds",
                  "fidelityScore", "statistics", "deckUuidA", "deckUuidB"]
LOG_FIELDS = ["matchResultId", "seed", "logEntries"]


def minified(record, fields):
    """The record's journal fields, compact (separators without spaces)."""
    return json.dumps({f: record[f] for f in fields if f in record},
                      separators=(",", ":"), ensure_ascii=False)


def compress_lines(target, lines):
    tmp = target + ".tmp"
    with gzip.open(tmp, "wt", encoding="utf-8") as f:
        f.write("".join(line + "\n" for line in lines))
    os.replace(tmp, target)


def convert_legacy(batch_dir, dry_run):
    """Legacy matches/<id>.../result.json (and log.json) -> journals; returns bytes saved."""
    matches_dir = os.path.join(batch_dir, "matches")
    results = []
    for entry in sorted(os.listdir(matches_dir)):
        result_file = os.path.join(matches_dir, entry, "result.json")
        if os.path.isfile(result_file):
            with open(result_file) as f:
                results.append(json.load(f))
    if not results:
        return 0
    logs = []
    logs_present = False
    for entry in sorted(os.listdir(matches_dir)):
        log_file = os.path.join(matches_dir, entry, "log.json")
        if os.path.isfile(log_file):
            logs_present = True
            with open(log_file) as f:
                logs.append(json.load(f))
    if dry_run:
        return 0
    compress_lines(os.path.join(batch_dir, "matches.jsonl.gz"),
                   [minified(r, JOURNAL_FIELDS) for r in results])
    if logs_present:
        compress_lines(os.path.join(batch_dir, "logs.jsonl.gz"),
                       [minified(l, LOG_FIELDS) for l in logs])
    shutil.rmtree(matches_dir)
    return 1


def recompress(name, batch_dir, dry_run):
    """Plain journal -> .gz (delete the plain file); returns True when it acted."""
    plain = os.path.join(batch_dir, name)
    gz = plain + ".gz"
    if not os.path.isfile(plain):
        return False
    if dry_run:
        return True
    with open(plain, "rb") as f:
        data = f.read()
    tmp = gz + ".tmp"
    with gzip.open(tmp, "wb") as f:
        f.write(data)
    os.replace(tmp, gz)
    os.remove(plain)
    return True


def migrate(batch_dir, dry_run):
    """Migrate one batch; returns (actions, bytes_before, bytes_after)."""
    before = dir_size(batch_dir)
    actions = []
    if os.path.isfile(os.path.join(batch_dir, "matches.jsonl.gz")):
        # Already in the journal format; only stray plain journals get recompressed.
        if recompress("matches.jsonl", batch_dir, dry_run):
            actions.append("recompress matches")
        if recompress("logs.jsonl", batch_dir, dry_run):
            actions.append("recompress logs")
    elif os.path.isdir(os.path.join(batch_dir, "matches")):
        # Legacy one-directory-per-match layout.
        if dry_run:
            actions.append("legacy->journal")
        elif convert_legacy(batch_dir, False):
            actions.append("legacy->journal")
    else:
        # Streamed but not yet compressed (batch died before finalize).
        if recompress("matches.jsonl", batch_dir, dry_run):
            actions.append("recompress matches")
        if recompress("logs.jsonl", batch_dir, dry_run):
            actions.append("recompress logs")
    after = before if dry_run else dir_size(batch_dir)
    return actions, before, after


def main():
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--root", default=".simulations", help="simulations directory (default .simulations)")
    parser.add_argument("--dry-run", action="store_true", help="only print what would happen")
    parser.add_argument("--batch", default=None, help="migrate only this batch uuid")
    args = parser.parse_args()

    if not os.path.isdir(args.root):
        print(f"no {args.root} directory, nothing to migrate", file=sys.stderr)
        return 0

    entries = sorted(
        e for e in os.listdir(args.root)
        if os.path.isdir(os.path.join(args.root, e)) and e not in SKIP_DIRS
        and (args.batch is None or e.startswith(args.batch))
    )
    if not entries:
        print("nothing to migrate" + (" (dry run)" if args.dry_run else ""))
        return 0

    total_before = total_after = 0
    migrated = 0
    for name in entries:
        actions, before, after = migrate(os.path.join(args.root, name), args.dry_run)
        total_before += before
        total_after += after
        if actions:
            migrated += 1
            print(f"{name[:8]}  {', '.join(actions)}  {before / 1024 / 1024:.1f} MB -> {after / 1024 / 1024:.1f} MB")
    print(f"\n{migrated}/{len(entries)} batches migrated"
          + (f", {total_before / 1024 / 1024 / 1024:.2f} GB -> {total_after / 1024 / 1024 / 1024:.2f} GB"
             if total_before >= 1024 * 1024 else "")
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
