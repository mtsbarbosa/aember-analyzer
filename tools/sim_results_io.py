"""Shared reader for mass-simulation match results.

Reads `.simulations/<batch>/matches.jsonl.gz` (the journal layout batches are
written in since 2026-12-20), falls back to the plain `matches.jsonl` a batch
still running or crashed before compression has, then to the legacy
`matches/<id>.../result.json` one-file-per-match layout of older batches.

Yields one dict per match (the same fields result.json used to carry; the
batchUuid is not in journal lines — it is the directory name). A torn trailing
line (crash mid-append) is skipped silently.

Usage:
    from sim_results_io import iter_results, count_results
    for match in iter_results(batch_uuid):
        ...
"""
import glob
import gzip
import json
import os


def iter_results(batch, root="."):
    """Yield one match dict per match of the batch, in file order."""
    base = os.path.join(root, ".simulations", batch)
    gz = os.path.join(base, "matches.jsonl.gz")
    plain = os.path.join(base, "matches.jsonl")
    if os.path.exists(gz):
        opener = lambda: gzip.open(gz, "rt", encoding="utf-8")
    elif os.path.exists(plain):
        opener = lambda: open(plain, encoding="utf-8")
    else:
        for path in sorted(glob.glob(os.path.join(base, "matches", "*", "result.json"))):
            try:
                with open(path) as f:
                    yield json.load(f)
            except (OSError, json.JSONDecodeError):
                continue
        return
    with opener() as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            try:
                yield json.loads(line)
            except json.JSONDecodeError:
                continue


def count_results(batch, root="."):
    """Number of stored matches (slower than reading batch.json's completedCount)."""
    return sum(1 for _ in iter_results(batch, root))
