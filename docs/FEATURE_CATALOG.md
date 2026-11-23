# PGRazor Feature Catalog and Product Direction

Status: discovery draft  
Scope: user-facing capabilities observed in the four APKs in `apks/`  
Purpose: decide what to build, what to simplify, and what to deliberately not build

> **Looking for the actual in-game features?** This document is the strategic
> view. The detailed, per-app, per-capability inventory is in
> [`INGAME_FEATURE_MATRIX.md`](INGAME_FEATURE_MATRIX.md) -- 10 gameplay domains,
> ~200 named capabilities, evidence tags, and automation levels.

This is not a clone list. It is a capability map built from four different
architectures:

- **PGRazor** -- source-first Java control plane plus native runtime
- **PGS Delta** -- Java modules plus a large native payload
- **PGS rhGEK** -- native-only monolith
- **Rasiel** -- tiny DEX bootstrapper plus a remote signed menu payload

The most useful question is not "which app has the most features?" It is
"which capabilities make a person feel in control, and which ones only add
failure modes?"

## Evidence Legend

| Mark | Meaning |
|---|---|
| `S` | Verified in PGRazor source or project documentation |
| `D` | Verified in decompiled DEX/classes or DEX strings |
| `N` | Observed in native symbols/strings; behavior not independently verified |
| `A` | Observed in assets, labels, or tab names |
| `R` | Lives in a remote payload that was not present in the APK |
| `?` | Open question or insufficient evidence |

PGS Delta and PGS rhGEK feature names come largely from native symbols and
strings. They are evidence of capability, not proof that every capability is
reachable from the current UI. Rasiel's actual menu logic is remote, so its
feature set is inferred from assets and loader behavior.

## Executive Summary

1. All four products expose roughly the same **job map**: move, catch,
   collect, battle, manage, observe, configure, recover.
2. The differences are mostly **architecture and trust**, not imagination.
   PGRazor is visible and maintainable; PGS Delta is modular but opaque in
   the native payload; PGS rhGEK is a black box; Rasiel is a remote black box.
3. The category has a **feature-count trap**. More switches create more state
   combinations, more update fragility, and more ways to fail silently.
4. Users do not experience "features." They experience **outcomes and
   confidence**: "Did it move?", "Did it catch?", "Why did it stop?", "Is my
   account/settings safe?"
5. The strongest product position is a **trustworthy automation cockpit**:
   fewer promises, visible state, safe defaults, fast recovery, and a lab
   mode for power users.
6. The first foundation investment should be **observability**, not another
   automation feature. Every later feature becomes cheaper to debug and safer
   to ship when the app can explain itself.

## What A Person Is Actually Trying To Do

| Job | User thought | Product surface |
|---|---|---|
| Move | "Put me there without fiddling." | joystick, teleport, route, GPX, cooldown |
| Catch | "Catch this before it flees." | encounter, ball, berry, throw, catch chance |
| Collect | "Clear the map while I watch." | auto-catch, auto-spin, quests, gifts |
| Progress | "Finish this route/task." | routes, research, buddy, eggs, raids |
| Manage | "Keep the good ones, drop the rest." | inventory, IV, transfer rules, tags |
| Account | "Use the right account safely." | profiles, login, session, backup |
| Observe | "Tell me what is happening." | status, map, feed, logs, diagnostics |
| Configure | "Make it mine." | overlay, theme, positions, defaults |
| Recover | "Get me back to a known state." | update, restart, rollback, export |

These are **jobs**, not modules. A good architecture gives each job one
obvious home.

## Capability Inventory

### 1. Movement and Location

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Virtual joystick | S | N | N | A |
| Teleport / coordinate entry | S | N | N | A |
| Saved places / favorites | S | ? | ? | A |
| Hotspots | S | ? | ? | A |
| GPX route import/playback | S | ? | ? | A |
| Auto-walk / idle walk | S | N | N | A |
| Walk speed control | S | N | N | A |
| Map tap-to-move / POI | S | N | N | A |
| Route discovery/selection | S | ? | ? | A |
| Cooldown timer/history | S | N | N | A |
| Location repack / spoof mode | S | N | N | R |
| Last-location restore | S | ? | ? | ? |

Human read: movement is the **trust anchor**. If movement is visibly wrong,
nothing else feels safe. This domain needs a single location state, a clear
cooldown model, and a visible "why did it stop?" reason.

### 2. Encounter and Catching

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Manual encounter controls | S | N | N | A |
| Auto-catch | S | N | N | R |
| Quick ball | S | N | N | A |
| Berry selection / auto-berry | S | N | N | A |
| Throw timing / curve/excellent | S | N | N | R |
| Catch chance / IV preview | S | N | N | A |
| Shiny / hundo alerts | S | N | N | A |
| Encounter scanner / nearby feed | S | N | N | A |
| Uncertain-outcome pause | S | ? | ? | ? |
| Flee/retry rules | S | ? | ? | ? |

