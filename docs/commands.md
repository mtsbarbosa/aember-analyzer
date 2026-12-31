# Commands

Every way to drive the application: [setup and build](#setup-and-build), [command line](#command-line-interface),
[REST API](#rest-api) with a `curl` for each route, and the [scripts in `tools/`](#tools). Run everything from the
repository root.

## Setup and build

```bash
podman-compose up -d              # or: docker compose up -d   -> PostgreSQL on localhost:54320 (aember/aember/aember)
podman start aember-postgres      # start the existing container again
podman stop aember-postgres
./gradlew bootRun                 # the app on http://localhost:8080; Ctrl+C stops it
```

| Command                                        | What it does                                                                                   |
|------------------------------------------------|------------------------------------------------------------------------------------------------|
| `./gradlew build`                              | Compile, test, package                                                                         |
| `./gradlew build -x test`                      | Compile and package only                                                                       |
| `./gradlew test`                               | Kotlin tests (embedded PostgreSQL, no container needed), then the Python tests of `tools/`     |
| `./gradlew test --tests '*GrumpBuggyAITest'`   | One Kotlin test class                                                                          |
| `./gradlew toolTests`                          | Only the Python tests (`python3 -m unittest discover -s tools/tests`)                          |
| `./gradlew specDriftCheck`                     | Fails if keyteki card files or specs changed since the inventories were made (needs keyteki)   |
| `./gradlew cleanSimulations -PsimDryRun=true`  | List which old batches in `.simulations/` would be deleted                                     |
| `./gradlew cleanSimulations`                   | Delete them, keeping the newest 5 per pool; `-PsimKeep=10` keeps more, `-PsimIds` prints ids   |

Settings are in `src/main/resources/application.yml`. Any of them can be overridden for one run with an environment
variable, for example `SERVER_PORT=8090 ./gradlew bootRun`.

## Command line interface

The same jar runs one command and exits:

```bash
./gradlew bootRun --args="<command> [arguments]"
```

It starts the whole application first, so PostgreSQL must be up. It also starts the web server: with the app already
running, a command fails with "Port 8080 was already in use". Run it on any free port instead:

```bash
SERVER_PORT=0 ./gradlew bootRun --args="import-deck-file src/test/resources/decks/cota-deck.json"
```

Decks must be imported before they can be simulated. In the examples:

```bash
DECK_A=fda97a96-2453-441e-9ae9-15e335d4e2d5   # Seraphina (cota pool)
DECK_B=fed5e902-5b3b-4ce5-9bdd-42ae1c0f55c9   # P. Crowe (cota pool)
```

### `import-deck <uuid>`

Imports a deck from the Master Vault. The Master Vault answers HTTP 429 when asked too often: wait a minute.

```bash
./gradlew bootRun --args="import-deck $DECK_A"
```

### `import-deck-file <path>`

Imports a deck from a local JSON file.

```bash
./gradlew bootRun --args="import-deck-file src/test/resources/decks/cota-deck.json"
```

### `rate-deck <uuid> [matches-per-pairing] [--add-to-pool]`

Imports the deck if needed, rates it against its set's pool and against `all` (default 30 matches per pairing) and
lists its cards that are not fully implemented. See [`testing-a-new-deck.md`](testing-a-new-deck.md).

```bash
./gradlew bootRun --args="rate-deck $DECK_A"
./gradlew bootRun --args="rate-deck $DECK_A 10 --add-to-pool"
```

### `simulate <deck-a> <deck-b> [seed] [aiA] [aiB]`

One match: winner, last 20 log lines, fidelity and per-player statistics. Without a seed the current time is used, so
the match cannot be replayed. A drawn match (round limit) ends this command with an error.

```bash
./gradlew bootRun --args="simulate $DECK_A $DECK_B 42"
./gradlew bootRun --args="simulate $DECK_A $DECK_B 42 tactical greedy"
```

### `mass-simulate <deck-a> <deck-b> <match-count> [aiA] [aiB] [recordLogs]`

Many matches between two decks, stored in `.simulations/<batch>/`. `recordLogs` is `true` by default. The seed is the
current time. The command waits at most 5 minutes.

```bash
./gradlew bootRun --args="mass-simulate $DECK_A $DECK_B 200"
./gradlew bootRun --args="mass-simulate $DECK_A $DECK_B 200 tactical random false"
```

### `mass-simulate-decks <deck-list-file> <matches-per-pairing> [ai] [seed] [--debug-logs]`

A round robin over the decks of a text file (one uuid per line, `#` comments), with ratings printed at the end. The seed
is 0 by default; `--debug-logs` stores every match log. The command waits at most 5 minutes.

```bash
./gradlew bootRun --args="mass-simulate-decks cota-pool.txt 10"
./gradlew bootRun --args="mass-simulate-decks cota-pool.txt 30 tactical 12345 --debug-logs"
```

## AI names

Wherever an `ai`, `aiA` or `aiB` is accepted:

| Name                               | Player                                                                                  |
|------------------------------------|-----------------------------------------------------------------------------------------|
| `tactical`                         | The default                                                                             |
| `aggressive`, `economic`           | Tactical with other profiles                                                            |
| `greedy`, `random`                 | Simple baselines                                                                        |
| `tactical:name=value,name=value`   | Tactical with settings changed (`domain/ai/settings/`); an unknown setting is an error  |

A misspelled name (`tactcal`) is **not** an error: it plays `tactical` and logs a warning.

## REST API

The app must be running. The examples use:

```bash
BASE=http://localhost:8080
DECK_A=fda97a96-2453-441e-9ae9-15e335d4e2d5   # Seraphina
DECK_B=fed5e902-5b3b-4ce5-9bdd-42ae1c0f55c9   # P. Crowe
DECK_C=895ac75a-c839-4c5a-bc5d-fc991c59437f
```

Add `| jq` to any of them for readable output. Invalid input answers `400` with `{"error": "..."}`.

| Method and path                                   | Purpose                                  |
|---------------------------------------------------|------------------------------------------|
| `POST /api/decks/import/{uuid}`                   | Import from the Master Vault             |
| `GET /api/decks`                                  | List and filter decks                    |
| `GET /api/decks/{uuid}`                           | One deck with its cards                  |
| `POST /api/decks/{uuid}/rate`                     | Rate a deck against its set and `all`    |
| `GET /api/simulate/{deckA}/{deckB}`               | One match                                |
| `POST /api/simulate/batch`                        | A list of matches in one call            |
| `POST /api/mass-simulations`                      | Start a two-deck batch                   |
| `POST /api/mass-simulations/multi`                | Start a round robin                      |
| `GET /api/mass-simulations`                       | List batches                             |
| `GET /api/mass-simulations/{uuid}`                | One batch with its results               |
| `GET /api/mass-simulations/{uuid}/matches`        | Its matches                              |
| `GET /api/mass-simulations/{uuid}/matches/{id}/logs` | One match's log                       |
| `GET /api/mass-simulations/{uuid}/ratings`        | Round-robin ratings                      |
| `POST /api/mass-simulations/{uuid}/tier-validation` | Compare ratings with hand tiers        |
| `DELETE /api/mass-simulations/{uuid}`             | Delete a batch                           |
| `POST /api/ladder/rerun`                          | Run a pool's ladder and wait             |
| `GET /api/pools/{key}`                            | A pool's decks                           |
| `POST /api/pools/{key}/decks`                     | Add a deck (creates the pool)            |
| `DELETE /api/pools/{key}/decks/{deckUuid}`        | Remove a deck                            |
| `DELETE /api/pools/{key}`                         | Delete a pool and its rating history     |
| `POST /api/pools/{key}/ratings/{deckUuid}`        | Rate a deck against a pool               |
| `GET /api/pools/{key}/ratings/{deckUuid}`         | Its stored ratings                       |
| `POST /api/positions/record`                      | Record decisions for screening           |
| `POST /api/positions/{name}/screen`               | Screen AI changes on them                |

### Decks

**Import** from the Master Vault:

```bash
curl -X POST "$BASE/api/decks/import/$DECK_A"
```

**List**, with optional filters `name` (substring, any case), `house` and `expansion` (341 CotA, 435 AoA, 452 WC):

```bash
curl "$BASE/api/decks"
curl "$BASE/api/decks?name=ulysses"
curl "$BASE/api/decks?house=Dis&expansion=341"
```

**One deck** (`404` if it is not imported):

```bash
curl "$BASE/api/decks/$DECK_A"
```

**Rate** a deck against its set's pool and `all`. Query: `matchesPerPairing` (30), `baseSeed` (0), `ai` (`tactical`),
`addToPool` (`false`). Imports the deck if needed. A score is empty when no stored ladder covers that pool.

```bash
curl -X POST "$BASE/api/decks/$DECK_A/rate"
curl -X POST "$BASE/api/decks/$DECK_A/rate?matchesPerPairing=10&addToPool=false"
```

### Single matches

**One match.** Query: `seed` (current time), `aiA`, `aiB`. The answer is a summary; with the header `X-Debug: true` it is
the full game state with the log and fidelity data.

```bash
curl "$BASE/api/simulate/$DECK_A/$DECK_B?seed=42"
curl "$BASE/api/simulate/$DECK_A/$DECK_B?seed=42&aiA=tactical&aiB=greedy"
curl -H "X-Debug: true" "$BASE/api/simulate/$DECK_A/$DECK_B?seed=42"
curl -s -H "X-Debug: true" "$BASE/api/simulate/$DECK_A/$DECK_B?seed=42" | jq -r '.gameState.log[].message'
```

**Many matches in one call**, up to 2000, answered in request order. `seed` is required per match; `aiA` and `aiB` are
optional; `concurrency` defaults to one per CPU. One failing match fails the whole call.

```bash
curl -X POST "$BASE/api/simulate/batch" -H "Content-Type: application/json" -d '{
  "matches": [
    {"deckA": "'$DECK_A'", "deckB": "'$DECK_B'", "seed": 1},
    {"deckA": "'$DECK_B'", "deckB": "'$DECK_A'", "seed": 2, "aiA": "tactical:gangKill=false"}
  ]
}'
```

### Batches

**Two-deck batch.** Answers `202` at once with the batch's `uuid`; it runs in the background. Required: `deckUuidA`,
`deckUuidB`, `matchCount`. Optional: `aiA`, `aiB`, `recordLogs` (`true`), `baseSeed` (current time).

```bash
BATCH=$(curl -s -X POST "$BASE/api/mass-simulations" -H "Content-Type: application/json" -d '{
  "deckUuidA": "'$DECK_A'",
  "deckUuidB": "'$DECK_B'",
  "matchCount": 100,
  "baseSeed": 12345
}' | jq -r .uuid)
echo "$BATCH"
```

**Round robin.** Required: `deckUuids`. Optional: `matchesPerPairing` (10), `ai`, `seatAlternation` (`true`), `baseSeed`
(0), `concurrency`. The header `X-Debug: true` stores every match log.

```bash
LADDER=$(curl -s -X POST "$BASE/api/mass-simulations/multi" -H "Content-Type: application/json" -d '{
  "deckUuids": ["'$DECK_A'", "'$DECK_B'", "'$DECK_C'"],
  "matchesPerPairing": 10,
  "baseSeed": 12345
}' | jq -r .uuid)
echo "$LADDER"
```

**List and read** them. `status` is `PENDING`, `RUNNING`, `COMPLETED` or `FAILED`; one batch also carries per-card
fidelity (`fidelity.cards`).

```bash
curl "$BASE/api/mass-simulations"
curl "$BASE/api/mass-simulations/$BATCH"
curl "$BASE/api/mass-simulations/$BATCH/matches"
curl "$BASE/api/mass-simulations/$BATCH/matches/1/logs"
```

**Ratings** of a finished round robin: Aember Score with its 95% interval, wins, losses, strength of schedule.

```bash
curl "$BASE/api/mass-simulations/$LADDER/ratings"
```

**Tier validation**: rank correlation between the ratings and your tiers (higher is better; at least 3 decks).

```bash
curl -X POST "$BASE/api/mass-simulations/$LADDER/tier-validation" -H "Content-Type: application/json" -d '{
  "tiers": {"'$DECK_A'": 6, "'$DECK_B'": 4, "'$DECK_C'": 2}
}'
```

**Delete** a finished batch and its files (`204`):

```bash
curl -X DELETE "$BASE/api/mass-simulations/$BATCH"
```

### Ladder rerun

Runs a round robin over a pool and **waits** for it, then answers with the ratings, the comparison with the previous
ladder of the same pool and settings, and the tier validation. Every field is optional. Only one at a time (`409`).

| Field               | Default                                  |
|---------------------|------------------------------------------|
| `pool`              | `cota` (also `aoa`, `wc`, `all`)         |
| `matchesPerPairing` | 30                                       |
| `baseSeed`          | 12345                                    |
| `ai`                | `tactical`                               |
| `seatAlternation`   | `true`                                   |
| `concurrency`       | one per CPU                              |
| `tiers`             | none: a `{deckUuid: tier}` map           |
| `tiersFile`         | `docs/deck-pool/<pool>-tiers.json`       |
| `timeoutSeconds`    | 1800                                     |

```bash
curl -X POST "$BASE/api/ladder/rerun"
curl -X POST "$BASE/api/ladder/rerun" -H "Content-Type: application/json" -d '{"pool": "aoa"}'
curl -X POST "$BASE/api/ladder/rerun" -H "Content-Type: application/json" \
  -d '{"pool": "wc", "matchesPerPairing": 5, "baseSeed": 7}'
```

### Deck pools

`cota`, `aoa` and `wc` are created from `<pool>-pool.txt` when first read. `all` is their union and cannot be changed.
Any other name creates a pool of your own. The examples use a throwaway one:

```bash
curl -X POST "$BASE/api/pools/my-pool/decks" -H "Content-Type: application/json" -d '{"deckUuid": "'$DECK_A'"}'
curl -X POST "$BASE/api/pools/my-pool/decks" -H "Content-Type: application/json" -d '{"deckUuid": "'$DECK_B'"}'
curl -X POST "$BASE/api/pools/my-pool/decks" -H "Content-Type: application/json" -d '{"deckUuid": "'$DECK_C'"}'
curl "$BASE/api/pools/my-pool"
curl "$BASE/api/pools/cota"
```

**Rate one deck against a pool** (answers when done) and read its history. Query: `matchesPerPairing` (10), `baseSeed`
(0), `ai`, `concurrency`.

```bash
curl -X POST "$BASE/api/pools/my-pool/ratings/$DECK_A?matchesPerPairing=20&baseSeed=1"
curl "$BASE/api/pools/my-pool/ratings/$DECK_A"
```

**Remove** a deck, or the whole pool with its rating history:

```bash
curl -X DELETE "$BASE/api/pools/my-pool/decks/$DECK_C"
curl -X DELETE "$BASE/api/pools/my-pool"
```

### Stored positions

**Record** decisions from real matches and label every legal option by rollouts (slow: 4,000 take about 10 minutes).
Fields: `name` (required; letters, digits, `-`, `_`), `pool` (`all`), `positions` (1000), `rollouts` (200), `seed` (1),
`kind` (`house` or `main`), `perMatch` (2).

```bash
curl -X POST "$BASE/api/positions/record" -H "Content-Type: application/json" \
  -d '{"name": "house-1", "pool": "cota", "positions": 100, "rollouts": 50, "kind": "house"}'
```

**Screen** AI variants on them. `ai` is a list of `tactical:...` specs; `base` defaults to `tactical`.

```bash
curl -X POST "$BASE/api/positions/house-1/screen" -H "Content-Type: application/json" \
  -d '{"ai": ["tactical:houseReadyCreatureFactor=0.5"]}'
```

## Tools

Python 3 (standard library only) and shell scripts; most need the app running. Those that call it use `BASE_URL`
(default `http://localhost:8080`), except `smoke-test.py` (`--base-url`) and `fidelity-inventory.py` (`--server`).
`python3 tools/<name>.py --help` lists the options of most of them.

The measuring tools add the matches they play to `docs/statistics.json` and `.md`, so those two files change.

### Ladders and their pages

```bash
tools/rerun-ladder.sh | jq                            # run the cota ladder, publish nothing
POOL=all PAIRINGS=30 SEED=12345 AI=tactical tools/rerun-ladder.sh

tools/ladder-publish.sh                               # publish the latest cota ladder (runs one if needed)
tools/ladder-publish.sh "" "" aoa                     # same for another pool
tools/ladder-publish.sh <batch> <previous-batch> wc   # chosen batches
```

Publishing writes `docs/deck-pool/<pool>-ladder.md` and `.html` (plus a stamped copy), a comparison in
`docs/fidelity/`, replaces `baselines/<pool>/` and rotates old files out. Its parts can be run alone:

```bash
python3 tools/ladder-report.py <batch> --tiers docs/deck-pool/cota-tiers.json --out docs/deck-pool/cota-ladder.md
python3 tools/ladder-compare.py <old-batch> <new-batch> --out docs/fidelity/ladder-cota-vs-old.txt
python3 tools/ladder-html.py <batch> [previous-batch] --tiers docs/deck-pool/cota-tiers.json --stamp
python3 tools/ladder-h2h.py <batch> --out docs/deck-pool/cota-head-to-head.md
python3 tools/ladder-baseline.py save <batch> cota     # tracked copy of the pool's last ladder
python3 tools/ladder-baseline.py restore               # copy missing baselines into .simulations/
python3 tools/ladder-rotate.py --dry-run               # old pages and comparisons that would go (--keep N, default 15)
```

`<batch>` is the full batch uuid. `ladder-report.py` defaults to the `cota` tiers and output file: pass `--tiers` and
`--out` for any other pool.

### Looking at decks and games

```bash
python3 tools/deck-cards.py "Seraphina"                          # a deck's cards by house
python3 tools/probe-deck.py Ingrid --matches 60                  # record, amber income, per-card table (the name must match one deck)
python3 tools/probe-deck.py Patricia --vs Galilee --seed 500 --save /tmp/patricia   # one opponent, keep the logs
python3 tools/probe-deck.py "Gold la Magnifique" --card key-charge   # why the AI did what it did with a card
python3 tools/probe-deck.py "Gold la Magnifique" --ai "tactical:conditionalHold=true"
python3 tools/board-presence.py "Quick Syco" --matches 120       # creature lifetimes and removal
python3 tools/board-presence.py --all --matches 40 --by win
python3 tools/play-order-audit.py --matches 600 --pool cota      # cards played in a wasteful order
```

### Testing AI changes

```bash
python3 tools/ai-ab.py --pool all --decks Seraphina --b "tactical:gangKill=false" --games 300
python3 tools/ai-ab.py --pool all --top-burst 200 --games 800 --stop 0.5 --b "tactical:gangKill=false"
python3 tools/ai-ab.py --pool wc --vs-card logos-plant --b "tactical:tags=logos-plant:+AMBER_ENGINE=4"
python3 tools/ai-style.py tactical "tactical:boardControlWeight=0.25"   # does the winner still play like a person?
python3 tools/ai-sweep.py --list                                        # every numeric setting
python3 tools/ai-sweep.py --out docs/fidelity/ai-sweep.tsv --only reapWeight,fightWeight
python3 tools/ai-trace.py record before                                 # before a refactor
python3 tools/ai-trace.py compare before                                # after it (restart the app in between)
python3 tools/positions.py record house-1 --positions 2000 --rollouts 200
python3 tools/positions.py screen house-1 --b "tactical:houseReadyCreatureFactor=0.5" --show
```

In `ai-ab.py` output, B is the `--b` variant. How to run a sweep: [`ai-sweep.md`](ai-sweep.md).

### Cards and new sets

These read the keyteki checkout (`~/work/keyteki`).

```bash
python3 tools/fidelity-inventory.py --set wc --server http://localhost:8080   # rewrite a set's inventory CSV
python3 tools/fidelity-inventory.py --set aoa --check-drift                   # has keyteki changed?
node tools/port-keyteki-specs.mjs --set aoa <Card.spec.js>                    # Kotlin test skeleton from a spec
node tools/generate-card-db.mjs --set WC                                      # docs/07-card-database
python3 tools/generate-core-cards.py --out /tmp/CoreSetDslCards.kt            # Core only; without --out it overwrites
```

New sets are written by hand, not generated (`AGENTS.md`, "Importing Cards from a New Set").

### Checks and housekeeping

```bash
python3 tools/smoke-test.py                              # ~30 checks on a running app, cleans up after itself
python3 tools/smoke-test.py --skip-ladder --keep
python3 tools/sim_stats.py                               # re-render docs/statistics.md
python3 tools/sim_stats.py facts <multi-deck-batch>      # recompute its curious facts
python3 tools/clean-simulations.py --dry-run --keep 5    # what ./gradlew cleanSimulations runs
```

`matchup_discounts.py`, `ratings_io.py` and `sim_results_io.py` are libraries the other scripts import. Discounts are
edited by hand in `docs/deck-pool/matchup-discounts.json`.
