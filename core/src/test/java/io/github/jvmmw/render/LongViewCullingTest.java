package io.github.jvmmw.render;

import io.github.sosgames.engine.threed.Light;
import io.github.sosgames.engine.threed.LightSelector;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Long-view speed helpers: the box-separation test behind the far-mesh
 * light-pick shortcut in {@code ForwardRenderer.bindClosestLights}.
 * Hand values: overlap/touch = 0; x-gap 30 = 900; x-gap 30 with y-gap
 * 40 = 30^2 + 40^2 = 2500. The selector agreement case pins the
 * shortcut criterion: a box whose separation from the light-bounds box
 * exceeds the longest reach (2 x radius) picks no light in the full
 * loop either.
 */
class LongViewCullingTest {

    @Test
    void boxSeparationSqHandValues() {
        // Overlapping boxes.
        assertEquals(0f, ForwardRenderer.boxSeparationSq(
            0, 0, 0, 10, 10, 10, 5, 5, 5, 15, 15, 15), 0f);
        // Touching faces (aMax == bMin on x): still 0.
        assertEquals(0f, ForwardRenderer.boxSeparationSq(
            0, 0, 0, 10, 10, 10, 10, 0, 0, 20, 10, 10), 0f);
        // Contained box.
        assertEquals(0f, ForwardRenderer.boxSeparationSq(
            0, 0, 0, 100, 100, 100, 40, 40, 40, 60, 60, 60), 0f);
        // x-gap only: b starts at 40, a ends at 10 -> gap 30 -> 900.
        assertEquals(900f, ForwardRenderer.boxSeparationSq(
            0, 0, 0, 10, 10, 10, 40, 0, 0, 50, 10, 10), 0f);
        // x-gap 30 and y-gap 40 (b above a by 50-10): 900 + 1600 = 2500.
        assertEquals(2500f, ForwardRenderer.boxSeparationSq(
            0, 0, 0, 10, 10, 10, 40, 50, 0, 50, 60, 10), 0f);
        // Reversed order (a beyond b) is symmetric.
        assertEquals(900f, ForwardRenderer.boxSeparationSq(
            40, 0, 0, 50, 10, 10, 0, 0, 0, 10, 10, 10), 0f);
    }

    @Test
    void farBoxBeyondMaxReachPicksNoLightInFullLoop() {
        // One light at the origin, radius 100 -> reach 200, reach^2 40000.
        Light light = new Light();
        light.set(0, 0, 0, 1, 1, 1, 100f, 0f, 0f, 0f);
        Light[] lights = {light};
        LightSelector selector = new LightSelector(8);
        float maxReachSq = 200f * 200f;

        // Far mesh box starts 300 past the light: separation 300^2 > reach^2,
        // and the full loop agrees (empty pick).
        assertTrue(ForwardRenderer.boxSeparationSq(
            300, 0, 0, 400, 100, 100, 0, 0, 0, 0, 0, 0) > maxReachSq);
        selector.select(lights, 1, true, 300, 0, 0, 400, 100, 100, 0, 0, 0);
        assertEquals(0, selector.pickedCount());

        // Near mesh box inside reach: gap 50 (2500 <= reach^2 40000), loop picks.
        assertEquals(2500f, ForwardRenderer.boxSeparationSq(
            50, 0, 0, 150, 100, 100, 0, 0, 0, 0, 0, 0), 0f);
        selector.select(lights, 1, true, 50, 0, 0, 150, 100, 100, 0, 0, 0);
        assertEquals(1, selector.pickedCount());
    }
}
