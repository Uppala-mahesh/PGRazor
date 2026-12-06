# Verify release downloads

This optional consumer check does not read build receipts or the downloaded checksum
file. Verify before using any download. Obtain the expected APK certificate SHA-256
fingerprints and release source commit/ref from a trusted, independent channel; do
not copy them from the APKs or a sibling file in the same download. Pin the
APK and installer certificates separately. If maintaining a pin from an older
copy, use `apksigner verify --print-certs` only on a copy you already
independently authenticated, not on an older download as a substitute for that
authentication. Certificate rotation requires independently authenticating and
updating the relevant pin. This project-side check supplies no default pin.

With Python 3.11+, Android SDK Build Tools' `apksigner`, and a current authenticated
GitHub CLI on PATH, run:

```sh
python tools/verify_consumer_release.py ./downloads \
  --apk-cert-sha256 "$TRUSTED_APK_CERT_SHA256" \
  --installer-cert-sha256 "$TRUSTED_INSTALLER_CERT_SHA256" \
  --source-commit "$TRUSTED_RELEASE_COMMIT" \
  --source-ref "$TRUSTED_WORKFLOW_SOURCE_REF"
```

Instead of four flags, provide an independently authenticated local JSON manifest:

```sh
python tools/verify_consumer_release.py ./downloads --pin ./trusted/release-pin.json
```

Keep this file outside the downloads directory. Schema version 1 has exactly
`schema_version` (integer 1), `apk_cert_sha256` and `installer_cert_sha256`
(64 hex characters each), `source_commit` (40 hex characters), and
`source_ref` (fully qualified Git ref). The verifier parses and enforces these
pins; it does not fetch the announcement, authenticate the file itself, or
bootstrap trust from data bundled with the artifacts. Do not mix `--pin` with
the explicit flags. Verification JSON files are limited to 64 KiB and 32 nested
objects or arrays; brackets inside strings do not count.

Use the source ref actually recorded by the build workflow (it can be
`refs/heads/main` for a manual dispatch), not necessarily the resulting release tag.
The source commit is always pinned to the full SHA supplied, never resolved from
the ref. APK signatures are verified with Android's SDK, and Sigstore provenance
must match both the pinned commit/ref and the named release workflow on a
GitHub-hosted runner. Each file is checked separately. A missing attestation,
wrong signing identity, malformed archive, or mismatched module results in failure.

Older releases may lack attestations compatible with this check. This verifier
does not generate them, accept a receipt as a fallback, or claim a legacy download
is compromised just because it rejects it. The verifier does not touch workflow
permissions or publish anything. Roll back by removing this optional tool, its
docs, and its unit tests; the existing release path is unchanged.

The existing **Source checks / check** job discovers the benign fixture tests:

```sh
python -B -m unittest discover -s pgrazor/test -p test_release_consumer.py
```

The fixtures cover missing or truncated modules, unsafe and duplicate entries,
corrupt CRC, differing embedded and standalone ZIP contents, and mismatched APK
certificates. An altered build receipt fails the original receipt verifier but
does not alter the independent consumer verdict. External verification commands
are mocked; no release signing key, remote attestation, or game binary is needed.
