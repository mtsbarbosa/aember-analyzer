# Worlds Collide mechanics

All 294 new cards are implemented; this keeps the keyteki rules as they were read while building ward, enrage
and exalt, and the feature scan of the other clusters. Later changes are in `anomaly-fix-log.md` (batches 89 to 126).

Written 2026-12-19 against keyteki `695400f37`. Sources: `server/game/cards/03-WC` (291 files for the 294 new cards;
`brutodon-auxiliary`, `lieutenant-khrkhar` and `xenos-bloodshadow` have none, they only carry keywords),
`server/game/GameActions/*`, `Card.js`. Pool use = decks of the 28 in `wc-pool.txt` (201 of the 294 new cards appear).

"Read" means the keyteki code of every card in the cluster was read. Clusters marked "scan only" are listed from a
feature scan of the card files (which `ability.actions` / `effects` they use); their exact rules are written here when the
cluster is built, so that the doc never claims more than was read.

## Ward (read)

keyteki: a ward is a token on a creature (`Card.warded`). It is cleared when the card leaves play (`onLeavesPlay` empties
`tokens`).

- **Damage.** `DealDamageAction`: if the creature is warded when the damage event resolves, every damage event to that
  creature in the same window is cancelled, armor is **not** used, and the ward is removed. This covers ability damage,
  fight damage, splash, bonus-icon damage. Poison and "destroyed by damage" follow the damage, so a blocked hit does not
  poison.
- **Destroy, purge, leave play.** `Card.js` gives every creature an interrupt on `onCardDestroyed`, `onCardPurged` and
  `onCardLeavesPlay` (not when the event is a redirect): if the creature is warded the event is **cancelled**, the creature
  stays in play (`moribund = false`) and the ward is removed. So one ward stops one destroy, one purge, one return to hand
  or archive or deck, one sacrifice (a sacrifice is a destroy). It does not stop taking control, or moving on the battleline.
  A destroy that was cancelled leaves the damage on the creature as it was.
- **Granting.** `ward` (add), `removeWard`, `addWardToken` / `removeWardToken` (Hunter or Hunted moves a ward). Warding a
  creature that already has one does nothing. Creatures only.
- **Engine today.** `InPlayCard.ward` and the damage block in `FightRules.hit` / `ActionExecutor.dealDamage` exist since AoA
  (nothing set it). Missing: setting it, ward on ability damage, and the leave-play gate.

Cards: `imperium` (2 friendly), `ancient-power` (each friendly with amber), `axiom-of-grisk` (ward one, destroy each
creature without amber, 2 chains), `tricerian-legionary`, `medic-ingram` (Play/Fight/Reap, may: heal 3 and ward),
`paraguardian` (Reap, may exalt, then ward neighbors), `the-feathered-shaman` (Fight/Reap: ward neighbors), `hapsis`
(after an enemy creature is destroyed fighting it: ward itself, draw), `hologrammophone` (Action: ward a creature),
`hunter-or-hunted` (ward a creature, or move a ward; with a Hapsis-like bonus when the target is warded), `force-field`
(upgrade, Reap: ward this creature), `encounter-suit` (upgrade, interrupt when an action card is played: ward the
creature), `khrkhar-s-blaster` (ward Lieutenant Khrkhar when attached).

## Enrage (read)

keyteki: a token on a creature. While it has the token (`mustFightIfAble` effect), `getLegalActions` removes every action
except a fight **when a fight action is legal** (an enraged creature that cannot fight can still reap or do anything
else). The token is removed when the creature fights (`ResolveFightAction`, on `onUseCard` with `fight`), also if it
fights during another creature's ability. It is not removed by turn end, by a stun, or by being exhausted: it stays until
the creature fights. Enraging a creature that already has the token does nothing. Leaves play clears it.

Cards: `shorty`, `mega-shorty` (Reap: enrage itself), `irestaff` (Action: enrage a creature, +1 power counter),
`soul-fiddle` (Action: enrage a creature), `pestering-blow` (1D and enrage), `prescriptive-grammarbot` (Reap: enrage a
creature), `slimy-jark` (Fight: enrage the creature it fought), `draco-praeco` (Reap, may exalt, then name a house:
enrage each creature of it).

Engine plan: `InPlayCard.enraged`; `ActionGenerator` drops every use of an enraged creature except a fight when it has a
legal fight. A stunned creature has no legal fight (its only use is removing the stun, checked in `Card.getLegalActions`
and `RemoveStun`), so it may still remove its stun. Cleared in the executor when the creature fights, also when an
effect makes it fight. The AI must know it (Phase D): an enraged creature's reap and ability scores are void while a
fight exists.

## Exalt (read)

