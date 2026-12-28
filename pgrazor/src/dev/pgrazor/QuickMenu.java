package dev.pgrazor;

import android.app.Activity;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** The launcher's adaptive shortcut grid and optional labeled list share the same actions and stable IDs. */
public final class QuickMenu {
    public interface Listener {
        void onMap();
        /** Cycles the walk speed and returns the new value (km/h); the caption refreshes from it. */
        double onCycleWalkSpeed();
        void onAutoWalk();
        void onGameRoutes();
        void onFeeds();
        void onFavorites();
        void onHotspots();
        void onTeleport();
        void onAccounts();
        void onSettings();
        void onCustomizeMenu();
        /** Asks to hide every PGRazor overlay (three fingers on screen show them again). */
        void onHideOverlays();
    }

    // Ordinals are the persisted visibility bits. Append new actions immediately before SETTINGS.
    enum Entry {
        MAP("Map",MenuIcon.MAP),
        WALK("Walking speed",MenuIcon.WALK,true),
        AUTOWALK("Autowalk",MenuIcon.AUTOWALK,true),
        ROUTES("In-game Routes",MenuIcon.ROUTES,true),
        FEEDS("Feeds",MenuIcon.FEEDS),
        FAVORITES("Favorites",MenuIcon.FAVORITES),
        HOTSPOTS("Hotspots",MenuIcon.HOTSPOTS,true),
        TELEPORT("Teleport",MenuIcon.TELEPORT,true),
        ACCOUNTS("Switch account",MenuIcon.ACCOUNTS),
        EVENTS("Events",MenuIcon.EVENTS),
        AUTOMATION("Automation",MenuIcon.AUTOMATION),
        RESEARCH("Research",MenuIcon.RESEARCH),
        HIDE("Hide overlay",MenuIcon.HIDE),
        CATCH("Auto throw",MenuIcon.CATCH),
        MAP_TAP("Game map tap",MenuIcon.MAP_TAP,true),
        GIFTS("Send & Open Gifts",MenuIcon.GIFTS),
        SHINY("Catch only shinies",MenuIcon.SHINY),
        TRANSFER("Transfer catches",MenuIcon.TRANSFER),
        PIP("Mini window",MenuIcon.PIP),
        SETTINGS("Settings",MenuIcon.SETTINGS);

        final String name;
        final String label;
        final int icon;
        final boolean travel;
        Entry(String name,int icon){this(name,icon,false);}
        Entry(String name,int icon,boolean travel){this.name=name;this.label=name;this.icon=icon;this.travel=travel;}
    }
    static final Entry[] CUSTOMIZABLE=java.util.Arrays.copyOf(Entry.values(),Entry.SETTINGS.ordinal());
    private static final int AUTO_THROW_BIT=1<<Entry.CATCH.ordinal(),MAP_TAP_BIT=1<<Entry.MAP_TAP.ordinal(),
        GIFTS_BIT=1<<Entry.GIFTS.ordinal(),SHINY_ONLY_BIT=1<<Entry.SHINY.ordinal(),
        AUTO_TRANSFER_BIT=1<<Entry.TRANSFER.ordinal(),PIP_BIT=1<<Entry.PIP.ordinal();
    private static final String[] MAP_TAP_LABELS = {"Off", "Walk", "Teleport", "Walk / double tap teleport"};
    private static final String[] TAP_SHORT = {"Off", "Walk", "Jump", "Both"};
    private static final int CARD_WIDTH=244, LIST_WIDTH=208, ICON_CARD_WIDTH=72, INSET=6, CELL_MIN=52;
    private final Activity activity;
    private final Listener listener;
    private final ViewGroup parent;
    private final View anchor;
    private final FrameLayout root;
    private final LinearLayout panel,modes,card;
    private final TextView gridChoice,listChoice,editChoice;
    private final ScrollView viewport;
    private final Shortcut[] entries=new Shortcut[CUSTOMIZABLE.length+1];
    private Shortcut walk,autoThrow,mapTap,shiny,transfer,automation;
    private boolean labels,iconsOnly,inlineValue;
    private int hidden=-1,columns,rowLimit=-1;
    private int[] order;
    private long nextCount;
    private double speed=Double.NaN;

