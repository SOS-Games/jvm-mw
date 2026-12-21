package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Batch-next30 slice 4: REGN parse (WEAT 10-byte and pre-1.3 8-byte
 * forms) and CELL RGNN region into LoadedCell.
 * Upstream anchors @ f4bec41: components/esm3/loadregn.cpp:9-73
 * (WEAT :27-44, 8-byte zero-fill :35-39); loadcell.cpp:164-166 (RGNN).
 */
class EsmRegionParseTest {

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

    private static byte[] regionRecord(String id, String fnam, byte[] weat, boolean deleted) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        if (fnam != null) {
            sub(subs, "FNAM", str(fnam));
        }
        if (weat != null) {
            sub(subs, "WEAT", weat);
        }
        if (deleted) {
            sub(subs, "DELE", new byte[0]);
        }
        return record("REGN", subs.toByteArray());
    }

    private static EsmFile load(byte[]... records) {
        byte[][] parts = new byte[records.length + 1][];
        parts[0] = record("TES3", new byte[0]);
        System.arraycopy(records, 0, parts, 1, records.length);
        return EsmFile.load(new EsmReader(concat(parts)));
    }

    @Test
    void tenByteWeatParsesAllChances() {
        byte[] weat = {70, 10, 5, 5, 4, 3, 1, 1, 1, 0};
        EsmFile file = load(regionRecord("Bitter Coast", "Bitter Coast", weat, false));
        RegionData region = file.regions.get("bitter coast");
        assertNotNull(region);
        assertEquals("Bitter Coast", region.id);
        assertEquals("Bitter Coast", region.name);
        assertEquals(10, region.chances.length);
        assertEquals(70, region.chances[0]);
        assertEquals(5, region.chances[3]);
        assertEquals(1, region.chances[8]);
        assertEquals(0, region.chances[9]);
    }

    @Test
    void eightByteWeatZeroFillsSnowAndBlizzard() {
        // Pre-1.3 form (loadregn.cpp:35-39 @ f4bec41).
        byte[] weat = {60, 15, 5, 10, 5, 3, 0, 0};
        EsmFile file = load(regionRecord("Ashlands", "Ashlands", weat, false));
        RegionData region = file.regions.get("ashlands");
        assertNotNull(region);
        assertEquals(60, region.chances[0]);
        assertEquals(3, region.chances[5]);
        assertEquals(0, region.chances[8]);
        assertEquals(0, region.chances[9]);
    }

    @Test
    void sleepListFromBnam() {
        // loadregn.cpp:46-48 @ f4bec41: BNAM is the sleep creature list.
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str("Ascadian Isles"));
        sub(subs, "BNAM", str("Ascadian Creatures"));
        sub(subs, "WEAT", new byte[] {100, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        EsmFile file = load(record("REGN", subs.toByteArray()));
        RegionData region = file.regions.get("ascadian isles");
        assertNotNull(region);
        assertEquals("Ascadian Creatures", region.sleepList);
    }

    @Test
    void bookSkillIdFromBkdt() {
        // loadbook.hpp:26-30 @ f4bec41: BKDT carries weight, value,
        // isScroll, skillId, enchant in order (Java BKDT read).
        ByteBuffer data = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN);
        data.putFloat(1.0f).putInt(25).putInt(0).putInt(5).putInt(0);
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str("BookSkillTest"));
        sub(subs, "BKDT", data.array());
        EsmFile file = load(record("BOOK", subs.toByteArray()));
        EsmObject book = file.objects.get("bookskilltest");
        assertNotNull(book);
        assertEquals(5, book.bookSkillId);
        assertEquals(false, book.isScroll);
    }

    @Test
    void deletedRegionRemovesEntry() {
        byte[] weat = {100, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        EsmFile file = load(
                regionRecord("Molag Mar", "Molag Mar", weat, false),
                regionRecord("Molag Mar", "Molag Mar", weat, true));
        assertNull(file.regions.get("molag mar"));
    }

    @Test
    void exteriorCellCarriesRgnnRegion() {
        // Minimal exterior CELL: NAME + DATA(flags, gridX, gridY) + RGNN.
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        ByteBuffer bb = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(0).putInt(-2).putInt(-9);
        sub(data, "DATA", bb.array());
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(""));
        subs.write(data.toByteArray(), 0, data.size());
        sub(subs, "RGNN", str("Bitter Coast"));
        byte[] cell = record("CELL", subs.toByteArray());

        EsmFile file = load();
        EsmFile.LoadedCell loaded = EsmFile.loadExterior(
                new EsmReader(concat(record("TES3", new byte[0]), cell)), -2, -9);
        assertNotNull(loaded);
        assertEquals("Bitter Coast", loaded.region);
        assertNotNull(file);
    }
}
