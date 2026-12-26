"""Run the actual feed parser against Android's org.json implementation, offline.

Uses the installed SDK sources; only Android annotation imports/annotations are
removed in a temporary copy so the same JSON implementation runs on the JVM.
No captured account data, credentials, or network requests are used.
"""
import os
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

from test_control_java import java_tools
from test_gpx_java import gpx_store_sources

ROOT = Path(__file__).resolve().parents[1]


class LiveFeedJavaTests(unittest.TestCase):
    def test_feed_data(self):
        sdk = Path(os.environ.get('ANDROID_HOME', str(Path(os.environ.get('LOCALAPPDATA', str(Path.home()))) / 'Android/Sdk')))
        candidates = sorted((sdk / 'sources').glob('android-*/org/json'), reverse=True)
        if not candidates:
            self.skipTest('Install Android SDK sources to run the Android JSON parser on the JVM')
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-feed-test-') as directory:
            work = Path(directory)
            sources = []
            for original in candidates[0].glob('*.java'):
                text = original.read_text(encoding='utf-8')
                text = re.sub(r'^import (?:static )?(?:android\.|libcore\.).*;\s*$', '', text, flags=re.M)
                text = re.sub(r'@(?:UnsupportedAppUsage|SystemApi|NonNull|Nullable)(?:\([^)]*\))?\s*', '', text)
                target = work / original.name
                target.write_text(text, encoding='utf-8')
                sources.append(target)
            sources.append(ROOT / 'src/dev/pgrazor/MotionEngine.java')
            sources += [ROOT / 'src/dev/pgrazor/IPlateauData.java', ROOT / 'src/dev/pgrazor/IPlateauSession.java',
                        ROOT / 'test/IPlateauDataTest.java']
            sources += [ROOT / 'src/dev/pgrazor/LiveFeedClient.java', ROOT / 'test/LiveFeedClientTest.java']
            sources += [ROOT / 'src/dev/pgrazor/LiveFeedData.java', ROOT / 'src/dev/pgrazor/PokemonTypes.java', ROOT / 'src/dev/pgrazor/LiveFeedFilters.java', ROOT / 'src/dev/pgrazor/MapTapSequence.java', ROOT / 'src/dev/pgrazor/GymItinerary.java', ROOT / 'src/dev/pgrazor/CooldownState.java', ROOT / 'src/dev/pgrazor/BerryPriority.java', ROOT / 'src/dev/pgrazor/SettingsBackupRules.java', *gpx_store_sources(work), ROOT / 'src/dev/pgrazor/AutoRaidPreferences.java', ROOT / 'src/dev/pgrazor/AutoRocketPreferences.java', ROOT / 'src/dev/pgrazor/AutoMaxPreferences.java', ROOT / 'src/dev/pgrazor/AutoGymPreferences.java', ROOT / 'src/dev/pgrazor/GymAutomationPreferences.java', ROOT / 'src/dev/pgrazor/VgpTriggerPreferences.java', ROOT / 'src/dev/pgrazor/SessionStatsHistory.java', ROOT / 'src/dev/pgrazor/BuddyEmotionPreferences.java', ROOT / 'src/dev/pgrazor/ResearchPreferences.java', ROOT / 'src/dev/pgrazor/BackupReview.java', ROOT / 'test/LiveFeedDataTest.java', ROOT / 'test/SettingsBackupRulesTest.java', ROOT / 'test/BackupReviewTest.java',
                        ROOT / 'src/dev/pgrazor/PogoFeedData.java', ROOT / 'src/dev/pgrazor/PogoFeedFilters.java', ROOT / 'src/dev/pgrazor/PogoFeedCatalogs.java', ROOT / 'src/dev/pgrazor/PogoFeedMerge.java', ROOT / 'test/PogoFeedDataTest.java', ROOT / 'test/PogoFeedFiltersTest.java', ROOT / 'test/PogoFeedCatalogsTest.java', ROOT / 'test/PogoFeedMergeTest.java',
                        ROOT / 'src/dev/pgrazor/RaidLineup.java', ROOT / 'test/RaidLineupTest.java',
                        ROOT / 'src/dev/pgrazor/RocketLineups.java', ROOT / 'test/RocketLineupsTest.java',
                        ROOT / 'src/dev/pgrazor/RocketCatches.java', ROOT / 'test/RocketCatchesTest.java']
            control = work / 'Control.java'  # RocketLineups only logs through it
            control.write_text('package dev.pgrazor;final class Control{static void event(String kind,String detail){}}', encoding='utf-8')
            sources.append(control)
            if (ROOT / 'test/LiveFeedFiltersTest.java').exists(): sources.append(ROOT / 'test/LiveFeedFiltersTest.java')
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', str(work), *map(str, sources)], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            for main in ['dev.pgrazor.IPlateauDataTest','LiveFeedDataTest','dev.pgrazor.LiveFeedClientTest','SettingsBackupRulesTest','dev.pgrazor.BackupReviewTest','PogoFeedDataTest','PogoFeedFiltersTest','dev.pgrazor.PogoFeedCatalogsTest','dev.pgrazor.PogoFeedMergeTest','dev.pgrazor.RaidLineupTest','dev.pgrazor.RocketLineupsTest','dev.pgrazor.RocketCatchesTest'] + (['LiveFeedFiltersTest'] if (ROOT / 'test/LiveFeedFiltersTest.java').exists() else []):
                result = subprocess.run([str(runtime), '-cp', str(work), main], capture_output=True, text=True, timeout=30)
                self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_one_rocket_lineup_download(self):
        """Smart battling and the stop details must not disagree after a rotation."""
        users = [p.name for p in (ROOT / 'src').rglob('*.java') if 'rocketLineups' in p.read_text(encoding='utf-8')]
        self.assertEqual(users, ['RocketLineups.java'])

    def test_shundo_watchdog_covers_native_budget(self):
        """The conjure watchdog must outlast every native retry and a no-timer sighting must age out."""
        sniper = (ROOT / 'src/dev/pgrazor/ShundoSniper.java').read_text(encoding='utf-8')
        native = (ROOT / 'native/shundo.cpp').read_text(encoding='utf-8')
        timeout = int(re.search(r'RESULT_TIMEOUT_MS\s*=\s*([\d_]+)', sniper).group(1).replace('_', ''))
        find = int(re.search(r'kFindMs\s*=\s*(\d+)', native).group(1))
        response = int(re.search(r'kResponseMs\s*=\s*(\d+)', native).group(1))
        berry = int(re.search(r'kBerryMs\s*=\s*(\d+)', native).group(1))
        throws = int(re.search(r'kMaxThrows\s*=\s*(\d+)', native).group(1))
        retry = int(re.search(r'st\.next\s*=\s*now\s*\+\s*(\d+)', native).group(1))
        worst = find + response + throws * (berry + response) + (throws - 1) * retry
        self.assertGreaterEqual(timeout, worst, 'Sniper watchdog would stop a catch that can still finish')
        self.assertGreater(timeout, 191_000, 'Sniper watchdog allows the full multi-throw native budget')
        self.assertIn('UNKNOWN_FRESH_MS', sniper)
        self.assertRegex(sniper, r'expiresAt\s*<=\s*0\s*&&\s*now\s*-\s*t\.seenAt\s*>\s*UNKNOWN_FRESH_MS')
        self.assertIn('seenAt = System.currentTimeMillis()', sniper)

    def test_backup_knows_every_quick_menu_entry(self):
        """A new menu entry must not make every settings export fail (v0.3.19)."""
        source = lambda name: (ROOT / 'src/dev/pgrazor' / name).read_text(encoding='utf-8')
        count = lambda name: int(re.search(r'QUICK_MENU_ENTRIES=(\d+);', source(name)).group(1))
        menu = source('QuickMenu.java')
        names = re.search(r'enum Entry\s*\{(.*?);', menu, re.S).group(1)
        ids = re.findall(r'^\s*([A-Z_]+)\("', names, re.M)
        self.assertEqual(ids[-1], 'SETTINGS')
        self.assertEqual(ids[:19], 'MAP WALK AUTOWALK ROUTES FEEDS FAVORITES HOTSPOTS TELEPORT ACCOUNTS '
                         'EVENTS AUTOMATION RESEARCH HIDE CATCH MAP_TAP GIFTS SHINY TRANSFER PIP'.split())
        self.assertCountEqual(ids, re.findall(r'add\(Entry\.([A-Z_]+),', menu))
        self.assertEqual(count('SettingsBackupRules.java'), count('Control.java'))
        self.assertEqual(len(ids) - 1, count('Control.java'))

    def test_nearby(self):
        """Nearby model, merger, fixture and iFlowGo parsers, controller; offline, fake clock, no network."""
        sdk = Path(os.environ.get('ANDROID_HOME', str(Path(os.environ.get('LOCALAPPDATA', str(Path.home()))) / 'Android/Sdk')))
        candidates = sorted((sdk / 'sources').glob('android-*/org/json'), reverse=True)
        if not candidates:
            self.skipTest('Install Android SDK sources to run the Android JSON parser on the JVM')
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-nearby-test-') as directory:
            work = Path(directory)
            sources = []
            for original in candidates[0].glob('*.java'):
                text = original.read_text(encoding='utf-8')
                text = re.sub(r'^import (?:static )?(?:android\.|libcore\.).*;\s*$', '', text, flags=re.M)
                text = re.sub(r'@(?:UnsupportedAppUsage|SystemApi|NonNull|Nullable)(?:\([^)]*\))?\s*', '', text)
                target = work / original.name
                target.write_text(text, encoding='utf-8')
                sources.append(target)
            sources += [ROOT / 'src/dev/pgrazor' / (name + '.java') for name in
                        ('NearbyData', 'NearbyMerger', 'NearbyProvider', 'NearbyController', 'IflowNearbyClient',
                         'CatchDust', 'SightingWalk', 'GpxRoute', 'GpxCodec',
                         'NearbyItem', 'NearbyResults', 'NearbyCombiner', 'PokemonTypes', 'NearbyLivePokeMap', 'LiveFeedData')]
            sources.append(ROOT / 'test/NearbyFixtureProvider.java')  # test-only provider
            sources.append(ROOT / 'test/NearbyTest.java')
            sources.append(ROOT / 'test/FieldGuideTest.java')
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', str(work), *map(str, sources)], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            for name in ('NearbyTest', 'FieldGuideTest'):
                result = subprocess.run([str(runtime), '-cp', str(work), 'dev.pgrazor.' + name], capture_output=True, text=True, timeout=30)
                self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == '__main__':
    unittest.main()
