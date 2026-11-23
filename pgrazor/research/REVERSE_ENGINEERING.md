# PGRazor Reverse Engineering - Phases 1-2: Baseline and Target Mechanics

**Subject:** `D:\Parker\Sandbox\pgrazor-main` at `7d88c3c`, PGRazor `0.1.8`, transport frame `23`.
**Game baseline:** Pokémon GO `0.437.0`, version code `2026110902`, ARM64, Niantic-signed.
**Date:** 2026-11-23.
**Evidence class:** static only. No device, no Perfetto trace, no live attestation. Runtime behaviour is marked `UNVERIFIED`.
**Companion:** `JOURNAL.md` holds the Phase 0 scope freeze, hypothesis and scoring grid.

Citations use `path:line` for text files, `APK!entry` for package contents, `manifest:<component>` for binary AXML entries, and `IMAGE:<file>` for screenshots. A claim without a citation is `UNVERIFIED`.

---

## 1. Executive summary

PGRazor is not one product. It is two packaging modes around one control stack:

1. **Non-root** takes a clean Niantic APK/APKM, injects the PGRazor controls and runtime, re-signs the result, and replaces the Play Store copy. It refuses to build unless the input is signed with Niantic's certificate. This is the PGSharp-style modified-client model, which the Phase 0 grid calls **Tier C**.
2. **Root** leaves the game APK and its signature untouched. It ships a Zygisk module plus a separate installer app, and loads the control runtime into the unmodified game process on a rooted device. This is **Tier B**.

The codebase is a Python/CMake build, not a Gradle project. The Android controls are 147 Java files (30,933 lines) under `pgrazor/src/dev/pgrazor`; the game-facing work is split between a Java transport, compiled ART/DEX bridges, and a C++ native runtime with numbered hosts. The Java-to-native contract is a binary frame with `FRAME_VERSION = 23` and `ACTION_COUNT = 60` (`pgrazor/src/dev/pgrazor/NativeRuntimeTransport.java:36`, `:39`).

The pinned game package is an APKM: a 97.8 MB base APK with four DEX files and no native libraries, plus a 99.1 MB ARM64 split carrying 28 shared objects, dominated by `libil2cpp.so` at 253.7 MB uncompressed. Static string evidence shows the game carries a Play Integrity service, mock-location checks, root-package checks, and sensor/activity services. Presence is not proof of enforcement; call-graph work is Phase 2.

The baseline lag picture is dominated by three periodic loops: a 100 ms overlay tick, a 1 s settings/item poll, and a 1 s state checkpoint. No frame-time, battery, or thermal measurement exists yet; every performance number in this document is a static obligation, not a measurement.

---

## 2. Product matrix and build truth

### 2.1 Plain language

There is no Gradle module graph. `pgrazor/build.py` states the build is offline and uses the installed Android SDK and JDK with no Gradle download (`pgrazor/build.py:1`). Packaging is script-driven: `nonroot.py` for the modified client, `rooted.py` and `rooted_installer.py` for the root product, `native_build.py` and `art_build.py` for native and ART libraries, and `release_apk.py` to merge a validated ARM64 run into one installable APK.

| Mode | Package identity | Game APK | Signature | Tier in Phase 0 grid |
|---|---|---|---|---|
| Non-root | `com.nianticlabs.pokemongo` | Replaced by injected, re-signed build | PGRazor key, not Niantic | **C** (modified client) |
| Root | Game stays Niantic package; installer is `dev.pgrazor.root` | Untouched | Niantic signature preserved | **B** (Zygisk into stock APK) |
| Preview | `dev.pgrazor.preview` | Not present | PGRazor debug key | Tooling only, not scored |

### 2.2 Evidence

- Non-root refuses non-Niantic input: `pgrazor/nonroot.py:25` defines `NIANTIC_CERT_SHA256='944bda466eaf64be1c93896d5c8e9a454a07c8d8fcbc4adeeefb3545b335e979'`; `require_clean_game_certificate()` raises on any other digest (`pgrazor/nonroot.py:27-29`).
- Non-root injects into the supplied package: `pgrazor/nonroot.py:1` — "Package embedded controls without replacing or installing an existing game"; `docs/ARCHITECTURE.md:15` — "`nonroot.py` injects the controls and runtime into a user-supplied original game package."
- Release assembly merges only library-only splits, removes split-install requirements, and signs one APK (`docs/BUILDING.md:59`); `pgrazor/release_apk.py` docstring says resource/code splits fail closed.
- Root leaves the APK untouched: `docs/ROOTED.md:3` — separate installer `dev.pgrazor.root`, Zygisk module via Magisk 27+/KernelSU/APatch; `docs/ROOTED.md:5` — installing the module does not modify the game APK or signing certificate.
- Root runtime: `pgrazor/rooted.py` docstring — Zygisk module plus installer app, runs inside the unmodified Niantic-signed game on rooted phones; `pgrazor/rooted_installer.py` docstring — standalone installer `dev.pgrazor.root`, carries the module zip in assets, same signing key.
- Build defaults are `platforms;android-36.1` and `build-tools;36.1.0`; CI uses API 36 / Build Tools 36.0.0 (`docs/BUILDING.md:11`). The pinned NDKs are 27.3.13750724 for gameplay and 29.0.14206865 for ART (`docs/BUILDING.md:23`).
- Minimum SDK is Android 9 / API 28, but native gameplay hooks are supported only on the pinned ARM64 game build (`docs/BUILDING.md:123`).
- No `build.gradle`, `build.gradle.kts`, or `settings.gradle` exists in the checkout. The brief's Gradle assumption is contradicted by the repository layout (`README.md:59-70`) and `pgrazor/build.py:1`.

### 2.3 Consequence for the tier study

The "rooted spoofer" under study is the root product, Tier B. The non-root product is a separate Tier C data point built from the same source. Any statement about detection posture must name the mode; a claim about the root product does not transfer to the re-signed APK, and vice versa.

---

## 3. Runtime architecture

### 3.1 Plain language

The Java layer is the user interface and policy layer: settings, menu, overlay, lifecycle, location state, notifications. A typed binary transport carries settings down and events up. The compiled bridges own the game-specific integration: lifecycle, permissions, location getters, and the Unity thread. The C++ runtime owns the actual gameplay operations and gates them on leases, readiness, and verified ownership.

### 3.2 Data flow

```
SettingsPanel / QuickMenu / Pad / WorldMapDialog        (Java UI)
        |
        v
Control (persisted policy, public static bridge API)    (Java)
        |
        v
NativeRuntimeTransport  frame v23, 60 actions           (Java <-> native)
        |
        v
Compiled ART/DEX bridges (lifecycle, permission, location getters)
        |
        v
C++ manager70 -> hosts 60-71 + catch-wait58             (native)
        |
        v
Unity / libil2cpp game thread
```

- Three layers are stated at `docs/ARCHITECTURE.md:3`; Java ownership at `:5`; transport and compiled bridges at `:6`; native manager/hosts at `:7`.
- Native slots named in the source map: Routes60, shared61, quickball62, encounter63, camera64, inventory65, combat66, spin67, account68, interaction69, manager70, spawn71; catch-wait58 (`docs/ARCHITECTURE.md:48`).
- Bootstrap path: `BootstrapProvider.java`, `NativeRuntimeBootstrap.java`, native `runtime_bootstrap.cpp` and `runtime_host.cpp` (`docs/ARCHITECTURE.md:44`).
- GPS path: `GameLocationDelivery.java`, `GameLocationPermissions.java`, `NativeLocationGetters.java`, and `art/` (`docs/ARCHITECTURE.md:45`).
- Packaging path: `build.py`, `native_build.py`, `art_build.py`, `dex_bridges.py`, `nonroot.py`, `release_apk.py` (`docs/ARCHITECTURE.md:49`).

### 3.3 Transport contract

`NativeRuntimeTransport.java` fixes the wire format. The frame version and action count are compile-time constants (`pgrazor/src/dev/pgrazor/NativeRuntimeTransport.java:36`, `:39`). The constructor validates `ACTIONS.length == ACTION_COUNT` (`:153`); every snapshot writes `FRAME_VERSION` (`:383`); every read rejects a mismatched version or frame size (`:439`). A frame mismatch is therefore a hard failure, not a fallback. This matches the Phase 1 observation that the root module and the APK must be built as a pair.

---

## 4. Source map

### 4.1 Size and shape

| Metric | Value | Evidence |
|---|---:|---|
| Java files | 147 (145 top-level + 2 in `events/`) | directory enumeration |
| Java lines | 30,933 | line count |
| Art files | 5 | directory enumeration |
| Asset files | 1,054 | directory enumeration |
| Native files | 403 | directory enumeration |
| Test files | 165 | directory enumeration |
| Runtime JS files | 9 | directory enumeration |
| Zygisk sources | 1 (`zygisk/loader.cpp`) | directory enumeration |

Largest Java files by line count:

| File | Lines |
|---|---:|
| `PogoFeedDialog.java` | 1,659 |
| `Control.java` | 1,598 |
| `SettingsPanel.java` | 1,300 |
| `LiveFeedDialog.java` | 878 |
| `FeedTheme.java` | 743 |
| `WorldMapDialog.java` | 717 |
| `PogoFeedData.java` | 710 |
| `ShundoSniper.java` | 658 |
| `Pad.java` | 646 |
| `PogoFeedClient.java` | 619 |

A 1,598-line `Control.java` and a 1,300-line `SettingsPanel.java` are the main coupling risk. `docs/MAINTAINABILITY.md` exists and is the project's own review; Phase 6 must treat decomposition as a first-class migration item, not a cosmetic refactor.

### 4.2 Subsystem ownership

| Subsystem | Primary files | Responsibility |
|---|---|---|
| Settings policy | `Control.java`, `SettingsWriter.java` | Persisted state, readiness gates, public static bridge API; ordered coalesced writes |
| Accounts | `AccountProfileStore.java`, `AccountProfiles.java`, `AccountsDialog.java`, `AccountRestartActivity.java`, `AccountSessionTransaction.java`, `AccountSessionVault.java`, native `account_host.cpp` | Identity index, switching, replay journal, keystore vault |
| Runtime outcomes | `VgpController.java`, `CatchOutcomeController.java` | VGP guards/markers/notifications, catch toasts |
| Menu and overlays | `Pad.java`, `SettingsPanel.java`, `SettingsUi.java` | Attachment, launcher, joystick, overlay lifecycle, settings UI |
| Map and movement | `WorldMapDialog.java`, `MapProjection.java`, `AutoWalkPlanner.java`, `MotionEngine.java` | Viewport, gestures, selection, routes, movement |
| Tiles and POIs | `MapTileSource.java`, `MapTileCache.java`, `MapPoiLayer.java` | Bounded tile fetch/cache, POI drawing and hit testing |
| Live feed | `LiveFeedClient.java`, `LiveFeedData.java`, `LiveFeedFilters.java`, `LiveFeedDialog.java` | Feed service, data, filtering, UI |
| Bootstrap | `BootstrapProvider.java`, `NativeRuntimeBootstrap.java`, native `runtime_bootstrap.cpp`, `runtime_host.cpp` | Startup, Unity scheduling, revocation |
| GPS | `GameLocationDelivery.java`, `GameLocationPermissions.java`, `NativeLocationGetters.java`, `art/` | Location delivery, permission gates, ART getters |
| Transport | `NativeRuntimeTransport.java` | Frame v23, 60 actions, typed settings/events |
| Packaging | `build.py`, `native_build.py`, `art_build.py`, `dex_bridges.py`, `nonroot.py`, `rooted.py`, `release_apk.py` | Compile, inject, sign, assemble |

Full file table: Appendix A.

---

## 5. Manifest surface: preview versus game

### 5.1 Preview manifest

