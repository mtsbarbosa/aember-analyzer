#!/usr/bin/env bash
# One-command ladder rerun: single curl against POST /api/ladder/rerun.
# The call blocks until the batch completes (~4-5 min for the full cota pool).
#
# Usage:
#   tools/rerun-ladder.sh                     # cota pool, documented defaults
#   POOL=cota PAIRINGS=30 SEED=12345 AI=tactical tools/rerun-ladder.sh
#   tools/rerun-ladder.sh | jq                # pretty summary
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
POOL="${POOL:-cota}"
PAIRINGS="${PAIRINGS:-30}"
SEED="${SEED:-12345}"
AI="${AI:-tactical}"
TIMEOUT="${TIMEOUT:-1800}"

BODY=$(printf '{"pool":"%s","matchesPerPairing":%s,"baseSeed":%s,"ai":"%s","timeoutSeconds":%s}' \
  "$POOL" "$PAIRINGS" "$SEED" "$AI" "$TIMEOUT")

# so that the comparison in the answer can use a tracked baseline that is not on this disk
python3 "$(dirname "$0")/ladder-baseline.py" restore >&2 || true

echo "Rerunning ladder: pool=$POOL pairings=$PAIRINGS seed=$SEED ai=$AI (blocking)..." >&2
RESPONSE=$(curl -s -X POST "$BASE_URL/api/ladder/rerun" \
  -H "Content-Type: application/json" \
  -d "$BODY")
printf '%s\n' "$RESPONSE"

# count the matches in docs/statistics.md; never fails the rerun
N=$(printf '%s' "$RESPONSE" | python3 -c 'import json,sys; r=json.load(sys.stdin); print(r["completedCount"] + r["failedCount"])' 2>/dev/null || echo 0)
python3 "$(dirname "$0")/sim_stats.py" add ladder "$N" || true
