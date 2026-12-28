package io.github.jvmmw.esm;

import io.github.jvmmw.render.LandMesh;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stride-8 tier engagement wiring (batch BG W1): EsmFile assigns land
 * tiers by Chebyshev ring at tile build, derives the legacy coarse flag,
 * and flags edges facing a strictly finer neighbour. Headless pure
 * logic; no GL or frame-rate claims. Visual/pop validation of stride-8
 * tiles is owed separately.
 */
class GridTileTierTest {
    private static Map<Long, EsmFile.GridTile> grid(int farRadius, int radius) {
        List<EsmFile.GridTile> tiles = new ArrayList<>();
        for (int x = -farRadius; x <= farRadius; x++) {
            for (int y = -farRadius; y <= farRadius; y++) {
                EsmFile.GridTile tile = new EsmFile.GridTile();
                tile.gridX = x;
                tile.gridY = y;
                tiles.add(tile);
            }
        }
        EsmFile.assignTiers(tiles, 0, 0, radius);
        Map<Long, EsmFile.GridTile> byKey = new HashMap<>();
        for (EsmFile.GridTile tile : tiles) {
            byKey.put(key(tile.gridX, tile.gridY), tile);
        }
        return byKey;
    }

    private static long key(int x, int y) {
        return ((long) x << 32) | (y & 0xffffffffL);
    }

    private static EsmFile.GridTile at(Map<Long, EsmFile.GridTile> byKey, int x, int y) {
        return byKey.get(key(x, y));
    }

    @Test
    void ringBoundariesAtDefaultRadius() {
        // Radius 2: fine through Chebyshev 3, coarse-4 at 4..7, coarse-8 from 8.
        Map<Long, EsmFile.GridTile> tiles = grid(9, 2);
        assertEquals(LandMesh.Tier.FINE, at(tiles, 0, 0).tier);
        assertEquals(LandMesh.Tier.FINE, at(tiles, 3, 0).tier);
        assertEquals(LandMesh.Tier.FINE, at(tiles, -3, 3).tier);
        assertEquals(LandMesh.Tier.COARSE4, at(tiles, 4, 0).tier);
        assertEquals(LandMesh.Tier.COARSE4, at(tiles, 7, 7).tier);
        assertEquals(LandMesh.Tier.COARSE4, at(tiles, -7, 5).tier);
        assertEquals(LandMesh.Tier.COARSE8, at(tiles, 8, 0).tier);
        assertEquals(LandMesh.Tier.COARSE8, at(tiles, 8, -8).tier);
        assertEquals(LandMesh.Tier.COARSE8, at(tiles, -9, 9).tier);
    }

    @Test
    void coarseFlagDerivedFromTier() {
        Map<Long, EsmFile.GridTile> tiles = grid(9, 2);
        assertFalse(at(tiles, 0, 0).coarse);
        assertFalse(at(tiles, 3, 3).coarse);
        assertTrue(at(tiles, 4, 0).coarse);
        assertTrue(at(tiles, 8, 0).coarse);
        for (EsmFile.GridTile tile : tiles.values()) {
            assertEquals(tile.tier != LandMesh.Tier.FINE, tile.coarse,
                "coarse derived from tier at " + tile.gridX + "," + tile.gridY);
            assertEquals(tile.tier, tile.effectiveTier());
        }
    }

    @Test
    void fineEdgesFlagBordersTowardFinerNeighbourOnly() {
        Map<Long, EsmFile.GridTile> tiles = grid(9, 2);
        // Coarse-4 facing fine across the west edge (phase 63 behaviour).
        assertEquals(LandMesh.EDGE_WEST, at(tiles, 4, 0).fineEdges);
        // Coarse-8 facing coarse-4 across the west edge (batch BG widening).
        assertEquals(LandMesh.EDGE_WEST, at(tiles, 8, 0).fineEdges);
        // Same-tier neighbours are never flagged.
        assertEquals(0, at(tiles, 5, 0).fineEdges);
        assertEquals(0, at(tiles, 9, 0).fineEdges);
        // A coarse tile facing a coarser neighbour is not flagged there.
        assertEquals(0, at(tiles, 7, 0).fineEdges & LandMesh.EDGE_EAST);
        // Fine tiles are never flagged, even against coarse neighbours.
        assertEquals(0, at(tiles, 3, 0).fineEdges);
        assertEquals(0, at(tiles, 0, 0).fineEdges);
    }

    @Test
    void adjacentTiersDifferByAtMostOneStep() {
        // Ring property LandMesh's border-stride derivation relies on: a
        // coarse-8 tile never sits directly against a fine tile.
        Map<Long, EsmFile.GridTile> tiles = grid(10, EsmFile.CELL_GRID_RADIUS);
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (EsmFile.GridTile tile : tiles.values()) {
            for (int[] d : dirs) {
                EsmFile.GridTile n = at(tiles, tile.gridX + d[0], tile.gridY + d[1]);
                if (n != null) {
                    int step = Math.abs(n.tier.ordinal() - tile.tier.ordinal());
                    assertTrue(step <= 1, "tier jump " + step + " at " + tile.gridX + "," + tile.gridY);
                }
            }
        }
    }

    @Test
    void defaultRadiusTilesUnchanged() {
        // Defaults: radius 2, exteriorViewDistance 7168 < CELL_SIZE 8192, so
        // farRadius = 3 and max Chebyshev is 3 < radius + 2: every tile
        // FINE, coarse false, no fine edges, exactly the pre-wiring result.
        Map<Long, EsmFile.GridTile> tiles = grid(3, EsmFile.CELL_GRID_RADIUS);
        assertEquals(49, tiles.size());
        for (EsmFile.GridTile tile : tiles.values()) {
            assertEquals(LandMesh.Tier.FINE, tile.tier,
                "tier at " + tile.gridX + "," + tile.gridY);
            assertFalse(tile.coarse);
            assertEquals(0, tile.fineEdges);
        }
    }

    @Test
    void effectiveTierFailsOpenToLegacyCoarseFlag() {
        EsmFile.GridTile legacy = new EsmFile.GridTile();
        assertEquals(LandMesh.Tier.FINE, legacy.effectiveTier());
        legacy.coarse = true;
        assertEquals(LandMesh.Tier.COARSE4, legacy.effectiveTier());
        legacy.coarse = false;
        legacy.tier = LandMesh.Tier.COARSE8;
        assertEquals(LandMesh.Tier.COARSE8, legacy.effectiveTier());
    }
}
