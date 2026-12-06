"""Run the real settings import UI flow with synthetic backups and in-memory Android APIs."""
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest

from test_accounts_dialog_java import STUBS as VIEW_STUBS, java_tools

ROOT = Path(__file__).resolve().parents[1]
STUBS={name:source for name,source in VIEW_STUBS.items()
       if name.startswith(('android/view/','android/widget/','android/text/'))
       or name in ('android/content/DialogInterface.java','android/content/Context.java')}
STUBS['android/widget/TextView.java']=STUBS['android/widget/TextView.java'].replace(
    'private CharSequence text=', 'private volatile CharSequence text=').replace(
    ' public void setTextSize', ' public void append(CharSequence value){text=text.toString()+value;}\n public void setTextSize')
STUBS.update({
    'android/os/Bundle.java': 'package android.os; public class Bundle {}',
    'android/content/Context.java': 'package android.content; public class Context {public Context getApplicationContext(){return this;}}',
    'android/content/ActivityNotFoundException.java': '''
package android.content; public class ActivityNotFoundException extends RuntimeException {}
''',
    'android/content/Intent.java': '''
package android.content; import android.net.Uri;
public class Intent {
 public static final String ACTION_CREATE_DOCUMENT="create",ACTION_OPEN_DOCUMENT="open",CATEGORY_OPENABLE="openable",EXTRA_TITLE="title";
 private Uri uri; public Intent(){} public Intent(String action){}
 public Intent setData(Uri value){uri=value;return this;} public Uri getData(){return uri;}
 public Intent addCategory(String category){return this;} public Intent setType(String type){return this;}
 public Intent putExtra(String key,String value){return this;}
}
''',
    'android/net/Uri.java': '''
package android.net; public class Uri {public static Uri fromFile(java.io.File file){return new Uri();}}
''',
    'android/content/ContentResolver.java': '''
package android.content; import java.io.*; import android.net.Uri; import java.util.concurrent.atomic.AtomicInteger;
public class ContentResolver {
 public volatile byte[] supplied; public final AtomicInteger opens=new AtomicInteger();
 public InputStream openInputStream(Uri uri){opens.incrementAndGet();return new ByteArrayInputStream(supplied);}
 public OutputStream openOutputStream(Uri uri,String mode){return new ByteArrayOutputStream();}
}
''',
    'android/content/SharedPreferences.java': '''
package android.content;
public interface SharedPreferences {
 java.util.Map<String,?> getAll();
 interface Editor {
   Editor remove(String k); Editor putBoolean(String k,boolean v); Editor putFloat(String k,float v);
   Editor putInt(String k,int v); Editor putString(String k,String v); boolean commit();
 }
 Editor edit();
}
''',
    'android/app/Activity.java': '''
package android.app; import android.content.*; import android.view.View;
public class Activity extends Context {
 public static final int RESULT_OK=-1;
 public final ContentResolver resolver=new ContentResolver();
 public View body;
 public void setContentView(View v){body=v;}
 public void startActivityForResult(Intent i,int request){}
 public void finish(){}
 public boolean isFinishing(){return false;} public boolean isDestroyed(){return false;}
 public void runOnUiThread(Runnable r){r.run();}
 public ContentResolver getContentResolver(){return resolver;}
 public Context getApplicationContext(){return this;}
 public java.io.File getExternalFilesDir(String type){return new java.io.File(".");}
}
''',
    'android/app/Application.java': '''
package android.app; public class Application extends Activity {}
''',
    'android/app/AlertDialog.java': VIEW_STUBS['android/app/AlertDialog.java']
        .replace('public static AlertDialog latest;', 'public static volatile AlertDialog latest;')
        .replace('public String title;', 'public String title, message; public OnClickListener negative; public OnCancelListener cancel;')
        .replace(' public boolean isShowing()', ' public void setCancelable(boolean value){} public void dismiss(){} public boolean isShowing()')
        .replace('setMessage(CharSequence msg){return this;}', 'setMessage(CharSequence msg){d.message=msg.toString();return this;}')
        .replace('setNegativeButton(CharSequence t,OnClickListener l){return this;}', 'setNegativeButton(CharSequence t,OnClickListener l){d.negative=l;return this;}')
        .replace('setOnCancelListener(OnCancelListener l){return this;}', 'setOnCancelListener(OnCancelListener l){d.cancel=l;return this;}'),
    'dev/pgrazor/SettingsBackupFixture.java': '''
package dev.pgrazor;
import android.app.*; import android.content.*; import android.view.View;
import java.io.IOException; import java.util.*; import java.util.concurrent.atomic.AtomicInteger;
class AccountProfileStore {}
class AccountProfiles {
 static final String FAVORITES_SCOPE="pgrazor-saved-places-v1";
 static final AtomicInteger edits=new AtomicInteger();
 static final AccountProfileStore store=new AccountProfileStore();
 static volatile String current="private-current-id";
 static AccountProfileStore store(){return store;}
 static String currentId(){return current;}
 static String mainId(){return "private-main-id";}
 static boolean globalSettings(){return false;}
 static SharedPreferences preferences(Context c,String scope){return new SharedPreferences(){
   public Map<String,?> getAll(){return Collections.emptyMap();}
   public Editor edit(){return new Editor(){
     public Editor remove(String k){return this;} public Editor putBoolean(String k,boolean v){return this;}
     public Editor putFloat(String k,float v){return this;} public Editor putInt(String k,int v){return this;}
     public Editor putString(String k,String v){return this;}
     public boolean commit(){edits.incrementAndGet();return true;}
   };}
 };}
}
class Control {
 static class Engine {double speedKmh=3;}
 static final Engine engine=new Engine();
 static final AtomicInteger exports=new AtomicInteger(), imports=new AtomicInteger();
 static volatile Properties last;
 static volatile boolean durability=true;
 static Properties exportSettings()throws IOException{exports.incrementAndGet();return new Properties();}
 static boolean importSettings(Application a,Properties props,double speed){
   last=props;imports.incrementAndGet();return durability;
 }
}
class SettingsWriter { static final class CommittedButUnconfirmed extends IOException {} }
class PgAssets {static boolean rooted(){return false;}}
class MapTheme {
 static Context wrap(Activity a){return a;}
 static int dp(Activity a,int n){return n;}
 static void style(View v){}
}
''',
})


