# The APK Field Guide

**Architecture-first notes for understanding, building, and maintaining Android game companions.**

Version 0.1 — evidence from four Pokémon GO 0.435.2 repacks, plus the PGRazor source tree.

> This is a study guide, not a cheat manual. It explains how these apps are put
> together and why the choices matter. It does not reproduce game protocols,
> anti-cheat bypasses, or account theft. Analyze only APKs you own or are
> authorized to inspect. Do not redistribute modified game clients.

---

## 0. How to use this guide

There are three ways to read it:

1. **As a map** — read Part 1 and Part 3 to understand the whole design space.
2. **As a case-study book** — read Part 4 after Part 1.
3. **As a build checklist** — read Part 5 and Part 7 when you start coding.

Every claim should be tagged in your own notes:

- **Verified** — seen directly in the APK, source, or a reproducible command.
- **Inference** — a reasonable conclusion from evidence, but not proven.
- **Open** — needs a device, clean stock baseline, or dynamic test.

The most common beginner mistake is treating a string in a binary as proof.
`frida`, `DexClassLoader`, or `overlay` can be a stock library string. Evidence
must connect the string to an execution path.

---

## 1. The mental model

### 1.1 An APK is a signed zip

An APK contains:

| Part | What it is | Why it matters |
|---|---|---|
| `AndroidManifest.xml` | binary XML | identity, permissions, exported components, startup |
| `classes*.dex` | Dalvik bytecode | Java/Kotlin logic, loaders, reflection |
| `resources.arsc` + `res/` | resources | layouts, strings, drawables, config |
| `lib/<abi>/*.so` | native ELF | JNI, Unity/IL2CPP hooks, crypto, rendering |
| `assets/` | arbitrary files | UI payloads, models, remote-loader resources |
| `META-INF/` | signing blocks | who built it and whether it was modified |

The package name is **not** identity. Four APKs in the lab all declare
`com.nianticlabs.pokemongo`; their signers are different:

| APK | Signer | Size |
|---|---|---|
| PGRazor | `CN=PGRazor Local Development` | 183.5 MB |
| PGS Delta | `CN=pgs` | 185.7 MB |
| PGS rhGEK | `CN=hela` | 211.2 MB |
| Rasiel | `CN=Mod` | 200.1 MB |

Android uses the signing certificate to decide whether an update is the same
app. A server may also use it, or a local integrity check may compare it. That
is why signature spoofing appears in this space: a repack wants local code to
believe it still has the original signer.

### 1.2 The process is the real boundary

An Android app is a Linux process with:

- a UID and SELinux domain,
- an ART runtime and app class loader,
- a main/UI thread and background threads,
- JNI native libraries,
- a game engine (Unity/IL2CPP here) with its own threads and GC.

A mod can live at several layers:

```
Input / UI
   ↓
Java control plane          ← settings, menu, lifecycle, permissions
   ↓
Transport / bridge          ← typed calls, JNI, reflection, DEX rewrite
   ↓
Native runtime              ← hooks, IL2CPP metadata, game-thread work
   ↓
Game / Unity / IL2CPP       ← engine objects, render loop, network
```

The layer you choose determines:

- how fast it is,
- how fragile it is across game updates,
- how detectable it is,
- how much of the app you must re-sign or patch,
- how hard it is to test.

### 1.3 Data flow, not feature list

Every feature can be described as a loop:

```
intent → state change → command → effect → observation → UI
```

For a location control:

```
joystick vector
  → movement state
  → native location command
  → game reads location
  → UI/telemetry observes the result
```

For an automation feature:

```
world observation
  → policy decision
  → one request
  → outcome (success / failure / uncertain)
  → cooldown or retry policy
```

If you cannot draw this loop, you do not understand the feature yet. A feature
that mutates game state without an explicit outcome state is a bug factory.

---

## 2. The toolchain and evidence discipline

### 2.1 Static tools

| Tool | Use | Limit |
|---|---|---|
| `aapt2 dump badging` | package, SDK, native ABIs | not code |
| `aapt2 dump xmltree` | decoded manifest | not resources |
| `apksigner verify --print-certs` | signer identity, scheme versions | not trustworthiness |
| `jadx` | DEX → Java-like source | reconstructs, not original source |
| `apktool` | resources + smali | not native |
| `dexdump -d` | bytecode truth when jadx is wrong | verbose |
| `readelf` / `objdump` | ELF sections, symbols, strings | not behavior |
| Ghidra | native disassembly/decompilation | time-consuming |
| Il2CppDumper | Unity metadata ↔ native offsets | version-specific |
| `strings` | quick leads | noisy; never proof |

