# Collection Intelligence — Self-review findings and resolutions

Scope: branch `feat/collection-intelligence` on fork `Uppala-mahesh/PGRazor`, based on latest fork `main` with the candy-balance export cherry-pick. This review covers Collection Intelligence, saved goals, Platinum Medal Hunter, Showcase Intelligence, Smart Storage Analysis, UI integration, tests and documentation. Device-only claims are listed separately at the end as unverified.

## Findings and resolutions

### 1. Medal asset would not have been packaged into the APK
- **Finding:** The existing build scripts copy a fixed set of preview assets; a new `pgrazor/assets/collection/medals.json` would compile locally but be missing from the APK, so `MedalCatalog.load(context)` would fail on device (even though JVM tests passed with a stub).
- **Resolution:** Added `collection_assets()` validation in `pgrazor/build.py` (exists, regular file, inside the assets directory) and included `medals.json` in preview APK asset staging in `pgrazor/build.py` and `pgrazor/nonroot.py`, plus the rooted asset map in `pgrazor/rooted.py`. The asset path is documented in `docs/ARCHITECTURE.md`.

### 2. UI compile error in goal deletion
- **Finding:** `CollectionIntelligenceDialog.confirmDelete` called `isShowing()`/`dismiss()` on the `DialogInterface` lambda parameter, which does not expose those methods; full `javac` compilation failed.
- **Resolution:** Removed the unnecessary dismiss call (AlertDialog buttons dismiss automatically) and re-ran full Java compilation successfully with `-source 8 -target 8` against `android.jar`.

### 3. Session-stats tick could clear an active search
- **Finding:** The dialog refreshes once per second. `SessionStats.version()` changes about once a minute while session stats are sampled. Rebuilding the whole tab on that version change would wipe the user's Species or Showcases search text/field while they were typing or reading results.
- **Resolution:** `refresh()` re-renders on snapshot, stale-flag or account-status changes for all tabs, but lets `SessionStats.version()` changes trigger re-rendering only when the Medals tab is active. The header still updates every tick. This preserves searches in other tabs while medal counters stay current.

### 4. Fractional distance formatting lacked thousands grouping
- **Finding:** An early `MedalCatalog.format` used `%.2f`, so a reading such as 1234.5 km would render as `1234.5` while integer tiers rendered `1,000`. The Java test caught the mismatch.
- **Resolution:** Changed to `%,.2f` and trimmed trailing fractional zeros; added assertions for grouped fractional and integer amounts and for NaN (`—`).

### 5. Unavailable medal detail omitted source notes
- **Finding:** Unavailable detail text included the missing dependency and qualification but not the catalog's notes (for example Ace Trainer's note that the source gives no numeric Platinum value).
- **Resolution:** Included notes in the unavailable progress detail and covered it in the Java parser/progress test.

