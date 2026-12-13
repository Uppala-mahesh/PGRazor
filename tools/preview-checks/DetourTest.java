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
public class DetourTest {
 Activity a;MotionEngine e;AtomicLong ready;AlertDialog d;View root,map;
 @Before public void setup()throws Exception{
  PgAssets.usePayload(new File("itinerary-assets.zip"),new File("."));Control.setDarkTheme(true);
  Field f=MapTileSource.class.getDeclaredField("SERVICE_READY");f.setAccessible(true);ready=(AtomicLong)f.get(null);ready.set(SystemClock.elapsedRealtime()+600000);
  f=Control.class.getDeclaredField("foreground");f.setAccessible(true);f.setBoolean(null,true);
  a=Robolectric.buildActivity(Activity.class).setup().get();
  e=Control.engine;e.stopAndForgetWalk();e.position(37.781,-122.405);e.speed(5);
  e.walkUserRoute(new double[][]{{37.781,-122.405},{37.784,-122.402},{37.779,-122.396}},true);
 }
 void step(int ms){ShadowLooper.idleMainLooper(ms,TimeUnit.MILLISECONDS);}
 void open(){
  d=WorldMapDialog.show(a,e.latitude,e.longitude,(x,y)->{fail();return false;},(x,y)->{fail();return false;},(r,l)->false);
  root=d.getWindow().getDecorView();step(150);map=WorldTest.find(root,"MapView");assertNotNull(map);
 }
 @After public void cleanup(){if(d!=null)d.dismiss();step(100);e.stopAndForgetWalk();ready.set(0);}
 View popup(){return ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();}
 void click(View v,String label){View b=WorldTest.find(v,label);assertNotNull(label,b);assertTrue(label,b.isShown());assertTrue(label,b.isEnabled());if(b instanceof CheckBox){CheckBox box=(CheckBox)b;boolean old=box.isChecked();box.performClick();assertTrue(label,old!=box.isChecked());}else assertTrue(label,b.performClick());step(180);}
 void pin(int x,int y){for(int action:new int[]{0,1})map.dispatchTouchEvent(MotionEvent.obtain(5,10,action,x,y,0));step(90);}
 void shot(View v,String label)throws Exception{step(250);new UiTest().screenshot(v,"detour-"+label);}
 void apply(){click(popup(),"Apply");}
 @Test public void visit()throws Exception{
  open();long token=e.activeRouteToken();pin(102,265);shot(root,"pin");click(root,"Detour");shot(popup(),"preview");
  assertTrue(e.routeProgress().detours.isEmpty());click(popup(),"Cancel");assertTrue(e.routeProgress().detours.isEmpty());
  click(root,"Detour");apply();assertEquals(token,e.activeRouteToken());assertEquals(1,e.routeProgress().detours.size());assertEquals(2,e.routeProgress().next);
  pin(255,430);click(root,"Detour");shot(popup(),"queue");click(popup(),"Move D2 earlier");apply();assertEquals(2,e.routeProgress().detours.size());shot(root,"path");
  click(root,"Manage walk");click(popup(),"Clear all");click(popup(),"Cancel");assertEquals(2,e.routeProgress().detours.size());
  click(root,"Next stop");assertEquals(e.targetLatitude,(double)UiTest.field(map,"latitude"),0);assertEquals(token,e.activeRouteToken());
 }
 MotionEngine.Detour point(double lat,String name){return new MotionEngine.Detour(lat,-122.405,name);}
 void prepare(){
  assertTrue(e.editWalk(e.routeProgress(),Arrays.asList(point(37.784,"North gate"),point(37.779,"South gate"),point(37.783,"Garden")),false));
  d=AutoWalkDialog.show(a);root=d.getWindow().getDecorView();step(150);
 }
 @Test public void manage()throws Exception{
  Control.setDarkTheme(false);prepare();shot(root,"auto");click(root,"Manage walk");shot(popup(),"manage");
  click(popup(),"Shorten");click(popup(),"Remove D3");click(popup(),"Stop after this lap");apply();
  assertEquals(2,e.routeProgress().detours.size());assertTrue(e.routeProgress().finishLap);
  click(root,"Stop auto-walk");assertTrue(e.interruptedWalk().finishLap);click(root,"Resume loop  ·  Stop 2 of 3");shot(popup(),"resume");
  click(popup(),"Resume");assertTrue(e.walking);assertEquals(2,e.routeProgress().detours.size());assertTrue(e.routeProgress().finishLap);
 }
 @Test public void stale()throws Exception{
  prepare();click(root,"Manage walk");click(popup(),"Clear all");
  e.walkTo(1,2);step(1200);assertFalse(WorldTest.find(popup(),"Apply").isEnabled());assertEquals(1,e.targetLatitude,0);
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void landscape()throws Exception{
  open();pin(197,129);shot(root,"land");click(root,"Detour");shot(popup(),"land-review");apply();assertEquals(1,e.routeProgress().detours.size());
 }
 @Test public void excludes()throws Exception{
  e.walkRoute(new double[][]{{1,1}},true);open();pin(110,260);assertFalse(WorldTest.find(root,"Detour").isShown());
 }
}
