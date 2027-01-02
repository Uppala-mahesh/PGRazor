# PGMod feature review and PGRazor roadmap

This review covers the supplied PGMod V 0.401.0 APK and the PGRazor fork starting at `c9f74879`. JADX recovered the Java layer. The APK also contains ARM64 libraries. Names and messages in a native library are evidence to investigate, not proof that an action works on a particular game build. No PGMod binary, code, feed credential or dataset is included in this change.

Reference SHA-256 `6d73f099217bcf6e2ae45e92000ebc1802bd010a6cd5892a5a65c34ff1d2b4cf`. The inventory below groups visible Java controls, classes and settings by user task. It cannot enumerate behavior hidden inside native components. An existing PGRazor entry point indicates related code, not verified feature parity.

## Baseline on feat/pgmod-feature-pass

- `bd9b5aed` adds the Kecleon flow below. Start from this branch for the additional changes. The older Kecleon branch alone does not contain the new run policy.
- **Smart Hunt** now offers Checks and Confirmed catches under Hunt source and travel. For example, set 40 checks and 2 catches to finish at whichever limit arrives first. A final qualifying encounter may still finish its throw. A miss consumes no catch credit. Blank or zero disables that limit. Each field accepts 0–4096, matching the existing encounter memory bound. These controls apply to automatic Smart Hunt, not monitoring or the separate Kecleon screen.
- **Apply** retains session totals. Stop discards both limits and visit history. A separate saved catch or Stardust goal tracks a longer time window and never stops a run. Limits are temporary run arguments, not global settings or account backup data.
- **Travel** filters by range, expiry, walking time and cooldown, then prefers the fewest prior visits. For Stardust runs, it compares bonus Stardust per estimated travel and map load time. Ties prefer shorter distance, then earlier expiry. An empty arrival or a walk stalled for 15 seconds can reopen a visit. At least two minutes must pass, longer than the one-minute feed lifetime. A current candidate must still pass all checks. Maximum three visits per key per run. Explicit skips and issued encounter requests do not schedule another visit. A stop key includes its sighting expiry. Wild pins use species and rounded position, so another spawn at exactly that pin can be suppressed during the same run.
- **Code boundary** — `HuntRun` holds counters and bounded visit state. `SmartHunt` owns the clock, candidates, session checks, movement and correlated encounter results. `HuntDialog` collects input. No new network client, account access, native binding or background service is required.

### Direct feed hunts

New Smart Hunt runs offer **PoGoCoordinates feed · auto-teleport** first. The confirmation shows the search area. A blank or zero radius allows worldwide results. Enter a positive radius up to 2,000 metres to search around the starting location. A radius search shares that position with the provider. Travel can use the provider’s coordinate lookup allowance and catches can spend items.

Smart Hunt searches the existing PoGoCoordinates client on a worker and rotates selected species in groups of up to 100. It checks expiry, filters and storage before attempting up to three locked coordinate lookups per refresh. It respects the provider refresh interval, rate limits and local cooldown. Missing encounter IDs or expiry times are skipped. A local spawn cannot replace an empty feed. After arrival the loaded map must confirm the target species, encounter ID and position. A feed report never authorizes a throw on its own.

Stay here, Walk, Teleport and mixed regional travel remain separate choices. Feed hunts reject the loaded-only rule. Exact form and costume filters require numeric IDs. Names alone or conflicting values cannot confirm a match. The feed checks cached coordinates first. After a transient error it retries after 30, 60, 120 and then 240 seconds, or longer if required by the provider. A successful request resets the delay. Access denial ends the hunt with a sign-in or account message.

### Current player workflow

