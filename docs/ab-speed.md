# A/B testing speed

State on 2026-12-14, on a 16-thread machine. Ideas are numbered as first discussed.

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
| 4 | Stop an A/B early | **Next** | largest remaining, not measured | `tools/ai-ab.py` only. Run in chunks; stop on a clear gain, a clear loss, or an effect smaller than a chosen margin. Stricter limits per look, so a full-length run ends slightly wider. Opt-in; fixed size stays the default |
| 3 | Skip rationale text when nobody reads it | Later | about 5% | The remaining regex time is `String.format` in `format()`. `ai-trace` and the probe tools read these lines, so only skip them for non-verbose matches |
| 8 | Do not run two A/Bs at once | Habit | - | Sessions share the same cores; an IDE indexing takes about two of them |
| 2 | Cache card and script lookups, recompute static effects only on board changes | Not recommended | small | A stale cache would change game results |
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
