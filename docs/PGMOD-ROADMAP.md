# PGMod feature review and PGRazor roadmap

This review covers the supplied PGMod V 0.401.0 APK and the PGRazor fork starting at `c9f74879`. JADX recovered the Java layer. The APK also contains ARM64 libraries. Names and messages in a native library are evidence to investigate, not proof that an action works on a particular game build. No PGMod binary, code, feed credential or dataset is included in this change.

Reference SHA-256 `6d73f099217bcf6e2ae45e92000ebc1802bd010a6cd5892a5a65c34ff1d2b4cf`. The inventory below groups visible Java controls, classes and settings by user task. It cannot enumerate behavior hidden inside native components. An existing PGRazor entry point indicates related code, not verified feature parity.

## Baseline on feat/pgmod-feature-pass

- `bd9b5aed` adds the Kecleon flow below. Start from this branch for the additional changes. The older Kecleon branch alone does not contain the new run policy.
- **Smart Hunt** now offers Checks and Confirmed catches under Travel for this run. For example, set 40 checks and 2 catches to finish at whichever limit arrives first. A final qualifying encounter may still finish its throw. A miss consumes no catch credit. Blank or zero disables that limit. Each field accepts 0–4096, matching the existing encounter memory bound. These controls apply to automatic Smart Hunt, not monitoring or the separate Kecleon screen.
- **Apply** retains session totals. Stop discards both limits and visit history. A separate saved catch or Stardust goal tracks a longer time window and never stops a run. Limits are temporary run arguments, not global settings or account backup data.
- **Travel** filters by range, expiry, walking time and cooldown, then prefers the fewest prior visits and nearest distance. Only an empty arrival timeout can reopen a visit. At least two minutes must pass, longer than the one-minute feed lifetime. A current candidate must still pass all checks. Maximum three visits per key per run. Explicit skips and issued encounter requests do not schedule another visit. A stop key includes its sighting expiry. Wild pins use species and rounded position, so another spawn at exactly that pin can be suppressed during the same run.
- **Code boundary** — `HuntRun` holds counters and bounded visit state. `SmartHunt` owns the clock, candidates, session checks, movement and correlated encounter results. `HuntDialog` collects input. No new network client, account access, native binding or background service is required.

## 1. Kecleon first

**What the APK shows.** KecleonFeed, KecleonHost, KecleonQueue, KecleonHistory and KecleonRetryPolicy separate discovery, movement, remembered outcomes and retries. The host handles target requests, movement and stop resolution. The native Kecleon library is separate from the host. Java decompilation alone cannot establish how the game releases the Pokémon.

**What this branch adds.** Open Automation → Kecleon. Choose Stay here, Walk, Teleport or mixed travel. Automatic catches require the existing Discord sign-in. LivePokeMap sign-in enables stop discovery. Travel sends map coordinates to Nearby providers. The hunt uses current reports within 2 km of the start, skips stops that cannot be reached before expiry, checks cooldown, previews travel and keeps a per-run list of visits. Mixed mode walks up to 300 m. No separate alerts or custom feed setup.

**What still requires the player.** Open the stop, tap Kecleon until it comes off and return to the map. The hunt waits up to 45 seconds, bounded by the report expiry. If the game loads a valid Kecleon encounter within 80 m, the existing catch flow checks the species and response before throwing. Items may be spent. An expired or empty stop advances to the next candidate. Tap the status to skip or stop. A stop report alone cannot establish a catch.

**Completion gate for hands-free detachment.** Verify the game version in the repository first. The reviewed fork targets 0.441.2 (2026121002). The supplied utility APK does not include the matching game metadata. Obtain a matching, authorized game build and device observations for an occupied stop and an empty one. Establish which supported game event identifies a Kecleon on the selected stop and which action releases it. Confirm that the state transition is distinguishable from an ordinary spin, Rocket interaction, unrelated spawn or map refresh. Keep the action disabled on unsupported builds. Do not guess a tap count or screen coordinates.

