"""Run the real storage-read and export boundary logic on a JVM, offline.

Android framework classes are replaced by narrow recording stubs; Android's
org.json parser comes from the installed SDK sources. No device, game data or
account is used.
"""
import os
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

from test_control_java import java_tools

ROOT = Path(__file__).resolve().parents[1]

STUBS = {
    'android/app/Activity.java': 'package android.app; public class Activity extends android.content.Context {}',
    'dev/pgrazor/AndroidStubs.java': r'''package dev.pgrazor;
public final class AndroidStubs {
 public static final java.util.List<String> writes=new java.util.ArrayList<>();
 public static final java.util.List<String> deletes=new java.util.ArrayList<>();
 public static final java.util.List<String> toasts=new java.util.ArrayList<>();
 public static String filesDir=".";
 public static boolean failInsert=false;
 public static void reset(){writes.clear();deletes.clear();toasts.clear();failInsert=false;}
}''',
    'dev/pgrazor/AccountProfiles.java': r'''package dev.pgrazor;
public final class AccountProfiles {
 public static String id="A";
 public static String currentId(){return id;}
}''',
    'dev/pgrazor/Control.java': r'''package dev.pgrazor;
public final class Control {
 public static boolean live=true;
 static boolean nearbyLive(){return live;}
}''',
    'dev/pgrazor/PokemonSpeciesDialog.java': r'''package dev.pgrazor;
final class PokemonSpeciesDialog {
 static org.json.JSONObject readNames(android.content.Context context){
  try{return new org.json.JSONObject("{\"25\":\"Pikachu\",\"1\":\"Bulbasaur\"}");}
  catch(Exception e){throw new RuntimeException(e);}
 }
}''',
    'android/content/ContentValues.java': r'''package android.content;
public class ContentValues {
 private final java.util.LinkedHashMap<String,String> values=new java.util.LinkedHashMap<>();
 public void put(String key,String value){values.put(key,value);}
 public String getAsString(String key){return values.get(key);}
}''',
    'android/content/ContentResolver.java': r'''package android.content;
public class ContentResolver {
 public int delete(android.net.Uri uri,String selection,String[] args){
  dev.pgrazor.AndroidStubs.deletes.add(uri+"|"+selection+"|"+(args==null?"":java.util.Arrays.toString(args)));
  return 1;
 }
 public android.net.Uri insert(android.net.Uri uri,ContentValues values){
  if(dev.pgrazor.AndroidStubs.failInsert)return null;
  return android.net.Uri.parse("content://stub/"+values.getAsString("_display_name"));
 }
 public java.io.OutputStream openOutputStream(android.net.Uri uri) throws java.io.IOException {
  return new java.io.ByteArrayOutputStream(){
   public void close() throws java.io.IOException {
    super.close();
    dev.pgrazor.AndroidStubs.writes.add(uri.toString()+"="+new String(toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
   }
  };
 }
}''',
    'android/content/Context.java': r'''package android.content;
public class Context {
 public Context getApplicationContext(){return this;}
 public ContentResolver getContentResolver(){return new ContentResolver();}
 public java.io.File getExternalFilesDir(String type){return null;}
 public java.io.File getFilesDir(){return new java.io.File(dev.pgrazor.AndroidStubs.filesDir);}
}''',
    'android/net/Uri.java': r'''package android.net;
public final class Uri {
 private final String value;
 private Uri(String value){this.value=value;}
 public static Uri parse(String value){return new Uri(value);}
 public String toString(){return value;}
}''',
    'android/provider/MediaStore.java': r'''package android.provider;
public final class MediaStore {
 public static final class Downloads {
  public static final android.net.Uri EXTERNAL_CONTENT_URI=android.net.Uri.parse("content://media/external/downloads");
 }
 public static final class MediaColumns {
  public static final String DISPLAY_NAME="_display_name",RELATIVE_PATH="relative_path",MIME_TYPE="mime_type";
 }
}''',
    'android/os/Build.java': r'''package android.os;
public class Build {public static class VERSION {public static final int SDK_INT=34;}}''',
    'android/os/Environment.java': r'''package android.os;
public class Environment {public static final String DIRECTORY_DOWNLOADS="Download";}''',
    'android/os/Looper.java': r'''package android.os;
public class Looper {public static Looper getMainLooper(){return new Looper();}}''',
    'android/os/Handler.java': r'''package android.os;
public class Handler {
 public static final java.util.List<Runnable> queue=new java.util.concurrent.CopyOnWriteArrayList<>();
 public static java.util.concurrent.CountDownLatch saved;
 public static boolean accept=true,immediate;
 public Handler(Looper looper){}
 public boolean post(Runnable runnable){if(immediate)runnable.run();else if(accept){queue.add(runnable);if(Thread.currentThread().getName().equals("pgrazor-pokemon-export"))saved.countDown();}return accept;}
 public static void drain(){while(!queue.isEmpty())queue.remove(0).run();}
}''',
    'android/widget/Toast.java': r'''package android.widget;
public class Toast {
 public static final java.util.concurrent.BlockingQueue<String> messages=new java.util.concurrent.LinkedBlockingQueue<>();
 public static final int LENGTH_SHORT=0,LENGTH_LONG=1;
 public final android.content.Context context;
 public final CharSequence text;
 private Toast(android.content.Context context,CharSequence text){this.context=context;this.text=text;}
 public static Toast makeText(android.content.Context context,CharSequence text,int duration){
  if(context==null)throw new NullPointerException("context");
  return new Toast(context,text);
 }
 public void show(){messages.add(text.toString());dev.pgrazor.AndroidStubs.toasts.add(String.valueOf(text));}
}''',
    'android/util/AtomicFile.java': r'''package android.util;
public class AtomicFile {
 private final java.io.File file;
 public AtomicFile(java.io.File file){this.file=file;}
 public java.io.FileOutputStream startWrite() throws java.io.IOException {
  dev.pgrazor.AndroidStubs.writes.add(file.toString()+"=");
  return new java.io.FileOutputStream(file);
 }
 public java.io.FileInputStream openRead() throws java.io.IOException {return new java.io.FileInputStream(file);}
 public void finishWrite(java.io.FileOutputStream out){try{out.close();}catch(java.io.IOException e){throw new RuntimeException(e);}}
 public void failWrite(java.io.FileOutputStream out){try{out.close();}catch(java.io.IOException ignored){}}
}''',
}


