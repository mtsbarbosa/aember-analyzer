# CotA Reference Deck Pool — Import Tracker

Per-set deck pools live in this directory: one file per set (`<set>.md`). This
file tracks the **Core set (CotA, expansion 341)** reference pool used for
multi-deck round-robin batches and ratings. Import via
`POST /api/decks/import/{uuid}` or the CLI `import-deck` command. Status values:
`imported`, `pending`, `failed`.

Ratings in this document are from the deck-tracking tool (SAS / base AERC / SAS
synergy shift `s`, win percentage `wp`, key cost `kc`) — they are informational
context, not produced by the simulator.

Simulator ladder standings live in exactly one place, `cota-ladder.md`, which is
**generated** from a completed batch with `python3 tools/ladder-report.py <batchUuid>`
(never edit it by hand; no scores are copied into this file). The interactive analysis
page (`cota-ladder.html`: head-to-head matrix, movement vs the previous ladder, per-deck
matchups) is generated with `python3 tools/ladder-html.py <batchUuid>` (also regenerated
by `tools/ladder-publish.sh`, which keeps a stamped copy per run,
`yyyyMMdd__HH_mm_ss-cota-ladder.html`, next to the stable "latest" one). Start a ladder with
`POST /api/mass-simulations/multi` or
`./gradlew bootRun --args "mass-simulate-decks cota-pool.txt 30 tactical 12345"`. Results
from older engine versions are not comparable; the run table below says which batch is current.

Pool last updated: 2026-12-13 — **all 52 pool decks imported** (10 added 2026-12-13 for cards the ladder tracked poorly; Franca has no SAS figure) (SAS data for all of them).
Note: Master Vault imports are rate-limited (~429 after ~15 rapid requests);
space imports with several seconds of delay when adding new decks.

## Import summary

| Tier      | Decks  | Imported | Pending |
|-----------|--------|----------|---------|
| S+        | 10     | 10       | 0       |
| S         | 10     | 10       | 0       |
| A         | 10     | 10       | 0       |
| B         | 9      | 9        | 0       |
| C         | 10     | 10       | 0       |
| Z         | 3      | 3        | 0       |
| **Total** | **52** | **52**   | **0**   |

Note: "Galilee el Obtuso" (S+) and "Galilee, o Engenhoso" (S) are different decks.

## S+ (SAS 94–106)

| Deck                                        | SAS | base AERC | notes             | UUID                                   | Status   |
|---------------------------------------------|-----|-----------|-------------------|----------------------------------------|----------|
| Seraphina, a Opulenta, Filósofa do Museu    | 99  | 72        | -1.5s / 1wp / 0kc | `fda97a96-2453-441e-9ae9-15e335d4e2d5` | imported |
| P. Crowe, Vicedirettrice di Cigliafugace    | 98  | 73        | 2.8s / 0wp / 0kc  | `fed5e902-5b3b-4ce5-9bdd-42ae1c0f55c9` | imported |
| Galilee el Obtuso, Canciller de la Estación | 101 | 77        | 15s / 0wp / 0kc   | `895ac75a-c839-4c5a-bc5d-fc991c59437f` | imported |
| Giulia, Xamã do Monumento Vítreo            | 97  | 69        | -18s / 1wp / 0kc  | `20731362-5cf7-4717-9c18-ddce10407841` | imported |
| Everlasting “Linguini” Lewry                | 106 | 61        | 17s / 0wp / 4kc   | `d00d4b93-8eae-4ac8-b376-0bfb1b085290` | imported |
| Fignor, the Crook of Carnivals              | 106 | 85        | 20s / 1wp / 0kc   | `2ccde333-7fa5-4b47-a76f-2f7f07e44594` | imported |
| Accomplished Porthos of the Bar             | 103 | 73        | 20s / 0wp / 1kc   | `6c644ff8-8054-4543-92d1-4705700be093` | imported |
| Gold la Magnifique                          | 94  | 75        | -0.8s / 0wp / 1kc | `28688598-1918-4af2-9ed6-c71ef33cae8a` | imported |
| Riddle the Aqueous | 97 | 77 | | `0b8ddfd4-0b4b-4ce2-9eff-983ca70d1365` | imported |
| Die elektrische „Ratte“ Franca | — | 64 | | `1bdb5832-1338-44f7-be3c-1e3b956f71ed` | imported |

