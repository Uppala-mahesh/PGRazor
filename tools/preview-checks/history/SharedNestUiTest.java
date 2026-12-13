package dev.pgrazor;
import android.view.*;
import android.widget.*;
import android.app.*;
import android.net.Uri;
import android.content.Intent;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE,sdk=34,qualifiers="w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SharedNestUiTest {
 Activity a; AlertDialog d; NearbyFeeds feeds; String saved;
 static final String root="<gpx version=\"1.1\" creator=\"QA\" xmlns=\"http://www.topografix.com/GPX/1/1\" xmlns:pg=\"urn:pgrazor:nests:1\">",line="<wpt lat=\"37.768\" lon=\"-122.42\"><time>2026-12-02T12:00:00Z</time><name>Sample Park</name><src>Test group</src><extensions><pg:nest dex=\"52\" expires=\"2026-12-22T00:00:00Z\"/></extensions></wpt>";
 void idle(){ ShadowLooper.idleMainLooper(80,java.util.concurrent.TimeUnit.MILLISECONDS); }
 @Before public void setup()throws Exception{
  PgAssets.usePayload(new File("reports-gpx.zip"),new File("."));
  a=Robolectric.buildActivity(Activity.class).setup().get();Control.setDarkTheme(true);
  feeds=NearbyFeeds.get(a);feeds.setOverlay(false);feeds.release();feeds.saveTargets("");
  Control.engine.latitude=37.77;Control.engine.longitude=-122.42;Control.engine.stop();
  for(int i=0;i<100&&feeds.speciesName(415).startsWith("#");i++) Thread.sleep(10);
  assertEquals("Combee",feeds.speciesName(415));
  new android.util.AtomicFile(AccountProfiles.file(a,NestStore.FILE)).delete();
  cache().delete();
 }
 @After public void end(){for(Dialog x:ShadowDialog.getShownDialogs())if(x.isShowing())x.dismiss();idle();}
 View main(){return d.getWindow().getDecorView();}
 View child(){return ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();}
 ListView list(){return UiTest.find(main(),ListView.class);}
 void shot(View v,String key)throws Exception{idle();v.jumpDrawablesToCurrentState();new UiTest().screenshot(v,"gpxsync-"+key);}
 View item(View v,String key){
  if(v instanceof TextView&&key.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View e=item(group.getChildAt(i),key);if(e!=null)return e;}}
  return null;
 }
 void click(View v,String key){View target=item(v,key);assertNotNull(key,target);assertTrue(key,target.isEnabled());target.performClick();idle();}
 void await(String key)throws Exception{
  for(int i=0;i<80;i++){idle();View t=item(child(),key);if(t!=null&&t.isEnabled())return;Thread.sleep(12);}
  fail("Missing "+key);
 }
 void loaded()throws Exception{
  for(int i=0;i<80;i++){idle();if(item(main(),"GPX").isEnabled())return;Thread.sleep(10);}
  fail("Directory not ready");
 }
 File cache(){return new File(a.getFilesDir(),"pgrazor-nests-"+BuildVersion.GPX_REPOSITORY.replace('/','-')+"-v1.gpx");}
 GpxPublisher<NestCatalog.Edition> library=new GpxPublisher<>("nests",NestCatalog.Edition::update,()->{throw new IOException();});
 void open()throws Exception{NestDialog.show(a,library);idle();d=ShadowAlertDialog.getLatestAlertDialog();loaded();}
 void pick(String data)throws Exception{
  click(main(),"GPX");click(child(),"Choose GPX");
  GpxDocuments f=(GpxDocuments)a.getFragmentManager().findFragmentByTag("pgrazor-gpx-documents");assertNotNull(f);
  Uri u=Uri.parse("content://pgrazor.tests/nests.gpx");
  Shadows.shadowOf(a.getContentResolver()).registerInputStream(u,new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8)));
  f.onActivityResult(0x6778,Activity.RESULT_OK,new Intent().setData(u));idle();
 }
 @Test public void ordinary()throws Exception{
  open();
  for(int i=0;i<5;i++){
   pick(new String(java.nio.file.Files.readAllBytes(new File("fixture"+i+".gpx").toPath()),StandardCharsets.UTF_8));
   await("No nest details · Open as route?");
   assertEquals(2,list().getCount());assertTrue(new NestStore(a).personal.isEmpty());
   System.out.println("GPX "+i+" offered as route only");
   if(i==4){
    shot(child(),"route");
    click(child(),"Fixed Lake st. Claire · 122 stops");
    for(int j=0;j<50;j++){idle();Thread.sleep(12);}shot(child(),"map");assertNotNull(item(child(),"GPX"));
    assertFalse(Control.engine.walking);
   }else click(child(),"Back");
  }
 }
 void query(String q){UiTest.find(main(),EditText.class).setText(q);idle();}
 @Test public void bundled()throws Exception{
  open(); assertEquals(2,list().getCount());shot(main(),"bundled");
  assertFalse(Control.nearby.config(true).endsWith("|1"));
  query("#415");assertEquals(1,list().getCount());query("garden");assertEquals(1,list().getCount());
  query("no match");assertEquals(0,list().getCount());query("");click(main(),"Stardust");assertEquals(1,list().getCount());
  list().performItemClick(list().getChildAt(0),0,0);idle();shot(child(),"detail");click(child(),"Show on map");
  assertNotNull(item(child(),"Save favorite"));assertFalse(Control.engine.walking);
 }
 @Test public void personal()throws Exception{
  open();pick(root+line+line.replace("52","53").replace("12-22","12-03")+"</gpx>");
  await("Save");shot(child(),"preview");click(child(),"Save");loaded();assertEquals(3,list().getCount());shot(main(),"mixed");
  click(main(),"Back");open();assertEquals(3,list().getCount());
  click(main(),"All sources");assertEquals(2,list().getCount());click(main(),"Published only");assertEquals(1,list().getCount());
  pick("<gpx>");await("OK");shot(child(),"rejected");click(child(),"OK");assertEquals(1,list().getCount());
  pick(root+line+"</gpx>");await("Review reports");assertNull(item(child(),"Save"));click(child(),"Back");
  click(main(),"GPX");click(child(),"Clear imports");click(child(),"Clear");loaded();
  assertEquals(2,list().getCount());assertFalse(AccountProfiles.file(a,NestStore.FILE).exists());
 }
 @Test public void picker()throws Exception{
  Control.setDarkTheme(false);open();click(main(),"GPX");shot(child(),"choose");click(child(),"Choose GPX");
  GpxDocuments f=(GpxDocuments)a.getFragmentManager().findFragmentByTag("pgrazor-gpx-documents");assertNotNull(f);
  Uri u=Uri.parse("content://pgrazor.tests/nests.gpx");
  Shadows.shadowOf(a.getContentResolver()).registerInputStream(u,new ByteArrayInputStream((root+line+"</gpx>").getBytes(StandardCharsets.UTF_8)));
  f.onActivityResult(0x6778,Activity.RESULT_OK,new Intent().setData(u));idle();await("Save");click(child(),"Save");loaded();
  assertEquals(3,list().getCount());assertEquals(1,new NestStore(a).personal.size());shot(main(),"light");
 }
 @Test public void cancel()throws Exception{
  open();pick(root+line+"</gpx>");await("Save");click(child(),"Back");assertEquals(2,list().getCount());assertTrue(new NestStore(a).personal.isEmpty());
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void compact()throws Exception{
  open();shot(main(),"landscape");assertTrue(list().getHeight()>=100);
 }

 byte[] edition(String rows,int second){
  return (root+"<metadata><time>2026-12-10T01:00:0"+second+"Z</time><extensions><pg:catalog count='"+
   (rows.isEmpty()?0:1)+"'/></extensions></metadata>"+rows+"</gpx>").getBytes(StandardCharsets.UTF_8);
 }
 void waitFor(java.util.function.BooleanSupplier ready)throws Exception{
  for(int i=0;i<150;i++){idle();if(ready.getAsBoolean())return;Thread.sleep(10);}
  fail("timeout");
 }
 GpxPublisher.State<NestCatalog.Edition> load(GpxPublisher.Source source)throws Exception{
  GpxPublisher<NestCatalog.Edition> lib=new GpxPublisher<>("nests",NestCatalog.Edition::update,source);
  GpxPublisher.State<NestCatalog.Edition>[] state=new GpxPublisher.State[1];
  Runnable off=lib.watch(a.getApplicationContext(),v->state[0]=v);
  waitFor(()->state[0]!=null&&!state[0].status.startsWith("Checking"));
  off.run();return state[0];
 }
 void old(){assertTrue(cache().setLastModified(System.currentTimeMillis()-86400000L));}
 @Test public void offline()throws Exception{
  byte[] first=edition(line+"\n",3);
  assertEquals(1,load(()->first).edition.reports.size());
  assertEquals("Saved copy",load(()->{throw new AssertionError("warm cache hit network");}).status);
  old();
  for(GpxPublisher.Source source:new GpxPublisher.Source[]{()->{throw new IOException();},()->edition("",1),()->edition("",3),()->new byte[]{4,0},()->java.util.Arrays.copyOf(first,first.length-8)}){
   GpxPublisher.State<NestCatalog.Edition> s=load(source);
   assertTrue(s.status.contains("unavailable"));assertEquals("Sample Park",s.edition.reports.get(0).place);
   assertArrayEquals(first,java.nio.file.Files.readAllBytes(cache().toPath()));
  }
  assertTrue(load(()->edition("",4)).edition.reports.isEmpty());
  assertTrue(load(()->first).edition.reports.isEmpty());
  open();assertEquals(0,list().getCount());shot(main(),"empty");click(main(),"Back");
  java.nio.file.Files.write(cache().toPath(),new byte[]{2});
  assertEquals(2,load(()->{throw new IOException();}).edition.reports.size());
 }
 @Test public void live()throws Exception{
  java.util.concurrent.CountDownLatch latch=new java.util.concurrent.CountDownLatch(1);
  java.util.concurrent.atomic.AtomicInteger hits=new java.util.concurrent.atomic.AtomicInteger();
  library=new GpxPublisher<>("nests",NestCatalog.Edition::update,()->{
   hits.incrementAndGet();
   try{latch.await(10,java.util.concurrent.TimeUnit.SECONDS);}catch(Exception e){throw new IOException(e);}
   return edition(line+"\n",2);
  });
  open();assertEquals(2,list().getCount());
  int[] calls={0};Runnable off=library.watch(a,v->calls[0]++);
  off.run();assertEquals(1,calls[0]);
  list().performItemClick(list().getChildAt(0),0,0);idle();
  latch.countDown();waitFor(()->list().getCount()==1);
  click(child(),"Show on map");assertFalse(ShadowAlertDialog.getLatestAlertDialog().isShowing());
  assertEquals(1,hits.get());assertEquals(1,calls[0]);shot(main(),"published");
  click(main(),"Back");old();library=new GpxPublisher<>("nests",NestCatalog.Edition::update,()->{throw new IOException();});open();
  assertEquals(1,list().getCount());shot(main(),"offline");
 }
}
