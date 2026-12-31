# Age of Ascension: engine mechanics

All 204 new AoA cards are hand-written in `domain/engine/cards/AoaCards*.kt` (helpers in `AoaSupport.kt`). The 166 reprints reuse their Core scripts.

## Added for AoA

| Area           | What                                                                                                                                                                                     | Where                                     |
|----------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------|
| Card hooks     | forge forbidden, host/neighbor destroyed, host fight, conditional poison, enters-ready grants, armor prevented, enemy-targeting upgrades, pays from supply, fight damage, play condition | `CardScript`, `dsl/ScriptHooks.kt`        |
| Restrictions   | creatures must fight, opponent cannot reap, fight only / attacked only from flank, cannot use while                                                                                      | `UseRestriction.kt`                       |
| Static effects | right/left of source, all other with trait, conditional effects                                                                                                                          | `StaticEffect.kt`, `EffectRegistry.kt`    |
| Turn state     | off-house allowances, fight-only house, usable artifacts, reap ban, elusive and blanked creatures, bonus damage and armor, ready after fight                                             | `PlayerState`, `InPlayCard`, `TurnPhases` |
| Events         | `TurnStarted`, `CreatureUsed`                                                                                                                                                            | `GameEvent.kt`                            |
| Rules          | deploy at any position, upgrades on enemy creatures, blanked text (`CardLibrary.scriptOf`), Alpha also applies to cards played by effects, Replicator reap depth capped at 3             | `ActionGenerator`, `ActionExecutor`       |

## Partial cards

None among the 204 new cards. `quantum-fingertrap` and `song-of-spring` make a fixed choice (a taunt creature pushed to
a flank; Untamed creatures from the discard pile only); tests can choose otherwise through `GameState.cardChooser`.

## Known minor deviations

- Bellowing Patrizate triggers after the play effect.
- Little Niff steals when the fight is declared.
- Guard Disguise can be activated, and wasted, while the opponent has more than 3 amber.
- Might Makes Right destroys where keyteki sacrifices.

## Audit of the pool cards (2026-12-13)

The 140 new AoA cards in the `aoa` pool were read against their keyteki implementations (the other 64 were not). Fixed: `skullion` and `life-for-a-life` skipped the victim's "Destroyed:" ability; `soulkeeper` could pick an already dying creature. `AoaCardAuditTest` covers these and Neffru.

Creatures that die in a fight are destroyed before Fight abilities resolve, as in keyteki (batch 73).

Smaller deviations seen and left:

- `director-of-zyx` reshuffles the discard pile when the deck is empty.
- `sir-marrows` captures 1A from the pool after a reap, whatever happened to the reaped amber.
- `fila-the-researcher` also triggers on a neighbor put into play without being played.

## Core bugs found while adding AoA

Owner and opponent direction (destroyed, bounced and archived cards going to the wrong player; "your opponent" resolved against the active player) is fixed: batch 55 in `anomaly-fix-log.md`.

## Verification

- `AoaMechanicsTest` covers the mechanics with 25 scenarios; most of the 204 cards have no test of their own.
- `AoaRandomMatchTest` plays random AoA decks (crash and negative-amber check only).
- keyteki specs are ported in `engine/aoa/AoaParity*Test`; 194 of the new cards are in `verified-cards.txt`.

## Audit of the AoA-only cards outside the pool (2026-12-13)

The 64 new AoA cards that no `aoa` pool deck holds, read against keyteki (read-through, no per-card tests).

- Fixed: `might-makes-right` sacrificed creatures while forging was forbidden (test in `AoaCardAuditTest`).
- Minor, left: `anahita-the-trader` picks the artifact to give away almost blindly (an exhausted one first);
  `extinction` on a traitless creature destroys it (card text; keyteki
  destroys nothing).
