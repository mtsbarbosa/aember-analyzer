# Wimmer vs Boxmon: why does the sim let Boxmon win so often?

Handoff report, written 2026-12-26, for a model taking over the investigation. It is self-contained apart from
the repository rules in `AGENTS.md`.

## 1. The open question

- **Wimmer, the Boar of Penville** (AoA, owner's hand tier S+) against **Boxmon, the Raving Tower Butcher**
  (CotA, hand tier B).
- The owner expects Wimmer to win almost always ("I will win almost always", losing only "in few exceptions with
  unlucky hands"). The owner played 10 games, both decks themselves: **Wimmer won 9**.
- The sim says Wimmer wins **67.4%**.
- **Not solved.** Three batches of AI fixes moved the sim from 61% to 67%.

| Measurement | Wimmer wins | Games |
|---|---|---|
| Sim before any change (batch 141 code) | 61.0% | 8,000 |
| After batch 142 | 66.1% | 20,000 |
| After batch 143 | about 67% (+1.3 ±0.4, fresh seeds +1.4 ±0.4) | 20,000 |
| After batch 144 | 67.4% (67.0% with the new rule off) | 40,000 |
| `all` ladder ratings imply (Wimmer 51.4, Boxmon 51.9) | about 49% | ratings, not this pairing |
| Owner's games | 9 of 10 | 10 |

A run of 9 or more wins in 10 has probability 0.9% at 49%, 11% at 67%, 38% at 80% and 74% at 90%. The games make
67% somewhat unlikely but do not rule it out. See section 8 for why the sample is biased.

Two separate deviations are mixed in here. Do not confuse them:
1. Owner's judgment against the sim (almost always against 67%). This report is mostly about it.
2. Ladder ratings against this head-to-head (49% against 67%). Not investigated. It may be ordinary
   non-transitivity: the two decks are rated about equal over 114 opponents.

## 2. Project basics

- Kotlin / Spring Boot KeyForge simulator, AI against AI. Tactical AI in
  `src/main/kotlin/com/aember/analyzer/domain/ai/tactical/`, settings in `domain/ai/settings/`.
- Keyteki (`~/work/keyteki/server`) is the source of truth for card rules.
- Workflow for one change ("anomaly-fix batch"): measure, check keyteki, small fix behind an `AISettings` switch
  with tests, `./gradlew test`, paired A/B, rerun and publish ladders, add one row to the table in `AGENTS.md`.
  Rejected changes are removed from the code and recorded only in the row.
- **Do not commit unless the owner asks.** The goal is realism and keyteki fidelity, not agreement with the
  SAS-based tiers.
- Run: `podman start aember-postgres`, `./gradlew bootRun` (port 8080). One match:
  `GET /api/simulate/{a}/{b}?seed=N&aiA=tactical:key=value&aiB=tactical` (header `X-Debug: true` for the log).
- Owner's game logs: `~/Downloads/keyteki-companion/20261226_*Wimmer*.toon` (10 files). Format described in
  `AGENTS.md`, "Reading a human log". One seat's hand and deck order are recorded, the other is hashed. The owner
  switched seats between games so that both decks get recorded.

## 3. The decks

### Wimmer, the Boar of Penville (AoA 435, deck of the owner's S+ tier)

- **Archimedes** x2 (logos, creature, power 2, 0 pip): Elusive. (The first time this creature is attacked each turn, no damage is dealt.) Each of Archimedes’s neighbors gains, “Destroyed: Archive this creature.”
- **Backup Copy** x1 (logos, upgrade, 1 pip): This creature gains, “Destroyed: Put this creature on top of your deck.” 
- **Cutthroat Research** x1 (logos, action, 1 pip): Play: Steal 2A if your opponent has 8A or more.
- **Director of Z.Y.X.** x1 (logos, creature, power 3, 0 pip): Elusive. (The first time this creature is attacked each turn, no damage is dealt.) At the start of your turn, archive the top card of your deck.
- **Eureka!** x1 (logos, action, 1 pip): Alpha.  Play: Gain 2A. Archive 2 random cards from your hand.
- **Helper Bot** x1 (logos, creature, power 1, 0 pip): Play: You may play one non-Logos card this turn. 
- **Neutron Shark** x1 (logos, creature, power 1, 0 pip): Play/Fight/Reap: Destroy an enemy creature or artifact and a friendly creature or artifact. Discard the top card of your deck. If that card is not a Logos card, trigger this effect again.
- **Professor Sutterkin** x1 (logos, creature, power 2, 0 pip): Reap: Draw a card for each friendly Logos creature. 
- **Standardized Testing** x2 (logos, action, 0 pip): Play: Destroy each creature with the lowest power and each creature with the highest power. 
- **Wild Wormhole** x1 (logos, action, 1 pip): Play: Play the top card of your deck.
- **Collector Worm** x1 (mars, creature, power 2, armor 5, 0 pip): Fight: Archive the creature Collector Worm fights. If that creature leaves your archives, put it in its owner’s hand instead.
- **Glyxl Proliferator** x1 (mars, creature, power 3, 0 pip): Reap: If Glyxl Proliferator is on a flank, archive a Mars card from your discard pile.
- **Hypnotic Command** x1 (mars, action, 0 pip): Play: For each friendly Mars creature, choose an enemy creature to capture 1<A> from their own side.
- **Key Abduction** x2 (mars, action, 1 pip): Play: Return each Mars creature to its owner's hand. Then, you may forge a key at +9<A> current cost, reduced by 1<A> for each card in your hand.
- **Mars First** x1 (mars, action, 1 pip): Play: Ready and use a friendly Mars creature. 
- **Martian Generosity** x1 (mars, action, 1 pip): Play: Lose all of your A. Draw 2 cards for each A lost.
- **Mindworm** x1 (mars, creature, power 1, 0 pip): Elusive. (The first time this creature is attacked each turn, no damage is dealt.) Before Fight: The creature Mindworm fights deals damage equal to its power to each of its neighbors.
- **Tyxl Beambuckler** x1 (mars, creature, power 4, armor 1, 0 pip): Play: Deal 2D to a creature and move it to either flank of its controller’s battleline.
- **Yxilx Dominator** x1 (mars, creature, power 9, armor 1, 0 pip): Taunt. (This creature’s neighbors cannot be attacked unless they have taunt.) Yxilx Dominator enters play stunned. 
- **Zysysyx Shockworm** x1 (mars, creature, power 3, armor 1, 0 pip): After an enemy creature reaps, stun it. 
- **Æmber Conduction Unit** x1 (mars, artifact, 0 pip): After an enemy creature reaps, if it is the first time a creature has reaped this turn, stun it.
- **Dharna** x2 (untamed, creature, power 2, 0 pip): Play: Gain 1A for each damaged friendly creature. Reap: Heal 2 damage from a friendly creature.
- **Duskwitch** x1 (untamed, creature, power 1, 0 pip): Omega. (After you play this card, end this step.) Elusive. (The first time this creature is attacked each turn, no damage is dealt.) Your creatures enter play ready.
- **Flaxia** x1 (untamed, creature, power 4, 0 pip): Play: Gain 2<A> if you control more creatures than your opponent.
- **Glimmer** x1 (untamed, creature, power 1, 0 pip): Alpha. (You can only play this card before doing anything else this step.) Play: Return a card from your discard pile to your hand.
- **Grovekeeper** x2 (untamed, creature, power 3, 0 pip): At the end of your turn, give each neighboring creature a +1 power counter.
- **Key Charge** x1 (untamed, action, 0 pip): Play: Lose 1<A>. If you do, you may forge a key at current cost.
- **Knoxx** x1 (untamed, creature, power 3, 0 pip): Knoxx gets +3 power for each neighbor it has.
- **Lifeweb** x1 (untamed, action, 1 pip): Play: If your opponent played 3 or more creatures on their previous turn, steal 2<A>.
- **Soldiers to Flowers** x1 (untamed, action, 1 pip): Play: Purge each Untamed creature from each player’s discard pile. For each card purged this way, its owner gains 1A.
- **Tantadlin** x1 (untamed, creature, power 9, 0 pip): Tantadlin only deals 2D when fighting. Fight: Discard a random card from your opponent’s archives.

### Boxmon, the Raving Tower Butcher (CotA 341)

- **Anger** x3 (brobnar, action, 1 pip): Play: Ready and fight with a friendly creature.
- **Banner of Battle** x2 (brobnar, artifact, 0 pip): Each friendly creature gets +1 power.
- **Bumpsy** x1 (brobnar, creature, power 5, 0 pip): Play: Your opponent loses 1<A>.
- **Firespitter** x1 (brobnar, creature, power 5, armor 1, 0 pip): Before Fight: Deal 1<D> to each enemy creature.
- **Gauntlet of Command** x1 (brobnar, artifact, 0 pip): Action: Ready and fight with a friendly creature.
- **Krump** x1 (brobnar, creature, power 6, 0 pip): After an enemy creature is destroyed fighting Krump, its controller loses 1<A>.
- **Lomir Flamefist** x1 (brobnar, creature, power 5, 0 pip): Play: If your opponent has 7<A> or more, they lose 2<A>.
- **Valdr** x2 (brobnar, creature, power 6, 0 pip): Valdr deals +2<D> while attacking an enemy creature on the flank.
- **Control the Weak** x1 (dis, action, 1 pip): Play: Choose a house on your opponent’s identity card. Your opponent must choose that house as their active house on their next turn.
- **Dust Imp** x2 (dis, creature, power 2, 0 pip): Destroyed: Gain 2<A>.
- **Ember Imp** x1 (dis, creature, power 2, 0 pip): Your opponent cannot play more than 2 cards each turn.
- **Gateway to Dis** x2 (dis, action, 0 pip): Play: Destroy each creature. Gain 3 chains.
- **Mind Barb** x1 (dis, action, 1 pip): Play: Your opponent discards a random card from their hand.
- **Pit Demon** x2 (dis, creature, power 5, 0 pip): Action: Steal 1<A>.
- **Tentacus** x1 (dis, creature, power 5, 0 pip): Your opponent must pay you 1<A> in order to use an artifact.
- **Three Fates** x1 (dis, action, 1 pip): Play: Destroy the 3 most powerful creatures. 
- **Tocsin** x1 (dis, creature, power 3, 0 pip): Reap: Your opponent discards a random card from their hand.
- **Ether Spider** x1 (mars, creature, power 7, 0 pip): Ether Spider deals no damage when fighting. Each <A> that would be added to your opponent’s pool is captured by Ether Spider instead.
- **Grabber Jammer** x1 (mars, creature, power 4, armor 1, 0 pip): Your opponent’s keys cost +1<A>. Fight/Reap: Capture 1<A>.
- **Hypnotic Command** x1 (mars, action, 0 pip): Play: For each friendly Mars creature, choose an enemy creature to capture 1<A> from their own side.
- **Martians Make Bad Allies** x1 (mars, action, 0 pip): Play: Reveal your hand. Purge each revealed non-Mars creature and gain 1<A> for each card purged this way.
- **Mothergun** x1 (mars, artifact, 0 pip): Action: Reveal any number of Mars cards from your hand. Deal damage to a creature equal to the number of Mars cards revealed this way.
- **Orbital Bombardment** x1 (mars, action, 1 pip): Play: Reveal any number of Mars cards from your hand. For each card revealed this way, deal 2<D> to a creature. (You may choose a different creature each time.)
- **Uxlyx the Zookeeper** x1 (mars, creature, power 2, 0 pip): Elusive. (The first time this creature is attacked each turn, no damage is dealt.) Reap: Put an enemy creature into your archives. If that creature leaves your archives, it is put into its owner’s hand instead.
- **Vezyma Thinkdrone** x1 (mars, creature, power 3, 0 pip): Reap: You may archive a friendly creature or artifact from play.
- **Yxili Marauder** x1 (mars, creature, power 2, 0 pip): Yxili Marauder gets +1 power for each <A> on it. Play: Capture 1<A> for each friendly ready Mars creature.
- **Yxilo Bolter** x1 (mars, creature, power 3, 0 pip): Fight/Reap: Deal 2<D> to a creature. If this damage destroys that creature, purge it.
- **Zorg** x1 (mars, creature, power 7, 0 pip): Zorg enters play stunned.  Before Fight: Stun the creature Zorg fights and each of that creature’s neighbors.
- **Zyzzix the Many** x1 (mars, creature, power 3, 0 pip): Fight/Reap: You may reveal a creature from your hand. If you do, archive it and Zyzzix the Many gets three +1 power counters.

## 4. The owner's hints (2026-12-26)

1. Wimmer should focus on Martian Generosity plus Key Abduction, especially forging twice at once.
2. Archiving helps, by increasing the potential hand size.
3. Untamed: Duskwitch plus Flaxia plus Key Charge are "free forging".
4. Soldiers to Flowers may pay off when forging with Key Charge. Also A/B using it just for the amber.

## 5. Everything that was tried

### 5.1 Card ablation (batch 141 code, baseline 61.1%, 4,000 games each)

Each card in turn is only ever discarded (`avoidPlays`). The number is the change in **Wimmer's** win rate. For a
Wimmer card, negative means it helps Wimmer. For a Boxmon card, positive means it helps Boxmon.

**Wimmer cards:** key-abduction -20.6 ±1.6, duskwitch -9.4 ±1.3, martian-generosity -9.2 ±1.3, hypnotic-command -7.9 ±1.1, eureka -7.2 ±1.4, soldiers-to-flowers -7.2 ±1.2, standardized-testing -6.5 ±1.4, flaxia -5.5 ±1.3, dharna -5.3 ±1.5, helper-bot -5.3 ±1.3, tyxl-beambuckler -5.1 ±1.3, mars-first -5.0 ±1.3, director-of-zyx -4.9 ±1.2, grovekeeper -4.3 ±1.5, yxilx-dominator -4.2 ±1.4, archimedes -4.0 ±1.5, glyxl-proliferator -4.0 ±1.2, wild-wormhole -4.0 ±1.3, lifeweb -3.8 ±1.1, cutthroat-research -3.5 ±1.1, collector-worm -3.3 ±1.2, glimmer -3.2 ±1.3, professor-sutterkin -2.6 ±1.2, knoxx -2.3 ±1.2, zysysyx-shockworm -2.2 ±1.2, mindworm -2.0 ±1.1, key-charge -1.9 ±0.7, tantadlin -1.6 ±1.3, backup-copy -1.3 ±1.0, mber-conduction-unit +0.1 ±0.9, neutron-shark -0.1 ±1.3.

**Boxmon cards:** dust-imp +11.5 ±1.4, anger +10.7 ±1.5, yxili-marauder +10.5 ±1.2, ember-imp +9.3 ±1.2, hypnotic-command +8.2 ±1.1, control-the-weak +7.8 ±1.2, pit-demon +7.2 ±1.3, ether-spider +6.8 ±1.3, gateway-to-dis +6.7 ±1.2, grabber-jammer +5.5 ±1.3, three-fates +4.8 ±1.0, mind-barb +4.2 ±1.2, bumpsy +3.9 ±1.1, orbital-bombardment +3.8 ±1.2, tocsin +3.2 ±1.0, valdr +3.2 ±1.4, firespitter +2.9 ±1.1, uxlyx-the-zookeeper +2.9 ±1.2, vezyma-thinkdrone +2.8 ±1.1, zorg +2.8 ±1.2, yxilo-bolter +2.7 ±1.2, martians-make-bad-allies +2.6 ±1.1, krump +2.5 ±1.1, tentacus +2.5 ±1.1, lomir-flamefist +2.4 ±1.1, gauntlet-of-command +1.6 ±0.9, banner-of-battle +1.5 ±1.3, zyzzix-the-many +1.5 ±1.2, mothergun -0.3 ±0.7.

Every card helps its owner (Conduction Unit and Neutron Shark are neutral). Note that this also removes the card's
pip and body, so it shows what a card contributes, not that the AI plays it well.

### 5.2 Batch 142: Wimmer's two forging lines were not played (committed, b760c3b)

Audit of 400 games found: Key Abduction played 670 times and forged 206; 116 unforged ones were in a turn that also
had Generosity (Abduction went first); with a forge available Mars was chosen only 41 of 79 times; an Abduction
after Generosity was never seen to forge; Flaxia gained nothing although creatures followed it in 158 of 323 plays.

Fixes: `keys.generosityCombo`, `keys.comboArchiveHold`, `house.houseKeyCheatBonus` 3.0, `cards.countGatedLast`
(Flaxia), `keys.flowersGainWeight` 0.3. Matchup, stacked, fresh seeds: ordering plus house bonus +2.6, archive hold
+3.5, Flaxia +4.2, Flowers +5.0. Over 40 holder decks +0.52% ±0.08. Turns with two Abduction forges rose from 62 to
88 per 1,000 games, share of Abductions that forge from 27% to 36%.

Rejected:

| Idea | Result for Wimmer |
|---|---|
| Hold Key Abduction until it forges | **-20 points** (unforged it still bounces Boxmon's Mars creatures and replays Wimmer's) |
| Hold Generosity until it sets a forge up | -19 |
| Hold Soldiers to Flowers for a minimum gain | -0.6 to -2.9 |
| Never discard Key Charge | -3.5 |
| Wait for a Duskwitch burst before Key Charge | no gain |
| Boxmon: Control the Weak avoids the house of a key cheat | worse for Boxmon |
| Boxmon: attack Dharna or Grovekeeper harder | loses |

### 5.3 Batch 143: Glimmer chose its own card (committed, b760c3b)

In one owner game Glimmer brought back Martian Generosity on an Untamed turn. The sim's card script picked by
itself (active house first), so that happened in 28 of 742 Glimmer plays. Keyteki lets the player choose.
`picks.recoverComboPiece` now takes the missing combo half: +1.3 ±0.4. Two forges per turn 88 -> 117.

Loss audit (2,000 games): lost games saw Key Abduction as often as won ones (93% against 91%) and played Generosity
in 69% (won: 79%), so losses are not mostly bad draws.

Rejected: AI picks the card worth most (-0.3); never discard Abduction (+0.2); discard nothing while holding it
(-1.3 to +0.1); no unforged Abduction while Generosity is held (-0.6); keep Generosity when the third key is paid
for (-0.42 over the field); house bonus counting the Soldiers payout before Key Charge (+0.1).

**This bug class matters:** a card script that decides for the player. It was not audited for the rest of either
deck (see section 9).

### 5.4 Batch 144: house choice and Soldiers to Flowers (NOT committed)

From the replay in 7.2. `house.houseFlowersWeight` 0.3: +0.4 ±0.1 in the matchup, +0.18 ±0.07 for the 4 decks with
the card.

Rejected: a house term for captured amber that ready creatures can free by fighting (all 115 decks -0.22 ±0.09;
only when it reaches a key -0.17 ±0.07; Wimmer -0.1 to -0.9). **This experiment was flawed, see section 8.**

### 5.5 Boxmon's Brobnar turns (measured only, no code kept)

The owner asked whether, with Anger or Gauntlet and few creatures, another house is better. Boxmon's house choice
was forced or forbidden when Gauntlet is out or Anger in hand, with at most one other Brobnar card in hand
(40,000 games each, Boxmon win-rate points lost against the AI's own choice):

| Ready Brobnar creatures | Always Brobnar | Never Brobnar | AI picks Brobnar |
|---|---|---|---|
| 0 | 6.7 | 0.5 | 6% |
| 1 | 2.4 | 0.4 | 12% |
| 2 | 1.9 | 0.8 | 31% |
| 3+ | 0.9 | 2.2 | 55% |

With a hand full of Brobnar creatures and an empty board, never picking Brobnar cost about 20 points.

### 5.6 Boxmon wiping freely (measured only)

`tactical:situationalValuation=false` for Boxmon only (it then plays Gateway to Dis and Three Fates without judging
them): Boxmon 33% -> **21%**. `wipeChainAware=false`: no effect. The two cards were not separated. This is cruder
than how the owner wipes.

## 6. The owner's games against the sim

### Game by game

| Start | First player | Winner | Wimmer seat | Turns W/B | Keys W/B at last summary | Reaps W/B | Fights W/B | Wimmer houses | Boxmon houses |
|---|---|---|---|---|---|---|---|---|---|
| 14:25:47 | Boxmon | Wimmer | recorded (hand visible) | 8/9 | 2/1 | 12/3 | 5/3 | LULLUUMU | DDMBBBDMD |
| 14:34:02 | Boxmon | Wimmer | other (hand hidden) | 5/6 | 2/1 | 4/5 | 0/1 | LLMLL | MDBDMM |
| 14:39:42 | Boxmon | Wimmer | recorded (hand visible) | 12/12 | 2/2 | 7/3 | 1/7 | UMLMUULMMLUM | MMMDBDDMDBMB |
| 14:59:53 | Boxmon | Boxmon | other (hand hidden) | 10/10 | 2/2 | 2/10 | 1/9 | UMLLULMUUM | DDMMBBBBBD |
| 15:08:35 | Boxmon | Wimmer | recorded (hand visible) | 13/13 | 2/1 | 6/4 | 4/6 | ULMLULUMLMLUU | DMDBMBDMDDMBM |
| 15:19:59 | Boxmon | Wimmer | other (hand hidden) | 8/9 | 2/1 | 0/4 | 1/4 | ULULMULU | DDBBMBDMM |
| 15:54:41 | Boxmon | Wimmer | recorded (hand visible) | 10/10 | 1/2 | 11/9 | 4/5 | LLUUUMULUM | MMDDDBMBMM |
| 16:08:29 | Boxmon | Wimmer | recorded (hand visible) | 11/12 | 2/2 | 13/4 | 7/5 | LMMLUUMUULL | MMBDDMBDMDMD |
| 16:20:14 | Wimmer | Wimmer | other (hand hidden) | 8/7 | 2/1 | 8/3 | 5/3 | LLMLULMM | DDDBBMM |
| 16:28:56 | Boxmon | Wimmer | other (hand hidden) | 6/7 | 2/0 | 10/1 | 4/4 | LUMLMU | MBMDMBM |

### Wimmer: per game, the owner's 10 games against 2000 sim games

| Measure | Owner | Sim |
|---|---|---|
| turns | 9.10 | 9.41 |
| reaps | 7.30 | 7.97 |
| fights | 3.20 | 3.29 |
| forges | 2.90 | 2.53 |
| turns of logos | 3.40 | 2.88 |
| turns of mars | 2.40 | 3.07 |
| turns of untamed | 3.30 | 3.46 |

| Card (Wimmer) | House | Type | Pips | Copies | Plays owner | Plays sim | Discards owner | Discards sim |
|---|---|---|---|---|---|---|---|---|
| Archimedes | logos | creature | 0 | 2 | 2.00 | 1.51 | 0.00 | 0.06 |
| Backup Copy | logos | upgrade | 1 | 1 | 0.00 | 0.00 | 0.00 | 0.09 |
| Cutthroat Research | logos | action | 1 | 1 | 0.70 | 0.73 | 0.00 | 0.01 |
| Director of Z.Y.X. | logos | creature | 0 | 1 | 1.00 | 0.81 | 0.00 | 0.02 |
| Eureka! | logos | action | 1 | 1 | 0.70 | 0.76 | 0.20 | 0.03 |
| Helper Bot | logos | creature | 0 | 1 | 1.10 | 0.79 | 0.00 | 0.04 |
| Neutron Shark | logos | creature | 0 | 1 | 0.80 | 0.73 | 0.10 | 0.04 |
| Professor Sutterkin | logos | creature | 0 | 1 | 1.00 | 0.83 | 0.00 | 0.03 |
| Standardized Testing | logos | action | 0 | 2 | 1.20 | 0.93 | 0.70 | 0.51 |
| Wild Wormhole | logos | action | 1 | 1 | 0.80 | 0.76 | 0.00 | 0.00 |
| Collector Worm | mars | creature | 0 | 1 | 1.00 | 0.91 | 0.00 | 0.06 |
| Glyxl Proliferator | mars | creature | 0 | 1 | 0.80 | 0.89 | 0.00 | 0.05 |
| Hypnotic Command | mars | action | 0 | 1 | 0.90 | 0.73 | 0.00 | 0.07 |
| Key Abduction | mars | action | 1 | 2 | 1.70 | 1.83 | 0.00 | 0.08 |
| Mars First | mars | action | 1 | 1 | 1.20 | 0.83 | 0.00 | 0.01 |
| Martian Generosity | mars | action | 1 | 1 | 1.10 | 0.99 | 0.00 | 0.00 |
| Mindworm | mars | creature | 0 | 1 | 0.90 | 0.90 | 0.00 | 0.06 |
| Tyxl Beambuckler | mars | creature | 0 | 1 | 1.00 | 1.00 | 0.00 | 0.03 |
| Yxilx Dominator | mars | creature | 0 | 1 | 0.70 | 1.26 | 0.00 | 0.01 |
| Zysysyx Shockworm | mars | creature | 0 | 1 | 1.10 | 0.92 | 0.00 | 0.04 |
| Æmber Conduction Unit | mars | artifact | 0 | 1 | 0.70 | 0.68 | 0.00 | 0.06 |
| Dharna | untamed | creature | 0 | 2 | 1.50 | 1.54 | 0.40 | 0.09 |
| Duskwitch | untamed | creature | 0 | 1 | 0.80 | 0.77 | 0.00 | 0.06 |
| Flaxia | untamed | creature | 0 | 1 | 1.00 | 0.80 | 0.00 | 0.03 |
| Glimmer | untamed | creature | 0 | 1 | 0.50 | 0.80 | 0.40 | 0.01 |
| Grovekeeper | untamed | creature | 0 | 2 | 1.40 | 1.55 | 0.10 | 0.06 |
| Key Charge | untamed | action | 0 | 1 | 0.70 | 0.27 | 0.20 | 0.36 |
| Knoxx | untamed | creature | 0 | 1 | 0.70 | 0.78 | 0.10 | 0.03 |
| Lifeweb | untamed | action | 1 | 1 | 1.00 | 0.81 | 0.00 | 0.01 |
| Soldiers to Flowers | untamed | action | 1 | 1 | 0.80 | 0.81 | 0.00 | 0.02 |
| Tantadlin | untamed | creature | 0 | 1 | 0.70 | 0.88 | 0.00 | 0.01 |

### Boxmon: per game, the owner's 10 games against 2000 sim games

| Measure | Owner | Sim |
|---|---|---|
| turns | 9.50 | 9.28 |
| reaps | 4.60 | 7.85 |
| fights | 4.70 | 3.81 |
| forges | 1.40 | 1.91 |
| turns of brobnar | 2.60 | 2.79 |
| turns of dis | 3.30 | 2.81 |
| turns of mars | 3.60 | 3.68 |

| Card (Boxmon) | House | Type | Pips | Copies | Plays owner | Plays sim | Discards owner | Discards sim |
|---|---|---|---|---|---|---|---|---|
| Anger | brobnar | action | 1 | 3 | 2.10 | 1.93 | 0.00 | 0.00 |
| Banner of Battle | brobnar | artifact | 0 | 2 | 0.90 | 1.25 | 0.00 | 0.00 |
| Bumpsy | brobnar | creature | 0 | 1 | 0.40 | 0.61 | 0.00 | 0.00 |
| Firespitter | brobnar | creature | 0 | 1 | 0.60 | 0.62 | 0.00 | 0.00 |
| Gauntlet of Command | brobnar | artifact | 0 | 1 | 0.90 | 0.59 | 0.00 | 0.00 |
| Krump | brobnar | creature | 0 | 1 | 0.40 | 0.61 | 0.00 | 0.00 |
| Lomir Flamefist | brobnar | creature | 0 | 1 | 0.60 | 0.61 | 0.00 | 0.00 |
| Valdr | brobnar | creature | 0 | 2 | 1.10 | 1.21 | 0.00 | 0.00 |
| Control the Weak | dis | action | 1 | 1 | 0.70 | 0.64 | 0.00 | 0.00 |
| Dust Imp | dis | creature | 0 | 2 | 1.30 | 1.21 | 0.00 | 0.00 |
| Ember Imp | dis | creature | 0 | 1 | 0.50 | 0.62 | 0.00 | 0.00 |
| Gateway to Dis | dis | action | 0 | 2 | 0.70 | 0.59 | 0.50 | 0.67 |
| Mind Barb | dis | action | 1 | 1 | 0.60 | 0.65 | 0.00 | 0.00 |
| Pit Demon | dis | creature | 0 | 2 | 1.10 | 1.23 | 0.00 | 0.00 |
| Tentacus | dis | creature | 0 | 1 | 0.80 | 0.60 | 0.00 | 0.00 |
| Three Fates | dis | action | 1 | 1 | 0.70 | 0.36 | 0.10 | 0.28 |
| Tocsin | dis | creature | 0 | 1 | 0.60 | 0.58 | 0.00 | 0.00 |
| Ether Spider | mars | creature | 0 | 1 | 1.10 | 0.84 | 0.00 | 0.00 |
| Grabber Jammer | mars | creature | 0 | 1 | 1.00 | 0.90 | 0.00 | 0.00 |
| Hypnotic Command | mars | action | 0 | 1 | 0.60 | 0.66 | 0.00 | 0.00 |
| Martians Make Bad Allies | mars | action | 0 | 1 | 0.60 | 0.65 | 0.20 | 0.00 |
| Mothergun | mars | artifact | 0 | 1 | 0.70 | 0.66 | 0.00 | 0.00 |
| Orbital Bombardment | mars | action | 1 | 1 | 0.40 | 0.68 | 0.00 | 0.00 |
| Uxlyx the Zookeeper | mars | creature | 0 | 1 | 0.90 | 0.95 | 0.00 | 0.00 |
| Vezyma Thinkdrone | mars | creature | 0 | 1 | 1.10 | 0.93 | 0.00 | 0.00 |
| Yxili Marauder | mars | creature | 0 | 1 | 1.10 | 0.93 | 0.00 | 0.00 |
| Yxilo Bolter | mars | creature | 0 | 1 | 1.00 | 0.91 | 0.00 | 0.00 |
| Zorg | mars | creature | 0 | 1 | 0.90 | 0.93 | 0.00 | 0.00 |
| Zyzzix the Many | mars | creature | 0 | 1 | 0.90 | 0.91 | 0.00 | 0.00 |

The winner usually shows 2 keys because the game ends before another summary line. Discards exclude random discards.

The sim columns come from 2,000 verbose games on **batch 143 code** (`combo.py 2000`).

### What stands out

1. **Boxmon reaps far less in the owner's games** (4.6 against 7.9) and fights a bit more. It is **not** mainly a
   choice: per creature on board at turn start the owner reaps 0.26 against 0.31. The owner's Boxmon simply starts
   turns with fewer creatures (1.83 against 2.54; only 1.8% of 10-game sim samples average that low).
2. **Where those creatures go:** lost on Boxmon's own turn 0.42 per turn against 0.23, of which 0.36 against 0.15 is
   on wipe turns. Lost on Wimmer's turn is similar (0.91 against 0.98).

| Creatures destroyed per wipe (Boxmon's / Wimmer's) | Owner | Sim |
|---|---|---|
| Gateway to Dis | 3.7 / 6.6 (7 plays, not ahead in 14%) | 2.0 / 5.5 (not ahead in 1%) |
| Three Fates | 0.9 / 1.0 (7 plays, not ahead in 71%) | 0.5 / 2.0 (not ahead in 6%) |

3. **Wimmer's board is not the difference:** creatures at the start of Boxmon's turn 3.71 against 3.61; Wimmer's
   reaps per turn 0.80 against 0.82.
4. **The owner's Wimmer forges more** (2.90 against 2.53 per game) and **Boxmon less** (1.40 against 1.91).
5. **Wimmer's house mix differs:** Logos 3.40 against 2.88 turns a game, **Mars 2.40 against 3.07**, Untamed 3.30
   against 3.46.
6. **Card use differs** most on Key Charge (played 0.70 against 0.27; the AI discards it 0.36 a game), Standardized
   Testing (1.20 against 0.93), Three Fates (0.70 against 0.36), Yxilx Dominator (0.70 against 1.26), Glimmer
   (0.50 against 0.80, and the owner discards it 0.40 a game against 0.01), Dharna discards (0.40 against 0.09).
   Total plays and discards are close, so this is about which cards, not how many.

### Observations from single games

- **Wimmer's one loss (14:59):** both Key Abductions were fired early without forging, then
  Gateway to Dis cleared the board and Generosity found neither again.
- **A winning turn (15:54, turn 9):** 0 amber, Ether Spider holding 8. Flaxia and Grovekeeper killed the Spider
  (amber returns to Wimmer), Soldiers to Flowers gained 5, ending on 16.
- One game had a big Untamed turn: Soldiers gaining 9, then Key Charge forging.
- In one game Helper Bot fought Ether Spider first and then Standardized Testing destroyed both. The AI never sets
  up Testing by fighting first.
- One build-up of six archived cards, then Soldiers, Key Charge and the third key.

## 7. Replaying the owner's positions with the AI

Positions were rebuilt from the logs in the test `Scenario` harness and the tactical AI played the whole turn.

### 7.1 Boxmon turns (first 6 games)

Over 45 positions with creatures: AI reaps 36, owner 29; AI fights 14, owner 19. So about one extra reap a game
comes from choices, far less than the 4.8 against 7.9 measured then. In four turns a plain attack could have been a
reap that reached a key; only one of them was clearly better as a reap. Where the owner beat the AI: attacking
Grovekeeper with Dust Imp to die and collect 2 amber (the AI reaps; it does not value what a creature does when it
attacks or dies). All 18 Anger / Gauntlet uses in those games were correctly preceded by a reap where possible.

### 7.2 Wimmer turns (5 games with Wimmer's hand recorded, 51 turns compared)

- Same house as the owner: **36 of 51**. Disagreements (owner -> AI): Logos->Mars 5, Untamed->Mars 4,
  Mars->Untamed 3, Logos->Untamed 2, Untamed->Logos 1. **The AI leans to Mars.**

| Per turn | Owner | AI, free house | AI, owner's house |
|---|---|---|---|
| Plays | 3.29 | 3.59 | 3.27 |
| Discards | 0.35 | 0.12 | 0.16 |
| Reaps | 0.84 | 0.61 | 0.59 |
| Wimmer amber at end | 3.43 | 3.35 | 3.49 |
| Keys forged by a card (total) | 5 | 5 | 6 |
| Boxmon amber at end | 2.92 | 3.10 | 3.29 |

- Cards over those turns (owner / AI free / AI in owner's house): Standardized Testing **7 / 1 / 3**, Martian
  Generosity 4 / 7 / 6, Key Abduction 7 / 13 / 10, Glimmer 3 / 10 / 7, Key Charge 3 / 2 / 3, Soldiers 4 / 4 / 4,
  Flaxia 8 / 8 / 8, Duskwitch 5 / 4 / 4. A held card appears in several positions, so the AI's counts overstate.
- The AI found the third key in all three of the owner's game-winning turns.
- The clear miss was the 15:54 turn 9 above: Mars 4.87 against Untamed 4.65, ending on 0; forced into Untamed it
  reached 15. Batch 144 adds 1.2 to Untamed there (by the logged scores; not replayed).
- A one-turn replay cannot judge plans over several turns.

## 8. Caveats and mistakes in this work

Treat these as real limits, not footnotes.

1. **The human sample is small and not independent.** One player, both seats, 10 games, one afternoon.
2. **Games 7 to 10 were played after advice from this investigation** ("reap more", "consider another house", "wipe
   only when clearly ahead"). Before any advice the record was 5-1, after it 4-0. Tables mix both.
3. **The freed-amber experiment was flawed.** The house term counted any creature holding 1+ captured amber, but the
   fight scorer only gang-kills at `gangKillMinCaptured` 3 (or capture engines). It was also never checked that the
   AI, once in that house, actually makes the fight. A proper retest is worthwhile.
4. **Replay approximations:** the hidden hand is random (Wimmer replay) or only the cards used that turn (Boxmon
   replay, half the games); attached upgrades are not rebuilt; the scenario deck has one copy per card and expansion
   341; the Boxmon replay did not wire the AI's choice hooks and skipped damage/amber tokens written as `t{...}` in
   7 of 669 creature rows.
5. **The first Boxmon replay report was wrong:** it counted attacks granted by Anger or Gauntlet as attacks that
   could have been reaps. Corrected after the owner pointed it out.
6. The wipe-exchange counts read "X is destroyed" lines after the wipe until the next action, matched by name.
7. An early hypothesis ("the sim's Boxmon reaps more because of its choices") turned out mostly wrong.
8. The "Testing is underused" observation has never been A/B tested.

## 9. Untried leads, in the order I would take them

1. **Audit every card of both decks for choices the script makes itself** and compare with keyteki, then with what
   the owner chose in the logs. Batch 143's Glimmer bug and batch 133's Neutron Shark bug were both found this way,
   and Shark is in Wimmer. Candidates: Helper Bot, Wild Wormhole, Cutthroat Research, Director of Z.Y.X., Mars
   First, Hypnotic Command targets, Mindworm, Zysysyx Shockworm, Tyxl Beambuckler, Dharna, Knoxx; for Boxmon:
   Anger and Gauntlet targets, Krump, Bumpsy, Lomir, Dust Imp, Uxlyx abductions, Vezyma, Zorg, Mind Barb. The
   engine exposes choosers (`GameState.*Chooser`, `AIPlayer.choose*`) only for some cards.
2. **The Mars lean** (3.07 against 2.40 turns; 9 of 15 replay disagreements went to Mars). Log the house score terms
   on the disagreement turns and see which term inflates Mars (`houseKeyCheatBonus` 3.0 for a ready Abduction,
   `threat`, hand size).
3. **Key Charge:** the AI throws it away a third of a game; the owner plays it 0.7. A blunt "never discard" lost
   3.5 points, so try a narrow rule (for example once two keys up, or when Untamed creatures can fund it next turn).
4. **Standardized Testing:** A/B the judgment (`wipes.*`), then a fight-first-then-Testing order.
5. **Retest freed Ether Spider amber** with the threshold matched and a check that the fight happens.
6. **Multi-turn planning** (when to pick up archives, saving for a two-key turn). Every hold-the-card rule tested
   in this repo so far has lost, so this likely needs a small look-ahead rather than another hold.
7. **Control the Weak:** compare the houses the AI names with those the owner named.
8. **Check the ladder-against-head-to-head gap** (49% against 67%) separately.
9. Ask the owner for games where the sim plays one side, or more games without advice.

## 10. How to reproduce

Scripts are in `docs/fidelity/wimmer-boxmon/`. They expect to run from `/tmp/wimmer-boxmon`:

```bash
cp -r docs/fidelity/wimmer-boxmon /tmp/wimmer-boxmon && cd /tmp/wimmer-boxmon
# the app must be running for combo.py, mu.py, holders.py, abl.py
python3 combo.py 2000            # verbose Wimmer-Boxmon games -> games.pkl
python3 mu.py --games 20000 --seed 1 "me:tactical:key=value" "opp:tactical:key=value"   # paired A/B; me = Wimmer
python3 holders.py --cards soldiers-to-flowers --games 8000 "tactical:key=value"
python3 export.py && python3 export2.py       # owner's positions -> positions.json, wpos.json
python3 report_data.py                        # tables of section 6 -> tables.md
python3 loss.py; python3 wimmer.py; python3 wipes.py; python3 start.py
```

Replay: copy `TmpHumanPositionsTest.kt.txt` / `TmpWimmerPositionsTest.kt.txt` to
`src/test/kotlin/com/aember/analyzer/engine/` without the `.txt`, run
`./gradlew test --tests '*TmpWimmerPositionsTest'`, then `python3 wcmp.py` (Wimmer) or `python3 diff.py` (Boxmon).
**Delete the test files afterwards.** `mu.py` variants need the `me:` or `opp:` prefix; without it the switch
applies to neither side and the difference is exactly 0.0.

Over all decks: `python3 tools/ai-ab.py --pool all --top-burst 200 --games 800 --b "tactical:key=value"`.

## 11. Repository state at the time of writing

- Branch `feature/fidelity-deck-audits`, 2 commits ahead of origin (batches 142, 143 and statistics); not pushed.
- **Uncommitted:** batch 144 (`HouseSituation`, `HouseSettings`, `AmberRules`, new `FlowersValuation`,
  `HouseFlowersAITest`), its `AGENTS.md` row, republished `aoa` / `all` ladders, `docs/statistics.*` (changed by
  probe and test runs), this report and its scripts.
- Current ladders: `cota` `f9556ea1` (batch 142), `aoa` `1a21280e`, `wc` `10d0277d` (batch 142), `all` `108e7357`.
- All tests passed after batch 144. The app and database are stopped.

## 12. Hypothesis tests (2026-12-26, batches 145 and 146)

Harnesses: `wimmer-boxmon/TmpRolloutHouseTest.kt.txt` and `TmpRolloutActionTest.kt.txt` (copy into
`src/test/kotlin/com/aember/analyzer/engine/` as `.kt`; they read `Wimmer.json`, `Boxmon.json` from the deck API and
`run.properties` from `.simulations/rollout/`). A decision is replayed from the match seed, hidden cards are dealt
again, each option is tried and the tactical AI finishes the game. `wimmer-boxmon/h4.py` is the matchup check.

**The AI's strength is a large part of the gap (H2).** Wimmer's win rate, by who searches:

| Search | Games | Neither | Wimmer only | Boxmon only | Both |
|---|---|---|---|---|---|
| House choice, 24 rollouts | 1,600 | 62.5% | 82.9% | 45.8% | 69.8% |
| Every decision, 6+12 rollouts | 400 | 62.3% | 88.8% | 50.8% | 75.3% |

With both sides searching, 9 wins of 10 has about a 24% chance (at 67% it was 11%). The search only models the
opponent as the tactical AI and only as deep as its rollouts, so it is a lower bound on good play, not the owner.

**Card targets (H1, batch 145)** moved the matchup away from the owner (68.0% -> 64.2%): Boxmon's damage cards now
kill. **Mulligan (H6):** the owner mulligans 5 of 10 (Wimmer) and 7 of 10 (Boxmon), the sim 9% and 8%; forcing the
owner's rate changes nothing here (63.7% -> 63.1%) or over the field. Boxmon going first raises Wimmer to about 71%.

**Matchup against ratings (H4):** real and common. 60 random pairs at 2,000 games: rating misses have sd 5.6 points
(noise would be 1.1), 5 pairs over 10. This pairing: ratings 46%, 6,000 games 63.9% (before batch 146).

**First AI change from the search (batch 146):** ready creatures counted too much in house choice; +1.30% over the
field, matchup 63.6% -> 67.9%.

**Still open:** turning more of the search's choices into rules (discarding instead of playing, Anger's timing,
holding a card), H3's other habits, H5 (a Boxmon profile like the owner's), H7 (tiers).
