package io.github.jvmmw.render;

import io.github.jvmmw.nif.NifKeyMap;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Pure container-morph blend rows for parent edit 4(a):
 * {@code ContainerOpen.blendMorph(base, targets, weights, relativeTargets)}
 * (targets.get(k)/weights[k] are morph k+1; morph 0 is the base verts).
 * No GL, no files, no builder instance; synthetic vert arrays only.
 *
 * <p>Honest limit: parser-over-real-bytes and buildAv wiring need
 * extra-pack fixtures and live scene state - GL-manual (Slice 4
 * close-out steps 1-4). Real sack key values are likewise GL-half:
 * edit-2 verification supplies them; the weight rows below pin only
 * the synthetic timeline shape against the existing keymap interp.
 *
 * <p>Written against the contract signature before parent edit 4(a)
 * lands; this file compiles only once blendMorph exists.
 */
// OpenMW components/nifosg/controller.cpp:234-257 @ f4bec41 (ctor copies mData keyframes per morph)
// OpenMW components/nifosg/controller.cpp:259-286 @ f4bec41 (weights sampled from morph 1; morph 0 skipped)
// OpenMW components/nifosg/nifloader.cpp:1637-1666 @ f4bec41 (vert-count gate)
class ContainerMorphTest {
    @Test
    void absoluteWeightZeroReturnsBaseVerbatim() {
        float[] base = {0f, 10f, 20f, 30f, 40f, 50f};
        float[] target = {100f, 110f, 120f, 130f, 140f, 150f};
        // base + 0*(target-base) = base, per component.
        float[] out = ContainerOpen.blendMorph(base, List.of(target), new float[] {0f}, false);
        assertArrayEquals(new float[] {0f, 10f, 20f, 30f, 40f, 50f}, out, 0f);
        assertNotSame(base, out);
    }

    @Test
    void absoluteWeightOneReturnsTargetVerbatim() {
        float[] base = {0f, 10f, 20f, 30f, 40f, 50f};
        float[] target = {100f, 110f, 120f, 130f, 140f, 150f};
        // base + 1*(target-base) = target, per component.
        float[] out = ContainerOpen.blendMorph(base, List.of(target), new float[] {1f}, false);
        assertArrayEquals(new float[] {100f, 110f, 120f, 130f, 140f, 150f}, out, 0f);
        assertNotSame(target, out);
        assertArrayEquals(new float[] {0f, 10f, 20f, 30f, 40f, 50f}, base, 0f);
    }

    @Test
    void absoluteHalfWeightIsExactMidpoint() {
        float[] base = {0f, 10f, 20f, 30f, 40f, 50f};
        float[] target = {100f, 120f, 140f, 160f, 180f, 200f};
        // Per component: base + 0.5*(target-base):
        //   0+0.5*100=50, 10+0.5*110=65, 20+0.5*120=80,
        //   30+0.5*130=95, 40+0.5*140=110, 50+0.5*150=125.
        float[] out = ContainerOpen.blendMorph(base, List.of(target), new float[] {0.5f}, false);
        assertArrayEquals(new float[] {50f, 65f, 80f, 95f, 110f, 125f}, out, 0f);
        assertArrayEquals(new float[] {0f, 10f, 20f, 30f, 40f, 50f}, base, 0f);
        assertArrayEquals(new float[] {100f, 120f, 140f, 160f, 180f, 200f}, target, 0f);
    }

    @Test
    void absoluteTwoMorphsSumLinearly() {
        float[] base = {1f, 2f, 3f, 4f, 5f, 6f};
        float[] t1 = {3f, 5f, 7f, 9f, 11f, 13f};
        float[] t2 = {9f, 10f, 11f, 12f, 13f, 14f};
        // base + 0.5*(t1-base) + 0.25*(t2-base), per component:
        //   1+0.5*2+0.25*8=4, 2+0.5*3+0.25*8=5.5, 3+0.5*4+0.25*8=7,
        //   4+0.5*5+0.25*8=8.5, 5+0.5*6+0.25*8=10, 6+0.5*7+0.25*8=11.5.
        float[] out = ContainerOpen.blendMorph(base, List.of(t1, t2), new float[] {0.5f, 0.25f}, false);
        assertArrayEquals(new float[] {4f, 5.5f, 7f, 8.5f, 10f, 11.5f}, out, 0f);
        assertArrayEquals(new float[] {1f, 2f, 3f, 4f, 5f, 6f}, base, 0f);
    }

    @Test
    void relativeWeightZeroReturnsBase() {
        float[] base = {0f, 10f, 20f, 30f, 40f, 50f};
        float[] target = {100f, 120f, 140f, 160f, 180f, 200f};
        // base + 0*target = base, per component.
        float[] out = ContainerOpen.blendMorph(base, List.of(target), new float[] {0f}, true);
        assertArrayEquals(new float[] {0f, 10f, 20f, 30f, 40f, 50f}, out, 0f);
        assertNotSame(base, out);
    }

