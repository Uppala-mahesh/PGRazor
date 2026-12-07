package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.AtomicFile;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.*;
import java.time.*;
import java.util.List;

/** Per-profile local journal opened by the user; it never consumes runtime events. */
final class DefenderCoinLedgerDialog {
    private static final String FILE="manual-defender-estimates-v1.properties";
    private static final int MAX_MINUTES=525600;

    static void show(Activity activity){
        AccountProfileStore store=AccountProfiles.store();
        String profile=AccountProfiles.currentId();
        if(store==null||profile==null){
            Toast.makeText(activity,"This profile’s ledger is unavailable.",Toast.LENGTH_SHORT).show();
            return;
        }
        try{
            new DefenderCoinLedgerDialog(activity,store,profile).open();
        }catch(IOException error){
            new AlertDialog.Builder(MapTheme.wrap(activity)).setTitle("Defender coin ledger")
                .setMessage("The local ledger could not be read. Nothing was overwritten.")
                .setPositiveButton("Close",null).show();
        }
    }

    private final Activity activity;
    private final Context ui;
    private final AccountProfileStore store;
    private final String profile;
    private final AtomicFile file;
    private final LinearLayout body, rows;
    private final TextView day;
    private final CheckBox showReturned;
    private DefenderCoinLedger ledger;

    private DefenderCoinLedgerDialog(Activity a,AccountProfileStore store,String profile)throws IOException{
        this.activity=a;
        this.ui=MapTheme.wrap(a);
        this.store=store;
        this.profile=profile;
        file=new AtomicFile(store.dataFile(profile,FILE));
        ledger=load();
        if(ledger.prune(Instant.now()))save(ledger);
        body=column();
        int p=MapTheme.dp(a,16);
        body.setPadding(p,p,p,p);
        body.addView(text("Manual notes only. Estimates and the coins you enter are shown separately."));
        day=text("");
        body.addView(day);
        Button add=button("Add defender");
        add.setOnClickListener(v->add());
        body.addView(add);
        Button clear=button("Clear today’s estimate");
        clear.setOnClickListener(v->new AlertDialog.Builder(ui).setTitle("Clear today’s estimate?")
            .setMessage("This clears the local counter only. Entries and game rewards are unchanged.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Clear",(d,w)->mutate(l->l.resetToday(Instant.now(),ZoneId.systemDefault()))).show());
        body.addView(clear);
        showReturned=new CheckBox(ui);
        showReturned.setText("Show returned defenders");
        showReturned.setChecked(true);
        body.addView(showReturned);
        rows=column();
        body.addView(rows);
        showReturned.setOnCheckedChangeListener((button,checked)->render());
    }

