package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;



/**
 * Opt-in configuration for a self-hosted PGRazor-compatible /v1/hundos feed.
 *
 * <p>The endpoint is deliberately independent of LivePokeMap: users can point
 * PGRazor at Golbat, PoracleJS, or any other service that returns the public
 * hundo schema. Nothing is enabled until the user saves a valid URL here.</p>
 */
final class CustomFeedDialog {
    private static final String PREFS = CustomFeedClient.PREFS;
    private static final String KEY_URL = CustomFeedClient.KEY_URL;
    private static final String KEY_TOKEN = CustomFeedClient.KEY_TOKEN;

    private CustomFeedDialog() {}

    static void show(Activity activity) {
        SharedPreferences prefs = activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE);
        float density = activity.getResources().getDisplayMetrics().density;
        int pad = (int) (20 * density);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView help = new TextView(activity);
        help.setText("Point PGRazor at a service that publishes /v1/hundos JSON. "
            + "Golbat and PoracleJS webhook listeners can also feed it. "
            + "Existing feeds are unchanged.");
        help.setTextSize(13);
        root.addView(help, matchWrap());

        EditText url = new EditText(activity);
        url.setHint("https://feeds.example.com/v1/hundos");
        url.setSingleLine(true);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(prefs.getString(KEY_URL, ""));
        root.addView(url, matchWrap());

        EditText token = new EditText(activity);
        token.setHint("Bearer token (optional)");
        token.setSingleLine(true);
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        token.setText(prefs.getString(KEY_TOKEN, ""));
        root.addView(token, matchWrap());

        TextView status = new TextView(activity);
        status.setText("Not tested");
        status.setTextSize(13);
        status.setPadding(0, (int) (8 * density), 0, (int) (8 * density));
        root.addView(status, matchWrap());

        Button test = new Button(activity);
        test.setText("Test connection");
        test.setAllCaps(false);
        test.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(test, matchWrap());

        AlertDialog dialog = new AlertDialog.Builder(MapTheme.wrap(activity))
            .setTitle("Custom / self-hosted feed")
            .setView(root)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .create();

        test.setOnClickListener(v -> {
            String endpoint = url.getText().toString().trim();
            String bearer = token.getText().toString().trim();
            String problem = validate(endpoint);
            if (problem != null) {
                status.setText(problem);
                return;
            }
            test.setEnabled(false);
            status.setText("Testing…");
            new Thread(() -> {
                String result;
                try {
                    result = probe(endpoint, bearer);
                } catch (Exception error) {
                    result = "Connection failed: " + friendly(error);
                }
                String finalResult = result;
                activity.runOnUiThread(() -> {
                    status.setText(finalResult);
                    test.setEnabled(true);
                });
            }, "pgrazor-custom-feed-test").start();
        });

        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String endpoint = url.getText().toString().trim();
            String problem = validate(endpoint);
            if (problem != null) {
                status.setText(problem);
                return;
            }
            prefs.edit()
                .putString(KEY_URL, endpoint)
                .putString(KEY_TOKEN, token.getText().toString().trim())
                .apply();
            Toast.makeText(activity, "Custom feed saved", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        }));
        dialog.show();
    }

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private static String validate(String raw) {
        return CustomFeedClient.validationProblem(raw);
    }

    private static String probe(String endpoint, String token) throws Exception {
        String body = CustomFeedClient.download(endpoint, token);
        return "Connected: " + CustomFeedClient.countEntries(body) + " entries";
    }

    private static String friendly(Exception error) {
        String message = error.getMessage();
        return message == null || message.isEmpty() ? error.getClass().getSimpleName() : message;
    }
}
