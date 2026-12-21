# Worlds Collide: parts that belong to later sets

Some keyteki specs of 03-WC cards use cards of sets this catalog does not hold (CotA, AoA and WC only). Since batch 19 those
specs are ported **with the later-set cases commented out** (marked `LATER-SET` in the test) and the card is verified against
the cases that run on the current sets. When a later set joins the catalog, uncomment the cases listed here.

Cards and what is left out:

| Card | Test | Left out (later-set card) | Notes |
|---|---|---|---|
| Hapsis | `WcParityBatch19Test` (and `WcParityBatch5Test` for the Chronus cases) | Chronus (MM), Bull-wark (MM), Dark Minion (MM) | Bull-wark gives its neighbors assault 2: the assault case grants Hapsis the keyword in the test. The Chronus cases (power 3) run in `WcParityBatch5Test` with Murmook as a stand-in. 'should happen after destroyed effects' needs Dark Minion (Destroyed: deal 1D to each enemy creature) and is not ported. |
| Snag | `WcParityBatch19Test` | Grumpus token (MG24), Tachyon Manifold (MG24) | Both leftover cases are the overridden house of a token creature and the extra-turn case. Snag's restriction is a set of houses (`PlayerState.forcedHousesNextTurn`), so a creature under Experimental Therapy leaves the choice open as keyteki's `getHouses()` does. |
| Mimic Gel | `WcParityBatch19Test` | Niffle Kong, Imp-losion (gigantic copies); Xeno Thief, Lyco Thief, Johnny Longfingers (MM); Ardent Hero (MM); Alpha-Gamma, Blorb, Effigy of Melerukh (MG24); Animating Force (AS); Animator (MM, with Haedroth's Wall); The Mysticeti (DT); The Pale Star (MM); Ragatha (PV, treachery) | Not verified: besides the later-set cases, the engine does not model the deploy of a copy, the lasting effects that follow a copy (Praefectus Ludo, Creed of Nurture) or the "Mimic Gel as X" name, and the Aemberlution case (a creature put into play by an effect with no other creature enters with 0 power) is not ported. |
| Saury About That | `WcParityBatch20Test` | Keyfrog (MM) | The case where a Destroyed ability pays the opponent before the controller gains 1A; the rest runs on Lamindra and Troll. |
| Gargantodon | `WcParityBatch15Test` | Essence Entangler (GR) | Not verified for a different reason: the Dodger-vs-Brend spec expects 3 captured amber, ours gives 4 (unresolved). |
| Edai-Edie 4x4 | `WcParityBatch19Test` | none | Verified; the Harland Mindlock case needs the flank choice of a taken creature (engine, not a later set). |
| Calv-1N, Explo-Rover | `WcParityBatch21Test` | Securi-Droid (MM, same upgrade mode) | Verified since batch 21 (upgrade mode is modelled). Still blocked: the Masterplan "Play this upgrade" choice and upgrades on artifacts (Tachyon Pulse). |
| Nogi Smartfist | `WcParityBatch24Test` | Hazard Zerp (random discard with a Scrap ability) | The second spec (a Scrap card discarded by Nogi's random discard) is not ported; the draw-2-discard-2 spec runs. |
| Imperial Road | `WcParityBatch26Test` | Bestiarii Urso (unstuns itself on play) | The case is not ported; a creature played by Imperial Road now enters play stunned before its Play ability. |
| Snaglet | `WcParityBatch26Test` | Tachyon Manifold | The case using both is not ported; the trap itself lasts into the opponent's turn. |
| Self-Bolstering Automata | `WcParityBatch29Test` | Plague Wind | The case is not ported; counters for a damaged, ready Automata are covered with Positron Bolt. |
| United Action | `WcParityBatch29Test` | Diplomat Agung (changes a creature's house), Big Magnet (moves an upgrade) | The cases are not ported; houses are read from the cards as they stand, so a changed house would count. |
| Valoocanth | `WcParityBatch29Test` | the tide | Valoocanth is always usable here; the low-tide cases are not ported. |
| The Colosseum | `WcParityBatch30Test` | Gladiodontus | Troll stands in as the attacker of the ward and Armageddon Cloak case. |
| Snag's Mirror | `WcParityBatch31Test` | Tachyon Manifold | The case using both is not ported. |
| Gargantodon | `WcParityBatch32Test` | Essence Entangler | The mass-steal case is not ported; a steal is captured one amber at a time, state checks after. |
| Lateral Shift | `WcParityBatch34Test` | Befuddle | The two cases about revealing a hand with nothing playable are not ported. |
| Book of leQ | `WcParityBatch34Test` | House pips | The two cases with a house-pipped top card are not ported. |

Earlier batches left similar later-set cases out; they are listed as BLOCKED comments in
`src/main/resources/fidelity/verified-cards.txt` (Tachyon Manifold, Infomorph, Niffle Kong, Bot Bookton, Seismo Entangler, Waspscream,
Chan's Blaster and others).
