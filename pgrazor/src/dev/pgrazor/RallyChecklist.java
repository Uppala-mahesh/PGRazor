package dev.pgrazor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Manual notes only. No coordinates, game state, actions, or route format. */
final class RallyChecklist {
    static final int MAX_BYTES=32768, MAX_STOPS=100;
    private static final String FORMAT="PGRazor rally checklist v1";
    final String title;
    final List<Stop> stops;

    static final class Stop {
        final String name;
        final boolean done;
        Stop(String name,boolean done){this.name=label(name);this.done=done;}
    }

    RallyChecklist(String title){this(title,Collections.emptyList());}
    private RallyChecklist(String title,List<Stop> stops){
        this.title=label(title);
        this.stops=Collections.unmodifiableList(new ArrayList<>(stops));
    }
    RallyChecklist rename(String value){return new RallyChecklist(value,stops);}
    RallyChecklist add(String name){
        if(stops.size()>=MAX_STOPS)throw new IllegalStateException("This checklist has 100 stops.");
        Stop stop=new Stop(name,false);
        for(Stop other:stops)if(key(other.name).equals(key(stop.name)))
            throw new IllegalArgumentException("A stop with that name already exists.");
        List<Stop> next=new ArrayList<>(stops);next.add(stop);
        return new RallyChecklist(title,next);
    }
    RallyChecklist checked(int index,boolean done){
        List<Stop> next=new ArrayList<>(stops);next.set(index,new Stop(next.get(index).name,done));
        return new RallyChecklist(title,next);
    }
    RallyChecklist remove(int index){
        List<Stop> next=new ArrayList<>(stops);next.remove(index);
        return new RallyChecklist(title,next);
    }
    int completed(){
        int count=0;
        for(Stop stop:stops)if(stop.done)count++;
        return count;
    }
    private static String label(String raw){
        String value=raw.trim();
        if(value.isEmpty()||value.length()>80||raw.codePoints().anyMatch(Character::isISOControl)
                ||!StandardCharsets.UTF_8.newEncoder().canEncode(value))
            throw new IllegalArgumentException("Enter a name of 1–80 characters on one line.");
        return value;
    }
    private static String key(String value){return value.toLowerCase(Locale.ROOT);}

    byte[] bytes(){
        StringBuilder text=new StringBuilder(FORMAT).append('\n').append(title).append('\n');
        for(Stop stop:stops)text.append(stop.done?'1':'0').append('\t').append(stop.name).append('\n');
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }
    static RallyChecklist read(InputStream in)throws IOException{
        if(in==null)throw new IOException("No checklist file was opened.");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[4096];
        for(int n;(n=in.read(buf))!=-1;){
            if(n>MAX_BYTES-out.size())throw new IOException("Checklist must be at most 32 KiB.");
            out.write(buf,0,n);
        }
        String text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(out.toByteArray())).toString()
            .replace("\r\n","\n");
        if(text.endsWith("\n"))text=text.substring(0,text.length()-1);
        String[] lines=text.split("\n",-1);
        if(lines.length<2||lines.length>MAX_STOPS+2||!FORMAT.equals(lines[0]))
            throw new IOException("Not a supported rally checklist.");
        try{
            List<Stop> parsed=new ArrayList<>();
            Set<String> seen=new HashSet<>();
            for(int i=2;i<lines.length;i++){
                String row=lines[i];
                if(row.length()<3||row.charAt(1)!='\t'||(row.charAt(0)!='0'&&row.charAt(0)!='1'))
                    throw new IOException("Invalid checklist row "+(i-1)+".");
                Stop stop=new Stop(row.substring(2),row.charAt(0)=='1');
                if(!seen.add(key(stop.name)))throw new IOException("The checklist has duplicate stops.");
                parsed.add(stop);
            }
            return new RallyChecklist(lines[1],parsed);
        }catch(IllegalArgumentException invalid){throw new IOException("The checklist contains an invalid name.",invalid);}
    }
}
