# Mass Mutation: what is in, what is pending

State on 2026-12-31, keyteki `695400f37`. Done without new mechanics, AI changes or ladders.

## Coverage

- 425 ids: 164 reprints (they reuse their scripts) and 261 new.
- New: **215 implemented**, 46 pending (`src/test/resources/fidelity/mm-pending.txt`).
- Of the 215, 208 are in `verified-cards.txt`. Not listed: the six whose whole text is `Enhance` (general-xalvador,
  gloriana-s-attendant, infomorph, mutagenesis-researcher, mutant-cutpurse, splinter) and library-card.
- Card files: `domain/engine/cards/Mm*.kt`. Tests: `engine/mm/`.

**A pending card is not inert when simulated: it plays with its printed type, power and amber and no text.** A half of a
gigantic creature therefore enters play alone with the whole creature's power. Do not rate an MM deck yet: bonus icons
are not resolved and there is no `mm` pool.

## Pending cards by the engine work they need

### Bonus icons (plan B1, B2): 13

adaptoid, amphora-captura, chronus, ensign-el-samra, fission-bloom, lcdr-trigon, maleficorn, master-of-the-grey,
mindfire, reclaimed-by-nature, scrivener-favian, wail-of-the-damned, wild-bounty

### Gigantic creatures (plan B4): 7

deusillus, deusillus2, niffle-kong, niffle-kong2, ultra-gravitron, ultra-gravitron2, it-s-coming

### Other mechanics (plan B3): 26

| Mechanic | Cards |
|---|---|
| A creature that cannot fight, or an upgrade that stops its host reaping or fighting | access-denied, detention-coil, shoulder-id, saurian-egg |
| New damage rules (immunity, shared fight damage, no damage for a turn, every creature 1 power) | ardent-hero, drecker, lucky-dice, the-pale-star |
| New restrictions (named card, conditional no-steal, wider taunt, no destroyed effects) | etan-s-jar, cephaloist, lady-loreena, purifier-of-souls |
| Granted or temporary text, traits and types | johnny-longfingers, curia-saurus, mutation-of-cunning, mutation-of-fury, mutation-of-instinct, animator, mole, blossom-drake |
| Triggers and conditions the engine does not track | sloth (creatures used this turn), commander-dhrxgar (where an upgrade went), relentless-creeper (from the discard pile), waking-nightmare (cost counted on the opponent's turn), fandangle (enters ready by house), the-archivist (picking up part of the archives) |

## Engine changes made for the implemented cards

Small ones, none meant to change a game of the earlier sets:

- A forge made by an effect on the other player's turn no longer adds that player's "+A on your next turn" cost
  (`EffectResolverControl`). Found with Keyfrog.
- Static `ADD_KEYWORD` grants nothing when its amount is 0 (`EffectRegistry`).
- Three artifact-use helpers in `EffectResolverReactions` are `internal`.
- A deck's house for a card is read from the deck (`CardLibrary.cardData`); stored decks of the earlier sets already
  agree with the catalog.

## Known differences from keyteki

- Order of simultaneous triggers is fixed: library-card with Labwork, Blast Shielding with Universal Translator,
  Legion's March with Kangaphant, two Keyfrogs.
- A copied card keeps its own house: Dark Harbinger readies when Mimicry copies a non-Untamed action.
- A creature put into play by an effect goes to a fixed flank.
- Spectral Tunneler does not make a creature a flank creature (it is `PARTIAL`), so Growth Surge cannot start there.

Found in earlier sets while running their waiting cases, **not changed**:

- Saury About That: the destroyed creature's Destroyed ability resolves after its controller has gained the amber.
- Sneklifter leaving play returns every borrowed artifact; this now includes one taken with Borrow.

## Facts the plan did not have

- keyteki counts the top (art) half of a gigantic creature as having no traits and no power. Purify and Blast from the
  Past follow that; copy identity and B4 will have to.
- keyteki files `ortannu-the-chained` under `04-MM` though it is not in the MM pack; the drift check now counts only
  cards of the set's pack.
- Cyber-Clone copies the card itself, not what it may be a copy of (a copied Mimic Gel gives 0 power).

## Left of the plan

Phase 0's "ladders identical after import" gate (no ladders were run), B1 to B4 and the 46 cards, Phase D (AI, including
the tag questions below) and Phase E (pool, ladders, rating).

For Phase D: `DamageComboTagsTest` exempts dark-minion, hystricog, dark-wave, pincerator, legion-s-march and
z-ray-blaster from the damage-combo AI tag, and `PlayTimingTagsTest` exempts dark-mber-vault. Each needs a decision.
