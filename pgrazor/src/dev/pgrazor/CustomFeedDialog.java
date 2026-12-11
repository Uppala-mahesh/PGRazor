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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;

/**
 * Opt-in configuration for a self-hosted PGRazor-compatible /v1/hundos feed.
 *
 * <p>The endpoint is deliberately independent of LivePokeMap: users can point
 * PGRazor at Golbat, PoracleJS, or any other service that returns the public
 * hundo schema. Nothing is enabled until the user saves a valid URL here.</p>
 */
final class CustomFeedDialog {
    private static final String PREFS = "pgrazor-custom-feed";
    private static final String KEY_URL = "url";
    private static final String KEY_TOKEN = "token";
    private static final int MAX_BODY = 1024 * 1024;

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
        if (raw.isEmpty()) return "Enter an endpoint URL";
        try {
            URI uri = URI.create(raw);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return "Enter a complete URL";
            boolean local = "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host);
            if (!"https".equalsIgnoreCase(scheme) && !("http".equalsIgnoreCase(scheme) && local)) {
                return "Use https:// (http:// is allowed only for localhost)";
            }
            return null;
        } catch (IllegalArgumentException error) {
            return "Enter a valid URL";
        }
    }

    private static String probe(String endpoint, String token) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("Accept", "application/json");
        if (!token.isEmpty()) {
            connection.setRequestProperty("Authorization",
                token.regionMatches(true, 0, "Bearer ", 0, 7) ? token : "Bearer " + token);
        }
        int code = connection.getResponseCode();
        if (code != HttpURLConnection.HTTP_OK) {
            throw new IllegalStateException("HTTP " + code);
        }
        String body;
        try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_BODY) throw new IllegalStateException("response is too large");
                output.write(buffer, 0, read);
            }
            body = output.toString("UTF-8");
        } finally {
            connection.disconnect();
        }
        JSONObject root = new JSONObject(body);
        JSONArray rows = root.optJSONArray("hundos");
        if (rows == null) rows = root.optJSONArray("spots");
        if (rows == null) throw new IllegalStateException("missing hundos array");
        return "Connected: " + rows.length() + " entries";
    }

    private static String friendly(Exception error) {
        String message = error.getMessage();
        return message == null || message.isEmpty() ? error.getClass().getSimpleName() : message;
    }
}
