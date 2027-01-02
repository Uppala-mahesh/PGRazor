package dev.pgrazor;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;

/** One-shot owned-Pokemon export. The native tick reads the bag once per armed token and sends the rows back. */
public final class PokemonDumpSettings {
    private PokemonDumpSettings() {}

    private static final Object LOCK = new Object();
    private static final long TIMEOUT_MS = 60000;
    private static long nextToken = System.currentTimeMillis();
    private static long token, startedAt;
    private static int expectedIndex;
    private static boolean allNamed = true;
    private static final List<PokemonDump.Entry> accumulated = new ArrayList<>();
    private static Context context;
    private static Hunt.Inventory reading;
    private static final List<PokemonDump.Entry> readingRows = new ArrayList<>();
    private static Context readingContext;
    private static volatile Hunt.Inventory inventory;
    private static volatile CollectionData collection;
    private static volatile String owner="";
    private static Uri folder;
    private static boolean saving;
    private static String exportOwner="";
    private static String problem="";
    private static String observedProfile="";
    private static boolean snapshotPrevious;

    static Hunt.Inventory inventory(){
        synchronized(LOCK){
            expireLocked(System.currentTimeMillis());
            Hunt.Inventory snapshot=inventory;
            return owner.equals(AccountProfiles.currentId())?snapshot:null;
        }
    }

    /** Full row snapshot from the last verified storage read, for Collection Intelligence. */
    static CollectionData collection(){
        synchronized(LOCK){
            expireLocked(System.currentTimeMillis());
            if(!owner.equals(AccountProfiles.currentId()))return null;
            CollectionData snapshot=collection;
            if(snapshot!=null){
                snapshot.stale=inventory!=null&&(reading!=null||!problem.isEmpty()||snapshotPrevious);
                return snapshot;
            }
            return null;
        }
    }

    /** True when an existing snapshot belongs to the active profile but the latest read was unfinished, failed or the profile changed since. */
    static boolean snapshotStale(){
        synchronized(LOCK){
            expireLocked(System.currentTimeMillis());
            return inventory!=null&&owner.equals(AccountProfiles.currentId())&&
                (reading!=null||!problem.isEmpty()||snapshotPrevious);
        }
    }

    static String scanStatus(){
        synchronized(LOCK){
            expireLocked(System.currentTimeMillis());
            if(!owner.equals(AccountProfiles.currentId()))return "";
            return reading==null?problem:"Reading storage… "+reading.total;
        }
    }

    /** Keeps an earlier snapshot until the profile returns, but remembers that it predates a profile switch. */
    private static void observeProfileLocked(){
        String id=AccountProfiles.currentId();
        if(id==null)id="";
        if(observedProfile.equals(id))return;
        if(inventory!=null&&!owner.equals(id))snapshotPrevious=true;
        observedProfile=id;
    }

    private static void expireLocked(long now){
        observeProfileLocked();
        if(token!=0&&now-startedAt>=TIMEOUT_MS){
            if(reading!=null)problem="Storage read timed out. Try again on the map.";
            clearLocked();
        }
    }

    /** Join an existing read for this profile. Never replace an export with a hunt scan. */
    static boolean ensureScan(Context app){
        synchronized(LOCK){
            expireLocked(System.currentTimeMillis());
            if(token!=0)return reading!=null&&owner.equals(AccountProfiles.currentId());
            scan(app);
            return reading!=null;
        }
    }

    static void scan(Context app){
        if(!Control.nearbyLive()){toast(app,"Return to the game map to read storage.");return;}
        synchronized(LOCK){
            expireLocked(System.currentTimeMillis());
            String id=AccountProfiles.currentId();
            if(id==null||id.isEmpty()){toast(app,"Waiting for the active profile.");return;}
            boolean sameOwner=owner.equals(id);
            if(!sameOwner){inventory=null;collection=null;problem="";owner=id;snapshotPrevious=false;}
            if(token!=0){
                boolean mine=reading!=null?sameOwner:exportOwner.equals(id);
                if(!mine)clearLocked();
                else{toast(app,"A storage read is already running.");return;}
            }
            owner=id;problem="";reading=new Hunt.Inventory();
            readingRows.clear();
            readingContext=app==null?null:(app.getApplicationContext()==null?app:app.getApplicationContext());
            token=++nextToken;startedAt=System.currentTimeMillis();
        }
    }

