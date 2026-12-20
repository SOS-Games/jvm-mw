package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch-next10 slice 3: {@code FACT} parsing.
 *
 * <p>Upstream anchors @ f4bec41: components/esm3/loadfact.cpp:61-121
 * (NAME/FNAM/RNAM/FADT/ANAM+INTV/DELE; blank() loadfact.hpp:86-102
 * fills hidden/ranks/attributes/skills and seeds mSkills with -1),
 * loadfact.hpp:22-36 (RankData five i32), loadfact.hpp:38-84 (arrays:
 * rankData[10], skills[7], ranks[10]). FADT is 240 bytes: 2 attribute
 * i32, 10x5 rank-data i32, 7 skill i32, 1 hidden i32. Fixture shapes
 * copied from MagicParseTest (unmodified). Limitation: Java house
 * style reads FADT ints guarded by leftSub and tolerates a missing
 * NAME (nothing stored), where upstream fails the load; RNAM past
 * the 10th is consumed and ignored here.
 */
class FactionParseTest {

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

    private static byte[] subBytes(String name, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        sub(out, name, data);
        return out.toByteArray();
    }

    private static byte[] intBytes(int v) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array();
    }

    private static EsmFile load(byte[]... records) {
        byte[][] parts = new byte[records.length + 1][];
        parts[0] = record("TES3", new byte[0]);
        System.arraycopy(records, 0, parts, 1, records.length);
        return EsmFile.load(new EsmReader(concat(parts)));
    }

    /** FADT payload: attrs {3, 6}, rank0 {1,2,3,4,50}, skills {-1, 7, -1...}, hidden 1. */
    private static byte[] fadt() {
        ByteBuffer buf = ByteBuffer.allocate(240).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(3).putInt(6);
        buf.putInt(1).putInt(2).putInt(3).putInt(4).putInt(50); // rank-data row 0
        for (int i = 0; i < 9 * 5; i++) {
            buf.putInt(0);
        }
        int[] skills = {-1, 7, -1, -1, -1, -1, -1};
        for (int s : skills) {
            buf.putInt(s);
        }
        buf.putInt(1); // hidden
        return buf.array();
    }

    private static byte[] faction(byte[]... subs) {
        return record("FACT", concat(subs));
    }

    @Test
    void parsesNameRanksFadtAndReactions() {
        byte[] rec = faction(
            subBytes("NAME", str("Fighters Guild")),
            subBytes("FNAM", str("Fighters Guild")),
            subBytes("RNAM", str("Recruit")),
            subBytes("RNAM", str("Associate")),
            subBytes("FADT", fadt()),
            subBytes("ANAM", str("Thieves Guild")),
            subBytes("INTV", intBytes(-20)),
            subBytes("ANAM", str("fighters guild")),
            subBytes("INTV", intBytes(5)));
        EsmFaction faction = load(rec).factions.get("fighters guild");
        assertNotNull(faction);
        assertEquals("Fighters Guild", faction.name);
        assertEquals("Recruit", faction.ranks[0]);
        assertEquals("Associate", faction.ranks[1]);
        assertEquals("", faction.ranks[2]);
        assertArrayEquals(new int[]{3, 6}, faction.attributes);
        assertEquals(1, faction.rankData[0].attribute1);
        assertEquals(2, faction.rankData[0].attribute2);
        assertEquals(3, faction.rankData[0].primarySkill);
        assertEquals(4, faction.rankData[0].favouredSkill);
        assertEquals(50, faction.rankData[0].factReputation);
        assertEquals(-1, faction.skills[0]);
        assertEquals(7, faction.skills[1]);
        assertTrue(faction.hidden);
        assertEquals(-20, faction.reactions.get("thieves guild"));
        assertEquals(5, faction.reactions.get("fighters guild"));
    }

    @Test
    void duplicateReactionKeepsLowest() {
        byte[] rec = faction(
            subBytes("NAME", str("Mages Guild")),
            subBytes("ANAM", str("Thieves Guild")),
            subBytes("INTV", intBytes(10)),
            subBytes("ANAM", str("Thieves Guild")),
            subBytes("INTV", intBytes(-5)),
            subBytes("ANAM", str("Thieves Guild")),
            subBytes("INTV", intBytes(30)));
        assertEquals(-5, load(rec).factions.get("mages guild").reactions.get("thieves guild"));
    }

    @Test
    void eleventhRankNameIsIgnored() {
        byte[][] subs = new byte[12][];
        subs[0] = subBytes("NAME", str("Big Faction"));
        for (int i = 0; i < 11; i++) {
            subs[1 + i] = subBytes("RNAM", str("Rank" + i));
        }
        EsmFaction faction = load(faction(subs)).factions.get("big faction");
        assertNotNull(faction);
        assertEquals("Rank0", faction.ranks[0]);
        assertEquals("Rank9", faction.ranks[9]);
    }

    @Test
    void deletedFactionIsAbsentAndFollowingRecordParses() {
        byte[] doomed = faction(
            subBytes("NAME", str("Doomed Guild")),
            subBytes("DELE", new byte[0]));
        byte[] alive = faction(
            subBytes("NAME", str("Alive Guild")),
            subBytes("FNAM", str("Alive Guild")));
        EsmFile file = load(doomed, alive);
        assertNull(file.factions.get("doomed guild"));
        assertNotNull(file.factions.get("alive guild"));
    }

    @Test
    void missingFadtKeepsBlankDefaults() {
        byte[] rec = faction(
            subBytes("NAME", str("Plain Guild")),
            subBytes("FNAM", str("Plain Guild")));
        EsmFaction faction = load(rec).factions.get("plain guild");
        assertNotNull(faction);
        assertArrayEquals(new int[]{0, 0}, faction.attributes);
        assertArrayEquals(new int[]{-1, -1, -1, -1, -1, -1, -1}, faction.skills);
        assertFalse(faction.hidden);
        assertEquals("", faction.ranks[0]);
    }

    @Test
    void lowercaseKeying() {
        byte[] rec = faction(subBytes("NAME", str("FIGHTERS GUILD")));
        EsmFile file = load(rec);
        assertEquals(1, file.factions.size());
        assertTrue(file.factions.containsKey("fighters guild"));
    }
}
