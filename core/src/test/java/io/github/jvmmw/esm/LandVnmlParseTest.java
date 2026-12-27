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
 * LAND VNML/VCLR/DATA retention from hand-built plugin bytes. No game
 * data needed. VNML is 65x65x3 signed bytes and VCLR 65x65x3 unsigned
 * bytes (not floats); absent or short payloads leave the fields null
 * and keep the land.
 *
 * OpenMW anchors @ f4bec41: components/esm3/loadland.cpp:74-76 (DATA
 * flags), :102-126 (header-load skip), :312-313 (VNML lazy load),
 * :351-352 (VCLR lazy load); components/esm3/landrecorddata.hpp:28-29
 * (mNormals int8), :36-37 (mColours uint8); components/esm3/loadland.hpp:69-74
 * (flag bits).
 */
class LandVnmlParseTest {
    private static final int GX = 3;
    private static final int GY = -7;
    private static final int VERTEX_BYTES = 65 * 65 * 3;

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

    private static byte[] subBytes(String name, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(data.length).array(), 0, 4);
        out.write(data, 0, data.length);
        return out.toByteArray();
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

    private static byte[] intv(int gx, int gy) {
        return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(gx).putInt(gy).array();
    }

    private static byte[] dataFlag(int flags) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(flags).array();
    }

    /** VHGT with offset 0 and every delta 0: all 4225 heights decode to 0. */
    private static byte[] vhgtZero() {
        return ByteBuffer.allocate(4 + LandRecord.NUM_VERTS).order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(0f).array();
    }

    /** Signed cycle: element i is (i % 7) - 3, spanning -3..3. */
    private static byte[] normalsPattern(int length) {
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) {
            data[i] = (byte) ((i % 7) - 3);
        }
        return data;
    }

    /** Unsigned cycle: element i is i % 256. */
    private static byte[] colorsPattern(int length) {
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) {
            data[i] = (byte) (i % 256);
        }
        return data;
    }

    private static byte[] wnamPattern() {
        byte[] data = new byte[LandRecord.NUM_WNAM];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) (i - 40);
        }
        return data;
    }

    private static LandRecord loadLand(byte[]... subs) {
        byte[] data = concat(record("TES3", new byte[0]), record("LAND", concat(subs)));
        EsmFile file = EsmFile.load(new EsmReader(data));
        return file.lands.get(EsmFile.gridKey(GX, GY));
    }

    @Test
    void t1FullLandRetainsVnmlVclrFlagsAndHeights() {
        // Hand-computed spots: normals cycle (i%7)-3 -> [0]=-3, [1]=-2,
        // [6]=3, [7]=-3, [12674]=1 (12674%7=4). Colors cycle i%256 ->
        // [200]=200 unsigned, [12674]=130 (49*256=12544, 12674-12544=130).
        // DATA=7 (all three flag bits), VHGT zero -> every height 0.
        LandRecord land = loadLand(
            subBytes("INTV", intv(GX, GY)),
            subBytes("DATA", dataFlag(7)),
            subBytes("VNML", normalsPattern(VERTEX_BYTES)),
            subBytes("VHGT", vhgtZero()),
            subBytes("WNAM", wnamPattern()),
            subBytes("VCLR", colorsPattern(VERTEX_BYTES)));

        assertNotNull(land);
        assertEquals(GX, land.gridX);
        assertEquals(GY, land.gridY);
        assertEquals(7, land.flags);
        assertEquals(12675, LandRecord.NUM_NORMALS);
        assertEquals(12675, LandRecord.NUM_COLORS);
        assertNotNull(land.normals);
        assertEquals(12675, land.normals.length);
        assertEquals(-3, land.normals[0]);
        assertEquals(-2, land.normals[1]);
        assertEquals(3, land.normals[6]);
        assertEquals(-3, land.normals[7]);
        assertEquals(1, land.normals[12674]);
        assertNotNull(land.colors);
        assertEquals(12675, land.colors.length);
        assertEquals(0, land.colors[0] & 0xFF);
        assertEquals(200, land.colors[200] & 0xFF);
        assertEquals(130, land.colors[12674] & 0xFF);
        assertEquals(0f, land.height(0, 0), 0f);
        assertEquals(0f, land.height(64, 64), 0f);
        assertEquals(81, land.wnam.length);
        assertEquals(-40, land.wnam[0]);
        assertEquals(0, land.wnam[40]);
        assertEquals(40, land.wnam[80]);
    }

    @Test
    void t2AbsentVnmlVclrStayNullAndFlagsZero() {
        LandRecord land = loadLand(
            subBytes("INTV", intv(GX, GY)),
            subBytes("VHGT", vhgtZero()));

        assertNotNull(land);
        assertNull(land.normals);
        assertNull(land.colors);
        assertEquals(0, land.flags);
        assertEquals(0f, land.height(0, 0), 0f);
    }

    @Test
    void t3ShortVnmlDropsFieldKeepsLandHeightsAndColors() {
        // VNML declares only 100 of 12675 bytes: fail open, later subs
        // (VHGT heights, VCLR) must still parse.
        LandRecord land = loadLand(
            subBytes("INTV", intv(GX, GY)),
            subBytes("DATA", dataFlag(3)),
            subBytes("VNML", normalsPattern(100)),
            subBytes("VHGT", vhgtZero()),
            subBytes("VCLR", colorsPattern(VERTEX_BYTES)));

        assertNotNull(land);
        assertEquals(3, land.flags);
        assertNull(land.normals);
        assertNotNull(land.colors);
        assertEquals(200, land.colors[200] & 0xFF);
        assertEquals(0f, land.height(32, 17), 0f);
    }

    @Test
    void t4ShortVclrDropsFieldKeepsLandAndNormals() {
        LandRecord land = loadLand(
            subBytes("INTV", intv(GX, GY)),
            subBytes("DATA", dataFlag(3)),
            subBytes("VNML", normalsPattern(VERTEX_BYTES)),
            subBytes("VHGT", vhgtZero()),
            subBytes("VCLR", colorsPattern(10)));

        assertNotNull(land);
        assertNull(land.colors);
        assertNotNull(land.normals);
        assertEquals(3, land.normals[6]);
        assertEquals(0f, land.height(0, 0), 0f);
    }

    @Test
    void t5OversizeVnmlReadsPrefixSkipsRestStaysInSync() {
        // 10 trailing junk bytes past the 12675 needed: read the prefix,
        // skip the rest, VHGT/VCLR after it still decode.
        byte[] oversize = concat(normalsPattern(VERTEX_BYTES), new byte[10]);
        LandRecord land = loadLand(
            subBytes("INTV", intv(GX, GY)),
            subBytes("VNML", oversize),
            subBytes("VHGT", vhgtZero()),
            subBytes("VCLR", colorsPattern(VERTEX_BYTES)));

        assertNotNull(land);
        assertEquals(12675, land.normals.length);
        assertEquals(1, land.normals[12674]);
        assertEquals(0f, land.height(64, 64), 0f);
        assertEquals(200, land.colors[200] & 0xFF);
    }

    @Test
    void t6ShortDataFlagSubKeepsLandFlagsZero() {
        LandRecord land = loadLand(
            subBytes("INTV", intv(GX, GY)),
            subBytes("DATA", new byte[] {7, 0}),
            subBytes("VHGT", vhgtZero()));

        assertNotNull(land);
        assertEquals(0, land.flags);
        assertEquals(0f, land.height(0, 0), 0f);
    }
}
