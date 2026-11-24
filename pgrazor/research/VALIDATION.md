# Validation — Phase V experiment ledger

Phase V of the UI / contracts / validation dossier (2026-11-24). Every
`UNVERIFIED` item in `DETECTION_SPEC.md` and `TIER_DECISION.md` is assigned a
numbered experiment here. A result is one of **CONFIRMED / REFUTED /
INCONCLUSIVE / BLOCKED**; a refuted claim rewrites the affected dossier file in
place, it does not survive as a footnote.

Runbox on 2026-11-24: Windows, `py -3.12`, Android SDK present, `adb devices -l`
returns an empty list, `kotlinc` not installed. No physical device is attached.
Consequently every runtime experiment below is **BLOCKED**, with the exact
hardware/software it needs. Desk experiments E0.1-E0.5 ran; E0.6 is blocked on a
compiler.

Status legend:

- **CONFIRMED** — measured on this runbox, or established from a primary
  document/code path with the citation given.
- **REFUTED** — measured contrary to the dossier claim; the claim is rewritten.
- **INCONCLUSIVE** — ran, but the observation cannot separate the hypotheses.
- **BLOCKED** — not run; needs the named device/version/stack. Carried forward.

## 0. Desk experiments (run 2026-11-24)

| ID | Question | Command / source | Measured | Status |
|---|---|---|---|---|
| E0.1 | Do the Phase C stubs still match the canonical state, screen and test counts? | `py -3.12 -B work/check_contracts.py` | exit 0, `OK fields=18 types=50 screens=10 tests=10` | **CONFIRMED** |
| E0.2 | Is the provider name realistic (no `hush-GPS` fingerprint)? | `rg -n "hush-GPS\|providerName" pgrazor/research/stubs pgrazor/research/CODE_CONTRACTS.md` | `SpooferState.kt:107` defaults `providerName = "gps"`; `CODE_CONTRACTS.md:92` records the correction; no stub uses `hush-GPS` | **CONFIRMED** |
| E0.3 | Is `LocationEngine.moveTo` reachable from more than the gated controller? | `rg -n "moveTo\(" pgrazor/research/stubs pgrazor/research/CODE_CONTRACTS.md` | declaration only at `LocationEngine.kt:30`; `CODE_CONTRACTS.md:120` makes `SpoofController.requestTeleport` the only caller | **CONFIRMED** (stub level) |
| E0.4 | Does the current delivery path mark a synthetic fix as mock? | `pgrazor/src/dev/pgrazor/GameLocationDelivery.java:319-354`; Phase 2 DEX scan; Android `Location` reference | `new Location(providerName)`; no `setMock`; zero `isMock`/`setMock` invoke sites in the four game DEX files; Android documents `isMock()` as true only when the location is marked mock | **CONFIRMED** (static) |
| E0.5 | Are the official attestation ceilings recorded with a dated source? | `https://developer.android.com/google/play/integrity/verdicts` and `https://developer.android.com/google/play/integrity/standard`, accessed 2026-11-24 | ceiling matrix in §4 | **CONFIRMED** (documentation) |
| E0.6 | Does the stub tree compile? | `kotlinc` | not installed | **BLOCKED** — needs Kotlin compiler 2.x; text checker is not a compiler |

E0.4 is a static result about PGRazor's own `Location` object. Whether the game,
Quago or a third-party SDK *reads* the flag is E2, not E0.4.

## 1. Device experiments

Each block is the full protocol. `Status` in the summary table (§3) is the
current state, not the intended outcome.

### E1 — Play Integrity device and app verdicts with/without the hiding chain

**Question.** On a stock signed game installed on a rooted device, what does
Play Integrity return for `deviceRecognitionVerdict`, `appRecognitionVerdict`,
`appLicensingVerdict` and `deviceAttributes.sdkVersion` in each posture:
stock locked, rooted with no hiding, Zygisk + DenyList, DenyList + Shamiko,
DenyList + Shamiko + PIF?

**Setup.** Physical Pixel 6a/7/8 or equivalent with hardware-backed keystore,
Android 13/14/15, stock ROM, unlocked bootloader for the rooted arms. Root
stack: Magisk 27+ (or KernelSU/APatch) → Zygisk Next or NeoZygisk → DenyList +
Shamiko + PIF. Probe: a Play-licensed test app in the same Play account (own
Play internal track, own Cloud project) or the open-source Play Integrity API
Checker; standard request, raw JSON logged. The game's own
`PlayIntegrityService` takes a request hash from native, so its token cannot be
requested by a third-party probe; use the probe for device posture and the game
logcat for token issuance (E1e).

