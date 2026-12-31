# Too Much to Protect hold — investigation

Why does holding Too Much to Protect (TMTP, "Steal all but 6 of your opponent's A") until it steals
lose win rate in the sim, when the human Kadence played it only into 7+ amber?

## Facts (batch 33, `anomaly-fix-log.md`)

- Human Kadence vs Smitheson (10 games, `~/Downloads/keyteki-companion`, recorded from Smitheson's
  seat): 12 plays, all into 7+ amber; steals 9, 9, 9, 7, 4, 3, 2 and 1 x5. Owner note: at 7 it was
  played when other cards took the opponent to 5 or less together with it.
- Sim Kadence vs Smitheson (200 games): 231 plays, 162 (70%) into 6 or less (pip only).
- Smitheson's end-of-turn bank is the same in both: 9+ in 17% of turns, 10+ in 11%.
- Paired A/B over the 15 pool decks with TMTP, 400 games each (switches in `AISettings`, all off):

  | Variant                                                  | Settings                                                    | B - A        |
  |----------------------------------------------------------|-------------------------------------------------------------|--------------|
  | Hold until it steals 1+                                  | `conditionalHold=true,tmtpMinSteal=1,fogbankHold=false`     | -2.53% ±0.77 |
  | Human rule: steals 3+ or the hand combo denies the forge | `conditionalHold=true,tmtpComboDeny=true,fogbankHold=false` | -3.17% ±0.81 |
  | No hold, combo only reorders                             | `...,tmtpHold=false`                                        | +0.07% ±0.08 |

## Hypotheses

### A. Does the hold do what we think?

- **H1 Implementation bug.** The hold fires in the wrong moments (active house unknown at house
  choice, combo missed). *Test:* grep the TMTP rationale lines of ~20 hold-variant matches and check
  each decision against the board.
- **H2 The held card never gets played.** It sits in hand or is discarded as leftover anyway.
  *Test:* same seeds, default vs hold: plays/game, discards, copies in hand at game end, amber stolen
  per game. Confirmed if plays drop with no gain in stolen amber.

### B. Is the hold worth less in the sim than at the table?

- **H3 Big steals are rare against sim opponents.** *Test:* opponent amber at the start of each
  Kadence turn across the pool; how often a held TMTP would steal 3+.
- **H4 It depends on the matchup.** Holding may pay against banking decks (Smitheson) and lose against
  slow ones. *Test:* A/B by opponent; 400 extra paired games vs Smitheson alone.
- **H5 The hold cost is underpriced.** A held card loses its pip now and a hand slot (one fewer card
  drawn per turn). *Test:* same seeds, amber income per game by source and cards drawn.

### C. Does the AI use the card differently from the human?

- **H6 House choice ignores the held card.** Useful TMTP but another house chosen, or Shadows
  chosen for a card that is then held. *Test:* log both cases; fix candidate: house bonus = expected
  steal.
- **H7 The combo check misses pieces.** Only hand cards count; ready creatures with steal Actions
  (Noddy the Thief, Pit Demon), Miasma (skip the forge outright) and steal/capture reaps do not.
  *Test:* add them, measure combo frequency, rerun the A/B.
- **H8 The human plans across turns.** The human keeps it expecting a 9+ bank soon; the AI looks at
  the current turn only. *Test:* a hold gated on the opponent's projected amber next turn (amber +
  ready reapers + pips in hand) vs the flat threshold.

### D. Is the human data the problem?

- **H9 Hidden-hand sample.** Kadence's hand is hidden in these recordings, so 12/12 plays at 7+ may
  partly be draw timing. *Test:* the earlier Torsen recordings show the hand: count turns TMTP was
  held with nothing to steal vs played (one play into 6 was seen). Record the Kadence seat next time.
- **H10 Win rate is the wrong yardstick.** The hold is humanlike by construction; a loss may only mean
  the AI lacks the plan that makes it pay (H6, H8). Owner decision; so far realism changes are kept
  when neutral, not when clearly negative.

## Order

1. H1, H2, H5 (`tools/probe-deck.py <deck> --ai 'tactical:...'` runs the variant for the probed deck).
2. H4, H3.
3. H7, H6, H8, each with its own A/B.
4. H9 alongside.

## Results

Kadence probes over the whole pool, 420 games each on the same seeds (`tools/probe-deck.py Kadence
--matches 420 [--ai ...] --save ...`; A = default, B = hold until it steals 1+, C = human rule):

