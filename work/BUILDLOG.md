> Describes pgrazor-src (frame 23). Clean upstream base is pgrazor-main (frame 23, 145 files).

# BUILDLOG

> Reconstructed 2026-11-23 after the original `pgrazor-src` tree was deleted during final cleanup. This is a condensed record of the verified milestones, commands, exit codes, and APK outputs. It is not a byte-for-byte copy of the original log.

## Environment

- Windows, PowerShell, Python 3.12 (`py -3.12`), Java 21 Temurin, Node v22.
- SDK `C:\Users\nanin\AppData\Local\Android\Sdk`; NDK 27.3.13750724 and 29.0.14206865; platform android-36; build-tools 36.0.0.
- Env script: `work/env.ps1` (ANDROID_SDK_ROOT/HOME, ANDROID_NDK_HOME, PGRAZOR_ART_NDK, PGRAZOR_NATIVE_DEPS, PGRAZOR_ANDROID_PLATFORM, PGRAZOR_BUILD_TOOLS, keystore vars).
- Game input: `pgrazor/input/com.nianticlabs.pokemongo_0.437.0-2026110902_1arch_7b717b2c2f724a2e37e8f308e187da3f_apkmirror.com.apkm`.

## Toolchain and validation

| Step | Exit | Notes |
|---|---|---|
| `sdkmanager --licenses` | 0 | accepted |
| `py -3.12 -m pip install cmake==4.4.4 ninja==1.13.2` | 0 | |
| `sdkmanager "platforms;android-36" "build-tools;36.0.0" "ndk;27.3.13750724" "ndk;29.0.14206865"` | 0 | both NDKs verified |
| `py -3.12 -B tools/prepare_native.py --download` | 0 | pinned deps: LSPlant d8b5d1db, dex_builder ac7fb223, parallel_hashmap 0cd57d29, xz-embedded ae63ae3a, Dobby 0932d69c |
| `py -3.12 -B pgrazor/art_build.py --check` | 0 | |
| dex bridge jars download | 0 | `dexlib2-2.5.2.jar` etc. into `.artifacts/native-migration/dex-tools` |
| `py -3.12 -B tools/check.py` | 0 | 189 tests OK, 1 skipped; Android javac, native and node suites green |

## Root product

| Step | Exit | Notes |
|---|---|---|
| `py -3.12 -B pgrazor/rooted_installer.py --check` | 0 | |
| `py -3.12 -B pgrazor/rooted.py <apkm> --download --output dist/release` | 0 | `dist/release/PGRazor-Root.apk` (5,644,937 B); module `PGRazor-Root-module.zip` |
| keystore `D:\keys\mine.jks` | 0 | RSA 4096, alias `mine`, SHA-256 `9E:C9:D0:15:87:25:55:4F:E7:54:AE:A0:BD:E7:E5:D5:3E:A1:23:40:54:CF:FE:CB:E2:56:9E:8E:0D:F6:10:5B` |

## Non-root product

| Step | Exit | Notes |
|---|---|---|
| `py -3.12 -B pgrazor/nonroot.py --apk <apkm>` | 0 | run `pgrazor/build/nonroot/20261121-204706-1d73fe50` |
| `py -3.12 -B pgrazor/release_apk.py --run pgrazor/build/nonroot/20261121-204706-1d73fe50 --output pgrazor/build/release` | 0 | `pgrazor/build/release/PGRazor.apk` (186,183,361 B) |

## Deepwork passes

| Pass | Commit | Content |
|---|---|---|
| 1 (Sketch) | `6dc03df` | cooldown windows, FeatureSignals/FeatureStatus, flat map visuals |
| cooldown chart | `f70b5fc` | `CooldownState.MAX` 7200000→3600000; `MIN[]` halved; tests aligned |
| 2 (Structure) | `379954a` | FeatureStatus failure groups/domain counts; QuickMenu status line; MenuIcon PULSE/GIFT/EVOLVE |
| 3 (Detail) | — | live auto-transfer preview in SettingsPanel |

## B1-B3, E1, 4.2