**Observe.** Exact verdict labels, `sdkVersion`, security patch level,
`appRecognitionVerdict`, `appLicensingVerdict`; repeat 3x per posture. For the
game, `adb logcat` lines `Success! PlayIntegrity response token:` /
`Integrity API throttled; in cooldown` / `Timed out waiting for Integrity token
provider` (`PlayIntegrityService` strings, Phase 2).

**Pass/fail.** Stock: `MEETS_DEVICE_INTEGRITY` present (and `MEETS_STRONG_INTEGRITY`
when the patch is < 1 year). No hiding: empty `deviceRecognitionVerdict`. With
DenyList + Shamiko + PIF: `MEETS_DEVICE_INTEGRITY` restored and game token
issuance succeeds. Any restored-label failure is a REFUTED hiding chain.

**A fail changes.** `DETECTION_SPEC.md` §4 root-hiding chain and
`TIER_DECISION.md` §1/§6; Tier B Detection is capped at 2 per the Phase 0 rule
if integrity cannot be restored.

**Status.** **BLOCKED** — needs rooted Pixel-class device, Android 13-15, the
five posture arms, and a Play-licensed probe app.

### E2 — Mock-provider flag visibility

**Question.** While PGRazor is delivering a synthetic fix, does anything in the
game process read `Location.isMock()` / `isFromMockProvider()`, and what does it
return? Does the synthetic object's flag ever become true?

**Setup.** Rooted device (same as E1), Frida server 16/17 for research only (not
in a production build) or a Zygisk probe that logs calls without changing them.
Hook `android.location.Location.isMock`, `isFromMockProvider`, `setMock`,
`getProvider`, and log every caller/return while spoofing is active. Repeat on
Android 13 and, if available, Android 10/11 for the pre-31 method.

**Observe.** Call count, caller stack, return value, provider name. Cross-check
against a non-spoofed session.

**Pass/fail.** Pass: zero calls, or every call returns `false`, and no
`setMock(true)`. Fail: any `true` return or any game/Quago caller reading it.

**A fail changes.** `DETECTION_SPEC.md` §0 and §3 (real-vs-mock shadowing),
`TIER_DECISION.md` §3 rebuttal. The claim "app-constructed Location is not a
mock" remains true for PGRazor's object; what changes is whether the game can
see a mock signal.

**Status.** **BLOCKED** — needs rooted Android 13 device + Frida/Zygisk probe
(and an API ≤30 device for the deprecated path).

### E3 — Sensor cross-check against injected motion

**Question.** Does the client or server compare injected movement with
accelerometer, gyroscope, step counter, activity recognition or cadence? Does a
10-minute joystick walk at 9.3 km/h credit distance without a matching step
delta?

**Setup.** Device with accelerometer/gyro/step counter (Pixel or moto e13,
Android 13). Capture `dumpsys sensorservice`, game logcat for
`SensorListenerService` / `ActivityMonitorReceiver` / `VisitActivityReceiver`,
a 60 fps screen recording, and Health Connect step delta before/after. Run three
arms: (a) real 10-minute walk, (b) joystick 10-minute walk, (c) teleport-only.
Keep Adventure Sync off in (b)/(c) because PGRazor declines it
(`GameLocationPermissions.java:109-132`).

**Observe.** In-game walked distance, egg distance, step count, activity
transitions, any server rejection; compare (a) vs (b) vs (c).

**Pass/fail.** Pass: (b) credits the same distance as (a) with no step delta and
no rejection — no client-side sensor cross-check observed. Fail: (b) is
suppressed, flagged, or server-rejected while (a) is not.

**A fail changes.** `DETECTION_SPEC.md` §3 (add sensor cross-check as a
producing-code requirement), `TIER_DECISION.md` §2 kill-look ranking.

**Status.** **BLOCKED** — needs sensor-equipped Android 13 device and a 30-minute
session per arm.

### E4 — Server-side sweep on a staged account

**Question.** Is cooldown server-authoritative, and does a teleport/catch/spin
sweep produce a server warning, shadowban or ban? What is the first observable
signal and its latency?

