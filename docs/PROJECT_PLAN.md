# PGRazor Engineering Plan

**Status:** planning pass, no implementation  
**Date:** 2026-11-16  
**Scope:** turn PGRazor from a working prototype into a maintainable, observable,
fast, and safe product — and use the work as a structured learning path.

Companion documents:

- [`ARCHITECTURE.md`](ARCHITECTURE.md) — current runtime and source map.
- [`MAINTAINABILITY.md`](MAINTAINABILITY.md) — known structural debt.
- [`BUILDING.md`](BUILDING.md) — toolchain and release workflow.
- [`APK_FIELD_GUIDE.md`](APK_FIELD_GUIDE.md) — architecture patterns from four
  real APKs, used as case studies.
- [`../CONTRIBUTING.md`](../CONTRIBUTING.md) — validation and PR rules.

---

## 1. Executive summary

PGRazor already has the hard parts of a serious product:

- a Java control plane,
- a typed native transport,
- a native runtime manager with feature hosts,
- a generated game-binding layer,
- a DEX rewrite pipeline,
- a device-free test gate,
- reproducible packaging and release tooling.

The next step is **not** to add more features. The next step is to make the
foundation trustworthy enough that features are cheap to add and safe to keep.

The recommended lifecycle is **Risk-Driven Incremental Delivery (RDID)**:

1. discover the unknown with short, evidence-producing spikes;
2. build a thin end-to-end slice;
3. harden it with tests and device evidence;
4. ship it behind a clear gate;
5. record the decision and the remaining risk;
6. repeat.

This is a synthesis of Spiral's risk-first thinking, RUP's architecture focus,
Scrum's short increments, Kanban's flow, and DevOps' automated verification. It
is not a heavyweight process. It is a small set of rules that prevents the two
failure modes this project is most exposed to:

- building features on top of an unverified foundation,
- confusing automated tests with real device/game behavior.

**First three cycles:**

1. **Baseline hardening** — finish the green preview and remove small build/UI
   defects.
2. **Diagnostics and observability** — make the runtime explain itself.
3. **UX and performance foundation** — make the product feel fast and coherent.

Native feature work comes after those, not before.

---

## 2. Product definition

### 2.1 What the product is

PGRazor is a compact Android companion for location controls and Pokémon GO
automation. It has two delivery models:

- a non-root patched APK for ARM64 phones and the MuMu emulator;
- an experimental root module that installs into the official game.

The product is a **system**, not a screen:

```
Android lifecycle
  → Java control plane
  → typed transport
  → native runtime manager
  → feature hosts
  → game integration
  → feedback, logs, and settings
```

### 2.2 Product pillars

| Pillar | Meaning | Why it wins |
|---|---|---|
| Trustworthy | no silent data loss, no uncertain retries, no leaked secrets | users forgive missing features, not lost accounts or settings |
| Fast | startup, menu, map, and settings feel immediate | speed is a feature users feel every session |
| Observable | the app can explain what it is doing and why it stopped | debugging and learning both depend on it |
| Maintainable | one owner per concern, versioned contracts, testable seams | game updates and new features are inevitable |
| Extensible | new feature = new module, not a new special case in a monolith | keeps the product from collapsing under its own success |

### 2.3 Non-goals and boundaries

- No account theft, credential harvesting, or redistribution of game assets.
- No anti-cheat evasion engineering.
- No remote code loading in PGRazor. Code ships in the signed APK; remote
  configuration may be data, never executable code.
- No public release without a legal/product review of the game's terms and the
  project's distribution model.
- No "big rewrite" of the native runtime. Improve boundaries incrementally.

These are engineering constraints, not moral decoration. They determine what
"best" is allowed to mean.

### 2.4 Primary scenarios

1. **Daily phone use** — launch, set location, move, use one automation feature,
   background/restore, export a log.
2. **Emulator testing** — fast install, panel-only preview, repeatable
   screenshots, no physical device.
3. **Native debugging** — identify a feature failure, read the runtime health,
   reproduce with a harness, verify on a device.
4. **Game update** — validate the new profile, regenerate bindings, run the
   audit, test the affected features, release a new build.
