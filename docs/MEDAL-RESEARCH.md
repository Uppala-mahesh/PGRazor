# Platinum Medal Hunter — requirement research

## Source and freshness

- Primary source: Bulbapedia, [Medal (GO)](https://bulbapedia.bulbagarden.net/wiki/Medal_(GO)).
- Retrieved: 2026-12-29, through the MediaWiki API's raw wikitext output (the page's rendered HTML was not the source of truth).
- The page carries an **outdated** maintenance notice. The bundled catalog records that caveat in `sourceCaveat` and every medal records `evidenceLevel: "community-wiki-page-marked-outdated"`.
- Independent verification against live game data was not available in this environment. Thresholds below are therefore community-sourced and marked as such in the UI; exact in-game medal counts should be verified by the player.
- No medal totals, species lists, completion badges or requirements were fabricated or inferred where the source was silent. Where the page did not give a numeric value (for example, Ace Trainer's Platinum tier), the catalog stores `null`, shows `—`, and notes the missing value instead of guessing.

## Machine-readable catalog

`pgrazor/assets/collection/medals.json` (schema 1) is packaged into the APK as `assets/pgrazor/collection/medals.json` (rooted: `pgrazor/collection/medals.json`) and parsed by `MedalCatalog`.

Each medal records:

- `id`, `name`, `section`, `task`
- `requirement` (verbatim requirement summary from the source)
- `tiers` (Bronze, Silver, Gold, Platinum; `null` when the source omitted a number)
- `metric` (the readable field this build can map it to, or `unavailable` / `type_catch` / `pokedex_region`)
- `qualification`, `availableFields`
- `exactProgress`, `support` (`EXACT`, `PARTIAL`, `UNAVAILABLE`)
- `missingDependencies`, `confidence`, `evidenceLevel`, `evidence`, `notes`, `source`

## Catalog size and support split

- **72 medals** total: 54 under Standard medals, 18 under Type-specific medals.
- **4 EXACT** — measured only from verified lifetime PlayerStats values exposed by native `session_stats.cpp` and read through `SessionStatsHistory`/`SessionStats`:
  - Jogger (km): 10 / 100 / 1,000 / 10,000 — medium confidence (floating-point distance, rounded for display).
  - Collector (caught): 30 / 500 / 2,000 / 50,000 — high confidence.
  - Breeder (hatched): 10 / 100 / 500 / 2,500 — high confidence.
  - Backpacker (stops): 10 / 1,000 / 2,000 / 50,000 — medium confidence.
- **2 PARTIAL** — display current storage counts only, never lifetime progress or completion:
  - Tiny Pokémon Collector: storage XXS count (`storage_xxs`), tiers 5 / 25 / 100 / 500.
  - Jumbo Pokémon Collector: storage XXL count (`storage_xxl`), tiers 5 / 25 / 100 / 500.
  - Both explicitly state that the count is from the current storage snapshot, not lifetime catches, and that lifetime tiers cannot be verified from storage. Stale snapshots are labelled as previous. If no storage snapshot exists, the partial row says it is unavailable rather than showing zero.
- **66 UNAVAILABLE** — explicitly say why progress cannot be measured:
  - 18 Type-specific catch medals (`type_catch`): no per-type lifetime catch counter is exposed; storage cannot substitute.
  - 10 region Pokédex medals (`pokedex_region`: Kanto, Johto, Hoenn, Sinnoh, Unova, Kalos, Alola, Galar, Hisui, Paldea): current storage is not a Pokédex registration record.
  - 38 other medals, including Ace Trainer (source has no Platinum number), Scientist, Vivillon Collector (missing `ButterflyCollectorUpdatedRegion` / region-collection data), Showcase Star (only the current `inContest` flag is available, not lifetime wins), and other counters without readable game fields.

## Progress behaviour in the app

`MedalCatalog.progress(...)`:

- Uses `SessionStats.latest(...)` for EXACT medals. Before any lifetime session reading has been observed (or if a value is NaN), it shows "Exact lifetime reading not available yet — the game publishes session stats about once a minute." It never substitutes storage totals.
- Counts listed tiers reached and names the next tier from the medal's actual tier value, or says the top listed tier was reached. Negative readings from the game are displayed honestly rather than clamped.
- For PARTIAL medals, uses `CollectionData.xxsCount()` / `xxlCount()` from the current verified snapshot and always labels the number as a partial storage count. It never marks a tier as reached from storage data and never claims completion.
- For UNAVAILABLE medals, shows the first missing dependency and "Progress is not estimated." Detail view lists requirement, task, qualification, available fields, missing dependencies, confidence, evidence level, notes and source.
- Never computes a completion percentage across all medals, because 66 of 72 cannot be measured and any total would be invented.

## Verification

- `pgrazor/test/test_collection_intelligence_java.py` validates asset shape, unique ids, required fields, tier arity, support/field consistency (EXACT must have available fields, PARTIAL/UNAVAILABLE must have missing dependencies), source/caveat, counts, sections, exact/partial/type/region mappings, and absence of placeholders such as `?` in requirements.
- `CollectionIntelligenceTest.java` exercises the catalog parser with a synthetic fixture covering EXACT, PARTIAL, UNAVAILABLE, unknown metric, blank tier, missing readings, stale storage, fractional/grouped formatting, zero/negative readings, top tier, empty catalog and malformed JSON.
- No claim that the catalog matches the current game build is made: the community source is marked outdated, and the app tells the player to verify exact numbers in game.

## Automatic catch runs

In Collection intelligence → Medals, choose Collector, Pikachu Fan, a size medal or a type medal, then choose a tier. Review the worldwide travel and item use before starting. The run uses Smart Hunt and PoGoCoordinates with independent filters. Sign in to both PGRazor and PoGoCoordinates. Open Smart Hunt to stop it.

Collector waits for a fresh lifetime reading and stops at the selected threshold. Other catch medals lack a verified lifetime field. An optional count copied from the game reduces the catch target. Leaving it empty requests the entire tier in new catches. Only successful catches count toward that run. The app cannot verify medal credit, and the game may award the medal earlier. For medals without lifetime readings, the next tier review can prefill the profile’s saved count after confirmed catches. Check it against the game before starting. Medal and direct collection hunts retain up to 4,096 active encounter records. When full they retire expired entries or wait for room, preserving progress.

Ten regional medal screens can hunt species missing from storage. These use fixed species ranges (1–807 and 810–1008). A transferred Pokémon can still be registered in the Pokédex and some targets may be unavailable. Collection goals also offer hunts for Kanto shinies, missing Shundos and selected species.

Type targets come from [PoGoAPI Pokémon types](https://pogoapi.net/api/v1/pokemon_types.json). To refresh the lists, group rows by Pokémon ID and intersect the types across all listed forms, then include that ID in each matching medal's huntSpecies list. This omits ambiguous regional variants. Size comes from the feed. Missing and conflicting sizes are skipped before coordinate lookup. The hunt checks the encounter ID and species on arrival.

## Walking to a tier

Open Automation → Medals and choose a tier. Jogger uses lifetime kilometres, Backpacker uses lifetime PokéStop visits and Breeder uses lifetime hatches. Each run waits for a new game reading before enabling its actions and ends when the reported counter reaches the target. The game may update a minute after the action. No local step, arrival or egg assignment counts toward a tier.

- Jogger walks between loaded PokéStops at the current speed.
- Backpacker temporarily runs only the Autopilot spin lane. A cooldown or spin limit ends the run.
- Breeder uses the existing unlimited incubator and egg preference. Bring eggs. Stopping ends temporary incubation automation and leaves assigned eggs in their incubators.

Check progress and stop from Automation → Medals. A walk needs loaded stops and game readiness. Missing stats, a counter rollback, a profile change or manual movement interrupt it. The temporary controls do not change the saved Autopilot or incubation settings. Pre-existing auto-incubation continues after a run.
