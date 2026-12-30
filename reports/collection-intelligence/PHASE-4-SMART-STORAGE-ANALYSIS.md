# Phase 4 — Smart Storage Analysis

## Delivered

- **Storage tab** in `CollectionIntelligenceDialog` is strictly read-only: it has no transfer, evolve, power-up, trade or spend buttons, and states that nothing on the screen changes the account.
- **Privacy disclosure**: analysis stays on this device for the active account profile; nothing is uploaded or exported by this screen. The snapshot line shows staleness and status, and a previous snapshot is labelled before any observation is used.
- **Duplicates and cleanup considerations**:
  - `CollectionData.cleanupGroups()` groups duplicate species and chooses a keep candidate by verified quality score (IV sum, CP and tie-breaks).
  - Only unprotected duplicates are listed as "review candidates"; protected traits are never listed: shiny, perfect, XXL/XXS, costume, background, shadow, lucky, strong, favorite, deployed, currently in Showcase (`inContest`), meaningful Max state, and any entry with missing fields.
  - If all entries are protected there is no cleanup group. The list is capped for large storages and clearly labelled as considerations only, with a reminder to review in game.
- **Best IV per species**: `bestIvIndices()` picks the highest IV/CP specimen per species and sorts highest IV first.
- **Best shiny per species**: `bestShinyIndices()` picks the best shiny per species (verified shiny trait only) and sorts by IV/CP.
- **Rare combinations**: `rareLines()` counts verified trait combinations (Shiny + XXL, Shiny + costume, Shiny + background, Shiny + shadow, Perfect + shadow, Costume + background, Lucky + perfect) without inventing rarity scores.
- **Costume and background entries**: verified entries listed with a cap.
- **Evolution candidates — explicitly unavailable**: the snapshot provides verified family Candy / Candy XL balances where native fields supply them, but this build has no verified evolution graph or Candy-cost table (upstream's #145 adds native evolution eligibility in C++, not a Java graph). The UI says evolution candidates are unavailable rather than guessing species or costs. `candyFamilyLines()` lists per-species family Candy balances only when supplied, notes that Candy is shared across a family and not summed across entries, and notes that storage absence is not proof of a Pokédex gap (gaps live in Goals). Missing candy fields (`-1`) are omitted as unknown, not shown as zero.

## Verification

- `CollectionIntelligenceTest` covers duplicate protection (shiny/perfect/XXL/costume and incomplete rows kept out of review lists), best IV/shiny ranking, selected/rare trait counts, missing candy handling, costume/background indices and 50k stress sizing/performance.
- Full Java compilation and the full test suite are run via the commands in `PHASE-5-UI-TESTS-AND-VERIFICATION.md`; device-only behavior remains unverified.