The preview is a separate, debuggable app, not the product under study (`pgrazor/AndroidManifest.xml:1-12`):

- package `dev.pgrazor.preview`, versionCode 1, versionName 0.1 (`:1`)
- minSdk 28, targetSdk 35 (`:2`)
- only `INTERNET` and `POST_NOTIFICATIONS` (`:3-4`)
- `debuggable=true`, `allowBackup=false` (`:5`)
- unexported `LogActivity` (`:6`) and `AccountRestartActivity` in `:pgrazor_restart` (`:7`)
- exported launcher `PreviewActivity` (`:8-10`)

The preview cannot validate game permissions, signature checks, Play Integrity, or Unity lifecycle. Device evidence must come from the non-root APK or the root module.

### 5.2 Game manifest (pinned APKM base)

From the binary AXML of `base.apk` (`manifest:AndroidManifest.xml`):

- 49 permissions. Location: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`. Activity: `ACTIVITY_RECOGNITION`. Foreground: `FOREGROUND_SERVICE_LOCATION`, `FOREGROUND_SERVICE_HEALTH`. Health Connect: `READ_STEPS`, `READ_DISTANCE`, `READ_ACTIVE_CALORIES_BURNED`, `READ_WHEELCHAIR_PUSHES`, `READ_HEALTH_DATA_IN_BACKGROUND`. Also camera, Bluetooth scan/connect/advertise, billing, contacts, and `READ_PRIVILEGED_PHONE_STATE`.
- 11 named features plus one unnamed entry. `android.hardware.location.gps` is `required=true`; camera, accelerometer, and multitouch are declared but not required.
- Application class `com.nianticproject.holoholo.libholoholo.unity.WorkManagerApplication`; `debuggable=false`, `allowBackup=true`, `extractNativeLibs=true`, `usesCleartextTraffic=true`, `requestLegacyExternalStorage=true`, `allowNativeHeapPointerTagging=false`, `appComponentFactory=CoreComponentFactory`.
- 35 activities, including exported `UnityMainActivity`; `BiometricPromptActivity`; Facebook and Google sign-in activities; billing proxies; ARCore install; Samsung IAP; UniWebView file chooser; Helpshift; Health Connect rationale; `UnityPlayerActivity`.
- 20 services, including `com.nianticlabs.background.sensor.SensorListenerService`, `com.nianticlabs.platform.niaadvsynclocation.background.LocationForegroundService`, `com.nianticlabs.background.breadcrumb.SessionManagerService`, and `com.nianticlabs.pokemongoplus.service.BackgroundService` in process `:pgp`.
- 8 providers, including `LoginContentProvider`, `KeyValueContentProvider`, `FirebaseInitProvider`, and `FileProvider`.
- 31 receivers, including `SensorBootReceiver`, `ActivityMonitorReceiver`, `VisitActivityReceiver`, `VisitDwellFenceReceiver`, geofence transition/boot receivers, `ActivityTransitionReceiver`, `CurrentActivityReceiver`, `AdventureSyncListener`, and widget receivers.

**Reading:** the game has the *capability* to observe step, activity-transition, geofence, and foreground/background context. It does not follow that every capability is used for anti-cheat. That requires Phase 2 call-graph evidence.

Full component dump: Appendix D.

---

## 6. Input package inventory

### 6.1 Plain language

Six game-derived packages are present. Only the APKM is the clean pinned baseline; the other five are modified clients used as reference material. All are ARM64, package `com.nianticlabs.pokemongo`, launcher `UnityMainActivity`.

| File | Bytes | SHA-256 | Version |
|---|---:|---|---|
| `com.nianticlabs.pokemongo_0.437.0-2026110902_1arch_..._apkmirror.com.apkm` | 169,558,773 | `5be1ff37...afebdd3` | 0.437.0 / 2026110902 |
| `HushPogo (1).apk` | 195,548,294 | `5f30d1a3...f835d1` | 0.435.2 / 2026110702 |
| `PGRazor (5).apk` | 186,207,943 | `ee122aff...28bc88` | 0.437.0 / 2026110902 |
| `pgs-delta-2.0.19.apk` | 205,170,863 | `0a7d4f88...c85284` | 0.437.0 / 2026110902 |
| `pgs1.278.2_0.437.0_FDfiy(arm64).apk` | 211,797,104 | `6bac55f6...375d55` | 0.437.0 / 2026110902 |
| `Rasiel.apk` | 200,070,055 | `db3a9249...f2cf1` | 0.435.2 / 2026110702 |

Full hashes: Appendix C.

### 6.2 APKM structure

`APK!META-INF/MANIFEST.MF` 388 B; `.SF` 509 B; `.RSA` 1,597 B; `info.json` 1,876 B; `icon.png` 260,580 B; `base.apk` 97,799,433 B; `split_config.arm64_v8a.apk` 99,084,850 B; `APKM_installer.url` 58 B.

`info.json` records: `apkm_version=5`, title `Pokémon GO 0.437.0 (arm64-v8a) (nodpi) (Android 9.0+)`, release `0.437.0`, versioncode `2026110902`, pname `com.nianticlabs.pokemongo`, post date `2026-11-16 18:13:54`, min API 28, arch `arm64-v8a`, dpi `nodpi`.

The APKM SHA-256 matches the release pin in `docs/BUILDING.md:49`; the input is the expected one.

---

## 7. Game deconstruction (static)

### 7.1 Package anatomy

`base.apk` has 2,249 entries and four DEX files:

| Entry | Bytes |
|---|---:|
| `classes.dex` | 8,167,084 |
| `classes2.dex` | 9,325,280 |
| `classes3.dex` | 9,184,180 |
| `classes4.dex` | 3,088,544 |

The base has zero native libraries. `split_config.arm64_v8a.apk` has 33 entries and 28 `.so` files. The largest are:

| Library | Bytes |
|---|---:|
| `libil2cpp.so` | 253,676,688 |
| `libholoholo.so` | 13,418,536 |
| `libNianticLabsPlugin.so` | 13,018,368 |
| `libnia-advsync-reporter-android.so` | 5,371,000 |
| `libadventuresync.so` | 4,257,800 |
| `libFirebaseCppApp-13_0_0.so` | 4,139,608 |
| `libgeouploader.so` | 3,244,248 |
| `libfmod.so` | 1,490,456 |
| `libfmodstudio.so` | 1,289,280 |
| `libc++_shared.so` | 1,253,544 |
| `libsqlite3.so` | 969,392 |

Remaining objects include ARCore, Unity, swappy, resonance audio, and Quago. `libil2cpp.so` is 79.6% of the split's uncompressed library bytes; this is the main reversing target and the main reason a full native audit is out of scope for Phase 1.

### 7.2 Play Integrity and Firebase App Check

**Plain language:** the game ships Google Play Integrity code. The DEX names a `PlayIntegrityService`, request/response callbacks, a standard token provider, and cooldown constants. A native Firebase library also names App Check Play Integrity providers. Whether every login/session path requires a passing token is not established here.

**Evidence (DEX string table):**

- `classes2.dex`: class descriptor `Lcom/nianticlabs/nia/platform/PlayIntegrityService;`, nested `$1`, `$PlayIntegrityRequest`, `$OnAttestSuccess`, `$OnAttestFailure`, and synthetic lambdas.
- `classes2.dex`: `prepareIntegrityToken`, `handleAttestRequest`, `attest() nonce = `, `Success! PlayIntegrity response token:`, `Integrity API throttled; in cooldown`, `StandardIntegrityTokenProvider not set`, `Timed out waiting for Integrity token provider`, `INITIAL_INTEGRITY_COOLDOWN_MS`, `MAX_INTEGRITY_COOLDOWN_MS`.
- `classes3.dex`: `com.google.android.play:integrity@@1.2.0`, `IntegrityManagerFactory`, `StandardIntegrityManager`, `Integrity Token Provider Exception`, Play Core error URLs.
- `split_config.arm64_v8a.apk!lib/arm64-v8a/libFirebaseCppApp-13_0_0.so`: `PlayIntegrityProviderFactory`, `AppAttestProviderFactory` (Firebase App Check symbols).

**What this proves:** the capability is compiled into the client, and the standard Play Integrity provider is present. **What it does not prove:** request cadence, nonce source, whether failures block gameplay, or whether the server independently requires device integrity. Those are Phase 2 questions.

### 7.3 Mock-location handling

**Plain language:** the game contains the standard Android mock-location API strings, including a reflection-style accessor name. That is consistent with checking `Location.isFromMockProvider()`. It is not proof that the check runs on the live location path or that it feeds a server signal.

**Evidence:**

- `classes*.dex`: `isFromMockProvider` (4 occurrences), `setIsFromMockProvider`, `getSetIsFromMockProviderMethod`, `mockLocation`, `isMock`, `EXTRA_IS_MOCK`.

`getSetIsFromMockProviderMethod` is a method-name string, not a framework symbol; the likely pattern is a cached `Method` used reflectively. Phase 2 must locate the enclosing class and its callers.

### 7.4 Root and tamper indicators

**Plain language:** the game embeds common root-manager package names, an Xposed marker, and a `ro.debuggable` check string. These are cheap client-side signals, not a full integrity system. The stronger gate remains Play Integrity.

**Evidence:**

- `classes2.dex`: `com.topjohnwu.magisk`, `com.koushikdutta.superuser`, `com.thirdparty.superuser`, `magisk`, `popTrace`, `ro.debuggable`.
- `classes3.dex`: `XPOSED`.

`popTrace` is a common anti-debug/anti-hook probe name; its actual implementation and trigger conditions are Phase 2 work.

### 7.5 Sensor, activity, and location surface

**Plain language:** the manifest asks for step, distance, calories, wheelchair-push, activity-recognition, background location, and foreground-service permissions. It declares a sensor listener service, an activity monitor, activity-transition receivers, geofence receivers, and a location foreground service. This is enough plumbing to cross-check movement against device motion if the code chooses to.

**Evidence:** permissions and components in §5.2; exact AXML entries in Appendix D.

**Caveat:** declared components can be legacy, disabled by server config, or used only for Adventure Sync. Presence is a capability statement.

### 7.6 Signature and certificate

- The clean input certificate SHA-256 is pinned at `pgrazor/nonroot.py:25` (`944bda46...b335e979`). The non-root builder rejects any other digest (`pgrazor/nonroot.py:27-29`).
- The root product does not touch the APK signature (`docs/ROOTED.md:5`).

The non-root output is necessarily signed with a different key, so any server-side certificate pin on the Play Store signing identity sees a different app. This is a Tier C structural risk, not a bug.

---

## 8. Screenshot corpus

### 8.1 Inventory

186 JPEG images, all 720×1600:

| Corpus | Images | Presumed subject |
|---|---:|---|
| `Original_app/` | 24 | Unmodified game / baseline UI |
| `pg_delta/` | 49 | PG Delta feature surface |
| `Pg_razor/` | 35 | PGRazor feature surface |
| `PG_Sharp/` | 16 | PGSharp feature surface |
| `rasiel/` | 62 | Rasiel feature surface |

All filenames are WhatsApp exports (`WhatsApp Image 2026-11-23 at 7.50–7.54 PM...jpeg`) with no semantic label. The corpus cannot be queried by filename. Phase 3 needs a visual coding pass: open each image, record the visible screen, controls, and any text, then index it by feature. Full listing: Appendix B.

### 8.2 What the corpus can and cannot support

- It can support UI/feature-surface claims ("this app exposes a route editor") when a screenshot clearly shows the control.
- It cannot support detection or server-behaviour claims.
- It cannot establish version numbers unless the screen shows them.
- The five corpora are not the same game version: HushPogo and Rasiel are 0.435.2, the others 0.437.0. Feature comparisons must state the version.

---

## 9. Baseline lag audit (static)

### 9.1 Periodic work

| Loop | Period | Work | Evidence |
|---|---:|---|---|
| Overlay tick | 100 ms | Cooldown text, local time, launcher dot, encounter berry, quick menu, settings refresh | `pgrazor/src/dev/pgrazor/Pad.java:372` (Runnable), `:400` (`handler.postDelayed(this, 100)`) |
| Item dialog poll | 1,000 ms | `Control.requestItemCatalog()`, populate rows, status | `pgrazor/src/dev/pgrazor/SettingsPanel.java:1116` |
| State checkpoint | ≤1,000 ms | Queue a snapshot on the daemon `stateWriter` | `pgrazor/src/dev/pgrazor/Control.java:1092-1097`; writer at `:424` |
| Feed search gap | 10,000 ms | Pause between IV/GL/UL searches | `pgrazor/src/dev/pgrazor/PogoFeedDialog.java:966` |

The 100 ms overlay tick is the most obvious frame-risk source: it runs on the UI handler and touches multiple views every tick (`Pad.java:372-400`). The item poll and checkpoint are off the render path by design, but both can produce disk or binder work that competes with the game.

### 9.2 Disk and threading profile (static counts)

| Pattern | Count |
|---|---:|
| `synchronized` | 423 |
| `postDelayed` | 47 |
| `new Thread` | 26 |
| `Executors.` | 10 |
| `runOnUiThread` | 5 |
| `Thread.sleep` | 2 |
| `FileInputStream` | 15 |
| `FileOutputStream` | 20 |
| `readAllBytes` | 4 |
| `System.loadLibrary` | 0 |

`System.loadLibrary` is absent because native loading goes through the project's own loader, not the framework helper. The 423 `synchronized` sites are not automatically a problem; they are a map of contention candidates for a trace.

### 9.3 Persistence path

State reads and writes are explicit:

- state read under `StrictMode.allowThreadDiskReads` at `pgrazor/src/dev/pgrazor/Control.java:1124`
- settings read at `:1203`
- settings export read at `:1334`
- checkpoint queue at `:1092-1097`

`SettingsWriter` is documented as ordered, coalesced, and off the caller thread, with a bounded one-second flush on backgrounding (`docs/ARCHITECTURE.md:86`). A failed flush aborts a reload; abrupt process death can lose the latest unflushed change (`docs/ARCHITECTURE.md:86`). That is a data-correctness property to preserve in any migration.

### 9.4 Measurement status

No ADB device and no Perfetto capture were available in this pass. Frame time, jank, battery, and thermal impact are **UNVERIFIED**. The static obligations above are hypotheses to test, not findings. Phase 1 cannot rank the performance axis of the tier grid on measurement; it can only rank structural risk.

---

## 10. Open questions and Phase 1 exit

### 10.1 Questions that block a detection verdict

1. **Play Integrity enforcement:** which request path, cadence, nonce source, and failure behaviour? Does a failed token block login, gameplay, or only social features?
2. **Mock-location call graph:** where is `isFromMockProvider` called, and does the result feed a local block or a server payload?
3. **Root detection execution:** are the Magisk package strings and `popTrace` reachable from the startup path, or dead legacy code?
4. **Location delivery:** which path actually supplies Unity's location — `GameLocationDelivery`, `NativeLocationGetters`, or an ART getter hook? What is the fallback order?
5. **Sensor cross-check:** are step/activity/geofence signals used for anti-cheat, or only Adventure Sync and social features?
6. **Server authority:** is cooldown client-authoritative, server-authoritative, or mixed? What does the client send as its movement evidence?
7. **Signature posture:** does the server pin the Play Store certificate, or only the package name/version? This determines the Tier C ceiling.
8. **Runtime cost:** what is the actual frame-time delta of the 100 ms overlay tick and the 1 s checkpoint on the pinned device class?

### 10.2 Phase 1 exit statement

Phase 1 establishes the build truth, the two product modes, the Java/native boundary, the game package anatomy, the static attestation/sensor surface, and the periodic-work baseline. It does **not** establish runtime behaviour, enforcement, or performance. Phase 2 must be a call-graph and protocol phase, not more inventory.

### 10.3 Plan revision after Phase 1

- Add a **DEX call-graph pass** for `PlayIntegrityService`, the mock-location wrapper, root checks, and the location provider path. String presence alone is too weak for the detection score.
- Add a **native symbol triage** for `libil2cpp.so` and `libholoholo.so`: imports, JNI entry points, Unity icalls, and any certificate/integrity symbols. Do not attempt a full decompilation in Phase 2.
- Keep the **screenshot visual coding** for Phase 3; do not infer features from filenames.
- Defer **Perfetto/device measurement** until a device is attached; do not fabricate performance scores.
- Record in the journal that the "repo is Gradle" assumption is dead, and that the non-root product is Tier C while the root product is Tier B.

---

## 11. Phase 2 - Target client mechanics

### 11.1 Evidence classes and limits

Phase 2 uses four evidence classes:

1. **Repo Java source** - cited as `path/file.java:line`.
2. **Game DEX bytecode** - cited as `base.apk!/classesN.dex`, class descriptor, method name and descriptor. There are no source line numbers in the shipped APK.
3. **Game native strings** - cited as `split_config.arm64_v8a.apk!/lib/arm64-v8a/<name>.so`, ASCII string file offset `0x...`. An offset proves a string or symbol exists; it does not prove control flow.
4. **Unity C# metadata** - cited as `base.apk!/assets/bin/Data/Managed/Metadata/global-metadata.dat`, string offset `0x...`.

No device was attached during Phase 2 (`adb devices -l` empty), so every runtime claim below is marked `UNVERIFIED` unless it is directly visible in code or bytes.

### 11.2 How PGRazor delivers location without `LocationManager`

#### Game-side receiver

The game does not expose a public location setter. Its internal path is:

`Lcom/nianticlabs/nia/location/NianticLocationManager;->notifyLocationUpdate(Ljava/lang/String; Landroid/location/Location; Lcom/nianticlabs/nia/contextservice/ServiceStatus;)V`

That method calls the private native bridge:

`Lcom/nianticlabs/nia/location/NianticLocationManager;->nativeLocationUpdate(Ljava/lang/String; Landroid/location/Location; I Landroid/content/Context;)V`

with `ServiceStatus.ordinal()` as the third argument. Evidence: `base.apk!/classes2.dex`, method dump for `notifyLocationUpdate`; the invoke target is `nativeLocationUpdate` with `v3, v4, v5, v1`.

`notifyLocationUpdate` has two DEX callers:

- `NianticLocationManager.access$100(...)`, the provider-listener callback path.
- `NianticLocationManager.addLocationProvider(...)`, the provider-registration path.

#### PGRazor-side sender

`GameLocationDelivery.initialize()` reflects on the same class and resolves:

- class `com.nianticlabs.nia.location.NianticLocationManager`
- nested listener `NianticLocationProvider$ProviderListener`
- private method `nativeLocationUpdate(String, Location, int, Context)`
- fields `providers`, `callbackLock`, `nativeClassPointer`
- `ContextService.getServiceHandler`

Evidence: `pgrazor/src/dev/pgrazor/GameLocationDelivery.java:87-115`. The docstring at `:17-41` states the class never installs a hook and is driven by four private `ContextService` dispatch hooks.

`deliver()` builds a fresh `android.location.Location` and populates it from the control state:

- provider name: preserved from the original callback
- latitude, longitude, speed, bearing: `Control` values (`:326-329`)
- altitude: `10` (`:330`)
- accuracy: `5` (`:331`)
- time: `System.currentTimeMillis()` (`:332`)
- elapsed realtime: `SystemClock.elapsedRealtimeNanos()` (`:333`)

It then invokes `nativeLocationUpdate(current, providerName, fix, 3, context)` (`:343`). The proxy returns `true` only when the synthetic update was sent, and suppresses the original provider callback in that case (`:316-318`, `:379-430`).

The tick is a `Runnable` reposted every 1000 ms (`GameLocationDelivery.java:107`; docstring `:35`). Lifecycle is `start/resume/pause/stop/shutdown` (`:119-170`), driven by `GameBridgeDispatch` (`:83-86`, `:95-96`, `:129-143`, `:146-158`) from `BootstrapProvider.java:60` before Unity starts.

#### Getter hooks

`NativeLocationGetters.install()` ART-hooks four `android.location.Location` getters (`:23-31`):

- `getLatitude`
- `getLongitude`
- `getSpeed`
- `getBearing`

`Handler.invoke` returns `Control.latitude()/longitude()/speed()/bearing()` while `Control.active()` (`:47-58`). When spoofing is off it calls the original getter and, for latitude/longitude, reports the real coordinate through `Control.observeRealCoordinate` (`:59-67`).

`RootedHooks.java:29-42` installs the game-side dispatch hooks, including `ContextService.invokeOnStart/invokeOnResume/invokeOnStop/invokeOnPause` and Unity `W.handleMessage` for the render loop. `:70` deoptimizes a packaged list of location callers, read from `pgrazor/rooted/location-callers.txt` (`:128-147`), because ART may inline the getters (`:19-21`).

#### Permission synthesis

`GameLocationPermissions` never grants a real OS permission and never hooks a `Context` grantor (`:6-17`). It answers the game's own permission checks:

- `locationPermission()` returns true only for `FINE`/`COARSE` while `Control.desiredEnabled()` (`:88-90`).
- `permissionStatus()` returns `GRANTED_IN_USE` for `LOCATION` and `GRANTED_ALWAYS` for `PRECISE_LOCATION` (`:96-99`).
- Adventure Sync dialogs are declined while spoofing (`:109-132`).

`RootedHooks.java:31-33` hooks Unity `hasUserAuthorizedPermission`, `UnityAndroidPermissions.IsPermissionGranted` and Niantic `InternalPermissionManager.permissionStatus`, routing them to `GameBridgeDispatch` (`:93-99`).

#### What this means for detection

- The synthetic fix is an app-constructed `Location`, not a `LocationManager` injection. `Location.isFromMockProvider()` is therefore false by default, and PGRazor never calls `LocationCompat.setMock`.
- The fix carries a constant altitude of `10 m` and accuracy of `5 m`. A real provider stream normally varies both.
- The provider name is preserved, so provider-string checks alone see a normal value.
- Time and `elapsedRealtimeNanos` are real, so clock-skew checks see normal values.
- The game's own provider callback is suppressed only after a successful synthetic send, so a failed send falls back to the real provider rather than producing a gap.

### 11.3 Play Integrity: Java bridge, native verdict

The game ships `Lcom/nianticlabs/nia/platform/PlayIntegrityService;` in `classes2.dex`. The class is a thin bridge; it does not decide whether the token is acceptable.

**Construction.** `<init>(Context, long)` calls `IntegrityManagerFactory.createStandard(context)` and then `initTokenProvider()`. Evidence: `classes2.dex`, method dump for `PlayIntegrityService;-><init>`.

**Provider preparation.** `initTokenProvider()`:

- returns early if a provider already exists
- checks `integrityCooldownUntilMs` and, while cooling down, sets an `ApiException` with status `-8` and message `"Integrity API throttled; in cooldown"`
- uses `tokenProviderRequestInFlight` to avoid parallel prepares
- reads `nativeGetGCPProjectNumber()`
- calls `StandardIntegrityManager.prepareIntegrityToken(PrepareIntegrityTokenRequest.builder().setCloudProjectNumber(Long.parseLong(projectNumber)).build())`
- attaches success/failure listeners

Evidence: `classes2.dex`, method dump for `initTokenProvider`; strings `"Integrity API throttled; in cooldown"`, `"StandardIntegrityTokenProvider not set"`, `"Timed out waiting for Integrity token provider"`, `"INITIAL_INTEGRITY_COOLDOWN_MS"`, `"MAX_INTEGRITY_COOLDOWN_MS"`.

**Attestation request.** `attest(String nonce)` creates a `PlayIntegrityRequest`, offers it to `mRequestQueue`, and calls `handleAttestRequest()`. `handleAttestRequest()` posts `PlayIntegrityService$1` to the service handler. `run()` polls the queue, builds a `StandardIntegrityTokenRequest` with `setRequestHash(nonce)`, calls `StandardIntegrityTokenProvider.request(...)`, and attaches `OnAttestSuccess` / `OnAttestFailure`.

**Success path.** `OnAttestSuccess.onSuccess(token)` reads `token.token()` and calls `attestResponse(nonce, token, true, 0, null)`.

**Failure path.** `OnAttestFailure.onFailure(exception)` extracts `ApiException.getMessage()` and `getStatusCode()` when available, otherwise the plain exception message, and calls `attestResponse(nonce, message, false, statusCode-or-0, message)`.

**Native handoff.** `attestResponse(...)` enters `callbackLock` and calls `nativeAttestResponse(String, String, boolean, int, String)`. The Java layer never inspects the token and never stores a pass/fail result.

**Call direction.** `PlayIntegrityService` has no DEX constructor caller and `attest(String)` has no DEX invoke site. Both are driven from native code (JNI), consistent with the `nativeGetApiKey` / `nativeGetGCPProjectNumber` native methods and the presence of `PlayIntegrityService` only as a bridge class.

**Second integrity path.** `libFirebaseCppApp-13_0_0.so` contains `Firebase_AppCheck_CSharp_PlayIntegrityProviderFactoryInternal_CreateProvider`, `firebase::app_check::PlayIntegrityProviderFactory`, and `play_integrity_provider_factory` JNI helpers. This is Firebase App Check, separate from the Niantic `PlayIntegrityService` path.

**Consequence.** A client-side "Play Integrity passed" claim is not observable in Java. The client obtains a token and hands it to native; the verdict is made in native or on the server. Hooking the Java `attestResponse` return value would not prove the server accepts the token.

### 11.4 Root and tamper detection: Quago

The game bundles the Quago SDK (`com.quago.mobile.sdk`, SDK version string `1.15.1`) and its native helper `libQuagoTool.so`.

**Native root helper.** `split_config.arm64_v8a.apk!/lib/arm64-v8a/libQuagoTool.so` exports:

- `Java_com_quago_mobile_sdk_root_QuagoRootDetectionNative_setLogLevel` at `0x4bd`
- `Java_com_quago_mobile_sdk_root_QuagoRootDetectionNative_checkForRoot` at `0x540`
- library name `libQuagoTool.so` at `0x5bb`
- `QuagoRoot` at `0x6be`

**Java root checks.** `Lcom/quago/mobile/sdk/y0;->a()Z` checks, in one method:

- dangerous props: `ro.debuggable = 1`, `ro.secure = 0` via `Runtime.exec("getprop")`
- `su` via `which su`
- RW mount paths via `Runtime.exec("mount")`
- `Build.TAGS` containing `test-keys`
- native `QuagoRootDetectionNative.checkForRoot(...)`
- package/string `magisk`

Evidence: `classes2.dex`, method dump for `y0;->a()Z`; strings `"ro.debuggable"`, `"ro.secure"`, `"getprop"`, `"mount"`, `"which"`, `"test-keys"`, `"magisk"`, `"checkForRootNative"`, `"We could not load the native library to test for root"`.

`Lcom/quago/mobile/sdk/h;-><clinit>` seeds package-name checks including:

- `com.topjohnwu.magisk`
- `com.kingroot.kinguser`
- `com.kingo.root`
- `com.smedialink.oneclickroot`
- `com.zhiqupk.root.global`
- `com.alephzain.framaroot`
- `org.meowcat.edxposed.manager`
- `/system/usr/we-need-root/`

Evidence: `classes2.dex`, method dump for `h;-><clinit>`.

**Initialization path.** `Lcom/quago/mobile/sdk/n0;->handleMessage` initializes Quago, calls `y0.a()`, writes the result into `z0.c`, and logs `isRooted = %s`. The Java `Quago.initialize(Activity, QuagoSettings)` has no DEX caller outside the SDK, and the Activity lifecycle callbacks are registered by the SDK's own `y` lifecycle class. The caller is therefore native, not Java.

**Unity integration.** The C# metadata and serialized assets contain:

- `Quago`, `QuagoCallback`, `QuagoSettings`, `QuagoFlavor`, `QuagoQueryMaxCount`, `QuagoTokenCallback`, `QuagoPlayerPrefs` (`global-metadata.dat`, offsets `0x1379d7`-`0x138149`)
- `com.quago.mobile.sdk` (`global-metadata.dat`, `0x13e258`)
- `QuagoAndroid`, `QuagoLoggerJava`, `QuagoPlayerPrefs`, `QuagoSettings` (`globalgamemanagers.assets.split0`, offsets `0x46834`, `0x692a4`, `0x792b4`, `0xb9714`)

**Server-visible identifier.** `libholoholo.so` contains the protobuf field name `quago_player_id` at `0x500d4e`, `ClientPlayerProto.quago_player_id` at `0x531594`, and the field-list string at `0xcab8f0`. Quago therefore produces an identifier that is carried in the player proto, not just a local boolean.

**Consequence.** Root detection is not a hypothetical string scan. It is a bundled SDK with Java checks, a native checker, lifecycle integration and a server-visible player field. Whether a root finding blocks login, actions or only contributes telemetry is server-side and is `UNVERIFIED` without a controlled device/server experiment.

### 11.5 Mock-provider handling: the Java layer never asks

`classes.dex` contains `androidx.core.location.LocationCompat`:

- `isMock(Location)` branches on API 31: `LocationCompat$Api31Impl.isMock(location)` on 31+, otherwise `Location.isFromMockProvider()`.
- `setMock(Location, boolean)` uses the reflected hidden method `getSetIsFromMockProviderMethod`.

The strings `isFromMockProvider`, `getSetIsFromMockProviderMethod`, `setIsFromMockProvider` and `mockLocation` in the DEX all belong to this AndroidX utility class, not to Niantic code.

DEX invoke scan result: `LocationCompat.isMock` and `LocationCompat.setMock` have **zero invoke sites** in all four DEX files. No class under `com/nianticlabs/` or `com/nianticproject/` calls either method.

PGRazor constructs the replacement fix with `new Location(providerName)` and never calls `LocationCompat.setMock`. On Android 31+, `Location.isMock()` reads the `isMock` flag, which is false for an app-constructed `Location`; below 31, `isFromMockProvider()` reads the same flag.

**Consequence.** Phase 0 belief 5 ("mock-provider status is directly observable") is not supported at the Java layer. The game may still inspect `Location` flags from native il2cpp or compare fixes against sensor/server data; that path is `UNVERIFIED`.

### 11.6 Cooldown: server fields, client estimate

The game's protobuf/native strings include:

- `cooldown_duration_ms` (`libholoholo.so`, `0x4c77bc`)
- `cooldown_complete` (`0x4aacc8`, `0x4ab89a`)
- `cooldown_complete_timestamp_ms` (`0x4b4417`)
- `cooldown_complete_ms` (`0x4ffb14`)
- `cooldown_finish_ms` (`0x4d037b`)
- `cycle_cooldown_duration_ms` (`0x51f7cc`), `default_cycle_cooldown_duration_ms` (`0x51f9b2`), `custom_cycle_cooldown_duration_ms` (`0x51fccb`)

These are payload/settings field names, not a client distance-to-duration table. No such table was found in the game's Java or native strings.

PGRazor's own table is explicitly labelled as an estimate: `pgrazor/src/dev/pgrazor/CooldownState.java:3` says "Local estimate from PGSharp's published distance chart; not server state." `MAX` is at `:5`, the `KM`/`MIN` arrays at `:6-7`, and `duration()` at `:15`. `Cooldown.java:29` is the local action recorder.

**Consequence.** The server sends cooldown duration/completion fields and can reject or defer actions regardless of the client estimate. PGRazor's cooldown UI is advisory; it cannot make an action valid server-side.

### 11.7 Encounter, scan, IV and shiny

**RPC surface in `libholoholo.so`:**

| RPC/proto | Evidence |
|---|---|
| `GetMapObjects` | `0x3028e5`; `GetMapObjectsProto` `0x2c5ef2`; `GetMapObjectsOutProto` `0x2c5fd0` |
| `FortDetails` | `0x3028d9`; `FortDetailsProto` `0x2b59de`; `FortDetailsOutProto` `0x2b5a05` |
| `FortSearch` | `0x2b7d04`; `FortSearchProto` `0x2b5856`; `FortSearchOutProto` `0x2b58e9` |
| `Encounter` | `EncounterOutProto` `0x2b40d4`; `EncounterSettingsProto` `0x2b84a4`; `EncounterTutorialComplete` `0x30295d` |
| `CatchPokemon` | `0x2b7cb6`; `CatchPokemonProto` `0x2b4257`; `CatchPokemonOutProto` `0x1f1442` |
| `GymGetInfo` | `0x302a9a`; `GymGetInfoProto` `0x2c677a`; `GymGetInfoOutProto` `0x2c6796` |
| `GetPlayer` | `0x3027d3`; `GetPlayerProto` `0x304cde`; `GetPlayerOutProto` `0x304d24` |
| `GetInventory` | `0x49e460`; `GetInventoryProto` `0x29bde8`; `GetInventoryResponseProto` `0x29be16` |
| `DownloadSettings` | `0x3027f2`; `DownloadSettingsActionProto` `0x49e7a1`; `DownloadSettingsResponseProto` `0x49e7d5` |

**Scan throttles and radius.** `libholoholo.so` contains:

- `GetMapObjectsMinRefreshSeconds` (`0x307f2e`)
- `GetMapObjectsMaxRefreshSeconds` (`0x307f4d`)
- `GetMapObjectsMinDistanceMeters` (`0x307f6c`)
- `GetMapObjectsRadiusMeters` (`0x309f7d`)
- `GetMapObjectsS2Level` (`0x309f68`)
- `GetMapObjectsSubscribeMinIntervalMs` (`0x309fb3`)
- `EnableGetMapObjects` (`0x309f54`)

These are settings keys, so scan cadence, radius and S2 level are server-configured rather than client-chosen. A client can request outside them, but the server is the authority.

**Encounter range and IV.** `libholoholo.so` contains `EncounterRangeMeters` (`0x2e4b31`) and `ServerAllowableEncounterRangeMeters` (`0x2e4b46`), plus `RaidEncounterGuaranteedIndividualValues` (`0x2b91cf`). The Pokemon data proto fields are `individual_attack` (`0x4b5466`), `individual_defense` (`0x4b5481`), `individual_stamina` (`0x4b549d`) and `cp_multiplier` (`0x4b54b9`). Encounter identity fields are `encounter_id` (`0x4b8678`) and `spawnpoint_id` (`0x4c6dd0`).

**Shiny.** `libholoholo.so` contains `shiny_rate` (`0x4b634c`), `captured_shiny` (`0x4b68c7`), `encountered_shiny` (`0x4b698b`), `IsEncounteredPokemonShiny` (`0x1f8bc3`) and `EncounteredShiny` (`0x2e3472`). The C# metadata contains `is_shiny` at `0xfd319`. These are server/encounter attributes and player statistics, not a client reroll control.

**Consequence.** IVs become visible in the encounter response; the client does not compute them from a local table. Shiny is set by the encounter response/server. Scan radius and refresh are settings, so a spoofed client that exceeds them is asking the server to reject or rate-limit, not bypassing a local check.

### 11.8 Sensors and activity recognition

The game manifest requests `ACTIVITY_RECOGNITION` and the health permissions `READ_STEPS`, `READ_DISTANCE`, `READ_ACTIVE_CALORIES_BURNED`, `READ_WHEELCHAIR_PUSHES` and `READ_HEALTH_DATA_IN_BACKGROUND`, plus `FOREGROUND_SERVICE_LOCATION` and `FOREGROUND_SERVICE_HEALTH` (Appendix D).

Components that can observe motion:

- service `com.nianticlabs.background.sensor.SensorListenerService`
- receiver `com.nianticlabs.background.sensor.SensorBootReceiver`
- receiver `com.nianticlabs.background.awareness.ActivityMonitorReceiver`
- receiver `com.nianticlabs.background.awareness.VisitActivityReceiver`
- receiver `com.nianticlabs.platform.niaadvsynclocation.awareness.activitymonitoring.broadcastreceiver.ActivityTransitionReceiver`
- receiver `...CurrentActivityReceiver`
- receiver `com.nianticlabs.platform.niaadvsyncfitness.AdventureSyncListener`

C# metadata and native strings include `StepCounter` (`global-metadata.dat`, `0x3dfc5c`), `AndroidStepCounter` (`0x3e94e2`), `accelerometer` (`0x11a309`), and gyroscope camera settings (`0x1b669a`, `0x1d0da2f`).

No static evidence was found that the game cross-checks spoofed coordinates against accelerometer, gyroscope, magnetometer, step cadence or altitude in Java. The capability exists; the anti-cheat use is `UNVERIFIED`.

### 11.9 Phase 2 exit and belief changes

| Phase 0 belief | Phase 2 result | Status |
|---|---|---|
| Primary gate is Play Integrity device/strong | Java bridge confirmed: nonce in, token out, native `nativeAttestResponse`; Firebase App Check has a second Play Integrity provider | Bridge confirmed, verdict/gating `UNVERIFIED` |
| Zygisk/Magisk leaks via bootloader, mounts, hook pages, package visibility | Quago checks props, `su`, RW mounts, `test-keys`, native root, Magisk and root-manager packages; `quago_player_id` is a player proto field | Checks confirmed, runtime gating `UNVERIFIED` |
| Client cross-checks location against sensors | Sensor/activity services and step-counter code exist; no Java cross-check found | Capability confirmed, use `UNVERIFIED` |
| Server-side behavioural analysis is the long-term detector | Cooldown, scan radius/refresh, encounter range, IV and shiny are server payload/settings fields; Quago ID is server-visible | Supported, algorithm `UNVERIFIED` |
| Mock-provider status is directly observable | AndroidX `LocationCompat.isMock/setMock` have zero game invoke sites; PGRazor constructs `Location`, so the mock flag is false by default | Contradicted at Java layer; native path `UNVERIFIED` |

Phase 2 closes the PGRazor-side location, permission and integrity transport paths. It does not close native il2cpp enforcement, server acceptance rules, runtime Quago execution or Play Integrity verdict handling. Those remain Phase 4/5 questions and must not be presented as proven.

## Appendix A - Java source map (147 files)

Source: direct enumeration of `pgrazor/src/dev/pgrazor` and `pgrazor/src/dev/pgrazor/events`.

| # | File | Lines | Package |
|---:|---|---:|---|
| 1 | `AccountCommandState.java` | 40 | `dev.pgrazor` |
| 2 | `AccountProfileData.java` | 40 | `dev.pgrazor` |
| 3 | `AccountProfiles.java` | 228 | `dev.pgrazor` |
| 4 | `AccountProfileStore.java` | 498 | `dev.pgrazor` |
| 5 | `AccountRestartActivity.java` | 189 | `dev.pgrazor` |
| 6 | `AccountsDialog.java` | 65 | `dev.pgrazor` |
| 7 | `AccountSessions.java` | 63 | `dev.pgrazor` |
| 8 | `AccountSessionTransaction.java` | 153 | `dev.pgrazor` |
| 9 | `AccountSessionVault.java` | 309 | `dev.pgrazor` |
| 10 | `AutomationPanel.java` | 206 | `dev.pgrazor` |
| 11 | `AutoRaid.java` | 92 | `dev.pgrazor` |
| 12 | `AutoRaidDialog.java` | 273 | `dev.pgrazor` |
| 13 | `AutoRaidPreferences.java` | 194 | `dev.pgrazor` |
| 14 | `AutoWalkDialog.java` | 387 | `dev.pgrazor` |
| 15 | `AutoWalkPlanner.java` | 97 | `dev.pgrazor` |
| 16 | `BatchEvolutionSettings.java` | 251 | `dev.pgrazor` |
| 17 | `BerryOverlay.java` | 51 | `dev.pgrazor` |
| 18 | `BerryPriority.java` | 29 | `dev.pgrazor` |
| 19 | `BerryPriorityPicker.java` | 77 | `dev.pgrazor` |
| 20 | `BootstrapProvider.java` | 385 | `dev.pgrazor` |
| 21 | `BuddyEmotionPreferences.java` | 68 | `dev.pgrazor` |
| 22 | `BuddyEmotionSettings.java` | 130 | `dev.pgrazor` |
| 23 | `CameraHeadingState.java` | 51 | `dev.pgrazor` |
| 24 | `CameraSteering.java` | 46 | `dev.pgrazor` |
| 25 | `CatchChance.java` | 59 | `dev.pgrazor` |
| 26 | `CatchOutcomeController.java` | 89 | `dev.pgrazor` |
| 27 | `ChoiceList.java` | 66 | `dev.pgrazor` |
| 28 | `Control.java` | 1598 | `dev.pgrazor` |
| 29 | `Cooldown.java` | 71 | `dev.pgrazor` |
| 30 | `CooldownState.java` | 20 | `dev.pgrazor` |
| 31 | `CoordinateClipboard.java` | 27 | `dev.pgrazor` |
| 32 | `CoordinateInput.java` | 26 | `dev.pgrazor` |
| 33 | `DialogLifecycle.java` | 30 | `dev.pgrazor` |
| 34 | `EncounterCounter.java` | 77 | `dev.pgrazor` |
| 35 | `EncounterWindow.java` | 68 | `dev.pgrazor` |
| 36 | `FeedChooser.java` | 21 | `dev.pgrazor` |
| 37 | `FeedTheme.java` | 743 | `dev.pgrazor` |
| 38 | `FeedUi.java` | 120 | `dev.pgrazor` |
| 39 | `GameBridgeDispatch.java` | 160 | `dev.pgrazor` |
| 40 | `GameGoogleSignIn.java` | 316 | `dev.pgrazor` |
| 41 | `GameLocationDelivery.java` | 487 | `dev.pgrazor` |
| 42 | `GameLocationPermissions.java` | 191 | `dev.pgrazor` |
| 43 | `GameRoutesController.java` | 466 | `dev.pgrazor` |
| 44 | `GameRoutesDetailsDialog.java` | 165 | `dev.pgrazor` |
| 45 | `GameRoutesDialog.java` | 163 | `dev.pgrazor` |
| 46 | `GameRoutesOverlay.java` | 53 | `dev.pgrazor` |
| 47 | `GameRoutesPathView.java` | 92 | `dev.pgrazor` |
| 48 | `GiftBatchDialog.java` | 82 | `dev.pgrazor` |
| 49 | `GiftBatchSettings.java` | 173 | `dev.pgrazor` |
| 50 | `GoogleAuthActivity.java` | 57 | `dev.pgrazor` |
| 51 | `GoogleBrowserAuth.java` | 435 | `dev.pgrazor` |
| 52 | `GpxCodec.java` | 335 | `dev.pgrazor` |
| 53 | `GpxDocuments.java` | 95 | `dev.pgrazor` |
| 54 | `GpxRoute.java` | 53 | `dev.pgrazor` |
| 55 | `GpxRouteDialog.java` | 374 | `dev.pgrazor` |
| 56 | `GpxStore.java` | 126 | `dev.pgrazor` |
| 57 | `GymAutomationPreferences.java` | 67 | `dev.pgrazor` |
| 58 | `GymAutomationSettings.java` | 157 | `dev.pgrazor` |
| 59 | `GymFeedOverlay.java` | 78 | `dev.pgrazor` |
| 60 | `Hotspots.java` | 56 | `dev.pgrazor` |
| 61 | `HotspotsDialog.java` | 62 | `dev.pgrazor` |
| 62 | `LiveFeedClient.java` | 290 | `dev.pgrazor` |
| 63 | `LiveFeedData.java` | 464 | `dev.pgrazor` |
| 64 | `LiveFeedDialog.java` | 878 | `dev.pgrazor` |
| 65 | `LiveFeedFilterDialog.java` | 467 | `dev.pgrazor` |
| 66 | `LiveFeedFilters.java` | 268 | `dev.pgrazor` |
| 67 | `LiveFeedIcons.java` | 100 | `dev.pgrazor` |
| 68 | `LiveFeedSession.java` | 127 | `dev.pgrazor` |
| 69 | `LocalTimeClock.java` | 40 | `dev.pgrazor` |
| 70 | `LocalTimeOverlay.java` | 50 | `dev.pgrazor` |
| 71 | `LocationState.java` | 40 | `dev.pgrazor` |
| 72 | `LogActivity.java` | 70 | `dev.pgrazor` |
| 73 | `LogExport.java` | 152 | `dev.pgrazor` |
| 74 | `MapCatchBadge.java` | 45 | `dev.pgrazor` |
| 75 | `MapCatchStatus.java` | 29 | `dev.pgrazor` |
| 76 | `MapPoiLayer.java` | 378 | `dev.pgrazor` |
| 77 | `MapProjection.java` | 21 | `dev.pgrazor` |
| 78 | `MapSearchDialog.java` | 238 | `dev.pgrazor` |
| 79 | `MapTapSequence.java` | 18 | `dev.pgrazor` |
| 80 | `MapTheme.java` | 132 | `dev.pgrazor` |
| 81 | `MapTileCache.java` | 95 | `dev.pgrazor` |
| 82 | `MapTileSource.java` | 186 | `dev.pgrazor` |
| 83 | `MenuIcon.java` | 201 | `dev.pgrazor` |
| 84 | `MotionEngine.java` | 243 | `dev.pgrazor` |
| 85 | `NativeCore.java` | 29 | `dev.pgrazor` |
| 86 | `NativeJavaHooks.java` | 14 | `dev.pgrazor` |
| 87 | `NativeLocationGetters.java` | 88 | `dev.pgrazor` |
| 88 | `NativeLocationValues.java` | 21 | `dev.pgrazor` |
| 89 | `NativeRuntimeBootstrap.java` | 91 | `dev.pgrazor` |
| 90 | `NativeRuntimeTransport.java` | 525 | `dev.pgrazor` |
| 91 | `OneShotAutomation.java` | 116 | `dev.pgrazor` |
| 92 | `OverlayDrag.java` | 128 | `dev.pgrazor` |
| 93 | `Pad.java` | 646 | `dev.pgrazor` |
| 94 | `PgAssets.java` | 57 | `dev.pgrazor` |
| 95 | `PlaceSearchClient.java` | 144 | `dev.pgrazor` |
| 96 | `PogoFeedClient.java` | 619 | `dev.pgrazor` |
| 97 | `PogoFeedData.java` | 710 | `dev.pgrazor` |
| 98 | `PogoFeedDialog.java` | 1659 | `dev.pgrazor` |
| 99 | `PogoFeedFilterDialog.java` | 559 | `dev.pgrazor` |
| 100 | `PogoFeedFilters.java` | 241 | `dev.pgrazor` |
| 101 | `PogoFeedIcons.java` | 101 | `dev.pgrazor` |
| 102 | `PogoFeedModeFilterDialog.java` | 587 | `dev.pgrazor` |
| 103 | `PogoFeedModes.java` | 393 | `dev.pgrazor` |
| 104 | `PokemonCategories.java` | 101 | `dev.pgrazor` |
| 105 | `PokemonOptionFilter.java` | 77 | `dev.pgrazor` |
| 106 | `PokemonSpeciesDialog.java` | 292 | `dev.pgrazor` |
| 107 | `PreviewActivity.java` | 122 | `dev.pgrazor` |
| 108 | `QuickLocationDialogs.java` | 152 | `dev.pgrazor` |
| 109 | `QuickMenu.java` | 175 | `dev.pgrazor` |
| 110 | `ResearchPreferences.java` | 137 | `dev.pgrazor` |
| 111 | `ResearchSettings.java` | 214 | `dev.pgrazor` |
| 112 | `RootDiagnostics.java` | 23 | `dev.pgrazor` |
| 113 | `RootedEntry.java` | 44 | `dev.pgrazor` |
| 114 | `RootedHooks.java` | 184 | `dev.pgrazor` |
| 115 | `RootedLogDialog.java` | 137 | `dev.pgrazor` |
| 116 | `RootedRestart.java` | 33 | `dev.pgrazor` |
| 117 | `RootedRuntime.java` | 157 | `dev.pgrazor` |
| 118 | `RouteStart.java` | 47 | `dev.pgrazor` |
| 119 | `RuntimeAbi.java` | 61 | `dev.pgrazor` |
| 120 | `RuntimeHealth.java` | 27 | `dev.pgrazor` |
| 121 | `RuntimeMailbox.java` | 425 | `dev.pgrazor` |
| 122 | `SavedPlaces.java` | 109 | `dev.pgrazor` |
| 123 | `SessionStats.java` | 75 | `dev.pgrazor` |
| 124 | `SessionStatsCard.java` | 235 | `dev.pgrazor` |
| 125 | `SessionStatsHistory.java` | 152 | `dev.pgrazor` |
| 126 | `SettingsBackup.java` | 114 | `dev.pgrazor` |
| 127 | `SettingsBackupRules.java` | 103 | `dev.pgrazor` |
| 128 | `SettingsPanel.java` | 1300 | `dev.pgrazor` |
| 129 | `SettingsSearch.java` | 279 | `dev.pgrazor` |
| 130 | `SettingsUi.java` | 370 | `dev.pgrazor` |
| 131 | `SettingsWriter.java` | 97 | `dev.pgrazor` |
| 132 | `ShinyScanner.java` | 341 | `dev.pgrazor` |
| 133 | `ShinyScanPreferences.java` | 90 | `dev.pgrazor` |
| 134 | `ShundoOverlay.java` | 122 | `dev.pgrazor` |
| 135 | `ShundoPacing.java` | 45 | `dev.pgrazor` |
| 136 | `ShundoSniper.java` | 658 | `dev.pgrazor` |
| 137 | `SmartCatchPreferences.java` | 101 | `dev.pgrazor` |
| 138 | `SmartCatchSettings.java` | 137 | `dev.pgrazor` |
| 139 | `TeleportDialog.java` | 35 | `dev.pgrazor` |
| 140 | `TimeZoneLookup.java` | 480 | `dev.pgrazor` |
| 141 | `TransferKeepDialog.java` | 22 | `dev.pgrazor` |
| 142 | `UiViewport.java` | 37 | `dev.pgrazor` |
| 143 | `UiViewportPolicy.java` | 25 | `dev.pgrazor` |
| 144 | `VgpController.java` | 152 | `dev.pgrazor` |
| 145 | `WorldMapDialog.java` | 717 | `dev.pgrazor` |
| 146 | `events/EventPanel.java` | 168 | `dev.pgrazor.events` |
| 147 | `events/EventSettings.java` | 121 | `dev.pgrazor.events` |

## Appendix B — Screenshot index (186 images)

Source: direct enumeration and image-header read. All images are 720x1600 JPEG.

| # | Corpus | File | Pixels | Bytes |
|---:|---|---|---|---:|
| 1 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.06 PM (1).jpeg` | 720x1600 | 82690 |
| 2 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.06 PM.jpeg` | 720x1600 | 97012 |
| 3 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.07 PM (1).jpeg` | 720x1600 | 124845 |
| 4 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.07 PM (2).jpeg` | 720x1600 | 87371 |
| 5 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.07 PM.jpeg` | 720x1600 | 59431 |
| 6 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.08 PM (1).jpeg` | 720x1600 | 91875 |
| 7 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.08 PM (2).jpeg` | 720x1600 | 73583 |
| 8 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.08 PM (3).jpeg` | 720x1600 | 78201 |
| 9 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.08 PM.jpeg` | 720x1600 | 82501 |
| 10 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.09 PM (1).jpeg` | 720x1600 | 75948 |
| 11 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.09 PM (2).jpeg` | 720x1600 | 100017 |
| 12 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.09 PM (3).jpeg` | 720x1600 | 107366 |
| 13 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.09 PM.jpeg` | 720x1600 | 69494 |
| 14 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.10 PM (1).jpeg` | 720x1600 | 75946 |
| 15 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.10 PM (2).jpeg` | 720x1600 | 103351 |
| 16 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.10 PM.jpeg` | 720x1600 | 96894 |
| 17 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.11 PM (1).jpeg` | 720x1600 | 84440 |
| 18 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.11 PM (2).jpeg` | 720x1600 | 95452 |
| 19 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.11 PM (3).jpeg` | 720x1600 | 91451 |
| 20 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.11 PM.jpeg` | 720x1600 | 103478 |
| 21 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.12 PM (1).jpeg` | 720x1600 | 151019 |
| 22 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.12 PM (2).jpeg` | 720x1600 | 99219 |
| 23 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.12 PM (3).jpeg` | 720x1600 | 108483 |
| 24 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.12 PM.jpeg` | 720x1600 | 93962 |
| 25 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.06 PM.jpeg` | 720x1600 | 52308 |
| 26 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.07 PM (1).jpeg` | 720x1600 | 68496 |
| 27 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.07 PM (2).jpeg` | 720x1600 | 57859 |
| 28 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.07 PM (3).jpeg` | 720x1600 | 30777 |
| 29 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.07 PM.jpeg` | 720x1600 | 71196 |
| 30 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.11 PM (1).jpeg` | 720x1600 | 62639 |
| 31 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.11 PM (2).jpeg` | 720x1600 | 55155 |
| 32 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.11 PM (3).jpeg` | 720x1600 | 55139 |
| 33 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.11 PM.jpeg` | 720x1600 | 101419 |
| 34 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.12 PM (1).jpeg` | 720x1600 | 43281 |
| 35 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.12 PM (2).jpeg` | 720x1600 | 45157 |
| 36 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.12 PM.jpeg` | 720x1600 | 42480 |
| 37 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.13 PM (1).jpeg` | 720x1600 | 55959 |
| 38 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.13 PM (2).jpeg` | 720x1600 | 36560 |
| 39 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.13 PM (3).jpeg` | 720x1600 | 44460 |
| 40 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.13 PM.jpeg` | 720x1600 | 40910 |
| 41 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.14 PM (1).jpeg` | 720x1600 | 52028 |
| 42 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.14 PM (2).jpeg` | 720x1600 | 54596 |
| 43 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.14 PM (3).jpeg` | 720x1600 | 52945 |
| 44 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.14 PM.jpeg` | 720x1600 | 75255 |
| 45 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.15 PM (1).jpeg` | 720x1600 | 82246 |
| 46 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.15 PM (2).jpeg` | 720x1600 | 66906 |
| 47 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.15 PM.jpeg` | 720x1600 | 37648 |
| 48 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.16 PM (1).jpeg` | 720x1600 | 68386 |
| 49 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.16 PM (2).jpeg` | 720x1600 | 46561 |
| 50 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.16 PM (3).jpeg` | 720x1600 | 29375 |
| 51 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.16 PM.jpeg` | 720x1600 | 44396 |
| 52 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.17 PM (1).jpeg` | 720x1600 | 81194 |
| 53 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.17 PM (2).jpeg` | 720x1600 | 77918 |
| 54 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.17 PM (3).jpeg` | 720x1600 | 79542 |
| 55 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.17 PM.jpeg` | 720x1600 | 80301 |
| 56 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.18 PM (1).jpeg` | 720x1600 | 57058 |
| 57 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.18 PM (2).jpeg` | 720x1600 | 52801 |
| 58 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.18 PM (3).jpeg` | 720x1600 | 53415 |
| 59 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.18 PM.jpeg` | 720x1600 | 36656 |
| 60 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.19 PM (1).jpeg` | 720x1600 | 46881 |
| 61 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.19 PM (2).jpeg` | 720x1600 | 52788 |
| 62 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.19 PM.jpeg` | 720x1600 | 57694 |
| 63 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.20 PM (1).jpeg` | 720x1600 | 57824 |
| 64 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.20 PM (2).jpeg` | 720x1600 | 77354 |
| 65 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.20 PM (3).jpeg` | 720x1600 | 75152 |
| 66 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.20 PM.jpeg` | 720x1600 | 43232 |
| 67 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.21 PM (1).jpeg` | 720x1600 | 68220 |
| 68 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.21 PM (2).jpeg` | 720x1600 | 59052 |
| 69 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.21 PM (3).jpeg` | 720x1600 | 28666 |
| 70 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.21 PM.jpeg` | 720x1600 | 75880 |
| 71 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.22 PM (1).jpeg` | 720x1600 | 44576 |
| 72 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.22 PM (2).jpeg` | 720x1600 | 166989 |
| 73 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.22 PM.jpeg` | 720x1600 | 58137 |
| 74 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.04 PM (1).jpeg` | 720x1600 | 141243 |
| 75 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.04 PM (2).jpeg` | 720x1600 | 194247 |
| 76 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.04 PM (3).jpeg` | 720x1600 | 138202 |
| 77 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.04 PM.jpeg` | 720x1600 | 67106 |
| 78 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.05 PM.jpeg` | 720x1600 | 64675 |
| 79 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.07 PM (1).jpeg` | 720x1600 | 118877 |
| 80 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.07 PM.jpeg` | 720x1600 | 91868 |
| 81 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.08 PM (1).jpeg` | 720x1600 | 80583 |
| 82 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.08 PM (2).jpeg` | 720x1600 | 69658 |
| 83 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.08 PM (3).jpeg` | 720x1600 | 102041 |
| 84 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.08 PM.jpeg` | 720x1600 | 99595 |
| 85 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.09 PM (1).jpeg` | 720x1600 | 96357 |
| 86 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.09 PM (2).jpeg` | 720x1600 | 93650 |
| 87 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.09 PM.jpeg` | 720x1600 | 54852 |
| 88 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.10 PM (1).jpeg` | 720x1600 | 113895 |
| 89 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.10 PM (2).jpeg` | 720x1600 | 103322 |
| 90 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.10 PM (3).jpeg` | 720x1600 | 106329 |
| 91 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.10 PM.jpeg` | 720x1600 | 112590 |
| 92 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.11 PM (1).jpeg` | 720x1600 | 111030 |
| 93 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.11 PM (2).jpeg` | 720x1600 | 117496 |
| 94 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.11 PM (3).jpeg` | 720x1600 | 76731 |
| 95 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.11 PM.jpeg` | 720x1600 | 123896 |
| 96 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.12 PM (1).jpeg` | 720x1600 | 74729 |
| 97 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.12 PM (2).jpeg` | 720x1600 | 79035 |
| 98 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.12 PM (3).jpeg` | 720x1600 | 62769 |
| 99 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.12 PM.jpeg` | 720x1600 | 55135 |
| 100 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.13 PM (1).jpeg` | 720x1600 | 83131 |
| 101 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.13 PM (2).jpeg` | 720x1600 | 94812 |
| 102 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.13 PM.jpeg` | 720x1600 | 79678 |
| 103 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.14 PM (1).jpeg` | 720x1600 | 59798 |
| 104 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.14 PM (2).jpeg` | 720x1600 | 73915 |
| 105 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.14 PM (3).jpeg` | 720x1600 | 61087 |
| 106 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.14 PM.jpeg` | 720x1600 | 62003 |
| 107 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.15 PM (1).jpeg` | 720x1600 | 179308 |
| 108 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.15 PM.jpeg` | 720x1600 | 131887 |
| 109 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.50 PM (1).jpeg` | 720x1600 | 72897 |
| 110 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.50 PM.jpeg` | 720x1600 | 184679 |
| 111 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.51 PM (1).jpeg` | 720x1600 | 18468 |
| 112 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.51 PM (2).jpeg` | 720x1600 | 97787 |
| 113 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.51 PM (3).jpeg` | 720x1600 | 96495 |
| 114 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.51 PM.jpeg` | 720x1600 | 108855 |
| 115 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.52 PM (1).jpeg` | 720x1600 | 63283 |
| 116 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.52 PM (2).jpeg` | 720x1600 | 17802 |
| 117 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.52 PM.jpeg` | 720x1600 | 90342 |
| 118 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.53 PM (1).jpeg` | 720x1600 | 103627 |
| 119 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.53 PM (2).jpeg` | 720x1600 | 64366 |
| 120 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.53 PM (3).jpeg` | 720x1600 | 62682 |
| 121 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.53 PM.jpeg` | 720x1600 | 106034 |
| 122 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.54 PM (1).jpeg` | 720x1600 | 66865 |
| 123 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.54 PM (2).jpeg` | 720x1600 | 72126 |
| 124 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.54 PM.jpeg` | 720x1600 | 60201 |
| 125 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.32 PM (1).jpeg` | 720x1600 | 122836 |
| 126 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.32 PM (2).jpeg` | 720x1600 | 124302 |
| 127 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.32 PM (3).jpeg` | 720x1600 | 160109 |
| 128 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.32 PM.jpeg` | 720x1600 | 38994 |
| 129 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.33 PM.jpeg` | 720x1600 | 187521 |
| 130 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.39 PM (1).jpeg` | 720x1600 | 185389 |
| 131 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.39 PM.jpeg` | 720x1600 | 176357 |
| 132 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.40 PM (1).jpeg` | 720x1600 | 168525 |
| 133 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.40 PM (2).jpeg` | 720x1600 | 169677 |
| 134 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.40 PM (3).jpeg` | 720x1600 | 138094 |
| 135 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.40 PM.jpeg` | 720x1600 | 193496 |
| 136 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.41 PM (1).jpeg` | 720x1600 | 116190 |
| 137 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.41 PM (2).jpeg` | 720x1600 | 61838 |
| 138 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.41 PM (3).jpeg` | 720x1600 | 97550 |
| 139 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.41 PM.jpeg` | 720x1600 | 202659 |
| 140 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.42 PM (1).jpeg` | 720x1600 | 70738 |
| 141 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.42 PM (2).jpeg` | 720x1600 | 99398 |
| 142 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.42 PM.jpeg` | 720x1600 | 39478 |
| 143 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.43 PM (1).jpeg` | 720x1600 | 89665 |
| 144 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.43 PM (2).jpeg` | 720x1600 | 61309 |
| 145 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.43 PM (3).jpeg` | 720x1600 | 63945 |
| 146 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.43 PM.jpeg` | 720x1600 | 99475 |
| 147 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.44 PM (1).jpeg` | 720x1600 | 86716 |
| 148 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.44 PM (2).jpeg` | 720x1600 | 129305 |
| 149 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.44 PM (3).jpeg` | 720x1600 | 131719 |
| 150 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.44 PM.jpeg` | 720x1600 | 97921 |
| 151 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.45 PM (1).jpeg` | 720x1600 | 131426 |
| 152 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.45 PM (2).jpeg` | 720x1600 | 131112 |
| 153 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.45 PM.jpeg` | 720x1600 | 135256 |
| 154 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.46 PM (1).jpeg` | 720x1600 | 131690 |
| 155 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.46 PM (2).jpeg` | 720x1600 | 135083 |
| 156 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.46 PM.jpeg` | 720x1600 | 67707 |
| 157 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.47 PM (1).jpeg` | 720x1600 | 130194 |
| 158 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.47 PM (2).jpeg` | 720x1600 | 87550 |
| 159 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.47 PM (3).jpeg` | 720x1600 | 81870 |
| 160 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.47 PM.jpeg` | 720x1600 | 128700 |
| 161 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.48 PM (1).jpeg` | 720x1600 | 75830 |
| 162 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.48 PM (2).jpeg` | 720x1600 | 77312 |
| 163 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.48 PM (3).jpeg` | 720x1600 | 71867 |
| 164 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.48 PM.jpeg` | 720x1600 | 73218 |
| 165 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.49 PM (1).jpeg` | 720x1600 | 72675 |
| 166 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.49 PM (2).jpeg` | 720x1600 | 80747 |
| 167 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.49 PM (3).jpeg` | 720x1600 | 76937 |
| 168 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.49 PM.jpeg` | 720x1600 | 76259 |
| 169 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.50 PM (1).jpeg` | 720x1600 | 66884 |
| 170 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.50 PM (2).jpeg` | 720x1600 | 76399 |
| 171 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.50 PM (3).jpeg` | 720x1600 | 78268 |
| 172 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.50 PM.jpeg` | 720x1600 | 77401 |
| 173 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.51 PM (1).jpeg` | 720x1600 | 78135 |
| 174 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.51 PM (2).jpeg` | 720x1600 | 78437 |
| 175 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.51 PM.jpeg` | 720x1600 | 74399 |
| 176 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.52 PM (1).jpeg` | 720x1600 | 70785 |
| 177 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.52 PM (2).jpeg` | 720x1600 | 76080 |
| 178 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.52 PM (3).jpeg` | 720x1600 | 79602 |
| 179 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.52 PM.jpeg` | 720x1600 | 75360 |
| 180 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.53 PM (1).jpeg` | 720x1600 | 128895 |
| 181 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.53 PM (2).jpeg` | 720x1600 | 113266 |
| 182 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.53 PM (3).jpeg` | 720x1600 | 119254 |
| 183 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.53 PM.jpeg` | 720x1600 | 77855 |
| 184 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.54 PM (1).jpeg` | 720x1600 | 188708 |
| 185 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.54 PM (2).jpeg` | 720x1600 | 176593 |
| 186 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.54 PM.jpeg` | 720x1600 | 111861 |

## Appendix C — APK hashes

Source: `Get-FileHash -Algorithm SHA256` over `pgrazor/input/`.

| File | Bytes | SHA-256 |
|---|---:|---|
| `com.nianticlabs.pokemongo_0.437.0-2026110902_1arch_7b717b2c2f724a2e37e8f308e187da3f_apkmirror.com.apkm` | 169,558,773 | `5be1ff372d8a3aa1c9ce9f4014b3825119086feaf71aae6b0538636acafebdd3` |
| `HushPogo (1).apk` | 195,548,294 | `5f30d1a31821f2a5397ee3c0e4015fe810eb586b2f8dc317194e1d3c8fb835d1` |
| `PGRazor (5).apk` | 186,207,943 | `ee122affe64f66595d83fa3ab564f4c8bb1772c8793faa270b41ee590328bc88` |
| `pgs-delta-2.0.19.apk` | 205,170,863 | `0a7d4f8896a3bf42f95240d6ac28b57c6c9b726bd4f236dd0c249800d2c85284` |
| `pgs1.278.2_0.437.0_FDfiy(arm64).apk` | 211,797,104 | `6bac55f670445aaf3285773567d7ee71d0a597cc1ea99a1dc4d0224bd7375d55` |
| `Rasiel.apk` | 200,070,055 | `db3a9249110c7c3303eb022c6bc25e05c8ed98833778537e5983319f8d3f2cf1` |

## Appendix D — Game manifest components

Source: binary AXML of `base.apk` extracted from the pinned APKM. Component names and attributes are decoded; there are no source line numbers for binary AXML.

## Permissions

| Permission | Flags |
|---|---|
| `com.android.vending.BILLING` | `` |
| `android.permission.CAMERA` | `` |
| `android.permission.VIBRATE` | `` |
| `android.permission.BLUETOOTH_SCAN` | `` |
| `android.permission.BLUETOOTH_ADVERTISE` | `` |
| `android.permission.BLUETOOTH_CONNECT` | `` |
| `android.permission.ACCESS_FINE_LOCATION` | `` |
| `android.permission.ACCESS_COARSE_LOCATION` | `` |
| `android.permission.FOREGROUND_SERVICE` | `` |
| `android.permission.POST_NOTIFICATIONS` | `` |
| `android.permission.BLUETOOTH` | `30` |
| `android.permission.BLUETOOTH_ADMIN` | `30` |
| `android.permission.READ_EXTERNAL_STORAGE` | `32` |
| `android.permission.WRITE_EXTERNAL_STORAGE` | `32` |
| `android.permission.INTERNET` | `` |
| `android.permission.GET_ACCOUNTS` | `` |
| `android.permission.USE_CREDENTIALS` | `` |
| `android.permission.ACCESS_NETWORK_STATE` | `` |
| `android.permission.WAKE_LOCK` | `` |
| `android.permission.ACCESS_WIFI_STATE` | `` |
| `com.google.android.gms.permission.ACTIVITY_RECOGNITION` | `` |
| `com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE` | `` |
| `android.permission.USE_BIOMETRIC` | `` |
| `android.permission.USE_FINGERPRINT` | `` |
| `com.google.android.c2dm.permission.RECEIVE` | `` |
| `com.google.android.gms.permission.AD_ID` | `` |
| `android.permission.ACCESS_ADSERVICES_ATTRIBUTION` | `` |
| `android.permission.ACCESS_ADSERVICES_AD_ID` | `` |
| `android.permission.RECEIVE_BOOT_COMPLETED` | `` |
| `android.permission.ACCESS_ADSERVICES_CUSTOM_AUDIENCE` | `` |
| `android.permission.ACCESS_ADSERVICES_TOPICS` | `` |
| `com.nianticlabs.pokemongo.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | `` |
| `com.nianticlabs.pokemongo.permission.C2D_MESSAGE` | `` |
| `android.permission.ACCESS_BACKGROUND_LOCATION` | `` |
| `android.permission.ACTIVITY_RECOGNITION` | `` |
| `android.permission.FOREGROUND_SERVICE_LOCATION` | `` |
| `android.permission.FOREGROUND_SERVICE_HEALTH` | `` |
| `com.nianticlabs.pokemongo.bgcore.util.contentProviderPermission` | `` |
| `android.permission.health.READ_ACTIVE_CALORIES_BURNED` | `` |
| `android.permission.health.READ_DISTANCE` | `` |
| `android.permission.health.READ_STEPS` | `` |
| `android.permission.health.READ_WHEELCHAIR_PUSHES` | `` |
| `android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND` | `` |
| `com.samsung.android.iap.permission.BILLING` | `` |
| `com.nianticlabs.pokemongo.permission.RECEIVE_LOCATION_EVENTS_PERMISSION` | `` |
| `android.permission.READ_CONTACTS` | `` |
| `android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE` | `` |
| `com.nianticlabs.pokemongo.platform.niaadvsyncreporter.util.contentProviderPermission` | `` |
| `android.permission.READ_PRIVILEGED_PHONE_STATE` | `` |

