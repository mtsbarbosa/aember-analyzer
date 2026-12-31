# Simulation storage (journal layout)

Adopted 2026-12-20, after `.simulations/` reached 6.9 GB with the `all` pool at 115 decks.
Written down before MM/DT so the growth stays bounded as pools multiply.

## Layout per batch

```text
{batch}/batch.json
{batch}/ratings.json
{batch}/fidelity-cards.json
{batch}/matches.jsonl.gz   one minified JSON object per match, streamed while the batch runs
{batch}/logs.jsonl.gz      verbose logs, only when recordLogs=true
```

- Match lines carry `id, seed, winnerIndex, endCause, turns, rounds, fidelityScore,
  statistics[2], deckUuidA/B` — but **no `batchUuid`** (it is the directory name; for
  two-deck batches the deck uuids are null and `batch.json` carries them).
- Lines are appended under a per-batch lock (`FileSystemMassSimulationRepository`), so
  concurrent matches stay line-atomic. A torn trailing line (crash mid-append) is
  skipped on read; a batch that died before completion keeps a plain
  `matches.jsonl`/`logs.jsonl`, which readers accept too.
- At completion (`MassSimulationService`) the journals are recompressed in place to
  `.gz` (`finalizeBatchArtifacts`, idempotent). The port gained that method.
- Readers take `.gz` → plain `.jsonl` → legacy `matches/<id>.../result.json`
  (batches predating 2026-12-20; still readable, not written any more).
- The legacy layout's cost was the point: one directory inode + one 4 KB-allocated
  file per ~0.8 KB match = ~8 KB on disk for 0.8 KB of data. The journal + gzip is
  ~20× better: an `all` ladder went 1.6 GB → 8.5 MB (payload), the whole
  `.simulations/` 6.9 GB → 50 MB.

## Reading results (Python)

`tools/sim_results_io.py` — `iter_results(batch, root)` / `count_results`. Use it
instead of globbing `matches/*/result.json`; it already handles all three layouts and
torn lines. Consumers: `ladder-h2h.py`, `ladder-html.py`, `sim_stats.py`
(`tools/tests/test_sim_results_io.py` and `test_ladder_h2h.py` cover the reader against all layouts).

## Maintenance

- The one-time legacy → journal conversion was run on 2026-12-20 over all 23 batches
  (0.88 GB payload → 0.05 GB). Its tool is removed; it is in git history if old batches turn up.
- The keep-5-per-pool retention of `clean-simulations.py` now costs ~10 MB per `all`
  ladder instead of 1.6 GB, so it does not need a size-based variant. It never deletes a
  `RUNNING`/`PENDING` batch (2026-12-20 fix: it once deleted a live `all` ladder, the app
  kept writing into the rmtree, and the run aborted); deletion also tolerates a writer
  racing the walk. Two levers
  remain if space ever matters again: `-PsimKeep=N`, and deleting bit-identical rerun
  ladders by hand (batches 90–96 re-ran `all` four times with identical/near-identical
  ratings; the duplicates were deleted, the current reference `d57f8c9f` kept).
- A future safeguard if pool growth resumes: skip persisting a rerun ladder whose
  ratings compare bit-identical to the previous batch of the same pool/config
  (LadderService already computes the comparison; the batch is only confirmation).

## Tracked baselines

`baselines/<pool>/` (tracked) holds a trimmed copy of each pool's latest published ladder, about 120 KB for
all four (`tools/ladder-baseline.py`). A batch restored from it has no match results or fidelity report: it can
be compared against, not published, and `cleanSimulations` removes it (the next publish restores it).

## Stored positions

`.simulations/positions/<name>.jsonl.gz` (`tools/positions.py`): one decision a line with its state and labels, about
2 KB compressed each (4,000 positions are 7.5 MB). `clean-simulations.py` leaves the folder alone.

## Growth estimate with new sets

Ladder matches are quadratic in pool size (n·(n−1)/2 × pairings): 115 decks ≈ 197k
matches ≈ 8.5 MB; MM at ~30 more decks ≈ 310k matches ≈ 13 MB; keep-5 over `all` plus
one ladder per set stays under ~200 MB. Verbose logs (`recordLogs=true`) are the only
unbounded part — probe runs keep their own copies under `--save` anyway.
