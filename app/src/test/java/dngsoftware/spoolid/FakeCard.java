package dngsoftware.spoolid;

import android.nfc.Tag;
import android.nfc.tech.MifareClassic;
import android.nfc.tech.NfcA;
import android.os.Bundle;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** A MIFARE Classic 1K card in memory, with the same rules a real one has about keys. */
final class FakeCard {

    private static final Map<String, FakeCard> CARDS = new HashMap<>();

    final byte[] id;
    final byte[][] blocks = new byte[64][16];
    short sak = 0x08;
    boolean phoneOpensIt = true, present = true;
    /** Fails this many writes, as if the card moved away. */
    int failWrites;

    FakeCard(int... id) {
        this.id = new byte[id.length];
        for (int i = 0; i < id.length; i++) this.id[i] = (byte) id[i];
        for (int s = 0; s < 16; s++) lock(s, MifareClassic.KEY_DEFAULT);
        CARDS.put(Arrays.toString(this.id), this);
    }

    void lock(int sector, byte[] key) {
        byte[] trailer = blocks[sector * 4 + 3];
        System.arraycopy(key, 0, trailer, 0, 6);
        System.arraycopy(new byte[]{(byte) 0xFF, 0x07, (byte) 0x80, 0x69}, 0, trailer, 6, 4);
        System.arraycopy(key, 0, trailer, 10, 6);
    }

    byte[] sector(int s) {
        byte[] out = new byte[48];
        for (int i = 0; i < 3; i++) System.arraycopy(blocks[s * 4 + i], 0, out, i * 16, 16);
        return out;
    }

    void sector(int s, byte[] data) {
        for (int i = 0; i < 3; i++) blocks[s * 4 + i] = Arrays.copyOfRange(data, i * 16, i * 16 + 16);
    }

    Tag tag() {
        return ReflectionHelpers.callStaticMethod(Tag.class, "createMockTag",
                ClassParameter.from(byte[].class, id), ClassParameter.from(int[].class, new int[]{1}),
                ClassParameter.from(Bundle[].class, new Bundle[]{new Bundle()}), ClassParameter.from(long.class, 0L));
    }

    static FakeCard of(Tag tag) { return CARDS.get(Arrays.toString(tag.getId())); }

    @Implements(NfcA.class)
    public static class A extends Base {

        @Implementation
        protected static NfcA get(Tag tag) {
            NfcA a = Shadow.newInstanceOf(NfcA.class);
            ((A) Shadow.extract(a)).card = of(tag);
            return a;
        }

        @Implementation
        protected short getSak() { return card.sak; }
    }

    /** connect, close and isConnected live in this hidden parent class. */
    @Implements(className = "android.nfc.tech.BasicTagTechnology", isInAndroidSdk = false)
    public static class Base {
        FakeCard card;
        boolean connected;
        int open = -1;

        @Implementation public boolean isConnected() { return connected && card.present; }

        @Implementation
        public void connect() throws IOException {
            if (!card.present) throw new IOException("gone");
            connected = true;
        }

        @Implementation
        public void close() { connected = false; open = -1; }
    }

    @Implements(MifareClassic.class)
    public static class Classic extends Base {

        @Implementation
        protected static MifareClassic get(Tag tag) {
            FakeCard card = of(tag);
            if (!card.phoneOpensIt) return null;
            MifareClassic m = Shadow.newInstanceOf(MifareClassic.class);
            ((Classic) Shadow.extract(m)).card = card;
            return m;
        }

        @Implementation protected int getType() { return MifareClassic.TYPE_CLASSIC; }
        @Implementation protected int getSectorCount() { return 16; }
        @Implementation protected int getBlockCountInSector(int s) { return 4; }
        @Implementation protected int sectorToBlock(int s) { return s * 4; }

        @Implementation
        protected boolean authenticateSectorWithKeyA(int sector, byte[] key) throws IOException {
            if (!isConnected()) throw new IOException("not connected");
            boolean ok = Arrays.equals(key, Arrays.copyOf(card.blocks[sector * 4 + 3], 6));
            open = ok ? sector : -1;
            if (!ok) connected = false; // a refused key ends the session until the next connect
            return ok;
        }

        @Implementation
        protected byte[] readBlock(int block) throws IOException {
            check(block);
            byte[] out = card.blocks[block].clone();
            if (block % 4 == 3) Arrays.fill(out, 0, 6, (byte) 0); // key A never reads back
            return out;
        }

        @Implementation
        protected void writeBlock(int block, byte[] data) throws IOException {
            check(block);
            if (card.failWrites > 0) {
                card.failWrites--;
                connected = false;
                throw new IOException("lost");
            }
            card.blocks[block] = data.clone();
        }

        private void check(int block) throws IOException {
            if (!isConnected() || open != block / 4) throw new IOException("sector not open");
        }
    }
}
