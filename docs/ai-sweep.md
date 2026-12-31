# Sweeping the AI settings

A sweep tries every numeric `AISettings` value lower and higher and measures which changes win more games. Use it after
a batch of AI or engine work: values tuned earlier may no longer be the best ones. It finds candidates only. A value is
adopted after it holds on new games **and** the AI does not start playing less like a person because of it.

## Before you start

- App running (`podman start aember-postgres`, `./gradlew bootRun`), built from the code you want to measure. Do not
  restart it on changed code during a run.
- Run one measurement at a time; they share the cores. Load changes the speed, not the results.
- A full sweep of the `all` pool (115 decks) took under an hour on 16 threads, the confirmation run about another hour.

## 1. Screen

```bash
python3 tools/ai-sweep.py --list                                   # settings and the values each would get
python3 tools/ai-sweep.py --out docs/fidelity/ai-sweep-<date>.tsv  # all of them
python3 tools/ai-sweep.py --out FILE --only reapWeight,fightWeight # a few
```

Decimal settings get half and double their default (shares and factors stop at 1), whole numbers one step down and up.
Settings are read from `domain/ai/settings/*.kt`, so new ones are picked up without editing the tool. Switches (`true`
/ `false`) are not swept.

An interrupted run goes on where it stopped: settings already in `--out` are skipped. Use a new file for a new sweep,
or nothing runs.

Each row of the file is one variant:

| Column | Meaning |
|---|---|
| `decks` | decks in which the value changed at least one game in a 20-game pilot; only these are measured |
| `paired_games` | games compared, each played with the default and with the value |
| `diff_pct`, `ci_pct` | change in win rate in points, **averaged over those decks**, and its 95% interval. Over the whole pool it is `diff_pct x decks / 115` |
| `verdict` | `gain`, `loss`, `no effect beyond margin` (nothing as large as `--stop` 0.5 points), `undecided at full length`, `changes no game` |

The target deck plays the value against the default AI. `changes no game` usually means the setting belongs to cards
the pool does not hold or to a rule that is switched off; a rule used less than once in 20 games is missed too.

## 2. Confirm

```bash
python3 tools/ai-sweep.py --confirm docs/fidelity/ai-sweep-<date>.tsv --out docs/fidelity/ai-sweep-<date>-confirm.tsv
```

Reruns every `gain` row with other seeds, twice the games and no early stop. Needed because a sweep tries hundreds of
variants: about one in forty that does nothing still shows up as a gain. Drop every row that is not `gain` here.

## 3. Measure the winners together

Settings were tried one at a time and some share decks, so gains do not add up. Play all the survivors at once on seeds
not used yet, without `--stop` and `--touched`, so the figure is over every deck:

```bash
python3 tools/ai-ab.py --pool all --top-burst 999 --games 1600 --seed 900000 --b "tactical:a=1,b=2"
```

(`--top-burst 999` is how `ai-ab.py` takes the whole pool.) Read the per-deck lines too: no deck should lose beyond
its interval.

## 4. Check how it plays

A value can win more AI-against-AI games by playing worse in a way the other AI does not punish. Check before adopting:

```bash
python3 tools/ai-style.py tactical "tactical:a=1,b=2"                 # reaps, fights, plays, discards, fights/reap
python3 tools/ai-style.py --card key-charge tactical "tactical:a=1"   # plays and discards of a card the value touches
python3 tools/ai-style.py --wipes tactical "tactical:a=1"             # wipes that do not hit the enemy harder
./gradlew test                                                        # after changing the defaults
```

- **Fights per reap.** People fought far more than the AI does in the logged games (0.73 against 0.43 in batch 138).
  A value that lowers it moves the sim away from real play, whatever it wins.
- **Cards the value touches.** For each winner, find the rule that reads it and count that card's plays and discards.
  Compare with the owner's rules (keep Mimicry, keep Key Charge, wipe only when it pays) and with the logs.
- **Tests.** A failing behaviour test is a finding, not a stale expectation, until shown otherwise: several pin "do not
  play this card for nothing".

## 5. Adopt

Change the defaults in `domain/ai/settings/*.kt`, then follow the anomaly-fix workflow in `AGENTS.md`: tests, ladders,
table row (including the values that were left out and why), commit when asked. Keep both `.tsv` files with the row.

To look further in one direction (a winner was the outermost value tried), use `ai-ab.py` with several `--b` values.

## Runs

**2026-12-26, on the batch 148 code:** 294 variants of 147 settings (the two hand / ready creature factors, swept just before
in batch 146, were left out). 175 no effect, 52 changed no game, 47 losses, 1 undecided, 19 gains; all 19 held in the
confirmation run and were worth +1.40 ±0.13 together. The main weights (reap, fight, play card) lose 3 to 4 points
when halved or doubled. Left out for how they play:

| Value | What it did |
|---|---|
| `boardControlWeight` 0.25 | fights per reap 0.48 -> 0.40 |
| `keyCheatHoldWindow` 3 | Key Charge discarded more |
| `mimicryMinValue` 0.4, `mimicryKeep` 0.1 | Mimicry discarded more |
| `halvingMinSwing` 1 | 23% of Effervescent Principle plays into a bank no bigger (4% before) |
| `wipeWastePenalty` 0.25 | wipes not hitting the enemy harder 7.2% -> 11.5% |
| `fightTimingWastePenalty` 0.5 | Follow the Leader and the like played with no fight after 53% of the time (8% before) |
| `reapStealWastePenalty` 0.5 | Dimension Door played with no reap after 74% of the time (20% before) |
| `pickOffHouseFactor` 0.2 | failed a pick test; its gain was tiny |

Adopted (batch 149): `houseStealWeight` 0.6, `actionDenyShare` 1.0, `seedWaitMargin` 0.6, `halvingBonusPerPoint` 0.6,
`selfAmberCostPerAmber` 0.15, `infurnaceThreatWeight` 0.25, `grommidDiscardPenalty` 2.0, `grommidMinMars` 3,
`creatureTriggerBonus` 0.6, `readyCountWastePenalty` 2.0: +0.36 ±0.05 on new seeds, no deck down.
