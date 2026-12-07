import hashlib
import json
from pathlib import Path
from contextlib import redirect_stderr, redirect_stdout
from io import StringIO
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import warnings
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'tools'))
import verify_consumer_release as verifier
import verify_release as receipt_verifier


class VerifyConsumerReleaseTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)

    def archive(self, filename, *entries):
        with zipfile.ZipFile(self.root / filename, 'w') as zf:
            for path, value in entries:
                zf.writestr(path, value)
        return self.root / filename

    def bundle(self):
        game, installer, module = verifier.ARTIFACTS
        self.archive(module, ('module.prop', 'id=pgrazor\nversion=fixture'))
        self.archive(game, ('AndroidManifest.xml', b'fixture'),
                     ('assets/pgrazor/mode.json', '{"pgrazorVersion":"fixture"}'))
        self.archive(installer, ('AndroidManifest.xml', b'fixture'),
                     ('assets/module.zip', (self.root / module).read_bytes()))
        return tuple(self.root / name for name in verifier.ARTIFACTS)

    def verify(self):
        verifier.verify(self.root, 'a' * 64, 'a' * 64, 'b' * 40, 'refs/heads/main')

    def test_valid_bundle_needs_no_receipts_and_attests_every_file(self):
        # Exercise a different spelling of the same directory on every host.
        alias = self.root / 'alias'
        alias.mkdir()
        self.root = alias / '..'
        self.bundle()
        signature = 'Signer #1 certificate SHA-256 digest: ' + 'a' * 64
        with patch.object(verifier.subprocess, 'run',
                          side_effect=[subprocess.CompletedProcess([], 0, signature)] * 5) as run:
            self.verify()
        commands = [c.args[0] for c in run.call_args_list]
        self.assertEqual(['apksigner', 'apksigner', 'gh', 'gh', 'gh'], [c[0] for c in commands])
        for name, cmd in zip(verifier.ARTIFACTS, commands[2:]):
            self.assertTrue(Path(cmd[3]).samefile(self.root / name), cmd[3])
            self.assertIn(verifier.WORKFLOW, cmd)
            self.assertIn('b' * 40, cmd)
            self.assertIn('refs/heads/main', cmd)

    def test_missing_published_module_fails_before_signatures(self):
        _, _, module = self.bundle()
        module.unlink()
        with patch.object(verifier.subprocess, 'run') as run:
            with self.assertRaisesRegex(ValueError, 'expected a regular local release file'):
                self.verify()
            run.assert_not_called()

    def test_missing_embedded_module_fails_before_signatures(self):
        _, installer, _ = self.bundle()
        self.archive(installer.name, ('AndroidManifest.xml', b'fixture'))
        with patch.object(verifier.subprocess, 'run') as run:
            with self.assertRaisesRegex(ValueError, 'expected exactly one embedded module'):
                self.verify()
            run.assert_not_called()

    def test_distinct_valid_module_content_fails_embedded_hash_check(self):
        _, _, module = self.bundle()
        self.archive(module.name, ('module.prop', 'id=different'))
        with patch.object(verifier.subprocess, 'run') as run:
            with self.assertRaisesRegex(ValueError, 'embedded module differs'):
                self.verify()
            run.assert_not_called()

    def test_truncated_module_rejected(self):
        _, _, module = self.bundle()
        module.write_bytes(module.read_bytes()[:-22])  # remove ZIP end-of-directory record
        with patch.object(verifier.subprocess, 'run') as run:
            with self.assertRaises(zipfile.BadZipFile):
                self.verify()
            run.assert_not_called()

    def test_receipt_disagreement_is_not_consumer_verifier_input(self):
        files = self.bundle()
        hashes = [hashlib.sha256(path.read_bytes()).hexdigest() for path in files]
        (self.root / 'SHA256SUMS.txt').write_text(''.join(
            f'{sha}  {path.name}\n' for sha, path in zip(hashes, files)), encoding='utf-8')
        normal = self.root / 'build-info.json'
        normal_receipt = dict(apk_sha256=hashes[0], game_version='fixture', game_version_code=1)
        normal.write_text(json.dumps(normal_receipt), encoding='utf-8')
        (self.root / 'root-build-info.json').write_text(json.dumps(dict(
            installer_sha256=hashes[1], module_sha256=hashes[2], version='fixture',
            target=dict(versionName='fixture', versionCode=1))), encoding='utf-8')
        receipt_verifier.verify(self.root, 'fixture')
        normal_receipt['apk_sha256'] = '0' * 64
        normal.write_text(json.dumps(normal_receipt), encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'Build receipts do not match'):
            receipt_verifier.verify(self.root, 'fixture')
        result = subprocess.CompletedProcess(
            [], 0, 'Signer #1 certificate SHA-256 digest: ' + 'a' * 64)
        with patch.object(verifier.subprocess, 'run', return_value=result):
            self.verify()

    def test_pin_manifest_supplies_both_fingerprints_and_source(self):
        folder = self.root / 'downloads'
        folder.mkdir()
        pin = self.root / 'trusted-pin.json'
        pin.write_text(json.dumps(dict(schema_version=1, apk_cert_sha256='a' * 64,
                                       installer_cert_sha256='b' * 64, source_commit='c' * 40,
                                       source_ref='refs/tags/fixture')), encoding='utf-8')
        with patch.object(verifier, 'verify') as verify, redirect_stdout(StringIO()):
            self.assertEqual(verifier.main([str(folder), '--pin', str(pin)]), 0)
        verify.assert_called_once_with(folder, 'a' * 64, 'b' * 64, 'c' * 40, 'refs/tags/fixture')

    def test_pin_rejects_duplicate_missing_and_malformed_keys(self):
        folder = self.root / 'downloads'
        folder.mkdir()
        pin = self.root / 'trusted-pin.json'
        base = dict(schema_version=1, apk_cert_sha256='a' * 64, installer_cert_sha256='b' * 64,
                    source_commit='c' * 40, source_ref='refs/tags/fixture')
        bad_cases = (
            ('{"source_commit":"x","source_commit":"y"}', 'duplicate JSON key'),
            (json.dumps({k: v for k, v in base.items() if k != 'installer_cert_sha256'}), 'four trust fields'),
            (json.dumps(dict(base, source_commit='main')), '40 hexadecimal'),
            (json.dumps(dict(base, installer_cert_sha256='short')), '64 hexadecimal'),
        )
        for contents, error in bad_cases:
            with self.subTest(error=error):
                pin.write_text(contents, encoding='utf-8')
                with self.assertRaisesRegex(ValueError, error):
                    verifier.read_pin(pin, folder)

    def test_excessive_pin_nesting_fails_cleanly_before_external_tools(self):
        folder = self.root / 'downloads'
        folder.mkdir()
        pin = self.root / 'trusted-pin.json'
        pin.write_text('{"schema_version":' + '[' * 2000 + '1' + ']' * 2000 + '}',
                       encoding='utf-8')
        with patch.object(verifier, 'verify') as verify, redirect_stderr(StringIO()) as error:
            self.assertEqual(verifier.main([str(folder), '--pin', str(pin)]), 1)
        verify.assert_not_called()
        self.assertIn('JSON nesting is too deep', error.getvalue())
        self.assertNotIn('Traceback', error.getvalue())

    def test_pin_nesting_limit_ignores_json_escaped_text(self):
        pin = self.root / 'trusted-pin.json'
        reference = 'refs/tags/fixture' + '\"' + '[' * 40
        data = dict(schema_version=1, apk_cert_sha256='a' * 64,
                    installer_cert_sha256='b' * 64, source_commit='c' * 40,
                    source_ref=reference)
        pin.write_text(json.dumps(data), encoding='utf-8')
        self.assertEqual(verifier.read_pin(pin, self.root / 'downloads')[3], reference)

    def test_pin_rejects_same_download_folder_and_mixed_inputs(self):
        pin = self.root / 'untrusted-pin.json'
        pin.write_text('{}', encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'outside the artifact download folder'):
            verifier.read_pin(pin, self.root)
        with redirect_stderr(StringIO()) as error, self.assertRaises(SystemExit):
            verifier.main([str(self.root), '--pin', str(pin), '--source-commit', 'c' * 40])
        self.assertIn('cannot be mixed', error.getvalue())

    def test_deliberate_packaging_faults(self):
        for bad in ('../escaped', '/absolute', 'a/../escaped', 'a//b', 'a\\b', 'C:/bad'):
            with self.subTest(bad=bad):
                zf = self.root / 'z.zip'
                with zipfile.ZipFile(zf, 'w') as archive:
                    archive.writestr('module.prop', 'ok')
                    # Set the stored name after construction; ZipInfo normalizes
                    # backslashes on Windows when initialized from a string.
                    entry = zipfile.ZipInfo()
                    entry.filename = bad
                    archive.writestr(entry, 'bad')
                with zipfile.ZipFile(zf) as archive:
                    self.assertEqual(archive.infolist()[-1].orig_filename, bad)
                with self.assertRaisesRegex(ValueError, 'unsafe'):
                    verifier.inspect_zip(zf, 'module.prop')
        with warnings.catch_warnings():
            warnings.simplefilter('ignore', UserWarning)
            zf = self.archive('z.zip', ('module.prop', 'old'), ('module.prop', 'new'))
        with self.assertRaisesRegex(ValueError, 'duplicate'):
            verifier.inspect_zip(zf, 'module.prop')

    def test_corrupted_payload_fails_crc(self):
        marker = b'unique byte payload in stored test fixture'
        zf = self.archive('z.zip', ('module.prop', marker))
        zf.write_bytes(zf.read_bytes().replace(marker, b'x' * len(marker), 1))
        with self.assertRaisesRegex(ValueError, 'CRC'):
            verifier.inspect_zip(zf, 'module.prop')

    def test_missing_android_manifest_fails_before_external_tools(self):
        bad = self.archive('bad.apk', ('README', 'not an APK'))
        with self.assertRaisesRegex(ValueError, 'missing AndroidManifest.xml'):
            verifier.inspect_zip(bad, 'AndroidManifest.xml')

    def test_wrong_apk_signer_fails(self):
        report = 'Signer #1 certificate SHA-256 digest: ' + 'a' * 64
        with patch.object(verifier.subprocess, 'run',
                          return_value=subprocess.CompletedProcess([], 0, report)):
            with self.assertRaisesRegex(ValueError, 'signer fingerprint'):
                verifier.verify_apk_signature(self.root / 'test.apk', 'b' * 64)

    def test_process_rejection_cannot_be_ignored(self):
        error = subprocess.CalledProcessError(1, ['gh'], stderr='no matching attestation')
        with patch.object(verifier.subprocess, 'run', side_effect=error):
            with self.assertRaisesRegex(ValueError, 'no matching attestation'):
                verifier.verify_provenance(self.root / 'test.zip', 'b' * 40, 'refs/heads/main')

    def test_missing_certificate_fails_closed(self):
        with patch.object(verifier.subprocess, 'run',
                          return_value=subprocess.CompletedProcess([], 0, '')):
            with self.assertRaisesRegex(ValueError, 'signer fingerprint'):
                verifier.verify_apk_signature(self.root / 'test.apk', 'b' * 64)


if __name__ == '__main__':
    unittest.main()