1. In **Automation → Smart Hunt**, use **Choose species** to restrict targets, or leave **Only saved targets** off and use **Exclude species** to skip a few. Exclusions win if both lists contain a species. With a target list, the eligible count subtracts the overlap. Ordinary Nearby browsing is unchanged.
2. **Choose missing collection** offers missing shinies, Hundos and Shundos. Missing Hundos permits a species with no stored specimen and requires perfect IVs before throwing. The Shundo option selects shiny, perfect IVs and skip-owned together. It clears incompatible collection and IV rules. Review any remaining conditions and species restrictions. A shiny and a separate perfect specimen do not count as a Shundo. An existing perfect specimen with unknown shiny status blocks that species until a reliable read. The rule is per species, not per costume or form.
3. **Hunt presets** stores up to 20 named sets per profile on the device. New presets remember catching, travel, targeting rules, forms, costumes, radius, goals, berry choices and follow-ups. Older individual presets open with catching off and Stay here selected. Loading fills the form. Review it before starting or applying changes. Named presets are local only. The selected exclusion list and active filter flags are included in settings backups.
4. Choose travel, limits and automatic catching explicitly. Storage-dependent automatic hunts request a local read at startup and after catches. They wait for exports and never use partial storage. Automatic hunts retry a missing or stale read after a minute. They join an active read and wait behind an export. Monitoring still needs a current snapshot for storage rules.
5. Confirmed shiny, Hundo and Shundo catches stay excluded under their respective missing-collection rules during this run, even if the next inventory read lags behind. Apply retains that protection. Stop clears it. The next automatic storage hunt requests a fresh read.
6. If the app loses inventory readiness or the map session changes during a throw, automatic catching pauses in monitoring mode. Check the game before explicitly enabling it again. A disconnected host or a changed profile stops the run. No catch credit is inferred from a missing response.

### Automatic runs added after b31af412

Start the activity once. Travel and item use remain opt-in. The following behavior is covered by local code and offline tests. Phone behavior is unverified.

- **Smart Hunt → Run goals, filters and follow-up tasks.** Choose a radius relative to the starting point, duration, measured Stardust target or the next Collector tier. The first enabled limit reached ends the run. Time keeps running while waiting for readiness. An authorized throw can finish. A summary stays in memory for the same profile.
- **Stardust.** Eligible bonus species get priority among equally visited candidates. Movement waits for a fresh baseline. Positive changes in sampled balance include other rewards and can miss earnings spent between readings.
- **Collector.** The next tier comes from the bundled medal catalog and the live lifetime count. Progress uses the higher of the latest count and the starting count plus confirmed catches. This avoids counting the same catch twice. Reaching a threshold does not verify an in-game medal award.
- **Encounter rules.** An exact form or costume requires a matching ID. Background and Mighty rules require confirmation after arrival. With **Choose berries by encounter**, shiny, perfect, background or Mighty encounters use Golden Razz then Razz. Other encounters use Silver Pinap then Pinap. Empty stock allows a throw without a berry.
- **Auto-Raid.** Set completion quotas for every selected boss to prioritize the largest remaining quota, then distance. Partial quotas retain nearest-first ordering. The battle budget counts a loss once, ignores repeated battle events and excludes lobby departures before battle. It does not measure actual pass inventory.
- **Stamp Rally → Travel.** Mixed travel chooses walking up to 300 m and teleporting beyond that for each leg. Manual takeover cancels queued movement. Smart Hunt blocks competing tour starts, raid starts and account rotation.
- **Defenders.** The open panel requests updates every two minutes. Existing shared listings defer refresh when busy and discard stale account work. Before a read, the panel and listing refresh lease the game map and wait briefly for a fresh map POI snapshot; a busy retry leases again instead of reusing an older snapshot, and a missing map still falls back after the bounded wait. Private gyms stay private unless shared.

On a phone, first check a timed hunt during a readiness outage, a storage timeout during export, a Collector catch followed by a delayed counter update and a profile switch during a defender read. Verify one short and one long tour leg, then take over movement. Verify a lost battle consumes one start and quitting a lobby consumes none. Record the game build and branch SHA for each result.

### Automatic follow-ups and recovery

**Example run.** In Automation → Smart Hunt, open Choose missing collection and select Missing Hundos. Choose travel, enable automatic catching and set a limit of 30 checks. Under Run goals, filters and follow-up tasks, select Free Shop box and Research stamp. Start once. After the last eligible throw resolves or the check limit ends without a throw, Smart Hunt releases movement and asks EZ Dailies to run only selected tasks still unfinished on that account’s local day.

The same queue can follow a confirmed catch limit, one-per-species completion, Collector threshold or measured Stardust target. The queue can also request a nearby free Raid Pass without walking and one Team Leader training battle. It leaves the saved daily checklist intact. The overlay shows the number of queued tasks during the hunt and step progress during dailies. Manual Stop, a time limit or a profile change cancels the handoff. An unavailable map after the 15-second handoff wait skips dailies. A cancelled run never starts another activity on app restart.

