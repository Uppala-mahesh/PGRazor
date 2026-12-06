# Device smoke report

Keep a version-1 `device-smoke-report.json` in the trusted QA evidence store,
separately from release downloads and outside source control. The tracked
[JSON schema](device-smoke-report.schema.json) defines the format; do not commit
completed reports, raw device logs, account identifiers, or device serials.

An APK's checks mean installation, a clean cold start, and a clean exit. A
module's checks mean installation, a successful boot, and clean disablement.
Report a check as `pass` only when an authorized tester observed the outcome on
the indicated artifact bytes. The verifier is deliberately narrower than a
device harness: it does not reproduce these checks or authenticate the tester.

The ordinary release verifier leaves missing or false `device_tested` markers
alone. For a true marker it requires a report, a separately known commit, and
all checks passing. For a non-root claim the report must cover the normal APK;
for a rooted claim it must cover both its APK and standalone module ZIP. The
commit in the report and in each claiming receipt must match the trusted commit,
and each report digest must match the actual file. A report supplied for a
bundle with no true claim is rejected so it cannot be mistaken for a verified claim.

```sh
python -B tools/verify_release.py ./downloads --tag "$RELEASE_TAG" \
  --device-smoke-report ./trusted-qa/device-smoke-report.json \
  --expected-source-commit "$TRUSTED_RELEASE_COMMIT"
```

No report is generated or discovered automatically, and no workflow step runs
a device test. Existing CI can still verify ordinary untested bundles as before.

The pinned workflow calls the verifier before artifact upload with `dist/release`
and after artifact download with `release`. Neither invocation has a trusted
report or expected-commit argument; the artifact allowlist carries no smoke
report. Both therefore reject `device_tested: true`. A future workflow that
advertises device testing needs a trusted QA handoff for these exact signed
bytes and must pass the report and expected commit explicitly at every gate.
Do not commit a report for a build of that same Git commit or transfer it in
the same untrusted download as the artifacts.