## S (SAS 79–90)

| Deck                                      | SAS | base AERC | notes             | UUID                                   | Status   |
|-------------------------------------------|-----|-----------|-------------------|----------------------------------------|----------|
| Galilee, o Engenhoso, Traidor da Loja     | 81  | 67        | 3.8s / 1wp / 0kc  | `8118a3a3-285b-42e8-b13d-6b32c5d3d574` | imported |
| Mehitabel, a Raivosa, Protetora do Retiro | 82  | 70        | 13s / 0wp / 0kc   | `a0f71671-fe30-40bd-9130-aa5f75da4a9c` | imported |
| Torsen, Duca Tossico                      | 90  | 67        | 4.5s / 1wp / 1kc  | `c11e29c6-3c9c-4ab0-91e1-60a98dc7c19c` | imported |
| Fast Benedora of the Acropolis            | 85  | 60        | 15s / 1wp / 5kc   | `dfba7439-5cfd-495c-9260-c99316c006ef` | imported |
| Time-stopper Kadence Lockenpsen           | 82  | 71        | 0s / 1wp / 0kc    | `f194a2c2-8bd1-47ca-a130-a4d9dc6d9538` | imported |
| The Quick Sycophant of Claybourne         | 81  | 63        | -0.5s / 0wp / 1kc | `d14ba742-4ffb-40bc-8b13-06ed872ff204` | imported |
| “Procione”, Scriba di Missilespezzato     | 79  | 64        | -0.3s / 1wp / 0kc | `7830c85f-3e4b-4fe7-ad11-b92fa6780db2` | imported |
| Jules Y. Laserson, Junior                 | 79  | 62        | 10s / 0wp / 1kc   | `51b55467-dc80-4cdb-beda-7b2a17e07ef8` | imported |
| K. A. Queen, Diablotin de l'Incision | 90 | 75 | | `069881f5-5a09-4003-a9e4-763e4880cbfa` | imported |
| Trapper No Dapker | 76 | 63 | | `1d437aa0-c9e3-459d-b0ca-09d20b53ac91` | imported |

## A (SAS 67–76)

| Deck                                        | SAS | base AERC | notes             | UUID                                   | Status   |
|---------------------------------------------|-----|-----------|-------------------|----------------------------------------|----------|
| Violet, a Grosseira, Inventora do Cemitério | 76  | 68        | 0.5s / 0wp / 0kc  | `31f25022-9fd2-4bb0-8510-b2a4f6ca3b7a` | imported |
| Parthenia “Garra”, a Precavida              | 67  | 55        | -2s / 1wp / 0kc   | `c8956c78-fa6c-4b9d-ab3a-50ea245d75d4` | imported |
| Mustabos, Spawn of Bestispike               | 76  | 63        | 12s / 0wp / 0kc   | `df2dc522-2888-4d9a-9c43-43af3e983790` | imported |
| The Public Butcher Brewer of Quakehell      | 73  | 66        | -4.5s / 3wp / 0kc | `dc2f4c0b-f6be-4b09-856b-1f8fa4aef3a7` | imported |
| Chang, Tower Baroness                       | 73  | 73        | 13s / 3wp / 0kc   | `fb58ab11-d920-4514-9da0-ee86c3859087` | imported |
| Benedict, Oldhell's Eunuch                  | 76  | 65        | 3.6s / 2wp / 0kc  | `6904e891-70f9-4b34-9a49-95116d1b46d5` | imported |
| Lazzaro “Ascia” lo Scaltro                  | 76  | 71        | 14s / 1wp / 0kc   | `fc981f5d-5879-4c2a-b7df-787690c0d17f` | imported |
| The Boy who Basically Headbutts Heaven      | 74  | 67        | 9s / 1wp / 0kc    | `b07cf199-c24e-417a-9549-369d2d34ec68` | imported |
| Lady Wioletta „Sakwa” Hue | 72 | 57 | | `8ba00cec-47a3-44f4-af01-6c5c60ef714a` | imported |
| Rivero, the Jeweler of Stars | 73 | 64 | | `0d6928b2-d0fd-4025-9a02-22752f4084ad` | imported |

