package io.github.jvmmw.render;

import com.badlogic.gdx.math.Vector3;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmObject;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Capsule vs a few triangles. No window. A corner, a jump into a thin wall
 * and a sloped ceiling, and one long frame must stay on the near side.
 */
class BulletWorldMoveTest {
    private static final float DT = 1f / 60f;

    @BeforeEach
    void world() {
        BulletWorld.initNatives();
        BulletWorld.rebuild();
    }

    @AfterEach
    void done() {
        BulletWorld.disposeWorld();
    }

    @Test
    void acuteCornerSlidesWithoutTunneling() {
        floor();
        // Wedge opening toward -X, point at x=120. About 45 degrees.
        BulletWorld.addWorldTris(quad(120f, 0f, 0f, 0f, 0f, -50f, 0f, 400f, -50f, 120f, 400f, 0f));
        BulletWorld.addWorldTris(quad(120f, 0f, 0f, 120f, 400f, 0f, 0f, 400f, 50f, 0f, 0f, 50f));
        Vector3 eye = stand(0f, 0f);
        float maxX = eye.x;
        for (int i = 0; i < 90; i++) {
            BulletWorld.move(eye, 10f, 0f, 0f, DT);
            maxX = Math.max(maxX, eye.x);
            assertTrue(eye.x < 80f, "crossed the point of the wedge at x=" + eye.x);
            assertTrue(Math.abs(eye.z) < 40f, "left the wedge at z=" + eye.z);
            assertTrue(eye.y > 40f, "fell through the floor at y=" + eye.y);
        }
        assertTrue(maxX > 20f, "stuck at the entrance, x=" + maxX);
    }

    @Test
    void slopeOnlyStopsJump() {
        floor();
        // Wide enough that sliding along the underside cannot leave the roof.
        slope(-250f, 230f, 250f, 170f, -200f, 200f);
        Vector3 eye = stand(0f, 0f);
        for (int i = 0; i < 8; i++) {
            BulletWorld.move(eye, 12f, 50f, 0f, DT);
        }
        assertTrue(eye.y < 210f, "slope missed, y=" + eye.y + " x=" + eye.x);
    }

    @Test
    void flatCeilingStopsJump() {
        floor();
        BulletWorld.addWorldTris(quad(-100f, 200f, -100f, 100f, 200f, -100f, 100f, 200f, 100f, -100f, 200f, 100f));
        Vector3 eye = stand(0f, 0f);
        for (int i = 0; i < 8; i++) {
            BulletWorld.move(eye, 0f, 40f, 0f, DT);
        }
        assertTrue(eye.y < 180f, "went through the flat ceiling at y=" + eye.y);
    }

    @Test
    void jumpAgainstThinWallAndOverhangStaysOutside() {
        floor();
        BulletWorld.addWorldTris(quad(64f, 0f, -200f, 64f, 0f, 200f, 64f, 400f, 200f, 64f, 400f, -200f));
        // Covers the space behind the player too, so a slide along the roof is still under it.
        slope(-200f, 240f, 90f, 160f, -200f, 200f);
        Vector3 eye = stand(0f, 0f);
        for (int i = 0; i < 40; i++) {
            BulletWorld.move(eye, 18f, 70f, 0f, DT);
            assertTrue(eye.x < 64f - 10f, "clipped through the wall at x=" + eye.x);
            assertTrue(eye.y < 220f, "went through the overhang at y=" + eye.y + " x=" + eye.x);
            assertTrue(eye.y > -10f, "fell into the void at y=" + eye.y);
        }
    }

    @Test
    void longFrameDoesNotTunnel() {
        floor();
        BulletWorld.addWorldTris(quad(40f, 0f, -80f, 40f, 0f, 80f, 40f, 400f, 80f, 40f, 400f, -80f));
        Vector3 eye = stand(0f, 0f);
        BulletWorld.move(eye, 500f, 0f, 0f, 0.5f);
        assertTrue(eye.x < 40f - 10f, "long frame crossed the wall at x=" + eye.x);

        Vector3 falling = new Vector3(0f, 200f + BulletWorld.EYE_HEIGHT, 0f);
        BulletWorld.move(falling, 0f, 0f, 0f, 1f);
        assertTrue(falling.y > BulletWorld.EYE_HEIGHT - 5f, "fell through the floor at y=" + falling.y);
        assertTrue(falling.y < BulletWorld.EYE_HEIGHT + 30f, "never reached the floor at y=" + falling.y);
    }