keyteki `ExaltAction`: puts 1 amber (`addToken('amber')`) on a creature, from nowhere (it is not taken from any pool).
It is the same token as a captured amber: `Card.amber` counts it, `onLeavesPlay` gives it to the **opponent of the
controller**, and "+N power for each A on it" reads it. Exalt "twice" is two events (Grimlocus Dux). The amber is
spent only by the cards that say so (`forgeAmberSource`: Senator Shrix on itself, Senator Bracchus on friendly creatures,
The Callipygian Ideal on its host): the forge step may take amber from those cards as if it were in the pool.

Engine plan: reuse `InPlayCard.capturedAmber` as the plan said, a new effect `Exalt(target)` that adds 1 without touching
any pool, no `capturedAmber` hooks needed for leave-play (already `releaseCapturedAmber`). The existing spend path
(`SpendCapturedAmberOnKeys`, Pocket Universe) is the model for `forgeAmberSource`.

Cards (22): `rhetor-gallim`, `tribute`, `phalanx-strike`, `orator-hissaro`, `questor-jarta`, `senator-shrix`, `stomp`,
`the-callipygian-ideal`, `legatus-raptor`, `centurion-stenopius`, `tribune-pompitus`, `senator-bracchus`, `triumph`,
`cincinnatus-rex`, `the-golden-spiral`, `diplo-macy`, `primus-unguis`, `saurus-rex`, `livia-the-elder`, `grimlocus-dux`,
`paraguardian`, `draco-praeco`. Most are "may exalt" (optional), so they depend on the "may" hook (below).

## Scan only: what else the card files use

Counts are `new cards using it / of them in the pool`. Examples are the most used in the pool.

| Mechanic                                                                                       | New / pool | Examples                                                                                                      |
|------------------------------------------------------------------------------------------------|------------|---------------------------------------------------------------------------------------------------------------|
| Optional "may" effects                                                                         | 46         | `medic-ingram`, `questor-jarta`, `saurus-rex`; `AIPlayer` has no yes / no hook                                |
| Forge outside the forge step (`forgeKey`)                                                      | 6 / 5      | `obsidian-forge` (5 decks), `data-forge`, `triumph`, `imperial-forge`, `forging-an-alliance`, `the-colosseum` |
| Spend amber on creatures (`forgeAmberSource`)                                                  | 3 / 3      | `senator-shrix`, `the-callipygian-ideal`, `senator-bracchus`                                                  |
| Key cost modifiers (`modifyKeyCost`) incl. next turn                                           | 13 / 12    | `edai-edie-4x4` (15 decks), `the-evil-eye`, `rhetor-gallim`, `sensor-chief-garcia`, `inky-gloom`              |
| Play / use off house                                                                           | 4 / 3      | `com-officer-kirby` (8), `quant` (5), `cxo-taber`, `captain-val-jericho`                                      |
| Play as creature or upgrade                                                                    | 2 / 2      | `calv-1n`, `explo-rover`                                                                                      |
| Blaster upgrades (move to a named creature)                                                    | 9 / 6      | `kirby-s-blaster` (4) and the eight others; keyteki `BlasterCard`                                             |
| Gained abilities by upgrades or auras (`gainAbility`)                                          | 27 / 17    | `praefectus-ludo`, `imperial-scutum`, `cloaking-dongle`                                                       |
| Destroy replacements (`changeEvent`, `moveToFlank`)                                            | 4          | `reassembling-automaton`, `self-bolstering-automata`, `keyforgery`, `gargantodon`                             |
| Copy / retrigger abilities (`resolveAbility`, `playAbilitiesAddReap`, `reapAbilitiesAddFight`) | 8          | `tribute`, `sci-officer-morpheus`, `favor-of-rex`, `kompsos-haruspex`, `livia-the-elder`                      |
| Play a card or use a creature by effect                                                        | 8 / 6      | `wormhole-technician` (7), `fidgit`, `commander-chan`, `legatus-raptor`                                       |
| Take control / change house                                                                    | 6          | `exile`, `lord-invidius`, `orator-hissaro`, `mimic-gel`, `academy-training`                                   |
| House-choice and turn-step hooks                                                               | 4          | `snag-s-mirror`, `snag`, `book-of-leq`, `zenzizenzizenzic`                                                    |
| Named counters                                                                                 | 5          | `the-big-one` (fuse), `vineapple-tree` (growth), `disruption-field`, `the-colosseum` (glory)                  |
| Deck rearrangement and search                                                                  | 4          | `lay-of-the-land`, `navigator-ali`, `orb-of-wonder`, `saurus-rex`                                             |
| Fight damage limits                                                                            | 2          | `terrordactyl`, `gargantodon`                                                                                 |
| Anomaly only (graft, invulnerable, key colour, tide)                                           | 10         | `memolith`, `infomancer`, `ghostform`, `the-red-baron`                                                        |