### Next Kecleon changes in order

1. **Recognize attachment and release.** Correlate the selected stop ID with the observed state. Advance when the game confirms release. If the state is ambiguous, time out without spinning. Verify on normal, lured and Rocket stops, two adjacent stops and a report that disappears while travelling.
2. **Exercise the retry policy on device.** Offline tests cover the delay and cap. Check airplane mode, a stalled map, duplicate providers and changes in stop ID or reported expiry. A refreshed expiry may otherwise appear to be a new sighting.
3. **Remember outcomes per profile.** Store only a short-lived stop identity, report expiry, last outcome and attempt count. Expire the record with the sighting. A new sighting at the same stop must be eligible. Do not resume travel or spending on process restart.
4. **Show the reason for each skip.** Separate expired, cooldown, no spawn, wrong species, skipped by player and confirmed catch. Keep the movable overlay short. Show details only on demand.
5. **Verify end to end.** Record a test with two different stops, one missing target and one successful catch. Confirm the hunt stays idle after Stop, profile switch, manual movement or loss of game readiness. Verify the normal Smart Hunt preset survives.

## 2. Other high-value work

These are candidates for small independent changes. Recheck upstream and open PRs before implementing each one.

| Priority | Evidence from PGMod | PGRazor implementation opportunity | Acceptance test |
|---|---|---|---|
| High | HuntingPriority, HuntingBackoff | Shared retry and distance ranking is in place. Next compare expiry slack for equally reachable candidates and test mixed-provider duplicates. | A nearer expired spawn never wins. A repeated failure cannot starve a new reachable target. |
| High | NativeRecoveryPlan, NativeExitReport | In Control and RootDiagnostics, explain readiness failures by stage. Show the last healthy update and an action the player can take. | Distinguish sign-in pending, game map loading, stale connection and paused app. Recovery never starts spending items. |
| High | HuntingProgress, PresetStore | Run limits are implemented. Add named presets per profile and preserve the current goal window. | Switching presets never starts movement. Duplicate events count once. A failed catch advances only the checked count. |
| High | LogPrivacy, SessionLogFiles | Extend the privacy approach in RaidRunLog to LogExport. Add a preview of the fields included in support exports. | Fixtures with credentials, coordinates, profile names and malformed lines leave no sensitive values in the export. |
| Medium | RaidTargetPlan, RaidEventPolicy, RaidLimitsDialog | Add ordered boss targets and per-boss limits to AutoRaidPreferences, preserving existing pass restrictions. Distinguish participation from confirmed catches. | A failed lobby does not advance a catch goal. The session stops at the pass ceiling even if a target remains. |
| Medium | RaidLobbyCache, RaidPending | Show how fresh a lobby observation is and recheck before an action. Key observations by gym and raid window. | A replacement raid at the same gym inherits no previous lobby state. Expired observations cannot authorize a pass. |
| Medium | StampStops and the bundled stamp groups | Keep PGRazor’s GPX format. Add overlap detection, missing-stop checks, route revision previews and progress migration to RallyLibrary and StampRallyStore. | Reordering a route preserves confirmed stops. A damaged update keeps the last valid route. No player URL or token required. |
| Medium | TravelClock, RaidTime, WorldTimeActivity | Use TimeZoneLookup to show destination-local time and time left for events next to travel controls. | Test midnight, daylight saving changes, the date line and missing timezone data. |
| Later | RocketTypes, RocketFeed, RaidBossCatalog and variant labels | Audit filters for species, forms and costumes across RocketLineups, RaidLineup and Smart Hunt. Preserve unknown values explicitly. | A missing form never satisfies a form-specific rule. Simple species filters continue working. |

## 3. What to reuse

