package dev.pgrazor;
import android.view.*;
import android.widget.*;
import android.app.*;
import android.graphics.*;
import android.net.Uri;
import java.lang.reflect.*;
import java.io.*;
import java.util.*;
import java.util.function.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import org.json.*;import android.content.*;import java.nio.file.*;
@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE,sdk=34,qualifiers="w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class BackupTest {
 Activity a;SavedPlaces store;SettingsBackup screen;JSONObject input,prefs;File file;SharedPreferences map;
 AlertDialog latest(){return ShadowAlertDialog.getLatestAlertDialog();}
 View root(){return latest().getWindow().getDecorView();}
 void idle(){ShadowLooper.idleMainLooper(40,java.util.concurrent.TimeUnit.MILLISECONDS);}
 String status(){try{return ((TextView)UiTest.field(screen,"status")).getText().toString();}catch(Exception e){throw new RuntimeException(e);}}
 void waitFor(BooleanSupplier done)throws Exception{
  for(int i=0;i<250;i++){idle();if(done.getAsBoolean())return;Thread.sleep(10);}
  fail("timeout "+status());
 }
 View item(View v,String text){
  if(v instanceof TextView&&((TextView)v).getText().toString().startsWith(text))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View child=item(g.getChildAt(i),text);if(child!=null)return child;}}
  return null;
 }
 void tap(String text){View v=item(root(),text);assertNotNull(text,v);assertTrue(text,v.isEnabled());v.performClick();idle();}
 void shot(String id)throws Exception{idle();root().jumpDrawablesToCurrentState();idle();new UiTest().screenshot(root(),id);}
 @Before public void setup()throws Exception{
  Field payload=PgAssets.class.getDeclaredField("payload");payload.setAccessible(true);payload.set(null,null);
  a=Robolectric.buildActivity(Activity.class).setup().get();
  Method load=Control.class.getDeclaredMethod("loadSettings",Application.class);load.setAccessible(true);load.invoke(null,a.getApplication());
  Control.setDarkTheme(true);Control.engine.stop();Control.engine.speed(5);
  map=AccountProfiles.preferences(a,"pgrazor-map");map.edit().putBoolean("Gyms",true).putBoolean("Stops",true).commit();
  store=new SavedPlaces(a);store.add(new SavedPlaces.Entry("Meadow",1,2));store.add(new SavedPlaces.Entry("Park",3,4));
  file=new File(a.getFilesDir(),"input.json");screen=new SettingsBackup(a);screen.show();idle();
  JSONArray places=new JSONArray();
  for(String n:new String[]{"Park","Lake","Arches"})places.put(new JSONObject().put("id","id"+n).put("name",n).put("latitude",1).put("longitude",2));
  prefs=new JSONObject().put("pgrazor-map",new JSONObject().put("Stops",false).put("S2 L14",true))
   .put("pgrazor-overlays",new JSONObject().put("vgp.fx",.8))
   .put("pgrazor-livefeed",new JSONObject().put("radius",2))
   .put(BackupReview.FAVORITES,new JSONObject().put("places",places.toString()));
  input=new JSONObject().put("format","PGRazor settings").put("version",1).put("speedKmh",9.3)
    .put("settings",new JSONObject().put("darkTheme","false")).put("preferences",prefs);
 }
 void open()throws Exception{
  Files.write(file.toPath(),input.toString().getBytes());screen.result(72,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(file)));
  waitFor(()->latest()!=null&&latest().isShowing()&&item(root(),"Review backup")!=null);
 }
 void done()throws Exception{waitFor(()->!screen.isBusy());}
 @Test public void cancel()throws Exception{
  open();shot("backup-review");tap("Cancel");done();
  assertTrue(map.getBoolean("Stops",false));assertEquals(2,store.read().entries.size());assertEquals(5,Control.engine.speedKmh,0);
 }
 void findChecks(){assertFalse(((CheckBox)item(root(),"Feature settings")).isChecked());assertFalse(((CheckBox)item(root(),"Walking speed")).isChecked());}
 @Test public void merge()throws Exception{
  Control.engine.walkRoute(new double[][]{{50,10},{45,11}},false);long token=Control.engine.activeRouteToken();
  open();tap("Feature settings");tap("Walking speed");findChecks();tap("Add 2 new");assertTrue(((RadioButton)item(root(),"Add 2 new")).isChecked());UiTest.find(root(),ScrollView.class).fullScroll(View.FOCUS_DOWN);idle();shot("backup-merge");Files.write(file.toPath(),"{}".getBytes());
  tap("Restore");done();assertEquals(status(),4,store.read().entries.size());
  assertEquals(token,Control.engine.activeRouteToken());assertEquals(5,Control.engine.speedKmh,0);
  assertFalse(map.getBoolean("Stops",true));assertTrue(map.getBoolean("Gyms",false));assertTrue(map.getBoolean("S2 L14",false));
 }
 @Test public void stale()throws Exception{
  open();tap("Add 2 new");store.add(new SavedPlaces.Entry("New place",4,3));tap("Restore");done();
  assertTrue(status(),status().contains("changed during review"));assertEquals(3,store.read().entries.size());assertTrue(map.getBoolean("Stops",false));
 }
 @Test public void clear()throws Exception{
  prefs.getJSONObject(BackupReview.FAVORITES).put("places","[]");open();tap("Replace all");tap("Restore");shot("backup-confirm");
  tap("Cancel");assertEquals(2,store.read().entries.size());

 }
 @Test public void fullRestore()throws Exception{
  open();tap("Replace all");tap("Restore");latest().getButton(-1).performClick();done();
  assertEquals(status(),3,store.read().entries.size());assertEquals(9.3,Control.engine.speedKmh,.001);assertFalse(Control.darkTheme());
 }
 @Test public void rollback()throws Exception{
  open();tap("Add 2 new");
  Field field=Control.class.getDeclaredField("settingsFile");field.setAccessible(true);Object old=field.get(null);
  try{field.set(null,null);tap("Restore");done();assertTrue(status(),status().contains("not ready"));
    assertEquals(2,store.read().entries.size());assertTrue(map.getBoolean("Stops",false));assertFalse(map.contains("S2 L14"));
  }finally{field.set(null,old);}
 }
 @Test public void corrupt()throws Exception{
  Files.write(file.toPath(),new byte[]{(byte)0xff});screen.result(72,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(file)));done();
  assertFalse(status().contains("restored"));assertEquals(2,store.read().entries.size());
 }
 @Test public void exportAndRead()throws Exception{
  screen.result(71,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(file)));done();
  assertTrue(status(),status().contains("exported"));JSONObject saved=BackupReview.read(new FileInputStream(file));
  assertTrue(saved.getJSONObject("preferences").getJSONObject(BackupReview.FAVORITES).getString("places").contains("Meadow"));
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void landscape()throws Exception{
  Control.setDarkTheme(false);open();shot("backup-land");tap("Restore");done();assertEquals(2,store.read().entries.size());
 }
 @Test public void homeAndDetails()throws Exception{
  idle();new UiTest().screenshot(a.getWindow().getDecorView(),"backup-home");
  open();tap("Show feature changes");assertNotNull(item(root(),"Dark theme"));shot("backup-details");
  tap("Hide feature changes");tap("Cancel");done();
 }
 @Test public void saveFailureBeforeReplace()throws Exception{
  SettingsBackup.writeFile(file,new byte[]{7,8});
  File bad=new File(file.getPath()){public File getParentFile(){return file;}};
  try{SettingsBackup.writeFile(bad,new byte[]{1});fail("accepted invalid directory");}catch(IOException expected){}
  assertArrayEquals(new byte[]{7,8},Files.readAllBytes(file.toPath()));
  SettingsBackup.writeFile(file,new byte[]{9});assertArrayEquals(new byte[]{9},Files.readAllBytes(file.toPath()));
 }
 @Test public void favoritesOnly()throws Exception{
  input.put("settings",new JSONObject()).put("speedKmh",5);prefs.remove("pgrazor-map");prefs.remove("pgrazor-overlays");prefs.remove("pgrazor-livefeed");
  open();assertFalse(item(root(),"Restore").isEnabled());
  tap("Add 2 new");tap("Restore");done();assertEquals(4,store.read().entries.size());
 }
 @Test public void noChanges()throws Exception{
  input.put("settings",new JSONObject()).put("speedKmh",5).put("preferences",new JSONObject());
  Files.write(file.toPath(),input.toString().getBytes());screen.result(72,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(file)));done();
  assertTrue(status(),status().startsWith("No changes"));
 }
 @Test public void rooted()throws Exception{
  PgAssets.usePayload(new File("assets.zip"),new File("."));
  screen=new SettingsBackup(a);screen.show();idle();AlertDialog parent=latest();
  tap("Export settings");latest().getButton(-1).performClick();idle();done();
  File destination=new File(a.getExternalFilesDir(null),"PGRazor-settings.json");
  assertTrue(status(),destination.isFile());assertTrue(destination.length()>100);
  map.edit().putBoolean("Stops",false).commit();
  View v=parent.getWindow().getDecorView();item(v,"Import settings").performClick();idle();latest().getButton(-1).performClick();idle();
  waitFor(()->item(root(),"Review backup")!=null);
  tap("Restore");done();assertTrue(status(),map.getBoolean("Stops",false));
 }
}
