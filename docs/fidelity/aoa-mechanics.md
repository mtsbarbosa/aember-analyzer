# Age of Ascension: engine mechanics

All 204 new AoA cards are hand-written in `domain/engine/cards/AoaCards*.kt` (helpers in `AoaSupport.kt`). The 166 reprints reuse their Core scripts.

## Added for AoA

| Area | What | Where |
|---|---|---|
| Card hooks | forge forbidden, host/neighbor destroyed, host fight, conditional poison, enters-ready grants, armor prevented, enemy-targeting upgrades, pays from supply, fight damage, play condition | `CardScript`, `dsl/ScriptHooks.kt` |
| Restrictions | creatures must fight, opponent cannot reap, fight only / attacked only from flank, cannot use while | `UseRestriction.kt` |
| Static effects | right/left of source, all other with trait, conditional effects | `StaticEffect.kt`, `EffectRegistry.kt` |
| Turn state | off-house allowances, fight-only house, usable artifacts, reap ban, elusive and blanked creatures, bonus damage and armor, ready after fight | `PlayerState`, `InPlayCard`, `TurnPhases` |
| Events | `TurnStarted`, `CreatureUsed` | `GameEvent.kt` |
| Rules | deploy at any position, upgrades on enemy creatures, blanked text (`CardLibrary.scriptOf`), Alpha also applies to cards played by effects, Replicator reap depth capped at 3 | `ActionGenerator`, `ActionExecutor` |

## Partial cards

`quantum-fingertrap` (AI only pushes a taunt creature to a flank), `murkens` (the played card goes to the player's discard, not the owner's), `song-of-spring` (only picks creatures from the discard).

## Known minor deviations

- Bellowing Patrizate triggers after the play effect.
- Little Niff steals when the fight is declared.
- Guard Disguise can be activated, and wasted, while the opponent has more than 3 amber.
- Might Makes Right destroys where keyteki sacrifices.

## Core bugs found while adding AoA

Owner and opponent direction (destroyed, bounced and archived cards going to the wrong player; "your opponent" resolved against the active player) is fixed: AGENTS.md anomaly-fix batch 55.

## Verification

- `AoaMechanicsTest` covers the mechanics with 25 scenarios; most of the 204 cards have no test of their own.
- `AoaRandomMatchTest` plays random AoA decks (crash and negative-amber check only).
- No AoA keyteki specs are ported yet, so no AoA card is in `verified-cards.txt`.
