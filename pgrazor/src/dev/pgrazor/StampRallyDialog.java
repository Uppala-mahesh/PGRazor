package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.database.Cursor;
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
import java.net.URI;
import android.widget.Toast;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.net.URI;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** "PokéStop Tour" dialog in Automation: imported GPX tours, their progress, and Start/Stop. */
public final class StampRallyDialog {
    private StampRallyDialog() {}
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    public static void show(Activity activity) {
        if (!alive(activity)) return;
        IO.execute(() -> {
            try {
                StampRallyStore store = StampRallyStore.get(activity);
                MAIN.post(() -> { if (alive(activity)) show(activity,store); });
            } catch (IllegalStateException failed) {
                MAIN.post(() -> { if (alive(activity)) toast(activity,"Could not open this profile’s tours."); });
            }
        });
    }

    private static void show(Activity activity,StampRallyStore store) {
        Context ui = Theme.wrap(activity);
        LinearLayout body = new LinearLayout(ui); body.setOrientation(LinearLayout.VERTICAL);
        int pad = Theme.dp(ui, 16); body.setPadding(pad, pad, pad, pad);

        boolean writable = !store.damaged();
        if (!writable) body.addView(SettingsUi.caption(ui,"Some tours could not be read. The saved file is protected. You can still view and export readable stops."));
        Button browse = SettingsUi.button(ui, "Stamp rallies");
        body.addView(browse);
        TextView source = SettingsUi.caption(ui, "Opening offline routes…");
        source.setPadding(0, pad / 3, 0, pad); body.addView(source);
        TextView status = new TextView(ui); body.addView(status);
        Button stop = button(body, "Stop");
        Button travel = button(body, "");
        CheckBox visitOnly = new CheckBox(ui); visitOnly.setText("Visit only"); body.addView(visitOnly);
        CheckBox stampStops = new CheckBox(ui); stampStops.setText("Stamp PokéStops and Gyms"); body.addView(stampStops);
        CheckBox catchRewards = new CheckBox(ui); catchRewards.setText("Catch reward Pokémon"); body.addView(catchRewards);
        CheckBox spinStops = new CheckBox(ui); spinStops.setText("Spin PokéStops (waits for cooldown)"); body.addView(spinStops);
        final boolean[] refreshing = {false};
        // The rallies sit under a header that folds them away; open or closed is remembered.
        TextView header = new TextView(ui); header.setTextSize(16); header.setPadding(0, pad / 2, 0, pad / 2);
        header.setClickable(true); body.addView(header);
        LinearLayout list = new LinearLayout(ui); list.setOrientation(LinearLayout.VERTICAL); body.addView(list);
        TextView empty = new TextView(ui); empty.setText("Choose a rally above to save a tour."); empty.setGravity(Gravity.CENTER);
        Button importButton = button(body, "Import GPX");
        Button discord = button(body, "Import Discord GPX");
        final boolean[] downloading = {false};

        List<StampRallyData> shown = new ArrayList<>();
        final Runnable[] update = {null};
        update[0] = () -> {
            boolean running = StampRally.running();
            status.setVisibility(running ? View.VISIBLE : View.GONE);
            if (running) status.setText(StampRally.status());
            travel.setText("Travel: " + (store.mixed() ? "Walk up to " + StampRallyData.SHORT_LEG_M + " m, otherwise teleport" : store.walk() ? "Walk" : "Teleport"));
            SettingsUi.enabled(travel, writable && !running);
            refreshing[0] = true;
            visitOnly.setChecked(store.visitOnly());
            stampStops.setChecked(store.stampStops());
            catchRewards.setChecked(store.catchRewards());
            spinStops.setChecked(store.spinStops());
            refreshing[0] = false;
            boolean visit = store.visitOnly();  // only goes to each point; the other options don't apply
            SettingsUi.enabled(visitOnly, !running);
            SettingsUi.enabled(stampStops, writable && !running && !visit);
            SettingsUi.enabled(catchRewards, writable && !running && !visit && store.stampStops());  // rewards come from stamps
            SettingsUi.enabled(spinStops, writable && !running && !visit);
            SettingsUi.enabled(importButton, writable && !running);
            SettingsUi.enabled(browse, writable && !running);
            stop.setEnabled(running);
            stop.setVisibility(running ? View.VISIBLE : View.GONE);
            SettingsUi.enabled(discord, writable && !running && !downloading[0]);
            List<StampRallyData> rallies = store.list();
            boolean open = !writable || store.listOpen();
            header.setText((open ? "▾  " : "▸  ") + "Tours (" + rallies.size() + ")");
            list.setVisibility(open ? View.VISIBLE : View.GONE);
            String runningId = StampRally.runningId();
            // Progress changes frequently. Rebuild buttons only if the tours or their order changed.
            boolean rebuild = list.getChildCount() == 0 || !shown.equals(rallies);
            if (rebuild) {
                shown.clear();
                shown.addAll(rallies);
                list.removeAllViews();
                if (rallies.isEmpty()) list.addView(empty);
            }
            for (int i = 0; i < rallies.size(); i++) {
                StampRallyData r = rallies.get(i);
                String text = r.name() + "\n" + (r.id.equals(runningId) ? "Running · " : "") + r.summary(visit);
                if (rebuild) {
                    button(list, text).setOnClickListener(v -> options(activity, store, r, update[0]));
                } else {
                    Button row = (Button) list.getChildAt(i);
                    if (!text.contentEquals(row.getText())) row.setText(text);
                }
            }
            if (rebuild) Theme.style(list);
        };

        header.setOnClickListener(v -> {
            if (!writable) return;
            try { store.setListOpen(!store.listOpen()); } catch (IOException e) { toast(activity, e.getMessage()); }
            update[0].run();
        });
        travel.setOnClickListener(v -> choose(activity, "Travel", new String[]{"Teleport", "Walk", "Walk up to " + StampRallyData.SHORT_LEG_M + " m, otherwise teleport"}, i -> {
            try { store.setTravel(i == 1, i == 2); } catch (IOException e) { toast(activity, e.getMessage()); }
            update[0].run();
        }));
        visitOnly.setOnCheckedChangeListener((v, on) -> { if (refreshing[0]) return;
            try { store.setVisitOnly(on); } catch (IOException e) { toast(activity, e.getMessage()); } update[0].run(); });
        stampStops.setOnCheckedChangeListener((v, on) -> { if (refreshing[0]) return;
            try { store.setStampStops(on); } catch (IOException e) { toast(activity, e.getMessage()); } update[0].run(); });
        catchRewards.setOnCheckedChangeListener((v, on) -> { if (refreshing[0]) return;
            try { store.setCatchRewards(on); } catch (IOException e) { toast(activity, e.getMessage()); } update[0].run(); });
        spinStops.setOnCheckedChangeListener((v, on) -> { if (refreshing[0]) return;
            try { store.setSpinStops(on); } catch (IOException e) { toast(activity, e.getMessage()); } update[0].run(); });
        // The file picker pauses the game, which closes this dialog; it opens again once the picker returns
        // (once for a multi-file pick, which reports each file separately).
        final AlertDialog[] self = {null};
        browse.setOnClickListener(v -> RallyBrowser.show(activity, false, route -> IO.execute(() -> {
            try {
                StampRallyData picked = store.useRoute(TourStops.combine(route.name,java.util.Collections.singletonList(route)));
                MAIN.post(() -> {
                    if (!alive(activity) || !self[0].isShowing()) return;
                    update[0].run();
                    options(activity, store, picked, update[0]);
                });
            } catch (IOException | RuntimeException failed) {
                MAIN.post(() -> { if (alive(activity)) toast(activity, failed.getMessage()); });
            }
        })));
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
        discord.setOnClickListener(v -> discordLink(activity, link -> {
            downloading[0] = true;
            update[0].run();
            String name = tourName(link.getPath());
            importGpx(activity, store, () -> name, title -> DiscordGpx.read(link, title), () -> {
                downloading[0] = false;
                update[0].run();
            });
        }));
        stop.setOnClickListener(v -> { StampRally.stop(); update[0].run(); });

        update[0].run();
        ScrollView scroll = new ScrollView(ui); scroll.addView(body);
        AlertDialog dialog = Theme.builder(ui).setTitle("PokéStop Tour").setView(scroll)
            .setPositiveButton("Done", null).create();
        self[0] = dialog;
        Runnable refresh = new Runnable() {
            public void run() { if (dialog.isShowing()) { update[0].run(); MAIN.postDelayed(this, 1000); } }
        };
        Runnable unsubscribe = RallyLibrary.watch(activity, edition -> source.setText(edition.label()));
        DialogLifecycle.bind(activity, dialog, () -> { MAIN.removeCallbacks(refresh); unsubscribe.run(); });
        dialog.setOnShowListener(d -> {
            Theme.style(body); Theme.chrome(dialog);
            Theme.card(dialog);
            MAIN.post(refresh);
        });
        dialog.show();
    }

