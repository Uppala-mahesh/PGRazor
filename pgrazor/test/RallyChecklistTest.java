package dev.pgrazor;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class RallyChecklistTest {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static RallyChecklist read(byte[] bytes)throws IOException{
        return RallyChecklist.read(new ByteArrayInputStream(bytes));
    }
    private static void rejects(byte[] bytes)throws Exception{
        try{read(bytes);}catch(IOException expected){return;}
        throw new AssertionError("invalid file accepted");
    }
    public static void main(String[] args)throws Exception{
        RallyChecklist original=new RallyChecklist("Museum walk").add("North gate").add("Galería");
        RallyChecklist done=original.checked(0,true);
        check(original.completed()==0,"changing progress mutated original");
        check(done.completed()==1&&done.stops.get(0).done,"progress stored");
        check(Arrays.equals(done.bytes(),read(done.bytes()).bytes()),"backup round trip");
        check(read(new String(done.bytes(),StandardCharsets.UTF_8).replace("\n","\r\n")
            .getBytes(StandardCharsets.UTF_8)).completed()==1,"normal Windows line endings");
        check(done.remove(0).completed()==0&&done.rename("Another day").title.equals("Another day"),"editing");
        try{done.add(" north GATE ");throw new AssertionError("duplicate accepted");}
        catch(IllegalArgumentException expected){}
        rejects(("Other schema\nName\n0\tStop\n").getBytes(StandardCharsets.UTF_8));
        rejects((new String(done.bytes(),StandardCharsets.UTF_8)+"garbage\n").getBytes(StandardCharsets.UTF_8));
        rejects((new String(done.bytes(),StandardCharsets.UTF_8)+"0\tNorth gate\n").getBytes(StandardCharsets.UTF_8));
        rejects((new String(done.bytes(),StandardCharsets.UTF_8)+"0\tprivate\u0000name\n").getBytes(StandardCharsets.UTF_8));
        byte[] invalid=done.bytes();invalid[invalid.length-2]=(byte)0x80;rejects(invalid);
        rejects(new byte[RallyChecklist.MAX_BYTES+1]);
        RallyChecklist full=new RallyChecklist("Full");
        for(int i=0;i<RallyChecklist.MAX_STOPS;i++)full=full.add("Stop "+i);
        try{full.add("Overflow");throw new AssertionError("capacity bypass");}
        catch(IllegalStateException expected){}
        check(read(full.bytes()).stops.size()==RallyChecklist.MAX_STOPS,"capacity round trip");
    }
}