## Features

| Feature | Required |
|---|---|
| `android.hardware.camera` | `false` |
| `android.hardware.camera.autofocus` | `false` |
| `android.hardware.camera.flash` | `false` |
| `` | `` |
| `android.hardware.location.gps` | `true` |
| `android.hardware.location` | `false` |
| `android.hardware.camera.front` | `false` |
| `android.hardware.sensor.accelerometer` | `false` |
| `android.hardware.touchscreen` | `true` |
| `android.hardware.touchscreen.multitouch` | `false` |
| `android.hardware.touchscreen.multitouch.distinct` | `false` |
| `android.hardware.bluetooth_le` | `false` |

## Application attributes

- `label` = `@0x7f110056`
- `icon` = `@0x7f0f0000`
- `name` = `com.nianticproject.holoholo.libholoholo.unity.WorkManagerApplication`
- `debuggable` = `false`
- `allowBackup` = `true`
- `supportsRtl` = `true`
- `extractNativeLibs` = `true`
- `fullBackupContent` = `@0x7f140002`
- `usesCleartextTraffic` = `true`
- `appCategory` = `0`
- `appComponentFactory` = `androidx.core.app.CoreComponentFactory`
- `requestLegacyExternalStorage` = `true`
- `allowNativeHeapPointerTagging` = `false`
- `enableOnBackInvokedCallback` = `true`

