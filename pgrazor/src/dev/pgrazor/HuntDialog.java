package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.text.InputType;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

final class HuntDialog {
    private final Activity activity;
    private final Context ui;
    private final NearbyFeeds feeds;
    private final List<AlertDialog> children;
    static void show(Activity activity){
        if(SmartHunt.huntingStops()){KecleonDialog.show(activity);return;}
        if(SmartHunt.queued()){HuntQueueDialog.running(activity);return;}
        if(activity.isFinishing()||activity.isDestroyed())return;
        HuntGoal active=SmartHunt.goal();
        if(SmartHunt.running()&&active.medalRun()){
            AlertDialog d=new AlertDialog.Builder(MapTheme.wrap(activity)).setTitle(active.medalName())
                .setMessage(SmartHunt.status()).setNegativeButton("Close",null)
                .setPositiveButton("Stop hunt",(dialog,w)->{if(SmartHunt.goal()==active)SmartHunt.stop();}).create();
            Handler handler=new Handler(Looper.getMainLooper());
            Runnable update=new Runnable(){
                public void run(){
                    if(!d.isShowing())return;
                    if(active!=SmartHunt.goal()){d.dismiss();return;}
                    d.setMessage(SmartHunt.status());handler.postDelayed(this,1000);
                }
            };
            DialogLifecycle.bind(activity,d,()->handler.removeCallbacks(update));
            d.show();MapTheme.styleButtons(d);handler.post(update);return;
        }
        NearbyFeeds feeds=NearbyFeeds.get(activity);
        feeds.reloadTargets();
        new HuntDialog(activity,MapTheme.wrap(activity),feeds,new java.util.ArrayList<>()).show();
    }
    private final Map<EzDailies.Step,CheckBox> followUp=new LinkedHashMap<>();
    private CheckBox automatic,collector,background,mighty,adaptiveBerries;
    private SmartHunt.Travel mode=SmartHunt.running()?SmartHunt.travel():SmartHunt.Travel.FEED;
    private TextView live;
    private final String profile=AccountProfiles.currentId();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Map<Integer,CheckBox> rules=new LinkedHashMap<>();
    private final LinearLayout body;
    private CheckBox focus,oneEach;
    private EditText goalInput,checkLimit,catchLimit;
    private final boolean editing=SmartHunt.running();
    private EditText dustInput;
    private EditText dustMinutesInput;
    private TextView windowStatus;
    private TextView status;
    private Button browse;
    private AlertDialog dialog;
    private String targets=Control.nearbyTargets,excluded;
    private Button exclusions;
    private RadioGroup choices;
    private LinearLayout advanced;
    private final Map<SmartHunt.Travel,Integer> travelIds=new LinkedHashMap<>();
    private EditText radius,minutes,dustStop,formId,costumeId;
    private final boolean lockedGoal=SmartHunt.automatic();
    private final boolean prefillMode;
    private final int prefillMask;
    private final boolean prefillFocus;

    HuntDialog(Activity activity,Context ui,NearbyFeeds feeds,List<AlertDialog> children){
        this(activity,ui,feeds,children,null,0,null,false);
    }