|                                          | A default   | B hold 1+   | C human rule |
|------------------------------------------|-------------|-------------|--------------|
| win rate                                 | 46%         | 41%         | 41%          |
| TMTP plays / game                        | 1.45        | 1.34        | 1.32         |
| plays into 6 or less                     | 81%         | 63%         | 67%          |
| amber stolen by TMTP / game              | 0.67        | 1.14        | 1.08         |
| TMTP copies in the last hand (420 games) | 132         | 175         | 187          |
| Shadows turns / game                     | 2.94        | 3.23        | 3.2          |
| Shadows turns with TMTP held / game      | 0.07        | 0.97        | —            |
| keys me / opponent                       | 2.11 / 2.30 | 2.02 / 2.39 | 2.01 / 2.39  |
| opponent reaps / game                    | 9.6         | 10.3        | 10.3         |

- **H1 partly confirmed (the hold leaks).** In B, 356 of the 685 plays had `useful=false`: the
  generic `forgeBonus` (+0.4 whenever own amber >= `forgeUrgencyThreshold` 5) beats the keep value
  0.3, so the card is still played for its pip at 0.07 vs end turn 0.00. The hold only holds while
  Kadence is below 5 amber. Not a bug in the condition itself; the combo branch fired as tested.
- **H2 rejected.** The held card is still played almost as often (1.34 vs 1.45 per game), never
  discarded, and steals more (+0.47 amber per game); only +0.1 copies per game end the game in hand.
- **H5 open.** Kadence's own income falls about 0.6 amber per game (reaps 9.4 -> 9.2, pips 7.3 ->
  7.0), keys 2.11 -> 2.02, while the opponent reaps 0.7 more per game. The extra stolen amber does not
  cover it.
- **H6 confirmed as the main cost.** B spends about one Shadows turn per game with the card stuck in
  hand (0.07 before), and picks Shadows 0.3 more times per game: those turns do less, and the
  opponent's extra reaps match. Next: find why house choice drifts to Shadows while the card is held.
- **H3.** The opponent starts a Kadence turn at 7-8 amber in 14% of turns and at 9+ in 10%; a held
  card only pays when that coincides with a Shadows turn.
- **H4 rejected.** Kadence vs Smitheson, 400 games, seed 7000: A 30%, B 29%, C 29%. The hold does not
  pay in the matchup the human data comes from either.
- **H9 partly supported.** Torsen's hand snapshots (4 recorded games, 1 copy) show a loose hold: kept
  it on a Shadows turn at 5, chose Dis with it in hand while the opponent sat on 9 (missed steal),
  then played it into 6; played it at 10 and 8 in the other games. The human holds some, not strictly.

### Owner follow-up: the spikes, and what fixed it (batch 34)

Owner question: did the opponent go far past 6-7 amber? Yes. In the human games Smitheson's Untamed
combos (Full Moon, Dust Pixie, Nature's Call, Hunting Witch) took him from 3-6 to 13-15 in four games
(g1, g3, g4, g6), 10+ at the end of 11% of his turns, the same share as in the sim. Kadence vs
Smitheson in the sim (400 games, seed 7000): he starts her turn at 10+ about once per game, but with
the card in hand (108 of 390 such turns) she chose Shadows in only 23. The house `deny` bonus never
saw the card: `amberControlThreat` needs the word "amber" and Core text writes `<A>` (5 of 370 cards
detected). New `houseStealAware` house bonus (0.3 per stealable amber, cap 3.0), default on:

|                                                  | before          | after                          |
|--------------------------------------------------|-----------------|--------------------------------|
| Kadence vs Smitheson                             | 30%             | 34%                            |
| spike turns with TMTP in hand that chose Shadows | 23 of 108 (21%) | 54 of 87 (62%)                 |
| amber stolen on those turns                      | 121             | 321                            |
| paired A/B, 15 decks with the card               |                 | +1.02% ±0.29 (all 15 positive) |
| same + hold until it steals 1+                   |                 | -0.73% ±0.82                   |

So H6 was the lever, and H8 (planning) mostly collapses into it: the AI did not need to hold the
card, it needed to pick Shadows when the bank was big. The hold itself stays off. H7 (combo pieces)
and H10 remain unexamined; the combo rule is neutral (+0.07%) because the combo is rarely present.

### Batch 35: the other `<A>` cards

`houseDenialSymbol` (generic steal/capture/opponent-loses detection through `<A>`), 18 decks with the
most affected cards, 400 games each: +1.74% ±0.73 at `houseDenialBonus` 0.5 (14 of 18 up). Weight
curve 0.25 / 0.5 / 1.0 / 1.5 / 2.0 = +0.83 / +1.74 / +2.18 / +1.81 / +1.18; adopted at 0.5, not tuned.
