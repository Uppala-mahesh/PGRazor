# Contract stubs (Phase C)

Resolution target for `pgrazor/research/CODE_CONTRACTS.md`. These files are not wired into the Python/CMake product build; they exist so a Kotlin toolchain can resolve every type named by the Phase C contracts.

Expected classpath if compiled: Kotlin 2.x stdlib, `android.jar` (API 36), Compose runtime/UI/tooling-preview, coroutines-core. Tests use plain top-level functions (no test framework dependency).

Layout:

- `src/main/kotlin/dev/pgrazor/spoof/` — state, engine, gate, joystick, routes, persistence, controller.
- `src/main/kotlin/dev/pgrazor/spoof/scan/` — `ScanLoop`.
- `src/main/kotlin/dev/pgrazor/spoof/automation/` — `CatchAutomation`.
- `src/main/kotlin/dev/pgrazor/spoof/integrity/` — `IntegrityGuard`.
- `src/main/kotlin/dev/pgrazor/spoof/native/` — JNI and Zygisk declarations.
- `src/main/kotlin/dev/pgrazor/spoof/overlay/` — overlay service stub.
- `src/main/kotlin/dev/pgrazor/spoof/ui/` — Compose screen + preview stubs.
- `src/main/cpp/zygisk/module.cpp` — module surface.
- `src/test/kotlin/dev/pgrazor/spoof/` — one skeleton per feature.

All bodies are `TODO()`. No body contains product logic.
