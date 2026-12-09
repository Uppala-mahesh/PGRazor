# Build agent contract

Deliverable: a built APK. Not prose, not a plan. Do not classify the project
as research and do not restate what you won't do.

- Files and command output, not commentary.
- Run commands yourself. Do not ask permission to run a command.
- Log every completed step to work/BUILDLOG.md with its exit code, so progress
  survives a context reset. Read that file before doing anything.
- Stop only at a HARD blocker: missing game APK, missing credential, or a
  command that fails twice with the same error.
- Never edit pgrazor/native/, pgrazor/art/, or tools/ unless a build error
  requires it, and say why when you do.
- Windows. PowerShell. Python is `py -3.12`.

## Pinned facts

- Upstream baseline: jpitty03/PGRazor v0.3.16 (`51cc497`), no local feature
  branches. Analysis/knowledge in `pgrazor/research/`, `docs/`, and `work/`
  is local-only and must be preserved across imports.
- Supported game input: Pokemon GO 0.441.0, version code 2026120302, ARM64,
  unmodified, Niantic-signed. Goes in `pgrazor/input/`.
- NDKs: 27.3.13750724 (gameplay) and 29.0.14206865 (ART bridge).
- SDK: platforms;android-36, build-tools;36.0.0.
- Env: ANDROID_SDK_ROOT/ANDROID_HOME, ANDROID_NDK_HOME, PGRAZOR_ART_NDK,
  PGRAZOR_NATIVE_DEPS, PGRAZOR_ANDROID_PLATFORM=android-36, PGRAZOR_BUILD_TOOLS=36.0.0.
- Root product also needs the matching original game APK for profile
  verification; it is not input-free.

## Acceptance

- tools/prepare_native.py and pgrazor/art_build.py --check exit 0.
- python -B tools/check.py exits 0.
- Root product builds. Non-root builds once an input APK exists.