- **Multi-account cooldown.** Choose Return later to process untried accounts first. Deferred accounts are revisited once in queue order and wait out remaining cooldown. The queue survives the game restarts used by account switching.
- **Dynamic walks.** A stalled leg with commanded movement is excluded for five minutes. The walk replans without crediting the missed stop. Intentional holds are exempt.
- **Tagged evolution.** Set the candy floor per family and the reserve per item type before scanning. Preview and execution both check the reserves. A changed reserve invalidates the earlier authorization. Evolution still requires confirmation.
- **Raid selection.** Conflicting observations at one gym block that gym until a consistent scan. The lineup uses explicit event offsets when provided. Local schedules use the mapped timezone, with labeled device time as fallback. Ambiguous or nonexistent local times are skipped.

### Running a sequence

1. Save each set of targeting rules under **Automation → Smart Hunt → Hunt presets**. Set the desired check or catch limits in each preset. A preset without either limit can still run on a timer.
2. Review each preset’s travel mode. Older queue entries use the current travel selection. Choose any final follow-up dailies under **Run goals, filters and follow-up tasks**. Leave automatic catching enabled.
3. Tap **Run presets in sequence**. Select presets in the order you want them to run. Uncheck and recheck a preset to move it to the end. Review the actual species counts, rules, travel mode and limits. Enter minutes per preset and an optional radius from the original starting point. Tap **Start queue** once.
4. Tap the movable automation status to see the queue or stop it. A completed stage or its timer advances to the next stage when the map is available. Only a final goal completion can launch dailies. A final timeout ends the run. A profile change, loss of sign-in, an uncertain catch or movement takeover during travel cancels the queue. A subsequent run requires a new start.

Each stage uses its saved rules and the tighter applicable time and radius limits. Storage rules request a fresh read. Checked encounters and confirmed collection catches carry over between stages, while stage counters start at zero. Only the follow-ups reviewed for this queue can run at the end.

After an unexpected exit, open **Run presets in sequence** to review the remaining stages. The interrupted stage restarts from zero with a new search origin. Travel and item use can repeat. Stop clears recovery.

When the catcher reports no ordinary balls left, Smart Hunt requests inventory every 15 seconds. A fresh reading of Poké, Great or Ultra Balls lets the active hunt continue. Timers still apply. The app buys nothing. To restock automatically, enable **Settings → Autopilot → Smart Hunt · spin nearby stops when out of balls**. This uses the spin lane only, respects cooldown and spin limits, and stays in place. Spinning can start a cooldown. If no stops are in reach or the bag is full, the hunt keeps waiting.

Visit-only GPX tours save progress on arrival. Resume the remaining stops from the tour screen. Older totals without recorded locations require restarting the tour. Opening the app never starts travel.

### Collection hunts and storage

- **Automation → Collection hunts** checks fresh storage for missing shinies, Shundos or one new alternate form per species per run. A transferred Pokémon can become a target again. Starting a run enables worldwide PoGoCoordinates lookups and automatic teleportation. It can spend balls and berries. Unavailable targets can keep the hunt running until you stop it.
- **Hunt saved goals together** combines supported species, shiny, Shundo and alternate form goals. A single confirmed catch can satisfy several goals once each. XXL and costume goals stay separate.
- **Collection intelligence → Storage** compares fresh family Candy balances with verified single-branch costs, including applicable trade discounts. Enough Candy alone does not guarantee evolution eligibility. Nothing is spent.
- **Collection intelligence → Showcases** compares complete storage reads for entries and exits. An exit does not prove a reward was collected.

### Other automatic behaviors

