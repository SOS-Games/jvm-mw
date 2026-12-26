package io.github.jvmmw.nif;

import io.github.jvmmw.actor.ActorHullRules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * W1 NIF colliders: {@link NifCollisionRules} pins the two pure
 * upstream decisions over parsed data. Static world shapes need no
 * new decision here: upstream Morrowind bodies are per-geometry
 * triangle meshes ({@code components/nif/node.cpp:281-362} @ f4bec41,
 * NiLines/NiParticles yield none) compounded by
 * {@code components/nifbullet/bulletnifloader.cpp:313-318} @ f4bec41,
 * which {@code render/CollisionMesh} already mirrors as triangle
 * soup and {@code render/BulletWorld} cooks as one BVH mesh. The
 * Havok {@code NiCollisionObject} records
 * ({@code components/nif/physics.hpp:463} @ f4bec41) never become
 * bodies for Morrowind data: the pre-Gamebryo branch of
 * {@code bulletnifloader.cpp:137-187} @ f4bec41 reads only
 * RootCollisionNode/NC/MRK, and this parser accepts VER_MW files
 * only.
 *
 * <p>What was missing: the "Bounding Box" search kept extents only
 * ({@code NifFile.findBoundingBoxExtents}, trap aim), dropping the
 * center upstream uses for the actor hull offset and cylinder/box
 * pick ({@code apps/openmw/mwphysics/actor.cpp:28-29,70} @ f4bec41),
 * and inactive NiCollisionSwitch subtrees contributed triangles
 * upstream excludes ({@code bulletnifloader.cpp:195} @ f4bec41).
 *
 * <p>Hand arithmetic: extents/center below are copied verbatim from
 * the fixture nodes (clones, so later mutation cannot leak in); the
 * shape-pick rows use actor.cpp:70 directly — cylinder only when
 * center.x == center.y == 0 and halfX/halfY (equal here, ratio 1)
 * lies in [1/1.1, 1.1]; center.z never enters the pick. No GL, no
 * Bullet natives: records are hand-built like
 * {@code render/TrapMeshBoundingBoxTest}.
 */
class NifCollisionRulesTest {

    private static NiNode bboxNode(String name, int boundsType,
            float cx, float cy, float cz, float ex, float ey, float ez) {
        NiNode node = new NiNode();
        node.name = name;
        node.boundsType = boundsType;
        node.boxCenter[0] = cx;
        node.boxCenter[1] = cy;
        node.boxCenter[2] = cz;
        node.boxExtents[0] = ex;
        node.boxExtents[1] = ey;
        node.boxExtents[2] = ez;
        return node;
    }

    private static NiNode validBbox(float ex, float ey, float ez) {
        return bboxNode("Bounding Box", 1, 0f, 0f, 0f, ex, ey, ez);
    }

    private static NiNode plainNode(String name, int... children) {
        NiNode node = new NiNode();
        node.name = name;
        for (int child : children) {
            node.children.add(child);
        }
        return node;
    }

    /** Registers records in order (index = position) and roots the file. */
    private static NifFile file(int[] roots, NifRecord... records) {
        NifFile file = new NifFile();
        for (int i = 0; i < records.length; i++) {
            records[i].recordIndex = i;
            file.records.add(records[i]);
        }
        for (int root : roots) {
            file.roots.add(root);
        }
        return file;
    }

    // ---- resolveCollisionBox: copy, stop, and validity semantics ----

    @Test
    void nestedValidBoxResolvesExtentsAndCenterClones() {
        NiNode box = bboxNode("Bounding Box", 1, 1f, 2f, 3f, 30f, 31f, 32f);
        NifFile file = file(new int[] {0},
            plainNode("root", 1), plainNode("mid", 2), box);

        NifCollisionRules.CollisionBox resolved = NifCollisionRules.resolveCollisionBox(file);
        assertArrayEquals(new float[] {30f, 31f, 32f}, resolved.extents(), 1e-6f);
        assertArrayEquals(new float[] {1f, 2f, 3f}, resolved.center(), 1e-6f);
        assertNotSame(box.boxExtents, resolved.extents());
        assertNotSame(box.boxCenter, resolved.center());
        // Clone at resolve time: later node edits do not leak in.
        box.boxExtents[0] = 99f;
        box.boxCenter[0] = 99f;
        assertArrayEquals(new float[] {30f, 31f, 32f}, resolved.extents(), 1e-6f);
        assertArrayEquals(new float[] {1f, 2f, 3f}, resolved.center(), 1e-6f);
    }

    @Test
    void invalidFirstMatchStopsSearch() {
        // bulletnifloader.cpp:86-98 @ f4bec41: the first name match
        // returns true even when invalid (boundsType 0 here), so the
        // valid sibling behind it is never reached.
        NifFile file = file(new int[] {0},
            plainNode("root", 1, 2),
            bboxNode("Bounding Box", 0, 0f, 0f, 0f, 9f, 9f, 9f),
            validBbox(30f, 31f, 32f));
        assertNull(NifCollisionRules.resolveCollisionBox(file));
    }