| Item | Exit | Notes |
|---|---|---|
| B1-B3 auto-discard dry run | 0 | `AutoDiscardKeepTable.java`, `AutoDiscardPreview.java`; Control key; SettingsBackupRules entry; transport string slot 25; `FRAME_VERSION` 22→23; `ACTION_COUNT` 60→61; native `runtime_transport.h/.cpp`; SettingsPanel UI |
| B1-B3 check.py | 0 | 189 tests OK, 1 skipped |
| B1-B3 native rebuild | 0 | 45 native targets; run `pgrazor/build/nonroot/20261121-220924-50089471`; APK rebuilt |
| E1 account queue | 0 | `AccountQueue.java` model only (ordered, one active, encode/decode); no switch logic |
| 4.2 QuickMenu order | 0 | Map, Teleport, Feeds, Favorites, Hotspots, Research, Automation, Walk, Autowalk, In-game Routes, Switch account, Events, Hide overlay, Settings last |

## On-device verification (moto e13, Android 13, serial ZD222962WV, no root)

| Step | Exit | Notes |
|---|---|---|
| `adb install -r pgrazor/build/release/PGRazor.apk` | 0 | after uninstalling stock signature |
| launch + `pidof` | 0 | process alive |
| logcat PGRazor lines | 0 | `[native-transport-ready]` v23; `libpgrazor-core.so`, `libpgrazor-art.so` loaded |
| QuickMenu screenshot | 0 | order verified; status footer rendered |
| auto-discard UI + preset | 0 | master OFF; Raid Prep populates table; preset does not arm master |
| persistence across force-stop/relaunch | 0 | keep table and dry-run lines persisted; master still OFF |

## Known issues

- No root on the test device; tombstones unreadable.
- Oracle/council subagent models were unavailable during Deepwork; gates/design reviews were self-reviewed.
- Native C++ edits are limited to the user-required B1 slot-25 / frame-23 change.
- Final cleanup deleted `pgrazor-src` (and, due to case-insensitive paths, the working `pgrazor-main` clone). This clone was re-created from `https://github.com/arisuryohei911-dot/PGRazor` and docs were restored from the scratch copy.


## Research dossier Phase 1 (2026-11-23)

Docs-only pass. No APK build, no tools/check.py.

| Step | Exit | Notes |
|---|---:|---|
| Enumerate 147 Java files and 30,933 lines | 0 | 145 direct + 2 under `events/` |
| Hash and badge six input packages | 0 | Pinned APKM SHA-256 matches `docs/BUILDING.md:49` |
| Extract APKM base + ARM64 split | 0 | `base.apk` 2,249 entries; split 28 `.so` |
| DEX/native string scan | 0 | Play Integrity, mock location, root indicators, sensor surface |
| Parse binary game manifest | 0 | 49 permissions, 35 activities, 20 services, 8 providers, 31 receivers |
| Index 186 screenshots | 0 | All 720x1600 JPEG; unlabelled WhatsApp filenames |
| Write `pgrazor/research/JOURNAL.md` | 0 | Phase 0 freeze + Phase 1 findings + plan revision |
| Write `pgrazor/research/REVERSE_ENGINEERING.md` | 0 | 960 lines with appendices A-D |
| Append appendices from generated evidence | 0 | Java map, screenshot index, APK hashes, manifest components |

Known limits: static evidence only. No device, Perfetto, or live attestation.

## Research dossier Phase 2 (2026-11-23)

Docs-only pass. No APK build, no tools/check.py.

| Step | Exit | Notes |
|---|---:|---|
| `py -3.12 -m pip install androguard` | 0 | androguard 4.1.4; loguru noise suppressed with `logger.remove()` |
| Extract four DEX files from pinned APKM base | 0 | `classes.dex` 8,167,084 B through `classes4.dex` 3,088,544 B |
| `dex_scan.py` first run | 1 | `ClassAnalysis` has `.name`, not `.get_name()`; fixed |
| `dex_scan.py` rerun | 0 | located `PlayIntegrityService`, `LocationCompat`, Quago strings/invokes |
| `dex_xref.py` | 0 | PlayIntegrity native handoff, Quago `y0.a()`, `notifyLocationUpdate` |
| `dex_quago.py` | 0 | Quago lifecycle, root checks, Play Integrity token-provider path |
| `lib_scan.py` | 0 | extracted 28 `.so`; found `libQuagoTool.so`, cooldown/encounter strings |
| `apk_scan.py` | 0 | `classes2.dex` and `global-metadata.dat` Quago strings; `is_shiny` |
| `lib_terms.py` | 0 | RPC surface, scan settings, IV/shiny fields, sensor strings |
| Append Phase 2 section to `REVERSE_ENGINEERING.md` | 0 | Sections 11.1-11.9; title now Phases 1-2 |
| Append Phase 2 findings to `JOURNAL.md` | 0 | Belief changes and Phase 3 plan revision |
| Rewrite `.slim/deepwork/pgrazor-dossier/progress.md` | 0 | Pass 2 complete; next Phase 3 |