    @Test
    void relativeWeightOneAddsTarget() {
        float[] base = {0f, 10f, 20f, 30f, 40f, 50f};
        float[] target = {100f, 120f, 140f, 160f, 180f, 200f};
        // base + 1*target, per component:
        //   0+100=100, 10+120=130, 20+140=160, 30+160=190, 40+180=220, 50+200=250.
        float[] out = ContainerOpen.blendMorph(base, List.of(target), new float[] {1f}, true);
        assertArrayEquals(new float[] {100f, 130f, 160f, 190f, 220f, 250f}, out, 0f);
        assertArrayEquals(new float[] {0f, 10f, 20f, 30f, 40f, 50f}, base, 0f);
        assertArrayEquals(new float[] {100f, 120f, 140f, 160f, 180f, 200f}, target, 0f);
    }

    @Test
    void relativeHalfWeightAddsHalfTarget() {
        float[] base = {0f, 10f, 20f, 30f, 40f, 50f};
        float[] target = {100f, 120f, 140f, 160f, 180f, 200f};
        // base + 0.5*target, per component:
        //   0+50=50, 10+60=70, 20+70=90, 30+80=110, 40+90=130, 50+100=150.
        float[] out = ContainerOpen.blendMorph(base, List.of(target), new float[] {0.5f}, true);
        assertArrayEquals(new float[] {50f, 70f, 90f, 110f, 130f, 150f}, out, 0f);
    }

    @Test
    void gateMismatchesAndNullsReturnBaseCopy() {
        float[] base = {0f, 10f, 20f, 30f, 40f, 50f};
        float[] target = {100f, 110f, 120f, 130f, 140f, 150f};
        float[] expected = {0f, 10f, 20f, 30f, 40f, 50f};

        // Morph-count mismatch: 2 targets, 1 weight (both branches gate).
        float[] out = ContainerOpen.blendMorph(base, List.of(target, target), new float[] {1f}, false);
        assertArrayEquals(expected, out, 0f);
        assertNotSame(base, out);
        out = ContainerOpen.blendMorph(base, List.of(target, target), new float[] {1f}, true);
        assertArrayEquals(expected, out, 0f);
        assertNotSame(base, out);

        // Vert-count mismatch: target shorter than base; any bad target gates all.
        out = ContainerOpen.blendMorph(base, List.of(new float[] {1f, 2f, 3f}), new float[] {1f}, false);
        assertArrayEquals(expected, out, 0f);
        assertNotSame(base, out);
        out = ContainerOpen.blendMorph(base, List.of(target, new float[] {1f, 2f, 3f}),
            new float[] {0.5f, 0.5f}, false);
        assertArrayEquals(expected, out, 0f);
        assertNotSame(base, out);

        // Nulls: targets, weights, and a null target element all gate, no throw.
        out = ContainerOpen.blendMorph(base, null, new float[] {1f}, false);
        assertArrayEquals(expected, out, 0f);
        assertNotSame(base, out);
        out = ContainerOpen.blendMorph(base, List.of(target), null, false);
        assertArrayEquals(expected, out, 0f);
        assertNotSame(base, out);
        out = ContainerOpen.blendMorph(base, Arrays.<float[]>asList(target, null), new float[] {0.5f, 0.5f}, false);
        assertArrayEquals(expected, out, 0f);
        assertNotSame(base, out);

        // Null base: copy of null is null, no throw (contract gate wording).
        assertNull(ContainerOpen.blendMorph(null, List.of(target), new float[] {1f}, false));
        assertNull(ContainerOpen.blendMorph(null, List.of(target), new float[] {1f}, true));

        assertArrayEquals(expected, base, 0f);
    }

    @Test
    void weightSamplingSyntheticSackTimeline() {
        // Existing keymap kind confirmed at implementation: LINEAR
        // (NifKeyMap.LINEAR=1); interpFloat linearly interpolates
        // v_lo+(v_hi-v_lo)*t between keys and clamps outside the range.
        // Times mirror the sack timeline shape; values are synthetic
        // and distinct (real sack keys unpinned here - GL half).
        NifKeyMap keys = new NifKeyMap();
        keys.interpolation = NifKeyMap.LINEAR;
        keys.stride = 1;
        keys.times = new float[] {0f, 0.4667f, 0.9667f};
        keys.values = new float[] {0f, 0.8f, 1f};

        // Start/stop/middle keys verbatim.
        assertEquals(0f, keys.interpFloat(0f), 1e-6f);
        assertEquals(0.8f, keys.interpFloat(0.4667f), 1e-6f);
        assertEquals(1f, keys.interpFloat(0.9667f), 1e-6f);
        // Mid-leg interpolations:
        //   t=0.23335: 0+(0.8-0)*((0.23335-0)/(0.4667-0)) = 0.8*0.5 = 0.4.
        //   t=0.7167: 0.8+(1-0.8)*((0.7167-0.4667)/(0.9667-0.4667)) = 0.8+0.2*0.5 = 0.9.
        assertEquals(0.4f, keys.interpFloat(0.23335f), 1e-6f);
        assertEquals(0.9f, keys.interpFloat(0.7167f), 1e-6f);
        // Outside the range clamps to the end keys.
        assertEquals(0f, keys.interpFloat(-1f), 1e-6f);
        assertEquals(1f, keys.interpFloat(2f), 1e-6f);
    }
}
