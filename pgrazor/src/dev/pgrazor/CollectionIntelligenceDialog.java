package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Collection Intelligence: overview, search, saved goals, Platinum Medal Hunter, Showcase
 * Intelligence and read-only Smart Storage Analysis. Medal runs require explicit confirmation.
 */
final class CollectionIntelligenceDialog {
    private static final int TAB_OVERVIEW = 0, TAB_SPECIES = 1, TAB_GOALS = 2, TAB_MEDALS = 3,
        TAB_SHOWCASES = 4, TAB_STORAGE = 5;
    private static final String[] TAB_LABELS = {"Overview", "Species", "Goals", "Medals", "Showcases", "Storage"};

    private final Activity activity;
    private final Context ui;
    private final String profile = AccountProfiles.currentId();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<AlertDialog> children = new ArrayList<>();
    private final LinearLayout root, tabRow, page;
    private final TextView header;
    private final ScrollView scroll;
    private AlertDialog dialog;
    private final Button[] tabs = new Button[TAB_LABELS.length];
    private int tab = TAB_OVERVIEW;
    private String speciesQuery = "";
    private String showcaseQuery = "";
    private static final long SHOWCASE_FRESH_MS = 120000, SHOWCASE_RETRY_MS = 60000, EXPORT_RETRY_MS = 10000;
    private long nextShowcaseRead;
    private boolean savingGoals;
    private CollectionGoals.Type pendingGoalType;
    private String pendingGoalTargets = "";
    private CollectionData data;
    private boolean lastStale;
    private boolean rendered;
    private CollectionData renderedData;
    private boolean renderedStale, renderedCandy;
    private long renderedStats = Long.MIN_VALUE;
    private MedalCatalog catalog;
    private String catalogProblem = "";

    static void showShowcases(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (SmartHunt.huntingShowcases()) { HuntDialog.show(activity); return; }
        CollectionIntelligenceDialog panel = new CollectionIntelligenceDialog(activity);
        panel.tab = TAB_SHOWCASES;
        panel.open();
    }

    static void showMedals(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        CollectionIntelligenceDialog panel = new CollectionIntelligenceDialog(activity);
        panel.tab = TAB_MEDALS;
        panel.open();
    }

    static void show(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        new CollectionIntelligenceDialog(activity).open();
    }

    private CollectionIntelligenceDialog(Activity activity) {
        this.activity = activity;
        this.ui = Theme.wrap(activity);
        root = new LinearLayout(ui);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(8), dp(16), dp(6));
        header = SettingsUi.caption(ui, "");
        header.setPadding(0, dp(4), 0, dp(8));
        root.addView(header);

