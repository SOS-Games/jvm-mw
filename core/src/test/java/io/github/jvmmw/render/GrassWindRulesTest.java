package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch W1 wind/stomp/fade rows: pure GrassWindRules math against
 * hand-computed upstream values (groundcover.vert:62-102,
 * groundcover.frag:56-57, renderingmanager.cpp:209-213 @ f4bec41).
 * GLSL text pins live in GrassInstancedMeshTest.
 */
class GrassWindRulesTest {
    private static final float EPS = 1e-4f;

    @Test
    void windGateIsFailOpen() {
        // Zero (or negative) wind = today's still grass; any breeze on.
        assertEquals(0f, GrassWindRules.windGate(0f));
        assertEquals(0f, GrassWindRules.windGate(-2.5f));
        assertEquals(1f, GrassWindRules.windGate(0.001f));
        assertEquals(1f, GrassWindRules.windGate(4f));
    }

    @Test
    void windTermAtOriginHandComputed() {
        // time=0, world=(0,0): only the cos harmonic survives (sin terms 0).
        // windSpeed 0: v=1, displace=0.1, cos coeff (1-0.04*1)=0.96 -> 0.096.
        float[] calm = GrassWindRules.windTerm(0f, 0f, 0f, 0f);
        assertEquals(0.096f, calm[0], EPS);
        assertEquals(0.096f, calm[1], EPS);
        // windSpeed 2: v=3, displace=4.1, cos coeff (1-0.04*3)=0.88 -> 3.608.
        float[] blowing = GrassWindRules.windTerm(0f, 2f, 0f, 0f);
        assertEquals(3.608f, blowing[0], EPS);
        assertEquals(3.608f, blowing[1], EPS);
    }

    @Test
    void displacementGatesWindAndScalesByHeight() {
        // Wind on, stomp off (range 0), h=25 -> outer factor 0.5:
        // (3.608, 3.608) * 0.5 = (1.804, 1.804).
        float[] wind = GrassWindRules.displacement(0f, 2f, 0f, 0f, 0f,
            10000f, 0f, 0f, 25f, 0f, 0f, false);
        assertEquals(1.804f, wind[0], EPS);
        assertEquals(1.804f, wind[1], EPS);
        // Same wind at zero windSpeed: gated to exactly nothing.
        float[] gated = GrassWindRules.displacement(0f, 0f, 0f, 0f, 0f,
            10000f, 0f, 0f, 25f, 0f, 0f, false);
        assertEquals(0f, gated[0], EPS);
        assertEquals(0f, gated[1], EPS);
        // h=0 zeroes everything; h=100 clamps the 0.02h factor at 1.
        float[] flat = GrassWindRules.displacement(0f, 2f, 0f, 0f, 0f,
            10000f, 0f, 0f, 0f, 0f, 0f, false);
        assertEquals(0f, flat[0], EPS);
        assertEquals(0f, flat[1], EPS);
    }

    @Test
    void stompPushesRadiallyAwayHandComputed() {
        // Player at origin, grass at (10,0): d=10, push=20/10-20/50=1.6.
        float[] s = GrassWindRules.stompTerm(10f, 0f, 5f, 0f, 0f, 0f, 25f, 50f, 20f, false);
        assertEquals(16f, s[0], EPS);
        assertEquals(0f, s[1], EPS);
        // Opposite side pushes the opposite way.
        float[] opp = GrassWindRules.stompTerm(-10f, 0f, 5f, 0f, 0f, 0f, 25f, 50f, 20f, false);
        assertEquals(-16f, opp[0], EPS);
        // Through displacement (wind off): outer factor clamp(0.02*25)=0.5.
        float[] d = GrassWindRules.displacement(0f, 0f, 10f, 0f, 5f,
            0f, 0f, 0f, 25f, 50f, 20f, false);
        assertEquals(8f, d[0], EPS);
        assertEquals(0f, d[1], EPS);
        // h=100: outer factor clamps at 1, full push survives.
        float[] tall = GrassWindRules.displacement(0f, 0f, 10f, 0f, 5f,
            0f, 0f, 0f, 100f, 50f, 20f, false);
        assertEquals(16f, tall[0], EPS);
    }

    @Test
    void stompHeightSensitiveScalesByRelativeHeight() {
        // (worldZ-playerZ)/h = 5/25 = 0.2 -> push 16*0.2=3.2, outer 0.5 -> 1.6.
        float[] s = GrassWindRules.stompTerm(10f, 0f, 5f, 0f, 0f, 0f, 25f, 50f, 20f, true);
        assertEquals(3.2f, s[0], EPS);
        float[] d = GrassWindRules.displacement(0f, 0f, 10f, 0f, 5f,
            0f, 0f, 0f, 25f, 50f, 20f, true);
        assertEquals(1.6f, d[0], EPS);
        // Grass below the player: height factor clamps at 0, no push.
        float[] below = GrassWindRules.stompTerm(10f, 0f, -5f, 0f, 0f, 0f, 25f, 50f, 20f, true);
        assertEquals(0f, below[0], EPS);
        assertEquals(0f, below[1], EPS);
    }

