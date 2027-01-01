# Plan — Add Mass Mutation (MM)

Written 2026-12-24 against AGENTS.md, the plans of the earlier sets (now only in git history), the code and the keyteki
checkout (`695400f37`).

## Progress

On branch `feature/mass-mutation`.

- 2026-12-31: Phase A done (catalog, import, fixtures, tooling); 215 of the 261 new cards.
- 2027-01-01: B1 to B4 done; all 261 new cards (Lady Loreena after the taunt rule of batch 161).
- 2027-01-01 (batch 162): Phase D first pass and Phase E done: owner pool of 28 decks, `mm` and `all` ladders published,
  `cota`, `aoa` and `wc` ratings identical to batch 161.
- The engine regression check was made with `tools/ai-trace.py` against the build before the engine work.
- Open from Phase D: "you may exalt" choices, play-timing and damage-combo tags, card and combo reviews.

What the mechanics do and what differs from keyteki: `docs/fidelity/mm-mechanics.md`. Later-set cases:
`docs/fidelity/mm-later-set-notes.md`.

## Goal

Import MM (expansion 479), simulate MM decks, rate them in a new `mm` pool, and add that pool to `all`. A newly
imported MM deck gets two Aember Scores, as decks of the earlier sets do.

AGENTS.md "Importing Cards from a New Set" is the base checklist; this plan overrides it where they differ. Project
rules apply: realism and keyteki fidelity decide, not agreement with tiers; do not commit unless asked; a ladder is
published after every batch.

## Facts checked (2026-12-24)

