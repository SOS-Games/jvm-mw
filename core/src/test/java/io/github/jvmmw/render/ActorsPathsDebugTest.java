package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Agent radius/height, path strip assembly, and the per-actor map. */
class ActorsPathsDebugTest {
    private static final float EPS = 1e-5f;

    private static ActorsPathsDebug.AgentPath samplePath() {
        // Cylinder radius = max(2, 2) = 2, height = 2*4 = 8, climb = 4.
        return ActorsPathsDebug.buildAgentPath(
            new float[] {10, 0, 20, 20, 5, 30},
            0, 0, 10, 30, 5, 40,
            ActorsPathsDebug.ShapeType.CYLINDER, 2, 2, 4, 4f, 4, 4);
    }

    @Test
    void agentHeightIsTwiceHalfExtentZ() {
        // 2.0 * 11 = 22
        assertEquals(22f, ActorsPathsDebug.agentHeight(11f), 0f);
    }

    @Test
    void agentRadiusByShape() {
        // AABB: max(3, 4) * sqrt(2) = 4 * 1.4142135 = 5.656854
        assertEquals(5.656854f, ActorsPathsDebug.agentRadius(ActorsPathsDebug.ShapeType.AABB, 3f, 4f), 1e-5f);
        // RotatingBox: halfExtents.x = 3 (y ignored)
        assertEquals(3f, ActorsPathsDebug.agentRadius(ActorsPathsDebug.ShapeType.ROTATING_BOX, 3f, 4f), 0f);
        // Cylinder: max(3, 4) = 4
        assertEquals(4f, ActorsPathsDebug.agentRadius(ActorsPathsDebug.ShapeType.CYLINDER, 3f, 4f), 0f);
    }

    @Test
    void colourFromRGBAUnpacksBytes() {
        // duRGBA(128,25,0,192) -> bytes 128,25,0,192 -> /255 each
        float[] c = ActorsPathsDebug.colourFromRGBA(ActorsPathsDebug.duRGBA(128, 25, 0, 192));
        assertEquals(128 / 255f, c[0], EPS);
        assertEquals(25 / 255f, c[1], EPS);
        assertEquals(0f, c[2], 0f);
        assertEquals(192 / 255f, c[3], EPS);
    }

    @Test
    void stripAssemblesStartPathEndAtClimb() {
        ActorsPathsDebug.AgentPath p = samplePath();
        // Verts: start, 2 path points, end = 4 verts; z += climb 4
        // (0,0,10+4) (10,0,20+4) (20,5,30+4) (30,5,40+4)
        assertEquals(12, p.strip.length);
        assertVert(p.strip, 0, 0, 0, 14);
        assertVert(p.strip, 1, 10, 0, 24);
        assertVert(p.strip, 2, 20, 5, 34);
        assertVert(p.strip, 3, 30, 5, 44);
        // Strip line width = radius * 0.5 = 2 * 0.5 = 1
        assertEquals(1f, p.stripLineWidth, 0f);
        assertEquals(2f, p.radius, 0f);
        assertEquals(8f, p.height, 0f);
        assertEquals(4f, p.climb, 0f);
    }

    @Test
    void stripColorsAreStartPathEnd() {
        ActorsPathsDebug.AgentPath p = samplePath();
        // start duRGBA(128,25,0,192), path duRGBA(0,0,0,220), end duRGBA(51,102,0,129)
        assertColor(p.stripColors, 0, 128 / 255f, 25 / 255f, 0, 192 / 255f);
        assertColor(p.stripColors, 1, 0, 0, 0, 220 / 255f);
        assertColor(p.stripColors, 2, 0, 0, 0, 220 / 255f);
        assertColor(p.stripColors, 3, 51 / 255f, 102 / 255f, 0, 129 / 255f);
    }

    @Test
    void emptyPathStripIsStartThenEnd() {
        ActorsPathsDebug.AgentPath p = ActorsPathsDebug.buildAgentPath(
            new float[0], 1, 2, 3, 4, 5, 6,
            ActorsPathsDebug.ShapeType.CYLINDER, 1, 1, 1, 4f, 4, 4);
        // 2 verts: (1,2,3+4), (4,5,6+4)
        assertEquals(6, p.strip.length);
        assertVert(p.strip, 0, 1, 2, 7);
        assertVert(p.strip, 1, 4, 5, 10);
    }

    @Test
    void crossLinesSpanClimbAndDiameter() {
        ActorsPathsDebug.AgentPath p = samplePath();
        // Start cross at (0,0,10), radius 2, climb 4:
        // vertical (0,0,10-4)-(0,0,10+4); x-bar (-1,0,10.02)-(1,0,10.02);
        // y-bar (0,-1,10.02)-(0,1,10.02)   [radius/2 = 1, ground +0.02]
        assertVert(p.crossLines, 0, 0, 0, 6);
        assertVert(p.crossLines, 1, 0, 0, 14);
        assertVert(p.crossLines, 2, -1, 0, 10.02f);
        assertVert(p.crossLines, 3, 1, 0, 10.02f);
        assertVert(p.crossLines, 4, 0, -1, 10.02f);
        assertVert(p.crossLines, 5, 0, 1, 10.02f);
        // 2 agents * 6 verts, color duRGBA(0,0,0,196)
        assertEquals(36, p.crossLines.length);
        assertColor(p.crossColors, 0, 0, 0, 0, 196 / 255f);
        assertColor(p.crossColors, 11, 0, 0, 0, 196 / 255f);
    }