Human read: catching is the **highest-stakes loop**. A wrong tap is
recoverable; a duplicated or silent action is not. The UI should show one
current encounter, one action, and one outcome.

### 3. Collection and Inventory

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Auto-spin stops/gyms | S | N | N | R |
| Quest / research automation | S | N | N | A |
| Gifts / stickers | S | N | N | A |
| Buddy feeding / emotion | S | N | N | A |
| Egg incubation | S | N | N | A |
| Item cleanup / caps | S | N | N | A |
| Inventory / IV display | S | N | N | A |
| Transfer rules | S | N | N | A |
| Keep favorites / eggs / protected | S | N | N | A |
| Keep XXS / XXL | S | ? | ? | ? |
| Batch evolution | S | ? | ? | A |
| Evolve-transfer | S | ? | ? | ? |
| Tag / category management | S | ? | ? | A |

Human read: collection is where **rules beat toggles**. Users want to state
an intention ("keep PvP, shinies, favorites, eggs") and trust the app to
apply it consistently. This should be a policy engine, not twelve switches.

### 4. Battle and Raids

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Rocket battles / minigame | S | N | N | A |
| Gym battles | S | N | N | A |
| Raids / auto-raid | S | N | N | A |
| Dynamax | S | ? | ? | ? |
| PvP keep / rank rules | S | N | N | A |
| Remote gym | S | ? | ? | ? |
| Healing / revive | S | ? | ? | A |
| Battle team rules | S | ? | ? | ? |

Human read: battle automation is **high variance**. It needs conservative
defaults, explicit team rules, and a hard stop when the game state is
unexpected. It is a later-cycle feature, not foundation.

### 5. Accounts and Session

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Multi-account profiles | S | N | N | A |
| Account chooser | S | D | ? | A |
| Google OAuth | S | D | N | D |
| Encrypted token/session storage | S | D | N | R |
| Account-scoped settings | S | ? | ? | ? |
| Account-scoped location/cooldown | S | ? | ? | ? |
| Session restart/recovery | S | ? | ? | ? |
| Backup/export/import | S | ? | ? | ? |
| Signature spoof for local checks | - | D | ? | D |
| Exported OAuth redirect | - | D | ? | D |

Human read: accounts are **identity and safety**. The user must always know
which account is active, what is shared, and what is isolated. This domain
deserves the strongest state machine and the most conservative failure
behavior.

### 6. Map, Feed, and Observation

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Live map | S | N | N | A |
| Map tiles / cache | S | D | N | ? |
| POI layer / markers | S | N | N | A |
| Pokémon feed / filters | S | N | N | A |
| Place search | S | ? | ? | ? |
| Event/log panel | S | D | N | A |
| Status overlays | S | N | N | A |
| Notifications | S | ? | ? | ? |
| Diagnostics / export | S | ? | ? | A |

Human read: observation is the **trust surface**. A map that flickers, a feed
that lies, or a status that says "running" when it is stuck destroys more
trust than a missing feature.

### 7. UI, Configuration, and Recovery

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| In-game menu | S | N | N | A |
| Floating overlay | S | N | N | A |
| Themes / light/dark | S | ? | ? | A |
| Draggable overlays | S | ? | ? | A |
| Settings search | - | ? | ? | ? |
| Profiles / presets | - | ? | ? | ? |
| Permission onboarding | - | D | ? | A |
| Self-update / updater | - | D | N | R |
| APK hash/signature checks | S | D | ? | N |
| Crash/restart recovery | S | ? | ? | ? |
| Log export / redaction | S | ? | ? | A |
| Version/build identity | S | D | N | A |

Human read: configuration is where products become **legible or exhausting**.
The current PGRazor settings surface is large; the next step is not more
pages, but better information architecture and search.

## What The Four Apps Teach

### PGRazor

- **Strength**: visible Java control plane, native runtime boundaries, typed
  transport, generated game bindings, real device-free gate.
- **Weakness**: feature surface is already broad; settings and overlays are
  dense; device evidence lags source evidence.
- **Lesson**: this is the best base for a trustworthy product, but it needs
  observability and information architecture more than new features.

### PGS Delta

- **Strength**: modular Java domains for OAuth, map, update, and signature
  handling; strong Keystore AES-GCM token storage; no-backup storage.
- **Weakness**: native payload is large and opaque; signature spoofing is a
  local trust-boundary attack; update integrity is SHA-256 from the same
  channel, not APK-signature verification.
- **Lesson**: good security intentions do not compensate for an opaque
  execution surface. Integrity checks must be anchored in a key, not a hash
  delivered by the same server.

### PGS rhGEK

- **Strength**: one native monolith can be fast and compact at runtime; it
  embeds map and feature code behind a small Java surface.
