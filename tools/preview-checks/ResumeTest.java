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
public class ResumeTest {
 Activity a;AlertDialog d;MotionEngine e;
 void foreground(boolean b)throws Exception{Field f=Control.class.getDeclaredField("foreground");f.setAccessible(true);f.setBoolean(null,b);}
 @Before public void setup()throws Exception{
  PgAssets.usePayload(new File("itinerary-assets.zip"),new File("."));Control.setDarkTheme(true);
  e=Control.engine;e.stopAndForgetWalk();e.position(0,0);e.speed(5);foreground(true);
  a=Robolectric.buildActivity(Activity.class).setup().get();
 }
 void step(int ms){ShadowLooper.idleMainLooper(ms,TimeUnit.MILLISECONDS);}
 @After public void cleanup(){if(d!=null)d.dismiss();step(50);e.stopAndForgetWalk();}
 View root(){return ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();}
 View find(View v,String key){
  if(v instanceof TextView&&((TextView)v).getText().toString().startsWith(key)&&v.getVisibility()==View.VISIBLE)return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View b=find(g.getChildAt(i),key);if(b!=null)return b;}}return null;
 }
 void click(String key){View b=key.equals("Resume")?ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE):find(root(),key);assertNotNull(key,b);assertTrue(b.isEnabled());assertTrue(b.performClick());step(120);}
 void snap(String name)throws Exception{step(240);new UiTest().screenshot(root(),"walk-"+name);}
 void open(boolean loop)throws Exception{
  Control.startAutoWalk(new double[][]{{0,0},{0,.001},{0,.005}},loop);e.numberRoute(2,loop?3:5);
  e.pause();d=AutoWalkDialog.show(a);step(100);assertFalse(e.walking);
 }
 @Test public void resume()throws Exception{
  open(false);snap("offer");click("Resume walk");snap("review");
  assertNotNull(find(root(),"Stop 4 of 5"));assertFalse(e.walking);
  click("Resume");assertTrue(e.walking);assertFalse(d.isShowing());assertEquals(4,WorldMapDialog.shownStop(e.routeSnapshot(),1));
  assertEquals(.001,e.targetLongitude,0);
 }
 @Test public void forget()throws Exception{
  Control.setDarkTheme(false);open(true);click("Resume loop");snap("loop");
  assertNotNull(find(root(),"Stop 1 of 3"));click("Forget");assertNull(e.interruptedWalk());assertFalse(e.walking);
 }
 @Test public void readiness()throws Exception{
  open(false);click("Resume walk");foreground(false);click("Resume");assertFalse(e.walking);assertNotNull(e.interruptedWalk());assertTrue(d.isShowing());
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void small()throws Exception{
  open(false);snap("small");assertTrue(find(root(),"Resume walk").isShown());
 }
 @Test public void stopOnly()throws Exception{
  Control.startAutoWalk(new double[][]{{0,0},{0,.001},{0,.005}},false);
  d=AutoWalkDialog.show(a);step(200);snap("active");click("Stop auto-walk");assertFalse(e.walking);assertNotNull(e.interruptedWalk());
 }
 @Test public void live()throws Exception{
  FrameLayout host=new FrameLayout(a);a.setContentView(host);step(100);
  Pad pad=new Pad(a);
  try{
   Control.startAutoWalk(new double[][]{{0,0},{0,.001},{0,.005}},true);step(900);
   TextView pill=(TextView)UiTest.field(pad,"automationStatus");
   assertTrue(pill.isShown());assertTrue(pill.getText().toString(),pill.getText().toString().contains("Lap 1 · Stop 2/3"));
   new UiTest().screenshot(a.getWindow().getDecorView(),"walk-overlay");
   float initial=pill.getY();
   for(int event:new int[]{0,2,1}){pill.dispatchTouchEvent(MotionEvent.obtain(5,10,event,12,event==0?10:-140,0));step(10);}
   assertTrue(Math.abs(initial-pill.getY())>50);assertTrue(e.walking);
   e.speed(0);step(800);assertTrue(pill.getText().toString().contains("Paused"));
   new UiTest().screenshot(a.getWindow().getDecorView(),"walk-moved");
   pill.performClick();step(100);d=ShadowAlertDialog.getLatestAlertDialog();
   assertTrue(d.isShowing());assertNotNull(find(root(),"Lap 1"));snap("paused");click("Stop auto-walk");step(800);assertFalse(pill.isShown());
  }finally{pad.close();}
 }
 @Test public void track()throws Exception{
  Field f=MapTileSource.class.getDeclaredField("SERVICE_READY");f.setAccessible(true);AtomicLong ready=(AtomicLong)f.get(null);ready.set(SystemClock.elapsedRealtime()+600000);
  try{
   e.position(37.781,-122.405);
   double[][] path=new double[5000][2];path[0]=new double[]{37.781,-122.405};path[1]=new double[]{37.781001,-122.405};
   for(int i=2;i<path.length;i++)path[i]=new double[]{37.783+i*.00001,-122.405};
   e.walkUserRoute(path,false);
   d=WorldMapDialog.show(a,e.latitude,e.longitude,(x,y)->false,(x,y)->false,(r,l)->false);step(200);
   View map=WorldTest.find(root(),"MapView");Object original=UiTest.field(map,"route");
   assertEquals(1,UiTest.field(map,"routeVisited"));e.step(.25);step(2150);
   assertSame(original,UiTest.field(map,"route"));assertEquals(2,UiTest.field(map,"routeVisited"));assertNotNull(find(root(),"Stop 3/5000"));
   e.walkUserRoute(new double[][]{{37.784,-122.403},{37.779,-122.398},{37.781,-122.409}},true);step(2100);
   assertNotSame(original,UiTest.field(map,"route"));assertNotNull(find(root(),"Lap 1"));snap("map");
   assertFalse((boolean)UiTest.field(map,"hasSelection"));long token=e.activeRouteToken();
   click("Next stop");assertEquals(37.784,(double)UiTest.field(map,"latitude"),0);
   assertFalse((boolean)UiTest.field(map,"hasSelection"));assertEquals(token,e.activeRouteToken());
   assertTrue(WorldTest.find(root(),"Previous map view").performClick());step(100);
   e.stop();step(2100);assertTrue(((List<?>)UiTest.field(map,"route")).isEmpty());
  }finally{ready.set(0);}
 }
 @Test public void excludes()throws Exception{
  e.walkTo(1,1);assertNull(AutomationPanel.overlay());e.walkRoute(new double[][]{{1,1}},false);assertNull(AutomationPanel.overlay());
  e.walkUserRoute(new double[][]{{1,1}},false);assertNotNull(AutomationPanel.overlay());e.stop();assertNull(AutomationPanel.overlay());
 }
 void waitFor(BooleanSupplier done)throws Exception{for(int i=0;i<300;i++){step(4);if(done.getAsBoolean())return;Thread.sleep(6);}fail("timeout");}
 String spots(){
  return "{'points':[{'lat':0,'lon':-.001},{'lat':0,'lon':.0004},{'lat':0,'lon':.002},{'lat':0,'lon':-.007},{'lat':0,'lon':.004},{'lat':0,'lon':.004},{'lat':0,'lon':.02,'kind':'station'}]}".replace("'","\"").replace(":. ",":0.");
 }
 void load(String value)throws Exception{
  d=AutoWalkDialog.show(a);step(100);Control.setMapPoiSnapshot(value);step(1000);
  waitFor(()->find(root(),"Preview").isEnabled());assertFalse(e.walking);
 }
 void preview()throws Exception{
  click("Preview");waitFor(()->find(root(),"Walk in order")!=null);step(150);assertFalse(e.walking);
 }
 @Test public void inspectNearby()throws Exception{
  load(spots());assertNotNull(find(root(),"Only 5 available."));snap("nearby");preview();snap("compare");
  assertNotNull(find(root(),"Shorter walk"));assertNull(find(root(),"Apply"));
  click("Walk in order");waitFor(()->e.walking);assertEquals(5,e.routeProgress().total);
  assertTrue(e.routeProgress().finishMeters<1800);assertFalse(d.isShowing());
 }
 @Test public void defaultCount()throws Exception{
  load(spots());click("Start");waitFor(()->e.walking);assertEquals(5,e.routeProgress().total);
  assertEquals(.0004,e.targetLongitude,1e-8);
 }
 @Test public void oneStop()throws Exception{
  load(spots());EditText input=(EditText)find(root(),"50");input.setText("0");step(30);assertFalse(find(root(),"Preview").isEnabled());
  input.setText("1");step(30);preview();assertNotNull(find(root(),"Walk to one stop"));click("Walk in order");waitFor(()->e.walking);assertEquals(1,e.routeProgress().total);
 }
 @Test public void stale()throws Exception{
  load(spots());preview();Control.setMapPoiSnapshot("{\"points\":[]}");click("Walk in order");
  step(1000);assertFalse(e.walking);assertTrue(d.isShowing());assertFalse(d.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
 }
 @Test public void metadata()throws Exception{
  load(spots());preview();Control.setMapPoiSnapshot(spots().replace("points","other\":12,\"points"));
  click("Walk in order");waitFor(()->e.walking);assertEquals(5,e.routeProgress().total);
 }
 @Test public void movementChanged()throws Exception{
  load(spots());preview();e.walkTo(1,1);click("Walk in order");step(300);
  assertEquals(1,e.targetLongitude,0);assertTrue(d.isShowing());
 }
 @Test public void expiry()throws Exception{
  load(spots());preview();step(11500);click("Walk in order");assertFalse(e.walking);assertTrue(d.isShowing());
 }
 @Test public void closedBeforeStart()throws Exception{
  load(spots());d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();d.dismiss();step(2000);assertFalse(e.walking);
 }
}
