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
            sources += [ROOT / 'src/dev/pgrazor/LiveFeedData.java', ROOT / 'src/dev/pgrazor/LiveFeedFilters.java', ROOT / 'src/dev/pgrazor/MapTapSequence.java', ROOT / 'src/dev/pgrazor/BerryPriority.java', ROOT / 'src/dev/pgrazor/SettingsBackupRules.java', ROOT / 'src/dev/pgrazor/AutoRaidPreferences.java', ROOT / 'src/dev/pgrazor/AutoRocketPreferences.java', ROOT / 'src/dev/pgrazor/AutoMaxPreferences.java', ROOT / 'src/dev/pgrazor/AutoGymPreferences.java', ROOT / 'src/dev/pgrazor/GymAutomationPreferences.java', ROOT / 'src/dev/pgrazor/VgpTriggerPreferences.java', ROOT / 'src/dev/pgrazor/SessionStatsHistory.java', ROOT / 'src/dev/pgrazor/BuddyEmotionPreferences.java', ROOT / 'src/dev/pgrazor/ResearchPreferences.java', ROOT / 'test/LiveFeedDataTest.java', ROOT / 'test/SettingsBackupRulesTest.java', ROOT / 'src/dev/pgrazor/BackupReview.java', ROOT / 'test/BackupReviewTest.java',
                        ROOT / 'src/dev/pgrazor/PogoFeedData.java', ROOT / 'src/dev/pgrazor/PogoFeedFilters.java', ROOT / 'test/PogoFeedDataTest.java', ROOT / 'test/PogoFeedFiltersTest.java',
                        ROOT / 'src/dev/pgrazor/RaidLineup.java', ROOT / 'test/RaidLineupTest.java']
            if (ROOT / 'test/LiveFeedFiltersTest.java').exists(): sources.append(ROOT / 'test/LiveFeedFiltersTest.java')
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', str(work), *map(str, sources)], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            for main in ['LiveFeedDataTest','SettingsBackupRulesTest','dev.pgrazor.BackupReviewTest','PogoFeedDataTest','PogoFeedFiltersTest','dev.pgrazor.RaidLineupTest'] + (['LiveFeedFiltersTest'] if (ROOT / 'test/LiveFeedFiltersTest.java').exists() else []):
                result = subprocess.run([str(runtime), '-cp', str(work), main], capture_output=True, text=True, timeout=30)
                self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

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
        """Hunt status shows the saved goal-window start in local time and elapsed duration, with restore tests and guide coverage."""
        source = lambda name: (ROOT / 'src/dev/pgrazor' / name).read_text(encoding='utf-8')
        hunt = source('Hunt.java')
        self.assertIn('static String windowStartLine(long startedAt,long now,boolean use24Hour,TimeZone zone,Locale locale)', hunt)
        self.assertIn('static String elapsedLabel(long elapsedMs)', hunt)
        self.assertIn('Goal window started ', hunt)
        dialog = source('HuntDialog.java')
        self.assertIn('Hunt.windowStartLine(started,now,DateFormat.is24HourFormat(ui))', dialog)
        self.assertIn('The Goal window status above shows the saved window start in local time and elapsed time.', dialog)
        self.assertIn('section("Goal window")', dialog)
        self.assertIn('private TextView windowStatus;', dialog)
        self.assertLess(dialog.index('section("Goal window")'), dialog.index('section("Collection")'))
        hunt_test = (ROOT / 'test/HuntTest.java').read_text(encoding='utf-8')
        self.assertIn('window start formats local 24-hour time', hunt_test)
        self.assertIn('window start formats local 12-hour time', hunt_test)
        self.assertIn('restored window start formats original saved time', hunt_test)
        self.assertIn('window start includes elapsed duration with minute, hour and day boundaries', hunt_test)
        guide = (ROOT.parent / 'website/src/featureGuides.js').read_text(encoding='utf-8')
        self.assertIn('Hunt status shows the saved window start in local time and elapsed time', guide)

    def test_hunt_restart_window_keeps_saved_rules(self):
        """Restart window resets only the goal-window start while keeping saved rules."""
        source = lambda name: (ROOT / 'src/dev/pgrazor' / name).read_text(encoding='utf-8')
        hunt = source('Hunt.java')
        self.assertIn('static Window restart(Storage storage,long now)', hunt)
        feeds = source('NearbyFeeds.java')
        self.assertIn('void restartHunt()', feeds)
        self.assertIn('Hunt.Window.restart(huntStorage(),System.currentTimeMillis())', feeds)
        self.assertIn('Control.nearbyHunt=window.rules', feeds)
        self.assertIn('huntStartedAt=window.startedAt', feeds)
        dialog = source('HuntDialog.java')
        self.assertIn('button("Restart window")', dialog)
        self.assertIn('feeds.restartHunt();refresh();message("Goal window restarted from now.");', dialog)
        self.assertIn('Restart window asks first, then starts a fresh window from now', dialog)
        hunt_test = (ROOT / 'test/HuntTest.java').read_text(encoding='utf-8')
        self.assertIn('restart window keeps saved rules and begins now', hunt_test)
        self.assertIn('restarted window start persists across restore', hunt_test)
        self.assertIn('restart window stays off without saved rules', hunt_test)
        guide = (ROOT.parent / 'website/src/featureGuides.js').read_text(encoding='utf-8')
        self.assertIn('Restart window asks for confirmation before starting a fresh catch and Stardust measurement window from now', guide)

    def test_smart_hunt_goal_fields_show_hints_when_zero(self):
        """Zero means no goal, so the catch and Stardust fields keep their hint instead of showing 0."""
        dialog = (ROOT / 'src/dev/pgrazor/HuntDialog.java').read_text(encoding='utf-8')
        self.assertIn('setHint("Catches to aim for (0 = no goal)")', dialog)
        self.assertIn('setHint("Stardust to earn (0 = no goal)")', dialog)
        self.assertIn('if(goal>0)goalInput.setText(String.valueOf(goal));', dialog)
        self.assertIn('if(dustGoal>0)dustInput.setText(String.valueOf(dustGoal));', dialog)
        self.assertNotIn('goalInput.setText(String.valueOf(feeds.huntGoal()));', dialog)
        self.assertNotIn('dustInput.setText(String.valueOf(feeds.dustGoal()));', dialog)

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

    def test_hunt_restart_window_requires_confirmation(self):
        """Restart window asks before resetting the goal window; Cancel changes nothing."""
        source = lambda name: (ROOT / 'src/dev/pgrazor' / name).read_text(encoding='utf-8')
        dialog = source('HuntDialog.java')
        self.assertIn('restart.setOnClickListener(v->confirmRestart());', dialog)
        self.assertIn('AlertDialog confirm=new AlertDialog.Builder(ui).setTitle("Restart goal window?")', dialog)
        self.assertIn('.setMessage("Start a fresh catch and Stardust measurement window from now? '
                      'Your saved rules stay; Cancel keeps the current window and its counts.")', dialog)
        self.assertIn('.setNegativeButton("Cancel",null)', dialog)
        self.assertIn('.setPositiveButton("Restart",(d,w)->{', dialog)
        self.assertIn('NearbyDetails.track(children,confirm);', dialog)
        self.assertEqual(dialog.count('feeds.restartHunt()'), 1)
        handler = dialog.split('private void confirmRestart()', 1)[1].split('private boolean sameProfile()', 1)[0]
        self.assertIn('if(!sameProfile()){dialog.dismiss();return;}', handler)
        self.assertIn('feeds.restartHunt();refresh();message("Goal window restarted from now.");', handler)
        hunt_test = (ROOT / 'test/HuntTest.java').read_text(encoding='utf-8')
        self.assertIn('cancelled restart keeps the saved window untouched', hunt_test)
        self.assertIn('restart window keeps saved rules and begins now', hunt_test)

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
                         'CatchDust', 'Hunt', 'SightingWalk', 'GpxRoute', 'GpxCodec',
                         'NearbyItem', 'NearbyResults', 'NearbyCombiner', 'NearbyLivePokeMap', 'LiveFeedData')]
            sources.append(ROOT / 'test/NearbyFixtureProvider.java')  # test-only provider
            sources.append(ROOT / 'test/NearbyTest.java')
            sources.append(ROOT / 'test/FieldGuideTest.java')
            sources.append(ROOT / 'test/HuntTest.java')
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', str(work), *map(str, sources)], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            for name in ('NearbyTest', 'FieldGuideTest', 'HuntTest'):
                result = subprocess.run([str(runtime), '-cp', str(work), 'dev.pgrazor.' + name], capture_output=True, text=True, timeout=30)
                self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == '__main__':
    unittest.main()
