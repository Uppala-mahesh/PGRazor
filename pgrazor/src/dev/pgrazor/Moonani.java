package dev.pgrazor;

import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

final class Moonani {
    private static final int MAX_BYTES=2*1024*1024;
    private static final long REFRESH=60000;
    private static final Pattern SERVER=Pattern.compile("Server Time:\\s*<b>([^<]{19})</b>");
    private static final Pattern COMMENTS=Pattern.compile("(?s)<!--.*?-->");
    private static final Pattern CELL=Pattern.compile("(?s)<td>(.*?)</td>");
    private static final Pattern POINT=Pattern.compile("data-clipboard-text=\"(-?\\d{1,3}\\.\\d{1,12}),(-?\\d{1,3}\\.\\d{1,12})\"");
    private static final ThreadPoolExecutor worker=new ThreadPoolExecutor(0,1,15,TimeUnit.SECONDS,
        new ArrayBlockingQueue<Runnable>(1),r->{Thread t=new Thread(r,"Kecleon-feed");t.setDaemon(true);return t;});
    private volatile HttpURLConnection connection;
    private volatile boolean closed,busy;
    private volatile List<NearbyItem> rows=Collections.emptyList();
    private volatile long next;
    private volatile String note="Checking Moonani";
    void close(){closed=true;HttpURLConnection c=connection;if(c!=null)c.disconnect();}
    String status(){return note;}
    List<NearbyItem> items(long clock){
        if(!closed&&!busy&&clock>=next){
            busy=true;rows=Collections.emptyList();note="Checking Moonani";
            try{worker.execute(()->{
                try{
                    if(closed)return;
                    rows=fetch();
                    note=rows.isEmpty()?"Moonani · no active reports":"Moonani · "+rows.size()+" reports · waiting for a reachable stop";
                }catch(Exception e){rows=Collections.emptyList();note="Moonani unavailable · retrying";}
                finally{next=SystemClock.elapsedRealtime()+REFRESH;busy=false;}
            });}catch(RejectedExecutionException full){next=clock+1000;busy=false;}
        }
        return closed||busy?Collections.emptyList():rows;
    }
    private List<NearbyItem> fetch()throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL("https://moonani.com/PokeList/quest.php").openConnection();
        connection=c;
        try{
            c.setConnectTimeout(8000);c.setReadTimeout(10000);c.setUseCaches(false);c.setInstanceFollowRedirects(false);
            if(closed||c.getResponseCode()!=200||c.getContentLength()>MAX_BYTES)throw new IOException();
            long date=c.getDate();
            try(InputStream in=c.getInputStream()){
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] buf=new byte[8192];
                for(int n;(n=in.read(buf))!=-1;){
                    if(closed||out.size()+n>MAX_BYTES)throw new IOException();
                    out.write(buf,0,n);
                }
                return parse(out.toString("UTF-8"),date,System.currentTimeMillis());
            }
        }finally{connection=null;c.disconnect();}
    }
    private static long time(SimpleDateFormat fmt,String value)throws Exception{
        if(value.length()!=19)throw new IOException();
        Date d=fmt.parse(value);
        if(!fmt.format(d).equals(value))throw new IOException();
        return d.getTime();
    }
    static List<NearbyItem> parse(String html,long date,long now)throws Exception{
        Matcher server=SERVER.matcher(html);
        if(!server.find()||Math.abs(now-date)>120000||!html.contains("<th>Quest</th>"))throw new IOException();
        SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);
        fmt.setLenient(false);fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        // Infer the page's zone from HTTP Date, keeping expiry stable across refreshes.
        long stamp=time(fmt,server.group(1)),zone=Math.round((stamp-date)/900000.0)*900000L;
        if(Math.abs(zone)>14*3600000L||Math.abs(stamp-zone-date)>120000)throw new IOException();
        List<NearbyItem> result=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        String table=COMMENTS.matcher(html).replaceAll("");
        for(String row:table.split("</tr>")){
            if(!row.contains("<td>352</td>")||row.length()>4096)continue;
            Matcher cells=CELL.matcher(row);
            String[] fields=new String[7];
            int count=0;
            while(count<7&&cells.find())fields[count++]=cells.group(1).trim();
            if(count!=7||cells.find()||!"352".equals(fields[1])||!"Kecleon".equalsIgnoreCase(fields[2]))continue;
            Matcher point=POINT.matcher(fields[3]);
            if(!point.find())continue;
            double lat=Double.parseDouble(point.group(1)),lon=Double.parseDouble(point.group(2));
            if(!NearbyData.validPosition(lat,lon))continue;
            long start,end;
            try{start=time(fmt,fields[4])-zone;end=time(fmt,fields[5])-zone;}
            catch(java.text.ParseException|IOException invalid){continue;}
            if(start>now||end<=now||end-start>3600000L)continue;
            String id="moonani:"+lat+","+lon;
            if(!seen.add(id))continue;
            NearbyItem.Fort f=new NearbyItem.Fort(NearbyItem.Fort.Type.STOP,lat,lon,"Moonani");
            f.id=id;f.name="Moonani PokéStop";f.kecleonUntil=end;
            result.add(NearbyItem.place(f,now));
        }
        return result;
    }
}