    @Test
    void nonPositiveOrNaNExtentIsInvalid() {
        // Validity is every extent > 0 (bulletnifloader.cpp:89):
        // 0 fails, -1 fails, NaN fails (NaN > 0 is false).
        assertNull(NifCollisionRules.resolveCollisionBox(
            file(new int[] {0}, bboxNode("Bounding Box", 1, 0f, 0f, 0f, 30f, 0f, 32f))));
        assertNull(NifCollisionRules.resolveCollisionBox(
            file(new int[] {0}, bboxNode("Bounding Box", 1, 0f, 0f, 0f, 30f, -1f, 32f))));
        assertNull(NifCollisionRules.resolveCollisionBox(
            file(new int[] {0}, bboxNode("Bounding Box", 1, 0f, 0f, 0f, 30f, Float.NaN, 32f))));
    }

    @Test
    void nameMatchIsCaseInsensitiveAndSeesAnyAvObject() {
        // ciEqual at bulletnifloader.cpp:86; the name check runs on
        // any NiAVObject before NiNode recursion (:101-104), so a
        // geometry root matched by name resolves the same way.
        NifCollisionRules.CollisionBox lower = NifCollisionRules.resolveCollisionBox(
            file(new int[] {0}, bboxNode("bounding box", 1, 0f, 0f, 0f, 5f, 6f, 7f)));
        assertArrayEquals(new float[] {5f, 6f, 7f}, lower.extents(), 1e-6f);

        NiTriBasedGeom geom = new NiTriBasedGeom();
        geom.name = "BOUNDING BOX";
        geom.boundsType = 1;
        geom.boxExtents[0] = 8f;
        geom.boxExtents[1] = 9f;
        geom.boxExtents[2] = 10f;
        NifCollisionRules.CollisionBox fromGeom = NifCollisionRules.resolveCollisionBox(
            file(new int[] {0}, geom));
        assertArrayEquals(new float[] {8f, 9f, 10f}, fromGeom.extents(), 1e-6f);
    }

    @Test
    void absentBoxAndMissingFileFailOpenToNull() {
        assertNull(NifCollisionRules.resolveCollisionBox(null));
        assertNull(NifCollisionRules.resolveCollisionBox(file(new int[] {})));
        assertNull(NifCollisionRules.resolveCollisionBox(
            file(new int[] {0}, plainNode("root", 1), plainNode("leaf"))));
        // Out-of-range root index reads as no record (NifFile.get guard).
        assertNull(NifCollisionRules.resolveCollisionBox(file(new int[] {999}, plainNode("root"))));
    }

    @Test
    void rootsWalkedInOrderFirstHitWins() {
        // bulletnifloader.cpp:60-62: break on the first root that finds.
        NifFile file = file(new int[] {0, 2},
            plainNode("rootA"), validBbox(11f, 12f, 13f), validBbox(21f, 22f, 23f));
        assertArrayEquals(new float[] {21f, 22f, 23f},
            NifCollisionRules.resolveCollisionBox(file).extents(), 1e-6f);
    }

    @Test
    void resolvedBoxDrivesUpstreamShapePick() {
        // actor.cpp:70 @ f4bec41 via ActorHullRules.shapeFor:
        // centered + ratio 30/30=1 in [1/1.1, 1.1] -> CYLINDER.
        NifCollisionRules.CollisionBox centered = NifCollisionRules.resolveCollisionBox(
            file(new int[] {0}, bboxNode("Bounding Box", 1, 0f, 0f, 10f, 30f, 30f, 64f)));
        assertEquals(ActorHullRules.Shape.CYLINDER, ActorHullRules.shapeFor(
            centered.extents()[0], centered.extents()[1],
            centered.center()[0], centered.center()[1]));
        // Same extents, center.x=4 folds the pick to a rotating BOX.
        NifCollisionRules.CollisionBox offCenter = NifCollisionRules.resolveCollisionBox(
            file(new int[] {0}, bboxNode("Bounding Box", 1, 4f, 0f, 10f, 30f, 30f, 64f)));
        assertEquals(ActorHullRules.Shape.BOX, ActorHullRules.shapeFor(
            offCenter.extents()[0], offCenter.extents()[1],
            offCenter.center()[0], offCenter.center()[1]));
    }

    // ---- collisionSwitchActive: only the switch type is gated ----

    private static NiNode switchNode(int flags) {
        NiNode node = new NiNode();
        node.recordName = "NiCollisionSwitch";
        node.flags = flags;
        return node;
    }

    @Test
    void collisionSwitchGateReadsFlag0x20Only() {
        // node.hpp:80,101 @ f4bec41; bulletnifloader.cpp:195.
        assertFalse(NifCollisionRules.collisionSwitchActive(switchNode(0x0000)));
        assertFalse(NifCollisionRules.collisionSwitchActive(switchNode(0x0001)));
        assertFalse(NifCollisionRules.collisionSwitchActive(switchNode(0x001F)));
        assertTrue(NifCollisionRules.collisionSwitchActive(switchNode(0x0020)));
        assertTrue(NifCollisionRules.collisionSwitchActive(switchNode(0x0021)));
    }

    @Test
    void nonSwitchRecordsAndNullStayActive() {
        NiNode plain = new NiNode();
        plain.recordName = "NiNode";
        plain.flags = 0;
        assertTrue(NifCollisionRules.collisionSwitchActive(plain));
        NiTriBasedGeom geom = new NiTriBasedGeom();
        geom.recordName = "NiTriShape";
        assertTrue(NifCollisionRules.collisionSwitchActive(geom));
        assertTrue(NifCollisionRules.collisionSwitchActive(null));
    }
}
