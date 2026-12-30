# Phase 5 — UI, tests and verification

## UI integration delivered

- `CollectionIntelligenceDialog.java`: full-screen themed hub opened from Settings → Tools → `Collection intelligence` and from Nearby → Hunt → `Collection intelligence` (additive button in `HuntDialog`).
- Tabs: Overview, Species, Goals, Medals, Showcases, Storage. Horizontal scrollable tab strip; one vertical `ScrollView`; 48dp search fields; sentence-case labels; touch rows sized consistently with existing dialogs; selectable text; explicit empty/error/previous-snapshot states.
- Results are capped so large storages do not produce unbounded view trees (150 species, 120 search hits, 60 species-detail entries, 100 showcase entries per section, 50 cleanup groups, 12–15 per ranking/trait list, 30 costumed/background entries, 60 saved goals).
- `refresh()` re-renders all tabs on snapshot/account changes, but only lets `SessionStats.version()` ticks re-render the active Medals tab, preserving search field contents in other tabs. Header/status updates every tick.
- Lifecycle: `DialogLifecycle.bind` dismisses on pause/destroy and releases callbacks/child dialogs; a profile change dismisses the hub; saved goals persist via `CollectionStore`; collection snapshot is in-memory session state and shows a read-storage empty state after process restart.
- No transfer, evolve, power-up, trade, spend, upload or export action exists in the new dialog; privacy and staleness notices are on the Storage screen.
- `CollectionDialog.java` remains unchanged; existing tests and website strings remain intact.

## Commands and results

Environment used for Android-dependent commands (host default `ANDROID_HOME` pointed to nonexistent `D:\Android\Sdk`; actual SDK is `D:\Android` with platform `android-36` and build-tools installed under the folder name `android-16`):

```powershell
$env:ANDROID_HOME='D:\Android'
$env:ANDROID_SDK_ROOT='D:\Android'
$env:PGRAZOR_ANDROID_PLATFORM='android-36'
$env:PGRAZOR_BUILD_TOOLS='android-16'
```

### Targeted tests (executed from `D:\PGRazorAutomation\repo\pgrazor\test`)

```powershell
& D:\PGRazorAutomation\bin\python.cmd -B -m unittest -v test_collection_intelligence_java test_session_stats_history_java test_settings_search_java test_collection_dialog_java test_pokemon_dump_settings_java test_live_feed_java
```

Result: `Ran 17 tests in 123.556s` — `OK`. All four new Collection Intelligence/Medal asset tests passed; the 50,000-row stress test is part of `test_collection_intelligence_java`.

### Full Java compilation check

```powershell
& D:\PGRazorAutomation\bin\python.cmd -X utf8 C:\Windows\Temp\opencode\javac_check.py
```

Result: exit 0. All production Java under `pgrazor/src` compiled with `-encoding UTF-8 -source 8 -target 8` against `D:\Android\platforms\android-36\android.jar`; only obsolete `-source 8`/`-target 8` warnings and a deprecation note.

### `build.py --test-only`

```powershell
cd D:\PGRazorAutomation\repo
& D:\PGRazorAutomation\bin\python.cmd -B pgrazor\build.py --test-only
```

Result: passed Motion, RuntimeAbi, MapProjection, IdleWalk, AutoWalk, LocationState, CameraSteering, CameraHeadingState, ShundoPacing, VerifiedExport, DailyProgress, FeedSpots, UpdateRules, NestCatalog (68 GPX checks) suites.

### Full repository checks

```powershell
cd D:\PGRazorAutomation\repo
& D:\PGRazorAutomation\bin\python.cmd -B tools\check.py
```

Result: all generated-data schemas/audits passed (`Game 0.441.2: 6 outputs checked`, routes schema 15 classes/24 fields/18 methods, gift schema 36 codes/11 types, PvP data matches), all JVM test runners passed, and `Ran 236 tests in 288.896s` — `OK (skipped=2)`. The Node test checks (`camera-probe`, compiled Google sign-in/location, embedded agent, il2cpp survey, interaction agent/probe, location delivery/toggle, native camera metadata/sampler, native core/transport, scene probe, translated heartbeat and translated tests) all passed.

### Preview APK build

```powershell
cd D:\PGRazorAutomation\repo
& D:\PGRazorAutomation\bin\python.cmd -B pgrazor\build.py
```

- Attempt with `PGRAZOR_BUILD_TOOLS=36.0.0` failed at `d8.bat` (`FileNotFoundError`) because this host's SDK has its build-tools files under `D:\Android\build-tools\android-16` rather than a `36.0.0` folder. This was an environment path issue, not a source failure; the JDK compilation and `SavedPlacesValidationTest` had passed before that step.
- With `PGRAZOR_BUILD_TOOLS=android-16`, the full build succeeded: `Built: D:\PGRazorAutomation\repo\pgrazor\build\pgrazor-preview.apk`.
- APK inspection: 3,490,066 bytes, 1,090 entries, contains `classes.dex` and `assets/pgrazor/collection/medals.json`, SHA-256 `e9a1f548cf598fca9f052f60ae3f8a31a2519c142b1b90a9ea3f395791f83286`.
- The APK and development keystore/classes are under gitignored `pgrazor/build/` and were not committed.

### Website JavaScript checks

```powershell
cd D:\PGRazorAutomation\repo
node --check website\src\featureGuides.js
node -e "import('./website/src/featureGuides.js').then(m=>{console.log('guides',m.featureGuides.length); const g=m.featureGuides.find(x=>x.id==='collection-intelligence'); console.log(g && g.title, g && g.steps.length, g && g.notes.length); console.log('old string', m.featureGuides.some(x=>x.steps.some(s=>s.includes('Hunt status shows the saved window start in local time'))));})"
```

Result: `node --check` passed; `guides 40`, `Collection intelligence 8 3`, `old string true`. Playwright website specs were not run because `website/node_modules` is not installed and no dependencies were added.

### Git hygiene

- `git diff --check`: clean.
- No Gradle, no new dependencies, no APKs, keystores, build outputs, caches, logs, secrets or coordinates are included in the tracked changes.
- Committed sanitized reports and `REVIEW-FINDINGS.md` alongside source, assets, tests and docs.

## Not verified on device

- Installing and using the new APK on a phone; Collection Intelligence UI layout/theme/font-scale/UI-scaling, TalkBack/keyboard focus, back/scroll behavior, live storage scan against the current game, real candy/inContest/size availability, profile-change dismissal and activity recreation were not device-tested in this environment.
- The Bulbapedia-sourced medal thresholds are community-maintained, the page is tagged outdated, and the values were not independently confirmed against live game data.