- Reuse NearbyFeeds, NearbyController and NearbyCombiner for shared reports, expiry and stop identity. Do not start a parallel polling loop.
- Reuse MotionEngine route ownership and Cooldown for movement. The hunt may stop only its own walk.
- Use the existing catch controller and confirmed outcomes. Feed reports are planning inputs.
- Preserve the fork’s GPX catalogs. The reference APK contains nine stamp groups with 779 point entries, which does not establish current event validity or distribution rights.
- Keep per-profile choices, automation ownership and backup validation consistent. Check what is already upstream before expanding a PR.

## 4. Verification and delivery

Start with the offline SmartHuntTest, NearbyTest and HuntTest fixtures driven by test_live_feed_java.py. Run the Settings search tests and python -B tools/check.py. Compile Android Java and DEX. Test a fresh install and an update on the supported device build. Keep offline test results separate from live gameplay results.

For upstream review, isolate Kecleon from unrelated raid, logging and route changes. Document the dependency on Smart Hunt and the manual step until the game interaction is verified.

## 5. Remaining APK feature families

Each row is a separate review candidate. Start with a source audit and skip changes already covered upstream. The right column is a proposed improvement and a test for it. It does not claim that the reference APK performs that behavior.

| Reference evidence | Current fork entry points | Next deliverable and acceptance check |
|---|---|---|
| HuntingTargets, HuntingNames, HuntRules, hunting.radiusKm | Hunt, PokemonSpeciesDialog, NearbyController | Add saved inclusions and exclusions with a preview of eligible targets. Limit the radius to available feed coverage. Unknown form data must never count as a specific form. |
| WildScannerHost, enh.scanner.filters, enh.scanner.shinyMap | ShinyScanner, ShinyScanPreferences, ShundoSpeciesFilter | Reuse collection snapshots to exclude owned shiny perfect species. Require a fresh complete inventory. Check account change, missing IVs and a newly confirmed capture. |
| EventSettings, event.species, event.hundo, event.shiny | SmartCatchPreferences, Hunt, CollectionGoals | Preview a temporary event filter against current targets. Ending the event must restore the original filter even across midnight. |
| ThrowQuality, BerryOptions, hunting.berriesOrder, raid.berriesOrder | SmartCatchSettings, RaidCatches, CatchOutcomeController | Inspect the actual catch path for each mode. Offer ordered berry fallback only where inventory and applied berry are known. Test exhausted stock, an existing berry and a raid override. |
| FarmerPanel, FarmerActionOverlay, ItemLimitDraft | VgpController, VgpTriggerPreferences, SessionStatsCard | Show the reason for blocked catches or spins and preview bag limits. Never discard items while previewing. Test no balls, full storage and a manual pause. |
| farm.incubationLimit, farm.eggs.*, farm.longEggs | Control.autoIncubate, Control.incubatorAllowed | Verify available incubator types before exposing per-type quotas. Default to preserving paid incubators. Test a stale inventory and a hatch during selection. |
| enh.keepPvp, enh.keepSpecies, enh.evolveBeforeTransfer | TransferKeepDialog, BatchEvolutionSettings, PokemonDumpSettings | Add a read-only reasons list for kept and eligible Pokémon. Incomplete data must block destructive actions. Verify favourites, buddy, defenders and conflicting filters. |
| enh.autoOpenGifts, enh.autoSendGifts, enh.feedBuddy, enh.autoRewards | GiftBatchSettings, BuddyEmotionSettings, ResearchSettings, EzDailies | Surface confirmed successes, daily caps and unavailable actions separately. Trace actual readiness for each action. Control.buddyAllowed currently returns false, so do not infer support from the settings UI. |
| RocketTypes, RocketCareOrder, RocketFeed | AutoRocketPreferences, RocketLineups, RocketCatches | Review type priorities and healing order. A changed lineup must invalidate the pending choice. Verify unavailable medicine and no remaining team. |
| RaidLocations, RaidLocalSearch, RaidSearchRecovery, RaidSources | AutoRaidPreferences, HotRaidsDialog, RaidLineup | Add saved search areas and bounded empty-result backoff around existing providers. Distinguish boss schedules from live gym positions. Never add a player feed URL or token. |
| RaidActionHistory, RaidProgress, RaidCounterNotice | RaidRunLog, RaidCatches, AutoRaid | Separate joined, won, caught and unknown outcomes by raid. Replay duplicate and out-of-order results and preserve pass restrictions. |
| PgtoolsMaxBattles, max.mpBudget, max.mpTrip, max.lobbyWait | AutoMaxPreferences, AutoMax | Tier, boss, distance, minimum players and battle count already exist. Check for verified particle balance and cost before enforcing a spend limit. Missing cost must block a budgeted start. |
| Rotation, AccountPillView, rotation.byTime, rotation.byCatches | AccountProfiles, AccountSwitcher, MultiAccount | Show current profile and queue position. Consider time and catch budgets only after reliable per-profile outcomes. A profile change must cancel pending work and carry over no targets. |
| SettingsBackup, PresetStore | SettingsBackupRules, BackupReview, AccountProfileStore | Add a schema for named presets after the single-profile flow works. Reject malformed or oversized imports atomically. Never restore a running flag or authentication state. |
| ModeUi, FarmerActionOverlay, HuntingActionOverlay, MaxActionOverlay | QuickMenu, OverlayDrag, OverlayPositions, AutomationPanel | Keep the current visual design. Test small screens, large fonts, rotation, dragging versus tapping and resetting an off-screen overlay. Always retain Stop. |
| IdleWatch, ProximityScreen, engine.lightGraphics | RuntimeHealth, SessionStats, OverlayLayerState | Measure background work before adding a low-power mode. Compare idle wakeups and frame times on the same device. Never hide readiness loss or keep an action running without feedback. |
| PokemonCatalog, ItemCatalog, ItemArtwork, assets/pokemon/forms.tsv | PokemonCategories, PokemonTypes, LiveFeedIcons, PogoApiStats | Audit missing species and form labels using approved data. Verify offline fallback labels and bounded image caching. Do not bundle artwork from the APK. |