**Setup.** Staged account with no purchases, no trading, not the main account.
Device + game; scripted sequences: 1/5/10/25 km teleports, immediate catch and
spin at each stop, three teleports inside 120 s, and one deliberate
cooldown-bypass attempt. Twenty sequences over one hour, logcat + screen
recording, server responses (cooldown fields, catch/spin errors). Stop at the
first warning; delete the account after capture.

**Observe.** `cooldown_complete*` behaviour, catch/spin acceptance, warning
text/e-mail, shadowban symptoms (empty nearby, no spawns), ban. Record exact
timestamps.

**Pass/fail.** Pass (server-authoritative): actions during cooldown are rejected
or clamped and the client cannot override. No reaction after 20 sequences is
**INCONCLUSIVE**, not a pass. Fail (client-only): actions succeed during the
advertised cooldown.

**A fail changes.** `DETECTION_SPEC.md` §3 single gate and cooldown table,
`TIER_DECISION.md` §2/§6.

**Status.** **BLOCKED** — needs a staged account and a device; requires explicit
user authorisation for the account risk.

### E5 — Android-version attestation ceiling matrix

**Question.** Which device labels are actually returned on Android 12, 13, 14
and 15 for the same app and posture, and do they match the documented ceilings?

**Setup.** Physical devices (or one device per OS) on API 31/32, 33, 34, 35;
same Play-licensed probe as E1; record `deviceRecognitionVerdict`,
`deviceAttributes.sdkVersion`, security patch. Emulators are not evidence for
hardware-backed labels and are marked separately.

**Observe.** Label set per OS/patch, especially `MEETS_STRONG_INTEGRITY` and
`MEETS_BASIC_INTEGRITY`, plus `appLicensingVerdict` (optional labels on 13+ are
omitted when the app is unlicensed — see §4).

**Pass/fail.** Pass: measured labels match §4. Fail: §4 rewritten with the
measured matrix and the maintenance note re-dated.

**A fail changes.** §4 of this file, `DETECTION_SPEC.md` §4.

**Status.** **BLOCKED** — needs physical devices on API 31-35.

### E6 — Quago runtime signal

**Question.** Does Quago's root detection fire on the rooted stack, what does it
log/send, and does the hiding chain suppress it?

**Setup.** Rooted device, same five posture arms as E1. `adb logcat` filtered
for `Quago`, `isRooted`, `QuagoRootDetectionNative`; PCAPdroid or a MITM proxy
with a user CA for the SDK beacon (TLS pinning may hide the payload; DNS/SNI and
timing still count). Static anchors: `libQuagoTool.so`
`Java_com_quago_mobile_sdk_root_QuagoRootDetectionNative_checkForRoot` 0x540;
`classes2.dex` `Lcom/quago/mobile/sdk/y0;->a()Z`; `n0.handleMessage` logs
`isRooted = %s`.

**Observe.** `isRooted` value per arm, beacon host/interval, whether the game
blocks login or features.

**Pass/fail.** Pass: `isRooted=false` with DenyList + Shamiko + PIF and no
feature block. Fail: `true` or a server action tied to the beacon.

**A fail changes.** `DETECTION_SPEC.md` §4, `TIER_DECISION.md` §1/§6.

**Status.** **BLOCKED** — needs rooted Android 13 device and network capture.

### E7 — Firebase App Check / secondary attestation path

**Question.** Does the Firebase App Check PlayIntegrity provider issue tokens,
and does its verdict differ from the Play Integrity bridge?

**Setup.** Device + game; logcat `Firebase`, `AppCheck`, `PlayIntegrityProvider`;
network capture as E6. Static anchors: `libFirebaseCppApp-13_0_0.so`
`Firebase_AppCheck_CSharp_PlayIntegrityProviderFactoryInternal_CreateProvider`,
`firebase::app_check::PlayIntegrityProviderFactory`.

**Observe.** Token request/success/failure, provider name, any server rejection.

**Pass/fail.** Pass: token issuance succeeds in Tier B posture. Fail: App Check
fails while Play Integrity succeeds (or vice versa) — separate gate.

**A fail changes.** `DETECTION_SPEC.md` §1/§4.

**Status.** **BLOCKED** — needs device + network capture.

### E8 — Time-to-teleport and time-to-toggle-catch

**Question.** Does the Phase U target hold from cold overlay open: teleport
≤ 3.0 s and catch toggle ≤ 1.5 s?

