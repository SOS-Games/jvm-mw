package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmBirthSign;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmRace;
import io.github.jvmmw.esm.EsmReader;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chargen record capture from hand-built plugin bytes: RADT race
 * data (loadrace.cpp:32-46 @ f4bec41) and BSGN fields including
 * TNAM texture (loadbsgn.cpp:17-51 @ f4bec41).
 */
class ChargenRecordParseTest {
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

    private static byte[] i32(int v) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array();
    }

    // RADT layout (loadrace.hpp:40-60 @ f4bec41): seven
    // [skill, bonus] pairs, sixteen attribute values, four
    // floats, flags; 140 bytes in all.
    private static byte[] race(String id, int flags) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "FNAM", str("Test Race"));
        sub(subs, "DESC", str("A test race."));
        ByteBuffer radt = ByteBuffer.allocate(140).order(ByteOrder.LITTLE_ENDIAN);
        int[][] bonuses = {{5, 15}, {10, 10}, {16, 5}, {0, 0}, {1, 0}, {2, 0}, {3, 0}};
        for (int i = 0; i < bonuses.length; i++) {
            radt.putInt(i * 8, bonuses[i][0]);
            radt.putInt(i * 8 + 4, bonuses[i][1]);
        }
        for (int i = 0; i < 16; i++) {
            radt.putInt(56 + i * 4, 40 + i);
        }
        radt.putFloat(120, 1.0f);
        radt.putFloat(124, 0.95f);
        radt.putFloat(128, 60.0f);
        radt.putFloat(132, 55.0f);
        radt.putInt(136, flags);
        sub(subs, "RADT", radt.array());
        sub(subs, "NPCS", str("Test Power"));
        return record("RACE", subs.toByteArray());
    }

    private static byte[] birthSign(String id, String texture) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "FNAM", str("The Mage"));
        if (texture != null) {
            sub(subs, "TNAM", str(texture));
        }
        sub(subs, "DESC", str("A test sign."));
        sub(subs, "NPCS", str("Sign Power"));
        sub(subs, "NPCS", str("Sign Ability"));
        return record("BSGN", subs.toByteArray());
    }

    @Test
    void raceRadtParse() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            race("TestRace", 0x01));
        EsmFile file = EsmFile.load(new EsmReader(data));
        EsmRace race = file.races.get("testrace");
        assertNotNull(race);
        assertEquals("Test Race", race.displayName);
        assertEquals("A test race.", race.description);
        assertTrue(race.playable());
        assertFalse(race.beast());
        // Male Strength is slot 0 (40), female Strength slot 1 (41).
        assertEquals(40, race.attributeValue(0, true));
        assertEquals(41, race.attributeValue(0, false));
        assertEquals(15, race.skillBonuses[0][1]);
        assertEquals(5, race.skillBonuses[0][0]);
        assertEquals(1.0f, race.maleHeight, 0.0001f);
        assertEquals(55.0f, race.femaleWeight, 0.0001f);
        assertEquals(java.util.List.of("test power"), race.powers);
    }

    @Test
    void raceNonPlayableFlags() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            race("Dremora", 0x02));
        EsmFile file = EsmFile.load(new EsmReader(data));
        EsmRace race = file.races.get("dremora");
        assertNotNull(race);
        assertFalse(race.playable());
        assertTrue(race.beast());
    }

    @Test
    void birthSignTextureParse() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            birthSign("The Mage", "textures\\birthsigns\\mage.dds"));
        EsmFile file = EsmFile.load(new EsmReader(data));
        EsmBirthSign sign = file.birthSigns.get("the mage");
        assertNotNull(sign);
        assertEquals("The Mage", sign.name);
        // TNAM (loadbsgn.cpp:28-30 @ f4bec41).
        assertEquals("textures\\birthsigns\\mage.dds", sign.texture);
        assertEquals("A test sign.", sign.description);
        assertEquals(java.util.List.of("sign power", "sign ability"), sign.powers);
    }

    @Test
    void birthSignWithoutTextureReadsEmpty() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            birthSign("The Thief", null));
        EsmFile file = EsmFile.load(new EsmReader(data));
        EsmBirthSign sign = file.birthSigns.get("the thief");
        assertNotNull(sign);
        assertEquals("", sign.texture);
        assertEquals(java.util.List.of("sign power", "sign ability"), sign.powers);
    }
}
