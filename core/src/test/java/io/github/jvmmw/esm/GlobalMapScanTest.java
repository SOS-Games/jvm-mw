package io.github.jvmmw.esm;

import io.github.jvmmw.resource.TestData;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real-data scan behind the global map (EsmFile.scanGlobalMap).
 * Guarded on the game data being present, like the other
 * data-backed tests. Expected values come from the shipped
 * Morrowind.esm geography: Seyda Neen cell (-2,-9) is named and
 * its WNAM spans sea level (min -21, max 3 measured from the
 * file); deep-sea cell (23,5) is all -128.
 */
class GlobalMapScanTest {
    @Test
    void scanFindsCellsAndWnam() throws Exception {
        Assumptions.assumeTrue(Files.exists(TestData.esmPath()), "Morrowind.esm not present");
        EsmFile.GlobalMapScan scan = EsmFile.scanGlobalMap(EsmReader.open(TestData.esmPath()));

        assertTrue(scan.exteriorCells().length > 1000,
            "expected the full exterior grid, got " + scan.exteriorCells().length);
        assertTrue(scan.wnamByCell().size() > 1000,
            "expected WNAM for most land cells, got " + scan.wnamByCell().size());

        GlobalMapImage.Bounds bounds = GlobalMapImage.boundsOf(scan.exteriorCells());
        assertNotNull(bounds);
        assertTrue(bounds.contains(-2, -9));
        // Shipped Morrowind.esm exterior extent (measured).
        assertEquals(-18, bounds.minX());
        assertEquals(23, bounds.maxX());
        assertEquals(-19, bounds.minY());
        assertEquals(27, bounds.maxY());

        assertEquals("Seyda Neen", scan.exteriorNames().get(GlobalMapImage.cellKey(-2, -9)));

        byte[] seydaneen = scan.wnamByCell().get(GlobalMapImage.cellKey(-2, -9));
        assertNotNull(seydaneen);
        assertEquals(LandRecord.NUM_WNAM, seydaneen.length);
        int min = 127;
        int max = -128;
        for (byte b : seydaneen) {
            min = Math.min(min, b);
            max = Math.max(max, b);
        }
        assertEquals(-21, min);
        assertEquals(3, max);

        byte[] deepSea = scan.wnamByCell().get(GlobalMapImage.cellKey(23, 5));
        assertNotNull(deepSea);
        for (byte b : deepSea) {
            assertEquals(-128, b);
        }
    }
}
