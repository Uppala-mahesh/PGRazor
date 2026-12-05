# Audit - Phase 2R (2026-12-05)

Baseline: `13401ab`. Read at that commit; the tree did not move during the
pass. Scope is the ten rules in `AUDIT_CHECKLIST.md`; everything else is in the
SUSPECTED appendix.

## 1. Result in one line

The current tree has **zero cooldown gates**, delivers speeds up to **30 km/h**,
builds every periodic fix with a hardcoded provider, **5 m** accuracy and
**10 m** altitude, schedules at a fixed **1000 ms**, scans far outside the
20/200/200 envelope, releases Pokémon one at a time with no inter-batch delay,
and does not document or attest the hiding chain. Four of the ten rules are
violated in a single file (`GameLocationDelivery.java`); the cooldown rule is
absent across the whole product.

## 2. Ranked findings

| ID | Finding | Rule | Severity | Ownership |
|---|---|---|---:|---|
| A-01 | No cooldown gate; every position write is ungated | 1 | **critical / account-risk** | upstream |
| A-02 | 30 km/h allowed; no acceleration ramp; 16/30 presets | 2 | **critical / account-risk** | upstream |
| A-03 | Transfers are one-at-a-time with no inter-batch delay | 9 | **high / account-risk** | upstream |
| A-04 | Periodic fix hardcodes provider `"fused"` | 3 | **high / account-risk** | upstream |
| A-05 | Hiding chain absent from code and docs | 10 | **high / account-risk (root)** | upstream |
| A-06 | Scan envelope 80 m / 2 km / 1000 km / 10k / 15 s | 8 | **medium / account-risk + lag** | upstream |
| A-07 | Startup and settings import restore position ungated | 1 | **medium / account-risk** | upstream |
| A-08 | Teleport dialog warns but cannot deny; skip bypasses | 1 | **medium / account-risk** | upstream |
| A-09 | `GameRoutesController` writes the engine directly | 1 | **medium / account-risk** | upstream |
| A-10 | Automation reads cooldown but never gates the mutation | 1 | **medium / account-risk** | upstream |
| A-11 | History recall mutates position directly | 1 | **medium / account-risk** | upstream |
| A-12 | Accuracy fixed at 5 m | 5 | **medium / account-risk** | upstream |
| A-13 | Altitude fixed at 10 m | 6 | **medium / account-risk** | upstream |
| A-14 | Cadence fixed at 1000 ms | 7 | **medium / account-risk** | upstream |
| A-15 | Cooldown history excludes movement by design | 1 | **medium / account-risk** | upstream |
| A-16 | Restored speed accepts 30 km/h | 2 | **low-medium / account-risk** | upstream |

## 3. Findings

### A-01 - No cooldown gate; every position write is ungated

**Rule 1. Critical, account-risk. Upstream-owned.**

Evidence:

- `Control.java:1150-1155` `teleport`: `gameRoutes.stop(...)`;
  `engine.position(lat, lon)`; `engine.stop()`; `engine.enabled = ...`;
  `saveState()`. No `Cooldown` call.
- `Control.java:1156-1161` `walkTo`: `gameRoutes.stop(...)`;
  `engine.walkTo(...)`; no gate.
- `Control.java:1164-1169` `walkRoute`: `gameRoutes.stop(...)`;
  `engine.walkRoute(...)`; no gate.
- `Control.java:1170-1175` `startAutoWalk`: readiness check;
  `engine.walkRoute(...)`; no gate.
- `GameRoutesController.java:459` `engine.walkRoute(pts, false)` directly.
- `LocationState.java:22-28` `restoreStationary` writes position.
- `Cooldown.java:29-32` `record` / `remaining` / `remainingAt`: history and
  estimate only. `Cooldown.java:43` states teleporting and walking do not
  reset it.
- `Control.java:345-355` `cooldownAction` records only gameplay actions
  (`Ball throw`, `Ball drop`, `Berry feeding`) for wild/raid/incident
  encounters.

