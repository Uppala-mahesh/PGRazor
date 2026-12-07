package dev.pgrazor;

import java.io.*;
import java.security.MessageDigest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.JSONObject;

public final class LogExportTest {
    private static void verifiedReplacement() throws Exception {
        Path directory=Files.createTempDirectory("log-replacement");
        Path previous=directory.resolve("session.txt");
        Path staged=directory.resolve("staged.tmp");
        byte[] original="last good export".getBytes(StandardCharsets.UTF_8);
        byte[] valid="new export".getBytes(StandardCharsets.UTF_8);
        byte[] corrupt=valid.clone();
        corrupt[0]^=1; // Same length: only the digest can detect this change.
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(valid);
        try {
            Files.write(previous,original);
            Files.write(staged,corrupt);
            try {
                LogExport.publishVerified(staged,previous,valid.length,digest);
                throw new AssertionError("corrupt replacement accepted");
            } catch(IOException expected) {
                if(!Arrays.equals(original,Files.readAllBytes(previous)))throw new AssertionError("previous export lost");
            }
            Files.write(staged,valid);
            LogExport.publishVerified(staged,previous,valid.length,digest);
            if(Files.exists(staged)||!Arrays.equals(valid,Files.readAllBytes(previous)))
                throw new AssertionError("verified retry failed");
        } finally {
            Files.deleteIfExists(staged);
            Files.deleteIfExists(previous);
            Files.delete(directory);
        }
    }

    private static final String STAMP="2026-12-07T10:00:00.000+05:30 ";
    private static final String EVENT=STAMP+"[conceal-username] ";
    private static final String SAFE="Conceal username unsupported: no text setter hooks available";

    private static void legacyExport(byte[] settings) throws Exception {
        String other=STAMP+"[test] literal [conceal-username-text] is not a label ☃\r\n";
        String safe="[retained-context] "+EVENT+SAFE+"\r\n";
        String padding="x".repeat(8192-STAMP.length()-12)+"\r\n";
        String raw=padding+safe+EVENT+SAFE+" PrivateSuffix"+"x".repeat(512)+"\r\n"
                +EVENT+"ON (PrivateLabel)\n"+STAMP+"[conceal-username-text] OtherPrivateLabel\r\n"
                +other+EVENT+"OFF";
        String expected=padding+safe+EVENT+"changed\r\n"+EVENT+"ON\n"
                +STAMP+"[conceal-username-text] changed\r\n"+other+EVENT+"OFF";
        ByteArrayOutputStream plain=new ByteArrayOutputStream();
        LogExport.writeExport(new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8)),
                "session.txt",null,plain);
        if(!expected.equals(plain.toString(StandardCharsets.UTF_8)))
            throw new AssertionError("Plain export did not preserve exactly the safe records");
        ByteArrayOutputStream archive=new ByteArrayOutputStream();
        LogExport.bundle(new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8)),
                "session.txt",settings,archive);
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(archive.toByteArray()))) {
            if(!"session.txt".equals(zip.getNextEntry().getName()))throw new AssertionError("Missing log entry");
            String result=new String(zip.readAllBytes(),StandardCharsets.UTF_8);
            if(!result.contains(safe))throw new AssertionError("Safe diagnostic was hidden");
            if(!expected.equals(result))throw new AssertionError("Legacy labels or unknown diagnostics survived export");
            if(!"settings.json".equals(zip.getNextEntry().getName())||!Arrays.equals(settings,zip.readAllBytes()))
                throw new AssertionError("Settings entry changed");
        }
    }

    public static void main(String[] args)throws Exception {
        verifiedReplacement();
        Properties settings=new Properties();
        settings.setProperty("smartCatchEnabled","true");
        settings.setProperty("escaped","quotes\" and newline\nUnicode \u2603");
        byte[] json=LogExport.settingsJson(settings,9.5);
        legacyExport(json);
        String line=new String(json,StandardCharsets.UTF_8);
        if(line.contains("\n")||line.contains("\r"))throw new AssertionError("Not single line");
        JSONObject parsed=new JSONObject(line);
        if(!parsed.getJSONObject("settings").getString("escaped").equals(settings.getProperty("escaped")))throw new AssertionError("JSON escaping");
        if(parsed.getDouble("speedKmh")!=9.5)throw new AssertionError("Speed");
        byte[] log=new byte[25000];new Random(42).nextBytes(log);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        LogExport.bundle(new ByteArrayInputStream(log),"session.txt",json,bytes);
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            for(String name:new String[]{"session.txt","settings.json"}) {
                ZipEntry entry=zip.getNextEntry();
                if(entry==null||!name.equals(entry.getName()))throw new AssertionError("Entry name");
                ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] buffer=new byte[1024];int n;
                while((n=zip.read(buffer))!=-1)data.write(buffer,0,n);
                if(!Arrays.equals(data.toByteArray(),name.endsWith(".txt")?log:json))throw new AssertionError("Archive content");
            }
            if(zip.getNextEntry()!=null)throw new AssertionError("Unexpected entry");
        }
        // The game can restart while the file picker is open: the save keeps the log picked before it.
        File dir=java.nio.file.Files.createTempDirectory("pgrazor-logs").toFile(),other=java.nio.file.Files.createTempDirectory("pgrazor-other").toFile();
        File picked=new File(dir,"20260101-000000-000.txt"),current=new File(dir,"20260101-000100-000.txt"),stray=new File(other,"20260101-000000-000.txt");
        for(File f:new File[]{picked,current,stray})try(FileOutputStream out=new FileOutputStream(f)){out.write(1);}
        if(!picked.equals(LogExport.pending(picked,current)))throw new AssertionError("Picked log kept after a restart");
        if(!current.equals(LogExport.pending(null,current)))throw new AssertionError("No pick uses the current log");
        if(!current.equals(LogExport.pending(new File(dir,"pruned.txt"),current)))throw new AssertionError("Pruned pick falls back");
        if(!current.equals(LogExport.pending(stray,current)))throw new AssertionError("Only this run's log folder");
        if(!current.equals(LogExport.pending(new File(dir,"."),current)))throw new AssertionError("Only log files");
        for(File f:new File[]{picked,current,stray,dir,other})f.delete();
        System.out.println("PASS compact JSON escaping, ZIP log/settings byte-exact round trip and picked log kept across a restart");
    }
}
