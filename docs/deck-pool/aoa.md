# AoA Reference Deck Pool — Import Tracker

Age of Ascension (expansion 435) pool for round-robin batches and ratings. Seed list: `aoa-pool.txt`; hand tiers: `aoa-tiers.json` (from the owner, 2026-12-13). Standings are only in the generated `aoa-ladder.md`.

AI coverage for AoA (`AOA_PLAN.md` Phase D) is not done so ladder ratings are provisional. The 140 new AoA cards these decks use were checked against keyteki on 2026-12-13 (`docs/fidelity/aoa-mechanics.md`).

| Tier | Deck | Houses | Uuid | Status |
|:----:|------|--------|------|--------|
| S+ | Chopibro, the Combatant of Gold | LOGOS, SANCTUM, SHADOWS | `02de1515-35e2-42b1-a14a-49c3287a7480` | imported |
| S+ | F. L. Pan, Vagabondo della Crudeltà | DIS, LOGOS, SHADOWS | `07437234-da43-4e59-9afa-d501b8626150` | imported |
| S+ | Bertrand, inventeur de la jungle ardente | LOGOS, SHADOWS, UNTAMED | `0078a965-12a8-41d7-bc96-d02b387935d7` | imported |
| S+ | Castipar, Citadel Musician | DIS, LOGOS, SHADOWS | `397a6e97-77b7-4a6a-b9a8-67b8e87ea4e5` | imported |
| S | Zetadrive, the Editor Designer | BROBNAR, DIS, LOGOS | `69eecfd7-84de-4f4d-8fac-e89bfe4ccb53` | imported |
| S | Wilhelmina, Władczyni Siedziby | LOGOS, SHADOWS, UNTAMED | `86d637af-bc11-403d-9d5f-a80d97cf58f3` | imported |
| S | O. U. Trapfold of the Nihilistic Township | LOGOS, SANCTUM, SHADOWS | `5f9029e4-f857-4055-a06f-2b38d0a27ded` | imported |
| S | Señor “Rignoche” Griffin | LOGOS, SANCTUM, SHADOWS | `0155d788-e4c1-40ee-a668-f33ec619093a` | imported |
| A | Pobożna Teresa z Odludzia | BROBNAR, LOGOS, UNTAMED | `cce78642-4a89-4f80-ba0f-7760ac85014c` | imported |
| A | She who Furiously Conceives Fashion | DIS, LOGOS, SHADOWS | `ab672e5d-957c-435b-a7ee-ae84ddab2533` | imported |
| A | Dejeeye, the Hierophant Crook | DIS, LOGOS, SANCTUM | `0178acc0-d859-457f-94dc-845d8e4e83cc` | imported |
| A | Grimolfr, Armorer of the Unstoppable Rock | BROBNAR, LOGOS, SHADOWS | `ebeff1c0-5f1d-410c-ae31-6a2764050b3e` | imported |
| B | Destructive Malinda of the Alleyway | DIS, LOGOS, SHADOWS | `26b791c5-7384-4e31-a8f7-68a3e7fc91a7` | imported |
| B | Clyde Finn, Incantatore di Sodiofacile | DIS, SANCTUM, SHADOWS | `897a3ae1-87ff-47b0-9058-cb04f075a745` | imported |
| B | Katia Crowe, espionne de Beecanyon | DIS, LOGOS, SHADOWS | `222460f4-9b21-4087-ae86-7872896a6f9e` | imported |
| B | V. N. Kudo-egg of the Unhinged Mansion | BROBNAR, DIS, LOGOS | `abd95ef2-25ba-439f-9f03-b0553e8a6310` | imported |
| C | Juror Golightly | DIS, LOGOS, SANCTUM | `3ac2554c-c3ce-4ad4-8eaf-eb3bfeb149e3` | imported |
| C | Purportedly Bitter Macarius | BROBNAR, LOGOS, SHADOWS | `9d27c865-2602-43f9-b47d-1c40662979b4` | imported |
| C | Heartly, the Watcher of Traffic | BROBNAR, SANCTUM, UNTAMED | `fc057f1f-d93e-4764-979e-2b367caef4ef` | imported |
| C | Xzx. Z. Halfpalm | LOGOS, MARS, SHADOWS | `fd22c8c2-1625-4d39-bbfd-698bd1cb6c21` | imported |
| Z | Dr. B. Skinspider | BROBNAR, DIS, UNTAMED | `2299a0e8-085e-482b-8bef-e6ac0193e38b` | imported |
| Z | The Dreadful Arrowsmith of Giantpath | BROBNAR, DIS, LOGOS | `68cb8162-3d7f-48b2-a9a6-df90d3fbceff` | imported |
| Z | Naomi Smash, Musicista di Cenerebrutta | BROBNAR, LOGOS, UNTAMED | `cfe63398-60bc-4e0e-8fc2-724ae07fd874` | imported |

Rating: `POST /api/decks/{uuid}/rate` (AGENTS.md, REST API). The `all` ladder is `all-ladder.md`.
