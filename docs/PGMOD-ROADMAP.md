# PGMod feature review and PGRazor roadmap

This review covers the supplied PGMod V 0.401.0 APK and the PGRazor fork starting at `c9f74879`. JADX recovered the Java layer. The APK also contains ARM64 libraries. Names and messages in a native library are evidence to investigate, not proof that an action works on a particular game build. No PGMod binary, code, feed credential or dataset is included in this change.

## 1. Kecleon first

**What the APK shows.** KecleonFeed, KecleonHost, KecleonQueue, KecleonHistory and KecleonRetryPolicy separate discovery, movement, remembered outcomes and retries. The host handles target requests, movement and stop resolution. The native Kecleon library is separate from the host. Java decompilation alone cannot establish how the game releases the Pokémon.

**What this branch adds.** Open Automation → Kecleon. Choose Stay here, Walk, Teleport or mixed travel. Automatic catches require the existing Discord sign-in. LivePokeMap sign-in enables stop discovery. Travel sends map coordinates to Nearby providers. The hunt uses current reports within 2 km of the start, skips stops that cannot be reached before expiry, checks cooldown, previews travel and keeps a per-run list of visits. Mixed mode walks up to 300 m. No separate alerts or custom feed setup. Each profile also remembers a short-lived stop outcome for the current report (caught, skipped, no spawn, wrong species or failed) and its attempt count; the record expires with the report, a new report at the same stop is eligible again and a process restart never resumes travel or catches.

**What still requires the player.** Open the stop, tap Kecleon until it comes off and return to the map. The hunt waits up to 45 seconds, bounded by the report expiry. If the game loads a valid Kecleon encounter within 80 m, the existing catch flow checks the species and response before throwing. Items may be spent. An expired or empty stop advances to the next candidate. Tap the status to stop, skip the current stop or open Details for the reason breakdown. A stop report alone cannot establish a catch.

**Completion gate for hands-free detachment.** Verify the game version in the repository first. The reviewed fork targets 0.441.2 (2026121002). The supplied utility APK does not include the matching game metadata. Obtain a matching, authorized game build and device observations for an occupied stop and an empty one. Establish which supported game event identifies a Kecleon on the selected stop and which action releases it. Confirm that the state transition is distinguishable from an ordinary spin, Rocket interaction, unrelated spawn or map refresh. Keep the action disabled on unsupported builds. Do not guess a tap count or screen coordinates.

### Next Kecleon changes in order

1. **Recognize attachment and release.** Correlate the selected stop ID with the observed state. Advance when the game confirms release. If the state is ambiguous, time out without spinning. Verify on normal, lured and Rocket stops, two adjacent stops and a report that disappears while travelling.
2. **Bound retries.** Retry only a transient map-loading failure while the report remains live. Use a new observation before retrying. Never replay a confirmed catch or resubmit an uncertain throw. Test airplane mode, a stalled map, duplicate feed providers and a station changing IDs.
3. **Remember outcomes per profile (implemented on the `feat/automation-kecleon-outcomes` branch).** Store only a short-lived stop identity, report expiry, last outcome and attempt count. Expire the record with the sighting. A new sighting at the same stop must be eligible. Do not resume travel or spending on process restart. Offline tests cover per-profile isolation, expiry, new sightings, attempt counts, malformed saved text and failed reads or writes; live behavior still needs device verification.
4. **Show the reason for each skip (implemented on the `feat/automation-kecleon-reasons` branch).** Separate expired, cooldown, no spawn, wrong species, skipped by player and confirmed catch in a bounded per-run summary. Keep the movable overlay on the short current line; tapping Details shows the separated counts and recent reasons on demand. Offline tests cover reason separation, deduplication, bounded recent entries and controller reporting for each category; live behavior still needs device verification.
5. **Verify end to end.** Record a test with two different stops, one missing target and one successful catch. Confirm the hunt stays idle after Stop, profile switch, manual movement or loss of game readiness. Verify the normal Smart Hunt preset survives.

## 2. Other high-value work

These are candidates for small independent changes. Recheck upstream and open PRs before implementing each one.

| Priority | Evidence from PGMod | PGRazor implementation opportunity | Acceptance test |
|---|---|---|---|
| High | HuntingPriority, HuntingBackoff | Extend SmartHunt selection to rank reachable targets using cooldown, time left after arrival, distance and previous failures. Share the policy with Kecleon. | A nearer expired spawn never wins. A repeated failure cannot starve a new reachable target. |
| High | NativeRecoveryPlan, NativeExitReport | In Control and RootDiagnostics, explain readiness failures by stage. Show the last healthy update and an action the player can take. | Distinguish sign-in pending, game map loading, stale connection and paused app. Recovery never starts spending items. |
| High | HuntingProgress, PresetStore | Give HuntDialog per-profile named presets with separate encounter and confirmed-catch limits. Preserve the current goal window. | Switching presets never starts movement. Duplicate events count once. A failed catch advances only the checked count. |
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