| Fact | Consequence |
|---|---|
| `MM.json`: 438 rows, 425 unique ids, all expansion 479. No anomaly expansion | One expansion row |
| Houses: Dis, Logos, Sanctum, Saurian, Shadows, Star Alliance, Untamed. No Brobnar, no Mars | No new house |
| Card types creature / action / artifact / upgrade; keywords all exist (elusive, skirmish, taunt, alpha, omega, deploy, poison, hazardous, assault) | No new type or keyword |
| 164 reprints (WC 74, CotA 60, AoA 30), 261 new ids: 159 creatures, 61 actions, 30 artifacts, 11 upgrades. 3 of the 261 are the art halves of gigantic creatures | Reprints reuse their scripts; 258 new behaviours |
| By house (new): Saurian 44, Dis 39, Star Alliance 39, Untamed 37, Logos 36, Shadows 34, Sanctum 32 | Batches by house |
| 249 new ids have a keyteki card file and spec. 12 have neither (keyword or `Enhance` only) | Parity can be ported card by card |
| Reprints match in stats; 68 differ in wording (mostly "Sacrifice" → "Destroy"). `orb-of-wonder` is Sanctum here, Brobnar in WC | House must come from the deck (A2) |
| `dark-æmber-vault` is printed in 7 houses, `exchange-officer` in 6, `it-s-coming` in 3, one catalog row each | Same (A2) |
| 164 reprints: 104 in the verified registry, 60 not. `fertility-chant` and `stampede` are `PARTIAL` | Small debt carried in |
| Sanitized ids of the four packs do not collide | Keep `sanitizeId` |
| **Enhancements:** 32 new cards say `Enhance`. The icons are not card behaviour: Master Vault lists them per copy in `data.bonus_icons` (`capture`, `damage`, `draw`, `amber`), on any card of the deck, reprints and legacy cards included | The main new mechanic (B1, B2) |
| Our parser builds `bonus_icons` with `associate` by card uuid and counts copies by uuid: copies of one card with different icons collapse into one, with the last copy's icons | Import bug for MM (A2) |
| The engine resolves only `catalog.amber`; `DeckCard.enhancements` is stored and never read | New engine work |
| Zones (`library`, `hand`, `discard`, `archives`, `purged`) are `MutableList<String>` of card ids (about 580 accesses) | A copy's icons are lost on the first move (B1) |
| keyteki resolves icons after the card has entered play, before its Play ability. We gain the amber before the creature is inserted | Order must change (B2) |
| **Gigantic creatures:** `deusillus`, `niffle-kong`, `ultra-gravitron`. Master Vault sends two cards with one title (`Gigantic Creature Base` and `Gigantic Creature Art`); keyteki gives the art half the id suffix `2` | The parser maps both to the base id (A2); new engine work (B4) |
| 89 card rows have the Mutant trait; 26 new cards exalt, 8 ward, 4 enrage | Ward, exalt and enrage exist since WC |
| keyteki has a real MM deck as a fixture: `test/fixtures/master-vault/decks/49af558c-…json` (enhanced, gigantic, It's Coming, a legacy card, reprints, non-ASCII name), with the expected parse | Import test without waiting for the pool |

## Owner input

1. **MM pool** (needed for priorities in C and for E): 30–40 deck UUIDs spanning S+ … Z in `mm-pool.txt` and
   `docs/deck-pool/mm-tiers.json` (`{deckUuid: tier}`, S+=6 … Z=0). There are 261 new ids, so more decks are better.
   Include a deck with a gigantic creature, a maverick and several enhanced cards. Master Vault throttles after about 14
   imports in a row (429): wait a minute between bursts. Phases A and B do not wait for this.
2. **Gigantic creatures:** the default is to implement them (B4) before the pool is rated. A deck holding one shows it
   as a gap until then.

## Lessons from WC that change the order

- A card is done only when its spec is ported and passing, or listed as `BLOCKED` with a reason.
- The parity batches found rule errors in cards already declared `FULL`, mostly **fixed choices where keyteki prompts**
  (optional effects, any creature of either side, the player's own order). Write every such choice through the pick /
  confirm hooks the first time, with the default as the unscripted answer.
- "After a creature is played" must check `CreatureEnteredPlay.played`; "after a fight" must use `FightUsed`, which
  also fires for fights cut short by assault or hazardous.
- Ask of every AI switch that it changes something before reading its A/B (batch 129).
- The AI must know a mechanic before a smoke ladder means anything (Crassosaurus, batch 89).

## Phase 0 — Baseline

- Baseline: the current ladders under "State" in AGENTS.md when MM work starts (seed 12345, 30 per pairing).
- `./gradlew test` and `./gradlew specDriftCheck` pass on a clean tree; note the keyteki commit.
- **Regression gate for every phase:** work meant only for MM leaves the `cota`, `aoa` and `wc` ladders bit-identical.
  A change is either a found bug (a row in `docs/fidelity/anomaly-fix-log.md`) or a mistake. `all` changes only when `mm` joins it.

## Phase A — Catalog and import

- **A1. Expansion.** Add 479 to `SUPPORTED_EXPANSIONS`. Run `CardText.normalize` over every MM card and read the
  results (the icon letters `D`, `R`, `PT` in "Enhance …" and "… bonus icon" must stay readable; the text has
  `\r`, `\x0b`, ` ` and BOM characters).
- **A2. Deck parser.**
  - One `DeckCard` row per distinct (card, icons, house): read `bonus_icons` as a list per card uuid and give each copy
    its own entry. `deck_cards` has no unique constraint, so no migration.
  - `effectiveHouse` is the house Master Vault sends, always (today only for mavericks and anomalies).
    `CardLibrary.cardData(id, deck)` must follow it.
  - A `Gigantic Creature Art` card (also `Creature2`) gets the id suffix `2`, as keyteki's `isGiganticArtHalf`.
- **A3. Fixtures** in `src/test/resources/decks/`: keyteki's `49af558c` deck and, from the owner, a maverick and a deck
  with two differently enhanced copies of one card. All titles of the pack resolve (non-ASCII ones resolve by name).
- **A4. Tooling** (done first, as for WC): `mm` in `fidelity-inventory.py` (→ `docs/fidelity/mm-inventory.csv`, own
  sources digest), `port-keyteki-specs.mjs`, `specDriftCheck`, `deck-cards.py`, `ratings_io.py`, `ladder-report.py`,
  `ladder-compare.py`, `play-order-audit.py`. `src/test/resources/fidelity/mm-pending.txt` as `wc-pending.txt` was: the
  ratchet accepts those ids as unregistered and the text audits skip them. A `MmRandomMatchTest` from the first batch.
- Tests: card counts, reprints not moved or duplicated, second start is a no-op, the parser cases above.

## Phase B — Engine mechanics

First write `docs/fidelity/mm-mechanics.md`: read the keyteki file of every new card and confirm or correct the lists
below, which come from the card texts and a partial read of keyteki (`ResolveBonusIconsAction`, `GiganticCard`,
`PutIntoPlayAction`, `player.moveCard`).

### B1. Copy identity

A copy's icons and house must survive every zone move.

- **Recommended: a copy key.** A copy that differs from the catalog row is stored in the zones as `id#variant`
  (for example `infomorph#RR`). `CardLibrary.cardData` returns the catalog row with that copy's icons and house;
  `scriptFor` uses the base id. Code that compares ids (about 30 literal comparisons, "each copy of X", the six-name
  rule, tag lookups, AI card lists, log slugs in `probe-deck.py`) must use the base id.
- The alternative, a `CardRef` type in every zone, is checked by the compiler but touches several hundred lines.
- **Gate:** a test mode that gives *every* copy a neutral variant. The test suite passes and the three ladders are
  bit-identical. This finds the raw id comparisons. (`#` sorts before `-`, so id ordering does not change.)

### B2. Bonus icons

| Part | keyteki | Cards |
|---|---|---|
| Resolve printed amber, then enhancements, after the card entered play and before its Play ability; also on effect plays and on Mimicry / Mimic Gel copies | `ResolveBonusIconsAction`, `playAsCopy` | all |
| `damage`: 1D to any creature, mandatory. `capture`: a friendly creature captures 1, if possible. `draw`, `amber` | same | all |
| Replace an icon (each source once per icon; a chain is possible) or forbid them | `mayResolveBonusIconsAs`, `playerCannot` | `amphora-captura`, `scrivener-favian`, `master-of-the-grey` |
| Resolve again | `resolveBonusIconsAdditionalTime` | `fission-bloom`, `wild-bounty` |
| Resolve another card's icons | `resolveBonusIcons` | `ensign-el-samra`, `lcdr-trigon`, `reclaimed-by-nature`, `ultra-gravitron` |
| Read or react to icons | — | `mindfire`, `wail-of-the-damned`, `adaptoid`, `maleficorn`, `chronus`; reprints `infurnace`, `rustgnawer` (today they read printed amber) |

A creature can die to a damage icon, its own included, before its Play ability; run the state check between.
`Scenario` needs a way to set a card's icons, and the porter must translate `x.enhancements = [...]` (15 MM specs,
9 older ones: A Fair Game, Mimicry, Save the Pack, Baron Mengevin, Golden Aura, Prince Derric, Rustgnawer, Book of
leQ, Infurnace).

### B3. Other mechanics

| Mechanic | New cards (examples) |
|---|---|
| **Granted traits** until the start of your next turn | `mutation-of-cunning` / `-fury` / `-instinct` |
| **Mutant** as a filter (wipes, immunity, triggers) | `gizelhart-s-wrath`, `dark-wave`, `krrrzzzaaap`, `pismire`, `the-shadowsmith` |
| **Sin creature counts** | the seven `demon, sin` Dis creatures |
| **Set or derived stats** | `the-pale-star` (1 power, 0 armor), `picaroon`, `cyber-clone`, `blossom-drake` |
| **Blank artifact text; no Destroyed effects** | `blossom-drake`, `purifier-of-souls` |
| **Artifact as a creature** (see Auto-Legionary) | `animator` |
| **Upgrades:** move, "after an upgrade is attached / enters play", play as upgrade (exists) | `blast-shielding`, `commander-dhrxgar`, `armory-officer-nel`, `away-team`, `securi-droid`, `stealthster`, `matter-maker` |
| **Name a card** (also binds effect plays, Known Gap #3) | `etan-s-jar` |
| **Damage rules** | `drecker`, `shoulder-id`, `ardent-hero`, `hadron-collision`, `galeatops`, `gladiodontus`, `lady-loreena` (taunt reaches two away) |
| **Keys:** unforge, forge from a card, cost changes | `break-key`, `turnkey`, `keyfrog`, `desire`, `waking-nightmare`, `auto-vac-5150`, `titan-engineer`, `faust-the-great` |
| **Spending amber on cards**, also the opponent spending it from a creature | `monument-to-shrix`, `mole` |
| **Named counters** | `book-of-malefaction` (warrant), `mastermindy` (scheme) |
| **Top of deck** (check the no-reshuffle rule, batch 71's open item) | the `xeno-*` cycle, `vandalize`, `survey`, `new-frontiers`, `scout-pete`, `saurian-egg` |
| **Archives:** face-up card and partial pickup, creatures into owners' archives | `the-archivist`, `mind-over-matter` |
| **Borrowed cards and house changes** | `borrow`, `shadowsaurus`, `kartanoo`, `exchange-officer` |

### B4. Gigantic creatures

- Both halves in hand to play it (with a choice between art halves whose icons differ); from another zone it needs two
  play allowances, otherwise the play fizzles. The same for put-into-play effects (Æmberlution, Gebuk).
- One creature in play: stats, traits and keywords from the base half, icons from the art half.
- On leaving play, both halves go to the destination together (discard, archives, hand, deck, purged, abducted), and
  each is a card there.
- Cards: `deusillus`, `niffle-kong`, `ultra-gravitron`, `it-s-coming`. keyteki has a spec for each.

Also check which gaps in AGENTS.md MM reaches: effect-played cards and restrictions, taken creatures on the right
flank (batch 76), and the trigger-order prompts behind many `BLOCKED` cases.

## Phase C — The 261 new ids

No generator: every card is written by hand from its keyteki file.

- **Files.** `MmCards*.kt` by house, helpers in `MmSupport.kt`, registered in `CardLibraryConfig`. A card id is
  implemented once. The 12 keyword / `Enhance` cards are registered first.
- **Batches of 30–40** with their mechanic. Before the pool arrives, order by mechanic cluster; afterwards by pool
  impact. Per card: read keyteki, implement, port the spec, delete its `mm-pending.txt` line, add its `card-tags.txt`
  line, add it to `verified-cards.txt` when all portable specs pass. `FULL` only when every sentence is done.
- **Specs that need later-set cards:** comment those cases out (`LATER-SET`), keep the card working, note them in
  `docs/fidelity/mm-later-set-notes.md`.
- **Unblock the earlier sets.** MM brings cards that earlier specs waited for: Chronus, Bull-wark, Dark Minion, Keyfrog,
  Turnkey, Securi-Droid, Niffle Kong, Imp-losion, Xeno Thief, Lyco Thief, Johnny Longfingers, Ardent Hero, Animator,
  The Pale Star, Æmberlution, Gladiodontus, Bot Bookton, Infomorph. Uncomment those cases and update
  `wc-later-set-notes.md` and the `BLOCKED` comments.
- **Exit:** every `mm` pool card is implemented and verified or explicitly `BLOCKED`; then the cards outside the pool.
  Remaining `PARTIAL` cards are listed with reasons.

## Phase D — AI coverage

Each item behind a switch, measured with `tools/ai-ab.py`.

- **Icons in valuations:** the AI reads `catalog.amber` as the value of a card's pips (mulligan, play score, card play,
  Arise!, bank exposure, picks, Infurnace). Value a copy's icons instead, in house choice too.
- **Icon choices:** which creature takes the damage (finish a kill, avoid our own, know ward and armor), which captures
  (the creature least likely to die), when to use Amphora Captura and Scrivener Favian.
- **Gigantic:** hold the half in hand while the other is in the deck; discard and archive picks; It's Coming.
- **Wipes:** `ai/situational-cards-mm.txt` with victim lists (`gizelhart-s-wrath`, `savage-clash`, `krrrzzzaaap`,
  `æmberlution`, `mind-over-matter`, `dark-wave`, `skixuno`, …). The Pale Star is an Omni, which wipe rules do not see
  yet (open item).
- **Keys** (Desire, Turnkey, Break Key, key-cost cards), **exalt** (re-check "always exalt", batch 128, with MM's
  `you may exalt` creatures), Alpha / Omega, play-timing and damage-combo tags, lock and engine levels by tag A/B.
- Then per-card ablation (`avoidPlays`) on the `mm` pool, and a misplay audit of what it flags.

## Phase E — Pool, ladders and rating

- `479 → mm` in `DeckRatingService`; `mm` in `aember.pools.all-members` (the defaults in `DeckPoolService` and
  `LadderService`); tracker `docs/deck-pool/mm.md`.
- A ladder before the Phase C exit is a smoke run and is not published.
- Publish `mm`, then `all`. Re-check that `cota`, `aoa` and `wc` are bit-identical.
- Size: with about 35 MM decks `all` has 150 decks, 335,250 matches (about 5 minutes at the ~1,100 matches/s in
  AGENTS.md, about 14 MB on disk).
- Update AGENTS.md (state, DSL coverage, tests, Known Gaps, new-set checklist).

## Order

A → B1 (with its gate) → B2 → C together with B3, mechanic by mechanic → B4 → pool smoke runs once the owner's decks
are in → D → E.

## Verification

1. `./gradlew test` (import, parser cases, registration, MM parity, neutral-variant gate, composite pool).
2. `mm-inventory.csv` and `mm-mechanics.md` have no unexplained gaps; `specDriftCheck` passes for all four sets.
3. `cota`, `aoa` and `wc` ladders bit-identical to the references, or every difference explained by a logged fix.
4. `mm` ladder, then `all`: 0 failures; look into draws and round counts far from the other pools. Read verbose logs of
   MM matches for icon resolution, replacements, gigantic plays and leaving play, and Mutant wipes.
5. `rate` on an MM deck returns `set` and `all` scores, and lists its non-`FULL` cards.
6. `tools/smoke-test.py` covers an MM deck.