Direct callers of `Control.teleport` / `walkTo` / `walkRoute`, all ungated:
`AutoMax.java:107-108`, `AutoRaid.java:87-88`, `AutoRocket.java:103-104`,
`StampRally.java:170-171`, `ShundoSniper.java:635`, `AutoWalkDialog.java:317`,
`Cooldown.java:66`, `LiveFeedDialog.java:718`, `:730-731`,
`NearbyDetails.java:51-52`, `:89`, `:96`, `PogoFeedDialog.java:1459`,
`:1471-1472`, `OneShotAutomation.java:50`, `Pad.java:549`, `:556`, `:564`,
`:583`, `:600`, `Control.java:884`, `QuickLocationDialogs.java:62`, `:71`,
`:136`.

Distinct gates: **0**.

Blast radius: every teleport, route start, history recall and automation jump
can cross any distance at any time, with the cooldown UI still showing an
estimate that is not enforced. This is the highest account-risk defect in the
tree because it makes every other movement safeguard optional.

Fix direction: introduce one `CooldownGate.check(from, to)` (or equivalent)
and make it the only way to write position. `Control.teleport`, `walkTo`,
`walkRoute`, `startAutoWalk`, `GameRoutesController.issueWalk`,
`LocationState.restoreStationary` and `Cooldown` history recall must all call
it. The gate must deny or delay, not warn. Teleport is not exempt: if the
destination is outside the cooldown window, the gate must refuse or schedule.

### A-02 - 30 km/h allowed; no acceleration ramp; 16/30 presets

**Rule 2. Critical, account-risk. Upstream-owned.**

Evidence:

- `MotionEngine.java:121-126` `speed` accepts `0` or `0.5..30` km/h.
- `Control.java:1176-1180` `cycleWalkSpeed` presets `{0, 9.3, 16, 30}`.
- `OneShotAutomation.java:51` sets `10.5` km/h.
- `LocationState.java:12` accepts saved speed up to 30; `:22-28` restores it.
- `Control.java:1526` settings import calls `engine.speed(speed)` with the
  imported value.
- `MotionEngine.java:184` integrates distance with no acceleration term.
- `MotionEngine.java:117-120` `position` is an instantaneous jump.

Blast radius: a user can select 16 or 30 km/h from the UI, and automation can
set 10.5, with no ramp. Even at 9.3 the first step is instantaneous, so the
speed profile is a square wave. The 9.3 cap is a product constant, not an
enforced invariant.

Fix direction: clamp the setter to 9.3 (or make the cap a single constant used
by UI, import and automation), remove 16/30 presets, change one-shot to 9.3,
and add an acceleration limit of 1.5 m/s² in `step`. Keep a +20% buffer only
for numerical overshoot, not as a licence to exceed 9.3.

### A-03 - Transfers are one-at-a-time with no inter-batch delay

**Rule 9. High, account-risk. Upstream-owned.**

Evidence:

- `transfer_execution.h:6-29` owns one `ReleasePokemon` lifecycle per submit,
  10 s timeout (`PGR_TX_TIMEOUT_MS = 10000`), 4096 seen-id quarantine.
- `transfer_execution.cpp:179-196` submits one release.
- `encounter_host.cpp:759-923` handles one VGP transfer at a time behind
  `g_vgp_transfer.active`.
- Native grep for `sleep_for|usleep|sleep(|delay_ms|kDelay|batch` returns no
  matches.
- `gift_batch.cpp` is gifts, not Pokémon transfer.

Blast radius: a mass-transfer session emits releases back-to-back, each
serialized only by the previous request's completion. There is no batch
boundary and no delay, so the server sees a continuous release stream. This is
the pattern the detection model associates with transfer bursts.

Fix direction: queue transfers, release in small batches (for example 10-20),
and insert a measured inter-batch delay. Keep the single-slot lifecycle and the
10 s timeout; the queue sits above it. Expose the batch size and delay as
settings so the user can slow it further.

### A-04 - Periodic fix hardcodes provider `"fused"`

**Rule 3. High, account-risk. Upstream-owned.**

Evidence:

- `GameLocationDelivery.java:222` `deliver(current, "fused", epoch, null)`.
- `:325` `Location fix = new Location(providerName)`; the periodic path passes
  `"fused"`.
