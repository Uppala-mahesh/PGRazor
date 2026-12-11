"""Exercise the opt-in custom feed client on the JVM (URL validation, parsing, download)."""
import os
import re
import subprocess
import tempfile
import unittest
from pathlib import Path
from test_control_java import java_tools

ROOT = Path(__file__).resolve().parents[1]

CONTEXT_STUB = """package android.content;
public abstract class Context {
    public static final int MODE_PRIVATE = 0;
    public abstract SharedPreferences getSharedPreferences(String name, int mode);
    public abstract Context getApplicationContext();
}
"""

PREFS_STUB = """package android.content;
public interface SharedPreferences {
    String getString(String key, String defValue);
    Editor edit();
    interface Editor {
        Editor putString(String key, String value);
        void apply();
    }
}
"""


class CustomFeedJavaTests(unittest.TestCase):
    def test_client(self):
        compiler, runtime = java_tools()
        sdk = Path(os.environ.get('ANDROID_HOME', str(Path(os.environ['LOCALAPPDATA']) / 'Android/Sdk')))
        json_sources = sorted((sdk / 'sources').glob('android-*/org/json'), reverse=True)
        if not json_sources:
            self.skipTest('Android SDK JSON sources unavailable')
        with tempfile.TemporaryDirectory(prefix="pgrazor-custom-feed-") as work:
            work = Path(work)
            sources = [
                ROOT / "src/dev/pgrazor/CustomFeedClient.java",
                ROOT / "src/dev/pgrazor/NearbyData.java",
                ROOT / "src/dev/pgrazor/NearbyProvider.java",
                ROOT / "src/dev/pgrazor/NearbyItem.java",
                ROOT / "test/CustomFeedClientTest.java",
            ]
            for original in json_sources[0].glob('*.java'):
                text = original.read_text(encoding='utf-8')
                text = re.sub(r'^import (?:static )?(?:android\.|libcore\.).*;\s*$', '', text, flags=re.M)
                text = re.sub(r'@(?:UnsupportedAppUsage|SystemApi|NonNull|Nullable)(?:\([^)]*\))?\s*', '', text)
                target = work / original.name
                target.write_text(text, encoding='utf-8')
                sources.append(target)
            android_dir = work / "android/content"
            android_dir.mkdir(parents=True)
            (android_dir / "Context.java").write_text(CONTEXT_STUB, encoding='utf-8')
            (android_dir / "SharedPreferences.java").write_text(PREFS_STUB, encoding='utf-8')
            sources += [android_dir / "Context.java", android_dir / "SharedPreferences.java"]
            classes = work / 'classes'
            result = subprocess.run([str(compiler), "-encoding", "UTF-8", "-d", str(classes),
                                     *map(str, sources)], capture_output=True, text=True, timeout=60)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            result = subprocess.run([str(runtime), "-cp", str(classes), "dev.pgrazor.CustomFeedClientTest"],
                                    capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertIn("PASS: CustomFeed", result.stdout + result.stderr)


if __name__ == "__main__":
    unittest.main()
