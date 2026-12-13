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
@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE,sdk=34,qualifiers="w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FavoritesUiTest {
 Activity a;SavedPlaces store; FavoritesDialog favorites;
 SavedPlaces.Entry selected;
 AlertDialog latest(){return ShadowAlertDialog.getLatestAlertDialog();}
 void idle(){ShadowLooper.idleMainLooper();ShadowLooper.idleMainLooper();}
 void waitFor(BooleanSupplier done)throws Exception{
  for(int i=0;i<250;i++){idle();if(done.getAsBoolean())return;Thread.sleep(15);}
  fail("timeout");
 }
 static <T> T find(View v,Class<T> type){return UiTest.find(v,type);}
 void shot(String id)throws Exception{idle();new UiTest().screenshot(latest().getWindow().getDecorView(),id);}
 @Before public void setup()throws Exception{
  a=Robolectric.buildActivity(Activity.class).setup().get();
  a.getSharedPreferences("pgrazor-saved-places-v1",0).edit().clear().commit();
  Control.setDarkTheme(true);
  store=new SavedPlaces(a);
  favorites=new FavoritesDialog(a,(x,y)->false,(x,y)->false,e->selected=e);
  store.add(new SavedPlaces.Entry("Ueno Park",35.715,139.774,"Tokyo"));
  store.add(new SavedPlaces.Entry("Central Park",40.783,-73.966,"New York"));
  store.add(new SavedPlaces.Entry("Musée du Louvre",48.861,2.336,"Paris"));
  store.add(new SavedPlaces.Entry("Golden Gate Park",37.769,-122.486,"San Francisco"));
  Control.engine.latitude=37.75;Control.engine.longitude=-122.46;
 }
 ListView list()throws Exception{
  favorites.open(37.77,-122.45,"Test");
  ListView list=find(latest().getWindow().getDecorView(),ListView.class);
  waitFor(()->list.getCount()==4);idle();return list;
 }
 void tap(ListView list,int i){assertTrue(list.performItemClick(list.getChildAt(i),i,i));idle();}
 View button(View v,String text){
  if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
   View w=button(((ViewGroup)v).getChildAt(i),text);if(w!=null)return w;
  }
  return null;
 }
 void press(String text){View v=button(latest().getWindow().getDecorView(),text);assertTrue(v.isShown());assertTrue(v.performClick());idle();}
 @Test public void library()throws Exception{
  ListView list=list();View root=latest().getWindow().getDecorView();
  shot("favorites");
  assertEquals("Ueno Park",((FavoriteCatalog.Row)list.getItemAtPosition(0)).place.name);
  find(root,CheckBox.class).performClick();idle();
  assertEquals("Golden Gate Park",((FavoriteCatalog.Row)list.getItemAtPosition(0)).place.name);
  shot("nearest");
  find(root,EditText.class).setText("paris musee");idle();
  assertEquals(1,list.getCount());
  tap(list,0);shot("actions");
  ScrollView options=find(latest().getWindow().getDecorView(),ScrollView.class);
  press("Show on map");
  assertNotNull(selected);assertEquals("Musée du Louvre",selected.name);
 }
 @Test public void deleteUndo()throws Exception{
  ListView list=list();AlertDialog lib=latest();
  tap(list,1);ScrollView options=find(latest().getWindow().getDecorView(),ScrollView.class);
  ViewGroup choices=(ViewGroup)options.getChildAt(0);
  press("Delete");
  latest().getButton(-1).performClick();waitFor(()->list.getCount()==3);
  Button undo=(Button) ((ViewGroup)list.getParent()).getChildAt(3);
  new UiTest().screenshot(lib.getWindow().getDecorView(),"undo");assertTrue(undo.isShown());undo.performClick();waitFor(()->list.getCount()==4);
  assertEquals("Central Park",store.read().entries.get(1).name);assertTrue(lib.isShowing());
 }
 @Test public void edit()throws Exception{
  ListView list=list();tap(list,1);ScrollView options=find(latest().getWindow().getDecorView(),ScrollView.class);
  ViewGroup choices=(ViewGroup)options.getChildAt(0);press("Edit name or folder");
  AlertDialog form=latest();
  EditText title=find(form.getWindow().getDecorView(),EditText.class);
  AutoCompleteTextView folder=find(form.getWindow().getDecorView(),AutoCompleteTextView.class);assertEquals(4,folder.getAdapter().getCount());
  shot("edit");title.setText("Ueno Park");form.getButton(-1).performClick();waitFor(()->title.getError()!=null);
  title.setText("Central");folder.setText("NYC");form.getButton(-1).performClick();waitFor(()->!form.isShowing());
  assertEquals("NYC",store.read().entries.get(1).folder);
 }
 @Test public void review()throws Exception{
  ListView list=list();
  Uri uri=Uri.parse("content://local/test.csv");
  ((ShadowContentResolver)org.robolectric.shadow.api.Shadow.extract(a.getContentResolver())).registerInputStream(uri,new ByteArrayInputStream("name,lat,lon,folder\nUeno Park,35.7,139.7,Tokyo\nHyde Park,51.507,-0.17,London\nYoyogi Park,35.67,139.69,Tokyo\nInvalid,100,200,Test".getBytes("UTF-8")));
  Method review=FavoritesDialog.class.getDeclaredMethod("review",Uri.class);review.setAccessible(true);review.invoke(favorites,uri);
  waitFor(()->latest().getButton(-1)!=null&&latest().getButton(-1).getText().toString().equals("Add 2"));
  shot("review");assertEquals(4,store.read().entries.size());
  find(latest().getWindow().getDecorView(),CheckBox.class).performClick();
  assertEquals("Add 1",latest().getButton(-1).getText().toString());latest().getButton(-1).performClick();
  waitFor(()->list.getCount()==5);assertEquals("Yoyogi Park",store.read().entries.get(4).name);
 }
 @Test @Config(qualifiers="w640dp-h320dp-mdpi") public void landscape()throws Exception{
  ListView l=list();shot("land");assertTrue(l.getHeight()>0);assertTrue(l.getChildCount()>0);
 }
 @Test public void canceledReview()throws Exception{
  ListView l=list();Uri uri=Uri.parse("content://local/cancel.csv");
  ((ShadowContentResolver)org.robolectric.shadow.api.Shadow.extract(a.getContentResolver())).registerInputStream(uri,new ByteArrayInputStream("name,lat,lon\nTest,10,30".getBytes("UTF-8")));
  Method review=FavoritesDialog.class.getDeclaredMethod("review",Uri.class);review.setAccessible(true);review.invoke(favorites,uri);
  waitFor(()->latest().getButton(-1)!=null&&"Add 1".contentEquals(latest().getButton(-1).getText()));
  latest().getButton(-2).performClick();idle();assertEquals(4,store.read().entries.size());
 }
 @Test public void dismissal()throws Exception{
  favorites.open(12,3,"Test");AlertDialog d=latest();favorites.close();
  Thread.sleep(150);idle();assertFalse(d.isShowing());assertEquals(4,store.read().entries.size());
 }
 @Test public void travelOff()throws Exception{
  Field f=Control.class.getDeclaredField("desiredEnabled");f.setAccessible(true);boolean orig=f.getBoolean(null);f.setBoolean(null,false);
  try{
   ListView l=list();tap(l,0);View v=latest().getWindow().getDecorView();assertNull(button(v,"Walk here"));assertNotNull(button(v,"Edit name or folder"));
  }finally{f.setBoolean(null,orig);}
 }
 @Test public void backupRoundTrip()throws Exception{
  Method load=Control.class.getDeclaredMethod("loadSettings",Application.class);load.setAccessible(true);
  Method save=SettingsBackup.class.getDeclaredMethod("snapshot",android.content.Context.class,boolean.class);save.setAccessible(true);
  Method restore=SettingsBackup.class.getDeclaredMethod("restore",android.content.Context.class,BackupReview.class,Set.class,BackupReview.Places.class);restore.setAccessible(true);
  load.invoke(null,a.getApplication());
  org.json.JSONObject backup=(org.json.JSONObject)save.invoke(null,a,true);
  SettingsBackupRules.removeInvalid(backup);
  org.json.JSONObject places=backup.getJSONObject("preferences").getJSONObject("pgrazor-saved-places-v1");
  String raw=places.getString("places");
  store.delete(store.read().entries.get(0));
  places.remove("places");
  restore.invoke(null,a,new BackupReview((org.json.JSONObject)save.invoke(null,a,false),backup),Collections.emptySet(),BackupReview.Places.REPLACE);
  assertEquals(3,store.read().entries.size());
  places.put("places",raw);
  restore.invoke(null,a,new BackupReview((org.json.JSONObject)save.invoke(null,a,false),backup),Collections.emptySet(),BackupReview.Places.REPLACE);
  assertEquals(4,store.read().entries.size());assertEquals("Tokyo",store.read().entries.get(0).folder);
 }
 @Test public void emptyLibrary()throws Exception{
  for(SavedPlaces.Entry entry:store.read().entries)store.delete(entry);
  favorites.open(11,12,"A new place");AlertDialog dialog=latest();
  waitFor(()->button(dialog.getWindow().getDecorView(),"Save a place or import a file to get started.")!=null);
  dialog.getButton(-1).performClick();idle();
  AlertDialog editor=latest();
  EditText name=find(editor.getWindow().getDecorView(),EditText.class);
  assertEquals("A new place",name.getText().toString());
  editor.getButton(-1).performClick();waitFor(()->!editor.isShowing());
  assertEquals(11,store.read().entries.get(0).latitude,0);
 }
 @Test public void chooseBeyondLimit()throws Exception{
  ListView l=list();Uri uri=Uri.parse("content://local/large.csv");
  StringBuilder csv=new StringBuilder("name,lat,lon\n");for(int i=0;i<516;i++)csv.append("Place "+i+",45,20\n");
  ((ShadowContentResolver)org.robolectric.shadow.api.Shadow.extract(a.getContentResolver())).registerInputStream(uri,new ByteArrayInputStream(csv.toString().getBytes("UTF-8")));
  Method review=FavoritesDialog.class.getDeclaredMethod("review",Uri.class);review.setAccessible(true);review.invoke(favorites,uri);
  waitFor(()->latest().getButton(-1)!=null&&"Add 0".contentEquals(latest().getButton(-1).getText()));
  View preview=latest().getWindow().getDecorView();EditText search=find(preview,EditText.class);
  assertFalse(latest().getButton(-1).isEnabled());shot("large-import");
  search.setText("515");idle();CheckBox choice=find(preview,CheckBox.class);assertTrue(choice.getText().toString().startsWith("Place 515"));
  choice.performClick();idle();search.setText("Place 103");idle();CheckBox other=find(preview,CheckBox.class);assertFalse(other.isChecked());other.performClick();idle();
  assertEquals("Add 2",latest().getButton(-1).getText().toString());shot("large-selected");
  latest().getButton(-1).performClick();waitFor(()->l.getCount()==6);
  assertEquals("Place 515",store.read().entries.get(4).name);assertEquals("Place 103",store.read().entries.get(5).name);
 }
}
