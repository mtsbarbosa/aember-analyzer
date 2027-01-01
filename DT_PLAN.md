# Plan — Add Dark Tidings (DT)

Written 2027-01-01 against AGENTS.md, `MM_PLAN.md`, the AoA and WC plans (now only in git history), the code and the
keyteki checkout (`695400f37`).

## Progress

Not started.

## Goal

Import DT (expansion 496), simulate DT decks, rate them in a new `dt` pool, and add that pool to `all`. A newly imported
DT deck gets two Aember Scores, as decks of the earlier sets do.

AGENTS.md "Importing Cards from a New Set" is the base checklist; this plan overrides it where they differ. Project
rules apply: realism and keyteki fidelity decide, not agreement with tiers; do not commit unless asked; a ladder is
published after every batch.

## Facts checked (2027-01-01)

| Fact | Consequence |
|---|---|
| `DT.json`: 429 rows, 429 unique ids, all expansion 496. No anomaly expansion | One expansion row |
| Houses: Logos, Sanctum, Saurian, Shadows, Star Alliance, Unfathomable, Untamed. No Dis | `House.UNFATHOMABLE` exists; check the `houses` table holds it |
| One row is **The Tide**: type `the tide`, house `thetide`. keyteki adds it to a deck as a non-deck card and never shuffles it | The pack does not load today, and our game setup puts every deck entry into the library (A1, A2) |
| 150 reprints (WC 53, CotA 43, MM 41, AoA 13), 278 new playable cards: 148 creatures, 84 actions, 37 artifacts, 9 upgrades | Reprints reuse their scripts |
| By house (new): Unfathomable 61, Logos 38, Untamed 37, Sanctum 36, Star Alliance 36, Saurian 35, Shadows 35 | Batches by house |
| **Evil Twins:** 49 of the new cards, ids ending `-evil-twin`. Same title as the normal card, different text. All 49 normal cards are in the DT pack | 49 separate behaviours. Today the parser would **silently import a twin as the normal card** (A2) |
| `docs/04-sets/05-dt.md` calls the twins reflections of cards from other sets | Wrong; correct it |
| 274 new ids have a keyteki card file and spec. `sir-bevor` and `horrid-synan`, with their twins, have keywords only | Parity can be ported card by card |
| About 23 DT specs set up cards of later sets; 1 sets enhancements | `LATER-SET` cases, as before |
| Reprints match in stats; 104 differ in wording. `orb-of-wonder` is Sanctum here, `valoocanth` Unfathomable | House already comes from the deck (MM A2) |
| 150 reprints: 107 in the verified registry, 43 not. `fertility-chant`, `fuzzy-gruen`, `stampede` are `PARTIAL` | Small debt carried in |
| `valoocanth` (a reprint) is declared `FULL` with "the tide is never low" | Wrong once DT is in: it cannot be used at low tide (B1) |
| 82 new DT card files use the tide | The tide is the set's main mechanic |
| DT text writes amber, damage, tide, capture and draw as private-use glyphs (U+F360, F361, F566, F565, F36E). No earlier pack does | `CardText.normalize` handles none of them (A3) |
| Keywords all exist; `CardType.THE_TIDE` exists | No new keyword |
| Pack ids of the five sets do not collide after `sanitizeId` (`æ` is dropped: `lrie-of-the-lake`) | Keep `sanitizeId` |
| Enhancements continue; only `giltspine-netcaster` and its twin say `Enhance`. No gigantic creatures | The MM engine work covers both |
| keyteki has two real DT decks as fixtures with expected parses: `703bbe54-…` (legacy card) and `0547a0eb-…` (five evil twins, bonus icons) | Import tests without waiting for the pool |
| No DT game in `~/Downloads/keyteki-companion`, `~/everlastin_ezra_logs` or `~/torsen_smitheson_logs` | Nothing human to compare tide use with (owner input 2) |

### The tide, from keyteki