- `:248` callback path uses the real
  `String.valueOf(getProviderName.invoke(providerObject))`.

Blast radius: the game receives a `fused` fix every second even when the real
callback that triggered delivery was `gps`, `network` or `passive`. A client
that compares provider strings across callbacks sees an impossible sequence.

Fix direction: keep the last real provider name in the delivery state and use
it on the periodic path. If no callback has fired, do not invent a provider;
either skip the tick or use the same default the platform uses for the first
fix. Never hardcode a brand or a constant.

### A-05 - Hiding chain absent from code and docs

**Rule 10. High, account-risk for the rooted product. Upstream-owned.**

Evidence:

- Product grep for
  `Shamiko|PlayIntegrity|PIF|DenyList|denylist|Zygisk Next|NeoZygisk` matches
  only `pgrazor/research/*.md` and `.slim/deepwork/*`; the C++ `PIF` hits are
  `NativeApiFn` substrings.
- `docs/ROOTED.md:3` covers Magisk 27+, KernelSU, APatch and a Zygisk provider.
- `docs/ROOTED.md:95` pins Zygisk API v5 and Magisk 27+.
- No Shamiko, PIF, DenyList, Zygisk Next or NeoZygisk mention; no re-attestation
  step in the build.

Blast radius: the rooted installer can be installed on a device whose hiding
chain is incomplete, and nothing in the build or docs tells the user. The
product's own detection model treats the chain as required, so the rooted build
is shipping without its stated precondition.

Fix direction: document the full chain per supported root manager, add a
build-time or install-time check that records the chain state, and re-attest on
every build. This is a docs + installer change, not a gameplay change.

### A-06 - Scan envelope 80 m / 2 km / 1000 km / 10k / 15 s

**Rule 8. Medium, account-risk + lag. Upstream-owned.**

Evidence:

- Shiny Scanner: `shiny_scan_policy.h:12` `kRangeM = 80.0`;
  `shiny_scan.h:6`; `AutomationPanel.java:51`.
- Nearby: `NearbyController.java:49` `RADIUS_KM = 2`;
  `NearbyFeeds.java:173`.
- Feed search: `PogoFeedClient.java:46` `MAX_SEARCH_RADIUS_KM = 1000`;
  `:390` clamps 0.1..1000.
- Results: `PogoFeedData.java:22` `MAX_ENTRIES = 10000`.
- Refresh: `NearbyController.java:30` `FETCH_INTERVAL_MS = 15_000`;
  `PogoFeedData.java:24` default 15, bounds 5..600 at `:26-27`.
- `GetMapObjectsMinRefreshSeconds` absent repo-wide.

Blast radius: the shiny scanner asks about every wild Pokémon within 80 m, not
20 m; nearby feeds pull a 2 km radius; the feed client accepts a 1000 km search
and 10,000 results. The scan surface is much larger than the rule and the
refresh is not tied to the game's minimum.

Fix direction: decide whether 80 m is a product requirement. If it is, amend
rule 8 with evidence and keep the 80 m; if not, reduce to 20 m base and 200 m
max, cap results at 200, and read the game's minimum refresh before scheduling.
The 1000 km feed search is a separate product decision; it should not be
presented as map-object scanning.

### A-07 - Startup and settings import restore position ungated

**Rule 1. Medium, account-risk. Upstream-owned.**

Evidence:

- `LocationState.java:22-28` `restoreStationary`: `engine.pause()`,
  `engine.position(lat, lon)`, `engine.speed(speedKmh)`, `engine.bearing =
  bearing`, target = position, `engine.enabled = ...`.
- `Control.java:1201-1203` `restoreRuntime` calls
  `LocationState.capture(...).restoreStationary(...)`.
- `Control.java:1255` startup restore.
- `Control.java:1526` settings import: `engine.stop(); engine.speed(speed); ...
  restoreRuntime("settings-import")`.

Blast radius: launching the app or importing settings can place the player at a
saved location without a gate. If the saved location is far from the last
known game position, the first fix after startup is a teleport.