### 2.2 Dynamic tools

Use only on a device you own, with an app you are authorized to test:

- `logcat` — lifecycle, crashes, JNI errors.
- Frida — runtime inspection and hook experiments.
- `mitmproxy` — TLS traffic you are allowed to inspect.
- `strace` / `perfetto` — syscalls, threads, timing.
- Android Studio profiler — CPU, memory, allocations.

Dynamic evidence is stronger than static strings, but it is still scoped to one
device, one build, and one moment.

### 2.3 Triage order

1. **Identity** — hash, package, version, signer, SDK, ABI.
2. **Manifest** — permissions, exported components, backup, cleartext, providers.
3. **DEX** — class count, mod namespace, loaders, reflection, native registration.
4. **Native** — extra libraries, JNI exports, hook engines, embedded ELF.
5. **Assets** — UI payloads, maps, fonts, hidden archives.
6. **Network** — URLs, hosts, auth flows, update channels.
7. **Behavior** — only then, on a device.

This order avoids the classic trap of spending hours in native code when the
manifest already proves the app exports an OAuth redirect with no permission.

---

## 3. The architecture patterns

### 3.1 Pattern A — patched client + injected DEX

The repack keeps the official game, rewrites a few call sites in DEX, adds a
small mod DEX, and re-signs the APK.

Examples: PGRazor non-root, PGS Delta, Rasiel.

**Strengths**

- No root required.
- Direct access to Java APIs and the game process.
- A small patch can be enough for a first version.

**Weaknesses**

- Every game update can invalidate offsets, method signatures, or DEX patterns.
- Re-signing breaks signature-based trust unless you spoof or patch checks.
- The patch tool must be transactional and must verify exact matches.
- Distribution is awkward: users must uninstall the official app.

**Good practice**

- Rewrite exact methods, not broad patterns.
- Preserve original bodies under a renamed method.
- Fail the build if a target is missing, duplicated, or overloaded.
- Record counts and hashes in a build receipt.
- Never silently fall back to a second engine on the same address.

### 3.2 Pattern B — root / Zygisk module

The official game stays untouched; a root module injects code at process
startup.

**Strengths**

- Official APK and signer remain intact.
- Can support many game versions with runtime discovery.
- Clean update story for the game.

**Weaknesses**

- Root is a hard requirement and a security trade-off.
- Module APIs and root implementations vary.
- Injection timing is everything: too early, the runtime is not ready; too
  late, the game has already cached state.
- Failures can crash the game before your logs exist.

**Good practice**

- Defer native work until the engine is observed.
- Keep a startup grace period.
- Make every hook idempotent.
- Validate the owner thread before touching engine state.
- Provide a visible health/status channel.

### 3.3 Pattern C — native-only

A single large `.so` contains the hooks and feature logic. PGS rhGEK is the
extreme case: `libmain.so` is 38.9 MB, with a second ELF embedded inside it.

**Strengths**

- Small DEX/resource surface.
- Native speed and direct IL2CPP access.
- Harder to read with Java-only tools.

**Weaknesses**

- Very hard to maintain and review.
- One binary carries all features and all risk.
- A tiny game update can break many offsets at once.
- Debugging is expensive.
- Huge binaries increase download, load, and memory costs.

**Rule:** native-only is a performance decision, not an architecture. If you
cannot explain the module boundaries inside the binary, you do not have an
architecture.

### 3.4 Pattern D — remote payload

A tiny bootstrapper downloads a signed payload (`menu.dex`, `libholomod.so`)
and loads it into the game process. Rasiel is the clearest example.

**Strengths**

- Update features without reinstalling the APK.
- Keep the shipped APK small.
- Can ship different payloads per game version.
- Cryptographic manifest can enforce version floors and hashes.

**Weaknesses**

- The update server becomes a code-execution trust boundary.
- A stolen signing key or compromised server means arbitrary code in the game.
- Offline behavior is limited.
- Users cannot audit what will run later.
- Revocation and key rotation are hard.

**Good practice**

- Sign the manifest, not just the hash.
- Verify game version, payload version, and rollback floor.
- Stage atomically; verify after write; never execute a partially written file.
- Use short manifest lifetimes, but have a safe offline policy.
- Separate the update key from the OAuth/client secrets.
- Log the exact payload identity.

### 3.5 Pattern E — separate app / accessibility / overlay / VPN

The mod is not inside the game process. It uses Android accessibility, an
overlay, a VPN, or mock location.

