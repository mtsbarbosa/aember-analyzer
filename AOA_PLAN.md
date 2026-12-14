# Plan — Add Age of Ascension (AoA) + per-set and all-sets ladders

Revised 2026-12-13 against AGENTS.md, the code and the keyteki checkout.

## Goal

Import AoA (expansion 435), simulate AoA decks, and rate a newly imported deck against **(a) its own set's pool**
and **(b) an all-sets pool**, giving two Aember Scores. AGENTS.md "Importing Cards from a New Set" is the base
checklist; this plan overrides it where they differ.

Project rules apply (AGENTS.md "Start here"): realism and keyteki fidelity decide, not agreement with tiers; do not
commit unless asked.

## Facts checked (2026-12-13)

| Fact | Consequence |
|---|---|
| `AoA.json`: 370 cards, the 7 Core houses, types creature/action/artifact/upgrade | No new house or card type |
| 166 ids are reprints of Core; house, type, power, armor, pips, keywords and traits are equivalent; text differs only in symbols, punctuation and line breaks | Reprints reuse the Core scripts and catalog row |
| 204 new cards; keyteki has 198 AoA card files and 198 specs; 5 new cards have keyword text only | Parity tests can be ported from the start |
| AoA text writes amber and damage as bare `1A` / `2D` (44 and 37 new cards); Core writes `<A>` / `<D>` | AI text checks and lint tests would silently miss AoA cards (A2) |
| `Z.Y.X. Researcher`, `Director of Z.Y.X.`, `Project Z.Y.X.`: deck import slug `z-y-x-…`, catalog id `zyx-…` | Those decks fail to import (A3) |
| 5 AoA creatures have `deploy`; no Core card does; `Keyword.DEPLOY` has no behaviour | New engine work (B) |
| `cardLibrary` bean reads the catalog before the `CommandLineRunner` seeds it | After seeding, new cards have no catalog data until a restart (A1) |
| `findAnchorBatch` accepts any ladder that **contains** the opponents | Once an `all` ladder exists, a `cota` rating would anchor on it (E2) |
| `clean-simulations.py` keeps the newest 5 batches overall | It would delete other pools' anchors and baselines (E4) |
| `fidelity-inventory.py` writes one `keyteki-sources.sha` | An AoA run would overwrite the Core drift digest (C1) |
| No `aoa-pool.txt` or `aoa-tiers.json` yet | Owner hand-off still pending |

## Owner input

1. **AoA pool** (needed for priorities in C and for E): about 40 AoA deck UUIDs spanning S+ … Z in `aoa-pool.txt`
   (one per line) and `docs/deck-pool/aoa-tiers.json` (`{deckUuid: tier}`, S+=6 … Z=0). Any one of them also serves
   as the import test fixture. Phases A and B do not wait for it.

## Progress (2026-12-13)

- Phase A done. Phases B and C written: 204 cards, see `docs/fidelity/aoa-mechanics.md`. Phase C's exit is met for "no inert card"; per-card tests and tooling (C1) are not done.
- The CotA ladder with the AoA code was bit-identical to `59ca7cb3`; batch 55 has since moved the reference to `9f76e138`.
- The `aoa` pool is in with 23 decks (`aoa-pool.txt`, tiers in `docs/deck-pool/aoa-tiers.json`).
- Phases E and F done, built ahead of D: `all` pool, exact-deck-set anchoring, per-pool retention, `rate` endpoint and `rate-deck` CLI. First ladders `aoa` `169237d9` (7,590 matches) and `all` `ab8cce4d` (75 decks, 83,250 matches), 0 failures and draws.
- Phase D, first part (AGENTS.md row D1): Alpha/Omega ordering (+4.79%) and AoA wipes (+2.84%); ladders `aoa` `6a82c62f`, `all` `aa197c49`; `probe-deck.py` and `board-presence.py` take `--pool`.
- Phase D, second part: per-card ablation of all AoA cards in the `aoa` pool (500 paired games per deck). Only Flamethrower and Hallowed Shield were beyond noise; the cause was artifact weight in house choice (AGENTS.md batch 63, a fix for both sets). Play-timing and damage-combo tags: the tag tests cover all sets and pass. Burst tags only feed `burstHold`, which is off. Ladders `aoa` `ab29d08b`, `all` `53899c40` (after batch 64).
- Phase D, last part (AGENTS.md batch 65): Carpet Phloxem victims, Nightforge and Might Makes Right as key cheats, steal / draw audit on `aoa` (no further misplay found). Ladders `aoa` `e08f239f`, `all` `0e147846`. **Phase D is done.** Left outside it: `[REDACTED]` needs no rule (it forges by itself); Little Rapscal is within noise; `hasPlayEffect` misses "Play/Fight/Reap:" creatures (both sets); draw cards are often played after other cards (both sets, not measured).

