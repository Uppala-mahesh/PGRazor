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
public class BuilderTest {
 Activity a;View root,map;AlertDialog d;
 AtomicLong ready;boolean accept;int starts;double[][] route;boolean looping;
 @Before public void setup()throws Exception{
  PgAssets.usePayload(new File("itinerary-assets.zip"),new File("."));
  Control.setDarkTheme(true);Control.engine.stop();Control.engine.latitude=37.781;Control.engine.longitude=-122.405;
  a=Robolectric.buildActivity(Activity.class).setup().get();
  Field f=MapTileSource.class.getDeclaredField("SERVICE_READY");f.setAccessible(true);ready=(AtomicLong)f.get(null);ready.set(SystemClock.elapsedRealtime()+600000);
 }
 @After public void finish()throws Exception{if(d!=null)d.dismiss();step(10);ready.set(0);Control.engine.stop();}
 void step(int ms){ShadowLooper.idleMainLooper(ms,TimeUnit.MILLISECONDS);}
 void waitFor(BooleanSupplier done)throws Exception{
  for(int i=0;i<300;i++){step(2);if(done.getAsBoolean())return;Thread.sleep(10);}fail("Timeout");
 }
 View find(View v,String key){return WorldTest.find(v,key);}
 View get(String key){return find(root,key);}
 void click(View v,String key){View t=find(v,key);assertNotNull(key,t);assertTrue(key,t.isEnabled());if(t instanceof CheckBox){boolean before=((CheckBox)t).isChecked();t.performClick();assertNotEquals(before,((CheckBox)t).isChecked());}else assertTrue(key,t.performClick());step(50);}
 void click(String key){click(root,key);}
 void snap(View v,String name)throws Exception{step(360);if(name.startsWith("compare-")){
  for(String key:new String[]{"Current order","Same loop","Nearest next","Shorter walk"}){
    RadioButton b=option(v,key);if(b!=null)b.jumpDrawablesToCurrentState();
  }
 }new UiTest().screenshot(v,name);}
 void tap(int x,int y){
  for(int action:new int[]{0,1}){long t=SystemClock.uptimeMillis();MotionEvent ev=MotionEvent.obtain(t,t,action,x,y,0);map.dispatchTouchEvent(ev);ev.recycle();}
  step(20);
 }
 boolean contains(View v,String key){
  if(v instanceof TextView&&((TextView)v).getText().toString().contains(key))return true;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++)if(contains(group.getChildAt(i),key))return true;}
  return false;
 }
 void open()throws Exception{
  d=WorldMapDialog.show(a,37.781,-122.405,(x,y)->{fail("move");return false;},(x,y)->{fail();return false;},
    (points,loop)->{starts++;route=points;looping=loop;return accept;});
  root=d.getWindow().getDecorView();step(60);map=get("MapView");
  click("Open route builder");waitFor(()->get("GPX").isEnabled());step(20);
 }
 void add(int x,int y){tap(x,y);click("Add stop");}
 View child(){return ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();}
 File folder(){return AccountProfiles.file(a,"pgrazor-gpx-routes-v1");}
 RouteDraft disk()throws Exception{return new RouteDraftStore(folder()).load();}
 @Test public void restore()throws Exception{
  open();assertFalse(get("Add stop").isEnabled());assertFalse(get("Start route").isEnabled());
  add(110,202);assertFalse(get("Start route").isEnabled());click("Add stop");assertFalse(get("Start route").isEnabled());
  add(250,272);add(218,380);add(88,348);click("Loop");waitFor(()->contains(root,"Saved"));
  assertTrue(get("Start route").isEnabled());snap(root,"builder");RouteDraft before=disk();assertEquals(4,before.size());assertTrue(before.loop);
  d.dismiss();step(30);open();assertEquals(0,starts);assertTrue(((CheckBox)get("Loop")).isChecked());
  assertTrue(contains(root,"Restored"));snap(root,"restored");
  Method py=map.getClass().getDeclaredMethod("projectY",double.class);py.setAccessible(true);
  int[] nav=new int[2],origin=new int[2];
  get("Center on my location").getLocationInWindow(nav);map.getLocationInWindow(origin);
  for(int i=0;i<before.size();i++){
   float y=(float)py.invoke(map,before.lat(i));assertTrue("stop "+i+" behind controls at "+y,y>70&&y+16<nav[1]-origin[1]);
  }
  click("Stops");View list=child();snap(list,"edit-stops");
  click(list,"Move stop 1 down");click(list,"Remove stop 3");click(list,"Reverse");click(list,"Done");
  waitFor(()->contains(root,"Saved"));
  assertTrue(Arrays.deepEquals(before.move(0,1).remove(2).reverse().route().points(),disk().route().points()));
  click("Undo");click("Undo");click("Undo");waitFor(()->contains(root,"Saved"));
  assertTrue(Arrays.deepEquals(before.route().points(),disk().route().points()));
  click("Clear");click(child(),"Keep draft");assertTrue(get("Start route").isEnabled());
  click("Clear");click(child(),"Clear");assertFalse(get("Start route").isEnabled());click("Undo");assertTrue(get("Start route").isEnabled());
  d.dismiss();step(10);open();assertTrue(contains(root,"Restored"));
 }
 @Test public void startRejectedAndAccepted()throws Exception{
  open();add(180,360);add(207,170);click("Loop");waitFor(()->contains(root,"Saved"));
  click("Start route");assertEquals(1,starts);assertTrue(d.isShowing());assertEquals(2,disk().size());assertTrue(looping);
  accept=true;click("Start route");assertFalse(d.isShowing());assertEquals(2,starts);
  open();assertFalse(get("Start route").isEnabled());assertEquals(0,disk().size());
 }
 @Test public void largeRoute()throws Exception{
  double[][] data=new double[5000][2];for(int i=0;i<data.length;i++){data[i][0]=37.78+i*.0001;data[i][1]=-122.4;}
  RouteDraftStore store=new RouteDraftStore(folder());store.load();store.save(RouteDraft.from(new GpxRoute("Bay walk",data),true,false));
  open();assertFalse(get("Add stop").isEnabled());click("Stops");View editor=child();
  ListView list=(ListView)find(editor,"ListView");assertEquals(5000,list.getCount());assertTrue(list.getChildCount()<20);assertTrue(list.getChildCount()>0);
  list.setSelection(4999);step(100);assertNotNull(find(editor,"Remove stop 5000"));click(editor,"Remove stop 5000");click(editor,"Done");
  waitFor(()->contains(root,"Saved"));assertEquals(4999,disk().size());
 }
 @Test public void rapidExit()throws Exception{
  open();add(160,230);add(107,160);click("Loop");click("Undo");d.dismiss();step(20);
  open();assertEquals(2,disk().size());assertFalse(((CheckBox)get("Loop")).isChecked());
  click("Clear");click(child(),"Clear");d.dismiss();step(10);open();assertEquals(0,disk().size());
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void landscape()throws Exception{
  Control.setDarkTheme(false);open();add(112,108);add(251,155);add(368,115);waitFor(()->contains(root,"Saved"));
  snap(root,"builder-land");click("Stops");View list=child();snap(list,"stops-land");click(list,"Move stop 1 down");click(list,"Done");
 }
 @Test @Config(qualifiers="w320dp-h540dp-mdpi") public void sortAndWalk()throws Exception{
  double[][] points={{37.781,-122.399},{37.781,-122.404},{37.781,-122.401},{37.781,-122.403}};
  RouteDraftStore store=new RouteDraftStore(folder());store.load();
  RouteDraft initial=RouteDraft.from(new GpxRoute("Park",points),true,false);
  store.save(initial);open();
  click("Nearest next");waitFor(()->ShadowAlertDialog.getLatestAlertDialog().isShowing()&&contains(child(),"Walk in order"));snap(child(),"nearest-next");
  click(child(),"Cancel");assertTrue(Arrays.deepEquals(points,disk().route().points()));assertEquals(0,starts);
  click("Nearest next");waitFor(()->ShadowAlertDialog.getLatestAlertDialog().isShowing()&&contains(child(),"Walk in order"));click(child(),"Apply");waitFor(()->contains(root,"Saved"));
  double[][] expected={points[1],points[3],points[2],points[0]};
  assertTrue(Arrays.deepEquals(expected,disk().route().points()));assertEquals(0,starts);
  snap(root,"short-route");click("Undo");waitFor(()->contains(root,"Saved"));assertTrue(Arrays.deepEquals(points,disk().route().points()));
  click("Nearest next");waitFor(()->ShadowAlertDialog.getLatestAlertDialog().isShowing()&&contains(child(),"Walk in order"));accept=true;click(child(),"Walk in order");
  assertFalse(d.isShowing());assertEquals(1,starts);assertTrue(Arrays.deepEquals(expected,route));
  open();assertEquals(0,disk().size());
 }
 @Test public void loopPreview()throws Exception{
  open();add(180,320);add(185,314);add(180,316);click("Loop");
  waitFor(()->contains(root,"Saved"));click("Nearest next");waitFor(()->ShadowAlertDialog.getLatestAlertDialog().isShowing()&&contains(child(),"Walk in order"));
  assertTrue(contains(child(),"one full lap"));accept=true;click(child(),"Walk in order");
  assertTrue(looping);assertEquals(3,route.length);assertEquals(1,starts);
 }
 @Test public void datelineFit()throws Exception{
  RouteDraftStore store=new RouteDraftStore(folder());store.load();
  RouteDraft original=RouteDraft.from(new GpxRoute("East to west",new double[][]{{0,179.99},{0,-179.99},{0,179.995}}),true,false);
  store.save(original);open();step(100);
  assertTrue(Math.abs(MapProjection.longitude((double)UiTest.field(map,"centerX")))>179.99);
  assertTrue((int)UiTest.field(map,"zoom")>=12);assertEquals(0,starts);
  click("Stops");click(child(),"Fit route");step(100);
  assertTrue(Math.abs(MapProjection.longitude((double)UiTest.field(map,"centerX")))>179.99);
 }
 @Test public void concurrentEditor()throws Exception{
  open();add(150,100);add(200,150);waitFor(()->contains(root,"Saved"));
  RouteDraftStore other=new RouteDraftStore(folder());RouteDraft changed=other.load().reverse();other.save(changed);
  click("Loop");waitFor(()->contains(root,"Not saved"));assertTrue(Arrays.deepEquals(changed.route().points(),disk().route().points()));
 }
 RadioButton option(View v,String key){
  if(v instanceof RadioButton&&((RadioButton)v).getText().toString().startsWith(key))return (RadioButton)v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){RadioButton b=option(g.getChildAt(i),key);if(b!=null)return b;}}return null;
 }
 void compare(boolean loop)throws Exception{
  double[][] points={{37.782,-122.407},{37.780,-122.4045},{37.783,-122.402},{37.785,-122.412},{37.777,-122.400},{37.780,-122.411}};
  RouteDraftStore store=new RouteDraftStore(folder());store.load();
  RouteDraft draft=RouteDraft.from(new GpxRoute("Compare",points),true,loop);
  store.save(draft);open();click("Nearest next");
  waitFor(()->ShadowAlertDialog.getLatestAlertDialog().isShowing()&&contains(child(),"Walk in order"));
  assertEquals(0,starts);assertTrue(Arrays.deepEquals(points,disk().route().points()));
 }
 @Test public void compareOrders()throws Exception{
  Control.engine.speedKmh=5;compare(false);snap(child(),"compare-walk");
  option(child(),"Current order").performClick();step(60);assertFalse(find(child(),"Apply").isEnabled());assertTrue(option(child(),"Current order").isChecked());assertFalse(option(child(),"Shorter walk").isChecked());snap(child(),"compare-current");
  option(child(),"Nearest next").performClick();step(60);assertTrue(find(child(),"Apply").isEnabled());click(child(),"Apply");
  waitFor(()->contains(root,"Saved"));assertEquals(0,starts);click("Undo");waitFor(()->contains(root,"Saved"));
 }
 @Test public void compareLoop()throws Exception{
  Control.engine.speedKmh=5;Control.setDarkTheme(false);compare(true);RadioButton nearer=option(child(),"Same loop");
  assertNotNull(nearer);nearer.performClick();step(60);snap(child(),"compare-loop");assertTrue(contains(child(),"one full lap"));
  click(child(),"Apply");waitFor(()->contains(root,"Saved"));assertEquals(6,disk().size());assertTrue(disk().loop);assertEquals(0,starts);
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void compareLandscape()throws Exception{
  Control.engine.speedKmh=0;compare(true);snap(child(),"compare-land");
  RadioButton sel=option(child(),"Shorter walk");Rect bounds=new Rect();
  assertTrue(sel.isChecked());assertTrue(sel.getLocalVisibleRect(bounds));assertEquals(sel.getHeight(),bounds.height());assertTrue(contains(child(),"Paused"));
  assertTrue(((View)option(child(),"Current order").getParent().getParent()).getHeight()>100);click(child(),"Cancel");assertEquals(0,starts);Control.engine.speedKmh=5;
 }
}