**Strengths**

- No game patching or re-signing.
- Easier distribution and update.
- Clear separation from the game.

**Weaknesses**

- Limited access to game state.
- Accessibility and overlay permissions are sensitive and visible.
- Mock location is easy to detect or block.
- Timing and input injection are less reliable.

This is often the right choice for a **legitimate companion app** and the wrong
choice for deep in-process automation.

### 3.6 Comparison matrix

| Dimension | Patched DEX | Root/Zygisk | Native-only | Remote payload | Separate app |
|---|---|---|---|---|---|
| Install friction | high | high | high | high | low |
| Game update fragility | high | medium | high | medium | low |
| Performance ceiling | high | high | highest | high | low |
| Auditability | medium | medium | low | low | high |
| Security risk | medium | high | high | highest | low |
| Feature depth | high | high | highest | high | low |
| Maintenance cost | medium | high | highest | medium | low |

There is no "best" row. There is only the row that matches the product.

---

## 4. Case studies

### 4.1 PGRazor — the transparent control plane

PGRazor is the only one of the four with source available in this workspace.
Its APK shows the same shape as the source:

- 4 DEX files, 28 native libraries, 2,249 assets.
- `assets/pgrazor/arm64-v8a/libpgrazor-core.so` (3.0 MB) and
  `libpgrazor-art.so` (0.5 MB), plus x86_64 variants.
- A `pgrazor.bootstrap` ContentProvider for startup.
- A Java `Control` API, a typed `NativeRuntimeTransport`, and a native runtime
  manager with feature hosts.
- A build pipeline that compiles Java, rewrites exact DEX call sites, packages
  assets, signs, and records source/DEX hashes.

**Why it is the best learning base**

- The layers are visible: Java control plane → transport → native manager →
  feature hosts.
- The build is reproducible without Gradle.
- The native boundary is a versioned C ABI, not a pile of ad-hoc JNI calls.
- The DEX rewriter preserves original method bodies and fails on ambiguity.
- The test gate is device-free and broad.

**What to improve**

- The largest files are too dense; split by feature and add boundaries.
- Device verification is still a separate evidence class.
- The repository needs a real history and a release discipline.
- UI layout and density handling need the same rigor as the native code.

### 4.2 PGS Delta — the modular Java + native product

PGS Delta has 6 DEX files, 30 native libraries, and 1,193 assets. Its mod code
is split into small, readable DEX modules:

- `classes4.dex` — signature spoofing: a dynamic `IPackageManager` proxy
  rewrites the app's own `PackageInfo` signatures to the original Niantic
  certificate and hides `REQUEST_INSTALL_PACKAGES`.
- `classes5.dex` — custom Google OAuth: authorization code + PKCE, encrypted
  refresh-token storage in Android Keystore, native token bridge.
- `classes6.dex` — map UI, premium delivery, APK update/verify.

The native side is a loader + payload design:

- `libmain.so` (200 KB) — scheduler and `pgs_*_tick` entry points.
- `libpgspayload.so` (10.5 MB) — hooks, IL2CPP integration, location, map,
  account, gym/raid/PvP, auto-catch/spin/transfer, IV, cooldown.
- `libshadowhook_nothing.so` (1.2 KB) — a tiny ShadowHook-related shim.

**Strengths**

- `allowBackup=false`, cleartext disabled, no-backup token storage.
- PKCE + state + redirect validation are implemented carefully.
- AES-256-GCM with Android Keystore and authenticated AAD.
- Atomic files and read-back verification.
- Update staging uses size/hash checks and `PackageInstaller`.

**Risks**

- Signature spoofing is a local trust-boundary attack.
- The ID token payload is parsed without verifying the JWT signature.
- The update path verifies SHA-256, but not the APK signature.
- The OAuth redirect is exported.
- The native payload is large and opaque.
- It shares the Google OAuth client ID with Rasiel.

**Lesson:** good crypto at rest does not fix a weak update trust chain.

### 4.3 PGS rhGEK — the native monolith

PGS rhGEK has only 3 DEX files and 28 native libraries, but `libmain.so` is
38.9 MB. Its `.text` is ~8.8 MB, `.data` is ~27 MB, and a second ELF begins at
file offset 9,913,909. Strings include Dobby, `JNI_OnLoad`, `dlopen`, Mapbox,
`libhela.so`, and access-token fields.

This is the "one big native library" architecture:

- no mod DEX to read,
- all feature logic in native code,
- an embedded payload or statically linked component,
- a large attack surface and a large update risk.

