package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.*;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import static dev.pgrazor.DefenderPanel.*;

final class CommunityGymDialog {
    private final Activity activity;
    private final Context ui,app;
    private final long install;
    private final SharedPreferences prefs;
    private final String profile=AccountProfiles.currentId();

    CommunityGymDialog(Activity activity,Context ui,long install){
        this.activity=activity;this.ui=ui;this.install=install;
        app=activity.getApplicationContext();prefs=CommunityGyms.prefs(app);
    }
    private interface Task {Runnable run() throws Exception;}
    private final class Page {
        final LinearLayout body=column(ui);
        final Handler handler=new Handler(Looper.getMainLooper());
        final AlertDialog dialog;
        final TextView status;
        final Spinner team;
        boolean busy;
        volatile boolean closed;
        Page(String title){
            int pad=MapTheme.dp(ui,16);body.setPadding(pad,pad,pad,pad);
            ScrollView scroll=new ScrollView(ui);scroll.addView(body);
            dialog=new AlertDialog.Builder(ui).setTitle(title).setView(scroll).setNegativeButton("Close",null).create();
            DialogLifecycle.bind(activity,dialog,()->{closed=true;handler.removeCallbacksAndMessages(null);});
            dialog.setOnShowListener(x->{MapTheme.style(body);MapTheme.styleButtons(dialog);});
            if(!SniperAccess.signedIn(app)){
                text(body).setText("Requires PGRazor Discord membership. Signing in also links your Discord name on Live.");
                button(body,"Sign in with Discord",()->SniperAccess.signIn(activity));
            }
            team=choices(CommunityGyms.team(prefs.getString("team","")),CommunityGyms.TEAMS);
            status=text(body);
        }
        Spinner choices(int index,String... labels){
            Spinner s=new Spinner(ui);
            s.setAdapter(new ArrayAdapter<>(ui,android.R.layout.simple_spinner_dropdown_item,labels));
            s.setMinimumHeight(MapTheme.dp(ui,48));s.setSelection(index);body.addView(s);return s;
        }
        String selected(){
            if(team.getSelectedItemPosition()<=0){status.setText("Choose your in-game team first.");return null;}
            String name=(String)team.getSelectedItem();
            prefs.edit().putString("team",name).apply();return name;
        }
        void send(Task task){
            if(busy)return;
            String token=SniperAccess.feedToken(app);
            if(token.isEmpty()){status.setText("Sign in with Discord and reopen this screen.");return;}
            busy=true;status.setText("Contacting Live…");
            CommunityGyms.worker.execute(()->{
                Runnable result;
                try{
                    if(closed)return;
                    if(!profile.equals(AccountProfiles.currentId())||!token.equals(SniperAccess.feedToken(app)))
                        throw new IllegalArgumentException("Account changed. Reopen this screen.");
                    result=task.run();
                }catch(Exception e){
                    int code=e instanceof SniperAccess.Status?((SniperAccess.Status)e).code:0;
                    String message=code==404?"Gym Finder is unavailable on Live. Use Share battle request instead."
                        :code==429?"Listing or request limit reached. Try later."
                        :e instanceof SniperAccess.Denied||e instanceof IllegalArgumentException?e.getMessage()
                        :"Live couldn’t confirm the request. Check your listings before retrying.";
                    result=()->status.setText(message);
                }
                Runnable done=result;
                handler.post(()->{
                    busy=false;
                    if(dialog.isShowing()&&profile.equals(AccountProfiles.currentId()))done.run();
                });
            });
        }
    }
    void publish(String id,JSONObject row){
        try{
            long now=System.currentTimeMillis();
            GymBattleRequest gym=DefenderStore.request(app,id,install,now);
            if(!CommunityGyms.matches(row,DefenderStore.open(app).rows().optJSONObject(id)))
                throw new IllegalArgumentException("Refresh defenders first.");
            Page page=new Page("List for a gym battle?");
            text(page.body).setText(gym.name+" · "+ShundoSniper.speciesName(gym.species,"#"+gym.species)
                +"\n"+gym.lat+", "+gym.lon+"\n"+DefenderStore.age(gym.placed,1,now)
                +"\nMembers can see this gym’s exact location, name, team, species and known placement time for up to 24 hours. Live associates the request with your membership. Return checks run while the app is open. Remove it anytime in Community Gym Finder.");
            button(page.body,"Publish for up to 24 hours",()->{
                String team=page.selected();if(team==null)return;
                page.send(()->{
                    CommunityGyms.publish(app,id,row,install,team);
                    return ()->{page.dialog.dismiss();Toast.makeText(activity,"Gym listed",Toast.LENGTH_SHORT).show();};
                });
            });
            page.dialog.show();
        }catch(Exception e){Toast.makeText(activity,e.getMessage(),Toast.LENGTH_LONG).show();}
    }
    void open(){
        Page page=new Page("Community Gym Finder");
        Spinner radius=page.choices(1,"Within 1 km","Within 5 km","Within 20 km");
        Spinner age=page.choices(0,"Any age","At least 1 hour","At least 8h 20m");
        EditText species=new EditText(ui);species.setHint("Pokédex number · optional");
        species.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);page.body.addView(species);
        text(page.body).setText("Search sends your current game coordinates and filters to Live. Teams and requests are member reports. ★ means 8h 20m or longer. Check the gym before battling.");
        CheckBox watch=new CheckBox(ui);
        watch.setText("Refresh every 2 minutes while open using the same search location");
        page.body.addView(watch);
        LinearLayout results=column(ui),mine=column(ui);
        class Search implements Runnable {
            String team,token;
            int km,minutes,dex;
            double lat,lon;
            volatile boolean watching;
            long due;
            ArrayList<CommunityGyms> pins=new ArrayList<>();
            void begin(){
                if(page.busy)return;
                String selected=page.selected();if(selected==null)return;
                double x=Control.currentLatitude(),y=Control.currentLongitude();
                if(!Control.locationKnown()||!CooldownState.valid(x,y)){page.status.setText("Waiting for game location.");return;}
                String value=species.getText().toString().trim();
                if(!value.isEmpty()&&!value.matches("[1-9][0-9]{0,3}|10000")){page.status.setText("Check the Pokédex number.");return;}
                team=selected;lat=x;lon=y;
                km=new int[]{1,5,20}[radius.getSelectedItemPosition()];
                minutes=new int[]{0,60,CommunityGyms.FULL_MINUTES}[age.getSelectedItemPosition()];
                dex=value.isEmpty()?0:Integer.parseInt(value);
                token=SniperAccess.feedToken(app);
                watching=watch.isChecked();
                pins.clear();results.removeAllViews();
                page.handler.removeCallbacks(this);
                page.handler.postDelayed(this,1000);
                fetch(null,false);
            }
            boolean unchanged(){
                return team.equals(page.team.getSelectedItem())
                    &&km==new int[]{1,5,20}[radius.getSelectedItemPosition()]
                    &&minutes==new int[]{0,60,CommunityGyms.FULL_MINUTES}[age.getSelectedItemPosition()]
                    &&species.getText().toString().trim().equals(dex==0?"":String.valueOf(dex))
                    &&profile.equals(AccountProfiles.currentId())&&token.equals(SniperAccess.feedToken(app));
            }
            void invalidate(){
                watching=false;team=null;pins.clear();results.removeAllViews();
                page.handler.removeCallbacks(this);
                page.status.setText("Search changed. Find opposing gyms again.");
            }
            public void run(){
                if(!page.dialog.isShowing()||team==null)return;
                if(!unchanged()){invalidate();return;}
                long now=System.currentTimeMillis();
                if(pins.removeIf(pin->pin.gym.expires<=now))render(now);
                if(watching&&!page.busy&&android.os.SystemClock.elapsedRealtime()>=due
                    &&page.dialog.getWindow().getDecorView().hasWindowFocus())fetch(null,true);
                page.handler.postDelayed(this,1000);
            }
            void fetch(CommunityGyms selected,boolean repeat){
                if(page.busy||team==null)return;
                if(!unchanged()){invalidate();return;}
                due=android.os.SystemClock.elapsedRealtime()+CommunityGyms.SCAN_MS;
                final String queryTeam=team;
                page.send(()->{
                    if(repeat&&!watching)return ()->{};
                    JSONObject query=new JSONObject().put("team",queryTeam).put("lat",lat).put("lon",lon)
                        .put("km",km).put("minutes",minutes).put("species",dex);
                    JSONArray rows=CommunityGyms.call(app,"nearby",query).getJSONArray("gyms");
                    ArrayList<CommunityGyms> found=CommunityGyms.filter(rows,queryTeam,lat,lon,km,minutes,dex,System.currentTimeMillis());
                    return ()->{
                        if(team==null)return;
                        if(!unchanged()){invalidate();return;}
                        long now=System.currentTimeMillis();
                        found.removeIf(pin->pin.gym.expires<=now);
                        pins=found;render(now);
                        if(selected==null)return;
                        for(CommunityGyms pin:pins)if(pin.sameRequest(selected)){
                            WorldMapDialog.showCommunity(activity,pin,pins);return;
                        }
                        page.status.setText("Request changed or no longer listed. Results refreshed.");
                    };
                });
            }
            void render(long now){
                results.removeAllViews();
                page.status.setText(pins.isEmpty()?"No matching requests.":"Nearest to search location · tap to recheck and open the map");
                for(CommunityGyms pin:pins){
                    GymBattleRequest g=pin.gym;
                    Button b=new Button(ui);b.setAllCaps(false);results.addView(b);
                    b.setText(String.format(Locale.US,"%.2f km · %s",CooldownState.distance(lat,lon,g.lat,g.lon),pin.title(now)));
                    b.setOnClickListener(v->fetch(pin,false));
                }
                MapTheme.style(results);
            }
        }
        Search search=new Search();
        watch.setOnCheckedChangeListener((v,on)->{
            if(!on)search.watching=false;
            else page.status.setText("Find opposing gyms to start refreshing.");
        });
        button(page.body,"Find opposing gyms",search::begin);
        page.body.addView(results);text(page.body).setText("My listings on this device");page.body.addView(mine);
        listings(page,mine);
        page.dialog.show();
    }
    private void listings(Page page,LinearLayout mine){
        mine.removeAllViews();
        for(Map.Entry<String,?> item:prefs.getAll().entrySet()){
            String slot=item.getKey();if(!slot.startsWith("post."))continue;
            try{
                JSONObject saved=new JSONObject((String)item.getValue());
                String key=saved.getString("key");
                long left=saved.getLong("until")-System.currentTimeMillis();
                if(left<=0)continue;
                Button remove=new Button(ui);remove.setAllCaps(false);mine.addView(remove);
                remove.setText("Remove · "+saved.optString("name")+" #"+saved.optInt("species")+(saved.optBoolean("pending")?" · unconfirmed":""));
                remove.setOnClickListener(v->page.send(()->{
                    CommunityGyms.remove(app,slot,key);
                    return ()->{page.status.setText("Listing removed.");listings(page,mine);};
                }));
                page.handler.postDelayed(()->mine.removeView(remove),left);
            }catch(org.json.JSONException invalid){}
        }
        if(mine.getChildCount()==0)text(mine).setText("No active listings.");
        MapTheme.style(mine);
    }
}