    @Test
    void cylinderWireRingsAtGroundAndTop() {
        ActorsPathsDebug.AgentPath p = samplePath();
        // 4 segments * 6 verts * 2 agents = 48 verts; width = 2 * 0.2 = 0.4
        assertEquals(48 * 3, p.cylinderLines.length);
        assertEquals(0.4f, p.cylinderLineWidth, EPS);
        // Segment 0 at start (0,0,10), r=2, z0=10.02, z1=10+8=18:
        // a0=0deg -> (2,0); a1=90deg -> (0,2)
        // bottom a0, bottom a1, top a0, top a1, vertical a0 bottom, vertical a0 top
        assertVert(p.cylinderLines, 0, 2, 0, 10.02f);
        assertVert(p.cylinderLines, 1, 0, 2, 10.02f);
        assertVert(p.cylinderLines, 2, 2, 0, 18);
        assertVert(p.cylinderLines, 3, 0, 2, 18);
        assertVert(p.cylinderLines, 4, 2, 0, 10.02f);
        assertVert(p.cylinderLines, 5, 2, 0, 18);
        // Start cylinder uses start color, end cylinder (verts 24..47) end color
        assertColor(p.cylinderColors, 0, 128 / 255f, 25 / 255f, 0, 192 / 255f);
        assertColor(p.cylinderColors, 24, 51 / 255f, 102 / 255f, 0, 129 / 255f);
    }

    @Test
    void circleSitsAtClimbHeight() {
        ActorsPathsDebug.AgentPath p = samplePath();
        // 4 segments * 2 verts * 2 agents = 16 verts; width = 2 * 0.1 = 0.2
        assertEquals(16 * 3, p.circleLines.length);
        assertEquals(0.2f, p.circleLineWidth, EPS);
        // Start circle center (0,0,10+4=14) r=2: seg0 (2,0,14)-(0,2,14)
        assertVert(p.circleLines, 0, 2, 0, 14);
        assertVert(p.circleLines, 1, 0, 2, 14);
        // Color duRGBA(0,0,0,64) on every circle vertex
        assertColor(p.circleColors, 0, 0, 0, 0, 64 / 255f);
        assertColor(p.circleColors, 15, 0, 0, 0, 64 / 255f);
    }

    @Test
    void raggedPathRejected() {
        assertThrows(IllegalArgumentException.class, () -> ActorsPathsDebug.buildAgentPath(
            new float[] {1, 2}, 0, 0, 0, 1, 1, 1,
            ActorsPathsDebug.ShapeType.CYLINDER, 1, 1, 1, 4f, 4, 4));
    }

    @Test
    void managerStoresOnlyWhileEnabled() {
        ActorsPathsDebug debug = new ActorsPathsDebug(false);
        Object actor = new Object();
        Object cell = new Object();
        assertFalse(debug.update(actor, cell, new float[0], 0, 0, 0, 1, 1, 1,
            ActorsPathsDebug.ShapeType.CYLINDER, 1, 1, 1, 4f));
        assertEquals(0, debug.size());
        assertNull(debug.get(actor));

        assertTrue(debug.toggle());
        assertTrue(debug.isEnabled());
        assertTrue(debug.update(actor, cell, new float[0], 0, 0, 0, 1, 1, 1,
            ActorsPathsDebug.ShapeType.CYLINDER, 1, 1, 1, 4f));
        assertEquals(1, debug.size());

        // Second update replaces under the same actor key.
        assertTrue(debug.update(actor, cell, new float[] {5, 5, 5}, 0, 0, 0, 1, 1, 1,
            ActorsPathsDebug.ShapeType.CYLINDER, 1, 1, 1, 4f));
        assertEquals(1, debug.size());
        assertEquals(9, debug.get(actor).strip.length);

        assertTrue(debug.remove(actor));
        assertFalse(debug.remove(actor));
        assertEquals(0, debug.size());

        assertFalse(debug.toggle());
        assertFalse(debug.isEnabled());
    }

    @Test
    void removeCellAndUpdatePtrFollowCellPointer() {
        ActorsPathsDebug debug = new ActorsPathsDebug(true);
        Object actor = new Object();
        Object oldCell = new Object();
        Object newCell = new Object();
        assertTrue(debug.update(actor, oldCell, new float[0], 0, 0, 0, 1, 1, 1,
            ActorsPathsDebug.ShapeType.CYLINDER, 1, 1, 1, 4f));
        // updatePtr keeps the actor, moves it to the updated cell.
        assertTrue(debug.updatePtr(actor, newCell));
        assertFalse(debug.updatePtr(new Object(), newCell));
        assertEquals(0, debug.removeCell(oldCell));
        assertEquals(1, debug.size());
        assertEquals(1, debug.removeCell(newCell));
        assertEquals(0, debug.size());
    }

    private static void assertVert(float[] xyz, int vertex, float x, float y, float z) {
        assertEquals(x, xyz[vertex * 3], EPS, "x of vert " + vertex);
        assertEquals(y, xyz[vertex * 3 + 1], EPS, "y of vert " + vertex);
        assertEquals(z, xyz[vertex * 3 + 2], EPS, "z of vert " + vertex);
    }

    private static void assertColor(float[] rgba, int vertex, float r, float g, float b, float a) {
        assertEquals(r, rgba[vertex * 4], EPS, "r of vert " + vertex);
        assertEquals(g, rgba[vertex * 4 + 1], EPS, "g of vert " + vertex);
        assertEquals(b, rgba[vertex * 4 + 2], EPS, "b of vert " + vertex);
        assertEquals(a, rgba[vertex * 4 + 3], EPS, "a of vert " + vertex);
    }
}
