package dngsoftware.spoolid;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.Locale;

/** Small helpers shared by the screens. */
final class Ui {

    private Ui() {}

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /** Draws behind the system bars and keeps the content clear of them and of the keyboard. */
    static void edgeToEdge(Window window, View root) {
        WindowCompat.setDecorFitsSystemWindows(window, false);
        boolean light = root.getResources().getBoolean(R.bool.light_bars);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(window, root);
        bars.setAppearanceLightStatusBars(light);
        bars.setAppearanceLightNavigationBars(light);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets i = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    /** Shows a layout that includes bar.xml as a full screen. Call before Dialog.show(). */
    static void fullScreen(Dialog dialog, View root, CharSequence title) {
        dialog.setTitle(title);
        dialog.setContentView(root);
        ((TextView) root.findViewById(R.id.barTitle)).setText(title);
        root.findViewById(R.id.barBack).setOnClickListener(v -> dialog.dismiss());
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
            edgeToEdge(window, root);
        }
    }

    static void confirm(Context context, CharSequence title, CharSequence message, @StringRes int action, Runnable onYes) {
        new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(action, (d, w) -> onYes.run())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    static Drawable swatch(Context context, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(context, radiusDp));
        d.setColor(color);
        d.setStroke(Math.max(1, dp(context, 1)), ContextCompat.getColor(context, R.color.swatch_edge));
        return d;
    }

    static int parseColor(String hex, int fallback) {
        try {
            return Color.parseColor("#" + hex);
        } catch (Exception e) {
            return fallback;
        }
    }

    /** "1 KG" is what the code stores, "1 kg" is what people write. */
    static String size(String stored) {
        return stored == null ? "" : stored.toLowerCase(Locale.ROOT);
    }

    /** A plain name such as "Dark blue". Close enough to recognise a spool by. */
    static String colorName(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        float h = hsv[0], s = hsv[1], v = hsv[2];
        if (v < 0.17f) return "Black";
        if (s < 0.12f) {
            if (v > 0.94f) return "White";
            if (v > 0.72f) return "Light grey";
            return v > 0.4f ? "Grey" : "Dark grey";
        }
        if (h >= 12 && h < 48 && s < 0.45f && v > 0.8f) return "Beige";
        if (h >= 8 && h < 48 && v < 0.72f) return v < 0.4f ? "Dark brown" : "Brown";
        String name;
        if (h < 12 || h >= 346) name = "Red";
        else if (h < 41) name = "Orange";
        else if (h < 68) name = "Yellow";
        else if (h < 160) name = "Green";
        else if (h < 189) name = "Turquoise";
        else if (h < 255) name = "Blue";
        else if (h < 292) name = "Purple";
        else name = "Pink";
        if (name.equals("Red") && s < 0.6f && v > 0.75f) return "Pink";
        if (v < 0.5f) return "Dark " + name.toLowerCase(Locale.ROOT);
        if (s < 0.5f && v > 0.75f) return "Light " + name.toLowerCase(Locale.ROOT);
        return name;
    }
}