    private static void options(Activity activity, StampRallyStore store, StampRallyData rally, Runnable update) {
        if (store.damaged()) { TourProgressDialog.show(activity,rally); return; }
        if (rally.id.equals(StampRally.runningId())) {
            choose(activity,rally.name(),new String[]{"View progress","Stop"},i -> {
                if (i == 0) TourProgressDialog.show(activity,rally);
                else { StampRally.stop(); update.run(); }
            });
            return;
        }
        if (StampRally.savingVisit()) { toast(activity, "Finishing the last visit. Try again in a moment."); return; }
        boolean visit = store.visitOnly();
        boolean finished = rally.complete(), retry = !visit && finished && rally.count(StampRallyData.MISSED) > 0;
        boolean canStart = !StampRally.running() && (visit || !finished || retry);
        String action = retry ? "Retry missed" : visit ? (rally.resumable() ? "Resume remaining visits"
            : rally.visitOnlyCount() > 0 ? "Restart all visits" : "Start") : rally.visited() > 0 ? "Resume" : "Start";
        String reset = visit ? "Reset visit count" : "Reset progress";
        String[] labels = canStart ? new String[]{"View progress",action,"Rename",reset,"Delete"}
            : new String[]{"View progress","Rename",reset,"Delete"};
        choose(activity,rally.name(),labels,i -> {
            if (i == 0) { TourProgressDialog.show(activity,rally); return; }
            switch (canStart ? i-1 : i) {
                case 0:
                    try { StampRally.start(activity, rally.id, store.walk()); }
                    catch (IllegalArgumentException | IllegalStateException refused) { toast(activity, refused.getMessage()); }
                    break;
                case 1: rename(activity, store, rally, update); return;
                case 2: confirm(activity, reset + "?", rally.name(), "Reset", () -> {
                    try { store.reset(rally.id, visit); } catch (IOException e) { toast(activity, e.getMessage()); }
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
        Context ui = Theme.wrap(activity);
        EditText edit = new EditText(ui); edit.setSingleLine(true); edit.setText(rally.name());
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(StampRallyData.NAME_LIMIT)});
        edit.setSelection(edit.getText().length());
        AlertDialog d = Theme.builder(ui).setTitle("Rename").setView(edit)
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create();
        DialogLifecycle.bind(activity, d, null);
        d.setOnShowListener(x -> { Theme.style(edit); Theme.chrome(d);
            Theme.card(d);
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w -> {
                try { store.rename(rally.id, edit.getText().toString()); d.dismiss(); update.run(); }
                catch (IllegalArgumentException | IOException e) { edit.setError(e.getMessage()); }
            });
        });
        d.show();
    }

    private interface LinkChosen { void importLink(URI link); }
    private static void discordLink(Activity activity, LinkChosen chosen) {
        Context ui = MapTheme.wrap(activity);
        EditText edit = new EditText(ui);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        edit.setSingleLine(true);
        edit.setHint("Paste GPX attachment link");
        AlertDialog dialog = new AlertDialog.Builder(ui).setTitle("Import Discord GPX")
            .setView(edit).setNegativeButton("Cancel", null).setPositiveButton("Import", null).create();
        DialogLifecycle.bind(activity, dialog, null);
        dialog.setOnShowListener(x -> {
            MapTheme.style(edit); MapTheme.styleButtons(dialog);
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(MapTheme.surface()));
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                try {
                    URI link = DiscordGpx.attachment(edit.getText().toString());
                    dialog.dismiss();
                    chosen.importLink(link);
                } catch (IOException e) { edit.setError(e.getMessage()); }
            });
        });
        dialog.show();
    }

    private interface TourReader { List<GpxRoute> read(String name) throws IOException; }
    private static void importGpx(Activity activity, StampRallyStore store, Uri uri, Runnable update) {
        importGpx(activity, store, () -> displayName(activity, uri), name -> {
            try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Could not open the selected file.");
                return GpxCodec.read(in, name);
            }
        }, update);
    }

    private interface TourName { String get(); }
    private static void importGpx(Activity activity, StampRallyStore store, TourName sourceName, TourReader reader, Runnable update) {
        if (!alive(activity)) return;
        IO.execute(() -> {
            String result;
            try {
                String name = sourceName.get();
                List<GpxRoute> routes = reader.read(name);
                StampRallyData added = store.useRoute(TourStops.combine(name,routes));
                result = added.name() + " · " + added.summary();
            } catch (IOException | RuntimeException e) {
                result = e.getMessage() == null ? "Could not read that GPX file." : e.getMessage();
            }
            final String message = result;
            MAIN.post(() -> { if (alive(activity)) { toast(activity, message); update.run(); } });
        });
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
        return tourName(name);
    }

    private static String tourName(String name) {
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
        Context ui = Theme.wrap(a);
        AlertDialog d = Theme.builder(ui).setTitle(title).setNegativeButton("Cancel", null).create();
        ChoiceList.attach(d, labels, chosen::pick);
        DialogLifecycle.bind(a, d, null);
        d.setOnShowListener(x -> { Theme.chrome(d);
            Theme.card(d);
        });
        d.show();
    }

    private static void confirm(Activity a, String title, String detail, String action, Runnable yes) {
        Context ui = Theme.wrap(a);
        AlertDialog d = Theme.builder(ui).setTitle(title).setMessage(detail)
            .setPositiveButton(action, (x, w) -> yes.run()).setNegativeButton("Cancel", null).create();
        DialogLifecycle.bind(a, d, null);
        d.setOnShowListener(x -> { Theme.chrome(d);
            Theme.card(d);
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