Fix direction: treat restore as a position write and run it through the same
gate, or suppress delivery until the first real fix and let the game settle.
Settings import must not be a bypass.

### A-08 - Teleport dialog warns but cannot deny; skip bypasses

**Rule 1. Medium, account-risk. Upstream-owned.**

Evidence:

- `TeleportDialog.java:12-16` says every teleport gets confirmation unless
  `Skip teleport confirmation`.
- `:25-28` shows `Cooldown.remainingAt`.
- `:30-37` `confirm` validates coordinates; if `Control.skipTeleportConfirm()`
  it runs `teleport.apply(lat, lon)` immediately and shows a toast.
- `:45-46` title "Teleport cooldown"; `:51-58` positive button calls
  `teleport.apply`, then optionally sets skip.
- `Pad.java:588-595` `confirmMapTeleport` calls the dialog then
  `quickTeleport`; `:580-587` calls `Control.teleport`.

Blast radius: the only cooldown-aware UI is informational. The user can confirm
a teleport that the estimate says is unsafe, and the skip setting removes even
the warning. There is no deny path.

Fix direction: the gate belongs in `Control`, not the dialog. The dialog should
show the gate's decision and offer "wait" or "cancel"; skip may suppress the
dialog but must not suppress the gate.

### A-09 - `GameRoutesController` writes the engine directly

**Rule 1. Medium, account-risk. Upstream-owned.**

Evidence: `GameRoutesController.java:459` `engine.walkRoute(pts, false)` in
`issueWalk`, bypassing `Control.walkRoute` (`Control.java:1164-1169`).

Blast radius: route hops are a separate mutation surface. Even if `Control`
gains a gate, the route controller will still bypass it unless changed.

Fix direction: route the controller through `Control.walkRoute` or through the
same gate object. Do not duplicate the gate logic in two classes.

### A-10 - Automation reads cooldown but never gates the mutation

**Rule 1. Medium, account-risk. Upstream-owned.**

Evidence: `AutoMax.java:63`, `AutoRaid.java:51`, `AutoRocket.java:59`,
`ShundoSniper.java:393`, `StampRally.java:101`,
`GymAutomationSettings.java:57`, `:75`, `VgpController.java:80`, `:111`,
`:115` read `Cooldown.remaining()` to delay or skip a step. The actual
mutations at `AutoMax.java:107-108`, `AutoRaid.java:87-88`,
`AutoRocket.java:103-104`, `StampRally.java:170-171`,
`ShundoSniper.java:635` call `Control.teleport` / `walkTo` directly.

Blast radius: automation can decide to wait, but nothing forces it to. A
configuration change, a retry, or a different code path can mutate position
while the estimate says the account is still cooling down.

Fix direction: automation must call the gate at the mutation site, not only
read the estimate for scheduling. The gate is the invariant; the estimate is
advisory.

### A-11 - History recall mutates position directly

**Rule 1. Medium, account-risk. Upstream-owned.**

Evidence: `Cooldown.java:66` history map applies `Control.walkTo` or
`Control.teleport` directly, with no gate.

Blast radius: recalling a history entry is a teleport with the same risk as a
map tap, but it is implemented inside the cooldown class, so a gate added to
`Control` would still be bypassed by this path.

Fix direction: history recall calls the same gate as every other mutation.
Consider showing the gate decision in the history list before applying.

### A-12 - Accuracy fixed at 5 m

**Rule 5. Medium, account-risk. Upstream-owned.**

Evidence: `GameLocationDelivery.java:331` `fix.setAccuracy(5)`.

Blast radius: every fix claims 5 m, stationary or moving. A real device reports
5-7 m stationary and about 8 m moving, with variation. A constant is a
fingerprint.

Fix direction: compute accuracy from the real callback when available; use a
5-7 m band stationary and 8 m moving with small variation. Do not randomize
per fix without a model; derive from speed and provider.

### A-13 - Altitude fixed at 10 m

**Rule 6. Medium, account-risk. Upstream-owned.**

Evidence: `GameLocationDelivery.java:330` `fix.setAltitude(10)`.

