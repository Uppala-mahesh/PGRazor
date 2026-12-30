# Phase 2 — Platinum Medal Hunter

## Delivered

- **Machine-readable catalog**: `pgrazor/assets/collection/medals.json`, schema 1, 72 medals (54 Standard, 18 Type-specific). See `MEDAL-RESEARCH.md` for source, fetch date, outdated notice and the full evidence breakdown.
- **Catalog parser and progress** (`MedalCatalog.java`): loads through `PgAssets.open(context, "pgrazor/collection/medals.json")`, also exposes `parse(String)` for tests. Parses source, fetch date, caveat, sections and each medal's requirement, tiers, metric, qualification, available fields, support, missing dependencies, confidence, evidence level, evidence, notes and source. Handles null/blank tiers as `—`.
- **Honest progress states**:
  - 4 EXACT medals (Jogger, Collector, Breeder, Backpacker) use the latest verified lifetime PlayerStats values read by `SessionStatsHistory.latest(...)`/`latestAt()` via `SessionStats`. Before a session-stats reading exists (or for NaN), the UI says the reading is not available yet and never substitutes storage data. Values are shown with grouped formatting; fraction distances use up to two decimals. Reached tiers and the next tier's actual threshold are shown, or that the top listed tier was reached. Negative game readings are displayed as reported, not clamped.
  - 2 PARTIAL medals (Tiny Pokémon Collector, Jumbo Pokémon Collector) show only the current storage XXS/XXL count from `CollectionData`, labelled as a partial storage count, never as lifetime progress, tier reached or completion. Stale snapshots are labelled previous; no snapshot shows "unavailable" rather than zero.
  - 66 UNAVAILABLE medals state their missing dependency first (for example, per-type lifetime counters, Pokédex registration counts, `ButterflyCollectorUpdatedRegion`, lifetime Showcase wins) and "Progress is not estimated." Detail view includes all evidence fields and source. No aggregate completion percentage is calculated from incomplete data.
- **Medals tab** in `CollectionIntelligenceDialog`: catalog load failure shows an honest error state; source/fetch/outdated caveat and support counts are always visible; "Progress available" lists measurable medals; every section lists all remaining medals with unavailable reason; tapping any medal opens full requirement evidence. Session-stats updates re-render only the Medals tab, so active searches in other tabs are not cleared.
- **Existing data-path additions**: `SessionStatsHistory.latest(int)` and `latestAt()`, and package-level `SessionStats.latest(int)`/`latestAt()`, with no change to existing history/follow behaviour.

## Honest limits

- The community wiki page is tagged outdated; thresholds are community-sourced and labelled with that evidence level. Exact in-game values are not device-verified here.
- No medal completion badges or total completion estimate are produced when 66 of 72 medals cannot be measured.

## Verification

- Python asset tests in `test_collection_intelligence_java.py` validate catalog shape, required fields, unique ids, support consistency, counts, sections, exact/partial mappings, representative tiers, region/type medals and the outdated caveat.
- Java `CollectionIntelligenceTest.medalsParseAndProgress` validates parser edge cases (unknown metric, null tier, empty catalog, invalid JSON) and progress states (missing reading, zero, negative, bronze/silver/top, fractional km, NaN formatting, partial with/without/stale storage, unavailable detail).
- `SessionStatsHistoryJavaTests.test_rolling_changes` continues to pass with the added getters.
