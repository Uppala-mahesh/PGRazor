package dev.pgrazor;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import android.os.Handler;
import android.os.Looper;

/** Per-profile saved Collection Intelligence goals. Kept outside settings backups and transfer tools. */
final class CollectionStore {
    private CollectionStore() {}
    private static final ExecutorService writes=Executors.newSingleThreadExecutor();
    static final String SCOPE = "pgrazor-collection";
    static final String KEY_GOALS = "collectionGoalsV1";

    static List<CollectionGoals.Goal> goals(Context context) {
        if (context == null) return null;
        try {
            Context app = context.getApplicationContext() == null ? context : context.getApplicationContext();
            SharedPreferences prefs = AccountProfiles.preferences(app, SCOPE);
            return CollectionGoals.parse(prefs.getString(KEY_GOALS, ""));
        } catch (RuntimeException unavailable) { return null; }
    }

    static void saveGoals(Context context,List<CollectionGoals.Goal> goals,Consumer<Boolean> done){
        Handler main=new Handler(Looper.getMainLooper());
        try{
            Context app=context.getApplicationContext();
            SharedPreferences prefs=AccountProfiles.preferences(app==null?context:app,SCOPE);
            String encoded=CollectionGoals.encode(goals);
            writes.execute(()->{
                boolean saved=write(prefs,encoded);
                main.post(()->done.accept(saved));
            });
        }catch(RuntimeException unavailable){main.post(()->done.accept(false));}
    }

    static boolean write(SharedPreferences prefs,String encoded){
        String previous=null;boolean present=false,read=false;
        try{
            present=prefs.contains(KEY_GOALS);
            previous=prefs.getString(KEY_GOALS,null);read=true;
            if(prefs.edit().putString(KEY_GOALS,encoded).commit())return true;
        }catch(RuntimeException unavailable){}
        if(read){
            try{
                SharedPreferences.Editor restore=prefs.edit();
                if(present)restore.putString(KEY_GOALS,previous);else restore.remove(KEY_GOALS);
                restore.commit();
            }catch(RuntimeException unavailable){}
        }
        return false;
    }
}
