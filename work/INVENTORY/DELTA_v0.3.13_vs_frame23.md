# Delta: analysed frame-23 tree (3b0c45a) vs imported jpitty v0.3.13 (1457a53)

Old tree: local commit `3b0c45a` (frame 23, 145 Java source files). New tree: `1457a53` (jpitty `a4bb16a`, frame 28, 180 Java source files). Only code/tool/docs paths are compared; input APKs and research corpora are unchanged and excluded.

## Counts by area

| Area | Added | Removed | Modified |
|---|---:|---:|---:|
| java-src | 36 | 1 | 45 |
| native | 42 | 0 | 101 |
| runtime | 0 | 0 | 0 |
| test | 21 | 2 | 32 |
| art | 1 | 0 | 1 |
| root-installer | 0 | 0 | 4 |
| zygisk | 0 | 0 | 0 |
| diagnostics | 0 | 0 | 0 |
| branding | 0 | 0 | 0 |
| tools | 3 | 0 | 4 |
| docs | 7 | 0 | 5 |
| other | 5 | 0 | 0 |
| **total** | **115** | **3** | **192** |

## Java source delta (pgrazor/src)

- Added Java files (36):
  - `pgrazor/src/dev/pgrazor/AutoMax.java`
  - `pgrazor/src/dev/pgrazor/AutoMaxDialog.java`
  - `pgrazor/src/dev/pgrazor/AutoMaxPreferences.java`
  - `pgrazor/src/dev/pgrazor/AutoRocket.java`
  - `pgrazor/src/dev/pgrazor/AutoRocketDialog.java`
  - `pgrazor/src/dev/pgrazor/AutoRocketPreferences.java`
  - `pgrazor/src/dev/pgrazor/DragReorder.java`
  - `pgrazor/src/dev/pgrazor/EzDailies.java`
  - `pgrazor/src/dev/pgrazor/EzDailiesDialog.java`
  - `pgrazor/src/dev/pgrazor/FeedSpots.java`
  - `pgrazor/src/dev/pgrazor/IflowNearbyClient.java`
  - `pgrazor/src/dev/pgrazor/JoystickLock.java`
  - `pgrazor/src/dev/pgrazor/JoystickVisibilityState.java`
  - `pgrazor/src/dev/pgrazor/LiveShare.java`
  - `pgrazor/src/dev/pgrazor/MoonaniFeed.java`
  - `pgrazor/src/dev/pgrazor/NearbyCombiner.java`
  - `pgrazor/src/dev/pgrazor/NearbyController.java`
  - `pgrazor/src/dev/pgrazor/NearbyData.java`
  - `pgrazor/src/dev/pgrazor/NearbyDetails.java`
  - `pgrazor/src/dev/pgrazor/NearbyDialog.java`
  - `pgrazor/src/dev/pgrazor/NearbyFeeds.java`
  - `pgrazor/src/dev/pgrazor/NearbyItem.java`
  - `pgrazor/src/dev/pgrazor/NearbyLivePokeMap.java`
  - `pgrazor/src/dev/pgrazor/NearbyMerger.java`
  - `pgrazor/src/dev/pgrazor/NearbyOverlay.java`
  - `pgrazor/src/dev/pgrazor/NearbyProvider.java`
  - `pgrazor/src/dev/pgrazor/PokemonDump.java`
  - `pgrazor/src/dev/pgrazor/PokemonDumpSettings.java`
  - `pgrazor/src/dev/pgrazor/ProximityPocketMode.java`
  - `pgrazor/src/dev/pgrazor/StampRally.java`
  - `pgrazor/src/dev/pgrazor/StampRallyData.java`
  - `pgrazor/src/dev/pgrazor/StampRallyDialog.java`
  - `pgrazor/src/dev/pgrazor/StampRallyStore.java`
  - `pgrazor/src/dev/pgrazor/UpdateRules.java`
  - `pgrazor/src/dev/pgrazor/Updater.java`
  - `pgrazor/src/dev/pgrazor/VgpTriggerPreferences.java`
- Removed Java files (1):
  - `pgrazor/src/dev/pgrazor/EncounterWindow.java`
- Modified Java files (45), sorted by absolute line delta:

| File | Old lines | New lines | Delta |
|---|---:|---:|---:|
| `pgrazor/src/dev/pgrazor/Control.java` | 1599 | 1850 | +251 |
| `pgrazor/src/dev/pgrazor/Pad.java` | 647 | 892 | +245 |
| `pgrazor/src/dev/pgrazor/ShundoSniper.java` | 659 | 796 | +137 |
| `pgrazor/src/dev/pgrazor/SettingsPanel.java` | 1301 | 1432 | +131 |
| `pgrazor/src/dev/pgrazor/GameRoutesController.java` | 467 | 580 | +113 |
| `pgrazor/src/dev/pgrazor/AccountProfiles.java` | 229 | 326 | +97 |
| `pgrazor/src/dev/pgrazor/QuickLocationDialogs.java` | 153 | 246 | +93 |
| `pgrazor/src/dev/pgrazor/AccountsDialog.java` | 66 | 143 | +77 |
| `pgrazor/src/dev/pgrazor/AutomationPanel.java` | 207 | 283 | +76 |
| `pgrazor/src/dev/pgrazor/SmartCatchSettings.java` | 138 | 214 | +76 |
| `pgrazor/src/dev/pgrazor/AccountProfileStore.java` | 499 | 570 | +71 |
| `pgrazor/src/dev/pgrazor/WorldMapDialog.java` | 718 | 772 | +54 |
| `pgrazor/src/dev/pgrazor/QuickMenu.java` | 176 | 218 | +42 |
| `pgrazor/src/dev/pgrazor/GiftBatchSettings.java` | 174 | 216 | +42 |
| `pgrazor/src/dev/pgrazor/ShundoPacing.java` | 46 | 80 | +34 |
| `pgrazor/src/dev/pgrazor/SettingsBackupRules.java` | 104 | 137 | +33 |
| `pgrazor/src/dev/pgrazor/EncounterCounter.java` | 78 | 45 | -33 |
| `pgrazor/src/dev/pgrazor/TeleportDialog.java` | 36 | 67 | +31 |
| `pgrazor/src/dev/pgrazor/LocalTimeClock.java` | 41 | 71 | +30 |
| `pgrazor/src/dev/pgrazor/SettingsSearch.java` | 280 | 306 | +26 |
| `pgrazor/src/dev/pgrazor/NativeRuntimeTransport.java` | 526 | 549 | +23 |
| `pgrazor/src/dev/pgrazor/CoordinateClipboard.java` | 28 | 48 | +20 |
| `pgrazor/src/dev/pgrazor/ShinyScanner.java` | 342 | 359 | +17 |
| `pgrazor/src/dev/pgrazor/MotionEngine.java` | 244 | 261 | +17 |
| `pgrazor/src/dev/pgrazor/SavedPlaces.java` | 110 | 127 | +17 |
| `pgrazor/src/dev/pgrazor/LogActivity.java` | 71 | 87 | +16 |
| `pgrazor/src/dev/pgrazor/GpxDocuments.java` | 96 | 111 | +15 |
| `pgrazor/src/dev/pgrazor/Hotspots.java` | 57 | 46 | -11 |
| `pgrazor/src/dev/pgrazor/LogExport.java` | 153 | 162 | +9 |
| `pgrazor/src/dev/pgrazor/GiftBatchDialog.java` | 83 | 92 | +9 |
| `pgrazor/src/dev/pgrazor/SmartCatchPreferences.java` | 102 | 109 | +7 |
| `pgrazor/src/dev/pgrazor/OverlayDrag.java` | 129 | 135 | +6 |
| `pgrazor/src/dev/pgrazor/LiveFeedDialog.java` | 879 | 884 | +5 |
| `pgrazor/src/dev/pgrazor/GymAutomationSettings.java` | 158 | 161 | +3 |
| `pgrazor/src/dev/pgrazor/OneShotAutomation.java` | 117 | 120 | +3 |
| `pgrazor/src/dev/pgrazor/LiveFeedIcons.java` | 101 | 104 | +3 |
| `pgrazor/src/dev/pgrazor/MapPoiLayer.java` | 379 | 381 | +2 |
| `pgrazor/src/dev/pgrazor/FeedChooser.java` | 22 | 24 | +2 |
| `pgrazor/src/dev/pgrazor/AutoWalkDialog.java` | 388 | 389 | +1 |
| `pgrazor/src/dev/pgrazor/BatchEvolutionSettings.java` | 252 | 252 | +0 |
| `pgrazor/src/dev/pgrazor/RootedHooks.java` | 185 | 185 | +0 |
| `pgrazor/src/dev/pgrazor/SettingsBackup.java` | 115 | 115 | +0 |
| `pgrazor/src/dev/pgrazor/AutoRaid.java` | 93 | 93 | +0 |
| `pgrazor/src/dev/pgrazor/ShinyScanPreferences.java` | 91 | 91 | +0 |
| `pgrazor/src/dev/pgrazor/Cooldown.java` | 72 | 72 | +0 |

