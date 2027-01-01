"""Kecleon stop outcomes: offline sighting memory, per-profile store, reason summary and failed writes."""
from pathlib import Path
import subprocess
import tempfile
import unittest
from test_control_java import java_tools

ROOT = Path(__file__).resolve().parents[1]

class KecleonOutcomesJavaTests(unittest.TestCase):
    def test_outcomes_model(self):
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-kecleon-outcomes-') as work:
            sources = [ROOT / 'src/dev/pgrazor/KecleonOutcomes.java',
                       ROOT / 'test/KecleonOutcomesTest.java']
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', work, *map(str, sources)], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            result = subprocess.run([str(runtime), '-cp', work, 'dev.pgrazor.KecleonOutcomesTest'], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_reason_summary(self):
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-kecleon-reasons-') as work:
            sources = [ROOT / 'src/dev/pgrazor/KecleonReasons.java',
                       ROOT / 'test/KecleonReasonsTest.java']
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', work, *map(str, sources)], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            result = subprocess.run([str(runtime), '-cp', work, 'dev.pgrazor.KecleonReasonsTest'], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_outcome_store(self):
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-kecleon-outcome-store-') as work:
            temp = Path(work)
            stubs = {
                'android/content/SharedPreferences.java': '''package android.content;
public interface SharedPreferences {
    Editor edit(); String getString(String k, String d);
    interface Editor {Editor putString(String k, String v); Editor remove(String k); void apply(); boolean commit();}
}''',
                'android/content/Context.java': '''package android.content;
public class Context {
    public static final int MODE_PRIVATE = 0;
    public Context getApplicationContext() { return this; }
    public SharedPreferences getSharedPreferences(String n, int m) { return null; }
}''',
                'dev/pgrazor/AccountProfiles.java': '''package dev.pgrazor;
final class AccountProfiles {
    static String id = "profile-one"; static boolean tracked;
    static String currentId() { return id; }
    static void trackPreferences(android.content.SharedPreferences p) { tracked = p != null; }
}''',
            }
            sources = []
            for name, body in stubs.items():
                path = temp / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(body, encoding='utf-8')
                sources.append(path)
            sources += [ROOT / 'src/dev/pgrazor/KecleonOutcomes.java',
                        ROOT / 'src/dev/pgrazor/KecleonOutcomeStore.java',
                        ROOT / 'test/KecleonOutcomeStoreTest.java']
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', work, *map(str, sources)], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            result = subprocess.run([str(runtime), '-cp', work, 'dev.pgrazor.KecleonOutcomeStoreTest'], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

if __name__ == '__main__':
    unittest.main()
