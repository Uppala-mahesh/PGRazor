package dev.pgrazor;
import java.io.*;import java.nio.file.*;import java.lang.reflect.*;
public class ControlLogRetentionTest {
 static void set(String n,Object v)throws Exception{Field f=Control.class.getDeclaredField(n);f.setAccessible(true);f.set(null,v);}
 public static void main(String[] args)throws Exception{
  File dir=Files.createTempDirectory("pgr-log-test").toFile();
  try{
   File unrelated=new File(dir,"evidence.txt");Files.write(unrelated.toPath(),new byte[]{1});
   for(int i=0;i<9;i++)Files.write(new File(dir,"20261030-120000-00"+i+".txt").toPath(),new byte[]{1});
   Control.event("native-scheduler-unavailable","status=-3 retained startup reason");
   Control.event("session-root","rootStatus=not-detected retained root evidence");
   Control.event("cutscene-skip","{\"phase\":\"post-hatch-eggs-waiting\",\"reason\":\"covered-by-another-gui\"}");
   Control.event("cutscene-skip","{\"phase\":\"post-hatch-eggs-released\",\"reason\":\"readiness-timeout\"}");
   Control.event("cutscene-skip","{\"phase\":\"skipped\",\"kind\":\"egg-inventory\",\"reason\":\"hatch-completed-without-inventory\"}");
   for(int i=0;i<50;i++)Control.event("cutscene-skip","{\"phase\":\"gui-open\",\"class\":\"trace-only-"+i+"\"}");
   File current=new File(dir,"20261031-120000-000.txt");set("logFile",current);set("log",new PrintWriter(new FileOutputStream(current),true));set("logBytes",1048576L);
   String replacement="PrivateFixtureName";
   set("concealUsername",true);set("concealUsernameText",replacement);
   java.util.Properties exported=Control.diagnosticSettings();
   if(exported.containsKey("concealUsernameText")||exported.containsValue(replacement))
       throw new AssertionError("Diagnostic settings included the private display label");
   if(!"true".equals(exported.getProperty("concealUsername"))||!replacement.equals(Control.concealUsernameText()))
       throw new AssertionError("Redaction changed the live setting or suppressed its boolean status");
   String privateDetail="lat=17.384 lon=78.486 accountId=test-identity device_id=test-device";
   Control.event("export-error",privateDetail);
   File active=Control.currentLog();if(active.equals(current)||active.length()>1048576||!unrelated.exists())throw new AssertionError("rotation");
   File[] logs=dir.listFiles((d,n)->!n.equals("evidence.txt"));if(logs.length!=6)throw new AssertionError("retention "+logs.length);
   String big=new String(new char[100000]).replace('\0','x');
   int logcatBefore=android.util.Log.lines.size();
   Control.event("private-category",big);
   if(android.util.Log.lines.size()!=logcatBefore+1||!android.util.Log.lines.get(logcatBefore).endsWith("[unknown-category]"))
       throw new AssertionError("Expected exactly one sanitized INFO event without DEBUG");
   android.util.Log.debugEnabled=true;
   Control.event("export-complete","verifiedBytes=5210 "+privateDetail);
   Control.event("private-category",privateDetail);
   android.util.Log.debugEnabled=false;
   if(android.util.Log.lines.size()!=logcatBefore+4||
       !"[export-complete] size=1KiB-to-1MiB".equals(android.util.Log.lines.get(logcatBefore+1)))
       throw new AssertionError("Expected only projected export DEBUG text");
   if(active.length()>65536+2048)throw new AssertionError("event cap");
   String tail=new String(Files.readAllBytes(active.toPath()),"UTF-8");
   if(tail.contains("size=1KiB-to-1MiB")||!tail.contains("[unknown-category]")||!tail.startsWith(DiagnosticPrivacy.HEADER)||!tail.contains("[retained-context]")||!tail.contains("[session-root] [details omitted]")
       ||!tail.contains("[export-error] [details omitted]")||!tail.contains("[cutscene-skip] [details omitted]"))
       throw new AssertionError("sanitized categories lost during rotation");
   String localAndLogcat=tail+android.util.Log.lines;
   for(String privateValue:new String[]{"17.384","78.486","test-identity","test-device",
       "retained startup reason","retained root evidence","trace-only-"})
       if(localAndLogcat.contains(privateValue))throw new AssertionError("private detail reached log sink");
   Field writer=Control.class.getDeclaredField("log");writer.setAccessible(true);((PrintWriter)writer.get(null)).close();
   set("log",new PrintWriter(new OutputStream(){public void write(int b)throws IOException{throw new IOException("fixture disk full");}},true));
   // The JVM Log.e fixture throws; require the expected disk-write error, not silent PrintWriter failure.
   try{Control.event("export-error","write failure must surface");throw new AssertionError("missing write error");}
   catch(AssertionError expected){if(!"File logging unavailable".equals(expected.getMessage())||expected.getCause()!=null)throw expected;}
   if(writer.get(null)!=null)throw new AssertionError("failed writer retained");
   System.out.println("PASS bounded rotating logs, retained newest segments, unrelated evidence preserved and oversized event cap");
  }finally{Field f=Control.class.getDeclaredField("log");f.setAccessible(true);PrintWriter w=(PrintWriter)f.get(null);if(w!=null)w.close();set("log",null);for(File p:dir.listFiles())p.delete();dir.delete();}
 }
}
