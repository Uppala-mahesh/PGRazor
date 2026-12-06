# Offline review checks

After applying all review patches, run from the repository root:

```sh
python -B tools/check_reviewable.py
```

Use Python 3.11+, a local JDK (17 recommended), and installed Android SDK 36
platform and sources for the official JVM JSON fixtures. Set `JAVA_HOME` and
`ANDROID_HOME` if the tools are not found. The gate compiles Java and fixtures into temporary directories. It needs no device, game package,
network access at runtime, credentials, signing tools, or deployment setup.

The gate reports each required suite:

- UI: saved-account search, manual Defender Bonus ledger, local read-only feed panes, IV-card preview, and the host Control checks.
- Settings and privacy: counts-only restore review, write/rollback fixtures, diagnostic projections, and exported-log safety.
- Release: bundle structure, independent verifier, and device-claim evidence
  validation with synthetic files. Signature and provenance commands are mocked.
- Gate regressions: a failed, missing, skipped, or incomplete suite exits nonzero.

The first failing suite does not hide subsequent results. Missing JDK prerequisites
fail instead of being reported as a pass. The suite list and its minimum test counts
are explicit, so deleting a required module or dropping cases fails the review gate.

To run the separate synthetic lifecycle fixture on Linux with a C compiler and
binutils: `sh fixtures/android-lifecycle/test.sh`. It does not run any application
startup, game hook or retail build.

The Source checks workflow also invokes this gate before the existing broader
checks. The gate is not an Android build, a claim of device testing, a live
signature check, or release publication.
