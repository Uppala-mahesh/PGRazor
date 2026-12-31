package dev.pgrazor;

import android.app.AlertDialog;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Checks that an open Collection dialog follows a pending storage read without writing files. */
public final class CollectionDialogTest {
    private static final android.content.Context APP = new android.content.Context();

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static String row(int dex, int cp) {
        return "{\"dex\":" + dex + ",\"shadow\":false,\"cp\":" + cp + ",\"levelHalf\":40,"
            + "\"atk\":15,\"def\":14,\"hp\":13,\"fast\":\"THUNDER_SHOCK\","
            + "\"charged\":[\"WILD_CHARGE\",\"\"],\"nickname\":\"\"}";
    }

    private static String chunk(long token, String phase, int index, int count, String rows) {
        return "{\"token\":" + token + ",\"phase\":\"" + phase + "\",\"index\":" + index
            + ",\"count\":" + count + ",\"pokemon\":[" + rows + "]}";
    }

    private static long armedToken() {
        String config = PokemonDumpSettings.config();
        expect(config.startsWith("D|"), "config should arm a token, was: " + config);
        return Long.parseLong(config.substring(2));
    }

    private static void reset() {
        PokemonDumpSettings.reset();
        AccountProfiles.id = "A";
        Control.live = true;
        AndroidStubs.reset();
        android.os.Handler.reset();
        TextView.created.clear();
        AlertDialog.shown.clear();
    }

    private static String rowsText(BaseAdapter adapter) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < adapter.getCount(); i++) {
            TextView row = (TextView)adapter.getView(i, null, null);
            text.append(String.valueOf(row.getText()).replace('\n', ' ')).append('\n');
        }
        return text.toString();
    }

    private static boolean hasRow(String rows, String start, String must, String mustNot) {
        int at = 0;
        while (at < rows.length()) {
            int end = rows.indexOf('\n', at);
            if (end < 0) end = rows.length();
            String row = rows.substring(at, end);
            if (row.startsWith(start)) return row.contains(must) && (mustNot == null || !row.contains(mustNot));
            at = end + 1;
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        reset();
        PokemonDumpSettings.scan(APP);
        long first = armedToken();
        PokemonDumpSettings.publish(chunk(first, "done", 0, 1, row(25, 100)));
        Hunt.Inventory previous = PokemonDumpSettings.inventory();
        expect(previous != null && !PokemonDumpSettings.snapshotStale(), "first read is current");

        PokemonDumpSettings.scan(APP);
        long refresh = armedToken();
        expect(PokemonDumpSettings.inventory() == previous && PokemonDumpSettings.snapshotStale(),
            "a pending refresh keeps the previous snapshot and marks it previous");

        List<AlertDialog> children = new ArrayList<>();
        CollectionDialog.show(APP, new NearbyFeeds(), children, previous, "25,1", PokemonDumpSettings.snapshotStale());
        expect(children.size() == 1 && children.get(0).isShowing(), "the collection dialog is open");
        AlertDialog dialog = children.get(0);
        LinearLayout panel = (LinearLayout)dialog.getView();
        TextView header = (TextView)panel.getChildAt(0);
        TextView summary = (TextView)panel.getChildAt(4);
        ListView list = (ListView)panel.getChildAt(5);
        BaseAdapter adapter = list.getAdapter();
        expect(header.getText().toString().startsWith("Previous snapshot captured "),
            "an open dialog kept the previous label: " + header.getText());
        expect(summary.getText().toString().equals("2 species \u00b7 1 targets absent from previous snapshot"),
            "saved target and absent species are labelled previous: " + summary.getText());
        android.widget.Spinner category=(android.widget.Spinner)panel.getChildAt(2);
        category.setSelection(1);
        expect(adapter.getCount()==0,"unknown Showcase status must stay out of entered results");
        category.setSelection(0);
        String oldRows = rowsText(adapter);
        expect(hasRow(oldRows, "Pikachu  #25", "Best IV", "Absent from previous snapshot"),
            "the old snapshot lists the stored species: " + oldRows);
        expect(hasRow(oldRows, "Bulbasaur  #1", "Absent from previous snapshot", null),
            "the old snapshot marks the missing saved target as previous: " + oldRows);

        PokemonDumpSettings.publish(chunk(refresh, "done", 0, 1, row(1, 50)));
        expect(!PokemonDumpSettings.snapshotStale(), "the completed refresh is current");
        Runnable tick = android.os.Handler.next();
        expect(tick != null, "the open dialog polls for the completed read");
        tick.run();
        expect(header.getText().toString().startsWith("Snapshot captured "),
            "completion clears the previous label on the open dialog: " + header.getText());
        String freshRows = rowsText(adapter);
        expect(hasRow(freshRows, "Bulbasaur  #1", "Best IV", "Absent from storage"),
            "the new snapshot replaces the stored row: " + freshRows);
        expect(hasRow(freshRows, "Pikachu  #25", "Absent from storage", null),
            "the replaced species becomes absent: " + freshRows);

        PokemonDumpSettings.scan(APP);
        long failing = armedToken();
        tick = android.os.Handler.next();
        expect(tick != null, "the open dialog keeps polling");
        tick.run();
        expect(header.getText().toString().startsWith("Previous snapshot captured "),
            "starting a refresh labels the kept snapshot previous: " + header.getText());
        PokemonDumpSettings.publish(chunk(failing, "part", 1, 2, row(25, 100)));
        tick = android.os.Handler.next();
        expect(tick != null, "the open dialog polls after a failed refresh");
        tick.run();
        expect(header.getText().toString().startsWith("Previous snapshot captured "),
            "a failed refresh keeps the previous label and rows: " + header.getText());
        expect(rowsText(adapter).contains("Bulbasaur  #1") && rowsText(adapter).contains("Absent from previous snapshot"),
            "a failed refresh leaves the verified rows visible and labels absence previous");

        AccountProfiles.id = "B";
        tick = android.os.Handler.next();
        expect(tick != null, "the open dialog polls before detecting the profile change");
        tick.run();
        expect(!dialog.isShowing(), "a profile change closes the open collection dialog");
        expect(android.os.Handler.queue.isEmpty(), "closing the dialog removes its polling callback");
        expect(AndroidStubs.writes.isEmpty() && AndroidStubs.deletes.isEmpty(),
            "the collection dialog and refresh never write files");

        System.out.println("CollectionDialog tests passed");
    }
}