- **Game Routes → Daily distinct Routes** automatically skips routes rewarded in this mode today for the current profile. Restarts count toward the same daily route limit. No confirmation is needed. The game still requires tapping Cells. A Route reward cannot establish Cell pickup.
- **Automation → Party Play** takes a nine-digit game invite and previews the host's current in-game location with location controls enabled. **Share via…** sends a text invite through an app you choose. Recipients can copy the full message and use **Open invite from clipboard** to preview the location, copy the code and open the host on the map. **Publish** requires the [Live directory routes](../tools/community-gyms/README.md#party-play-directory). Listings are visible to all signed-in members for five minutes. Remove yours when full. The directory refreshes every 30 seconds while open.
- **Party Play → Wi-Fi finder** broadcasts a random session ID on private IPv4 Wi-Fi for up to five minutes while the game is in the foreground. Minimize to keep the suggested host in the automation overlay. Tap it to reopen or stop discovery. The game still checks proximity to the host. Peers on the same subnet automatically suggest groups of two to four and a host. IDs expire after six seconds without a beacon. Wi-Fi isolation, blocked broadcasts and unsupported interfaces can prevent discovery. Devices may see different suggestions until they see the same peers. No party codes or game locations are broadcast. The finder cannot create a game lobby, authenticate a peer or join on your behalf.
- **Automation → Showcases** automatically lists the species currently entered that lack a free XXL or XXS. Start a size hunt to recheck storage, find worldwide feed targets and attempt one catch per listed species. A fresh scan after a catch removes newly covered targets. Only targets from the original list can run. This uses the feed’s reported size and cannot verify a contest score. You can also search by exact species name or bare Pokédex number. When storage shows no free XXL or XXS, review a worldwide feed hunt for one catch. A number prefixed with # only filters results because it can also refer to an entry. Verify size, eligibility and entry in game.

- **EZ Dailies → Reorder & start** changes the order of checked tasks for one single-account run. Tap a task to move it up. Incense stays last. The overlay shows the next task. Multi-account and hunt follow-ups retain their own order.
- **Smart Hunt farming** uses exact reachable feed reports to compare nearby groups for standalone Stardust and Collector runs with travel enabled. Scores consider bonus dust and nearby matches against travel and loading time. More than 128 candidate pins uses single-target ranking to bound work on the UI thread. There is no search outside the selected radius.
- **Multi-account → Pick accounts** sets optional limits next to trainers for Auto-Raid, Auto Gym, Auto Rocket and Auto Max. The lower of the shared and personal limit applies. Caps follow the trainer across cooldown deferrals and restarts. Select Use shared to remove one.
- **Session Stats** shows a fresh Stardust balance, spending, net change, catch and XP pace, and a storage summary. The expanded session page requests a fresh read while visible and idle. Storage capacity and item balances remain unverified.
- **Collection intelligence → Showcases** refreshes stored entry status while visible. It waits for unrelated storage work. A stored entry flag does not establish contest eligibility or authorize an entry.

### Remaining integration work

No verified game action was found for releasing Kecleon, joining a party, entering a Showcase or collecting a Zygarde Cell. Existing manual interactions are still required. Do not infer those outcomes from nearby coordinates, route completion or a storage scan. Cross-mode schedules beyond preset sequences and supported dailies, per-account catch goals and an account-specific item balance feed remain open.

### Phone checks still required

| Scenario | Expected result |
|---|---|
| Load the game and leave a readiness blocker present for eight seconds | The main panel shows the current reason. **View diagnostics** opens Accounts & Backup and expands Diagnostics. Check that it clears when ready. Record the reason and game build if it remains blocked. |
| Queue two presets, let the first time out, then complete the second | One transition, no repeated encounter, and only the selected unfinished dailies run |
| Change profile while waiting for the map, or press Stop during a handoff | No further travel, throws or dailies on either account |
| Defer a cooling trainer whose limit is lower than the shared limit | The lower limit is still enforced after switching back |
| Open Session Stats and Showcases during a storage export | The export completes undisturbed and current-profile data refreshes after it finishes |
| Save a preset with two targets, one exclusion, and a limit of one catch | Verify that loading restores the saved mode without starting a catch. Verify only one eligible target and no movement. Cancel must leave the active hunt unchanged. Switch profiles and verify isolation. |
| Start a missing-Shundo hunt with an export in progress | The export finishes normally. No travel or item use before a complete inventory snapshot. Confirm one result against the game, then confirm the same species is skipped. |
| Trigger a map session change while checking and again during a throw | A pending check is discarded. An uncertain throw cannot authorize a new catch. Inspect diagnostics for the actual readiness transition. |
| Close the hunt and browse Nearby | Ordinary Nearby filters remain independent. Only the Matches view uses hunt restrictions. Verify exclusions survive relaunch and settings restore. |

## 1. Kecleon first