        HorizontalScrollView tabScroll = new HorizontalScrollView(ui);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabRow = new LinearLayout(ui);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            Button b = button(TAB_LABELS[i]);
            b.setMinWidth(dp(78));
            b.setOnClickListener(v -> selectTab(index));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) lp.setMarginStart(dp(4));
            tabRow.addView(b, lp);
            tabs[i] = b;
        }
        tabScroll.addView(tabRow);
        root.addView(tabScroll);

        scroll = new ScrollView(ui);
        page = new LinearLayout(ui);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, dp(8), 0, dp(16));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        dialog = new AlertDialog.Builder(ui).setTitle("Collection intelligence").setView(root)
            .setNegativeButton("Close", null).create();
        DialogLifecycle.bind(activity, dialog, () -> {
            handler.removeCallbacksAndMessages(null);
            dismissChildren();
        });
        dialog.setOnShowListener(d -> {
            Theme.fullScreen(dialog);
            MapTheme.style(root);
            MapTheme.styleButtons(dialog);
            for (Button b : tabs) if (b != null) MapTheme.style(b);
            updateTabs();
            renderTab();
            refresh();
        });
    }

    private void open() {
        dialog.show();
    }

    private boolean sameProfile() {
        return Objects.equals(profile, AccountProfiles.currentId());
    }

    private void selectTab(int index) {
        if (tab == index) return;
        tab = index;
        updateTabs();
        scroll.scrollTo(0, 0);
        renderTab();
    }

    private void updateTabs() {
        for (int i = 0; i < tabs.length; i++) Theme.selected(tabs[i], i == tab);
    }

    private void refreshStorageTabs(CollectionData snapshot) {
        if ((tab != TAB_SHOWCASES && tab != TAB_STORAGE) || profile == null || profile.isEmpty() || !children.isEmpty()
                || !root.hasWindowFocus() || !Control.nearbyLive() || Control.catchScreenVisible()
                || SmartHunt.running() || MultiAccount.running()) return;
        long elapsed = SystemClock.elapsedRealtime();
        if (elapsed < nextShowcaseRead) return;
        if (snapshot != null && !snapshot.stale) {
            long age = System.currentTimeMillis() - snapshot.capturedAt;
            if (age >= 0 && age < SHOWCASE_FRESH_MS) return;
        }
        if (!sameProfile()) return;
        nextShowcaseRead = elapsed + (PokemonDumpSettings.ensureScan(activity) ? SHOWCASE_RETRY_MS : EXPORT_RETRY_MS);
    }

    private void refresh() {
        handler.removeCallbacksAndMessages(null);
        if (dialog == null || !dialog.isShowing()) return;
        if (activity.isFinishing() || activity.isDestroyed() || !sameProfile()) { dialog.dismiss(); return; }
        CollectionData now = PokemonDumpSettings.collection();
        refreshStorageTabs(now);
        boolean stale = PokemonDumpSettings.snapshotStale();
        long stats = SessionStats.version();
        data = now;
        lastStale = stale;
        updateHeader();
        // Session stats update about once a minute; only the medal progress tab displays them.
        // Re-rendering other tabs would close or clear an open search field unnecessarily.
        boolean statsChanged = renderedStats != stats && tab == TAB_MEDALS;
        boolean candy = tab == TAB_STORAGE && now != null && currentCandy();
        boolean candyChanged = renderedCandy != candy;
        renderedCandy = candy;
        if (!rendered || renderedData != now || renderedStale != stale && tab != TAB_SHOWCASES || statsChanged || candyChanged) renderTab();
        handler.postDelayed(this::refresh, 1000);
    }

    private void updateHeader() {
        String status = PokemonDumpSettings.scanStatus();
        String text;
        if (data == null) {
            text = status.isEmpty() ? "Storage hasn't been read this session." : status;
        } else {
            long now = System.currentTimeMillis();
            String age = Hunt.snapshotAge(data.capturedAt, now);
            text = (lastStale ? "Previous snapshot captured " : "Snapshot captured ") + age + "."
                + (lastStale && tab != TAB_SHOWCASES ? " Read storage again to confirm current progress." : "")
                + "\n" + data.total() + " stored · " + data.speciesCount() + " species · "
                + data.shinyCount() + " shiny · " + data.incompleteCount() + " with missing fields"
                + (status.isEmpty() ? "" : "\n" + status);
        }
        if (!text.contentEquals(header.getText())) header.setText(text);
        header.setTextColor(lastStale && data != null ? MapTheme.accent() : MapTheme.muted());
    }

    private void renderTab() {
        page.removeAllViews();
        rendered = true;
        renderedData = data;
        renderedStale = lastStale;
        renderedStats = SessionStats.version();
        switch (tab) {
            case TAB_SPECIES: renderSpecies(); break;
            case TAB_GOALS: renderGoals(); break;
            case TAB_MEDALS: renderMedals(); break;
            case TAB_SHOWCASES: renderShowcases(); break;
            case TAB_STORAGE: renderStorage(); break;
            default: renderOverview(); break;
        }
        MapTheme.style(page);
        if (page.getChildCount() > 0) {
            Theme.style(page);
        }
    }

    // ------------------------------------------------------------------ shared UI helpers

    private void noData(String what) {
        addTitle(what);
        addBody("No storage snapshot is loaded for this account yet.");
        addButton("Read storage", this::readStorage);
        addNote("Return to the game map first. Reading storage only builds a local snapshot; it exports no files and transfers nothing.");
    }

    private void readStorage() {
        if (!sameProfile()) { dialog.dismiss(); return; }
        PokemonDumpSettings.scan(activity);
        updateHeader();
    }

    private void addTitle(String text) {
        TextView v = SettingsUi.sectionLabel(ui, text);
        v.setPadding(0, dp(14), 0, dp(4));
        page.addView(v, -1, -2);
    }

    private void addBody(String text) {
        TextView v = SettingsUi.text(ui, text, 15, MapTheme.ink());
        v.setLineSpacing(0, 1.15f);
        v.setPadding(0, dp(4), 0, dp(4));
        v.setTextIsSelectable(true);
        page.addView(v, -1, -2);
    }

    private void addCaption(String text) {
        TextView v = SettingsUi.caption(ui, text);
        v.setPadding(0, dp(3), 0, dp(5));
        page.addView(v, -1, -2);
    }

    private void addNote(String text) {
        TextView v = SettingsUi.caption(ui, text);
        v.setTextColor(MapTheme.accent());
        v.setPadding(0, dp(6), 0, dp(6));
        page.addView(v, -1, -2);
    }

    private Button addButton(String label, Runnable action) {
        Button b = button(label);
        b.setOnClickListener(v -> action.run());
        page.addView(b, -1, -2);
        return b;
    }

    private Button button(String label) {
        Button b = new Button(ui);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setMinHeight(dp(48));
        b.setPadding(dp(8), 0, dp(8), 0);
        return b;
    }

    private TextView clickable(String text, Runnable action) {
        TextView row = SettingsUi.text(ui, text, 15, MapTheme.ink());
        row.setLineSpacing(0, 1.12f);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setMinHeight(dp(48));
        row.setBackground(SettingsUi.rowBackground(ui));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        page.addView(row, lp);
        return row;
    }

    private void addCard(String title, String body, List<Button> actions) {
        LinearLayout card = new LinearLayout(ui);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(SettingsUi.cardBackground(ui));
        card.setPadding(dp(14), dp(10), dp(14), dp(10));
        TextView titleView = SettingsUi.text(ui, title, 15, MapTheme.ink());
        titleView.setTypeface(Theme.medium());
        card.addView(titleView, -1, -2);
        if (body != null && !body.isEmpty()) {
            TextView bodyView = SettingsUi.caption(ui, body);
            bodyView.setPadding(0, dp(4), 0, dp(4));
            card.addView(bodyView, -1, -2);
        }
        if (actions != null && !actions.isEmpty()) {
            LinearLayout row = new LinearLayout(ui);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < actions.size(); i++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                if (i > 0) lp.setMarginStart(dp(6));
                row.addView(actions.get(i), lp);
            }
            card.addView(row, -1, -2);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(5);
        lp.bottomMargin = dp(5);
        page.addView(card, lp);
    }

    private EditText searchField(String hint, String value) {
        EditText field = new EditText(ui);
        field.setHint(hint);
        field.setSingleLine(true);
        field.setTextSize(15);
        field.setTextColor(MapTheme.ink());
        field.setHintTextColor(MapTheme.muted());
        field.setBackground(SettingsUi.fieldBackground(ui));
        field.setPadding(dp(12), 0, dp(12), 0);
        field.setText(value == null ? "" : value);
        field.setSelection(field.getText().length());
        return field;
    }

    private boolean currentCandy() {
        long age = System.currentTimeMillis() - data.capturedAt;
        return !lastStale && !data.stale && age >= 0 && age < SHOWCASE_FRESH_MS;
    }

    private String entryDescription(int index) {
        String text = data.describeEntry(index);
        PokemonDump.Evolution offer = data.entries.get(index).evolution;
        if (offer == null) return text;
        if (!currentCandy()) return text + "\nRead storage again to check evolution Candy.";
        return text + "\nEvolution " + offer.line(data.name(offer.target)) + "\nCheck other requirements in game.";
    }

    private void openEntry(int index) {
        if (data == null || index < 0 || index >= data.total()) return;
        PokemonDump.Entry e = data.entries.get(index);
        showMessage(data.name(e.dex) + " #" + e.dex + " · entry #" + (index + 1), entryDescription(index));
    }

    private void showMessage(String title, String message) {
        AlertDialog d = new AlertDialog.Builder(ui).setTitle(title).setMessage(message)
            .setPositiveButton("Close", null).create();
        trackChild(d);
        d.show();
        MapTheme.styleButtons(d);
    }

    private void trackChild(AlertDialog d) {
        if (d == null) return;
        if (!children.contains(d)) children.add(d);
        d.setOnDismissListener(v -> children.remove(d));
    }

    private void dismissChildren() {
        for (AlertDialog d : new ArrayList<>(children)) {
            try { if (d.isShowing()) d.dismiss(); } catch (RuntimeException ignored) {}
        }
        children.clear();
    }

    // ------------------------------------------------------------------ overview

    private void renderOverview() {
        if (data == null) { noData("Collection overview"); return; }
        addTitle("Collection health");
        if (data.isEmpty()) addBody("The verified storage snapshot is empty (no Pokémon rows).");
        else addBody(data.healthLine());
        addCaption(data.traitsLine());
        if (lastStale) addNote("This is a previous snapshot. Read storage again to confirm current counts and goals.");
        addButton("Read storage", this::readStorage);

        List<CollectionGoals.Goal> goals = CollectionStore.goals(activity);
        addTitle("Saved goals");
        addBody(goals==null ? "Could not read saved goals. Try again from the Goals tab." : goals.isEmpty() ? "No saved goals yet. Open the Goals tab to add one."
            : goals.size() + " saved goal" + (goals.size() == 1 ? "" : "s") + ". Progress uses the latest storage snapshot only.");
        if (goals!=null&&!goals.isEmpty()) addButton("Open goals", () -> selectTab(TAB_GOALS));

        addTitle("Highlights");
        List<Integer> best = data.bestIvIndices();
        addCaption("Best-IV specimen for " + best.size() + " species in storage. Tap an entry to identify it.");
        int shown = 0;
        for (int i : best) {
            if (shown++ >= 8) break;
            clickable(data.shortLine(i), () -> openEntry(i));
        }
        if (best.size() > 8) addCaption("Showing first 8 of " + best.size() + " species. Open Storage for more analysis.");

        addTitle("What this covers");
        addBody("Collection totals and search use the verified storage snapshot. Eggs are excluded. "
            + "Species counts include only fields the game reported for each row; missing fields stay unknown. "
            + "Medal hunts can spend items after you confirm. Viewing your storage never spends items.");
        addNote("Privacy: this analysis stays on this device for the active account profile. Nothing is uploaded or exported.");
    }

    // ------------------------------------------------------------------ species search

    private void renderSpecies() {
        if (data == null) { noData("Species search"); return; }
        final EditText search = searchField("Search species, nickname, #dex or #entry", speciesQuery);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.topMargin = dp(4);
        page.addView(search, lp);
        final LinearLayout results = new LinearLayout(ui);
        results.setOrientation(LinearLayout.VERTICAL);
        page.addView(results, -1, -2);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                speciesQuery = s == null ? "" : s.toString();
                renderSpeciesResults(results);
            }
        });
        renderSpeciesResults(results);
    }

    private void renderSpeciesResults(LinearLayout results) {
        results.removeAllViews();
        if (data == null) return;
        String q = speciesQuery == null ? "" : speciesQuery.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            List<CollectionData.Species> species = data.species();
            if (species.isEmpty()) {
                addResultLine(results, "No species in this snapshot.", null);
                return;
            }
            int limit = Math.min(species.size(), 150);
            addResultLine(results, species.size() + " species in storage" + (species.size() > limit ? " · showing first " + limit : "") + " · tap for entries", null);
            for (int i = 0; i < limit; i++) {
                CollectionData.Species s = species.get(i);
                final int dex = s.dex;
                addResultLine(results, speciesLine(s), () -> openSpecies(dex));
            }
            return;
        }
        List<Integer> hits = data.filterEntryIndices(q, false, false, false);
        int limit = Math.min(hits.size(), 120);
        addResultLine(results, hits.isEmpty() ? "No matching species, nickname or entries." : hits.size() + " matching entries" + (hits.size() > limit ? " · showing first " + limit : ""), null);
        for (int i = 0; i < limit; i++) {
            final int index = hits.get(i);
            addResultLine(results, data.shortLine(index), () -> openEntry(index));
        }
    }

    private String speciesLine(CollectionData.Species s) {
        StringBuilder b = new StringBuilder();
        b.append(s.name).append("  #").append(s.dex).append("  x").append(s.count)
            .append("\nBest IV ").append(s.bestIv).append("/45 · CP ").append(s.bestCp);
        if (s.shinyCount > 0) b.append(" · ").append(s.shinyCount).append(" shiny");
        if (s.perfectCount > 0) b.append(" · ").append(s.perfectCount).append(" perfect");
        if (s.xxlCount > 0) b.append(" · ").append(s.xxlCount).append(" XXL");
        if (s.xxsCount > 0) b.append(" · ").append(s.xxsCount).append(" XXS");
        if (s.costumeCount > 0) b.append(" · ").append(s.costumeCount).append(" costume");
        if (s.backgroundCount > 0) b.append(" · ").append(s.backgroundCount).append(" background");
        return b.toString();
    }

    private void addResultLine(LinearLayout parent, String text, Runnable action) {
        TextView row = SettingsUi.text(ui, text, 15, MapTheme.ink());
        row.setLineSpacing(0, 1.12f);
        row.setPadding(dp(8), dp(10), dp(8), dp(10));
        row.setMinHeight(dp(48));
        if (action != null) {
            row.setBackground(SettingsUi.rowBackground(ui));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> action.run());
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(3);
        lp.bottomMargin = dp(3);
        parent.addView(row, lp);
    }

    private void openSpecies(int dex) {
        if (data == null) return;
        List<Integer> entries = data.entriesForSpecies(dex);
        StringBuilder b = new StringBuilder();
        int limit = Math.min(entries.size(), 60);
        for (int i = 0; i < limit; i++) {
            if (i > 0) b.append("\n\n");
            b.append(entryDescription(entries.get(i)));
        }
        if (entries.size() > limit) b.append("\n\nShowing first ").append(limit).append(" of ").append(entries.size()).append(" entries.");
        showMessage(data.name(dex) + " #" + dex, b.toString());
    }

    // ------------------------------------------------------------------ saved goals

    private void huntAll(String title, int kind) {
        Hunt.Objectives list = new Hunt.Objectives();
        for (int dex = 1; dex <= PogoFeedFilters.MAX_SPECIES_ID; dex++) list.add(dex, kind);
        reviewObjectives(title, list);
    }

    private Hunt.Objectives mergeGoals(List<CollectionGoals.Goal> goals) {
        Hunt.Objectives list = new Hunt.Objectives();
        for (CollectionGoals.Goal g : goals) {
            int kind;
            switch (g.type) {
                case KANTO_SHINY: kind = Hunt.Objectives.SPARKLE; break;
                case MISSING_SHUNDOS: kind = Hunt.Objectives.SHUNDO; break;
                case REGIONAL_FORMS: kind = Hunt.Objectives.ALTERNATE; break;
                case SELECTED_SPECIES: kind = Hunt.Objectives.SPECIES; break;
                default: continue;
            }
            for (int dex : g.targets) if (dex <= PogoFeedFilters.MAX_SPECIES_ID) list.add(dex, kind);
        }
        return list;
    }

    private void reviewObjectives(String title, Hunt.Objectives list) {
        if (!sameProfile() || !dialog.isShowing() || list.targets.isEmpty()) return;
        AlertDialog review = new AlertDialog.Builder(ui).setTitle(title)
            .setMessage(list.targets.cardinality() + " species · " + list.total + " goals · " + list.overlap + " duplicate targets merged. "
                + "Hunt missing matches in current storage. A single catch can satisfy several goals. "
                + (list.needsForms() ? "Only named alternate forms verified on the map count. " : "")
                + "Looks up worldwide PoGoCoordinates reports and teleports automatically. Uses balls and possibly berries. "
                + "Unreleased or unavailable targets can keep the hunt running. Stop in Automation → Collection hunts.")
            .setNegativeButton("Cancel", null).setPositiveButton("Start hunt", null).create();
        trackChild(review);
        review.show();
        MapTheme.styleButtons(review);
        review.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!canStartFeed()) return;
            HuntGoal plan = new HuntGoal(SystemClock.elapsedRealtime(), 0, 0, 0, 0, 0);
            plan.medal(title, list.targets, 0);
            plan.objectives = list;
            if (SmartHunt.startObjectives(plan)) dialog.dismiss();
            else toast("Could not start collection hunt");
        });
    }

    static void showGoals(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (SmartHunt.huntingObjectives()) { HuntDialog.show(activity); return; }
        CollectionIntelligenceDialog panel = new CollectionIntelligenceDialog(activity);
        panel.tab = TAB_GOALS;
        panel.open();
    }

    private void renderGoals() {
        addTitle("Collection hunts");
        addCaption("Search the feed across species 1–" + PogoFeedFilters.MAX_SPECIES_ID + ". Each run checks storage before travel and after catches.");
        addButton("Missing shinies", () -> huntAll("Missing shinies", Hunt.Objectives.SPARKLE));
        addButton("Missing Shundos", () -> huntAll("Missing Shundos", Hunt.Objectives.SHUNDO));
        addButton("One new alternate form per species", () -> huntAll("New forms", Hunt.Objectives.NEW_FORM));
        addTitle("Saved goals");
        addBody("Goals are saved for this account profile and recalculated after each verified storage read. "
            + "Targets stay fixed when a goal is saved; progress reflects the latest snapshot.");
        List<CollectionGoals.Goal> goals = CollectionStore.goals(activity);
        if(goals==null){addNote("Could not read saved goals. Check storage and try again.");addButton("Retry",this::renderTab);return;}
        if (goals.isEmpty()) addCaption("No saved goals yet.");
        else {
            long now = System.currentTimeMillis();
            Hunt.Objectives combined = mergeGoals(goals);
            if (!combined.targets.isEmpty()) {
                addButton("Hunt saved goals together", () -> reviewObjectives("Saved collection goals", combined));
                addCaption("Includes species, shiny, Shundo and alternate form goals within feed coverage. XXL and costume goals stay separate.");
            }
            int limit = Math.min(goals.size(), 60);
            for (int i = 0; i < limit; i++) {
                final CollectionGoals.Goal goal = goals.get(i);
                CollectionGoals.Progress p = CollectionGoals.evaluate(goal, data, now);
                final int miss = p.missing.size();
                String body = p.line + "\n" + p.note
                    + (miss > 0 && goal.type != CollectionGoals.Type.KANTO_SHINY ? "\nMissing: " + previewNames(p.missing) : "");
                Button open = button("Smart Hunt");
                open.setOnClickListener(v -> reviewGoal(goal));
                Button delete = button("Delete");
                delete.setOnClickListener(v -> confirmDelete(goal));
                List<Button> actions = new ArrayList<>();
                int rules = CollectionGoals.feedRules(goal.type);
                if (rules != 0) {
                    Button direct = button("Auto hunt");
                    direct.setOnClickListener(v -> reviewDirectGoal(goal.type.label, goal.targets, rules, false));
                    actions.add(direct);
                    open.setText("Customize");
                }
                if (goal.type == CollectionGoals.Type.REGIONAL_FORMS) {
                    Button direct = button("Auto hunt");
                    direct.setOnClickListener(v -> {
                        Hunt.Objectives forms = mergeGoals(java.util.Collections.singletonList(goal));
                        if (forms.targets.isEmpty()) toast("No targets within feed coverage.");
                        else reviewObjectives(goal.type.label, forms);
                    });
                    actions.add(direct);
                } else actions.add(open);
                actions.add(delete);
                addCard(goal.type.label + " · " + goal.targets.size() + " target species", body, actions);
            }
            if (goals.size() > limit) addCaption("Showing first " + limit + " of " + goals.size() + " goals.");
        }

        addTitle("Add a goal");
        if (data != null && lastStale) addNote("The snapshot is previous. Progress is shown as previous; read storage again before relying on it.");
        Button typeButton = button(pendingGoalType == null ? "Choose goal type" : "Type: " + pendingGoalType.label);
        typeButton.setOnClickListener(v -> chooseGoalType());
        page.addView(typeButton, -1, -2);
        addCaption(pendingGoalType == null ? "Kanto Shiny, Missing Shundos, regional/alternate forms, XXL species, costume variants or selected species."
            : pendingGoalType.description);
        if (pendingGoalType != null && needsTargets(pendingGoalType)) {
            Button pick = button(pendingGoalTargets.isEmpty() ? "Choose target species"
                : "Target species: " + CollectionGoals.parseIds(pendingGoalTargets).size() + " selected");
            pick.setOnClickListener(v -> pickGoalTargets(pick));
            page.addView(pick, -1, -2);
        }
        Button save = button("Save goal");
        save.setOnClickListener(v -> saveGoal());
        page.addView(save, -1, -2);
        addNote("Goals never change Smart Hunt until you review the prefilled dialog and confirm there. No goal touches transfer tools.");
    }

    private boolean needsTargets(CollectionGoals.Type type) {
        return type == CollectionGoals.Type.REGIONAL_FORMS || type == CollectionGoals.Type.XXL_SPECIES
            || type == CollectionGoals.Type.COSTUME_VARIANTS || type == CollectionGoals.Type.SELECTED_SPECIES;
    }

    private void chooseGoalType() {
        CollectionGoals.Type[] types = CollectionGoals.Type.values();
        String[] labels = new String[types.length];
        for (int i = 0; i < types.length; i++) labels[i] = types[i].label;
        AlertDialog d = new AlertDialog.Builder(ui).setTitle("Goal type").setItems(labels, (dialog, which) -> {
            pendingGoalType = types[which];
            pendingGoalTargets = "";
            renderTab();
        }).setNegativeButton("Cancel", null).create();
        trackChild(d);
        d.show();
    }

    private void pickGoalTargets(Button pick) {
        PokemonSpeciesDialog.show(activity, "Goal target species", "species", CollectionGoals.MAX_TARGETS,
            () -> pendingGoalTargets, value -> pendingGoalTargets = value,
            () -> { if (dialog.isShowing()) renderTab(); }, "All species", d -> {
                trackChild(d);
            });
    }

    private void saveGoal() {
        if (!sameProfile()) { dialog.dismiss(); return; }
        if (pendingGoalType == null) { toast("Choose a goal type first."); return; }
        if (data != null && data.stale && pendingGoalType == CollectionGoals.Type.MISSING_SHUNDOS) {
            toast("Read storage again before saving a missing-shundos goal.");
            return;
        }
        long now = System.currentTimeMillis();
        List<CollectionGoals.Goal> goals = CollectionStore.goals(activity);
        if(goals==null){toast("Could not read saved goals. Try again.");return;}
        if (goals.size() >= 60) { toast("Delete a saved goal before adding more."); return; }
        String id = uniqueGoalId(now, goals);
        try {
            CollectionGoals.Goal goal;
            if (pendingGoalType == CollectionGoals.Type.KANTO_SHINY) {
                goal = CollectionGoals.kanto(now, id);
            } else if (pendingGoalType == CollectionGoals.Type.MISSING_SHUNDOS) {
                if (data == null) { toast("Read storage first."); return; }
                goal = CollectionGoals.fromSnapshot(pendingGoalType, data, now, id);
            } else {
                goal = CollectionGoals.selected(pendingGoalType, CollectionGoals.parseIds(pendingGoalTargets), now, id);
            }
            goals.add(goal);
            CollectionGoals.Type submittedType=pendingGoalType;
            String submittedTargets=pendingGoalTargets;
            saveGoals(goals,()->{
                if(pendingGoalType==submittedType&&pendingGoalTargets.equals(submittedTargets)){
                    pendingGoalType=null;pendingGoalTargets="";
                }
                renderTab();
            });
        } catch (IllegalArgumentException error) {
            toast(error.getMessage() == null ? "Could not save this goal." : error.getMessage());
        }
    }

    private String uniqueGoalId(long now, List<CollectionGoals.Goal> goals) {
        for (int i = 0; i < 1000; i++) {
            String id = CollectionGoals.idFor(now, i);
            boolean used = false;
            for (CollectionGoals.Goal g : goals) if (id.equals(g.id)) { used = true; break; }
            if (!used) return id;
        }
        return CollectionGoals.idFor(now, goals.size()) + "-" + System.nanoTime();
    }

    private void saveGoals(List<CollectionGoals.Goal> goals,Runnable success){
        if(savingGoals){toast("Saving goals. Please wait.");return;}
        if(!sameProfile())return;
        savingGoals=true;
        CollectionStore.saveGoals(activity,goals,saved->{
            savingGoals=false;
            if(!sameProfile()||dialog==null||!dialog.isShowing())return;
            if(saved)success.run();
            else toast("Could not save goals. Check storage and try again.");
        });
    }

    private void confirmDelete(CollectionGoals.Goal goal) {
        AlertDialog d = new AlertDialog.Builder(ui).setTitle("Delete goal")
            .setMessage("Delete “" + goal.type.label + "” with " + goal.targets.size() + " target species?")
            .setPositiveButton("Delete", (dialog, w) -> {
                List<CollectionGoals.Goal> goals = CollectionStore.goals(activity);
                if(goals==null){toast("Could not read saved goals. Try again.");return;}
                List<CollectionGoals.Goal> kept = new ArrayList<>();
                for (CollectionGoals.Goal g : goals) if (!g.id.equals(goal.id)) kept.add(g);
                saveGoals(kept,this::renderTab);
            })
            .setNegativeButton("Cancel", null).create();
        trackChild(d);
        d.show();
    }

    private String previewNames(List<Integer> ids) {
        List<String> names = new ArrayList<>();
        int limit = Math.min(ids.size(), 8);
        for (int i = 0; i < limit; i++) names.add(data == null ? "#" + ids.get(i) : data.name(ids.get(i)) + " #" + ids.get(i));
        if (ids.size() > limit) names.add("… +" + (ids.size() - limit) + " more");
        return CollectionData.join(names, ", ");
    }

    private void reviewDirectGoal(String title, List<Integer> ids, int rules, boolean regional) {
        if (!sameProfile() || !dialog.isShowing()) return;
        java.util.BitSet targets = new java.util.BitSet();
        for (int id : ids) {
            if (id < 1 || id > PogoFeedFilters.MAX_SPECIES_ID) {
                toast("This list includes species outside feed coverage.");
                return;
            }
            targets.set(id);
        }
        if (targets.isEmpty()) { toast("No targets remaining"); return; }
        AlertDialog review = new AlertDialog.Builder(ui).setTitle(title)
            .setMessage("Read storage and hunt one missing match per species across " + targets.cardinality()
                + " targets. Already owned matches are skipped. Some species may never appear in the wild."
                + (regional ? "\n\nThis checks storage. Transferred Pokémon can already be registered in the Pokédex." : "")
                + "\n\nAuto-teleport worldwide via PoGoCoordinates. Uses lookups, balls and possibly berries. Stop in Automation → Medals.")
            .setNegativeButton("Cancel", null).setPositiveButton("Start hunt", null).create();
        trackChild(review);
        review.show();
        MapTheme.styleButtons(review);
        review.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!canStartFeed()) return;
            HuntGoal plan = new HuntGoal(SystemClock.elapsedRealtime(), 0, 0, 0, 0, 0);
            plan.medal(title, targets, 0);
            if (SmartHunt.startCollection(plan, rules)) dialog.dismiss();
            else toast("Could not start collection hunt");
        });
    }

    private boolean canStartFeed() {
        if (!sameProfile() || !dialog.isShowing()) return false;
        if (SmartHunt.running()) { toast("Stop the active hunt first"); return false; }
        if (!SniperAccess.signedIn(activity)) { SniperAccess.signIn(activity); return false; }
        if (!LiveFeedSession.pogoCoordinates(activity).signedIn()) {
            toast("Sign in to PoGoCoordinates, then return to start");
            PogoFeedDialog.show(activity);
            return false;
        }
        if (!Control.nearbyLive() || !Control.automationReady()) { toast("Wait for the game map"); return false; }
        String conflict = SmartHunt.conflict();
        if (!conflict.isEmpty()) { toast("Stop " + conflict + " first"); return false; }
        String block = SmartHunt.travelBlock();
        if (!block.isEmpty()) { toast(block); return false; }
        return true;
    }

    private void reviewGoal(CollectionGoals.Goal goal) {
        if (!sameProfile()) { dialog.dismiss(); return; }
        // Constructing the shared NearbyFeeds restores this profile's saved hunt rules before merging.
        NearbyFeeds.get(activity);
        int current = Control.nearbyHunt;
        CollectionGoals.Proposal proposal = CollectionGoals.proposal(goal, data, current);
        String text = CollectionGoals.proposalText(goal, proposal, data, current);
        AlertDialog.Builder builder = new AlertDialog.Builder(ui).setTitle("Review prefilters").setMessage(text);
        if (proposal.supported) {
            builder.setPositiveButton("Continue to Smart Hunt", (d, w) -> openPrefilled(proposal));
            builder.setNegativeButton("Cancel", null);
        } else {
            builder.setPositiveButton("Close", null);
        }
        AlertDialog review = builder.create();
        trackChild(review);
        review.show();
        MapTheme.styleButtons(review);
    }

    private void openPrefilled(CollectionGoals.Proposal proposal) {
        if (!sameProfile() || !proposal.supported) return;
        NearbyFeeds feeds = NearbyFeeds.get(activity);
        new HuntDialog(activity, ui, feeds, children, () -> {}, proposal.mask, proposal.targets, proposal.focus).show();
    }

    // ------------------------------------------------------------------ Platinum Medal Hunter

    private void renderMedals() {
        addTitle("Platinum Medal Hunter");
        if (catalog == null && catalogProblem.isEmpty()) {
            try {
                catalog = MedalCatalog.load(activity);
            } catch (Exception error) {
                catalogProblem = error.getMessage() == null ? "Could not read the bundled medal catalog." : error.getMessage();
            }
        }
        if (catalog == null) {
            addBody("The bundled medal catalog is unavailable: " + catalogProblem);
            addNote("Medal progress is not estimated without the catalog. Source asset: " + MedalCatalog.ASSET);
            return;
        }
        addCaption("Requirement source: " + catalog.source + " · fetched " + catalog.fetched + " · community wiki page marked outdated; verify exact numbers in game.");
        addCaption(catalog.exactCount() + " exact lifetime counters · " + catalog.partialCount() + " partial storage counts · "
            + catalog.unavailableCount() + " unavailable (missing game field)");
        if (!catalog.sourceCaveat.isEmpty()) addCaption(catalog.sourceCaveat);

        boolean hasReading = SessionStats.latestAt() > 0;
        double caught = SessionStats.latest(SessionStatsHistory.CAUGHT);
        double km = SessionStats.latest(SessionStatsHistory.KM);
        double hatched = SessionStats.latest(SessionStatsHistory.HATCHED);
        double stops = SessionStats.latest(SessionStatsHistory.STOPS);
        if (!hasReading) addNote("Lifetime session stats have not been measured yet. The game publishes them about once a minute while running on the map.");

        addTitle("Medal walks");
        addCaption("Choose a tier. Auto Walk follows nearby PokéStops until the game reports the selected lifetime total.");
        for (MedalCatalog.Medal m : catalog.medals) {
            if (!m.walkable()) continue;
            MedalCatalog.Progress p = catalog.progress(m, data, hasReading, caught, km, hatched, stops);
            clickable(m.name + "   ›\n" + p.status, () -> showMedal(m, p));
        }
        addTitle("Automatic medal hunts");
        addCaption("Choose a medal and tier to hunt with PoGoCoordinates. Progress comes from the game for Collector. Other hunts track catches this run.");
        for (MedalCatalog.Medal m : catalog.medals) {
            if (!m.huntable()) continue;
            MedalCatalog.Progress p = catalog.progress(m, data, hasReading, caught, km, hatched, stops);
            clickable(m.name + "   ›\n" + (m.exact() ? p.status : m.task.replace("___", String.valueOf(m.tiers[3])) + " · Platinum"),
                () -> showMedal(m, p));
        }

        for (String section : catalog.sections()) {
            boolean first = true;
            for (MedalCatalog.Medal m : catalog.inSection(section)) {
                if (m.huntable() || m.walkable()) continue;
                if (first) { addTitle(section); first = false; }
                final MedalCatalog.Medal medal = m;
                final MedalCatalog.Progress p = catalog.progress(m, data, hasReading, caught, km, hatched, stops);
                String status = p.status;
                if ("pokedex_region".equals(medal.metric)) status = "Hunt missing species · storage only";
                else if (medal.unavailable()) {
                    status = "Unavailable — " + (medal.missingDependencies.isEmpty() ? "no verified game field exposed"
                        : medal.missingDependencies.get(0));
                }
                clickable(medal.name + " · " + MedalCatalog.tiersText(medal) + "\n" + status,
                    () -> showMedal(medal, p));
            }
        }
        addNote("No totals, species lists or completion states are invented. Partial counts come from current storage only, not lifetime history.");
    }

    private void showMedal(MedalCatalog.Medal m, MedalCatalog.Progress p) {
        StringBuilder b = new StringBuilder();
        b.append("Section: ").append(m.section).append('\n');
        b.append("Requirement: ").append(m.requirement).append('\n');
        b.append("Task: ").append(m.task).append('\n');
        b.append("Tiers (Bronze / Silver / Gold / Platinum): ").append(MedalCatalog.tiersText(m)).append('\n');
        b.append("Progress: ").append(p.status).append('\n');
        b.append(p.detail).append('\n');
        b.append("Qualification: ").append(m.qualification.isEmpty() ? "not specified" : m.qualification).append('\n');
        b.append("Available fields: ").append(m.availableFields.isEmpty() ? "none" : CollectionData.join(m.availableFields, "; ")).append('\n');
        b.append("Missing dependencies: ").append(m.missingDependencies.isEmpty() ? "none recorded" : CollectionData.join(m.missingDependencies, "; ")).append('\n');
        b.append("Support: ").append(m.support).append(" · confidence: ").append(m.confidence)
            .append(" · evidence: ").append(m.evidenceLevel).append('\n');
        if (!m.notes.isEmpty()) b.append("Notes: ").append(m.notes).append('\n');
        if (!m.evidence.isEmpty()) b.append("Evidence: ").append(m.evidence).append('\n');
        b.append("Source: ").append(m.source);
        List<Integer> region = m.region();
        if (!region.isEmpty()) {
            AlertDialog details = new AlertDialog.Builder(ui).setTitle(m.name)
                .setMessage("Hunt missing storage species #" + region.get(0) + "–" + region.get(region.size() - 1)
                    + ". Pokédex registrations are unavailable.\n\n" + m.requirement)
                .setPositiveButton("Hunt missing", (d, w) -> reviewDirectGoal(m.name, region, Hunt.ACTIVE | Hunt.MISSING, true))
                .setNeutralButton("Details", (d, w) -> showMessage(m.name, b.toString()))
                .setNegativeButton("Cancel", null).create();
            trackChild(details);
            details.show();
            MapTheme.styleButtons(details);
            return;
        }
        if (!m.huntable() && !m.walkable()) { showMessage(m.name, b.toString()); return; }
        String[] options = new String[m.tiers.length];
        for (int i = 0; i < options.length; i++) {
            int goal = m.tiers[i];
            options[i] = MedalCatalog.tierName(i) + " · " + goal
                + (m.exact() && Double.isFinite(p.value) ? p.value >= goal ? " · reached" : " · " + MedalCatalog.format(goal - p.value) + ("km".equals(m.metric) ? " km left" : " left") : "");
        }
        AlertDialog choose = new AlertDialog.Builder(ui).setTitle(m.name + " · choose tier")
            .setItems(options, (d, i) -> {
                if (m.exact() && p.value >= m.tiers[i]) { toast("Already reached"); return; }
                reviewMedal(m, i);
            })
            .setNeutralButton("Details", (d, w) -> showMessage(m.name, b.toString()))
            .setNegativeButton("Cancel", null).create();
        trackChild(choose);
        choose.show();
        MapTheme.styleButtons(choose);
    }

    private void reviewMedal(MedalCatalog.Medal m, int tier) {
        if (!sameProfile() || !dialog.isShowing()) return;
        String title = m.name + " · " + MedalCatalog.tierName(tier);
        int target = m.tiers[tier];
        if (m.walkable()) {
            int counter = "km".equals(m.metric) ? SessionStatsHistory.KM :
                "stops".equals(m.metric) ? SessionStatsHistory.STOPS : SessionStatsHistory.HATCHED;
            String action = counter == SessionStatsHistory.STOPS ? "Spin PokéStops with Autopilot. Catching stays off. " :
                counter == SessionStatsHistory.HATCHED ? "Use the unlimited incubator. Have eggs ready. " : "";
            AlertDialog review = new AlertDialog.Builder(ui).setTitle(title)
                .setMessage(m.task.replace("___", String.valueOf(target)) + "\n\n" + action
                    + "Walk between loaded PokéStops at your current speed. Progress updates about once a minute. "
                    + "The walk stops when the game reports the target. Stop earlier in Automation → Medals.")
                .setNegativeButton("Cancel", null).setPositiveButton("Start walk", (d, w) -> {
                    if (!sameProfile() || !dialog.isShowing()) return;
                    String error = MedalWalkDialog.start(title, counter, target);
                    if (error.isEmpty()) dialog.dismiss();
                    else toast(error);
                }).create();
            trackChild(review);
            review.show();
            MapTheme.styleButtons(review);
            return;
        }
        int size = "storage_xxs".equals(m.metric) ? HuntGoal.XXS : "storage_xxl".equals(m.metric) ? HuntGoal.XXL : 0;
        String rule = m.task.replace("___", String.valueOf(target));
        if (size != 0) rule += " Size comes from the feed and can be wrong.";
        if ("type_catch".equals(m.metric)) rule += " Includes " + m.targets.cardinality() + " species whose listed forms share this type.";
        android.content.SharedPreferences progressStore = AccountProfiles.preferences(activity, "medal-catches-v1");
        int previous = m.exact() ? 0 : progressStore.getInt(m.id, 0);
        String progress = m.exact() ? "Wait for a fresh lifetime count, then stop at " + target + "."
            : "Game progress unavailable. Enter your in-game count to hunt the remainder, or leave blank for " + target
                + " new catches. Only confirmed catches count here. Check medal credit in game.";
        if (previous > 0) progress += "\n\nSaved count on this profile · " + previous
            + " (starting count + successful catches). Check it against your medal before continuing.";
        AlertDialog.Builder builder = new AlertDialog.Builder(ui).setTitle(title)
            .setMessage(rule + "\n\n" + progress + "\n\nAuto-teleport worldwide using PoGoCoordinates. This run replaces your usual filters temporarily and can spend lookups, balls and berries. Stop from Automation → Medals. Expired reports are cleared as you go.");
        EditText count = new EditText(ui);
        if (!m.exact()) {
            count.setHint("Current medal count (optional)");
            if (previous > 0) count.setText(String.valueOf(previous));
            count.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            builder.setView(count);
        }
        AlertDialog review = builder.setNegativeButton("Cancel", null).setPositiveButton("Start hunt", null).create();
        trackChild(review);
        review.show();
        MapTheme.styleButtons(review);
        review.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!sameProfile() || !dialog.isShowing()) return;
            String input = count.getText().toString().trim();
            int current;
            try { current = input.isEmpty() ? 0 : Integer.parseInt(input); }
            catch (NumberFormatException invalid) { count.setError("Enter a whole number"); return; }
            if (current < 0 || current >= target) { count.setError("Enter 0–" + (target - 1) + " or choose a higher tier"); return; }
            if (!canStartFeed()) return;
            HuntGoal plan = new HuntGoal(SystemClock.elapsedRealtime(), 0, 0, 0, 0, 0);
            plan.medal(title, m.targets, size);
            if (m.exact()) plan.collector(new int[]{target});
            else plan.checkpoint(current, value -> progressStore.edit().putInt(m.id, value).apply());
            if (SmartHunt.startMedal(plan, m.exact() ? 0 : target - current)) {
                if (!m.exact()) progressStore.edit().putInt(m.id, current).apply();
                dialog.dismiss();
            }
            else toast("Could not start medal hunt");
        });
    }

    // ------------------------------------------------------------------ Showcase Intelligence

    private static final ShowcaseChanges showcaseChanges = new ShowcaseChanges();

    private void renderShowcases() {
        addCaption("Storage refreshes automatically while this tab is open on the map. Reads wait for hunts, account rotation and exports.");
        if (data == null) return;
        String changes = showcaseChanges.observe(data);
        if (!changes.isEmpty()) addCaption(changes);
        addCaption("Hunt missing sizes for all entered species, or search for one by name or Pokédex number. Entered, deployed and unconfirmed candidates are hidden from the shortlists.");
        final EditText search = searchField("Filter species, #dex or #entry", showcaseQuery);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.topMargin = dp(4);
        page.addView(search, lp);
        final LinearLayout listings = new LinearLayout(ui);
        listings.setOrientation(LinearLayout.VERTICAL);
        page.addView(listings, -1, -2);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                showcaseQuery = s == null ? "" : s.toString();
                renderShowcaseListings(listings);
            }
        });
        renderShowcaseListings(listings);
    }

    private void renderShowcaseListings(LinearLayout container) {
        container.removeAllViews();
        if (data == null) return;
        String q = showcaseQuery == null ? "" : showcaseQuery.trim().toLowerCase(Locale.ROOT);
        List<Integer> entered = filterShowcase(data.enteredIndices(), q);
        int dex = data.showcaseSpecies(q);
        if (q.isEmpty() && !entered.isEmpty()) {
            for (boolean large : new boolean[]{true, false}) {
                java.util.BitSet targets = data.showcaseTargets(large, PogoFeedFilters.MAX_SPECIES_ID);
                if (!targets.isEmpty()) offerSizeHunt(container, targets, large, true);
            }
        }
        if (dex > 0 && dex <= PogoFeedFilters.MAX_SPECIES_ID) {
            showcaseHunt(container, dex, true);
            showcaseHunt(container, dex, false);
        }
        List<Integer> xxl = filterShowcase(data.showcaseIndices(true), q);
        List<Integer> xxs = filterShowcase(data.showcaseIndices(false), q);
        showcaseSection(container, "Currently entered (inContest)", entered,
            "No Pokémon marked inContest in this snapshot" + (q.isEmpty() ? "." : " match this filter."));
        showcaseSection(container, "XXL shortlist", xxl,
            "No XXL entries" + (q.isEmpty() ? " in this snapshot." : " match this filter."));
        showcaseSection(container, "XXS shortlist", xxs,
            "No XXS entries" + (q.isEmpty() ? " in this snapshot." : " match this filter."));
        addListingLine(container, "Eligibility: unknown\n"
            + "The snapshot only records the current inContest flag. It does not say which Pokémon qualify for an upcoming showcase, "
            + "the showcase category, or any score. No entry is made automatically.", null);
    }

    private void showcaseHunt(LinearLayout container, int dex, boolean large) {
        String target = (large ? "XXL " : "XXS ") + data.name(dex);
        CollectionData.Candidate state = data.showcaseCandidate(dex, large);
        if (state == CollectionData.Candidate.PRESENT) return;
        if (state == CollectionData.Candidate.UNKNOWN) {
            addListingLine(container, target + " · incomplete storage data", null);
            return;
        }
        java.util.BitSet targets = new java.util.BitSet();
        targets.set(dex);
        offerSizeHunt(container, targets, large, false);
    }

    private void offerSizeHunt(LinearLayout container, java.util.BitSet targets, boolean large, boolean enteredOnly) {
        final CollectionData reviewed = data;
        StringBuilder names = new StringBuilder();
        for (int dex = targets.nextSetBit(1); dex >= 0; dex = targets.nextSetBit(dex + 1)) {
            if (names.length() > 0) names.append(", ");
            names.append(data.name(dex));
        }
        String target = (large ? "XXL " : "XXS ") + names;
        addListingLine(container, "Hunt " + target, () -> {
            if (!sameProfile() || !dialog.isShowing()) return;
            AlertDialog review = new AlertDialog.Builder(ui).setTitle("Hunt " + target)
                .setMessage("Auto-teleport worldwide via PoGoCoordinates. Uses lookups, balls and possibly berries. "
                    + "One catch per listed species. Feed size can be wrong. Check eligibility and enter in game. "
                    + "Stop early in Automation → Showcases.")
                .setNegativeButton("Cancel", null).setPositiveButton("Start hunt", null).create();
            trackChild(review);
            review.show();
            MapTheme.styleButtons(review);
            review.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                if (!canStartFeed()) return;
                long age = System.currentTimeMillis() - reviewed.capturedAt;
                if (PokemonDumpSettings.collection() != reviewed || reviewed.stale || age < 0 || age >= SHOWCASE_FRESH_MS) {
                    review.dismiss();
                    toast("Wait for a fresh storage read and review again");
                    return;
                }
                HuntGoal plan = new HuntGoal(SystemClock.elapsedRealtime(), 0, 0, 0, 0, 0);
                plan.medal("Showcases · " + target, targets, large ? HuntGoal.XXL : HuntGoal.XXS);
                plan.showcase = () -> availableSizes(targets, large, enteredOnly);
                if (SmartHunt.startShowcase(plan)) dialog.dismiss();
                else toast("Could not start size hunt");
            });
        });
    }

    private static java.util.BitSet availableSizes(java.util.BitSet targets, boolean large, boolean enteredOnly) {
        CollectionData snapshot = PokemonDumpSettings.collection();
        if (snapshot == null || snapshot.stale) return null;
        if (enteredOnly) return snapshot.showcaseTargets(large, PogoFeedFilters.MAX_SPECIES_ID);
        java.util.BitSet available = (java.util.BitSet) targets.clone();
        for (int dex = targets.nextSetBit(1); dex >= 0; dex = targets.nextSetBit(dex + 1))
            if (snapshot.showcaseCandidate(dex, large) != CollectionData.Candidate.ABSENT) available.clear(dex);
        return available;
    }

    private List<Integer> filterShowcase(List<Integer> source, String q) {
        if (q.isEmpty()) return source;
        List<Integer> out = new ArrayList<>();
        for (int i : source) {
            PokemonDump.Entry e = data.entries.get(i);
            String name = data.name(e.dex).toLowerCase(Locale.ROOT);
            if (name.contains(q) || String.valueOf(e.dex).equals(q) || ("#" + e.dex).equals(q)
                || ("#" + (i + 1)).equals(q) || q.equals("cp " + e.cp)) out.add(i);
        }
        return out;
    }

    private void showcaseSection(LinearLayout container, String title, List<Integer> indices, String emptyText) {
        addListingLine(container, title + ": " + indices.size(), null);
        if (indices.isEmpty()) { addListingLine(container, emptyText, null); return; }
        int limit = Math.min(indices.size(), 100);
        for (int i = 0; i < limit; i++) {
            final int index = indices.get(i);
            addListingLine(container, data.shortLine(index), () -> openEntry(index));
        }
        if (indices.size() > limit) addListingLine(container, "Showing first " + limit + " of " + indices.size() + ". Use the filter to narrow.", null);
    }

    private void addListingLine(LinearLayout parent, String text, Runnable action) {
        TextView row = SettingsUi.text(ui, text, 15, MapTheme.ink());
        row.setLineSpacing(0, 1.12f);
        row.setPadding(dp(8), dp(8), dp(8), dp(8));
        row.setMinHeight(dp(44));
        if (action != null) {
            row.setBackground(SettingsUi.rowBackground(ui));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> action.run());
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(3);
        lp.bottomMargin = dp(3);
        parent.addView(row, lp);
    }

    // ------------------------------------------------------------------ Smart Storage Analysis

    private void renderStorage() {
        if (data == null) { noData("Smart Storage Analysis"); return; }
        addTitle("Read-only analysis");
        addBody("Analysis of the current local storage snapshot. Nothing on this screen transfers, evolves, powers up or changes your account. "
            + "Snapshot data stays on this device for the active profile.");
        if (lastStale) addNote("This snapshot is previous. Read storage again before acting on any observation.");

        addTitle("Duplicates and cleanup considerations");
        List<CollectionData.CleanupGroup> groups = data.cleanupGroups();
        if (groups.isEmpty()) {
            addCaption("No duplicate unprotected entries flagged for cleanup consideration.");
        } else {
            int count = Math.min(groups.size(), 50);
            for (int i = 0; i < count; i++) {
                CollectionData.CleanupGroup g = groups.get(i);
                StringBuilder b = new StringBuilder();
                b.append(g.species.name).append(" #").append(g.species.dex).append(" ×").append(g.species.count)
                    .append("\nKeep candidate: #").append(g.keepIndex + 1).append(" · CP ").append(data.entries.get(g.keepIndex).cp)
                    .append(" · IV ").append(CollectionData.ivSum(data.entries.get(g.keepIndex))).append("/45");
                b.append("\nReview candidates: ");
                int shown = Math.min(g.reviewIndices.size(), 12);
                for (int k = 0; k < shown; k++) {
                    if (k > 0) b.append(", ");
                    b.append("#").append(g.reviewIndices.get(k) + 1);
                }
                if (g.reviewIndices.size() > shown) b.append(" … +").append(g.reviewIndices.size() - shown).append(" more");
                addListingLine(page, b.toString(), () -> openEntry(g.reviewIndices.get(0)));
            }
            if (groups.size() > count) addCaption("Showing first " + count + " of " + groups.size() + " species groups with cleanup candidates.");
        }
        addNote("Considerations only. Protected traits (shiny, perfect, XXL/XXS, costume, background, shadow, lucky, strong, favorite, deployed, in Showcase, Max, or incomplete fields) are never listed for cleanup. Review in game; there is no transfer button here.");

        addTitle("Best IV per species");
        List<Integer> best = data.bestIvIndices();
        int limit = Math.min(best.size(), 15);
        for (int i = 0; i < limit; i++) {
            final int index = best.get(i);
            addListingLine(page, data.shortLine(index), () -> openEntry(index));
        }
        if (best.size() > limit) addCaption("Showing highest " + limit + " of " + best.size() + " species.");

        addTitle("Best shiny per species");
        List<Integer> shiny = data.bestShinyIndices();
        if (shiny.isEmpty()) addCaption("No shiny entries with known shiny trait in this snapshot.");
        else {
            int shinyLimit = Math.min(shiny.size(), 15);
            for (int i = 0; i < shinyLimit; i++) {
                final int index = shiny.get(i);
                addListingLine(page, data.shortLine(index), () -> openEntry(index));
            }
            if (shiny.size() > shinyLimit) addCaption("Showing highest " + shinyLimit + " of " + shiny.size() + " shiny species.");
        }

        addTitle("Rare combinations");
        List<String> rare = data.rareLines();
        if (rare.isEmpty()) addCaption("No rare combinations reported among the known trait fields.");
        else for (String line : rare) addListingLine(page, line, null);

        addTitle("Costume and background entries");
        addTraitSection("Costume", data.costumeIndices(), "No costume entries reported.");
        addTraitSection("Background", data.backgroundIndices(), "No background entries reported.");

        addTitle("Evolution Candy readiness");
        if (!currentCandy()) addCaption("Waiting for a fresh storage read.");
        else {
            List<Integer> ready = new ArrayList<>(), shortfall = new ArrayList<>();
            for (int i = 0; i < data.total(); i++) {
                PokemonDump.Evolution offer = data.entries.get(i).evolution;
                if (offer != null) (offer.enough() ? ready : shortfall).add(i);
            }
            if (ready.isEmpty() && shortfall.isEmpty()) addCaption("No verified single-branch Candy costs in this snapshot.");
            else {
                addBody("Each entry compares its own cost with the same shared family balance. Check items, tasks and other conditions in game. Shadow, purified and multiple-choice evolutions are excluded.");
                evolutionRows("Enough Candy", ready);
                evolutionRows("More Candy needed", shortfall);
            }
        }
        addTitle("Family Candy balances");
        List<String> candy = data.candyFamilyLines(data.species());
        if (candy.isEmpty()) addCaption("No family Candy balances were supplied for this snapshot.");
        else {
            int candyLimit = Math.min(candy.size(), 30);
            for (int i = 0; i < candyLimit; i++) addListingLine(page, candy.get(i), null);
            if (candy.size() > candyLimit) addCaption("Showing first " + candyLimit + " of " + candy.size() + " species with family Candy balances.");
            addNote("Family Candy is shared across an evolution family; balances are not summed across entries and are shown only when the game supplied them. Collection gaps are tracked in Goals; storage absence alone does not prove a Pokédex gap.");
        }
    }

    private void evolutionRows(String title, List<Integer> rows) {
        addCaption(title + " · " + rows.size() + " entries");
        java.util.HashSet<Integer> shown = new java.util.HashSet<>();
        for (int index : rows) {
            PokemonDump.Entry e = data.entries.get(index);
            if (!shown.add(e.dex)) continue;
            if (shown.size() > 30) { addCaption("More species available in Species."); break; }
            addListingLine(page, e.name + " · CP " + e.cp + " " + e.evolution.line(data.name(e.evolution.target)), () -> openEntry(index));
        }
    }

    private void addTraitSection(String label, List<Integer> indices, String empty) {
        addCaption(label + ": " + indices.size());
        if (indices.isEmpty()) { addCaption(empty); return; }
        int limit = Math.min(indices.size(), 12);
        for (int i = 0; i < limit; i++) {
            final int index = indices.get(i);
            addListingLine(page, data.shortLine(index), () -> openEntry(index));
        }
        if (indices.size() > limit) addCaption("Showing first " + limit + " of " + indices.size() + ".");
    }

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Theme.dp(ui, value);
    }
}
