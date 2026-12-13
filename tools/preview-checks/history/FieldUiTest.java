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
public class FieldUiTest {
 Activity a;AlertDialog d;NearbyFeeds feeds;long session;
 void idle(){ShadowLooper.idleMainLooper(80,java.util.concurrent.TimeUnit.MILLISECONDS);}
 void tick(){ShadowLooper.idleMainLooper(1100,java.util.concurrent.TimeUnit.MILLISECONDS);}
 void assign(Object obj,String key,Object value)throws Exception{Field f=obj.getClass().getDeclaredField(key);f.setAccessible(true);f.set(obj,value);}
 @Before public void setup()throws Exception{
  Field singleton=NearbyFeeds.class.getDeclaredField("instance");singleton.setAccessible(true);singleton.set(null,null);
  PgAssets.usePayload(new File("reports.zip"),new File("."));
  a=Robolectric.buildActivity(Activity.class).setup().get();Control.setDarkTheme(true);
  feeds=NearbyFeeds.get(a);feeds.setOverlay(false);feeds.release();feeds.saveTargets("");feeds.setShow(NearbyItem.SHOW_DEFAULT);feeds.setMinIv(0);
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
 void shot(View v,String key)throws Exception{idle();v.jumpDrawablesToCurrentState();new UiTest().screenshot(v,"field-"+key);}
 View item(View v,String key){
  if(v instanceof TextView&&key.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View child=item(group.getChildAt(i),key);if(child!=null)return child;}}
  return null;
 }
 void click(View v,String key){View target=item(v,key);assertNotNull(key,target);assertTrue(target.isEnabled());target.performClick();idle();}
 void query(String q){UiTest.find(main(),EditText.class).setText(q);idle();}
 @Test public void walk()throws Exception{
  Control.engine.speedKmh=9;Control.setDarkTheme(false);open();click(main(),"Plan walk");View screen=child();
  ListView l=UiTest.find(screen,ListView.class);assertTrue(l.getCount()>=2);shot(screen,"walk");
  click(screen,"Nearest");click(screen,"5 min");assertNotNull(item(screen,"By dust"));click(screen,"Review route");
  for(int i=0;i<10;i++){Thread.sleep(20);idle();}assertNotSame(screen,child());shot(child(),"draft");
  View map=child();assertTrue(Control.nearby.accept("{session:"+session+",seq:2,status:'empty',complete:true,rows:[]}"));click(map,"Start route");assertNotNull(item(child(),"Check your walk"));assertFalse(Control.engine.walking);
 }
 @Test public void lost()throws Exception{
  Control.engine.speedKmh=9;open();click(main(),"Plan walk");View screen=child();
  assertTrue(Control.nearby.accept("{session:"+session+",seq:2,status:'empty',complete:true,rows:[]}"));
  click(screen,"Review route");assertSame(screen,child());assertFalse(item(screen,"Review route").isEnabled());
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void compact()throws Exception{
  Control.engine.speedKmh=9;open();click(main(),"Plan walk");shot(child(),"land");assertTrue(UiTest.find(child(),ListView.class).getHeight()>65);
 }
 @Test public void targets()throws Exception{
  open();click(main(),"Targets");View pick=child();EditText text=UiTest.find(pick,EditText.class);
  for(String q:new String[]{"#415","#25"}){
   text.setText(q);idle();ListView l=UiTest.find(pick,ListView.class);assertTrue(l.getCount()>0);
   assertTrue(l.performItemClick(l.getChildAt(0),0,0));idle();
  }
  click(pick,"Save");assertEquals("25,415",Control.nearbyTargets);assertTrue(feeds.focused());assertEquals(3,list().getCount());
  shot(main(),"targets");click(main(),"Stardust");assertEquals(2,list().getCount());
  click(main(),"Targets 2");assertEquals(3,list().getCount());click(main(),"Targets");assertEquals(2,list().getCount());
  feeds.setOverlay(true);click(main(),"Close");assertTrue(feeds.focused());assertEquals(3,feeds.shown(feeds.view()).size());
  feeds.setOverlay(false);feeds.release();assertFalse(feeds.focused());assertEquals(2,feeds.targetCount());
 }
 @Test public void restoreTargets()throws Exception{
  feeds.saveTargets("415,25");assertEquals("25,415",Control.nearbyTargets);assertTrue(feeds.focused());
  AccountProfiles.preferences(a,NearbyFeeds.PREFS).edit().putString("nearbyTargets","52").apply();
  feeds.reloadTargets();assertEquals("52",Control.nearbyTargets);assertFalse(feeds.focused());
  feeds.focus(true);assertFalse(feeds.matches(25));assertTrue(feeds.matches(52));
  feeds.saveTargets("2001");assertEquals("",Control.nearbyTargets);assertFalse(feeds.focused());
 }
}