class PokemonDumpSettingsJavaTests(unittest.TestCase):
    def test_pokemon_dump_settings_boundaries(self):
        sdk = Path(os.environ.get('ANDROID_HOME', str(Path(os.environ.get('LOCALAPPDATA', str(Path.home()))) / 'Android/Sdk')))
        candidates = sorted((sdk / 'sources').glob('android-*/org/json'), reverse=True)
        if not candidates:
            self.skipTest('Install Android SDK sources to run the Android JSON parser on the JVM')
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-pokemon-dump-settings-test-') as directory:
            work = Path(directory)
            sources = []
            for original in candidates[0].glob('*.java'):
                text = original.read_text(encoding='utf-8')
                text = re.sub(r'^import (?:static )?(?:android\.|libcore\.).*;\s*$', '', text, flags=re.M)
                text = re.sub(r'@(?:UnsupportedAppUsage|SystemApi|NonNull|Nullable)(?:\([^)]*\))?\s*', '', text)
                target = work / original.name
                target.write_text(text, encoding='utf-8')
                sources.append(target)
            for relative, text in STUBS.items():
                source = work / relative
                source.parent.mkdir(parents=True, exist_ok=True)
                source.write_text(text, encoding='utf-8')
                sources.append(source)
            sources += [ROOT / 'src/dev/pgrazor' / (name + '.java') for name in
                        ('PokemonDumpSettings', 'PokemonDump', 'Hunt', 'NearbyData', 'NearbyItem', 'NearbyMerger', 'CatchDust', 'PokemonTypes', 'CollectionData', 'VerifiedExport')]
            sources.append(ROOT / 'test/PokemonDumpSettingsTest.java')
            sources.append(ROOT / 'test/ProviderExportTest.java')
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', str(work), *map(str, sources)],
                                    capture_output=True, text=True, timeout=60)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            result = subprocess.run([str(runtime), '-cp', str(work), 'dev.pgrazor.PokemonDumpSettingsTest'],
                                    capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertIn('PokemonDumpSettings tests passed', result.stdout)
            result = subprocess.run([str(runtime), '-ea', '-cp', str(work), 'dev.pgrazor.ProviderExportTest'],
                                    capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == '__main__':
    unittest.main()