    /** Prefilled from a collection goal for review; saved hunt rules change only when the user confirms. */
    HuntDialog(Activity activity,Context ui,NearbyFeeds feeds,List<AlertDialog> children,Runnable changed,
               int prefillMask,String prefillTargets,boolean prefillFocus){
        this.activity=activity;this.ui=ui;this.feeds=feeds;this.children=children;targets=feeds.huntTargets();excluded=feeds.huntExcluded();
        this.prefillMode=prefillTargets!=null;
        this.prefillMask=prefillMask;
        this.prefillFocus=prefillFocus;
        if(prefillTargets!=null)targets=prefillTargets;
        body=new LinearLayout(ui);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18),dp(6),dp(18),dp(14));
    }

    void show(){
        boolean active=Control.nearbyHunt!=0;
        live=SettingsUi.caption(ui,"");body.addView(live);
        Button presets=button("Hunt presets");body.addView(presets,-1,-2);
        presets.setOnClickListener(v->presets());
        if(!editing){
            Button queue=button("Run presets in sequence");
            queue.setOnClickListener(v->{
                if(!automatic.isChecked()){message("Enable automatic catching first.");return;}
                int tasks=0;
                for(EzDailies.Step step:followUp.keySet())if(followUp.get(step).isChecked())tasks|=step.bit();
                new HuntQueueDialog(activity,dialog,children,profile,mode,tasks).choose();
            });
            body.addView(queue,-1,-2);
        }
        automatic=check("Catch matches automatically",!SmartHunt.running()||SmartHunt.automatic());
        note("May spend Golden Razz Berries and Ultra Balls. Uncheck to monitor without moving or catching.");
        section("Hunt source and travel");
        choices=new RadioGroup(ui);
        body.addView(choices,-1,-2);
        String[] labels={"Stay here · "+Hunt.RANGE+" m","Walk to matches","Teleport to matches",
            "Walk up to "+(int)NearbyController.TELEPORT_METERS+" m, otherwise teleport","PoGoCoordinates feed · auto-teleport"};
        for(SmartHunt.Travel option:SmartHunt.Travel.values()){
            RadioButton row=new RadioButton(ui);row.setId(View.generateViewId());
            travelIds.put(option,row.getId());
            row.setText(labels[option.ordinal()]);row.setMinHeight(dp(48));
            choices.addView(row,option==SmartHunt.Travel.FEED?0:choices.getChildCount(),new RadioGroup.LayoutParams(-1,-2));
            if(mode==option)choices.check(row.getId());
            row.setOnClickListener(v->mode=option);
        }
        LinearLayout limits=new LinearLayout(ui);
        limits.setOrientation(LinearLayout.VERTICAL);
        body.addView(limits,-1,-2);
        limits.addView(SettingsUi.caption(ui,"Stop this run at the first limit reached. Blank or 0 means unlimited. Applying changes keeps current counts."));
        checkLimit=limit(limits,"Checks",SmartHunt.checkLimit());
        catchLimit=limit(limits,"Confirmed catches",SmartHunt.catchLimit());
        HuntGoal current=SmartHunt.goal();
        Button extras=button("Run goals, filters and follow-up tasks");
        limits.addView(extras,-1,-2);
        advanced=new LinearLayout(ui);advanced.setOrientation(LinearLayout.VERTICAL);
        limits.addView(advanced,-1,-2);
        collector=new CheckBox(ui);collector.setText("Stop at the next Collector catch tier");
        collector.setChecked(current.collecting());collector.setEnabled(!lockedGoal);
        collector.setMinHeight(dp(48));advanced.addView(collector,-1,-2);
        advanced.addView(SettingsUi.caption(ui,"Uses the bundled medal thresholds and your lifetime catch counter. Stops at the target count, even if the game has not displayed a medal."));
        background=runSwitch(advanced,"Only confirmed backgrounds",current.background);
        mighty=runSwitch(advanced,"Only confirmed Mighty Pokémon",current.mighty);
        adaptiveBerries=runSwitch(advanced,"Choose berries by encounter",current.adaptiveBerries);
        advanced.addView(SettingsUi.caption(ui,"Shiny, perfect IV, background or Mighty: Golden Razz then Razz. Other encounters: Silver Pinap then Pinap. If both are empty, throw without a berry. These traits are checked after arrival."));
        radius=option(advanced,"Radius from start · metres",current.radius,HuntGoal.MAX_RADIUS);
        minutes=option(advanced,"Stop after minutes",current.minutes,Hunt.MAX_DUST_MINUTES);
        dustStop=option(advanced,"Stop after measured Stardust",current.dust,Hunt.MAX_DUST_GOAL);
        formId=option(advanced,"Only form ID",current.form,Integer.MAX_VALUE);
        costumeId=option(advanced,"Only costume ID",current.costume,Integer.MAX_VALUE);
        advanced.addView(SettingsUi.caption(ui,"With travel enabled, Stardust and Collector runs favor groups of reachable matches. Stardust runs weigh bonus species against travel time and wait for a fresh balance. Other rewards count. Spending between samples can hide gains. Unknown variants are skipped when an ID is set. Stop to change these options."));
        advanced.addView(SettingsUi.caption(ui,"After a check, catch, collection or Stardust goal, run unfinished dailies here. No extra travel. Training runs once. Stop or timeout cancels the queue."));
        for(EzDailies.Step step:EzDailies.AFTER_HUNT)
            followUp.put(step,runSwitch(advanced,step.label,(current.dailies&step.bit())!=0));
        advanced.setVisibility(lockedGoal?View.VISIBLE:View.GONE);
        extras.setOnClickListener(v->advanced.setVisibility(advanced.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        choices.setVisibility(automatic.isChecked()?View.VISIBLE:View.GONE);
        limits.setVisibility(choices.getVisibility());
        automatic.setOnCheckedChangeListener((v,on)->{
            choices.setVisibility(on?View.VISIBLE:View.GONE);limits.setVisibility(choices.getVisibility());
        });
        note("Feed hunts search PoGoCoordinates worldwide unless you set a radius. Only feed targets can trigger a catch. Other travel modes use regional reports within 2 km. Shiny status is checked after arrival.");

        if(!SniperAccess.signedIn(activity)){
            Button login=button("Discord sign-in for automatic catching");
            login.setOnClickListener(v->SniperAccess.signIn(activity));body.addView(login,-1,-2);
            note("Signing in also links your Discord name on the Live map.");
        }
        section("Targets");
        focus=check("Only saved targets",prefillMode?prefillFocus:feeds.huntFocused());
        oneEach=check("Stop after one matching catch per target species",prefillMode||SmartHunt.collecting());
        Button edit=button("Choose species");
        body.addView(edit,-1,-2);
        edit.setOnClickListener(v->PokemonSpeciesDialog.show(activity,"Hunt targets","species",Control.NEARBY_TARGET_LIMIT,
            ()->targets,value->targets=value,()->{focus.setChecked(!targets.isEmpty());targetLabel();},
            "All species",d->NearbyDetails.track(children,d)));
        exclusions=button("Exclude species");body.addView(exclusions,-1,-2);
        exclusions.setOnClickListener(v->PokemonSpeciesDialog.show(activity,"Exclude from Smart Hunt","species",Control.NEARBY_TARGET_LIMIT,
            ()->excluded,value->excluded=value,this::targetLabel,"Exclude none",d->NearbyDetails.track(children,d)));
        focus.setOnCheckedChangeListener((v,on)->targetLabel());
        targetLabel();
        if(SmartHunt.collecting())note("Applying changes starts a new species count.");
        if(active){
            section("Goal window");
            windowStatus=SettingsUi.caption(ui,"");body.addView(windowStatus);
            Button restart=button("Restart window");
            body.addView(restart,-1,-2);
            restart.setOnClickListener(v->confirmRestart());
        }
        section("Collection");
        status=SettingsUi.caption(ui,"");body.addView(status);
        LinearLayout buttons=new LinearLayout(ui);
        Button scan=button("Read storage");browse=button("View collection");
        buttons.addView(scan,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMarginStart(dp(8));
        buttons.addView(browse,lp);body.addView(buttons);
        scan.setOnClickListener(v->{if(sameProfile()){PokemonDumpSettings.scan(activity);refresh();}});
        browse.setOnClickListener(v->{
            Hunt.Inventory bag=PokemonDumpSettings.inventory();
            boolean stale=PokemonDumpSettings.snapshotStale();
            if(bag!=null&&sameProfile())CollectionDialog.show(ui,feeds,children,bag,targets,stale);
        });
        Button history=button("Encounter history");
        body.addView(history,-1,-2);
        history.setOnClickListener(v->{if(sameProfile())EncounterHistoryDialog.show(ui,feeds,children);});
        Button intelligence=button("Collection intelligence");
        body.addView(intelligence,-1,-2);
        intelligence.setOnClickListener(v->{if(sameProfile())CollectionIntelligenceDialog.show(activity);});
        note("Read storage for a local snapshot. No files are exported. Automatic hunts with storage rules read storage before starting and after catches. Read again after manual changes. Storage rules wait for a current read; a Previous snapshot cannot confirm them.");
        rule(Hunt.MISSING,"Species absent from storage");
        rule(Hunt.MISSING_SHINY,"No shiny of this species in storage");
        rule(Hunt.SKIP_SHUNDO,"Skip species with a Shundo in storage");
        rule(Hunt.SKIP_PERFECT,"Skip species with perfect IVs in storage");
        Button missing=button("Choose missing collection");
        body.addView(missing,-1,-2);
        missing.setOnClickListener(v->{
            String[] collections={"Missing shinies","Missing Hundos","Missing Shundos"};
            AlertDialog picker=new AlertDialog.Builder(ui).setTitle("Choose missing collection")
                .setItems(collections,(dialog,index)->{
                    for(int flag:new int[]{Hunt.MISSING,Hunt.UPGRADE,Hunt.ZERO})rules.get(flag).setChecked(false);
                    rules.get(Hunt.MISSING_SHINY).setChecked(index==0);
                    rules.get(Hunt.SKIP_PERFECT).setChecked(index==1);
                    rules.get(Hunt.SKIP_SHUNDO).setChecked(index==2);
                    rules.get(Hunt.PERFECT).setChecked(index!=0);
                    rules.get(Hunt.SHINY).setChecked(index!=1);
                    message(collections[index]+" selected. Species and other filters still apply.");
                }).setNegativeButton("Cancel",null).create();
            showChild(picker);
        });
        rule(Hunt.UPGRADE,"Better IVs than my best of this species");
        section("Match all selected conditions");
        rule(Hunt.DUST,"Bonus Stardust species");
        rule(Hunt.PERFECT,"Perfect IVs · 15/15/15");
        rule(Hunt.ZERO,"Zero IVs · 0/0/0");
        rule(Hunt.COSTUME,"Costume reported");
        rule(Hunt.SHINY,"Shiny confirmed in my encounter");
        rule(Hunt.LOADED,"Loaded on my game map");
        note("IVs and shiny status are checked in the encounter before throwing. Reports alone never trigger a catch.");
        section("Alerts");
        rule(Hunt.ALERT,"Notify me about new matches");
        note("The movable status opens Smart Hunt. Leaving the game stops the run. Nearby filters are independent.");
        section("Catch goal");
        goalInput=new EditText(ui);
        int goal=feeds.huntGoal();
        if(goal>0)goalInput.setText(String.valueOf(goal));
        goalInput.setHint("Catches to aim for (0 = no goal)");
        goalInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        goalInput.setSingleLine(true);
        goalInput.setTextSize(15);
        body.addView(goalInput,-1,-2);
        note("Counts all confirmed catches in this window. The status above shows the saved window start in local time. Goals track progress only. Stop keeps the window and rules.");
        section("Stardust goal");
        dustInput=new EditText(ui);
        int dustGoal=feeds.dustGoal();
        if(dustGoal>0)dustInput.setText(String.valueOf(dustGoal));
        dustInput.setHint("Stardust to earn (0 = no goal)");
        dustInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        dustInput.setSingleLine(true);
        dustInput.setTextSize(15);
        body.addView(dustInput,-1,-2);
        dustMinutesInput=new EditText(ui);
        int dustMinutes=feeds.dustMinutes();
        if(dustMinutes>0)dustMinutesInput.setText(String.valueOf(dustMinutes));
        dustMinutesInput.setHint("Minutes to reach it (0 = no time limit)");
        dustMinutesInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        dustMinutesInput.setSingleLine(true);
        dustMinutesInput.setTextSize(15);
        body.addView(dustMinutesInput,-1,-2);
        note("Measured Stardust only. Restart window resets both goals’ progress and keeps the rules.");
        ScrollView scroll=new ScrollView(ui);scroll.addView(body);
        AlertDialog.Builder builder=new AlertDialog.Builder(ui).setTitle("Smart Hunt").setView(scroll)
            .setPositiveButton(SmartHunt.running()?"Apply":"Start hunt",null).setNegativeButton("Cancel",null);
        if(SmartHunt.running())builder.setNeutralButton("Stop",(d,w)->SmartHunt.stop());
        else if(active)builder.setNeutralButton("End hunt",(d,w)->{if(sameProfile())feeds.hunt(0);});
        dialog=builder.create();
        DialogLifecycle.bind(activity,dialog,()->{
            handler.removeCallbacksAndMessages(null);
            for(AlertDialog child:new java.util.ArrayList<>(children))child.dismiss();
        });
        dialog.setOnShowListener(d->{
            dialog.getWindow().setBackgroundDrawable(SettingsUi.shape(ui,MapTheme.surface(),12,SettingsUi.border()));
            MapTheme.style(body);MapTheme.styleButtons(dialog);
            status.setTextColor(MapTheme.muted());
            if(windowStatus!=null)windowStatus.setTextColor(MapTheme.muted());
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->start());
            refresh();
        });
        dialog.show();
    }

    /** Restarting resets the measured catch and Stardust window, so ask before doing it. */
    private void confirmRestart(){
        if(!sameProfile()){dialog.dismiss();return;}
        AlertDialog confirm=new AlertDialog.Builder(ui).setTitle("Restart goal window?")
            .setMessage("Start a fresh catch and Stardust measurement window from now? Your saved rules stay; Cancel keeps the current window and its counts.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Restart",(d,w)->{
                if(!sameProfile()){dialog.dismiss();return;}
                feeds.restartHunt();refresh();message("Goal window restarted from now.");
            }).create();
        NearbyDetails.track(children,confirm);
        confirm.setOnShowListener(d->MapTheme.styleButtons(confirm));
        confirm.show();
    }

    private boolean sameProfile(){return Objects.equals(profile,AccountProfiles.currentId());}
    private void refresh(){
        handler.removeCallbacksAndMessages(null);
        if(!sameProfile()){dialog.dismiss();return;}
        String summary=SmartHunt.summary();
        live.setText(SmartHunt.running()?SmartHunt.status():summary.isEmpty()?"Stopped · Start to show the overlay":"Last run · "+summary);
        String message=PokemonDumpSettings.scanStatus();
        Hunt.Inventory bag=PokemonDumpSettings.inventory();
        boolean stale=PokemonDumpSettings.snapshotStale();
        browse.setEnabled(bag!=null);
        if(bag!=null){
            String snapshot=Hunt.snapshotLine(bag,stale,System.currentTimeMillis());
            message=(message.isEmpty()?"":message+"\n")+snapshot;
        }
        status.setText(message.isEmpty()?"Storage hasn’t been read this session.":message);
        if(windowStatus!=null){
            long now=System.currentTimeMillis();
            long started=feeds.huntStartedAt();
            String window="";
            if(started>0){
                String startLine=Hunt.windowStartLine(started,now,DateFormat.is24HourFormat(ui));
                if(!startLine.isEmpty())window=startLine;
                SessionStatsHistory.Change change=SessionStats.change(now-started);
                String goal;
                if(change==null)goal="Catch and Stardust not measured yet (no session readings).";
                else{
                    goal=Hunt.goalLine(change.get(SessionStatsHistory.CAUGHT),change.get(SessionStatsHistory.SEEN),
                        feeds.huntGoal(),change.coveredMs,now-started)
                        +"\n"+Hunt.dustLine(change.get(SessionStatsHistory.DUST),change.get(SessionStatsHistory.DUST_SPENT),
                            feeds.dustGoal(),change.coveredMs,now-started);
                    String deadline=Hunt.dustDeadlineLine(change.get(SessionStatsHistory.DUST),feeds.dustGoal(),
                        feeds.dustMinutes(),now-started,change.coveredMs,now-started);
                    if(!deadline.isEmpty())goal+="\n"+deadline;
                }
                window=(window.isEmpty()?"":window+"\n")+goal;
            }
            windowStatus.setText(window.isEmpty()?"No goal window is running.":window);
        }
        handler.postDelayed(this::refresh,1000);
    }

    private int selectedRules(){
        int mask=Hunt.ACTIVE;
        for(Map.Entry<Integer,CheckBox> entry:rules.entrySet())if(entry.getValue().isChecked())mask|=entry.getKey();
        return mask;
    }
    private void showChild(AlertDialog child){
        if(!sameProfile()||!dialog.isShowing())return;
        NearbyDetails.track(children,child);child.show();MapTheme.styleButtons(child);
    }
    private boolean canEdit(){
        return sameProfile()&&dialog.isShowing()&&profile!=null&&!profile.isEmpty();
    }
    private void presets(){
        if(!canEdit()){message("Wait for the active profile.");return;}
        android.content.SharedPreferences store=AccountProfiles.preferences(activity,"pgrazor-hunt-presets");
        java.util.ArrayList<String> names=new java.util.ArrayList<>(store.getAll().keySet());
        java.util.Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        if(names.isEmpty()){savePreset(store);return;}
        showChild(new AlertDialog.Builder(ui).setTitle("Hunt presets")
            .setItems(names.toArray(new String[0]),(d,i)->choosePreset(store,names.get(i)))
            .setPositiveButton("Save current",(d,w)->savePreset(store)).setNegativeButton("Cancel",null).create());
    }
    private void savePreset(android.content.SharedPreferences store){
        if(!canEdit())return;
        final HuntPreset draft;
        try{
            int tasks=0;
            for(EzDailies.Step step:followUp.keySet())if(followUp.get(step).isChecked())tasks|=step.bit();
            HuntPreset.Options options=new HuntPreset.Options(mode,automatic.isChecked(),collector.isChecked(),background.isChecked(),
                mighty.isChecked(),adaptiveBerries.isChecked(),number(radius),number(minutes),number(dustStop),
                number(formId),number(costumeId),tasks,number(goalInput),number(dustInput),number(dustMinutesInput));
            draft=new HuntPreset(targets,excluded,focus.isChecked(),oneEach.isChecked(),selectedRules(),
                readLimit(checkLimit),readLimit(catchLimit),options);
        }
        catch(IllegalArgumentException invalid){message("Review species, run limits and goal values first.");return;}
        EditText name=new EditText(ui);name.setHint("Preset name");name.setSingleLine(true);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(HuntPreset.MAX_NAME)});
        showChild(new AlertDialog.Builder(ui).setTitle("Save hunt preset")
            .setMessage("Saves this profile’s filters, travel, automatic catching, goals, limits and follow-up tasks. Loading never starts a run.")
            .setView(name).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
                if(!canEdit())return;
                String key=name.getText().toString().trim();
                if(!HuntPreset.validName(key)){message("Enter a preset name.");return;}
                Map<String,?> saved=store.getAll();
                for(String existing:saved.keySet())if(existing.equalsIgnoreCase(key)){
                    showChild(new AlertDialog.Builder(ui).setTitle("Replace "+existing+"?")
                        .setNegativeButton("Cancel",null).setPositiveButton("Replace",(c,b)->{
                            if(canEdit())store.edit().putString(existing,draft.encode()).apply();
                        }).create());return;
                }
                if(saved.size()>=HuntPreset.MAX_COUNT){message("Delete a preset first. Limit "+HuntPreset.MAX_COUNT+".");return;}
                store.edit().putString(key,draft.encode()).apply();message("Preset saved");
            }).create());
    }
    private void choosePreset(android.content.SharedPreferences store,String key){
        if(!canEdit())return;
        AlertDialog.Builder choice=new AlertDialog.Builder(ui).setTitle(key).setNegativeButton("Cancel",null)
            .setNeutralButton("Delete",(d,w)->showChild(new AlertDialog.Builder(ui).setTitle("Delete "+key+"?")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete",(c,b)->{
                    if(canEdit())store.edit().remove(key).apply();
                }).create()));
        try{
            HuntPreset saved=HuntPreset.decode(store.getString(key,null));
            Hunt.Species list=new Hunt.Species(saved.targets,saved.focus,saved.excluded);
            HuntPreset.Options o=saved.options;
            String detail=o==null?"Legacy preset · monitoring only":(o.automatic?HuntQueue.movement(o.mode):"Monitoring only")
                +o.summary()+(o.dailies==0?"":" · "+Integer.bitCount(o.dailies)+" follow-up tasks");
            choice.setMessage((saved.focus?list.count()+" eligible targets":"All species")+" · "+list.excluded+" excluded\n"
                +detail+"\nReview changes before starting.")
                .setPositiveButton("Load",(d,w)->{
                    if(!canEdit())return;
                    if(lockedGoal||SmartHunt.automatic()){message("Stop automatic catching before loading a preset.");return;}
                    targets=saved.targets;excluded=saved.excluded;focus.setChecked(saved.focus);targetLabel();
                    oneEach.setChecked(saved.each);
                    for(CheckBox box:rules.values())box.setChecked(false);
                    for(Map.Entry<Integer,CheckBox> rule:rules.entrySet())if((saved.mask&rule.getKey())!=0)rule.getValue().setChecked(true);
                    checkLimit.setText(saved.checks==0?"":String.valueOf(saved.checks));
                    catchLimit.setText(saved.catches==0?"":String.valueOf(saved.catches));
                    mode=o==null?SmartHunt.Travel.LOCAL:o.mode;
                    choices.check(travelIds.get(mode));
                    automatic.setChecked(o!=null&&o.automatic);
                    collector.setChecked(o!=null&&o.collector);
                    background.setChecked(o!=null&&o.background);
                    mighty.setChecked(o!=null&&o.mighty);
                    adaptiveBerries.setChecked(o!=null&&o.adaptive);
                    for(EzDailies.Step step:followUp.keySet())followUp.get(step).setChecked(o!=null&&(o.dailies&step.bit())!=0);
                    restore(radius,o==null?0:o.radius);restore(minutes,o==null?0:o.minutes);restore(dustStop,o==null?0:o.dust);
                    restore(formId,o==null?0:o.form);restore(costumeId,o==null?0:o.costume);
                    restore(goalInput,o==null?feeds.huntGoal():o.catchWindow);restore(dustInput,o==null?feeds.dustGoal():o.dustWindow);
                    restore(dustMinutesInput,o==null?feeds.dustMinutes():o.windowMinutes);
                    advanced.setVisibility(o!=null&&(!o.summary().isEmpty()||o.dailies!=0)?View.VISIBLE:View.GONE);
                    message("Preset loaded for review.");
                });
        }catch(IllegalArgumentException|ClassCastException invalid){choice.setMessage("This preset is damaged or unsupported.");}
        showChild(choice.create());
    }

    private void start(){
        if(SmartHunt.huntingStops()){message("Stop Kecleon first.");return;}
        if(!sameProfile()){dialog.dismiss();return;}
        int mask=selectedRules();
        if(automatic.isChecked()&&oneEach.isChecked()&&!focus.isChecked()){message("Enable Only saved targets for one catch per species.");return;}
        if(focus.isChecked()&&targets.isEmpty()){message("Choose target species first.");return;}
        try{if(species().count()==0){message("All targets are excluded. Edit the species lists.");return;}}
        catch(IllegalArgumentException invalid){message("Review the target and exclusion lists.");return;}
        if(!automatic.isChecked()&&(mask&Hunt.STORAGE)!=0&&PokemonDumpSettings.inventory()==null){message("Read storage first.");return;}
        if(!automatic.isChecked()&&(mask&Hunt.STORAGE)!=0&&PokemonDumpSettings.snapshotStale()){message("Read storage again: the snapshot is previous.");return;}
        if(!Control.nearbyLive()){message("Return to the game map before starting.");return;}
        if(automatic.isChecked()){
            if(!SniperAccess.signedIn(activity)){message("Sign in first or uncheck automatic catching.");return;}
            if(mode==SmartHunt.Travel.FEED&&!LiveFeedSession.pogoCoordinates(activity).signedIn()){
                message("Sign in to PoGoCoordinates, then return to start.");PogoFeedDialog.show(activity);return;
            }
            String busy=SmartHunt.conflict();
            if(!busy.isEmpty()){message("Stop "+busy+" first.");return;}
        }
        boolean unrestricted=!focus.isChecked()&&!background.isChecked()&&!mighty.isChecked()
            &&(mask&~(Hunt.ACTIVE|Hunt.ALERT|Hunt.LOADED|Hunt.SKIP_SHUNDO|Hunt.SKIP_PERFECT))==0;
        if(automatic.isChecked()&&mode!=SmartHunt.Travel.LOCAL){
            if(mode==SmartHunt.Travel.FEED&&(mask&Hunt.LOADED)!=0){message("Uncheck the loaded-only rule for a feed hunt.");return;}
            try{
                if(unrestricted&&!collector.isChecked()&&number(dustStop)<=0&&number(formId)<=0&&number(costumeId)<=0){
                    message("Choose a species, matching rule or farming goal before travelling.");return;
                }
            }catch(NumberFormatException invalid){message("Review run goals and variant IDs.");return;}
        }
        int goal=0;
        try{String text=goalInput==null?"":goalInput.getText().toString().trim();goal=text.isEmpty()?0:Integer.parseInt(text);}
        catch(NumberFormatException invalid){message("Catch goal must be a whole number.");return;}
        int dustGoal=0;
        try{String text=dustInput==null?"":dustInput.getText().toString().trim();dustGoal=text.isEmpty()?0:Integer.parseInt(text);}
        catch(NumberFormatException invalid){message("Stardust goal must be a whole number.");return;}
        if(automatic.isChecked()&&mode==SmartHunt.Travel.FEED){
            final int all=mask,catches=goal,dust=dustGoal;
            String area=radius.getText().toString().trim();
            String scope=area.isEmpty()||area.matches("0+")?"worldwide":"within "+area+" m of your start";
            showChild(new AlertDialog.Builder(ui).setTitle("Start feed hunt?")
                .setMessage("Search PoGoCoordinates "+scope+" and teleport to matching reports. Searches can use coordinate lookups. Radius searches send your starting location. "+(unrestricted?"All eligible species can be caught. ":"")+"Catching uses balls and may use berries.")
                .setNegativeButton("Cancel",null).setPositiveButton("Start feed hunt",(d,w)->apply(all,catches,dust)).create());return;
        }
        if(automatic.isChecked()&&unrestricted){
            final int all=mask,catches=goal,dust=dustGoal;
            AlertDialog confirm=new AlertDialog.Builder(ui).setTitle("Catch all eligible species?")
                .setMessage("This can use berries and balls on every eligible Pokémon and travel automatically if you selected a travel mode.")
                .setNegativeButton("Cancel",null).setPositiveButton("Catch all",(d,w)->apply(all,catches,dust)).create();
            NearbyDetails.track(children,confirm);confirm.show();return;
        }
        apply(mask,goal,dustGoal);
    }

    private EditText limit(LinearLayout group,String label,int value){
        TextView title=SettingsUi.caption(ui,label);
        group.addView(title);
        EditText field=new EditText(ui);field.setId(View.generateViewId());title.setLabelFor(field.getId());
        field.setInputType(InputType.TYPE_CLASS_NUMBER);field.setSingleLine(true);
        field.setHint("0 – "+HuntRun.MAX_CHECKS);
        if(value>0)field.setText(String.valueOf(value));
        group.addView(field,-1,-2);return field;
    }
    private CheckBox runSwitch(LinearLayout group,String label,boolean on){
        CheckBox box=new CheckBox(ui);box.setText(label);box.setChecked(on);
        box.setMinHeight(dp(48));box.setEnabled(!lockedGoal);group.addView(box,-1,-2);return box;
    }
    private EditText option(LinearLayout group,String label,int value,int maximum){
        EditText field=limit(group,label,value);
        field.setHint(maximum==Integer.MAX_VALUE?"0 = any":"0 – "+maximum);
        field.setEnabled(!lockedGoal);return field;
    }
    private static void restore(EditText field,int value){field.setText(value==0?"":String.valueOf(value));}
    private int number(EditText field){
        String value=field.getText().toString().trim();
        return value.isEmpty()?0:Integer.parseInt(value);
    }
    private int readLimit(EditText field){
        String text=field.getText().toString().trim();
        if(text.isEmpty())return 0;
        int value=Integer.parseInt(text);
        if(value<0||value>HuntRun.MAX_CHECKS)throw new NumberFormatException();
        return value;
    }

    private void apply(int mask,int goal,int dustGoal){
        if(!sameProfile()||!Control.nearbyLive()||!dialog.isShowing())return;
        if(automatic.isChecked()&&(!SniperAccess.signedIn(activity)||!SmartHunt.conflict().isEmpty())){
            message("Check sign-in and stop conflicting automations first.");return;
        }
        if(editing!=SmartHunt.running()||SmartHunt.huntingStops()||SmartHunt.queued()||SmartHunt.goal().medalRun()){message("Hunt changed. Reopen Smart Hunt.");dialog.dismiss();return;}
        if(automatic.isChecked()&&mode!=SmartHunt.Travel.LOCAL){
            String block=SmartHunt.travelBlock();
            if(!block.isEmpty()){message(block);return;}
            if((mode==SmartHunt.Travel.WALK||mode==SmartHunt.Travel.MIXED)&&Control.engine.speedKmh<=0){
                message("Set a walking speed first.");return;
            }
        }
        if(SmartHunt.busy()){message("Wait for this encounter to finish.");return;}
        int checks,catches;
        try{checks=automatic.isChecked()?readLimit(checkLimit):0;catches=automatic.isChecked()?readLimit(catchLimit):0;}
        catch(NumberFormatException invalid){message("Enter run limits from 0 to "+HuntRun.MAX_CHECKS+".");return;}
        if(checks>0&&catches>checks){message("Catch limit cannot exceed the check limit.");return;}
        int dustMinutes=0;
        try{String text=dustMinutesInput==null?"":dustMinutesInput.getText().toString().trim();dustMinutes=text.isEmpty()?0:Integer.parseInt(text);}
        catch(NumberFormatException invalid){message("Stardust time limit must be a whole number.");return;}
        if(dustMinutes<0||dustMinutes>Hunt.MAX_DUST_MINUTES){message("Enter 0 to 10080 minutes.");return;}
        HuntGoal runGoal;
        try{
            long now=android.os.SystemClock.elapsedRealtime();
            runGoal=!automatic.isChecked()?new HuntGoal(now,0,0,0,0,0):lockedGoal?SmartHunt.goal():
                new HuntGoal(now,number(radius),number(minutes),number(dustStop),number(formId),number(costumeId));
        }catch(IllegalArgumentException invalid){message("Review run radius, duration, Stardust and variant IDs.");return;}
        if(automatic.isChecked()&&!lockedGoal){
            for(EzDailies.Step step:followUp.keySet())if(followUp.get(step).isChecked())runGoal.dailies|=step.bit();
            runGoal.background=background.isChecked();runGoal.mighty=mighty.isChecked();
            runGoal.adaptiveBerries=adaptiveBerries.isChecked();
        }
        if(automatic.isChecked()&&!lockedGoal&&collector.isChecked()){
            try{
                for(MedalCatalog.Medal medal:MedalCatalog.load(activity).medals){
                    if(medal.exact()&&"caught".equals(medal.metric)){runGoal.collector(medal.tiers);break;}
                }
            }catch(Exception unavailable){message("Could not verify Collector thresholds.");return;}
            if(!runGoal.collecting()){message("Collector thresholds unavailable.");return;}
        }
        if(runGoal.dailies!=0&&checks==0&&catches==0&&!runGoal.needsStats()&&!(oneEach.isChecked()&&focus.isChecked())){
            message("Choose a check, catch, collection or Stardust goal for follow-up tasks.");return;
        }
        feeds.setDustMinutes(dustMinutes);
        feeds.setHuntGoal(goal);feeds.setDustGoal(dustGoal);
        feeds.saveHuntTargets(targets,focus.isChecked(),excluded);
        feeds.hunt(mask);
        SmartHunt.start(mask,automatic.isChecked(),mode,oneEach.isChecked()&&focus.isChecked()?species().count():0,checks,catches,runGoal);
        dialog.dismiss();
    }

    private Hunt.Species species(){return new Hunt.Species(targets,focus.isChecked(),excluded);}
    private void targetLabel(){
        try{
            Hunt.Species list=species();
            focus.setText("Only saved targets · "+list.included);
            exclusions.setText("Exclude species · "+list.excluded+(focus.isChecked()?" · "+list.count()+" eligible":""));
        }catch(IllegalArgumentException invalid){exclusions.setText("Review species lists");}
    }
    private void rule(int flag,String label){
        CheckBox box=check(label,prefillMode?(prefillMask&flag)!=0:(Control.nearbyHunt&flag)!=0);rules.put(flag,box);
        box.setOnCheckedChangeListener((v,on)->{
            if(!on)return;
            if(flag==Hunt.ZERO||flag==Hunt.MISSING)rules.get(Hunt.UPGRADE).setChecked(false);
            if(flag==Hunt.UPGRADE){rules.get(Hunt.MISSING).setChecked(false);rules.get(Hunt.ZERO).setChecked(false);}
            if(flag==Hunt.ZERO)rules.get(Hunt.PERFECT).setChecked(false);
            if(flag==Hunt.PERFECT)rules.get(Hunt.ZERO).setChecked(false);
        });
    }
    private CheckBox check(String label,boolean on){
        CheckBox v=new CheckBox(ui);v.setText(label);v.setChecked(on);v.setTextSize(15);v.setMinHeight(dp(48));
        body.addView(v,-1,-2);return v;
    }
    private Button button(String label){
        Button v=new Button(ui);v.setText(label);v.setAllCaps(false);v.setTextSize(14);v.setMinHeight(dp(48));
        v.setPadding(dp(6),0,dp(6),0);return v;
    }
    private void section(String title){
        TextView label=SettingsUi.sectionLabel(ui,title);
        label.setPadding(0,dp(14),0,dp(4));body.addView(label);
    }
    private void note(String text){
        TextView note=SettingsUi.caption(ui,text);
        note.setPadding(0,dp(6),0,dp(6));body.addView(note);
    }
    private void message(String text){Toast.makeText(activity,text,Toast.LENGTH_SHORT).show();}
    private int dp(int value){return MapTheme.dp(ui,value);}
}
