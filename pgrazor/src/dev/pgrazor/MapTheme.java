package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.view.View;
import android.widget.Button;

/**
 * Compatibility facade for fork-only dialogs that still call the pre-Theme map helpers. All tokens
 * and styling delegate to {@link Theme}, the single home for the palette and dialog chrome.
 */
final class MapTheme {
    private MapTheme() {}

    static boolean dark() { return Theme.dark(); }
    static int ink()     { return Theme.ink(); }
    static int muted()   { return Theme.muted(); }
    static int surface() { return Theme.surface(); }
    static int accent()  { return Theme.accent(); }

    static Context wrap(Activity activity) { return Theme.wrap(activity); }

    static int dp(Context c, float value) { return Theme.dp(c, value); }

    static android.graphics.drawable.Drawable buttonBackground(Context c) { return Theme.buttonBackground(c); }

    static void setButtonBackground(View view) { Theme.setButtonBackground(view); }

    static void style(View root) { Theme.style(root); }

    /** Accent the dialog's action buttons so their actions stay obvious. */
    static void styleButtons(AlertDialog dialog) {
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
            Button b = dialog.getButton(which);
            if (b != null) { b.setTextColor(accent()); b.setAllCaps(false); }
        }
    }

    static void fullScreen(AlertDialog dialog) { Theme.fullScreen(dialog); }
}