5. **Learning** — trace one feature end to end, explain every layer, make a
   small change with a real test.

---

## 3. Current state

### 3.1 Evidence

| Area | Current evidence |
|---|---|
| Device-free gate | `python -B tools/check.py` passed with `PGRAZOR_ANDROID_PLATFORM=android-37.0`, `PGRAZOR_BUILD_TOOLS=36.0.0`, `PGRAZOR_VERSION=0.3.2`; 186 Python tests OK, 2 skipped; Node suites pass |
| Preview APK | `nonroot.py --build-probe --panel-only --abi x86_64` built and installed on `emulator-5554` |
| Runtime smoke | `dev.pgrazor.preview/dev.pgrazor.PreviewActivity` launched; logs showed bootstrap-ready and panel-ready; no PGRazor crash |
| Visual evidence | screenshot at `pgrazor/build/pgrazor-preview-screen.png`; overlay/text overlap observed |
| Native build | not provisioned locally: NDK 27/29, CMake, Ninja, Dobby absent |
| Repository | local Git baseline `198dc9b`; private remote `Uppala-mahesh/PGS`; branches for preview and docs |
| APK comparison | four 0.435.2 repacks profiled: PGRazor, PGS Delta, PGS rhGEK, Rasiel |

### 3.2 Strengths to preserve

- Contract-first native API with version and size fields.
- Typed binary transport instead of JSON or reflection in the hot path.
- Generated binding headers from a validated game profile.
- Exact, transactional DEX rewriting with original bodies preserved.
- Build receipts with source and DEX hashes.
- Device-free gate that is broad and fast enough to run often.
- Explicit separation of compile, fixture, emulator, device, and field evidence.
- Settings persistence designed around one writer, coalescing, and flush.
- Security posture around local inputs, secrets, source archives, and logs.

### 3.3 Gaps and debt

| Gap | Impact | First move |
|---|---|---|
| Dense, large files (`Control`, `Pad`, `SettingsPanel`, several native hosts) | broad blast radius, slow review | split by responsibility only when a concrete change needs it |
| Version drift: `pgrazor/VERSION` 0.1.8 vs release 0.3.2 | confusing local builds | decide single source of truth |
| Cleanup warning with empty `pinnedRuns` | noisy builds, erodes trust | bootstrap pins from completed runs or skip safely |
| Preview overlay/density issues | poor first impression | use dp/insets and reserve overlay space |
| Native toolchain not provisioned | native path unverified | document and provision in a dedicated cycle |
| Device-only claims | tests cannot prove game behavior | keep evidence classes explicit; build a device matrix |
| Documentation drift | wrong counts and stale architecture | make docs part of each cycle's Definition of Done |
| No clean stock baseline | can't separate stock vs mod behavior | obtain a clean 0.435.2 APK if authorized |

### 3.4 Constraints

- Windows development environment; custom build, no Gradle.
- Exact game version and native signatures; a new game build is a project event.
- Two native toolchains: NDK 27.3 for gameplay, NDK 29 for the ART bridge.
- Root and non-root paths have different installation and update rules.
- The project handles account-adjacent state; security and data correctness are
  never deferred.
- One primary developer/learner; the process must fit limited time.

### 3.5 Baseline metrics to record before Cycle 1

- `tools/check.py` wall time and exit code.
- `build.py` wall time and APK size.
- Preview cold-start time (logcat `Displayed` or app timestamp).
- Gate test counts: Python, Node, Java.
- Known issues count and severity.
- APK SHA-256 for the accepted preview.

These become the comparison points for every later cycle.

---

## 4. The SDLC

### 4.1 Options considered

| Model | Fit | Verdict |
|---|---|---|
| Waterfall | requirements and game behavior are not stable enough | reject |
| Pure Scrum | good for product discovery, weak on architecture/native risk | use parts |
| Spiral | risk-first, but heavy documentation/planning overhead | use the risk loop |
| Kanban | good for steady flow, weak before architecture exists | adopt later |
| DevOps/continuous delivery | necessary, not sufficient for discovery | embed |
| **Risk-Driven Incremental Delivery** | matches uncertainty + safety + solo context | **adopt** |

### 4.2 The model

