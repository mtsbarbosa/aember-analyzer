# Plan: split TacticalAI into small, testable parts

Written against commit `b6391d1` (anomaly-fix batches 58-59). If the AI files have moved on since, re-read them first.

## Context
`domain/ai/TacticalAI.kt` is 1,504 lines. It holds house choice, every action scorer, all card-specific heuristics, the
resolver choice hooks, turn-order rules, regex card-text parsing and log formatting. `scorePlayCard` alone is ~230
lines: a base value plus 31 adjustments in one expression, then an Alpha/Omega correction on top. `houseSituation`,
`scoreForecastFight` and `scoreDiscard` are similar. Each anomaly-fix batch and each AoA AI step adds to it.

Goal: small pure functions plus focused classes, with **no behavior change at all** (same decisions, bit-identical
ladder), committed step by step.

`AISettings` was also at the JVM limit (156 fields, 255 parameter slots: the next setting would not compile).
It is now grouped under `domain/ai/settings/` (`core`, `house`, `wipes`, `keys`, `combat`, `picks`, `cards`); field
names are unchanged and `withOverrides` keys stay flat.

Decisions already made: commit after each verified step; all switched-off experiments are kept. The fight-timing
batch that had to be finished first is committed, so the tree is ready. Do not run the refactor in parallel with
AoA Phase D AI work: both rewrite the same file.

## Target structure (all in `domain/`, framework-free)

`TacticalAI` stays where it is, with the same constructor, as the implementation of the `AIPlayer` port: it wires the
parts, delegates, and writes the decision log (~150 lines). Callers (`SimulationService.createAI`, tests) do not change.

```
domain/ai/TacticalAI.kt            facade: AIPlayer delegation + logging
domain/ai/AiKnowledge.kt           tag data (situational + AoA situational, play-timing, damage-combo, burst), loaded once
domain/ai/tactical/
  ScoredAction.kt, AiContext.kt    ScoredAction, format(); library + settings + knowledge + situational
  CardTraits.kt                    pure: card text / keyword / effect tree queries (no GameState)
  ScoringFormulas.kt               pure: numbers in, score out
  TurnOrderPolicy.kt               Alpha/Omega: the Alpha score correction and the "Omega goes last" selection
  house/HouseScorer.kt             base score + one function per situation term (key, deny, steal, threat, dead)
  play/PlayCardScorer.kt           base value + ordered list of PlayRule
  play/PlayRule.kt                 fun interface PlayRule { fun evaluate(play: PlayContext): Adjustment? }
  play/WipeRules.kt, KeyCheatRules.kt, AmberRules.kt, SynergyRules.kt, TargetRules.kt, TimingRules.kt,
       CardSpecificRules.kt
  DiscardScorer.kt                 ordered keep-value rules
  use/ReapScorer.kt, FightScorer.kt, FightForecaster.kt, AbilityScorer.kt (creature "Action:" + artifacts)
  choices/CardChoices.kt           arise house, archive card/pickup, copy, discard return, beneath
  choices/BoardChoices.kt          shuffle targets, archive from play
  valuation/CardPlayValuation.kt, ShuffleValuation.kt, AriseValuation.kt, DamageComboPlanner.kt
```

The valuations exist because both a scorer and a choice hook need them (e.g. `ariseWorth` serves the play score and
`chooseArchiveCard`). `FightScorer` and an `ActionGenerator` are injected into the fight-timing rule,
`DamageComboPlanner` into play, reap and discard. Rough limits: functions ≤ 40 lines, files ≤ 250.

### Pure functions to extract
- **CardTraits**: `hasKeyword(cardId, keyword)`, `hasPlayEffect` (also replaces the duplicate regex in
  `creatureReplayValue`), `leaveStealTax`, `isHighValueCreature`, `isProtectorCard`, `keepOwnInHand` worth,
  `symbolAmberDenial`, steal-all-but amount, reap-upgrade test, `selfAmberCost`, the purge effect search,
  `opensReapSteal`, shuffle / Arise / fight-enabling effect checks. One `playEffect(id)`, `actionEffect(id, ability)`
  and `flatten(effect)` replace the repeated `as? DslCardScript` casts and `Sequence` unwrapping.
- **ScoringFormulas**: forge urgency, halving swing, Jammer timing, ready-count, reap-steal, Grommid timing, shuffle
  adjustment, combo net, preferred placement index, upgrade survival score, amber swing and action value,
  opponent-amber and removal-target penalties.