Key evidence added: `GameLocationDelivery` reflects the game's private `nativeLocationUpdate`; `PlayIntegrityService` hands tokens to `nativeAttestResponse`; Quago checks props/`su`/mounts/`test-keys`/Magisk and carries `quago_player_id`; `LocationCompat.isMock/setMock` have zero game invoke sites; cooldown and scan limits are server fields/settings.

Known limits: static evidence only. No device, Perfetto, live attestation, or runtime Quago trace.

## Research dossier Phase 3 (2026-11-23)

| Step | Exit |
|------|------|
| `py -3.12 -m pip install winocr` (already installed) | 0 |
| `py -3.12 -B C:\Windows\Temp\opencode\ocr_test.py "pgrazor\research\Pg_razor\WhatsApp Image 2026-11-23 at 7.58.04 PM.jpeg"` — smoke test, splash screen OCR (`... EST 8:33 am GMT-05:00 OFF Off ANNIVERSARY SCOPELY The Pokèmon Company EYPLORE`) | 0 |
| `py -3.12 -B C:\Windows\Temp\opencode\ocr_all.py` — 186 screenshots, outputs to `C:\Windows\Temp\opencode\phase3\ocr.json` | 0 |
| `py -3.12 -B C:\Windows\Temp\opencode\phase3\distill.py | Out-File -Encoding utf8 C:\Windows\Temp\opencode\phase3\distill.out` — per-app keyword scan | 0 |
| `py -3.12 -B C:\Windows\Temp\opencode\phase3\distill.out` read | 0 (154 lines read) |
| Write `pgrazor\research\REFERENCE_INDEX.md` | 0 |
| Append Phase 3 section to `pgrazor\research\JOURNAL.md` | 0 |
| Append `## Research dossier Phase 3` to `work\BUILDLOG.md` | 0 |
| Rewrite `.slim\deepwork\pgrazor-dossier\progress.md` (Pass 3 complete) | 0 |
| `git add -A; git commit -m "research: add Phase 3 reference index (per-app feature matrix)"` | 0 |

Static only; no device. OCR fidelity: quotes are winocr text; validated against the screenshots.

## Research dossier Phase 4 (2026-11-23)

| Step | Exit |
|------|------|
| `py -3.12 -B C:\Windows\Temp\opencode\phase4_journal.py` (writes JOURNAL.md Phase 4 + progress.md) | 0 |
| `git add -A; git commit -m "research: add Phase 4 app status, kill-looks and tier verification"` | 0 |

| App | Status | Key sources |
|-----|--------|-------------|
| Original_app | A control | vanilla (12-min cooldown, radar filters) |
| PG_Sharp | C | joystick, spoof, storage IV/Shiny/Hundo, GPX, feeds, auto battle enhancers, incubator, bag auto-clean |
| Pg_Razor | B | joystick, double-tap teleport, radar, cooldown history, deploy, PPD menu |
| PG Delta | B | joystick, double-tap teleport, radar, autowalk, cooldown burst 30/120s, auto spin, IV badges |
| Rasiel | B | joystick, double-tap teleport, radar Distance/Refresh, favorites radar, auto walk car 60km/h, Shundo, cooldown timers, field research, auto spin/transfer, bag limits |
| Hush | A | joystick, GPS spoof, IV auto-transfer |

Ranked kill looks appended to JOURNAL: Hush transfer-bursts; PG_Sharp GPX/HUD chains; cooldown-history chains; auto-spin+radar coverage; auto-transfers general.

UNVERIFIED: Play Integrity verdict (native), Quago runtime, sensor cross-check, cooldown clamp, battery.

## Research dossier Phase 5 (2026-11-23)

| Step | Exit |
|------|------|
| Write `pgrazor\research\DETECTION_SPEC.md` (0-6) | 0 |
| Append Phase 5 section to `pgrazor\research\JOURNAL.md` | 0 |
| Rewrite `.slim\deepwork\pgrazor-dossier\progress.md` (pass 5/7) | 0 |
| Append `## Research dossier Phase 5` to `work\BUILDLOG.md` | 0 |
| `git add -A; git commit -m "research: add Phase 5 detection spec"` | 0 |

## Research dossier Phase 6 (2026-11-23)

