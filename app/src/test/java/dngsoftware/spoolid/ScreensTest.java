package dngsoftware.spoolid;

import static org.junit.Assert.*;
import android.widget.EditText;
import android.widget.ScrollView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Opens every screen once. With -Pshots=folder it also saves a picture of each. */
@RunWith(RobolectricTestRunner.class)
public class ScreensTest {

    private void tour(String prefix) throws Exception {
        App app = new App(true);
        String[][] used = {{"01001", "Hyper PLA", "E62E2E", "1 KG"}, {"00003", "Generic PETG", "0B359A", "1 KG"}, {"00002", "Generic PLA-Silk", "F7B30F", "500 G"}};
        for (String[] u : used) {
            RecentSpools.Entry e = new RecentSpools.Entry();
            e.materialId = u[0]; e.name = u[1]; e.color = u[2]; e.size = u[3]; e.printer = "creality hi";
            RecentSpools.add(app.activity, e);
        }
        Utils.SaveSetting(app.activity, "mifare_works", true);
        app.controller.pause().resume();
        app.click(R.id.w1);
        app.click(R.id.w0);
        app.click(R.id.settingsButton);
        app.shot(prefix + "settings");
        app.click(R.id.barBack);
        // selecting a recent spool redraws the list
        ((android.view.ViewGroup) app.activity.findViewById(R.id.recent)).removeAllViews();
        app.activity.setMatDb("creality hi");
        app.settle();
        app.shot(prefix + "main");
        app.click(R.id.filamentRow);
        app.shot(prefix + "filaments");
        ((EditText) app.top().findViewById(R.id.search)).setText("elegoo");
        app.shot(prefix + "filaments_none");
        app.click(R.id.barBack);
        app.click(R.id.colorRow);
        app.shot(prefix + "colour");
        ((EditText) app.top().findViewById(R.id.hex)).requestFocus();
        ((EditText) app.top().findViewById(R.id.hex)).setText("0A4AB6");
        app.click(R.id.btncls);
        assertEquals("0A4AB6", app.activity.MaterialColor);
        FakeCard one = new FakeCard(0x21, 2, 3, 4), two = new FakeCard(0x22, 2, 3, 4);
        app.click(R.id.writebutton);
        app.shot(prefix + "write1");
        app.hold(one);
        app.shot(prefix + "write2");
        app.hold(two);
        app.shot(prefix + "write3");
        app.click(R.id.primary);
        app.hold(one);
        app.shot(prefix + "read");
        app.click(R.id.secondary);
        app.click(R.id.settingsButton);
        app.click(R.id.rowManual);
        app.shot(prefix + "raw");
        app.click(R.id.barBack);
        app.click(R.id.rowMemory);
        app.hold(one);
        app.click(R.id.btnread);
        app.shot(prefix + "memory");
        app.click(R.id.barBack);
        app.click(R.id.rowUpdate);
        app.shot(prefix + "update");
        app.click(R.id.chkprnt);
        app.shot(prefix + "update_own");
        app.click(R.id.chkprnt);
        app.click(R.id.barBack);
        app.click(R.id.rowUpload);
        app.shot(prefix + "upload");
        app.click(R.id.barBack);
        app.click(R.id.spoolswitch);
        ((EditText) app.top().findViewById(R.id.smhost)).setText("127.0.0.1");
        ((EditText) app.top().findViewById(R.id.smport)).setText("9");
        ((ScrollView) app.top().findViewById(R.id.smFields).getParent().getParent()).scrollTo(0, 1100);
        app.shot(prefix + "settings_spoolman");
        app.click(R.id.barBack);
        app.click(R.id.writebutton);
        app.shot(prefix + "spoolman");
        app.click(R.id.btnCreate);
        ((com.google.android.material.tabs.TabLayout) app.top().findViewById(R.id.tabLayout)).getTabAt(1).select();
        app.shot(prefix + "spoolman_new");
        app.click(R.id.barBack);
        app.click(R.id.barBack);
        app.activity.loadEdit("00001", "Generic PLA");
        app.shot(prefix + "edit");
        app.click(R.id.barBack);
        app.activity.loadAdd("00001");
        app.shot(prefix + "add");
        app.click(R.id.barBack);
        app.close();
    }

    @Test public void light() throws Exception { tour(""); }

    @Test @Config(qualifiers = "+night") public void dark() throws Exception { tour("dark_"); }

    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    public void smallPhoneWithLargeText() throws Exception { tour("small_"); }

    @Test public void firstStart() throws Exception {
        App app = new App(false);
        app.shot("first_start");
        assertEquals(app.activity.getString(R.string.no_printer_list), app.text(R.id.txtmsg));
        app.click(R.id.barBack);
        app.shot("first_start_main");
        app.close();
    }
}
