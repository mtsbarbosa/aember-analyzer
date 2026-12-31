# The Tyrant that Injures Politics vs Pobożna Teresa z Odludzia (2026-12-27)

The largest upset of the `all` ladder: the Tyrant (rank 27, S) won 27 of 30 where the model expected 45%.

Status: two fixes made, committed as batch 154. Human games not yet played.

## Verdict so far

Over 16,000 games the Tyrant wins 74.5% (27-3 is partly luck), 70.8% with the Automaton fix. The model expects 44%.
The rest is mostly the Tyrant's board wipes against a wide board, which one strength number per deck cannot express.
Better play on both sides (rollout search) leaves it at 71%.

## Hypotheses

| #  | Hypothesis                                                                              | Test                                    | Result                                                                                                                                                            |
|----|-----------------------------------------------------------------------------------------|-----------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| H1 | The wipes (2x Axiom of Grisk, No Safety in Numbers) hurt Teresa far more than the field | Tyrant never plays them                 | **Confirmed.** Costs 30.4 points against Teresa, 9.4 against the field. The 8 pool decks with Axiom beat Teresa 14.5 ±12 above the model, the other 106 are on it |
| H2 | Teresa sets off Spartasaur by killing Tyrant creatures                                  | Card removal, count in 400 logs         | Rejected. Teresa's attacks set it off 0.02 times a game. Spartasaur is worth 15.2 (6.3 on the field), mostly from the Tyrant's turns                              |
| H3 | Teresa kills Brend and feeds a 3 amber steal                                            | Card removal                            | Rejected. Brend is worth 9.2 against Teresa, 10.2 against the field                                                                                               |
| H4 | Teresa attacks a Reassembling Automaton that cannot die                                 | `rebuildAware`                          | **Confirmed, small.** 3.7 ±0.4 points                                                                                                                             |
| H5 | The engine differs from keyteki                                                         | Rock-Hurling Giant; Remote Access       | Giant: real fault, fixed, 0.0 on this matchup. Remote Access forced to use an artifact: no game of the matchup changes, not kept                                  |
| H6 | Teresa misuses its double-edged cards                                                   | Teresa never plays each                 | Rejected. Standardized Testing, Save the Pack, Punctuated Equilibrium, Remote Access, Rustgnawer all help Teresa                                                  |
| H7 | Teresa fights too much or too little                                                    | `fightWeight`, `reapWeight` on one side | Rejected. At most 3 points                                                                                                                                        |
| H8 | Tactical AI play in general                                                             | Rollout search, 240 games an arm        | Large for each deck alone, small together (below)                                                                                                                 |
| H9 | Luck                                                                                    | 16,000 games                            | Confirmed for part: 90% observed, 74.5% true                                                                                                                      |

| Who searches | Tyrant wins |
|---|---|
| Neither | 74.6% |
| Tyrant only | 92.9% (+18.3 ±5.9) |
| Teresa only | 50.4% (-24.2 ±7.7) |
| Both | 71.3% (-3.3 ±7.9) |

The search is a lower bound on good play: it models the opponent as the tactical AI and does not see hidden cards
(6 rollouts per option, 12 more for the best 3, margin 1.0, seed 9000000; harness adapted from
`wimmer-boxmon/TmpRolloutActionTest.kt.txt`, built before the two fixes).

What the search did differently (changed decisions, not tested as rules):

- Teresa: discards or ends the turn instead of playing (532 of 2,360), holding back Lollop, Sound the Horns,
  Rustgnawer and Panpaca; plays Brammo and Helper Bot more.
- Tyrant: discards or ends instead of playing (449 of 1,474); drops Axiom of Grisk and Too Much to Protect plays.

## Fixes made (batch 154)

- **Automaton** (AI, `CombatSettings.rebuildAware`, tag `REBUILDS`): a rebuilding creature with another creature beside
  it is not forecast to die in a fight. Effect-driven fights (`ActionExecutor.effectUseScore`) still ignore it.
- **Rock-Hurling Giant** (engine): triggers on its controller's turn only, and is not turned on own creatures.
  Keyteki specs ported (`RockHurlingGiantTest`), verified count 508.
- Ladders with both, published: `all` `206f525e` (tier Spearman 0.792 -> 0.791, Guru F. Tsarwhili rank 29 -> 35),
  `wc` `047ce91f` (0.867 -> 0.864), `aoa` `5a397ccc` (0.779 -> 0.781). Rank correlation 0.999 or better.

## Human games (next, if wanted)

- The result depends heavily on who plays better, so play both decks and swap seats between players.
- Telling 45% from 71% takes about 25 to 30 games; 10 games only show an extreme. Logs help with fewer.
- Worth watching: does Teresa's player hold creatures back before Axiom; do they leave the Automaton alone; when does
  the Tyrant's player use Axiom and Too Much to Protect.