## B (SAS 66–70)

| Deck                             | SAS | base AERC | notes            | UUID                                   | Status   |
|----------------------------------|-----|-----------|------------------|----------------------------------------|----------|
| Rutherford a Dourada             | 69  | 63        | 0s / 2wp / 0kc   | `9b5d307c-b2b3-49c6-abfe-977d18fae9ac` | imported |
| Ingrid, Quanland Borrower        | 68  | 62        | 0.3s / 2wp / 0kc | `e72a7f7f-7afd-421d-94aa-08dae00f9f96` | imported |
| Chaos, Baltiholt's Deuce         | 68  | 60        | 7.9s / 1wp / 0kc | `1d380430-91c0-4162-8f66-9f8a31217ae0` | imported |
| Martínez, Marshcot's Painter     | 66  | 58        | -3s / 2wp / 0kc  | `be3ecd0c-354e-4e4e-8fec-4bf33b186156` | imported |
| González the Swiftly Secret      | 66  | 54        | 9.8s / 0wp / 2kc | `b66e669d-7e08-48d4-a8b2-22c6e641416f` | imported |
| Boxmon, the Raving Tower Butcher | 70  | 59        | -2s / 2wp / 0kc  | `ffbc7c65-012e-4ec3-a981-3ccd2985e1be` | imported |
| U. Smitheson, the Square Bard    | 69  | 62        | 3s / 0wp / 0kc   | `aa93b110-a27e-4761-b89a-1a4de5211f10` | imported |
| Khan "Whirlwind" Helswarn | 72 | 60 | | `0be4e4b2-8853-4b10-8937-647b50a9dbdd` | imported |
| Candleholder of Westworth | 73 | 64 | | `ae624611-cafe-4f40-92c4-95897e69dced` | imported |

## C (SAS 63–66)

| Deck                                     | SAS | base AERC | notes             | UUID                                   | Status   |
|------------------------------------------|-----|-----------|-------------------|----------------------------------------|----------|
| Blindingly Shamed Olga                   | 66  | 54        | -1s / 2wp / 0kc   | `32d35c40-fed8-47a0-a196-32f464931baa` | imported |
| Curtius, the Sycophant of Constellations | 66  | 59        | 1.6s / 0wp / 0kc  | `50f333f2-a32a-4fb9-815c-182439d332a3` | imported |
| "Greeneyes" Ulysses, Circuit Tickler     | 65  | 56        | -1.5s / 2wp / 0kc | `b68d16d8-8e51-45f1-9bac-04e14b919e63` | imported |
| Zoe Molren, Khan di Timonebecero         | 65  | 51        | 1.5s / 0wp / 1kc  | `7ca540a8-7c04-4b98-9151-c8a3d18ad662` | imported |
| Zeb, Bandit of the Quirky Cell           | 65  | 61        | 6.4s / 1wp / 0kc  | `c101930e-c2bc-4853-98c2-e19e8386dae8` | imported |
| Gideon "Dreaded Hellfire" de La Mare     | 64  | 61        | 0.6s / 2wp / 0kc  | `4b165a22-d4d5-4ad7-8eca-8a235c370488` | imported |
| D. Ewing, the Canyon Rogue               | 63  | 56        | 1.3s / 0wp / 1kc  | `747023ab-d6ad-49dc-a655-50efc936bd43` | imported |
| Vitositus, the Enchantress Traveller     | 64  | 57        | 6.2s / 0wp / 1kc  | `05bb2699-8fe8-4db5-b3b5-c265f941ee19` | imported |
| Comaraven, the Thief Rookie | 69 | 58 | | `60449f2d-aea4-4015-ad03-6fdeaadf8a5b` | imported |
| The Braggart that Mortifies Carnivals | 66 | 59 | | `08201ef0-1fa6-4ad4-9e14-1da7672d8428` | imported |

