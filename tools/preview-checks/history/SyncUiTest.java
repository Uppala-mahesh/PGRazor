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
public class SyncUiTest {
 Activity a; AlertDialog d; NearbyFeeds feeds; String saved;
 static final String line="52,37.768,-122.42,2026-12-02T12:00Z,2026-12-22T00:00Z,Sample Park,Test group";
 void idle(){ ShadowLooper.idleMainLooper(80,java.util.concurrent.TimeUnit.MILLISECONDS); }
 @Before public void setup()throws Exception{
  PgAssets.usePayload(new File("reports.zip"),new File("."));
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
 void shot(View v,String key)throws Exception{idle();v.jumpDrawablesToCurrentState();new UiTest().screenshot(v,"sync-"+key);}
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
  for(int i=0;i<80;i++){idle();if(item(main(),"Import").isEnabled())return;Thread.sleep(10);}
  fail("Directory not ready");
 }
 File cache(){return new File(a.getFilesDir(),"pgrazor-nests-"+BuildVersion.NEST_REPOSITORY.replace('/','-')+"-v1.csv");}
 NestLibrary library=new NestLibrary(()->{throw new IOException();});
 void open()throws Exception{NestDialog.show(a,library);idle();d=ShadowAlertDialog.getLatestAlertDialog();loaded();}
 void paste(String csv)throws Exception{
  click(main(),"Import");click(child(),"Paste list");UiTest.find(child(),EditText.class).setText(csv);click(child(),"Review");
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
  open();paste(NestCatalog.HEADER+"\n"+line+"\n"+line.replace("52,","53,").replace("12-22","12-03"));
  await("Save");shot(child(),"preview");click(child(),"Save");loaded();assertEquals(3,list().getCount());shot(main(),"mixed");
  click(main(),"Back");open();assertEquals(3,list().getCount());
  click(main(),"All sources");assertEquals(2,list().getCount());click(main(),"Published only");assertEquals(1,list().getCount());
  paste("415,37.77");await("OK");shot(child(),"rejected");click(child(),"OK");assertEquals(1,list().getCount());
  paste(line);await("Back");assertNull(item(child(),"Save"));click(child(),"Back");
  click(main(),"Import");click(child(),"Clear imports");click(child(),"Clear");loaded();
  assertEquals(2,list().getCount());assertFalse(AccountProfiles.file(a,NestStore.FILE).exists());
 }
 @Test public void picker()throws Exception{
  Control.setDarkTheme(false);open();click(main(),"Import");shot(child(),"choose");click(child(),"Choose file");
  GpxDocuments f=(GpxDocuments)a.getFragmentManager().findFragmentByTag("pgrazor-gpx-documents");assertNotNull(f);
  Uri u=Uri.parse("content://pgrazor.tests/nests.csv");
  Shadows.shadowOf(a.getContentResolver()).registerInputStream(u,new ByteArrayInputStream(line.getBytes(StandardCharsets.UTF_8)));
  f.onActivityResult(0x6778,Activity.RESULT_OK,new Intent().setData(u));idle();await("Save");click(child(),"Save");loaded();
  assertEquals(3,list().getCount());assertEquals(1,new NestStore(a).personal.size());shot(main(),"light");
 }
 @Test public void cancel()throws Exception{
  open();paste(line);await("Save");click(child(),"Back");assertEquals(2,list().getCount());assertTrue(new NestStore(a).personal.isEmpty());
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void compact()throws Exception{
  open();shot(main(),"landscape");assertTrue(list().getHeight()>=100);
 }

 byte[] csv(String rows,int second){
  return (NestCatalog.HEADER+"\n"+rows+"# pgrazor-nests-v1,"+(rows.isEmpty()?0:1)+",2026-12-10T01:00:0"+second+"Z\n").getBytes(StandardCharsets.UTF_8);
 }
 void waitFor(java.util.function.BooleanSupplier ready)throws Exception{
  for(int i=0;i<150;i++){idle();if(ready.getAsBoolean())return;Thread.sleep(10);}
  fail("timeout");
 }
 NestLibrary.State load(NestLibrary.Source source)throws Exception{
  NestLibrary lib=new NestLibrary(source);
  NestLibrary.State[] state={null};
  Runnable off=lib.watch(a.getApplicationContext(),v->state[0]=v);
  waitFor(()->state[0]!=null&&!state[0].status.startsWith("Checking"));
  off.run();return state[0];
 }
 void old(){assertTrue(cache().setLastModified(System.currentTimeMillis()-86400000L));}
 @Test public void offline()throws Exception{
  byte[] first=csv(line+"\n",3);
  assertEquals(1,load(()->first).reports().size());
  assertEquals("Saved copy",load(()->{throw new AssertionError("warm cache hit network");}).status);
  old();
  for(NestLibrary.Source source:new NestLibrary.Source[]{()->{throw new IOException();},()->csv("",1),()->csv("",3),()->new byte[]{4,0},()->java.util.Arrays.copyOf(first,first.length-8)}){
   NestLibrary.State s=load(source);
   assertTrue(s.status.contains("unavailable"));assertEquals("Sample Park",s.reports().get(0).place);
   assertArrayEquals(first,java.nio.file.Files.readAllBytes(cache().toPath()));
  }
  assertTrue(load(()->csv("",4)).reports().isEmpty());
  assertTrue(load(()->first).reports().isEmpty());
  open();assertEquals(0,list().getCount());shot(main(),"empty");click(main(),"Back");
  java.nio.file.Files.write(cache().toPath(),new byte[]{2});
  assertEquals(2,load(()->{throw new IOException();}).reports().size());
 }
 @Test public void live()throws Exception{
  java.util.concurrent.CountDownLatch latch=new java.util.concurrent.CountDownLatch(1);
  java.util.concurrent.atomic.AtomicInteger hits=new java.util.concurrent.atomic.AtomicInteger();
  library=new NestLibrary(()->{
   hits.incrementAndGet();
   try{latch.await(10,java.util.concurrent.TimeUnit.SECONDS);}catch(Exception e){throw new IOException(e);}
   return csv(line+"\n",2);
  });
  open();assertEquals(2,list().getCount());
  int[] calls={0};Runnable off=library.watch(a,v->calls[0]++);
  off.run();assertEquals(1,calls[0]);
  list().performItemClick(list().getChildAt(0),0,0);idle();
  latch.countDown();waitFor(()->list().getCount()==1);
  click(child(),"Show on map");assertFalse(ShadowAlertDialog.getLatestAlertDialog().isShowing());
  assertEquals(1,hits.get());assertEquals(1,calls[0]);shot(main(),"published");
  click(main(),"Back");old();library=new NestLibrary(()->{throw new IOException();});open();
  assertEquals(1,list().getCount());shot(main(),"offline");
 }
}