    @Test
    void stompZeroAtCenterRangeEdgeAndWhenOff() {
        // At the player's feet (d=0) upstream pushes nothing.
        float[] center = GrassWindRules.stompTerm(0f, 0f, 0f, 0f, 0f, 0f, 25f, 50f, 20f, false);
        assertEquals(0f, center[0], EPS);
        // At/beyond the range edge: nothing.
        float[] edge = GrassWindRules.stompTerm(50f, 0f, 0f, 0f, 0f, 0f, 25f, 50f, 20f, false);
        assertEquals(0f, edge[0], EPS);
        float[] far = GrassWindRules.stompTerm(60f, 0f, 0f, 0f, 0f, 0f, 25f, 50f, 20f, false);
        assertEquals(0f, far[0], EPS);
        // Off (range or distance zero): nothing.
        float[] off = GrassWindRules.stompTerm(10f, 0f, 0f, 0f, 0f, 0f, 25f, 0f, 20f, false);
        assertEquals(0f, off[0], EPS);
        float[] off2 = GrassWindRules.stompTerm(10f, 0f, 0f, 0f, 0f, 0f, 25f, 50f, 0f, false);
        assertEquals(0f, off2[1], EPS);
    }

    @Test
    void stompModeTableMatchesUpstream() {
        // groundcover.vert:80-92 @ f4bec41; mode 0 off, 1/2 share the table.
        assertEquals(0f, GrassWindRules.stompRangeFor(0, 0));
        assertEquals(0f, GrassWindRules.stompRangeFor(0, 2));
        assertEquals(0f, GrassWindRules.stompDistanceFor(0, 1));
        assertEquals(50f, GrassWindRules.stompRangeFor(1, 0));
        assertEquals(20f, GrassWindRules.stompDistanceFor(1, 0));
        assertEquals(80f, GrassWindRules.stompRangeFor(1, 1));
        assertEquals(40f, GrassWindRules.stompDistanceFor(2, 1));
        assertEquals(150f, GrassWindRules.stompRangeFor(2, 2));
        assertEquals(60f, GrassWindRules.stompDistanceFor(2, 2));
        // Out-of-range settings fail open (sanitizer upstream allows 0..2 only).
        assertEquals(0f, GrassWindRules.stompRangeFor(1, 3));
        assertEquals(0f, GrassWindRules.stompRangeFor(3, 0));
        assertEquals(0f, GrassWindRules.stompDistanceFor(-1, 0));
        assertFalse(GrassWindRules.stompHeightSensitive(0));
        assertFalse(GrassWindRules.stompHeightSensitive(1));
        assertTrue(GrassWindRules.stompHeightSensitive(2));
    }

    @Test
    void fadeAlphaSmoothstepHandComputed() {
        // start=100, end=200: inside -> 1, at end -> 0, midpoint -> 0.5.
        assertEquals(1f, GrassWindRules.fadeAlpha(50f, 100f, 200f), EPS);
        assertEquals(0f, GrassWindRules.fadeAlpha(200f, 100f, 200f), EPS);
        assertEquals(0f, GrassWindRules.fadeAlpha(300f, 100f, 200f), EPS);
        assertEquals(0.5f, GrassWindRules.fadeAlpha(150f, 100f, 200f), EPS);
        // t=0.25: s=0.0625*(3-0.5)=0.15625 -> alpha 0.84375.
        assertEquals(0.84375f, GrassWindRules.fadeAlpha(125f, 100f, 200f), EPS);
        // Disabled: non-positive end, or start at/after end.
        assertEquals(1f, GrassWindRules.fadeAlpha(500f, 0f, 0f), EPS);
        assertEquals(1f, GrassWindRules.fadeAlpha(500f, 100f, 0f), EPS);
        assertEquals(1f, GrassWindRules.fadeAlpha(500f, 200f, 100f), EPS);
    }

    @Test
    void fadeStartAndCollapseFollowUpstream() {
        // renderingmanager.cpp:210 @ f4bec41: start = 0.9 * distance.
        assertEquals(900f, GrassWindRules.fadeStartFor(1000f), EPS);
        assertEquals(0f, GrassWindRules.fadeStartFor(0f), EPS);
        assertEquals(0f, GrassWindRules.fadeStartFor(-100f), EPS);
        // Vertex collapse is strict-greater and off when end <= 0.
        assertTrue(GrassWindRules.fadeCollapsed(51f, 50f));
        assertFalse(GrassWindRules.fadeCollapsed(50f, 50f));
        assertFalse(GrassWindRules.fadeCollapsed(49f, 50f));
        assertFalse(GrassWindRules.fadeCollapsed(1000f, 0f));
        assertFalse(GrassWindRules.fadeCollapsed(1000f, -1f));
    }
}
