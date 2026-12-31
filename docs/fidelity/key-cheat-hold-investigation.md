# Key-cheat hold investigation (closed: every hold lost, see the results)

Status: **Steps 0-3 done** (2026-11-28); see "Results so far". Created 2026-11-28.
Linked from `anomaly-fix-log.md` (batches 11-14).

## Why this exists

Human-vs-human games (Gideon vs Everlasting, Torsen vs Eraz-Toth) showed the human pilot holding
Key Charge / Chota Hazri from the first turn because the deck can explode amber or cards in one turn
(Full Moon + Nature's Call + Hunting Witch, Battle Fleet draws, Library / Labwork archives). The simulated
AI discards a key cheat as fodder while amber on hand is far from the need. Three attempts to copy the
human hold all lowered the ladder:

| Batch | Variant                                                                              | Result                                                        |
|-------|--------------------------------------------------------------------------------------|---------------------------------------------------------------|
| 11    | Optional archive pickup, Library archives the cheat first                            | neutral (kept: rule-faithful)                                 |
| 12    | Hold while projected amber (amber + bonus icons + creatures) is near                 | Everlasting -2.6, Benedora -3.8, Gonzalez -3.2; reverted      |
| 14    | `burstHold`: decks with burst score >= 4 never discard cheats (`ai/burst-cards.txt`) | Benedora -4.9, Everlasting -2.9, Gonzalez -2.4; flag left off |

Key Charge discards fell to 0 in batch 14 and the win rate still dropped, so "just hold it" is not the
missing piece. The user's reading: Everlasting felt very strong for a human; the idea of reading the deck
first is right, so find out why it did not work before designing the improvement.

## Hypotheses

| #  | Hypothesis                                                                                                                                                                                                                                                                                                                                                                             | If true                                                                                                                                                                                                                             |
|----|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| H1 | **Measurement noise.** A single-ladder mover of 2-3 points may be within seed-to-seed variation; earlier verdicts rested on single ladders.                                                                                                                                                                                                                                            | Some past "failures" are not failures; re-judge on paired runs.                                                                                                                                                                     |
| H2 | **The AI does not build the explosion turn.** Full Moon played with no creatures in hand, Nature's Call returning 0-1 creatures, Hunting Witch played too late. The hold only pays if the burst happens.                                                                                                                                                                               | Fix sequencing of Full Moon / Nature's Call / Hunting Witch (a burst-turn planner), not the hold.                                                                                                                                   |
| H3 | **A held cheat converts too rarely.** It is held, then played when the forge fails (lose 1A, no key) or too late.                                                                                                                                                                                                                                                                      | Add a play rule: play only when it forges, or when it would be discarded anyway.                                                                                                                                                    |
| H4 | **Holding has a real cost.** The slot is not available for the once-per-turn off-house discard (cycling), and the card takes a hand slot.                                                                                                                                                                                                                                              | Cheaper holds: cycle other cards first, or archive the cheat.                                                                                                                                                                       |
| H5 | **Tags are too coarse.** Fast Benedora scored >= 4 (Battle Fleet x2, Mother, Full Moon, Nepenthe Seed, Library Access) but does not explode amber the way Everlasting does.                                                                                                                                                                                                            | Weights per deck type, or a better definition of "explosion".                                                                                                                                                                       |
| H6 | **Games end before the hold pays.** Ladder average is ~12 rounds; Everlasting's first forge is around round 7.                                                                                                                                                                                                                                                                         | Hold only matters in slower matchups; condition on matchup.                                                                                                                                                                         |
| H7 | **The opponent AI neither punishes a slow hand nor fears the burst.** The human Gideon held Principle / Lash to answer the burst; the sim opponent does not read the threat.                                                                                                                                                                                                           | Payoff of the hold is small in AI-vs-AI; improvement belongs in opponent threat reading.                                                                                                                                            |
| H8 | **The human sample is the weak link.** The human games are one person playing both sides, not a top-skill player, with 3-5 games per matchup. A deck that "felt powerful" may be strong against the pilot's own mistakes, or the pilot's holds may have paid off because the other side (also the same pilot) misplayed. Also small-sample variance: 3-1 is not far from a 50/50 deck. | The sim may be right and the human data uninformative. Not directly provable (no skilled-human baseline), so treat as the fallback: if steps 0-5 prove nothing, conclude "no evidence the AI is wrong" instead of forcing a change. |

## Test plan (no AI change; scripts and logged runs only)

Run in order and report after steps 0-2 before planning anything bigger.

**Step 0 - noise floor (H1).** Re-run the ladder on unchanged code with two other seeds
(`SEED=12346 tools/rerun-ladder.sh`, `SEED=12347`). Record per-deck movement; this is the threshold for
calling any later mover real. Re-judge batches 12 and 14 against it.

**Step 1 - cheat funnel (H3, H4).** Extend `tools/probe-deck.py` with `--cheat` for Everlasting, Torsen,
Benedora. Per game where a key cheat was drawn: round drawn, round played, amber on hand each turn held,
whether the play forged a key, and what was discarded instead.

**Step 2 - explosion-turn audit (H2).** For Everlasting (and Torsen for Too Much to Protect / Hunting Witch):
amber gained per turn and the plays that produced it; Full Moon plays by creatures in hand (0 / 1 / 2+);
Nature's Call plays by creatures returned. Compare with the human games (8A in one turn, 7+ in another).

**Step 3 - sequencing audit (H2).** Turns where cheat + explosion card + creatures are all in hand: record
play order and whether the cheat forged; replay the same hands in a Scenario test with the best manual
ordering to measure the gap.

**Step 4 - tag quality (H5).** Print each pool deck's burst score; ask the user which decks really explode
and compare. Adjust weights/threshold only on evidence.

**Step 5 - paired A/B (H4, H6, H7).** Same seeds, hold on vs off, for the 6 highest burst-score decks,
300 games each, paired by seed with a confidence interval on the win-rate difference. Split by game length
and by opponent style (stealer vs controller).

**Step 6 - human sample quality (H8).** Cannot be proven directly. Cheap mitigations: log each human game's
notes with who piloted what and any known misplays; compute how far the human results (e.g. 3-1) sit from the
sim's win rate with a binomial interval (3-1 vs a 57% sim win rate is well inside the noise); and when more
games exist, pool them per matchup instead of reading single results. If steps 0-5 find nothing, accept H8
as the working explanation and stop changing the AI for these matchups.

## Decision table

| Result                                                                         | Meaning                                                                            | Improvement to plan                                          |
|--------------------------------------------------------------------------------|------------------------------------------------------------------------------------|--------------------------------------------------------------|
| Step 0 shows about +/-2 noise                                                  | Earlier verdicts were weak                                                         | Re-judge batches 12 and 14 on paired runs                    |
| Step 2 shows poor bursts                                                       | Sequencing is the problem                                                          | Burst-turn planner (Full Moon, Nature's Call, Hunting Witch) |
| Step 1 shows low conversion                                                    | Holds that never convert                                                           | Play rule for the cheat plus the hold                        |
| Step 4 shows wrong scores                                                      | Tags too coarse                                                                    | Re-weight per deck                                           |
| Step 5 shows no effect beyond noise                                            | Hold does not matter in this AI-vs-AI setting                                      | Drop the topic                                               |
| Steps 0-5 prove nothing and the human results sit inside the binomial interval | H8: the human sample (self-play, moderate skill, 3-5 games) is not strong evidence | Keep the AI as is; collect more games before revisiting      |

## Existing pieces (all default off or neutral)

- `AISettings.burstHold` / `burstThreshold` (default off), `src/main/resources/ai/burst-cards.txt`
  (Teliga deliberately untagged: depends on the opponent), `SituationalValuation.burstScore`.
- `AIPlayer.chooseArchivePickup` (optional archive pickup), Library of the Damned archives a key cheat first.
- Lash of Broken Dreams now applies to key cheats (batch 13).

## Principles (from project memory)

Judge on keyteki fidelity and on whether the AI plays like a good human, not on SAS-tier agreement; watch
failures, draws, average rounds and sudden movers as bug signals; change in small batches with recorded
comparison tables.

## Results so far (2026-11-28)

- **Step 0 (H1):** unchanged-code ladders at seeds 12345/12346/12347: per-deck sd about 0.5, mean range 0.9, max 2.5 (P. Crowe). Same-seed A/B is tighter than that. Batch 14 Benedora -4.9 and batch 12 Benedora -3.8 are real; Everlasting -2.6/-2.9 borderline (own range 1.5).
- **Step 1 (H3/H4):** `tools/probe-deck.py --cheat`. Key Charge converts when played (Everlasting 10/12 forge, Torsen 8/10); it is discarded 24/61/22 times (Everlasting/Benedora/Torsen, at ~0.5-0.7A) and often held to the end. Chota Hazri was played as a plain body without a forge in 53/72 (Everlasting) and 68/78 (Benedora) games.
- **Step 2 (H2):** explosion turns (>= 6A in a turn) are mostly Battle Fleet (Everlasting 12/22, Benedora 9/9) and Too Much to Protect (Torsen); Full Moon / Nature's Call / Hunting Witch were on 1 of 22 Everlasting bursts.
- **Step 3 (H2):** Full Moon was played after the creatures in 131/133 plays and Hunting Witch before most creatures: the AI did not build the burst. Fixed by `creatureTriggerSequencing` (batch 16); Full Moon creatures-after 0.02 -> 1.41, Witch 0.20 -> 1.02, Everlasting +1.4 on the ladder. Nature's Call is not yet audited (my return-count parsing was polluted; it appears to return creatures of both sides).
- **Chota hold (batch 15):** costs Everlasting -2.3 and Benedora -2.1 on the ladder; kept on by request, one switch to turn off.
- **Open:** Step 4 (tag quality, Benedora's burst score), Step 5 (paired hold A/B on top of the sequencing fix; batches 12/14 predate it), Nature's Call audit, Charge as a `BEFORE_CREATURES` candidate.

## Set-wide play-order audit (2026-11-28, `tools/play-order-audit.py`)

600 random pool pairings, both sides analysed, text-regex families (rough, upgrades logged as "upgrades X with Y" count as plays):

| Family                     | Cards in active-house hand | Played | Ordering signal                                                                                                                                                                                                                                |
|----------------------------|----------------------------|--------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| DRAW                       | 807                        | 98%    | 50% played after other plays that turn (potential not yet measured: only same-house draws could be played)                                                                                                                                     |
| READY (pure ready, no use) | 109                        | 100%   | 66% with no friendly reap/fight yet (rare family: Squawker)                                                                                                                                                                                    |
| PER_PLAY                   | 799                        | 98%    | creatures before / after the payout card 0.08 / 1.11 (the batch-16 fix holds set-wide)                                                                                                                                                         |
| STEAL / capture            | 5638                       | 93%    | 18% played into an opponent with 0 amber (Urchin 153/691, Nerve Blast 131/596, Charette 70/393, Old Bruno, Ghostly Hand, Relentless Whispers, Too Much to Protect 55/406, Routine Job 49/142); many are bodies or amber pips, so not all waste |

Reading: the AI already plays almost every card it holds (discard 1-5%, held 0-3%); Bait and Switch is discarded 66% by design (playable only while the opponent leads). Ordering inversions that matter are the per-play payouts (fixed) and possibly draw-first. The steal-into-zero rate is the largest remaining family-level waste candidate; it needs a counterfactual (what else was played instead) before changing `opponentAmberPenalty`.

**Follow-up (batch 18):** the STEAL counterfactual started from the AI rationale and found that `oppAmberPenalty` never appeared in any log: the penalty looked for the word "amber" while card text uses `<A>`, so it had been dead since it was written. Fixed (actions 0.5, bodies/artifacts 0.25, conditional bonus steals exempt). Ladder `280f0dc8`: no mover above 1.4, steal-into-zero 18% -> 17%: the remaining plays are bodies, pips and Nerve Blast/Routine Job style actions that are still the best option in hand. DRAW-first and the AFTER_DRAW idea remain unmeasured.

## Step 5 result (2026-11-28, `tools/ai-ab.py`, paired by seed/opponent/seat, sequencing + steal fixes live)

- `burstHold=true` on the 6 highest burst-score decks (Everlasting 14, Gonzalez 12, Porthos 11, Seraphina 11, P. Crowe 10, Torsen 10), 300 games each: Everlasting -7.7 +/-4.1, Gonzalez -7.3 +/-4.6, Porthos -2.3 +/-2.3, Torsen -4.3 +/-3.4, Seraphina and P. Crowe 0.0 (no cheats in the deck). All: **-3.61 +/-1.24**. Split by length: long games lose more (Everlasting -9.4 long vs -6.4 short; Gonzalez -10.3 vs -5.5; Torsen -9.8 vs -0.6), so H6 does not rescue the hold.
- `chotaHoldAsKeyCheat=false` on the 5 decks with Chota, 400 games each: +1.50 +/-1.61 overall, every deck inside its CI: the Chota hold is neutral within noise (kept on by request).
- Reading: H2 (sequencing) was real and is fixed, but even with bursts working the always-hold costs win rate. Remaining hypotheses: H5 (tags) matters only if a hold is revisited; H7 (the opponent AI neither punishes a slow hand nor fears the burst) is the open lever; H8 (human sample) stays the fallback explanation for the human experience.
