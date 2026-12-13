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
public class TripTest{
 Activity a;MotionEngine e;AlertDialog d;View root;EditText count;Button start;
 @Before public void setup()throws Exception{
  PgAssets.usePayload(new File("itinerary-assets.zip"),new File("."));Control.setDarkTheme(true);
  Field f=Control.class.getDeclaredField("foreground");f.setAccessible(true);f.setBoolean(null,true);
  a=Robolectric.buildActivity(Activity.class).setup().get();
  e=Control.engine;e.stopAndForgetWalk();e.position(0,0);e.speed(5);
 }
 void step(int ms){ShadowLooper.idleMainLooper(ms,TimeUnit.MILLISECONDS);}
 @After public void cleanup(){if(d!=null)d.dismiss();step(100);e.stopAndForgetWalk();}
 void waitFor(BooleanSupplier done)throws Exception{for(int i=0;i<300;i++){step(4);if(done.getAsBoolean())return;Thread.sleep(5);}fail("timeout");}
 View popup(){return ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();}
 void toggle(){((CheckBox)WorldTest.find(root,"Round trip")).performClick();step(70);}
 void shot(View v,String label)throws Exception{step(220);v.jumpDrawablesToCurrentState();new UiTest().screenshot(v,"trip-"+label);}
 void load()throws Exception{
  d=AutoWalkDialog.show(a);root=d.getWindow().getDecorView();step(120);
  String pts="{\"points\":[{\"lat\":0.001,\"lon\":0.001},{\"lat\":0.002,\"lon\":-0.001},{\"lat\":0.0004,\"lon\":0.0005},{\"lat\":-0.001,\"lon\":0.001},{\"lat\":0.03,\"lon\":0.03}]}";
  Control.setMapPoiSnapshot(pts);step(1020);start=d.getButton(AlertDialog.BUTTON_POSITIVE);
  waitFor(()->start.isEnabled());count=(EditText)WorldTest.find(root,"50");assertNotNull(count);
 }
 void plan()throws Exception{
  toggle();count.setText("15");step(100);assertTrue(start.isEnabled());assertTrue(start.performClick());
  waitFor(()->popup()!=root&&WorldTest.find(popup(),"Walk in order")!=null);step(80);assertFalse(e.walking);
 }
 @Test public void returnHome()throws Exception{
  load();shot(root,"nearby");toggle();count.setText("15");shot(root,"minutes");
  toggle();assertEquals("50",count.getText().toString());plan();shot(popup(),"review");
  WorldTest.find(popup(),"Walk in order").performClick();waitFor(()->e.walking);
  assertTrue(e.routeProgress().finishMeters<=1250);
  assertFalse(e.routeProgress().looping);
  int k=0;boolean sawReturn=false;
  while(e.walking&&k++<3602){
   if(e.routeProgress().returning&&!sawReturn){
    assertEquals(4,e.routeProgress().numberedTotal);assertTrue(AutoWalkDialog.progressText(e.routeProgress()).startsWith("Back to start"));
    sawReturn=true;e.pause();assertTrue(e.interruptedWalk().returning);assertTrue(e.resumeWalk(e.interruptedWalk()));
    assertTrue(e.routeProgress().returning);
   }
   e.step(.25);
  }
  assertTrue(sawReturn);
  assertFalse(e.walking);assertEquals(0,e.latitude,0);assertEquals(0,e.longitude,0);
 }
 @Test public void speedChange()throws Exception{
  load();plan();e.speed(2);WorldTest.find(popup(),"Walk in order").performClick();step(300);
  assertFalse(e.walking);assertTrue(d.isShowing());
 }
 @Test public void moved()throws Exception{
  load();plan();e.position(.1,0);WorldTest.find(popup(),"Walk in order").performClick();step(300);
  assertFalse(e.walking);assertTrue(d.isShowing());
 }
 @Test @Config(qualifiers="w320dp-h540dp-mdpi") public void validation()throws Exception{
  load();shot(root,"small");toggle();assertFalse(start.isEnabled());count.setText("1441");assertFalse(start.isEnabled());
  e.speed(0);count.setText("10");step(100);assertFalse(start.isEnabled());shot(root,"paused");
 }
 @Test public void tooShort()throws Exception{
  load();toggle();count.setText("1");start.performClick();step(150);
  waitFor(()->start.isEnabled());assertFalse(e.walking);assertTrue(d.isShowing());
 }
}
