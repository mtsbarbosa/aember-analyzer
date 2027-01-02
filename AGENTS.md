# Agent Handoff — aember-analyzer

Last updated: 2026-12-31

## Start here

Read this section first. The rest of the file is reference and history; where they disagree, this section wins.

### State (2027-01-02, after batch 175)

- Branch `feature/mass-mutation` (batch 161 and later are not on `feature/fidelity-deck-audits`). Check `git status` for
  uncommitted work.
- Sets: CotA, Age of Ascension, Worlds Collide (with its anomalies) and Mass Mutation. All cards of those sets have a
  script; 768 catalog cards are verified against keyteki specs (`fidelity/verified-cards.txt`).
- Pools: `cota` (52 decks), `aoa` (35), `wc` (38), `mm` (28) and `all`, their union (153). Seed lists `<pool>-pool.txt`,
  hand tiers `docs/deck-pool/<pool>-tiers.json`, trackers `docs/deck-pool/<pool>.md`; the live pools are in
  `.simulations/pools/` (gitignored).
- Current ladders (`wc`, `mm` and `all` from batch 175, `cota` and `aoa` from batch 173; seed 12345, 30 matches per pairing),
  published as `docs/deck-pool/<pool>-ladder.md` and `.html`:

  | Pool   | Batch                                  | Tier Spearman |
  |--------|----------------------------------------|---------------|
  | `cota` | `44a7a718-06f2-4956-9e98-58d5daeae751` | 0.773         |
  | `aoa`  | `c1dc266d-ff81-42eb-8faa-00a07d9d2776` | 0.766         |
  | `wc`   | `1b9238a7-b650-4681-a0b2-fe2088a55f63` | 0.764         |
  | `mm`   | `01c0e6f7-4a87-4a86-92bc-ca125060bdc0` | 0.743         |
  | `all`  | `1091b6ae-b038-4ec3-9dcb-fbbc44237d35` | 0.762         |

  The last published ladder of each pool is tracked in `baselines/<pool>/`, so any machine has a previous one to
  compare with (`.simulations/` is per machine).
  Ladders over different pool compositions are not comparable.
- A spec that needs a later-set card: comment that case out, keep the card working and note it in
  `docs/fidelity/wc-later-set-notes.md` (or the file of the set being added).

### Next steps

1. **Card and combo reviews (current work, owner-driven).** The owner names a card or combo and how they would play it
   (batches 76 to 80). For each: read keyteki, measure what the sim does now, put the change behind a switch, A/B it,
   then ladders and a log row. Rankings the owner gave that can be revisited if they say so: `SCALING_CONTROL` /
   `GREAT_CONTROL` tags (batch 79; great = can take 3 or more in one play or use; conditional ones such as Brend,
   Guard Disguise, Fetchdrones and Unguarded Camp were left out).
2. **Playing strength of the AI (open, batches 144 to 149).** Rollout search wins far more than the tactical AI on
   Wimmer vs Boxmon (`docs/fidelity/wimmer-vs-boxmon-report.md` section 12). All numeric settings were swept in batch
   149 (`docs/ai-sweep.md`). Left open by it: the AI is too strict when it guesses whether a fight is coming (Follow
   the Leader and the like are thrown away although a fight follows), and every value that wins much more does so by
   fighting less than people do.
3. **Matchup deviations (owner-driven, batch 155).** The top 20 of the `all` ladder were audited and tagged
   (`docs/fidelity/deviation-audit-2026-12-30.md`, now only in git history); the owner plays the tagged ones by hand. A gap the owner judges
   real goes into `docs/deck-pool/matchup-discounts.json` (deck uuids, points forgiven, reason): the page counts it
   less, with a switch and a ◆ mark, and `<pool>-ladder.md` lists it. Ratings never change. Add entries only when the
   owner says so, and not for a known AI fault. Eighteen are in (thirteen 2026-12-30; Kudo-egg against Gideon and Galilee o Engenhoso against Castipar 2026-12-31, after hand games; Drifter against Giulia 2026-12-31, no hand games yet; Hoketil against Galilee o Engenhoso and Chesswick against Furiously 2027-01-01, after hand games).
   **Stale discounts:** entries that only remove the luck of one ladder's 30 games carry `"pool": "all"` and the `batch`
   they were measured on. Every other ladder marks them `stale` by itself (page and `.md`), including a rerun with
   identical results. Nothing has to be done: a stale discount still counts, and publishing never waits for it. Recheck
   only when the owner or the agent wants to: replay the pairing over 20,000 games (`POST /api/simulate/batch`, seats
   alternating), set `points` to the ladder gap minus the replayed gap (drop the entry if the ladder gap is now under
   25), and update `batch` and `gapWhenEntered`. The pages pick up a new entry on the next publish, or by running
   `tools/ladder-html.py` again on the published batch.
4. **Mass Mutation** (batch 162) has its pool, ladders and a first AI pass. Open: card and combo reviews with the owner
   (Xuxa reviewed in batch 163, 41% to 50%, waiting for how the owner plays it; Windvision in batch 164, 34% to 51%;
   Mentor Givalever in batch 165, 41% to 45%; Gaston in batch 166, 40% to 49%; Jacqueline reviewed in batch 167, still well over its tier, no fault in its favour found; Cuvier in batch 168, unchanged at 49%; Torbir in batch 169, 74% to 69%; Xuxa against Gavras again in batch 172, four AI fixes; Jacqueline against The Invisible Legate in batch 175, Exile gives away the creature carrying amber), "you may exalt" choices (Faust the Great decided by the AI since batch 174, the others still each script's default), play-timing and damage-combo tags for MM
   cards, and holding a lone gigantic half, which lost in the sim although people do it. See
   `docs/fidelity/mm-mechanics.md`.

### How the owner wants the work done

- Do **not** commit unless explicitly asked. Ask at the end of each batch.
- A tested change that was rejected is removed from the code and recorded only in the table row. (Older switched-off flags such as `conditionalHold`, `burstHold` and `bankRestraint` are still there.)
- The goal is realism and keyteki fidelity. Do not tune or judge a change by agreement with the SAS-based tiers.
- When a human result differs from the sim, rule out engine, card and AI causes against keyteki before putting it down to human play.

### Workflow for one change (an "anomaly-fix batch")

1. Measure first: reproduce or count the behaviour (`tools/probe-deck.py`, `tools/play-order-audit.py`, verbose logs).
2. Check the rule or card text against keyteki (`~/work/keyteki/server`).
3. Fix in a small batch with tests. AI behaviour goes behind an `AISettings` switch.
4. `./gradlew test`. For an AI change, run a paired A/B (`tools/ai-ab.py`).
5. Start the app (`./gradlew bootRun`; `podman start aember-postgres` if needed), run `tools/rerun-ladder.sh`, then publish.
6. Add one row to the table in `docs/fidelity/anomaly-fix-log.md`, including results that were neutral or negative.
   Update "State" above with the batch number and the ladder ids.

Ladders: run every pool a change can touch plus `all` (`POOL=cota|aoa|wc|mm|all tools/rerun-ladder.sh`), e.g. only `aoa` and `all` for an AoA-only card. Publish with `tools/ladder-publish.sh <new batch> "" <pool>`, using the full id: the previous ladder is then the tracked one in `baselines/<pool>/`, which publishing replaces with the new batch (commit it with the pages). In `ai-ab.py` output B is the `--b` variant, so with a new default tested as `--b switch=false` a negative B - A favours the change.

Publishing: without a previous ladder over the same pool and settings (the first run after the pool changes) `tools/ladder-publish.sh` publishes standings and page with no comparison. With no batch id it publishes the pool's latest ladder on disk, and runs one first (`tools/ladder-publish.sh "" "" wc`, app running) when there is none or all are older than the tracked baseline. `rerun-ladder.sh` prints a status line before the JSON if stderr is merged into the output.

### Open items

AI and matchups:

- Theodora vs Boxmon (batches 141, 155, 156): Buggy is now left in hand there (`cards.grumpBuggyGate`), which took
  Theodora from 38% to 47.5%; the rating model expects about 68% and the owner won 4 of 5. The rest is unexplained: in
  those games Boxmon reaped and forged much less than the sim's Boxmon does.

- Trading (batch 138): the sim trades most when it has more creatures (24% of those fights), people least (16%); even
  or behind it trades far less than people (12% / 9% against 25% / 18%) and it hits without killing a third as often.
  Not fixed: every restraint tried also cut fights per reap further below the human 0.73.
- Fighting (batch 74): the sim still differs from the human logs per deck (The Quick Sycophant fights 4.1 times a game,
  the owner 1.1). A lower `fightWeight` wins more AI-vs-AI games, but only by fighting far less than people do, so it
  was not adopted.
- The fight forecast still ignores triggered abilities (batch 138): Soulkeeper answers a kill, Phoenix Heart damages the
  board. Not measured. Reassembling Automaton and Self-Bolstering Automata are handled since batch 154, except in
  effect-driven fights (`ActionExecutor.effectUseScore`).
- Tyrant that Injures Politics vs Pobożna Teresa (batch 154, `docs/fidelity/tyrant-vs-teresa-report.md`): waiting for
  the owner's games, if wanted. Rollout search by one side only swings it from 50% to 93%; a searching Teresa often
  holds cards back, not turned into a rule.
- Holding cards: tested many times. Waiting for a bigger effect has lost (batches 7, 12, 14, 33, 78, 80); short waits
  that get the order right have paid (41, 53, 54). Do not retry a hold without a new idea or new human logs. The owner
  has begun to doubt the human habit; the sim cannot settle it, since both sides are the same AI.
- Thinning for a weak house (owner idea, 2026-12-24, not built): in the last Meteora vs Monarchin games the owner
  improved by using Lesser Oxtet and Buzzle to remove Dis and Brobnar cards so Shadows came sooner. First check which
  zone each card takes from (thinning helps only if cards leave the draw pile) and how many `wc` pool decks hold them.
  Possible test: a switch where purge / discard / archive picks prefer the deck's clearly weakest house (house score as
  in `MulliganEvaluator`, decided at game start), paired A/B on the holders with a log of how often it fires.
  Expectation from earlier holds: flat or negative. Also noted: the owner lost 4 of 4 to Monarchin and judges it
  underrated by SAS tiers, in line with the sim's rating of it.
