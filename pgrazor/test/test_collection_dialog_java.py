"""Run the real Collection dialog against the storage-read boundary on a JVM.

Android views and dialogs are narrow recording stubs; no device, game data or
account is used. The test drives a pending storage refresh while the dialog is
open and checks that its previous-snapshot label and rows follow the read.
"""
import os
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

from test_control_java import java_tools
from test_pokemon_dump_settings_java import STUBS as BASE_STUBS

ROOT = Path(__file__).resolve().parents[1]

STUBS = {
    **BASE_STUBS,
    'android/os/Handler.java': r'''package android.os;
public class Handler {
 public static final java.util.List<Runnable> queue=new java.util.ArrayList<>();
 private static final java.util.IdentityHashMap<Runnable,Handler> owners=new java.util.IdentityHashMap<>();
 public static boolean accept=true,immediate;
 public Handler(Looper looper){}
 public boolean post(Runnable runnable){
  if(accept){queue.add(runnable);owners.put(runnable,this);}
  return accept;
 }
 public boolean postDelayed(Runnable runnable,long delay){return post(runnable);}
 public void removeCallbacksAndMessages(Object token){
  if(token!=null)return;
  for(int i=queue.size()-1;i>=0;i--)if(owners.get(queue.get(i))==this){owners.remove(queue.get(i));queue.remove(i);}
 }
 public static void reset(){queue.clear();owners.clear();accept=true;}
 public static Runnable next(){
  if(queue.isEmpty())return null;
  Runnable runnable=queue.remove(0);owners.remove(runnable);return runnable;
 }
 public static void drain(){while(!queue.isEmpty())next().run();}
}''',
    'android/app/AlertDialog.java': r'''package android.app;
import android.content.Context;
import android.view.View;
public class AlertDialog {
 public static final java.util.List<AlertDialog> shown=new java.util.ArrayList<>();
 private View view;
 private boolean showing;
 private OnShowListener onShow;
 private OnDismissListener onDismiss;
 private AlertDialog(){}
 public static class Builder {
  private final AlertDialog dialog=new AlertDialog();
  public Builder(Context context){}
  public Builder setTitle(CharSequence title){return this;}
  public Builder setView(View view){dialog.view=view;return this;}
  public Builder setPositiveButton(CharSequence text,OnClickListener listener){return this;}
  public AlertDialog create(){return dialog;}
 }
 public interface OnClickListener { void onClick(AlertDialog dialog,int which); }
 public interface OnShowListener { void onShow(AlertDialog dialog); }
 public interface OnDismissListener { void onDismiss(AlertDialog dialog); }
 public void setOnShowListener(OnShowListener listener){onShow=listener;}
 public void setOnDismissListener(OnDismissListener listener){onDismiss=listener;}
 public void show(){
  if(showing)return;
  showing=true;shown.add(this);
  if(onShow!=null)onShow.onShow(this);
 }
 public void dismiss(){
  if(!showing)return;
  showing=false;
  if(onDismiss!=null)onDismiss.onDismiss(this);
 }
 public boolean isShowing(){return showing;}
 public View getView(){return view;}
}''',
    'android/view/View.java': r'''package android.view;
public class View {
 public static final int GONE=8,VISIBLE=0;
 public View(){}
 public View(android.content.Context context){}
 public void setPadding(int left,int top,int right,int bottom){}
 public void setVisibility(int visibility){}
 public void setBackground(Object background){}
 public void setOnClickListener(OnClickListener listener){}
 public interface OnClickListener { void onClick(View view); }
}''',
    'android/view/ViewGroup.java': r'''package android.view;
public abstract class ViewGroup extends View {
 private final java.util.List<View> children=new java.util.ArrayList<>();
 public ViewGroup(){}
 public ViewGroup(android.content.Context context){super(context);}
 public void addView(View view){children.add(view);}
 public void addView(View view,int width,int height){children.add(view);}
 public void addView(View view,LayoutParams params){children.add(view);}
 public int getChildCount(){return children.size();}
 public View getChildAt(int index){return children.get(index);}
 public static class LayoutParams {
  public LayoutParams(int width,int height){}
 }
}''',
    'android/text/Editable.java': r'''package android.text;
public class Editable implements CharSequence {
 private final String value;
 public Editable(String value){this.value=value;}
 public int length(){return value.length();}
 public char charAt(int index){return value.charAt(index);}
 public CharSequence subSequence(int start,int end){return value.subSequence(start,end);}
 public String toString(){return value;}
}''',
    'android/text/TextWatcher.java': r'''package android.text;
public interface TextWatcher {
 void beforeTextChanged(CharSequence s,int start,int count,int after);
 void onTextChanged(CharSequence s,int start,int before,int count);
 void afterTextChanged(Editable s);
}''',
    'android/R.java': r'''package android;
public class R {public static class layout {public static int simple_spinner_dropdown_item=1;}}''',
    'android/widget/ArrayAdapter.java': r'''package android.widget;
public class ArrayAdapter<T> {public ArrayAdapter(android.content.Context c,int layout,T[] labels){}}''',
    'android/widget/AdapterView.java': r'''package android.widget;
public class AdapterView<T> extends android.view.View {
 public interface OnItemSelectedListener {
  void onItemSelected(AdapterView<?> parent,android.view.View view,int index,long id);
  void onNothingSelected(AdapterView<?> parent);
 }
}''',
    'android/widget/Spinner.java': r'''package android.widget;
public class Spinner extends AdapterView<Object> {
 private int position;
 private OnItemSelectedListener listener;
 public Spinner(android.content.Context context){}
 public void setAdapter(ArrayAdapter<?> adapter){}
 public void setOnItemSelectedListener(OnItemSelectedListener l){listener=l;}
 public int getSelectedItemPosition(){return position;}
 public void setSelection(int n){position=n;listener.onItemSelected(this,null,n,n);}
}''',
    'android/widget/BaseAdapter.java': r'''package android.widget;
public abstract class BaseAdapter {
 public void notifyDataSetChanged(){}
 public abstract int getCount();
 public Object getItem(int position){return null;}
 public long getItemId(int position){return 0;}
 public boolean isEnabled(int position){return true;}
 public boolean areAllItemsEnabled(){return true;}
 public android.view.View getView(int position,android.view.View convertView,android.view.ViewGroup parent){return null;}
}''',
    'android/widget/TextView.java': r'''package android.widget;
public class TextView extends android.view.View {
 public static final java.util.List<TextView> created=new java.util.ArrayList<>();
 private CharSequence text="";
 public TextView(android.content.Context context){super(context);created.add(this);}
 public void setText(CharSequence text){this.text=text;}
 public CharSequence getText(){return text;}
 public void setTextColor(int color){}
 public void setTextSize(float size){}
}''',
    'android/widget/EditText.java': r'''package android.widget;
public class EditText extends TextView {
 private final android.text.Editable value=new android.text.Editable("");
 public EditText(android.content.Context context){super(context);}
 public void setHint(CharSequence hint){}
 public void setSingleLine(boolean singleLine){}
 public android.text.Editable getText(){return value;}
 public void addTextChangedListener(android.text.TextWatcher watcher){}
}''',
    'android/widget/CheckBox.java': r'''package android.widget;
public class CheckBox extends TextView {
 private boolean checked;
 public CheckBox(android.content.Context context){super(context);}
 public void setChecked(boolean checked){this.checked=checked;}
 public boolean isChecked(){return checked;}
 public void setOnCheckedChangeListener(OnCheckedChangeListener listener){}
 public interface OnCheckedChangeListener { void onCheckedChanged(CheckBox button,boolean isChecked); }
}''',
    'android/widget/LinearLayout.java': r'''package android.widget;
public class LinearLayout extends android.view.ViewGroup {
 public static final int HORIZONTAL=0,VERTICAL=1;
 public LinearLayout(android.content.Context context){super(context);}
 public void setOrientation(int orientation){}
 public static class LayoutParams extends android.view.ViewGroup.LayoutParams {
  public LayoutParams(int width,int height){super(width,height);}
  public LayoutParams(int width,int height,float weight){super(width,height);}
 }
}''',
    'android/widget/ListView.java': r'''package android.widget;
public class ListView extends android.view.View {
 private BaseAdapter adapter;
 public ListView(android.content.Context context){super(context);}
 public void setAdapter(BaseAdapter adapter){this.adapter=adapter;}
 public BaseAdapter getAdapter(){return adapter;}
}''',
    'dev/pgrazor/SettingsUi.java': r'''package dev.pgrazor;
final class SettingsUi {
 static android.widget.TextView caption(android.content.Context context,String text){
  android.widget.TextView view=new android.widget.TextView(context);view.setText(text);return view;
 }
 static android.widget.TextView text(android.content.Context context,String text,int size,int color){
  android.widget.TextView view=new android.widget.TextView(context);view.setText(text);return view;
 }
 static Object fieldBackground(android.content.Context context){return new Object();}
}''',
    'dev/pgrazor/MapTheme.java': r'''package dev.pgrazor;
final class MapTheme {
 static void fullScreen(android.app.AlertDialog dialog){}
 static void style(android.view.View view){}
 static void styleButtons(android.app.AlertDialog dialog){}
 static int ink(){return 0;}
 static int accent(){return 0;}
 static int dp(android.content.Context context,float value){return (int)value;}
}''',
    'dev/pgrazor/NearbyDetails.java': r'''package dev.pgrazor;
final class NearbyDetails {
 static void track(java.util.List<android.app.AlertDialog> children,android.app.AlertDialog dialog){
  if(children!=null&&dialog!=null&&!children.contains(dialog))children.add(dialog);
 }
}''',
    'dev/pgrazor/NearbyFeeds.java': r'''package dev.pgrazor;
final class NearbyFeeds {
 String speciesName(int id){return id==25?"Pikachu":id==1?"Bulbasaur":"Species "+id;}
}''',
}


