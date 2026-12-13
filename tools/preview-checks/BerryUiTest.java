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
public class BerryUiTest{
 static Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
 @Test public void screen() throws Exception{
  PgAssets.usePayload(new File("itinerary-assets.zip"),new File("."));
  Control.setDarkTheme(true);Control.configureQuickSummary(true);Control.setEncounterBerryEnabled(true);Control.setAutoBerry(701);
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  Class<?> type=SettingsPanel.Host.class;
  SettingsPanel s=new SettingsPanel(a,(SettingsPanel.Host)Proxy.newProxyInstance(type.getClassLoader(),new Class[]{type},(p,m,o)->null));
  a.setContentView(s.view());s.show();
  int i=((java.util.List)field(s,"pageTitles")).indexOf("Catching");assertTrue(i>=0);
  Method m=SettingsPanel.class.getDeclaredMethod("jumpTo",int.class,View.class);m.setAccessible(true);
  View target=(View)field(s,"berrySwitch");
  m.invoke(s,i,target);s.refresh();
  for(int j=0;j<25;j++)ShadowLooper.idleMainLooper(60,java.util.concurrent.TimeUnit.MILLISECONDS);
  assertTrue(target.isShown());
  String state=System.getProperty("stage");
  View v=s.view();Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
  Canvas c=new Canvas(b);c.drawColor(0xff33434a);v.draw(c);
  try(FileOutputStream out=new FileOutputStream(state+".png")){b.compress(Bitmap.CompressFormat.PNG,100,out);}
  if(state.equals("after")){
   Switch raid=(Switch)field(s,"raidGoldenSwitch");assertTrue(raid.isShown());assertTrue(raid.isChecked());assertTrue(raid.isEnabled());
   raid.performClick();assertEquals("701",Control.class.getMethod("effectiveBerryPriority").invoke(null));
   raid.performClick();assertEquals("701;raid=706",Control.class.getMethod("effectiveBerryPriority").invoke(null));
  }
 }
}
