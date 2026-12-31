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
        Page(String title){
            int pad=MapTheme.dp(ui,16);body.setPadding(pad,pad,pad,pad);
            ScrollView scroll=new ScrollView(ui);scroll.addView(body);
            dialog=new AlertDialog.Builder(ui).setTitle(title).setView(scroll).setNegativeButton("Close",null).create();
            DialogLifecycle.bind(activity,dialog,()->handler.removeCallbacksAndMessages(null));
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
        LinearLayout results=column(ui),mine=column(ui);
        button(page.body,"Find opposing gyms",()->{
            if(page.busy)return;
            String team=page.selected();if(team==null)return;
            double lat=Control.currentLatitude(),lon=Control.currentLongitude();
            if(!Control.locationKnown()||!CooldownState.valid(lat,lon)){page.status.setText("Waiting for game location.");return;}
            int km=new int[]{1,5,20}[radius.getSelectedItemPosition()];
            int minutes=new int[]{0,60,CommunityGyms.FULL_MINUTES}[age.getSelectedItemPosition()];
            String value=species.getText().toString().trim();
            if(!value.isEmpty()&&!value.matches("[1-9][0-9]{0,3}|10000")){page.status.setText("Check the Pokédex number.");return;}
            int dex=value.isEmpty()?0:Integer.parseInt(value);
            results.removeAllViews();
            page.send(()->{
                JSONObject query=new JSONObject().put("team",team).put("lat",lat).put("lon",lon)
                    .put("km",km).put("minutes",minutes).put("species",dex);
                JSONArray rows=CommunityGyms.call(app,"nearby",query).getJSONArray("gyms");
                ArrayList<CommunityGyms> pins=new ArrayList<>();
                long now=System.currentTimeMillis();
                for(int i=0;i<Math.min(50,rows.length());i++){
                    try{
                        CommunityGyms pin=new CommunityGyms(rows.getJSONObject(i),now);
                        GymBattleRequest g=pin.gym;
                        if(pin.team!=CommunityGyms.team(team)&&(dex==0||dex==g.species)
                            &&CooldownState.distance(lat,lon,g.lat,g.lon)<=km
                            &&(minutes==0||g.placed>0&&now-g.placed>=minutes*60000L))pins.add(pin);
                    }catch(IllegalArgumentException|org.json.JSONException invalid){}
                }
                return ()->{
                    page.status.setText(pins.isEmpty()?"No matching requests.":"Nearest first · tap a request to open the map");
                    for(CommunityGyms pin:pins){
                        GymBattleRequest g=pin.gym;
                        Button b=new Button(ui);b.setAllCaps(false);results.addView(b);
                        b.setText(String.format(Locale.US,"%.2f km · %s",CooldownState.distance(lat,lon,g.lat,g.lon),pin.title(now)));
                        b.setOnClickListener(v->{if(g.expires>System.currentTimeMillis())WorldMapDialog.showCommunity(activity,pin,pins);});
                        page.handler.postDelayed(()->results.removeView(b),Math.max(0,g.expires-System.currentTimeMillis()));
                    }
                    MapTheme.style(results);
                };
            });
        });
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