**Setup.** 720×1600 device (moto e13 class), 60 fps screen recording, 10 cold
trials each. Start from overlay dismissed/force-stopped, tap bubble, navigate,
commit teleport; separately tap bubble → Automation → catch toggle. Measure
first frame of tap to first frame of committed state/teleport acknowledgement.

**Observe.** p50/p90 per trial; any scroll required; mis-taps.

**Pass/fail.** p90 teleport ≤ 3.0 s, p90 catch toggle ≤ 1.5 s. Fail: UI_SPEC
density/entry paths amended.

**A fail changes.** `UI_SPEC.md` §6/§7 density and targets.

**Status.** **BLOCKED** — needs a built UI and a 720×1600 device; the Phase C
tree is stubs only.

### E9 — Overlay alpha, safe area and catch-ring occlusion

**Question.** Do the alpha model and placement keep the game's catch ring clear
in portrait and landscape, and is the cooldown chip never below 0.55 alpha?

**Setup.** Same device; screenshot at idle, encounter, panel open, landscape;
sample panel/scrim/joystick/HUD/bubble pixels; overlay bounds from
`dumpsys window`/`uiautomator`; compare against the central 60% catch ring.

**Observe.** Measured alpha per surface, overlap with the ring, bubble/joystick
safe-area offsets, chip visibility during encounter dim.

**Pass/fail.** Pass: measured alpha within ±0.05 of §2 values; no control inside
the central ring; chip ≥ 0.55. Fail: UI_SPEC §2/§5 amended.

**A fail changes.** `UI_SPEC.md` §2/§5.

**Status.** **BLOCKED** — needs built UI + device; screenshots from a stub tree
would be decoration.

### E10 — Delivered fix fields versus the contract

**Question.** Does a delivered fix carry provider `gps`/original, per-fix
altitude and accuracy, and real timestamps, rather than the old constants
10 m / 5 m?

**Setup.** Rooted device with an instrumented build or a logcat probe at
`GameLocationDelivery.deliver`; capture 100 fixes across three terrains
(coastal, park, urban) and two modes (joystick, teleport).

**Observe.** provider name, altitude, accuracy, `time`,
`elapsedRealtimeNanos`, speed/bearing.

**Pass/fail.** Pass: provider never a custom fingerprint; altitude varies with
terrain; accuracy in the 5-7 m band with noise; timestamps monotonic and real.
Fail: constants or a custom provider reappear.

**A fail changes.** `CODE_CONTRACTS.md` LocationEngine/DeliveryChannel,
`DETECTION_SPEC.md` §3.

**Status.** **BLOCKED** — needs an instrumented build + rooted device.

### E11 — Permission bypass visibility

**Question.** Does the game see location permission as granted while Android's
OS grant state is unchanged, and does Adventure Sync stay declined?

**Setup.** Device; `dumpsys package com.nianticlabs.pokemongo` before/after;
in-game permission prompts; `GameLocationPermissions.java:88-99,109-132`;
trigger an Adventure Sync dialog while spoofing.

**Observe.** OS grant bits, in-game status (`GRANTED_IN_USE`,
`GRANTED_ALWAYS`), dialog appearance/dismissal.

**Pass/fail.** Pass: OS grants unchanged, in-game sees granted, Adventure Sync
declined. Fail: OS grant changes or the dialog appears.

**A fail changes.** `DETECTION_SPEC.md` §1, `ARCHITECTURE.md` §3.

**Status.** **BLOCKED** — needs device + built module.

### E12 — Hiding-chain matrix, combined PI + Quago

**Question.** Which posture satisfies both gates at once: stock, Magisk only,
+ Zygisk Next, + DenyList + Shamiko, + PIF?

**Setup.** One device, five arms, run E1 (probe labels + game token) and E6
(Quago log) per arm; three repeats.

**Observe.** PI labels, game token success, Quago `isRooted`.

**Pass/fail.** Pass: at least one rooted arm returns `MEETS_DEVICE_INTEGRITY`,
issues a game token, and logs `isRooted=false`. Fail: no arm passes both.

**A fail changes.** `DETECTION_SPEC.md` §4, `TIER_DECISION.md` §1/§6; Tier B
Detection capped at 2 if PI cannot be restored.

**Status.** **BLOCKED** — needs rooted device + five-arm matrix.

### E13 — Cooldown gate runtime reachability

**Question.** Does every teleport entry point actually take the single gate, and
does a blocked call return remaining time instead of moving?