- Neutral at the start. At most one player has high tide; the other then has low tide. Neutral is neither.
- In the main phase a player who does not have high tide may raise it for 3 chains. It is not a play, use or discard.
- keyteki shows the tide, and allows raising it, to **both** players when either deck is a DT deck.
- Card effects raise it without chains. "After you raise the tide" fires only when the tide changes.
- It changes only when someone raises it or a card resets it (`trial-by-water`, which also forbids raising).

## Owner input

1. **DT pool** (needed for priorities in C and for E): 30–40 deck UUIDs spanning S+ … Z in `dt-pool.txt` and
   `docs/deck-pool/dt-tiers.json` (`{deckUuid: tier}`, S+=6 … Z=0). With 278 new ids, more decks are better. Include a
   few evil twin decks. Space the imports (Master Vault answers 429 after about 14). Phases A and B do not wait.
2. **How you raise the tide** (needed for D): a few recorded DT games, or a description of when you pay the chains. This
   is the set's main AI decision and there is nothing to measure it against yet.

## Lessons from MM that shape the order

- A card is done only when its spec is ported and passing, or listed as `BLOCKED` with a reason.
- Write every "may" and every choice keyteki prompts through the pick / confirm hooks the first time, with the default
  as the unscripted answer.
- A conditional Action must declare what it would take now, or the AI reaps instead of using it (Even Ivan, batch 163).
  DT has many Actions and Reaps that depend on the tide.
- Implementing new cards finds errors in shared rules (taunt, batch 161): each is its own anomaly-fix row and ladder.
- Ask of every AI switch that it changes something before reading its A/B (batch 129).
- The AI must know a mechanic before a smoke ladder means anything.

## Phase 0 — Baseline

- Branch `feature/dark-tidings` from `feature/mass-mutation`.
- Baseline: the ladders under "State" in AGENTS.md when DT work starts (seed 12345, 30 per pairing). At the time of
  writing, batch 163.
- `./gradlew test` and `./gradlew specDriftCheck` pass on a clean tree; note the keyteki commit.
- Record `tools/ai-trace.py` on the build before the engine work.
- **Regression gate for every phase:** work meant only for DT leaves the `cota`, `aoa`, `wc` and `mm` ladders
  bit-identical. A change is either a found bug (a row in `docs/fidelity/anomaly-fix-log.md`) or a mistake. `all`
  changes only when `dt` joins it.

## Phase A — Catalog and import

- **A1. Expansion.** Add 496 to `SUPPORTED_EXPANSIONS`. The pack loader skips The Tide: it is a marker, not a card, and
  `thetide` is not a house. Whether a game has a tide comes from the decks' expansion (`tideRequired`).
- **A2. Deck parser.**
  - Skip The Tide (`card_type` `The Tide`), so it never reaches `deck_cards` or a library.
  - A card of rarity `Evil Twin` resolves to `<id>-evil-twin`, as keyteki's `cardIdFromMasterVault`. The name fallback
    must pick the twin, not the first card with that title.
- **A3. Text.** Map the five glyphs in `CardText.normalize` (`<A>`, `<D>`, and one marker each for tide, capture and
  draw), then read the result for every DT card.
- **A4. Fixtures** in `src/test/resources/decks/`: keyteki's two DT decks, checked against its expected parses.
- **A5. Tooling** (first, as before): `dt` in `fidelity-inventory.py` (→ `docs/fidelity/dt-inventory.csv`,
  `keyteki-sources-dt.sha`), `port-keyteki-specs.mjs`, `specDriftCheck` (`build.gradle.kts`), `deck-cards.py`,
  `ratings_io.py`, `ladder-report.py`, `ladder-compare.py`, `ladder-html.py`, `play-order-audit.py`.
  `src/test/resources/fidelity/dt-pending.txt` as for MM; a `DtRandomMatchTest` from the first batch.
- Tests: card counts, reprints not moved or duplicated, second start is a no-op, a twin imports as a twin, The Tide is
  in no library.

## Phase B — Engine mechanics

