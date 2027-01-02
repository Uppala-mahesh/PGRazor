"""Compile and run pure Collection Intelligence, goal, medal capability and stress tests."""
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

from test_control_java import java_tools
from test_collection_dialog_java import STUBS as COLLECTION_STUBS

ROOT = Path(__file__).resolve().parents[1]

EXTRA_STUBS = {
    'dev/pgrazor/PgAssets.java': r'''package dev.pgrazor;
final class PgAssets {
 static java.io.InputStream open(android.content.Context context,String name) throws java.io.IOException {
  throw new java.io.IOException("test stub has no bundled assets");
 }
}''',
}


class CollectionIntelligenceJavaTests(unittest.TestCase):
    def test_collection_intelligence_java(self):
        sdk = Path(os.environ.get('ANDROID_HOME', str(Path(os.environ.get('LOCALAPPDATA', str(Path.home()))) / 'Android/Sdk')))
        candidates = sorted((sdk / 'sources').glob('android-*/org/json'), reverse=True)
        if not candidates:
            self.skipTest('Install Android SDK sources to run the Android JSON parser on the JVM')
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-collection-intelligence-test-') as directory:
            work = Path(directory)
            sources = []
            for original in candidates[0].glob('*.java'):
                text = original.read_text(encoding='utf-8')
                text = re.sub(r'^import (?:static )?(?:android\.|libcore\.).*;\s*$', '', text, flags=re.M)
                text = re.sub(r'@(?:UnsupportedAppUsage|SystemApi|NonNull|Nullable)(?:\([^)]*\))?\s*', '', text)
                target = work / original.name
                target.write_text(text, encoding='utf-8')
                sources.append(target)
            stubs = dict(COLLECTION_STUBS)
            stubs.update(EXTRA_STUBS)
            for relative, text in stubs.items():
                source = work / relative
                source.parent.mkdir(parents=True, exist_ok=True)
                source.write_text(text, encoding='utf-8')
                sources.append(source)
            sources += [ROOT / 'src/dev/pgrazor' / (name + '.java') for name in
                        ('PokemonDump', 'Hunt', 'NearbyData', 'NearbyItem', 'NearbyMerger', 'CatchDust',
                         'PokemonTypes', 'CollectionData', 'CollectionGoals', 'MedalCatalog')]
            sources.append(ROOT / 'test/CollectionIntelligenceTest.java')
            sources.append(ROOT / 'src/dev/pgrazor/ShowcaseChanges.java')
            sources.append(ROOT / 'test/ShowcaseChangesTest.java')
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', str(work), *map(str, sources)],
                                    capture_output=True, text=True, timeout=120)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            subprocess.run([str(runtime), '-cp', str(work), 'dev.pgrazor.ShowcaseChangesTest'],
                           check=True, timeout=30)
            result = subprocess.run([str(runtime), '-cp', str(work), 'dev.pgrazor.CollectionIntelligenceTest',
                                     str(ROOT / 'assets/collection/medals.json')],
                                    capture_output=True, text=True, timeout=120)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertIn('CollectionIntelligence tests passed', result.stdout)
            self.assertIn('50k stress passed', result.stdout)
            self.assertLess(result.stdout.index('50k stress passed'), result.stdout.index('CollectionIntelligence tests passed'))


