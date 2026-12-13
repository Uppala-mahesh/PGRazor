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
public class OverlayTest {
 Activity a;FrameLayout parent;android.content.SharedPreferences prefs;
 java.util.List<Runnable> clean=new java.util.ArrayList<>();
 void idle(){ShadowLooper.idleMainLooper(60,java.util.concurrent.TimeUnit.MILLISECONDS);}
 void set(Class<?> type,String name,Object value)throws Exception{
  Field f=type.getDeclaredField(name);f.setAccessible(true);Object before=f.get(null);
  clean.add(0,()->{try{f.set(null,before);}catch(Exception e){throw new AssertionError(e);}});f.set(null,value);
 }
 @Before public void setup()throws Exception{
  PgAssets.usePayload(new File("assets.zip"),new File("."));
  a=Robolectric.buildActivity(Activity.class).setup().get();
  Control.setDarkTheme(true);parent=new FrameLayout(a);a.setContentView(parent);idle();
  prefs=AccountProfiles.preferences(a,"pgrazor-overlays");prefs.edit().clear().commit();
 }
 @After public void finish(){for(Runnable r:clean)r.run();}
 void event(OverlayDrag drag,View v,int action,int x,int y){MotionEvent e=MotionEvent.obtain(0,1,action,x,y,0);drag.onTouch(v,e);e.recycle();}
 void move(OverlayDrag drag,View v,int x,int y){
  event(drag,v,0,3,3);event(drag,v,2,x,y);event(drag,v,1,x,y);idle();
 }
 TextView label(String text,int w,int y){
  TextView v=new TextView(a);v.setText(text);v.setTextSize(14);v.setPadding(10,7,10,7);v.setBackground(SettingsUi.pillBackground(a));v.setTextColor(SettingsUi.ink());
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(w,-2,Gravity.TOP|Gravity.LEFT);lp.topMargin=y;lp.leftMargin=12;parent.addView(v,lp);return v;
 }
 void inside(View v){
  assertTrue(v.getHeight()>0 && v.getWidth()>0);assertTrue(v.getX()>=0&&v.getY()>=0);
  assertTrue(v.getX()+OverlayDrag.visualWidth(v)<=parent.getWidth()+.1f);
  assertTrue(v.getY()+OverlayDrag.visualHeight(v)<=parent.getHeight()+.1f);
 }
 View root(){return ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();}
 View item(View v,String key){
  if(key.contentEquals(v.getContentDescription()==null?"":v.getContentDescription())||v instanceof TextView && key.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View child=item(group.getChildAt(i),key);if(child!=null)return child;}}
  return null;
 }
 void click(String key){View target=item(root(),key);assertNotNull(key,target);assertTrue(target.isEnabled());target.performClick();idle();}
 void shot(View v,String key)throws Exception{idle();v.jumpDrawablesToCurrentState();new UiTest().screenshot(v,key);}
 @Test public void statusSources()throws Exception{
  assertNull(AutomationPanel.overlay());
  set(Friends.class,"running",true);set(Friends.class,"message","Checking requests");
  assertTrue(AutomationPanel.overlay().text.startsWith("Friends"));
  set(Friends.class,"running",false);set(GiftBatchSettings.class,"stopping",true);
  set(GiftBatchSettings.class,"phase","stopping");set(GiftBatchSettings.class,"message","Finishing current gift");
  assertTrue(AutomationPanel.overlay().text.startsWith("Send & Open Gifts"));
  set(GiftBatchSettings.class,"stopping",false);set(BatchEvolutionSettings.class,"phase","running");
  set(BatchEvolutionSettings.class,"message","Evolving");set(BatchEvolutionSettings.class,"completed",4L);set(BatchEvolutionSettings.class,"total",15L);
  assertTrue(AutomationPanel.overlay().text.contains("4/15"));
  set(EzDailies.class,"running",true);set(EzDailies.class,"message","Checking daily progress");
  AutomationPanel.Status active=AutomationPanel.overlay();assertTrue(active.text.startsWith("2 running"));
  active.open(a);idle();assertTrue(UiTest.find(root(),CheckBox.class).isChecked());
  shot(root(),"overlay-running");
  set(EzDailies.class,"running",false);set(BatchEvolutionSettings.class,"phase","idle");
  ShadowLooper.idleMainLooper(1100,java.util.concurrent.TimeUnit.MILLISECONDS);
  assertNull(AutomationPanel.overlay());assertTrue(item(root(),"Nothing is running. Clear the filter to see all tasks.").isShown());
  ShadowAlertDialog.getLatestAlertDialog().dismiss();
 }
 @Test public void tradeResultDoesNotMaskNewTask()throws Exception{
  set(Trade.class,"endedAt",android.os.SystemClock.elapsedRealtime());
  set(Friends.class,"running",true);assertTrue(AutomationPanel.overlay().text.startsWith("Friends"));
  set(Friends.class,"running",false);assertTrue(AutomationPanel.overlay().text.startsWith("Trade"));
  ShadowLooper.idleMainLooper(60000,java.util.concurrent.TimeUnit.MILLISECONDS);assertNull(AutomationPanel.overlay());
 }
 @Test public void holdAndFeed()throws Exception{
  set(OneShotAutomation.class,"hold",true);set(OneShotAutomation.class,"incenseMessage","Session complete");
  assertTrue(AutomationPanel.overlay().text.contains("Session complete"));
  set(OneShotAutomation.class,"remote",true);set(OneShotAutomation.class,"remoteMessage","Checking gyms");
  AutomationPanel.Status status=AutomationPanel.overlay();assertTrue(status.text.contains("Checking gyms"));
  set(OneShotAutomation.class,"remote",false);status.open(a);idle();
  assertNotNull(item(root(),"Remote Gym Feeding"));ShadowAlertDialog.getLatestAlertDialog().dismiss();
 }
 @Test public void cancelAndRelease()throws Exception{
  TextView view=label("Status",160,120);int[] taps={0};view.setOnClickListener(v->taps[0]++);
  OverlayDrag drag=OverlayDrag.attach(parent,view,"automation");idle();
  move(drag,view,60,100);float x=view.getX(),y=view.getY();
  event(drag,view,0,0,0);event(drag,view,2,222,444);event(drag,view,3,222,444);
  assertEquals(x,view.getX(),.01);assertEquals(y,view.getY(),.01);assertFalse(view.isPressed());
  event(drag,view,0,0,0);event(drag,view,1,150,30);assertEquals(0,taps[0]);
  event(drag,view,0,1,1);event(drag,view,1,2,2);assertEquals(1,taps[0]);
  drag.detach();prefs.edit().putFloat("automation.fx",0).apply();assertTrue(view.getX()>0);
 }
 @Test public void follower()throws Exception{
  TextView view=label("VGP",56,130),pill=label("Status changes size",440,216);
  OverlayDrag drag=OverlayDrag.attach(parent,view,pill,"vgp");idle();drag.fitToBounds(1.5f);idle();inside(pill);inside(view);
  assertTrue(pill.getY()>=view.getY()+OverlayDrag.visualHeight(view));
  move(drag,view,999,999);assertTrue(pill.getY()+OverlayDrag.visualHeight(pill)<=view.getY());inside(view);inside(pill);
  pill.setText("First line\nSecond line\nThird line");idle();inside(pill);
  drag.detach();
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void lateMeasurement()throws Exception{
  TextView v=label("Mass Evolve · Checking tags",220,440);v.setVisibility(View.GONE);
  OverlayDrag drag=OverlayDrag.attach(parent,v,"automation");drag.fitToBounds(.75f);idle();v.setVisibility(View.VISIBLE);idle();inside(v);
  assertEquals(.75f,v.getScaleX(),0);
  v.setText("First line\nSecond line\nThird line");idle();inside(v);
  prefs.edit().putFloat("automation.fx",Float.NaN).putString("automation.fy","broken").apply();idle();inside(v);
  drag.detach();
 }
 @Test public void reposition()throws Exception{
  String[] names={"automation","nearby","shiny","game-routes","vgp"};
  OverlayDrag[] drag=new OverlayDrag[names.length];
  TextView[] views=new TextView[drag.length];for(int i=0;i<names.length;i++){
   views[i]=label(names[i],160,50+i*60);drag[i]=OverlayDrag.attach(parent,views[i],names[i]);idle();move(drag[i],views[i],90,70);
  }
  float x=views[0].getX();assertTrue(x>50);
  OverlayPositions.show(a,drag);idle();shot(root(),"overlay-positions");
  click("Reset Running tasks");assertEquals(12,views[0].getX(),.1);assertFalse(drag[0].hasSaved());
  click("Reset all");shot(root(),"overlay-reset");
  for(OverlayDrag d:drag)assertFalse(d.hasSaved());
  click("Undo");assertFalse(drag[0].hasSaved());assertTrue(drag[1].hasSaved());
  click("Undo");assertEquals(x,views[0].getX(),.1);click("Done");
  for(OverlayDrag d:drag)d.detach();
 }
 @Test @Config(qualifiers="w640dp-h320dp-land-mdpi") public void fullPad()throws Exception{
  Control.setDarkTheme(false);
  Pad pad=new Pad(a);try {
    set(BatchEvolutionSettings.class,"phase","running");set(BatchEvolutionSettings.class,"message","Evolving tagged Pokémon");set(BatchEvolutionSettings.class,"total",15L);set(BatchEvolutionSettings.class,"completed",4L);
    ShadowLooper.idleMainLooper(700,java.util.concurrent.TimeUnit.MILLISECONDS);
    TextView v=(TextView)UiTest.field(pad,"automationStatus");
    assertTrue(v.isShown());parent=(FrameLayout)v.getParent();inside(v);assertTrue(v.getText().toString().contains("4/15"));
    View launcher=(View)UiTest.field(pad,"launcher"),stick=(View)UiTest.field(pad,"joystickOverlay");
    inside(launcher);inside(stick);assertTrue(stick.isShown());
    assertTrue(launcher.getX()>=stick.getX()+OverlayDrag.visualWidth(stick)||launcher.getY()+OverlayDrag.visualHeight(launcher)<=stick.getY());
    shot(a.getWindow().getDecorView(),"overlay-land");
    touch(launcher,0,18,18);touch(launcher,2,265,98);touch(launcher,1,265,98);
    float x=launcher.getX(),y=launcher.getY();assertTrue(x>230);
    Method place=Pad.class.getDeclaredMethod("placeLauncher",Rect.class);place.setAccessible(true);place.invoke(pad,UiViewport.bounds(parent));
    assertEquals(x,launcher.getX(),0);assertEquals(y,launcher.getY(),0);
    set(Friends.class,"running",true);set(Friends.class,"message","Checking requests");
    ShadowLooper.idleMainLooper(700,java.util.concurrent.TimeUnit.MILLISECONDS);
    assertTrue(v.getText().toString().contains("2 running"));inside(v);
    touch(v,0,10,10);touch(v,1,10,10);
    assertTrue(UiTest.find(root(),CheckBox.class).isChecked());
    ShadowAlertDialog.getLatestAlertDialog().dismiss();set(Friends.class,"running",false);
    set(BatchEvolutionSettings.class,"phase","idle");ShadowLooper.idleMainLooper(700,java.util.concurrent.TimeUnit.MILLISECONDS);assertFalse(v.isShown());
  }finally{pad.close();}
 }
 void touch(View v,int action,int x,int y){
  MotionEvent e=MotionEvent.obtain(5,10,action,x,y,0);v.dispatchTouchEvent(e);e.recycle();idle();
 }
 @Test public void nearbyResize()throws Exception{
  NearbyFeeds feeds=NearbyFeeds.get(a);feeds.resetOverlaySize();
  NearbyOverlay v=new NearbyOverlay(a);parent.addView(v,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT));
  OverlayDrag drag=OverlayDrag.attach(parent,v,"nearby");drag.placeDefault=v::placeDefault;
  try{
   Method m=NearbyOverlay.class.getDeclaredMethod("setSize",int.class,int.class);m.setAccessible(true);m.invoke(v,140,120);idle();
   move(drag,v,45,42);float x=v.getX(),y=v.getY();
   touch(v,0,137,117);touch(v,2,187,157);assertEquals(190,v.getWidth());
   touch(v,3,187,157);assertEquals(140,v.getWidth());assertEquals(120,v.getHeight());
   assertEquals(x,v.getX(),.1);assertEquals(y,v.getY(),.1);assertNull(feeds.overlaySize());
   touch(v,0,137,117);touch(v,2,187,157);touch(v,1,187,157);assertArrayEquals(new int[]{190,160},feeds.overlaySize());inside(v);
   move(drag,v,999,999);inside(v);assertTrue(v.getX()>x);
  }finally{drag.detach();v.close();feeds.resetOverlaySize();}
 }
 @Test public void rescaleAndRotate()throws Exception{
  FrameLayout frame=new FrameLayout(a);parent.addView(frame,new FrameLayout.LayoutParams(320,600));parent=frame;
  TextView view=label("Status",200,120);OverlayDrag drag=OverlayDrag.attach(parent,view,"automation");idle();
  move(drag,view,83,195);float fx=prefs.getFloat("automation.fx",-1),fy=prefs.getFloat("automation.fy",-1);
  assertTrue(fx>0&&fy>0);
  for(int[] size:new int[][]{{250,220},{160,300},{350,155},{320,600}}){
   frame.setLayoutParams(new FrameLayout.LayoutParams(size[0],size[1]));idle();
   for(float s:new float[]{.75f,1f,1.5f}){
    drag.fitToBounds(s);idle();inside(view);
    assertEquals(fx*(size[0]-OverlayDrag.visualWidth(view)),view.getX(),.1);
    assertEquals(fy*(size[1]-OverlayDrag.visualHeight(view)),view.getY(),.1);
   }
  }
  drag.detach();
 }
}
