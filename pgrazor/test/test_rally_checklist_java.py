"""Test local checklist validation and round trips without Android or game data."""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


class RallyChecklistTests(unittest.TestCase):
    def test_checklist_backup(self):
        root = Path(__file__).resolve().parents[1]
        java = shutil.which('java')
        if not java:
            self.skipTest('Java 17+ required')
        javac = shutil.which('javac')
        compiler = [javac] if javac else [java, '-m', 'jdk.compiler/com.sun.tools.javac.Main']
        with tempfile.TemporaryDirectory() as out:
            result = subprocess.run(compiler + ['-encoding', 'UTF-8', '-d', out,
                str(root / 'src/dev/pgrazor/RallyChecklist.java'),
                str(root / 'test/RallyChecklistTest.java')], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            result = subprocess.run([java, '-cp', out, 'dev.pgrazor.RallyChecklistTest'],
                capture_output=True, text=True, timeout=15)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
