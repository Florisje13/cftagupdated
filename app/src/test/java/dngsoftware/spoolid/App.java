package dngsoftware.spoolid;

import static org.robolectric.Shadows.shadowOf;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.nfc.NfcAdapter;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/** Starts the app with a small filament list and drives it the way a person would. */
final class App {

    static final String PRINTER = "Creality Hi";
    final ActivityController<MainActivity> controller;
    final MainActivity activity;

    App(boolean withPrinter) {
        Context c = ApplicationProvider.getApplicationContext();
        shadowOf(c.getPackageManager()).setSystemFeature("android.hardware.nfc", true);
        shadowOf(NfcAdapter.getDefaultAdapter(c)).setEnabled(true);
        if (withPrinter) {
            new PrinterManager(c).addItem(PRINTER);
            Utils.SaveSetting(c, "printer", PRINTER.toLowerCase());
            filamentDB db = filamentDB.open(c, PRINTER.toLowerCase());
            String[][] list = {{"01001", "Hyper PLA", "Creality", "PLA"}, {"02001", "Hyper PLA-CF", "Creality", "PLA-CF"},
                    {"06002", "Hyper PETG", "Creality", "PETG"}, {"03001", "Hyper ABS", "Creality", "ABS"},
                    {"04001", "CR-PLA", "Creality", "PLA"}, {"05001", "CR-Silk", "Creality", "PLA"},
                    {"09001", "Ender Fast PLA", "Creality", "PLA"}, {"11001", "HP-TPU", "Creality", "TPU"},
                    {"00001", "Generic PLA", "Generic", "PLA"}, {"00002", "Generic PLA-Silk", "Generic", "PLA"},
                    {"00003", "Generic PETG", "Generic", "PETG"}, {"00004", "Generic ABS", "Generic", "ABS"},
                    {"00005", "Generic TPU", "Generic", "TPU"}, {"E00L0", "eSUN PLA+", "eSUN", "PLA"}};
            for (int i = 0; i < list.length; i++) {
                Filament f = new Filament();
                f.position = i;
                f.filamentID = list[i][0];
                f.filamentName = list[i][1];
                f.filamentVendor = list[i][2];
                f.filamentParam = "{\"base\":{\"id\":\"" + list[i][0] + "\",\"brand\":\"" + list[i][2] + "\",\"name\":\"" + list[i][1]
                        + "\",\"meterialType\":\"" + list[i][3] + "\",\"minTemp\":190,\"maxTemp\":240,\"isSupport\":false,\"diameter\":\"1.75\"},"
                        + "\"kvParam\":{\"nozzle_temperature\":\"220\",\"hot_plate_temp\":\"60\",\"filament_density\":\"1.24\",\"filament_flow_ratio\":\"0.98\",\"filament_is_support\":\"0\"}}";
                db.matDB().addItem(f);
            }
            db.close();
        }
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        activity = controller.get();
        settle();
    }

    /** Lets the tag thread and the screen finish what they are doing. */
    void settle() {
        ExecutorService worker = ReflectionHelpers.getField(activity, "executorService");
        for (int i = 0; i < 4; i++) {
            shadowOf(Looper.getMainLooper()).idle();
            try {
                worker.submit(() -> {}).get(20, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }
        shadowOf(Looper.getMainLooper()).idle();
    }

    void hold(FakeCard card) {
        activity.onTagDiscovered(card.tag());
        settle();
    }

    View top() {
        List<Dialog> shown = ShadowDialog.getShownDialogs();
        for (int i = shown.size() - 1; i >= 0; i--) {
            if (shown.get(i).isShowing()) return shown.get(i).getWindow().getDecorView();
        }
        return activity.getWindow().getDecorView();
    }

    void click(int id) {
        View v = top().findViewById(id);
        if (v == null || !v.isEnabled() || !v.isShown()) throw new AssertionError("not clickable: " + activity.getResources().getResourceEntryName(id));
        v.performClick();
        settle();
    }

    String text(int id) { return ((TextView) top().findViewById(id)).getText().toString(); }

    void close() { controller.pause().stop().destroy(); }

    /** Saves what is on screen when the "shots" system property names a folder. */
    void shot(String name) throws Exception {
        String dir = System.getProperty("shots", "");
        if (dir.isEmpty()) return;
        settle();
        View base = activity.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(base.getWidth(), base.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        base.draw(canvas);
        View top = top();
        if (top != base) {
            WindowManager.LayoutParams p = (WindowManager.LayoutParams) top.getLayoutParams();
            if ((p.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0) canvas.drawColor(0x52000000);
            canvas.translate((b.getWidth() - top.getWidth()) / 2f, (b.getHeight() - top.getHeight()) / 2f);
            top.draw(canvas);
        }
        File out = new File(dir, name + ".png");
        try (FileOutputStream s = new FileOutputStream(out)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, s);
        }
    }
}
