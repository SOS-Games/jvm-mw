package io.github.jvmmw.render;

import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifKeyMap;
import io.github.jvmmw.nif.NiSourceTexture;
import io.github.jvmmw.nif.NiTexturingProperty;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * NiFlipController swap math (nifosg/controller.cpp:29-70,575-586 @
 * f4bec41) and the attach gate (nifloader.cpp:1119-1169 @ f4bec41).
 * The GL half (ForwardRenderer repoints mesh.baseTex, then binds it)
 * needs a GL context and is not exercised here; the headless seam is
 * {@link FlipTextureRules#textureFor} returning -1 to keep the
 * bind-time texture (absent identity), which the renderer honors.
 */
class FlipTextureRulesTest {

    /** FlipControllerStub via reflection: its constructor is package-private to io.github.jvmmw.nif. */
    private static NifFile.FlipControllerStub flip(float delta, float flipStart, float timeStop, int flags) {
        try {
            var ctor = NifFile.FlipControllerStub.class.getDeclaredConstructor(String.class);
            ctor.setAccessible(true);
            NifFile.FlipControllerStub f = ctor.newInstance("NiFlipController");
            f.recordName = "NiFlipController";
            f.delta = delta;
            f.flipStart = flipStart;
            f.timeStop = timeStop;
            f.flags = flags;
            f.frequency = 1f;
            f.phase = 0f;
            return f;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void deltaIndexWrapsPerUpstream() {
        // controller.cpp:581: int(time / delta) % size.
        assertEquals(0, FlipTextureRules.index(0f, 0.5f, 0f, 3));
        assertEquals(1, FlipTextureRules.index(0.5f, 0.5f, 0f, 3));
        assertEquals(2, FlipTextureRules.index(1.0f, 0.5f, 0f, 3));
        assertEquals(0, FlipTextureRules.index(1.5f, 0.5f, 0f, 3));
        assertEquals(2, FlipTextureRules.index(100f, 0.5f, 0f, 3)); // 200 % 3
        // Negative inputs are UB upstream; floorMod stays in range.
        assertEquals(2, FlipTextureRules.index(-0.5f, 0.5f, 0f, 3));
    }

    @Test
    void zeroDeltaUsesInterpolatorValue() {
        // controller.cpp:583: int(interpKey(time)) % size.
        assertEquals(2, FlipTextureRules.index(999f, 0f, 2.7f, 3));
        assertEquals(2, FlipTextureRules.index(0f, 0f, 5.2f, 3)); // 5 % 3
        assertEquals(2, FlipTextureRules.index(0f, 0f, -1.2f, 3)); // floorMod guard
        assertEquals(-1, FlipTextureRules.index(0f, 0.5f, 0f, 0));
        assertEquals(-1, FlipTextureRules.index(0f, 0f, 1f, -1));
    }

    @Test
    void controllerTimeConstantClampsAndScales() {
        // controller.cpp:60-68 (Constant), :31 (frequency/phase).
        assertEquals(1f, FlipTextureRules.controllerTime(0.5f, 1f, 0f, 1f, 2f, 4), 1e-6f);
        assertEquals(2f, FlipTextureRules.controllerTime(3f, 1f, 0f, 1f, 2f, 4), 1e-6f);
        assertEquals(1.5f, FlipTextureRules.controllerTime(1.5f, 1f, 0f, 1f, 2f, 4), 1e-6f);
        assertEquals(1.5f, FlipTextureRules.controllerTime(0.25f, 2f, 1f, 0f, 10f, 4), 1e-6f);
    }

    @Test
    void controllerTimeCyclesAndReverses() {
        // controller.cpp:36-59 over [1, 3].
        assertEquals(1f, FlipTextureRules.controllerTime(5f, 1f, 0f, 1f, 3f, 0), 1e-6f);
        assertEquals(2.5f, FlipTextureRules.controllerTime(4.5f, 1f, 0f, 1f, 3f, 0), 1e-6f);
        assertEquals(1.5f, FlipTextureRules.controllerTime(4.5f, 1f, 0f, 1f, 3f, 2), 1e-6f);
        assertEquals(2.5f, FlipTextureRules.controllerTime(6.5f, 1f, 0f, 1f, 3f, 2), 1e-6f);
        // Degenerate range parks at start.
        assertEquals(2f, FlipTextureRules.controllerTime(9f, 1f, 0f, 2f, 2f, 0), 1e-6f);
    }

    @Test
    void textureForSwapsByDeltaAndWraps() {
        int[] tex = {10, 11, 12};
        NifFile.FlipControllerStub f = flip(0.5f, 0f, 10f, 0); // Cycle over [0, 10]
        assertEquals(10, FlipTextureRules.textureFor(tex, f, 0f, null));
        assertEquals(11, FlipTextureRules.textureFor(tex, f, 0.5f, null));
        assertEquals(12, FlipTextureRules.textureFor(tex, f, 1.0f, null));
        assertEquals(10, FlipTextureRules.textureFor(tex, f, 1.5f, null));
        // Past stop the cycle wraps controller time back into range.
        assertEquals(10, FlipTextureRules.textureFor(tex, f, 10.5f, null));
    }

    @Test
    void textureForZeroDeltaFallsBackToInterpolator() {
        int[] tex = {10, 11, 12};
        // No interpolator (the VER_MW case): upstream default value 0.
        NifFile.FlipControllerStub bare = flip(0f, 0f, 10f, 0);
        assertEquals(10, FlipTextureRules.textureFor(tex, bare, 3.7f, null));
        // Retained keys: interp 1.2 at t=0.6 selects index 1.
        NifKeyMap interp = new NifKeyMap();
        interp.stride = 1;
        interp.interpolation = NifKeyMap.LINEAR;
        interp.times = new float[] {0f, 1f};
        interp.values = new float[] {0f, 2f};
        assertEquals(11, FlipTextureRules.textureFor(tex, bare, 0.6f, interp));
    }

    @Test
    void absentFlipKeepsIdentity() {
        NifFile.FlipControllerStub f = flip(0.5f, 0f, 10f, 0);
        assertEquals(-1, FlipTextureRules.textureFor(null, f, 1f, null));
        assertEquals(-1, FlipTextureRules.textureFor(new int[0], f, 1f, null));
        assertEquals(-1, FlipTextureRules.textureFor(new int[] {10, 11}, null, 1f, null));
    }

    private static NifFile fileWith(NifFile.FlipControllerStub... flips) {
        NifFile file = new NifFile();
        for (int i = 0; i < flips.length; i++) {
            flips[i].recordIndex = i;
            file.records.add(flips[i]);
        }
        // Source records follow the flips.
        for (int i = 0; i < 3; i++) {
            NiSourceTexture st = new NiSourceTexture();
            st.recordName = "NiSourceTexture";
            st.recordIndex = flips.length + i;
            st.file = "flip" + i + ".dds";
            file.records.add(st);
        }
        return file;
    }

    private static int src(NifFile.FlipControllerStub... flips) {
        return flips[flips.length - 1].recordIndex + 1;
    }

    @Test
    void attachGateWalksChainLastActiveWins() {
        int active = 0x8;
        NifFile.FlipControllerStub first = flip(0.5f, 0f, 10f, active);
        NifFile.FlipControllerStub second = flip(0.5f, 0f, 10f, active);
        NifFile file = fileWith(first, second);
        int s0 = src(first, second);
        first.next = second.recordIndex;
        first.sources.add(s0);
        first.sources.add(s0 + 1);
        second.next = -1;
        second.sources.add(s0 + 1);
        second.sources.add(s0 + 2);

        NiTexturingProperty tex = new NiTexturingProperty();
        tex.controller = first.recordIndex;
        assertSame(second, NifSceneBuilder.flipControllerFor(file, tex));

        // Inactive second controller (nifloader :1124-1125) -> first wins.
        second.flags = 0;
        assertSame(first, NifSceneBuilder.flipControllerFor(file, tex));

        // Single source -> no swap (prior behavior).
        first.sources.remove(1);
        assertNull(NifSceneBuilder.flipControllerFor(file, tex));
        assertNull(NifSceneBuilder.flipControllerFor(file, null));
        tex.controller = -1;
        assertNull(NifSceneBuilder.flipControllerFor(file, tex));
    }

    @Test
    void attachGateSurvivesChainCycle() {
        NifFile.FlipControllerStub f = flip(0.5f, 0f, 10f, 0x8);
        NifFile file = fileWith(f);
        int s0 = src(f);
        f.next = f.recordIndex;
        f.sources.add(s0);
        f.sources.add(s0 + 1);
        NiTexturingProperty tex = new NiTexturingProperty();
        tex.controller = f.recordIndex;
        assertSame(f, NifSceneBuilder.flipControllerFor(file, tex));
    }
}