Each cycle has seven steps:

1. **Frame** — one goal, one user-visible outcome, one risk.
2. **Discover** — timeboxed spike; produce evidence, not opinions.
3. **Design** — interfaces, ownership, failure paths; write an ADR if the
   decision is expensive to reverse.
4. **Build** — the smallest vertical slice that works end to end.
5. **Verify** — focused tests, then the broad gate once.
6. **Review** — self-review against the diff and evidence; use an independent
   reviewer only when the user asks for one.
7. **Ship and record** — commit, update changelog/docs, rank known issues.

A cycle is not "done" because code compiles. It is done when the accepted
evidence proves the slice at the claimed fidelity.

### 4.3 Cycle size

- Prefer cycles of **3–7 working days**.
- A cycle may be one feature, one hardening task, or one vertical slice.
- If a cycle exceeds roughly twice its estimate, stop and re-plan.
- Never mix a refactor, a formatting rewrite, and a gameplay change.

### 4.4 Branching and release

- `main` is the stable branch.
- Short-lived branches: `feat/...`, `fix/...`, `docs/...`.
- One coherent change per branch/PR.
- Squash or rebase only when the history is private and not yet shared.
- Release tags follow `vMAJOR.MINOR.PATCH`.
- Release builds use `PGRAZOR_VERSION`; the repository version must not drift.
- `main` must always pass the device-free gate.

### 4.5 Evidence classes

Every report distinguishes:

1. **Compile** — the code builds.
2. **Fixture/unit** — the logic passes a test with controlled inputs.
3. **Static** — the APK/ELF/manifest has the claimed shape.
4. **Emulator** — the app runs in an emulator.
5. **Physical device** — the app runs on target hardware.
6. **Field** — the behavior works against the live game/server.

A claim at level 2 is not evidence for level 6. This is already a project rule;
the SDLC makes it explicit in every cycle.

### 4.6 Definition of Ready

A task is ready when it has:

- a one-sentence user outcome,
- a named owner and affected modules,
- interfaces/contracts it relies on,
- failure, cancel, and error paths,
- acceptance evidence level,
- a test plan,
- a rollback or disable plan.

### 4.7 Definition of Done

A task is done when it has:

- working code at the claimed fidelity,
- focused tests plus one broad gate run,
- docs/changelog updates where user-facing,
- exact commands and exit codes recorded,
- device/emulator evidence if claimed,
- no unresolved P0 issue,
- a commit and a known-issues entry for anything deferred.

---

## 5. Architecture target

### 5.1 Keep the shape, improve the seams

Do **not** rewrite the runtime. The existing architecture is directionally
right:

```
BootstrapProvider
  → Control
  → NativeRuntimeTransport
  → runtime_host
  → feature hosts
  → game bindings
```

The work is to make each seam:

- smaller,
- versioned,
- observable,
- testable without a device,
- fail-closed.

### 5.2 Ownership rules

| Concern | Owner |
|---|---|
| Settings and public feature gates | `Control` + `SettingsWriter` |
| Runtime lifecycle and host health | `runtime_host` + `NativeRuntimeTransport` |
| Thread/metadata validation | native scheduler and metadata layer |
| Menu/overlay lifecycle | `Pad` |
| Settings UI sections | `SettingsPanel` / `SettingsUi` |
| Map tiles | `MapTileSource` / `MapTileCache` |
| Map interaction | `WorldMapDialog` |
| Diagnostics | new read-only observer, not `Control` |
| Game version contracts | schema/profile + generated headers |

### 5.3 Contracts

- Public `Control` API and persisted keys are stable.
- Native ABI is versioned and append-only.
- Transport frame/opcode versions are explicit.
- Game bindings are generated; never hand-edit generated headers.
- A signature match does not prove behavior; device/fixture evidence is separate.

### 5.4 Security architecture

- Release signing key is separate from the local dev key.
- No secret, token, coordinate, or game APK is tracked.
- OAuth: PKCE, state, exact redirect validation, verified ID token.
- Token storage: Android Keystore, AES-GCM, authenticated data, no-backup.
- Update: verify the APK signer, not only a hash.
- Exported components: minimal, permission-protected, validated input.
- Cleartext and backup are explicit decisions, not defaults.
- Logs redact tokens, account identifiers, and precise coordinates.
- Remote configuration, if ever added, is data-only and signed.

