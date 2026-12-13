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
public class TourUiTest {
 GpxPublisher<SharedRoutes> pub;
 byte[] shared;
 void waitFor(java.util.function.BooleanSupplier ready){
  for(int i=0;i<160;i++){idle();if(ready.getAsBoolean())return;try{Thread.sleep(10);}catch(Exception x){}}
  fail("timeout");
 }
 Activity a; byte[] bytes;RallyCatalog catalog;java.util.List<RallyCatalog.Tour> local;GpxRoute chosen;
 void idle(){ShadowLooper.idleMainLooper(75,java.util.concurrent.TimeUnit.MILLISECONDS);}
 void assign(Class<?> type,String key,Object value)throws Exception{Field f=type.getDeclaredField(key);f.setAccessible(true);f.set(null,value);}
 @Before public void setup()throws Exception{
  PgAssets.usePayload(new File("shared.zip"),new File("."));a=Robolectric.buildActivity(Activity.class).setup().get();Control.setDarkTheme(true);
  Control.engine.latitude=35.68;Control.engine.longitude=139.76;
  try(InputStream in=PgAssets.open(a,"pgrazor/tours/rallies.json")){bytes=RallyCatalog.read(in);catalog=RallyCatalog.parse(bytes);}
  try(InputStream in=PgAssets.open(a,"pgrazor/tours/community.gpx")){shared=GpxCodec.readBounded(in);local=SharedRoutes.update(shared,null,System.currentTimeMillis()).tours;}
  pub=new GpxPublisher<>("community",SharedRoutes::update,()->shared);
  assign(RallyLibrary.class,"current",new RallyLibrary.Edition(catalog,"Saved copy"));assign(RallyLibrary.class,"nextCheck",Long.MAX_VALUE);
  assign(StampRallyStore.class,"instance",null);new File(a.getFilesDir(),"pgrazor-stamp-rallies.json").delete();
 }
 @After public void finish()throws Exception{for(Dialog d:ShadowDialog.getShownDialogs())if(d.isShowing())d.dismiss();idle();}
 View root(){Dialog top=null;for(Dialog d:ShadowDialog.getShownDialogs())if(d.isShowing() && d instanceof AlertDialog)top=d;return (top==null?ShadowAlertDialog.getLatestAlertDialog():top).getWindow().getDecorView();}
 View item(View v,String key){
  if(v instanceof TextView&&((TextView)v).getText().toString().startsWith(key))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View c=item(g.getChildAt(i),key);if(c!=null)return c;}}
  return null;
 }
 void click(String key){View v=item(root(),key);assertNotNull(key,v);assertTrue(v.isEnabled());v.performClick();idle();}
 void open(boolean walk){RallyBrowser.show(a,walk,r->chosen=r,pub);waitFor(()->list().getCount()==(walk?12:11));}
 void query(String q){UiTest.find(root(),EditText.class).setText(q);idle();}
 ListView list(){return UiTest.find(root(),ListView.class);}
 void first(){ListView l=list();assertNotNull(l.getChildAt(0));l.performItemClick(l.getChildAt(0),0,0);idle();}
 void shot(String name)throws Exception{idle();View v=root();v.jumpDrawablesToCurrentState();new UiTest().screenshot(v,"tour-"+name);}
 @Test public void pairs()throws Exception{
  open(false);assertEquals(11,list().getCount());shot("directory");query("Hokkaido");assertEquals(1,list().getCount());first();
  shot("prefectures");click("Hokkaido");shot("pair");click("Use these 2 stops");assertEquals(2,chosen.size());assertFalse(StampRally.running());
 }
 @Test public void walk()throws Exception{
  Control.setDarkTheme(false);open(true);assertEquals(12,list().getCount());query("lake");assertEquals(1,list().getCount());first();
  shot("lake");click("Load 122 stops");assertEquals(122,chosen.size());assertEquals(42.565138,chosen.points()[0][0],.0000001);
 }
 @Test public void tour()throws Exception{
  home();shot("home");click("Stamp rallies");waitFor(()->list().getCount()==11);query("Hawlucha");assertEquals(1,list().getCount());first();click("Review 8 stops");
  StampRallyStore store=StampRallyStore.get(a);for(int i=0;i<60&&store.list().isEmpty();i++){Thread.sleep(10);idle();}
  assertEquals(1,store.list().size());assertFalse(StampRally.running());
  StampRallyData saved=store.list().get(0);assertEquals(8,saved.size());store.setState(saved.id,0,StampRallyData.STAMPED);
  assign(StampRallyStore.class,"instance",null);store=StampRallyStore.get(a);
  double[][] points=local.get(2).all.points();double[] swap=points[0];points[0]=points[1];points[1]=swap;
  StampRallyData reopened=store.useRoute(new GpxRoute("new name",points));
  assertEquals(saved.id,reopened.id);assertEquals(1,reopened.visited());assertEquals(1,store.list().size());
  points[0][0]+=.02;assertNotEquals(saved.id,store.useRoute(new GpxRoute("changed",points)).id);assertEquals(1,reopened.stamped());
 }
 @Test public void savedEntry()throws Exception{
  GpxRouteDialog.chooseSaved(a,r->chosen=r);
  for(int i=0;i<100&&ShadowAlertDialog.getLatestAlertDialog()==null;i++){Thread.sleep(10);idle();}
  click("Route library");waitFor(()->list().getCount()==12);assertEquals(12,list().getCount());query("Manila");first();shot("city");click("Manila");click("Load 1 stop");assertEquals(1,chosen.size());
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void landscape()throws Exception{
  Control.setDarkTheme(false);open(false);query("Pikachu");assertTrue(list().getHeight()>90);shot("land");
 }
 @Test public void cached()throws Exception{
  File file=new File(a.getFilesDir(),"pgrazor-rally-directory-v1.json");java.nio.file.Files.write(file.toPath(),bytes);
  assign(RallyLibrary.class,"current",null);assign(RallyLibrary.class,"nextCheck",0L);open(false);
  for(int i=0;i<100&&list().getCount()!=11;i++){Thread.sleep(10);idle();}
  assertEquals(11,list().getCount());assertNotNull(item(root(),"GO Dex · 2026-12-11 · Saved copy"));click("Close");
  assertEquals(8,RallyLibrary.validated(bytes,catalog).tours.size());
  for(String date:new String[]{"2026-12-10","2099-01-01"}){
   try{RallyLibrary.validated(new String(bytes,"UTF-8").replace("2026-12-11",date).getBytes("UTF-8"),catalog);fail();}catch(IOException expected){}
  }
 }
 @Test public void offlineAndUpdate()throws Exception{
  File f=new File(a.getFilesDir(),"pgrazor-rally-directory-v1.json");f.delete();
  java.util.List<RallyLibrary.Edition> seen=new java.util.ArrayList<>();
  Runnable done=RallyLibrary.watch(a,seen::add);
  RallyLibrary.load(a,()->{throw new IOException("offline");});idle();
  RallyLibrary.Edition latest=seen.get(seen.size()-1);assertEquals("Offline copy",latest.status);assertEquals(8,latest.catalog.tours.size());
  byte[] refresh=new String(bytes,"UTF-8").replace("2026-12-11","2026-12-12").getBytes("UTF-8");
  RallyLibrary.load(a,()->refresh);idle();assertArrayEquals(refresh,java.nio.file.Files.readAllBytes(f.toPath()));
  latest=seen.get(seen.size()-1);assertEquals("Checked",latest.status);
  assertTrue(f.setLastModified(10000L));RallyLibrary.load(a,()->"truncated".getBytes("UTF-8"));idle();
  assertArrayEquals(refresh,java.nio.file.Files.readAllBytes(f.toPath()));
  assertEquals("2026-12-12",seen.get(seen.size()-1).catalog.updated.toString());
  int count=seen.size();done.run();RallyLibrary.load(a,()->bytes);idle();assertEquals(count,seen.size());
 }
 @Test public void searchAndCancel()throws Exception{
  open(false);query("poke lid");assertEquals(1,list().getCount());first();click("Tokyo");click("Back");assertNull(chosen);assertFalse(StampRally.running());
 }

 @Test public void subset()throws Exception{
  open(false);query("Koto City Hall");shot("names");int k=list().getCount()-1;list().performItemClick(list().getChildAt(k),k,k);idle();click("Choose stops");
  assertEquals(1,list().getCount());first();query("Tokyo Tower");assertEquals(1,list().getCount());
  click("Add shown");query("");assertEquals(516,list().getCount());shot("chosen");AlertDialog picker=ShadowAlertDialog.getLatestAlertDialog();click("Preview");
  shot("preview");click("Back");assertTrue(picker.isShowing());View sheet=picker.getWindow().getDecorView();assertNotNull(item(sheet,"516 shown · 2 selected"));item(sheet,"Preview").performClick();idle();click("Review 2 stops");assertEquals(2,chosen.size());
  assertEquals(35.67305,chosen.points()[0][0],1e-7);assertEquals(local.get(0).all.points()[4][0],chosen.points()[1][0],1e-7);
  assertFalse(StampRally.running());assertFalse(Control.engine.walking);
 }
 @Test public void walkSection()throws Exception{
  Control.setDarkTheme(false);open(true);query("Lake");first();click("Choose stops");
  first();query("Stop 3");click("Add shown");click("Clear");assertFalse(item(root(),"Preview").isEnabled());
  query("Stop 122");click("Add shown");click("Preview");click("Load 1 stop");assertEquals(1,chosen.size());
  assertEquals(local.get(3).all.points()[121][0],chosen.points()[0][0],1e-7);
 }
 @Test public void withdrawn()throws Exception{
  java.util.concurrent.CountDownLatch latch=new java.util.concurrent.CountDownLatch(1);
  byte[] update=("<gpx version='1.1' xmlns='http://www.topografix.com/GPX/1/1' xmlns:p='urn:pgrazor:routes:1'><metadata><time>"+
    java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS)+"</time><extensions><p:library routes='0'/></extensions></metadata></gpx>").getBytes("UTF-8");
  pub=new GpxPublisher<>("community",SharedRoutes::update,()->{
    try{latch.await(8,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException e){throw new IOException(e);}
    return update;
  });
  open(false);query("hawlucha");first();
  boolean[] done={false};Runnable off=pub.watch(a,state->done[0]=state.edition!=null&&state.edition.tours.isEmpty());
  latch.countDown();waitFor(()->done[0]);off.run();
  click("Review 8 stops");assertNull(chosen);assertFalse(StampRally.running());
  File f=new File(a.getFilesDir(),"pgrazor-community-"+BuildVersion.GPX_REPOSITORY.replace('/','-')+"-v1.gpx");
  assertArrayEquals(update,java.nio.file.Files.readAllBytes(f.toPath()));
  for(byte[] bad:new byte[][]{shared,java.util.Arrays.copyOf(update,40)}){
   assertTrue(f.setLastModified(123456L));done[0]=false;
   GpxPublisher<SharedRoutes> test=new GpxPublisher<>("community",SharedRoutes::update,()->bad);
   Runnable cancel=test.watch(a,state->done[0]=state.status.contains("unavailable")&&state.edition.tours.isEmpty());
   waitFor(()->done[0]);cancel.run();assertArrayEquals(update,java.nio.file.Files.readAllBytes(f.toPath()));
  }
 }

 @Test public void freshInstallOffline()throws Exception{
  pub=new GpxPublisher<>("community",SharedRoutes::update,()->{throw new IOException("no connection");});
  open(true);waitFor(()->item(root(),"GO Dex · 2026-12-11 · Saved copy\nShared GPX · Update unavailable")!=null);
  query("lake");assertEquals(1,list().getCount());shot("offline");first();click("Load 122 stops");
  assertEquals(122,chosen.size());assertFalse(Control.engine.walking);
 }
 @Test @Config(qualifiers="w320dp-h560dp-mdpi") public void narrow()throws Exception{
  Control.setDarkTheme(false);open(false);query("all japan");first();click("Choose stops");first();
  assertTrue(list().getHeight()>160);shot("phone");click("Back");click("Back");assertNull(chosen);
 }

 void home(){
  StampRallyDialog.show(a);
  waitFor(()->ShadowAlertDialog.getLatestAlertDialog()!=null && item(root(),"Stamp rallies")!=null);
 }
 StampRallyData example()throws Exception{
  GpxRoute tour;
  try(InputStream in=PgAssets.open(a,"pgrazor/tours/community.gpx")){tour=GpxCodec.read(in,"Tours").get(0);}
  StampRallyStore store=StampRallyStore.get(a);
  StampRallyData t=store.useRoute(tour);
  for(int i=0;i<5;i++)store.setState(t.id,i,"13204".charAt(i));
  assign(StampRallyStore.class,"instance",null);
  return StampRallyStore.get(a).find(t.id);
 }
 void progress(){
  home();click("All Japan");click("View progress");
  waitFor(()->list()!=null&&list().getCount()==516);
 }
 @Test public void statuses()throws Exception{
  StampRallyData t=example();progress();shot("progress");
  assertNotNull(item(root(),"4 / 516 visited"));
  click("All stops");shot("filters");click("Pending or missed");assertEquals(513,list().getCount());
  query("Tokyo");assertTrue(list().getCount()>1);click("GPX order");shot("nearest");
  query("#5");assertEquals(0,list().getCount());assertFalse(item(root(),"Export GPX").isEnabled());
  query("#2");assertEquals(1,list().getCount());first();idle();shot("pin");
  assertNotNull(item(root(),"Save favorite"));assertFalse(Control.engine.walking);assertEquals(4,t.visited());
 }
 @Test public void liveStops()throws Exception{
  StampRallyData t=example();progress();click("All stops");click("Missed");assertEquals(1,list().getCount());
  View parent=root();click("Open draft");shot("confirm");
  StampRallyStore.get(a).setState(t.id,1,StampRallyData.STAMPED);
  click("Open draft");idle();
  assertTrue(parent.isShown());assertEquals(0,UiTest.find(parent,ListView.class).getCount());assertFalse(Control.engine.walking);
 }
 @Test @Config(qualifiers="w320dp-h560dp-mdpi") public void fileExport()throws Exception{
  Control.setDarkTheme(false);
  StampRallyData t=example();progress();click("All stops");click("Stamped");
  assertEquals(2,list().getCount());shot("stamped");click("Export GPX");shot("export");click("Export GPX");
  GpxDocuments f=(GpxDocuments)a.getFragmentManager().findFragmentByTag("pgrazor-gpx-documents");assertNotNull(f);
  android.net.Uri uri=android.net.Uri.parse("content://pgrazor.tests/tour.gpx");
  ByteArrayOutputStream data=new ByteArrayOutputStream();
  Shadows.shadowOf(a.getContentResolver()).registerOutputStream(uri,data);
  f.onActivityResult(0x6778,Activity.RESULT_OK,new android.content.Intent().setData(uri));idle();
  waitFor(()->data.size()>0);
  GpxRoute g=GpxCodec.read(new ByteArrayInputStream(data.toByteArray()),"GPX").get(0);
  assertEquals(2,g.size());assertEquals("Koto City Hall",g.pointName(0));assertEquals(t.pointName(2),g.pointName(1));
  assertEquals(4,t.visited());
 }
 @Test public void draft()throws Exception{
  StampRallyData t=example();progress();click("All stops");click("Stamped");click("Open draft");click("Open draft");
  waitFor(()->item(root(),"2 stops")!=null);shot("draft");click("Stops");shot("draft-stops");assertNotNull(item(root(),"1. Koto City Hall"));assertFalse(Control.engine.walking);assertEquals(4,t.visited());
 }
 @Test public void libraryProgress()throws Exception{
  home();click("Stamp rallies");waitFor(()->list().getCount()==11);query("All Japan");first();
  click("Choose stops");query("Tokyo Tower");click("Add shown");query("Koto City Hall");click("Add shown");
  click("Preview");click("Review 2 stops");waitFor(()->item(root(),"View progress")!=null);click("View progress");waitFor(()->list().getCount()==2);
  assertNotNull(item(root(),"Koto City Hall"));assertNotNull(item(root(),"Tokyo Tower"));assertFalse(Control.engine.walking);shot("subset-tour");
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void wide()throws Exception{
  example();progress();shot("wide");assertTrue(list().getHeight()>=145);
 }

 @Test public void realProfilePaths()throws Exception{
  AccountProfileStore profiles=new AccountProfileStore(a.getFilesDir());
  String second=profiles.add("Second").id;
  assign(AccountProfiles.class,"store",profiles);
  try{
   assign(AccountProfiles.class,"startupId",AccountProfileStore.DEFAULT_ID);
   StampRallyData first=example();
   assertTrue(new File(a.getFilesDir(),"pgrazor-stamp-rallies.json").isFile());
   assign(AccountProfiles.class,"startupId",second);
   assign(StampRallyStore.class,"instance",null);
   StampRallyStore other=StampRallyStore.get(a);
   assertTrue(other.list().isEmpty());
   other.add("Only here",new double[][]{{0,0}});
   assertTrue(profiles.dataFile(second,"pgrazor-stamp-rallies.json").isFile());
   assign(AccountProfiles.class,"startupId",AccountProfileStore.DEFAULT_ID);
   assign(StampRallyStore.class,"instance",null);
   assertEquals(1,StampRallyStore.get(a).list().size());
   assertEquals(first.statesText(),StampRallyStore.get(a).find(first.id).statesText());
   assertEquals("Koto City Hall",StampRallyStore.get(a).find(first.id).pointName(0));
  }finally{
   assign(AccountProfiles.class,"startupId",AccountProfileStore.DEFAULT_ID);
   assign(AccountProfiles.class,"store",null);assign(StampRallyStore.class,"instance",null);
  }
 }
 @Test public void fullTourSearch()throws Exception{
   int size=GpxCodec.MAX_POINTS;double[][] pts=new double[size][2];String[] labels=new String[size];
   for(int i=0;i<size;i++){pts[i][0]=30+i/1000.0;pts[i][1]=139;labels[i]="Station "+(i+1);}
   StampRallyStore.get(a).useRoute(new GpxRoute("Big tour",pts,labels));
   assign(StampRallyStore.class,"instance",null);
   home();click("Big tour");click("View progress");
   waitFor(()->list()!=null&&list().getCount()==size);
   query("#5000");assertEquals(1,list().getCount());assertNotNull(item(root(),"Station 5000"));
   query("");click("GPX order");assertEquals(size,list().getCount());assertEquals(size-1,list().getAdapter().getItemId(0));
 }
}