## 6. Work order for the next contributor

1. **Runtime reliability first.** Reproduce the previously reported loaded game with readiness off. Trace RuntimeHealth, Control.automationReady and the visible wait text through login, reconnect, map load, background and profile change. Capture sanitized state changes. Never force readiness true. Include a regression fixture for the observed failure before changing recovery.
2. **Finish hunt usability.** Add named presets with a live summary, then the exclusion preview. Loading a preset only fills the form. Require an explicit start for movement and item use. Preserve ordinary Nearby browsing and Kecleon isolation.
3. **Build independent automation changes.** Take raids, Max, Rocket, farming and catch rules one at a time. Confirm the event source and budget semantics before changing an action. Keep native-dependent work blocked until supported observations exist.
4. **Finish catalogs and presentation.** Verify GPX updates, destination clocks, icons and overlay controls on small and large devices. Keep nest data admin-supplied. The local release catalog check reported zero nest reports. A working parser is not live coverage.
5. **Keep unrelated requests separate.** Party Play discovery, Showcase automation, gym coordination and automatic Zygarde Cell detection need independent evidence. The reviewed Java inventory does not establish those capabilities.

For each change, record the base commit, files touched, observed behavior, test command and result, plus any device-only gaps. Keep each proposed upstream PR independent. Never include the reference APK, decoded sources, generated binaries or private logs.

### Reproduce the offline checks

From the repository root with the project's Java and Android dependencies available, run

```sh
python -B -m unittest discover -s pgrazor/test -p test_live_feed_java.py -k test_nearby
python -B tools/check.py
git diff --check
```

The focused fixture drives real SmartHunt requests with a simulated clock and controller snapshots. Check the last qualifying throw, ordinary skips, stale and duplicate results, the two-minute retry boundary and the three-visit cap. Android compilation and DEX conversion are separate from installing an APK. Device sign-in, real feeds, movement, item use and stop release still need phone verification.