| Step | Exit |
|------|------|
| Write `pgrazor\research\ARCHITECTURE.md` (3-layer matrix, diagram, packages, SpooferState, anti-cheat, performance, migration, unknowns) | 0 |
| Write `pgrazor\research\HOT_PATH_PSEUDOCODE.md` (delivery, cooldown gate, speed cap, double-tap, drift, shadowing) | 0 |
| Append Phase 6 section to `pgrazor\research\JOURNAL.md` | 0 |
| Rewrite `.slim\deepwork\pgrazor-dossier\progress.md` (pass 6/7) | 0 |
| Append `## Research dossier Phase 6` to `work\BUILDLOG.md` | 0 |
| `git add -A; git commit -m "research: add Phase 6 architecture and hot-path pseudocode"` | 0 |

## Research dossier Phase 7 (2026-11-23)

| Step | Exit |
|------|------|
| Write `pgrazor\research\TIER_DECISION.md` (verdict + scope table + evidence matrix) | 0 |
| Append Phase 7 section to `pgrazor\research\JOURNAL.md` | 0 |
| Rewrite `.slim\deepwork\pgrazor-dossier\progress.md` (pass 7/7) | 0 |
| Append `## Research dossier Phase 7` to `work\BUILDLOG.md` | 0 |
| `git add -A; git commit -m "research: add Phase 7 tier decision"` | 0 |

## UI / contracts / validation Phase U (2026-11-24)

| Step | Exit |
|------|------|
| Read TIER_DECISION, REFERENCE_INDEX, ARCHITECTURE, DETECTION_SPEC, HOT_PATH_PSEUDOCODE, JOURNAL tail | 0 |
| Write `pgrazor\research\UI_SPEC.md` (scope gate, nav, bubble gestures, 10 screens, density, citations) | 0 |
| Amend `pgrazor\research\TIER_DECISION.md` section 4 + add section 7 product scope (5 rows moved) | 0 |
| Append Phase U section to `pgrazor\research\JOURNAL.md` (`py -3.12 -B work\journal_u.py`) | 0 |
| `git add -A; git commit -m "research: add Phase U UI specification and product scope"` | 0 (b1607da) |

## UI / contracts / validation Phase C (2026-11-24)

| Step | Exit |
|------|------|
| Write `pgrazor\research\CODE_CONTRACTS.md` (state, 8 interfaces, JNI/Zygisk, per-feature matrix, previews) | 0 |
| Generate `pgrazor\research\stubs\` (27 files: 15 Kotlin main, 10 tests, module.cpp, README) | 0 |
| `py -3.12 -B work\check_contracts.py` (18 fields / 50 types / 10 screens / 10 tests) | 0 |
| `Get-Command kotlinc` | not found (compiler check deferred) |
| Amend `pgrazor\research\ARCHITECTURE.md` sections 3-6, add section 11 | 0 |
| Append Phase C section to `pgrazor\research\JOURNAL.md` (`py -3.12 -B work\journal_c.py`) | 0 |
| `git add -A; git commit -m "research: add Phase C code contracts and stub tree"` | 0 |

## UI / contracts / validation Phase V (2026-11-24)

| Step | Exit |
|------|------|
| Read `DETECTION_SPEC.md`, `TIER_DECISION.md`, `CODE_CONTRACTS.md`, `UI_SPEC.md`, Journal tail | 0 |
| `git status --porcelain; git log -3 --oneline` (baseline: `1d7df3c`, clean) | 0 |
| `adb devices -l` | 0 (empty list) |
| `py -3.12 -B work\check_contracts.py` (`OK fields=18 types=50 screens=10 tests=10`) | 0 |
| `rg -n "moveTo\(\|hush-GPS\|providerName\|setMock\|tryAcquire" ...` (gate/provider check) | 0 |
| `Get-ChildItem -Recurse pgrazor/research/stubs` (27 files) | 0 |
| `git ls-files pgrazor/research` (U/C deliverables tracked) | 0 |
| Fetch `https://developer.android.com/google/play/integrity/verdicts` | 0 (tool success) |
| Fetch `https://developer.android.com/google/play/integrity/standard` | 0 (tool success) |
| Fetch `https://developer.android.com/reference/android/location/Location#isMock()` | 0 (tool success) |
| `Get-Command kotlinc` | 1 (`kotlinc not found`; E0.6 BLOCKED) |
| Write `pgrazor\research\VALIDATION.md` (E0.1-E0.6, E1-E14, summary, ceiling note) | 0 |
| Amend `pgrazor\research\DETECTION_SPEC.md` (add §7 validation status) | 0 |
| Amend `pgrazor\research\TIER_DECISION.md` (replace §6 open risks with experiment table) | 0 |
| Amend `pgrazor\research\ARCHITECTURE.md` (add §12 validation status) | 0 |
| Append Phase V section to `pgrazor\research\JOURNAL.md` | 0 |
| `git add ...; git commit -m "research: add Phase V validation ledger"` | 0 (847dd3b) |
| `git add ...; git commit -m "research: mark detection spec validation status"` | 0 (43c8082) |
| `git add ...; git commit -m "research: mark tier decision validation status"` | 0 (fda6cf5) |
| `git add ...; git commit -m "research: link architecture to validation ledger"` | 0 (ff16417) |

