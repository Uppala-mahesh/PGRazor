# Phase 1 — Collection overview, search and saved goals

## Delivered

- **Verified snapshot model** (`CollectionData.java`): builds a read-only summary from `PokemonDump.Entry` rows already returned by the existing native `pokemon-dump` stream. No new native call, no storage export and no mutation of the existing `Hunt.Inventory` path.
  - Counts and health/trait lines: total stored, species count, shiny, perfect, XXL/XXS, costume, background, shadow, lucky, in-Showcase (`inContest`), strong, favorite, deployed, best IV, and rows with missing fields.
  - Per-species aggregation: counts, best IV/CP, shiny/perfect/shundo/XXL/XXS/costume/alternate-form flags, forms and costumes.
  - Species/nickname/#dex/#entry search (`filterEntryIndices`), species entry lookup, entry detail formatting (`describeEntry`), compact lines (`shortLine`).
  - Missing fields stay unknown; incomplete rows are counted and protected from cleanup suggestions.
  - `stale` is set by `PokemonDumpSettings.collection()` from the real scan state (active scan, failed scan, or previous snapshot), and goal/progress text labels previous snapshots.
- **Collection scan wiring** (`PokemonDumpSettings.java`): accumulating full `PokemonDump.Entry` rows while reading storage; parses with existing species names; builds `CollectionData` on completion; resets on owner change and invalidates on failure; returns `null` for another account profile; export path unchanged.
- **Saved goals** (`CollectionGoals.java`, `CollectionStore.java`):
  - Goal types: Kanto shiny (species 1–151), Missing shundos (owned species without a shiny 15/15/15), regional/alternate forms, XXL species, costume variants, selected species.
  - Goals store fixed target species and a timestamp per account profile in `AccountProfiles.preferences(app, "pgrazor-collection")` under key `collectionGoalsV1`; never shared between profiles.
  - Progress evaluates against the latest snapshot after every storage scan; missing, stale and no-snapshot states are explicit. Regional-form evaluation notes that not every form is asserted to be regional. Missing shundos goal creation from a stale snapshot is blocked in the UI.
  - Encode/parse survives malformed or bad lines without crashing; target lists are bounded (up to 2,000 targets, species ids 1–10,000).
  - Saved goals can be reviewed before use and deleted with confirmation; limit 60 goals in the UI.
- **Smart Hunt prefill handoff**:
  - `CollectionGoals.proposal(...)` builds a compatible rule/target proposal from the goal and existing `Control.nearbyHunt` rules, preserving existing non-conflicting rules and clearing only verified conflicts (for example, PERFECT clears ZERO; MISSING clears UPGRADE).
  - Supported mappings: Kanto shiny → SHINY on missing shiny Kanto species; Missing shundos → SHINY + PERFECT on targets without one; Costume variants → COSTUME on targets missing a costume; Selected species → MISSING on targets absent from storage.
  - Regional/alternate forms and XXL species are explicitly unsupported for prefilling because Smart Hunt has no form/XXL rule; the review dialog says so and does not open Smart Hunt.
  - Review dialog shows goal, notes, prefilter mask and target preview; "Cancel leaves saved Smart Hunt unchanged"; "Apply"/"Start" wording follows whether rules already exist. A previous snapshot or missing snapshot blocks prefilling.
  - `HuntDialog` gained a prefill constructor; prefills are held only in the dialog and are saved only when the user presses Start. Closing/canceling leaves saved targets/rules unchanged. The existing `CollectionDialog` layout and behaviour were not modified.

## Honest limits

- No automatic transfers, evolutions, power-ups or spending anywhere.
- Storage absence is not treated as a Pokédex gap; regional-form classification is not invented for unrelated forms.
- Existing Smart Hunt behavior (Nearby-only filtering; it does not catch, walk or teleport) is stated in the review text.
- No new native storage fields were added beyond the existing verified dump; missing fields remain missing.

## Verification

- `CollectionIntelligenceTest.java`: overview counts/traits, search and species lookup, missing-field protection, goal evaluation for all six types, stale/no-data handling, encode/parse, target normalization, prefill merge and proposals for supported and unsupported goals.
- `test_collection_intelligence_java.py` runs the Java test on the JVM with Android JSON stubs.
- Existing `test_pokemon_dump_settings_java.py`, `test_collection_dialog_java.py` and `test_live_feed_java.py` source checks pass (the existing `CollectionDialog` source was unchanged).
