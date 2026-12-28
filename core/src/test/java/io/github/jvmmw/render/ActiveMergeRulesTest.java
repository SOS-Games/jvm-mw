package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.math.Vector3;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * BH W2 headless rows for lever 1's first slice (merge statics beyond
 * the far groups: outermost active ring, benign STATs only; BJ W3
 * adds benign ACTI (script-less, non-bed) rows and the hidden-carrier
 * pick-box seam).
 * Pure seams: {@link ActiveMergeRules} gate/ring/ref predicates and
 * {@code CellSceneBuilder.FarMerger} merged-geometry equivalence vs the
 * unmerged per-instance transforms. GL emission, carrier collision
 * cooking, and shot-mode checks stay owed (no fps claims here).
 *
 * <p>Gate-off identity: with the gate absent/off, {@code parseGate} is
 * false and {@code eligible} is false for every input below, so the
 * builder path never queues and placement is unchanged.
 */
class ActiveMergeRulesTest {

    @Test
    void gateOffUnlessExplicitOneOrTrue() {
        assertFalse(ActiveMergeRules.parseGate(null));
        assertFalse(ActiveMergeRules.parseGate(""));
        assertFalse(ActiveMergeRules.parseGate("0"));
        assertFalse(ActiveMergeRules.parseGate("false"));
        assertFalse(ActiveMergeRules.parseGate("2"));
        assertFalse(ActiveMergeRules.parseGate("yes"));
        assertTrue(ActiveMergeRules.parseGate("1"));
        assertTrue(ActiveMergeRules.parseGate("true"));
        assertTrue(ActiveMergeRules.parseGate("TRUE"));
    }

    @Test
    void eligibleOnlyOuterActiveRingBenignStat() {
        // Happy row: gate on, exterior, active tile, outermost ring (2 of radius 2).
        assertTrue(ActiveMergeRules.eligible(true, false, false, 2, 2, true, false, false));
        // Gate off is always ineligible (the byte-identical-off seam).
        assertFalse(ActiveMergeRules.eligible(false, false, false, 2, 2, true, false, false));
        // Inner rings stay individual in this slice.
        assertFalse(ActiveMergeRules.eligible(true, false, false, 1, 2, true, false, false));
        assertFalse(ActiveMergeRules.eligible(true, false, false, 0, 2, true, false, false));
        // Far tiles keep the existing far-chunk path; interiors are out of scope.
        assertFalse(ActiveMergeRules.eligible(true, false, true, 2, 2, true, false, false));
        assertFalse(ActiveMergeRules.eligible(true, true, false, 2, 2, true, false, false));
        // benignRecord=false rows (DOOR/CONT/actors, scripted/bed ACTI) stay individual.
        assertFalse(ActiveMergeRules.eligible(true, false, false, 2, 2, false, false, false));
        // Taken/book and scripted/moving refs stay individual.
        assertFalse(ActiveMergeRules.eligible(true, false, false, 2, 2, true, true, false));
        assertFalse(ActiveMergeRules.eligible(true, false, false, 2, 2, true, false, true));
        // Degenerate radius: no outer ring exists.
        assertFalse(ActiveMergeRules.eligible(true, false, false, 0, 0, true, false, false));
    }

    @Test
    void chebyshevRingMath() {
        assertEquals(0, ActiveMergeRules.chebyshev(0, 0));
        assertEquals(2, ActiveMergeRules.chebyshev(-2, 1));
        assertEquals(3, ActiveMergeRules.chebyshev(1, -3));
        assertEquals(2, ActiveMergeRules.chebyshev(2, 2));
    }

    @Test
    void mergeableRecordMatrix() {
        // STAT arm unchanged (BH): record-only; a scripted STAT still
        // falls to livePose in eligible (composition row below).
        assertTrue(ActiveMergeRules.mergeableRecord("STAT", false, false));
        assertTrue(ActiveMergeRules.mergeableRecord("STAT", true, false));
        // Benign ACTI joins; scripted or bed ACTI stays individual.
        assertTrue(ActiveMergeRules.mergeableRecord("ACTI", false, false));
        assertFalse(ActiveMergeRules.mergeableRecord("ACTI", true, false));
        assertFalse(ActiveMergeRules.mergeableRecord("ACTI", false, true));
        assertFalse(ActiveMergeRules.mergeableRecord("ACTI", true, true));
        // Door-adjacent/interactive and every other record stays individual.
        assertFalse(ActiveMergeRules.mergeableRecord("DOOR", false, false));
        assertFalse(ActiveMergeRules.mergeableRecord("CONT", false, false));
        assertFalse(ActiveMergeRules.mergeableRecord("MISC", false, false));
        assertFalse(ActiveMergeRules.mergeableRecord("WEAP", false, false));
        assertFalse(ActiveMergeRules.mergeableRecord(null, false, false));
        assertFalse(ActiveMergeRules.mergeableRecord("", false, false));
    }

