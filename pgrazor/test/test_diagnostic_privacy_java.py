"""Verify the Java diagnostic formatter does not copy sensitive detail."""
from pathlib import Path
import re
import subprocess
import tempfile
import unittest
from test_control_java import java_tools

ROOT = Path(__file__).resolve().parents[1]


class DiagnosticPrivacyTests(unittest.TestCase):
    def test_source_formatter(self):
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-log-privacy-test-') as directory:
            result = subprocess.run(
                [str(compiler), '-encoding', 'UTF-8', '-d', directory,
                 str(ROOT/'src/dev/pgrazor/DiagnosticPrivacy.java'),
                 str(ROOT/'test/DiagnosticPrivacyTest.java')],
                capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            result = subprocess.run([str(runtime), '-cp', directory, 'dev.pgrazor.DiagnosticPrivacyTest'],
                                    capture_output=True, text=True, timeout=15)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


    def test_literal_source_category_coverage(self):
        source = ROOT/'src/dev/pgrazor'
        control = (source/'Control.java').read_text(encoding='utf-8')
        policy = (source/'DiagnosticPrivacy.java').read_text(encoding='utf-8')
        cases = re.compile(r'case "([a-z0-9-]+)"')
        rotation = control.split('private static boolean retainLogContext', 1)[1].split('private static String eggLogContextKey', 1)[0]
        info = set(cases.findall(rotation + policy.split('private static boolean known', 1)[1]))
        debug = set(cases.findall(policy.split('static String debug', 1)[1].split('private static String exportSize', 1)[0]))
        # Intentionally independent disclosure review: categories can move out of the
        # fail-closed bucket only after the names and the projection are reviewed here.
        reviewed_info = {
            # Session/rotation markers: name only, never the associated payload.
            'account-command', 'account-native-gate', 'account-state', 'account-storage',
            'account-support', 'bootstrap', 'compiled-gameplay-armed', 'native-bootstrap-pending',
            'native-bootstrap-ready', 'native-bootstrap-unavailable', 'native-process-abi',
            'native-runtime-health', 'native-runtime-start', 'native-scheduler-pending',
            'native-scheduler-ready', 'native-scheduler-unavailable', 'native-transport-error',
            'rooted-native-state', 'runtime-gates', 'session-environment', 'session-root', 'session-start',
            # Storage, export, and application diagnostic categories.
            'export-start', 'export-complete', 'export-error', 'log-recovery', 'log-recovery-error',
            'settings-durability-unconfirmed', 'settings-save-error', 'cutscene-skip',
            'quick-ball-setting', 'quick-ball-toast', 'quick-summary-setting',
            'vgp-cooldown-guard', 'vgp-enabled',
        }
        reviewed_debug = {
            'export-start', 'export-complete', 'export-error', 'quick-ball-toast',
            'settings-save-error', 'settings-durability-unconfirmed',
        }
        self.assertEqual(info, reviewed_info, 'INFO disclosure allowlist changed without review')
        self.assertEqual(debug, reviewed_debug, 'DEBUG projections changed without review')
        self.assertLessEqual(debug, info, 'DEBUG categories must also be explicitly allowed at INFO')

        # Audit literal Java event categories separately from dynamic and native event inputs, which
        # still take the fail-closed marker. The baseline inventory requires review when emitters change.
        categories = set(re.findall(r'(?<![\w.])(?:Control\.)?event\s*\(\s*"([a-z0-9-]+)"',
                                    control))
        for file in source.rglob('*.java'):
            categories.update(re.findall(r'\bControl\.event\s*\(\s*"([a-z0-9-]+)"',
                                          file.read_text(encoding='utf-8')))
        self.assertLessEqual(debug, categories, 'DEBUG policy references an unobserved Java emitter')
        marker = set(cases.findall(policy.split('private static boolean markerOnly', 1)[1]
                                  .split('private static boolean known', 1)[0]))
        self.assertFalse(marker & info, 'A marker-only category must never disclose its name')
        self.assertEqual(categories - info, marker, 'Every literal Java event must be reviewed')
        self.assertIn('export-error', categories)
