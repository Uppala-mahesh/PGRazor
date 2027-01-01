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
            sources.append(ROOT / 'src/dev/pgrazor/SavedPlaces.java')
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
            sources.append(ROOT / 'src/dev/pgrazor/SmartCatchPreferences.java')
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
        search = (ROOT / 'native/shundo_search.h').read_text(encoding='utf-8')
        find = int(re.search(r'find_ms\s*=\s*(\d+)', search).group(1))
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

    def test_closing_nearby_keeps_saved_hunt_preset(self):
        """release() may pause the live hunt, but must not overwrite the saved per-profile preset."""
        source = lambda name: (ROOT / 'src/dev/pgrazor' / name).read_text(encoding='utf-8')
        feeds = source('NearbyFeeds.java')
        release = re.search(r'void release\(\)\s*\{(.*?)\n    \}', feeds, re.S).group(1)
        suspend = re.search(r'void suspendHunt\(\)\s*\{(.*?)\n    \}', feeds, re.S).group(1)
        self.assertNotIn('hunt(0)', release)
        self.assertNotIn('prefs()', release)
        self.assertIn('suspendHunt()', release)
        self.assertIn('Control.nearbyHunt=0', suspend)
        self.assertIn('alerts.clear()', suspend)
        self.assertIn('huntStartedAt=0', suspend)
        self.assertNotIn('KEY_HUNT', suspend)
        self.assertNotIn('prefs()', suspend)
        self.assertIn('void hunt(int rules)', feeds)
        self.assertIn('prefs().edit().putInt(KEY_HUNT,rules).putLong(KEY_HUNT_STARTED,started).apply()', feeds)
        self.assertIn('Hunt.Window.apply(huntStorage(),rules,active,huntStartedAt,System.currentTimeMillis())', feeds)
        self.assertIn('Hunt.Window.restore(huntStorage(),System.currentTimeMillis())', feeds)
        reload = re.search(r'void reloadTargets\(\)\s*\{(.*?)\n    \}', feeds, re.S).group(1)
        self.assertEqual(reload.count('restoreHunt()'), 2)
        self.assertNotIn('hunt(readInt(KEY_HUNT', reload)
        hunt_test = (ROOT / 'test/HuntTest.java').read_text(encoding='utf-8')
        self.assertIn('reopen keeps hunt window start', hunt_test)
        self.assertIn('apply rules keeps hunt window start', hunt_test)
        self.assertIn('future saved start falls back to now', hunt_test)
        self.assertIn('preset without a saved start begins now', hunt_test)

    def test_hunt_status_shows_saved_goal_window_start(self):
        """Hunt status shows the saved goal-window start in local time, with restore tests and guide coverage."""
        source = lambda name: (ROOT / 'src/dev/pgrazor' / name).read_text(encoding='utf-8')
        hunt = source('Hunt.java')
        self.assertIn('static String windowStartLine(long startedAt,long now,boolean use24Hour,TimeZone zone,Locale locale)', hunt)
        self.assertIn('Goal window started ', hunt)
        dialog = source('HuntDialog.java')
        self.assertIn('Hunt.windowStartLine(started,now,DateFormat.is24HourFormat(ui))', dialog)
        self.assertIn('The status above shows the saved window start in local time.', dialog)
        hunt_test = (ROOT / 'test/HuntTest.java').read_text(encoding='utf-8')
        self.assertIn('window start formats local 24-hour time', hunt_test)
        self.assertIn('window start formats local 12-hour time', hunt_test)
        self.assertIn('restored window start formats original saved time', hunt_test)
        guide = (ROOT.parent / 'website/src/featureGuides.js').read_text(encoding='utf-8')
        self.assertIn('Hunt status shows the saved window start in local time', guide)

    def test_smart_hunt_storage_rules_wait_for_a_current_snapshot(self):
        """Nearby, details and Hunt dialogs must label or wait while the kept snapshot is previous."""
        source = lambda name: (ROOT / 'src/dev/pgrazor' / name).read_text(encoding='utf-8')
        feeds = source('NearbyFeeds.java')
        expect = self.assertIn
        expect('Hunt.matches(Control.nearbyHunt,item,PokemonDumpSettings.inventory(),PokemonDumpSettings.snapshotStale())', feeds)
        expect('Hunt.usesStorage(Control.nearbyHunt)&&PokemonDumpSettings.snapshotStale()', feeds)
        expect('blockedByPreviousStorage', feeds)
        dialog = source('NearbyDialog.java')
        expect('" · Storage previous"', dialog)
        expect('Storage snapshot is previous. Open Hunt and tap Read storage.', dialog)
        details = source('NearbyDetails.java')
        expect('blockedByPreviousStorage(live)', details)
        expect('Storage snapshot is previous, so storage rules can', details)
        hunt = source('HuntDialog.java')
        expect('PokemonDumpSettings.snapshotStale()){message("Read storage again: the snapshot is previous.");return;}', hunt)
        expect('a Previous snapshot cannot confirm them', hunt)
        collection = source('CollectionDialog.java')
        expect('Absent from previous snapshot', collection)
        expect('targets absent from previous snapshot', collection)
        hunt_test = (ROOT / 'test/HuntTest.java').read_text(encoding='utf-8')
        expect('stale snapshot confirms no storage rule', hunt_test)
        expect('stale snapshot does not block non-storage rules', hunt_test)

    def test_smart_hunt_timed_stardust_goal(self):
        """An optional time limit for the Stardust goal counts from the saved goal window and uses measured Stardust."""
        source = lambda name: (ROOT / 'src/dev/pgrazor' / name).read_text(encoding='utf-8')
        hunt = source('Hunt.java')
        self.assertIn('MAX_DUST_GOAL=9999999, MAX_DUST_MINUTES=10080', hunt)
        self.assertIn('static String dustDeadlineLine(double earned,int goal,int minutes,long elapsedMs,long coveredMs,long windowMs)', hunt)
        feeds = source('NearbyFeeds.java')
        self.assertIn('KEY_DUST_MINUTES = "nearbyDustMinutes"', feeds)
        self.assertIn('int dustMinutes(){return Hunt.sanitizeDustMinutes(readInt(KEY_DUST_MINUTES,0));}', feeds)
        self.assertIn('void setDustMinutes(int minutes)', feeds)
        dialog = source('HuntDialog.java')
        self.assertIn('setHint("Minutes to reach it (0 = no time limit)")', dialog)
        self.assertIn('if(dustMinutes>0)dustMinutesInput.setText(String.valueOf(dustMinutes));', dialog)
        self.assertNotIn('dustMinutesInput.setText(String.valueOf(feeds.dustMinutes()));', dialog)
        self.assertIn('feeds.setDustMinutes(dustMinutes);', dialog)
        self.assertIn('Hunt.dustDeadlineLine(change.get(SessionStatsHistory.DUST),feeds.dustGoal(),', dialog)
        self.assertIn('feeds.dustMinutes(),now-started,change.coveredMs,now-started)', dialog)
        self.assertIn('nearbyDustMinutes', source('BackupReview.java'))
        self.assertIn('else if(key.equals("nearbyDustMinutes"))integer(value,10080,key);', source('SettingsBackupRules.java'))
        hunt_test = (ROOT / 'test/HuntTest.java').read_text(encoding='utf-8')
        self.assertIn('dust deadline shows remaining time', hunt_test)
        self.assertIn('dust deadline passed with partial coverage stays lower bound', hunt_test)
        guide = (ROOT.parent / 'website/src/featureGuides.js').read_text(encoding='utf-8')
        self.assertIn('An optional time limit in minutes for the Stardust goal counts from the same saved window start', guide)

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
                        ('Moonani', 'HuntFeed', 'PogoFeedData', 'PogoFeedFilters', 'MotionEngine', 'NearbyData', 'NearbyMerger', 'NearbyProvider', 'NearbyController', 'IflowNearbyClient',
                         'CatchDust', 'Hunt', 'SightingWalk', 'GpxRoute', 'GpxCodec',
                         'NearbyItem', 'NearbyResults', 'NearbyCombiner', 'PokemonTypes', 'NearbyLivePokeMap', 'LiveFeedData', 'PogoMapClient')]
            sources.append(ROOT / 'test/NearbyFixtureProvider.java')  # test-only provider
            sources.append(ROOT / 'test/NearbyTest.java')
            sources.append(ROOT / 'test/FieldGuideTest.java')
            sources.append(ROOT / 'test/HuntTest.java')
            sources.extend([ROOT / 'src/dev/pgrazor/HuntGoal.java', ROOT / 'src/dev/pgrazor/HuntPreset.java', ROOT / 'src/dev/pgrazor/HuntQueue.java', ROOT / 'src/dev/pgrazor/HuntRun.java', ROOT / 'src/dev/pgrazor/SmartHunt.java', ROOT / 'test/SmartHuntTest.java', ROOT / 'test/HuntPresetTest.java'])
            for stub, body in {
                'Activity': 'package android.app; public class Activity {}',
                'SystemClock': 'package android.os; public class SystemClock {public static long now=1; public static long elapsedRealtime(){return now;}}',
                'Toast': 'package android.widget; public class Toast {public static int LENGTH_LONG=1; public static Toast makeText(Object a,String s,int i){return new Toast();} public void show(){}}'
            }.items():
                source = work / (stub + '.java')
                source.write_text(body, encoding='utf-8')
                sources.append(source)
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', str(work), *map(str, sources)], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            for name in ('NearbyTest', 'FieldGuideTest', 'HuntTest', 'SmartHuntTest', 'HuntPresetTest'):
                result = subprocess.run([str(runtime), '-cp', str(work), 'dev.pgrazor.' + name], capture_output=True, text=True, timeout=30)
                self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == '__main__':
    unittest.main()
