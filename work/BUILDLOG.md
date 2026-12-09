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


## P0 audit of the published fork and v0.3.14 — 2026-12-07

### Revisions and evidence

The workspace was clean at `6163c4c`, on `main`, 25 commits ahead of its local `origin/main`. Its origin is `arisuryohei911-dot/PGRazor`. The brief names [Uppala-mahesh/PGRazor](https://github.com/Uppala-mahesh/PGRazor). I audited that public fork from an isolated temporary clone. Both public main branches pointed to `8ba0c87`. Four review branches were published. The longest, [review/overnight-quality](https://github.com/Uppala-mahesh/PGRazor/tree/a7e0480), contains the twelve matching subjects and six later fixes. GitHub returned HTTP 422 for all twelve original abbreviations and Git could not resolve any in the workspace or the public clone. Each mapping below is by subject and sequence. Exact patch identity requires the original branch or a Git bundle containing it.

The [release tag](https://github.com/jpitty03/PGRazor/releases/tag/v0.3.14) and the non-root [build receipt](https://github.com/jpitty03/PGRazor/releases/download/v0.3.14/build-info.json) identify `8dcd2629f66b1c4f4739a61db451ee43834b7ac0`. The receipt declares game `0.441.0` / `2026120302`. Upstream main is three commits ahead. The workspace selects `0.437.0.json`. APK provenance was checked against release metadata only. The latest [fork CI run](https://github.com/Uppala-mahesh/PGRazor/actions/runs/47738457017) at `a7e0480` passed the offline gate, source suite, Android controls compilation and Root installer compilation. Six fork workflow runs were listed. The [upstream PR search](https://github.com/jpitty03/PGRazor/pulls?q=is%3Apr+author%3AUppala-mahesh) returned zero PRs by that author. Device execution, DEBUG native behavior and independent review remain UNKNOWN without corresponding evidence.

### Twelve-commit audit

Java filenames below are under `pgrazor/src/dev/pgrazor/` unless otherwise specified. Each linked revision contains the diff reviewed. The VERIFIED column distinguishes observed output, source-level behavior, and test coverage.

| CLAIMED original | VERIFIED public revision | Finding, affected state and evidence |
|---|---|---|
| `e13a08f` lifecycle fixture | [596c272](https://github.com/Uppala-mahesh/PGRazor/commit/596c272) | **Reproduced on JDK 21.** When the synthetic resource calls teardown during start, the fixture calls stop and then reports ready. Observed `stops=1, ready=true`. `fixtures/android-lifecycle/FixtureLifecycle.java:36–37,50–54`. Its README line 7 excludes it from both app flavors. |
| `584e575` account search | [b7c58a4](https://github.com/Uppala-mahesh/PGRazor/commit/b7c58a4) | **Inherited display mismatch.** Rename a profile to a label with leading or trailing spaces. The store trims it, but the open dialog displays the raw submitted value until reopened. Search normalizes whitespace. `AccountsDialog.java:55`, `AccountProfileStore.java:234,394–397`. No distinct filter failure established. |
| `82d64ad` IV card preview | [997c017](https://github.com/Uppala-mahesh/PGRazor/commit/997c017) | **No functional defect established.** The formatter test compiles the model at `pgrazor/test/test_iv_card_preview_java.py:16`. Rendering, tapping Save and reopening the dialog are outside that test. The dialog saves the preset at `IvCardPreviewDialog.java:74–75`. |
| `fcd30df` feed panes | [9bbde24](https://github.com/Uppala-mahesh/PGRazor/commit/9bbde24) | **Wrong names in comparison.** With a raw dex-number label and a loaded species dictionary, the regular row shows a species name. Both comparison panes receive the raw label, and the alphabetical pane sorts that raw text. `PogoFeedDialog.java:677,1321,1571–1575`. Still present at the review tip. |
| `1a5a3c2` durability and privacy | [0fde345](https://github.com/Uppala-mahesh/PGRazor/commit/0fde345) | **Incomplete privacy coverage.** A custom replacement username survives the settings projection and enters a diagnostic bundle when settings are included. `Control.java:1498–1504`, `LogExport.java:28,83`. The fork removes the key in [cdd57f9](https://github.com/Uppala-mahesh/PGRazor/commit/cdd57f9). |
| `76f2f63` release verifier | [5222a38](https://github.com/Uppala-mahesh/PGRazor/commit/5222a38) | **Reproduced on Windows.** The test compares equivalent paths as case-sensitive strings. Another fixture normalizes a ZIP member name before the verifier sees it. Lines 52 and 151–152 in `pgrazor/test/test_release_consumer.py`. At `bc161ab`, 2 of 15 tests failed. At `a7e0480`, all 17 passed. Separately, the original JSON reader lacked a depth check at `tools/release_validation_json.py:23`, addressed in `a3dd611`. |
| `69ed7b8` match count and Clear | [97ccf2d](https://github.com/Uppala-mahesh/PGRazor/commit/97ccf2d) | **No distinct defect established.** Clear resets the field at `AccountsDialog.java:118`. Positive matches and the empty state are handled separately at lines 153–158. The account-dialog host suite passed at the review tip. |
| `a086efe` backup review | [9a0a85f](https://github.com/Uppala-mahesh/PGRazor/commit/9a0a85f) | **A reviewed backup can contain invalid trailing text inside a favorites or filter string.** Outer parsing and validation run at `SettingsBackup.java:143–147`. The embedded-field parser accepts the first value at `SettingsBackupRules.java:112,134`. Fixed in [09cbde1](https://github.com/Uppala-mahesh/PGRazor/commit/09cbde1). A separate ownership race remains below. |
| `b77ec83` notification sample and search | [8f64fb1](https://github.com/Uppala-mahesh/PGRazor/commit/8f64fb1) | **Dialog teardown gap.** The sample is shown without storing its dialog at `SettingsPanel.java:863–866`. Calling the panel's `close()` while it is open does not dismiss that child through the tracked-dialog list at lines 1006–1009. Source verified. Activity destruction and visible window behavior remain untested. |
| `66692ea` offline gate | [9dde9d7](https://github.com/Uppala-mahesh/PGRazor/commit/9dde9d7) | **False CI failure on Windows.** The workflow runs on Windows and invokes the gate at `.github/workflows/ci.yml:10,37`. Its consumer suite includes the two platform-sensitive assertions above. The gate correctly propagates their failure. Fixing the fixtures cleared it while preserving strict failure handling. |
| `760a429` manual ledger | [2ffa3cc](https://github.com/Uppala-mahesh/PGRazor/commit/2ffa3cc) | **Unreadable ledger screen for some persisted timestamps.** The reader accepts the full Java Instant range at `DefenderCoinLedger.java:159,161`. Computing the ripe time at line 31 can overflow when displaying an entry near the upper limit. The fork bounds timestamps in [3837387](https://github.com/Uppala-mahesh/PGRazor/commit/3837387). A formatted clipboard summary already exists at `DefenderCoinLedgerDialog.java:211`. |
| `fcbe9cd` ledger in gate | [bc161ab](https://github.com/Uppala-mahesh/PGRazor/commit/bc161ab) | **No new gate defect established.** `tools/check_reviewable.py:20` registers the ledger test. `pgrazor/test/test_defender_coin_ledger_java.py` compiles the model and fixture. It cannot establish Android dialog or storage behavior. The ledger host suite passed at the review tip. |

### Upstream findings and fix order

Priority is a qualitative estimate of impact and likelihood from the reachable state. The evidence is source inspection unless a host test is identified. Shipped line references use [v0.3.14](https://github.com/jpitty03/PGRazor/tree/8dcd2629).

| Rank and proposed fix | CLAIMED impact and likelihood | VERIFIED site and triggering state |
|---|---|---|
| 1. Remove identifying display labels from support bundles | High privacy impact when someone shares a bundle with settings. Deterministic for an included custom label. | [Control.java line 1494](https://github.com/jpitty03/PGRazor/blob/8dcd2629/pgrazor/src/dev/pgrazor/Control.java#L1494) builds a diagnostic projection that retains the custom value. [LogExport.java line 28](https://github.com/jpitty03/PGRazor/blob/8dcd2629/pgrazor/src/dev/pgrazor/LogExport.java#L28) serializes every projected key. Present in shipped source and upstream main. The review branch already has the settings fix. |
| 2. Bind backup writes and rollback to the reviewed owner | High impact for shared favorites, narrower concurrency window. | The fork checks the owner at [SettingsBackup.java line 186](https://github.com/Uppala-mahesh/PGRazor/blob/9a0a85f/pgrazor/src/dev/pgrazor/SettingsBackup.java#L186), then resolves destinations during the multi-group write and again during rollback. [AccountProfiles.java line 126](https://github.com/Uppala-mahesh/PGRazor/blob/9a0a85f/pgrazor/src/dev/pgrazor/AccountProfiles.java#L126) changes the main account asynchronously, and line 138 resolves the favorites owner at use time. A change between those operations can redirect a write or rollback. The shipped restore also resolves destinations during its write loop. Interleaving verified in source. Device incidence UNKNOWN. |
| 3. Preserve the previous diagnostic export until replacement succeeds | Loss of the user's last good export. Requires a failed replacement or interruption. | [LogExport.java lines 143–144](https://github.com/jpitty03/PGRazor/blob/8dcd2629/pgrazor/src/dev/pgrazor/LogExport.java#L143) deletes the destination before renaming its replacement. If the rename fails, the former export is gone. Both revisions and the latest review branch retain this sequence. |
| 4. Preserve cooldown history after a read failure | Local history can be lost after a transient storage fault. Frequency UNKNOWN. | On a fresh process, [Cooldown.java line 23](https://github.com/jpitty03/PGRazor/blob/8dcd2629/pgrazor/src/dev/pgrazor/Cooldown.java#L23) silently ignores read errors. A later successful record/save at lines 28–29 can replace existing history using the newly initialized list. The timer is a local estimate. |
| 5. Qualify remote shiny reports and reuse the row's displayed name | Users get a misleading visual status on each affected provider row. The fork's two-pane view can also show a different name for the same entry. | [PogoFeedData.java lines 397 and 413](https://github.com/jpitty03/PGRazor/blob/8dcd2629/pgrazor/src/dev/pgrazor/PogoFeedData.java#L397) derives the sparkle from provider JSON. Upstream main has the same code. [df7f97f](https://github.com/Uppala-mahesh/PGRazor/commit/df7f97f) qualifies the status on the fork. The separate comparison-label defect remains at the review tip. |
| 6. Reject malformed embedded backup fields upstream | Invalid content passes backup review or import. Requires a malformed backup. | [SettingsBackupRules.java line 112](https://github.com/jpitty03/PGRazor/blob/8dcd2629/pgrazor/src/dev/pgrazor/SettingsBackupRules.java#L112) validates the first embedded filter value. Line 134 accepts the favorites array without checking consumption of the full field. The review branch already contains a regression fix. |

The upstream tracker lists [background Pokémon blue screen #28](https://github.com/jpitty03/PGRazor/issues/28). It remains a reported symptom. Attribution to a release, native path or specific source line is UNKNOWN pending matching device evidence. No gameplay benchmark or APK installation was run in P0.

### Version-sensitive data

The release and upstream main select `pgrazor/native/schema/game/current.json` for the app-version profile. League rankings and base stats use `pgrazor/native/schema/pvp/snapshot.json` and `provenance.json`, converted by `tools/pvp_data.py` to `pgrazor/native/pvp_data.h` and consumed by `pvp_rank.cpp`. Those inputs have an independent update schedule. `CooldownState.java:5–7` holds the local estimate table. Event-specific settings live in `pgrazor/src/dev/pgrazor/events/`. The manual ledger estimate lives in `DefenderCoinLedger.java`. This is the inventory identified in this review. Exact coverage of all game constants and a live-client version across distribution channels remain UNKNOWN.

The published event calendar gives December 7 at 20:00 local for the end of Tropical Paradise, December 12–13 for Community Day and December 22–28 for Winter Holiday. These dates had no bearing on host fixture outcomes. [Tropical Paradise](https://pokemongo.com/en/news/tropical-paradise-2026) · [Community Day](https://www.pokemongo.com/news/community-day-december-2026) · [Winter Holiday](https://pokemongo.com/news/winter-holiday-2026) · [Season attack updates](https://pokemongo.com/news/go-battle-league-daydream-destinations)

### Execution record

| Check | Exit or service result |
|---|---|
| Read existing BUILDLOG, attachment, architecture, workflows, Git status, remotes and branch history | 0 |
| Resolve requested 12 abbreviated commits in the workspace and public clone | 1 per ID |
| First remote lookup inside restricted shell | 1, DNS unavailable |
| Read public refs and temporary clone, then fetch release tag | 0 |
| GitHub lookup of original twelve commit IDs | HTTP 422 per ID |
| Diff published branch and shipped tag, inspect sources and read public release, issues, PR and CI records | 0 for Git and API shell commands |
| Historical consumer verifier on Windows, Python 3.12, bc161ab | 1, 15 tests, 2 failures |
| Updated consumer verifier on the same host, a7e0480 | 0, 17 tests passed |
| Ledger, account search, feed panes, IV preview, backup preview and settings search host suites at a7e0480 | 0 for each of six suites |
| Standalone synthetic reentrancy check on JDK 21 | 0, observed stops=1 and ready=true |
| P0 scope | Findings only. No implementation commit, push, device run or new APK. |


## Verified diagnostic replacement and run-log UI — 2026-12-07

| Completed step | Exit |
|---|---:|
| Read existing BUILDLOG; inspect PR 47 delta, both export paths and UI callers; query fork heads | 0 |
| Confirm OpenCode v2.4.5 and available opencode/hy4-flash-free route with opencode models | 0 |
| Synthetic-only free-model request and one retry; rate-limited, no review returned | 1 each (HTTP 429) |
| Create separate worktree and branch codex/verified-log-export from 50f9663 | 0 |
| Add unique staged copy, digest verification before atomic move, corruption/retry test, search and UI copy | 0 |
| py -3.12 -B -m unittest discover -s pgrazor/test -p test_log_export_java.py | 0 |
| py -3.12 -B -m unittest discover -s pgrazor/test -p test_settings_search_java.py | 0 |
| git diff --cached --check and commit 85c9ff2 | 0 |
| py -3.12 -B pgrazor/build.py; Android controls preview | 0 |
| SDK 36.0.0 apksigner verify pgrazor/build/pgrazor-preview.apk | 0 |
| Push and verify fork-only feature branch; PR 47 head remains 50f9663 | 0 |

Preview SHA-256: B712D522CF7D5D6891BDAB2CF9D98E3BA317D8E561658780AF801CCC8FCB4043. Device and emulator execution were not performed. No new PR opened.

## Test APK build from Uppala-mahesh/PGRazor (2026-12-07)

Source fork `https://github.com/Uppala-mahesh/PGRazor`, branch `main`, HEAD
`8ba0c877737d407098bac0c483cb0a0004689ce9` (v0.3.14 plus three commits).
Clone: `C:\Windows\Temp\opencode\uppala-pgrazor-1207`.

| Completed step | Exit |
|---|---:|
| `py -3.12 -B tools/game_update.py verify-input pgrazor/input/game.apkm` | 0 |
| `py -3.12 -B tools/prepare_native.py --download --cache pgrazor/build/native/deps` | 0 |
| `py -3.12 -B pgrazor/art_build.py --check` | 0 |
| `py -3.12 -B pgrazor/nonroot.py --apk pgrazor/input/game.apkm` (missing dexlib2) | 1 |
| `py -3.12 -B pgrazor/nonroot.py --apk pgrazor/input/game.apkm --download-runtime` | 0 |
| `py -3.12 -B pgrazor/release_apk.py --run pgrazor/build/nonroot/20261207-172532-19f6f133 --output pgrazor/build/release` | 0 |
| `apksigner verify --print-certs pgrazor/build/release/PGRazor.apk` | 0 |
| `aapt2 dump badging pgrazor/build/release/PGRazor.apk` | 0 |

APK: `D:\Parker\Sandbox\pgrazor-main\pgrazor\build\release\PGRazor.apk`
Size: 188,063,007 bytes
SHA-256: `873a184a7297d85cdcd8828f413a14ec773ef9e0e7bf81f5ae5853e30bada0c3`
Package: `com.nianticlabs.pokemongo`, version `0.441.0`, version code `2026120302`
Signature: `CN=PGRazor Local Development`
`build-info.json`: `device_tested: false`; `game_acceptance: UNTESTED`.
No device or emulator run was performed.

## All-features test APK (2026-12-07)

Branch `test/all-local-tools` imported from `review/consolidated-local-tools` @ `fcc01ad` (local commit `1286c42`). Includes all six local tools: Defender coin ledger, Rally checklist, Card format preview, Account search, Two feed panes, Notification preview.

| Step | Exit |
|------|------|
| `py -3.12 -B -m unittest discover -s pgrazor/test -p test_accounts_dialog_java.py` | 0 |
| `py -3.12 -B -m unittest discover -s pgrazor/test -p test_feed_panes_java.py` | 0 |
| `py -3.12 -B -m unittest discover -s pgrazor/test -p test_defender_coin_ledger_java.py` | 0 |
| `py -3.12 -B -m unittest discover -s pgrazor/test -p test_rally_checklist_java.py` | 0 |
| `py -3.12 -B -m unittest discover -s pgrazor/test -p test_iv_card_preview_java.py` | 0 |
| `py -3.12 -B -m unittest discover -s pgrazor/test -p test_settings_search_java.py` | 0 |
| `py -3.12 -B -m unittest discover -s pgrazor/test -p test_overlay_drag_handle_java.py` | 0 |
| `py -3.12 -B work/check_contracts.py` | 0 (`OK fields=18 types=50 screens=10 tests=10`) |
| `py -3.12 -B pgrazor/nonroot.py --apk pgrazor/input/game.apkm --download-runtime` | 0 (run `20261207-181928-0a363b3e`) |
| `py -3.12 -B pgrazor/release_apk.py --run 'pgrazor\build\nonroot\20261207-181928-0a363b3e' --output 'pgrazor\build\release-all-tools'` | 0 |
| `apksigner verify --print-certs` | 0 |
| DEX feature-string check (`DefenderCoinLedger`, `RallyChecklist`, `IvCardPreview`, `LocalNotificationPreview`, `FeedPaneSnapshot`, `Search accounts`, `Two-pane preview`, `Compare loaded`) | all true |
| `adb devices -l` | `ZD222962WV` offline, then absent; install not possible |

APK: `PGRazor-all-tools.apk`, 188,099,871 bytes, SHA-256 `1304eb8f231e353593527a655762e8145368c6533c7238eae80ba700cc81ae71`. Package `com.nianticlabs.pokemongo`, version `0.441.0` / code `2026120302`, signer `CN=PGRazor Local Development` (cert SHA-256 `b0ca7214a4905f7081a769b9452a4e5455040b2aad745f4adea0332e798b770e`). Device-tested: false; game acceptance: UNTESTED.

### Device install (2026-12-07)

| Step | Exit |
|------|------|
| `adb devices -l` | 0 (`ZD222962WV device product:sabahl_gin model:moto_e13`) |
| `adb -s ZD222962WV uninstall com.nianticlabs.pokemongo` | 1 (`DELETE_FAILED_INTERNAL_ERROR`; package was not installed) |
| `adb -s ZD222962WV install PGRazor-all-tools.apk` | 0 (`Success`) |
| `adb -s ZD222962WV shell am start -n com.nianticlabs.pokemongo/com.nianticproject.holoholo.libholoholo.unity.UnityMainActivity` | 0 |
| `adb -s ZD222962WV shell pidof com.nianticlabs.pokemongo` | `7266` |
| `adb -s ZD222962WV logcat -d -t 500` | `PGRazorBuddyEP: Off EP=-1 excited=0`; `PGRazor`; no crash |

Installed and launched on the Moto E13. The only launchable activity is
`com.nianticproject.holoholo.libholoholo.unity.UnityMainActivity`;
`com.unity3d.player.UnityPlayerActivity` is not exported and returns a
`SecurityException`. The app reached the Google account chooser and stayed
running. The earlier `monkey` run reported old tombstones from Nov 26-Dec 1,
not a crash from this build.

## Upstream v0.3.16 import; local feature removal (2026-12-09)

Upstream `jpitty03/PGRazor` v0.3.16 = commit `51cc497`. The six local feature
commits (`b7c58a4`, `997c017`, `9bbde24`, `2ffa3cc`, `cc4fd90`, `8f64fb1`)
are not ancestors of v0.3.16. Local tree was reset to v0.3.16, with only our
analysis/knowledge restored.

| Step | Exit |
|------|------|
| `git fetch --all --prune` | 0 |
| Backup analysis: `robocopy` research/docs/work/.slim to `C:\Windows\Temp\opencode\pgrazor-analysis-backup-20261209` | 1/1/1/1 (success) |
| `git branch backup/pre-v0.3.16`; `git tag backup-pre-v0.3.16` | 0 |
| `git switch main` | 0 |
| `git read-tree --reset -u 51cc497` | 0 |
| Restore analysis: `robocopy` backup -> `pgrazor\research`, `docs`, `work`, `.slim`; copy `AGENTS.md` | 1/1/1/0 (success) |
| Merge analysis ignores into `.gitignore` | 0 |
| `git add -A; git add -f AGENTS.md; git commit -m "import: upstream v0.3.16 (51cc497); remove local tools"` | 0 (`18b26c9`, 136 files, +7651/-1149) |
| `git diff --name-status 51cc497` | 0 (only analysis + `.gitignore` + `AGENTS.md`; no product code differs) |
| `git branch -D test/all-local-tools test/account-search-feed-panes backup/pre-uppala-sync backup/pre-v0.3.16` | 0 |
| `Remove-Item PGRazor-all-tools.apk`; `Remove-Item PGRazor-features.apk` | 0 (files removed) |
| Remove `pgrazor\build\release-all-tools`, `release-features`, `release` | 0 |
| Remove `pgrazor\build\nonroot` run directories (file-by-file, then directories) | 0 |

`AGENTS.md` updated: upstream baseline v0.3.16, supported game input
0.441.0 / 2026120302, root product needs matching input for profile
verification. The two feature APKs and feature branches are gone; the only
recovery copy is tag `backup-pre-v0.3.16`.

## Post-import checks and dependency cleanup (2026-12-09)

| Step | Exit |
|------|------|
| `py -3.12 -B work/check_contracts.py` | 0 (`OK fields=18 types=50 screens=10 tests=10`) |
| `py -3.12 -B tools/prepare_native.py` | 2 (NDK 27.3.13750724 not found; `D:\Android\Sdk` missing) |
| `py -3.12 -B pgrazor/art_build.py --check` | 1 (NDK 29.0.14206865 not found) |
| `py -3.12 -B tools/check.py` | 1 (196 tests, 1 failure / 11 skips; `test_log_export_java` needs Android SDK JSON sources) |
| `cmd /c "rd /s /q pgrazor\build"` | 0 (1.12 GiB of native/DEX build dependencies removed) |

The SDK/NDK toolchain disappeared after the server restart, so full native
acceptance is blocked until it is reinstalled. The contract check passes and
the code tree is v0.3.16 with no local feature code. `pgrazor/build` is now
gone; the game APKM and analysis/knowledge remain.
