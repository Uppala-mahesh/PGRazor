"""Exercise the real ordered settings writer without Android or a device."""
from pathlib import Path
import subprocess
import tempfile
import unittest
from test_control_java import STUBS, java_tools

ROOT = Path(__file__).resolve().parents[1]


class SettingsWriterTests(unittest.TestCase):
    def test_ordered_snapshots(self):
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-settings-test-') as directory:
            os_stubs = []
            for name, source in STUBS.items():
                if name.startswith('android/system/'):
                    stub = Path(directory, name)
                    stub.parent.mkdir(parents=True, exist_ok=True)
                    stub.write_text(source, encoding='utf-8')
                    os_stubs.append(str(stub))
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', directory,
                                     str(ROOT/'src/dev/pgrazor/SettingsWriter.java'),
                                     str(ROOT/'test/SettingsWriterTest.java'),
                                     str(ROOT/'test/SettingsAtomicRecoveryTest.java'),
                                     str(ROOT/'src/dev/pgrazor/SettingsDirectory.java'),
                                     str(ROOT/'test/SettingsDirectoryTest.java'), *os_stubs], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            result = subprocess.run([str(runtime), '-cp', directory, 'dev.pgrazor.SettingsWriterTest'],
                                    capture_output=True, text=True, timeout=15)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            for fault in ('sync', 'rename'):
                result = subprocess.run([str(runtime), '-cp', directory,
                                         'dev.pgrazor.SettingsAtomicRecoveryTest', fault],
                                        capture_output=True, text=True, timeout=15)
                self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            result = subprocess.run([str(runtime), '-cp', directory, 'dev.pgrazor.SettingsDirectoryTest'],
                                    capture_output=True, text=True, timeout=15)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