class SettingsBackupPreviewJavaTests(unittest.TestCase):
    def test_preview_before_import(self):
        sdk=Path(os.environ.get('ANDROID_HOME', str(Path(os.environ.get('LOCALAPPDATA', str(Path.home())))/'Android/Sdk')))
        candidates=sorted((sdk/'sources').glob('android-*/org/json'), reverse=True)
        if not candidates:
            self.skipTest('Install Android SDK sources for Android JSON JVM fixtures')
        try:
            compiler,runtime=java_tools()
            javac=[str(compiler)]
        except unittest.SkipTest:
            runtime=shutil.which('java')
            if not runtime:
                raise
            javac=[runtime,'-m','jdk.compiler/com.sun.tools.javac.Main']
        with tempfile.TemporaryDirectory(prefix='pgrazor-backup-preview-') as temp:
            work=Path(temp)
            sources=[]
            for name,text in STUBS.items():
                dest=work/name
                dest.parent.mkdir(parents=True,exist_ok=True)
                dest.write_text(text,encoding='utf-8')
                sources.append(dest)
            for origin in candidates[0].glob('*.java'):
                text=origin.read_text(encoding='utf-8')
                text=re.sub(r'^import (?:static )?(?:android\.|libcore\.).*;\s*$', '', text, flags=re.M)
                text=re.sub(r'@(?:UnsupportedAppUsage|SystemApi|NonNull|Nullable)(?:\([^)]*\))?\s*', '', text)
                dest=work/origin.name
                dest.write_text(text,encoding='utf-8')
                sources.append(dest)
            sources.extend(ROOT/f'src/dev/pgrazor/{name}.java' for name in (
                'SettingsBackupRules','LiveFeedData','LiveFeedFilters','MapTapSequence',
                'BerryPriority','AutoRaidPreferences','AutoRocketPreferences','AutoMaxPreferences',
                'VgpTriggerPreferences','BuddyEmotionPreferences','SessionStatsHistory'))
            backup=Path(os.environ.get('PGRAZOR_SETTINGS_BACKUP_SOURCE', ROOT/'src/dev/pgrazor/SettingsBackup.java'))
            production=work/'dev/pgrazor/SettingsBackup.java'
            production.write_bytes(backup.read_bytes())
            sources.extend([production,ROOT/'test/SettingsBackupPreviewTest.java'])
            result=subprocess.run([*javac,'-encoding','UTF-8','-d',str(work),*map(str,sources)],
                                  text=True,capture_output=True,timeout=30)
            self.assertEqual(result.returncode,0,result.stdout+result.stderr)
            result=subprocess.run([str(runtime),'-cp',str(work),'dev.pgrazor.SettingsBackupPreviewTest'],
                                  text=True,capture_output=True,timeout=15)
            self.assertEqual(result.returncode,0,result.stdout+result.stderr)