### 5.5 Observability

The diagnostics feature is the first product-quality feature because it pays
for everything else:

- environment: app version, game version, SDK, ABI, device;
- runtime: manager state, feature gate states, last error;
- transport: calls, failures, latency, queue depth (bounded);
- settings: pending writes, last flush, reload failures;
- controls: copy/export a redacted log;
- no writes to game state; read-only.

### 5.6 Performance budgets

Set budgets before optimizing:

- cold start to first frame,
- menu open time,
- settings scroll smoothness,
- map tile latency,
- native call latency,
- APK size,
- memory per overlay.

A budget without a measurement is a wish. Add timestamps/counters where cheap.

---

## 6. Roadmap

### Cycle 0 — Baseline and discovery (current)

**Goal:** one reproducible green baseline and a shared map.

**Deliverables**

- project plan (this document);
- APK field guide;
- green gate receipt;
- preview APK and screenshot;
- ranked known issues.

**Exit criteria**

- gate exit code 0 with recorded environment;
- preview launches and is visually inspected;
- known P0s are closed or explicitly deferred;
- plan approved.

**Risks:** emulator instability, toolchain mismatch, no clean stock baseline.

---

### Cycle 1 — Foundation hardening

**Goal:** remove the small defects that make the baseline feel unreliable.

**Work**

- Fix `cleanup_generated_builds` when `build-retention.json` exists with empty
  `pinnedRuns`; add a regression test.
- Fix preview density: dp instead of raw pixels; reserve space for the floating
  R launcher so it does not cover text.
- Decide the version source of truth (`VERSION` vs `PGRAZOR_VERSION`) and make
  local/release behavior explicit.
- Rebuild, install on a lighter AVD, capture one clean screenshot.
- Record the accepted APK hash.

**Exit criteria**

- gate green;
- no cleanup warning;
- screenshot shows no overlap;
- no P0/P1 known issue;
- commit on a focused branch.

**Deliberately out of scope:** native toolchain, new features.

---

### Cycle 2 — Diagnostics and observability

**Goal:** a panel that explains the system without changing game behavior.

**Work**

- Define a read-only `DiagnosticsSnapshot` interface.
- Collect environment, runtime, transport, settings, and feature-gate state.
- Add bounded counters and last-error records; no unbounded logs.
- Add a panel and a redacted export.
- Test with a fake `Exchange`/transport; no device required for logic.
- Capture a real screenshot on the emulator.

**Exit criteria**

- diagnostics panel reachable from settings;
- fake-transport test proves counters and failure states;
- no public `Control` API break;
- log export redacts sensitive fields;
- screenshot evidence.

**Why this order:** it makes every later cycle cheaper and gives the learner a
complete, low-risk feature that crosses UI, state, threading, transport, and
testing.

---

### Cycle 3 — UX and performance foundation

**Goal:** make the product feel coherent and fast.

**Work**

- Introduce a small design-token layer: spacing, typography, radius, color,
  elevation; use dp/sp everywhere.
- Audit overlay positions, touch targets, insets, and dark/light contrast.
- Improve settings hierarchy and summaries.
- Measure cold start and menu open; fix one measurable bottleneck.
- Add screenshot-based visual review for the preview and settings home.

**Exit criteria**

- no raw-pixel padding in new/changed UI;
- overlay does not cover critical content at test densities;
- startup/menu budgets recorded before/after;
- visual evidence at two densities;
- accessibility pass for labels and touch targets.

**Out of scope:** a full redesign; change only what the evidence supports.

---

### Cycle 4 — Automation reliability

**Goal:** one automation feature becomes a real state machine, not a collection
of callbacks.

**Candidate:** AutoWalk or one VGP path — whichever gives the clearest
end-to-end slice.

**Work**

- Draw the states: idle → request → pending → success / failure / uncertain →
  cooldown.
- One writer for the feature state.
- Cancel and timeout paths.
- Explicit uncertain-outcome policy: pause, do not retry blindly.
- Tests for duplicate requests, cancellation, and error recovery.
- Device/emulator evidence for the happy path and one failure path.

