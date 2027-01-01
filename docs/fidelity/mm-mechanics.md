# Mass Mutation: what is in, what is pending

State on 2027-01-01, keyteki `695400f37`. No AI setting was changed and no ladder was run.

## Coverage

- 425 ids: 164 reprints (they reuse their scripts) and 261 new.
- New: **260 implemented**, 1 pending (`src/test/resources/fidelity/mm-pending.txt`).
- Of the 260, 259 are in `verified-cards.txt`. Not listed: library-card (simultaneous triggers have a fixed order, which
  changes what it does).
- Card files: `domain/engine/cards/Mm*.kt`. Tests: `engine/mm/`.

**Pending: lady-loreena** ("taunt also protects neighbors' neighbors"). keyteki's taunt protects only the taunt
creature's neighbors; the sim lets one taunt creature shield the whole enemy line from non-taunt attackers. The card
cannot be done faithfully on that rule, and fixing the rule changes games of every set, so it needs its own batch with
ladders.

Do not rate an MM deck yet: there is no `mm` pool and the AI has not been taught the new mechanics (Phase D).

## How the new mechanics work

- **Copy keys (B1).** A zone holds `id` or `id#icons` (`CardKey`), so a copy keeps its enhancements through every move.
  Decks of the earlier sets hold plain ids.
- **Bonus icons (B2).** `BonusIconResolution`: after the card is in play and before its Play ability, one icon after the
  other, with replacement (Amphora Captura, Scrivener Favian) and repeats (Fission Bloom, Wild Bounty).
- **Rules (B3).** New `CardScript` hooks for damage immunity, stealing instead of damage, copied fight damage, blocked
  or granted Destroyed abilities, forbidden names, entering ready, returning from the discard pile, blanked artifacts
  and taking part of the archives; timed grants and animated artifacts on `InPlayCard`. Most of the cards are in
  `MmCardsRules.kt`.
- **Gigantic creatures (B4).** The two halves are played as one creature whose key names both
  (`deusillus+deusillus2`); its id, power, armor and traits are the bottom half's, its bonus icons the top half's.
  `GameState.splitGigantics` makes two cards of it again after it leaves play. The art half loads without power, armor
  and traits. A lone half cannot be played or put into play.

## Regression check on the earlier sets

`tools/ai-trace.py`, 2,875 verbose matches on the `all` pool, compared with commit `1862240` (catalog and MM cards, no
engine work):

- After B1 and B2: one log line moved (the amber from bonus icons is now written after the card has entered play);
  with those lines set aside no match differs, and keys and winners are the same everywhere.
- After B3 and B4, and with every copy key suffixed (`-Daember.neutralCardKeys=true`): no match differs from that
  build.

Ladders were not run.

## Smaller engine changes

None meant to change a game of the earlier sets:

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
- An effect cannot play or put into play half a gigantic creature, also when the other half is in hand; keyteki
  allows it from the hand.
- Playing a gigantic creature with two different top halves in hand takes the one with the most icons.
- A card's house is read from the deck by card id, not per copy: a deck with a maverick copy of a card it also holds
  in that card's own house would treat both alike.
- Mimicry copying an action without enhancements does not resolve its printed amber icon (keyteki does). Also true of
  the earlier sets; fixing it changes their games.
- Spectral Tunneler does not make a creature a flank creature (it is `PARTIAL`), so Growth Surge cannot start there.

Found in earlier sets while running their waiting cases, **not changed**:

- Saury About That: the destroyed creature's Destroyed ability resolves after its controller has gained the amber.
- Sneklifter leaving play returns every borrowed artifact; this now includes one taken with Borrow.

## Facts the plan did not have

- keyteki counts the top (art) half of a gigantic creature as having no traits and no power.
- keyteki files `ortannu-the-chained` under `04-MM` though it is not in the MM pack; the drift check now counts only
  cards of the set's pack.
- Cyber-Clone copies the card itself, not what it may be a copy of (a copied Mimic Gel gives 0 power).

## Left of the plan

Lady Loreena (the taunt rule), Phase 0's "ladders identical after import" gate (no ladders were run), Phase D (AI) and
Phase E (pool, ladders, rating).

For Phase D:

- `DamageComboTagsTest` exempts dark-minion, hystricog, dark-wave, pincerator, legion-s-march, z-ray-blaster and
  deusillus from the damage-combo AI tag, and `PlayTimingTagsTest` exempts dark-mber-vault. Each needs a decision.
- The AI knows nothing new: it treats a lone gigantic half like any card in hand, does not count a top half's icons
  when it values playing the creature, takes all of its archives or none, and takes the default in the new "may"
  choices.
