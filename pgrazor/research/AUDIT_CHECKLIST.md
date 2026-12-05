# Audit checklist - Phase 1R (2026-12-05)

Baseline: `13401ab`. Each rule is one line, then its source and the exact test
used to violate it. A rule is only SATISFIED if a code path proves it; absence
of evidence is not satisfaction.

## 1. Status table

| # | Rule | Status |
|---:|---|---|
| 1 | Single cooldown gate before every position write | **ABSENT** |
| 2 | 9.3 km/h cap, acceleration < 1.5 m/s², +20% buffer | **VIOLATED** |
| 3 | Provider name copied verbatim from the real callback | **VIOLATED** |
| 4 | No `setMock` on the synthetic fix | **SATISFIED** |
| 5 | Accuracy 5-7 m (8 m moving), varied | **VIOLATED** |
| 6 | Terrain-aware altitude, ±2 m noise, never constant | **VIOLATED** |
| 7 | Step cadence jitter ±20% | **VIOLATED** |
| 8 | Scan 20 m base / 200 m max / 200 results, honour min refresh | **VIOLATED** |
| 9 | Transfer batching with inter-batch delay | **ABSENT** |
| 10 | Documented and re-attested hiding chain | **ABSENT** |

## 2. The rules

### Rule 1 - one gate

> No code path may write position without calling `CooldownGate.check(destination)`
> first. One gate covers teleport, double-tap, route hop, autowalk, history
> recall and automation.

Source: `DETECTION_SPEC.md` §3 ("one gate, every entry point"),
`HOT_PATH_PSEUDOCODE.md` §2, `TIER_DECISION.md` §7.

Violation test: enumerate every write to `MotionEngine.position`, `walkTo`,
`walkRoute`, and every `Control.teleport` / `walkTo` / `walkRoute` caller;
check whether a cooldown decision precedes the write.

Result: **ABSENT**. There are **zero** gates. `Control.teleport`
(`Control.java:1150-1155`), `walkTo` (`:1156-1161`), `walkRoute`
(`:1164-1169`) and `startAutoWalk` (`:1170-1175`) write directly.
`GameRoutesController.issueWalk` calls `engine.walkRoute(pts, false)` at
`GameRoutesController.java:459`, bypassing `Control.walkRoute`.
`LocationState.restoreStationary` writes position on startup
(`LocationState.java:22-28`). `Cooldown.record` is called only for gameplay
actions from `Control.cooldownAction` (`Control.java:345-355`); it is a history
estimate, not a gate. The user-facing note at `Cooldown.java:43` says
"Teleporting and walking do not reset it", which confirms the design intent.

### Rule 2 - speed and acceleration

> No delivered speed may exceed 9.3 km/h. Acceleration must stay under
> 1.5 m/s², with a +20% overshoot buffer on the cap.

Source: `DETECTION_SPEC.md` §3, `HOT_PATH_PSEUDOCODE.md` §3.

Violation test: read the speed setter bounds, every preset, every direct speed
assignment, and the step integrator.

Result: **VIOLATED**. `MotionEngine.speed` accepts `0` or `0.5..30` km/h and
throws outside that (`MotionEngine.java:121-126`). `Control.cycleWalkSpeed`
uses presets `{0, 9.3, 16, 30}` (`Control.java:1176-1180`).
`OneShotAutomation.java:51` sets `10.5` km/h. `LocationState.java:12` accepts a
saved speed up to 30 and restores it at `:22-28`. `MotionEngine.step`
integrates `metersPerSecond() * min(seconds, 0.25)` with no acceleration ramp
(`MotionEngine.java:184`), and `position()` is an instantaneous jump
(`:117-120`). Teleport is therefore unbounded by construction.

### Rule 3 - provider identity

> The provider name on every synthetic fix must be the exact string returned by
> the real provider callback (`gps`, `fused`, `network`, `passive`), never a
> brand string and never a constant.

Source: `DETECTION_SPEC.md` §3, `REVERSE_ENGINEERING.md` §11.

Violation test: read every `new Location(...)` construction and every
`deliver(...)` call; compare the provider argument with the callback's
`getProviderName` result.

Result: **VIOLATED**. The callback path reads the real name:
`String.valueOf(getProviderName.invoke(providerObject))` at
`GameLocationDelivery.java:248`. The periodic tick hardcodes `"fused"`:
`deliver(current, "fused", epoch, null)` at `:222`, and the fix is built with
`new Location(providerName)` at `:325`. The 1 Hz path therefore always claims
`fused`, regardless of the provider that actually triggered the callback.

### Rule 4 - no mock flag

> No synthetic fix may call `Location.setMock(true)`.

Source: `DETECTION_SPEC.md` §3.

Violation test: repo-wide grep for `setMock` in product Java.

Result: **SATISFIED**. No product match. `PreviewActivity.java:99` constructs
`new Location("pgrazor-synthetic-probe")`, but that is a preview probe, not
game delivery, and it does not set the mock flag.

### Rule 5 - accuracy

> Accuracy must be 5-7 m stationary and 8 m moving, with variation, never a
> single constant.

Source: `DETECTION_SPEC.md` §3.

Violation test: read every `setAccuracy` call and the value source.