    @Test
    void eligibleBenignActiOuterRingOnly() {
        boolean benignActi = ActiveMergeRules.mergeableRecord("ACTI", false, false);
        // Happy row: same outermost-ring/barrier matrix as STAT.
        assertTrue(ActiveMergeRules.eligible(true, false, false, 2, 2, benignActi, false, false));
        // Gate off is always ineligible, ACTI included (byte-identical-off seam).
        assertFalse(ActiveMergeRules.eligible(false, false, false, 2, 2, benignActi, false, false));
        assertFalse(ActiveMergeRules.eligible(true, false, false, 1, 2, benignActi, false, false));
        assertFalse(ActiveMergeRules.eligible(true, true, false, 2, 2, benignActi, false, false));
        assertFalse(ActiveMergeRules.eligible(true, false, true, 2, 2, benignActi, false, false));
        // Scripted ACTI (record arm) and bed ACTI (record arm) stay individual.
        assertFalse(ActiveMergeRules.eligible(true, false, false, 2, 2,
            ActiveMergeRules.mergeableRecord("ACTI", true, false), false, false));
        assertFalse(ActiveMergeRules.eligible(true, false, false, 2, 2,
            ActiveMergeRules.mergeableRecord("ACTI", false, true), false, false));
        // livePose arm also excludes a scripted ACTI in composition.
        assertFalse(ActiveMergeRules.eligible(true, false, false, 2, 2, benignActi, false, true));
        // Scripted STAT composition: record arm passes, livePose excludes.
        assertFalse(ActiveMergeRules.eligible(true, false, false, 2, 2,
            ActiveMergeRules.mergeableRecord("STAT", true, false), false, true));
        assertTrue(ActiveMergeRules.eligible(true, false, false, 2, 2,
            ActiveMergeRules.mergeableRecord("STAT", true, false), false, false));
    }

    @Test
    void hiddenCarrierKeepsPickBoxStrippedLosesIt() {
        // Headless seam for the BJ W3 flush choice: nearestActi raycasts
        // carrier.collectAabb. Posed CPU verts expand the box with no GL
        // mesh, and collectAabb ignores SceneNode.visible, so hiding an
        // ACTI carrier (draw walks skip it) keeps its activation pick
        // while the STAT strip empties the box.
        MeshInstance mi = new MeshInstance(null);
        mi.workVerts = new float[]{0f, 0f, 0f, 2f, 0f, 0f, 0f, 3f, 0f};
        SceneNode carrier = new SceneNode();
        carrier.meshes.add(mi);
        carrier.updateWorld(new Matrix4());
        BoundingBox box = new BoundingBox();
        box.inf();
        carrier.collectAabb(box);
        assertTrue(box.isValid());
        assertEquals(0f, box.min.x, 0f);
        assertEquals(3f, box.max.y, 0f);
        carrier.visible = false;
        box.inf();
        carrier.collectAabb(box);
        assertTrue(box.isValid());
        carrier.meshes.clear();
        box.inf();
        carrier.collectAabb(box);
        assertFalse(box.isValid());
    }

    @Test
    void mergedVertsEqualPerInstanceTransforms() {
        // Fixture template: one triangle, position + unit-X normal, tail sentinels.
        int s = MeshGpu.STRIDE_FLOATS;
        float[][] pos = {{1f, 2f, 3f}, {4f, 5f, 6f}, {7f, 8f, 9f}};
        float[] verts = new float[3 * s];
        for (int v = 0; v < 3; v++) {
            int o = v * s;
            verts[o] = pos[v][0];
            verts[o + 1] = pos[v][1];
            verts[o + 2] = pos[v][2];
            verts[o + 3] = 1f;
            verts[o + 4] = 0f;
            verts[o + 5] = 0f;
            for (int a = 6; a < s; a++) {
                verts[o + a] = 100f + a;
            }
        }
        short[] idx = {0, 1, 2};
        Matrix4[] placements = {
            new Matrix4().setToTranslation(100f, 0f, 0f),
            new Matrix4().setToRotation(new Vector3(0, 0, 1), 90f).mul(
                new Matrix4().setToTranslation(0f, 50f, 0f)),
        };
        CellSceneBuilder.FarMerger merger = new CellSceneBuilder.FarMerger();
        for (Matrix4 m : placements) {
            assertTrue(merger.tryAppend(verts, idx, m));
        }
        // Counts and index offsets: two whole templates, second rebased by 3.
        assertEquals(6, merger.vertCount);
        assertEquals(6, merger.indexCount);
        assertEquals(0, merger.indices[0]);
        assertEquals(1, merger.indices[1]);
        assertEquals(2, merger.indices[2]);
        assertEquals(3, merger.indices[3]);
        assertEquals(4, merger.indices[4]);
        assertEquals(5, merger.indices[5]);
        // Vertex equivalence: each merged vertex equals the template vertex
        // transformed by its own placement only (no cross-instance mixing,
        // tail attributes copied verbatim, normals rotated by the upper 3x3).
        Vector3 expected = new Vector3();
        for (int inst = 0; inst < placements.length; inst++) {
            for (int v = 0; v < 3; v++) {
                int d = (inst * 3 + v) * s;
                expected.set(pos[v][0], pos[v][1], pos[v][2]).mul(placements[inst]);
                assertEquals(expected.x, merger.verts[d], 1e-4f);
                assertEquals(expected.y, merger.verts[d + 1], 1e-4f);
                assertEquals(expected.z, merger.verts[d + 2], 1e-4f);
                for (int a = 6; a < s; a++) {
                    assertEquals(verts[v * s + a], merger.verts[d + a], 0f);
                }
            }
        }
        // Second placement rotates 90 degrees about Z: normal (1,0,0) -> (0,1,0).
        assertEquals(0f, merger.verts[3 * s + 3], 1e-4f);
        assertEquals(1f, merger.verts[3 * s + 4], 1e-4f);
        assertEquals(0f, merger.verts[3 * s + 5], 1e-4f);
    }
}