- **Wipe verdict**: the ~35-line unworthy / favor / loss block becomes `judgeWipe(inputs): WipeVerdict`.
- **Omega selection**: the reorder inside `chooseMainPhaseAction` becomes `pickBest(scored, endsStep)`.
- **Pointless use**: `isPointlessUse(effect, ownCreatures, enemyCreatures)`.
- Delete the pass-through wrappers `evaluateCreatureThreat` / `evaluateAmberControlThreat`.
- `PlayerState` helper for "hand cards whose `effectiveHouse` is X" (repeated 4 times).

### PlayRule contract
```
plain = rules.fold(base) { s, r -> s + delta } * playCardWeight
score = turnOrder.alphaAdjust(game, cardId, plain, wasted)
```
- Rules are listed in **exactly the order of today's sum**, penalties as negative deltas. That keeps floating-point
  results bit-identical.
- `Adjustment(delta, note, wastesCard)`. Today `wasted` is read from five terms: opponent-amber, removal, conditional
  and wipe penalties when positive, and `ownOnly`. Those rules set `wastesCard`; no other rule does.
- The Alpha correction is not a rule: it runs after the weight and can replace the score outright.
- Each rule owns its settings switch and rationale note; shared values (`cheatNeed`, `playEffect`) are read lazily from
  `PlayContext`. Adding a heuristic then means adding one rule to the list.

## Rules for the move
- Code is moved, not improved. Keep iteration order, which `game.opponent()` vs `game.opponent(player)` is used, and
  printed house vs `effectiveHouse` as they are today.
- No new settings and no changed defaults.

## Steps (one commit each)
0. Add `tools/ai-trace.py`, record the baseline (below), and rerun the `all` ladder. It should match `aa197c49`; that
   is the reference. **Done**: reference ladder `f11b8d34`.
0b. Group `AISettings` by topic. **Done.**
1. `CardTraits`, `ScoringFormulas`, wipe verdict, with unit tests. `KeyCheatAITest` calls the pure
   `opponentAmberEffectPenalty` instead of the `ai.` method.
2. `AiKnowledge` (today every `TacticalAI`, two per match, reloads the tag files). `aoaWipes` keeps deciding whether
   the AoA tags are merged in.
3. Valuations and choice hooks.
4. Fight, reap and ability scorers.
5. `HouseScorer` (compute each house's score and situation once; today both run twice).
6. `DiscardScorer`.
7. `TurnOrderPolicy`.
8. `PlayCardScorer` + rules. Keep the rationale segment order here, so logs still match byte for byte.
9. Split `SituationalValuation` (346 lines, five unrelated jobs) into wipe, key-cheat / conditional and threat
   valuations.
10. Let rationale notes follow rule order (log text only; re-record the trace, ladder unchanged). Update `AGENTS.md`
    (Key Files, Architecture, "add an AI rule" note).

## Verification
- **Decision trace** (`tools/ai-trace.py record|compare <label>`, stdlib only, app running): a fixed set of verbose
  matches over the cota and aoa pools, including cota-vs-aoa pairs, via `GET /api/simulate/...` with `X-Debug: true`;
  store one SHA-256 of the log messages per match under `.simulations/ai-trace/`. Run it for the default profile,
  `aggressive`, `economic`, and `tactical:` overrides, one set with every flag-off experiment on and one with the main
  default switches off (`fightForecast`, `houseSituational`, `situationalValuation`, `alphaOmegaOrder`, `aoaWipes`,
  `fightTiming`), so branches the default ladder never reaches are covered. `compare` prints the first differing line.
- Every step: `./gradlew test`, restart `./gradlew bootRun` (Postgres up), `ai-trace.py compare baseline` with 0
  differences.
- After steps 8 and 10: `POOL=all tools/rerun-ladder.sh`, compared with `tools/ladder-compare.py` against the step 0
  ladder: max |Δ| 0.0, same draws and average rounds. No ladder publish or anomaly-table row, since nothing changes.
- Watch the ladder wall time: the rule list and context objects must not slow simulation noticeably.

## Found while reading, not fixed here (separate batches, each needs its own A/B)
- Several heuristics, including the Alpha/Omega one, use the card's printed house where the house choice uses
  `effectiveHouse`, so they misjudge maverick cards.
- Some choice hooks take a `player` but call wipe valuation that reads the active player.
- `forecastFight` duplicates the damage rules of `ActionExecutor.fight` and can drift from them.