class CollectionDialogJavaTests(unittest.TestCase):
    def test_collection_dialog_refreshes_pending_snapshot(self):
        sdk = Path(os.environ.get('ANDROID_HOME', str(Path(os.environ.get('LOCALAPPDATA', str(Path.home()))) / 'Android/Sdk')))
        candidates = sorted((sdk / 'sources').glob('android-*/org/json'), reverse=True)
        if not candidates:
            self.skipTest('Install Android SDK sources to run the Android JSON parser on the JVM')
        compiler, runtime = java_tools()
        with tempfile.TemporaryDirectory(prefix='pgrazor-collection-dialog-test-') as directory:
            work = Path(directory)
            sources = []
            for original in candidates[0].glob('*.java'):
                text = original.read_text(encoding='utf-8')
                text = re.sub(r'^import (?:static )?(?:android\.|libcore\.).*;\s*$', '', text, flags=re.M)
                text = re.sub(r'@(?:UnsupportedAppUsage|SystemApi|NonNull|Nullable)(?:\([^)]*\))?\s*', '', text)
                target = work / original.name
                target.write_text(text, encoding='utf-8')
                sources.append(target)
            for relative, text in STUBS.items():
                source = work / relative
                source.parent.mkdir(parents=True, exist_ok=True)
                source.write_text(text, encoding='utf-8')
                sources.append(source)
            sources += [ROOT / 'src/dev/pgrazor' / (name + '.java') for name in
                        ('PokemonDumpSettings', 'PokemonDump', 'Hunt', 'NearbyData', 'NearbyItem', 'NearbyMerger', 'CatchDust',
                         'PokemonTypes', 'CollectionDialog', 'CollectionData', 'VerifiedExport')]
            sources.append(ROOT / 'test/CollectionDialogTest.java')
            sources.append(ROOT / 'test/ProviderExportTest.java')
            result = subprocess.run([str(compiler), '-encoding', 'UTF-8', '-d', str(work), *map(str, sources)],
                                    capture_output=True, text=True, timeout=60)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            result = subprocess.run([str(runtime), '-cp', str(work), 'dev.pgrazor.CollectionDialogTest'],
                                    capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertIn('CollectionDialog tests passed', result.stdout)


if __name__ == '__main__':
    unittest.main()
