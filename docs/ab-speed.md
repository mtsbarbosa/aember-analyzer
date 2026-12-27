# A/B testing speed

State on 2026-12-14, on a 16-thread machine; current figures are in "Results (2026-12-26)" at the end. Ideas are numbered as first discussed.

## Where it stands

| Workload: `ai-ab.py`, 4 decks x 2000 games, one variant (16,000 matches) | Time |
|---|---|
| Before | about 14.1 s |
| After idea 1 | about 9.6 s (about 1,700 matches/s) |

| Share of server CPU samples | Before | After |
|---|---|---|
| Regular expressions | 34% | 5% |
| Case conversion | 6% | 1.5% |
| Mulligan evaluator | 37% | 12% |

Garbage collection was about 1% of the time, and the Python client about half a core.

## Improvements

| # | Idea | Status | Expected gain | Notes |
|---|---|---|---|---|
| 1 | Analyse card text once | **Done** | about 1.5x (measured) | Card text is now read once, into `catalog/card-tags.txt`; the mulligan evaluator also remembers card values. `ai-trace`: 0 of 1725 matches differ |
| 4 | Stop an A/B early | **Done** (2026-12-26, `--stop`) | 4 to 8 times for clear results (measured) | `tools/ai-ab.py` only. Eight looks with stricter limits, so a full-length run ends slightly wider. Opt-in; fixed size stays the default |
| 3 | Skip rationale text when nobody reads it | **Done** another way (2026-12-26) | 13% (measured) | The text is still written; `format()` no longer goes through `String.format` |
| 8 | Do not run two A/Bs at once | Habit | - | Sessions share the same cores; an IDE indexing takes about two of them |
| 2 | Cache card and script lookups, recompute static effects only on board changes | Lookups **done** (2026-12-26) | 21% (measured) | Recomputing only on board changes is still not recommended: a stale cache would change game results |
| 5 | Separate random streams per player and purpose | Not recommended | unknown | Narrower intervals, but every reference ladder changes |
| 6 | Cache results across runs | Not recommended | about 1 minute over all recorded A/Bs | See below |
| 7 | One request per batch | Not recommended | small, not measured | |

## Idea 6: result cache

Counted from 52 A/B commands in the session transcripts (381,780 matches): about 25% repeated the seed and settings of
an earlier run with no app restart in between. This is rough: 23 commands with shell variables were skipped, and restarts
were guessed from the commands. At 1,700 matches/s the whole history is under 4 minutes of simulation.

If matches get much slower again, or large baselines are rerun often:

- one SQLite file directly in `.simulations/` (`cleanSimulations` deletes unknown folders there, not files);
- key: build fingerprint, both decks, seed, both AI specs; value: winner and rounds;
- the running server reports the fingerprint (hash of compiled code, AI data files and card catalog). A key that misses a
  change would silently compare old baseline results with new variant results.

## How it was measured

- Benchmark: `tools/ai-ab.py --decks Torsen,Franca,Gideon,Ingrid --games 2000 --b "tactical:gangKill=false"`, repeated
  with a warm app. The first run after a start is slower.
- Profile: `jcmd <pid> JFR.configure stackdepth=1024`, then `JFR.start settings=profile`. Read stacks with the
  `jdk.jfr.consumer.RecordingFile` API: `jfr print` shows only the top five frames.
- Behaviour check: `tools/ai-trace.py record <label>`, restart, `compare <label>`.

## Profile and list of 2026-12-26

The profile and estimates as they were before the work; what each item gave is under "Results".

In-process, 30 decks, 16 threads: about 1,900 matches/s; one thread 224/s (4.5 ms a match, 125 decisions). Share of
CPU samples: AI scoring 48%, static effect recalculation 18%, `String.format` 11%, legal actions 9%, event bus 5%,
rest 10%. Cuts across those areas: mulligan evaluation 16% of a match, `CardLibrary.cardData` 15% (string hashing and
map lookups are 31% of self time). GC is negligible.