First write `docs/fidelity/dt-mechanics.md`: read the keyteki file of every new card and confirm or correct the lists
below, which come from the card texts and a partial read of keyteki.

### B1. The tide

- State in `GameState` (which player has high tide, or none), kept by `PositionCodec`.
- A `RaiseTideAction`: offered by `ActionGenerator` in a game with a DT deck, to either player who does not have high
  tide and is not forbidden; costs 3 chains. `Random`, `Greedy` and `Tactical` AI must handle it (D decides well; until
  then Tactical never raises).
- Confirm in keyteki how it meets the first-turn rule, Alpha and Omega.
- Conditions "tide is high" / "tide is low" for card effects, statics, keywords and play restrictions; the triggers
  after a raise (`player`, `opponent`, either).
- `Scenario` gets `raiseTide` / `lowerTide` / tide assertions; the porter translates keyteki's.
- Fix `valoocanth`.

### B2. Other mechanics

| Mechanic | New cards (examples) |
|---|---|
| **Exhaust** as an effect, on creatures and artifacts | most of Unfathomable: `frigorific-rod`, `the-susurrus`, `rakuzel-s-chant`, `rustmiser`, `thundertow` |
| **Cannot ready** and ready-step replacement | `storm-surge`, `under-pressure`, `kiri-giltspine`, `the-chosen-one`, `trojan-sauropod` (enters ready) |
| **Blank text box; lose keywords** | `eclectic-ambrosius-evil-twin`, `effigy-of-melerukh`, `captain-kresage-evil-twin` |
| **Power counters** (give, remove, move, distribute) and named counters | `sporegorger`(+twin), `æmbermancy`, `the-mysticeti`, `ceaseforge`, `kiligog-s-trench`, `eclectic-ambrosius` |
| **Amber on artifacts** released by a turn event | `bracchanalia`, `ruins-of-archonis`, `dead-man-s-chest`, `primal-relic` |
| **Artifact as a creature** (exists for Animator) | `effigy-of-melerukh`, `the-mysticeti` |
| **Control and house changes** | `whirlpool`, `enlist-numeri`, `diplomat-agung`, `t3r-35a`, `the-ulfberht-device`, `allusions-of-grandeur` |
| **Enters under the opponent's control; their hand is put into play** | `trojan-sauropod` |
| **Opponent's deck and hand** | `drawn-down`, `dive-deep`, `thalassophobia`, `brain-drain`, `bubbles`, `mælstrom`, `thin-the-herd`, `fuguru` |
| **Name cards** | `dark-discovery` |
| **Play limits; granted omega** | `kaupe`(+twin), `chronophage` |
| **Damage, power and armor rules** | `lightsmith-clariel`(+twin), `undagnathus`(+twin), `aja-the-inconspicuous`, `censor-philo`, `isotropic-core`, `avenging-aura` |
| **Purge and return when the source leaves** | `general-sherman` |
| **Keys:** unforge, forge from a card, forbid forging, costs | `groundbreaking-discovery`, `honors-keysis`, `dark-discovery`, `ceaseforge`, `redhand-registry`, `static-collection-array` |
| **Play as upgrade** (exists since WC) | `shield-u-later`(+twin), `t3r-35a` |
| **Cards that name each other** | Verokter's set, `chenille` / `bombyx` / `fifalde`, the two Com. Officers, `omnipus` / `tentaclid` |

A twin shares its name with the normal card: check the six-name rule and every "by name" effect against keyteki.

Also check which gaps in AGENTS.md DT reaches: effect-played cards and restrictions, taken creatures on the right flank,
the reshuffle on top-of-deck effects, and the trigger-order prompts behind many `BLOCKED` cases.

## Phase C — The 278 new cards

No generator: every card is written by hand from its keyteki file.

- **Files.** `DtCards*.kt` by house, helpers in `DtSupport.kt`, registered in `CardLibraryConfig`. A twin sits next to
  its normal card. The 4 keyword-only cards are registered first.