Blast radius: every fix claims 10 m regardless of terrain. A real device
reports terrain altitude with noise. A constant is a fingerprint and can
contradict the map.

Fix direction: look up terrain altitude for the coordinate (or carry the last
real altitude) and add ±2 m noise. If no terrain source is available, use the
provider's altitude and a small noise, not a constant.

### A-14 - Cadence fixed at 1000 ms

**Rule 7. Medium, account-risk. Upstream-owned.**

Evidence: `GameLocationDelivery.java:228`
`handler.postDelayed(runnable, 1000)`.

Blast radius: exactly one fix per second, indefinitely. Real callbacks jitter.
A fixed period is a timing fingerprint.

Fix direction: schedule the next tick with ±20% jitter around the base period,
and let the provider callback drive delivery when it fires.

### A-15 - Cooldown history excludes movement by design

**Rule 1. Medium, account-risk. Upstream-owned.**

Evidence: `Cooldown.java:43` says "Teleporting and walking do not reset it";
`Control.java:345-355` records only gameplay actions; `Cooldown.java:29-30`
appends and computes from those entries.

Blast radius: even a gate built on the current history has no memory of
teleports and walks, so it cannot answer "when did this account last move?"
The history model and the gate model are inconsistent.

Fix direction: record movement events in the gate state (or reset the cooldown
on a teleport according to the product rule) so the gate has a complete
timeline. Do not reuse the gameplay-only history as the gate's state.

### A-16 - Restored speed accepts 30 km/h

**Rule 2. Low-medium, account-risk. Upstream-owned.**

Evidence: `LocationState.java:12` accepts a saved speed up to 30;
`:22-28` restores it; `Control.java:1526` imports settings and sets speed.

Blast radius: a saved or imported speed above 9.3 is restored on startup, so
the cap can be bypassed without touching the UI.

Fix direction: clamp on restore and import to the same 9.3 constant used by the
setter. Reject or rewrite out-of-range saved values.

## 4. SUSPECTED appendix

These are not findings. They are unproven and need data.

- **S-01** Server-side detection of teleport history. The client has no gate,
  but whether the server penalizes a jump is not proven here. Account-risk
  severity is inferred from the detection model, not measured.
- **S-02** Play Integrity verdict behavior. No device, no verdict, no log.
- **S-03** Quago runtime gating. The old dossier names it; no runtime evidence.
- **S-04** Sensor cross-check. No device; the claim that the game compares
  accelerometer/gyroscope to movement is unverified.
- **S-05** Whether the game reads altitude or accuracy at all. The constants are
  fingerprints in principle; the consumer is not proven.
- **S-06** Whether the provider string is observable server-side. The
  inconsistency is real in the client; its detection value is unproven.
- **S-07** Whether the 80 m shiny scan is sent to the server or resolved
  locally. The radius is real; the network effect is not traced.
- **S-08** Whether transfer bursts are penalized. The burst pattern is real;
  the penalty is inferred.
- **S-09** Whether `GetMapObjectsMinRefreshSeconds` exists in the game but is
  absent from this repo. The symbol is absent here; the game may still have it.
- **S-10** Root hook installation failure on some Samsung devices. Documented in
  `docs/ROOTED.md`; not reproduced.

## 5. Ownership and merge liability

Every code finding above is upstream-owned: `git diff jpitty/main` contains no
code difference. A local patch to any of these files is a merge liability
because upstream is pushing daily. The only fork-local code change is the
profile retarget in `13401ab` (seven generated files).

The practical consequence: fixes A-01 to A-04 and A-07 to A-16 touch
upstream-owned Java/native files and must be carried as a small, documented
patch set or proposed upstream, not as scattered edits. A-05 is docs/installer
only and has no gameplay merge risk.

## 6. Exit check

- Every rule in `AUDIT_CHECKLIST.md` has a status and a citation.
- Every finding has a rule, path:line, blast radius, fix direction, severity and
  ownership.
- Uncited suspicion is in the SUSPECTED appendix only.
- The tree is unchanged; `git status` clean at the end of the pass.