- Not decided by the AI: most "may" choices use the card's fixed default; the house choice has no term for Star Alliance
  off-house plays; no use rules for Spike Trap, Vineapple Tree or Gambling Den, no placement rule for Kangaphant (batch
  128).
- Draw cards are often played after the other cards of the turn (all sets, not measured).
- Standardized Testing (batch 80) is discarded 2% of the time; the owner discards it often in real play. Unexplained.
- Not Finished with You (batch 78): the house choice counts it like any card, whatever the discard pile holds.
- The house-ban weights (batch 77) are untuned judgement; human bans would check them.
- Drumble is often played into nothing (captures nothing in 63% of plays, batch 82). Holding it for 7+ amber loses
  (-7.4%, batch 158). Shatter Storm is held until it takes 3 (batch 158).
- Control the Weak (batch 81) still names a house with unplayed burst: locked into Untamed, Heartly makes 3.1 amber on
  the turn (Full Moon, Dharna).
- Weird matchups of the `all` ladder, audited in batches 81 to 86 (Galilee o Engenhoso vs Heartly, Mustabos vs Heartly,
  Zetadrive vs Boxmon, Griffin vs Comaraven): what was left looked like the matchup. Two ideas measured there and not
  built: a house bonus for Proclamation 346E (+0.28% ±0.13) and holding Dharna's damage that does not kill (-1.0% to
  -5.3%).
- Engine creatures with no `AMBER_ENGINE` level: Hayyel the Merchant and Tolas (no pool deck to measure); Neffru,
  Æmberspine Mongrel and Sir Marrows have pool decks since 2026-12-20 and can be measured.
- Omni effects are stored apart from Action effects (`CardTraits.omniEffect`), so rules built on `actionEffect`
  (`ownRemovalGuard`, `isPointless`) never see one. Only the full-wipe and Epic Quest rules read the Omni (batches 85
  and 86); the other Omni artifacts are unreviewed.
- Some choice hooks take a `player`, but the wipe valuation they call reads the active player.

Engine and tools:

- `RatingAggregator.pairAggregates` counts `winsA` / `winsB` by seat (`winnerIndex`), not by deck, so head-to-head
  records of seat-alternated batches are wrong in `GET /api/mass-simulations/{uuid}`. Ratings and ladders are not
  affected. `tools/ladder-html.py` and `tools/ladder-h2h.py` read the match journals and are right.
- keyteki makes Remote Access and Nexus use an opposing artifact if one can be used; here they skip a use worth nothing
  or less (batch 154, changes almost no game).
- Taking control of a creature puts it on the right flank except for a few cards (Exile, Lord Invidius); keyteki lets
  the player choose (batch 76).
- A borrowed artifact does not count as used for Veylan Analyst (batch 75).
- keyteki only reshuffles the discard pile on a draw. Since batch 71 discarding from an empty deck does nothing here
  too, but other top-of-deck effects (archive or play the top card, deck searches by discarding) still reshuffle first;
  not reviewed.
- CotA cards not declared `FULL` (`docs/fidelity/core-inventory.csv`): `inka-the-spider`, `spectral-tunneler`,
  `spangler-box`, `fertility-chant`, `brain-stem-antenna`, `fuzzy-gruen`, `random-access-archives`, `stampede`.
- No deck import fixture for a maverick, a legacy card or a Worlds Collide anomaly.
- `./gradlew specDriftCheck` covers card files, specs, packs and overrides, **not** keyteki's engine (`server/game`).
  It passed for all three sets on 2026-12-27.
- Ideas left open in individual log rows are marked "Not done" or "Open".

### Where the evidence lives

- Human game logs (outside the repo): `~/everlastin_ezra_logs`, `~/torsen_smitheson_logs`,
  `~/Downloads/keyteki-companion`. Batches 20, 32, 33, 36 and 50 describe what was read from them.
- History: `docs/fidelity/anomaly-fix-log.md` (every batch), `docs/fidelity/phase-history.md` (the fidelity phases).
- Investigations: `docs/fidelity/wimmer-vs-boxmon-report.md`, `docs/fidelity/key-cheat-hold-investigation.md`,
  `docs/fidelity/tmtp-hold-investigation.md`, `docs/fidelity/tyrant-vs-teresa-report.md`.
- Card mechanics per set: `docs/fidelity/aoa-mechanics.md`, `wc-mechanics.md`, `wc-later-set-notes.md`.
- Measuring: `docs/ab-speed.md`, `docs/ai-sweep.md`; storage: `docs/sim-storage.md`.
- Finished plans (`PLAN.md`, `AOA_PLAN.md`, `WC_PLAN.md`, `TACTICAL_AI_PLAN.md`) were removed on 2026-12-27; read them
  with `git log --all -- <file>`.

### Reading a human log (`keyteki-companion/v2` `.toon`)

The files in `~/Downloads/keyteki-companion` (also `~/everlastin_ezra_logs`, `~/torsen_smitheson_logs`) are exports of the
Crucible Online companion, one game each, named `yyyyMMdd_HHmmss__<deck A>_vs_<deck B>.toon` (older ones also `.json`).
Written by whoever played; check the players' `deckName` and which seat the recorder sat in before reading anything.

**Top level** (indented YAML-like text, parse it by line, do not rely on a TOON library): `format`, `recordedAt`, `host`,
`gameId`, `winner` (the player name, not the deck), `finished`; `players[2]` (name, `deckName`, `deckUuid`,
`deckExpansion` 341 CotA / 435 AoA / later sets the sim does not have, `deckHouses`, `deckCards` with counts);
`codes:` per player (a card code such as `A16` or `B21` to a card id; `Ax…` are tokens and other cards outside the deck
list); `cards:` (card id to name, house, type, amber, power, traits); `stats:`; `observations[N]:` and `log[N]:`.

**Whose hand you can see.** The file is recorded from one seat. That player's `hand`, `deck` (the **draw order**) and
`archives` are coded rows (`- c: A16`, optional `p:` power). The other player's `hand` and `ar` are hash rows
(`hand[7]{f,i}:` then `1,0515c6e947`): the hash is stable while the card stays in that zone, but no table maps it to a
card, only elimination against what that player plays can. Discards (`di`), battleline (`bp`) and purged (`pu`) are
public and coded for both. So: Comaraven vs Griffin games of 2026-12-18 were recorded from Comaraven (`do_dang`) and Griffin's
hand is hidden; the two `unknown_vs_Se-or-Rignoche-Griffin` games (a bot opponent, "alphaforge-1") were recorded from
Griffin's seat and show Griffin's hand, archive and deck order. Count rows with a coded `hand[N]:` per player to find the
recorder; a few observations also show the other hand coded (empty or at setup).

**Observations** are state snapshots (about one per log entry): `t` (ms), `activePlayer`, `turn` (unreliable at setup),
and under `players:` per name `ah` active house, `ph` phase (`setup`, `house`, `main`), `ap` (first player flag),
`hs[3]` houses, `st` (`a` amber, `ch` chains, `k` forged keys, `kc` key cost, `ti` tide), `dc` deck size, `hand`, `deck`,
`di` discard, `ar` archive, `pu` purged, `bp` battleline rows (`c` code, `p` power, `s` flag, `t:` tokens such as `stun`,
`damage`, `amber`, `armor`). To get a hand at the start of someone's turn take the first `ph: main` observation of that turn.

**The log** is a list of entries (`id`, `date`, `message`, `activePlayer`, `board`). It is **not in order**: sort by `date`.
`message` is a string, or a nested `alert:` block (connection notices), which you can drop. Wording differs from the sim
logs (no `--- Turn N ---` headers, names instead of `Player A`). What marks what:

- Turn start: `X chooses <house> as their active house this turn`. The forge check comes before it:
  `X does not forge a key. They have N amber. The current cost is C amber` or `X forges the forgedkeyred, paying N amber`
  (the colour word is the key; Miasma shows as a missing forge line).
