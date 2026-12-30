"""Exercise goal write acknowledgements and rollback on the JVM."""
from pathlib import Path
import subprocess
import tempfile
import unittest
from test_control_java import java_tools

ROOT = Path(__file__).resolve().parents[1]
STUBS = {
    "android/content/Context.java": """package android.content;
public class Context {public Context getApplicationContext(){return this;}}""",
    "android/content/SharedPreferences.java": """package android.content;
public interface SharedPreferences {
 boolean contains(String key); String getString(String key,String fallback); Editor edit();
 interface Editor {Editor putString(String key,String value);Editor remove(String key);boolean commit();}
}""",
    "android/os/Looper.java": """package android.os; public class Looper {
public static Looper getMainLooper(){return new Looper();}}""",
    "android/os/Handler.java": """package android.os; public class Handler {
 public Handler(Looper looper){} public void post(Runnable r){r.run();}}""",
    "dev/pgrazor/AccountProfiles.java": """package dev.pgrazor;
final class AccountProfiles {static android.content.SharedPreferences preferences(android.content.Context c,String s){return prefs;} static android.content.SharedPreferences prefs;}""",
    "dev/pgrazor/CollectionGoals.java": """package dev.pgrazor;
import java.util.*; final class CollectionGoals {static class Goal {}
static List<Goal> parse(String s){return new ArrayList<>();}
static String encode(List<Goal> goals){return "[]";}}""",
    "dev/pgrazor/CollectionStoreTest.java": """package dev.pgrazor;
import android.content.SharedPreferences;
class CollectionStoreTest {
 static class Prefs implements SharedPreferences {
  String value;boolean present,fail,throwOnce,readFailure;int commits;
  public boolean contains(String k){return present;}
  public String getString(String k,String fallback){if(readFailure)throw new IllegalStateException();return present?value:fallback;}
  public Editor edit(){return new Editor(){
   String next;boolean remove;
   public Editor putString(String k,String v){next=v;return this;}
   public Editor remove(String k){remove=true;return this;}
   public boolean commit(){
    value=next;present=!remove;commits++;
    if(throwOnce){throwOnce=false;throw new IllegalStateException();}
    if(fail){fail=false;return false;}return true;
   }
  };}
 }
 public static void main(String[] args){
  assert CollectionStore.goals(null)==null;
  Prefs p=new Prefs();AccountProfiles.prefs=p;p.readFailure=true;
  assert CollectionStore.goals(new android.content.Context())==null&&p.commits==0;
  p.readFailure=false;
  assert CollectionStore.goals(new android.content.Context())!=null;

  assert CollectionStore.write(p,"old")&&p.value.equals("old")&&p.commits==1;
  p.fail=true;assert !CollectionStore.write(p,"new")&&p.value.equals("old")&&p.present;
  p.throwOnce=true;assert !CollectionStore.write(p,"new")&&p.value.equals("old");
  p=new Prefs();p.fail=true;assert !CollectionStore.write(p,"new")&&!p.present;
  assert CollectionStore.write(p,"retry")&&p.value.equals("retry");
  System.out.println("PASS acknowledged goals, failed commit rollback, exceptions, absent key, retry");
 }
}""",
}


class CollectionStoreTests(unittest.TestCase):
    def test_failed_goal_writes_preserve_the_previous_list(self):
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix="collection-store-") as directory:
            work = Path(directory)
            sources = []
            for relative, text in STUBS.items():
                path = work / relative
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text, encoding="utf-8")
                sources.append(str(path))
            sources.append(str(ROOT / "src/dev/pgrazor/CollectionStore.java"))
            result = subprocess.run([str(compiler), "-d", str(work), *sources], capture_output=True, text=True, timeout=60)
            self.assertEqual(result.returncode, 0, result.stdout+result.stderr)
            result = subprocess.run([str(runtime), "-ea", "-cp", str(work), "dev.pgrazor.CollectionStoreTest"], capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout+result.stderr)

if __name__ == "__main__":
    unittest.main()
