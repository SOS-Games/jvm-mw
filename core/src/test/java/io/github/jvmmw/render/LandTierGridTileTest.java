package io.github.jvmmw.render;

import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.LandRecord;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stride-8 engagement through GridTile (batch BG W1): a tile's tier and
 * fineEdges round-trip through the LandMesh slot codec, legacy
 * boolean-only tiles keep their exact v1 slots, and the tier prepare
 * path fills the stride-8 slot. Headless CPU builders only; no GL or
 * frame-rate claims. Visual/pop validation is owed separately.
 */
class LandTierGridTileTest {
    private static EsmFile.GridTile tile(LandMesh.Tier tier, boolean coarse, int fineEdges) {
        EsmFile.GridTile tile = new EsmFile.GridTile();
        tile.tier = tier;
        tile.coarse = coarse;
        tile.fineEdges = fineEdges;
        return tile;
    }

    @Test
    void slotRoundTripsThroughGridTile() {
        for (LandMesh.Tier tier : LandMesh.Tier.values()) {
            for (int fe = 0; fe < 16; fe++) {
                EsmFile.GridTile tile = tile(tier, tier != LandMesh.Tier.FINE, fe);
                int slot = LandMesh.slotFor(tile.effectiveTier(), tile.fineEdges);
                assertEquals(tier, LandMesh.tierOfSlot(slot),
                    "tier of slot " + slot + " for " + tier + "/" + fe);
                int wantFe = tier == LandMesh.Tier.FINE ? 0 : fe;
                assertEquals(wantFe, LandMesh.fineEdgesOfSlot(slot),
                    "fineEdges of slot " + slot + " for " + tier + "/" + fe);
            }
        }
    }

    @Test
    void legacyBooleanTilesKeepV1Slots() {
        // Tiles with no explicit tier (built outside buildExteriorGrid)
        // must land in exactly the pre-wiring slots: 0 fine, 16|fe coarse-4.
        for (int fe = 0; fe < 16; fe++) {
            assertEquals(0, LandMesh.slotFor(tile(null, false, fe).effectiveTier(), fe));
            assertEquals(16 + fe, LandMesh.slotFor(tile(null, true, fe).effectiveTier(), fe));
        }
    }

    @Test
    void prepareThroughTileFillsTierSlot() {
        LandRecord land8 = LandRecord.flat(71, 70);
        EsmFile.GridTile coarse8 = tile(LandMesh.Tier.COARSE8, true, LandMesh.EDGE_WEST);
        assertFalse(LandMesh.ready(land8, coarse8.effectiveTier(), coarse8.fineEdges));
        LandMesh.prepare(land8, coarse8.effectiveTier(), coarse8.fineEdges, null);
        assertTrue(LandMesh.ready(land8, coarse8.effectiveTier(), coarse8.fineEdges));
        assertTrue(LandMesh.ready(land8, LandMesh.Tier.COARSE8, LandMesh.EDGE_WEST));
        // The stride-8 slot is not the boolean coarse-4 slot.
        assertFalse(LandMesh.ready(land8, true, LandMesh.EDGE_WEST));
        assertFalse(LandMesh.ready(land8, LandMesh.Tier.COARSE4, LandMesh.EDGE_WEST));

        LandRecord land4 = LandRecord.flat(73, 70);
        EsmFile.GridTile coarse4 = tile(LandMesh.Tier.COARSE4, true, LandMesh.EDGE_WEST);
        LandMesh.prepare(land4, coarse4.effectiveTier(), coarse4.fineEdges, null);
        assertTrue(LandMesh.ready(land4, LandMesh.Tier.COARSE4, LandMesh.EDGE_WEST));
        // FINE/COARSE4 tiles keep the byte-identical boolean path.
        assertTrue(LandMesh.ready(land4, true, coarse4.fineEdges));
        assertFalse(LandMesh.ready(land4, LandMesh.Tier.COARSE8, LandMesh.EDGE_WEST));
    }
}