- After each turn a summary line: `A: 4 amber (1 key) B: 2 amber (0 keys)`. The amber at the start of a turn is the last
  such line (earlier steals in the same turn are not in it).
- Plays `X plays Card`, uses `X uses Card to <effect>`, reaps `X uses Card to reap with Card`, fights
  `X uses Card to make Card fight Card`, steals `X uses Card to steal N amber from Y`, amber icons
  `X uses Card's amber bonus icon to gain N amber`, archive pickup (after the house is chosen)
  `X moves all N cards in their archives to their hand`, Mimicry `X plays Mimicry as Card`, deaths `Card is destroyed`.
- A creature or artifact enters exhausted, as in the sim (checked against keyteki `PutIntoPlayAction`).

**Habits that worked.** Parse into a script file and run `python3 script.py` (running `python3 -I -` from a heredoc cannot
import a sibling module). Sort by date first, segment turns on the house line, track amber from the summary lines, and
only then count. Compare with the sim on the same quantity: probe the deck (`tools/probe-deck.py --save DIR`) and count
the same message in the saved JSON logs (`gameState.log[].message`, `Player A/B` names, `X plays Card`,
`uses epic-quest's Omni`). With a handful of games say what the sample is; eight games give a pattern, not a rate.
What was read from them so far: batches 20, 32, 33, 36, 50, 74, 87, 88.

## The tactical AI

```text
domain/ai/TacticalAI.kt        AIPlayer port: wires the parts, delegates, writes the decision log
domain/ai/AiKnowledge.kt       card tags from src/main/resources/ai/, loaded once
domain/ai/tactical/
  AiContext.kt                 library, settings, tags, traits and the four valuations
  CardTraits.kt                pure card text / effect queries
  ScoringFormulas.kt           pure arithmetic (unit tests: ScoringFormulasTest)
  play/                        PlayCardScorer: base value + ordered list of PlayRule
  play/DiscardScorer.kt        the other thing to do with a hand card; play/WipeJudge.kt: a wipe's penalty
  TurnOrderPolicy.kt           Alpha / Omega
  house/                       HouseScorer (hand and board) + HouseSituation (key race, threats)
  use/                         reap, fight (previewed by engine/action/FightRules), creature action, artifact scorers
  choices/                     resolver choices (archive, copy, return, shuffle, beneath)
  valuation/                   worth of creatures, wipes, key cheats, control cards, card plays
```

A scorer answers "should I do this?" (an action in, a score and log text out); a valuation answers "what is this
worth?" and exists because more than one place asks. A score adjustment with a single caller is a `PlayRule` or part
of its scorer, not a valuation method. Cards that forge outside the forge step are listed once, in
`domain/ai/KeyCheat.kt`.

To add a heuristic for playing a card: write a `PlayRule` in the matching `play/*Rules.kt` file, give it its settings
switch and log note, and add it to `PlayCardScorer.rules`. Penalties are negative deltas; set `wastesCard` when the
rule finds the play pointless (it stops the Alpha-first bonus). New settings go into the matching group class.

Do not read card text in the engine or the AI. Ask the card's tags (`CatalogCard.tags`, vocabulary in
`domain/model/CardTag.kt`, data in `src/main/resources/catalog/card-tags.txt`, one line per catalog card). The only code
that classifies text is `CardTagSuggester` (test sources): `CardTagFileTest` fails for a card without a line (and prints
the suggested one) and for a suggested tag that is neither on the line nor rejected there as `!TAG`. New wording in a new
set: add the tag by hand, then teach the suggester. Known gap kept by the migration: two branches of
`CreatureValuation.amberControlThreat` ask for `AMBER_WORD`, which hardly any card has, so steal and capture creatures
get no threat value; change it behind a switch with an A/B.

For a refactor that must not change behaviour, `tools/ai-trace.py record|compare <label>` replays 1,725 verbose matches
over the `all` pool with several AI profiles and compares the logs (app running; `BASE_URL` to pick the port,
`--ignore-note-order` when only the order of rationale notes moved). The log holds only the chosen action, so when
scoring of rejected actions matters, log every candidate temporarily on both sides. Baselines are kept in
`.simulations/ai-trace/`.

Added in batches 76 to 80: `play/NeighborCombo.kt` (where "ready a neighbor" creatures and their partners go),
`choices/HandPicks.kt` (which card to take, archive or discard), `valuation/HouseBanValuation.kt` (Tezmal,
Restringuntus) and `GraftCombo.kt` (Binate Rupture with Interdimensional Graft). A card choice the engine cannot make
alone is an `AIPlayer.choose...` hook, wired to a `GameState` chooser in `GameEngine`; with no chooser the resolver
keeps its default, so scenario tests wire the chooser themselves.


## Analysis Scripts (anomaly investigation)

Small, reusable probes — run these instead of writing one-off scripts (app + Postgres must be up; `podman start aember-postgres` if "Connection refused" on 54320):

- `tools/probe-deck.py "<name substr>" [--matches 84] [--vs <opponent substr>] [--seed N] [--save DIR] [--card <id>]` — plays N verbose matches of one deck against the cota pool (seat-alternating) and prints record, avg rounds, keys forged per game (me/opp), house choices, amber income by source (bonus icons / reaps / card effects / steals) and amber taken, record per opponent, actions per game for both sides (plays/reaps/fights/discards = tempo and board profile) and a per-card table (games, win% when played, plays, discards, reaps, fights). `--card` prints the AI rationale lines mentioning a card; `--save` keeps the raw logs for ad-hoc greps.
- `tools/board-presence.py "<deck>"... [--matches 60]` / `--all [--by ratio|win|life|diff|removed]` — board presence from the parseable `board:` trace lines the engine writes into every match log (`EventBus.traceBoard`: creature enter / leave / destroyed / fight results, plus an end-of-turn snapshot of creature count and power per side). Every match is credited to both decks. Per deck: creatures played per game; lifetime in own turns after the turn played (mean, p50, p70, p90, p95), `dead0` = share that died before acting, share alive at the end; enemy creatures removed on its own turns (fight / effect / other) and its own creatures lost (to the opponent's turns / on its own turns = self-inflicted); removal ratio; board and power difference at the end of its own turns and the share of turns with more creatures; with `--all` also the Spearman correlation of each measure with win rate and hand tier. First full-pool run (50 matches per deck, 2026-12-12): none of the board measures tracks win rate (|Spearman| <= 0.13; removal ratio -0.10, board difference +0.09) and the hand tier correlates negatively with board / power difference (-0.29 / -0.42): the top decks (Seraphina 86%, Fignor, Porthos, Giulia) win with a small board, so the sim is an amber race, not a board race.
- Per-card ablation with `avoidPlays`: a card with a hold rule in `DiscardScorer` (e.g. `BEFORE_USE`: `readyCountKeep`) is kept instead of discarded and clogs the hand, which inflates its value (Yxili Marauder measured 16 points, really 2.7). Switch the hold off in the same variant.
- **Tag A/B (batch 128):** `--b "tactical:tags=card:+TAG=3|card:-TAG"` changes the tags the variant's AI reads; `--vs-card CARD` has every other pool deck play the variant against each deck holding CARD (tags about attacking the card), `--holders-of CARD` has the holders play it (tags about the holder's hand).
- `tools/ai-ab.py --decks <name,name> --b "tactical:<setting>=<value>" [--b ...] [--games N] [--workers N]` — paired A/B of `AISettings` variants (A defaults to plain `tactical`). Repeat `--b` to compare several variants against one shared A run. About 3,100 matches/s (chunks of 500 go through `POST /api/simulate/batch`; without that endpoint the tool falls back to one request per match; `SimulationService` memoizes decks by uuid, so any future deck update or delete must clear that map), so 16,000 matches take ~5 s; results do not depend on the worker count or the transport. It only toggles AI settings, not engine changes.
- Speed: `build.gradle.kts` turns off `bootRun`'s optimized launch (it adds `-XX:TieredStopAtLevel=1`, which disables the C2 compiler and halved simulation throughput).
- `ai-ab.py --stop 0.5` judges after every eighth of the games and ends a variant on a clear gain or loss, or once no effect of that size is possible (wider interval, adjusted for the repeated looks); `--touched 60` first finds the decks where the variant changes anything and spends the games there. Confirm on fresh seeds without them.
- `tools/ai-sweep.py` — tries every numeric AI setting lower and higher, then confirms the gains; `tools/ai-style.py` — reaps, fights, discards, card use and wipes per setting, to check a winner does not play less like a person. **How to run and judge a sweep: `docs/ai-sweep.md`.**
- `tools/positions.py record|screen` — stored decisions (`.simulations/positions/`), every legal option labelled by rollouts; `screen --show` lists where a setting chooses worse. For fixed, repeatable situations and for finding bad choices; it does **not** predict a setting's A/B result (batch 148). `PositionCodec` turns a state into JSON and back (hand-editable); `PositionCodecTest` fails if a match starts keeping something outside the stored state.
- `tools/deck-cards.py "<name substr>"` — card list by house with type/power/amber/text from the pack.
- Cards that are not declared FULL in a batch: `fidelity-cards.json` of the batch dir (`declaredLevel` per card, `plays` = batch-wide) — PARTIAL/APPROXIMATED cards that gain amber or deal damage are the first suspects for an over-ranked deck.

