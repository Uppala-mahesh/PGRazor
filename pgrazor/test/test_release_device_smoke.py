"""Synthetic ZIPs only; these tests make no claim of device execution."""
import hashlib
import json
from pathlib import Path
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'tools'))
import verify_release


APP, ROOT_APK, MODULE = verify_release.DOWNLOADS
COMMIT = '1' * 40
TAG = 'fixture'
APK_PASS = dict(install='pass', cold_start='pass', clean_exit='pass')
ZIP_PASS = dict(install='pass', boot='pass', clean_disable='pass')


class ReleaseSmokeEvidenceTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        base = Path(temp.name)
        self.folder = base / 'downloads'
        self.folder.mkdir()
        self.report_path = base / 'device-smoke-report.json'
        self.archive(APP, [('assets/pgrazor/mode.json', json.dumps({'pgrazorVersion': TAG}))])
        self.archive(MODULE, [('module.prop', f'id=pgrazor\nversion={TAG}')])
        self.archive(ROOT_APK, [('assets/module.zip', (self.folder / MODULE).read_bytes())])
        self.actual = {name: hashlib.sha256((self.folder / name).read_bytes()).hexdigest()
                       for name in verify_release.DOWNLOADS}
        (self.folder / 'SHA256SUMS.txt').write_text(''.join(
            f'{sha}  {name}\n' for name, sha in self.actual.items()), encoding='utf-8')
        self.app = dict(apk_sha256=self.actual[APP], game_version='fixture', game_version_code=1,
                        source_commit=COMMIT, device_tested=True)
        self.root = dict(installer_sha256=self.actual[ROOT_APK], module_sha256=self.actual[MODULE],
                         version=TAG, target=dict(versionName='fixture', versionCode=1))
        self.report = dict(schema_version=1, source_commit=COMMIT, artifacts={
            APP: dict(sha256=self.actual[APP], checks=dict(APK_PASS)),
        })

    def archive(self, name, rows):
        with zipfile.ZipFile(self.folder / name, 'w') as archive:
            for filename, content in rows:
                archive.writestr(filename, content)

    def write_input(self):
        for name, data in (('build-info.json', self.app), ('root-build-info.json', self.root)):
            (self.folder / name).write_text(json.dumps(data), encoding='utf-8')
        self.report_path.write_text(json.dumps(self.report), encoding='utf-8')

    def verify(self):
        self.write_input()
        return verify_release.verify(self.folder, TAG, device_smoke_report=self.report_path,
                                     expected_source_commit=COMMIT)

    def test_true_claim_fails_without_explicit_evidence_but_false_claim_still_works(self):
        self.write_input()
        with self.assertRaisesRegex(ValueError, 'requires --device-smoke-report'):
            verify_release.verify(self.folder, TAG)
        self.app['device_tested'] = False
        self.write_input()
        self.assertEqual(verify_release.verify(self.folder, TAG), self.actual)

    def test_true_claim_needs_explicit_source_and_separate_smoke_file(self):
        self.write_input()
        with self.assertRaisesRegex(ValueError, 'requires --device-smoke-report'):
            verify_release.verify(self.folder, TAG, device_smoke_report=self.report_path)
        self.report_path = self.folder / self.report_path.name
        with self.assertRaisesRegex(ValueError, 'supplied separately'):
            self.verify()

    def test_matching_apk_report_is_accepted(self):
        self.assertEqual(self.verify(), self.actual)

    def test_wrong_artifact_hash_is_rejected(self):
        self.report['artifacts'][APP]['sha256'] = 'a' * 64
        with self.assertRaisesRegex(ValueError, 'artifact SHA-256 mismatch'):
            self.verify()

    def test_wrong_source_is_rejected_from_report_or_receipt(self):
        self.report['source_commit'] = 'c' * 40
        with self.assertRaisesRegex(ValueError, 'report source commit'):
            self.verify()
        self.report['source_commit'] = COMMIT
        self.app['source_commit'] = 'c' * 40
        with self.assertRaisesRegex(ValueError, 'receipt source commit'):
            self.verify()

    def test_failed_or_missing_pass_criteria_fail(self):
        record = self.report['artifacts'][APP]
        record['checks']['cold_start'] = 'fail'
        with self.assertRaisesRegex(ValueError, 'checks did not all pass'):
            self.verify()
        del record['checks']['cold_start']
        with self.assertRaisesRegex(ValueError, 'checks did not all pass'):
            self.verify()

    def test_claim_must_be_boolean_and_root_claim_requires_both_artifacts(self):
        self.app['device_tested'] = 'true'
        with self.assertRaisesRegex(ValueError, 'must be a JSON boolean'):
            self.verify()
        self.app['device_tested'] = True
        self.root.update(device_tested=True, source_commit=COMMIT)
        self.report['artifacts'][ROOT_APK] = dict(sha256=self.actual[ROOT_APK], checks=dict(APK_PASS))
        with self.assertRaisesRegex(ValueError, 'exactly the artifacts'):
            self.verify()
        self.report['artifacts'][MODULE] = dict(sha256=self.actual[MODULE], checks=dict(ZIP_PASS))
        self.assertEqual(self.verify(), self.actual)


if __name__ == '__main__':
    unittest.main()
