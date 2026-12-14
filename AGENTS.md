# Agent Handoff — aember-analyzer

Last updated: 2026-12-13

## Start here

Read this section first. The rest of the file is reference and history; where they disagree, this section wins.

### State (2026-12-13)

- Branch `feature/fidelity-deck-audits`. Check `git status` for uncommitted work.
- Pool `cota`: 52 decks (`cota-pool.txt` seed, tiers in `docs/deck-pool/cota-tiers.json`, tracker `docs/deck-pool/cota.md`). The live pool is `.simulations/pools/cota.json` (gitignored).
- Reference ladder: `7536ccbc` (52 decks, 39,780 matches, seed 12345, 30 per pairing, 0 failures/draws; tier Spearman 0.671 / agreement 78.5%). Standings: `docs/deck-pool/cota-ladder.md`. It is not comparable with earlier ladders, which used 42 decks.
- Latest anomaly-fix batch: 62 (table below).
- Age of Ascension (`AOA_PLAN.md`): catalog, import and all 204 new cards are in (hand-written, `cards/AoaCards*.kt`; mechanics and known gaps in `docs/fidelity/aoa-mechanics.md`). Tests pass; adding AoA left the CotA ladder bit-identical (`59ca7cb3`, before batch 55). Still open: card-level tests and keyteki specs, AI coverage (Phase D), pools and ladders (Phase E), rate-a-deck (Phase F). The `aoa` pool (23 decks, `aoa-pool.txt`, tiers and tracker in `docs/deck-pool/`) has a first ladder `1c8e1b3a` (standings `aoa-ladder.md`, provisional until Phase D).
- Pools and rating (`AOA_PLAN.md` E and F, done): `all` = derived union of `cota` and `aoa` (75 decks); ladders `aoa` `6a82c62f` (23 decks) and `all` `aa197c49` (83,250 matches, 0 failures; `docs/deck-pool/all-ladder.md`), provisional until Phase D is complete. A pool's score anchors only on a ladder over exactly its decks, so rerun that ladder after changing a pool. `POST /api/decks/{uuid}/rate` scores a deck against its set and against `all`.

- **AI layout changed (2026-12-13, no behaviour change).** `TacticalAI` is now a ~150-line facade over `domain/ai/tactical/`; see "The tactical AI" below before touching AI code. `AISettings` is grouped (`settings.core / house / wipes / keys / combat / picks / cards`, classes in `domain/ai/settings/`) because the flat class had hit the JVM's 255-slot limit; `withOverrides("name=value")` keys stay flat. `SituationalValuation` no longer exists: it is `CreatureValuation`, `WipeValuation`, `KeyCheatValuation` and `ControlCardValuation` in `tactical/valuation/`. Older rows and notes below still use the old names.

### How the owner wants the work done

- Do **not** commit unless explicitly asked.
- The goal is realism and keyteki fidelity. Do not tune or judge a change by agreement with the SAS-based tiers.
- When a human result differs from the sim, rule out engine, card and AI causes against keyteki before putting it down to human play.

### Workflow for one change (an "anomaly-fix batch")

1. Measure first: reproduce or count the behaviour (`tools/probe-deck.py`, `tools/play-order-audit.py`, verbose logs).
2. Check the rule or card text against keyteki (`~/work/keyteki/server`).
3. Fix in a small batch with tests. AI behaviour goes behind an `AISettings` switch.
4. `./gradlew test`. For an AI change, run a paired A/B (`tools/ai-ab.py`).
5. Start the app (`./gradlew bootRun`; `podman start aember-postgres` if needed), run `tools/rerun-ladder.sh`, then publish.
6. Add one row to the anomaly-fix table, before the "Key-cheat hold:" line, including results that were neutral or negative.

Publishing: `tools/ladder-publish.sh` needs a previous ladder over the same pool and settings. Without one (first run after the pool changes) it fails; use `python3 tools/ladder-report.py <batch> --tiers docs/deck-pool/cota-tiers.json --out docs/deck-pool/cota-ladder.md` and check the batch id in the file header. `rerun-ladder.sh` prints a status line before the JSON if stderr is merged into the output.

### Open items