Set-wide play-order audit: `python3 tools/play-order-audit.py --matches 600` (families DRAW / READY / PER_PLAY /
STEAL).

What each batch measured and changed, with its ladders: `docs/fidelity/anomaly-fix-log.md`. Look there before
trying an idea again; many were already measured and rejected.

## Project Goal

Build a Kotlin + Spring Boot + PostgreSQL service that imports KeyForge decks, simulates AI-vs-AI matches, and produces deck performance ratings. The source of truth is the neighboring **keyteki** repository at `~/work/keyteki/master-vault-data` plus the docs in `docs/`.

## Tech Stack

- Kotlin 1.9.25, JDK 21
- Spring Boot 3.3, Gradle 8.5 (wrapper included)
- PostgreSQL 16 via Flyway migrations
- Tests: JUnit 5, AssertJ, embedded PostgreSQL (`io.zonky.test:embedded-postgres`)
- Container runtime: Docker or Podman (`docker-compose.yml` uses `docker.io/library/postgres:16-alpine`)

## Quick Commands

```bash
# Start Postgres
podman-compose up -d      # or docker compose up -d

# Build & test
./gradlew build           # compile + test + package
./gradlew test            # unit + integration tests
./gradlew build -x test   # compile only

# Run the app
./gradlew bootRun

# Smoke-test the running app (~5 s, ~30 checks, tears down its own data; see "Smoke test" below)
python3 tools/smoke-test.py

# Rerun the cota ladder in one call (blocking ~40 s; publishes nothing, leaves the tracked baselines alone)
tools/rerun-ladder.sh | jq

# generate the reports from new ladder
python3 tools/ladder-report.py <batch-uuid>

# generate comparison table
python3 tools/ladder-compare.py <old-batch-uuid> <new-batch-uuid>

# interactive analysis page (data embedded; the shared stylesheet and app script are
# written once next to it as ladder.css / ladder.js and referenced relatively:
# standings, movement vs prev ladder, charts (on `all`: each set's win rate over the last 15
# published ladders, read from the tracked stamped pages),
# deck finder with per-matchups, head-to-head matrix; reads the batch's match journal directly)
python3 tools/ladder-html.py <batch-uuid> [prev-batch-uuid] --tiers docs/deck-pool/cota-tiers.json

# publish all three in one step: standings md (docs/deck-pool/<pool>-ladder.md), the interactive
# page (docs/deck-pool/<pool>-ladder.html: a stable "latest" copy; the stamped
# yyyyMMdd__HH_mm_ss-<pool>-ladder.html is kept as an archive, one per run) + comparison vs the
# previous ladder over the same pool/config, tiers included
tools/ladder-publish.sh [batch-uuid] [prev-batch-uuid] [pool=cota]
  # no batch id = the latest completed ladder of the pool on disk that is no older than its tracked
  # baseline, run first if there is none;
  # previous ladder = the tracked baseline (unless newer than the batch), else the latest on disk, in both
  # cases with the same pool/config (failed-match runs are skipped); without one there is no comparison

# publishing also replaces baselines/<pool>/, the tracked and trimmed copy of the pool's latest published
# ladder (batch.json without the deck/pair totals, plus ratings.json; no match results). Both scripts above
# copy baselines missing from .simulations/ into it first (tools/ladder-baseline.py restore)

# publishing ends with a rotation: of each pool only the newest 15 stamped pages and 15 comparison tables
# (docs/fidelity/*ladder*.txt) are kept; older committed ones are in git history. The number is KEEP in the script
python3 tools/ladder-rotate.py [--keep N] [--dry-run]

# test the tools/ scripts (no app needed; also run by `./gradlew test`, as the `toolTests` task)
python3 -m unittest discover -s tools/tests   # one test_<tool>.py per tool; shared setup in tools/tests/support.py

# Clean up .simulations/: delete old batches, keep the newest 5 per current pool (plus `all`) that produced a
# fidelity report (fidelity-cards.json); runs of a retired pool composition are deleted; pools/ and the kept
# batches' files are untouched.
# -PsimKeep=N to keep more, -PsimDryRun=true to preview; the list is grouped by pool, -PsimIds adds batch ids. Old batches are ranked by
# batch.json completedAt. The published ladders survive in baselines/; keep other batches you still compare.
./gradlew cleanSimulations

# The cleaner never deletes a RUNNING/PENDING batch (it would corrupt a live run).

# CLI examples
./gradlew bootRun --args "import-deck-file src/test/resources/decks/cota-deck.json"
./gradlew bootRun --args "import-deck <master-vault-uuid>"
./gradlew bootRun --args "simulate <deck-a> <deck-b> [seed] [aiA] [aiB]"
./gradlew bootRun --args "mass-simulate <deck-a> <deck-b> <match-count> [aiA] [aiB] [recordLogs]"
```

## REST API

The app runs on `http://localhost:8080`.

### Decks

- `POST /api/decks/import/{uuid}` — import a deck from the Master Vault.
- `POST /api/decks/{uuid}/rate?matchesPerPairing=30&baseSeed=0&ai=tactical&addToPool=false` — "rate my new deck":
  imports it if missing, rates it against its set pool (`341 → cota`, `435 → aoa`, `452 → wc`) and against `all`, and lists its
  cards that are not `FULL`. Returns `set` and `all` scores; they have different medians, so compare across sets only
  on `all`. CLI: `./gradlew bootRun --args="rate-deck <uuid> [matches] [--add-to-pool]"`.
- `GET /api/decks` — list imported decks.
  - Query params (optional, combine freely):
    - `name` — case-insensitive substring match on deck name.
    - `house` — filter to decks that include this house (e.g., `Dis`, `Untamed`).
    - `expansion` — filter by expansion id (e.g., `341` for CotA).
- `GET /api/decks/{uuid}` — full deck details (cards included).

### Simulation

- `GET /api/simulate/{deckA}/{deckB}?seed={seed}&aiA={ai}&aiB={ai}` — run an AI-vs-AI match. Returns a slim summary by default.
  - Optional `aiA` / `aiB` values: `tactical` (default), `greedy`, `random`, `aggressive`, `economic`.
  - Summary includes `statistics` with counts for reaps, fights, abilities, cards played/discarded, keys forged, and houses chosen.