**Exit criteria**

- no duplicate action on rapid taps or re-entry;
- uncertain outcome cannot silently repeat;
- logs identify the state transition;
- device evidence recorded separately from unit tests.

---

### Cycle 5 — Native resilience

**Goal:** make one native feature reproducible and honest about its limits.

**Work**

- Provision NDK 27/29, CMake, Ninja, Dobby per `BUILDING.md`.
- Build the native harness.
- Pick one host; verify metadata validation, owner thread, and lease behavior.
- Add a failure-path fixture: missing metadata, wrong thread, stale lease.
- Document the exact device/game evidence.

**Exit criteria**

- native build reproducible locally;
- one feature passes a focused harness;
- no fallback to a second engine on the same address;
- device claim is explicit and bounded.

**Risk:** native toolchain setup can consume a cycle; timebox it.

---

### Cycle 6 — Release engineering

**Goal:** a release a user could actually install and roll back.

**Work**

- Dedicated release keystore and CI secrets.
- Version/tag discipline.
- Signed APK, checksum, release notes, rollback artifact.
- Security checklist: signer, secrets, backup, cleartext, exported components.
- Source bundle verification.
- Install/update test on a clean device or emulator.

**Exit criteria**

- signed release builds from a clean checkout;
- checksums and notes published;
- rollback tested;
- no local dev key used for release;
- security checklist signed off.

---

### Cycle 7 — Guidebook and learning

**Goal:** the project becomes teachable.

**Work**

- Expand `APK_FIELD_GUIDE.md` with one chapter per cycle.
- Add exercises: manifest triage, DEX trace, native string triage, OAuth threat
  model, update trust review.
- Add a glossary and decision trees.
- Link each claim to evidence in the lab.

**Exit criteria**

- a new learner can follow one feature end to end;
- every case study distinguishes verified/inference/open;
- the guide matches the current code.

---

### Cycle 8 — Advanced / optional

Only after Cycles 1–6:

- root/Zygisk hardening;
- map/feeds performance;
- richer automation;
- remote configuration (data-only, signed);
- release distribution.

These are product bets, not foundation work. Each needs its own risk review.

---

## 7. Backlog

### P0 — foundation

- Reproducible green gate.
- Clean preview with visual acceptance.
- Cleanup/version consistency.
- Secret/signing hygiene.
- No unresolved data-loss or auth bug.

### P1 — observability and UX

- Diagnostics panel.
- dp/sp and overlay spacing.
- Settings performance.
- Startup/menu budgets.
- Emulator smoke test in CI (optional, not required for every PR).

### P2 — reliability and native

- One automation state machine.
- Native toolchain and one host.
- Game-update workflow rehearsal.
- Device matrix.

### P3 — product expansion

- Root path hardening.
- Map/feeds.
- Release distribution.
- Guidebook expansion.

---

## 8. Metrics

| Category | Metric | Target/use |
|---|---|---|
| Build | gate wall time | keep under 5 min locally if possible |
| Build | gate pass rate | 100% on `main` |
| Build | APK size | track per release; explain growth |
| Runtime | cold start | record baseline, improve or hold |
| Runtime | menu open | record baseline |
| Quality | crash/ANR on smoke | zero PGRazor-caused |
| Quality | test counts | track, but do not worship |
| Reliability | uncertain outcomes | zero silent retries |
| Security | secrets in tree | zero |
| Docs | stale counts/links | zero in changed docs |
| Learning | features explained end to end | one per cycle |

---

## 9. Risk register

| ID | Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|---|
| R1 | Game update breaks native offsets | high | high | schema validation, profile workflow, device matrix |
| R2 | Legal/ToS/account action | medium | high | personal-use boundary, no redistribution, explicit product decision |
| R3 | Auth/token compromise | medium | high | PKCE, Keystore, no logs, no remote code |
| R4 | Native toolchain/reproducibility | high | medium | provision early, pin versions, document |
| R5 | Device-only behavior unverified | high | medium | evidence classes, device matrix, emulator smoke |
| R6 | Dense code/blast radius | medium | medium | split by change, not by aesthetic |
| R7 | Release key/secret leak | low | high | dedicated key, CI secrets, scan |
| R8 | Docs drift | high | low/medium | docs in Definition of Done |
| R9 | Emulator instability | medium | low | lighter AVD, cold boot, fallback screenshot |
| R10 | No clean stock baseline | high | medium | label unknown; obtain authorized clean APK |