## activity (35)

| Name | Exported | Process | Permission |
|---|---|---|---|
| `com.nianticproject.holoholo.libholoholo.unity.UnityMainActivity` | `true` | `` | `` |
| `com.nianticlabs.platform.phoneauth.BiometricPromptActivity` | `` | `` | `` |
| `com.facebook.unity.FBUnityLoginActivity` | `` | `` | `` |
| `com.facebook.unity.FBUnityDialogsActivity` | `` | `` | `` |
| `com.facebook.unity.FBUnityAppLinkActivity` | `true` | `` | `` |
| `com.facebook.unity.FBUnityDeepLinkingActivity` | `true` | `` | `` |
| `com.facebook.unity.FBUnityGameRequestActivity` | `` | `` | `` |
| `com.facebook.unity.FBUnityCreateGameGroupActivity` | `` | `` | `` |
| `com.facebook.unity.FBUnityJoinGameGroupActivity` | `` | `` | `` |
| `com.facebook.unity.AppInviteDialogActivity` | `` | `` | `` |
| `com.facebook.CustomTabActivity` | `true` | `` | `` |
| `com.facebook.FacebookActivity` | `` | `` | `` |
| `com.facebook.CustomTabMainActivity` | `` | `` | `` |
| `com.google.android.gms.auth.api.signin.internal.SignInHubActivity` | `false` | `` | `` |
| `com.android.billingclient.api.ProxyBillingActivity` | `false` | `` | `` |
| `com.android.billingclient.api.ProxyBillingActivityV2` | `false` | `` | `` |
| `com.google.android.gms.common.api.GoogleApiActivity` | `false` | `` | `` |
| `com.nianticlabs.background.configuration.FinalDialog` | `` | `` | `` |
| `com.nianticlabs.background.configuration.ManualPermissionDialog` | `` | `` | `` |
| `com.nianticlabs.background.configuration.InitialDialog` | `` | `` | `` |
| `com.nianticlabs.background.configuration.DisableDialog` | `` | `` | `` |
| `com.usabilla.sdk.ubform.screenshot.UbScreenshotActivity` | `` | `` | `` |
| `unity.GetFeedbackUnityFormActivity` | `` | `` | `` |
| `unity.GetFeedbackUnityBannerActivity` | `` | `` | `` |
| `com.google.ar.core.InstallActivity` | `false` | `` | `` |
| `com.samsung.android.sdk.iap.lib.activity.DialogActivity` | `` | `` | `` |
| `com.samsung.android.sdk.iap.lib.activity.CheckPackageActivity` | `` | `` | `` |
| `com.samsung.android.sdk.iap.lib.activity.AccountActivity` | `` | `` | `` |
| `com.samsung.android.sdk.iap.lib.activity.PaymentActivity` | `` | `` | `` |
| `com.onevcat.uniwebview.UniWebViewFileChooserActivity` | `` | `` | `` |
| `com.helpshift.activities.HSMainActivity` | `` | `` | `` |
| `com.helpshift.activities.HSDebugActivity` | `` | `` | `` |
| `com.helpshift.unityproxy.activity.UnityDelegateActivity` | `` | `` | `` |
| `com.nianticlabs.platform.niaadvsyncfitness.healthconnect.HealthConnectPermissionsRationaleActivity` | `true` | `` | `` |
| `com.unity3d.player.UnityPlayerActivity` | `` | `` | `` |

