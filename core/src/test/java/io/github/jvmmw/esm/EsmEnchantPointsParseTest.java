package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Enchant capacity (mEnchant) from the four data subrecords:
 * WPDT u16, AODT i32, CTDT u16, BKDT i32. Trailing fields keep
 * parsing, proving the captured offsets stay in step.
 */
class EsmEnchantPointsParseTest {
    private static void recHeader(ByteArrayOutputStream out, String name, int size) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        ByteBuffer b = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(size);
        b.putInt(0);
        b.putInt(0);
        byte[] h = b.array();
        out.write(h, 0, h.length);
    }

    private static void sub(ByteArrayOutputStream out, String name, byte[] data) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        ByteBuffer b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(data.length);
        out.write(b.array(), 0, 4);
        out.write(data, 0, data.length);
    }

    private static byte[] record(String name, byte[] subs) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        recHeader(out, name, subs.length);
        out.write(subs, 0, subs.length);
        return out.toByteArray();
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }

    private static byte[] str(String s) {
        return (s + "\0").getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] wpdt(int enchant) {
        ByteBuffer buf = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
        buf.putFloat(0, 3f);
        buf.putInt(4, 100);
        buf.putShort(8, (short) 1);
        buf.putShort(10, (short) 250);
        buf.putFloat(12, 1.0f);
        buf.putFloat(16, 1.5f);
        buf.putShort(20, (short) enchant);
        buf.put(22, (byte) 1);
        buf.put(23, (byte) 5);
        buf.put(24, (byte) 2);
        buf.put(25, (byte) 6);
        buf.put(26, (byte) 3);
        buf.put(27, (byte) 7);
        buf.putInt(28, 9);
        return buf.array();
    }

    private static byte[] aodt(int enchant) {
        ByteBuffer buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, 2);
        buf.putFloat(4, 4f);
        buf.putInt(8, 300);
        buf.putInt(12, 400);
        buf.putInt(16, enchant);
        buf.putInt(20, 42);
        return buf.array();
    }

    private static byte[] ctdt(int enchant) {
        ByteBuffer buf = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, 8);
        buf.putFloat(4, 0.5f);
        buf.putShort(8, (short) 77);
        buf.putShort(10, (short) enchant);
        return buf.array();
    }

    private static byte[] bkdt(int enchant) {
        ByteBuffer buf = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN);
        buf.putFloat(0, 1f);
        buf.putInt(4, 10);
        buf.putInt(8, 1);
        buf.putInt(12, 18);
        buf.putInt(16, enchant);
        return buf.array();
    }

    private static byte[] exteriorCell() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", new byte[1]);
        sub(subs, "DATA", new byte[12]);
        return record("CELL", subs.toByteArray());
    }

    private static byte[] objectRecord(String rec, String id, String subName, byte[] data) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, subName, data);
        return record(rec, subs.toByteArray());
    }

    @Test
    void enchantPointsParseFromAllFourDataRecords() {
        byte[] data = concat(record("TES3", new byte[0]),
            objectRecord("WEAP", "wpn test", "WPDT", wpdt(77)),
            objectRecord("ARMO", "arm test", "AODT", aodt(55)),
            objectRecord("CLOT", "clt test", "CTDT", ctdt(33)),
            objectRecord("BOOK", "bok test", "BKDT", bkdt(99)),
            exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);

        EsmObject wpn = cell.objects.get("wpn test");
        assertNotNull(wpn);
        assertEquals(77, wpn.enchantPoints);
        assertEquals(250, wpn.weaponHealth);
        assertEquals(9, wpn.weaponFlags);

        EsmObject arm = cell.objects.get("arm test");
        assertNotNull(arm);
        assertEquals(55, arm.enchantPoints);
        assertEquals(42, arm.armorRating);

        EsmObject clt = cell.objects.get("clt test");
        assertNotNull(clt);
        assertEquals(33, clt.enchantPoints);
        assertEquals(77, clt.value);

        EsmObject bok = cell.objects.get("bok test");
        assertNotNull(bok);
        assertEquals(99, bok.enchantPoints);
    }
}
