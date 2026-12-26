package dngsoftware.spoolid;

import java.util.Locale;

/** What a Creality tag says. Positions are described in CLAUDE.md under "Tag Data Format". */
final class TagInfo {

    String materialId, color, size, printer;
    /** Filled in from the filament list, null when the list doesn't have this filament. */
    String name;

    /** Returns null when the data isn't a Creality filament tag. */
    static TagInfo parse(String data) {
        if (data == null || data.length() < 40) return null;
        String fixed = data.substring(0, 40).toUpperCase(Locale.ROOT);
        if (!fixed.matches("[0-9A-Z]{40}") || !fixed.substring(17, 28).matches("[0-9A-F]{11}")) return null;
        TagInfo t = new TagInfo();
        t.materialId = fixed.substring(12, 17);
        t.color = fixed.substring(18, 24);
        t.size = Utils.GetMaterialWeight(fixed.substring(24, 28));
        // The name follows eight zeros. CFtag 1.0 left those out.
        t.printer = data.substring(40).replace("\0", "").replaceFirst("^0+", "").trim().toLowerCase(Locale.ROOT);
        return t;
    }

    static boolean isBlank(String data) {
        return data == null || data.replace("\0", "").trim().isEmpty();
    }
}