## Added files (all areas)

- `docs/releases/v0.3.10.md`
- `docs/releases/v0.3.11.md`
- `docs/releases/v0.3.12.md`
- `docs/releases/v0.3.13.md`
- `docs/releases/v0.3.7.md`
- `docs/releases/v0.3.8.md`
- `docs/releases/v0.3.9.md`
- `pgrazor/art/tests/hook_chain_test.cpp`
- `pgrazor/art_build.py`
- `pgrazor/native/auto_boost.cpp`
- `pgrazor/native/auto_boost.h`
- `pgrazor/native/auto_boost_test.cpp`
- `pgrazor/native/auto_max.cpp`
- `pgrazor/native/auto_max.h`
- `pgrazor/native/auto_max_policy.h`
- `pgrazor/native/auto_max_policy_test.cpp`
- `pgrazor/native/auto_rocket.cpp`
- `pgrazor/native/auto_rocket.h`
- `pgrazor/native/auto_rocket_policy.h`
- `pgrazor/native/auto_rocket_policy_test.cpp`
- `pgrazor/native/background_icon.h`
- `pgrazor/native/conceal_username.cpp`
- `pgrazor/native/conceal_username.h`
- `pgrazor/native/conceal_username_test.cpp`
- `pgrazor/native/dailies.cpp`
- `pgrazor/native/dailies.h`
- `pgrazor/native/dailies_policy.h`
- `pgrazor/native/dailies_policy_test.cpp`
- `pgrazor/native/egg_preview.cpp`
- `pgrazor/native/egg_preview.h`
- `pgrazor/native/egg_preview_model.h`
- `pgrazor/native/egg_preview_model_test.cpp`
- `pgrazor/native/menu_visibility.cpp`
- `pgrazor/native/menu_visibility.h`
- `pgrazor/native/menu_visibility_test.cpp`
- `pgrazor/native/nearby_policy.h`
- `pgrazor/native/nearby_policy_test.cpp`
- `pgrazor/native/nearby_snapshot.cpp`
- `pgrazor/native/nearby_snapshot.h`
- `pgrazor/native/pokemon_dump.cpp`
- `pgrazor/native/pokemon_dump.h`
- `pgrazor/native/pokemon_dump_test.cpp`
- `pgrazor/native/pulse_perf.h`
- `pgrazor/native/scene_cache.cpp`
- `pgrazor/native/scene_cache.h`
- `pgrazor/native/schema/game/0.439.0.json`
- `pgrazor/native/schema/game/0.441.0.json`
- `pgrazor/native/stamp_rally.cpp`
- `pgrazor/native/stamp_rally.h`
- `pgrazor/native/stamp_rally_policy.h`
- `pgrazor/native/stamp_rally_policy_test.cpp`
- `pgrazor/native_build.py`
- `pgrazor/native_harness.py`
- `pgrazor/runtime_assets.py`
- `pgrazor/runtime_audit.py`
- `pgrazor/src/dev/pgrazor/AutoMax.java`
- `pgrazor/src/dev/pgrazor/AutoMaxDialog.java`
- `pgrazor/src/dev/pgrazor/AutoMaxPreferences.java`
- `pgrazor/src/dev/pgrazor/AutoRocket.java`
- `pgrazor/src/dev/pgrazor/AutoRocketDialog.java`
- `pgrazor/src/dev/pgrazor/AutoRocketPreferences.java`
- `pgrazor/src/dev/pgrazor/DragReorder.java`
- `pgrazor/src/dev/pgrazor/EzDailies.java`
- `pgrazor/src/dev/pgrazor/EzDailiesDialog.java`
- `pgrazor/src/dev/pgrazor/FeedSpots.java`
- `pgrazor/src/dev/pgrazor/IflowNearbyClient.java`
- `pgrazor/src/dev/pgrazor/JoystickLock.java`
- `pgrazor/src/dev/pgrazor/JoystickVisibilityState.java`
- `pgrazor/src/dev/pgrazor/LiveShare.java`
- `pgrazor/src/dev/pgrazor/MoonaniFeed.java`
- `pgrazor/src/dev/pgrazor/NearbyCombiner.java`
- `pgrazor/src/dev/pgrazor/NearbyController.java`
- `pgrazor/src/dev/pgrazor/NearbyData.java`
- `pgrazor/src/dev/pgrazor/NearbyDetails.java`
- `pgrazor/src/dev/pgrazor/NearbyDialog.java`
- `pgrazor/src/dev/pgrazor/NearbyFeeds.java`
- `pgrazor/src/dev/pgrazor/NearbyItem.java`
- `pgrazor/src/dev/pgrazor/NearbyLivePokeMap.java`
- `pgrazor/src/dev/pgrazor/NearbyMerger.java`
- `pgrazor/src/dev/pgrazor/NearbyOverlay.java`
- `pgrazor/src/dev/pgrazor/NearbyProvider.java`
- `pgrazor/src/dev/pgrazor/PokemonDump.java`
- `pgrazor/src/dev/pgrazor/PokemonDumpSettings.java`
- `pgrazor/src/dev/pgrazor/ProximityPocketMode.java`
- `pgrazor/src/dev/pgrazor/StampRally.java`
- `pgrazor/src/dev/pgrazor/StampRallyData.java`
- `pgrazor/src/dev/pgrazor/StampRallyDialog.java`
- `pgrazor/src/dev/pgrazor/StampRallyStore.java`
- `pgrazor/src/dev/pgrazor/UpdateRules.java`
- `pgrazor/src/dev/pgrazor/Updater.java`
- `pgrazor/src/dev/pgrazor/VgpTriggerPreferences.java`
- `pgrazor/test/AutoMaxPreferencesTest.java`
- `pgrazor/test/ControlJoystickVisibilityTest.java`
- `pgrazor/test/FeedSpotsTest.java`
- `pgrazor/test/JoystickLockTest.java`
- `pgrazor/test/NearbyFixtureProvider.java`
- `pgrazor/test/NearbyTest.java`
- `pgrazor/test/PokemonDumpTest.java`
- `pgrazor/test/StampRallyDataTest.java`
- `pgrazor/test/UpdateRulesTest.java`
- `pgrazor/test/VgpTriggerPreferencesTest.java`
- `pgrazor/test/auto_raid_stubs/dev/pgrazor/AutoMax.java`
- `pgrazor/test/auto_raid_stubs/dev/pgrazor/AutoRocket.java`
- `pgrazor/test/auto_raid_stubs/dev/pgrazor/EzDailies.java`
- `pgrazor/test/auto_raid_stubs/dev/pgrazor/StampRally.java`
- `pgrazor/test/test_auto_max_preferences_java.py`
- `pgrazor/test/test_install_permissions_manifest.py`
- `pgrazor/test/test_joystick_lock_java.py`
- `pgrazor/test/test_pokemon_dump_java.py`
- `pgrazor/test/test_shared_login_permission_manifest.py`
- `pgrazor/test/test_stamp_rally_java.py`
- `pgrazor/test/test_vgp_trigger_preferences_java.py`
- `tools/background_icon.py`
- `tools/hundo-feed/README.md`
- `tools/hundo-feed/test_hundo_feed.py`

