"""Exercise actual OverlayDrag gesture and listener logic with small host view doubles."""
from pathlib import Path
import subprocess
import tempfile
import unittest
from test_control_java import java_tools

ROOT = Path(__file__).resolve().parents[1]
STUBS = {
    'android/content/Context.java': '''package android.content;
public class Context { public Context getApplicationContext(){return this;} }
''',
    'android/content/SharedPreferences.java': '''package android.content;
public class SharedPreferences {
    public boolean contains(String key){return false;}
    public float getFloat(String key,float fallback){return fallback;}
    public SharedPreferences edit(){return this;}
    public SharedPreferences putFloat(String key,float value){return this;}
    public void apply(){}
}
''',
    'android/graphics/Rect.java': '''package android.graphics;
public class Rect {
    public int left=0,top=0,right=360,bottom=640;
    public int width(){return right-left;} public int height(){return bottom-top;}
}
''',
    'android/view/MotionEvent.java': '''package android.view;
public class MotionEvent {
    public static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5;
    private final int action,x,y;
    public MotionEvent(int action,int x,int y){this.action=action;this.x=x;this.y=y;}
    public int getActionMasked(){return action;}
    public float getRawX(){return x;} public float getRawY(){return y;}
}
''',
    'android/view/ViewConfiguration.java': '''package android.view;
public class ViewConfiguration {
    public static ViewConfiguration get(android.content.Context c){return new ViewConfiguration();}
    public int getScaledTouchSlop(){return 8;}
}
''',
    'android/view/View.java': '''package android.view;
public class View {
    public interface OnTouchListener {boolean onTouch(View view,MotionEvent event);}
    public interface OnLayoutChangeListener {
        void changed(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob);
    }
    public static class Resources { public Metrics getDisplayMetrics(){return new Metrics();} }
    public static class Metrics { public float density=1; }
    private OnTouchListener listener;
    private float x,y;
    public int clicks;
    public boolean send(MotionEvent event){return listener!=null&&listener.onTouch(this,event);}
    public boolean hasTouchListener(){return listener!=null;}
    public void setOnTouchListener(OnTouchListener l){listener=l;}
    public android.content.Context getContext(){return new android.content.Context();}
    public Resources getResources(){return new Resources();}
    public void setEnabled(boolean enabled){} public boolean isEnabled(){return true;}
    public void setElevation(float elevation){}
    public void post(Runnable runnable){runnable.run();}
    public void getLocationOnScreen(int[] out){}
    public void addOnLayoutChangeListener(OnLayoutChangeListener l){}
    public void removeOnLayoutChangeListener(OnLayoutChangeListener l){}
    public void setPressed(boolean pressed){}
    public boolean performClick(){clicks++;return true;}
    public void setX(float value){x=value;} public void setY(float value){y=value;}
    public float getX(){return x;} public float getY(){return y;}
    public float getScaleX(){return 1;} public float getScaleY(){return 1;}
    public int getWidth(){return 100;} public int getHeight(){return 100;}
}
''',
    'android/view/ViewGroup.java': 'package android.view; public class ViewGroup extends View {}',
    'dev/pgrazor/Dependencies.java': '''package dev.pgrazor;
class AccountProfiles {
    static android.content.SharedPreferences preferences(android.content.Context c,String name){
        return new android.content.SharedPreferences();
    }
}
class Control { static void event(String tag,String text){} }
class UiViewport {
    static android.graphics.Rect bounds(android.view.ViewGroup p){return new android.graphics.Rect();}
}
''',
}


class OverlayDragHandleJavaTests(unittest.TestCase):
    def test_separate_handle(self):
        javac, java = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-overlay-handle-') as directory:
            work = Path(directory)
            files = []
            for name, body in STUBS.items():
                target = work / name
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(body, encoding='utf-8')
                files.append(target)
            files += [ROOT / 'src/dev/pgrazor/OverlayDrag.java', ROOT / 'src/dev/pgrazor/UiViewportPolicy.java',
                      ROOT / 'test/OverlayDragHandleTest.java']
            compiled = subprocess.run([str(javac), '-d', str(work), *map(str, files)],
                                      capture_output=True, text=True, timeout=30)
            self.assertEqual(compiled.returncode, 0, compiled.stdout + compiled.stderr)
            run = subprocess.run([str(java), '-cp', str(work), 'dev.pgrazor.OverlayDragHandleTest'],
                                 capture_output=True, text=True, timeout=15)
            self.assertEqual(run.returncode, 0, run.stdout + run.stderr)
