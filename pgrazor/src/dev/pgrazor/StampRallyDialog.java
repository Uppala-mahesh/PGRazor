package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.database.Cursor;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** "PokéStop Tour" dialog in Automation: imported GPX tours, their progress, and Start/Stop. */
public final class StampRallyDialog {
    private StampRallyDialog() {}
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static void show(Activity activity) {
        if (!alive(activity)) return;
        final StampRallyStore store = StampRallyStore.get(activity);
        Context ui = MapTheme.wrap(activity);
        LinearLayout body = new LinearLayout(ui); body.setOrientation(LinearLayout.VERTICAL);
        int pad = MapTheme.dp(ui, 16); body.setPadding(pad, pad, pad, pad);

        TextView status = new TextView(ui); body.addView(status);
        Button travel = button(body, "");
        CheckBox stampStops = new CheckBox(ui); stampStops.setText("Stamp PokéStops"); body.addView(stampStops);
        CheckBox catchRewards = new CheckBox(ui); catchRewards.setText("Catch reward Pokémon"); body.addView(catchRewards);
        CheckBox spinStops = new CheckBox(ui); spinStops.setText("Spin PokéStops (waits for cooldown)"); body.addView(spinStops);
        final boolean[] refreshing = {false};
        // The rallies sit under a header that folds them away; open or closed is remembered.
        TextView header = new TextView(ui); header.setTextSize(16); header.setPadding(0, pad / 2, 0, pad / 2);
        header.setClickable(true); body.addView(header);
        LinearLayout list = new LinearLayout(ui); list.setOrientation(LinearLayout.VERTICAL); body.addView(list);
        TextView empty = new TextView(ui); empty.setText("No tours yet."); empty.setGravity(Gravity.CENTER);
        Button importButton = button(body, "Import GPX");
        Button importEvent = button(body, "Import Event Map (KML / GeoJSON)");
        Button stop = button(body, "Stop");

        final String[] shown = {null};
        final Runnable[] update = {null};
        update[0] = () -> {
            boolean running = StampRally.running();
            status.setText(running ? StampRally.status() : "Not running");
            travel.setText("Travel: " + (store.walk() ? "Walk" : "Teleport"));
            SettingsUi.enabled(travel, !running);
            refreshing[0] = true;
            stampStops.setChecked(store.stampStops());
            catchRewards.setChecked(store.catchRewards());
            spinStops.setChecked(store.spinStops());
            refreshing[0] = false;
            SettingsUi.enabled(stampStops, !running);
            SettingsUi.enabled(catchRewards, !running && store.stampStops());  // rewards come from stamps
            SettingsUi.enabled(spinStops, !running);
            SettingsUi.enabled(importButton, !running);
            SettingsUi.enabled(importEvent, !running);
            stop.setEnabled(running);
            List<StampRallyData> rallies = store.list();
            boolean open = store.listOpen();
            header.setText((open ? "▾  " : "▸  ") + "Tours (" + rallies.size() + ")");
            list.setVisibility(open ? View.VISIBLE : View.GONE);
            String runningId = StampRally.runningId();
            StringBuilder signature = new StringBuilder(String.valueOf(runningId));
            for (StampRallyData r : rallies) signature.append('|').append(r.id).append(r.name()).append(r.summary());
            if (signature.toString().equals(shown[0])) return;
            shown[0] = signature.toString();
            list.removeAllViews();
            if (rallies.isEmpty()) list.addView(empty);
            for (StampRallyData r : rallies) {
                Button row = button(list, r.name() + "\n" + (r.id.equals(runningId) ? "Running · " : "") + r.summary());
                row.setOnClickListener(v -> options(activity, store, r, update[0]));
            }
            MapTheme.style(list);
        };

        header.setOnClickListener(v -> {
            try { store.setListOpen(!store.listOpen()); } catch (IOException e) { toast(activity, e.getMessage()); }
            update[0].run();
        });
        travel.setOnClickListener(v -> choose(activity, "Travel", new String[]{"Teleport", "Walk"}, i -> {
            try { store.setWalk(i == 1); } catch (IOException e) { toast(activity, e.getMessage()); }
            update[0].run();
        }));
        stampStops.setOnCheckedChangeListener((v, on) -> { if (refreshing[0]) return;
            try { store.setStampStops(on); } catch (IOException e) { toast(activity, e.getMessage()); } update[0].run(); });
        catchRewards.setOnCheckedChangeListener((v, on) -> { if (refreshing[0]) return;
            try { store.setCatchRewards(on); } catch (IOException e) { toast(activity, e.getMessage()); } update[0].run(); });
        spinStops.setOnCheckedChangeListener((v, on) -> { if (refreshing[0]) return;
            try { store.setSpinStops(on); } catch (IOException e) { toast(activity, e.getMessage()); } update[0].run(); });
        // The file picker pauses the game, which closes this dialog; it opens again once the picker returns
        // (once for a multi-file pick, which reports each file separately).
        final AlertDialog[] self = {null};
        importButton.setOnClickListener(v -> {
            final boolean[] reopened = {false};
            final Runnable back = () -> {
                if (reopened[0]) return;
                reopened[0] = true;
                MAIN.post(() -> { if (alive(activity) && (self[0] == null || !self[0].isShowing())) show(activity); });
            };
            GpxDocuments.openMultiple(activity, new GpxDocuments.Callback() {
                public void onPicked(Uri uri) { importGpx(activity, store, uri, update[0]); back.run(); }
                public void onCancelled() { back.run(); }
            });
        });
        // KML/GeoJSON event maps become one tour. The picker pauses the game and closes the dialog,
        // which the preview step reopens when it is done.
        importEvent.setOnClickListener(v -> {
            final boolean[] reopened = {false};
            final Runnable back = () -> {
                if (reopened[0]) return;
                reopened[0] = true;
                MAIN.post(() -> { if (alive(activity) && (self[0] == null || !self[0].isShowing())) show(activity); });
            };
            GpxDocuments.open(activity, new GpxDocuments.Callback() {
                public void onPicked(Uri uri) { importEventMap(activity, store, uri, back); }
                public void onCancelled() { back.run(); }
            });
        });
        stop.setOnClickListener(v -> { StampRally.stop(); update[0].run(); });

        update[0].run();
        ScrollView scroll = new ScrollView(ui); scroll.addView(body);
        AlertDialog dialog = new AlertDialog.Builder(ui).setTitle("PokéStop Tour").setView(scroll)
            .setPositiveButton("Done", null).create();
        self[0] = dialog;
        Runnable refresh = new Runnable() {
            public void run() { if (dialog.isShowing()) { update[0].run(); MAIN.postDelayed(this, 1000); } }
        };
        DialogLifecycle.bind(activity, dialog, () -> MAIN.removeCallbacks(refresh));
        dialog.setOnShowListener(d -> {
            MapTheme.style(body); MapTheme.styleButtons(dialog);
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(MapTheme.surface()));
            MAIN.post(refresh);
        });
        dialog.show();
    }

    private static void options(Activity activity, StampRallyStore store, StampRallyData rally, Runnable update) {
        if (rally.id.equals(StampRally.runningId())) {
            choose(activity, rally.name(), new String[]{"Stop"}, i -> { StampRally.stop(); update.run(); });
            return;
        }
        boolean retry = rally.complete() && rally.count(StampRallyData.MISSED) > 0;
        choose(activity, rally.name(), new String[]{retry ? "Retry missed" : "Start", "Rename", "Reset progress", "Delete"}, i -> {
            switch (i) {
                case 0:
                    try { StampRally.start(activity, rally.id, store.walk()); }
                    catch (IllegalArgumentException | IllegalStateException refused) { toast(activity, refused.getMessage()); }
                    break;
                case 1: rename(activity, store, rally, update); return;
                case 2: confirm(activity, "Reset progress?", rally.name(), "Reset", () -> {
                    try { store.reset(rally.id); } catch (IOException e) { toast(activity, e.getMessage()); }
                    update.run();
                }); return;
                case 3: confirm(activity, "Delete tour?", rally.name(), "Delete", () -> {
                    try { store.delete(rally.id); } catch (IOException e) { toast(activity, e.getMessage()); }
                    update.run();
                }); return;
            }
            update.run();
        });
    }

    private static void rename(Activity activity, StampRallyStore store, StampRallyData rally, Runnable update) {
        Context ui = MapTheme.wrap(activity);
        EditText edit = new EditText(ui); edit.setSingleLine(true); edit.setText(rally.name());
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(StampRallyData.NAME_LIMIT)});
        edit.setSelection(edit.getText().length());
        AlertDialog d = new AlertDialog.Builder(ui).setTitle("Rename").setView(edit)
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create();
        DialogLifecycle.bind(activity, d, null);
        d.setOnShowListener(x -> { MapTheme.style(edit); MapTheme.styleButtons(d);
            d.getWindow().setBackgroundDrawable(new ColorDrawable(MapTheme.surface()));
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w -> {
                try { store.rename(rally.id, edit.getText().toString()); d.dismiss(); update.run(); }
                catch (IllegalArgumentException | IOException e) { edit.setError(e.getMessage()); }
            });
        });
        d.show();
    }

    private static void importGpx(Activity activity, StampRallyStore store, Uri uri, Runnable update) {
        if (!alive(activity)) return;
        new Thread(() -> {
            String result;
            try {
                String name = displayName(activity, uri);
                List<GpxRoute> routes;
                InputStream in = activity.getContentResolver().openInputStream(uri);
                if (in == null) throw new IOException("Could not open the selected file.");
                try { routes = GpxCodec.read(in, name); } finally { in.close(); }
                // Every point of every track, route and waypoint list, without exact repeats.
                Set<String> seen = new LinkedHashSet<>();
                List<double[]> points = new ArrayList<>();
                for (GpxRoute route : routes)
                    for (double[] p : route.points())
                        if (seen.add(p[0] + "," + p[1]) && points.size() < GpxCodec.MAX_POINTS) points.add(p);
                if (points.isEmpty()) throw new IOException("No locations were found in that GPX file.");
                StampRallyData added = store.add(name, points.toArray(new double[0][]));
                result = "Imported " + added.name() + " (" + added.size() + " locations)";
            } catch (IOException | RuntimeException e) {
                result = e.getMessage() == null ? "Could not read that GPX file." : e.getMessage();
            }
            final String message = result;
            MAIN.post(() -> { if (alive(activity)) { toast(activity, message); update.run(); } });
        }, "pgrazor-stamp-import").start();
    }

    private static void importEventMap(Activity activity, StampRallyStore store, Uri uri, Runnable done) {
        if (!alive(activity)) return;
        new Thread(() -> {
            StampRallyImport.Result parsed = null;
            String failure = null;
            try {
                String name = displayName(activity, uri);
                InputStream in = activity.getContentResolver().openInputStream(uri);
                if (in == null) throw new IOException("Could not open the selected file.");
                String text;
                try { text = StampRallyImport.read(in); } finally { in.close(); }
                parsed = StampRallyImport.parse(text, name);
            } catch (IOException | RuntimeException e) {
                failure = e.getMessage() == null || e.getMessage().isEmpty() ? "Could not read that event map." : e.getMessage();
            }
            final StampRallyImport.Result result = parsed;
            final String error = failure;
            MAIN.post(() -> {
                if (!alive(activity)) return;
                if (error != null) { toast(activity, error); done.run(); return; }
                previewEventMap(activity, store, result, done);
            });
        }, "pgrazor-stamp-map-import").start();
    }

    /** Shows what was found before anything is written; Cancel leaves the store untouched. */
    private static void previewEventMap(Activity activity, StampRallyStore store, StampRallyImport.Result result, Runnable done) {
        Context ui = MapTheme.wrap(activity);
        StringBuilder detail = new StringBuilder();
        detail.append(result.size()).append(result.size() == 1 ? " stop" : " stops").append(" found");
        if (result.skipped > 0) detail.append(" (").append(result.skipped).append(" skipped)");
        detail.append(".\n\n");
        int shown = Math.min(5, result.size());
        for (int i = 0; i < shown; i++) {
            StampRallyImport.Stop stop = result.stops.get(i);
            detail.append("• ").append(stop.name).append("  ")
                .append(String.format(Locale.US, "%.5f, %.5f", stop.latitude, stop.longitude)).append('\n');
        }
        if (result.size() > shown) detail.append("…\n");
        detail.append("\nImport as \"").append(result.name).append("\"?");
        AlertDialog d = new AlertDialog.Builder(ui).setTitle("Import Event Map").setMessage(detail.toString())
            .setPositiveButton("Import", null).setNegativeButton("Cancel", null).create();
        final boolean[] importing = {false};
        DialogLifecycle.bind(activity, d, () -> { if (!importing[0]) done.run(); });
        d.setOnShowListener(x -> {
            MapTheme.styleButtons(d);
            d.getWindow().setBackgroundDrawable(new ColorDrawable(MapTheme.surface()));
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w -> {
                importing[0] = true;
                d.dismiss();
                saveEventMap(activity, store, result, done);
            });
        });
        d.show();
    }

    private static void saveEventMap(Activity activity, StampRallyStore store, StampRallyImport.Result result, Runnable done) {
        new Thread(() -> {
            String message;
            try {
                StampRallyData added = store.addImported(result.name, result.points());
                message = added == null
                    ? "That event map is already imported."
                    : "Imported " + added.name() + " (" + added.size() + (added.size() == 1 ? " stop)" : " stops)");
            } catch (IOException | RuntimeException e) {
                message = e.getMessage() == null || e.getMessage().isEmpty() ? "Could not import that event map." : e.getMessage();
            }
            final String text = message;
            MAIN.post(() -> { if (alive(activity)) toast(activity, text); done.run(); });
        }, "pgrazor-stamp-map-save").start();
    }

    private static String displayName(Activity activity, Uri uri) {
        String name = null;
        Cursor cursor = null;
        try {
            cursor = activity.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        } catch (RuntimeException ignored) {
        } finally { if (cursor != null) cursor.close(); }
        if (name == null) name = uri.getLastPathSegment();
        if (name == null) return "Tour";
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        int dot = name.lastIndexOf('.');
        if (dot > 0) name = name.substring(0, dot);
        name = name.replace('_', ' ').trim();
        if (name.length() > StampRallyData.NAME_LIMIT) name = name.substring(0, StampRallyData.NAME_LIMIT).trim();
        return name.isEmpty() ? "Tour" : name;
    }

    private interface Chosen { void pick(int index); }

    private static void choose(Activity a, String title, String[] labels, Chosen chosen) {
        Context ui = MapTheme.wrap(a);
        AlertDialog d = new AlertDialog.Builder(ui).setTitle(title).setNegativeButton("Cancel", null).create();
        ChoiceList.attach(d, labels, chosen::pick);
        DialogLifecycle.bind(a, d, null);
        d.setOnShowListener(x -> { MapTheme.styleButtons(d);
            d.getWindow().setBackgroundDrawable(new ColorDrawable(MapTheme.surface()));
        });
        d.show();
    }

    private static void confirm(Activity a, String title, String detail, String action, Runnable yes) {
        Context ui = MapTheme.wrap(a);
        AlertDialog d = new AlertDialog.Builder(ui).setTitle(title).setMessage(detail)
            .setPositiveButton(action, (x, w) -> yes.run()).setNegativeButton("Cancel", null).create();
        DialogLifecycle.bind(a, d, null);
        d.setOnShowListener(x -> { MapTheme.styleButtons(d);
            d.getWindow().setBackgroundDrawable(new ColorDrawable(MapTheme.surface()));
        });
        d.show();
    }

    private static Button button(LinearLayout parent, String text) {
        Button b = new Button(parent.getContext()); b.setText(text); b.setAllCaps(false); parent.addView(b); return b;
    }

    private static boolean alive(Activity a) { return a != null && !a.isFinishing() && !a.isDestroyed(); }

    private static void toast(Activity activity, String message) {
        Toast.makeText(activity, message == null || message.isEmpty() ? "Could not update PokéStop Tour." : message, Toast.LENGTH_SHORT).show();
    }
}
