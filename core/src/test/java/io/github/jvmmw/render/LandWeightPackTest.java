package io.github.jvmmw.render;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Merged land weight packing rows. Samples are the 17x17 grid-point
 * list from attach() (BLENDMAP_SIZE squared, neighbor texels included
 * at the edges), and the weight image is 17x17, so sample t lands at
 * texel t — the same layout the unmerged blendmaps use.
 */
class LandWeightPackTest {

    private static List<String> samples17(String west, String east) {
        List<String> samples = new ArrayList<>(289);
        for (int y = 0; y < 17; y++) {
            for (int x = 0; x < 17; x++) {
                samples.add(x < 8 ? west : east);
            }
        }
        return samples;
    }

    @Test
    void packsGridPointsIntoMatchingTexels() {
        LandMesh.WeightPack pack = LandMesh.packWeights(
            samples17("a", "b"), List.of("a", "b"), 0);
        // Sample (3, 2): texel 2*17+3 = 37, channel 0 (layer a).
        assertEquals((byte) 255, pack.low[37 * 4]);
        // Sample (0, 1): texel 17, channel 0.
        assertEquals((byte) 255, pack.low[17 * 4]);
        // Sample (16, 15): texel 15*17+16 = 271, channel 1 (layer b).
        assertEquals((byte) 255, pack.low[271 * 4 + 1]);
        assertEquals((byte) 0, pack.low[271 * 4]);
        // High map stays empty for a two-layer chunk.
        assertEquals((byte) 0, pack.high[37 * 4]);
    }

    @Test
    void packsSecondChunkIntoLowChannels() {
        List<String> layers = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            layers.add("l" + i);
        }
        List<String> samples = new ArrayList<>(289);
        for (int i = 0; i < 289; i++) {
            samples.add("l8");
        }
        LandMesh.WeightPack pack = LandMesh.packWeights(samples, layers, 8);
        // Layer 8 is local 0 of the second chunk: low channel 0.
        assertEquals((byte) 255, pack.low[0]);
        assertEquals((byte) 255, pack.low[(16 * 17 + 16) * 4]);
        assertEquals((byte) 0, pack.low[1]);
        assertEquals((byte) 0, pack.high[0]);
    }
}
