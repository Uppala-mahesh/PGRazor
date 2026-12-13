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
public class ItineraryTest {
 Activity a;AlertDialog d;MotionEngine e;
 void foreground(boolean b)throws Exception{Field f=Control.class.getDeclaredField("foreground");f.setAccessible(true);f.setBoolean(null,b);}
 @Before public void setup()throws Exception{
  PgAssets.usePayload(new File("itinerary-assets.zip"),new File("."));Control.setDarkTheme(true);
  e=Control.engine;e.stopAndForgetWalk();e.position(0,0);e.speed(5);foreground(true);
  a=Robolectric.buildActivity(Activity.class).setup().get();
 }
 void step(int ms){ShadowLooper.idleMainLooper(ms,TimeUnit.MILLISECONDS);}
 @After public void cleanup(){for(Dialog w:ShadowDialog.getShownDialogs())if(w.isShowing())w.dismiss();step(50);e.stopAndForgetWalk();}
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
 void waitFor(BooleanSupplier ok)throws Exception{for(int n=0;n<120;n++){step(80);if(ok.getAsBoolean())return;Thread.sleep(10);}fail("timed out");}
 GpxRoute tokyo()throws Exception{
   try(InputStream in=PgAssets.open(a,"pgrazor/tours/community.gpx")){
    GpxRoute g=GpxCodec.read(in,"Tokyo").get(0);
    return new GpxRoute(g.name,Arrays.copyOf(g.points(),7),Arrays.copyOf(g.pointNames(),7));
   }
 }
 void prepare(boolean loop)throws Exception{
   GpxRoute route=tokyo();double[][] p=route.points();e.position(p[0][0],p[0][1]);
   Control.startAutoWalk(p,loop);e.numberRoute(0,route.name,route.pointNames());
   assertTrue(e.editWalk(e.routeProgress(),Arrays.asList(new MotionEngine.Detour(35.675,139.812,"Park entrance")),false));
 }
 @Test public void visible()throws Exception{
  prepare(true);d=AutoWalkDialog.show(a);step(120);snap("menu");click("Upcoming stops");snap("upcoming");
  assertTrue(e.walking);assertNotNull(find(root(),"Park entrance"));assertNotNull(find(root(),"Lap end"));
  click("Save remaining");snap("save-confirm");
  ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();step(120);snap("save-as");
  assertNotNull(find(root(),"All Japan · remaining"));
  ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();step(120);
  GpxStore store=new GpxStore(a);
  waitFor(()->{try{return !store.list().isEmpty();}catch(Exception bad){return false;}});
  GpxRoute back=store.load(store.list().get(0).id);
  assertEquals(8,back.size());assertEquals("Koto City Hall",back.pointName(7));assertEquals("Park entrance",back.pointName(0));assertTrue(e.walking);
 }
 @Test public void stale()throws Exception{
  prepare(false);WalkItineraryDialog.show(a);step(180);AlertDialog parent=ShadowAlertDialog.getLatestAlertDialog();
  click("Save remaining");AlertDialog confirm=ShadowAlertDialog.getLatestAlertDialog();
  assertTrue(e.editWalk(e.routeProgress(),Collections.emptyList(),false));
  confirm.getButton(AlertDialog.BUTTON_POSITIVE).performClick();step(1050);
  assertSame(confirm,ShadowAlertDialog.getLatestAlertDialog());assertFalse(confirm.isShowing());assertTrue(parent.isShowing());
  assertEquals(6,UiTest.find(parent.getWindow().getDecorView(),ListView.class).getCount());
  e.walkTo(1,1);step(1100);assertFalse(parent.isShowing());
 }
 @Test @Config(qualifiers="w320dp-h560dp-mdpi") public void interrupted()throws Exception{
  Control.setDarkTheme(false);prepare(false);e.pause();d=AutoWalkDialog.show(a);step(120);
  click("Upcoming stops");snap("interrupted");assertNotNull(find(root(),"Interrupted"));assertFalse(e.walking);
  ListView l=UiTest.find(root(),ListView.class);l.performItemClick(l.getChildAt(0),0,0);step(140);
  assertNotNull(find(root(),"Park entrance"));assertNotNull(find(root(),"Save favorite"));assertFalse(e.walking);
  assertNotNull(e.interruptedWalk());
 }
 @Test public void fromTour()throws Exception{
  GpxRoute g=tokyo();double[][] points=g.points();e.position(points[0][0],points[0][1]);
  d=WorldMapDialog.showGpx(a,g);
  waitFor(()->find(root(),"Start route")!=null&&find(root(),"Start route").isEnabled());
  click("Start route");assertTrue(e.routeProgress().userWalk);assertEquals(g.pointName(1),e.routeProgress().nextName);
  e.pause();assertNotNull(e.interruptedWalk());assertTrue(e.resumeWalk(e.interruptedWalk()));
  assertEquals(g.pointName(1),e.routeProgress().nextName);
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void wide()throws Exception{
  prepare(false);e.speed(0);WalkItineraryDialog.show(a);step(150);snap("upcoming-wide");
  assertNotNull(find(root(),"Paused"));assertTrue(UiTest.find(root(),ListView.class).getHeight()>120);
 }
 @Test public void exportFile()throws Exception{
  prepare(true);WalkItineraryDialog.show(a);step(140);click("Export GPX");snap("export");
  ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();step(100);
  GpxDocuments picker=(GpxDocuments)a.getFragmentManager().findFragmentByTag("pgrazor-gpx-documents");assertNotNull(picker);
  android.net.Uri uri=android.net.Uri.parse("content://pgrazor.tests/remainder.gpx");
  ByteArrayOutputStream data=new ByteArrayOutputStream();
  Shadows.shadowOf(a.getContentResolver()).registerOutputStream(uri,data);
  picker.onActivityResult(0x6778,Activity.RESULT_OK,new android.content.Intent().setData(uri));step(200);
  waitFor(()->data.size()>0);
  GpxRoute copy=GpxCodec.read(new ByteArrayInputStream(data.toByteArray()),"GPX").get(0);
  assertEquals(8,copy.size());assertEquals("Koto City Hall",copy.pointName(7));assertEquals("Park entrance",copy.pointName(0));
 }
 @Test public void arrivalWhileConfirming()throws Exception{
  Control.startAutoWalk(new double[][]{{0,.000001}},false);WalkItineraryDialog.show(a);step(160);
  AlertDialog itinerary=ShadowAlertDialog.getLatestAlertDialog();click("Save remaining");
  AlertDialog confirm=ShadowAlertDialog.getLatestAlertDialog();assertTrue(confirm.isShowing());
  e.step(.25);step(1100);assertFalse(itinerary.isShowing());assertFalse(confirm.isShowing());
 }
 @Test public void liveMap()throws Exception{
  prepare(false);
  d=WorldMapDialog.show(a,e.latitude,e.longitude,(x,y)->false,(x,y)->false,(r,l)->false);
  step(350);click("Detour ·");assertNotNull(find(root(),"Next · Detour"));assertTrue(e.walking);
 }
 void closest(boolean loop)throws Exception{
  GpxRoute route=tokyo();double[][] pts=route.points();e.position(pts[2][0],pts[2][1]);
  Field pending=AutoWalkDialog.class.getDeclaredField("pendingGpx");pending.setAccessible(true);pending.set(null,route);
  try{
   d=AutoWalkDialog.show(a);step(120);if(loop){CheckBox box=(CheckBox)find(root(),"Loop route");box.performClick();step(80);assertTrue(box.isChecked());}
   assertTrue(d.getButton(AlertDialog.BUTTON_POSITIVE).performClick());step(200);
   assertNotNull(find(root(),"Walk from the closest point"));click("Walk from the closest point");
   assertTrue(e.walking);assertEquals(4,e.routeProgress().next);assertEquals(route.pointName(3),e.routeProgress().nextName);
   WalkItinerary view=WalkItinerary.read(e);assertEquals(loop?7:4,view.size());
   assertEquals(route.pointName(loop?2:6),view.title(view.size()-1));
   WalkItineraryDialog.show(a);step(150);snap(loop?"rotated":"remaining");
  }finally{pending.set(null,null);}
 }
 @Test public void closestLoop()throws Exception{closest(true);}
 @Test public void closestOnce()throws Exception{closest(false);}
 @Test public void atLimit()throws Exception{
  double[][] pts=new double[5000][2];for(int i=0;i<pts.length;i++){pts[i][0]=35.5;pts[i][1]=139+i*.00001;}
  e.position(35.4999,139);Control.startAutoWalk(pts,true);
  WalkItineraryDialog.show(a);step(140);
  AlertDialog current=ShadowAlertDialog.getLatestAlertDialog();ListView l=UiTest.find(root(),ListView.class);
  assertEquals(5001,l.getCount());assertTrue(l.getChildCount()<20);
  click("Save remaining");assertSame(current,ShadowAlertDialog.getLatestAlertDialog());
  assertTrue(ShadowToast.getTextOfLatestToast().contains("1 more point"));
  e.position(35.5,139);e.step(.01);step(1100);assertEquals(5000,l.getCount());
  l.setSelection(4999);step(200);assertNotNull(find(root(),"Lap end"));
 }
}