Result: **VIOLATED**. `GameLocationDelivery.java:331` calls
`fix.setAccuracy(5)` with a literal. There is no moving branch and no
variation.

### Rule 6 - altitude

> Altitude must be terrain-aware with ±2 m noise, never a constant.

Source: `DETECTION_SPEC.md` §3.

Violation test: read every `setAltitude` call and the value source.

Result: **VIOLATED**. `GameLocationDelivery.java:330` calls
`fix.setAltitude(10)` with a literal. No terrain lookup, no noise.

### Rule 7 - cadence

> Fix cadence must carry ±20% jitter; no fixed-period scheduler.

Source: `DETECTION_SPEC.md` §3, `HOT_PATH_PSEUDOCODE.md` §1.

Violation test: read the scheduler delay and any jitter helper.

Result: **VIOLATED**. `GameLocationDelivery.java:228` uses
`handler.postDelayed(runnable, 1000)` with a literal period. No jitter source.

### Rule 8 - scan envelope

> Map-object scans must use 20 m base / 200 m max / 200 results and honour
> `GetMapObjectsMinRefreshSeconds`.

Source: `DETECTION_SPEC.md` §3, `REVERSE_ENGINEERING.md` §11.

Violation test: read every scan radius, result cap, refresh interval and the
symbol `GetMapObjectsMinRefreshSeconds`.

Result: **VIOLATED**. Shiny Scanner uses 80 m
(`shiny_scan_policy.h:12`, `shiny_scan.h:6`, UI text at
`AutomationPanel.java:51`). Nearby feeds use 2 km
(`NearbyController.java:49`, `NearbyFeeds.java:173`). Feed search clamps to
0.1..1000 km (`PogoFeedClient.java:46`, `:390`). The entry cap is 10,000
(`PogoFeedData.java:22`). Fetch interval is 15 s
(`NearbyController.java:30`; `PogoFeedData.java:24`, bounds 5..600 at
`:26-27`). `GetMapObjectsMinRefreshSeconds` does not exist anywhere in the
Java, C++ or headers.

### Rule 9 - transfer batching

> Transfers must be batched with an inter-batch delay; no burst of releases.

Source: `DETECTION_SPEC.md` §3, `HOT_PATH_PSEUDOCODE.md` §2.

Violation test: read the transfer lifecycle, look for a queue, a batch size and
a delay; grep native code for sleep/delay primitives.

Result: **ABSENT**. `transfer_execution.h:6-29` owns one `ReleasePokemon`
lifecycle per submit, with a 10 s timeout (`PGR_TX_TIMEOUT_MS = 10000`) and a
4096 seen-id quarantine. `transfer_execution.cpp:179-196` issues one release.
`encounter_host.cpp:759-923` handles one VGP transfer at a time behind
`g_vgp_transfer.active`. Repo-wide native grep for
`sleep_for|usleep|sleep(|delay_ms|kDelay|batch` returns no matches. There is no
batch loop and no inter-batch delay. `gift_batch.cpp` is gift sending, not
Pokémon transfer.

### Rule 10 - hiding chain

> The rooted build must document and re-attest the chain
> Magisk/KernelSU/APatch -> Zygisk Next/NeoZygisk -> DenyList + Shamiko + PIF,
> per build.

Source: `DETECTION_SPEC.md` §4, `TIER_DECISION.md` §7.

Violation test: grep product code and docs for each component; check whether
the documented chain names them and whether the build re-attests.

Result: **ABSENT**. Product grep for
`Shamiko|PlayIntegrity|PIF|DenyList|denylist|Zygisk Next|NeoZygisk` matches only
`pgrazor/research/*.md` and `.slim/deepwork/*`. `docs/ROOTED.md:3` says the
installer works through Magisk 27+, KernelSU or APatch, and that KernelSU/APatch
need a Zygisk provider; `:95` pins Zygisk API v5 and requires Magisk 27+.
There is no mention of Shamiko, PIF, DenyList, Zygisk Next or NeoZygisk, and no
re-attestation step in the build.

## 3. Audit boundary

Only the ten rules above are in scope for this pass. Anything else found while
reading is in the SUSPECTED appendix of `AUDIT.md`, not in the findings list.
Every finding carries the commit it was read at; the code did not move during
the pass (`git status` clean before and after).

## 4. What would change a status

- Rule 1 becomes SATISFIED only when every position write calls one gate and
  the gate denies or delays, not merely displays a warning.
- Rule 2 becomes SATISFIED only when the maximum delivered speed is 9.3 km/h
  and the integrator ramps; removing the 16/30 presets alone is not enough
  because settings import and `OneShotAutomation` can still set >9.3.
- Rule 3 becomes SATISFIED only when the periodic path uses the same provider
  string as the callback that last fired.
- Rule 8 becomes SATISFIED only when the constants are 20/200/200 and the min
  refresh symbol is read; a product decision to keep 80 m for shiny scanning
  must be written down and the rule amended, not silently ignored.
- Rule 9 becomes SATISFIED only when a queue with a measured delay exists.
- Rule 10 becomes SATISFIED only when the chain is documented per build and a
  check exists that fails the build when attestation is stale.