---

## 10. Decision log

### ADR-001 — Keep the Java + native architecture

**Decision:** improve the current control-plane/runtime split; no rewrite.  
**Why:** the boundaries are right; the debt is in file size and verification, not
the core shape.  
**Consequence:** incremental refactors only when a feature needs them.

### ADR-002 — No remote code loading

**Decision:** PGRazor ships executable code in the signed APK. Remote data may
be signed and validated, but never executed as code.  
**Why:** the Rasiel case shows how a remote payload turns an update server into
an RCE trust boundary.  
**Consequence:** updates require a new APK; safer and more auditable.

### ADR-003 — Diagnostics is a read-only observer

**Decision:** diagnostics must not mutate game state or become a second control
plane.  
**Why:** observability should reduce risk, not add a new failure path.  
**Consequence:** snapshot interfaces and bounded counters; no writes.

### ADR-004 — One writer per state domain

**Decision:** settings, location, and automation each have one owner.  
**Why:** duplicate writers are the source of races and lost updates.  
**Consequence:** explicit state machines and serialized writes.

### ADR-005 — Security is a release gate

**Decision:** no release without signer verification, secret scan, backup/
cleartext review, and redacted logs.  
**Why:** account-adjacent software has a high cost of failure.  
**Consequence:** security work is never "next cycle."

### ADR-006 — Short-lived branches, one change per branch

**Decision:** `main` is stable; branches are small and coherent.  
**Why:** reviewability and rollback.  
**Consequence:** no mixed refactor/feature/formatting commits.

### ADR-007 — Generated bindings stay generated

**Decision:** edit the game profile, regenerate headers, audit.  
**Why:** hand-edited generated code destroys reproducibility.  
**Consequence:** schema changes are explicit and reviewed.

### ADR-008 — Evidence has levels

**Decision:** compile, fixture, static, emulator, device, field are separate.  
**Why:** mocked tests cannot prove game behavior.  
**Consequence:** every report states its highest evidence level.

---

## 11. First 90 days

### Weeks 1–2 — Baseline and foundation

- Approve this plan.
- Finish Cycle 1: cleanup, preview layout, version decision, screenshot.
- Record baseline metrics.
- Keep `main` green.

### Weeks 3–5 — Diagnostics

- Define snapshot.
- Build panel and redacted export.
- Test with fake transport.
- Emulator screenshot.
- Write the diagnostics chapter in the field guide.

### Weeks 6–8 — UX and performance

- Design tokens and dp/sp.
- Overlay/insets audit.
- Settings hierarchy.
- Cold-start and menu measurements.
- Before/after screenshots.

### Weeks 9–12 — Reliability and native

- One automation state machine.
- Native toolchain provisioning.
- One host harness.
- Game-update rehearsal.
- Decide whether root or non-root is the next product priority.

This is ambitious but intentionally ordered: each phase makes the next one
cheaper.

---

## 12. Open questions

1. Is this a **personal learning project** or a product for other users? The
   answer changes the legal, release, and support burden.
2. Is **root** or **non-root** the primary product? The engineering paths are
   different.
3. Do we have an authorized **clean stock 0.435.2 APK** for baseline comparison?
4. What is the target device/emulator matrix?
5. How many hours per week can this project receive?
6. Should the field guide live permanently in `docs/`, or move to a separate
   learning repository later?

None of these block Cycle 1. They do change the roadmap after Cycle 3.

---

## 13. What "best" means here

"Best" is not the longest feature list. For this product it means:

- it starts,
- it explains itself,
- it does not lose state,
- it does not retry an uncertain action,
- it does not leak secrets,
- it survives a game update with a clear failure,
- a new feature has an obvious home,
- and the person building it can explain every layer.

That is the standard this plan optimizes for.
