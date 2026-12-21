# Plan — Add Worlds Collide (WC)

Written 2026-12-14 against AGENTS.md, AOA_PLAN.md, `docs/fidelity/aoa-mechanics.md`, the code and the keyteki checkout
(`695400f37`).

## Progress

**2026-12-19: Phase 0 and Phase A done except the maverick / legacy / anomaly fixtures; C1 tooling done; WC pool imported.** Not committed.

- Baseline: full test suite and `specDriftCheck` pass on a clean tree (keyteki `695400f37`). The `cota` and `aoa` ladders
  have **not** been rerun yet: nothing in the engine or AI changed, only `House.parse` (shared by the catalog loader,
  deck parser, deck query and both JPA adapters). Rerun them (and compare with batch 88) before the first engine change.
- A1: `House.parse` / `parseOrNull` ignore case, spaces and underscores (`staralliance`, `Star Alliance`, `STAR_ALLIANCE`).
  The `houses` table already held `Star_alliance`, so only the parsing was wrong.
- A2: 452 and 453 are supported. 453 has no pack (`ExpansionInfo.pack` is nullable; its cards come from `WC.json`).
  **`expansions.code` is unique and keyteki gives 453 the code `WC` too, so the anomaly row is stored as `WC-A`.**
  Catalog: 284 new cards in 452 and 10 in 453 (294); the 121 reprints stay in 341 / 435.
- A3: `CardText.normalize` already writes every WC amber as `<A>` (checked all 415 texts; no bare `A`, `1A` or `–2A` left).
  Tests: `WcCatalogTest`.
- A4 so far: the three non-ASCII titles resolve by name (`Sköll`, `C.Æ.N.D.L.E. Unit`, `Æmbertracker`), a Star Alliance
  deck round-trips through the `houses` table. **Still open:** fixtures of a maverick, a legacy card and an anomaly (the pool has none).
- C1: `fidelity-inventory.py --set wc` (`docs/fidelity/wc-inventory.csv`, `keyteki-sources-wc.sha`; 119 reprints FULL,
  3 VANILLA, 2 PARTIAL, 291 MISSING), `port-keyteki-specs.mjs --set wc` (house `staralliance` maps to `STAR_ALLIANCE`),
  `specDriftCheck` covers all three sets, `deck-cards.py`, `ratings_io.py`, `ladder-report.py`, `ladder-compare.py` and
  `play-order-audit.py` know WC. Not done: `WcRandomMatchTest`, `WcCards*.kt` files.
- Pool (owner, 2026-12-19): 28 decks in `wc-pool.txt`, tiers in `docs/deck-pool/wc-tiers.json` (5 each S+ to C, 3 Z),
  tracker `docs/deck-pool/wc.md`. All imported as expansion 452. They use 201 of the 294 new cards. No maverick, anomaly
  or legacy card among them. Master Vault throttles after about 14 imports in a row (429): wait a minute between bursts.
- Guard rails while the cards are missing: `src/test/resources/fidelity/wc-pending.txt` lists the 294 new ids. The coverage
  ratchet accepts them as unregistered and fails on an entry whose card is registered; the tag, damage-combo, play-timing
  and qualifier audits skip them (`CoreCardLibrary.auditedCards`). **When a card is implemented, delete its line from
  `wc-pending.txt` and add its `card-tags.txt` line.** `CardScriptRegistrationTest` now reads AoA as expansion 435 only.

