package dngsoftware.spoolid;

import static dngsoftware.spoolid.Utils.GetSetting;
import static dngsoftware.spoolid.Utils.SaveSetting;
import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** The last few filaments written to a tag, newest first, so refilling a spool is one tap. */
final class RecentSpools {

    static final class Entry {
        String materialId, name, color, size, printer;
    }

    private static final String KEY = "recent_spools";
    private static final int MAX = 6;

    private RecentSpools() {}

    static List<Entry> list(Context context, String printer) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : all(context)) if (e.printer.equals(printer)) out.add(e);
        return out;
    }

    static void add(Context context, Entry entry) {
        List<Entry> entries = all(context);
        entries.removeIf(e -> e.printer.equals(entry.printer) && e.materialId.equals(entry.materialId)
                && e.color.equals(entry.color) && e.size.equals(entry.size));
        entries.add(0, entry);
        JSONArray array = new JSONArray();
        int kept = 0;
        try {
            for (Entry e : entries) {
                if (e.printer.equals(entry.printer) && ++kept > MAX) continue;
                array.put(new JSONObject().put("id", e.materialId).put("name", e.name)
                        .put("color", e.color).put("size", e.size).put("printer", e.printer));
            }
            SaveSetting(context, KEY, array.toString());
        } catch (JSONException ignored) {
        }
    }

    private static List<Entry> all(Context context) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(GetSetting(context, KEY, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                Entry e = new Entry();
                e.materialId = o.getString("id");
                e.name = o.getString("name");
                e.color = o.getString("color");
                e.size = o.getString("size");
                e.printer = o.getString("printer");
                out.add(e);
            }
        } catch (JSONException ignored) {
        }
        return out;
    }
}
