"""Pure Java rule for leasing map POIs before starting and retrying defender reads."""
from pathlib import Path
import subprocess
import tempfile
import unittest
from test_control_java import java_tools

ROOT = Path(__file__).resolve().parents[1]
STUBS = {
    'android/os/SystemClock.java': 'package android.os; public class SystemClock {public static long now; public static long elapsedRealtime(){return now;}}',
    'dev/pgrazor/Control.java': '''package dev.pgrazor;
public class Control {
 public static boolean live=true;
 public static String snapshot="";
 public static long snapshotAt,leaseAt;
 public static int leases;
 public static void leaseMapPoi(){leases++;leaseAt=android.os.SystemClock.now;}
 public static boolean mapPoiAllowed(){return live&&leaseAt!=0&&android.os.SystemClock.now-leaseAt<4000;}
 public static String mapPoiSnapshot(){return android.os.SystemClock.now-snapshotAt<10000?snapshot:"";}
}''',
}


class DefenderRefreshJavaTests(unittest.TestCase):
    def test_refresh(self):
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-defender-refresh-') as directory:
            work = Path(directory)
            sources = []
            for relative, text in STUBS.items():
                path = work / relative
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text, encoding='utf-8')
                sources.append(path)
            sources += [ROOT / 'src/dev/pgrazor/DefenderRefresh.java', ROOT / 'test/DefenderRefreshTest.java']
            compiled = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', str(work), *map(str, sources)],
                                      capture_output=True, text=True, timeout=30)
            self.assertEqual(compiled.returncode, 0, compiled.stdout + compiled.stderr)
            tested = subprocess.run([str(runtime), '-ea', '-cp', str(work), 'dev.pgrazor.DefenderRefreshTest'],
                                    capture_output=True, text=True, timeout=30)
            self.assertEqual(tested.returncode, 0, tested.stdout + tested.stderr)
            self.assertIn('PASS DefenderRefresh:', tested.stdout)


if __name__ == '__main__':
    unittest.main()
