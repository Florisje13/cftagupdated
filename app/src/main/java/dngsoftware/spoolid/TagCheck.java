package dngsoftware.spoolid;

import android.nfc.Tag;
import android.nfc.tech.MifareClassic;
import android.nfc.tech.NfcA;
import java.util.Arrays;

/** Decides whether a tag can be used, and if not, why. */
final class TagCheck {

    /** SAK values that MIFARE Classic chips answer with (NXP AN10833). */
    private static final int[] CLASSIC_SAK = {0x08, 0x09, 0x18, 0x28, 0x38, 0x88};

    private TagCheck() {}

    /** Returns 0 when the tag is fine, otherwise the message to show. */
    static int problem(Tag tag) {
        MifareClassic classic = MifareClassic.get(tag);
        boolean opens = classic != null && classic.getType() == MifareClassic.TYPE_CLASSIC;
        NfcA a = NfcA.get(tag);
        return problem(tag.getId().length, opens, a == null ? -1 : a.getSak());
    }

    static int problem(int idLength, boolean opensAsClassic, int sak) {
        boolean classic = opensAsClassic || Arrays.stream(CLASSIC_SAK).anyMatch(s -> s == sak);
        if (!classic) return R.string.err_not_mifare;
        if (!opensAsClassic) return R.string.err_phone;
        if (idLength > 4) return R.string.err_uid;
        return 0;
    }
}
