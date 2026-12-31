"""Daily Zygarde Cell confirmations: goal, day separation, codec, retention."""
from pathlib import Path
import subprocess
import tempfile
import unittest
from test_control_java import java_tools

ROOT = Path(__file__).resolve().parents[1]

class DailyCellsJavaTests(unittest.TestCase):
    def test_daily_cells(self):
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-daily-cells-') as work:
            sources = [ROOT / 'src/dev/pgrazor/DailyCells.java',
                       ROOT / 'test/DailyCellsTest.java']
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', work, *map(str, sources)], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            result = subprocess.run([str(runtime), '-cp', work, 'dev.pgrazor.DailyCellsTest'], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_cell_confirmation_reachable_during_active_route_run(self):
        dialog = (ROOT / 'src/dev/pgrazor/GameRoutesDialog.java').read_text(encoding='utf-8')
        details = (ROOT / 'src/dev/pgrazor/GameRoutesDetailsDialog.java').read_text(encoding='utf-8')
        guide = (ROOT.parent / 'website/src/featureGuides.js').read_text(encoding='utf-8')
        self.assertIn('if (Control.gameRoutesRunning()) return GameRoutesDetailsDialog.show(activity);', dialog)
        self.assertIn('"I collected a Zygarde Cell"', details)
        self.assertIn('DailyCellsStore.confirmCell()', details)
        self.assertIn('DailyCellsStore.todayLine()', details)
        self.assertIn('while a Route run is active', guide)