| # | Improvement | Helps | Expected | Same results? |
|---|---|---|---|---|
| A1 | Build log and rationale text only when someone reads it | all | up to 11% | yes |
| A2 | Look each card up once per deck (house, tags, script) instead of by id string each time | all | 10-20%, a guess | yes |
| A3 | Mulligan: share card values across matches (now one cache per match); later cache the deck's expected hand | all | up to 10-15% | values yes, expected hand no |
| A4 | Skip static effect recalculation when nothing in play has one | all | up to 18% | must be shown with `ai-trace` |
| B1 | Stop an A/B early (idea 4) | A/B, sweeps | largest for clear results | - |
| B2 | Position library: saved game states, labelled once by rollouts or from human logs; a change is screened by agreement, winners confirmed by A/B | AI work | screening in seconds | - |
| B3 | Play only decks a change can touch, chosen automatically | A/B | depends on the card | yes |
| C1 | Rollouts: do not run the AI over the replayed prefix | search | about 25% | yes |
| C2 | Rollouts: copy the game state instead of replaying from the seed | search | about 2x | must be shown |
| C3 | Rollouts: stop after N turns and estimate the winner (needs an evaluator) | search | several times | no |

C2 is blocked by `TurnScopedReaction` (its `check` and `fire` are closures that may hold cards of the old state) and by
`GameEngine.runMatch`, which cannot resume mid-turn. B2 needs a state format that survives AI and engine changes: a
seed and decision number stops replaying as soon as behaviour changes.

## Results (2026-12-26, batches 147 and 148)

Matches, measured in-process over the same 30 decks; the hash of every log line of 4,000 matches never changed.

| Step | 1 thread | 16 threads |
|---|---|---|
| before | 249/s | 1,950/s |
| A1 numbers formatted without `String.format` | 284 | 2,218 |
| A2 script, keyword name and deck house looked up once | 346 | 2,679 |
| A3 mulligan sample hands scored from cards looked up once | 378 | 2,916 |
| A4 aura handling without throwaway lists | 404 | 3,140 |

- A3: caching the expected hand per deck was left out, as it changes borderline mulligans.
- A4: recalculation is not skipped altogether; only its copying is.
- B1 `ai-ab.py --stop`: three known variants settled after 11,500 to 23,000 of 92,000 games, with the same verdict as
  the full runs; all three together took 36 s, one full variant 89 s.
- B2 stored positions: states read back exactly (4,000 of 4,000 decisions, house and main phase). Screening takes
  seconds but does **not** predict A/B results, per position against whole-game win rate:

  | Setting | 4,000 positions | A/B, 92,000 games |
  |---|---|---|
  | `houseReadyCreatureFactor=0.75` | -0.37 ±0.20 | -6.19 ±0.32 |
  | `houseReadyCreatureFactor=0.5` | -0.06 ±0.14 | -1.51 ±0.26 |
  | `houseHandCreatureFactor=1.4` | -0.07 ±0.16 | -1.69 ±0.23 |
  | `houseReadyCreatureFactor=0.1` | +0.05 ±0.17 | -1.32 ±0.25 |
  | `houseArtifactFactor=1.0` | -0.01 ±0.09 | -0.83 ±0.16 |
  | `houseHandCreatureFactor=1.0` | +0.05 ±0.11 | -0.74 ±0.18 |

  Positions differ a lot from each other, so only far more of them would help; more rollouts would not.
- B3 `ai-ab.py --touched`: `houseFlowersWeight=0` changes 4 of 115 decks and settled in 15 s. A setting that matters
  less than once in the pilot's games per deck is missed.
- C1 and C2, seconds to label 400 positions with 100 rollouts an option (labels identical at every step):

  | | house | main |
  |---|---|---|
  | AI asked again during the replay | 46 | 136 |
  | decisions and mulligans replayed | 35 | 100 |
  | state copied (`GameEngine.resume`) | 29 | 82 |

  The estimate for C2 was 2x; replaying without the AI was already cheap, and a state decodes in 90 µs.