**2026-12-19 (night): every card in the 28-deck pool is written (284 of 294; 10 left, none in a pool deck); Phases D (first part) and E done.** Not committed after `bbb9717`.
`wc` `338af7dd` and `all` `7b546b00` (103 decks) are published; `cota` `b625fd7e` and `aoa` `9fd2c774` are bit-identical to batch 88. Details and A/Bs: anomaly-fix batch 89 in `AGENTS.md`.
Added: Gebuk (`putCreatureIntoPlay`), Mimic Gel (`InPlayCard.copyOf`, PARTIAL), Auto-Legionary (`InPlayCard.type` is a var); `452 -> wc` in `DeckRatingService`, `cota,aoa,wc` in `aember.pools.all-members`;
AI: `crassosaurusGate`, `wcKeyCheats`, `wcWipes`. Still open: verified registry for the new houses, Keyforgery naming, Play/Fight/Reap replay value, the 10 pending cards, more per-card audits (misplay checks of the pool's top and bottom decks).

**2026-12-19 (end of day): 281 of the 294 new cards written; 13 left.** Not committed. Ladders rerun on the build with all
the engine work below: `cota` `56eb43f9`, `aoa` `7f7008b9`, `all` `284e5d23` are bit-identical to the ladders before it
(`6d7d55b1`, `8ab57fd0`, `22b27743`; rank corr 1.0, every mover 0.0, 0 failures, 0 draws). Full suite green.

- **First `wc` smoke ladder** (`1b9410ed`, 28 decks, 11,340 matches, 0 failures, 0 draws, avg 10.8 rounds, declared fidelity 99.0%,
  tier Spearman 0.79 / pairwise 84%; not published, 13 cards are still missing). It found a crash the old pools never hit: `EventBus.emit`
  walked `player.creatures` while a reap reaction changed it (70 of 11,340 matches); it now walks a copy. Spirit Kareem Spectratog
  (S+, Keyforgery x2, Stealth Mode, Inky Gloom, steals) wins 93%: Keyforgery names a random house of its owner's deck, a smarter
  forger would name the house the owner holds most of; to look at in Phase D together with the other "may"/naming choices.

- Card files, one per house batch (`cards/WcCards*.kt`, all in `wcCards`): Ward/Enrage 18, Saurian 40, Star Alliance 35,
  blasters 9, Brobnar 42, Dis 30, Logos 25, Shadows 31, Untamed 26, leftovers (`WcCardsMore.kt`) 20. Tests in
  `engine/wc/` (`WcDisTest`, `WcLogosTest`, `WcShadowsTest`, `WcUntamedTest`, `WcMoreTest` and the earlier ones). Tag
  lines for all of them are in `card-tags.txt` (`tools/wc-add-tags.py`); damage-combo and play-timing audits carry
  reviewed exemptions for the WC cards that tripped them.
- New engine pieces since the Ward/Enrage/Exalt block: typed off-house plays (`PlayerState.typedNonHousePlays`: Com.
  Officer Kirby, Quant, Captain Val Jericho, CXO Taber); `CannotPlayCreaturesWhenAhead`, `NeighborsCannotReap`,
  `HostAndNeighborsScope`, `HostBelongsToHouse`; `InPlayCard.counters` (fuse, growth, disruption); `entersReadyIf`,
  `refillBonusIf`, `selfWouldBeDestroyed` (instead-of-destroy: the automata), `grantsActions` (Breaker Hill, The Shadow
  Council; ids `Granted:<name>:<source>`), `interceptsForge` (Keyforgery), `onReadyStepEnd` (Greater Oxtet) hooks;
  `GameState.noReapThisTurn / noNonShadowsFightUntilTurnOf / noReapUntilTurnOf`, `PlayerState.cannotReapNextTurn /
  stoleAmberThisTurn / reapedThisTurn / creaturesFoughtThisTurn`; event `AmberStolen`; bridge `reapWith` (Ghosthawk);
  `TurnTrigger.FRIENDLY_CREATURE_REAPS` is now paid out (Song of the Wild). `EventBus` iterates a copy of the upgrades.
- **Still pending (`wc-pending.txt`, 13):** `ghostform`, `nizak-the-forgotten` (invulnerable: blocks damage and destroy
  but not purge or bounce), `infomancer`, `memolith` (graft), `lateral-shift` (play a card from the opponent's hand),
  `mimic-gel` and `auto-legionary` (both change what the card in play is: `InPlayCard.type` and `cardId` are vals),
  `kompsos-haruspex`, `livia-the-elder` (ability-type rewrites), `the-red-baron` (key colours are not tracked),
  `book-of-leq` (changes the active house), `creed-of-nurture`, `gebuk` (put into play at a position). Pool decks that
  hold one: mimic-gel 1, auto-legionary 2, gebuk 1 (the others are in none). Added at the end of the day: Sköll
  (`AssaultKill` event), We Can All Win (`GameState.keyDiscount`), United Action (`playableHousesThisTurn`), Diplo-Macy
  (`exaltBeforeFightUntilTurnOf`), Gargantodon (`stealsBecomeCaptures`), The Colosseum, Sow Salt (`noReapUntilTurnOf`).
- Partial: `calv-1n`, `explo-rover` (play as upgrade), `tactical-officer-moon`, `light-of-the-archons`,
  `captain-val-jericho` (allowance given when the house is chosen), `cxo-taber` (play only, not use), `hunter-or-hunted`.
- Not done yet: `WcRandomMatchTest`, the verified registry for the new houses (declared FULL, unverified), Phase D (AI
  coverage: Spike Trap, Vineapple Tree and Gambling Den need use rules, Weasand and Kangaphant a placement rule), Phase E.

**2026-12-19 (later): Phase B1 and B2 done, 57 of the 294 cards written.** Not committed. `cota` `6d7d55b1`, `aoa` `8ab57fd0` and `all` `22b27743`
rerun after the engine changes: bit-identical to the ladders before them (rank corr 1.0, no mover, 0 failures).

- **Ward** (`InPlayCard.ward`, now set by cards): `GameState.wardBlocks` gates every damage path and every leave-play
  path (destroy, purge, archive, bounce, shuffle, abduct); `GameState.markDestroyed` is the one gate for "destroy" effects
  (it leaves the damage alone, so a ward saves the creature without losing its damage). Taking control is not blocked.
  Ward is a flag: keyteki stacks tokens only through Hunter or Hunted ("move a ward"), so that card is PARTIAL.
- **Enrage** (`InPlayCard.enraged`): `ActionGenerator` drops every non-fight use of an enraged creature that has a legal
  fight (a stunned one still removes its stun); `ActionExecutor.fight` clears it.
- **Exalt** is `Ctx.exalt` (1 amber on the creature from nowhere, same field as captured amber). Spending it:
  `SpendOwnAmberOnKeys`, `SpendFriendlyCreatureAmberOnKeys`, `SpendHostAmberOnKeys` (key phase and `ForgeKey` effect;
  the mid-turn forge now also spends Pocket Universe / Safe Place amber, as the key phase did). Other new static
  behaviors: `AmberToSupplyOnFriendlyDestroyed`, `AmberToSupplyOnHostDestroyed`, `NoStealWhileHoldingAmber`;
  `StaticEffect.perTarget` for "+2 power for each A on it".
- New event `ActionCardPlaying` (before an action's play effect resolves; Encounter Suit).
- Files: `cards/WcSupport.kt` (helpers, `wcCards`), `WcCardsWard.kt` (18 ward and enrage cards),
  `WcCardsSaurian.kt` (39). Tests `engine/wc/WcWardEnrageTest`, `WcSaurianTest`. `tools/wc-add-tags.py` appends the tag
  lines `CardTagFileTest` suggests (check them against the text).
- Verified (`verified-cards.txt`): the 16 ward and enrage cards whose specs are all ported. The Saurian cards stay
  declared FULL but unverified: the tests are written from the spec, not ported case by case.
- **Not done from the Saurian house** (still in `wc-pending.txt`): `auto-legionary` (artifact that becomes a creature),
  `gargantodon` (stolen amber is captured instead), `kompsos-haruspex` and `livia-the-elder` (ability-type rewrites),
  `favor-of-rex` (resolve a play ability again), `imperial-road`, `diplo-macy`, `sow-salt`, `the-colosseum` (glory
  counters). Also `khrkhar-s-blaster` (blaster cards, B4), `hapsis` is written but not verified.

## Goal

Import WC (expansion 452, plus its anomalies, 453), simulate WC decks, rate them in a new `wc` pool, and add that pool
to `all`. A newly imported WC deck gets two Aember Scores, as CotA and AoA decks do today.

AGENTS.md "Importing Cards from a New Set" is the base checklist; this plan overrides it where they differ. Project
rules apply: realism and keyteki fidelity decide, not agreement with tiers; do not commit unless asked.

## Facts checked (2026-12-14)

| Fact | Consequence |
|---|---|
| `WC.json`: 415 cards with unique ids, 405 in expansion 452 and 10 anomalies in 453 | Two expansion rows |
| Houses: Brobnar, Dis, Logos, Shadows, Untamed, Saurian, Star Alliance. No Mars or Sanctum | Two new houses in play |
| 121 reprints of CotA / AoA; house, type, power, armor, pips, keywords and traits match. Only `quantum-fingertrap`'s wording differs | Reprints reuse their scripts |
| Reprints not `FULL` today: `fuzzy-gruen`, `inka-the-spider`, `quantum-fingertrap` | Small debt carried in |
| 294 new cards; 290 have a keyteki card file and spec. Without: `brutodon-auxiliary`, `lieutenant-khrkhar`, `xenos-bloodshadow` (keywords only), `universal-recycle-bin` (has an Action) | Parity can be ported card by card |
| `parseHouse` (catalog loader and deck parser) strips spaces and compares with the enum name: `staralliance` does not match `STAR_ALLIANCE` | The pack does not load (A1) |
| Expansion 453 has no `pack` in `expansions.json`; `loadExpansions` requires one | Adding 453 naively crashes (A2) |
| `sanitizeId` drops `æ` / `ö`: `skll`, `cndle-unit`, `mbertracker`. Existing ids already follow it (`mber-imp`, `irradiated-mber`) | Keep the rule; changing it renames existing cards |
| `InPlayCard.ward` blocks damage, but nothing sets it, and keyteki's ward also cancels destroy, purge and leaving play | New engine work (B) |
| No enrage, exalt, graft or invulnerable in the engine | New engine work (B) |
| 46 new cards say "may"; `AIPlayer` has a hook per specific choice and none for a plain yes / no | New choice hook (B) |
| `CardTraits.hasPlayEffect` needs a plain "Play:"; WC has many "Play/Fight/Reap:" cards | Replay and bounce valuations miss them (D) |
| The 75-deck `all` ladder (83,250 matches) took 39 s and 656 MB | With 35 WC decks: about 180,000 matches, 1.5 min, 1.4 GB per run |
| `deck-cards.py` reads only `CotA.json` | Fix with the other tools (C1) |

## Owner input

1. **WC pool** (needed for priorities in C and for E): 30–40 deck UUIDs spanning S+ … Z in `wc-pool.txt` and
   `docs/deck-pool/wc-tiers.json` (`{deckUuid: tier}`, S+=6 … Z=0). The AoA pool's 23 decks held 140 of its 204 new
   cards, so WC, with more new cards, wants more decks. Include a deck with a maverick, a legacy card and an anomaly if
   one is at hand; they serve as import fixtures. Phases A and B do not wait for this.
2. **Anomalies** (10 cards): the default is to implement them in the last batch. Until then a deck holding one shows it
   as a gap. They alone need graft, invulnerable, key colours and the tide.

## Lessons from AoA that change the order

- AoA wrote all 204 cards first and ported specs later; parity batches 66, 68 and 69 then found real bugs. **In WC a
  card is done only when its spec is ported and passing**, or listed as `BLOCKED` with a reason.
- AoA had no inert cards long before the AI could play them (Alpha / Omega alone was worth +4.8%). AI coverage is part
  of the set, not an extra.
- Pools, `rate`, per-pool retention and exact-deck-set anchoring already exist (AOA_PLAN E and F). WC only registers
  itself in them.

## Phase 0 — Baseline

- **Baseline: the last batch listed in the AGENTS.md anomaly-fix table**, whatever its number is when WC work starts;
  compare with that batch's ladders (seed 12345, 30 per pairing). At the time of writing that is batch 74: `cota`
  `791d50ce`, `aoa` `75268a1c`, `all` `1f5dea6e`.
- `./gradlew test` and `./gradlew specDriftCheck` pass on a clean tree; note the keyteki commit.
- **Regression gate for every phase:** work meant only for WC leaves the `cota` and `aoa` ladders bit-identical. A
  change is either a found bug (log it as an anomaly-fix row in AGENTS.md) or a mistake. `all` changes only when `wc`
  joins it.

## Phase A — Catalog and import

- **A1. Houses.** Both `parseHouse` functions accept `staralliance`, `Star Alliance` and `StarAlliance` (ignore spaces
  and underscores on both sides). Check the Master Vault spelling with a real deck. Test the round trip through the
  `houses` table.
- **A2. Expansions.** Add 452 and 453 to `SUPPORTED_EXPANSIONS`; 453 has no pack of its own, its cards come from
  `WC.json`. A deck stays `expansion = 452` when it holds an anomaly.
- **A3. Text.** Run `CardText.normalize` over every WC card and read the results for bare amber ("A on it", "1 A",
  "–2A"). Test the odd ones.
- **A4. Deck import.** The three non-ASCII names resolve by catalog name. Fixtures in `src/test/resources/decks/`: a
  plain WC deck, a maverick, a legacy card, an anomaly (owner input). Maverick and anomaly houses already go through
  `CardLibrary.cardData(id, deck)` (batch 61).
- Tests: card counts, reprints not moved or duplicated, second start is a no-op, all titles of the pack resolve.

## Phase B — Engine mechanics

First write `docs/fidelity/wc-mechanics.md`: read the keyteki file of every new card and confirm or correct this list,
which comes from the card texts. Implement by mechanic before the cards that need it.

| Mechanic | New cards (examples) |
|---|---|
| **Ward**: stops the next damage, destroy, purge or leave-play | ~13: `medic-ingram`, `imperium`, `the-feathered-shaman`. Gate every leave-play path (the places that call `releaseCapturedAmber`) |
| **Exalt** (1A from the supply onto a creature; reuses `capturedAmber`) and effects scaling with it | ~22 Saurian: `primus-unguis`, `tribute`, `triumph` |
| **Spend amber on creatures** as your own | `senator-bracchus`, `senator-shrix`, `the-callipygian-ideal`; extends forging and costs |
| **Enrage**: must fight if able, removed by fighting | 8: `shorty`, `irestaff`, `pestering-blow` |
| **Off-house play / use** by type or "non-X" | `com-officer-kirby`, `cxo-taber`, `quant`, `united-action`, `book-of-leq` |
| **Move an upgrade** to a named creature | the nine officer blasters |
| **Play as creature or upgrade** | `calv-1n`, `explo-rover` |
| **Retrigger or convert abilities** (play again, play→reap, fight↔reap) | `sci-officer-morpheus`, `favor-of-rex`, `kompsos-haruspex`, `livia-the-elder` |
| **Copy a card or its text box; artifact as creature** | `mimic-gel`, `creed-of-nurture`, `auto-legionary` |
| **Destroy replacements** (move to flank, return in place) | `reassembling-automaton`, `self-bolstering-automata`, `gebuk` |
| **Named counters** on cards | `the-big-one`, `the-colosseum`, `vineapple-tree`, `disruption-field` |
| **Forge from a card, forge interrupts and "after a key is forged"** | `data-forge`, `imperial-forge`, `obsidian-forge`, `keyforgery`, `universal-keylock` |
| **House-choice and turn-step hooks** (opponent choices included) | the `*-plant` cycle, `snag-s-mirror`, `gambling-den`, `general-order-24`, `zenzizenzizenzic` |
| **Optional effects**: one "may" hook with a default per card | 46 cards |
| **Anomaly only**: graft, invulnerable, key colour, haunted, tide | `memolith`, `ghostform`, `the-red-baron` |

Also check which Known Gaps WC reaches: #3 matters now (`quixxle-stone` and `stealth-mode` must also stop cards played
by effects, and several WC cards play cards), and #4 / #10 as cards need them. `deploy` already exists (AoA).

Fixes to shared rules that change CotA or AoA results are separate anomaly-fix rows with their own ladder.

## Phase C — The 294 new cards

No generator (owner, 2026-12-13): every card is written by hand from its keyteki file.

- **C1. Tooling first.** `wc` in `fidelity-inventory.py` (→ `docs/fidelity/wc-inventory.csv`, own sources digest),
  `port-keyteki-specs.mjs`, `specDriftCheck`, `play-order-audit.py`, `deck-cards.py`, `ratings_io.py`,
  `ladder-report.py`, `ladder-compare.py`. A `WcRandomMatchTest` (crash, negative amber) from the first batch.
- **C2. Files.** `WcCards*.kt` by house, shared helpers in `WcSupport.kt`, registered in `CardLibraryConfig`. A card id
  is implemented once.
- **C3. Tests.** Registration, verified registry, coverage ratchet and the lint tests cover WC. The WC inert allowlist
  starts full and only shrinks. Parity tests in `engine/wc/`.
- **C4. Batches of 30–40** with their mechanic. Before the pool arrives, order by mechanic cluster; afterwards by pool
  impact. Per card: read keyteki, implement, port the spec, add a `card-tags.txt` line, add to `verified-cards.txt`
  when all portable specs pass. `FULL` only when every sentence is done.
- **Exit:** every `wc` pool card is implemented and verified or explicitly `BLOCKED`; remaining `PARTIAL` cards are
  listed with reasons. Then audit the cards outside the pool.

## Phase D — AI coverage

Each item behind a switch, measured with `tools/ai-ab.py`.

- **Saurian amber:** whether to exalt (it feeds the opponent when the creature dies), spending from creatures, and
  keep the valuation of captured amber right for amber we put there ourselves.
- **Ward and enrage targets;** fight scoring against warded creatures (the forecast in `FightRules` must know ward).
- **Star Alliance:** off-house allowances in house choice and play order.
- **Keys:** WC forge cards as key cheats (as `aoaKeyCheats` does), key-cost timing.
- **Wipes:** `ai/situational-cards-wc.txt` with victim lists (`tertiate`, `ragnarok`, `quintrino-flux`, …), and
  damage-combo and play-timing tags.
- **"May" choices:** a sensible answer for each, not "always yes".
- **"Play/Fight/Reap" replay value** (`hasPlayEffect`); affects AoA too, so measure it on all pools.
- Then per-card ablation (`avoidPlays`) on the `wc` pool, and a misplay audit of what it flags.

## Phase E — Pool, ladders and rating

- `452 → wc` in `DeckRatingService`, `cota,aoa,wc` in `aember.pools.all-members`, tracker `docs/deck-pool/wc.md`.
- A ladder before the Phase C exit is a smoke run and is not published.
- Publish `wc`, then `all`. Re-check that `cota` and `aoa` are bit-identical.

## Order

A → C1 → B and C together, mechanic by mechanic → pool smoke runs once the owner's decks are in → D → E.

## Verification

1. `./gradlew test` (import, registration, WC parity, anchoring, composite pool).
2. `wc-inventory.csv` and `wc-mechanics.md` have no unexplained gaps; `specDriftCheck` passes for all three sets.
3. `cota` and `aoa` ladders bit-identical to the references, or every difference explained by a logged fix.
4. `wc` ladder, then `all`: 0 failures; look into draws and round counts far from the other pools. Read verbose logs of
   WC matches for exalt, ward, enrage, blasters and off-house plays.
5. `rate` on a WC deck returns `set` and `all` scores.
6. `tools/smoke-test.py` covers a WC deck.
7. Update AGENTS.md (state, DSL coverage, tests, Known Gaps, new-set checklist).
