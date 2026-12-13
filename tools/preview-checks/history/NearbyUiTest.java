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
@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE,sdk=34,qualifiers="w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NearbyUiTest {
 Activity a;AlertDialog d;NearbyFeeds feeds;long session;
 void idle(){ShadowLooper.idleMainLooper(80,java.util.concurrent.TimeUnit.MILLISECONDS);}
 void tick(){ShadowLooper.idleMainLooper(1100,java.util.concurrent.TimeUnit.MILLISECONDS);}
 void assign(Object obj,String key,Object value)throws Exception{Field f=obj.getClass().getDeclaredField(key);f.setAccessible(true);f.set(obj,value);}
 @Before public void setup()throws Exception{
  PgAssets.usePayload(new File("nearby-assets.zip"),new File("."));
  a=Robolectric.buildActivity(Activity.class).setup().get();Control.setDarkTheme(true);
  feeds=NearbyFeeds.get(a);feeds.setOverlay(false);feeds.release();feeds.setShow(NearbyItem.SHOW_DEFAULT);feeds.setMinIv(0);
  for(Object f:(Object[])UiTest.field(feeds,"feeds"))assign(f,"inFlight",true);
  Control.engine.latitude=37.77;Control.engine.longitude=-122.42;
  feeds.tick();session=Control.nearby.session();
  long t=System.currentTimeMillis();
  String data="{session:"+session+",seq:1,status:'ready',complete:true,rows:[{id:'1',species:415,lat:37.7703,lon:-122.42,cp:245,iv:[14,15,15],expires:"+(t+385000)+"},{id:'2',species:25,lat:37.771,lon:-122.42,cp:331,expires:"+(t+94000)+"},{id:'3',species:52,lat:37.7731,lon:-122.42,cp:182,iv:[11,14,8]},{id:'4',species:415,lat:37.7737,lon:-122.42,cp:330,iv:[15,15,15],expires:"+(t+215000)+"}]}";
  assertTrue(Control.nearby.accept(data));
  Control.setMapPoiSnapshot("{points:[{kind:'gym',id:'g1',name:'Café Garden',lat:37.7718,lon:-122.42,raidEnd:"+(t+1680000)+",team:'Valor',slots:2,tier:'5',boss:150},{kind:'stop',id:'s1',name:'Park gate',lat:37.7726,lon:-122.42,incident:1,incidentEnd:"+(t+710000)+"}]}");
  for(int i=0;i<60&&feeds.speciesName(415).startsWith("#");i++)Thread.sleep(20);
  assertEquals("Combee",feeds.speciesName(415));
 }
 void open()throws Exception{
  NearbyDialog.show(a);idle();d=ShadowAlertDialog.getLatestAlertDialog();assertEquals(6,list().getCount());
 }
 @After public void close()throws Exception{
  if(d!=null)d.dismiss();idle();feeds.setOverlay(false);feeds.release();
  for(Object f:(Object[])UiTest.field(feeds,"feeds"))assign(f,"inFlight",false);
 }
 View main(){return d.getWindow().getDecorView();}
 View child(){return ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();}
 ListView list(){return UiTest.find(main(),ListView.class);}
 void shot(View v,String key)throws Exception{idle();v.jumpDrawablesToCurrentState();new UiTest().screenshot(v,key);}
 View item(View v,String key){
  if(v instanceof TextView&&key.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View child=item(group.getChildAt(i),key);if(child!=null)return child;}}
  return null;
 }
 void click(View v,String key){View target=item(v,key);assertNotNull(key,target);assertTrue(target.isEnabled());target.performClick();idle();}
 void query(String q){UiTest.find(main(),EditText.class).setText(q);idle();}
 @Test public void search()throws Exception{
  open();shot(main(),"nearby-main");click(main(),"Nearest");
  assertEquals(25,((NearbyItem)list().getItemAtPosition(0)).dexId());query("#0415");assertEquals(2,list().getCount());
  assertEquals(330,(int)((NearbyItem)list().getItemAtPosition(0)).cp());shot(main(),"nearby-search");
  query("cafe");assertEquals(1,list().getCount());query("never");assertEquals(0,list().getCount());
  click(main(),"Clear");assertEquals(6,list().getCount());click(main(),"Close");assertFalse(d.isShowing());
 }
 @Test public void filters()throws Exception{
  open();click(main(),"Filters (4)");shot(child(),"nearby-filters");
  click(child(),"Pokémon");assertEquals(2,list().getCount());click(child(),"Raids");click(child(),"Rocket");click(child(),"Max Battles");
  assertNotNull(item(main(),"Choose a category in Filters."));click(child(),"Reset filters");assertEquals(6,list().getCount());
  click(child(),"Done");click(main(),"Sources");assertNotNull(item(child(),"Nearby sources"));click(child(),"Done");
 }
 @Test public void stale()throws Exception{
  open();ListView list=list();list.performItemClick(list.getChildAt(0),0,0);idle();
  assertTrue(item(child(),"Walk here").isEnabled());shot(child(),"nearby-detail");
  assertTrue(Control.nearby.accept("{session:"+session+",seq:2,status:'empty',complete:true}"));tick();
  for(String key:new String[]{"Walk here","Map","Teleport"})assertFalse(item(child(),key).isEnabled());
  shot(child(),"nearby-ended");click(child(),"Close");assertEquals(2,list().getCount());
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void landscape()throws Exception{
  Control.setDarkTheme(false);open();assertTrue(list().getHeight()>=100);shot(main(),"nearby-land");
  list().performItemClick(list().getChildAt(0),0,0);idle();View button=item(child(),"Walk here");assertTrue(button.isShown());Rect r=new Rect();assertTrue(button.getGlobalVisibleRect(r));assertTrue(r.height()>=45);click(child(),"Close");
 }
 @Test public void oldSession()throws Exception{
  open();NearbyItem old=(NearbyItem)list().getItemAtPosition(0);assertNotNull(feeds.resolve(session,old));
  Control.engine.latitude+=.1;assertNull(feeds.resolve(session,old));assertNotEquals(session,Control.nearby.session());tick();assertEquals(0,list().getCount());
 }
 @Test @Config(qualifiers="w560dp-h300dp-land-mdpi") public void largeText()throws Exception{
  android.content.res.Configuration config=new android.content.res.Configuration(a.getResources().getConfiguration());config.fontScale=1.3f;
  a.getResources().updateConfiguration(config,a.getResources().getDisplayMetrics());open();
  assertTrue(list().getHeight()>100);shot(main(),"nearby-large");click(main(),"Filters (4)");
  View cursor=item(child(),"Overlay off");while(!(cursor instanceof ScrollView))cursor=(View)cursor.getParent();
  ScrollView scroll=(ScrollView)cursor;assertTrue(scroll.canScrollVertically(1));
  scroll.scrollTo(0,10000);idle();assertTrue(scroll.getScrollY()>0);assertTrue(item(child(),"Tap to walk").getGlobalVisibleRect(new Rect()));click(child(),"Done");
 }
 @Test public void changedWhileConfirming()throws Exception{
  open();Control.setSkipTeleportConfirm(false);ListView list=list();list.performItemClick(list.getChildAt(0),0,0);idle();
  click(child(),"Teleport");AlertDialog confirmation=ShadowAlertDialog.getLatestAlertDialog();
  assertNotNull(item(child(),"Teleport cooldown"));double lat=Control.engine.latitude;
  assertTrue(Control.nearby.accept("{session:"+session+",seq:2,status:'empty',complete:true}"));
  confirmation.getButton(AlertDialog.BUTTON_POSITIVE).performClick();idle();assertEquals(lat,Control.engine.latitude,0);
  assertTrue(ShadowToast.getTextOfLatestToast().contains("no longer current"));assertFalse(confirmation.isShowing());
 }
 @Test public void lateFailure()throws Exception{
  java.util.concurrent.CountDownLatch started=new java.util.concurrent.CountDownLatch(1),release=new java.util.concurrent.CountDownLatch(1);
  NearbyProvider source=new NearbyProvider(){
   public String name(){return "Fixture";}public boolean networked(){return true;}public void cancel(){}
   public NearbyData.Capabilities capabilities(){return new NearbyData.Capabilities(false,false);}
   public NearbyData.ProviderSnapshot fetch(long g,double lat,double lon,double radius,java.util.List<NearbyData.NativeRow> rows,long time,long mono)throws Exception{
    started.countDown();release.await(5,java.util.concurrent.TimeUnit.SECONDS);throw new NearbyProvider.Failure("late rejection",403,0);
   }
  };
  Class<?> type=Class.forName("dev.pgrazor.NearbyFeeds$Feed");Constructor<?> ctor=type.getDeclaredConstructor(NearbyFeeds.class,NearbyProvider.class);ctor.setAccessible(true);
  Object f=ctor.newInstance(feeds,source);assign(f,"active",true);Method m=NearbyFeeds.class.getDeclaredMethod("maybeFetch",type,long.class);m.setAccessible(true);m.invoke(feeds,f,android.os.SystemClock.elapsedRealtime());
  assertTrue(started.await(2,java.util.concurrent.TimeUnit.SECONDS));Control.nearby.invalidate();release.countDown();
  for(int i=0;i<50&&(boolean)UiTest.field(f,"inFlight");i++){Thread.sleep(10);idle();}
  assertFalse((boolean)UiTest.field(f,"inFlight"));assertFalse((boolean)UiTest.field(f,"refused"));assertNull(UiTest.field(f,"error"));
 }
}