## Removed files (all areas)

- `pgrazor/src/dev/pgrazor/EncounterWindow.java`
- `pgrazor/test/EncounterWindowTest.java`
- `pgrazor/test/test_encounter_window_java.py`

## Modified non-Java files (all areas)

- `docs/APP_FEATURE_ATLAS.md`
- `docs/ARCHITECTURE.md`
- `docs/BUILDING.md`
- `docs/GAME_UPDATES.md`
- `docs/ROOTED.md`
- `pgrazor/art/CMakeLists.txt`
- `pgrazor/native/CMakeLists.txt`
- `pgrazor/native/accounts.cpp`
- `pgrazor/native/ar_values.cpp`
- `pgrazor/native/auto_raid.cpp`
- `pgrazor/native/auto_raid_game_catch.inc`
- `pgrazor/native/auto_raid_game_map.inc`
- `pgrazor/native/auto_raid_runtime_test.cpp`
- `pgrazor/native/auto_throw_controller.inc`
- `pgrazor/native/auto_throw_controller_test.cpp`
- `pgrazor/native/batch_evolution.cpp`
- `pgrazor/native/buddy_emotion.cpp`
- `pgrazor/native/buddy_feeding.cpp`
- `pgrazor/native/camera_host.cpp`
- `pgrazor/native/camera_host_test.cpp`
- `pgrazor/native/camera_metadata_test.cpp`
- `pgrazor/native/catch_chance.cpp`
- `pgrazor/native/catch_chance_runtime_test.cpp`
- `pgrazor/native/catch_observers.cpp`
- `pgrazor/native/catch_observers.h`
- `pgrazor/native/catch_observers_test.cpp`
- `pgrazor/native/catch_wait_schema.h`
- `pgrazor/native/catch_wait_test.cpp`
- `pgrazor/native/combat_host.cpp`
- `pgrazor/native/cutscene_skip.cpp`
- `pgrazor/native/cutscene_skip.h`
- `pgrazor/native/cutscene_skip_test.cpp`
- `pgrazor/native/encounter_host.cpp`
- `pgrazor/native/events/event_collector.cpp`
- `pgrazor/native/events/event_collector_test.cpp`
- `pgrazor/native/evolve_transfer.cpp`
- `pgrazor/native/game_bindings.h`
- `pgrazor/native/gift_batch.cpp`
- `pgrazor/native/gift_batch_test.cpp`
- `pgrazor/native/gym_repeat.cpp`
- `pgrazor/native/gym_runtime.cpp`
- `pgrazor/native/heal.cpp`
- `pgrazor/native/hook_engine.cpp`
- `pgrazor/native/hook_engine_near_test.cpp`
- `pgrazor/native/incense_guard.cpp`
- `pgrazor/native/incense_guard_runtime_test.cpp`
- `pgrazor/native/incubation.cpp`
- `pgrazor/native/incubation.h`
- `pgrazor/native/incubation_test.cpp`
- `pgrazor/native/interaction_host_test.cpp`
- `pgrazor/native/inventory_host.cpp`
- `pgrazor/native/items.cpp`
- `pgrazor/native/items.h`
- `pgrazor/native/items_test.cpp`
- `pgrazor/native/iv_display.cpp`
- `pgrazor/native/iv_display.h`
- `pgrazor/native/iv_panel.cpp`
- `pgrazor/native/map_auto_throw_controller.inc`
- `pgrazor/native/map_auto_throw_controller_test.cpp`
- `pgrazor/native/map_auto_throw_game.inc`
- `pgrazor/native/map_poi.cpp`
- `pgrazor/native/map_poi.h`
- `pgrazor/native/quickball_host.cpp`
- `pgrazor/native/quickball_host_test.cpp`
- `pgrazor/native/quickball_metadata_test.cpp`
- `pgrazor/native/remote_gym.cpp`
- `pgrazor/native/research.cpp`
- `pgrazor/native/rocket_combat.cpp`
- `pgrazor/native/rocket_combat_test.cpp`
- `pgrazor/native/route_gift.cpp`
- `pgrazor/native/route_gift.h`
- `pgrazor/native/route_gift_policy.h`
- `pgrazor/native/route_gift_policy_test.cpp`
- `pgrazor/native/routes_host_test.cpp`
- `pgrazor/native/routes_metadata_test.cpp`
- `pgrazor/native/routes_schema.h`
- `pgrazor/native/runtime_host.cpp`
- `pgrazor/native/runtime_transport.h`
- `pgrazor/native/safari_ball_policy.h`
- `pgrazor/native/schema/game/current.json`
- `pgrazor/native/schema/gifts.json`
- `pgrazor/native/schema/routes.json`
- `pgrazor/native/session_stats.cpp`
- `pgrazor/native/shared_gift_code.h`
- `pgrazor/native/shared_host.cpp`
- `pgrazor/native/shared_host_flow_test.cpp`
- `pgrazor/native/shared_host_test.cpp`
- `pgrazor/native/shared_metadata.cpp`
- `pgrazor/native/shared_metadata.h`
- `pgrazor/native/shiny_scan.cpp`
- `pgrazor/native/shiny_scan.h`
- `pgrazor/native/shiny_scan_policy.h`
- `pgrazor/native/shundo.cpp`
- `pgrazor/native/shundo.h`
- `pgrazor/native/smart_battle.cpp`
- `pgrazor/native/smart_catch.cpp`
- `pgrazor/native/smart_catch.h`
- `pgrazor/native/smart_catch_binding.cpp`
- `pgrazor/native/smart_catch_test.cpp`
- `pgrazor/native/storage_iv.cpp`
- `pgrazor/native/transfer_facts.cpp`
- `pgrazor/native/transfer_facts.h`
- `pgrazor/native/transfer_policy.cpp`
- `pgrazor/native/transfer_policy_test.cpp`
- `pgrazor/native/vgp_controller.cpp`
- `pgrazor/native/vgp_controller.h`
- `pgrazor/native/vgp_discovery.cpp`
- `pgrazor/root-installer/src/dev/pgrazor/root/InstallerActivity.java`
- `pgrazor/root-installer/src/dev/pgrazor/root/RootModuleState.java`
- `pgrazor/root-installer/src/dev/pgrazor/root/RootStatus.java`
- `pgrazor/root-installer/test/RootToggleTest.java`
- `pgrazor/test/AccountProfileStoreTest.java`
- `pgrazor/test/AutoWalkTest.java`
- `pgrazor/test/ControlCooldownTest.java`
- `pgrazor/test/ControlEggInventoryTest.java`
- `pgrazor/test/ControlQuickBallOutcomeTest.java`
- `pgrazor/test/ControlSettingsReloadTest.java`
- `pgrazor/test/ControlSettingsTest.java`
- `pgrazor/test/ControlWildEventTest.java`
- `pgrazor/test/GameRoutesTest.java`
- `pgrazor/test/GiftBatchSettingsTest.java`
- `pgrazor/test/HotspotsTest.java`
- `pgrazor/test/LocalTimeClockTest.java`
- `pgrazor/test/LogExportTest.java`
- `pgrazor/test/NativeRuntimeTransportTest.java`
- `pgrazor/test/OneShotAutomationTest.java`
- `pgrazor/test/SettingsBackupRulesTest.java`
- `pgrazor/test/ShinyScanPreferencesTest.java`
- `pgrazor/test/ShundoPacingTest.java`
- `pgrazor/test/SmartCatchPreferencesTest.java`
- `pgrazor/test/dex_bridge_fixture.py`
- `pgrazor/test/test_account_restart_lifecycle.py`
- `pgrazor/test/test_compiled_gameplay.py`
- `pgrazor/test/test_control_java.py`
- `pgrazor/test/test_dialog_inputs_java.py`
- `pgrazor/test/test_game_update.py`
- `pgrazor/test/test_hotspots_java.py`
- `pgrazor/test/test_live_feed_java.py`
- `pgrazor/test/test_native_runtime_transport_java.py`
- `pgrazor/test/test_native_schemas.py`
- `pgrazor/test/test_one_shot_automation_java.py`
- `pgrazor/test/test_packaging.py`
- `pgrazor/test/test_rooted_packaging.py`
- `tools/dex_bridge/BridgeRewriter.java`
- `tools/hundo-feed/hundo-feed.env.example`
- `tools/hundo-feed/hundo-feed.service`
- `tools/hundo-feed/hundo_feed.py`
