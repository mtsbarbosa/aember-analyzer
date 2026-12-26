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
#                          archive, one per run, plus a stable "latest" copy without the stamp
#
# Usage:
#   tools/ladder-publish.sh [batchUuid] [prevBatchUuid] [pool]
#
# With no arguments it publishes the latest COMPLETED multi-deck batch on disk against the
# second-latest one. With one argument it auto-detects the previous ladder: the latest
# COMPLETED multi-deck batch other than the given one with the same deck pool and
# configuration (deckPool set, matchesPerPairing, ai, seatAlternation). Batches with failed
# matches are skipped as baselines. pool defaults to "cota". The comparison/stamp naming
# follows the docs/fidelity convention (yyyyMMdd__HH_mm_ss-*.txt from the new batch's
# completion time, added by ladder-compare.py).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

BATCH="${1:-}"
PREV="${2:-}"
POOL="${3:-cota}"

if [ -z "$BATCH" ]; then
  read -r BATCH PREV < <(python3 <<'EOF'
import glob, json, os
batch = None
prev = None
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
    cands.append((m.get('completedAt') or '', m['uuid'], m))
cands.sort(reverse=True)
if len(cands) < 2:
    raise SystemExit('need at least 2 completed multi-deck batches on disk to publish')
newest = cands[0]
meta = newest[2]

def pool_ids(m):
    return sorted(d['uuid'] for d in (m.get('deckPool') or []))

config = (meta.get('matchesPerPairing'), meta.get('ai'), meta.get('seatAlternation'))
pool_set = pool_ids(meta)
older = [c for c in cands[1:]
         if pool_ids(c[2]) == pool_set
         and (c[2].get('matchesPerPairing'), c[2].get('ai'), c[2].get('seatAlternation')) == config]
if not older:
    raise SystemExit('no previous completed ladder with the same pool/config found on disk')
print(newest[1], older[0][1])
EOF
)
  echo "publishing latest ladder: $BATCH (previous: $PREV)"
fi

if [ ! -f ".simulations/$BATCH/batch.json" ]; then
  echo "no batch.json for $BATCH (has it completed?)" >&2
  exit 1
fi

if [ -z "$PREV" ]; then
  PREV="$(python3 - "$BATCH" <<'EOF'
import glob, json, os, sys
batch = sys.argv[1]
meta = json.load(open(os.path.join('.simulations', batch, 'batch.json')))
def pool_ids(m):
    return sorted(d['uuid'] for d in (m.get('deckPool') or []))
pool_set = pool_ids(meta)
config = (meta.get('matchesPerPairing'), meta.get('ai'), meta.get('seatAlternation'))
best = None
for path in glob.glob(os.path.join('.simulations', '*', 'batch.json')):
    if os.path.abspath(path) == os.path.abspath(os.path.join('.simulations', batch, 'batch.json')):
        continue
    try:
        m = json.load(open(path))
    except Exception:
        continue
    if m.get('status') != 'COMPLETED' or m.get('batchType') != 'MULTI_DECK':
        continue
    if m.get('failedCount'):
        continue
    if pool_ids(m) != pool_set:
        continue
    if (m.get('matchesPerPairing'), m.get('ai'), m.get('seatAlternation')) != config:
        continue
    ts = m.get('completedAt') or ''
    if best is None or ts > best[0]:
        best = (ts, m['uuid'])
if not best:
    sys.exit('no previous completed ladder with the same pool/config found on disk')
print(best[1])
EOF
)"
  echo "previous ladder auto-detected: $PREV"
fi

TIERS="docs/deck-pool/$POOL-tiers.json"
# `all-tiers.json` is not stored: both report scripts merge the set files for it.
[ -f "$TIERS" ] || [ "$POOL" = all ] || TIERS=""

python3 tools/ladder-report.py "$BATCH" ${TIERS:+--tiers "$TIERS"} --out "docs/deck-pool/$POOL-ladder.md"

PREV8="${PREV%%-*}"
python3 tools/ladder-compare.py "$PREV" "$BATCH" ${TIERS:+--tiers "$TIERS"} \
  --out "docs/fidelity/ladder-$POOL-vs-$PREV8.txt"

python3 tools/ladder-html.py "$BATCH" "$PREV" ${TIERS:+--tiers "$TIERS"} \
  --out "docs/deck-pool/$POOL-ladder.html" --stamp
# the stamped file is the archive (one per run); keep a stable "latest" copy for the docs
LATEST_HTML="$(ls docs/deck-pool/*-"$POOL"-ladder.html | tail -1)"
cp "$LATEST_HTML" "docs/deck-pool/$POOL-ladder.html"

COMPARISON="$(ls docs/fidelity/*ladder-"$POOL"-vs-"$PREV8".txt | tail -1)"

echo "published:"
echo "  docs/deck-pool/$POOL-ladder.md"
echo "  $LATEST_HTML"
echo "  docs/deck-pool/$POOL-ladder.html (latest copy of the same page)"
echo "  $COMPARISON"
