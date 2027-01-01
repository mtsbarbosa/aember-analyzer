# Mass Mutation: what is in, what is pending

State on 2027-01-01 (batch 165), keyteki `695400f37`.

## Coverage

- 425 ids: 164 reprints (they reuse their scripts) and 261 new.
- New: **261 implemented**; 260 are in `verified-cards.txt`. Not listed: library-card (simultaneous triggers have a
  fixed order, which changes what it does).
- Card files: `domain/engine/cards/Mm*.kt`. Tests: `engine/mm/`.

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

## What the AI does with them (batch 162)

- Wipe tags: `ai/situational-cards-mm.txt` (`wipes.mmWipes`); the victims come from the card scripts.
- Gigantic creatures: a half is kept when the other half is held or archived (`cards.giganticPair`). Waiting with a
  lone half while the other is in the deck lost (-1.08% ±0.45), and so did leaving a lone half out of the house choice
  (-1.73% ±0.62).
- Bonus icons: amber icons count like printed amber. A value for capture, damage and draw icons changed nothing and was
  removed. A damage icon picks its target like any damage; a capture icon goes on the creature hardest to kill.
- `greed` is tagged `AMBER_ENGINE=4`: the other side gains by killing it.
- Conditional steal Actions (Even Ivan, Odd Clawde, Crewman Jörg) declare what they would take now (`stealing`,
  `cards.conditionalSteals`), so they are weighed against reaping.
- Fission Bloom and Wild Bounty (`REPEATS_ICONS`) go just before the card whose icons they double
  (`cards.iconRepeatTiming`).
- Exile (`GIVES_CREATURE`) costs the creature given away unless its amber completes a key (`cards.giveAwayCost`).
- Painmail (`HARMS_HOST`) and Mole (`LENDS_HOST_AMBER`) may go on either side, as in keyteki; the AI puts them on
  enemy creatures (`picks.harmfulUpgradeTargeting`) and leans to Dis while enemies wear Painmail
  (`house.houseHarmUpgradeWeight`). Other upgrades are still offered on one side only.
- The Sting (`SKIPS_OWN_FORGE`, a reprint) is not played while a key is payable and is destroyed once it is
  (`cards.forgeSkipTiming`, `house.houseForgeSkipBonus`).
- Amphora Captura turns an amber or draw icon into a capture when that stops the opponent's forge
  (`picks.bonusCaptureDenial`). Mutagenic Serum waits for a Mutant it would unlock (`combat.unlockNeedsTarget`).
- Chant of Hubris (a reprint) moves our amber onto their creatures (`picks.amberMoveTargets`), [REDACTED] pulls the
  house choice as its counters grow (`house.houseChargeKeyWeight`).
- Transporter Platform (a reprint) is used only when returning a creature and playing it again pays, and takes that
  creature (`picks.returnByWorth`): the amber on it goes to the opponent.
- A new creature takes the flank that keeps a "while in the center" creature in the middle (`WANTS_CENTER`,
  `combat.centerPlacement`).
- A removal only some creatures are open to (Beware the Ides, Fangs of Gizelhart, Wail of the Damned and the like) and
  Soul Fiddle declare whom they can hit, and are not used when that is only ours (`cards.ownTargetsByCandidates`).
- Tag `DEATH_PAYS=n` (all sets): the amber a creature's owner is up when it is destroyed (the Fiends, Brabble, Rad
  Penny coming back to steal). Fight scoring counts it against a kill (`combat.deathPaysWeight`). Removal and damage
  choices do not yet.

Still open: "you may exalt" and other new "may" choices take the script's default; archives are taken all or none;
no damage-combo or play-timing tags for MM cards (`DamageComboTagsTest` exempts dark-minion, hystricog, dark-wave,
pincerator, legion-s-march, z-ray-blaster and deusillus, `PlayTimingTagsTest` dark-mber-vault).