**Strengths**

- Very small Java surface.
- Direct native performance.
- Harder for casual inspection.

**Risks**

- Poor auditability.
- One game update can break everything.
- The embedded ELF and `libhela.so` relationship is unresolved.
- The binary is large enough that load time and memory matter.

**Lesson:** "harder to inspect" is not the same as "more secure."

### 4.4 Rasiel — the remote payload

Rasiel ships a 32 KB `classes4.dex` that:

- verifies the APK signer against a pinned hash (but fails open),
- probes an update endpoint,
- fetches and verifies a signed manifest,
- downloads `menu.dex` and `libholomod.so`,
- stages them under `codeCacheDir/payload-final`,
- loads them with `DexClassLoader`,
- hooks seven official call sites for location, lifecycle, sign-in, and redirect.

**Strengths**

- ECDSA P-256 manifest signature.
- SHA-256 for every artifact.
- Game-version match and rollback floor.
- 7-day manifest window.
- Atomic staging and read-only files.
- No offline fallback.

**Risks**

- The operator controls a signed code-execution channel inside the game.
- A compromised server or signing key is arbitrary code execution.
- Google sign-in is delegated to remote code.
- `GoogleWebAuth$Redirect` is exported and permissionless.
- The actual OAuth URI handling is in the remote payload, so it cannot be
  audited from the shipped APK.
- `SYSTEM_ALERT_WINDOW` is declared but no overlay code exists locally.

**Lesson:** remote updates are a product capability and a security liability.
Treat the update key like a release signing key, because it is one.

### 4.5 Cross-cutting observations

1. **Same package, different identity.** All four are
   `com.nianticlabs.pokemongo`; signers differ. Never trust the package name.
2. **Same OAuth client ID in PGS Delta and Rasiel.** The client ID
   `848232511240-dmrj3gba506c9svge2p9gq35p1fg654p` appears in both, despite
   different namespaces and signers. This is a shared ecosystem indicator.
3. **Signature spoofing is a local check, not a server check.** PGS Delta can
   make local `PackageManager` queries return the original certificate; that
   does not prove the server accepts the install.
4. **Manifest hygiene varies.** PGS Delta disables backup and cleartext; Rasiel
   and PGS rhGEK leave both on; PGRazor does too.
5. **Overlay permission is not overlay code.** Rasiel declares
   `SYSTEM_ALERT_WINDOW`, but no shipped code creates an overlay. The permission
   is for the remote payload.
6. **Update trust is the most common weak point.** Hash checks over the same
   channel are not a signature check. Verify the APK signer before install.

---

## 5. Building your own: the PGRazor blueprint

If the goal is a maintainable product, start from PGRazor's shape, not from a
native monolith.

### 5.1 Layers

```
UI / settings / overlays
        ↓
Control API (stable, testable)
        ↓
Transport (typed binary or JNI)
        ↓
Runtime manager (lifecycle, health, feature registry)
        ↓
Feature modules (one responsibility each)
        ↓
Game integration (hooks, metadata, offsets)
```

### 5.2 Rules that save months

1. **One writer per state domain.** Settings, location, and automation state
   need explicit owners.
2. **Stable public API.** Persisted keys and bridge signatures are contracts.
3. **Version every boundary.** ABI version + size, transport frame version,
   schema version.
4. **Fail closed.** Missing metadata, wrong thread, unknown opcode, or hash
   mismatch must stop the feature, not guess.
5. **No second engine on the same address.** One hook owner per target.
6. **Short leases.** A location or foreground state should expire.
7. **Uncertain outcome = pause.** Never retry an action whose result is unknown.
8. **Atomic persistence.** Write, verify, rename, and flush on background.
9. **Evidence classes.** Compile, unit test, fixture, device, and field are
   different claims.
10. **No secrets in the client.** OAuth client IDs are public; refresh tokens
    and signing keys are not.

### 5.3 Native boundary

- Expose a small C ABI with `version` and `size`.
- Hide everything else with visibility and a version script.
- Do not let C++ exceptions cross the boundary.
- Validate owner thread and metadata before touching game state.
- Use `CLOCK_BOOTTIME` for leases, not wall clock.
- Keep hook trampolines alive for the process lifetime.
- Log a startup receipt with game version, runtime, and feature states.

### 5.4 Security checklist

