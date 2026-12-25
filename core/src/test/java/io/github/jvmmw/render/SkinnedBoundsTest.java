package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Skinned bound updates (docs/next-topics.md: "NPC AABB is rest-pose.
 * Idle motion can pop in/out of cull.").
 *
 * <p>CPU skinning already materializes posed vertices: {@code Skinning.apply}
 * rewrites them in place (nif/Skinning.java), {@code MeshInstance.reskin}
 * keeps them in {@code workVerts} and uploads them, and
 * {@code MeshGpu.updateVertices} rebuilds the mesh local AABB from the
 * same posed array — so the ForwardRenderer per-mesh cull
 * ({@code mesh.expandWorldAabb}) already tracks the pose.
 *
 * <p>The gap owned here is the {@code SceneNode} side:
 * {@code collectAabb} (picking, door/item bounds, the app AABB) and
 * {@code rebuildChunkBounds}/{@code absorb} (chunk boxes) used the mesh
 * local box. {@code MeshInstance.expandWorldAabb} now bounds the posed
 * {@code workVerts} directly for skinned copies (rigid copies keep the
 * legacy corner path), and both SceneNode walks route through it.
 *
 * <p>Headless: a skinned instance is faked with a null GPU mesh and
 * hand-posed {@code workVerts}, exactly the array {@code reskin} leaves
 * after a bone move. No GL is touched.
 */
public class SkinnedBoundsTest {
    private static final float EPS = 1e-4f;

    /** Rest verts: box min (-5, 0, -2), max (10, 20, 30), plus an interior point. */
    private static float[] restVerts() {
        return new float[] {
            -5f, 0f, -2f,
            10f, 20f, 30f,
            1f, 2f, 3f,
        };
    }

    private static MeshInstance skinned(float[] posedVerts) {
        MeshInstance inst = new MeshInstance(null);
        inst.workVerts = posedVerts;
        return inst;
    }

    private static BoundingBox worldBoxOf(MeshInstance inst, Matrix4 world) {
        BoundingBox box = new BoundingBox().inf();
        inst.expandWorldAabb(world, box);
        return box;
    }

    private static void assertBox(BoundingBox box,
            float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        assertEquals(minX, box.min.x, EPS, "minX");
        assertEquals(minY, box.min.y, EPS, "minY");
        assertEquals(minZ, box.min.z, EPS, "minZ");
        assertEquals(maxX, box.max.x, EPS, "maxX");
        assertEquals(maxY, box.max.y, EPS, "maxY");
        assertEquals(maxZ, box.max.z, EPS, "maxZ");
    }

    /** Legacy bound: the 8 corners of the verts' own AABB through world. */
    private static BoundingBox legacyBox(float[] verts, Matrix4 world) {
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        for (int i = 0; i + 2 < verts.length; i += 3) {
            minX = Math.min(minX, verts[i]);
            minY = Math.min(minY, verts[i + 1]);
            minZ = Math.min(minZ, verts[i + 2]);
            maxX = Math.max(maxX, verts[i]);
            maxY = Math.max(maxY, verts[i + 1]);
            maxZ = Math.max(maxZ, verts[i + 2]);
        }
        BoundingBox box = new BoundingBox().inf();
        Vector3 corner = new Vector3();
        for (int x = 0; x < 2; x++) {
            for (int y = 0; y < 2; y++) {
                for (int z = 0; z < 2; z++) {
                    corner.set(x == 0 ? minX : maxX, y == 0 ? minY : maxY, z == 0 ? minZ : maxZ)
                        .mul(world);
                    box.ext(corner);
                }
            }
        }
        return box;
    }

    @Test
    public void restPoseEqualsLegacyBound() {
        // At rest the posed verts are the bind verts, so the exact posed
        // bound must match the legacy local-AABB corner bound — under
        // identity and under a pure translation they coincide exactly.
        MeshInstance inst = skinned(restVerts());

        assertBox(worldBoxOf(inst, new Matrix4()), -5f, 0f, -2f, 10f, 20f, 30f);
        assertBox(legacyBox(restVerts(), new Matrix4()), -5f, 0f, -2f, 10f, 20f, 30f);

        Matrix4 shift = new Matrix4().setToTranslation(100f, -50f, 7f);
        assertBox(worldBoxOf(inst, shift), 95f, -50f, 5f, 110f, -30f, 37f);
        assertBox(legacyBox(restVerts(), shift), 95f, -50f, 5f, 110f, -30f, 37f);
    }

    @Test
    public void boneMovedVertexOutsideRestBoundsIsCovered() {
        // Synthetic bone move: Skinning.apply would write the moved vertex
        // into workVerts. Rest bounds stop at x=10, y=20, z=-2; the posed
        // vertex at (500, 40, -60) sits outside all three.
        float[] posed = restVerts();
        posed[0] = 500f;
        posed[1] = 40f;
        posed[2] = -60f;

        BoundingBox box = worldBoxOf(skinned(posed), new Matrix4());
        assertTrue(box.max.x >= 500f, "bound must reach the moved vertex x");
        assertTrue(box.max.y >= 40f, "bound must reach the moved vertex y");
        assertTrue(box.min.z <= -60f, "bound must reach the moved vertex z");

        // The rest-pose bound misses it on every axis (the pop-in bug).
        BoundingBox rest = worldBoxOf(skinned(restVerts()), new Matrix4());
        assertTrue(rest.max.x < 500f && rest.max.y < 40f && rest.min.z > -60f);
    }

    @Test
    public void rotationCoversPosedVerts() {
        // +90 degrees about Z: (x, y) -> (-y, x), built by hand
        // (column-major) so the expected box is computed independently.
        float[] verts = {
            10f, 0f, 0f,
            0f, 20f, 5f,
            -10f, -20f, -5f,
            0f, 0f, 0f,
        };
        Matrix4 rotZ90 = new Matrix4(new float[] {
            0f, 1f, 0f, 0f,
            -1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f,
        });

        // Hand-rotated: (0,10,0), (-20,0,5), (20,-10,-5), (0,0,0).
        assertBox(worldBoxOf(skinned(verts), rotZ90), -20f, -10f, -5f, 20f, 10f, 5f);

        // Never wider than the legacy corner bound of the same pose.
        BoundingBox legacy = legacyBox(verts, rotZ90);
        BoundingBox posed = worldBoxOf(skinned(verts), rotZ90);
        assertTrue(posed.min.x >= legacy.min.x - EPS && posed.max.x <= legacy.max.x + EPS);
        assertTrue(posed.min.y >= legacy.min.y - EPS && posed.max.y <= legacy.max.y + EPS);
        assertTrue(posed.min.z >= legacy.min.z - EPS && posed.max.z <= legacy.max.z + EPS);
    }

    @Test
    public void sceneNodeWalksUsePosedBounds() {
        // collectAabb and a rebuilt chunk box must both see posed verts,
        // transformed by the owning node's world.
        float[] posed = restVerts();
        posed[0] = 500f;
        SceneNode root = new SceneNode();
        SceneNode child = new SceneNode();
        child.world.setToTranslation(1000f, 0f, 0f);
        child.meshes.add(skinned(posed));
        root.addChild(child);

        BoundingBox collected = new BoundingBox().inf();
        root.collectAabb(collected);
        assertTrue(collected.max.x >= 1500f, "collectAabb must cover posed vertex in world");

        root.rebuildChunkBounds();
        assertTrue(root.boundReady);
        assertTrue(root.bMaxX >= 1500f, "chunk bound must cover posed vertex in world");
        assertTrue(root.bMinX <= 1000f + 1f, "chunk bound must keep the rest verts too");
    }

    @Test
    public void emptyInstanceAddsNothing() {
        // No posed verts and no GPU mesh: the box stays invalid, matching
        // the legacy empty-mesh skip in absorb/collectAabb callers.
        BoundingBox box = worldBoxOf(new MeshInstance(null), new Matrix4());
        assertFalse(box.isValid());
    }
}