- 10 decks added on 2026-12-13 because they hold cards the earlier pool tracked poorly. Not yet audited. Largest gaps between hand tier and ladder: Franca (S+, #43 of 52), Trapper No Dapker (S, #28), The Braggart that Mortifies Carnivals (C, #52).
- Cards not declared `FULL` in `f93f9250` (not rechecked since): `inka-the-spider`, `spectral-tunneler`, `spangler-box`, `fertility-chant`, `brain-stem-antenna`, `fuzzy-gruen` (all `PARTIAL`; `dust-pixie` is vanilla). Not yet mapped to the new decks.
- `docs/deck-pool/cota-pool-coverage.md` and the "Reference ladder runs" table in `cota.md` do not include the 52-deck pool yet.
- Ideas left open in individual table rows are marked "Not done" or "Open".

### Where the evidence lives

- Human game logs (outside the repo): `~/everlastin_ezra_logs`, `~/torsen_smitheson_logs`, `~/Downloads/keyteki-companion`. Batches 20, 32, 33, 36 and 50 describe what was read from them.
- Investigations: `docs/fidelity/key-cheat-hold-investigation.md`, `docs/fidelity/tmtp-hold-investigation.md`.
- Plans: `PLAN.md` (fidelity), `AOA_PLAN.md` (next set).

## Fidelity Plan Progress (PLAN.md)

- **Phase 0 — done.** `tools/fidelity-inventory.py` (inventory + priority scoring, `docs/fidelity/core-inventory.csv`), verified-fidelity labels (`VerifiedCardRegistry` + `fidelity/verified-cards.txt`, declared vs verified scores in `FidelityReportService`), and batch-level per-card fidelity (`fidelity-cards.json`, `fidelity.cards` section in `GET /api/mass-simulations/{uuid}`).
- **Phase 1 — done.** Scenario test DSL (`src/test/kotlin/.../engine/support/Scenario.kt`), injectable `ScriptedTargetChooser` (ChoiceProvider port), spec porter (`tools/port-keyteki-specs.mjs`), and a 16-test pilot (`CoreParityPilotTest`) covering all portable specs for its 10 cards. The pilot immediately found real bugs in cards we count as done: **Lava Ball's 2D splash damage was missing** (fixed — `DealDamage` now has `splash`; Booby Trap downgraded honestly to PARTIAL), **poison was unimplemented** (fixed — kills damage-surviving victims; Macis Asp kills Dodger), and **a creature destroyed during a fight resolved its own Fight triggers** (fixed — moribund attackers skip `onFight`/`onAfterFight`, matching keyteki's `updateAbilityEvents`).
- **Planner review fixes applied:** registry entries require every portable spec ported (blocked specs documented in `fidelity/verified-cards.txt`, e.g. dodger's Neffru spec needs the AoA card + event bus); porter skeletons compile via `Scenario.player1`/`player2` views and end unfinished tests with `error("TODO")` so they fail loudly; `CardFidelity.verified` removed (registry is the single source of truth); batch aggregation reads level counts directly (no per-play objects); `UNVERIFIED` scores 60 (distinct from PARTIAL 70); `Scenario.play` is strict (fails when the card is not in hand); splash lands on neighbors before the primary target so `lastDamagedTargetId` stays correct.
- **Phase 2.1 — done (persistent / static effects).** `EffectRegistry` (`domain/engine/effects/`) recomputes derived stats from scratch after every action (inside the engine's state-check fixpoint, so aura loss that drops power below damage destroys the creature). `InPlayCard` now keeps `basePower`/`baseArmor`/`baseKeywords` (printed values) next to the effective `power`/`armor`/`keywords`, plus `hostId` for upgrades; power counters raise `basePower` permanently. DSL: `persistent { modifyPower/modifyArmor/addKeyword/modifyKeyCost(...) }` with `CreatureScope` selectors (self, neighbors-of-self, friendly/enemy, flank, house/trait, host-for-upgrades) and dynamic amounts (Yxili Marauder, Mushroom Man). Key-cost modifiers are registry-driven (`ForgeRules` consults `EffectRegistry`; "your opponent" on an upgrade resolves through the host's controller). 16 Core cards implemented (Banner of Battle, King of the Crag, Round Table, Niffle Queen, Grey Monk, Bulwark, Halacor, Staunch Knight, Titan Mechanic, Shoulder Armor, Protect the Weak, Ring of Invisibility, Blood of Titans, Flame-Wreathed, Mushroom Man, Yxili Marauder's aura) + Jammer Pack migrated to the registry (old `opponentKeyCostModifier` hook removed). 20 unit tests in `PersistentEffectsTest`. Use-restriction auras (Tireless Crocag "cannot reap", Grommid "cannot play creatures", Pitlord "must choose Dis", Ember Imp 2-card limit, The Vaultkeeper no-steal) still need Phase 2.2/2.3 work.
- **Phase 2.2 — done first increment (event bus + reactions).** Typed events (`domain/engine/events/`): `CardPlayed`, `CreatureEnteredPlay`, `CreatureReaped`, `FightResolved` (with moribund destroyed flags), `CreatureDestroyed`, `CardLeftPlay`, `KeyForged`; emitted by `ActionExecutor` (play/reap/fight/destroy), `EffectResolver` (return-to-hand, sacrifice), and `TurnPhases` (key forge). Stateless `EventBus` walks cards in play (+ upgrades) and invokes a new `CardScript.onEvent(...)` hook; DSL `reaction(notes, effect, subscription, matches) { game, player, card, event -> ... }`. Destroyed cards cannot react to their own destruction, but their own "Leaves Play:" reactions still fire (Magda the Rat). Turn-scoped subscriptions ("for the remainder of the turn", Looter Goblin / Loot the Bodies) register game-level `TurnScopedReaction`s via `ActivateTurnReaction` so they keep firing after action cards leave play; cleared at end of turn. New effects: `LoseAmberOpponent`, `EventSideGainsAmber`/`EventSideLosesAmber` (owner/controller sides, `EventSubject` for fight participants), `StealFrom`, `ActivateTurnReaction`, `ReadyHost` (host readies + temporary house via `InPlayCard.baseHouse`, restored at turn start). 10 Core cards implemented: Soul Snatcher, Tolas, Pile of Skulls, Krump, Grommid (reaction; "cannot play creatures" restriction still pending), Carlo Phantom, Looter Goblin, Magda the Rat, Brain Stem Antenna, Loot the Bodies — plus Annihilation Ritual (manual script, `purgesDestroyedCreatures()` replacement effect; the old dishonest `reap(GainAmber(1))` Looter and `play(GainAmber(1))` Loot the Bodies were corrected). 13 unit tests in `ReactionsTest`. More reaction cards (Anger-triggered "after you reap" effects, AoA event cards) can now ride the bus.
- **Phase 2.3 — done (use restrictions).** `UseRestriction`/`SelfRestriction` sealed hierarchies (`domain/engine/effects/UseRestriction.kt`) + DSL `restrictions { ... }` builder. Player-level auras are collected by `EffectRegistry.collectUseRestrictions` and enforced in `ActionGenerator` (`CannotPlay` per card type, `PlayLimit` on the opponent's own per-turn play count, `ForcedHouse` filters house choices, `MayPlayHouse` allows a per-turn off-house play counted via `cardsPlayedThisTurnByHouse`) and in `EffectResolver` (`NoSteal` checked against the victim in both `stealAmber` and `stealFrom`, logs "cannot be stolen" and sets `lastStealAmount = 0`). Card-self restrictions surface through `CardScript.selfRestrictions()` (`CannotReap` removes `ReapUse`, `UsableAsActiveHouse` bypasses the house match, `SelfDestruct` runs in the engine's `stateCheck` fixpoint). 6 Core cards implemented: Grommid ("cannot play creatures" + reaction extended to both fight directions and only when Grommid survives, per keyteki), Tireless Crocag (cannot reap + usable as if active house + destroyed while the opponent has no creatures), Pitlord (must choose Dis), Ember Imp (opponent limited to 2 plays/turn), The Vaultkeeper (controller's amber cannot be stolen), Witch of the Wilds (one off-house Untamed play per turn). 23 tests in `UseRestrictionsTest` (12 unit + 11 ported keyteki specs); all 6 ids in `verified-cards.txt` with BLOCKED notes (ward for Grommid/Crocag, Phase Shift for Witch, upgrade/take-control for Crocag). Known keyteki quirk: EmberImp.spec's global play counter is implemented as the opponent's own count (sane reading of the text).
- **Phase 3 batch (a) — first wave done (17 FULL + 1 PARTIAL).** Keyword-only creatures registered FULL (taunt/skirmish/assault/hazardous/poison handled by the keyword engine: Champion Anaphiel, Snufflegator, Macis Asp, Ancient Bear, Briar Grubbling); single-trigger plays (Lupo the Scarred, Mighty Tiger); key-cost auras (Murmook +1, Iron Obelisk +1 per friendly damaged Brobnar via new dynamic key-cost `modifyKeyCostDynamic`); next-turn denials (Foggify reuses `cannotFightNextTurn`, Skippy Timehog new `cannotUseCardsNextTurn` flag stripping ALL creature/artifact uses incl. Omni but not plays/discards, Scrambler Storm new `deniedCardTypeNextTurn` blocking ACTION plays); Doorstep to Heaven (`ReduceAmberTo(6,5)` both players); Timetraveller (`ShuffleSelfIntoDeck` action); Lady Maxena (new `SelfCreature` selector resolving to the source card or an upgrade's host, used for the return-self Action); upgrade keyword grants (Yo Mama Mastery taunt + full-heal play, Way of the Bear assault 2, Way of the Wolf skirmish). Chuff Ape stays **PARTIAL** (taunt + DSL `entersPlayStunned()` done; the Fight/Reap sacrifice-another-and-heal is not implemented). 17 tests in `Phase3BatchATest`. Declared FULL 158 → 175; declared fidelity 86.8% → 88.2%. Ladder: rank corr 0.994 / agreement 97.6% vs the Phase 2.3 ladder; tier validation 0.46 → 0.48 (first gain since Phase 2.2). None of these are in `verified-cards.txt` yet (no ported keyteki specs; they stay FULL-but-UNVERIFIED). **These 18 blocks now live in `dslCardOverrides` (CoreCards.kt).**
- **Phase 3 batch (b) — done (23 FULL).** Repeat-while stealing (Bait and Switch `RepeatWhile`); amber halving (Effervescent Principle `LoseHalfAmber`, both players round down the loss); shuffle-creatures-into-decks (Lost in the Woods `ShuffleCreaturesIntoDeck`, up to 2 friendly + 2 enemy); draw-phase modifiers (Mother +1 own refill, Succubus −1 opponent refill via new `drawRefillBonus`/`drawRefillOpponentPenalty` hooks consumed in `TurnPhases.drawPhase`); play-grants (Soft Landing `NextPlaysEnterReady` flag on `PlayerState`, consumed by creature/artifact plays); turn-scoped damage immunity (Shield of Justice all friendlies, Protectrix healed creature via `GrantDamageImmunity` + `InPlayCard.immuneToDamageThisTurn`, checked in both damage paths, cleared at turn start); fight-time keyword ignores (Niffle Ape `ignoresTauntAndElusiveWhenAttacking` bypasses taunt targeting in `ActionGenerator` and elusive in `ActionExecutor.fight`); reactions (Tunk heals fully after you play another Mars creature via `CreatureEnteredPlay`, Duskrunner upgrade grants its host "Reap: steal 1A" via `CreatureReaped` + hostId); targeting selectors (`NeighborOfSelf` for Sergeant Zakiel, `AnyCreatureExceptLastDamaged` for Twin Bolt Emission / Pawn Sacrifice, `CreatureNotOnFlank` for Booby Trap, `LastHealedTarget`, `Exhaust(count=3)`); heal tracking (`lastHealAmount`/`lastHealedTargetId` + `HealedAtLeast` condition for Vigor; `Heal(fully=true)`); sacrifice targeting (`Sacrifice(selector)` + `SacrificedTarget` condition, Pawn Sacrifice); destroyed-to-deck (Dextre `PutSelfOnTopOfDeck`, library added to the destroy `alreadyMoved` check); pure DSL fixes to FULL (Seeker Needle, Ritual of Balance, Terms of Redress, Fear, Nepenthe Seed — reorder return-before-sacrifice so the greedy pick does not always grab the seed). All target-selection handlers in `EffectResolver` now pass the real source card instead of a dummy (required by `SelfCreature`/`NeighborOfSelf`). 24 tests in `Phase3BatchBTest`. Declared FULL 175 → 198; declared fidelity 88.2% → **92.3%**; no-effect crowd 130 → 118. Ladder: rank corr 0.896 / agreement 87.6% vs the endpoint ladder, avg rounds 11.8 → 13.5, tier validation 0.48 → **0.367 / 64.6%** — the new mechanics genuinely reshuffle deck strength (Bait and Switch steal loops, Lost in the Woods reshuffles, Mother draw engines; Lazzaro +10.6, D. Ewing −7.9), same pattern as the Phase 2.2 dip. Not in `verified-cards.txt` (no ported keyteki specs). **These 23 blocks now live in `dslCardOverrides` too.**
- **Phase 3 batch (b) — audit / cost-direction fix / ablation notes.** `Sacrifice(FriendlyCreature)`, `ShuffleCreaturesIntoDeck` (friendly side) and `Exhaust(count)` pick the **cheapest** friendly creature for costs (`cheapestFirst`: lowest power, then exhausted, then most damaged); ladder-neutral (rank corr 0.999 vs `78b316c7`, agreement 99.3%, tier 0.367 → 0.373). Keyteki-source audit of the four batch-(b) engine cards verified all correct — Bait and Switch steals exactly until the opponent is no longer ahead (5/5 real chains correct), but keyteki gates the play action on the condition, so `playableIf(OpponentHasMoreAmber)` was added (the AI previously wasted the play when ahead in 7/12 audited instances); Lost in the Woods zero-shuffle resolutions were all empty-board plays (legitimate "up to" semantics); Mother/Succubus hand-size signatures match the unit-tested `drawPhase` hooks. Ablation ladder runs (cluster stubbed to NoEffect, tier Spearman vs the SAS labels; reference `fec052e9` with the playableIf fix = 0.374/64.7%): stub bait-and-switch → **1.000 rank corr, tiers identical** (steals are real but almost never flip a match outcome — Lazzaro's rise came from other cards); stub mother+succubus → rank corr **0.981** (biggest rating mover of the audited set), tiers drop to 0.357 (+0.017 contribution when live); stub lost-in-the-woods → rank corr 0.994, tiers drop to **0.315** (+0.059 contribution — the largest single-cluster contributor to tracking the external tiers, refuting the earlier "costly greedy anti-synergy" concern). All three clusters help when live; the gap to 0.48 is genuine reshuffle, not greedy bias. Ablation batches deleted after measurement. Duplicate deterministic run `512e5c6a` (same config/seed) kept on disk but not a reference. CR-review hardening: the remaining `dummySource` uses in `EffectResolver.ready`/`readyAndFight`-adjacent handlers (`TakeControlUntilEndOfTurn`) and `ShuffleCreaturesIntoDeck` now pass the real source card; `RepeatWhile` has a progress guard (breaks when an iteration changes neither amber totals nor creature counts — e.g. a steal blocked by The Vaultkeeper); sacrifice / shuffle-into-deck / put-self-on-deck share one `leavePlay` helper (upgrades fall to their owner's discard, Annihilation Ritual purge replacement applies to discards); `CardScriptRegistrationTest` asserts no `Overridden:` generator stub is left as the registered implementation; 3 regression tests added to `Phase3BatchBTest`.
- **Phase 4 — done (regression guardrails, CR-hardened).** `CoverageRatchetTest` (3 ratchet tests, in `engine/cota/`): (1) the verified-card count must equal the `verifiedMinimum` constant — equality, not a floor, so neither dropping below nor growing past it can be forgotten (bump deliberately); (2) any catalog card with ability text that is **recursively inert** — `NoEffect` triggers, `Sequence(NoEffect, …)` and `Conditional`-with-inert-branches count as inert, which caught 9 more cards whose only content was an `Action("…", NoEffect)` payload — or **unregistered** must be listed in `src/test/resources/fidelity/no-effect-allowlist.txt` (currently 54 inert cards; batch (d) trimmed 36 when implementing them, and the review's recursive check re-added 9); stale entries (card now implemented) fail too; (3) every catalog card has a registered script (this surfaced `virtuous-works`/`dust-pixie`, whose pack text is literally "(Vanilla)" — now registered as VANILLA DSL overrides). Manual `CardScript` objects are exempt. Note: cards with only a *fragment* of the text implemented still pass the inert check — the declared-fidelity levels carry that signal. Spec drift check: `./gradlew specDriftCheck` (or `python3 tools/fidelity-inventory.py --check-drift`) compares the keyteki card-file sources stored in the committed `docs/fidelity/core-inventory.csv` **plus** the pack JSON / `overrides.json` / `.spec.js` digests in `docs/fidelity/keyteki-sources.sha` (written by every inventory run) against the current keyteki checkout and **exits 1** on any change; a missing keyteki checkout fails with a clear message instead of reporting every card as disappeared. Kept out of `check` because CI may not carry keyteki. The "keyword-only text" regex is canonical in `src/test/resources/fidelity/keyword-only.pattern` (read by both the test and the inventory tool; linear `[^()]*` alternation, no nested-quantifier backtracking).
- **Phase 3 batch (d) — done (38 DSL overrides + Valdr manual script).** Artifact economy: `DestroyArtifact`/`ReturnArtifactToHand` + `AnyArtifact` targeting (Gorm of Omm omni, Whispering Reliquary, Grasping Vines), `ArchiveFriendlyCreatureOrArtifact` (Vezyma), `ArtifactUsed` event (Veylan Analyst +1A per own artifact use), and **use/play cost auras** — new `UseRestriction.ArtifactUseCost/ArtifactPlayCost` (Tentacus charges 1A per artifact use incl. Omni, Customs Office 1A per artifact play; the generator suppresses unpayable actions and the executor transfers the amber to the aura controller). Fight-target triggers: `game.currentFightTargetId` transient set around `onBeforeFight` → `DealDamageToFightsNeighbors(3)` (Lord Golgotha) and `StunFightTargetAndNeighbors` (Zorg, also enters stunned). Upgrade-granted reaps ride the Phase 2.2 event bus like Duskrunner: Silent Dagger ("Reap: deal 4D to a flank creature", new `FlankCreature` selector) and Red Planet Ray Gun (`DealDamagePerHouseInPlay`). Damage patterns: Positron Bolt 3/2/1 flank cascade, Guardian Demon heal-up-to-2 → deal-that-amount (`HealThenDamageOther` + `CreatureOtherThanLastHealed`), Qyxxlyx `DealDamageIgnoringArmor` (3D to each Human, new `AnyCreatureWithTrait`), Cooperative Hunting `DealDividedDamage`, Red Hot Armor `StripEnemyArmorAndDamagePerLost` (`InPlayCard.armorStrippedThisTurn`, reset at turn start), EMP Blast `EmpBlastBurst` (stun Mars/Robot-trait, destroy each artifact), Bulleteye, Special Delivery (purge-if-destroyed via `DamageDestroyedTarget` + `Purge(LastDamagedTarget)`), Anomaly Exploiter (new `DamagedCreature` selector). Hand/deck attacks: Deep Probe (greedy house = most enemy creatures in hand → discard each of that house), Sound the Horns (`ScanDeckForHouseCreatureToHand`), Squawker (`ReadyMarsOrStunNonMars`). Forge/amber: Interdimensional Graft (`nextForgeGivesAmberTo` flag consumed in the key phase, cleared unclaimed), Shatter Storm (lose all → opponent loses triple), Blood Money (`PlaceAmberOnEnemyCreature` from the common supply), Mating Season (`ShuffleHouseCreaturesIntoDeck(MARS, amberPerEach=1)`). Turn-scoped may-use: `mayUseHouseThisTurn` (Sigil of Brotherhood — use Sanctum creatures this turn) and `mayUseCardIdsThisTurn` (Combat Pheromones — up to 2 Mars cards), both consumed by the generator. Strange Gizmo (own forge → destroy every creature+artifact, removal is direct because the key phase has no state-check fixpoint), Brain Eater (reaction on `FightResolved` destroyed → draw), Faygin (Urchin from play or discard), Charge (turn-scoped subscription: creatures played this turn deal 2D), Lifeward (`DenyCreaturePlaysNextTurn`), Potion of Invulnerability (turn-scoped damage immunity), Masterplan (`beneathCardIds` on InPlayCard; stacked card is played through the real play path via a new `CardPlayBridge` wired from `GameEngine`/`Scenario` to `ActionExecutor.playCard`; upgrades attach to the strongest creature or stay beneath). **Engine fix found by the Charge test: `CreatureEnteredPlay` was emitted for every played card type (actions/artifacts too) — now creature-only, matching keyteki's onCardPlay.** 33 tests in `Phase3BatchDTest`. Declared FULL 215 → **254**; declared fidelity 93.9% → **96.2%**; no-effect crowd 93 → 54. Ladder (`e30bb33c`, rerun after a crash fix): rank corr 0.966 / agreement 93.1% vs batch (c), avg rounds 13.4, tier validation **0.454 / 67.9%** — highest since Phase 2.2 (biggest movers: Chang −13.4, Public Butcher −6.0, Patricia −5.3 down; Seraphina +3.6, Zeb +3.3 up). The first ladder run (`11184491`) had 233 failed matches — Masterplan's omni crashed when the stacked card was an upgrade (also affected Chaos Portal's deck-top); fixed by attaching upgrades to the strongest creature or leaving them beneath, and the rerun (`e30bb33c`) is clean (0 failures). Not in `verified-cards.txt` (no ported keyteki specs). All new blocks live in `dslCardOverrides` + the generator skip-list; Valdr is a manual `CardScript` using the extended `modifyFightDamage(isAttacker, baseDamage, game, fightTarget)` hook.
- **Phase 3 batch (e) — done (43 DSL overrides + 9 manual scripts; the inert crowd is EMPTY).** Mimicry plays a copy of the opponent's discarded action (direct `onPlay` resolution of the chosen card with a `playCopyDepth` guard — copying a Mimicry recursed to a StackOverflow before the guard); Help from Future Self / Bear Flute search deck+discard by card id (`SearchForCreatureToHand`, `HealOrSearchAncientCreatures`); Mass Abduction archives damaged enemy creatures (`AbductEnemyDamagedCreatures`, `PlayerState.abductedCardIds`; the leave-archives → owner's-hand rule is tracked but dormant — no Core path extracts from archives); Overlord Greking / Stealer of Souls claim the destroyed fight target directly from the moribund board at `FightResolved` time (`ClaimDestroyedFightTarget`); Rocket Boots keys off the new `InPlayCard.usedThisTurn` counter; control effects are manual scripts with `CardLeftPlay(self)` restore — Harland Mindlock (enemy flank creature), Sneklifter (enemy artifact + Shadows house override via `baseHouse`), Collar of Subordination (host); upgrade leave-play now delivers `CardLeftPlay` to the upgrade itself; destruction replacements ride a new `CardScript.onHostWouldBeDestroyed` hook (Armageddon Cloak heals + destroys itself; Phoenix Heart returns the host to hand + 3 damage to the board); The Sting (`StaticBehavior.SkipOwnForgeStep` + `RedirectOpponentForgeAmber`), Pocket Universe / Safe Place (`SpendCapturedAmberOnKeys` — the key phase funds the forge from captured card amber), Restringuntus (`InPlayCard.chosenHouse` + `bansHouseChoice` consumed by the generator's house choices); fight machinery: Gabos Longarms (`fightDamageRedirectId`, excludes the fight target and the source), Evasion Sigil (`FightDeclared` event + `cancelCurrentFight`, discards the attacker's controller's top deck card), Scout (turn-scoped `grantedKeywordsThisTurn` skirmish + real fights via the new `CardPlayBridge.fightWith`), Sniffer (`removedKeywordsThisTurn`), Bigtwig (`SelfRestriction.OnlyFightStunned`); allowances: Follow the Leader / Brothers in Battle (`allMayFightThisTurn` / `mayFightHouseThisTurn`, exhausted creatures included), Horseman of War (`allCreaturesFightOnlyThisTurn` — fight-only use list), Dimension Door (`reapAmberStolenFromOpponent`), Mantle of the Zealot (host `UsableAsActiveHouse` via upgrade scan), Blypyp (`nextCreatureOfHouseEntersReady`); event triggers: TurnEnded (Shaffles, Rogue Ogre), HouseChosen (Jehu), CardDiscarded (Rock Hurling Giant), The Howling Pit reuses the draw-refill hooks (opponent penalty −1 = +1 card); artifact rotation: Swap Widget (`RotateHouseCreatures` through the play bridge), Poltergeist (`UseArtifactAndDestroyIt`), Barehanded, World Tree, Mobius Scroll (`LeaveDestination.ARCHIVES`), Incubation Chamber, Imperial Traitor, Numquid (`RepeatWhile` + `DestroyCreatureNow` immediate removal so the progress guard sees the board change), Replicator (`TriggerOtherCreatureReap`), Deipno Spymaster, Psychic Bug, Sanctum Guardian / Transposition Sandals swaps, Sacrificial Altar (`PurgeFriendlyHumanAndPlayFromDiscard` through the bridge). **The batch-(e) test wave found: `ChangeFightDamageTarget` redirected to the source card itself (excluded now), and Mimicry's infinite copy loop.** 30 tests in `Phase3BatchETest`. Declared FULL 254 → **305**; declared fidelity 96.2% → **96.8%**; no-effect crowd 54 → **0**; the known-gaps allowlist is now empty (keeps working as a guard for future regressions). **Post-review fixes (found by analysing the first batch-(e) ladder `dfcbb73d`, whose odd movers were bugs):** The Sting's manual script had no "Sacrifice The Sting" Action (Kadence could never forge again: −19.0, rank 14 → 42) — it now takes the resolver and declares/resolves the action; and the fight allowances (Follow the Leader / Brothers in Battle / Horseman of War) let *exhausted* creatures fight, whereas keyteki's `canFight` only waives the house requirement (Chang +12.7) — creatures must be ready again. Tests corrected (the Sting tests had placed it as a creature via `inPlay`; exhausted-fight tests replaced with ready/exhausted contrast). **Keyteki-source audit of all 54 batch-(e) cards (after that ladder; fixes not yet re-laddered):** Pocket Universe / Safe Place had no Action to move amber onto the card (now `actionAbilities` + resolve; same class of bug as The Sting); Numquid only destroyed while the opponent *outnumbered* the controller (first destroy is now unconditional, `RepeatWhile` only for repeats); Bigtwig's "stun and exhaust" exhausted a stale `LastDamagedTarget` (new `StunAndExhaust`); Overlord Greking / Stealer of Souls / Brain Eater only fired when attacking (now also when the attacker dies fighting them; `ClaimDestroyedFightTarget` picks the victim by side); Gabos Longarms could redirect onto the player's own strongest creature (enemy-only now); Help from Future Self skipped the discard shuffle when no Timetraveller was found and took every copy (shuffle now unconditional, `maxCards = 1`). Known minor deviations left: Bear Flute heals every Ancient Bear instead of one, Dimension Door's reap-steal bypasses `NoSteal`, Phoenix Heart's 3 damage skips armor/immunity, Numquid's `DestroyCreatureNow` skips Destroyed triggers/ward. 6 regression tests added.
**Phase 3 (a)-(d) scan (text/keyteki spot-check, fixes not yet re-laddered):** `Heal(n, AnyCreature())` healed the highest-power *enemy* creature (the greedy chooser ranks enemies first) — Grey Monk, Vigor and Protectrix (which also shielded it) helped the opponent; `heal` now picks our own most damaged creature and does nothing when none is damaged. Martian Hounds put its counters on an enemy creature (now friendly). Gatekeeper was unplayable below 7 opponent amber (keyteki gates only the capture; now a `Conditional`). Smiling Ruth's control was an end-of-turn rental (keyteki: lasting). Krump / Francus / Mugwump only reacted as attacker (now also when the attacker dies fighting them). Neutron Shark only destroyed one (enemy-first) creature and was declared FULL — it now destroys an enemy and a friendly creature and is **PARTIAL** (artifact options and the Logos repeat missing). Destroying a *friendly* creature as a cost (`Destroy(FriendlyCreature)`: Bouncing Deathquark, Neutron Shark) now gives up the cheapest one instead of the strongest. Gorm of Omm's `DestroyArtifact` is enemy-first. Ladder after this scan (`fd50eede`, diff `docs/fidelity/20261125__00_42_28-ladder-phase3-scan-vs-batche-fixed.txt`): rank corr 0.993 / agreement 97.6% vs `3c22ba56`, 0 failures, avg rounds 13.2, tier validation 0.559 → **0.537 / 72.0%** (within noise); movers match the fixes — Zeb +3.6 and Eraz-Toth +2.9 (Protectrix now shields its own creature, Gatekeeper playable), Galilee el Obtuso −2.9 and Mehitabel −1.9 (Neutron Shark / Bouncing Deathquark now cost a friendly creature). Known and left: Key Charge `playableIf(SelfAmberAtLeast(7))` and Unguarded Camp `playableIf(SelfHasMoreCreatures)` gate plays keyteki does not (AI heuristics that also hide the amber bonus icon), John Smyth's "non-Agent" filter, Bouncing Deathquark's optional repeat.
 Final ladder (`3c22ba56`): rank corr 0.956 / agreement 96.2% vs `dfcbb73d`, avg rounds 13.2, 0 failures, 0 draws, tier validation **0.559 / 72.8%** — the best of the project (previous peak 0.51); Kadence +14.7 (50.5, rank 20), Chang −12.4 (62.9, rank 6). Not in `verified-cards.txt` (no ported keyteki specs).
- **Phase 6a (situational wipe valuation) — implemented, A/B-measured NEGATIVE, reverted to flag-off.** Infrastructure kept behind `AISettings.situationalValuation` (default false): `SituationalValuation` (`domain/ai/SituationalValuation.kt`, owns `creatureWorth`/`amberControlThreat` now shared with `TacticalAI`'s fight scoring), tag file `src/main/resources/ai/situational-cards.txt` (6 WIPE_FULL + 14 WIPE_SOFT play-action wipes; Omni/artifact wipes like key-to-dis are not wired), waste-avoidance in `scorePlayCard` (penalty = max(0, −delta) + 0.5 into an empty enemy board; delta = enemy board worth − own board worth in amber-comparable units) and a keep-value in `scoreDiscard` (wipes are kept over fodder while another card of their house is in hand). 6 tests in `SituationalWipeAITest`. **The A/B ladder runs found a real engine bug first: `CaptureEach.maxTargets` went negative (Unguarded Camp's excess-creature lambda through a `playableIf`-bypassing play path) → `take(-1)` crashed a match in the first 6a batch (`873b0b44`, 1 failure); `coerceAtLeast(0)` fixes it.** Four flag-on variants all measured worse than the eager-wipe baseline: full hold/forced/decay design (`873b0b44`: tier 0.487/69.6%), delta-scaled play score (`bb612fe8`: 0.486/69.5%), decisive-third-key threat + delta-gated keep (`0cef3cb5`: 0.464/68.8%), waste-avoidance + keep-value (`c888b516`: **0.424/66.5%**, diff `docs/fidelity/20261125__02_29_07-ladder-6a-flagon-vs-reference.txt`), waste-avoidance alone (`7af8c9bf`: 0.430/66.8%). The pattern is stable across variants: any restraint on wiping boosts low-tier wipe-heavy decks (Gideon de La Mare up to +9.8, Boxmon +6.3, Ulysses +6.1) and drops S-tier decks (Galilee el Obtuso −4.6, Benedora −3.4), avg rounds 13.2 → 12.7 — in this AI-vs-AI key race, eager board resets track the external SAS labels better than "smart" wipe timing, so per the plan's own criterion (a large global shift means the design is wrong) the flag stays off. Flag-off restores the reference bit-identically (`5eed4343` = `fd50eede`, max |Δ| 0.0, tier 0.537/72.0%). Treat wipe-heavy low-tier decks as a candidate label-staleness cluster (same caveat as the Phase 2.2 dip); do not re-tune the flag against the hand tiers.
- **Wipe-card audit (after Phase 6a) — 12 miscoded cards fixed.** Keyteki-source comparison of the 20 tagged wipes found that the generator dropped the filter of "destroy each *X* creature" and emitted destroy-everything, declared FULL: Save the Pack (damaged), Coward's End (undamaged), The Spirit's Way (power >= 3), Veemos Lightbringer / Perilous Wild (elusive), Guilty Hearts (carries amber), Curiosity (Scientist), plus Hecatomb (Dis + amber per own destroyed), Champion's Challenge (each side keeps its strongest), Dance of Doom (greedy power choice), Begone (destroy Dis when favorable else gain 1A), The Common Cold (optional Mars destroy, taken when favorable) and Piranha Monkeys (hit themselves). New DSL: `CreatureFilter` + `DestroyEach(filter, onlyIfFavorable, elseGainAmber, amberPerDestroyed)`, `DestroyAllButStrongestEachSide`, `DestroyEqualPowerBest`, `DealDamageToEachOther` (`EffectResolverWipes.kt`); blocks in `DslOverridesCombat.kt` + generator skip-list; 10 tests in `WipeFidelityTest`. Known gap: the same generator flaw may affect other "each X" effects outside the wipe family (only Scope.ALL destroy/damage/return/stun/heal/exhaust were scanned) — a text-qualifier lint in `CoverageRatchetTest` is still to do. **6a AI follow-up:** wipes are now classified by what they really hit — `SituationalValuation.wipeImpact` walks the card's play effect and sums worth of the actual victims per side; only Gateway to Dis stays WIPE_FULL (hold/keep-value logic), all filtered wipes are WIPE_SOFT (never held, penalised only for a net own-worth loss; discard keep-value is FULL-only). Ladders (flag still **off** by default): A `40764ba4` (cards fixed, flag off) rank corr 0.976 vs previous, tier 0.515/70.6%, 0 failures; B `08314c7b` (flag on, soft/full logic) rank corr 0.931 vs A, tier 0.438/67.2%, avg rounds 12.8 -> 12.4. B's movers (Gideon +9.4, Boxmon +6.9, Ulysses +5.2, Lazzaro +4.5) all run Gateway to Dis, so the effect is concentrated on how that one card is played, not on soft wipes — same pattern as before the card fixes, so mis-implemented cards were not its cause. **Ablation (flag on, same seed):** waste-avoidance only (`0281e762`, keep-value 0) is bit-for-bit the same ladder as B (rank corr 0.9998) — the discard keep-value does nothing. Gateway-to-Dis-only tags (`99370685`) reproduce most of the movement (vs A: Boxmon +7.1, Ulysses +4.0, Lazzaro +4.9, Galilee -3.0; Gideon only +3.8 — the other +5.6 of his rise comes from soft wipes such as Begone / The Spirit's Way), tier 0.461/68.3%. Conclusion: the lever is the waste penalty on Gateway to Dis (playing it into own-ahead or empty boards wastes the card and eats 3 chains), soft wipes add a smaller second-order effect. **Adopted (owner decision: the tiers are not the project's success metric — realism is):** `situationalValuation` is now **on** by default with `wipeKeepValue = 0.0` (config identical to ablation `0281e762`, the new reference ladder); the keep-value path stays available behind the setting. (new `AISettings.wipeWasteAvoidance` ablation switch, default true); `QualifierLintTest` (new) flags FULL DSL cards whose text qualifies an "each creature" set while the effect uses an unfiltered `Scope.ALL` selector (4 reviewed exceptions).
- **Gateway decision review (realism check, verbose logs).** The tactical AI now prints `wipe[creatures own=N enemy=M, hitsEnemy=x hitsOwn=y]` in the rationale of every tagged wipe play. Over 60 Gateway-deck matches the first (penalty-only) version still played Gateway 70 times, 20 of them into an empty or own-ahead board — the penalty was too small to beat the flat discard score, so it played a 3-chain wipe that cost more than it took. Fix: a wipe that does not pay for itself is worth less than discarding — a full wipe must net more than `AISettings.wipeFullMinDelta` (0.3, its chain cost), a soft wipe must not only hurt our own board. Re-run on the same seeds: 41 Gateway plays, all favorable. **Chang follow-up:** Chang (no Gateway, +5.4 vs the Gateway-only ablation) owns three soft wipes; in 40 verbose matches Coward's End was still played into own-ahead boards 19 times (e.g. hitsEnemy 0.2 vs hitsOwn 1.3, chosen over discarding) because the soft "unworthy" rule only fired when the enemy lost nothing. Fixed: a soft wipe must take out more enemy worth than own worth, and the penalty removes only the card's *effect* value (ACTION: 1.0) so amber icons and creature bodies (Poison Wave's pip, Earthshaker's body) still count. Re-run: Coward's End 18/18 favorable plays. Reference ladder `68d1a329` (0 failures, 0 draws, avg rounds 12.3, rank corr 0.994 vs `63b07cf4`; Chang 65.3 vs 61.1 flag-off — a genuine gain from its own wipes being played well; Gideon +12 / Boxmon +9 vs flag-off from Gateway + soft-wipe discipline). Earthshaker (a creature) is still played as a body 28 times with own-worth >= enemy worth, penalised only by the net loss; revisit if that looks wrong in logs. Open question: Gateway is discarded as the leftover card after the useful plays (about as often as it is played); that is defensible cycling but a human may keep it for a worse board — keep-value (`wipeKeepValue`) is the lever if that should change. Tier agreement is deliberately not a criterion (see project memory). **Favorable-wipe bonus:** a verbose check of 40 Gateway-deck matches found 5 discards on boards where Gateway would have won (a favorable wipe earned no bonus, so filler plays outranked it and it was left over). `scorePlayCard` now subtracts `favor = min(wipeFavorCap 1.5, net * wipeFavorBonus 0.4)` for wipes that pay for themselves (net = delta for full wipes, enemy minus own worth for soft); discard rationales of tagged wipes now log the board too. Same-seed re-check: Gateway plays 31 -> 49, favorable discards 5 -> 0. Ladder `87a740b5` (0 failures, 0 draws, avg rounds 12.4, rank corr 0.991 vs `68d1a329`, max mover |2.3|). Earthshaker (power 7, survives its own wipe) reviewed: 15/30 plays kill more enemy worth, 10 kill nothing, 5 net-lose own worth but keep a 7-power body — left as is.
- **Phase 5 — ladder measured after each phase.** Each run in this table used the 42-deck pool of the time, 30 matches/pairing, seed 12345, tactical AI.

  | Ladder run                                        | Batch                                                                                                                                                                                                                                                                                                                                                            | Rank corr. vs prev. | Pairwise agr. | Tier Spearman | Tier agreement |
  |---------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------:|--------------:|--------------:|---------------:|
  | Baseline                                          | `083dc1b0`                                                                                                                                                                                                                                                                                                                                                       |                   — |             — |          0.44 |          67.5% |
  | After Phase 1 (`fad7c062`)                        | splash, poison, moribund triggers                                                                                                                                                                                                                                                                                                                                |                0.98 |         95.7% |          0.50 |          69.3% |
  | After Phase 2.1 (`e72fcf30`)                      | EffectRegistry auras (16 cards)                                                                                                                                                                                                                                                                                                                                  |                0.99 |         96.7% |          0.51 |          69.6% |
  | After Phase 2.2 (`21137849`)                      | event bus + 10 reaction cards                                                                                                                                                                                                                                                                                                                                    |                0.97 |         94.7% |          0.45 |          67.9% |
  | After Phase 2.2 fixes (`928c859e`)                | Biomatrix archive path, event delivery, ForgeKey emit, BSA house reset                                                                                                                                                                                                                                                                                           |                1.00 |          100% |          0.45 |          67.9% |
  | After Phase 2.3 (`c4f549b3`)                      | use-restriction auras (6 cards)                                                                                                                                                                                                                                                                                                                                  |               0.988 |         96.2% |          0.46 |          68.1% |
  | After Phase 2.3 CR fixes (`0be038e2`)             | Vaultkeeper blocks hand-moved amber (Too Much to Protect), Pitlord never leaves a player houseless                                                                                                                                                                                                                                                               |                1.00 |          100% |          0.46 |          68.1% |
  | After Phase 3 batch (a) (`c8bcab7f`)              | 18 simple cards (denials, key-cost, clamp, upgrades)                                                                                                                                                                                                                                                                                                             |               0.994 |         97.6% |          0.48 |          68.8% |
  | After Phase 3 (a) hygiene fixes (`c094c703`)      | shared endMainPhase, return/shuffle by controller + upgrades to discard                                                                                                                                                                                                                                                                                          |                1.00 |         99.9% |          0.48 |          68.9% |
  | Ladder-endpoint CR fixes (`d0238530`)             | config-matched comparison, tier-error surfacing, 409 guard (endpoint change only)                                                                                                                                                                                                                                                                                |                1.00 |          100% |          0.48 |          68.9% |
  | After Phase 3 batch (b) (`78b316c7`)              | 23 cards: RepeatWhile / LoseHalfAmber / shuffle-creatures / draw-phase modifiers / play-grants / damage immunity / ignore-taunt-elusive / Tunk+Duskrunner reactions / targeting selectors                                                                                                                                                                        |               0.896 |         87.6% |          0.37 |          64.6% |
  | After Phase 3 (b) cost-direction fix (`b3218876`) | sacrifice/shuffle-away/exhaust now pick the cheapest friendly (`EffectResolver.cheapestFirst`); ladder-neutral                                                                                                                                                                                                                                                   |               0.999 |         99.3% |         0.373 |              — |
  | Phase 3.5 audit fix (`fec052e9`)                  | Bait and Switch `playableIf(OpponentHasMoreAmber)` (keyteki gates the play); ladder-neutral                                                                                                                                                                                                                                                                      |                1.00 |         99.9% |         0.374 |              — |
  | Override-list refactor (`03ea7290`)               | all hand-edited DSL blocks moved to `dslCardOverrides` (CoreCards.kt) + generator skip-list; regen now byte-identical — Known Gap #12 retired; ladder-neutral                                                                                                                                                                                                    |                1.00 |          100% |         0.374 |              — |
  | Phase 3 batch (c) (`d5aecfb9`) | capture/power-counter mechanics + 17 cards (Hypnotic Command fix, Phase Shift, Arise!, Nexus/Remote Access, Snudge, Cleansing Wave, Mothergun, Eater of the Dead, Mugwump, Francus, Take Hostages, Gatekeeper, Drumble, Pandemonium, Honorable Claim, Unguarded Camp, Mindwarper, Martian Hounds, Yxili Marauder play) + GreedyTargetChooser source-opponent fix | 0.984 | 95.8% | 0.412 | 66.6% |
  | Phase 3 batch (d) (`e30bb33c`) | artifact economy + fight-target triggers + 39 inert cards (Tentacus/Customs Office cost auras, Gorm of Omm, EMP Blast, Deep Probe, Positron Bolt, Guardian Demon, Silent Dagger/Red Planet Ray Gun upgrade-reaps, Lord Golgotha/Zorg, Veylan Analyst, Sigil/Combat Pheromones may-use, Strange Gizmo, Brain Eater, Special Delivery, Masterplan bridge plays, Charge, Valdr flank bonus) | 0.966 | 93.1% | 0.454 | 67.9% |
  | Phase 3 batch (e) (`3c22ba56`, after The Sting / fight-allowance fixes; first run `dfcbb73d`: 0.904 / 90.2% / tier 0.506 / 70.5%) | the remaining inert crowd: 43 DSL overrides + 9 manual scripts — all 54 inert cards implemented, allowlist empty (Mimicry copy, The Sting forge control, Pocket Universe/Safe Place key funding, Restringuntus house ban, Harland/Sneklifter/Collar control, Armageddon Cloak/Phoenix Heart replacements, Gabos/Evasion Sigil fight machinery, event triggers, Shatters/storms, Scout/Sniffer keywords) | 0.956 (vs `dfcbb73d`) | 96.2% | 0.559 | 72.8% |
  | Phase 3 scan fixes (`fd50eede`) | heal direction, cheapest-first costs, Gatekeeper conditional, Neutron Shark honest PARTIAL | 0.993 | 97.6% | 0.537 | 72.0% |
  | Phase 6a ablations (flag on: `873b0b44`/`bb612fe8`/`0cef3cb5`/`c888b516`/`7af8c9bf`; **reverted**) | situational wipe valuation — hold/forced/decay → delta-scaled → decisive-key threat → waste-avoidance ± keep-value; every variant diverges negative, flag-off (`5eed4343`) is bit-identical to `fd50eede` | 0.93–1.00 | 90–99% | 0.42–0.49 (A: 0.537) | 66–70% (A: 72.0%) |

- **Phase 3 batch (c) — done (17 DSL FULL + arise/drumble via manual scripts).** Capture is a first-class mechanic now: `CaptureAmber` gained a `from` pool owner (default opponent; Pandemonium's enemy half locks away the player's own amber), plus `CaptureAmberDynamic` (Yxili Marauder: 1A per friendly ready Mars creature; Gatekeeper all-but-5; Drumble capture-all with `playableIf(OpponentAmberAtLeast(7))`) and `CaptureEach` (per-creature captures: Pandemonium undamaged both sides, Honorable Claim Knights, Unguarded Camp one friendly per excess creature via `SelfHasMoreCreatures` + `maxTargets` lambda, Mindwarper/Hypnotic Command enemy creatures capture 1 from their own side — Hypnotic Command was dishonestly `TakeControlUntilEndOfTurn` before). Event-driven capture: `EventSubjectCaptures` (Francus after fight-destroyed; Take Hostages turn-scoped via `ActivateTurnReaction` — friendly fighters capture 1A for the remainder of the turn). Power counters generalized: `AddPowerCounters(target)` (default self keeps Zyzzix) + `AddPowerCountersDynamic` (Martian Hounds: 2 per damaged creature in play); Mugwump reaction (fight-destroyed → fully heal + counter); Eater of the Dead Fight/Reap purges from either discard (`PurgeCreatureFromDiscard` + `PurgedTarget` condition). Conditionals: Cleansing Wave `HealEach(gainPerHealed)`; Mothergun `DealDamagePerHouseCardInHand` (reveals all Mars cards, greedy); Arise! (manual script upgraded: greedy house = most creatures in discard, now reading real catalog houses — the Scenario harness decks carry `DeckCard` entries so `deck.cards` lookups work); Nexus/Remote Access `UseOpponentArtifact` (uses the opponent's first ready artifact with an Action ability, as if ours); Snudge `ReturnArtifactOrFlankCreatureToHand` (opponent artifact first, else strongest enemy flank creature); Phase Shift `MayPlayNonHouseThisTurn(LOGOS)` (PlayerState flag consumed by `ActionGenerator`: one off-house non-Logos play per turn, active-house plays don't spend the allowance). Engine fix found by the Nexus test: `GreedyTargetChooser` resolved the opponent relative to the **active** player instead of the source card's controller — wrong whenever an effect's source is used by someone else (e.g. a cannon fired through Nexus); now `game.players[1 - sourcePlayer.index]`. 25 tests in `Phase3BatchCTest`. Declared FULL 198 → 215; declared fidelity 92.3% → **93.9%**; no-effect crowd 107 → 93. Ladder (`d5aecfb9`): rank corr 0.984 / agreement 95.8% vs the override refactor, avg rounds 13.4, tier validation **0.412 / 66.6%** — the first tier gain since Phase 2.2 (was 0.374/64.7%), the capture/power-counter cards genuinely help track the external tiers (biggest movers: "Procione" −4.6, Curtius −4.0). Not in `verified-cards.txt` (no ported keyteki specs). All 17 new blocks live in `dslCardOverrides` + the generator skip-list; arise/drumble keep their manual scripts (the registration guard caught drumble being left in the skip-list without an override).

  Batch health every run: 0 failures, 0 draws, avg rounds ~11.6-13.5. Declared fidelity 85.1% → 86.0% → 86.4% → 86.8% → 88.2% → 92.3% → 93.9% → 96.2% → 96.8%.

  **Phase 2.2 investigation (why tier validation dipped).** The dip is **tier-label staleness, not an
  engine bug**. Evidence:

  - Losses concentrate in specific matchups, not general drift: Zoe/González/Torsen all lost to
    **Ingrid** (−17 to −30pp), and Lazzaro lost to Ulysses/Parthenia/Seraphina (−27 to −30pp).
  - Ingrid's **krump + pile-of-skulls + the-warchest** destroy-and-tax engine was completely dead
    before Phase 2.2 and now works — worth ~5–10pp vs fight-based decks.
  - Lazzaro got genuinely weaker: his **annihilation-ritual** now purges his own destroyed creatures
    (no discard recycling) and **magda-the-rat** taxes him 2A per death — both were free/broken before.
  - Implementations verified against keyteki: `AnnihilationRitual.js` purges *any* creature leaving
    play (no friendly/enemy filter) — matches ours. Krump/pile-of-skulls/magda fire exactly once per
    correct trigger; an 8-match automated audit found zero double-fires and zero wrong-direction steals.

  Conclusion: the hand tiers are **SAS-rating-based, external and fixed** (no re-labeling) — so the
  dip is genuine divergence from that external ordering, localized to decks whose key cards were
  dead before Phase 2.2 (Ingrid up, Lazzaro/González/Zoe down). Expect partial convergence as more
  of those cards reach verified parity; until then treat 0.45/67.9% as the standing reference, not
  a regression. Biggest mover: Lazzaro −5.9 points.

  Highest-priority unverified cards: dust-pixie, vigor, giant-sloth, then the unverified FULL crowd
  led by urchin / shadow-self / charette / silvertooth / tocsin / shooler.

  Diffs: `docs/fidelity/20261123__02_11_20-ladder-phi1-vs-baseline.txt`, `20261123__02_52_50-ladder-phi21-vs-phi1.txt`,
  `20261123__03_19_30-ladder-phi22-vs-phi21.txt`; standings: `docs/deck-pool/cota-ladder.md`. Batch (c) diff: `docs/fidelity/20261123__22_27_55-ladder-batchc-vs-override.txt`; standings: `docs/deck-pool/cota-ladder.md`. Batch (d) diff: `docs/fidelity/20261124__00_24_42-ladder-batchd-vs-batchc.txt`; batch (e) diff: `docs/fidelity/20261124__23_30_37-ladder-batche-vs-batchd.txt` (pre-fix) and `docs/fidelity/20261125__00_05_44-ladder-batche-fixed-vs-batche.txt`; standings: `docs/deck-pool/cota-ladder.md`.

## The tactical AI

```text
domain/ai/TacticalAI.kt        AIPlayer port: wires the parts, delegates, writes the decision log
domain/ai/AiKnowledge.kt       card tags from src/main/resources/ai/, loaded once
domain/ai/tactical/
  AiContext.kt                 library, settings, tags, traits and the four valuations
  CardTraits.kt                pure card text / effect queries
  ScoringFormulas.kt, WipeJudge.kt   pure arithmetic (unit tests: ScoringFormulasTest)
  play/                        PlayCardScorer: base value + ordered list of PlayRule
  DiscardScorer.kt, TurnOrderPolicy.kt (Alpha / Omega)
  house/                       HouseScorer (hand and board) + HouseSituation (key race, threats)
  use/                         reap, fight (previewed by engine/action/FightRules), creature action, artifact scorers
  choices/                     resolver choices (archive, copy, return, shuffle, beneath)
  valuation/                   worth of creatures, wipes, key cheats, control cards, card plays
```

To add a heuristic for playing a card: write a `PlayRule` in the matching `play/*Rules.kt` file, give it its settings
switch and log note, and add it to `PlayCardScorer.rules`. Penalties are negative deltas; set `wastesCard` when the
rule finds the play pointless (it stops the Alpha-first bonus). New settings go into the matching group class.

For a refactor that must not change behaviour, `tools/ai-trace.py record|compare <label>` replays 1,725 verbose matches
over the `all` pool with several AI profiles and compares the logs (app running; `BASE_URL` to pick the port,
`--ignore-note-order` when only the order of rationale notes moved). The log holds only the chosen action, so when
scoring of rejected actions matters, log every candidate temporarily on both sides. Baselines are kept in
`.simulations/ai-trace/`.

## Analysis Scripts (anomaly investigation)

Small, reusable probes — run these instead of writing one-off scripts (app + Postgres must be up; `podman start aember-postgres` if "Connection refused" on 54320):

- `tools/probe-deck.py "<name substr>" [--matches 84] [--vs <opponent substr>] [--seed N] [--save DIR] [--card <id>]` — plays N verbose matches of one deck against the cota pool (seat-alternating) and prints record, avg rounds, keys forged per game (me/opp), house choices, amber income by source (bonus icons / reaps / card effects / steals) and amber taken, record per opponent, actions per game for both sides (plays/reaps/fights/discards = tempo and board profile) and a per-card table (games, win% when played, plays, discards, reaps, fights). `--card` prints the AI rationale lines mentioning a card; `--save` keeps the raw logs for ad-hoc greps.
- `tools/board-presence.py "<deck>"... [--matches 60]` / `--all [--by ratio|win|life|diff|removed]` — board presence from the parseable `board:` trace lines the engine writes into every match log (`EventBus.traceBoard`: creature enter / leave / destroyed / fight results, plus an end-of-turn snapshot of creature count and power per side). Every match is credited to both decks. Per deck: creatures played per game; lifetime in own turns after the turn played (mean, p50, p70, p90, p95), `dead0` = share that died before acting, share alive at the end; enemy creatures removed on its own turns (fight / effect / other) and its own creatures lost (to the opponent's turns / on its own turns = self-inflicted); removal ratio; board and power difference at the end of its own turns and the share of turns with more creatures; with `--all` also the Spearman correlation of each measure with win rate and hand tier. First full-pool run (50 matches per deck, 2026-12-12): none of the board measures tracks win rate (|Spearman| <= 0.13; removal ratio -0.10, board difference +0.09) and the hand tier correlates negatively with board / power difference (-0.29 / -0.42): the top decks (Seraphina 86%, Fignor, Porthos, Giulia) win with a small board, so the sim is an amber race, not a board race.
- `tools/ai-ab.py --decks <name,name> --b "tactical:<setting>=<value>" [--b ...] [--games N] [--workers N]` — paired A/B of `AISettings` variants (A defaults to plain `tactical`). Repeat `--b` to compare several variants against one shared A run. About 1,100 matches/s on 16 threads (one worker per CPU; `SimulationService` memoizes decks by uuid, so any future deck update or delete must clear that map), so 12,000 matches take ~11 s; results do not depend on the worker count. It only toggles AI settings, not engine changes.
- Speed: `build.gradle.kts` turns off `bootRun`'s optimized launch (it adds `-XX:TieredStopAtLevel=1`, which disables the C2 compiler and halved simulation throughput).
- `tools/deck-cards.py "<name substr>"` — card list by house with type/power/amber/text from the pack.
- Cards that are not declared FULL in a batch: `fidelity-cards.json` of the batch dir (`declaredLevel` per card, `plays` = batch-wide) — PARTIAL/APPROXIMATED cards that gain amber or deal damage are the first suspects for an over-ranked deck.

**Anomaly-fix log (partial-card batches; ladders vs the previous one, seed 12345, 0 failures/draws each):**

| Batch | Fix | Ladder | Rank corr / agreement | Tier Spearman | Notable movers |
|---|---|---|---|---|---|
| ref | — | `87a740b5` | — | 0.36 / 64.5% | Ingrid #3 (64.3), Patricia #27 (47.6, Z) |
| 1 | "Omni: Sacrifice X" artifacts were reusable every turn: Mighty Javelin, Screechbomb, Key to Dis, Longfused Mines, Custom Virus now `SacrificeSelf` (`DslOverridesArtifacts.kt`; Mines/Virus still PARTIAL) | `a9a81ad4` (`docs/fidelity/20261125__22_03_17-ladder-cota-vs-87a740b5.txt`) | 0.951 / 92.5% | 0.44 / 67.7% | Patricia −13.1 (#27→#40), Chang −10.2, Public Butcher −10.0, Vitositus −6.7, Ingrid −3.7 |
| 2 | The Warchest (1A per enemy creature destroyed in a fight this turn, `PlayerState.enemyCreaturesDestroyedInFightThisTurn`), Treasure Map (only as first card, then `cannotPlayCardsThisTurn`), A Fair Game (`FairGame`: both discard the other's top card and gain per matching house in hand) — tests in `OneShotArtifactsTest` | `139ff85a` (`docs/fidelity/20261125__22_10_21-ladder-cota-vs-a9a81ad4.txt`) | 0.995 / 98.7% | 0.46 / 68.8% | Ingrid −4.3 (#3→#10 overall), Patricia −1.3; Torsen/Gold/Martínez unchanged |
| 3 | Situational house choice (`TacticalAI.houseSituation`, `AISettings.houseSituational` + `house*` constants): key proximity (reapers + pips vs key cost), steal/denial cards when the opponent leads or threatens a key, removal/favorable wipes when enemy board worth > ours, dead cards (effect has no target/amber) discounted. The house log line now ends with `situation: HOUSE[key+x deny+x threat+x dead-x] [amber a-b, keys, creatures]` | `a76cc963` (`docs/fidelity/20261126__02_37_21-ladder-cota-vs-139ff85a.txt`) | 0.981 / 94.7% | 0.50 / 70.6% | Gold +3.5 (#31→#26), Ingrid +2.4, Xipty −3.1; Torsen +0.3 (probe 29%→37%, within noise). In 84 Torsen matches the situation terms changed the chosen house in 8.6% of turns (158/1842) |
| 4 | Key-cheat holding (`SituationalValuation.keyCheatNeed`, `AISettings.keyCheat*`): Key Charge / Chota Hazri (need key cost +1) and Key of Darkness (+6, or +2 when the opponent has no amber) are kept instead of discarded while amber on hand is within 4 of the need, and get +1.5 play score when they forge right now; Control the Weak now names the opponent house with the most non-stunned creatures (+ artifacts, tiny discard prior) instead of the raw creature count | `f01ab55a` (`docs/fidelity/20261126__02_50_03-ladder-cota-vs-a76cc963.txt`) | 0.994 / 97.9% | 0.46 / 69.0% | no mover above ±2.5; Torsen −0.6. Probe: Key Charge discards now only at amber ≤3 (before: up to 6) and 14 of 28 plays happen at exactly 7 amber (before 1 of 13) |
| 5 | Masterplan no longer tucks key cheats (Key Charge/Chota Hazri/Key of Darkness/Epic Quest) unless nothing else is in hand; effect-driven artifact plays that cannot pay Customs Office are discarded instead of crashing. **"For each" cards that were collapsed to a fixed effect** (new `RepeatCount`): Routine Job (1 + copies in discard), One Last Job (`PurgeFriendlyHouseCreaturesAndSteal`: it only stole 1), Phylyx, Psychic Network, Mothership Support, Orbital Bombardment. Uxlyx / Sample Collection now abduct (`AbductEnemyCreatures`) and abducted creatures return to their owner's hand at archive pickup (Mass Abduction too; before, the archiver got them). John Smyth non-Agent filter, Ganger Chieftain neighbor-only, Arise returns creatures only (it also returned non-creatures of the house), Research Smoko FULL. Tests in `AnomalyBatch5Test` | `fafd6cbd` (`docs/fidelity/20261128__01_24_48-ladder-cota-vs-f01ab55a.txt`) | 0.962 / 93.7% | 0.37 / 64.9% | Giulia −7.8 (#4→#20: Arise, John Smyth, Routine Job), Violet +4.3, Gideon +3.6, Eraz-Toth +3.3, Boxmon +3.2; Torsen −1.6. 0 failures/draws |
| 6 | All remaining PARTIAL/APPROXIMATED cards from the anomaly decks (`DslOverridesAnomaly.kt`, new `CustomEffect` hook for one-off greedy logic): Anger (was a fake random raw-damage fight; now real `ReadyAndFight`), Key Hammer (never unforged and gave 6A freely; now gated on the opponent having forged and unforges), Finishing Blow (now destroys a damaged creature before stealing), Master of 1 (only power-1 creatures), Giant Sloth (needs an Untamed discard: `SelfRestriction.RequiresDiscardedHouse`, `PlayerState.discardedHousesThisTurn`), Neutron Shark (artifact options + non-Logos repeat), Longfused Mines (flank spared), Custom Virus (purge from hand, destroy trait-sharers), Chuff Ape sacrifice-heal, Duma heal+draw, Gongoozle (owner discards only when the target survives), Ozmo, Vespilon, Spectral Tunneler (reap draw; flank status not modelled), Spangler Box (purge + control swap; purged creatures return to hand not play), Glorious Few, Knowledge is Power, Oath of Poverty, Troop Call, Martians Make Bad Allies, Total Recall, Clear Mind, One Stood Against Many (3 real fights), Experimental Therapy (it is an upgrade: stuns/exhausts the host, host usable in any house). Tests in `AnomalyBatch6Test` | `5ab6d5dc` (`docs/fidelity/20261128__01_33_58-ladder-cota-vs-fafd6cbd.txt`) | 0.968 / 93.8% | 0.41 / 66.8% | Seraphina +10.0 (#15→#2, she ran Key Hammer, which used to hand the opponent 6A at will), Mustabos −4.2, Vitositus −3.4, Curtius −3.0, Violet −2.7; Torsen −0.1. 0 failures/draws |
| 7 (experiment, **flag off**) | Conditional control-card hold (`SituationalValuation.conditionalCard`, `AISettings.conditionalHold`, default false): Too Much to Protect held until the opponent has 9+ amber (3+ stolen), Fogbank held unless the enemy has 2+ creatures and we have one. Probe motivation: in 84 Torsen matches Too Much to Protect was played with nothing to steal in 65/79 plays (avg 1.9 stolen when it worked). Result: Torsen unchanged (24%), but Seraphina −5.4 and P. Crowe −5.0 (both run 2x Too Much to Protect), tier 0.41 → 0.31 — the card's amber pip plus an early steal beats waiting for a 9+ opponent in this AI-vs-AI race, so holding stays off. Lash of Broken Dreams is a reusable artifact (play any time), so it is not conditional. Tests `ConditionalCardsAITest` | `27431d36` (flag on; `docs/fidelity/20261128__01_54_54-ladder-cota-vs-5ab6d5dc.txt`); flag off reproduces `5ab6d5dc` (`6e680542`, tier 0.413) | 0.972 / 93.8% | 0.31 / 62.1% (on) | Seraphina −5.4, P. Crowe −5.0, Porthos −2.7 |
| 8 | Key Abduction (Everlasting, Benedora): `keyCheatNeed` knows it (cost + 9 − cards left in hand − own icon); when it cannot forge it is played only for its amber icon while the bounce does not hit our Mars creatures harder than theirs (`abductionPenalty`). First variant (never play without a forge) lifted Everlasting 39→43% but sank Benedora −6.2 (3 copies, all discarded 262×), so the icon play stays. Gold probe (49%, 2.12 vs 2.18 keys) showed no anomaly | `f603cfc7` (`docs/fidelity/20261128__02_06_10-ladder-cota-vs-6e680542.txt`) | 0.996 / — | 0.41 | no mover above ±1.5 |
| 9 | Found by the first human-vs-human game (Ulysses vs Giulia, human 0-3): the AI played its own Grommid ("you cannot play creatures") with a hand full of creatures and then discarded 7 Mars creatures in one turn (199 discards while Grommid was alive in 30 games, Giulia reaped 5.9x/game vs 20.8). `TacticalAI.selfBanPenalty`: 0.2 per other creature in hand. Probe Giulia vs Ulysses 33% → 53% | `33caf5e1` (`docs/fidelity/20261128__03_16_28-ladder-cota-vs-f603cfc7.txt`) | 0.995 / 98.7% | 0.43 / 67.5% | Giulia +5.9 (50.4 → 56.4); nothing else above ±0.4. 0 failures/draws |
| 10 | Found by human game 2 (Torsen vs Eraz-Toth, human 3-0): **Control the Weak did the opposite of its text** (keyteki: the opponent MUST choose the named house; we banned it). New `PlayerState.forcedHouseNextTurn`, enforced in `ActionGenerator.generateHouseChoices` and cleared on choice; the AI now names the opponent house where their board is weakest. Tests in `ControlTheWeakTest` | `03114c1a` (`docs/fidelity/20261128__*-ladder-cota-vs-33caf5e1.txt`) | 0.994 / — | 0.45 | Torsen +2.3 (probe vs Eraz 23% → 30%), Galilee o Engenhoso +2.1, Kadence +1.4, Gideon +1.2. 0 failures/draws |
| 11 | Archiving (human game 2 held Key Charge in archives until the forge): pickup was forced every turn; now optional (`AIPlayer.chooseArchivePickup`, abducted creatures always go home). `TacticalAI` leaves key cheats archived until amber is within `keyCheatHoldWindow` of their need; Library of the Damned / `ArchiveFromHand` archives a key cheat first instead of a random card. Rule-faithful, ladder-neutral | `943c0cdd` | 0.998 / — | 0.46 | no mover above ±0.8; Torsen probe 27% (84 matches), Key Charge still discarded 24x vs 17 plays (fodder when amber is far and no Library) |
| 12 (experiment, **reverted**) | Human game 3 (Gideon vs Everlasting, human 1-3): Everlasting held Key Charge from turn one because its deck bursts 8A in one turn, while the AI discarded it (14 discards vs 3 plays in 30 matches). Variant: hold while *projected* amber (amber + bonus icons in hand + creatures) is within the window. Key Charge plays 3→18, discards 14→7 | `a1b0bbc6` | 0.993 / — | 0.43 (from 0.46) | Benedora −3.8, González −3.2, D. Ewing −3.0, **Everlasting −2.6**, Porthos −1.7, Torsen −1.6: holding costs more tempo than it wins, reverted to the amber-only window |
| 13 | Lash of Broken Dreams ("keys cost +3A during your opponent's next turn") only applied to the forge phase: `keyCostNextTurnBonus` was consumed in `keyPhase`, so Chota Hazri / Key Charge played in the main phase ignored it (human Gideon game: the cheat was blocked by Lash, in the sim it was not). Bonus now lives through the whole turn and is cleared in `endMainPhase`; `keyCheatNeed` includes it. Tests `LashKeyCheatTest` | `3e04f649` (`docs/fidelity/20261128__05_39_46-ladder-cota-vs-943c0cdd.txt`) | 1.000 / 99.9% | 0.46 | no mover above ±0.1 (Lash is in few decks). 0 failures/draws |
| 14 (experiment, **flag off**) | Burst-deck key-cheat hold (`AISettings.burstHold`, `burstThreshold` 4, weights in `src/main/resources/ai/burst-cards.txt`: Full Moon / Nature's Call / Too Much to Protect 2; Hunting Witch, Dust Pixie, Battle Fleet, Mother, archives, ... 1; Teliga untagged, it depends on the opponent): decks at/above the threshold never discard Key Charge/Chota/Key of Darkness as fodder (human game 3 reasoning: "I knew the deck can explode"). Key Charge discards → 0 | `2c2eb63a` (flag on) | 0.995 / — | 0.43 (from 0.46) | Benedora −4.9, Everlasting −2.9, González −2.4, Porthos −1.8, Torsen −1.2: even decks that really burst do worse holding in this AI-vs-AI race, so the flag stays off. Tests in `KeyCheatAITest` |
| 15 | Chota Hazri held like Key Charge (`AISettings.chotaHoldAsKeyCheat`, default on): below its forge need (cost+1) it is no longer played as a body, only held within the hold window or discarded. Tests in `KeyCheatAITest` | `4572b068` | 0.996 / 97.9% (vs seed-12347 run) | 0.451 | Everlasting −2.3 (48.0 → 45.7), Fast Benedora −2.1 (43.6 → 41.4); holding costs the free tempo body, same pattern as batches 12/14 |
| 16 | Sequencing (investigation Step 3): Full Moon was played after the creatures it pays for in 131/133 plays (0.02 creatures after, 1.35 before), Hunting Witch 0.20 after. New play bonus `creatureTriggerSequencing` (+0.3 per other creature of the active house in hand, cap 1.2); audit after: 1.41 / 1.02 creatures after, Full Moon fodder discards 9 → 2 | `344560dd` | 0.997 / 98.1% | 0.467 | Everlasting +1.4 (45.7 → 47.1), P. Crowe +1.7, Torsen +1.6, Gold −1.2 |
| 17 | Refactor, behaviour-neutral: play-timing tags in `src/main/resources/ai/play-timing.txt` (`PlayTimingTags`, enum `PlayTiming`, currently `BEFORE_CREATURES`: full-moon, hunting-witch) replace the hardcoded card set; `PlayTimingTagsTest` flags cards whose text pays per creature play and are neither tagged nor reviewed (Charge is a documented candidate). Add new cards/tags there, with their own AISettings switch and a ladder A/B | `8f5abc8c` | 1.000 / 100% (bit-identical to `344560dd`) | 0.467 | none |
| 18 | **Dead penalty found by the set-wide audit** (`tools/play-order-audit.py`): `opponentAmberEffectPenalty` required the word "amber" in the card text, but Core text writes the `<A>` symbol, so none of the 55 steal/capture/opponent-loses cards was ever penalised for playing into an opponent with 0 amber (18% of steal-family plays). Now detects `<A>`, 0.5 for actions / 0.25 for bodies and artifacts (`oppAmberWasteAction/Body`), none when the steal is only a bonus (Relentless Whispers "if this damage destroys..., steal"). Test in `KeyCheatAITest` | `280f0dc8` | 0.997 / 98.5% | 0.475 | The Quick Syco +1.4, Gideon −1.2, D. Ewing −1.1; steal-into-zero rate only 18% → 17% (the plays remain the best available option: pips and bodies) |
| 19 (Step 5, paired A/B, no ladder) | `tools/ai-ab.py` + `AISettings.withOverrides` (`aiA=tactical:burstHold=true,...` through the simulate API, no restart): target deck with variant A vs B against the same opponents/seats/seeds, paired CI. **`burstHold` on the 6 highest burst-score decks, 300 games each:** Everlasting −7.7 ±4.1, González −7.3 ±4.6, Torsen −4.3 ±3.4, Porthos −2.3 ±2.3, Seraphina/P. Crowe 0 (no cheats); all: **−3.6 ±1.2**. Longer games hurt more (Everlasting long −9.4 vs short −6.4), so H6 (hold pays only in slow games) is not supported. **Chota hold (`chotaHoldAsKeyCheat`) on the 5 decks with Chota, 400 games:** turning it off +1.5 ±1.6 overall (Everlasting +3.2 ±3.3, Benedora +3.5 ±4.5, Gold +2.2, González −2.2, Xipty +0.8): not significant, kept on by request | — | — | — | burstHold stays off; the hold family is closed unless the opponent-threat side (H7) is modelled |
| 20 | **Human-log study** (10 Crucible games, Everlasting vs Eraz-Toth, `~/everlastin_ezra_logs`): Key Abduction forged for 0 only after Battle Fleet chains (human 5 forges/14 plays, sim 8/46 plays, Battle Fleet earlier in only 17/46). New tag `BEFORE_KEY_CHEAT` (battle-fleet) + `AISettings.drawBeforeCheat`/`drawBeforeCheatBonus` 0.8: Battle Fleet is played before an Abduction that cannot forge yet, which waits for it. Also `abductionCountsReturned` (own Mars creatures return first and enlarge the hand discount; neutral +0.1 ±1.0). Paired A/B 400 games: Everlasting +4.2 ±2.5, Benedora +3.5 ±3.1, González 0, all +2.6 ±1.3 | `20446801` | 0.996 / 98.8% | 0.485 | Benedora +3.6, Everlasting +2.2, nothing else above 0.5. Open ideas from the logs: Nature's Call / Nepenthe Seed replaying Battle Fleet or a cheat creature (human game 6 forged twice with Chota bounced by Nature's Call) |
| 21 | **Nature's Call fidelity bug** found while studying the human logs: it was coded `ReturnToHand(AnyCreature(ALL))`, i.e. it returned EVERY creature of both sides instead of "up to 3" (explains the polluted return counts of the earlier audit). New `ReturnUpToCreaturesToHand(3)` (override in `DslOverridesCardFlow.kt` + generator skip-list): enemy threats first, own creatures only when damaged or a replayable Chota Hazri (human game 6 forged twice that way). Nepenthe Seed now returns a burst piece (key cheats, Battle Fleet, Full Moon, Library Access) from the discard instead of the last discard. Tests `NaturesCallTest`; full suite green | `d2166aec` | 0.997 / 98.5% | 0.467 | Fast Benedora −2.1 (lost the accidental full-board bounce), nothing else above 0.8; Everlasting unchanged. Fidelity fix, kept on realism grounds |
| 22 | **Effervescent Principle gate** (human logs: 7/7 human plays came at an opponent bank 3+ points bigger; the AI had no logic for the card and 16 of 25 sampled plays had our own loss >= theirs). `AISettings.halvingGate`: swing = floor(opp/2) - floor(own/2); below `halvingMinSwing` 2 a penalty of 0.5 per missing point, above it a bonus of 0.3 per point (cap 1.0). Test in `KeyCheatAITest`. Paired A/B on the 7 decks running the card, 400 games each: Vitositus +8.0 ±3.8, Benedora +5.8 ±4.5, Chang +5.0 ±4.8, González +3.5, Everlasting +3.0, Gideon +3.0, Lazzaro -0.5; all **+4.0 ±1.6** | `4c1f3aa7` | 0.986 / 96.1% | 0.463 | Vitositus +4.9, Benedora +4.0, Chang +3.9, González +3.3, Jules +2.3; all movers are decks with the card. 0 failures |
| 23 | **Jammer Pack timing** (human logs: played when the opponent sat at 6-7 amber against a key cost of 6, making it 8; the AI played it at any opponent amber, 13 of 25 sampled plays at <= 3). `AISettings.jammerTiming`: +1.0 when the opponent could forge now but not at +2 (amber in [cost-1, cost+1]), -0.3 when the opponent has <= 3 amber. Paired A/B, 500 games on the 4 decks with the card: Giulia +0.6 ±0.9, Everlasting +0.6 ±1.2, Vitositus +0.6 ±1.4, Procione -0.4 ±1.0; all **+0.35 ±0.56** (neutral, the decision rarely changes). Kept on as realism, no ladder run | — | — | — | neutral |
| 24 | **Masterplan + key cheat** (human Torsen vs Ingrid, 10 games, Torsen 7-3 vs sim 32-37%: 3 of the human's 5 Key Charge forges came from beneath Masterplan, played off-house by its Omni). `AISettings.masterplanKeyCheat`: `AIPlayer.chooseBeneathCard` (wired per match through `GameState.beneathChooser`) tucks a key cheat; the Masterplan Omni scores -1 while the cheat cannot forge and +`keyCheatPlayBonus` when it can (before: the first action card was tucked and the Omni fired at a flat score). Test in `KeyCheatAITest`. Paired A/B 600 games: Torsen +0.8 ±1.3, Lazzaro/Mustabos 0 (no cheats); the tuck happens in only 3 of 100 Torsen-Ingrid games. Kept on as realism, no ladder run | — | — | — | neutral |
| 25 | **Gateway to Dis by creature counts** (same 10 human games: all 10 placeable human Torsen Gateways hit 2+ enemy creatures and several traded even boards, own 5 vs enemy 4, 4 vs 3, 3 vs 4; never discarded. The sim played it into a single enemy creature and discarded it on big even boards such as 6 vs 7, because the worth rule needs net worth > 0.3). `AISettings.wipeByCount` (now default **on**): a full wipe is unworthy below `wipeFullMinEnemy` 2 enemy creatures, and otherwise only when the worth test fails AND our board outnumbers theirs by more than `wipeCountSlack` 1; worthy count-wipes carry no own-loss penalty. Test in `KeyCheatAITest`. Paired A/B on the 14 Gateway decks, 400 games each: all **+0.2 ±0.54** (largest: Ingrid +1.8 ±1.9, Gideon -1.8 ±2.1). Behaviour check, Torsen vs Ingrid 80 games: plays into <=1 enemy 2 -> 0, discards with 2+ enemies 13 -> 4. Kept on as realism. Ladder covers batches 23-25 together (vs `4c1f3aa7`) | `06ece798` (`docs/fidelity/20261204__21_46_27-ladder-cota-vs-4c1f3aa7.txt`) | 0.999 / 99.2% | 0.462 | no mover above ±1.0 (Public Butcher −0.9, Gideon −0.9, Lazzaro −0.9); Torsen 43.3 (43.4), Ingrid 59.0 (59.7). 0 failures/draws |
| 26 | **Captured amber vanished when its creature left play** (engine rule bug, found checking the human Torsen vs Ingrid games: Torsen's Gateway took him from 3 to 12 amber in game 3, impossible in the sim). keyteki `Card.onLeavesPlay` gives a creature's captured amber to the opponent of its controller; our engine dropped it on every leave-play path. New `GameState.releaseCapturedAmber` (through `gainAmber`, so Ether Spider still redirects), called after every leave-play removal (destroy, archive-instead, bounce, return-house, archive, purge, sacrifice/shuffle `leavePlay`, abduct, Greking/Stealer claim, Phoenix Heart); control swaps keep it. Tests `CapturedAmberLeavesPlayTest`; full suite green. Audit over 84 Giulia games: 962 released vs 1111+ captured, no card released more than was captured (Ether Spider 424, Charette 158). Torsen vs Ingrid probe (same 200 seeds) 28% -> 34% | `b19490c2` (`docs/fidelity/20261204__21_52_48-ladder-cota-vs-06ece798.txt`) | 0.881 / 86.2% | **0.556** / 73.1% | Giulia -10.0, Martínez -5.9, Galilee o Engenhoso -5.6, Gideon -4.5, Ulysses -4.4; Public Butcher +5.4, Gold +5.0, Torsen +4.8 (48.1, #28), Seraphina +4.2; Ingrid 56.1 (#10). Avg rounds 11.6 -> 10.6. 0 failures/draws |
| 27 | **Card audit of Torsen + Ingrid against keyteki** (all 58 cards, after batch 26). **Truebaru** was declared FULL but its play cost was missing ("You must lose 3A in order to play Truebaru", keyteki `additionalCost`): Ingrid got a free 7-power taunt worth 5A on death (sim: 88 plays in 200 games; the human Ingrid discarded it all 5 times). Now an override (`playableIf(SelfAmberAtLeast(3))` + `LoseAmber(3, SelfPlayer)` + `destroyed(GainAmber(5))`, generator skip-list). **Treasure Map**'s "cannot play cards for the remainder of the turn" now applies even when the 3A are not gained (keyteki; `OneShotArtifactsTest` corrected). AI: `AISettings.selfAmberCost` charges cards that cost own amber (0.3 per amber, +1.0 when it spoils an affordable forge); paired A/B on Ingrid 600 games -1.8 ±2.1 (n.s.), kept on as realism. The other 56 cards matched keyteki; noted, not changed: Bait and Switch repeats until the opponent is no longer ahead (keyteki steals at most twice; our reading follows the card text). Tests `IngridCardFixesTest`, `KeyCheatAITest`. Torsen vs Ingrid probe: 34% -> **50%** (400 games); before batch 26 it was 28% | `dd7b0dc3` (`docs/fidelity/20261204__21_58_38-ladder-cota-vs-b19490c2.txt`) | 0.982 / 97.7% | **0.569** / 73.9% | Ingrid -7.0 (56.1 -> 49.1, #10 -> #24); nothing else above ±0.8; Torsen 48.8 (#27). 0 failures/draws |
| 28 | **Audit of the 81 cards still on raw generator output** (started from the 8 decks where sim and tiers disagree most; every bug found was in generated code whose label said "All effect sentences mapped"). **Engine:** `UseCreature` only logged "is used" (Dominator Bauble, Commander Remiel, Ulyq Megamouth were inert), `ReadyAndUse` only readied (Inspiration), and `ReadyAndFight` was a raw-power fight against a random enemy with no taunt/elusive/armor/Fight triggers (Anger, Gauntlet of Command, Relentless Assault, Sergeant Zakiel). All now go through the real use path: new `CardPlayBridge.effectUseValue/useByEffect` (`ActionExecutor`, legal uses from `ActionGenerator.generateCreatureUses`, honours Foggify/Skippy; greedy best use), Relentless Assault fights with up to 3 different creatures. Wild Wormhole put a vanilla power-3 creature into play instead of playing the top card; it now plays the real card through the bridge. **Cards** (`DslOverridesAudit.kt` + generator skip-list): Full Moon and Crystal Hive gave a flat 1A instead of 1A per creature played / per reap this turn (new `TurnTrigger.FRIENDLY_CREATURE_PLAYED`/`CREATURE_REAPS`); Grabber Jammer had no +1A opponent key cost; Lights Out bounced every enemy creature (now 2); Mighty Lance missed the neighbor; Sloppy Labwork missed the discard; target filters dropped on Oubliette (power <= 3), The Harder They Come (>= 5), Hand of Dis (not on a flank), Master of 2/3 (power exactly 2/3, optional, were PARTIAL and destroyed the best enemy creature); Regrowth / Horseman of Death returned any card; "Capture N" / Troll's heal landed on another friendly creature instead of the card itself (Charette, Champion Tabris, Raiding Knight, Sequis, Old Bruno); PARTIAL cards that always paid: Lifeweb (new `creaturesPlayedPreviousTurn`), Stampede, Take That Smartypants, Irradiated Æmber, Radiant Truth (flank), Mack the Knife (+ usable as active house), Dysania, Feeding Pit, Word of Returning, Crazy Killing Machine (destroyed any creature each use); Creeping Oblivion now purges the opponent's discard. The play bridge now lives on `GameState` (set per match by `GameEngine`), because the shared resolver's bridge could point at another concurrent match's executor; the rerun after that move (`60a8597a`) is bit-identical to `25a0a4dd`. Not changed: Library Access does not purge itself; Cooperative Hunting's greedy split; Purge removes by owner instead of controller. Tests `GeneratedCardAuditTest` (12); full suite green (587) | `25a0a4dd` (`docs/fidelity/20261205__03_31_58-ladder-cota-vs-dd7b0dc3.txt`) | 0.978 / 94.2% | 0.533 / 72.4% | Vitositus -6.1 (2x Lights Out), D. Ewing -5.3 (Hand of Dis, The Harder They Come, 2x Regrowth), Seraphina -4.4 (Lights Out, Oubliette), Mehitabel -3.0 (Wild Wormhole, Sloppy Labwork), Torsen -2.8 (no fixed card: pool effect), Patricia +2.0; avg rounds 10.6. 0 failures/draws |
| 29 | **U. Smitheson deep dive** (B tier, #7 on the ladder). Hypotheses tested on the same 168 probe seeds (`tools/probe-deck.py`, 67% baseline): (1) **elusive engine bug**, keyteki `ResolveFightAction` deals no fight damage either way to an unused elusive creature, ours still hit the attacker (and applied the defender's poison); fixed, redirect (Gabos) still applies, any fight uses up elusive, three tests that encoded the old rule corrected (`KeywordTest`, `CoreParityPilotTest`, `PersistentEffectsTest`), Smitheson 67% -> 68%; (2) **AI fight forecast** (`AISettings.fightForecast`, default on): `scoreFight` compared printed power only, so 36% of opponent fights into Smitheson hit an unused elusive (260 of 274 scored as kills) and 7% were soaked by Shadow Self; it now forecasts elusive, the Shadow Self redirect, existing damage, armor, assault/hazardous, skirmish and poison, and an elusive fight is worth `elusivePopShare` of the kill only when a ready finisher exists (plus 0.5 for a Fight: trigger). Elusive-blocked opponent fights 36% -> 1%, Smitheson 68% -> 69%. Tests `FightForecastAITest`; (3) denial cards (Foggify x2, Skippy, Miasma): flags set and cleared as keyteki, opponent fights 0.02 / uses 0 / forges 0.02 on denied turns, Miasma denied a reachable forge in only 32/111 plays, so neither the cards nor their timing inflate the deck; (4) **first-turn rule was missing**: keyteki `SetupPhase.firstPlayerEffects` stops the active house from allowing plays/discards after the first card is played, used or discarded on the first player's first turn; our first player played 3-4 cards. New `GameState.firstTurnRule` (set by `GameEngine` at setup, cleared in `endMainPhase`; the scenario harness leaves it off), enforced in `ActionGenerator` (off-house allowances still pass). Smitheson 69% -> 66%. Tests `FirstTurnRuleTest`. Noted, not changed: Pawn Sacrifice has no AI cost for the sacrificed creature (Torsen: 6/106 plays sacrificed with no damage dealt, e.g. its own Shadow Self on turn 1) | `06276909` (`docs/fidelity/20261205__03_48_55-ladder-cota-vs-60a8597a.txt`) | 0.975 / 94.2% | 0.565 / 73.1% | Ulysses -3.8, Vitositus -2.9; Giulia +3.6, Chaos +3.4, Kadence +2.6, Gold +2.3; Smitheson -0.4 (57.8, still #7). Avg rounds 10.6 -> 11.0. 0 failures/draws |
| 30 | **Mulligan** (missing rule; hypothesis: without it, consistent decks such as Smitheson gain over decks that depend on a few cards). keyteki `MulliganPrompt`: once per player, first player first, the hand is shuffled back and one card fewer is drawn; now in `GameEngine.setup` through `AIPlayer.chooseMulligan`. `TacticalAI` decides with `MulliganEvaluator`: hand score = best house + 0.5 x second + 0.25 x third, each card worth its pips plus its type (creature 1.0, +0.2 at power >= 4; artifact 0.7; action 0.6; opening-dead cards, i.e. wipes, removal-only actions, key cheats, upgrades, 0.3-0.4), with a floor of `CYCLE_VALUE` 0.5 per card (a card of the played house is cycled through the refill even when dead, so a stacked house is a good opening). The hand is compared with the mean of 300 deterministic random hands of one card fewer from the same deck (the one-card cost is built in, the decision adapts to the deck); mulligan when it is more than `AISettings.mulliganMargin` 0.25 below (margin 0 / 0.25 / 0.5 = 24% / 13% / 5% of hands). Switch `AISettings.mulligan` (default on). Tests `MulliganAITest`. Result: the effect is small and does not favour combo decks, hypothesis rejected for Smitheson (probe 66% -> 65%, ladder -0.3) | `b159d5bf` (`docs/fidelity/20261205__03_57_33-ladder-cota-vs-06276909.txt`, vs batch 29) | 0.995 / 97.8% | 0.580 / 73.9% | no mover above ±1.1 (Seraphina -1.1, Mehitabel -0.9; Olga, Zoe, Procione, Vitositus +0.9); Everlasting +0.5, Torsen +0.6, Ingrid +0.7, Benedora -0.3, Smitheson 57.5 (#7). 0 failures/draws |
| 31 | **Hypothesis 6 for Smitheson (the AI plays his linear deck better than its opponents' decks)**, misplay audit of 240 games vs his 4-0 S-tier opponents (Torsen, Kadence, Everlasting, Jules). (a) **Conditional play effects are not scored**: plays whose effect did nothing because its condition was false or it had no target, per game: Smitheson ~1.0-1.2 (Neuro Syphon, Remote Access), opponents ~2.4-2.6 vs Torsen/Kadence/Jules (The Terror, Guardian Demon, Mimicry, Ghostly Hand, Flaxia, Glorious Few, Vigor), 1.3 vs Everlasting. `TacticalAI` scores them at a flat base. Not changed yet: waiting for human logs (do players hold these cards?). (b) **Suicide fights**: the board-control term (+0.5 per extra ready enemy creature) was added to every fight, so fights that neither kill nor survive beat a reap (Smitheson's Silvertooth/Urchin into Champion Anaphiel/Tabris, 1.68 losing fights/game vs Kadence). The term now applies only when the forecast says the fight kills. Test in `FightForecastAITest`. Smitheson vs Torsen 77%, vs Kadence 72% (100 games each) | `414c78fe` (`docs/fidelity/20261205__04_01_51-ladder-cota-vs-b159d5bf.txt`) | 0.971 / 93.6% | 0.679 / 79.0% | Vitositus +5.5, Jules +4.5, Gold +4.3, Giulia +4.1, Mehitabel +3.8, Smitheson +3.0 (60.5, #8); Xipty -3.8. Avg rounds 10.8. 0 failures/draws |
| 32 | **Human logs, Smitheson vs Torsen** (7 Crucible games in `~/torsen_smitheson_logs`: 3 JSON + 4 `keyteki-companion/v2` `.toon` exports recorded from Torsen's seat; Smitheson won 4-3, sim 77%). Two engine gaps found. (a) **Bait and Switch** looped while the opponent had more amber; keyteki `BaitAndSwitch.js` repeats once (a single `then`), so it steals at most twice. A human game confirms this: it stopped at 2 vs 5. Now `Sequence(Steal, Conditional(OpponentHasMoreAmber, Steal))`. (b) **Remote Access / Nexus** used only Action abilities of the first ready artifact; keyteki `use()` covers Omni too, and the human fired Torsen's Masterplan through Remote Access twice. `useOpponentArtifact` now takes Omni and picks greedily (Masterplan with a card beneath 3, The Sting 3, other "Omni: Sacrifice" 2, Key to Dis only when the owner has more creatures, Lash when the owner is near a forge, Screaming Cave 0.3). Tests in `Phase3BatchBTest` and `Phase3BatchCTest`. **Batch 31a dropped (conditional-card scoring):** the human Torsen played conditional cards with no effect about as often as the sim, for pips, bodies or Hunting Witch triggers (Ghostly Hand at 0 or 4 opponent amber, The Terror into 8, Guardian Demon with nothing to heal, Mimicry copying Bait and Switch while ahead, Too Much to Protect into 6), so the flat base score is human-like. Mulligan: the evaluator keeps all 4 recorded Torsen openings, including the G1 hand the human threw back (score 6.40 vs expected 5.06; its best house is Shadows, carried by Ghostly Hand's two pips); one hand, not tuned. Open AI idea: the human used Nature's Call on their own creatures to replay play effects (Mighty Tiger 4D, Dew Faerie with Hunting Witch, Skippy Timehog); the sim returns its own creatures only when damaged or Chota | `a01ebb6a` (`docs/fidelity/20261205__18_46_31-ladder-cota-vs-414c78fe.txt`) | 0.998 / 99.0% | 0.678 / 78.9% | no mover above ±1.2 (Vitositus -1.2); Smitheson +0.5 (61.0), Torsen -0.7. Smitheson vs Torsen probe 77% -> 78%. 0 failures/draws |
| 33 (experiment, **flag off**) | **Human logs, Kadence vs Smitheson** (10 Crucible games in `~/Downloads/keyteki-companion`, `keyteki-companion/v2` recorded from Smitheson's seat; Smitheson won 7-3, sim 66% over 200 probe games). Same share of big banks on both sides: Smitheson ends his turn at 9+ amber in 17% of turns (human and sim) and at 10+ in 11%. Doorstep to Heaven is never discarded on either side, and about 40% of plays are pip-only (human 4/10, sim 48/115). **Too Much to Protect differs:** the human played it 12 times, every time when the opponent had 7+ amber (it stole 9, 9, 9, 7, 4, 3, 2 and 1 x5); sim Kadence played it 231 times, 162 (70%) into 6 or less. The human's rule (owner note): play it when it steals, at 7 when other cards in hand take the opponent to 5 or less together with it. New settings `tmtpMinSteal` (default 3) and `fogbankHold` (default true) on the batch-7 hold. Paired A/B `conditionalHold=true,tmtpMinSteal=1,fogbankHold=false`, 15 decks with the card, 400 games each: **-2.53% ±0.77** (Seraphina -10.0 ±3.7, Quick Sycophant -3.5, Kadence -3.2, Porthos -3.2, none positive). Holding a card that only steals what is above 6 loses its pip and a hand slot in this AI-vs-AI race; flag stays off. **Combo rule tested** (`tmtpComboDeny`, `tmtpComboBonus` 0.5, `tmtpHold`; `SituationalValuation.tmtpComboDeniesForge` walks the play effects of the other active-house cards in hand: steals, captures from the opponent, opponent losses, Doorstep's cap; tests in `ConditionalCardsAITest`): B = human rule (hold unless it steals 3+ or the hand combo denies the forge) **-3.17% ±0.81** (Seraphina -11.5, Kadence -5.0); C = no hold, combo only reorders (TMTP first) **+0.07% ±0.08**, the combo is almost never present (Kadence's same-house pieces are 2 Urchin + Nerve Blast). The cost is the hold itself, not the threshold; all switches stay off. Investigation (hypotheses H1-H10, results so far) in `docs/fidelity/tmtp-hold-investigation.md`; `tools/probe-deck.py --ai` runs an AI variant for the probed deck. Open: Smitheson's own claim of capping his bank at 7-8 against such decks (logs do not show it yet) | — | — | — | Smitheson vs Kadence probe 66% |
| 34 | **House choice ignores Too Much to Protect on spike turns** (owner note on the Kadence logs: Smitheson's Untamed combos took him from 3-6 to 13-15 amber in 4 of the 10 human games, exactly what the card punishes). Spike audit vs Smitheson (400 games): he starts a Kadence turn at 10+ amber about once per game, as in the human games; with Too Much to Protect in hand (108 of 390 such turns) Kadence chose Shadows in only 23 (21%). Cause: the house `deny` bonus relies on `amberControlThreat`, which looks for the word "amber" in the text, but Core text writes `<A>`, so it fires for 5 of 370 cards (54 steal/capture cards invisible; same blind spot as batch 18). `amberControlThreat` also feeds creature worth, where only ongoing effects belong, so it is left alone. New `AISettings.houseStealAware` (default **on**, `houseStealWeight` 0.3 per amber, cap 3.0): `houseSituation` adds the amber a "steal all but N" card in the house would take. Paired A/B, 15 decks with the card, 400 games each: **+1.02% ±0.29**, positive for all 15 (Kadence +3.2, Giulia +2.2, P. Crowe +1.8); combined with the batch-33 hold it falls to -0.73% ±0.82, so the hold stays off. Kadence vs Smitheson 30% -> 34%; spike turns with the card in hand now choose Shadows 62% (was 21%), amber stolen 121 -> 321. Test in `ConditionalCardsAITest`; full suite green (602) | `3996e4d6` (`docs/fidelity/20261206__03_31_41-ladder-cota-vs-a01ebb6a.txt`) | 0.9985 / 99.0% | 0.689 / 79.7% | no mover above ±0.9 (Giulia +0.9, Smitheson -0.9, Chang -0.7, Mehitabel -0.7). 0 failures/draws. Open: other cards invisible to `amberControlThreat` for the house denial bonus (Urchin, Nerve Blast, Charette; generic `<A>` detection untested) |
| 35 | **Generic `<A>` detection for the house denial bonus** (follow-up of batch 34: `amberControlThreat` sees the word "amber", Core text writes `<A>`, so 54 steal/capture cards never counted as denial in `houseSituation`). New `AISettings.houseDenialSymbol` (default **on**) + `TacticalAI.symbolAmberDenial`: text with `<A>` and steal / capture / "opponent loses" counts for the denial term ("steal all but N" excluded, credited by its steal size in batch 34); `amberControlThreat` itself untouched (it feeds creature worth). Paired A/B on the 18 decks with the most affected cards, 400 games each: **+1.74% ±0.73** at the existing `houseDenialBonus` 0.5 (14 of 18 up: Kadence +4.8, Giulia +3.5, Ingrid +3.5, Curtius +3.5, Violet +2.8, Smitheson +2.8; Mehitabel -1.2, Porthos -0.8). Weight curve, same decks: 0.25 +0.83 ±0.60, 0.5 +1.74 ±0.73, 1.0 +2.18 ±0.90, 1.5 +1.81 ±0.97, 2.0 +1.18 ±1.01: plateau near 1.0 with overlapping intervals, so the weight stays 0.5 (not tuned on noise). Test in `ConditionalCardsAITest`; full suite green (603) | `79ef6675` (`docs/fidelity/20261206__03_42_31-ladder-cota-vs-3996e4d6.txt`) | 0.995 / 97.6% | 0.674 / 78.8% | movers all downward and small (Headbutts -2.4, Vitositus -2.2, Quick Sycophant -2.2): every deck gets better at denial, so the all-pairs ladder barely moves (Smitheson -0.4, Kadence -0.7, Giulia +0.1) while the paired A/B gains are against default-AI opponents. 0 failures/draws |
| 36 | **Hysteria as a replay engine** (human Smitheson vs Giulia logs: 3 usable games of 11 files, 8 aborted at setup; engine behaved as keyteki everywhere, Smitheson's 9-13 banks were punished as in the sim). The human played Hysteria ("return each creature") on even boards (3 vs 3) right after Shooler, bouncing and replaying it for a second steal; the sim scored it as a pure wipe and discarded it on even boards (126 discards vs 70 plays in 300 games). New `AISettings.replayBounce` (default **on**, `replayValue` 0.6): `SituationalValuation.wipeImpact` credits our own bounced creatures that have a "Play:" effect (full credit for the active house, a third otherwise). Hysteria plays 70 -> 114, discards 126 -> 85, 84% of Hysteria turns replay a Play-creature. Paired A/B on the 2 decks running it, 600 games each: Giulia +1.3 ±1.6, Gold +1.2 ±2.1, all **+1.25% ±1.34** (neutral, kept as realism). Test in `KeyCheatAITest`; full suite green. Not done: the same replay value for Nature's Call (its own-creature picks live in the engine resolver, which has no AI settings) | `16f02f4d` | 0.9994 / 99.5% | 0.681 / 79.2% | no mover expected outside Giulia/Gold. 0 failures/draws |
| 37 | **Ether Spider: kill it, do not reap into it** (owner notes on the Smitheson vs Giulia games: Ether Spider was overwhelming, Smitheson's side spent even a bad turn killing it because it stores a lot of amber that is released when it dies). Sim audit (300 games): Ether Spider (power 7, deals no damage when fighting) kept an average of 7.8 captured amber at death; in 322 of 575 Smitheson turns with the spider on board he only reaped (2.4 reaps per turn, all captured) and never fought it. Two causes: (a) `scoreReap` valued a reap into a capturing creature at the full 1 amber; (b) a fight that cannot kill alone scored almost nothing, so the free hits that set up a kill never happened. New `AISettings.captureAwareReap` (default **on**, `capturedReapValue` 0.3) and `gangKill` (default **on**, `gangKillShare` 0.8, `gangKillMinCaptured` 3): a fight counts as a kill when the other ready active-house fighters finish the target this turn, only for targets that capture amber gains or hold 3+ captured amber (unrestricted gang kill was -2.06% ±0.82, restricted +0.00% ±0.25). Behaviour vs Giulia: turns reaping into the spider without fighting 322 -> 118, kills 130 -> 162, amber on the spider at death 7.8 -> 5.4, Smitheson 48% -> 50%. Paired A/B, 10 decks, 400 games: **-0.07% ±0.32** (neutral, kept as realism). Test in `KeyCheatAITest`; full suite green. Not done: bonus-icon amber is also captured by the spider (only reaps are discounted) | `58485613` (vs batch 36) | 0.9995 / 99.4% | 0.678 / 79.2% | no mover expected. 0 failures/draws |
| 38 | **Protector placement** (owner: a protector is played beside the creature it shields, and a valuable creature such as Ether Spider is kept in a corner until a protector arrives; the AI was asked to consider protection when placing). Audit with board scenarios: the existing `scoreCreaturePlacement` only scored a high-value creature played next to a protector already on a flank; a protector played next to an existing spider took flank 0 by default (Shadow Self / Yxilx next to a spider on the right flank went to the wrong side), and nothing kept the corner free. New `AISettings.protectorPlacement` (default **on**, `protectorPlacementBonus` 0.3): `TacticalAI.flankNeighborScore` gives a protector (taunt or `protectsNeighbors`) +0.3 for the flank beside an unprotected creature worth shielding (high value, captured amber, or a capture engine), and any other creature -0.3 for covering such a flank while a protector is in hand or the draw pile. Paired A/B, 12 decks, 400 games: **+0.06% ±0.69** (Giulia -1.8 ±2.5, Torsen +2.2 ±2.7; neutral, kept as realism). Test in `KeyCheatAITest`; full suite green. Not done: protectors are not credited for unlocking a protected spider by fight order | `e7f56727` (vs batch 37) | 0.998 / 99.0% | 0.681 / 79.3% | no mover expected. 0 failures/draws |
| 39 | **Nature's Call as removal for a loaded Ether Spider** (owner: against a protected spider they did not fight through the protector, they went for Nature's Call as soon as possible). Audit (300 Smitheson vs Giulia games): with Nature's Call in hand and a spider up, Smitheson played it 33% of the time (38% when the spider held 4+ captured amber), the same as the baseline 34%: the house `threat` term only recognised "return an enemy creature" text and the play score ignored what a bounce releases. New `AISettings.bounceCaptured` (default **on**, `bounceCapturedWeight` 0.4 per released amber, cap 2.5, `bounceEngineBonus` 0.5): `SituationalValuation.bounceValue` mirrors the resolver's top-3 enemy picks and adds the captured amber they release plus a stripped capture engine, to the play score and the house `threat` term. Behaviour: played with a spider up 33% -> 60%, with 4+ captured 38% -> 71%, Smitheson vs Giulia 50% -> 53%. Paired A/B on the 5 decks with the card, 600 games each: **+0.33% ±0.48** (neutral, kept as realism). Test in `KeyCheatAITest`; full suite green. Not done: the replay value of bouncing our own creatures with Nature's Call (resolver has no AI settings) | `a45cb89c` (vs batch 38) | 0.9997 / 99.8% | 0.681 / 79.3% | no mover expected. 0 failures/draws |
| 40 (experiment, **flag off**) | **Bank restraint against steal decks** (owner notes: Routine Job and Too Much to Protect punished any 6-8 amber lead, so Smitheson's side kept the bank down, even when it was not effective). `AISettings.bankRestraint` (default false, `bankRestraintWeight` 1.0): `SituationalValuation.bankExposurePenalty` charges each reap / bonus-icon amber that lands above a "steal all but N" card's threshold, times the chance a copy is in the opponent's hand (decklist minus visible cards). Paired A/B on 12 decks, 400 games: **+0.06% ±0.27**; the decision almost never changes at weight 1.0 (amber stolen from Smitheson unchanged at 6.1 per game), and at weight 3.0 he reaps 0.9 less per game while the amber stolen rises to 6.4 and his win rate falls 53% -> 49%. Cause: of the 5.2 amber stolen from Smitheson per game, Routine Job takes 3.4, Gateway to Dis 0.4, Bait and Switch 0.4 and Shooler 0.4, all flat steals that do not scale with the bank; Too Much to Protect is below 0.1. Holding back amber therefore avoids almost none of the loss, in line with the owner's own remark that it was rarely effective. Test in `KeyCheatAITest`; flag stays off, no ladder (default behaviour bit-identical). Open: a lever against flat steals would be forging sooner or spending amber, not capping the bank | — | — | — | — |
| 41 | **Grommid exit and timing** (owner notes: Grommid, "you cannot play creatures", was played only when it could be killed early, by fighting or by readying it with Squawker; the owner discarded it on a board disadvantage, when it could not be readied, or without a strong Mars board already out or played right before it). Audit (300 Giulia vs Smitheson games): Grommid was alive at game end in 40% of its plays, 2.8 cards were discarded while it lived, and its win rate when played was 44% against 49% for the deck. Two switches. (a) `grommidExit` (default **on**, `grommidStuckValue` 0.2, `grommidSquawkerShare` 0.5): fighting with Grommid no longer takes the dying penalty while creatures are stuck in hand, its death (or damage toward it) earns 0.2 per stuck creature, and the play penalty is halved when Squawker is in hand on a Mars turn; Giulia +0.80% ±0.84 over 2000 games. (b) `grommidTiming` (default **on**, `grommidPlayLastPenalty` 0.3, `grommidDiscardPenalty` 1.0, `grommidMinMars` 2, `grommidBehindMargin` 1.0): penalty 0.3 per same-house creature still in hand (play them first, Grommid last) and 1.0 when the board is behind (enemy worth more than ours by 1.0) or it cannot be readied (no Squawker) with fewer than 2 Mars creatures on board and in hand; on top of (a) **+3.00% ±1.43** over 2000 games (short +2.3, long +4.2). Behaviour (vs Smitheson, 300 games): cards discarded while Grommid lives 2.8 -> 1.8, Grommid discarded 0 -> 29 times, alive at game end 110 -> 100, average life 2.8 -> 2.4 turns, win rate when played 44% -> 49%, Giulia 49% -> 53%. Tests in `KeyCheatAITest`; full suite green. Only Giulia runs Grommid in the pool | `9859e9b4` (vs batch 39) | 0.997 / 99.0% | 0.688 / 79.7% | Giulia +2.3, nothing else above ±0.3. 0 failures/draws |
| 42 | **Arise! house choice** (owner: Charettes are returned to hand with Arise! on a Dis turn so they can be replayed for their captures, around Gateway to Dis). Measured on 300 Giulia vs Smitheson games: Arise! was played 380 times, 129 of them (34%) returning nothing (pip plays), and when a Charette sat in the discard pile the resolver's "house with most creatures in discard" rule chose Mars 50 times, Dis 12: returned Mars creatures cannot be replayed on a Dis turn. New AI hook `AIPlayer.chooseReturnHouse` (wired through `GameState.returnHouseChooser` like Masterplan's tuck) and `AISettings.ariseSmartHouse` (default **on**, `ariseReplayValue` 0.8, `ariseOffHouseShare` 0.5): each discarded creature is worth 0.5 + 0.5 per amber pip + 0.8 for a replayable Play effect + 0.03 per power, and creatures of off-active houses count half. Behaviour: with a Charette in the discard Dis is chosen 37 of 66 times (was 12), Charette plays 378 -> 464, Dis creatures returned 21 -> 54 times and replayed the same turn 20 -> 50, Giulia 53% -> 56%. Paired A/B on the 9 decks running Arise!, 600 games each: **+0.96% ±0.45** (8 of 9 up: Mehitabel +2.2, Obtuso +1.8, Gideon +1.5, Giulia +1.3). Test in `KeyCheatAITest`; full suite green. Not done: holding Arise! until creatures are in the discard (34% of plays are pip-only) and returning Charettes before Gateway to Dis | `4dc7d0a1` (vs batch 41) | 0.997 / 98.7% | 0.684 / 79.7% | Giulia +0.8, Martínez +0.7, Mehitabel +0.7, Obtuso +0.7. 0 failures/draws |
| 43 (measured, **no change**) | **Charette / Gateway to Dis order** (owner: return the Charettes to hand, wipe with Gateway, then replay them for their captures). 135 Gateway turns in 300 Giulia vs Smitheson games (batch 42 build): Gateway comes before any Charette play in 130 of them (96%; Charette before Gateway only 5), and Gateway > Charette or Gateway > Arise! > Charette is the usual shape, so the AI already wipes first and replays after. The loss left is own Charettes that were already on the board from earlier turns: 30 turns, 2.6 amber returned to the opponent each, about 0.26 amber per game, and nothing but a bounce effect could avoid it. Arise! returns nothing in 34% of its plays (pip plays); a hold-until-useful rule would cost those pips, and every hold variant so far (batches 7, 12, 14, 33) lost win rate, so none was built. Remaining ideas: Nature's Call / bounce replay of our own creatures, the Mars archive combo | — | — | — | — |
| 44 | **Arise! is a chain, not a pip** (owner: discarded it quite often; discards it unless the discard pile is good or a Gateway to Dis with 3+ or valuable own creatures will feed it, and archives it in archiving decks when no key cheat or scalable amber controller is a better pick). Two findings. (a) **Engine bug:** keyteki `Arise.js` gains the chain unconditionally, but our resolver returned early when the discard pile had no creature, so an empty Arise! cost nothing; it now gains its chain (test in `AnomalyBatch5Test`). Arise! also has no amber pip, so the 129 empty plays of batch 43's audit (34% of 380) were pure waste and the AI never discarded it (0 discards). (b) **AI:** `AISettings.ariseDiscardWhenDead` (default **on**, `ariseMinValue` 1.2, `ariseEmptyPenalty` 1.2, `ariseWaitPenalty` 0.8): the play is charged when the best house in the discard pile is worth less than 1.2 replay points (same replay value as the house choice: 0.5 + 0.5 per pip + 0.8 for a replayable Play effect + 0.03 per power); a Gateway to Dis (full wipe of the active house) in hand with 3+ own creatures or a valuable one adds those creatures to the projection, and when only that projection makes it worth playing it waits for the wipe (0.8). New AI hook `AIPlayer.chooseArchiveCard` (`GameState.archiveCardChooser`) and `archiveDeadArise` (default **on**): archive-from-hand effects hide key cheats first, then scalable controllers (steal all but N, Doorstep), then a dead Arise!, which is picked up from the archives once the discard pile is worth 1.2 raw points. Behaviour on Torsen vs Ingrid (300 games): Arise! plays 256 -> 122, plays with nothing to return 69 -> 3, discards 0 -> 91, archived 47 -> 71. Paired A/B on the 9 Arise! decks, 600 games: discard-when-dead **+0.39% ±0.82**, archive on top **+0.44% ±0.46** (the 6 archiving decks up, Giulia and Gideon unchanged). Tests in `KeyCheatAITest` and `AnomalyBatch5Test`; full suite green | `77d8e9ff` (vs batch 42) | 0.998 / 99.0% | 0.694 / 79.8% | no mover above ±1.0 (Martínez -1.0, D. Ewing -0.9: the chain now costs decks that played Arise! empty). 0 failures/draws |
| 45 | **Chain wipes must beat their chains** (owner: Gateway to Dis and other wipes gain chains, so a small board advantage for the opponent is not worth wiping, and with a lot of amber captured on our own creatures it is definitely not). Core chain wipes: Gateway to Dis (3 chains), Coward's End (3), Save the Pack (1); Arise! is no wipe. Audit (300 Giulia vs Smitheson games): 135 Gateway plays, 26 of them with the enemy ahead by at most one creature, and our own captured amber returned to the opponent in 28% of plays (3+ amber in 38 of them, 1.49 per play); the wipe valuation counted captured amber at only 0.5 and charged a flat 0.3 for the chains. New `AISettings.wipeChainAware` (default **on**, `wipeChainUnit` 0.4, `wipeCapturedWeight` 1.0): `SituationalValuation.wipeChainCost` = chains x 0.4 parsed from the card text, a wipe is unworthy unless its net worth beats that cost (replacing the old even-board leniency of `wipeByCount`, still needs 2+ enemy creatures), and captured amber on victims is a full point on either side. The house `threat` term uses the net after chains, and the Arise!-after-Gateway projection (batch 44) only counts a Gateway that would be worth playing. Behaviour (Giulia vs Smitheson, 300 games): Gateway plays 135 -> 66, discards 42 -> 113, plays with the enemy ahead by 0-1 creature 26 -> 0, own captured amber returned per play 1.49 -> 0.21, Giulia unchanged at 56%. Paired A/B on the 16 decks with a chain wipe, 400 games: **+0.72% ±0.68** at unit 0.4 (10 of 16 up; Ingrid +4.5, Gideon +2.8, Boxmon +1.8, Parthenia +1.8) and +0.52% ±0.62 at 0.3, so 0.4 was kept untuned. Replaces the batch-25 rule (even 5 vs 4 boards were wiped like the human Torsen games). Decision on that conflict: the even-board leniency is NOT kept for any deck; the owner's current statement is general and recent, while the Torsen evidence was about ten plays from one control deck. Revisit only with new human logs of wipes into even boards. Test in `KeyCheatAITest`; full suite green | `30ac1ae4` (vs batch 44) | 0.997 / 98.4% | 0.689 / 79.4% | Public Butcher +2.5, Patricia +1.7, Seraphina +1.4, González +1.2, Mustabos +1.1, Parthenia +1.1. 0 failures/draws |
| 46 | **Lost in the Woods choices and timing** (owner: the friendly picks are mandatory, so with creatures out and cheaper ones in hand play those first and shuffle them; shuffle a creature whose Play: effect is worth replaying or that has no role; with 0-1 creatures and no good Play: creature in hand play it first so only the enemy is shuffled; avoid shuffling enemy creatures whose Play: effect would hurt us again, unless amber sits on them). Found while auditing the worst S-tier decks (Quick Sycophant, Procione, 3 copies and 2): the engine took our cheapest by power and the enemy's strongest, and the play score was flat. New hook `AIPlayer.chooseShuffleTargets` (`GameState.shuffleChooser`) and `AISettings.shuffleSmart` (default **on**, `shuffleReplayValue` 0.6, `shuffleEnemyPlayHarm` 0.6, `shuffleWeight` 0.5, `shuffleCap` 1.2): friendly picks are the lowest keep value (worth + body - replay value of a Play: effect + released captured amber), enemy picks the highest worth (+ captured amber - harmful Play: effect); the play score adds gain - loss now + (loss after playing our hand creatures - loss now). Paired A/B, 11 decks with the card, 400 games: **+1.07% ±1.00** (Procione +6.0 ±4.5, Quick Sycophant +3.8 ±3.4, P. Crowe +3.5; none significantly negative). Behaviour: plays with 2+ own creatures out 85 -> 69 of ~210. Tests in `KeyCheatAITest`; full suite green. **Ablation of Quick Sycophant, card by card** (new switch `AISettings.avoidPlays="id|id"`: the cards are only discarded, default empty; 600 paired games each, baseline 29.2%): avoiding Lost in the Woods -7.3 ±3.4, Yxilx Dominator -6.0 ±3.6, Poison Wave -4.8 ±2.6, Key Abduction -4.8 ±2.6, Miasma -3.7 ±2.3, Chuff Ape -2.7 ±3.0, Piranha Monkeys -2.0 ±3.0, Mimicry -1.3 ±2.8, Save the Pack -1.3 ±1.4: every card earns its slot, none is a cost, so the deck's weakness (reaps 6.1 vs 9.1 per game) is structural (a control/attrition deck in a ~10-round race), not a misplayed card. The same ablation, 500 games each: **Procione** (baseline 41.8%) Deep Probe -10.0, John Smyth -10.2, Lost in the Woods -9.2, Too Much to Protect -8.8, Bigtwig -8.4, Nepenthe Seed -5.4, One Last Job -4.2, Giant Sloth -4.0, Ammonia Clouds -3.6, Sample Collection -2.6; **Fast Benedora** (41.6%) Key Abduction -24.8, Battle Fleet -18.6, Lost in the Woods -12.2, Murmook -8.6, Strange Gizmo -5.6, Effervescent Principle -3.4, EMP Blast -2.4, Save the Pack -0.6 (n.s.). Caveat: discarding any playable card costs its pip and body, so this ablation shows what each card contributes, not that the AI plays it well; it finds no card that costs win rate. Fast Benedora is a key-cheat burst deck (Key Abduction + Battle Fleet carry it), Procione and Quick Sycophant are attrition decks. **Owner tags** (destroyed / returns to hand / shuffles lines now end with the controller's name) and creature-loss audit (150 games, own turn vs enemy turn): Quick Sycophant plays 10.8 creatures per game against 12.5 and loses fewer (6.1 against 8.7, only 1.5 destroyed and 1.2 shuffled on its own turn), so wipes and shuffles do not explain its reap deficit (6.1 vs 9.1); Procione loses 8.3 against 8.2. What does cost reaps is the stun tax: Yxilx Dominator and Chuff Ape enter stunned (2.9 plays per game, 2.6 creature actions spent removing the stun). `tools/probe-deck.py` now slugs `(enters stunned)` plays with the card (it showed Yxilx with 0 reaps, an artifact). Closed: no card or sequencing misplay found for these decks | `7365b35e` (vs batch 45) | 0.997 / 98.4% | 0.704 / 80.3% | Parthenia +1.6, Quick Sycophant +1.2, Gonzalez +1.1, Olga +1.1, Procione +1.1. 0 failures/draws |
| 47 | **Mimicry and Nepenthe Seed picks and timing** (owner: Mimicry is worth holding while the opponent's discard has nothing great, and should copy the best card; the Seed should return great cards, and wait for the aember-control or explosion card of the turn so it can bring it back; steals only matter while the opponent has amber). Audit (200 Quick Sycophant / Procione games, logs now name the copied and returned card and the options): Mimicry always copied the **latest** action in the discard (Relentless Whispers, Labwork, ... at random) and was played 20 times with nothing to copy; the Seed returned from a fixed priority list, so **Key Abduction (59 of 183) and Full Moon (99 of 251) came back regardless of whether they could forge or had creatures to pay for**, and the Seed itself 17-23 times. New hooks `AIPlayer.chooseCopyTarget` / `chooseDiscardReturn` (`GameState.copyChooser` / `discardReturnChooser`) and `AISettings.discardPickSmart`, `mimicryHold` (`mimicryMinValue` 0.8, `mimicryKeep` 0.2), `seedTiming` (`seedMinValue` 0.8, `seedWaitMargin` 0.3), `pickValueWeight` 0.4, all default **on**. `TacticalAI.cardPlayValue` estimates the worth of playing a card now in amber: steals / captures / opponent losses only up to the opponent's amber, key cheats only when they forge (6) else 0.2, wipes by net worth after chains, damage/destroy only with enemy creatures, Miasma when the opponent is near a forge, Full Moon / Hunting Witch by creatures in hand, creatures by replay value, own cards plus their amber pips and a 0.6 factor off-house. Mimicry is penalised when its best copy is below 0.8 (and kept in hand rather than discarded), the Seed is not used on a dull discard and waits (-0.8) while a better action of the active house is in hand. Behaviour: Mimicry plays with nothing to copy 20 -> 0, Key Abduction returns by the Seed 59 -> 16, Full Moon 99 -> 6; Procione 40% -> 50% and Quick Sycophant 31% -> 30% in the 200-game probes (noise). Paired A/B on the 10 decks with either card, 500 games: **+1.68% ±0.93** (Everlasting +4.0, Fast Benedora +4.0, Gold +3.2, Quick Sycophant +1.8, Procione +1.8; none significantly negative). Tests in `KeyCheatAITest`; full suite green. Not done: Mimicry's copy also takes the original card's house/pips in keyteki (`playAsCopy`), not modelled | `0f4ff876` (vs batch 46) | 0.990 / 96.5% | 0.738 / 81.8% | Quick Sycophant +3.5, D. Ewing +2.5, Procione +1.7, Everlasting +1.6, Fast Benedora +1.6, Benedict -1.2. 0 failures/draws |
| 48 | **Spread damage + damage-based destruction, bound by tags** (owner: Piranha Monkeys should be played before Save the Pack on a board disadvantage, otherwise the pack is fodder unless many enemy creatures are already damaged; do it generically with tags on spread-damage cards and damage-based destruction, not card names). Audit (200 Quick Sycophant games): Save the Pack was played before the monkeys in 3 of 11 combined turns (own 2 vs enemy 3 with 0.6 worth damaged, then the monkeys), the AI never planned the pair, and the pack was already discarded 78 times against 23 plays. New data file `ai/damage-combo.txt` + `DamageComboTags`: `SPREAD ALL\|OTHER <damage> <P\|R>` (Piranha Monkeys, Poison Wave, Ammonia Clouds, Tendrils of Pain, The Common Cold, Hebe the Huge, Horseman of Pestilence), `PAYOFF_EACH` (Save the Pack), `PAYOFF_ONE` (Finishing Blow, Anomaly Exploiter); `DamageComboTagsTest` fails on any untagged card whose text spreads damage or destroys damaged creatures (11 reviewed exemptions with reasons). `AISettings.damagerCombo` (default **on**, `comboWaitPenalty` 1.0, `comboPlayBonus` 0.4, `deadChainWipeDiscard` 0.15): a PAYOFF_EACH waits (-1.0) while a spread source is usable this turn (a hand card of the active house, or a ready creature of it that can reap) and the spread-then-destroy net (every creature the damage touches dies, armor above the damage excepted, minus the chain) is above 0.3, i.e. a board disadvantage; the source is played / reaped first (+0.4); a PAYOFF_ONE with nothing damaged waits for any spread source; a soft chain wipe with no combo and too little damaged is preferred as discard fodder. Behaviour: pack-before-monkeys 3 -> 1 of 11 combined turns, pack discards 78 -> 79 (it was already fodder). Paired A/B, 8 decks with a tagged card, 800 games: **+0.05% ±0.19** (the decision is rare; Gold +0.5, D. Ewing +0.4, Fast Benedora -0.6 ±0.5), kept as realism. Tests in `KeyCheatAITest` and `DamageComboTagsTest`; full suite green. Not done: Omni sources (Longfused Mines) and Before-Fight / enters-play spreads (reviewed exemptions) | `1966befd` (vs batch 47) | 1.000 / 99.9% | 0.740 / 81.9% | no mover above ±0.1. 0 failures/draws |
| 49 | **Magda the Rat: play it only when the steal pays** (owner: not worth playing without a 2-amber advantage from the opponent, discard it instead; Magda steals 2 when played and the opponent steals 2 back when it leaves play). `AISettings.leaveStealGate` (default **on**, `leaveStealPenalty` 1.5, `leaveStealDiscard` 0.2; generic from card text: a Play steal paired with a Leaves Play opponent steal): below the gate the play is penalised and the card becomes preferred fodder. Two readings measured, paired A/B on the 4 decks with Magda (González, Lazzaro, Quick Sycophant, Smitheson), 800 games: **strict lead** (`leaveStealNeedsLead=true`: opponent amber - ours >= 2) **-3.62% ±1.10** (González -7.6 ±2.4, Quick Sycophant -3.2, Smitheson -3.0), so it stays off; **opponent bank** (`leaveStealNeedsLead=false`, default: the opponent has at least 2 amber to steal) **-0.28% ±0.68** (neutral, kept as realism). The strict reading loses because the 4-power elusive body and the early steal are worth more than the 2 amber it may give back in this AI-vs-AI race; if the owner meant the strict lead, flip the switch and expect about -3.6%. Test in `KeyCheatAITest`; full suite green | `6ee85f7d` (vs batch 48) | 0.999 / 99.4% | 0.736 / 81.7% | Quick Sycophant -0.6, Smitheson -0.5, Lazzaro -0.4, González -0.3. 0 failures/draws |
| 50 | **Three Fates is a wipe, valued by its real victims** (human Quick Sycophant vs Boxmon, 10 games in `~/Downloads/keyteki-companion`, QS won 7-3 against a sim rate of 29%; the owner's QS plan: no fights, speed up the deck with Seed/Mimicry and board control, Mars creatures enter stunned and die). Audit of what kills Yxilx Dominator: human 61% of plays destroyed (Three Fates 4 of 11 deaths) vs sim 37%; Three Fates was in no AI tag file and was played as soon as drawn: 132 plays in 200 sim games, 49% killed no QS creature, 23% killed only the owner's own creatures, 30% into an empty QS board (human: 8 plays, 1.25 QS creatures killed per play, none wasted). `DestroyMostPowerful` (the N most powerful creatures of both sides) is now understood by `SituationalValuation.wipeImpact` and tagged WIPE_SOFT (`three-fates`); `AISettings.mostPowerfulWipe` (default **on**). Behaviour (QS vs Boxmon, 200 games): Three Fates plays 132 -> 95, QS creatures killed per play 0.64 -> 1.08, plays that kill none 49% -> 17%, discards 39. Paired A/B on the 5 decks with the card, 600 games each: **+1.93% ±1.13** (Violet +3.7, Galilee Obtuso +2.8, Boxmon +2.7, Fignor +1.7, D. Ewing -1.2). Other findings of the human comparison, not changed: the sim's QS fights 3.1x per game (1.75 free kills) against 1.1 by the owner, Boxmon reaps 0.63 per round in the human games against 1.1 in the sim, Seed/Mimicry plays are about twice as frequent in the human games (2.1/1.9 vs 1.05/0.85 per game). Test in `KeyCheatAITest`; full suite green | `02e30906` (`docs/fidelity/20261213__03_12_27-ladder-cota-vs-6ee85f7d.txt`, vs batch 49) | 0.998 / 98.5% | see ladder doc | Galilee Obtuso +1.8, Boxmon +1.1, Violet +0.6. 0 failures/draws |
| 51 | **"Procione" audit** (owner checklist, 300 sim games). (1) **Upgrade targets:** the AI had no target logic (first creature in the list); `AISettings.upgradeTargeting` (default **on**): static upgrades (Jammer Pack) go to the creature expected to live longest (elusive +1.5, power, armor, not stunned), Reap: upgrades also want a ready creature; relative to the mean of our creatures. Jammer Pack on a 1-power Dust Pixie 11 -> 3, on Old Bruno 8 -> 33, Bigtwig 17 -> 27. (2) **John Smyth:** triggers 1.6 times per game, but "ready a non-Agent Mars creature" has a legal target only 12% of the time (John Smyth is an Agent, so are the other two; Qyxxlyx is the only non-Agent Mars creature in the deck). Engine bug: `Ready` readied the strongest candidate even when it was not exhausted (and was silent); it now readies an exhausted creature (non-stunned first) and logs "X readies Y" / "no exhausted creature to ready". (3) **Deep Probe read the hidden hand** (greedy = the house with most creatures in the opponent's hand); `deepProbeHouse` now guesses from public information: decklist creatures minus discard / purged / board, bucketed by 2 (near-equal houses tie, deck share breaks ties). Creatures discarded per play 1.70 -> 1.25, plays that hit nothing 5% -> 26%. (4) **One Last Job** (`AISettings.purgeOwnCreatures`, `purgeOwnCreatureValue` 2.0, **`purgeOwnDecks` = "Procione"**): penalty = (2.0 + worth) per own purged creature minus the steal; plays with Shadows creatures on board 56 -> 2. Deck-scoped on purpose: the paired A/B on 4 OLJ decks, 800 games each: Procione +0.4 ±1.5 (neutral), Curtius -3.1 ±2.0, Public Butcher -4.5 ±2.1, Porthos -2.0 ±1.7 (their Urchin boards make the purge profitable), so only the owner's deck follows the rule. (5) **Nepenthe Seed:** not held (92% of Seeds played are used on the next turn, artifacts enter exhausted; 16% never used because they are destroyed or the game ends); picks were the problem: Relentless Whispers was returned 45% of the time and played the same turn only 44% (off-house, and its conditional steal was valued as a full steal). `pickOffHouseFactor` 0.6 -> 0.4 and `pickConditionalStealShare` 0.4 (Whispers returns 158 -> 129, Full Moon 9 -> 17). Paired A/B on 6 Seed/Mimicry decks, 600 games: **+0.69% ±0.48** (Procione +1.5, Quick Sycophant +1.0). (6) **Untamed explosion:** 14.8% of Untamed turns gain 5+ amber (Shadows 12.4%, Mars 4.1%), mean 2.6 per turn, max 22; Full Moon gains 1.35 per play (0.0 with no creature in hand, 0.6 with one, 1.7 with two, 2.7 with three; 43% of plays have at most one creature), no change. Upgrade targeting + purge rule paired A/B on 6 decks: +0.19% ±0.75 (neutral). Tests in `KeyCheatAITest` and `Batch51Test`; full suite green | `34537fa0` (`docs/fidelity/20261213__03_36_46-ladder-cota-vs-02e30906.txt`, vs batch 50) | 0.996 / 98.3% | 0.745 / 82.3% | Gold +1.6, Galilee Engenhoso +1.2, Fignor +0.6; Procione unchanged (37%). 0 failures/draws |
| 52 | **Comaraven audit** (all 33 cards vs keyteki). **Engine bug, all decks:** the destroy and discard paths decided "the script already moved this card" by card **id** (`hand/archives/purged/library.contains`), so a destroyed card with another copy in any of those zones vanished from the game; Bad Penny also removed the wrong copy. Now tracked per instance (`InPlayCard.relocated`), tests `DuplicateCardZoneTest`; full suite green (632). **Open AI findings (408 probe games, not changed):** Dimension Door has no reap after it in 518/518 turns it is played (ablation +0.2% ±0.3: inert); Anomaly Exploiter destroys an own creature in 125/753 uses; Oubliette purges an own creature in 151/518 plays. All three weaken the deck. Ablations (600 games): Hunting Witch -18.8 ±3.8, Nature's Call -6.2 ±3.2, Dextre -3.7 ±3.3, Miasma -2.8, Oubliette -2.5, Deathquark and Exploiter 0 | `965c5f6b` (`docs/fidelity/20261213__14_00_28-ladder-cota-vs-f93f9250.txt`, vs `f93f9250`) | 0.993 / 98.1% | 0.678 / 79.6% | Gideon +2.5, Public Butcher +1.8, Chang +0.8, Boxmon -0.8; Comaraven 49.3 -> 49.6 (#30). 0 failures/draws |
| 53 | **AI fixes from the Comaraven audit** (both default on). `AISettings.reapStealTiming`: Dimension Door is played once the opponent's bank covers the creatures left to reap, then goes before them (`reapStealBonus` 3.0); before that the AI reaps normally, with nothing to gain the card is fodder, and an active Door makes a reap into an empty bank worth 0. `AISettings.ownRemovalGuard` (`ownRemovalPenalty` 2.0): a destroy/purge whose only legal targets are our own creatures is not played or used; derived from the effect data (`ai/RemovalTargets.kt`, new `CustomEffect.removal`), so it covers Oubliette, Anomaly Exploiter, Bouncing Deathquark, The Harder They Come, Hand of Dis. Paired A/B: Door **+2.00% ±0.84** (3 decks, 3000 games), removal **+0.81% ±0.34** (17 decks, 10200 games). Same 408 Comaraven seeds: own-creature purges 146 -> 0, own destroys by Exploiter 113 -> 0, reaps under Door 0 -> 228, win rate 43% -> 48%. Tests `ReapStealAITest`, `ReapStealAndOwnRemovalAITest`; full suite green | `c5f9ccd9` (`docs/fidelity/20261213__14_10_30-ladder-cota-vs-965c5f6b.txt`, vs batch 52) | 0.996 / 98.3% | 0.672 / 79.4% | Comaraven +2.1 (#30 -> #24), Chang -1.4, Gold -1.3, Riddle -1.3. 0 failures/draws |
| 54 | **Franca audit** (all 32 cards vs keyteki). **Engine:** Replicator triggers only a creature with a reap ability, own or granted by an upgrade (`CardScript.hasReapAbility/grantsReapAbility`; before: strongest other creature, >= 60 of 109 triggers did nothing); Guardian Demon may heal any creature (before: only if its strongest friendly was damaged, `Scope.ONE`); archive pickup is all or nothing (keyteki `HousePhase`; before: a subset, so key cheats and abducted creatures could be split). `AISettings.vezymaSelective`: Vezyma's "may archive" is declined unless replay + heal beat the lost body (before: always, itself in 154 of 535 reaps). `AISettings.useCountTiming` (play-timing `BEFORE_USE`: psychic-network, yxili-marauder): played before the ready creatures are used, held rather than discarded. Paired A/B: Vezyma **+3.63% ±1.02** (3 decks, 3000 games), timing **+1.76% ±0.57** (11 decks, 6600 games). Franca probe 35% -> 47%; Vezyma archives 535/535 -> 86/589 reaps, Psychic Network amber 24 -> 322, Yxili Marauder 56 -> 308. Tests `FrancaAuditTest`. Open: Library Access still does not purge itself. The build also held another session's in-progress AoA code; 840 matches between the 8 decks without affected cards are bit-identical to `c5f9ccd9` | `59ca7cb3` (`docs/fidelity/20261213__14_24_16-ladder-cota-vs-c5f9ccd9.txt`, vs batch 53) | 0.988 / 97.6% | 0.704 / 80.3% | Franca +6.0 (#43 -> #28), Ingrid -1.7, Public Butcher -1.6. 0 failures/draws |
| 55 | **Owner and opponent direction** (engine, found by the AoA session, all confirmed by failing tests first). (1) "Your opponent" resolved against the *active* player in `targetPlayer`, `stealAmber`, `gainAmberOpponent` and the manual scripts: on the other player's turn Grenade Snib made its own controller lose 2A. Now relative to the ability's controller. (2) Cards leaving play went to their controller's zones: destroyed taken-control creatures (discard), their upgrades, Vezyma / Biomatrix archives, bounced or returned upgrades. keyteki sends all of these to the **owner** (`Player.moveCard`, `ArchiveAction`); only abduction differs. Purge / archive of a creature now removes it from its controller's battleline (before: a taken creature stayed on board and was also purged). Replaces the AoA `discardToOwner` flag. (3) Swap Widget put the returned creature into hand twice. Tests `OwnerZoneTest` (5) | `9f76e138` (`docs/fidelity/20261213__14_37_24-ladder-cota-vs-59ca7cb3.txt`, vs batch 54) | 0.998 / 99.0% | 0.701 / 80.0% | K.A. Queen +3.6, Braggart +3.1, Public Butcher +2.5 (all run Grenade Snib); nothing else above ±0.5. 0 failures/draws |
| 56 | **Library Access and Dimension Door** (card rules vs keyteki). Library Access was never purged, drew a card for its own play, and a second copy did not add a second draw; it now purges itself (`PurgeSelf`; a Mimicry copy purges the Mimicry), draws only for other cards and stacks. Dimension Door's reap-steal ignored no-steal effects (The Vaultkeeper); the reaper now gets nothing, and `reapStealTiming` knows it. Tests `SelfPurgeAndReapStealTest` | `7b15475f` (`docs/fidelity/20261213__17_40_39-ladder-cota-vs-9f76e138.txt`, vs batch 55) | 0.992 / 97.6% | 0.686 / 79.2% | Fast Benedora -2.5, Eraz-Toth -2.1, Lazzaro -1.7, Franca -1.5, Obtuso -1.4, Chang -1.4 (all run Library Access). 0 failures/draws |
| 57 | **Creature "Action:" abilities were almost never used** (found auditing Trapper No Dapker: Noddy the Thief reaped 351 times and used "Steal 1" 6 times). Every non-Omni creature Action scored a flat 0.72 against 1.0+ for a reap. `AISettings.creatureActionByEffect` (default **on**) scores an amber-moving Action from its effect data on the reap scale: gain + `actionDenyShare` 0.5 per amber taken + forge urgency + `actionForgeDenyBonus` 1.0 when it stops a forge (Noddy, Pit Demon, Mindwarper, Phylyx, Giant Sloth; other Actions unchanged). Paired A/B, 25 decks, 15000 games: **+2.83% ±0.39** (Benedict +14.0, D. Ewing +6.5, Trapper and Ingrid +5.8, none negative beyond noise); deny share 0.2 -0.11 ±0.11, 1.0 +0.17 ±0.15, kept 0.5. Tests `CreatureActionAITest` | `45827faf` (`docs/fidelity/20261213__18_11_58-ladder-cota-vs-7b15475f.txt`, vs batch 56) | 0.982 / 96.3% | 0.680 / 78.9% | Benedict +5.8 (#36 -> #21), Violet +3.1, Seraphina +2.0, Kadence +1.9; Trapper 48.6 (#30: its opponents gained too). 0 failures/draws |
| D1 (AoA) | **First AoA AI coverage** (`AOA_PLAN.md` Phase D). Measured by forbidding one card at a time (`avoidPlays`): Swindle, Glimmer, Binate Rupture and other Alpha cards contributed nothing because the AI had no Alpha/Omega handling (it acted first, which makes Alpha cards illegal). `AISettings.alphaOmegaOrder` (default on): a worthwhile Alpha card goes first, an Omega card waits until nothing else is useful, Swindle replaces the turn only when the steal beats the actions given up. Paired A/B on 21 `aoa` decks, 600 games: **+4.79% ±0.64**, every deck up. `AISettings.aoaWipes` (default on, `ai/situational-cards-aoa.txt`): AoA wipes declare their victims (`wipe(...)`, `CustomEffect.victims`) and are valued like CotA wipes; 15 decks, 800 games: **+2.84% ±0.67**. Both only touch AoA cards and keywords. Tests `AlphaOmegaAITest` | `6a82c62f` (`aoa`), `aa197c49` (`all`); `cota` `c6306bec` is bit-identical to `45827faf` | `aoa` 0.966 / 93.3% | 0.59 -> 0.61 (`aoa`) | Trapfold +4.7, Castipar -4.0, Chopibro +3.6, Grimolfr +1.0. 0 failures/draws. Measured without the unfinished fight-timing work |
| 58 | **Fight cards** (found auditing The Braggart). **Engine:** Follow the Leader / Brothers in Battle let off-house creatures reap and use actions; keyteki `canFight` grants fighting only. **AI:** they and Warsong were played after the creatures had already reaped (Follow the Leader 81% and Warsong 95% of plays had no fight after). `AISettings.fightTiming` (default **on**, play-timing `BEFORE_FIGHT`, also Loot the Bodies / Take Hostages): played before the fights they open or pay for, not without a worthwhile one, and Warsong adds its amber to fight scores. Braggart probe: 6% / 18% with no fight after. Paired A/B, 9 decks, 10800 games: **+0.45% ±0.44** (Zoe +2.3). Tests `FightTimingTest` | `9eae9cd0` (`docs/fidelity/20261214__02_23_38-ladder-cota-vs-45827faf.txt`, vs batch 57) | 0.998 / 99.0% | 0.676 / 78.8% | Chang -2.6, Braggart -2.2, Khan -1.4 (lost the illegal off-house reaps). 0 failures/draws |
| 59 | **Pointless artifact uses** (same Braggart audit): Cannon was fired when only the controller's own creatures could be hit (97 of 703 uses) and Dominator Bauble activated with no ready creature (costs amber against Tentacus). Both are now left alone, under the existing `ownRemovalGuard` switch, so there is no isolated A/B. Braggart probe: own-creature Cannon hits 97 -> 4, Bauble uses 1170 -> 304, win rate unchanged (18%). Tests `PointlessArtifactUseTest` | `3c4ff125` (`docs/fidelity/20261214__02_26_44-ladder-cota-vs-9eae9cd0.txt`, vs batch 58) | 1.000 / 99.9% | 0.677 / 78.9% | none above ±0.2. 0 failures/draws |
| 60 | **Poison** (engine, found checking the AI fight forecast): a poisonous fighter destroyed the original defender even when armor absorbed the damage, a ward blocked it, or it was redirected (Shadow Self survived and its neighbor died). keyteki `ApplyDamageAction` destroys only a creature that takes damage; now poison follows the damage. Tests `PoisonDamageTest` | `33d35bac` (`docs/fidelity/20261214__03_02_26-ladder-cota-vs-3c4ff125.txt`, vs batch 59) | 1.000 / 99.8% | 0.674 / 78.8% | none above ±0.2. 0 failures/draws |
| 61 | **Maverick and anomaly houses** (engine and AI): plays, discards, cards entering play, house-based effects and most AI heuristics read the printed house, so a maverick could not be played on its own house turn. `CardLibrary.cardData(id, deck)` now gives the house the deck lists; use it wherever the house of a card in hand, discard or deck matters. No pool deck has one, so this matters for rate-a-deck. Tests `MaverickHouseTest` | `0d448697` (`docs/fidelity/20261214__03_06_17-ladder-cota-vs-33d35bac.txt`, vs batch 60) | 1.000 / 100% (identical) | 0.674 / 78.8% | none. 0 failures/draws |
| 62 | **One copy of the fight rules**: the AI forecast (and `effectUseScore`, which picks uses for effects like Anger) had their own damage rules and had drifted: assault against an elusive creature, hazardous killing the attacker first, ward, immunity, bonus damage, redirects. `engine/action/FightRules` now holds them; `ActionExecutor.fight` applies them and `preview` reads them (triggered abilities are not simulated). Tests `FightPreviewTest` compare each preview with a real fight | `7536ccbc` (`docs/fidelity/20261214__03_08_34-ladder-cota-vs-0d448697.txt`, vs batch 61) | 0.999 / 99.1% | 0.671 / 78.5% | Parthenia -1.1, Martínez -1.0, Mehitabel -0.9. 0 failures/draws |

Key-cheat hold: three hold variants (batches 11, 12, 14) did not help; hypotheses H1-H8 (H8 = the human sample itself: self-play, moderate skill, few games) and the test plan (noise floor, cheat funnel, explosion-turn audit, sequencing, tag quality, paired A/B) are in `docs/fidelity/key-cheat-hold-investigation.md`. Steps 0-3 are done (noise floor ±0.5 sd / 2.5 max range across seeds; cheat funnel; explosion-turn and sequencing audits, results in the doc); batches 15-17 above came out of them. Set-wide audit: `python3 tools/play-order-audit.py --matches 600` (families DRAW/READY/PER_PLAY/STEAL, see the doc). Step 5 done (batch 19): the always-hold rule loses win rate with working bursts too. Left: Step 4 (tag quality, only matters if a hold is ever revisited), opponent-threat reading (H7), DRAW-first measurement.

Masterplan/Key Charge gap: fixed in batch 5.

Remaining PARTIAL cards after batch 6: Spectral Tunneler (flank status) and Spangler Box (purged creatures return to hand, not play). Torsen/Gold are NOT explained by partial cards (control-play valuation is the suspect).

## Project Goal

Build a Kotlin + Spring Boot + PostgreSQL service that imports KeyForge decks, simulates AI-vs-AI matches, and produces deck performance ratings. The source of truth is the neighboring **keyteki** repository at `~/work/keyteki/master-vault-data` plus the docs in `docs/`.

## Tech Stack

- Kotlin 1.9.25, JDK 21
- Spring Boot 3.3, Gradle 8.5 (wrapper included)
- PostgreSQL 16 via Flyway migrations
- Tests: JUnit 5, AssertJ, embedded PostgreSQL (`io.zonky.test:embedded-postgres`)
- Container runtime: Docker or Podman (`docker-compose.yml` uses `docker.io/library/postgres:16-alpine`)

## Quick Commands

```bash
# Start Postgres
podman-compose up -d      # or docker compose up -d

# Build & test
./gradlew build           # compile + test + package
./gradlew test            # unit + integration tests
./gradlew build -x test   # compile only

# Run the app
./gradlew bootRun

# Smoke-test the running app (~5 s, ~30 checks, tears down its own data; see "Smoke test" below)
python3 tools/smoke-test.py

# Rerun the cota ladder in one call (blocking ~40 s; writes nothing itself)
tools/rerun-ladder.sh | jq

# generate the reports from new ladder
python3 tools/ladder-report.py <batch-uuid>

# generate comparison table
python3 tools/ladder-compare.py <old-batch-uuid> <new-batch-uuid>

# publish both in one step: standings (docs/deck-pool/<pool>-ladder.md) + comparison vs the
# previous ladder over the same pool/config (auto-detected from .simulations/), tiers included
tools/ladder-publish.sh [batch-uuid] [prev-batch-uuid] [pool=cota]
  # no args = the latest two completed multi-deck batches on disk (failed-match runs are
  # skipped as baselines); one arg = previous ladder auto-detected by same pool/config

# Clean up .simulations/: delete old batches, keep the newest 5 per ladder deck set that produced a fidelity
# report (fidelity-cards.json); pools/ and the kept batches' files are untouched.
# -PsimKeep=N to keep more, -PsimDryRun=true to preview. Old batches are ranked by
# batch.json completedAt; ladder-compare baselines need them, so keep those you still compare.
./gradlew cleanSimulations

# CLI examples
./gradlew bootRun --args "import-deck-file src/test/resources/decks/cota-deck.json"
./gradlew bootRun --args "import-deck <master-vault-uuid>"
./gradlew bootRun --args "simulate <deck-a> <deck-b> [seed] [aiA] [aiB]"
./gradlew bootRun --args "mass-simulate <deck-a> <deck-b> <match-count> [aiA] [aiB] [recordLogs]"
```

## REST API

The app runs on `http://localhost:8080`.

### Decks

- `POST /api/decks/import/{uuid}` — import a deck from the Master Vault.
- `POST /api/decks/{uuid}/rate?matchesPerPairing=30&baseSeed=0&ai=tactical&addToPool=false` — "rate my new deck":
  imports it if missing, rates it against its set pool (`341 → cota`, `435 → aoa`) and against `all`, and lists its
  cards that are not `FULL`. Returns `set` and `all` scores; they have different medians, so compare across sets only
  on `all`. CLI: `./gradlew bootRun --args="rate-deck <uuid> [matches] [--add-to-pool]"`.
- `GET /api/decks` — list imported decks.
  - Query params (optional, combine freely):
    - `name` — case-insensitive substring match on deck name.
    - `house` — filter to decks that include this house (e.g., `Dis`, `Untamed`).
    - `expansion` — filter by expansion id (e.g., `341` for CotA).
- `GET /api/decks/{uuid}` — full deck details (cards included).

### Simulation

- `GET /api/simulate/{deckA}/{deckB}?seed={seed}&aiA={ai}&aiB={ai}` — run an AI-vs-AI match. Returns a slim summary by default.
  - Optional `aiA` / `aiB` values: `tactical` (default), `greedy`, `random`, `aggressive`, `economic`.
  - Summary includes `statistics` with counts for reaps, fights, abilities, cards played/discarded, keys forged, and houses chosen.
- `GET /api/simulate/{deckA}/{deckB}?seed={seed}` with header `X-Debug: true` — return the full verbose game state, fidelity log, and match statistics.

### Mass Simulation

- `POST /api/mass-simulations` — start an async batch of matches between two decks.
  - Request body: `{ "deckUuidA": "...", "deckUuidB": "...", "matchCount": 100, "aiA": "tactical", "aiB": "tactical", "recordLogs": true, "baseSeed": 12345 }`
  - Returns `202 Accepted` with the batch metadata (status starts as `PENDING`).
- `GET /api/mass-simulations` — list all batches.
- `GET /api/mass-simulations/{uuid}` — get batch details plus aggregate results
  (includes a `fidelity.cards` section with play-weighted per-card fidelity, worst-proven first).
- `GET /api/mass-simulations/{uuid}/matches` — list per-match results.
- `GET /api/mass-simulations/{uuid}/matches/{id}/logs` — get the debug log + fidelity log for one match.

Batch status values: `PENDING`, `RUNNING`, `COMPLETED`, `FAILED`.
Batch type values: `TWO_DECK`, `MULTI_DECK`.
Results and logs are stored on disk under `.simulations/` (gitignored), not in Postgres.

### Multi-Deck Round-Robin & Ratings

- `POST /api/mass-simulations/multi` — start an async round-robin across a pool of decks.
  - Header `X-Debug: true` — opt-in per-match verbose log storage (off by default).
  - Request body: `{ "deckUuids": ["...", "..."], "matchesPerPairing": 10, "ai": "tactical", "seatAlternation": true, "baseSeed": 12345, "concurrency": null }`
  - Runs `matchesPerPairing` matches per unordered deck pair; seats alternate per match so first-player bias cancels; deterministic seeds are `baseSeed + globalTaskIndex`.
  - Matches execute in parallel on bounded virtual-thread workers (default concurrency = available processors); per-match failures are recorded as `failedCount` without failing the batch.
  - `IllegalArgumentException` validation errors return `400` via `RestExceptionHandler`.
- `POST /api/mass-simulations/{uuid}/tier-validation` — body `{"tiers": {"<deckUuid>": 6.0, ...}}` (higher = better, e.g. S+=6 … Z=0); returns Spearman rank correlation and pairwise agreement between the ladder's Aember Scores and your hand-assigned tiers (needs ≥ 3 labeled decks). Use it to check whether the rating tracks real strength.
- `GET /api/mass-simulations/{uuid}/ratings` — deck ratings (multi-deck batches only):
  - Win/loss/draw record, raw win rate with ±95% margin, strength of schedule (SoS), Bradley-Terry strength (max-likelihood iterative fit, draws count as half wins, smoothing 0.5), **Aember Score** = `50 + 12.5 * ln(r_i / r_median)` (`AemberScale`, scale v2: ~1 point ≈ 2pp win-rate edge near the median; stored `ratings.json` with an older `scaleVersion` is recomputed on read; pool snapshots in `.simulations/pools/` predating v2 stay on the legacy `10·log10` scale), percentile, and a `lowConfidence` flag (< 20 games), plus `aemberScoreLow` / `aemberScoreHigh` — a 95% stratified-bootstrap interval (200 resamples, seeded) on the Aember Score.
  - Ratings are computed at batch completion and persisted as `ratings.json` in the batch directory; the endpoint serves the stored copy and lazily backfills older batches.

### Ladder Rerun (one call)

- `POST /api/ladder/rerun` — **synchronous** one-call ladder rerun (blocks until the batch completes; ~40 s for the full cota pool at the documented defaults). Starts a round-robin batch over a named pool, waits for it, and returns health stats, ratings, a comparison against the previous completed ladder over the same pool, and tier validation in one response. All parameters optional (defaults shown):
  - `{ "pool": "cota", "matchesPerPairing": 30, "baseSeed": 12345, "ai": "tactical", "seatAlternation": true, "concurrency": null, "tiers": null, "tiersFile": null, "timeoutSeconds": 1800 }`
  - Tier labels resolve in order: explicit `tiers` map → `tiersFile` path (must stay under `docs/deck-pool/`) → `docs/deck-pool/{pool}-tiers.json` when it exists; missing labels skip the validation silently, but a **broken** label source (malformed file, fewer than 3 labeled decks) is surfaced as `tierValidationError` instead of vanishing.
  - `comparison` finds the latest completed multi-deck batch with the **same pool and the same configuration** (`matchesPerPairing`, `ai`, `seatAlternation`) and reports rank correlation, pairwise agreement, the previous run's config, and the 6 biggest Aember-Score movers (±3). A smoke run with different parameters can therefore never become the baseline of a full ladder.
  - `timedOut: true` marks a partial result; on timeout the response stops at the status/health fields (no ratings, comparison, or tier validation are read from a still-running batch).
  - Only one rerun runs at a time: a second concurrent call returns **409** (`LadderInProgressException` via `RestExceptionHandler`). The single-flight guard lives in `LadderService.rerunInProgress`.
  - Response shape: `{ pool, batchUuid, status, timedOut, matchesPerPairing, baseSeed, ai, completedCount, failedCount, draws, avgRounds, declaredFidelity, verifiedFidelity, comparison: { previousBatchUuid, previousMatchesPerPairing, previousAi, rankCorrelation, pairwiseAgreement, biggestMovers }, tierValidation: { decksCompared, spearman, pairwiseAgreement } | null, tierValidationError: string | null, ratings: [DeckRatingDto…] }`
  - `IllegalArgumentException` validation errors return `400` via `RestExceptionHandler`.
- `tools/rerun-ladder.sh` — CLI wrapper: single curl with the documented defaults; env overrides `POOL`, `PAIRINGS`, `SEED`, `AI`, `TIMEOUT`, `BASE_URL` (e.g. `tools/rerun-ladder.sh | jq`).

### Teardown

- `DELETE /api/mass-simulations/{uuid}` — delete a finished batch and its on-disk artifacts (`204`; `400` if unknown or still `PENDING`/`RUNNING`).
- `DELETE /api/pools/{key}` — delete a pool file and its stored rating snapshots (`204`; `400` if unknown). Seeded pools such as `cota` re-seed lazily from `{key}-pool.txt` on the next read, but their rating history is gone.

### Smoke test (one command)

`python3 tools/smoke-test.py` hits ~30 checks across decks, single simulation, two-deck and multi-deck batches, ratings, tier validation, pools, rating history and a tiny ladder rerun (~5 s) against `http://localhost:8080`. It uses decks **already imported** (needs ≥ 3; it never calls the Master Vault unless you pass `--import <uuid>…`), creates a temporary `smoke-xxxxxxxx` pool and a few small batches, and **tears everything down** through the DELETE endpoints. Exit code 0 = all passed. Options: `--base-url URL`, `--keep` (skip teardown, prints what was kept), `--skip-ladder`, `--import UUID…`. Standard library only. Start the app first (`./gradlew bootRun`, Postgres up).

### Deck Pools

Named pools (`cota`, `aoa`) back single-deck rating. `all` is not stored: it is the union of the pools in
`aember.pools.all-members` (default `cota,aoa`), its tier labels are merged from theirs (set-relative, so indicative
only), and add, remove and delete on it are rejected. `POOL=aoa|all` works with `tools/rerun-ladder.sh`, and
`tools/ladder-publish.sh <batch> <prev> <pool>` publishes them. Pools persist as `.simulations/pools/{key}.json`
and seed lazily from `{aember.pools.seed-dir}/{key}-pool.txt` (default dir = working dir; `cota-pool.txt`).
Card coverage of the cota pool vs the full Core catalog (which of the 370 cards never appear in a
ladder game, per-house, with the cheapest already-imported candidate decks): `docs/deck-pool/cota-pool-coverage.md`.

- `GET /api/pools/{key}` — pool members.
- `POST /api/pools/{key}/decks` — add an imported deck (body `{"deckUuid": "..."}`); creates the pool if unknown.
- `DELETE /api/pools/{key}/decks/{deckUuid}` — remove a deck.
- `POST /api/pools/{key}/ratings/{deckUuid}?matchesPerPairing=10&baseSeed=0&ai=tactical` — synchronous
  single-deck rating: plays the deck against every pool member (parallel virtual threads, seat
  alternation, ~1s for 220 matches), returns raw record + per-opponent results, and — when a completed
  multi-deck ladder batch covers the pool — an anchored rating: the ladder's stored results plus the
  fresh matches are refit via `RatingAggregator.ratings`, Aember Score anchored on the pool median
  (directly comparable with the ladder), with `aemberScoreLow/High` bootstrap bounds and a `timeouts` count
  (round-limit games counted as draws; a high share compresses differences). Snapshots saved to `.simulations/pools/{key}/ratings/`.
- `GET /api/pools/{key}/ratings/{deckUuid}` — history of stored snapshots.

### curl Examples

```bash
# Import a deck from the Master Vault
curl -X POST http://localhost:8080/api/decks/import/{master-vault-uuid}

# List imported decks
curl "http://localhost:8080/api/decks"

# Filter decks by house and expansion
curl "http://localhost:8080/api/decks?house=Dis&expansion=341"

# Get full deck details (cards included)
curl "http://localhost:8080/api/decks/{deck-uuid}"

# Run a single AI-vs-AI match (slim summary)
curl "http://localhost:8080/api/simulate/{deck-a-uuid}/{deck-b-uuid}?seed=42&aiA=tactical&aiB=tactical"

# Run a single match with full verbose log and fidelity data
curl -H "X-Debug: true" "http://localhost:8080/api/simulate/{deck-a-uuid}/{deck-b-uuid}?seed=42"

# Start an async mass-simulation batch
curl -X POST http://localhost:8080/api/mass-simulations \
  -H "Content-Type: application/json" \
  -d '{
    "deckUuidA": "{deck-a-uuid}",
    "deckUuidB": "{deck-b-uuid}",
    "matchCount": 100,
    "aiA": "tactical",
    "aiB": "tactical",
    "recordLogs": true,
    "baseSeed": 12345
  }'

# Poll the batch until status is COMPLETED or FAILED
curl "http://localhost:8080/api/mass-simulations/{batch-uuid}"

# List per-match results
curl "http://localhost:8080/api/mass-simulations/{batch-uuid}/matches"

# Get debug log + fidelity log for match #1
curl "http://localhost:8080/api/mass-simulations/{batch-uuid}/matches/1/logs"

# Start an async multi-deck round-robin ladder
curl -X POST http://localhost:8080/api/mass-simulations/multi \
  -H "Content-Type: application/json" \
  -d '{
    "deckUuids": ["{deck-1-uuid}", "{deck-2-uuid}", "{deck-3-uuid}"],
    "matchesPerPairing": 10,
    "ai": "tactical",
    "seatAlternation": true,
    "baseSeed": 12345
  }'

# Get deck ratings for a multi-deck batch (persisted as ratings.json)
curl "http://localhost:8080/api/mass-simulations/{batch-uuid}/ratings"

# Deck pools: view members, add a deck, rate a single deck against the pool
curl "http://localhost:8080/api/pools/cota"
curl -X POST http://localhost:8080/api/pools/cota/decks \
  -H "Content-Type: application/json" \
  -d '{ "deckUuid": "{master-vault-uuid}" }'
curl -X DELETE http://localhost:8080/api/pools/cota/decks/{deck-uuid}

# Rate a deck synchronously against the pool (~1s); anchored Aember Score
curl -X POST "http://localhost:8080/api/pools/cota/ratings/{deck-uuid}?matchesPerPairing=10&baseSeed=0&ai=tactical"

# History of stored rating snapshots for a deck
curl "http://localhost:8080/api/pools/cota/ratings/{deck-uuid}"
```

## Architecture

Hexagonal / ports-adapters layout:

```text
src/main/kotlin/com/aember/analyzer/
  domain/              # Pure business logic
    model/             # Deck, CatalogCard, enums
    engine/            # Rule engine, actions, DSL, fidelity
    ai/                # AI policy implementations
    ports/             # Driven/driving ports
  application/         # Use-case services
  infrastructure/      # DB adapters, config, seeding
  adapter/             # REST controllers, CLI runner
```

## Current State

### What works
- PostgreSQL catalog seeded with Core set (`CotA`, expansion 341) card definitions.
- Master Vault deck import by UUID or local JSON file; decks persisted via JPA.
- Full turn structure: setup, key phase, house phase, main phase, ready/draw/end phases.
- Creatures enter play **exhausted** (per keyteki `PutIntoPlayAction`), except when a card says otherwise: Speed Sigil readies the first creature played each turn and Silvertooth readies itself. Out-of-turn plays (e.g. `playTopCard` effects) also enter exhausted.
- Forge cost is computed via `ForgeRules.keyCost`: base 6 plus registry-driven static modifiers (e.g. Jammer Pack +2A, Titan Mechanic −1A on a flank) and one-turn bonuses (e.g. Lash of Broken Dreams +3A via `keyCostNextTurnBonus`).
- Turn denial flags on `PlayerState`: `cannotFightNextTurn` (Fogbank) suppresses fight actions for the flagged player's next turn; `deniedHouseNextTurn` (Control the Weak) and `skipsForgeNextTurn` (Miasma) work the same way.
- Six-name rule: a player can play/use/discard at most 6 cards with the same name per round.
- Rule engine handles Core-set keywords:
  - `alpha`, `omega`, `elusive`, `skirmish`, `taunt`, `hazardous`, `assault`, `deploy`
  - `deploy` currently only allows flank placement (no in-line placement yet).
- Zones: `archives`, `purged`, `chains`.
- AI players: `RandomAI`, `GreedyAI`, `TacticalAI` (default) with configurable profiles (`default`, `aggressive`, `economic`).
  - `TacticalAI` scores houses with a small tempo penalty for no-creature turns (except chain-synergy houses like Library Access), boosts chain cards (Library Access / Wild Wormhole), penalizes removal into empty boards, and places high-value creatures next to protectors (taunt / Shadow Self).
  - Phase 6a situational (wipe) valuation sits behind `AISettings.situationalValuation` (default **true** since the wipe audit — see "Wipe-card audit"; keep-value off). When enabled, wipe-tagged cards (`WipeValuation`, tags in `src/main/resources/ai/situational-cards.txt`) take a waste penalty for wiping an own-ahead or empty enemy board, and wipes are kept over fodder while another card of their house is in hand.
- Match statistics tracked during simulation (reaps, fights, abilities, plays, discards, keys forged, houses chosen).
- Deterministic match simulation via seeds.
- REST endpoints and CLI commands for import and simulation.
- Deck query API: list, filter (by name, house, expansion), and retrieve by UUID.
- Async mass-simulation harness: run `N` matches between two decks, store aggregate results and per-match debug logs on disk under `.simulations/`.
- Multi-deck round-robin harness: parallel virtual-thread execution, seat alternation, per-deck/per-pair aggregates, and Bradley-Terry `Aember Score` ratings via `GET .../ratings`.
- CLI: `mass-simulate-decks <deck-list-file> <matches-per-pairing> [ai] [seed] [--debug-logs]` (default seed 0, deterministic).

### DSL / Card Coverage

- `domain/engine/cards/CoreSetDslCards.kt` contains ~368 of 370 Core cards generated from `tools/generate-core-cards.py`.
- Manual overrides live in `domain/engine/cards/CoreCards.kt`: `BadPenny`, `Anger`, `Drumble`, `EtherSpider`, `ShadowSelf`, `SpeedSigil`, `ControlTheWeak`, `Miasma`, `TendrilsOfPain`, `Arise`, `Silvertooth`, `YxilxDominator`, `JammerPack`, `BiomatrixBackup`, `LashOfBrokenDreams` (keys +3A next turn via `keyCostNextTurnBonus`), `TooMuchToProtect` (steal all but 6), `Fogbank` (no fights next turn via `cannotFightNextTurn`), plus two manual DSL lists (`marsEngineDslCardOverrides`: Key Abduction, Battle Fleet, Commpod, Phosphorus Stars, Zyzzix the Many, John Smyth; `keyCheatDslCardOverrides`: Key Charge, Chota Hazri, Key of Darkness, Epic Quest — all forge keys outside the forge phase via the `ForgeKey` effect).
- `CardScript` exposes static-ability hooks so generic engine code never checks card names:
  - `cardEntersReady()` — e.g. Speed Sigil, Silvertooth.
  - `cardEntersStunned()` — e.g. Yxilx Dominator.
  - `redirectsNeighborDamage()` — e.g. Shadow Self.
  - `capturesOpponentAmberGains()` — e.g. Ether Spider.
  - `protectsNeighbors()` — used for placement; e.g. Shadow Self (also `taunt` keyword is checked directly).
  - `modifyFightDamage(...)` — e.g. Ether Spider, Shadow Self.
  - `staticEffects()` — persistent static effects evaluated by `EffectRegistry` (power/armor/keyword auras, key-cost modifiers); DSL cards use `persistent { ... }`; e.g. Jammer Pack.
  - `archivesAttachedCreatureOnDestroyed()` — upgrade; e.g. Biomatrix Backup.
- Supported triggers: `Play`, `Reap`, `Fight`, `Before Fight`, `After Fight`, `Before Reap`, `After Reap`, `Destroyed`, `Action`, `Omni`.
- Supported effect types in `domain/engine/dsl/Effect.kt`:
  - `GainAmber`, `GainAmberOnTriggerThisTurn`, `DrawOnCardPlayThisTurn`, `StealAmber`, `CaptureAmber`, `LoseAmber`, `GainAmberOpponent`, `LoseAllAmber`, `GainAmberEqualToOpponentKeys`
  - `DealDamage`, `Destroy`, `DestroyMostPowerful`, `DestroyLeastPowerful`, `DestroyWeakCreatures`
  - `Draw`, `DiscardRandom`, `DiscardTopDeck`
  - `ReturnToHand`, `ReturnFromDiscardToHand`
  - `Archive`, `ArchiveTopDeck`, `ArchiveFromDiscard`, `ArchiveFromHand`
  - `Purge`, `PurgeFromDiscard`
  - `Heal`, `Ready`, `Exhaust`
  - `Fight`, `ReadyAndFight`, `ReadyAndUse`, `UseCreature`
  - `PlayTopCard`, `PlayTopCardOfHouse`, `AddTopCardOfHouseToHand`, `SwapDeckAndDiscard`, `ShuffleHandAndDiscardIntoDeck`
  - `Stun`, `Unstun`
  - `GainChains`, `LoseChains`
  - `DenyHouseNextTurn`, `TakeControlUntilEndOfTurn`, `TakeControlOfEnemyFlankCreature`
  - `SkipForgeNextTurn`, `ReturnCreaturesOfHouseFromDiscardToHand`
  - `ReturnAllCreaturesOfHouseToHand`, `ForgeKey`, `DrawPerCardInHand`, `ReadyCreaturesOfHousePerCardInHand`, `AddPowerCounters`, `SacrificeSelf`
  - `Sequence`, `Conditional`
  - Event-reaction effects (Phase 2.2): `LoseAmberOpponent`, `EventSideGainsAmber`/`EventSideLosesAmber` (+ `EventSubject`), `StealFrom`, `ActivateTurnReaction`, `ReadyHost`
- Event bus (`domain/engine/events/`): typed `GameEvent`s (`CardPlayed`, `CreatureEnteredPlay`, `CreatureReaped`, `FightResolved`, `CreatureDestroyed`, `CardLeftPlay`, `KeyForged`) dispatched by the stateless `EventBus` to `CardScript.onEvent`; DSL `reaction(...) { ... }` with `subscription = true` for turn-scoped reactions (game-level `TurnScopedReaction` list, cleared at end of turn).
- Supported conditions in `domain/engine/dsl/Condition.kt`:
  - `OpponentHasMoreAmber`, `SelfHasMoreAmber`, `OpponentHasFewerCreatures`, `SelfHasFewerCreatures`
  - `OpponentAmberAtLeast(amount)`, `OpponentAmberAtMost(amount)`, `OpponentAmberExactly(amount)`, `SelfAmberAtLeast(amount)`
  - `StealSucceeded`, `DamageDestroyedTarget`
  - `OpponentForgedKeyLastTurn`
  - `CardsOfHousePlayedThisTurn(house, amount)` — per-turn play counter (`cardsPlayedThisTurnByHouse`)
  - `Always`
- Supported creature selectors in `domain/engine/dsl/Target.kt`:
  - `FriendlyCreature`, `EnemyCreature`, `AnyCreature`
  - `FriendlyCreatureWithTrait`, `EnemyCreatureWithTrait`, `CreatureWithKeyword`
  - `FriendlyCreatureWithHouse`, `OtherFriendlyCreatureWithHouse`
  - `CreatureNotOfHouse` (both players)
  - `CreatureAndNeighbors(base)`, `EachOtherUndamagedCreature`, `AllCreaturesOfChosenHouse`, `LastDamagedTarget`
- Play restrictions: `CardDefinition.playableIf(condition)` prevents a card from being generated as a legal play action when the condition is false.

### Fidelity System

- Every card played/used/destroyed logs a `FidelityLevel`:
  - `FULL` — all effect sentences mapped
  - `PARTIAL` — mapped simple parts or text present but not fully implemented
  - `APPROXIMATED` — complex interaction ignored
  - `VANILLA` — truly vanilla card
- `FidelityReportService` computes a match score, level distribution, and lowest-fidelity cards.
- **Verified fidelity (Phase 0):** `VerifiedCardRegistry` reads `src/main/resources/fidelity/verified-cards.txt`
  (card ids with a passing parity test). The report carries both a **declared** score and a
  **verified** score: declared-`FULL` cards without a parity test count as the new
  `FidelityLevel.UNVERIFIED` (score 60, deliberately below PARTIAL's 70) in the verified view. `FidelitySummaryDto` exposes
  `score`, `verifiedScore`, and `unverifiedCount`.
- **Batch per-card fidelity (Phase 0):** every batch accumulates play-weighted per-card stats
  (`CardFidelityAccumulator` → `CardFidelityAggregator`), persisted as `fidelity-cards.json`
  and surfaced in `GET /api/mass-simulations/{uuid}` as a `fidelity.cards` section sorted by
  `verifiedAvgScore` ascending (worst-proven cards first). Batches predating the feature
  return an empty list.
- Default threshold is **70%** (`aember.simulation.fidelity-threshold`) on the declared score.
  Simulations below it log a warning.
- Current batch-wide figures are in "Start here".

### Parity Harness (Phase 1)

- **Scenario DSL** (`src/test/kotlin/com/aember/analyzer/engine/support/Scenario.kt`): mirrors
  keyteki's `setupTest`. `scenario { player1 { house; inPlay; hand; deck; discard; archives;
  purged; amber; keys; chains }; player2 {…} }` builds a real `GameState` on the production
  Core card library; helpers `play(cardId, target?, flank?, house?, addIfMissing=false)`
  (strict: fails when the card is not in hand), `reap`, `fight(attacker, target)`,
  `useAbility(cardId, abilityId)` (Action/Omni), `discard`, `unstun`, `chooseHouse`,
  `endTurn()` (ready + draw refill + switch + next turn's forge phase), and `startTurn()`.
  Per-player access: `scenario.p1` / `scenario.p2` (PlayerState) and keyteki-style
  `scenario.player1` / `scenario.player2` views for ported skeletons (fail if not active).
- The turn phase logic shared with the engine lives in `domain/engine/TurnPhases.kt`
  (start-turn flag reset, key phase, ready, draw, end, checkGameOver) so the harness cannot
  drift from engine rules.
- **ChoiceProvider port:** `ScriptedTargetChooser` (implements `TargetChooser`) answers effect
  target prompts from pre-scripted rules, falling back to `GreedyTargetChooser`; wire it via
  `scenario { chooseTargets { rule(AnyCreature::class.java) { game, _ -> listOf(...) } } }`.
  The library is built by `CoreCardLibrary.create(targetChooser)` → `buildCoreCardLibrary`
  (shared with `CardLibraryConfig`, so tests use the exact production card set).
- **Verified registry:** a card id goes into `src/main/resources/fidelity/verified-cards.txt`
  only once **every portable keyteki spec for it is ported and passing**; specs that cannot be
  ported yet are documented as `BLOCKED` comments there (e.g. dodger's Neffru spec needs the
  AoA card + the Phase 2 event bus). `VerifiedCardRegistryTest` guards that listed ids exist
  in the catalog and are declared FULL; Phase 4 adds the full spec-coverage ratchet.
- **Spec porter** `tools/port-keyteki-specs.mjs`: parses keyteki `.spec.js` files and emits
  **compilable** Kotlin skeletons (`engine/cota/*ParityTest.kt`) — mechanical actions
  (setupTest/play/reap/fightWith/endTurn) are generated against the `Scenario.player1`/`player2`
  views, and every unfinished test ends with `error("TODO")` so it fails loudly instead of
  passing vacuously.
- The 16-test pilot (`engine/cota/CoreParityPilotTest.kt`) covers all portable specs for
  punch, lava-ball, dust-imp, dodger, doc-bookton, bumpsy, batdrone, dew-faerie, headhunter,
  bad-penny — all listed in `verified-cards.txt`.

### Tests

- `GameEngineTest` — smoke tests for full matches.
- `KeywordTest` — unit tests for `elusive`, `skirmish`, `hazardous`, `assault`, `taunt`, `alpha`, `omega`.
- `EffectAndTriggerTest` — unit tests for all recently added effects and triggers.
- `FidelityReportServiceTest` — declared vs verified fidelity scores, UNVERIFIED reporting, thresholds.
- `CardFidelityAggregatorTest` — per-card play weighting, verified average, declared-level mode, batch `fidelity.cards` DTO ordering.
- `VerifiedCardRegistryTest` — registry entries exist in the catalog and are declared FULL.
- `CoverageRatchetTest` — Phase 4 guardrails: verified-count ratchet (must equal `verifiedMinimum`, bump deliberately), inert-card ratchet (`fidelity/no-effect-allowlist.txt` carries recursively inert cards; stale entries fail too), and every-catalog-card-registered.
- `CoreParityPilotTest` — 16 keyteki parity tests for 10 Core cards (Phase 1; see *Parity Harness* above).
- `PersistentEffectsTest` — Phase 2.1 registry tests: auras (Banner of Battle, King of the Crag, Round Table, Niffle Queen, Grey Monk, Bulwark, Halacor), conditional modifiers (Staunch Knight, Shoulder Armor, Titan Mechanic), upgrade grants (Ring of Invisibility, Protect the Weak, Blood of Titans), dynamic amounts (Yxili Marauder, Mushroom Man), key-cost modifiers (Jammer Pack), aura-loss kills, and effective power driving fight damage.
- `ReactionsTest` — Phase 2.2 event-bus tests: Soul Snatcher / Tolas (destroyed-creature amber), Pile of Skulls (own-turn capture), Krump / Grommid (fight-destroyed reactions), Carlo Phantom (artifact played), Looter Goblin / Loot the Bodies (turn-scoped subscriptions), Magda the Rat (leaves-play steal), Brain Stem Antenna (host ready + temporary Mars house until turn start), Annihilation Ritual (purge replacement).
- `UseRestrictionsTest` — Phase 2.3 restriction tests (12 unit + 11 ported keyteki specs): Grommid (no creature plays / both fight directions / Bad Penny / both-die), Tireless Crocag (no reap, any-house use, self-destruct variants, not contagious), Pitlord (forced house), Ember Imp (2-play limit, lifts when the imp dies), The Vaultkeeper (no steal; capture/lose unaffected), Witch of the Wilds (one off-house Untamed play).
- `Phase3BatchATest` — Phase 3 batch (a): next-turn denials (Skippy/Scrambler/Foggify flags + generator enforcement), Doorstep to Heaven clamp, Timetraveller shuffle-into-deck, Lady Maxena stun + self-return, upgrade keyword grants (Yo Mama Mastery, Way of the Bear/Wolf), key-cost auras (Murmook, Iron Obelisk dynamic), Lupo/Mighty Tiger plays, skirmish + poison interplay, Chuff Ape enters-stunned.
- `Phase3BatchBTest` — Phase 3 batch (b): Bait and Switch repeat-steal, Effervescent Principle halving, Lost in the Woods shuffle, Mother/Succubus draw-phase modifiers, Niffle Ape taunt/elusive ignore, Soft Landing ready-grant, Shield of Justice/Protectrix damage immunity, Vigor heal-gain, Twin Bolt/Pawn Sacrifice distinct targets, Seeker Needle destroy-gain, Sergeant Zakiel neighbor fight, Dextre destroyed-to-deck, Booby Trap non-flank splash, Nocturnal Maneuver exhaust-3, Terms of Redress capture, Duskrunner host-steal, Tunk Mars-heal reaction, Nepenthe Seed omni, Ritual of Balance both branches, Fear.
- `PhaseOneCardsTest` — unit tests for `Control the Weak`, `Library Access`, `Invasion Portal`, `Hypnotic Command`, `Neutron Shark`, `Bouncing Deathquark`, `Dr. Escotera`, `Smiling Ruth`, `Miasma`, `Tendrils of Pain`, `Arise`, `Silvertooth`, `Yxilx Dominator`, and protection-aware placement.
- `MadameCardsTest` — unit tests for the Madame-era cards including Speed Sigil behavior (only the first creature played each turn enters play ready).
- `MarsEngineCardsTest` — unit tests for Key Abduction, Battle Fleet, Commpod, Phosphorus Stars, Zyzzix the Many, John Smyth, Jammer Pack key-cost aura, Biomatrix Backup archive-on-destroy, and enter-ready creatures.
- `TorsenControlCardsTest` — unit tests for Lash of Broken Dreams key-cost bonus, Too Much to Protect, Fogbank fight denial, Fear single-bounce, and the TacticalAI hand-wipe scoring.
- `KeyCheatsTest` — unit tests for Key Charge, Chota Hazri, Key of Darkness (both cost branches), and Epic Quest (Knight archiving + no-cost forge after 7 Sanctum plays).
- `RoundRobinScheduleGeneratorTest` — pair counts, seat alternation, deterministic seeds.
- `BradleyTerryCalculatorTest` / `RatingAggregatorTest` — rating math (dominant decks, circular records, draws as half wins, SoS, aggregates).
- `MultiDeckMassSimulationControllerWebTest` — end-to-end multi-deck batch: 3 decks × 2 matches, aggregates, ratings endpoint, log opt-in, validation errors.
- `LadderServiceTest` — one-call ladder rerun unit tests: previous-batch selection (same pool **and** same matchesPerPairing/ai/seatAlternation; smoke runs never become the baseline), comparison maths on fixed ratings (perfect + inverted orderings), tier-label path validation (only under `docs/deck-pool/`), tier errors surfaced as `tierValidationError`, no-previous-ladder path, invalid pool keys, and the single-flight 409 guard.
- Integration tests for catalog seeding, deck import, and deck queries.

Run `./gradlew test` — all tests currently pass.

## Important Configuration

`src/main/resources/application.yml`:

```yaml
spring.datasource.url: jdbc:postgresql://localhost:54320/aember
spring.datasource.username: aember
spring.datasource.password: aember
keyteki.data.path: /home/mateus/work/keyteki/master-vault-data
aember.simulation.fidelity-threshold: 70.0
```

Test-specific overrides are in `src/test/resources/application-test.yml`.

## Key Files for the Next Agent

| Area               | Files                                                                                                                                                                                         |
|--------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Engine entry point | `domain/engine/GameEngine.kt`, `domain/engine/TurnPhases.kt`                                                                                                                                  |
| Action execution   | `domain/engine/action/ActionExecutor.kt`, `ActionGenerator.kt`                                                                                                                                |
| DSL effects        | `domain/engine/dsl/Effect.kt`, `EffectResolver.kt` (dispatcher + shared helpers) + `EffectResolverAmber/Combat/Cards/Control/Reactions.kt` (handler groups), `CardDsl.kt`, `DslCardScript.kt` |
| Static effects     | `domain/engine/effects/EffectRegistry.kt`, `StaticEffect.kt`, `UseRestriction.kt`                                                                                                             |
| Event bus          | `domain/engine/events/GameEvent.kt`, `EventBus.kt`, `dsl/CardDsl.kt` (reactions)                                                                                                              |
| Card definitions   | `domain/engine/cards/CoreSetDslCards.kt` (generated), `CoreCards.kt` (manual scripts + `dslCardOverrides` aggregator), `DslOverrides*.kt` (per-mechanic override lists)                       |
| Generator          | `tools/generate-core-cards.py`                                                                                                                                                                |
| Fidelity           | `domain/engine/fidelity/FidelityLevel.kt`, `CardFidelity.kt`, `FidelityReportService.kt`, `VerifiedCardRegistry.kt`, `CardFidelityAggregator.kt`                                              |
| Parity harness     | `src/test/kotlin/com/aember/analyzer/engine/support/*`, `engine/cota/CoreParityPilotTest.kt`, `tools/port-keyteki-specs.mjs`                                                                 |
| AI                 | `domain/ai/TacticalAI.kt`, `domain/ai/tactical/` (see "The tactical AI"), `AISettings.kt` + `settings/`, `GreedyAI.kt`, `RandomAI.kt`                                                                                                                      |
| Services           | `application/SimulationService.kt`, `MassSimulationService.kt`, `LadderService.kt`, `MassSimulationAsyncExecutor.kt`, `DeckImportService.kt`                                                  |
| Ratings            | `domain/rating/BradleyTerryCalculator.kt`, `RatingAggregator.kt`, `DeckRating.kt`                                                                                                             |
| Storage            | `infrastructure/persistence/FileSystemMassSimulationRepository.kt`, `FileSystemDeckPoolRepository.kt`                                                                                         |
| CLI/REST           | `adapter/cli/AemberCliRunner.kt`, `adapter/rest/SimulationController.kt`, `MassSimulationController.kt`, `LadderController.kt`, `DeckController.kt`, `DeckPoolController.kt`                  |
| Smoke test         | `tools/smoke-test.py`                                                                                                                                                                         |
| Tests              | `src/test/kotlin/com/aember/analyzer/engine/*` (set-generic), `engine/cota/*` (Core-set card tests), `src/test/kotlin/com/aember/analyzer/simulation/*`                                       |

## How to Analyze a Gameplay Log

The full verbose match log is available via `GET /api/simulate/{a}/{b}?seed=...` with header `X-Debug: true`. The log is a chronological list of `LogEntry` objects inside `gameState.log`. Use this guide to validate that a match looks correct.

### 1. Basic sanity checks

For every match, confirm:

- **End cause** is `KEYS` for a normal game, or `TIMEOUT` if it hit `maxRounds` (default 40).
- **Winner** has 3 keys if ended by `KEYS`.
- **Rounds** are reasonable: most CotA games end between 8–16 rounds. Games routinely hitting 40 indicate a bug (infinite loop, AI cannot close out, or engine cannot forge keys).
- **Fidelity score** is above the configured threshold (default 70 %). If it drops below, inspect `lowestCards` for cards whose effects are not fully implemented.

### 2. Turn structure

Each turn should follow this sequence in the log:

```text
--- Turn N / Round M - Player X ---
Player X's hand: ...
Player X does not forge a key (amber: N)   // or "forges a key!"
Player X's tactical AI chooses HOUSE (HOUSE=score, HOUSE=score, HOUSE=score)
Player X chooses HOUSE
... main phase actions ...
Player X ends their turn
Player X readies their cards
```

Red flags:
- Missing hand log → `logHand()` was bypassed or `X-Debug` is false.
- Missing house choice → `housePhase` is broken or the AI skipped it.
- A player takes many consecutive turns → `endPhase` is not switching active player.

### 3. House enforcement

Verify that every card played/used in a turn belongs to the chosen house. A quick way is to grep `chooses` and the following `plays`/`uses`/`reaps with` lines. The only legal cross-house actions are **Omni** abilities.

Example of a legal turn:

```text
Player A chooses SHADOWS
Player A plays Hidden Stash
Player A plays Nexus
Player A plays Nerve Blast
```

Red flag: a `MARS` card is played in a `DIS` turn (unless via an effect like Wild Wormhole, which should be logged separately).

### 4. Six-name rule

A player can play/use/discard at most 6 cards with the same **card name** per round. To verify:

1. Group all `plays <Card>` messages by `(round, activePlayerIndex, cardName)`.
2. Any count > 6 is a bug.

The rule is enforced in `ActionGenerator.canUseCardName`.

### 5. Amber economy

Every amber-changing operation now logs before/after counts:

```text
Player A gains 1 amber from bonus icons (Player A: 0 -> 1)
Player A reaps with dust-imp for 1 amber (Player A: 1 -> 2)
Player A forges a key! Keys: 1 (Player A: 6 -> 0)
Player A steals 1 amber from Player B (Player A: 0 -> 1, Player B: 2 -> 1)
Player A captures 2 amber from Player B on yxilx-dominator (Player A: 1 -> 1, Player B: 3 -> 1)
Player A loses 1 amber (Player A: 2 -> 1)
```

Things to check:
- **Steal/Capture/Lose** cannot reduce the target below 0 amber.
- **Forge** subtracts exactly 6 amber and increments `keys`.
- **Bonus icons** fire before card text (e.g., Hidden Stash with 1 amber pip gives the amber before archiving).
- If an opponent has 0 amber, cards like `Bumpsy`, `Nerve Blast`, `Relentless Whispers` should still resolve but the steal/capture/lose portion is wasted. `TacticalAI` now penalizes playing these cards into an empty opponent amber pool.

### 6. AI decision rationale

When either player uses `TacticalAI`, each decision is logged with its score and runner-up:

```text
Player A's tactical AI chooses MARS (DIS=0.70, MARS=2.10, SHADOWS=1.40)
Player A's tactical AI: play Yxilx Dominator (CREATURE, base=1.45, forgeBonus=0.00) (score=1.02, runner-up play ether-spider=0.95)
Player A's tactical AI: fight rogue-ogre(P6) vs umbra(P2), threat=1.20, willKill=true, boardDelta=1.50, survival=0.50, risk=0.00 (score=2.72, runner-up fight=2.72)
```

Use this to diagnose questionable plays:
- **House choice**: compare the three scores. The chosen house should have the highest score based on playable hand cards + active board cards.
- **Fight vs reap**: when close to forging (amber ≥ 5), reaping should score higher unless the board threat is large.
- **Wasted effects**: if the AI plays a `Bumpsy` into 0 opponent amber, the rationale will not show an `oppAmberPenalty` unless the opponent had 0 amber. If you see repeated wasted effects, the contextual penalty may need tuning.

### 7. Zone changes

Track cards moving between zones:

- **Archives**: should log the card name now: `Player A archives 1 card(s) from hand: Ammonia Clouds`.
- **Purged**: logged as `Player X purges N card(s) from discard`.
- **Discarded**: `Player X discards <card>`.
- **Returned to hand**: logged as `<card> returns to hand`. Watch for `Wardrummer` returning itself — that would be a bug; it should only return *other* friendly Brobnar creatures.

### 8. Combat and keywords

Fight entries should show:

```text
Player A fights with rogue-ogre against umbra
umbra is destroyed
```

Keyword interactions to verify:
- **Elusive**: first fight against an elusive creature in a turn should log `<creature> uses elusive` and deal no damage.
- **Skirmish**: attacker should not take damage.
- **Hazardous/Assault**: damage is logged before normal fight damage.
- **Taunt**: non-taunt attackers cannot target non-taunt defenders if a taunt creature is present.
- **Alpha**: must be the first action of the main phase.
- **Omega**: ends the main phase immediately after resolution.

### 9. Fidelity log

Each card played/used/destroyed may add a `FidelityEntry` to `fidelityLog`. Levels:

- `FULL` — all effect sentences implemented.
- `PARTIAL` — some text not implemented (common for static/ongoing effects).
- `APPROXIMATED` — complex interaction simplified.
- `VANILLA` — no text to implement.

A match score below the threshold means too many cards were `PARTIAL`/`APPROXIMATED`. Check `fidelity.lowestCards` to see which cards dragged the score down.

### 10. Quick analysis script

Use a Python snippet like this to extract common red flags from `result.json`:

```python
import json
from collections import defaultdict

with open('result.json') as f:
    data = json.load(f)

log = data['gameState']['log']

# Six-name rule check
plays = defaultdict(lambda: defaultdict(int))
for e in log:
    if 'plays ' in e['message']:
        card = e['message'].split('plays ')[1].split(' ')[0]
        plays[e['round']][(e['activePlayerIndex'], card)] += 1

for round_, counts in plays.items():
    for (player, card), count in counts.items():
        if count > 6:
            print(f'VIOLATION R{round} P{player} {card}: {count}')

# Amber operations
for e in log:
    if any(x in e['message'] for x in ['gains', 'steals', 'captures', 'loses', 'reaps', 'forges a key']):
        print(e['message'])
```

### 11. When to file a bug

Open an issue or fix directly if you see:

1. Six-name rule violations.
2. Cross-house plays/uses without an Omni or card effect justification.
3. Amber totals going negative.
4. Infinite loops (same card played many times in one turn, or game never ends by keys).
5. Card effect text that resolves but produces no log entry.
6. Fidelity score consistently below threshold for a wide range of seeds.

## Known Gaps / Likely Next Steps

1. **Static / ongoing effects**: power/armor/keyword auras, key-cost modifiers and **use-restriction auras** are registry-driven (Phase 2.1/2.3: `EffectRegistry`). Non-stat statics like damage redirection (Shadow Self) and Ether Spider's amber capture remain `CardScript` hooks until the event bus.
2. **Conditional card texts**: `if`, `for each`, `until`, `may`, `while`, `after`/`before` outside of fight/reap triggers.
3. **Effect-played cards skip use restrictions**: cards played by effects (Wild Wormhole / `PlayTopCard`, Mimicry-style) do not go through `ActionGenerator`, so Grommid's creature ban and Ember Imp's play limit do not apply to them (keyteki blocks them). Since batch 28 `PlayTopCard` plays the real card through `CardPlayBridge`, and effect-driven uses/fights (`UseCreature`, `ReadyAndUse`, `ReadyAndFight`) take their legal options from the generator and honour Foggify/Skippy, but not the play restrictions.
4. **Precise targeting**: choose by house, trait, flank, neighbor, or specific creature. Currently, many cards use broad selectors (Booby Trap's "not on a flank" restriction is downgraded to PARTIAL for this reason).
5. **Omni / Action timing**: Omni is implemented as a once-per-turn action ability, but the “as if active house” rule only works for artifacts/creatures with Omni; cross-house action abilities on non-Omni cards are not supported.
6. **Deploy**: only flank placement is enforced; no in-battleline placement yet.
7. **Upgrades**: attached upgrades project static effects through `EffectRegistry` and receive events; check a card's own implementation for anything beyond that.
8. **Reference ladder**: ratings are pool-relative; no curated cross-set ladder exists yet.
9. **More sets** beyond Core (`CotA`) are not seeded.
10. **Effect-driven fights bypass keyword handling**: `ReadyAndFight` now uses the real fight resolution (batch 28); the plain `Fight` effect still swaps raw power damage without elusive/skirmish/assault/hazardous.
11. **Armor is applied per damage event** (`amount - armor`), while keyteki tracks per-turn armor usage; multi-hit interactions may diverge.
12. **Generator drift — RESOLVED.** All hand-edited DSL blocks now live in `dslCardOverrides`, aggregated in `CoreCards.kt` from per-mechanic files (`DslOverridesStatic/Restrictions/Reactions/Artifacts/Amber/Combat/CardFlow/Control.kt`, registered after the generated set so overrides always win); `tools/generate-core-cards.py` carries the matching `OVERRIDDEN_ELSEWHERE` skip-list and regenerating produces a byte-identical file; `tools/fidelity-inventory.py` parses all `DslOverrides*.kt` files. Ids that live in `marsEngineDslCardOverrides`/`keyCheatDslCardOverrides` are skipped by `dslCardOverrides` to avoid double registration (an inert stub registered later would win). New handwritten cards must be added to BOTH the override list and the generator skip-list.

## Importing Cards from a New Set (keyteki → engine)

Only Core (`CotA`, expansion 341) is wired today. This is the checklist for adding another set
(e.g. `AoA` 435, `WC` 452, `MM` 479, `DT` 496). It follows PLAN.md Phase 7 ("keep the harness
set-agnostic; one pool and one ladder per set") and the Core workflow (Phases 0–4), except that new
sets do not use the generator. For AoA, `AOA_PLAN.md` is the detailed plan and wins where they differ.
Steps marked **(code change)** need new code the first time a second set is added — they are
hard-coded for Core now.

**Source data (keyteki checkout at `~/work/keyteki`)**

| What                           | Where                                                                                                                  |
|--------------------------------|------------------------------------------------------------------------------------------------------------------------|
| Card data per set              | `master-vault-data/packs/<Code>.json` (`cards[]`: `id`, `house`, `type`, `text`, `keywords`, `traits`, `expansion`, …) |
| Expansion ids / release order  | `master-vault-data/expansions.json` (`id`, `code`, `pack`); some sets have several ids (WC has 452 + anomaly 453)      |
| Reference card implementations | `server/game/cards/<NN>-<Set>/*.js` (`02-AoA`, `03-WC`, `04-MM`, `05-DT`, …)                                           |
| Reference behaviour specs      | `test/server/cards/<NN>-<Set>/*.spec.js`                                                                               |

Never edit pack files; keyteki corrects bad data in `master-vault-data/overrides.json`.

### 1. Check the data before writing code

1. Pull the keyteki repo and run `npm run validate` in `master-vault-data` if the pack changed.
2. Inspect the pack: `houses`, `types` and `keywords` it uses versus what the engine knows
   (`domain/model/House.kt`, `CardType.kt`, `Keyword.kt`, `JsonCardCatalogLoader.parseHouse/parseType`).
   Known differences from Core:
   - **Houses**: AoA reuses Core houses; WC adds Saurian and Star Alliance; later sets add Unfathomable,
     Ekwidon, Geistoid, Skyborn, Redemption, Ouboros, The Tide, Prophecy/Archon Power (some are not
     in `House.kt` yet — an unknown house makes the loader throw `Unknown house`).
   - **Card types**: `token creature`, `the tide`, `prophecy`, `archon power` appear in later sets.
   - **Mechanics not in the engine** (check `Known Gaps`): exalt, enrage, ward, bonus-icon variants,
     power counters, houses chosen from the deck's own list, etc. Each new mechanic belongs in
     Phase 2 style engine work *before* the cards that need it.
3. **Reprints share ids.** Of AoA's 370 cards 166 already exist in Core (WC 66, MM 60, DT 43), and
   `catalog_cards.id` is the primary key; keyteki also lists the same id several times inside one
   pack (e.g. MM has 13 repeated ids such as `exchange-officer`, variants/anomalies). Card scripts
   are keyed by the same id, so a reprint automatically reuses its existing script and its
   fidelity/verification — decide explicitly which printing's `expansion`/`number` the catalog row
   keeps (keyteki uses the latest `releaseDate`) and de-duplicate within the pack.

### 2. Seed the catalog **(code change)**

- `JsonCardCatalogLoader.loadPack("<Code>.json")` already reads any pack; `loadCoreSet()` is just
  `loadPack("CotA.json")`. IDs go through `sanitizeId` (lowercase, strip `[^a-z0-9-]`).
- `JpaCardCatalogAdapter.seedHousesAndExpansion()` hard-codes expansion 341, and
  `CatalogSeedConfig` seeds only when the catalog is empty. Generalize both: insert the expansion
  rows from `expansions.json`, make seeding incremental (insert ids that are not present yet), and add
  any new houses. Deck import rejects decks whose expansion has no catalog cards
  (`MasterVaultDeckParser`: "Expansion N is not supported"), so a seeded expansion is what makes
  decks of that set importable.
- Tests build their own library from `JsonCardCatalogLoader` (`engine/support/CoreCardLibrary.kt`); extend it
  with a per-set variant that loads the new pack as well.

### 3. Write the card scripts by hand

**No generator for new sets** (owner decision, 2026-12-13). `tools/generate-core-cards.py` stays
Core-only: its output caused many issues (cards declared `FULL` with dropped filters, flat amounts for
"for each", inert uses; batch 28 and the wipe audit).

1. Read the card's keyteki implementation and write it as a DSL `card("id") { ... }` block, or a
   `CardScript` when the DSL cannot express it. Group files by mechanic (`<Set>Cards*.kt`).
2. Register them in `buildCoreCardLibrary` (`infrastructure/config/CardLibraryConfig.kt`; rename it when
   the second set goes in). A card id is implemented once: skip ids an earlier set already has.
3. Work in batches by mechanic and priority (step 4), with a parity or scenario test per card (step 5).
4. Unimplemented text must be `PARTIAL`/`APPROXIMATED`, never silently `FULL`/vanilla.

### 4. Measure coverage

- Run `python3 tools/fidelity-inventory.py` with `--pack ~/work/keyteki/master-vault-data/packs/<Code>.json`
  and `--keyteki-cards ~/work/keyteki/server/game/cards/<NN>-<Set>` (it currently assumes Core files and
  the Core DSL — extend it for the new set's file and write `docs/fidelity/<set>-inventory.csv`).
  Rows show implementation source, declared level, blocking text patterns, keyteki features and
  pool impact (decks of that set's pool containing the card).
- Work in priority order (pool impact × cluster size), batches of ~40 cards (PLAN.md Phase 3).

### 5. Verify against keyteki (parity tests)

1. Port the set's specs with `node tools/port-keyteki-specs.mjs` (`SPEC_DIR` is hard-wired to
   `01-Core`; pass or add the set directory). Generated skeletons fail with `error("TODO")` until you fill
   in expectations.
2. Write parity tests under `src/test/kotlin/.../engine/cota/` using the `Scenario` DSL; quote the
   keyteki spec name in the test.
3. Add a card id to `src/main/resources/fidelity/verified-cards.txt` **only when every portable spec is
   ported and passing**; document specs that cannot be ported yet as `BLOCKED` comments there.
   Declared-`FULL` cards without it are reported as `UNVERIFIED` (score 60).
4. Make `CardScriptRegistrationTest` and `VerifiedCardRegistryTest` cover the new set (they load the Core
   catalog today), so ids with typographic apostrophes or accents cannot silently miss their script.

### 6. Pool and ladder

1. Create one pool per set (`POST /api/pools/<setkey>/decks` or `<setkey>-pool.txt`) with hand-tiered
   decks spanning S+ … Z; import with delays to avoid Master Vault 429s.
2. Save the tier labels as `docs/deck-pool/<set>-tiers.json` (`{deckUuid: tier}`, S+=6 … Z=0) and a pool
   tracker `docs/deck-pool/<set>.md` (import status only, no scores).
3. Run a round-robin ladder (30 matches per pairing, fixed `baseSeed`), then
   `python3 tools/ladder-report.py <batchUuid> --tiers docs/deck-pool/<set>-tiers.json --out docs/deck-pool/<set>-ladder.md`
   for the standings and `POST /api/mass-simulations/{uuid}/tier-validation` for Spearman / pairwise
   agreement. Ratings are pool-relative: scores from different sets are not comparable (*Known Gaps* #7).
4. Compare ladders over time with `tools/ladder-compare.py` (comparison files are stamped `yyyyMMdd__HH_mm_ss-<name>.txt` with the new batch's completion time; the per-deck table now carries the deck's hand tier next to the name, defaulting to `docs/deck-pool/cota-tiers.json` — pass `--tiers ""` to disable) and track the verified-fidelity of the
   cards actually played (`fidelity.cards` in the batch details).

### 7. Done checklist

- [ ] Pack data validated; houses / card types / mechanics gap list written down
- [ ] Catalog seeded incrementally; decks of the set import
- [ ] Set card files hand-written and registered; reprints reuse existing scripts
- [ ] Inventory CSV committed; no ability-text card left as unlisted `NoEffect`
- [ ] Parity tests + `verified-cards.txt` for the priority batch; registration tests extended
- [ ] Pool + tiers + ladder generated; tier validation recorded
- [ ] `AGENTS.md` (DSL coverage, tests, Known Gaps) updated

## How to Add a New Card Behavior

1. Write it by hand from the keyteki implementation; do not add parsing rules to the generator. Use a `card("...") { ... }` block in the matching `DslOverrides*.kt` file.
2. If the DSL cannot express it cleanly, add a manual `CardScript` in `domain/engine/cards/CoreCards.kt` and register it in `infrastructure/config/CardLibraryConfig.kt`. For a Core id in either case, add it to the generator skip-list so a regeneration cannot revert it.
3. Add a unit test in `src/test/kotlin/com/aember/analyzer/engine/`.
4. Run `./gradlew test` before committing.

## Notes for Continuity

- Do **not** commit unless explicitly asked.
- The generator is Python 3 and reads from `~/work/keyteki/master-vault-data/packs/CotA.json`. If that path changes, update `tools/generate-core-cards.py` and `application.yml`.
- The project is intentionally pragmatic: cards with unimplemented text are registered as `PARTIAL` so they still contribute to the fidelity score rather than being silently `VANILLA`.
- Fidelity is match-dependent. A single seed may not represent overall coverage; use multiple seeds or the mass-simulation harness when evaluating progress.
