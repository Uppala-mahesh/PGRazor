package dev.pgrazor;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.app.*;
import java.io.*;
import java.lang.reflect.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import java.util.*;import java.net.*;import java.nio.file.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;import java.util.function.*;import android.os.SystemClock;
@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE,sdk=34,qualifiers="w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RecorderTest {
 Activity a;AlertDialog d;MotionEngine e;
 void foreground(boolean b)throws Exception{Field f=Control.class.getDeclaredField("foreground");f.setAccessible(true);f.setBoolean(null,b);}
 @Before public void setup()throws Exception{
  PgAssets.usePayload(new File("itinerary-assets.zip"),new File("."));Control.setDarkTheme(true);
  Control.recorder.clear();e=Control.engine;e.stopAndForgetWalk();e.position(0,0);e.speed(5);foreground(true);
  a=Robolectric.buildActivity(Activity.class).setup().get();
 }
 void step(int ms){ShadowLooper.idleMainLooper(ms,TimeUnit.MILLISECONDS);}
 @After public void cleanup(){Control.recorder.clear();for(Dialog w:ShadowDialog.getShownDialogs())if(w.isShowing())w.dismiss();step(50);e.stopAndForgetWalk();}
 View root(){return ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();}
 View find(View v,String key){
  if(v instanceof TextView&&((TextView)v).getText().toString().startsWith(key)&&v.getVisibility()==View.VISIBLE)return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View b=find(g.getChildAt(i),key);if(b!=null)return b;}}return null;
 }
 void click(String key){View b=key.equals("Resume")?ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE):find(root(),key);assertNotNull(key,b);assertTrue(b.isEnabled());assertTrue(b.performClick());step(120);}
 void snap(String name)throws Exception{step(240);new UiTest().screenshot(root(),"walk-"+name);}

 void open()throws Exception{WalkRecorderDialog.show(a);step(170);}
 void begin()throws Exception{
  d=AutoWalkDialog.show(a);step(130);click("Record a walk");snap("rec-start");click("Start recording");
  assertTrue(Control.recorder.active());assertFalse(e.walking);assertTrue(AutomationPanel.overlay().text.startsWith("Recording"));
 }
 void walk(double x,double y){
  e.enabled=true;e.speed(9);e.input(x,y);for(int i=0;i<100;i++)Control.stepMotion(.2,true);e.stopManualMotion();
 }
 void record()throws Exception{
  begin();open();click("Mark this stop");walk(1,0);open();snap("rec-live");click("Mark this stop");
  walk(0,1);open();click("Mark this stop");walk(-1,0);
  open();click("Finish recording");snap("rec-done");assertFalse(Control.recorder.active());assertEquals(3,Control.recorder.marks());
 }
 void toggle(String name){CheckBox b=(CheckBox)find(root(),name);b.performClick();step(110);assertTrue(b.isChecked());}
 @Test public void reverse()throws Exception{
  record();toggle("Use marked stops only");toggle("Reverse direction");snap("rec-marks");
  click("Preview on map");for(int i=0;i<80&&find(root(),"3 stops")==null;i++){step(60);Thread.sleep(12);}
  assertNotNull(find(root(),"3 stops"));click("Stops");snap("rec-reverse");
  assertNotNull(find(root(),"1. Stop 3"));assertFalse(e.walking);
 }
 @Test public void stored()throws Exception{
  Control.setDarkTheme(false);record();toggle("Reverse direction");click("Save to routes");snap("rec-save");
  ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  GpxStore store=new GpxStore(a);for(int i=0;i<100&&store.list().isEmpty();i++){step(50);Thread.sleep(12);}
  GpxRoute back=store.load(store.list().get(0).id);assertEquals("Stop 1",back.pointName(back.size()-1));
  assertEquals(Control.recorder.size(),back.size());assertFalse(e.walking);
 }
 @Test @Config(qualifiers="w320dp-h560dp-mdpi") public void jump()throws Exception{
  begin();walk(1,0);Control.teleport(40,42);assertFalse(Control.recorder.active());
  open();snap("rec-jump");assertNotNull(find(root(),"Teleport detected"));
  assertEquals(50,Control.recorder.distance(),.1);assertEquals(0,Control.recorder.route(false,false).points()[1][0],.000001);
  click("Discard recording");ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();step(90);
  assertFalse(Control.recorder.present());
 }
 @Test public void background()throws Exception{
  begin();walk(1,0);Control.suspendForBackground();assertFalse(Control.recorder.active());
  assertTrue(Control.recorder.present());assertEquals(50,Control.recorder.distance(),.1);
 }
}
