"""Inline KML/GeoJSON fixtures for the event-map importer on a plain JVM.

StampRallyImport, FavoritesImport and the store model are pure Java: no Android types, no
permissions, no captured data and no network. The KML fixture exercises the shared FavoritesImport
placemark reader (including a MultiGeometry) and the GeoJSON fixture covers FeatureCollection,
Feature, Point, MultiPoint and unsupported geometry.
"""
from pathlib import Path
import subprocess
import tempfile
import unittest

from test_control_java import java_tools

ROOT = Path(__file__).resolve().parents[1]


class StampRallyImportJavaTests(unittest.TestCase):
    def test_formats(self):
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-stamp-rally-import-') as directory:
            work = Path(directory)
            sources = [
                ROOT / 'src/dev/pgrazor/StampRallyImport.java',
                ROOT / 'src/dev/pgrazor/FavoritesImport.java',
                ROOT / 'src/dev/pgrazor/StampRallyData.java',
                ROOT / 'src/dev/pgrazor/GpxCodec.java',
                ROOT / 'src/dev/pgrazor/GpxRoute.java',
                ROOT / 'test/StampRallyImportTest.java',
            ]
            compiled = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', str(work), *map(str, sources)],
                                      capture_output=True, text=True, timeout=60)
            self.assertEqual(compiled.returncode, 0, compiled.stdout + compiled.stderr)
            result = subprocess.run([str(runtime), '-cp', str(work), 'dev.pgrazor.StampRallyImportTest'],
                                    capture_output=True, text=True, timeout=60)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertIn('PASS: StampRallyImport formats', result.stdout)


if __name__ == '__main__':
    unittest.main()