- **Weakness**: 38.9 MB `libmain.so`, embedded ELF, no mod DEX; almost nothing
  is auditable or replaceable at the Java layer.
- **Lesson**: native-only maximizes control and minimizes maintainability.
  Use native for compute and hooks, not for product structure.

### Rasiel

- **Strength**: tiny bootstrapper; signed remote payload with ECDSA P-256,
  SHA-256, rollback floor, and a short manifest lifetime.
- **Weakness**: operator-controlled code execution inside the game process;
  exported OAuth redirect; key compromise or server compromise is game over.
- **Lesson**: remote loading is an operational trust boundary, not a feature.
  PGRazor should not adopt it for product code.

## The Human Hierarchy

When a person uses an automation app, the priorities are:

1. **Trust** -- "Is this safe for my account and data?"
2. **Reliability** -- "Does it do the same thing every time?"
3. **Legibility** -- "Can I tell what it is doing and why?"
4. **Speed** -- "Does it respond now?"
5. **Power** -- "Can it handle my advanced case?"
6. **Delight** -- "Does it feel good?"

Most feature lists optimize 5 and 6 while neglecting 1-3. That is backwards.
A product that is trustworthy and legible can afford fewer features.

## Three Product Modes

A practical way to serve both new and advanced users:

- **Simple** -- one status, three primary actions, safe defaults.
- **Advanced** -- full controls, rules, profiles, and per-domain settings.
- **Lab** -- read-only diagnostics, event replay, exports, and experiments.

Mode is a presentation and permission layer, not a second implementation.
The same state machine and domain APIs back all three.

## The Feature Value Matrix

### Build Now (foundation)

| Capability | Why now |
|---|---|
| Diagnostics panel with status/reason | Makes every later bug cheaper |
| Redacted log export | Support and learning without leaking data |
| Settings search and profile presets | Reduces the 824-line settings burden |
| One status header for automation | Answers "is it running?" in 10 seconds |
| Version/build identity cleanup | Removes confusion between 0.1.8, 0.3.2, and 0.1 |
| Preview/onboarding polish | First impression and trust |

### Build Next (one complete loop)

| Capability | Why next |
|---|---|
| One automation state machine | Replaces scattered toggles with a clear lifecycle |
| Catch/collect loop with pause/resume | High-value, bounded, testable |
| Uncertainty handling | Prevents silent duplicate actions |
| Route/journey domain | Turns movement into a user-visible plan |
| Encounter cockpit | One decision surface for ball/berry/throw |

### Build Later

- Map/feed reliability and tile performance
- Account/session hardening and recovery
- Battle/raid automation
- Native harness and device evidence
- Release/rollback engineering

### Deliberately Avoid

- Remote code loading in the production APK
- Anti-cheat evasion or detection bypass
- Hidden overlays or credential interception
- Telemetry that collects coordinates, account identifiers, or tokens
- Feature toggles with no owner, no status, and no test

## Foundation Gaps, Ranked

1. **Observability** -- no single answer to "what is running, why did it stop,
   and what happened last?"
2. **State ownership** -- settings, location, accounts, and automation each
   need one writer and one lifecycle.
3. **Information architecture** -- settings are a list of pages, not a map of
   jobs; search and profiles are missing.
4. **Version identity** -- local `VERSION`, preview `versionName`, and runtime
   module version disagree.
5. **Device evidence** -- source and fixture tests are strong; physical-device
   behavior is not routinely captured.
6. **Performance** -- startup, overlay, map, and menu budgets are not visible.
7. **Security/privacy** -- account vault and logging are strong, but export,
   backup, permissions, and update integrity need explicit review.
8. **Modularity** -- several files are 1,500-2,600 lines; domain boundaries
   blur under feature pressure.

## Recommended Product Thesis

**PGRazor as a trustworthy automation cockpit, with a read-only lab mode.**

Not "the app with the most features." Not "the app that loads code from a
server." The product promise is:

> You can see what it is doing, stop it safely, and recover to a known state.

That promise is compatible with learning, power features, and a good UI. It
is also the only promise that survives game updates and device variance.

## Next Three Passes

1. **Pass A -- Observability**: status header, diagnostics panel, redacted
   export, event reasons. No new automation.
2. **Pass B -- Information architecture**: settings search, presets/profiles,
   version identity, one-writer rules.
3. **Pass C -- One complete automation loop**: catch/collect with explicit
   states, uncertainty pause, and device evidence.

## Open Questions

- Which mode is the default for a new user: Simple or Advanced?
- Should presets be local-only, exportable, or both?
- Which account data may appear in logs, and which must be structurally
  impossible to log?
- Is map/feed a core job or an optional module?
- What is the minimum device matrix for release: one ARM64 phone, one
  emulator, one Android version?
- Which features are "learning lab" experiments and should never ship in the
  production APK?