    public QuickMenu(Activity activity, ViewGroup parent, View anchor, Listener listener) {
        this.activity = activity; this.parent=parent; this.anchor = anchor; this.listener = listener;
        root = new FrameLayout(activity);
        // A transparent scrim catches outside taps to dismiss without dimming the game.
        View scrim = new View(activity); scrim.setClickable(true); scrim.setOnClickListener(v -> hide());
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        card = new LinearLayout(activity); card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(INSET),dp(INSET),dp(INSET),dp(INSET));
        add(Entry.MAP,listener::onMap);
        walk=add(Entry.WALK,()->listener.onCycleWalkSpeed());
        add(Entry.AUTOWALK,listener::onAutoWalk);
        add(Entry.ROUTES,listener::onGameRoutes);
        add(Entry.FEEDS,listener::onFeeds);
        add(Entry.FAVORITES,listener::onFavorites);
        add(Entry.HOTSPOTS,listener::onHotspots);
        add(Entry.TELEPORT,listener::onTeleport);
        add(Entry.ACCOUNTS,listener::onAccounts);
        add(Entry.EVENTS,()->dev.pgrazor.events.EventPanel.showSelector(activity,Control.darkTheme()));
        automation=add(Entry.AUTOMATION,()->AutomationPanel.show(activity));
        add(Entry.RESEARCH,()->ResearchSettings.show(activity));
        add(Entry.HIDE,listener::onHideOverlays);
        autoThrow=add(Entry.CATCH,()->Control.setAutoThrow(!Control.autoThrow()));
        mapTap=add(Entry.MAP_TAP,()->Control.setMapTapMode((Control.mapTapMode()+1)%MAP_TAP_LABELS.length));
        add(Entry.GIFTS,()->GiftBatchDialog.show(activity));
        shiny=add(Entry.SHINY,()->SmartCatchSettings.setShinyOnly(!SmartCatchSettings.shinyOnly()));
        transfer=add(Entry.TRANSFER,()->Control.setAutoTransferEnabled(!Control.autoTransferEnabled()));
        add(Entry.PIP,()->PipMode.enter(activity));
        add(Entry.SETTINGS,listener::onSettings);
        viewport=new ScrollView(activity);viewport.setFillViewport(false);
        viewport.setElevation(dp(10));viewport.setClipToOutline(true);
        panel=new LinearLayout(activity);panel.setOrientation(LinearLayout.VERTICAL);
        modes=new LinearLayout(activity);modes.setPadding(dp(INSET),dp(INSET),dp(INSET),0);
        gridChoice=choice(modes,"Grid","Compact icon grid",()->selectLayout(false));
        listChoice=choice(modes,"List","List with names",()->selectLayout(true));
        editChoice=choice(modes,"Edit","Edit shortcuts",()->{hide();listener.onCustomizeMenu();});
        panel.addView(modes,new LinearLayout.LayoutParams(-1,-2));
        panel.addView(card,new LinearLayout.LayoutParams(-1,-2));
        viewport.addView(panel,new ScrollView.LayoutParams(-1,-2));
        root.addView(viewport,new FrameLayout.LayoutParams(dp(Control.quickMenuIconsOnly()?ICON_CARD_WIDTH:Control.quickMenuLabels()?LIST_WIDTH:CARD_WIDTH),-2));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(isShowing()&&(r-l!=or-ol||b-t!=ob-ot))position();});
        root.setOnApplyWindowInsetsListener((v,insets)->{if(isShowing())viewport.post(this::position);return insets;});

        parent.addView(root, new FrameLayout.LayoutParams(-1, -1));
        root.setVisibility(View.GONE);
        applyTheme();
    }

    private TextView choice(LinearLayout row,String name,String description,Runnable click){
        TextView item=SettingsUi.text(activity,name,13,SettingsUi.ink());
        item.setGravity(Gravity.CENTER);item.setTypeface(SettingsUi.medium());item.setMinHeight(dp(48));
        item.setFocusable(true);item.setContentDescription(description);item.setOnClickListener(v->click.run());
        row.addView(item,new LinearLayout.LayoutParams(0,-2,1f));return item;
    }
    private void selectLayout(boolean list){
        if(Control.quickMenuLabels()==list)return;
        viewport.scrollTo(0,0);
        Control.setQuickMenuLabels(list);
        position();
    }
    private void styleChoice(TextView item,boolean selected){
        item.setSelected(selected);
        item.setTextColor(selected?SettingsUi.accent():SettingsUi.ink());
        item.setBackground(SettingsUi.ripple(SettingsUi.rounded(activity,selected?SettingsUi.accentSoft():0,10)));
    }
    private void styleChoices(){
        boolean compact=Control.quickMenuIconsOnly();
        boolean list=Control.quickMenuLabels()&&!compact;
        if(modes!=null)modes.setVisibility(compact?View.GONE:View.VISIBLE);
        styleChoice(gridChoice,!list&&!compact);styleChoice(listChoice,list);styleChoice(editChoice,false);
    }

    private Shortcut add(Entry entry,Runnable action){
        return entries[entry.ordinal()]=new Shortcut(entry,action);
    }

    // Match the live shortcut even when its row is hidden, especially Map vs. Game map tap.
    static void updateIconState(int bit, MenuIcon icon) {
        if (bit == AUTO_THROW_BIT) icon.setOff(!Control.autoThrow());
        else if (bit == MAP_TAP_BIT) {
            int mode = Control.mapTapMode();
            icon.setMode(mode);
            icon.setOff(mode == 0);
        } else if (bit == SHINY_ONLY_BIT) icon.setOff(!SmartCatchSettings.shinyOnly());
        else if (bit == AUTO_TRANSFER_BIT) icon.setOff(!Control.autoTransferEnabled());
    }

    private static boolean requiresSpoofing(int bit) {
        return bit==1||bit==2||bit==4||bit==8||bit==16||bit==32||bit==64||bit==128||bit==MAP_TAP_BIT;
    }

    private final class Shortcut extends LinearLayout {
        final MenuIcon icon;
        final TextView title,value;
        final int bit;
        final boolean travel;
        final String name;
        boolean active;
        String detail="",shortText="";
        private String drawnTitle=null,drawnValue=null;
        private int drawnTitleColor=0,drawnValueColor=0,drawnFill=Integer.MIN_VALUE;
        private boolean drawnTitleVisible,drawnValueVisible;

        Shortcut(Entry entry,Runnable action){
            super(activity);name=entry.name;travel=entry.travel;
            bit=entry==Entry.SETTINGS?0:1<<entry.ordinal();
            icon=new MenuIcon(activity,entry.icon);addView(icon);
            title=SettingsUi.text(activity,name,14,Theme.ink());title.setTypeface(Theme.medium());addView(title);
            value=SettingsUi.text(activity,"",11,Theme.muted());value.setTypeface(Theme.medium());addView(value);
            setFocusable(true);setContentDescription(bit==0?"Settings. Hold to customize shortcuts.":name);
            setOnLongClickListener(v->{
                if(bit==0){hide();listener.onCustomizeMenu();return true;}
                Toast.makeText(activity,getContentDescription(),Toast.LENGTH_SHORT).show();return true;
            });
            setOnClickListener(v->{
                if(travel&&!Control.desiredEnabled()){
                    Toast.makeText(activity,Control.NEEDS_SPOOFING,Toast.LENGTH_SHORT).show();return;
                }
                boolean stay=this==walk||this==autoThrow||this==mapTap||this==shiny||this==transfer;
                if(!stay)hide();
                action.run();
                if(stay)updateControls();
            });
        }

        void layoutMode(){
            if(iconsOnly){
                setOrientation(VERTICAL);setGravity(Gravity.CENTER);
                setMinimumHeight(dp(48));int side=dp(4);setPadding(side,dp(4),side,dp(4));
                int size=dp(26);icon.setLayoutParams(new LayoutParams(size,size));
                title.setVisibility(GONE);value.setVisibility(GONE);
            }else{
                setOrientation(labels?HORIZONTAL:VERTICAL);setGravity(labels?Gravity.CENTER_VERTICAL:Gravity.CENTER);
                setMinimumHeight(dp(labels?48:56));
                int side=dp(labels?10:1);setPadding(side,dp(4),side,dp(4));
                int size=dp(labels?22:26);icon.setLayoutParams(new LayoutParams(size,size));
                title.setVisibility(labels?VISIBLE:GONE);title.setPadding(dp(10),0,dp(4),0);
                title.setLayoutParams(new LayoutParams(0,-2,1f));
                value.setTextSize(labels?12:11);value.setGravity(Gravity.CENTER);
                value.setIncludeFontPadding(false);value.setPadding(0,labels?0:dp(2),0,0);
                value.setMaxWidth(dp(labels?86:56));
            }
            render();
        }

        void toggleState(boolean on){state(on?"On":"Off",on?"On":"Off",on);}
        void state(String text,String compact,boolean on){
            if(active==on&&detail.equals(text)&&shortText.equals(compact))return;
            active=on;detail=text;shortText=compact;
            setContentDescription(text.isEmpty()?name:name+", "+text);
            render();
            if(isShowing())schedulePosition();
        }
        void render(){
            String wantTitle=inlineValue&&!detail.isEmpty()?name+" \u00b7 "+detail:name;
            String wantValue=labels?detail:shortText;
            if(!wantTitle.equals(drawnTitle)){drawnTitle=wantTitle;title.setText(wantTitle);}
            if(!wantValue.equals(drawnValue)){drawnValue=wantValue;value.setText(wantValue);}
            boolean wantValueVisible=!iconsOnly&&!inlineValue&&value.length()>0;
            boolean wantTitleVisible=!iconsOnly&&labels;
            if(wantTitleVisible!=drawnTitleVisible){drawnTitleVisible=wantTitleVisible;title.setVisibility(wantTitleVisible?VISIBLE:GONE);}
            if(wantValueVisible!=drawnValueVisible){drawnValueVisible=wantValueVisible;value.setVisibility(wantValueVisible?VISIBLE:GONE);}
            int titleColor=Theme.ink(),valueColor=active?Theme.accent():Theme.muted();
            if(titleColor!=drawnTitleColor){drawnTitleColor=titleColor;title.setTextColor(titleColor);}
            if(valueColor!=drawnValueColor){drawnValueColor=valueColor;value.setTextColor(valueColor);}
            if(!icon.accent){icon.accent=true;icon.invalidate();}
            int fill=active?Theme.accentSoft():bit==0?Theme.raised():android.graphics.Color.TRANSPARENT;
            if(fill!=drawnFill){drawnFill=fill;setBackground(SettingsUi.ripple(SettingsUi.rounded(activity,fill,12)));}
        }
    }

    private void updateControls(){
        boolean allowed=Control.desiredEnabled();
        float alpha=allowed?1f:.48f;
        for(Shortcut item:entries){
            if(item.travel&&item.getAlpha()!=alpha)item.setAlpha(alpha);
            updateIconState(item.bit,item.icon);
        }
        double kmh=Control.engine.speedKmh;
        if(Double.compare(speed,kmh)!=0){
            speed=kmh;String number=String.format(Locale.US,"%.1f",kmh);
            walk.state(number+" km/h",number,false);
        }
        autoThrow.toggleState(Control.autoThrow());
        int mode=Control.mapTapMode();
        mapTap.state(MAP_TAP_LABELS[mode],TAP_SHORT[mode],mode!=0);
        shiny.toggleState(SmartCatchSettings.shinyOnly());
        transfer.toggleState(Control.autoTransferEnabled());
        long now=android.os.SystemClock.uptimeMillis();
        if(now>=nextCount){
            nextCount=now+1000;
            int count=AutomationPanel.runningCount();
            automation.state(count==0?"":count+" running",count==0?"":String.valueOf(count),count>0);
        }
    }

    private void arrange(int width){
        boolean compact=Control.quickMenuIconsOnly();
        boolean list=Control.quickMenuLabels()&&!compact;
        int cols=UiViewportPolicy.menuColumns(width-2*dp(INSET),dp(CELL_MIN),list);
        int mask=Control.quickMenuHidden();
        int[] saved=Control.quickMenuOrder();
        boolean inline=list&&width<dp(206*activity.getResources().getConfiguration().fontScale);
        if(inline==inlineValue&&cols==columns&&list==labels&&compact==iconsOnly&&mask==hidden&&java.util.Arrays.equals(saved,order))return;
        styleChoices();
        inlineValue=inline;
        labels=list;iconsOnly=compact;columns=cols;hidden=mask;order=saved;
        for(int i=0;i<card.getChildCount();i++)((LinearLayout)card.getChildAt(i)).removeAllViews();
        card.removeAllViews();
        LinearLayout line=null;
        for(int i=0;i<=order.length;i++){
            Shortcut item=entries[i==order.length?CUSTOMIZABLE.length:order[i]];
            if((mask&item.bit)!=0)continue;
            if(line==null||line.getChildCount()==cols){
                line=new LinearLayout(activity);line.setGravity(Gravity.CENTER_VERTICAL);line.setWeightSum(cols);
                card.addView(line,new LinearLayout.LayoutParams(-1,-2));
            }
            item.layoutMode();
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);
            lp.setMargins(dp(1),dp(1),dp(1),dp(1));line.addView(item,lp);
        }
        viewport.scrollTo(0,0);
    }

    private void alignCaptions(){
        if(labels||iconsOnly)return;
        for(int i=0;i<card.getChildCount();i++){
            LinearLayout line=(LinearLayout)card.getChildAt(i);
            boolean captions=false;
            for(int j=0;j<line.getChildCount();j++)if(((Shortcut)line.getChildAt(j)).value.length()>0)captions=true;
            for(int j=0;j<line.getChildCount();j++){
                TextView text=((Shortcut)line.getChildAt(j)).value;
                if(text.length()==0)text.setVisibility(captions?View.INVISIBLE:View.GONE);
            }
        }
    }

    private final Runnable reposition=this::position;
    private void schedulePosition(){card.removeCallbacks(reposition);card.post(reposition);}
    public void onRefresh(){
        if(!isShowing())return;
        if(hidden!=Control.quickMenuHidden()||labels!=(Control.quickMenuLabels()&&!Control.quickMenuIconsOnly())
            ||iconsOnly!=Control.quickMenuIconsOnly()||rowLimit!=Control.quickMenuRows()
            ||!Control.matchesQuickMenuOrder(order))schedulePosition();
        updateControls();
    }
    public void applyScale(float scale){viewport.setPivotX(0);viewport.setPivotY(0);viewport.setScaleX(scale);viewport.setScaleY(scale);if(isShowing())card.post(this::position);}
    public boolean isShowing() { return root.getVisibility() == View.VISIBLE; }
    public void toggle() { if (isShowing()) hide(); else show(); }
    public void hide() { card.removeCallbacks(reposition);root.setVisibility(View.GONE); }
    public void show() {
        nextCount=0;updateControls();
        viewport.scrollTo(0,0);
        viewport.setVisibility(View.INVISIBLE);
        root.setVisibility(View.VISIBLE);root.bringToFront();
        if(root.getWidth()>0&&root.getHeight()>0)position();
        else schedulePosition();
    }
    private void position() {
        if(!isShowing()||root.getWidth()<=0||root.getHeight()<=0)return;
        android.graphics.Rect safe=UiViewport.bounds(root);
        int margin=dp(8);safe.inset(Math.min(margin,safe.width()/4),Math.min(margin,safe.height()/4));
        float scale=Math.max(.01f,viewport.getScaleX());
        boolean compact=Control.quickMenuIconsOnly();
        int desired=compact?ICON_CARD_WIDTH:Control.quickMenuLabels()?LIST_WIDTH:CARD_WIDTH;
        int width=UiViewportPolicy.menuExtent(dp(desired),safe.width(),scale);
        arrange(width);
        alignCaptions();
        panel.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        // Keep some of the game visible and let the viewport scroll the rest; it is a menu, not a sheet.
        int height=Math.min(UiViewportPolicy.menuExtent(panel.getMeasuredHeight(),safe.height(),scale),
            Math.max(1,Math.round(safe.height()*0.82f/scale)));
        int limit=Math.max(1,Control.quickMenuRows());
        rowLimit=limit;
        int chrome=Control.quickMenuIconsOnly()?0:dp(48+INSET);
        height=Math.min(height,Math.max(dp(48),limit*dp(56)+chrome));
        ViewGroup.LayoutParams lp=viewport.getLayoutParams();
        if(lp.width!=width||lp.height!=height){lp.width=width;lp.height=height;viewport.setLayoutParams(lp);}
        int cw=Math.round(width*scale),ch=Math.round(height*scale),gap=dp(8);
        float x=anchor.getX(),y=anchor.getY()+OverlayDrag.visualHeight(anchor)+gap;
        if(y+ch>safe.bottom)y=anchor.getY()-ch-gap;
        viewport.setX(UiViewportPolicy.clamp(x,safe.left,safe.right,cw));
        viewport.setY(UiViewportPolicy.clamp(y,safe.top,safe.bottom,ch));
        viewport.setVisibility(View.VISIBLE);
    }
    public void destroy() {
        hide();
        if (root.getParent() instanceof ViewGroup) ((ViewGroup) root.getParent()).removeView(root);
    }

    public void applyTheme() {
        styleChoices();
        viewport.setBackground(SettingsUi.cardBackground(activity));
        for(Shortcut item:entries)if(item!=null)item.render();
        if(isShowing())schedulePosition();
    }

    private int dp(float x) { return Math.round(x * activity.getResources().getDisplayMetrics().density); }
}