- [ ] Release build uses a dedicated key, never the local dev key.
- [ ] No keystore, token, password, or personal coordinate is tracked.
- [ ] OAuth uses PKCE, state, exact redirect validation, and a verified ID token.
- [ ] Refresh tokens use Android Keystore with authenticated encryption.
- [ ] Update APK is signature-verified, not just hash-verified.
- [ ] Exported components are minimized and permission-protected.
- [ ] `allowBackup`, cleartext, and legacy storage are deliberate choices.
- [ ] FileProviders expose only the minimum path.
- [ ] Logs redact tokens, account IDs, and precise location.
- [ ] Remote payload keys are separate from release keys and rotatable.

### 5.5 Performance checklist

- [ ] Startup path has a budget and a trace.
- [ ] No allocations in per-frame native callbacks.
- [ ] UI overlays are cheap and removable.
- [ ] Tile/map work is bounded and cancelable.
- [ ] Native calls are batched where possible.
- [ ] Logs are rate-limited.
- [ ] Slow tests are measured, not guessed.

---

## 6. A learning path

### Stage 0 — Android fundamentals

Build a hello-world app. Inspect its APK with `aapt2`, `apksigner`, and `jadx`.
Learn manifest, DEX, resources, signing, and ABI.

### Stage 1 — static analysis of your own app

Add a button, a setting, a background task, and a small JNI call. Find each in
the APK. Explain the data flow from tap to native.

### Stage 2 — Java control plane

Build a settings model with one writer, atomic persistence, and a unit test.
Add a fake transport so the UI can be tested without a device.

### Stage 3 — native bridge

Expose one C function with a versioned struct. Call it from Java. Test error
codes, wrong thread, and missing library.

### Stage 4 — hooking a toy app

Hook a harmless method in an app you wrote. Verify the original still runs,
the hook is idempotent, and unload is safe. Then stop; do not hook a game yet.

### Stage 5 — engine integration

Learn Unity/IL2CPP metadata, method discovery, and offset validation. Use a
test build and a schema, not hard-coded addresses.

### Stage 6 — security and auth

Implement OAuth with PKCE and state. Verify the ID token. Store the refresh
token in Keystore. Write a threat model for the update path.

### Stage 7 — release engineering

Produce a reproducible APK, a checksum, a changelog, a rollback, and a CI gate.
Sign with a release key that never touches the repo.

### Stage 8 — comparative case study

Re-read the four APKs with the guide. For each one, write:

- its trust boundaries,
- its update path,
- its failure modes,
- one thing it does better than PGRazor,
- one thing PGRazor does better.

That exercise is worth more than memorizing offsets.

---

## 7. Checklists

### New feature

- [ ] One sentence: what changes for the user?
- [ ] Data flow drawn.
- [ ] Owner of state named.
- [ ] Failure and cancel paths defined.
- [ ] Test at the lowest layer.
- [ ] Device check planned.
- [ ] Blast radius named.

### Native hook

- [ ] Exact target and signature verified.
- [ ] One hook owner.
- [ ] Original call preserved.
- [ ] Thread/GC assumptions checked.
- [ ] Trampoline lifetime documented.
- [ ] Failure leaves the game alive.
- [ ] Logs identify the hook and game version.

### Release

- [ ] Broad test gate green.
- [ ] APK signature verified.
- [ ] Hash and size recorded.
- [ ] Changelog and known issues written.
- [ ] Rollback artifact retained.
- [ ] No secrets or personal data in the build.
- [ ] Version and game profile match.

---

## 8. Glossary

- **ART** — Android Runtime; executes DEX.
- **DEX** — Dalvik Executable; bytecode container.
- **JNI** — Java Native Interface.
- **IL2CPP** — Unity's C++ translation of C# code.
- **Zygisk** — Magisk's process-injection module API.
- **PLT/GOT** — native dynamic-linking tables; common hook targets.
- **Trampoline** — code that preserves and forwards an original call.
- **PKCE** — proof key for code exchange; protects OAuth authorization codes.
- **AAD** — additional authenticated data; binds ciphertext to context.
- **Rollback floor** — minimum accepted update version; prevents downgrade.
- **Trust boundary** — a place where data or code crosses from one authority to
  another.

---

## 9. Open questions for the next edition

- Clean stock 0.435.2 baseline: which manifest flags and permissions are stock?
- PGS rhGEK: what is the embedded ELF, and what is `libhela.so`?
- PGS Delta: does the native payload verify token/account data independently?
- PGRazor: APK-to-source equivalence and release-key discipline.
- All four: which behaviors are local checks versus server-enforced?

Those questions are deliberate. A guide that pretends to know everything is
worse than a guide that labels its unknowns.