Phase V result: 5 desk checks CONFIRMED (E0.1-E0.5), 1 desk check BLOCKED
(E0.6, no Kotlin compiler), 14 device experiments BLOCKED (no attached device),
0 REFUTED. No IN/LATER/OUT row moved and no runtime claim was rewritten.

## Import jpitty upstream v0.3.13 (2026-12-05)

Source: `https://github.com/jpitty03/PGRazor`, branch `main`, HEAD
`a4bb16a49f17a5c5cd5edebf60268bdca7cb760f` ("Prepare v0.3.13 release notes",
2026-12-04). Local code is replaced with that tree; only our analysis and
knowledge is restored on top.

| Step | Exit |
|------|------|
| `git ls-remote https://github.com/jpitty03/PGRazor.git HEAD refs/heads/main` | 0 (`a4bb16a4...`) |
| `git clone https://github.com/jpitty03/PGRazor.git C:\Windows\Temp\opencode\jpitty-pgrazor` | 0 |
| Backup analysis: `robocopy` research/docs/work/.slim to `C:\Windows\Temp\opencode\pgrazor-analysis-backup-20261205` | 1 (success) |
| `git remote add jpitty https://github.com/jpitty03/PGRazor.git` | 0 |
| `git fetch jpitty main` | 0 |
| `git read-tree --reset -u jpitty/main` | 0 |
| Restore analysis: `robocopy` backup -> `pgrazor\research`, `docs`, `work`, `.slim`; copy `AGENTS.md` | 1/3/1/0 (success) |
| `git checkout jpitty/main -- docs` (keep jpitty's updated shared docs; our analysis-only docs stay untracked) | 0 |
| Merge analysis ignores into `.gitignore` (`.slim/deepwork/`, research zips, five corpus dirs) | 0 |
| `git add -A; git add -f AGENTS.md; git commit -m "import: jpitty PGRazor v0.3.13 (a4bb16a)"` | 0 (`aa51e39`) |
| `git diff --name-status jpitty/main` (verify only analysis/knowledge differs) | 0 (50 files, all analysis + .gitignore + AGENTS) |

Imported tree: VERSION `0.1.8`, `FRAME_VERSION = 28`, `ACTION_COUNT = 60`,
180 Java files under `pgrazor/src/dev/pgrazor` (local previous: frame 23,
145 files). Preserved analysis: `pgrazor/research/*.md` + `stubs/` + screenshot
corpora and zips, `docs/` analysis-only files, `work/BUILDLOG.md`,
`work/FEATURES.md`, `work/check_contracts.py`, `AGENTS.md`.

**Scope note:** the preserved analysis describes the pre-import frame-23 tree.
It is kept as knowledge, not as a statement about jpitty v0.3.13; re-validate
UI_SPEC/CODE_CONTRACTS/VALIDATION against frame 28 before using them for code.

## Repository inventory and complete dossier (2026-12-05)

Full text record of the imported tree plus the preserved knowledge.

| Step | Exit |
|------|------|
| `py -3.12 -B C:\Windows\Temp\opencode\make_inventory.py` | 0 (`files=2327 bytes=1223641503 java_files=182 java_lines=39448`) |
| `py -3.12 -B C:\Windows\Temp\opencode\make_delta.py` | 0 (`added=115 removed=3 modified=192 java_added=36 java_removed=1 java_modified=45`) |
| `py -3.12 -B C:\Windows\Temp\opencode\build_dossier.py` | 0 (dossier generated) |
| `py -3.12 -B -c` char/line count | 0 (see dossier header for final scale) |

Outputs in `work/INVENTORY/`: `PGRAZOR_COMPLETE_DOSSIER.md` (1.18 MB),
`KNOWLEDGE_BASE.md` (419 KB), `FILE_TREE.txt`, `FILE_MANIFEST.tsv` (SHA-256
per file), `DIRECTORY_SUMMARY.md`, `EXTENSION_SUMMARY.md`, `JAVA_INDEX.md`,
`DOCS_INDEX.md`, `DELTA_v0.3.13_vs_frame23.md`, `README.md`.

The dossier covers: identity and pinned facts; top-level layout; directory and
extension summaries; the full 2,327-path tree with sizes; the Java index (182
files); the native index (445 files); the tools index; website/CI/assets; the
delta against the analysed frame-23 tree; all release notes; the top-level and
upstream `docs/` files verbatim; the full pre-import analysis corpus; the
analysis-only docs; work artifacts; `AGENTS.md`; process notes; the SHA-256
manifest; git history; and the verified/unverified status table.

Commit: `56b8879` (12 files, 30,242 insertions).
Follow-up: corrected the dossier's product description (public source repo, not
closed-source) and regenerated.