**Setup.** Built Tier B UI; attempt teleport from map double-tap, coordinate
dialog, route hop and automation at 0/10/30/60 s after a prior teleport; log
`GateResult`.

**Observe.** `Allowed`/`Blocked.remainingMs`, position unchanged on block, no
bypass from any entry point.

**Pass/fail.** Pass: all four entry points blocked while the gate is closed and
the cooldown chip shows the same remaining time. Fail: any direct `moveTo`.

**A fail changes.** `CODE_CONTRACTS.md` CooldownGate/SpoofController,
`DETECTION_SPEC.md` §3.

**Status.** **BLOCKED** — needs implementation + device; stubs have no runtime.

### E14 — Automation server acceptance

**Question.** Do auto catch, auto spin and auto transfer succeed without server
rejection over a one-hour session at human cadence?

**Setup.** Staged account + device; automation on, 9.3 km/h joystick, 1 hour;
log catch/spin/transfer results and any cooldown/softban; control arm with
manual play.

**Observe.** Success ratios, cooldown errors, warnings, inventory deltas.

**Pass/fail.** Pass: no rejection beyond normal cooldowns and no warning. Fail:
server rejects or flags automation at human cadence.

**A fail changes.** `DETECTION_SPEC.md` §3/§5, `TIER_DECISION.md` §2.

**Status.** **BLOCKED** — needs implementation + staged account + device.

## 2. Summary table

| ID | Question | Measured | Status | Files affected on result |
|---|---|---|---|---|
| E0.1 | Contract counts | `OK fields=18 types=50 screens=10 tests=10`, exit 0 | **CONFIRMED** | `CODE_CONTRACTS.md`, `UI_SPEC.md` |
| E0.2 | Provider realism | default `gps`; no `hush-GPS` | **CONFIRMED** | `CODE_CONTRACTS.md` |
| E0.3 | Single gate reachability | declaration only; controller is sole caller | **CONFIRMED** | `CODE_CONTRACTS.md` |
| E0.4 | Mock flag on synthetic fix | `new Location(providerName)`, no `setMock`; zero game invoke sites | **CONFIRMED** (static) | `DETECTION_SPEC.md` §0/§3 |
| E0.5 | Attestation ceilings | §4 matrix, dated source | **CONFIRMED** | this file, `DETECTION_SPEC.md` §4 |
| E0.6 | Stub compilation | `kotlinc` absent | **BLOCKED** — needs Kotlin 2.x | `stubs/` |
| E1 | Play Integrity labels per posture | not run | **BLOCKED** — needs rooted Pixel/Android 13-15 + Play-licensed probe | `DETECTION_SPEC.md` §4, `TIER_DECISION.md` §1/§6 |
| E2 | Mock flag read in game | not run | **BLOCKED** — needs rooted Android 13 + Frida/Zygisk probe | `DETECTION_SPEC.md` §0/§3 |
| E3 | Sensor cross-check | not run | **BLOCKED** — needs sensor device + 30 min/arm | `DETECTION_SPEC.md` §3 |
| E4 | Server sweep | not run | **BLOCKED** — needs staged account + device + authorisation | `DETECTION_SPEC.md` §3, `TIER_DECISION.md` §2 |
| E5 | OS ceiling matrix | not run | **BLOCKED** — needs physical API 31-35 devices | §4, `DETECTION_SPEC.md` §4 |
| E6 | Quago runtime | not run | **BLOCKED** — needs rooted device + PCAP | `DETECTION_SPEC.md` §4 |
| E7 | Firebase App Check | not run | **BLOCKED** — needs device + PCAP | `DETECTION_SPEC.md` §1 |
| E8 | UI timing | not run | **BLOCKED** — needs built UI + 720×1600 device | `UI_SPEC.md` §6/§7 |
| E9 | Alpha/occlusion | not run | **BLOCKED** — needs built UI + device | `UI_SPEC.md` §2/§5 |
| E10 | Delivery fields | not run | **BLOCKED** — needs instrumented build + rooted device | `CODE_CONTRACTS.md`, `DETECTION_SPEC.md` §3 |
| E11 | Permission bypass | not run | **BLOCKED** — needs built module + device | `DETECTION_SPEC.md` §1 |
| E12 | Hiding chain combined | not run | **BLOCKED** — needs five-arm rooted matrix | `DETECTION_SPEC.md` §4, `TIER_DECISION.md` §1 |
| E13 | Cooldown gate runtime | not run | **BLOCKED** — needs implementation + device | `CODE_CONTRACTS.md`, `DETECTION_SPEC.md` §3 |
| E14 | Automation acceptance | not run | **BLOCKED** — needs implementation + staged account + device | `DETECTION_SPEC.md` §3/§5 |