### 6. Medal data could be mistaken for current or complete
- **Finding:** The Bulbapedia Medal (GO) page is tagged outdated, and only 6 of 72 medals have any readable progress; presenting a completion percentage or filling unknown tiers would fabricate data.
- **Resolution:** Catalog records `sourceCaveat` and per-medal evidence level, confidence, support and missing dependencies. The UI shows the caveat, exact/partial/unavailable counts, requirement and evidence for every medal, never computes aggregate completion, shows `—` for blank tiers, displays "not available yet" before session-stats readings, labels partial XXS/XXL counts as current storage only (never tier reached/completion), and shows missing dependencies with "Progress is not estimated." Asset tests enforce consistency (EXACT has available fields; PARTIAL/UNAVAILABLE have missing dependencies; support counts and sections fixed; Ace Trainer's null tier retained). `MEDAL-RESEARCH.md` documents the source and limits.

### 7. Partial/missing storage states could look like zero
- **Finding:** Reading counts from storage when no snapshot exists or when a snapshot is previous would mislead players about Tiny/Jumbo progress and other snapshot-based screens.
- **Resolution:** `MedalCatalog.progress` reports partial storage as unavailable when `data == null` and marks stale snapshots as previous; `CollectionData.stale` is driven by real scan state from `PokemonDumpSettings.collection()` (active scan, failed scan or previous snapshot). Goals/proposals and the UI label previous snapshots and block stale prefill/goal creation where confirmation matters. Tests cover missing and stale states.

### 8. Smart Hunt prefill compatibility and preservation
- **Finding:** Applying goal prefilters could silently drop a player's existing Smart Hunt rules or create contradictory combinations; it could also save changes before confirmation, or claim support for rules Smart Hunt does not have (regional forms, XXL).
- **Resolution:** `CollectionGoals.mergePrefill` preserves existing non-conflicting rules and resolves known conflicts (PERFECT clears ZERO; MISSING clears UPGRADE; UPGRADE clears MISSING/ZERO). `proposal` supports only mappings Smart Hunt can express (Kanto shiny, missing shundos, costume variants, selected species missing from storage) and explicitly marks regional/alternate forms and XXL species unsupported; stale/no snapshot and all-complete cases are unsupported. `HuntDialog` prefill state is held in memory and saved only on Start; Cancel/Close leaves the saved hunt unchanged. Review text tells the player prefills apply to Nearby filtering only and Smart Hunt does not catch, walk or teleport. Tests cover merge conflicts, all supported/unsupported proposals, stale/null data and target caps.

### 9. Cleanup suggestions could flag protected or under-verified entries
- **Finding:** A duplicate list that ignores special traits or rows with missing fields could suggest transferring valuable or incompletely read Pokémon.
- **Resolution:** `CollectionData.cleanupGroups` protects any entry with missing fields and any verified special trait (shiny, perfect, XXL/XXS, costume, background, shadow, lucky, strong, favorite, deployed, in Showcase, meaningful Max state). It only lists unprotected duplicates as review considerations after picking a keep candidate; it never offers a transfer action. Tests construct shiny/perfect/XXL/costume/incomplete duplicates and assert none leak into review lists.

### 10. Evolution analysis has no verified data source
- **Finding:** Candy balances are available, but a Java candy-cost/evolution graph is not present in this fork (upstream #145 adds native evolution eligibility in C++, not Java data). Listing "can evolve" species or costs would be invented.
- **Resolution:** Storage analysis keeps evolution candidates explicitly "Unavailable from verified data" and explains why; it only shows family Candy/Candy XL balances actually supplied by the dump, with the shared-family caveat and no summing across entries. Missing candy fields (`-1`) are omitted as unknown rather than displayed as zero. Goals cover collection gaps without equating storage absence to Pokédex registration.

### 11. Showcase screen could imply eligibility or scoring
- **Finding:** Storage exposes current `inContest` and size/CP/IV fields, not upcoming showcase eligibility, category, or scoring rules.
- **Resolution:** Showcases tab includes verified fields only, explicitly labels future eligibility as unknown, never scores or predicts entry, and never takes action. `inContest` is presented only as "currently entered."

### 12. Privacy and account isolation
- **Finding:** Collection and goal data is account-specific; analysis should stay local and not leak into exports or another profile.
- **Resolution:** Goals are stored per profile via `AccountProfiles.preferences(app, "pgrazor-collection")`; `CollectionStore` reads/writes only that profile store. `PokemonDumpSettings.collection()` returns null when the snapshot owner differs from the current profile; the dialog polls the current profile and dismisses itself when the account changes. UI has explicit privacy disclosures and no upload/export path (existing export paths were left unchanged). Storage analysis is read-only.

### 13. Input robustness and persistence corruption
- **Finding:** Corrupt or hand-edited saved goal strings or malformed catalog JSON should not crash collection screens.
- **Resolution:** `CollectionGoals.parse` skips malformed/unknown lines, validates species ids and caps targets; `CollectionStore` catches preference/runtime failures; `MedalCatalog` reports catalog load errors as an explicit unavailable state; UI validates goal type/targets and stale snapshot before saving and limits saved goals to 60. Tests cover malformed goal lines, bad target ids, empty catalog, invalid JSON and empty goals.

### 14. UI conventions, accessibility and lifecycle
- **Finding:** New screens must follow existing theme/density/compact conventions, work with dark/light, large text/UI scaling, keyboard/back/scroll, empty states, activity recreation and profile changes, and avoid blocking work on large storages.
- **Resolution:** `CollectionIntelligenceDialog` uses `Theme.wrap`, `Theme.fullScreen`, `MapTheme.style`/`styleButtons`, `SettingsUi` text/card/field helpers, sentence-case labels and 44–48dp touch rows. Tabs sit in a horizontal scroll container; content is in one vertical `ScrollView`; search fields have 48dp height; text is selectable; child dialogs are tracked and dismissed with the parent. `DialogLifecycle.bind` dismisses on pause/destroy and removes callbacks/child dialogs; profile changes dismiss the dialog. Empty states (no snapshot, no goals, empty storage, no matches, no medals data, no shiny, no rare combos, no candy) are explicit. Long lists are capped (species 150, search hits 120, species detail 60, showcase sections 100 each, cleanup 50, rankings/traits 12–15/30, goals 60) and analysis runs on the already-completed snapshot, not on the UI thread; the 50,000-row JVM stress test completes under the test's 15-second ceiling. Saved goals persist across activity recreation; the storage snapshot is session state and safely shows "read storage" after process recreation, with stale/missing labels.
- **Device caveat:** Actual TalkBack/keyboard focus order, real-device large font/UI-scale layout, theme appearance, scroll feel on device, recreation behavior and on-device performance were not verified on a phone in this environment (see below).

### 15. Existing tested CollectionDialog and HuntDialog contracts
- **Finding:** The existing `CollectionDialog` has layout/behaviour tests and `HuntDialog`/live-feed tests assert exact source strings and semantics; changing them could break existing features.
- **Resolution:** `CollectionDialog.java` was not modified. Collection Intelligence is a separate hub/dialog with entry points in Settings → Tools and Hunt → Collection; `SettingsSearch` describes the new tool. `HuntDialog` changes are additive (prefill constructor and button) while preserving all tested strings and Start/Cancel semantics. Test runners that compile the new model were updated (`test_pokemon_dump_settings_java.py`, `test_collection_dialog_java.py`).

### 16. Documentation coverage and constraints
- **Finding:** Players and maintainers need accurate guidance without overstating capabilities, and existing website guide tests assert specific old text.
- **Resolution:** Updated `CHANGELOG.md`, `README.md`, `docs/ARCHITECTURE.md`, `design.md`, and added a `collection-intelligence` guide to `website/src/featureGuides.js` while leaving asserted existing guide text intact (`node --check` and dynamic import verified 40 guides, 8 steps, 3 notes). Added `MEDAL-RESEARCH.md`, per-phase reports and checkpoint JSON under `reports/collection-intelligence/`. No website dependencies were installed; Playwright website tests were not run because `website/node_modules` is absent. No Gradle or new dependencies were added; no APKs, logs, secrets or coordinates are committed.

## Verification summary

- Environment override used because the host default `ANDROID_HOME` points at a non-existent `D:\Android\Sdk` and this SDK's build-tools files live under `D:\Android\build-tools\android-16`: `ANDROID_HOME=D:\Android`, `ANDROID_SDK_ROOT=D:\Android`, `PGRAZOR_ANDROID_PLATFORM=android-36`, `PGRAZOR_BUILD_TOOLS=android-16`.
- Java compilation: all `pgrazor/src/**/*.java` compiled cleanly with `javac -encoding UTF-8 -source 8 -target 8` against `D:\Android\platforms\android-36\android.jar` (exit 0, only obsolete `-source 8`/`-target 8` and deprecation warnings).
- Targeted tests: `python -B -m unittest -v test_collection_intelligence_java test_session_stats_history_java test_settings_search_java test_collection_dialog_java test_pokemon_dump_settings_java test_live_feed_java` from `pgrazor\test` — `Ran 17 tests in 123.556s`, `OK`. This includes the four new Collection Intelligence/Medal asset tests and the 50k stress test.
- `pgrazor/build.py --test-only`: all pure-JVM suites passed.
- Full verification: `python -B tools\check.py` from the repo root — all schema/audit checks passed and `Ran 236 tests in 288.896s`, `OK (skipped=2)`; all Node test checks passed. The earlier full run without the SDK override failed only `test_log_export_java.test_bundle` because the misconfigured SDK path yielded no `org.json` sources; that was an environment issue, not code.
- Preview APK: `python -B pgrazor\build.py` with the override above built `pgrazor\build\pgrazor-preview.apk` (first attempt with nonexistent `PGRAZOR_BUILD_TOOLS=36.0.0` stopped at missing `d8.bat`; using this host's actual build-tools folder `android-16` succeeded). APK inspection confirmed 3,490,066 bytes, 1,090 zip entries, `classes.dex`, and `assets/pgrazor/collection/medals.json` present; SHA-256 `e9a1f548cf598fca9f052f60ae3f8a31a2519c142b1b90a9ea3f395791f83286`. The APK and keystore are in gitignored build output and were not committed.
- Website JS: `node --check website\src\featureGuides.js` passed; dynamic import reported 40 guides, the collection guide has 8 steps/3 notes, and the old asserted window-start sentence is still present. Playwright specs were not run because `website/node_modules` is absent.
- `git diff --check`: clean. Commands and detailed results are also recorded in `reports/collection-intelligence/PHASE-5-UI-TESTS-AND-VERIFICATION.md`.

## Device-only claims (unverified)

The following are **not verified** in this work and must be treated as unverified until tested on a device:

- Installing a new APK containing Collection Intelligence and opening it from Settings → Tools or Feeds > Nearby → Hunt → Collection intelligence.
- Visual layout under dark/light themes, compact screens, large text/UI scaling, landscape/portrait, and horizontal tab scrolling on a real display.
- Keyboard/TalkBack focus order, back-button behavior, dialog window insets/system bars, and scroll performance/feel.
- Live Android storage scan populating CollectionData/medals/goals/showcases correctly against the current game version, including native candy fields and `inContest`/size availability in that build.
- Activity recreation/rotation behavior on device and profile-switch dismissal with the real app account UI.
- Actual Smart Hunt opening with prefilled rules and Cancel preserving saved hunt on device.
- Real-store/Play/website/browser rendering; website Playwright tests were not run (no `node_modules`).
- The outdated community medal thresholds against the live game; the app labels them as community-sourced and asks players to verify in game.