Finding: `pgrazor/input/` holds the 0.437.0 APKM but
`pgrazor/native/schema/game/current.json` selects `0.441.0.json`. The 0.437.0
profile exists; a non-root build from the local input needs a profile switch
and binding regeneration, or a 0.441.0 package. Noted in dossier section 20.

## Phase 0R-3R audit (2026-12-05)

| Step | Exit |
|---|---|
| `git log --oneline -30; git status --porcelain; git remote -v` | 0 (HEAD `4d5c243`, clean) |
| `Get-Content pgrazor/VERSION` | 0 (`0.1.8`) |
| `Get-ChildItem pgrazor/input` | 0 (six packages; one game APKM) |
| `Get-Content pgrazor/native/schema/game/current.json` | 0 (`0.441.0.json` before fix) |
| `Get-FileHash <apkm> -Algorithm SHA256` | 0 (`5be1ff372d8a3aa1c9ce9f4014b3825119086feaf71aae6b0538636acafebdd3`) |
| `py -3.12 -B tools/game_update.py generate --check` (0.441.0) | 0 (`Game 0.441.0: 6 outputs checked`) |
| edit `current.json` -> `0.437.0.json` | 0 |
| `py -3.12 -B tools/game_update.py generate` | 0 (`Game 0.437.0: 6 outputs generated`) |
| `py -3.12 -B tools/game_update.py verify-input <apkm>` | 0 (`identity_verified: true`, `gameplay_verified: false`) |
| `py -3.12 -B tools/game_update.py generate --check` | 0 (`Game 0.437.0: 6 outputs checked`) |
| `git diff --stat` after generate | 0 (7 files, +756/-735) |
| `git commit -m "baseline: retarget game profile to 0.437.0 (input-verified)"` | 0 (`13401ab`) |
| `git merge-base 3b0c45a a4bb16a` | 0 (`c998ed1`) |
| `git diff --stat 3b0c45a..a4bb16a -- <location/cooldown/scan paths>` | 0 (see `BASELINE.md` §4) |
| `git diff jpitty/main --name-status` | 0 (analysis only; no code difference) |
| read `GameLocationDelivery.java`, `MotionEngine.java`, `Cooldown.java`, `TeleportDialog.java`, `LocationState.java` | 0 |
| read `NearbyController.java`, `NearbyFeeds.java`, `PogoFeedClient.java`, `PogoFeedData.java`, `shiny_scan_policy.h` | 0 |
| read `transfer_execution.h/.cpp`, `encounter_host.cpp`, `transfer_policy.h` | 0 |
| read `docs/ROOTED.md`; grep `Shamiko|PIF|DenyList|Zygisk Next|NeoZygisk` | 0 (docs only) |
| write `BASELINE.md`, `AUDIT_CHECKLIST.md`, `AUDIT.md`, `BACKLOG.md` | 0 |
| append `JOURNAL.md` phases 0R-3R | 0 |
| `py -3.12 -B work/check_contracts.py` | 0 (`OK fields=18 types=50 screens=10 tests=10`) |
| `git add ...; git commit -m "audit: phase 0R-3R baseline, checklist, findings, backlog"` | 0 (`d7ded2b`) |

Baseline triple: product `0.1.8`, game `0.437.0` / `2026110902`, profile
`0.437.0.json`, frame `28`, 60 actions. Input SHA-256 matches the profile.
`gameplay_verified` remains false; no runtime pass was run.

Audit result: 0 distinct cooldown gates; rules 1, 9 and 10 ABSENT; rules 2, 3,
5, 6, 7 and 8 VIOLATED; rule 4 SATISFIED. 16 findings in `AUDIT.md`, 10
SUSPECTED items carried separately. No APK build was run; the version triple
is green but gameplay compatibility is still unverified.

