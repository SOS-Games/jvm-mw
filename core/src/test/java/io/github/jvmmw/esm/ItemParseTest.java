package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Item heads, potion ENAM lists, ingredient IRDT, and book BNAM text. */
class ItemParseTest {
    private static void recHeader(ByteArrayOutputStream out, String name, int size) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(size).array();
        out.write(h, 0, h.length);
    }

    private static void sub(ByteArrayOutputStream out, String name, byte[] data) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(data.length).array();
        out.write(h, 0, h.length);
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

    private static byte[] objectRecord(String rec, String id, String name, byte[]... extraSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "FNAM", str(name));
        for (byte[] extra : extraSubs) {
            subs.write(extra, 0, extra.length);
        }
        return record(rec, subs.toByteArray());
    }

    private static byte[] subBytes(String name, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        sub(out, name, data);
        return out.toByteArray();
    }

    private static byte[] head(float weight, int value) {
        return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(0, weight).putInt(4, value).array();
    }

    private static EsmFile load(byte[]... records) {
        byte[][] parts = new byte[records.length + 1][];
        parts[0] = record("TES3", new byte[0]);
        System.arraycopy(records, 0, parts, 1, records.length);
        return EsmFile.load(new EsmReader(concat(parts)));
    }

    @Test
    void wpdtTypeWeightAndValue() {
        ByteBuffer wpdt = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
        wpdt.putFloat(0, 2.5f);
        wpdt.putInt(4, 123);
        wpdt.putShort(8, (short) 12);
        EsmFile file = load(objectRecord("WEAP", "iron arrow", "Iron Arrow",
            subBytes("WPDT", wpdt.array())));
        EsmObject arrow = file.objects.get("iron arrow");
        assertNotNull(arrow);
        assertEquals(12, arrow.weaponType);
        assertEquals(2.5f, arrow.weight, 0.001f);
        assertEquals(123, arrow.value);
    }

    @Test
    void wpdtWithoutTypeKeepsMinusOne() {
        EsmFile file = load(objectRecord("WEAP", "plain dagger", "Plain Dagger",
            subBytes("WPDT", head(1.5f, 17))));
        EsmObject dagger = file.objects.get("plain dagger");
        assertNotNull(dagger);
        assertEquals(-1, dagger.weaponType);
        assertEquals(1.5f, dagger.weight, 0.001f);
        assertEquals(17, dagger.value);
    }

    @Test
    void itemHeadsCarryWeightAndValue() {
        ByteBuffer aodt = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        aodt.putInt(0, 8);
        aodt.putFloat(4, 13.25f);
        aodt.putInt(8, 300);
        ByteBuffer ctdt = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        ctdt.putInt(0, 8);
        ctdt.putFloat(4, 0.25f);
        ctdt.putShort(8, (short) 45);
        ByteBuffer aadt = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
        aadt.putInt(0, 1);
        aadt.putFloat(4, 0.9f);
        aadt.putFloat(8, 3.5f);
        aadt.putInt(12, 55);
        EsmFile file = load(
            objectRecord("ARMO", "shield test", "Shield Test", subBytes("AODT", aodt.array())),
            objectRecord("CLOT", "ring test", "Ring Test", subBytes("CTDT", ctdt.array())),
            objectRecord("APPA", "mortar test", "Mortar Test", subBytes("AADT", aadt.array())),
            objectRecord("MISC", "misc test", "Misc Test", subBytes("MCDT", head(0.1f, 7))),
            objectRecord("BOOK", "book test", "Book Test", subBytes("BKDT", head(2.0f, 25))),
            objectRecord("LOCK", "lock test", "Lock Test", subBytes("LKDT", head(0.5f, 9))),
            objectRecord("PROB", "probe test", "Probe Test", subBytes("PBDT", head(0.75f, 11))),
            objectRecord("ALCH", "potion test", "Potion Test", subBytes("ALDT", head(0.4f, 60))));
        assertEquals(8, file.objects.get("shield test").armorType);
        assertEquals(13.25f, file.objects.get("shield test").weight, 0.001f);
        assertEquals(300, file.objects.get("shield test").value);
        assertEquals(8, file.objects.get("ring test").clothType);
        assertEquals(0.25f, file.objects.get("ring test").weight, 0.001f);
        assertEquals(45, file.objects.get("ring test").value);
        assertEquals(3.5f, file.objects.get("mortar test").weight, 0.001f);
        assertEquals(55, file.objects.get("mortar test").value);
        assertEquals(0.1f, file.objects.get("misc test").weight, 0.001f);
        assertEquals(7, file.objects.get("misc test").value);
        assertEquals(2.0f, file.objects.get("book test").weight, 0.001f);
        assertEquals(25, file.objects.get("book test").value);
        assertEquals(0.5f, file.objects.get("lock test").weight, 0.001f);
        assertEquals(9, file.objects.get("lock test").value);
        assertEquals(0.75f, file.objects.get("probe test").weight, 0.001f);
        assertEquals(11, file.objects.get("probe test").value);
        assertEquals(0.4f, file.objects.get("potion test").weight, 0.001f);
        assertEquals(60, file.objects.get("potion test").value);
    }

    private static byte[] enam(int effectId, int skill, int attribute, int range, int area,
                               int duration, int magnMin, int magnMax) {
        ByteBuffer buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort(0, (short) effectId);
        buf.put(2, (byte) skill);
        buf.put(3, (byte) attribute);
        buf.putInt(4, range);
        buf.putInt(8, area);
        buf.putInt(12, duration);
        buf.putInt(16, magnMin);
        buf.putInt(20, magnMax);
        return subBytes("ENAM", buf.array());
    }

    @Test
    void enamEffectsParseAsList() {
        EsmFile file = load(objectRecord("ALCH", "restore potion", "Restore Potion",
            subBytes("ALDT", head(0.4f, 60)),
            enam(75, -1, -1, 1, 0, 5, 20, 20),
            enam(74, -1, 0, 2, 3, 2, 10, 21)));
        EsmObject potion = file.objects.get("restore potion");
        assertNotNull(potion);
        assertEquals(2, potion.effects.size());
        EsmEffect first = potion.effects.get(0);
        assertEquals(75, first.effectId);
        assertEquals(-1, first.skill);
        assertEquals(-1, first.attribute);
        assertEquals(1, first.range);
        assertEquals(0, first.area);
        assertEquals(5, first.duration);
        assertEquals(20, first.magnMin);
        assertEquals(20, first.magnMax);
        EsmEffect second = potion.effects.get(1);
        assertEquals(74, second.effectId);
        assertEquals(-1, second.skill);
        assertEquals(0, second.attribute);
        assertEquals(2, second.range);
        assertEquals(3, second.area);
        assertEquals(2, second.duration);
        assertEquals(10, second.magnMin);
        assertEquals(21, second.magnMax);
    }

    @Test
    void enamOnNonPotionIgnored() {
        EsmFile file = load(objectRecord("MISC", "odd misc", "Odd Misc",
            enam(75, -1, -1, 0, 0, 1, 5, 5)));
        assertNotNull(file.objects.get("odd misc"));
        assertTrue(file.objects.get("odd misc").effects.isEmpty());
    }

    @Test
    void irdtArraysParse() {
        ByteBuffer irdt = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN);
        irdt.putFloat(0, 0.5f);
        irdt.putInt(4, 15);
        int[] effects = {75, 77, -1, 74};
        int[] skills = {16, 3, -1, -1};
        int[] attributes = {0, 1, 2, -1};
        for (int i = 0; i < 4; i++) {
            irdt.putInt(8 + i * 4, effects[i]);
            irdt.putInt(24 + i * 4, skills[i]);
            irdt.putInt(40 + i * 4, attributes[i]);
        }
        EsmFile file = load(objectRecord("INGR", "herb test", "Herb Test",
            subBytes("IRDT", irdt.array())));
        EsmObject herb = file.objects.get("herb test");
        assertNotNull(herb);
        assertEquals(0.5f, herb.weight, 0.001f);
        assertEquals(15, herb.value);
        assertArrayEquals(effects, herb.ingredientEffects);
        assertArrayEquals(skills, herb.ingredientSkills);
        assertArrayEquals(attributes, herb.ingredientAttributes);
    }

    @Test
    void bookTextParsesFromBnam() {
        EsmFile file = load(objectRecord("BOOK", "tale book", "Tale Book",
            subBytes("BKDT", head(2.0f, 25)),
            subBytes("BNAM", str("Once upon a time in Morrowind."))));
        EsmObject book = file.objects.get("tale book");
        assertNotNull(book);
        assertEquals("Once upon a time in Morrowind.", book.bookText);
    }

    @Test
    void bnamOutsideBookIgnoredAndInPartsStillWorks() {
        EsmFile file = load(
            objectRecord("MISC", "stray misc", "Stray Misc",
                subBytes("BNAM", str("not book text"))),
            objectRecord("ARMO", "parted armor", "Parted Armor",
                subBytes("INDX", new byte[] {5}),
                subBytes("BNAM", str("male/body.nif")),
                subBytes("CNAM", str("female/body.nif"))));
        EsmObject misc = file.objects.get("stray misc");
        assertNotNull(misc);
        assertEquals("", misc.bookText);
        EsmObject armor = file.objects.get("parted armor");
        assertNotNull(armor);
        assertEquals("", armor.bookText);
        assertEquals(1, armor.parts.size());
        assertEquals(5, armor.parts.get(0).part);
        assertEquals("male/body.nif", armor.parts.get(0).male);
        assertEquals("female/body.nif", armor.parts.get(0).female);
    }
}