## activity-alias (1)

| Name | Exported | Process | Permission |
|---|---|---|---|
| `com.nianticlabs.platform.niaadvsyncfitness.HealthConnectPermissionsRationaleActivityAndroid14` | `true` | `` | `android.permission.START_VIEW_PERMISSION_USAGE` |

## service (20)

| Name | Exported | Process | Permission |
|---|---|---|---|
| `com.google.android.gms.auth.api.signin.RevocationBoundService` | `true` | `` | `com.google.android.gms.auth.api.signin.permission.REVOCATION_NOTIFICATION` |
| `com.google.firebase.messaging.FirebaseMessagingService` | `false` | `` | `` |
| `com.google.firebase.components.ComponentDiscoveryService` | `false` | `` | `` |
| `com.google.android.gms.measurement.AppMeasurementService` | `false` | `` | `` |
| `com.google.android.gms.measurement.AppMeasurementJobService` | `false` | `` | `android.permission.BIND_JOB_SERVICE` |
| `androidx.health.platform.client.impl.sdkservice.HealthDataSdkService` | `true` | `` | `` |
| `androidx.work.impl.background.systemalarm.SystemAlarmService` | `false` | `` | `` |
| `androidx.work.impl.background.systemjob.SystemJobService` | `true` | `` | `android.permission.BIND_JOB_SERVICE` |
| `androidx.work.impl.foreground.SystemForegroundService` | `false` | `` | `` |
| `androidx.room.MultiInstanceInvalidationService` | `false` | `` | `` |
| `com.google.firebase.messaging.cpp.ListenerService` | `false` | `` | `` |
| `com.google.firebase.messaging.cpp.RegistrationIntentService` | `false` | `` | `` |
| `com.google.android.datatransport.runtime.backends.TransportBackendDiscovery` | `false` | `` | `` |
| `com.google.android.datatransport.runtime.scheduling.jobscheduling.JobInfoSchedulerService` | `false` | `` | `android.permission.BIND_JOB_SERVICE` |
| `com.nianticlabs.background.breadcrumb.SessionManagerService` | `` | `` | `` |
| `com.nianticlabs.background.sensor.SensorListenerService` | `` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.pushnotifications.NotificationListenerService` | `false` | `` | `` |
| `com.google.firebase.messaging.MessageForwardingService` | `true` | `` | `android.permission.BIND_JOB_SERVICE` |
| `com.nianticlabs.platform.niaadvsynclocation.background.LocationForegroundService` | `false` | `` | `` |
| `com.nianticlabs.pokemongoplus.service.BackgroundService` | `false` | `:pgp` | `` |

## provider (8)

| Name | Exported | Process | Permission |
|---|---|---|---|
| `com.nianticlabs.platform.sharedlogin.LoginContentProvider` | `true` | `` | `com.nianticlabs.platform.permission.LOGIN_PROVIDER` |
| `com.google.firebase.provider.FirebaseInitProvider` | `false` | `` | `` |
| `androidx.startup.InitializationProvider` | `false` | `` | `` |
| `com.facebook.internal.FacebookInitProvider` | `false` | `` | `` |
| `com.nianticlabs.bgcore.util.KeyValueContentProvider` | `true` | `` | `com.nianticlabs.pokemongo.bgcore.util.contentProviderPermission` |
| `com.usabilla.sdk.ubform.utils.UbFileProvider` | `false` | `` | `` |
| `androidx.core.content.FileProvider` | `false` | `` | `` |
| `com.nianticlabs.platform.niaadvsyncreporter.util.KeyValueContentProvider` | `true` | `` | `com.nianticlabs.pokemongo.platform.niaadvsyncreporter.util.contentProviderPermission` |

## receiver (31)

| Name | Exported | Process | Permission |
|---|---|---|---|
| `com.google.firebase.iid.FirebaseInstanceIdReceiver` | `true` | `` | `com.google.android.c2dm.permission.SEND` |
| `com.google.android.gms.measurement.AppMeasurementReceiver` | `false` | `` | `` |
| `androidx.work.impl.utils.ForceStopRunnable$BroadcastReceiver` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.ConstraintProxy$BatteryChargingProxy` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.ConstraintProxy$BatteryNotLowProxy` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.ConstraintProxy$StorageNotLowProxy` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.ConstraintProxy$NetworkStateProxy` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.RescheduleReceiver` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.ConstraintProxyUpdateReceiver` | `false` | `` | `` |
| `androidx.work.impl.diagnostics.DiagnosticsReceiver` | `true` | `` | `android.permission.DUMP` |
| `com.facebook.CurrentAccessTokenExpirationBroadcastReceiver` | `false` | `` | `` |
| `com.facebook.AuthenticationTokenManager$CurrentAuthenticationTokenChangedBroadcastReceiver` | `false` | `` | `` |
| `androidx.profileinstaller.ProfileInstallReceiver` | `true` | `` | `android.permission.DUMP` |
| `com.google.android.datatransport.runtime.scheduling.jobscheduling.AlarmManagerSchedulerBroadcastReceiver` | `false` | `` | `` |
| `com.nianticlabs.background.awareness.ActivityMonitorReceiver` | `false` | `` | `com.google.android.gms.permission.ACTIVITY_RECOGNITION` |
| `com.nianticlabs.background.awareness.AwarenessReceiver` | `false` | `` | `` |
| `com.nianticlabs.background.awareness.VisitActivityReceiver` | `false` | `` | `com.google.android.gms.permission.ACTIVITY_RECOGNITION` |
| `com.nianticlabs.background.awareness.VisitDwellFenceReceiver` | `false` | `` | `` |
| `com.nianticlabs.background.awareness.BootReceiver` | `true` | `` | `` |
| `com.nianticlabs.background.sensor.SensorBootReceiver` | `true` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.appwidget.DailyStreaksWidget` | `true` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.appwidget.ActivitySummaryWidget` | `true` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.appwidget.EggsWidget` | `true` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.appwidget.BuddyWidget` | `true` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.autocatcher.GeofenceBroadcastReceiver` | `true` | `` | `` |
| `com.nianticlabs.platform.niaadvsynclocation.awareness.geofence.broadcastreceiver.GeofenceTransitionReceiver` | `true` | `` | `android.permission.ACCESS_BACKGROUND_LOCATION` |
| `com.nianticlabs.platform.niaadvsynclocation.awareness.geofence.broadcastreceiver.GeofenceBootReceiver` | `true` | `` | `` |
| `com.nianticlabs.platform.niaadvsynclocation.awareness.activitymonitoring.broadcastreceiver.ActivityTransitionReceiver` | `true` | `` | `android.permission.ACTIVITY_RECOGNITION` |
| `com.nianticlabs.platform.niaadvsynclocation.awareness.activitymonitoring.broadcastreceiver.CurrentActivityReceiver` | `true` | `` | `android.permission.ACTIVITY_RECOGNITION` |
| `com.nianticlabs.platform.niaadvsyncfitness.AdventureSyncListener` | `true` | `` | `com.nianticlabs.pokemongo.permission.RECEIVE_LOCATION_EVENTS_PERMISSION` |
| `com.unity.androidnotifications.UnityNotificationManager` | `false` | `` | `` |
