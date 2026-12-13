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
public class UiTest{
 Activity a;
 FrameLayout parent;
 static <T>T fake(Class<T> i){return i.cast(Proxy.newProxyInstance(i.getClassLoader(),new Class[]{i},(p,m,o)->null));}
 static Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
 void layout(){ShadowLooper.idleMainLooper();ShadowLooper.idleMainLooper();}
 @Before public void setup()throws Exception{ PgAssets.usePayload(new File("itinerary-assets.zip"),new File("."));
  Control.setDarkTheme(true);Control.setQuickMenuOrder(null);Control.setQuickMenuLabels(false);for(int i=0;i<19;i++)if(!Control.quickMenuVisible(1<<i))Control.setQuickMenuVisible(1<<i,true);Control.setAutoThrow(false);
  a=Robolectric.buildActivity(Activity.class).setup().get();
  parent=new FrameLayout(a);a.setContentView(parent);layout();
 }
 void screenshot(View view,String file)throws Exception{
  Bitmap b=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);
  Canvas c=new Canvas(b);c.drawColor(0xff33434a);view.draw(c);
  try(FileOutputStream os=new FileOutputStream(file+".png")){b.compress(Bitmap.CompressFormat.PNG,100,os);}
 }
 @Test public void menu()throws Exception{
  View anchor=new View(a);parent.addView(anchor,48,48);
  QuickMenu q=new QuickMenu(a,parent,anchor,fake(QuickMenu.Listener.class));
  q.show();layout();
  LinearLayout card=(LinearLayout)field(q,"card");
  System.out.println("grid "+card.getWidth()+"x"+card.getHeight()+" rows "+card.getChildCount());
  assertEquals(5,card.getChildCount());
  screenshot(parent,"menu");
  View first=((ViewGroup)card.getChildAt(0)).getChildAt(0);
  assertEquals("Map",first.getContentDescription());
  assertTrue(first.performLongClick());assertTrue(q.isShowing());
  Control.setQuickMenuLabels(true);q.onRefresh();layout();
  assertEquals(20,card.getChildCount());screenshot(parent,"list");
  for(int i=0;i<19;i++)Control.setQuickMenuVisible(1<<i,false);
  q.onRefresh();layout();assertEquals(1,card.getChildCount());
  assertEquals("Settings. Hold to customize shortcuts.",((ViewGroup)card.getChildAt(0)).getChildAt(0).getContentDescription());
  q.destroy();assertEquals(1,parent.getChildCount());
 }
 @Test public void activityPanel()throws Exception{
  AutomationPanel.showActive(a);layout();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
  assertTrue(d.isShowing());screenshot(d.getWindow().getDecorView(),"active");
  d.dismiss();layout();
 }
 static <T> T find(View v,Class<T> type){
   if(type.isInstance(v))return type.cast(v);
   if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
     T child=find(((ViewGroup)v).getChildAt(i),type);if(child!=null)return child;
   }
   return null;
 }
 @Test public void settings()throws Exception{
  SettingsPanel p=new SettingsPanel(a,fake(SettingsPanel.Host.class));
  parent.addView(p.view(),-1,-1);p.show();layout();
  screenshot(parent,"home");
  EditText e=(EditText)field(p,"searchField");e.setText("auto");layout();
  LinearLayout results=(LinearLayout)field(p,"results");
  assertTrue(results.getChildCount()>3);
  ScrollView scroll=(ScrollView)field(p,"bodyScroll");scroll.scrollTo(0,110);layout();int y=scroll.getScrollY();
  results.getChildAt(2).performClick();layout();assertEquals(View.GONE,results.getVisibility());
  ((View)field(p,"backIcon")).performClick();layout();
  assertEquals("auto",e.getText().toString());assertEquals(View.VISIBLE,results.getVisibility());
  assertEquals(y,scroll.getScrollY());screenshot(parent,"results");
  p.hide();p.show();layout();assertEquals("",e.getText().toString());
  p.close();
 }
 @Test public void activityLive()throws Exception{
  AutomationPanel.show(a);layout();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
  View decor=d.getWindow().getDecorView();screenshot(decor,"tasks");
  CheckBox check=find(decor,CheckBox.class);
  assertEquals("Running only (0)",check.getText().toString());
  Field f=EzDailies.class.getDeclaredField("running");f.setAccessible(true);
  Field msg=EzDailies.class.getDeclaredField("message");msg.setAccessible(true);String before=(String)msg.get(null);msg.set(null,"Starting");
  f.setBoolean(null,true);
  try{
   ShadowLooper.idleMainLooper(1100,java.util.concurrent.TimeUnit.MILLISECONDS);
   assertEquals("Running only (1)",check.getText().toString());
   check.performClick();layout();screenshot(decor,"running");
  }finally{f.setBoolean(null,false);msg.set(null,before);}
  ShadowLooper.idleMainLooper(1100,java.util.concurrent.TimeUnit.MILLISECONDS);
  assertEquals("Running only (0)",check.getText().toString());
  d.dismiss();layout();
 }
 @Test @Config(qualifiers="w240dp-h320dp-mdpi") public void smallMenu()throws Exception{
  View anchor=new View(a);parent.addView(anchor,48,48);
  QuickMenu q=new QuickMenu(a,parent,anchor,fake(QuickMenu.Listener.class));
  q.applyScale(1.5f);q.show();layout();
  LinearLayout card=(LinearLayout)field(q,"card");
  assertEquals(10,card.getChildCount());
  ScrollView sv=(ScrollView)field(q,"viewport");assertTrue(sv.getWidth()*1.5<=parent.getWidth());
  assertTrue(sv.getHeight()*1.5<=parent.getHeight());screenshot(parent,"small");
  q.destroy();
 }
 @Test public void customize()throws Exception{
  SettingsPanel p=new SettingsPanel(a,fake(SettingsPanel.Host.class));
  parent.addView(p.view(),-1,-1);
  View anchor=new View(a);parent.addView(anchor,48,48);
  QuickMenu.Listener callbacks=(QuickMenu.Listener)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{QuickMenu.Listener.class},(o,m,args)->{
   if(m.getName().equals("onCustomizeMenu")){p.show();p.customizeMenu();}
   return null;
  });
  QuickMenu q=new QuickMenu(a,parent,anchor,callbacks);
  q.show();layout();
  LinearLayout card=(LinearLayout)field(q,"card");
  ((ViewGroup)card.getChildAt(4)).getChildAt(3).performLongClick();layout();
  assertFalse(q.isShowing());assertTrue(p.isVisible());
  Switch choice=(Switch)field(p,"quickLabelsSwitch");
  assertTrue(choice.isShown());assertTrue(choice.getGlobalVisibleRect(new Rect()));
  choice.performClick();assertTrue(Control.quickMenuLabels());ShadowLooper.idleMainLooper(1200,java.util.concurrent.TimeUnit.MILLISECONDS);
  screenshot(parent,"customize");p.close();q.destroy();
 }
 @Test public void overlay()throws Exception{
  TextView pill=new TextView(a);parent.addView(pill,220,50);int[] taps={0};
  pill.setOnClickListener(v->taps[0]++);OverlayDrag drag=OverlayDrag.attach(parent,pill,"automation");
  layout();drag.fitToBounds(2f);assertTrue(OverlayDrag.visualWidth(pill)<=parent.getWidth());
  drag.onTouch(pill,MotionEvent.obtain(0,1,MotionEvent.ACTION_DOWN,2,2,0));
  drag.onTouch(pill,MotionEvent.obtain(0,2,MotionEvent.ACTION_MOVE,900,1000,0));
  drag.onTouch(pill,MotionEvent.obtain(0,3,MotionEvent.ACTION_UP,900,1000,0));
  assertEquals(0,taps[0]);assertTrue(drag.hasSaved());assertTrue(pill.getY()>0);
  drag.fitToBounds(1.2f);assertTrue(pill.getY()+OverlayDrag.visualHeight(pill)<=parent.getHeight());
  drag.onTouch(pill,MotionEvent.obtain(0,5,MotionEvent.ACTION_DOWN,5,5,0));
  drag.onTouch(pill,MotionEvent.obtain(0,6,MotionEvent.ACTION_UP,5,5,0));
  assertEquals(1,taps[0]);drag.detach();
 }
 @Test public void reordered()throws Exception{
  Control.setDarkTheme(false);Control.setQuickMenuOrder(new int[]{18,13,2,1});
  Control.setQuickMenuVisible(4,false);
  View anchor=new View(a);parent.addView(anchor,48,48);
  QuickMenu q=new QuickMenu(a,parent,anchor,fake(QuickMenu.Listener.class));q.show();layout();
  LinearLayout card=(LinearLayout)field(q,"card");ViewGroup first=(ViewGroup)card.getChildAt(0);
  assertEquals("Mini window",first.getChildAt(0).getContentDescription());
  assertTrue(first.getChildAt(2).getContentDescription().toString().startsWith("Walking speed"));
  boolean before=Control.autoThrow();first.getChildAt(1).performClick();layout();
  assertEquals(!before,Control.autoThrow());assertTrue(q.isShowing());screenshot(parent,"light");q.destroy();
 }
 @Test public void largeText()throws Exception{
  RuntimeEnvironment.setFontScale(1.6f);
  try{
   View anchor=new View(a);parent.addView(anchor,48,48);
   QuickMenu q=new QuickMenu(a,parent,anchor,fake(QuickMenu.Listener.class));q.show();layout();
   LinearLayout card=(LinearLayout)field(q,"card");
   assertEquals(5,card.getChildCount());screenshot(parent,"large");
   Control.setQuickMenuLabels(true);q.onRefresh();layout();screenshot(parent,"large-list");
   assertEquals(20,card.getChildCount());
   ViewGroup speed=(ViewGroup)((ViewGroup)card.getChildAt(1)).getChildAt(0);
   assertTrue(((TextView)speed.getChildAt(1)).getText().toString().contains("km/h"));
   q.destroy();
  }finally{RuntimeEnvironment.setFontScale(1);}
 }
 @Test public void runningLink()throws Exception{
  Field f=EzDailies.class.getDeclaredField("running");f.setAccessible(true);
  Field msg=EzDailies.class.getDeclaredField("message");msg.setAccessible(true);String before=(String)msg.get(null);
  msg.set(null,"Starting");f.setBoolean(null,true);
  SettingsPanel p=new SettingsPanel(a,fake(SettingsPanel.Host.class));
  try{
   parent.addView(p.view(),-1,-1);p.show();p.applyTheme();layout();
   TextView active=(TextView)field(p,"activeTasks");assertTrue(active.isShown());assertTrue(active.getText().toString().contains("EZ Button Dailies"));
   screenshot(parent,"home-active");active.performClick();layout();
   AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
   CheckBox check=find(d.getWindow().getDecorView(),CheckBox.class);
   assertTrue(check.isChecked());assertEquals("Running only (1)",check.getText().toString());
   d.dismiss();layout();
  }finally{f.setBoolean(null,false);msg.set(null,before);p.close();}
 }
}
