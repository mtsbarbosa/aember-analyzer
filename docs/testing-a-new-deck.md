# Testing a New Deck's Rating

How to measure how a single deck performs in this simulator. Decks of *Call of the Archons*, *Age of Ascension* and
*Worlds Collide* can be rated.

## Prerequisites

- Postgres up (`podman-compose up -d`) and the app running (`./gradlew bootRun`); the CLI command below boots its own
  context instead.
- The Master Vault UUID of the deck.

## Rate it

One call imports the deck if it is missing, plays it against its set's pool and against `all` (every pool together),
and lists its cards that the engine does not implement in full:

```bash
curl -X POST "http://localhost:8080/api/decks/<master-vault-uuid>/rate"
# or
./gradlew bootRun --args="rate-deck <master-vault-uuid>"
```

Query parameters: `matchesPerPairing` (default 30), `baseSeed` (default 0), `ai` (default `tactical`), `addToPool`
(default `false`; the CLI takes a match count and `--add-to-pool`). Master Vault rate-limits imports: after an HTTP 429
wait a minute and retry.

The report has a `set` score and an `all` score. They have different medians, so compare decks of different sets only on
`all`. A score is missing when no stored ladder covers exactly that pool; `notes` says which ladder to run
(`POOL=<pool> tools/rerun-ladder.sh`).

## Before trusting the number

- **`cardsNotFull`**: a deck whose key cards are not implemented gets a meaningless rating. This has been the main
  source of differences from the SAS / AERC tiers.
- **Read a match or two** with the verbose log (AGENTS.md, "How to Analyze a Gameplay Log"):

  ```bash
  curl -s -H "X-Debug: true" "http://localhost:8080/api/simulate/<new-deck-uuid>/<pool-deck-uuid>?seed=42"
  ```

  `tools/probe-deck.py "<name>"` summarizes many matches: record, amber income by source and per-card figures.
- **The AI is part of the measurement.** Some decks are played far below what a good player gets out of them
  (`fidelity/wimmer-vs-boxmon-report.md`).

## Reading the fields

| Field                                | Meaning                                                                                                                                 |
|--------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------|
| `aemberScore`                        | `50 + 12.5·ln(r/r_median)`: 50 is the pool median; about 1 point per 2pp win-rate edge against an equal deck (2 points subtle, 5 clear) |
| `aemberScoreLow` / `aemberScoreHigh` | 95% bootstrap interval on the score                                                                                                     |
| `percentile`                         | Rank within the pool                                                                                                                    |
| `winRate`                            | Raw win rate over the matches just played; it depends on who the opponents are                                                          |
| `timeouts`                           | Games that hit the round limit, counted as draws; many of them compress differences                                                     |
| `anchorBatchUuid`                    | The ladder the score was computed against                                                                                               |

Aember Scores from ladders over different pool compositions are not comparable: the median is the anchor, and adding or
removing decks moves it.

## Adding the deck to the published ladder

Add it to the pool (`addToPool=true`, or `POST /api/pools/<pool>/decks`), add its UUID to `<pool>-pool.txt` and its tier
to `deck-pool/<pool>-tiers.json`, then rerun that ladder and `all` (`tools/rerun-ladder.sh`, `tools/ladder-publish.sh`;
AGENTS.md, "Workflow for one change"). For a new pool composition there is no earlier ladder to compare with:
`tools/ladder-publish.sh` then publishes without a comparison and replaces the tracked baseline in `baselines/<pool>/`.