- `GET /api/simulate/{deckA}/{deckB}?seed={seed}` with header `X-Debug: true` — return the full verbose game state, fidelity log, and match statistics.
- `POST /api/simulate/batch` — run a list of matches in one call (the measuring tools' bulk path; blocks until all are done). Body: `{ "matches": [{ "deckA": "...", "deckB": "...", "seed": 1, "aiA": "tactical", "aiB": "tactical:setting=value" }, ...], "concurrency": null }` — up to 2000 matches per request (`SimulationService.MAX_BATCH_MATCHES`), default concurrency is one per CPU. Returns `{ "results": [{ "winnerIndex", "rounds", "endCause", "statistics": [per player] }, ...] }` in request order; a failed match fails the whole batch (400), because the tools index results by position. Same seed and AI specs give the same result as the GET path (`SimulationBatchWebTest`).

### Mass Simulation

- `POST /api/mass-simulations` — start an async batch of matches between two decks.
  - Request body: `{ "deckUuidA": "...", "deckUuidB": "...", "matchCount": 100, "aiA": "tactical", "aiB": "tactical", "recordLogs": true, "baseSeed": 12345 }`
  - Returns `202 Accepted` with the batch metadata (status starts as `PENDING`).
- `GET /api/mass-simulations` — list all batches.
- `GET /api/mass-simulations/{uuid}` — get batch details plus aggregate results
  (includes a `fidelity.cards` section with play-weighted per-card fidelity, worst-proven first).
- `GET /api/mass-simulations/{uuid}/matches` — list per-match results.
- `GET /api/mass-simulations/{uuid}/matches/{id}/logs` — get the debug log + fidelity log for one match.

Batch status values: `PENDING`, `RUNNING`, `COMPLETED`, `FAILED`.
Batch type values: `TWO_DECK`, `MULTI_DECK`.
Results and logs are stored on disk under `.simulations/` (gitignored), not in Postgres, as
streamed minified journals per batch (`matches.jsonl.gz` / `logs.jsonl.gz`, recompressed at
batch completion; batches predating 2026-12-20 keep their per-match `result.json` files and
are still read). Python tools read them through `tools/sim_results_io.py`; layout, migration
and growth notes: `docs/sim-storage.md`.

### Multi-Deck Round-Robin & Ratings

- `POST /api/mass-simulations/multi` — start an async round-robin across a pool of decks.
  - Header `X-Debug: true` — opt-in per-match verbose log storage (off by default).
  - Request body: `{ "deckUuids": ["...", "..."], "matchesPerPairing": 10, "ai": "tactical", "seatAlternation": true, "baseSeed": 12345, "concurrency": null }`
  - Runs `matchesPerPairing` matches per unordered deck pair; seats alternate per match so first-player bias cancels; deterministic seeds are `baseSeed + globalTaskIndex`.
  - Matches execute in parallel on bounded virtual-thread workers (default concurrency = available processors); per-match failures are recorded as `failedCount` without failing the batch.
  - `IllegalArgumentException` validation errors return `400` via `RestExceptionHandler`.
- `POST /api/mass-simulations/{uuid}/tier-validation` — body `{"tiers": {"<deckUuid>": 6.0, ...}}` (higher = better, e.g. S+=6 … Z=0); returns Spearman rank correlation and pairwise agreement between the ladder's Aember Scores and your hand-assigned tiers (needs ≥ 3 labeled decks). Use it to check whether the rating tracks real strength.
- `GET /api/mass-simulations/{uuid}/ratings` — deck ratings (multi-deck batches only):
  - Win/loss/draw record, raw win rate with ±95% margin, strength of schedule (SoS), Bradley-Terry strength (max-likelihood iterative fit, draws count as half wins, smoothing 0.5), **Aember Score** = `50 + 12.5 * ln(r_i / r_median)` (`AemberScale`, scale v2: ~1 point ≈ 2pp win-rate edge near the median; stored `ratings.json` with an older `scaleVersion` is recomputed on read; pool snapshots in `.simulations/pools/` predating v2 stay on the legacy `10·log10` scale), percentile, and a `lowConfidence` flag (< 20 games), plus `aemberScoreLow` / `aemberScoreHigh` — a 95% stratified-bootstrap interval (200 resamples, seeded) on the Aember Score.
  - Ratings are computed at batch completion and persisted as `ratings.json` in the batch directory; the endpoint serves the stored copy and lazily backfills older batches.

### Ladder Rerun (one call)

- `POST /api/ladder/rerun` — **synchronous** one-call ladder rerun (blocks until the batch completes; ~40 s for the full cota pool at the documented defaults). Starts a round-robin batch over a named pool, waits for it, and returns health stats, ratings, a comparison against the previous completed ladder over the same pool, and tier validation in one response. All parameters optional (defaults shown):
  - `{ "pool": "cota", "matchesPerPairing": 30, "baseSeed": 12345, "ai": "tactical", "seatAlternation": true, "concurrency": null, "tiers": null, "tiersFile": null, "timeoutSeconds": 1800 }`
  - Tier labels resolve in order: explicit `tiers` map → `tiersFile` path (must stay under `docs/deck-pool/`) → `docs/deck-pool/{pool}-tiers.json` when it exists; missing labels skip the validation silently, but a **broken** label source (malformed file, fewer than 3 labeled decks) is surfaced as `tierValidationError` instead of vanishing.
  - `comparison` finds the latest completed multi-deck batch with the **same pool and the same configuration** (`matchesPerPairing`, `ai`, `seatAlternation`) and reports rank correlation, pairwise agreement, the previous run's config, and the 6 biggest Aember-Score movers (±3). A smoke run with different parameters can therefore never become the baseline of a full ladder.
  - `timedOut: true` marks a partial result; on timeout the response stops at the status/health fields (no ratings, comparison, or tier validation are read from a still-running batch).
  - Only one rerun runs at a time: a second concurrent call returns **409** (`LadderInProgressException` via `RestExceptionHandler`). The single-flight guard lives in `LadderService.rerunInProgress`.
  - Response shape: `{ pool, batchUuid, status, timedOut, matchesPerPairing, baseSeed, ai, completedCount, failedCount, draws, avgRounds, declaredFidelity, verifiedFidelity, comparison: { previousBatchUuid, previousMatchesPerPairing, previousAi, rankCorrelation, pairwiseAgreement, biggestMovers }, tierValidation: { decksCompared, spearman, pairwiseAgreement } | null, tierValidationError: string | null, ratings: [DeckRatingDto…] }`
  - `IllegalArgumentException` validation errors return `400` via `RestExceptionHandler`.
- `tools/rerun-ladder.sh` — CLI wrapper: single curl with the documented defaults; env overrides `POOL`, `PAIRINGS`, `SEED`, `AI`, `TIMEOUT`, `BASE_URL` (e.g. `tools/rerun-ladder.sh | jq`).

### Teardown

- `DELETE /api/mass-simulations/{uuid}` — delete a finished batch and its on-disk artifacts (`204`; `400` if unknown or still `PENDING`/`RUNNING`).
- `DELETE /api/pools/{key}` — delete a pool file and its stored rating snapshots (`204`; `400` if unknown). Seeded pools such as `cota` re-seed lazily from `{key}-pool.txt` on the next read, but their rating history is gone.

### Smoke test (one command)

`python3 tools/smoke-test.py` hits ~30 checks across decks, single simulation, two-deck and multi-deck batches, ratings, tier validation, pools, rating history and a tiny ladder rerun (~5 s) against `http://localhost:8080`. It uses decks **already imported** (needs ≥ 3; it never calls the Master Vault unless you pass `--import <uuid>…`), creates a temporary `smoke-xxxxxxxx` pool and a few small batches, and **tears everything down** through the DELETE endpoints. Exit code 0 = all passed. Options: `--base-url URL`, `--keep` (skip teardown, prints what was kept), `--skip-ladder`, `--import UUID…`. Standard library only. Start the app first (`./gradlew bootRun`, Postgres up).

### Stored Positions

Decisions saved as data, for repeatable scenarios (`tools/positions.py` wraps both calls; batch 148).

- `POST /api/positions/record` — play matches over a pool, keep some decisions and label every legal option by the mover's win rate over rollouts. Synchronous. Body: `{ "name": "house-1", "pool": "all", "positions": 1000, "rollouts": 200, "seed": 1, "kind": "house", "perMatch": 2 }` (`kind`: `house` or `main`). Writes `.simulations/positions/{name}.jsonl.gz`; 4,000 house positions take about 10 minutes.
- `POST /api/positions/{name}/screen` — body `{ "ai": ["tactical:…"], "base": "tactical" }`: what each AI would choose in every position and the value of that against `base`. It does not predict A/B results (batch 148); read `worst` to find bad choices.

### Deck Pools

Named pools (`cota`, `aoa`, `wc`, `mm`) back single-deck rating. `all` is not stored: it is the union of the pools in
`aember.pools.all-members` (default `cota,aoa,wc,mm`), its tier labels are merged from theirs (set-relative, so indicative
only), and add, remove and delete on it are rejected. `POOL=aoa|wc|all` works with `tools/rerun-ladder.sh`, and
`tools/ladder-publish.sh <batch> "" <pool>` publishes them. Pools persist as `.simulations/pools/{key}.json`
and seed lazily from `{aember.pools.seed-dir}/{key}-pool.txt` (default dir = working dir; `cota-pool.txt`).

- `GET /api/pools/{key}` — pool members.
- `POST /api/pools/{key}/decks` — add an imported deck (body `{"deckUuid": "..."}`); creates the pool if unknown.
- `DELETE /api/pools/{key}/decks/{deckUuid}` — remove a deck.
- `POST /api/pools/{key}/ratings/{deckUuid}?matchesPerPairing=10&baseSeed=0&ai=tactical` — synchronous
  single-deck rating: plays the deck against every pool member (parallel virtual threads, seat
  alternation, ~1s for 220 matches), returns raw record + per-opponent results, and — when a completed
  multi-deck ladder batch covers the pool — an anchored rating: the ladder's stored results plus the
  fresh matches are refit via `RatingAggregator.ratings`, Aember Score anchored on the pool median
  (directly comparable with the ladder), with `aemberScoreLow/High` bootstrap bounds and a `timeouts` count
  (round-limit games counted as draws; a high share compresses differences). Snapshots saved to `.simulations/pools/{key}/ratings/`.
- `GET /api/pools/{key}/ratings/{deckUuid}` — history of stored snapshots.

### curl Examples

```bash
# Import a deck from the Master Vault
curl -X POST http://localhost:8080/api/decks/import/{master-vault-uuid}

# List imported decks
curl "http://localhost:8080/api/decks"

# Filter decks by house and expansion
curl "http://localhost:8080/api/decks?house=Dis&expansion=341"

# Get full deck details (cards included)
curl "http://localhost:8080/api/decks/{deck-uuid}"

# Run a single AI-vs-AI match (slim summary)
curl "http://localhost:8080/api/simulate/{deck-a-uuid}/{deck-b-uuid}?seed=42&aiA=tactical&aiB=tactical"

# Run a single match with full verbose log and fidelity data
curl -H "X-Debug: true" "http://localhost:8080/api/simulate/{deck-a-uuid}/{deck-b-uuid}?seed=42"

# Start an async mass-simulation batch
curl -X POST http://localhost:8080/api/mass-simulations \
  -H "Content-Type: application/json" \
  -d '{
    "deckUuidA": "{deck-a-uuid}",
    "deckUuidB": "{deck-b-uuid}",
    "matchCount": 100,
    "aiA": "tactical",
    "aiB": "tactical",
    "recordLogs": true,
    "baseSeed": 12345
  }'

# Poll the batch until status is COMPLETED or FAILED
curl "http://localhost:8080/api/mass-simulations/{batch-uuid}"

# List per-match results
curl "http://localhost:8080/api/mass-simulations/{batch-uuid}/matches"

# Get debug log + fidelity log for match #1
curl "http://localhost:8080/api/mass-simulations/{batch-uuid}/matches/1/logs"

# Start an async multi-deck round-robin ladder
curl -X POST http://localhost:8080/api/mass-simulations/multi \
  -H "Content-Type: application/json" \
  -d '{
    "deckUuids": ["{deck-1-uuid}", "{deck-2-uuid}", "{deck-3-uuid}"],
    "matchesPerPairing": 10,
    "ai": "tactical",
    "seatAlternation": true,
    "baseSeed": 12345
  }'

# Get deck ratings for a multi-deck batch (persisted as ratings.json)
curl "http://localhost:8080/api/mass-simulations/{batch-uuid}/ratings"

# Deck pools: view members, add a deck, rate a single deck against the pool
curl "http://localhost:8080/api/pools/cota"
curl -X POST http://localhost:8080/api/pools/cota/decks \
  -H "Content-Type: application/json" \
  -d '{ "deckUuid": "{master-vault-uuid}" }'
curl -X DELETE http://localhost:8080/api/pools/cota/decks/{deck-uuid}

# Rate a deck synchronously against the pool (~1s); anchored Aember Score
curl -X POST "http://localhost:8080/api/pools/cota/ratings/{deck-uuid}?matchesPerPairing=10&baseSeed=0&ai=tactical"

# History of stored rating snapshots for a deck
curl "http://localhost:8080/api/pools/cota/ratings/{deck-uuid}"
```

## Architecture

Hexagonal / ports-adapters layout:

```text
src/main/kotlin/com/aember/analyzer/
  domain/              # Pure business logic
    model/             # Deck, CatalogCard, enums
    engine/            # Rule engine, actions, DSL, fidelity
    ai/                # AI policy implementations
    ports/             # Driven/driving ports
  application/         # Use-case services
  infrastructure/      # DB adapters, config, seeding
  adapter/             # REST controllers, CLI runner
```

## Current State

### What works
- PostgreSQL catalog seeded with Call of the Archons (`CotA`, expansion 341), Age of Ascension (`AoA`, 435),
  Worlds Collide (`WC`, 452, anomalies 453) and Mass Mutation (`MM`, 479).
- Master Vault deck import by UUID or local JSON file; decks persisted via JPA.
- Full turn structure: setup, key phase, house phase, main phase, ready/draw/end phases.
- Creatures enter play **exhausted** (per keyteki `PutIntoPlayAction`), except when a card says otherwise: Speed Sigil readies the first creature played each turn and Silvertooth readies itself. Out-of-turn plays (e.g. `playTopCard` effects) also enter exhausted.
- Forge cost is computed via `ForgeRules.keyCost`: base 6 plus registry-driven static modifiers (e.g. Jammer Pack +2A, Titan Mechanic −1A on a flank) and one-turn bonuses (e.g. Lash of Broken Dreams +3A via `keyCostNextTurnBonus`).
- Turn flags on `PlayerState`: `cannotFightNextTurn` (Fogbank) suppresses fight actions for the flagged player's next turn; `forcedHouseNextTurn` (Control the Weak), `deniedHousesNextTurn` (house bans) and `skipsForgeNextTurn` (Miasma) work the same way.
- Six-name rule: a player can play/use/discard at most 6 cards with the same name per round.
- Rule engine handles the keywords of the three sets, plus ward, enrage, exalt and `poison`:
  - `alpha`, `omega`, `elusive`, `skirmish`, `taunt`, `hazardous`, `assault`, `deploy`
  - `deploy` allows any position in the battleline.
- Zones: `archives`, `purged`, `chains`.
- AI players: `RandomAI`, `GreedyAI`, `TacticalAI` (default) with configurable profiles (`default`, `aggressive`, `economic`).
  - `TacticalAI` scores houses with a small tempo penalty for no-creature turns (except chain-synergy houses like Library Access), boosts chain cards (Library Access / Wild Wormhole), penalizes removal into empty boards, and places high-value creatures next to protectors (taunt / Shadow Self).
  - Phase 6a situational (wipe) valuation sits behind `AISettings.situationalValuation` (default **true** since the wipe audit, `docs/fidelity/phase-history.md`; keep-value off). When enabled, wipe-tagged cards (`WipeValuation`, tags in `src/main/resources/ai/situational-cards*.txt`) take a waste penalty for wiping an own-ahead or empty enemy board, and wipes are kept over fodder while another card of their house is in hand.
- Match statistics tracked during simulation (reaps, fights, abilities, plays, discards, keys forged, houses chosen).
- Deterministic match simulation via seeds.
- REST endpoints and CLI commands for import and simulation.
- Deck query API: list, filter (by name, house, expansion), and retrieve by UUID.
- Async mass-simulation harness: run `N` matches between two decks, store aggregate results and per-match debug logs on disk under `.simulations/`.
- Multi-deck round-robin harness: parallel virtual-thread execution, seat alternation, per-deck/per-pair aggregates, and Bradley-Terry `Aember Score` ratings via `GET .../ratings`.
- CLI: `mass-simulate-decks <deck-list-file> <matches-per-pairing> [ai] [seed] [--debug-logs]` (default seed 0, deterministic).

### DSL / Card Coverage

All cards of the four sets are registered in `infrastructure/config/CardLibraryConfig.kt`
(`buildCoreCardLibrary`, used by the app and the tests). A card id is implemented once, by the set that had it first.
Files in `domain/engine/cards/`:

- `CoreSetDslCards.kt`: the Core cards generated by `tools/generate-core-cards.py` (Core only).
- `CoreCards.kt` and `DslOverrides*.kt`: hand-written Core cards that replace generated ones.
- `AoaCards*.kt` (with `AoaSupport.kt`), `WcCards*.kt` (with `WcSupport.kt`) and `MmCards*.kt` (with `MmSupport.kt`):
  the later sets, all hand-written.

A card is either a DSL block (`card("id") { ... }`) or a `CardScript`. `CardScript` carries the static hooks (enters
ready or stunned, damage redirection, amber capture, fight damage, static effects, replacements, restrictions), so
generic engine code never checks card names. The vocabulary is in `domain/engine/dsl/` (`Effect.kt`, `Condition.kt`,
`Target.kt`), the event bus in `domain/engine/events/`, persistent effects and use restrictions in
`domain/engine/effects/`.

### Fidelity System

- Every card played/used/destroyed logs a `FidelityLevel`:
  - `FULL` — all effect sentences mapped
  - `PARTIAL` — mapped simple parts or text present but not fully implemented
  - `APPROXIMATED` — complex interaction ignored
  - `VANILLA` — truly vanilla card
- `FidelityReportService` computes a match score, level distribution, and lowest-fidelity cards.
- **Verified fidelity (Phase 0):** `VerifiedCardRegistry` reads `src/main/resources/fidelity/verified-cards.txt`
  (card ids with a passing parity test). The report carries both a **declared** score and a
  **verified** score: declared-`FULL` cards without a parity test count as the new
  `FidelityLevel.UNVERIFIED` (score 60, deliberately below PARTIAL's 70) in the verified view. `FidelitySummaryDto` exposes
  `score`, `verifiedScore`, and `unverifiedCount`.
- **Batch per-card fidelity (Phase 0):** every batch accumulates play-weighted per-card stats
  (`CardFidelityAccumulator` → `CardFidelityAggregator`), persisted as `fidelity-cards.json`
  and surfaced in `GET /api/mass-simulations/{uuid}` as a `fidelity.cards` section sorted by
  `verifiedAvgScore` ascending (worst-proven cards first). Batches predating the feature
  return an empty list.
- Default threshold is **70%** (`aember.simulation.fidelity-threshold`) on the declared score.
  Simulations below it log a warning.

### Parity Harness (Phase 1)

- **Scenario DSL** (`src/test/kotlin/com/aember/analyzer/engine/support/Scenario.kt`): mirrors
  keyteki's `setupTest`. `scenario { player1 { house; inPlay; hand; deck; discard; archives;
  purged; amber; keys; chains }; player2 {…} }` builds a real `GameState` on the production
  card library; helpers `play(cardId, target?, flank?, house?, addIfMissing=false)`
  (strict: fails when the card is not in hand), `reap`, `fight(attacker, target)`,
  `useAbility(cardId, abilityId)` (Action/Omni), `discard`, `unstun`, `chooseHouse`,
  `endTurn()` (ready + draw refill + switch + next turn's forge phase), and `startTurn()`.
  Per-player access: `scenario.p1` / `scenario.p2` (PlayerState) and keyteki-style
  `scenario.player1` / `scenario.player2` views for ported skeletons (fail if not active).
- The turn phase logic shared with the engine lives in `domain/engine/TurnPhases.kt`
  (start-turn flag reset, key phase, ready, draw, end, checkGameOver) so the harness cannot
  drift from engine rules.
- **ChoiceProvider port:** `ScriptedTargetChooser` (implements `TargetChooser`) answers effect
  target prompts from pre-scripted rules, falling back to `GreedyTargetChooser`; wire it via
  `scenario { chooseTargets { rule(AnyCreature::class.java) { game, _ -> listOf(...) } } }`.
  The library is built by `CoreCardLibrary.create(targetChooser)` → `buildCoreCardLibrary`
  (shared with `CardLibraryConfig`, so tests use the exact production card set).
- **Verified registry:** a card id goes into `src/main/resources/fidelity/verified-cards.txt`
  only once **every portable keyteki spec for it is ported and passing**; specs that cannot be
  ported yet are documented as `BLOCKED` comments there (e.g. dodger's Neffru spec needs the
  AoA card + the Phase 2 event bus). `VerifiedCardRegistryTest` guards that listed ids exist
  in the catalog and are declared FULL; Phase 4 adds the full spec-coverage ratchet.
- **Spec porter** `tools/port-keyteki-specs.mjs` (`--set aoa` / `--set wc` for the later sets): parses keyteki
  `.spec.js` files and emits **compilable** Kotlin skeletons. Mechanical actions are generated against the
  `Scenario.player1` / `player2` views, and every unfinished test ends with `error("TODO")` so it fails loudly
  instead of passing vacuously.

### Tests

`./gradlew test` runs the Kotlin tests and then the Python tests of `tools/` (`toolTests`). Under
`src/test/kotlin/com/aember/analyzer/`:

- `engine/`: rules and engine tests that are not tied to a set, and many AI behaviour tests.
- `engine/cota/`, `engine/aoa/`, `engine/wc/`: card tests and keyteki parity tests per set, plus random-match tests.
- `engine/support/`: the scenario DSL, the card library for tests and the tag suggester.
- `ai/`, `rating/`, `fidelity/`, `deck/`, `catalog/`, `simulation/`, `application/`, `model/`: the rest, by area.

Guardrails: `CoverageRatchetTest` (the verified count must equal `verifiedMinimum`; inert cards must be on the
allowlist; every catalog card registered), `CardScriptRegistrationTest`, `VerifiedCardRegistryTest`,
`CardTagFileTest` (every card has a tag line) and the `*Lint` / `*Tags` tests.

## Important Configuration

`src/main/resources/application.yml`:

```yaml
spring.datasource.url: jdbc:postgresql://localhost:54320/aember
spring.datasource.username: aember
spring.datasource.password: aember
keyteki.data.path: ${user.home}/work/keyteki/master-vault-data
aember.simulation.fidelity-threshold: 70.0
```

Test-specific overrides are in `src/test/resources/application-test.yml`.

## Key Files for the Next Agent

| Area               | Files                                                                                                                                                                                         |
|--------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Engine entry point | `domain/engine/GameEngine.kt`, `domain/engine/TurnPhases.kt`                                                                                                                                  |
| Action execution   | `domain/engine/action/ActionExecutor.kt`, `ActionGenerator.kt`                                                                                                                                |
| DSL effects        | `domain/engine/dsl/Effect.kt`, `EffectResolver.kt` (dispatcher + shared helpers) + `EffectResolverAmber/Combat/Cards/Control/Reactions.kt` (handler groups), `CardDsl.kt`, `DslCardScript.kt` |
| Static effects     | `domain/engine/effects/EffectRegistry.kt`, `StaticEffect.kt`, `UseRestriction.kt`                                                                                                             |
| Event bus          | `domain/engine/events/GameEvent.kt`, `EventBus.kt`, `dsl/CardDsl.kt` (reactions)                                                                                                              |
| Card definitions   | `domain/engine/cards/` (see "DSL / Card Coverage")                                                                                                                                            |
| Generator          | `tools/generate-core-cards.py`                                                                                                                                                                |
| Fidelity           | `domain/engine/fidelity/FidelityLevel.kt`, `CardFidelity.kt`, `FidelityReportService.kt`, `VerifiedCardRegistry.kt`, `CardFidelityAggregator.kt`                                              |
| Parity harness     | `src/test/kotlin/com/aember/analyzer/engine/support/*`, `engine/cota/CoreParityPilotTest.kt`, `tools/port-keyteki-specs.mjs`                                                                  |
| AI                 | `domain/ai/TacticalAI.kt`, `domain/ai/tactical/` (see "The tactical AI"), `AISettings.kt` + `settings/`, `GreedyAI.kt`, `RandomAI.kt`                                                         |
| Services           | `application/SimulationService.kt`, `MassSimulationService.kt`, `LadderService.kt`, `MassSimulationAsyncExecutor.kt`, `DeckImportService.kt`                                                  |
| Ratings            | `domain/rating/BradleyTerryCalculator.kt`, `RatingAggregator.kt`, `DeckRating.kt`                                                                                                             |
| Storage            | `infrastructure/persistence/FileSystemMassSimulationRepository.kt`, `FileSystemDeckPoolRepository.kt`                                                                                         |
| CLI/REST           | `adapter/cli/AemberCliRunner.kt`, `adapter/rest/SimulationController.kt`, `MassSimulationController.kt`, `LadderController.kt`, `DeckController.kt`, `DeckPoolController.kt`                  |
| Stored positions   | `infrastructure/persistence/PositionCodec.kt`, `application/PositionService.kt`, `adapter/rest/PositionController.kt`, `tools/positions.py`, `GameEngine.resume`                              |
| Measuring          | `tools/ai-ab.py` (A/B, `--stop`, `--touched`), `tools/ai-trace.py` (no-behaviour-change check), `docs/ab-speed.md`                                                                            |
| Matchup discounts  | `tools/matchup_discounts.py`, `docs/deck-pool/matchup-discounts.json` (the same rule is repeated in `tools/ladder-html.template.html`)                                                        |
| Smoke test         | `tools/smoke-test.py`                                                                                                                                                                         |
| Tests              | `src/test/kotlin/com/aember/analyzer/engine/*` (set-generic), `engine/{cota,aoa,wc}/*` (card tests per set), `src/test/kotlin/com/aember/analyzer/simulation/*`                               |

## How to Analyze a Gameplay Log

The full verbose match log is available via `GET /api/simulate/{a}/{b}?seed=...` with header `X-Debug: true`. The log is a chronological list of `LogEntry` objects inside `gameState.log`. Use this guide to validate that a match looks correct.

### 1. Basic sanity checks

For every match, confirm:

- **End cause** is `KEYS` for a normal game, or `TIMEOUT` if it hit `maxRounds` (default 40).
- **Winner** has 3 keys if ended by `KEYS`.
- **Rounds** are reasonable: most CotA games end between 8–16 rounds. Games routinely hitting 40 indicate a bug (infinite loop, AI cannot close out, or engine cannot forge keys).
- **Fidelity score** is above the configured threshold (default 70 %). If it drops below, inspect `lowestCards` for cards whose effects are not fully implemented.

### 2. Turn structure

Each turn should follow this sequence in the log:

```text
--- Turn N / Round M - Player X ---
Player X's hand: ...
Player X does not forge a key (amber: N)   // or "forges a key!"
Player X's tactical AI chooses HOUSE (HOUSE=score, HOUSE=score, HOUSE=score)
Player X chooses HOUSE
... main phase actions ...
Player X ends their turn
Player X readies their cards
```

Red flags:
- Missing hand log → `logHand()` was bypassed or `X-Debug` is false.
- Missing house choice → `housePhase` is broken or the AI skipped it.
- A player takes many consecutive turns → `endPhase` is not switching active player.

### 3. House enforcement

Verify that every card played/used in a turn belongs to the chosen house. A quick way is to grep `chooses` and the following `plays`/`uses`/`reaps with` lines. The only legal cross-house actions are **Omni** abilities.

Example of a legal turn:

```text
Player A chooses SHADOWS
Player A plays Hidden Stash
Player A plays Nexus
Player A plays Nerve Blast
```

Red flag: a `MARS` card is played in a `DIS` turn (unless via an effect like Wild Wormhole, which should be logged separately).

### 4. Six-name rule

A player can play/use/discard at most 6 cards with the same **card name** per round. To verify:

1. Group all `plays <Card>` messages by `(round, activePlayerIndex, cardName)`.
2. Any count > 6 is a bug.

The rule is enforced in `ActionGenerator.canUseCardName`.

### 5. Amber economy

Every amber-changing operation now logs before/after counts:

```text
Player A gains 1 amber from bonus icons (Player A: 0 -> 1)
Player A reaps with dust-imp for 1 amber (Player A: 1 -> 2)
Player A forges a key! Keys: 1 (Player A: 6 -> 0)
Player A steals 1 amber from Player B (Player A: 0 -> 1, Player B: 2 -> 1)
Player A captures 2 amber from Player B on yxilx-dominator (Player A: 1 -> 1, Player B: 3 -> 1)
Player A loses 1 amber (Player A: 2 -> 1)
```

Things to check:
- **Steal/Capture/Lose** cannot reduce the target below 0 amber.
- **Forge** subtracts the current key cost (6 unless a card changes it) and adds one key.
- **Bonus icons** fire before card text (e.g., Hidden Stash with 1 amber pip gives the amber before archiving).
- If an opponent has 0 amber, cards like `Bumpsy`, `Nerve Blast`, `Relentless Whispers` should still resolve but the steal/capture/lose portion is wasted. `TacticalAI` now penalizes playing these cards into an empty opponent amber pool.

### 6. AI decision rationale

When either player uses `TacticalAI`, each decision is logged with its score and runner-up:

```text
Player A's tactical AI chooses MARS (DIS=0.70, MARS=2.10, SHADOWS=1.40)
Player A's tactical AI: play Yxilx Dominator (CREATURE, base=1.45, forgeBonus=0.00) (score=1.02, runner-up play ether-spider=0.95)
Player A's tactical AI: fight rogue-ogre(P6) vs umbra(P2), threat=1.20, willKill=true, boardDelta=1.50, survival=0.50, risk=0.00 (score=2.72, runner-up fight=2.72)
```

Use this to diagnose questionable plays:
- **House choice**: compare the three scores. The chosen house should have the highest score based on playable hand cards + active board cards.
- **Fight vs reap**: when close to forging (amber ≥ 5), reaping should score higher unless the board threat is large.
- **Wasted effects**: if the AI plays a `Bumpsy` into 0 opponent amber, the rationale will not show an `oppAmberPenalty` unless the opponent had 0 amber. If you see repeated wasted effects, the contextual penalty may need tuning.

### 7. Zone changes

Track cards moving between zones:

- **Archives**: should log the card name now: `Player A archives 1 card(s) from hand: Ammonia Clouds`.
- **Purged**: logged as `Player X purges N card(s) from discard`.
- **Discarded**: `Player X discards <card>`.
- **Returned to hand**: logged as `<card> returns to hand`. Watch for `Wardrummer` returning itself — that would be a bug; it should only return *other* friendly Brobnar creatures.

### 8. Combat and keywords

Fight entries should show:

```text
Player A fights with rogue-ogre against umbra
umbra is destroyed
```

Keyword interactions to verify:
- **Elusive**: first fight against an elusive creature in a turn should log `<creature> uses elusive` and deal no damage.
- **Skirmish**: attacker should not take damage.
- **Hazardous/Assault**: damage is logged before normal fight damage.
- **Taunt**: a creature without taunt that is a neighbor of a taunt creature cannot be attacked.
- **Alpha**: must be the first action of the main phase.
- **Omega**: ends the main phase immediately after resolution.

### 9. Fidelity log

Each card played/used/destroyed may add a `FidelityEntry` to `fidelityLog`. Levels:

- `FULL` — all effect sentences implemented.
- `PARTIAL` — some text not implemented (common for static/ongoing effects).
- `APPROXIMATED` — complex interaction simplified.
- `VANILLA` — no text to implement.

A match score below the threshold means too many cards were `PARTIAL`/`APPROXIMATED`. Check `fidelity.lowestCards` to see which cards dragged the score down.

### 10. Quick analysis script

Save the `X-Debug: true` response of a simulation as `result.json`; a snippet like this finds common red flags:

```python
import json
from collections import defaultdict

with open('result.json') as f:
    data = json.load(f)

log = data['gameState']['log']

# Six-name rule check
plays = defaultdict(lambda: defaultdict(int))
for e in log:
    if 'plays ' in e['message']:
        card = e['message'].split('plays ')[1].split(' ')[0]
        plays[e['round']][(e['activePlayerIndex'], card)] += 1

for round_, counts in plays.items():
    for (player, card), count in counts.items():
        if count > 6:
            print(f'VIOLATION R{round} P{player} {card}: {count}')

# Amber operations
for e in log:
    if any(x in e['message'] for x in ['gains', 'steals', 'captures', 'loses', 'reaps', 'forges a key']):
        print(e['message'])
```

### 11. When to file a bug

Open an issue or fix directly if you see:

1. Six-name rule violations.
2. Cross-house plays/uses without an Omni or card effect justification.
3. Amber totals going negative.
4. Infinite loops (same card played many times in one turn, or game never ends by keys).
5. Card effect text that resolves but produces no log entry.
6. Fidelity score consistently below threshold for a wide range of seeds.

## Known Gaps / Likely Next Steps

Structural gaps; smaller ones are under "Open items".

1. **Effect-played cards and restrictions**: cards played by another card do not go through the list of legal actions.
   Only effects that ask `CardPlayBridge.canPlayByEffect` (Wild Wormhole among them) honour play restrictions and play
   conditions; not every effect play has been reviewed. Effect-driven uses and fights take their legal options from the
   generator and honour Foggify / Skippy, but not the play restrictions.
2. **Targeting**: many effects use a default chooser (biggest power first) where keyteki prompts the player; the parity
   batches made the choices scriptable and batch 145 gave the AI the damage, destroy and abduct targets. Destroy, stun
   and return effects still use the default.
3. **Omni / Action timing**: cross-house Action abilities on non-Omni cards are not supported.
4. Sets after Mass Mutation are not seeded.

## Importing Cards from a New Set (keyteki → engine)

CotA (341), AoA (435), WC (452 / 453) and MM (479) are in. `MM_PLAN.md` records how the last one was added.

**Source data** (keyteki checkout at `~/work/keyteki`; never edit pack files, keyteki corrects them in
`master-vault-data/overrides.json`):

| What                           | Where                                                                                                         |
|--------------------------------|---------------------------------------------------------------------------------------------------------------|
| Card data per set              | `master-vault-data/packs/<Code>.json` (`cards[]`: `id`, `house`, `type`, `text`, `keywords`, `traits`, ...)   |
| Expansion ids / release order  | `master-vault-data/expansions.json`                                                                           |
| Reference card implementations | `server/game/cards/<NN>-<Set>/*.js`                                                                           |
| Reference behaviour specs      | `test/server/cards/<NN>-<Set>/*.spec.js`                                                                      |

1. **Check the data first.** Compare the pack's houses, card types and keywords with `domain/model/House.kt`,
   `CardType.kt` and `Keyword.kt` (an unknown house makes the loader throw). Write down the mechanics the engine lacks;
   they are engine work *before* the cards that need them. Reprints share ids, so they reuse the existing script,
   fidelity and verification.
2. **Catalog** (code change): add the expansion to `SUPPORTED_EXPANSIONS` in `JsonCardCatalogLoader`. Seeding only
   adds ids that are missing. Deck import rejects expansions that are not supported.
3. **Write the card scripts by hand** from the keyteki files. **No generator for new sets** (owner decision): the Core
   generator declared cards `FULL` with dropped filters, flat amounts for "for each" and inert uses. Unimplemented text
   is `PARTIAL` / `APPROXIMATED`, never silently `FULL`. Tag every new card in `catalog/card-tags.txt` (start from the
   lines `CardTagFileTest` prints and check each against the text).
4. **Measure coverage**: add the set to `tools/fidelity-inventory.py` (`--set`), the drift check and the other
   set-aware tools. Work by pool impact times cluster size, in batches of about 40.
5. **Verify**: port the specs (`tools/port-keyteki-specs.mjs --set <set>`), and add a card to `verified-cards.txt`
   only when every portable spec is ported and passing; the rest is `BLOCKED` with a reason.
6. **Pool and ladder**: `<set>-pool.txt`, `docs/deck-pool/<set>-tiers.json` (`{deckUuid: tier}`, S+=6 ... Z=0) and a
   tracker `docs/deck-pool/<set>.md`; space the imports (Master Vault answers 429). Add the pool to
   `aember.pools.all-members` and the set to `DeckRatingService`. Do not publish a ladder before the pool's cards are
   implemented.
7. **AI coverage** is part of the set: wipe tags, key cheats, off-house plays, then a per-card ablation on the pool.

## How to Add a New Card Behavior

1. Write it by hand from the keyteki implementation; do not add parsing rules to the generator. Core cards go in the
   matching `DslOverrides*.kt` file (or `CoreCards.kt`), later sets in their `AoaCards*.kt` / `WcCards*.kt` file.
2. If the DSL cannot express it cleanly, write a `CardScript` and register it in
   `infrastructure/config/CardLibraryConfig.kt`.
3. **For a Core id, add it to the generator's skip-list** (`OVERRIDDEN_ELSEWHERE` in `tools/generate-core-cards.py`),
   so a regeneration cannot revert it.
4. Add a unit test. A new catalog card also needs a line in `catalog/card-tags.txt` (`CardTagFileTest` prints the
   suggestion).
5. Run `./gradlew test` before committing.

## Notes for Continuity

- Do **not** commit unless explicitly asked.
- The generator is Python 3 and reads from `~/work/keyteki/master-vault-data/packs/CotA.json`. If that path changes, update `tools/generate-core-cards.py` and `application.yml`.
- The project is intentionally pragmatic: cards with unimplemented text are registered as `PARTIAL` so they still contribute to the fidelity score rather than being silently `VANILLA`.
- Fidelity is match-dependent. A single seed may not represent overall coverage; use multiple seeds or the mass-simulation harness when evaluating progress.
