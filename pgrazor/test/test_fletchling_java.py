"""Run the nesting-pool and Fletchling clients against Android's org.json, offline.

Uses the installed SDK sources; only Android annotation imports/annotations are
removed in a temporary copy so the same JSON implementation runs on the JVM. A
tiny SharedPreferences shell stands in for the framework type; no credentials,
captured data, or network requests are used.
"""
import os
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

from test_control_java import java_tools

ROOT = Path(__file__).resolve().parents[1]
FIXTURES = ROOT / 'test' / 'fixtures'
SHARED_PREFERENCES = '''package android.content;
public interface SharedPreferences {
    String getString(String key, String defValue);
    Editor edit();
    interface Editor {
        Editor putString(String key, String value);
        void apply();
    }
}
'''


class FletchlingJavaTests(unittest.TestCase):
    def test_nesting_pool_and_fletchling(self):
        sdk = Path(os.environ.get('ANDROID_HOME', str(Path(os.environ.get('LOCALAPPDATA', str(Path.home()))) / 'Android/Sdk')))
        candidates = sorted((sdk / 'sources').glob('android-*/org/json'), reverse=True)
        if not candidates:
            self.skipTest('Install Android SDK sources to run the Android JSON parser on the JVM')
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-nests-test-') as directory:
            work = Path(directory)
            sources = []
            for original in candidates[0].glob('*.java'):
                text = original.read_text(encoding='utf-8')
                text = re.sub(r'^import (?:static )?(?:android\.|libcore\.).*;\s*$', '', text, flags=re.M)
                text = re.sub(r'@(?:UnsupportedAppUsage|SystemApi|NonNull|Nullable)(?:\([^)]*\))?\s*', '', text)
                target = work / original.name
                target.write_text(text, encoding='utf-8')
                sources.append(target)
            preferences = work / 'android' / 'content' / 'SharedPreferences.java'
            preferences.parent.mkdir(parents=True, exist_ok=True)
            preferences.write_text(SHARED_PREFERENCES, encoding='utf-8')
            sources += [
                preferences,
                ROOT / 'src/dev/pgrazor/PogoApiNesting.java',
                ROOT / 'src/dev/pgrazor/FletchlingClient.java',
                ROOT / 'test/PogoApiNestingTest.java',
                ROOT / 'test/FletchlingClientTest.java',
            ]
            result = subprocess.run(
                [str(compiler), '-encoding', 'UTF-8', '-d', str(work), *map(str, sources)],
                capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            for main, fixture in [
                ('dev.pgrazor.PogoApiNestingTest', FIXTURES / 'nesting_pokemon.json'),
                ('dev.pgrazor.FletchlingClientTest', FIXTURES / 'fletchling_nests.json'),
            ]:
                result = subprocess.run(
                    [str(runtime), '-cp', str(work), main, str(fixture)],
                    capture_output=True, text=True, timeout=30)
                self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == '__main__':
    unittest.main()