No item is left without an experiment. No result is currently REFUTED because
no runtime experiment has run; E0.4 narrows the mock claim to the object PGRazor
constructs, and E2 owns the remaining question.

## 3. Android-version attestation ceilings — standing maintenance note

**Source and check date.** Google Play Integrity verdict documentation,
`https://developer.android.com/google/play/integrity/verdicts`, and standard
request documentation,
`https://developer.android.com/google/play/integrity/standard`, both accessed
2026-11-24. These are the dated anchors for the matrix; if the pages change, the
matrix is re-dated and E5 is re-run.

| OS band | `MEETS_DEVICE_INTEGRITY` | `MEETS_BASIC_INTEGRITY` | `MEETS_STRONG_INTEGRITY` |
|---|---|---|---|
| Android 13+ (API 33+) | Hardware-backed proof the bootloader is locked and the OS is a certified manufacturer image | Google root of trust only; bootloader may be locked or unlocked | Device integrity plus security updates within the last year for all partitions |
| Android 12 and lower (API ≤32) | Device integrity label, but without the 13+ hardware-backed boot proof | Basic system integrity | Hardware-backed boot integrity only; no recent-security-update requirement — gate on `deviceAttributes.sdkVersion` as Google recommends |

Additional ceilings and conditions from the same pages:

- Standard API requests are supported on Android 5.0 (API 21) and higher; the
  game's `minSdk` is 28, so API 21-27 are out of scope for this product.
- On Android 13+, optional `MEETS_BASIC_INTEGRITY` and `MEETS_STRONG_INTEGRITY`
  labels are returned only if the requesting app is licensed (installed or
  updated from Google Play). An APKMirror-sideloaded game is expected to be
  `UNLICENSED`/`UNRECOGNIZED_VERSION`; that does not remove
  `MEETS_DEVICE_INTEGRITY`, but it can remove the optional labels.
- `appIntegrity` is `PLAY_RECOGNIZED` only when package, certificate and version
  match Play records. Tier B keeps the APK byte-identical and Niantic-signed, so
  the expected result is `PLAY_RECOGNIZED` only if the installed version is in
  Play's records; a repack is `UNRECOGNIZED_VERSION` by definition.
- Standard tokens are replay-protected: re-decrypting the same token clears the
  device verdict and sets app/licensing to `UNEVALUATED`. Any probe that caches
  and replays a token will report a false failure.
- `deviceAttributes.sdkVersion` is not evaluated when the device is not
  trustworthy enough; an empty `deviceAttributes` is a signal, not a missing
  field.

**Cadence.** Re-check this note quarterly (next 2027-02-24), after every Play
Integrity library / Google Play services update, and after every Android
security patch that changes the 12-month strong-integrity window. Record the
device's patch level with the verdict; a strong label on an old patch is a
ceiling event, not a pass.

## 4. What a pass buys, what a fail rewrites

- A pass on E1/E12 keeps Tier B at its current Detection score, with the caveat
  that the game's server verdict is still invisible; only the probe posture and
  the client token issuance are measured.
- A fail on E1/E12 rewrites `DETECTION_SPEC.md` §4 and `TIER_DECISION.md` §1/§6
  and caps Tier B Detection at 2.
- A pass on E2 keeps the "app-constructed location is not a mock" statement;
  a fail moves mock visibility into `DETECTION_SPEC.md` §0 and §3.
- A pass on E3 removes sensor cross-check from the kill-look list; a fail adds it
  as a producing-code requirement and raises the Tier B risk.
- A pass on E4 confirms the single gate as the only client-side cooldown control;
  a fail adds a server-response clamp to `DETECTION_SPEC.md` §3.
- A pass on E8/E9 keeps the Phase U density/alpha model; a fail rewrites
  `UI_SPEC.md` in place.
- A pass on E10 keeps the Phase C provider/altitude/accuracy contract; a fail
  rewrites `CODE_CONTRACTS.md` LocationEngine/DeliveryChannel.
- E5 and the maintenance note are never "done": they carry the dated re-check.