class MedalCatalogAssetTests(unittest.TestCase):
    def setUp(self):
        self.asset = json.loads((ROOT / 'assets/collection/medals.json').read_text(encoding='utf-8'))
        self.medals = self.asset['medals']

    def test_medal_targets(self):
        types = {m['id']: m['huntSpecies'] for m in self.medals if m['metric'] == 'type_catch'}
        self.assertEqual(len(types), 18)
        for ids in types.values():
            self.assertTrue(ids and ids == sorted(set(ids)))
            self.assertTrue(all(1 <= dex <= 1025 for dex in ids))
        self.assertIn(25, types['rocker'])
        self.assertIn(1, types['gardener'])
        self.assertIn(1, types['punk-girl'])
        self.assertNotIn(37, types['kindler'])  # Alolan Vulpix is Ice

    def test_machine_readable_catalog_shape(self):
        self.assertEqual(1, self.asset['schema'])
        self.assertEqual('https://bulbapedia.bulbagarden.net/wiki/Medal_(GO)', self.asset['source'])
        self.assertEqual('2026-12-29', self.asset['fetched'])
        self.assertIn('outdated', self.asset['sourceCaveat'])
        self.assertEqual(72, len(self.medals))
        ids = [m['id'] for m in self.medals]
        self.assertEqual(len(ids), len(set(ids)), 'medal ids must be unique')
        required = ('id', 'name', 'section', 'task', 'requirement', 'tiers', 'metric', 'qualification',
                    'availableFields', 'exactProgress', 'support', 'missingDependencies', 'confidence',
                    'evidenceLevel', 'evidence', 'notes', 'source')
        for m in self.medals:
            for key in required:
                self.assertIn(key, m, f'{m.get("name")} missing {key}')
            self.assertTrue(m['id'] and re.fullmatch(r'[a-z0-9-]+', m['id']), m['id'])
            self.assertTrue(m['name'] and m['task'] and m['requirement'])
            self.assertEqual(4, len(m['tiers']), m['name'])
            for tier in m['tiers']:
                self.assertTrue(tier is None or isinstance(tier, int) and tier >= 0, (m['name'], m['tiers']))
            self.assertIn(m['support'], ('EXACT', 'PARTIAL', 'UNAVAILABLE'))
            self.assertIsInstance(m['exactProgress'], bool)
            self.assertIsInstance(m['availableFields'], list)
            self.assertIsInstance(m['missingDependencies'], list)
            self.assertTrue(m['confidence'])
            self.assertTrue(m['evidenceLevel'])
            self.assertTrue(m['evidence'])
            self.assertEqual(self.asset['source'], m['source'])
            if m['support'] == 'EXACT':
                self.assertTrue(m['exactProgress'])
                self.assertTrue(m['availableFields'])
            if m['support'] == 'PARTIAL':
                self.assertFalse(m['exactProgress'])
                self.assertTrue(m['missingDependencies'])
            if m['support'] == 'UNAVAILABLE':
                self.assertFalse(m['exactProgress'])
                self.assertTrue(m['missingDependencies'], f'{m["name"]} must state its missing dependency')

    def test_sections_and_supported_progress_are_honest(self):
        sections = {}
        for m in self.medals:
            sections.setdefault(m['section'], []).append(m)
        self.assertEqual({'Standard medals': 54, 'Type-specific medals': 18},
                         {k: len(v) for k, v in sections.items()})
        exact = {m['name']: m['metric'] for m in self.medals if m['support'] == 'EXACT'}
        self.assertEqual({'Jogger': 'km', 'Collector': 'caught', 'Breeder': 'hatched', 'Backpacker': 'stops'}, exact)
        partial = {m['name']: m['metric'] for m in self.medals if m['support'] == 'PARTIAL'}
        self.assertEqual({'Tiny Pokémon Collector': 'storage_xxs', 'Jumbo Pokémon Collector': 'storage_xxl'}, partial)
        self.assertEqual(4, sum(1 for m in self.medals if m['exactProgress']))
        ace = next(m for m in self.medals if m['name'] == 'Ace Trainer')
        self.assertEqual([10, 100, 1000, None], ace['tiers'])
        self.assertIn('no numeric value', ace['notes'])
        types = sections['Type-specific medals']
        names = {m['name'] for m in types}
        self.assertEqual(18, len(names))
        for m in types:
            self.assertEqual('type_catch', m['metric'])
            self.assertEqual([10, 50, 200, 2500], m['tiers'])
            self.assertEqual('UNAVAILABLE', m['support'])
            self.assertTrue(any('type' in d.lower() for d in m['missingDependencies']), m['name'])
        regions = [m for m in self.medals if m['metric'] == 'pokedex_region']
        self.assertEqual({'Kanto', 'Johto', 'Hoenn', 'Sinnoh', 'Unova', 'Kalos', 'Alola', 'Galar', 'Hisui', 'Paldea'},
                         {m['name'] for m in regions})
        for m in regions:
            self.assertEqual('UNAVAILABLE', m['support'])
            self.assertTrue(any('Pokédex' in d for d in m['missingDependencies']))
        activity = next(m for m in self.medals if m['name'] == 'Vivillon Collector')
        self.assertEqual('UNAVAILABLE', activity['support'])
        self.assertIn('ButterflyCollectorUpdatedRegion', activity['missingDependencies'][0])
        star = next(m for m in self.medals if m['name'] == 'Showcase Star')
        self.assertIn('inContest', star['missingDependencies'][0])

    def test_verified_requirement_values_from_catalog(self):
        by_name = {m['name']: m for m in self.medals}
        self.assertEqual([10, 100, 1000, 10000], by_name['Jogger']['tiers'])
        self.assertEqual([30, 500, 2000, 50000], by_name['Collector']['tiers'])
        self.assertEqual([3, 20, 200, 2000], by_name['Scientist']['tiers'])
        self.assertEqual([10, 100, 500, 2500], by_name['Breeder']['tiers'])
        self.assertEqual([5, 50, 100, 151], by_name['Kanto']['tiers'])
        self.assertIn('high', by_name['Collector']['confidence'])
        self.assertIn('medium', by_name['Jogger']['confidence'])
        self.assertIn('medium', by_name['Backpacker']['confidence'])
        for m in self.medals:
            self.assertNotIn('?', m['requirement'])


if __name__ == '__main__':
    unittest.main()