- **Batches of 30–40** with their mechanic. Before the pool arrives, order by mechanic cluster; afterwards by pool
  impact. Per card: read keyteki, implement, port the spec, delete its `dt-pending.txt` line, add its `card-tags.txt`
  line, add it to `verified-cards.txt` when all portable specs pass. `FULL` only when every sentence is done.
- **Specs that need later-set cards:** comment those cases out (`LATER-SET`), keep the card working, note them in
  `docs/fidelity/dt-later-set-notes.md`.
- **Unblock the earlier sets.** Cases waiting for Sea Urchin, Enlist Numeri, Crushing Charge, Bestiarii Urso, Badgemagus,
  Decadence, Diplomat Agung, Effigy of Melerukh, The Mysticeti and the tide: uncomment them and update the later-set
  notes and `BLOCKED` comments.
- **Exit:** every `dt` pool card is implemented and verified or explicitly `BLOCKED`; then the cards outside the pool.
  Remaining `PARTIAL` cards are listed with reasons.

## Phase D — AI coverage

Each item behind a switch, measured with `tools/ai-ab.py`.

- **Raising the tide.** What high tide is worth now and next turn (own cards in play and hand, minus what it takes from
  the opponent) against 3 chains. Cards say what they get from the tide through their scripts or tags, not their text. A
  player without a DT deck also raises, to put the opponent on low tide. Report raises per game, by whom, and compare
  with the owner's games; an A/B win alone does not show the AI raises as people do.
- **Order and house choice:** raise before the cards that profit; count tide bonuses in the house choice.
- **Exhaust targets:** which creature or artifact loses its next turn.
- **Wipes:** `ai/situational-cards-dt.txt` with victim lists (`final-analysis`, `selective-preservation`, `grand-melee`,
  `grand-alliance-council`, `crushing-charge`, `sleep-with-the-fishes`, `wipe-clear`, `kerwollop`, `mind-bullets`,
  `general-sherman`, `first-or-last`, `honor-or-glory`, `washed-away`, …).
- **Keys:** `honors-keysis` and `dark-discovery` in `KeyCheat.kt`; key-cost cards; the Verokter combo.
- Alpha / Omega, play-timing and damage-combo tags, lock and engine levels by tag A/B, "you may exalt".
- Then per-card ablation (`avoidPlays`) on the `dt` pool, and a misplay audit of what it flags.

## Phase E — Pool, ladders and rating

- `496 → dt` in `DeckRatingService`; `dt` in `aember.pools.all-members` (and the defaults in `DeckPoolService` and
  `LadderService`), `ladder-publish.sh`, `matchup_discounts.py`; tracker `docs/deck-pool/dt.md`.
- A ladder before the Phase C exit is a smoke run and is not published.
- Publish `dt`, then `all`. Re-check that `cota`, `aoa`, `wc` and `mm` are bit-identical.
- Size: with 35 DT decks `all` has 188 decks, 527,340 matches (about 8 minutes at the ~1,100 matches/s of the MM plan).
- Update AGENTS.md (state, DSL coverage, tests, Known Gaps, new-set checklist).

## Order

A → B1 → C together with B2, mechanic by mechanic → pool smoke runs once the owner's decks are in → D → E.

## Verification

1. `./gradlew test` (import, parser cases, registration, DT parity, composite pool).
2. `dt-inventory.csv` and `dt-mechanics.md` have no unexplained gaps; `specDriftCheck` passes for all five sets.
3. `cota`, `aoa`, `wc` and `mm` ladders bit-identical to the references, or every difference explained by a logged fix.
4. `dt` ladder, then `all`: 0 failures; look into draws and round counts far from the other pools. Read verbose logs of
   DT matches for tide raises and chains, tide-conditional effects, evil twins and exhaust.
5. `rate` on a DT deck returns `set` and `all` scores, and lists its non-`FULL` cards.
6. `tools/smoke-test.py` covers a DT deck.