    @Test
    void lastBlockReasonSticksAfterRecentWindowPasses() {
        floor();
        BulletWorld.addWorldTris(quad(40f, 0f, -80f, 40f, 0f, 80f, 40f, 400f, 80f, 40f, 400f, -80f));
        Vector3 eye = stand(0f, 0f);
        for (int i = 0; i < 30; i++) {
            BulletWorld.move(eye, 10f, 0f, 0f, DT);
        }
        assertEquals("wall0", BulletWorld.lastBlockReason());
        // Walk away for longer than the recent-block window: blockReason clears, lastBlock sticks.
        for (int i = 0; i < 200; i++) {
            BulletWorld.move(eye, -1f, 0f, 0f, DT);
        }
        assertEquals("", BulletWorld.blockReason());
        assertEquals("wall0", BulletWorld.lastBlockReason());
    }

    @Test
    void livePosePredicateRows() {
        // Batch next26 Slice 2: scripted refs/records cook live/follow bodies so
        // scripted Move carries collision; DOOR/CONT/takeable unchanged.
        EsmObject stat = new EsmObject();
        stat.rec = "STAT";
        CellRef ref = new CellRef();
        assertFalse(CellSceneBuilder.livePose(stat, ref));
        ref.scriptId = "lift_script";
        assertTrue(CellSceneBuilder.livePose(stat, ref));
        ref.scriptId = "";
        stat.scriptId = "record_script";
        assertTrue(CellSceneBuilder.livePose(stat, ref));
        stat.scriptId = "";
        stat.rec = "DOOR";
        assertTrue(CellSceneBuilder.livePose(stat, ref));
        stat.rec = "CONT";
        assertTrue(CellSceneBuilder.livePose(stat, ref));
    }

    @Test
    void playerStandingOnUnknownNodeIsFalse() {
        // No synthetic CollisionMesh factory exists headlessly (built from
        // NIFs only), so the true standing-on-live-body row is GL-manual
        // (Slice 3 ride check). Headless floor: terrain stand + no live
        // body under the queried node -> false.
        floor();
        Vector3 eye = stand(0f, 0f);
        for (int i = 0; i < 3; i++) {
            BulletWorld.move(eye, 0f, 0f, 0f, DT);
        }
        assertFalse(BulletWorld.playerStandingOn(new SceneNode()));
        assertFalse(BulletWorld.playerStandingOn(null));
    }

    private static Vector3 stand(float x, float z) {
        return new Vector3(x, BulletWorld.GROUND_OFFSET + BulletWorld.EYE_HEIGHT, z);
    }

    private static void floor() {
        BulletWorld.addWorldTris(quad(-400f, 0f, -400f, 400f, 0f, -400f, 400f, 0f, 400f, -400f, 0f, 400f));
    }

    /** A sloped sheet split into small quads, both sides, like a NIF roof. */
    private static void slope(float x0, float y0, float x1, float y1, float z0, float z1) {
        int n = 8;
        for (int i = 0; i < n; i++) {
            float xa = x0 + (x1 - x0) * i / n;
            float xb = x0 + (x1 - x0) * (i + 1) / n;
            float ya = y0 + (y1 - y0) * i / n;
            float yb = y0 + (y1 - y0) * (i + 1) / n;
            BulletWorld.addWorldTris(quad(xa, ya, z0, xb, yb, z0, xb, yb, z1, xa, ya, z1));
        }
    }

    /** Two triangles for a quad. Corners go around the face. */
    private static float[] quad(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2,
        float z2, float x3, float y3, float z3) {
        return new float[] {
            x0, y0, z0, x1, y1, z1, x2, y2, z2,
            x0, y0, z0, x2, y2, z2, x3, y3, z3
        };
    }
}