## Z (SAS not tracked — weak pool / baseline)

| Deck                                | SAS | base AERC | notes | UUID                                   | Status   |
|-------------------------------------|-----|-----------|-------|----------------------------------------|----------|
| Patricia, Hacker da Vila Primordial | —   | —         |       | `d09ffcf1-a49f-42d9-a3d5-29f6c58495c4` | imported |
| Eraz-Toth, the Solid City Doctor    | —   | —         |       | `9959466e-b4ff-4b35-871f-76d8a4023474` | imported |
| Xipty J. Buwaaoki, The Fifteenth    | —   | —         |       | `12b6cad6-57d4-45fa-ad4d-cf53218eddc2` | imported |

## Out-of-pool decks (already in DB, not part of the reference ladder)

| Deck                                      | UUID                                   | Reason       |
|-------------------------------------------|----------------------------------------|--------------|
| I. Stone, Diabrete do Arquipélago Laranja | `c90797b4-3436-41d3-ad68-afdefd800084` | not tiered   |
| Madame Eliene Wolf                        | `e37672cd-9b1e-4664-861a-e151aa547c28` | not tiered   |
| Shadowmaster Desmares                     | `eb5d4c4a-5957-4276-ab9a-0d1b19f42e81` | not tiered   |
| Test Archon Two                           | `aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee` | test fixture |

## Reference ladder runs

