# CotA cards missing from the cota pool (73 of 370)

42 pool decks cover 297 cards; these 73 never appear in a ladder game.
Sections are in deck-hunting priority order; within each section, cards are grouped by house.
Target: ~10 new decks, 2 per populated tier (S+, S, A, B, C) — see the plan in the chat,
or 2 per tier including Z if the bottom tier's sample (3 decks) should thicken.

## P1 — Hand-written mechanics (67)

Complex implementations (capture, control, key-cheats, wipe machinery) exercised only
by unit tests. Highest value: their real-game behavior has never been observed.

### Brobnar (16)

- `barehanded`
- `bilgum-avalanche`
- `blood-of-titans`
- `brothers-in-battle`
- `cannon`
- `champion-s-challenge`
- `kelifi-dragon`
- `looter-goblin`
- `mugwump`
- `phoenix-heart`
- `relentless-assault`
- `rock-hurling-giant`
- `rogue-ogre`
- `take-that-smartypants`
- `tireless-crocag`
- `yo-mama-mastery`

### Untamed (11)

- `bear-flute`
- `briar-grubbling`
- `curiosity`
- `lifeweb`
- `lupo-the-scarred`
- `ritual-of-the-hunt`
- `scout`
- `stampede`
- `way-of-the-wolf`
- `word-of-returning`
- `world-tree`

### Dis (11)

- `eater-of-the-dead`
- `key-to-dis`
- `master-of-2`
- `master-of-3`
- `pandemonium`
- `pitlord`
- `poltergeist`
- `restringuntus`
- `soul-snatcher`
- `stealer-of-souls`
- `tolas`

### Sanctum (10)

- `armageddon-cloak`
- `hayyel-the-merchant`
- `horseman-of-death`
- `horseman-of-pestilence`
- `horseman-of-war`
- `mighty-lance`
- `numquid-the-fair`
- `radiant-truth`
- `sanctum-guardian`
- `virtuous-works`

### Mars (7)

- `brain-stem-antenna`
- `custom-virus`
- `feeding-pit`
- `incubation-chamber`
- `irradiated-mber`
- `martian-hounds`
- `swap-widget`

### Logos (7)

- `crazy-killing-machine`
- `dimension-door`
- `dysania`
- `mobius-scroll`
- `pocket-universe`
- `psychic-bug`
- `replicator`

### Shadows (5)

- `deipno-spymaster`
- `imperial-traitor`
- `key-of-darkness`
- `mack-the-knife`
- `safe-place`

## P2 — Generated DSL, PARTIAL (4)

Unplayed in ladder games AND incompletely implemented — worst coverage; a deck with
these also helps the fidelity score.

- `random-access-archives` (Logos) — PARTIAL
- `fertility-chant` (Untamed) — PARTIAL
- `fuzzy-gruen` (Untamed) — PARTIAL
- `inka-the-spider` (Untamed) — PARTIAL

## P3 — Generated DSL, FULL (2)

Fully implemented but never played in a ladder game.

- `horseman-of-famine` (Sanctum) — FULL
- `reverse-time` (Logos) — FULL

## Cheapest candidates (already imported, not in the pool)

These decks already exist in the DB — adding them to the pool covers 8 of the 73 immediately:

- **I. Stone, Diabrete do Arquipélago Laranja** — 4 missing cards: key-of-darkness, relentless-assault, reverse-time, rogue-ogre
- **Madame Eliene Wolf** — 3 missing cards: kelifi-dragon, poltergeist, stealer-of-souls
- **Shadowmaster Desmares** — 1 missing cards: virtuous-works
- **Test Archon Two** — 1 missing cards: virtuous-works