"""Run the manual ledger against a pure JVM with no Android, game, or network."""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


class DefenderCoinLedgerJavaTests(unittest.TestCase):
    def test_dialog_uses_recorded_payouts_only(self):
        dialog = (ROOT / 'src/dev/pgrazor/DefenderCoinLedgerDialog.java').read_text(encoding='utf-8')
        for obsolete in ('ledger.summary(', 'row.estimateAt(', 'row.ripeAt(', 'row.state(',
                         'resetToday(', 'Copy estimate', 'Clear today’s estimate'):
            with self.subTest(obsolete=obsolete):
                self.assertNotIn(obsolete, dialog)
        for recorded in ('ledger.reportedToday(', 'ledger.payoutsToday(', 'row.payout()',
                         'Record return', 'Show returned defenders'):
            with self.subTest(recorded=recorded):
                self.assertIn(recorded, dialog)

    def test_manual_ledger(self):
        java = shutil.which('java')
        if not java:
            self.skipTest('Java 17+ required')
        javac = shutil.which('javac')
        compiler = [javac] if javac else [java, '-m', 'jdk.compiler/com.sun.tools.javac.Main']
        with tempfile.TemporaryDirectory() as out:
            run = subprocess.run(compiler + ['-encoding', 'UTF-8', '-d', out,
                str(ROOT / 'src/dev/pgrazor/DefenderCoinLedger.java'),
                str(ROOT / 'test/DefenderCoinLedgerTest.java')], capture_output=True, text=True)
            self.assertEqual(run.returncode, 0, run.stdout + run.stderr)
            run = subprocess.run([java, '-cp', out, 'dev.pgrazor.DefenderCoinLedgerTest'],
                                 capture_output=True, text=True)
            self.assertEqual(run.returncode, 0, run.stdout + run.stderr)
            self.assertIn('PASS: estimate, cap, midnight', run.stdout)