**What the APK shows.** KecleonFeed, KecleonHost, KecleonQueue, KecleonHistory and KecleonRetryPolicy separate discovery, movement, remembered outcomes and retries. The host parses Moonani’s [quest table](https://moonani.com/PokeList/quest.php) for species 352, queues candidates, and handles target requests, movement and stop resolution. KecleonMovement lists the centre, four points approximately eight metres away and a return to centre. The host supports two nudge requests and checks resolved fort and incident IDs against account history. Unverified candidates retry after two minutes with at most three attempts. A verified stop is not proof of a catch. These are static observations from the supplied utility, not a live test or a PGRazor integration. The native Kecleon library is separate from the host. Java decompilation alone cannot establish how the game releases the Pokémon.

**What this branch adds.** Open Automation → Kecleon → Moonani · worldwide auto-teleport → Continue → Start. The existing Discord sign-in is required for automatic catching. Moonani needs no provider sign-in. The hunt requests the public quest page without sending player coordinates. It checks the page clock against HTTP Date, filters for active Kecleon reports, and selects the closest reachable stop at the lowest visit count. It previews travel, checks cooldown and skips reports with insufficient time. When searching, it refreshes at most once per minute within a run. A network error leaves the hunt waiting. Moonani is a third-party HTML page and its format can change.

Stay here remains available. Signing into LivePokeMap also enables Walk, Teleport or mixed travel within 2 km of the start. Those options send map coordinates to Nearby providers. Mixed mode walks up to 300 m. All stop visits use per-run history. An empty visit can retry after two minutes, up to three visits per sighting. Adjusting the reported expiry during a visit window does not reset the visit count. A stale Skip button cannot skip a different visit.

**What still requires the player.** Open the stop, tap Kecleon until it comes off and return to the map. The hunt waits up to 45 seconds, bounded by the report expiry. If the game loads a valid Kecleon encounter within 80 m, the existing catch flow checks the species and response before throwing. Items may be spent. An expired or empty stop advances to the next candidate. Tap the status to skip or stop. A stop report alone cannot establish a catch.

**Completion gate for hands-free detachment.** Verify the game version in the repository first. The reviewed fork targets 0.441.2 (2026121002). The supplied utility APK does not include the matching game metadata. Obtain a matching, authorized game build and device observations for an occupied stop and an empty one. Establish which supported game event identifies a Kecleon on the selected stop and which action releases it. Confirm that the state transition is distinguishable from an ordinary spin, Rocket interaction, unrelated spawn or map refresh. Keep the action disabled on unsupported builds. Do not guess a tap count or screen coordinates.

**What the supplied APK verifies.** The Java host receives a resolved fort and incident pair, deduplicates it per account and separately handles the result. The bundled native check library includes Kecleon candidate validation and stop binding. PGRazor reads incident IDs for Rocket stops in `auto_rocket.cpp`, but the recognized types there are Rocket characters. Neither an incident ID alone nor a feed report identifies a releasable Kecleon. No verified Cell collection action was found in this APK. In PGRazor, `routes_actions.cpp` exposes Route reward state, which is independent of Cell pickup.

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
| High | HuntingProgress, PresetStore | Run limits and named presets are implemented. Verify the load and Apply flows on device. | Switching presets never starts movement. Duplicate events count once. A failed catch advances only the checked count. |
| High | LogPrivacy, SessionLogFiles | Extend the privacy approach in RaidRunLog to LogExport. Add a preview of the fields included in support exports. | Fixtures with credentials, coordinates, profile names and malformed lines leave no sensitive values in the export. |
| Medium | RaidTargetPlan, RaidEventPolicy, RaidLimitsDialog | Completion quotas now influence priority. Investigate explicit boss ordering and confirmed catch limits while preserving pass restrictions. Distinguish participation from confirmed catches. | A failed lobby does not advance a catch goal. The session stops at the pass ceiling even if a target remains. |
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
| HuntingTargets, HuntingNames, HuntRules, hunting.radiusKm | Hunt, PokemonSpeciesDialog, NearbyController | Species exclusions and eligible counts are implemented. Next evaluate configurable range and variant support. Limit the radius to available feed coverage. Unknown form data must never count as a specific form. |
| WildScannerHost, enh.scanner.filters, enh.scanner.shinyMap | ShinyScanner, ShinyScanPreferences, ShundoSpeciesFilter | Smart Hunt supports missing Shundos. Audit the separate scanner before sharing the filter there. Check account change, missing IVs and a newly confirmed capture. |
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
2. **Finish hunt usability.** Exercise saved presets, storage reads and exclusions on a device, then test exact variant IDs against both feed reports and loaded encounters. Loading a preset only fills the form. Require an explicit start for movement and item use. Preserve ordinary Nearby browsing and Kecleon isolation.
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