| Date       | Batch UUID                             | Matches                                        | AI       | Notes                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
|------------|----------------------------------------|------------------------------------------------|----------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 2026-11-21 | `77b6f0fe-649e-4091-9f47-aa7e08055d9b` | 2,530 (23 decks × 10 per pairing)              | tactical | Full pool; avg fidelity 85.5%, avg rounds 7.9                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| 2026-11-21 | `0de5f424-0f5b-45b3-ab96-ced1f4c6409c` | 2,530 (23 decks × 10 per pairing)              | tactical | After Mars-engine + control-card pass & enter-ready fix; avg fidelity 85.8%, avg rounds 8.1                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| 2026-11-21 | `2e34c9c4-8ea0-4976-b8a5-24906e737a39` | 2,530 (23 decks × 10 per pairing)              | tactical | After key-cheat pass (Key Charge, Chota Hazri, Key of Darkness, Epic Quest); avg fidelity 85.9%                                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| 2026-11-21 | `33272b10-6b66-45c4-9f4b-92f0ee6d2687` | 2,530 (23 decks × 10 per pairing)              | tactical | After rules-review fixes (Speed Sigil global/creature-only, seeded in-game RNG, fully deterministic replays); avg fidelity 85.8%, avg rounds 12.3.                                                                                                                                                                                                                                                                                                                                                                                                         |
| 2026-11-22 | `083dc1b0-1e96-49ce-8433-1c630b3e2ea8` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | Phase-5 reference baseline; avg fidelity ~85%, 0 failures / 0 draws                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| 2026-11-22 | `fad7c062-1c9b-40df-8c59-325f460ee1fc` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | After Phase 0+1 (splash, poison, moribund fight triggers); avg fidelity 85.1%, verified 66.2%, avg rounds 11.6, 0 failures / 0 draws. Diff against the baseline with `tools/ladder-compare.py` (`docs/fidelity/ladder-phi1-vs-baseline.txt`)                                                                                                                                                                                                                                                                                                               |
| 2026-11-22 | `e72fcf30-7c69-47f2-88ae-7a729c7c022b` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | After Phase 2.1 (EffectRegistry persistent auras: 16 cards + Jammer Pack migration); avg fidelity 86.0%, verified 65.9%, avg rounds 11.6, 0 failures / 0 draws. Stable vs previous run (rank corr 0.99, agreement 96.7%); tier validation 0.50 → 0.51. Diff in `docs/fidelity/ladder-phi21-vs-phi1.txt`                                                                                                                                                                                                                                                    |
| 2026-11-22 | `21137849-248f-49f9-b79a-cbca460c29a5` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | After Phase 2.2 (event bus + 10 reaction cards: Soul Snatcher, Tolas, Pile of Skulls, Krump, Grommid, Carlo Phantom, Looter Goblin, Magda the Rat, Brain Stem Antenna, Loot the Bodies + Annihilation Ritual); avg fidelity 86.4%, verified 65.7%, avg rounds 11.6, 0 failures / 0 draws. Krump 23k / carlo-phantom 11k / magda 11k plays. More movement than previous runs (rank corr 0.97, agreement 94.7% — the amber-drain reactions shift matchups); tier validation 0.51 → 0.45 (see `docs/fidelity/ladder-phi22-vs-phi21.txt`)                      |
| 2026-11-23 | `928c859e-987d-495b-9487-3e9f95deecb2` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | After Phase 2.2 fixes (Biomatrix archive path no longer emits CreatureDestroyed; event delivery on self-exit/bounce/subscription paths; ForgeKey emits KeyForged; Brain Stem house reset at end of turn). Near-identical: rank corr **1.00**, agreement **100%** vs the previous run — exactly one match flipped (Ingrid vs Quick Sycophant); avg fidelity 86.4%, 0 failures / 0 draws (`docs/fidelity/ladder-fix1-vs-phi22.txt`)                                                                                                                          |
| 2026-11-23 | `c4f549b3-54a1-449c-b79c-2e412c7a1f7e` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | After Phase 2.3 (use-restriction auras: Grommid, Tireless Crocag, Pitlord, Ember Imp, The Vaultkeeper, Witch of the Wilds). Substantial movement: rank corr **0.988**, agreement **96.2%** vs the previous run; all 42 decks changed records. Biggest movers: Gideon **+65 wins** (+4.72 Aember), Giulia **−62** (−4.54). Tier validation 0.45 → **0.46** / 67.9% → 68.1%. Declared fidelity 86.4% → **86.8%**, avg rounds 11.6, 0 failures / 0 draws (`docs/fidelity/ladder-phi23-vs-fix1.txt`)                                                           |
| 2026-11-23 | `0be038e2-8dcd-4f30-a3b2-6313ed2c7b4b` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | After Phase 2.3 CR fixes (The Vaultkeeper also blocks Too Much to Protect via `PlayerState.amberCannotBeStolen`; Pitlord never leaves a player without a legal house) + tidy-ups. Near-identical: rank corr **1.00**, agreement **100%** vs the previous run — 3 matches flipped (Violet −3, Mustabos +5… net 0); tier validation 0.46 / 68.1% unchanged. Declared fidelity 86.8%, 0 failures / 0 draws (`docs/fidelity/ladder-fix2-vs-phi23.txt`)                                                                                                         |
| 2026-11-23 | `c8bcab7f-8fae-426d-b7e6-52fcbd1a5e06` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | After Phase 3 batch (a) (18 simple cards: keyword-only creatures, Lupo/Mighty Tiger plays, Murmook/Iron Obelisk key-cost, Foggify/Skippy/Scrambler denials, Doorstep clamp, Timetraveller shuffle, Lady Maxena, Yo Mama/Way-of upgrades). Rank corr **0.994**, agreement **97.6%**; tier validation 0.46 → **0.48** / 67.9% → **68.8%** (first gain since Phase 2.2). Declared fidelity 86.8% → **88.2%**, avg rounds 11.8, 0 failures / 0 draws. Biggest movers: Lazzaro +39 wins (+2.22 Aember), Galilee −16 (`docs/fidelity/ladder-phi3a-vs-phi23.txt`) |
| 2026-11-23 | `03ea7290-…`                           | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | Override-list refactor: 110 hand-edited DSL blocks moved to `dslCardOverrides`, generator skip-list added, regeneration byte-identical (Known Gap #12 retired). Ladder-neutral vs `fec052e9`: rank corr **1.00**, agreement **100%**, tiers 0.374 / 64.7%                                                                                                                                                                                                                                                                                                  |
| 2026-11-23 | `fec052e9-…`                           | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | Phase 3 (b) audit fix: Bait and Switch now `playableIf(OpponentHasMoreAmber)` (keyteki gates the play action). Ladder-neutral vs `b3218876` (1.00 / 99.9%); tier validation **0.374 / 64.7%**. Reference for the Phase 3.5 ablations (bait 1.000/identical tiers, drawphase 0.357, woods 0.315 — all three clusters help when live)                                                                                                                                                                                                                        |
| 2026-11-23 | `b3218876-2b4f-4d99-88d5-179b6c923bde` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | Phase 3 (b) cost-direction fix: sacrifice / shuffle-away / exhaust pick the cheapest friendly (`cheapestFirst`). Ladder-neutral: rank corr **0.999** / agreement **99.3%** vs `78b316c7`, tier validation 0.367 → **0.373**. A duplicate deterministic run (`512e5c6a`) exists on disk; this one is the reference                                                                                                                                                                                                                                          |
| 2026-11-23 | `78b316c7-6a66-423f-890f-7cab9e065971` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | Phase 3 batch (b): 23 cards (RepeatWhile stealing, LoseHalfAmber, shuffle-creatures-into-deck, draw-phase modifiers, play-grants, damage immunity, ignore-taunt/elusive, Tunk/Duskrunner reactions, targeting selectors). Declared **92.3%** (88.2%); rank corr 0.896 / agreement 87.6% — big genuine shift (avg rounds 11.8 → 13.5); tier validation **0.367 / 64.6%** (down from 0.48 / 68.9%; new mechanics reshuffle deck strength, same pattern as the Phase 2.2 dip)                                                                                 |
| 2026-11-23 | `d0238530-bee9-41a0-828a-58c340a95a96` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | Re-run through the new one-call `POST /api/ladder/rerun` endpoint after its CR fixes (config-matched comparison, tier-error surfacing, 409 single-flight guard, timeout early-return; `LadderServiceTest` 9 tests). Deterministic duplicate of `c094c703`: rank corr **1.00**, agreement **100%**, tier validation 0.48 / 68.9%; declared 88.2%, 0 failures / 0 draws                                                                                                                                                                                      |
| 2026-11-23 | `c094c703-4697-4449-a453-0a19d685fd48` | 25,830 (42 decks × 30 per pairing, seed 12345) | tactical | After Phase 3 (a) hygiene fixes (shared `TurnPhases.endMainPhase` flag reset, return/shuffle-by-controller + upgrades fall off to discard, Doorstep log format). Near-identical: rank corr **1.00**, agreement **99.9%** — 3 pair-order changes, 23 decks ±1-5 wins (upgrade-fall-off effect); tier validation 0.48 / 68.9% unchanged. Declared fidelity 88.2%, 0 failures / 0 draws (`docs/fidelity/ladder-fix3-vs-phi3a.txt`)                                                                                                                            |

Stored ratings from before Aember Score scale v2 used the legacy scale `50 + 10·log10(r/median)`; the tools convert
them to the current `50 + 12.5·ln(r/median)` when reading stored `ratings.json`. Runs before the 42-deck ladder predate the rules-review fixes and are not comparable with later runs.

## How to import missing decks

```bash
# App running on :8080
curl -X POST http://localhost:8080/api/decks/import/<uuid>

# Or via CLI (one deck per process start)
./gradlew bootRun --args "import-deck <uuid>"

# List currently imported decks
curl http://localhost:8080/api/decks
```
