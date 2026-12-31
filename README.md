# aember-analyzer

A Kotlin + Spring Boot + PostgreSQL service that imports **KeyForge** decks, simulates AI-vs-AI
matches and rates deck performance. It covers *Call of the Archons*, *Age of Ascension* and *Worlds Collide*.

Card data and reference behaviour come from the neighbouring **keyteki** repository
(`~/work/keyteki`); the rules knowledge base is in `docs/`.

This file covers setup and everyday use. [`AGENTS.md`](AGENTS.md) holds the full reference:
current state, REST API, architecture, card DSL, fidelity system and tests.

**Every command with examples**, including a `curl` for each REST route, is in [`docs/commands.md`](docs/commands.md).

## Prerequisites

- JDK 21
- Podman (with `podman-compose`) or Docker with compose support
- A keyteki checkout; its `master-vault-data` path is set in `src/main/resources/application.yml`
  (`keyteki.data.path`)

## Quick start

```bash
podman-compose up -d      # or: docker compose up -d
./gradlew bootRun         # http://localhost:8080
```

PostgreSQL listens on `localhost:54320` (user, password and database: `aember`). Flyway runs the
migrations, and catalog cards that are missing are seeded at start.

```bash
./gradlew test            # uses an embedded PostgreSQL, no container needed
./gradlew build           # compile, test, package
```

## Common tasks

Import a deck, from the Master Vault or from a local JSON file:

```bash
curl -X POST http://localhost:8080/api/decks/import/<master-vault-uuid>
./gradlew bootRun --args "import-deck-file src/test/resources/decks/cota-deck.json"
```

Simulate one match (add `-H "X-Debug: true"` for the full log):

```bash
curl "http://localhost:8080/api/simulate/<deck-a>/<deck-b>?seed=42"
```

Rerun the ladder over the `cota` pool and write the standings (app running):

```bash
tools/rerun-ladder.sh | jq
python3 tools/ladder-report.py <batch-uuid> --tiers docs/deck-pool/cota-tiers.json \
  --out docs/deck-pool/cota-ladder.md
python3 tools/ladder-html.py <batch-uuid> --tiers docs/deck-pool/cota-tiers.json \
  --out docs/deck-pool/cota-ladder.html   # interactive analysis page (data embedded,
                                          # shared ladder.css / ladder.js written next to it)
```

Or publish all of it, plus a comparison with the previous ladder, in one step: `tools/ladder-publish.sh "" "" cota`.
Publishing keeps a small tracked copy of the pool's ladder in `baselines/`, so another machine can compare against it
after a pull.

Rating a single new deck is described in [`docs/testing-a-new-deck.md`](docs/testing-a-new-deck.md).

Free disk space used by old batches in `.simulations/`:

```bash
./gradlew cleanSimulations -PsimDryRun=true   # preview
./gradlew cleanSimulations                    # keeps the newest 5 (-PsimKeep=N to change)
```

Deleted batches can no longer be compared against, except each pool's last published ladder (tracked in `baselines/`).
Pools, AI traces and stored positions are kept.

Compare two AI settings on the same games (app running), stopping once the answer is clear:

```bash
python3 tools/ai-ab.py --pool all --top-burst 200 --games 800 --stop 0.5 --b "tactical:gangKill=false"
```

To look for better values of all numeric AI settings, see [`docs/ai-sweep.md`](docs/ai-sweep.md).

Stored positions for repeatable scenarios are recorded and screened with `tools/positions.py` (`--help`).

## Where things are

| Path                                              | Contents                                                                             |
|---------------------------------------------------|--------------------------------------------------------------------------------------|
| `src/main/kotlin/com/aember/analyzer/`            | Application (hexagonal layout: `domain`, `application`, `infrastructure`, `adapter`) |
| `tools/`                                          | Ladder, probe, A/B, card generator and smoke-test scripts                            |
| `docs/deck-pool/`                                 | Pool tracker, tier labels, ladder standings                                          |
| `docs/fidelity/`                                  | Card inventory, ladder comparisons, investigations                                   |
| `docs/01-…` to `docs/07-…`, `docs/decision-tree/` | KeyForge rules, sets, card database, early AI design notes                           |

## Troubleshooting

- **`FATAL: role "aember" does not exist`**: the database volume was created with another
  configuration. `podman-compose down -v && podman-compose up -d` recreates it and **deletes the
  imported decks**.
- **`Expansion 341 is not supported`**: the catalog is empty. Check `keyteki.data.path` and restart
  the app. For other expansion numbers the set is not supported (341, 435, 452 and 453 are).

## License

Private research codebase; license terms to be decided.
