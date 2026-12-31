package dev.pgrazor;

import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TreeSet;

final class CollectionDialog extends BaseAdapter {
    private final Context ui;
    private final NearbyFeeds feeds;
    private final String profile=AccountProfiles.currentId();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Hunt.Inventory bag;
    private boolean stale;
    private final List<Integer> all=new ArrayList<>();
    private final List<Integer> shown=new ArrayList<>();
    private final TreeSet<Integer> wanted=new TreeSet<>();
    private final TextView header;
    private final TextView summary;
    private final CheckBox targets;
    private final EditText query;
    private AlertDialog dialog;
    private final Spinner category;

    static void show(Context ui,NearbyFeeds feeds,List<AlertDialog> children,Hunt.Inventory bag,String ids,boolean stale){
        new CollectionDialog(ui,feeds,bag,ids,children,stale);
    }

    private CollectionDialog(Context ui,NearbyFeeds feeds,Hunt.Inventory bag,String ids,List<AlertDialog> children,boolean stale){
        this.ui=ui;this.feeds=feeds;this.bag=bag;this.stale=stale;
        if(!ids.isEmpty())for(String id:ids.split(","))try{wanted.add(Integer.parseInt(id));}catch(NumberFormatException ignored){}
        rebuild();
        LinearLayout panel=new LinearLayout(ui);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        header=SettingsUi.caption(ui,snapshotHeader());panel.addView(header);
        query=new EditText(ui);query.setHint("Species or # number");query.setSingleLine(true);
        query.setPadding(dp(12),0,dp(12),0);panel.addView(query,-1,dp(48));
        category=new Spinner(ui);
        category.setAdapter(new ArrayAdapter<>(ui,android.R.layout.simple_spinner_dropdown_item,new String[]{
            "All species","Showcase · entered","XXL · not entered","XXS · not entered","Shundos","Shiny","Perfect IV"}));
        panel.addView(category,-1,dp(48));
        targets=new CheckBox(ui);targets.setText("Saved targets only");targets.setVisibility(wanted.isEmpty()?View.GONE:View.VISIBLE);
        panel.addView(targets,-1,dp(48));
        summary=SettingsUi.caption(ui,"");panel.addView(summary);
        ListView list=new ListView(ui);list.setAdapter(this);panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable text){filter();}
        });
        category.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,View view,int index,long id){filter();}
            public void onNothingSelected(AdapterView<?> parent){}
        });
        targets.setOnCheckedChangeListener((v,on)->filter());
        dialog=new AlertDialog.Builder(ui).setTitle("Collection").setView(panel).setPositiveButton("Close",null).create();
        dialog.setOnDismissListener(d->handler.removeCallbacksAndMessages(null));
        dialog.setOnShowListener(d->{
            MapTheme.fullScreen(dialog);MapTheme.style(panel);MapTheme.styleButtons(dialog);
            query.setBackground(SettingsUi.fieldBackground(ui));filter();refresh();
        });
        NearbyDetails.track(children,dialog);dialog.show();
    }

    /** Rechecks the kept snapshot so an open list does not show last refresh's previous label or rows. */
    private void refresh(){
        handler.removeCallbacksAndMessages(null);
        if(!Objects.equals(profile,AccountProfiles.currentId())){dismiss();return;}
        Hunt.Inventory current=PokemonDumpSettings.inventory();
        if(current==null){dismiss();return;}
        boolean nowStale=PokemonDumpSettings.snapshotStale();
        if(current!=bag||nowStale!=stale){
            bag=current;stale=nowStale;rebuild();filter();
        }
        String text=snapshotHeader();
        if(!text.contentEquals(header.getText()))header.setText(text);
        handler.postDelayed(this::refresh,1000);
    }

    private String snapshotHeader(){
        return Hunt.collectionSnapshotLine(bag,stale,System.currentTimeMillis())
            +"\nShundos "+bag.shundo+" · In Showcases "+bag.entered+" · Entry unknown "+bag.unknownContest;
    }

    private void rebuild(){
        TreeSet<Integer> union=new TreeSet<>(bag.ids());union.addAll(wanted);
        all.clear();all.addAll(union);
        Collections.sort(all,(a,b)->Boolean.compare(bag.get(a)!=null,bag.get(b)!=null));
    }

    private void dismiss(){
        if(dialog!=null&&dialog.isShowing())dialog.dismiss();
    }

    private void filter(){
        String text=query.getText().toString().trim().toLowerCase(Locale.ROOT);
        String number=text.startsWith("#")?text.substring(1):text;
        shown.clear();int missing=0;
        int mode=category.getSelectedItemPosition();
        for(int id:all){
            if(targets.isChecked()&&!wanted.contains(id))continue;
            if(!text.isEmpty()&&!Integer.toString(id).equals(number)&&!feeds.speciesName(id).toLowerCase(Locale.ROOT).contains(text))continue;
            Hunt.Owned o=bag.get(id);
            if(mode>0&&(o==null||mode==1&&o.entered==0||mode==2&&o.freeXXL==0||mode==3&&o.freeXXS==0
                ||mode==4&&o.shundo==0||mode==5&&o.shiny==0||mode==6&&o.perfect==0))continue;
            shown.add(id);if(o==null)missing++;
        }
        summary.setText(shown.isEmpty()?"No matching species":shown.size()+" species · "+missing
            +(stale?" targets absent from previous snapshot":" targets absent"));
        if(mode>0)summary.setText(shown.size()+" matching species"+(mode<=3
            ?" · CP identifies Pokémon. Check eligibility and scores in game.":" · Known storage traits only"));
        notifyDataSetChanged();
    }

    public int getCount(){return shown.size();}
    public Integer getItem(int index){return shown.get(index);}
    public long getItemId(int index){return getItem(index);}
    public boolean isEnabled(int index){return false;}
    public boolean areAllItemsEnabled(){return false;}
    public View getView(int index,View recycled,ViewGroup parent){
        TextView view=recycled==null?SettingsUi.text(ui,"",15,MapTheme.ink()):(TextView)recycled;
        int id=getItem(index);
        Hunt.Owned owned=bag.get(id);
        StringBuilder row=new StringBuilder(feeds.speciesName(id)).append("  #").append(id);
        if(owned==null)row.append(stale?"\nAbsent from previous snapshot":"\nAbsent from storage");
        else{
            row.append("  ×").append(owned.count).append("\nBest IV ").append(owned.best).append("/45");
            String forms=owned.formsText();
            if(!forms.isEmpty())row.append("\nForms: ").append(forms);
            count(row,"shiny",owned.shiny);count(row,"perfect",owned.perfect);
            count(row,"Shundo",owned.shundo);
            if(owned.entered>0)row.append("\nEntered ×").append(owned.entered).append(" · CP ").append(owned.enteredCp);
            if(owned.freeXXL>0)row.append("\nXXL not entered ×").append(owned.freeXXL).append(" · CP ").append(owned.xxlCp);
            if(owned.freeXXS>0)row.append("\nXXS not entered ×").append(owned.freeXXS).append(" · CP ").append(owned.xxsCp);
            if(owned.xxs+owned.xxl+owned.costume+owned.background>0)row.append("\nTraits");
            count(row,"XXS",owned.xxs);count(row,"XXL",owned.xxl);
            count(row,"costume",owned.costume);count(row,"background",owned.background);
        }
        view.setPadding(dp(4),dp(10),dp(4),dp(10));view.setText(row);
        view.setTextColor(owned==null?MapTheme.accent():MapTheme.ink());return view;
    }
    private static void count(StringBuilder text,String label,int count){
        if(count>0)text.append(" · ").append(count).append(' ').append(label);
    }
    private int dp(int value){return MapTheme.dp(ui,value);}
}