    /** Polled by the transport daemon: "D|token" while an export is armed, else empty. */
    public static String config() {
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            expireLocked(now);
            return token == 0 ? "" : "D|" + token;
        }
    }

    public static void reset() {
        synchronized (LOCK) { clearLocked(); inventory=null;collection=null;owner="";problem="";observedProfile="";snapshotPrevious=false; }
    }

    /** Asks where to save first: the picker pauses the game, and the native read needs it running. */
    public static void request(Activity activity) {
        DocumentExport.chooseFolder(activity, "owned Pokemon", () -> start(activity, null), picked -> start(activity, picked));
    }

    private static void start(Context app, Uri destination) {

        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            if(saving){toast(app,"An export is already running.");return;}
            expireLocked(now);
            String id = AccountProfiles.currentId();
            if (id == null || id.isEmpty()) {
                toast(app, "Waiting for the active profile.");
                return;
            }
            if (token != 0) {
                boolean mine = reading != null ? owner.equals(id) : exportOwner.equals(id);
                if (mine && now - startedAt < TIMEOUT_MS) {
                    toast(app, "An export is already running.");
                    return;
                }
                clearLocked();
            }
            context = app.getApplicationContext();
            folder = destination;
            exportOwner = id;
            token = ++nextToken;
            startedAt = now;
        }
        toast(app, "Exporting owned Pokemon. Keep the game open on the map or in storage.");
    }

    /** Reassembles and writes the files for the armed export. Any other token is ignored. */
    public static void publish(String detail) {
        Context app = null;
        long eventToken = 0;
        try {
            JSONObject event = new JSONObject(detail);
            eventToken = event.optLong("token");
            String phase = event.optString("phase");
            synchronized (LOCK) {
                expireLocked(System.currentTimeMillis());
                if (token == 0 || eventToken != token) return;
                if(reading!=null){
                    if(!owner.equals(AccountProfiles.currentId())||!Control.nearbyLive()){
                        problem="Storage read interrupted.";clearLocked();return;
                    }
                    boolean done="done".equals(phase);
                    JSONArray rows=event.optJSONArray("pokemon");
                    if((!done&&!"part".equals(phase))||
                        !reading.accept(Hunt.Inventory.integer(event,"index"),Hunt.Inventory.integer(event,"count"),done,rows)){
                        problem="Couldn’t verify the full storage list. Try again on the map.";
                        clearLocked();return;
                    }
                    List<PokemonDump.Entry> part;
                    try {
                        part=PokemonDump.entries(rows, readingContext==null?null:PokemonSpeciesDialog.readNames(readingContext));
                    } catch(RuntimeException parseFailure){
                        problem="Couldn’t verify the full storage list. Try again on the map.";
                        clearLocked();return;
                    }
                    startedAt=System.currentTimeMillis();
                    if(done){
                        reading.readForms(event.optJSONObject("alternateForms"));
                        reading.captured=startedAt;
                        readingRows.addAll(part);
                        Map<Integer,String> names=speciesNames(readingContext);
                        inventory=reading;
                        collection=new CollectionData(readingRows,names,startedAt,false,owner);
                        snapshotPrevious=false;clearLocked();
                    } else {
                        readingRows.addAll(part);
                    }
                    return;
                }
                app = context;
                if (!currentProfile(exportOwner)) {
                    clearLocked();
                    if (app != null) toast(app, "Export failed: account changed.");
                    return;
                }
                if ("error".equals(phase)) {
                    clearLocked();
                    if (app != null) toast(app, "Export failed: " + event.optString("message", "unknown error"));
                    return;
                }
                if (!"part".equals(phase) && !"done".equals(phase)) {
                    clearLocked();
                    if (app != null) toast(app, "Export failed: " + event.optString("message", "unknown error"));
                    return;
                }
            }
            if (app == null) return;
            int index = event.optInt("index", 0), count = event.optInt("count", 1);
            List<PokemonDump.Entry> part = PokemonDump.entries(event.getJSONArray("pokemon"), PokemonSpeciesDialog.readNames(app));
            JSONArray tags = event.optJSONArray("tags");
            String tagsProblem = tags != null ? null : event.optString("tagsError", "the game sent no tag list");
            synchronized (LOCK) {
                if (token == 0 || eventToken != token) return;
                if (!currentProfile(exportOwner)) {
                    clearLocked();
                    toast(app, "Export failed: account changed.");
                    return;
                }
                if (count < 1 || index != expectedIndex || index >= count || ("done".equals(phase) && index + 1 != count)) {
                    clearLocked();
                    toast(app, "Export failed: incomplete export data.");
                    return;
                }
                accumulated.addAll(part);
                allNamed &= event.optBoolean("named", true);
                startedAt = System.currentTimeMillis();
                expectedIndex++;
                if (!"done".equals(phase)) return;
                // A slow document provider must not hold up the transport heartbeat. Hand off
                // one snapshot and keep a second export from replacing files during verification.
                Context target = app;
                Uri destination = folder;
                List<PokemonDump.Entry> finished = new ArrayList<>(accumulated);
                boolean named = allNamed;
                new Thread(() -> saveExport(target, destination, finished, named, tags, tagsProblem),
                    "pgrazor-pokemon-export").start();
                saving = true;
                clearLocked();
            }
        } catch (Exception e) {
            synchronized (LOCK) { if (token != 0 && eventToken == token) clearLocked(); }
            if (app != null) toast(app, "Export failed: " + e.getMessage());
        }
    }

    private static void saveExport(Context app, Uri destination, List<PokemonDump.Entry> finished,
                                   boolean named, JSONArray tags, String tagsProblem) {
        String message;
        try {
            // A picked folder gets new names, so the files that are already there stay.
            String stamp = destination == null ? "" : new SimpleDateFormat("-yyyyMMdd-HHmmss", Locale.US).format(new Date());
            save(app, destination, "pokemon-dump" + stamp + ".json", "application/json", PokemonDump.json(finished));
            save(app, destination, "pokemon-pvpoke" + stamp + ".csv", "text/csv", PokemonDump.csv(finished));
            if (tags != null) save(app, destination, "pokemon-tags" + stamp + ".json", "application/json", PokemonDump.tagsJson(tags));
            String location = destination == null ? "Downloads/PGRazor" : "the selected folder";
            int withoutLevel = 0;
            for (PokemonDump.Entry e : finished) if (e.levelHalf < 0) withoutLevel++;
            message = PokemonDump.summary(finished.size(), location, withoutLevel, named,
                PokemonDump.missingCounts(finished), tagsProblem);
        } catch (Exception e) {
            message = e instanceof IOException ? DocumentExport.failure((IOException) e, destination != null)
                : "Export failed: " + e.getMessage();
        } finally {
            synchronized (LOCK) { saving = false; }
        }
        toast(app, message);
    }

    private static boolean currentProfile(String expected) {
        String id = AccountProfiles.currentId();
        return id != null && !id.isEmpty() && id.equals(expected);
    }

    private static void clearLocked() {
        reading=null;
        readingRows.clear();
        readingContext=null;
        token = 0; startedAt = 0; expectedIndex = 0; allNamed = true;
        exportOwner="";
        accumulated.clear();
        context = null;folder=null;
    }

    private static Map<Integer,String> speciesNames(Context app){
        if(app==null)return Collections.emptyMap();
        try {
            JSONObject names=PokemonSpeciesDialog.readNames(app);
            if(names==null)return Collections.emptyMap();
            Map<Integer,String> out=new TreeMap<>();
            Iterator<String> keys=names.keys();
            while(keys.hasNext()){
                String key=keys.next();
                try {
                    int dex=Integer.parseInt(key);
                    String name=names.optString(key,"");
                    if(dex>=0&&!name.isEmpty())out.put(dex,name);
                } catch(NumberFormatException ignored){}
            }
            return out;
        } catch(RuntimeException unavailable){
            return Collections.emptyMap();
        }
    }

    /** A null folder means Downloads/PGRazor. */
    private static void save(Context app, Uri folder, String name, String mime, String text) throws IOException {
        VerifiedExport.save(folder == null ? DocumentExport.replaceDownload(app, name, mime)
            : DocumentExport.inFolder(app, folder, name, mime), out -> out.write(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static void toast(Context app, String message) {
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(app, message, Toast.LENGTH_LONG).show());
    }
}
