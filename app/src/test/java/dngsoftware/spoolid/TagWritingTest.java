package dngsoftware.spoolid;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.nfc.tech.MifareClassic;
import android.view.View;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowDialog;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

@RunWith(RobolectricTestRunner.class)
public class TagWritingTest {

    private static final byte[] OTHER_KEY = {1, 2, 3, 4, 5, 6};
    /** Generic PLA, orange, 1 kg, for a Creality Hi, written out by hand from the K2-RFID format. */
    private static final String HEAD = "AB124" + "0276" + "A2" + "100001" + "0FA7C0C" + "0330" + "000001" + "000000" + "00000000";

    private final App app = new App(true);
    private final FakeCard one = new FakeCard(0x11, 0x22, 0x33, 0x44), two = new FakeCard(0x55, 0x66, 0x77, 0x08);

    @After public void close() { app.close(); }

    private static byte[] aes(int mode, String key, byte[] data) throws Exception {
        Cipher c = Cipher.getInstance("AES/ECB/NoPadding");
        c.init(mode, new SecretKeySpec(key.getBytes(StandardCharsets.US_ASCII), "AES"));
        return c.doFinal(data);
    }

    private static byte[] keyFor(FakeCard card) throws Exception {
        byte[] block = new byte[16];
        for (int i = 0; i < 16; i++) block[i] = card.id[i % 4];
        return Arrays.copyOf(aes(Cipher.ENCRYPT_MODE, "q3bu^t1nqfZ(pf$1", block), 6);
    }

    private static String first(FakeCard card) throws Exception {
        return new String(aes(Cipher.DECRYPT_MODE, "H@CFkRnz@KAtBJp2", card.sector(1)), StandardCharsets.US_ASCII);
    }

    private void assertWritten(FakeCard card) throws Exception {
        assertEquals(48, HEAD.length());
        assertEquals(HEAD, first(card));
        assertEquals("creality hi", new String(card.sector(2), StandardCharsets.US_ASCII).trim());
        byte[] trailer = card.blocks[7];
        assertArrayEquals(keyFor(card), Arrays.copyOf(trailer, 6));
        assertArrayEquals(keyFor(card), Arrays.copyOfRange(trailer, 10, 16));
        assertArrayEquals(new byte[]{(byte) 0xFF, 0x07, (byte) 0x80, 0x69}, Arrays.copyOfRange(trailer, 6, 10));
        assertArrayEquals(MifareClassic.KEY_DEFAULT, Arrays.copyOf(card.blocks[11], 6));
    }

    private String title() { return app.text(R.id.title); }
    private String message() { return app.text(R.id.message); }
    private String str(int id) { return app.activity.getString(id); }

    @Test public void writesBothTagsWithoutFurtherPresses() throws Exception {
        app.click(R.id.writebutton);
        assertEquals(str(R.string.hold_tag_1), title());
        app.hold(one);
        assertEquals(str(R.string.hold_tag_2), title());
        assertWritten(one);
        app.hold(one);
        assertEquals(str(R.string.same_tag), message());
        app.hold(two);
        assertEquals(str(R.string.both_written), title());
        assertWritten(two);
        app.click(R.id.primary);
        assertEquals(1, RecentSpools.list(app.activity, "creality hi").size());
    }

    @Test public void rewritesATagThatWasUsedBefore() throws Exception {
        one.lock(1, keyFor(one));
        app.click(R.id.writebutton);
        app.hold(one);
        assertWritten(one);
    }

    @Test public void usesATagThatIsAlreadyLyingThere() throws Exception {
        app.hold(one);
        app.click(R.id.primary);
        app.activity.currentTag = one.tag();
        app.click(R.id.writebutton);
        assertWritten(one);
    }

    @Test public void saysSoWhenTheSecondHalfIsLockedAndLeavesTheCardAlone() {
        one.lock(2, OTHER_KEY);
        app.click(R.id.writebutton);
        app.hold(one);
        assertEquals(str(R.string.err_half_locked), message());
        assertArrayEquals(new byte[48], one.sector(1));
    }

    @Test public void saysSoWhenTheFirstHalfIsLocked() {
        one.lock(1, OTHER_KEY);
        app.click(R.id.writebutton);
        app.hold(one);
        assertEquals(str(R.string.err_locked), message());
    }

    @Test public void canTryAgainAfterLosingTheTag() throws Exception {
        one.failWrites = 1;
        app.click(R.id.writebutton);
        app.hold(one);
        assertEquals(str(R.string.err_lost), message());
        app.hold(one);
        assertEquals(str(R.string.hold_tag_2), title());
        assertWritten(one);
    }

    @Test public void explainsTagsThatCannotWork() {
        FakeCard elegoo = new FakeCard(4, 1, 2, 3, 4, 5, 6);
        elegoo.sak = 0;
        elegoo.phoneOpensIt = false;
        app.click(R.id.writebutton);
        app.hold(elegoo);
        assertEquals(str(R.string.err_not_mifare), message());
        one.phoneOpensIt = false;
        app.hold(one);
        assertEquals(str(R.string.err_phone), message());
    }

    @Test public void readsATagAndTakesOverItsSettings() throws Exception {
        write(one, "AB1240276A2" + "106002" + "00B359A" + "0165" + "000001" + "000000" + "00000000", "creality hi");
        app.hold(one);
        assertEquals("Hyper PETG, blue, 500 g, for Creality Hi", message());
        app.click(R.id.primary);
        assertEquals("06002", app.activity.MaterialID);
        assertEquals("0B359A", app.activity.MaterialColor);
        assertEquals("500 G", app.activity.MaterialWeight);
        assertEquals("Hyper PETG", app.text(R.id.filamentValue));
    }

    @Test public void readsTagsFromTheFirstCFtag() throws Exception {
        write(one, "AB1240276A2" + "101001" + "0FFFFFF" + "0330" + "000001" + "000000" + "creality", " hi");
        app.hold(one);
        assertEquals("Hyper PLA, white, 1 kg, for Creality Hi", message());
    }

    @Test public void erasesATag() throws Exception {
        write(one, HEAD, "creality hi");
        app.click(R.id.settingsButton);
        app.click(R.id.rowErase);
        app.hold(one);
        assertEquals(str(R.string.tag_erased), title());
        assertArrayEquals(new byte[48], one.sector(1));
        assertArrayEquals(new byte[48], one.sector(2));
        assertArrayEquals(MifareClassic.KEY_DEFAULT, Arrays.copyOf(one.blocks[7], 6));
    }

    @Test public void blankAndForeignTagsAreNamed() {
        app.hold(one);
        assertEquals(str(R.string.err_blank), title());
        app.click(R.id.primary);
        Arrays.fill(two.blocks[4], (byte) 'x');
        app.hold(two);
        assertEquals(str(R.string.err_unknown), title());
    }

    @Test public void rawEditorWritesWhatIsTyped() throws Exception {
        app.click(R.id.settingsButton);
        app.click(R.id.rowManual);
        app.hold(one);
        app.click(R.id.btnwrite);
        assertEquals("AB1240276A210100100000FF0330000001000000", first(one).trim());
        Dialog d = ShadowDialog.getLatestDialog();
        assertEquals(View.VISIBLE, d.findViewById(R.id.btnread).getVisibility());
    }

    private static void write(FakeCard card, String head, String tail) throws Exception {
        card.sector(1, aes(Cipher.ENCRYPT_MODE, "H@CFkRnz@KAtBJp2", head.getBytes(StandardCharsets.US_ASCII)));
        card.sector(2, String.format("%-48s", tail).getBytes(StandardCharsets.US_ASCII));
        card.lock(1, keyFor(card));
    }
}