## Phase 0 — Clean baseline

- Finish and land the uncommitted duplicate-copy zone fix (`InPlayCard.relocated`, `DuplicateCardZoneTest`).
- Rerun the `cota` ladder and record it in AGENTS.md as the reference. All later "CotA unchanged" checks use it.
- **Regression gate for every later phase:** work meant only for AoA leaves the `cota` ladder bit-identical
  (same seed). A change in CotA results is either a found Core bug (log it as an anomaly-fix row) or a mistake.

## Phase A — Catalog and import

- **A1. Seeding.** Make it incremental: insert expansion rows from `expansions.json` and only the missing card ids
  (never `saveAll` over existing rows, which would move reprints to 435). Run it before `cardLibrary` is built.
  `loadByExpansion(435)` then returns the 204 new cards, which is enough for the parser's "supported" check.
- **A2. Text normalisation** in `JsonCardCatalogLoader`: bare `nA` / `nD` become `n<A>` / `n<D>`, `\r`, `\x0b` and
  ` ` become plain whitespace. Cards with amber written without a number ("your A", "on A") need the same
  treatment; list them and test them. Core rows are not rewritten.
- **A3. Deck import slugs.** Resolve a card title to the catalog id by the catalog's `name` first, slug second.
  Test all titles of both packs.
- **A4. Multi-pack loading** for app and tests: `loadPacks(341, 435)`, first-seen printing wins.
- Tests: card counts, reprints not duplicated or moved, second start is a no-op, one AoA deck imported from a saved
  fixture in `src/test/resources/decks/` (include a legacy or maverick card if one of the decks has it).

## Phase B — Engine mechanics AoA needs

First write `docs/fidelity/aoa-mechanics.md`: read the keyteki file of each of the 198 new cards and list every
engine ability missing, with its cards. Candidates from the text scan, to be confirmed there:

- `deploy`: placement anywhere in the battleline (also AI placement).
- Abilities granted to other cards (Archimedes, Backup Copy, Cybergiant Rig, Into the Fray, Soulkeeper).
- Cards placed beneath or attached to other cards (Jargogle, Scowly Caper).
- Battleline position effects (flank, center, neighbors, moving creatures).
- One-offs: redistributing amber (Equalize), `[REDACTED]`, forge restrictions and key-cost changes.
- Known Gaps that AoA may hit: effect-played cards skip use restrictions (#3), plain `Fight` ignores keywords
  (#10), armor per damage event (#11).

No ward, exalt, enrage, tokens or deck enhancements in AoA. Implement by mechanic before the cards that need it.

## Phase C — The 204 new cards

**Decided (owner, 2026-12-13): no generator.** Every AoA card is written by hand from its keyteki file;
`generate-core-cards.py` stays Core-only. Generated Core code caused many issues (batch 28 and the wipe audit:
`FULL` cards with dropped filters, flat amounts for "for each", inert uses).

- **C1. Tooling.** `fidelity-inventory.py --pack AoA` → `docs/fidelity/aoa-inventory.csv`, reading the AoA DSL files,
  with its own sources digest; `specDriftCheck` covers both sets. `port-keyteki-specs.mjs --set 02-AoA` with a
  per-set output directory and package. `deck-cards.py` reads both packs.
- **C2. Files.** `AoaCards*.kt`, grouped by mechanic, registered in `buildCardLibrary` (renamed from
  `buildCoreCardLibrary`). A card id is implemented once, in whichever set saw it first.
- **C3. Tests.** `CoreCardLibrary` → multi-set library. Registration, verified-registry, coverage ratchet and the
  three lint tests (`QualifierLint`, `PlayTimingTags`, `DamageComboTags`) cover AoA. The AoA inert allowlist starts
  full and only shrinks.
- **C4. Batches of about 40**, ordered by pool impact × cluster size. Each card: read the keyteki file, implement,
  port its spec (or write a scenario test). `FULL` only when all sentences are done; add to `verified-cards.txt` when
  all portable specs pass.
- **Exit:** no card in the `aoa` pool is inert or unregistered. Remaining `PARTIAL` cards are listed with reasons.
  A ladder before this point is a smoke run and is not published.

## Phase D — AI coverage for AoA

The AI has about 50 batches of CotA tuning; untouched AoA cards get generic scoring, which would understate AoA
decks in the `all` pool.

- Tag AoA cards in `ai/situational-cards.txt`, `play-timing.txt`, `damage-combo.txt` and `burst-cards.txt`.
- Check the card-id lists in `domain/ai/tactical/`, `MulliganEvaluator` and `EffectResolver*`
  (key cheats, discard picks, artifact picks) for AoA equivalents.
- Add `--pool` to `probe-deck.py`, `play-order-audit.py`, `board-presence.py` (`ai-ab.py` has it), then audit the
  AoA decks and the AoA steal/wipe/draw families.

## Phase E — Pools and ladders

- **E1. Pools.** `cota` (52 decks), `aoa` (new, plus `docs/deck-pool/aoa.md`), `all` = derived union
  (`aember.pools.composite.all: [cota, aoa]`). Add, remove and delete on `all` are rejected. Its tiers are merged
  from the member files (set-relative labels, so indicative only).
- **E2. Anchor fix (before any `all` ladder).** `findAnchorBatch` takes only a ladder whose deck set equals the
  pool (the rated deck excepted). Test: with both ladders on disk, each pool anchors on its own.
- **E3. Sizes** (30 matches per pairing; the 39,780-match reference took about 100 s):
  `aoa` 40 decks = 23,400, `all` 92 decks = 125,580 (about 5 min, roughly 600 MB on disk). Keep 30.
- **E4. Retention.** `cleanSimulations` keeps the newest N **per pool** (deck set).
- **E5. Publishing.** `POOL=aoa|all` through `rerun-ladder.sh`, `ladder-publish.sh`, `ladder-report.py`,
  `ladder-compare.py`; no CotA default tiers or header text in the AoA and `all` outputs.

## Phase F — "Rate my new deck" (main deliverable)

`POST /api/decks/{uuid}/rate` and CLI `rate-deck <uuid>`:

- Imports the deck if missing, resolves its set pool from `deck.expansion` (`341 → cota`, `435 → aoa`), runs
  `rateDeckAgainstPool` on that pool and on `all`, returns both scores side by side with bounds and percentile.
- Options: `matchesPerPairing`, `ai`, `seed`, `addToPool`.
- Reports the deck's fidelity and its non-`FULL` cards, so a score with gaps is visible.
- A pool without a matching ladder returns raw stats and a note.
- The two scores have different medians. Compare decks across sets only on the `all` score.

Phases E2, E4 and F need no AoA cards and can be built early against `cota`.

## Verification

1. `./gradlew test` (seeding, import, registration, AoA parity, anchor selection, composite pool).
2. `aoa-inventory.csv` and `aoa-mechanics.md` have no unexplained gaps; `specDriftCheck` passes for both sets.
3. `cota` ladder bit-identical to the Phase 0 reference.
4. `aoa` ladder, then `all`: 0 failures; look into draws, round-limit games or average rounds far from CotA's (about
   11). Read verbose logs of a sample of AoA matches (AGENTS.md "How to Analyze a Gameplay Log").
5. `rate` on one deck of each set returns two scores. Explain large `cota` versus `all` ordering changes among CotA
   decks; they are a diagnostic, not a failure.
6. Extend `tools/smoke-test.py` with an AoA deck and a composite-pool check.
7. Update AGENTS.md (state, DSL coverage, tests, Known Gaps, new-set checklist).
- Parity (AGENTS.md batches 66, 68 and 69): inventory, porter and drift check take AoA. 127 of the 204 new cards verified (Deploy cases blocked). Every new pool card with a spec is done except `maruck-the-marked` (armor is not used up over the turn) and the PARTIAL `quantum-fingertrap` and `song-of-spring`. 193 of the 204 new cards have specs; those left are not in the `aoa` pool.
