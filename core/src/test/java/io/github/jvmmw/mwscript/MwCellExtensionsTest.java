package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cell keywords/ids from extensions0.cpp:79-96 and opcodes.hpp:75-87 @ f4bec41. */
class MwCellExtensionsTest {

    private static final class FakeCell implements CellExtensions.Callbacks {
        boolean inCell = true;
        boolean exterior;
        boolean hasWater;
        float waterLevel;
        String teleportedRef;
        int adjustments;
        String exteriorFound = "";
        String interiorFound = "";

        @Override public boolean isPlayerInCell() { return inCell; }
        @Override public boolean isPlayerCellExterior() { return exterior; }
        @Override public boolean playerCellHasWater() { return hasWater; }
        @Override public float getPlayerCellWaterLevel() { return waterLevel; }
        @Override public String getPlayerCellName() { return "Vivec, Fred's House"; }
        @Override public String findExteriorPosition(String cell, float[] out) { return exteriorFound; }
        @Override public String findInteriorPosition(String cell, float[] out) { return interiorFound; }
        @Override public void teleport(String refId, float[] position) { teleportedRef = refId; }
        @Override public void adjustPosition() { adjustments++; }
        @Override public void setPlayerCellWaterLevel(float level) { waterLevel = level; }
    }

    private static CellExtensions.Keyword keyword(String name) {
        for (CellExtensions.Keyword keyword : CellExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    @Test
    void keywordTablesMatchOpenMW() {
        assertEquals("S", keyword("coc").args);
        assertEquals(0x2000026, keyword("coc").code);
        assertEquals(0x2000026, keyword("centeroncell").code);
        assertEquals("ll", keyword("coe").args);
        assertEquals(0x2000226, keyword("coe").code);
        assertEquals('f', keyword("getwaterlevel").returnType);
        assertEquals(12, CellExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        // cellextensions.cpp:247-259: ten segment5 installs, no segment3.
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        CellExtensions.installOpcodes(segment5, segment3);
        assertEquals(10, segment5.size());
        assertEquals(0, segment3.size());
    }

    @Test
    void indexToPositionCentresOnCellSize() {
        // util.cpp indexToPosition(centre): x = 8192*2 + 8192/2 = 16384 + 4096 = 20480;
        // y = 8192*(-1) + 4096 = -4096.
        float[] pos = CellExtensions.indexToPosition(2, -1);
        assertEquals(20480f, pos[0]);
        assertEquals(-4096f, pos[1]);
    }

    @Test
    void getWaterLevelBranchesMatchOpenMW() {
        // cellextensions.cpp:186-198: no cell -> 0; exterior -> 0 (vanilla oddity);
        // interior with water -> level; interior without -> -Float.MAX_VALUE ("-max").
        FakeCell fake = new FakeCell();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());

        fake.inCell = false;
        new CellExtensions.OpGetWaterLevel(fake).execute(runtime);
        assertEquals(0f, runtime.get(0).floatValue);
        runtime.pop();

        fake.inCell = true;
        fake.exterior = true;
        new CellExtensions.OpGetWaterLevel(fake).execute(runtime);
        assertEquals(0f, runtime.get(0).floatValue);
        runtime.pop();

        fake.exterior = false;
        fake.hasWater = true;
        fake.waterLevel = 123.5f;
        new CellExtensions.OpGetWaterLevel(fake).execute(runtime);
        assertEquals(123.5f, runtime.get(0).floatValue);
        runtime.pop();

        fake.hasWater = false;
        new CellExtensions.OpGetWaterLevel(fake).execute(runtime);
        assertEquals(-Float.MAX_VALUE, runtime.get(0).floatValue);
    }

    @Test
    void cocFallsThroughExteriorInteriorThenThrows() {
        // cellextensions.cpp:97-109: exterior hit teleports + adjusts; interior hit teleports
        // only; neither throws "Cell <name> is not found".
        FakeCell fake = new FakeCell();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "Vivec");

        fake.exteriorFound = "ext-ref";
        runtime.push(0);
        new CellExtensions.OpCOC(fake).execute(runtime);
        assertEquals("ext-ref", fake.teleportedRef);
        assertEquals(1, fake.adjustments);

        fake.exteriorFound = "";
        fake.interiorFound = "int-ref";
        fake.adjustments = 0;
        runtime.push(0);
        new CellExtensions.OpCOC(fake).execute(runtime);
        assertEquals("int-ref", fake.teleportedRef);
        assertEquals(0, fake.adjustments);

        fake.interiorFound = "";
        runtime.push(0);
        RuntimeException thrown = assertThrows(RuntimeException.class,
            () -> new CellExtensions.OpCOC(fake).execute(runtime));
        assertEquals("Cell Vivec is not found", thrown.getMessage());
    }

    @Test
    void getPCCellIsCaseInsensitivePrefixMatch() {
        // cellextensions.cpp:174-177: ciCompareLen(name, current, name.length()) == 0,
        // so "vivec" (5 chars) matches the prefix of "Vivec, Fred's House".
        FakeCell fake = new FakeCell();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "vivec", "balmora");
        runtime.push(0);
        new CellExtensions.OpGetPCCell(fake).execute(runtime);
        assertEquals(1, runtime.get(0).intValue);
        runtime.push(1);
        new CellExtensions.OpGetPCCell(fake).execute(runtime);
        assertEquals(0, runtime.get(0).intValue);
        // ciCompareLen("abc","ABD",2): pairs match after lowering and len hits 0 -> 0.
        assertEquals(0, CellExtensions.ciCompareLen("abc", "ABD", 2));
        // Full-length compare differs at 'c' vs 'd' -> negative.
        assertTrue(CellExtensions.ciCompareLen("abc", "abD", 3) < 0);
    }

    @Test
    void setWaterLevelRejectsExteriorCells() {
        // cellextensions.cpp:216-217.
        FakeCell fake = new FakeCell();
        fake.exterior = true;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        runtime.push(10f);
        RuntimeException thrown = assertThrows(RuntimeException.class,
            () -> new CellExtensions.OpSetWaterLevel(fake).execute(runtime));
        assertEquals("Can't set water level in exterior cell", thrown.getMessage());
    }
}