- C3, measured and not built. Win estimator: logistic regression on 600,000 turn starts (calls 69.5% of winners).
  1,000 house positions against full rollouts at 600 an option:

  | Rollouts | Seconds | Correlation | Same best option | Value lost by its pick |
  |---|---|---|---|---|
  | full, 200 | 133 | 0.965 | 82% | 0.35 |
  | full, 100 | 66 | 0.941 | 77% | 0.69 |
  | cut after 5 rounds, 200 | 90 | 0.954 | 84% | 0.23 |
  | cut after 3 rounds, 200 | 58 | 0.903 | 80% | 0.43 |
  | cut after 2 rounds, 200 | 41 | 0.801 | 73% | 0.84 |
  | cut after 1 round, 200 | 23 | 0.628 | 59% | 1.90 |

  The error of short rollouts is a bias: 600 of 2 rounds are no better than 200. Worth building only if a search is
  used in play, and the estimator would need retraining when the AI changes. The experiment is
  `.simulations/rollout/TmpHorizonTest.kt` (not in the repository).

## Batch endpoint (2026-12-27)

The tooling profile of 2026-12-27 (`/tmp/opencode/profile`, JFR over the benchmark above) found the server only
2–4 of 16 cores busy at 1,060 matches/s while the in-process rate was 3,120: the per-match HTTP round trip
(~1 ms of client Python under the GIL, ~1–2 ms of Tomcat/Spring) was the ceiling, not the simulation. More client
threads or processes did not fix it (measured: 16 threads 2,019/s raw, two processes 2,246/s, 24 threads flat).

`POST /api/simulate/batch` (batch 150) runs a list of matches inside the app on virtual threads and returns their
summaries in order; `ai-ab.py` sends chunks of 500. Same seeds and AI specs give the same results through either
transport (`SimulationBatchWebTest` asserts it; checked live too).

| Path | 16,000-match benchmark | Rate |
|---|---|---|
| one GET per match, before | 15.1 s | 1,060/s |
| `POST /api/simulate/batch`, after | 5.8 s | **2,760/s** |
| in-process benchmark (no HTTP) | — | 3,120/s |

`probe-deck.py` and `play-order-audit.py` still drive per-match requests (open: route them through the batch too;
`play-order-audit` needs verbose logs, which the batch summary does not carry).

## Key-cost cache (2026-12-27, batch 151)

The tooling profile above still had `ForgeRules.keyCost` at ~8% of compute: the AI re-derived the modifier
(a walk over every card in play, plus a script lookup each) for every candidate action, and `sources()`
allocated a fresh list each time. The modifier is now cached on the player and invalidated where the engine
settles state: `EffectRegistry.recalculate` (the fixpoint after every action), `TurnPhases.endMainPhase`
(per-turn resets), the two leave-play funnels (`emitLeavePlay` in ActionExecutor, `announceLeftPlay` in the
resolver), every `EventBus.emit` (reactions can change anything a predicate or dynamic amount reads) and the
start of every `TacticalAI.choose` (the decision boundary). `ForgeRules.keyCost` computes on demand once per
settlement and reads the cache afterwards.

Two lessons from the verification, both caught by `ai-trace` against a recorded baseline of 2,645 matches:

- A first version also ran the state-check settlement after turn-phase events (`TurnStarted`, `KeyForged`,
  `TurnEnded`). That is a real behaviour change — creatures that used to linger until the next action now
  die at the phase boundary — 37 of 2,645 traced matches chose differently. It was reverted; the lethal-at-
  phase-boundary question is its own fidelity topic, not part of a speed batch.
- The cache without the `EventBus.emit` and decision-boundary clears drifted in 24 matches (a `KeyForged`
  reaction — Vineapple Tree removing its growth counters — changed a dynamic modifier between the forge
  read and the house decision). With all invalidation points: **0 of 2,645 differ**.

| Metric | Before | After |
|---|---|---|
| 16,000-match benchmark | 5.8 s (2,760/s) | **5.09 s (3,142/s)** — above the 3,120/s in-process ceiling measured before |
| `keyCostModifier` share of compute samples | ~8% (with its `scriptOf` lookups) | ~2.9% (the once-per-decision recompute) |
| Ladders | — | identical to batch 150 (all movers ±0.0, ranks equal) |

Tests: `KeyCostCacheTest` (4: per-player cache, recalculate clear, `endMainPhase` clear, per-player
independence). Three tests that mutate state directly and then read the cost carry the suite's existing
"direct removal + re-evaluation" idiom now (Titan Mechanic flank, Angwish damage, Grump Buggy counts).
Next hotspot by the same profile: `CardLibrary.scriptOf` (~14% self) — the instance-level lookup item.
