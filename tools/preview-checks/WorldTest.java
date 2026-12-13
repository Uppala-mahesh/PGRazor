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
public class WorldTest {
 Activity a; TextView status; File dir; MapTileSource source;
 AtomicLong ready; AtomicInteger changes=new AtomicInteger(), calls=new AtomicInteger();
 byte[] image;
 @Before public void setup() throws Exception{
  PgAssets.usePayload(new File("itinerary-assets.zip"),new File("."));
  a=Robolectric.buildActivity(Activity.class).setup().get();
  Control.setDarkTheme(true);Control.engine.latitude=37.781;Control.engine.longitude=-122.405;
  Field limit=PlaceSearchClient.class.getDeclaredField("nextRequest");limit.setAccessible(true);limit.setLong(null,0);
  Field f=MapTileSource.class.getDeclaredField("SERVICE_READY");f.setAccessible(true);ready=(AtomicLong)f.get(null);ready.set(0);
  dir=Files.createTempDirectory(a.getCacheDir().toPath(),"case").toFile();
  status=new TextView(a); image=png(Color.BLUE);
 }
 @After public void finish(){if(source!=null)source.close();ready.set(0);}
 byte[] png(int col)throws Exception{
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  Bitmap b=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);b.eraseColor(col);
  b.compress(Bitmap.CompressFormat.PNG,100,out);return out.toByteArray();
 }
 void step(int ms){ShadowLooper.idleMainLooper(ms,TimeUnit.MILLISECONDS);}
 void waitFor(BooleanSupplier done)throws Exception{
  for(int i=0;i<250;i++){step(1);if(done.getAsBoolean())return;Thread.sleep(12);}
  fail("timed out, status "+status.getText()+" calls "+calls.get()+" changes "+changes.get());
 }
 static View find(View v,String key){
  if(key.equals(v.getClass().getSimpleName()) || key.equals(v.getContentDescription()) || v instanceof TextView && key.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){
   ViewGroup g=(ViewGroup)v;
   for(int i=0;i<g.getChildCount();i++){View found=find(g.getChildAt(i),key);if(found!=null)return found;}
  }
  return null;
 }
 void snap(View v,String file)throws Exception{step(30);new UiTest().screenshot(v,file);}
 void tap(View map,int x,int y){
  for(int action:new int[]{0,1}){long t=SystemClock.uptimeMillis();MotionEvent ev=MotionEvent.obtain(t,t,action,x,y,0);map.dispatchTouchEvent(ev);ev.recycle();}
  step(20);
 }
 @Test public void navigation()throws Exception{
  ready.set(SystemClock.elapsedRealtime()+600000);
  AlertDialog d=WorldMapDialog.show(a,37.781,-122.405,(x,y)->{fail();return false;},(x,y)->{fail();return false;},(r,l)->false);
  View root=d.getWindow().getDecorView();
  step(100); View map=find(root,"MapView");assertNotNull(map);
  waitFor(()->find(root,"Map service busy · retries paused")!=null);
  assertFalse(find(root,"Previous map view").isShown());
  snap(root,"map-idle");
  tap(map,234,241);
  assertTrue(find(root,"Clear pin").isShown());
  double lat=(double)UiTest.field(map,"latitude");
  snap(root,"map-pin");
  find(root,"Clear pin").performClick();step(20);
  assertFalse(find(root,"Clear pin").isShown());
  find(root,"Previous map view").performClick();step(20);
  assertTrue(find(root,"Clear pin").isShown());
  assertEquals(lat,(double)UiTest.field(map,"latitude"),0);
  find(root,"Previous map view").performClick();step(20);
  assertFalse(find(root,"Previous map view").isShown());
  Control.engine.latitude=35;find(root,"Center on my location").performClick();step(20);
  assertEquals(MapProjection.y(35),(double)UiTest.field(map,"centerY"),0);
  find(root,"Previous map view").performClick();step(20);
  assertEquals(MapProjection.y(37.781),(double)UiTest.field(map,"centerY"),0);assertEquals(35,Control.engine.latitude,0);
  find(root,"Open route builder").performClick();step(20);
  tap(map,150,200);assertFalse(find(root,"Clear pin").isShown());
  find(root,"Leave route builder without starting").performClick();step(20);assertTrue(find(root,"Clear pin").isShown());
  d.dismiss();step(30);assertTrue((boolean)UiTest.field(map,"closed"));
 }
 @Test public void localSearch()throws Exception{
  SavedPlaces data=new SavedPlaces(a);
  data.add(new SavedPlaces.Entry("Union Square",37.788,-122.407,"Downtown"));
  data.add(new SavedPlaces.Entry("Ferry Building",37.795,-122.393,"Waterfront"));
  data.add(new SavedPlaces.Entry("Alamo Square",37.776,-122.434,"Parks"));
  double[] point={0,0};
  AlertDialog d=MapSearchDialog.show(a,37.781,-122.405,(x,y)->{point[0]=x;point[1]=y;},()->{fail("Network");return null;});
  View root=d.getWindow().getDecorView();step(60);EditText input=(EditText)find(root,"EditText");
  waitFor(()->find(root,"Union Square")!=null);
  snap(root,"search-local");
  input.setText("square");step(10);
  assertNotNull(find(root,"Union Square"));assertNull(find(root,"Ferry Building"));
  snap(root,"search-filter");
  input.setText("91,0");assertFalse(find(root,"Search").isEnabled());
  input.setText("https://maps.google.com/@0,0,12z/data=!3d37.78!4d-122.405");
  snap(root,"search-pin");find(root,"Show pin").performClick();step(10);
  assertArrayEquals(new double[]{37.78,-122.405},point,0);assertFalse(d.isShowing());
 }
 static class Response extends HttpURLConnection{
  final int code;final byte[] body;
  Response(URL url,int code,byte[] body){super(url);this.code=code;this.body=body;}
  public void connect(){} public void disconnect(){} public boolean usingProxy(){return false;}
  public int getResponseCode()throws IOException{return code;}
  public InputStream getInputStream(){return new ByteArrayInputStream(body);}
  public String getHeaderField(String name){return name.equals("Retry-After")?"10":null;}
 }
 @Test public void staleSearch()throws Exception{
  CountDownLatch start=new CountDownLatch(1),release=new CountDownLatch(1);
  AlertDialog d=MapSearchDialog.show(a,1,2,(x,y)->fail(),()->new PlaceSearchClient(url->new Response(url,200,"{\"features\":[]}".getBytes()){
   public int getResponseCode(){start.countDown();try{release.await(3,TimeUnit.SECONDS);}catch(Exception e){}return 200;}
   public void disconnect(){release.countDown();}
  }));
  View root=d.getWindow().getDecorView();step(60); EditText input=(EditText)find(root,"EditText");input.setText("Old town");
  find(root,"Search").performClick();waitFor(()->start.getCount()==0);
  input.setText("1,2");waitFor(()->release.getCount()==0);Thread.sleep(60);step(50);
  assertNotNull(find(root,"Coordinates · available offline"));assertNull(find(root,"No online matches. Try adding a city."));
  d.dismiss();step(5);
 }
 static MapTileSource.Tile t(int x){return new MapTileSource.Tile(3,x,1,x*256,0);}
 void start(MapTileSource.Connection handler){
  source=new MapTileSource(changes::incrementAndGet,status,dir,true,url->{
   if(url.getPath().endsWith("/0/0/0@2x.png"))return new Response(url,404,image);
   calls.incrementAndGet();return handler.open(url);
  });
  source.setViewport(Arrays.asList(t(1)));step(50);
 }
 File seed(int x,byte[] data)throws Exception{
  File folder=new File(dir,"dark");folder.mkdirs();
  File file=new File(folder,"3-"+x+"-1.png");Files.write(file.toPath(),data);return file;
 }
 boolean available(){return source.bitmap("3-1-1")!=null;}
 @Test public void cached()throws Exception{
  seed(1,image);start(url->new Response(url,500,null));
  waitFor(()->available()&&status.getVisibility()==View.GONE);
  assertEquals(0,calls.get());
 }
 @Test public void brokenDirectory()throws Exception{
  dir=new File(dir,"file");assertTrue(dir.createNewFile());
  start(url->new Response(url,200,image));
  waitFor(this::available);assertEquals(1,calls.get());
  source.close();start(url->new Response(url,500,null));
  step(100);assertTrue(available());assertEquals(1,calls.get());
 }
 @Test public void corruptCache()throws Exception{
  File old=seed(1,new byte[]{1,2,3,4});start(url->new Response(url,200,image));
  waitFor(this::available);assertArrayEquals(image,Files.readAllBytes(old.toPath()));
 }
 @Test public void staleTile()throws Exception{
  File old=seed(1,png(Color.RED));assertTrue(old.setLastModified(System.currentTimeMillis()-TimeUnit.DAYS.toMillis(10)));
  CountDownLatch gate=new CountDownLatch(1);
  start(url->new Response(url,200,image){
   public int getResponseCode(){try{gate.await(4,TimeUnit.SECONDS);}catch(Exception e){}return 200;}
  });
  waitFor(()->available()&&calls.get()==1);
  assertEquals(Color.RED,source.bitmap("3-1-1").getPixel(0,0));
  gate.countDown();waitFor(()->source.bitmap("3-1-1").getPixel(0,0)==Color.BLUE);
  assertEquals(1,calls.get());
 }
 @Test public void retry()throws Exception{
  start(url->new Response(url,calls.get()==1?500:200,image));
  waitFor(()->status.getText().toString().contains("Tap"));
  step(1000);assertEquals(1,calls.get());step(1100);
  waitFor(this::available);assertEquals(2,calls.get());
 }
 @Test public void manual()throws Exception{
  start(url->new Response(url,calls.get()==1?404:200,image));
  waitFor(()->status.getText().toString().contains("Tap"));
  step(100000);assertEquals(1,calls.get());
  source.clearFailures();waitFor(this::available);assertEquals(2,calls.get());
 }
 @Test public void providerLimit()throws Exception{
  start(url->new Response(url,429,null));
  for(int i=1;i<=4;i++){
   final int count=i;
   waitFor(()->calls.get()==count&&ready.get()>SystemClock.elapsedRealtime());
   Thread.sleep(25);step(10);assertFalse(status.isEnabled());
   step(9400);assertEquals(i,calls.get());
   step(i==3?20700:700);
  }
  step(120000);Thread.sleep(20);step(10);assertEquals(4,calls.get());assertTrue(status.isEnabled());
 }
 @Test public void fastDiskWhileNetworkFull()throws Exception{
  seed(5,image);
  CountDownLatch gate=new CountDownLatch(1);
  start(url->new Response(url,200,image){
   public int getResponseCode(){try{gate.await(4,TimeUnit.SECONDS);}catch(Exception e){}return 200;}
  });
  source.setViewport(Arrays.asList(t(1),t(2),t(3),t(4)));step(50);
  waitFor(()->calls.get()==4);
  source.setViewport(Arrays.asList(t(1),t(2),t(3),t(4),t(5)));step(50);
  waitFor(()->source.bitmap("3-5-1")!=null);assertFalse(available());assertEquals(4,calls.get());gate.countDown();
  waitFor(this::available);
 }
 @Test public void leaveViewport()throws Exception{
  CountDownLatch gate=new CountDownLatch(1),opened=new CountDownLatch(1);
  start(url->new Response(url,200,image){
   public int getResponseCode(){opened.countDown();try{gate.await(4,TimeUnit.SECONDS);}catch(Exception e){}return 200;}
   public void disconnect(){gate.countDown();}
  });
  waitFor(()->opened.getCount()==0);
  source.setViewport(Collections.emptyList());step(60);
  waitFor(()->gate.getCount()==0);
  Thread.sleep(40);step(60);assertFalse(available());assertEquals(0,changes.get());
  assertEquals(View.GONE,status.getVisibility());
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void landscape() throws Exception{
  ready.set(SystemClock.elapsedRealtime()+600000);
  Control.setDarkTheme(false);
  AlertDialog d=WorldMapDialog.show(a,37.781,-122.405,(x,y)->false,(x,y)->false,(r,l)->false);
  View root=d.getWindow().getDecorView();step(100);View map=find(root,"MapView");
  waitFor(()->find(root,"Map service busy · retries paused")!=null);
  tap(map,250,144);snap(root,"map-land");
  assertTrue(find(root,"Clear pin").isShown());
  find(root,"Open route builder").performClick();snap(root,"land-route");
  d.dismiss();step(10);
 }
 @Test @Config(qualifiers="w320dp-h540dp-mdpi") public void smallScreen()throws Exception{
  ready.set(SystemClock.elapsedRealtime()+600000);Control.setDarkTheme(false);
  AlertDialog d=WorldMapDialog.show(a,37.781,-122.405,(x,y)->false,(x,y)->false,(r,l)->false);
  View root=d.getWindow().getDecorView();step(100);View map=find(root,"MapView");
  waitFor(()->find(root,"Map service busy · retries paused")!=null);
  tap(map,190,192);snap(root,"map-small");
  assertTrue(find(root,"Clear pin").isShown());
  find(root,"Search places, addresses or coordinates").performClick();step(40);
  AlertDialog search=ShadowAlertDialog.getLatestAlertDialog();
  View searchRoot=search.getWindow().getDecorView();
  ((EditText)find(searchRoot,"EditText")).setText("51.5123, -0.09");
  find(searchRoot,"Show pin").performClick();step(70);
  assertEquals(51.5123,(double)UiTest.field(map,"latitude"),0);assertTrue(d.isShowing());
  find(root,"Previous map view").performClick();step(20);
  assertNotEquals(51.5123,(double)UiTest.field(map,"latitude"),0);
  d.dismiss();step(10);
 }
 @Test public void offlineParent()throws Exception{
  File folder=new File(dir,"dark");folder.mkdirs();
  File parent=new File(folder,"2-0-0.png");Files.write(parent.toPath(),image);
  assertTrue(parent.setLastModified(System.currentTimeMillis()-TimeUnit.DAYS.toMillis(15)));
  ready.set(SystemClock.elapsedRealtime()+60000);
  start(url->{throw new AssertionError("Network");});
  waitFor(()->source.bitmap("2-0-0")!=null);
  assertNull(source.bitmap("3-1-1"));assertEquals(0,calls.get());
  assertArrayEquals(new String[]{"2-0-0","1-0-0","0-0-0"},t(1).parents);
  assertArrayEquals(new String[]{"4-2-2","4-3-2","4-2-3","4-3-3"},t(1).children);
  source.setViewport(Arrays.asList(new MapTileSource.Tile(2,0,0,0,0)));
  assertNull(source.bitmap("2-0-0"));
  step(50);waitFor(()->source.bitmap("2-0-0")!=null);
  assertEquals(0,calls.get());
  ready.set(0);
 }
 @Test public void chooseFavorite()throws Exception{
  new SavedPlaces(a).add(new SavedPlaces.Entry("Ferry Building",37.795,-122.393,"Waterfront"));
  ready.set(SystemClock.elapsedRealtime()+600000);Control.setDarkTheme(false);
  AlertDialog d=WorldMapDialog.show(a,37.781,-122.405,(x,y)->{fail();return false;},(x,y)->{fail();return false;});
  View root=d.getWindow().getDecorView();step(60);
  find(root,"Search places, addresses or coordinates").performClick();step(40);
  AlertDialog search=ShadowAlertDialog.getLatestAlertDialog();
  View searchRoot=search.getWindow().getDecorView();
  ((EditText)find(searchRoot,"EditText")).setText("waterfront");
  waitFor(()->find(searchRoot,"Ferry Building")!=null);
  ((View)find(searchRoot,"Ferry Building").getParent()).performClick();step(100);
  assertFalse(search.isShowing());assertTrue(d.isShowing());
  View map=find(root,"MapView");
  assertEquals(37.795,(double)UiTest.field(map,"latitude"),0);
  assertEquals(-122.393,(double)UiTest.field(map,"longitude"),0);
  assertEquals("Ferry Building",UiTest.field(map,"placeName"));
  assertEquals(37.781,Control.engine.latitude,0);
  waitFor(()->find(root,"Map service busy · retries paused")!=null);
  snap(root,"map-favorite");d.dismiss();step(20);
 }
 @Test public void onlineResult()throws Exception{
  double[] pin={0,0};
  String json="{\"features\":[{\"geometry\":{\"type\":\"Point\",\"coordinates\":[-122.41,37.81]},\"properties\":{\"name\":\"Pier 39\",\"city\":\"San Francisco\"}}]}";
  AlertDialog search=MapSearchDialog.show(a,37.781,-122.405,(x,y)->{pin[0]=x;pin[1]=y;},()->new PlaceSearchClient(url->{
    calls.incrementAndGet();return new Response(url,200,json.getBytes());
  }));
  View root=search.getWindow().getDecorView();step(50);
  EditText edit=(EditText)find(root,"EditText");edit.setText("Pier");step(100);
  assertEquals(0,calls.get());find(root,"Search").performClick();
  waitFor(()->find(root,"Pier 39")!=null);assertEquals(1,calls.get());
  View previous=(View)find(root,"Pier 39").getParent();
  edit.setText("Pier ");previous.performClick();step(20);
  assertArrayEquals(new double[]{0,0},pin,0);assertTrue(search.isShowing());
  find(root,"Search").performClick();waitFor(()->find(root,"Pier 39")!=null);assertEquals(1,calls.get());
  ((View)find(root,"Pier 39").getParent()).performClick();step(20);
  assertArrayEquals(new double[]{37.81,-122.41},pin,0);assertFalse(search.isShowing());
 }
}