    private void open(){
        ScrollView scroll=new ScrollView(ui);
        scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui).setTitle("Defender coin ledger").setView(scroll)
            .setPositiveButton("Done",null).create();
        Handler handler=new Handler(Looper.getMainLooper());
        Runnable tick=new Runnable(){
            @Override public void run(){
                if(!dialog.isShowing())return;
                if(!sameProfile()){dialog.dismiss();return;}
                render();
                handler.postDelayed(this,60_000L-System.currentTimeMillis()%60_000L);
            }
        };
        dialog.setOnShowListener(d->{
            MapTheme.fullScreen(dialog);
            MapTheme.styleButtons(dialog);
            handler.post(tick);
        });
        DialogLifecycle.bind(activity,dialog,()->handler.removeCallbacksAndMessages(null));
        dialog.show();
    }

    private boolean sameProfile(){return store==AccountProfiles.store()&&profile.equals(AccountProfiles.currentId());}
    private DefenderCoinLedger load()throws IOException{
        try(FileInputStream in=file.openRead()){return DefenderCoinLedger.read(in);}
        catch(FileNotFoundException error){
            if(!file.getBaseFile().exists())return new DefenderCoinLedger();
            throw error;
        }
    }
    private void save(DefenderCoinLedger value)throws IOException{
        if(!sameProfile())throw new IOException("Profile changed.");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        value.write(bytes);
        byte[] expected=bytes.toByteArray();
        FileOutputStream out=file.startWrite();
        try{
            out.write(expected);
            out.getFD().sync();
            file.finishWrite(out);
            out=null;
        }finally{if(out!=null)file.failWrite(out);}
        if(!java.util.Arrays.equals(expected,file.readFully()))throw new IOException("Could not verify saved ledger.");
    }

    private interface Edit {void apply(DefenderCoinLedger ledger);}
    private boolean mutate(Edit edit){
        if(!sameProfile()){say("Profile changed. Open the ledger again.");return false;}
        try{
            DefenderCoinLedger next=load();
            next.prune(Instant.now());
            edit.apply(next);
            save(next);
            ledger=next;
            render();
            return true;
        }catch(IllegalArgumentException|IllegalStateException invalid){say(invalid.getMessage());}
        catch(IOException invalid){say("Could not verify the saved ledger. Reopen to check the result.");}
        return false;
    }
    private LinearLayout column(){LinearLayout view=new LinearLayout(ui);view.setOrientation(LinearLayout.VERTICAL);return view;}
    private TextView text(String value){TextView view=new TextView(ui);view.setText(value);return view;}
    private Button button(String title){Button b=new Button(ui);b.setAllCaps(false);b.setText(title);return b;}
    private Button rowButton(String title,DefenderCoinLedger.Entry row){
        Button action=button(title);
        action.setContentDescription(title+" for "+row.name());
        return action;
    }
    private void say(String message){Toast.makeText(activity,message,Toast.LENGTH_SHORT).show();}

    private void render(){
        Instant now=Instant.now();
        ZoneId zone=ZoneId.systemDefault();
        int reported=ledger.payoutsToday(now,zone);
        day.setText(ledger.summary(now,zone)+"\n"+(reported==0?"No payouts entered today.":
            "Coins you recorded today: "+ledger.reportedToday(now,zone)+" from "+reported
            +(reported==1?" return.":" returns.")));
        rows.removeAllViews();
        List<DefenderCoinLedger.Entry> visible=ledger.visibleEntries(showReturned.isChecked());
        if(visible.isEmpty())rows.addView(text(ledger.entries().isEmpty()
            ?"No defenders recorded. Your local notes will appear here."
            :"No active defenders. Show returned defenders to see your history."));
        for(DefenderCoinLedger.Entry row:visible){
            DefenderCoinLedger.State state=row.state(now);
            String status=state==DefenderCoinLedger.State.RETURNED?"Returned (recorded)"
                :state==DefenderCoinLedger.State.RIPE?"Ripe estimate":"Defending (recorded)";
            rows.addView(text(row.name()+" · "+status+"\nRecorded deployment: "+DefenderCoinLedger.time(row.deployed,zone)
                +"\nRipe estimate: "+DefenderCoinLedger.time(row.ripeAt(),zone)
                +"\nEstimated coins before daily cap: "+row.estimateAt(now)));
            if(row.returnedAt()!=null){
                rows.addView(text("Recorded return: "+DefenderCoinLedger.time(row.returnedAt(),zone)
                    +"\nCoins you recorded: "+(row.payout()==null?"Not entered":row.payout())));
                Button payout=rowButton(row.payout()==null?"Enter coins received":"Edit coins received",row);
                payout.setOnClickListener(v->payout(row,false));
                rows.addView(payout);
            }
            if(state!=DefenderCoinLedger.State.RETURNED){
                Button returned=rowButton("Record return",row);
                returned.setOnClickListener(v->payout(row,true));
                rows.addView(returned);
            }
            if(state==DefenderCoinLedger.State.RIPE){
                Button copy=rowButton("Copy estimate",row);
                copy.setOnClickListener(v->copy(row,Instant.now(),ZoneId.systemDefault()));
                rows.addView(copy);
            }
            LinearLayout edits=new LinearLayout(ui);
            edits.setOrientation(LinearLayout.HORIZONTAL);
            Button rename=rowButton("Edit label",row);
            rename.setOnClickListener(v->rename(row));
            edits.addView(rename,new LinearLayout.LayoutParams(0,-2,1));
            Button remove=rowButton("Remove entry",row);
            remove.setOnClickListener(v->new AlertDialog.Builder(ui).setTitle("Remove entry?")
                .setMessage("Remove this local note and its contribution to the estimate?")
                .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->mutate(l->l.remove(row.id))).show());
            edits.addView(remove,new LinearLayout.LayoutParams(0,-2,1));
            rows.addView(edits);
        }
        MapTheme.style(body);
    }
    private EditText minutes(String hint){
        EditText minutes=new EditText(ui);
        minutes.setSingleLine(true);
        minutes.setInputType(InputType.TYPE_CLASS_NUMBER);
        minutes.setHint(hint);
        return minutes;
    }
    private Instant timestamp(EditText minutes){
        String raw=minutes.getText().toString().trim();
        if(raw.isEmpty())return Instant.now();
        try{
            int n=Integer.parseInt(raw);
            if(n<0||n>MAX_MINUTES)throw new NumberFormatException();
            return Instant.now().minus(Duration.ofMinutes(n));
        }catch(NumberFormatException e){throw new IllegalArgumentException("Enter minutes between 0 and "+MAX_MINUTES+".");}
    }
    private void add(){
        LinearLayout fields=column();
        EditText name=new EditText(ui);
        name.setSingleLine(true); name.setHint("Gym label");
        fields.addView(name);
        EditText age=minutes("Minutes already defended (optional)");
        fields.addView(age);
        new AlertDialog.Builder(ui).setTitle("Add defender").setView(fields)
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Add",(d,w)->mutate(l->l.add(name.getText().toString(),timestamp(age)))).show();
    }
    private void rename(DefenderCoinLedger.Entry row){
        LinearLayout fields=column();
        int padding=MapTheme.dp(activity,16);
        fields.setPadding(padding,0,padding,0);
        EditText label=new EditText(ui);
        label.setSingleLine(true);
        label.setHint("Gym label");
        label.setText(row.name());
        label.setSelectAllOnFocus(true);
        fields.addView(label);
        AlertDialog edit=new AlertDialog.Builder(ui).setTitle("Edit gym label").setView(fields)
            .setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        edit.setOnShowListener(d->{
            MapTheme.styleButtons(edit);
            edit.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                final String name;
                try{
                    name=DefenderCoinLedger.checkedName(label.getText().toString());
                }catch(IllegalArgumentException invalid){
                    label.requestFocus();
                    label.setError(invalid.getMessage());
                    return;
                }
                label.setError(null);
                if(mutate(l->l.rename(row.id,name)))edit.dismiss();
            });
        });
        edit.show();
    }
    private void payout(DefenderCoinLedger.Entry row,boolean recordReturn){
        LinearLayout fields=column();
        int padding=MapTheme.dp(activity,16);
        fields.setPadding(padding,0,padding,0);
        EditText age=minutes("Minutes since it returned (optional)");
        if(recordReturn)fields.addView(age);
        EditText coins=minutes("Coins received (optional)");
        if(row.payout()!=null)coins.setText(row.payout().toString());
        fields.addView(coins);
        fields.addView(text("Enter what the game showed. Leave blank if you don’t know."));
        AlertDialog edit=new AlertDialog.Builder(ui).setTitle(recordReturn?"Record return":"Coins received")
            .setView(fields).setNegativeButton("Cancel",null)
            .setPositiveButton(recordReturn?"Record":"Save",null).create();
        edit.setOnShowListener(d->{
            MapTheme.styleButtons(edit);
            edit.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                final Integer amount;
                try{amount=DefenderCoinLedger.parsePayout(coins.getText().toString());}
                catch(IllegalArgumentException invalid){coins.requestFocus();coins.setError(invalid.getMessage());return;}
                coins.setError(null);
                if(recordReturn){
                    final Instant when;
                    try{when=timestamp(age);}
                    catch(IllegalArgumentException invalid){age.requestFocus();age.setError(invalid.getMessage());return;}
                    age.setError(null);
                    if(mutate(l->l.markReturned(row.id,when,ZoneId.systemDefault(),amount)))edit.dismiss();
                }else if(mutate(l->l.recordPayout(row.id,amount)))edit.dismiss();
            });
        });
        edit.show();
    }
    private void copy(DefenderCoinLedger.Entry row,Instant now,ZoneId zone){
        if(!sameProfile())return;
        ClipboardManager clipboard=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if(clipboard==null){say("Clipboard unavailable.");return;}
        ClipData clip=ClipData.newPlainText("Defender estimate",row.copySummary(now,zone));
        android.os.PersistableBundle extras=new android.os.PersistableBundle();
        extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
        clip.getDescription().setExtras(extras);
        clipboard.setPrimaryClip(clip);
        say("Estimate copied.");
    }
}
