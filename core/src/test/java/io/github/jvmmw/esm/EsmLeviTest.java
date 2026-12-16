package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Leveled item lists: the LEVI read, and the pick rules OpenMW mirrors. */
class EsmLeviTest {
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

    private static byte[] i32(int v) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array();
    }

    private static byte[] u16(int v) {
        return ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort((short) v).array();
    }

    private static byte[] str(String s) {
        return (s + "\0").getBytes(StandardCharsets.US_ASCII);
    }

    private static EsmLevi list(String id, int flags, int chanceNone, Object... entries) {
        EsmLevi list = new EsmLevi();
        list.id = id;
        list.flags = flags;
        list.chanceNone = chanceNone;
        for (int i = 0; i < entries.length; i += 2) {
            EsmLevi.Entry e = new EsmLevi.Entry();
            e.id = (String) entries[i];
            e.level = (Integer) entries[i + 1];
            list.entries.add(e);
        }
        return list;
    }

    private static Map<String, EsmObject> objects(String... ids) {
        Map<String, EsmObject> map = new HashMap<>();
        for (String id : ids) {
            EsmObject obj = new EsmObject();
            obj.id = id;
            map.put(id.toLowerCase(java.util.Locale.ROOT), obj);
        }
        return map;
    }

    @Test
    void parsesLeviRecord() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str("guard random weapon"));
        sub(subs, "DATA", i32(EsmLevi.ALL_LEVELS));
        sub(subs, "NNAM", new byte[]{10});
        sub(subs, "INDX", i32(2));
        sub(subs, "INAM", str("iron broadsword"));
        sub(subs, "INTV", u16(1));
        sub(subs, "INAM", str("steel broadsword"));
        sub(subs, "INTV", u16(5));
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        recHeader(body, "LEVI", subs.size());
        body.write(subs.toByteArray(), 0, subs.size());

        EsmFile file = EsmFile.load(new EsmReader(body.toByteArray()));
        EsmLevi parsed = file.levi.get("guard random weapon");
        assertNotNull(parsed);
        assertEquals(EsmLevi.ALL_LEVELS, parsed.flags);
        assertEquals(10, parsed.chanceNone);
        assertEquals(2, parsed.entries.size());
        assertEquals("iron broadsword", parsed.entries.get(0).id);
        assertEquals(1, parsed.entries.get(0).level);
        assertEquals("steel broadsword", parsed.entries.get(1).id);
        assertEquals(5, parsed.entries.get(1).level);
    }

    @Test
    void chanceNoneAlwaysRollsEmpty() {
        Map<String, EsmLevi> levis = Map.of("list", list("list", 0, 100, "iron sword", 1));
        for (int seed = 0; seed < 20; seed++) {
            assertNull(EsmLevi.pick(levis, objects("iron sword"), "list", 1, new Random(seed)));
        }
    }

    @Test
    void singleReachableEntryPicks() {
        Map<String, EsmLevi> levis = Map.of("list", list("list", 0, 0, "iron sword", 1));
        assertEquals("iron sword",
            EsmLevi.pick(levis, objects("iron sword"), "list", 1, new Random(7)));
    }

    @Test
    void unreachableBandGivesNone() {
        Map<String, EsmLevi> levis = Map.of("list", list("list", 0, 0, "steel sword", 5));
        assertNull(EsmLevi.pick(levis, objects("steel sword"), "list", 1, new Random(7)));
    }

    @Test
    void picksHighestBandOnlyUnlessAllLevels() {
        Map<String, EsmLevi> banded = Map.of("list",
            list("list", 0, 0, "iron sword", 1, "steel sword", 5));
        Map<String, EsmObject> objs = objects("iron sword", "steel sword");
        for (int seed = 0; seed < 20; seed++) {
            assertEquals("steel sword", EsmLevi.pick(banded, objs, "list", 5, new Random(seed)));
        }
        Map<String, EsmLevi> all = Map.of("list",
            list("list", EsmLevi.ALL_LEVELS, 0, "iron sword", 1, "steel sword", 5));
        Set<String> seen = new HashSet<>();
        for (int seed = 0; seed < 50; seed++) {
            seen.add(EsmLevi.pick(all, objs, "list", 5, new Random(seed)));
        }
        assertEquals(Set.of("iron sword", "steel sword"), seen);
    }

    @Test
    void nestedListRecursesAndMissingItemGivesNone() {
        Map<String, EsmLevi> levis = new HashMap<>();
        levis.put("outer", list("outer", 0, 0, "inner", 1));
        levis.put("inner", list("inner", 0, 0, "iron sword", 1));
        assertEquals("iron sword",
            EsmLevi.pick(levis, objects("iron sword"), "outer", 1, new Random(3)));

        Map<String, EsmLevi> ghost = Map.of("list", list("list", 0, 0, "no such sword", 1));
        assertNull(EsmLevi.pick(ghost, objects(), "list", 1, new Random(3)));
        assertNull(EsmLevi.pick(ghost, objects("iron sword"), "absent list", 1, new Random(3)));
        assertTrue(EsmLevi.pick(levis, objects("iron sword"), "outer", 1, new Random(3)) != null);
    }
}
