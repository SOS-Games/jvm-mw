package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Transformation keywords/ids from extensions0.cpp:512-540 and opcodes.hpp:503-547 @ f4bec41. */
class MwTransformationExtensionsTest {

    private static final class FakeTransform implements TransformationExtensions.Callbacks {
        float[] fromPos = {0f, 0f, 0f};
        float[] toPos = {3f, 4f, 0f};
        String fromWorld;
        String toWorld;
        boolean inCell = true;
        boolean actor;
        boolean player;
        boolean exterior;
        float terrain;
        float[] rotated;
        boolean inverseOrder;
        float[] movedDiff;
        String placedItem;
        int direction = -1;
        int scaleCalls;
        // Batch next26 Slice 1: platform-carry recording state.
        boolean baseNode = true;
        float[] attitude = {0f, 0f, 0f, 1f};
        List<String> standingOn = new ArrayList<>();
        final List<String> moveIds = new ArrayList<>();
        final List<float[]> moveDiffs = new ArrayList<>();
        float frameDuration = 0.5f;

        @Override public String searchPtr(String id) { return "to1".equals(id) ? "to1" : ""; }
        @Override public boolean isInCell(String id) { return inCell; }
        @Override public String worldspaceOf(String id) {
            return "to1".equals(id) ? toWorld : fromWorld;
        }

        @Override public float[] positionOf(String id) {
            return "to1".equals(id) ? toPos : fromPos;
        }

        @Override public boolean isActor(String id) { return actor; }
        @Override public boolean isPlayer(String id) { return player; }
        @Override public boolean isCellExterior(String id) { return exterior; }
        @Override public float terrainHeightAt(float[] pos, String ws) { return terrain; }
        @Override public void rotateObject(String id, float[] rot, boolean inverse) {
            rotated = rot.clone();
            inverseOrder = inverse;
        }

        @Override public String moveObjectBy(String id, float[] diff, boolean adjust) {
            movedDiff = diff.clone();
            moveIds.add(id);
            moveDiffs.add(diff.clone());
            return id;
        }

        @Override public boolean hasBaseNode(String id) { return baseNode; }
        @Override public float[] attitudeOf(String id) { return attitude.clone(); }
        @Override public List<String> getActorsStandingOn(String id) { return standingOn; }

        @Override public String createItem(String itemId) {
            placedItem = itemId;
            return "newitem";
        }

        @Override public String safePlaceObject(String itemId, String actorId, int dir, float dist) {
            direction = dir;
            return "placed1";
        }

        @Override public void scaleObject(String id, float scale) { scaleCalls++; }
        @Override public float scaleOf(String id) { return 2f; }
        @Override public float getFrameDuration() { return frameDuration; }
    }

    private static TransformationExtensions.Keyword keyword(String name) {
        for (TransformationExtensions.Keyword keyword : TransformationExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    @Test
    void keywordTablesMatchOpenMW() {
        assertEquals('f', keyword("getdistance").returnType);
        assertEquals("c", keyword("getdistance").args);
        assertEquals(0x200031e, keyword("getdistance").code);
        assertEquals("ffffczz", keyword("positioncell").args);
        assertEquals("clflX", keyword("placeatme").args);
        assertEquals(keyword("resetactors").code, keyword("ra").code);
        assertEquals(24, TransformationExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        // transformationextensions.cpp:813-863: forty-one segment5 installs.
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        TransformationExtensions.installOpcodes(segment5, segment3);
        assertEquals(41, segment5.size());
        assertEquals(0, segment3.size());
    }

    @Test
    void getDistanceUsesDoubleMathThreeFourFive() {
        // diff = (3,4,0); sqrt(3*3 + 4*4 + 0) = sqrt(25) = 5 (transformationextensions.cpp:97-104).
        FakeTransform fake = new FakeTransform();
        fake.fromWorld = "ws";
        fake.toWorld = "ws";
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "to1");
        runtime.push(0);
        new TransformationExtensions.OpGetDistance(false, fake).execute(runtime);
        assertEquals(5f, runtime.get(0).floatValue);
    }

    @Test
    void getDistanceAcrossWorldspacesIsFloatMax() {
        // transformationextensions.cpp:92-94: different worldspaces -> numeric_limits<float>::max().
        FakeTransform fake = new FakeTransform();
        fake.fromWorld = "a";
        fake.toWorld = "b";
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "to1");
        runtime.push(0);
        new TransformationExtensions.OpGetDistance(false, fake).execute(runtime);
        assertEquals(Float.MAX_VALUE, runtime.get(0).floatValue);
    }

    @Test
    void setPosZClampsActorsToTerrainHeight() {
        // transformationextensions.cpp:315-329: actor, exterior, z 5 < terrain 12 -> z = 12,
        // so the move diff is (0, 0, 12 - 30) = (0, 0, -18) from curPos (10, 20, 30).
        FakeTransform fake = new FakeTransform();
        fake.actor = true;
        fake.exterior = true;
        fake.terrain = 12f;
        fake.fromPos = new float[] {10f, 20f, 30f};
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "z");
        runtime.push(5f);
        runtime.push(0);
        new TransformationExtensions.OpSetPos(false, fake).execute(runtime);
        assertEquals(0f, fake.movedDiff[0]);
        assertEquals(0f, fake.movedDiff[1]);
        assertEquals(-18f, fake.movedDiff[2]);
    }

    @Test
    void positionConvertsNonPlayerZRotMinutesToDegrees() {
        // transformationextensions.cpp:493-497: non-player zRot 5400 minutes / 60 = 90 degrees
        // = PI/2 radians. rot z out = 90 * (PI/180) = 1.5707963705062866 in float.
        FakeTransform fake = new FakeTransform();
        fake.actor = true;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        // Megapack stack: zRot pushed first (bottom), then z, y, x on top.
        runtime.push(5400f);
        runtime.push(0f);
        runtime.push(0f);
        runtime.push(0f);
        new TransformationExtensions.OpPosition(false, fake).execute(runtime);
        assertEquals((float) (Math.PI / 2), fake.rotated[2], 1e-6);
    }

    @Test
    void rotateForcesPlayerOntoZAxis() {
        // transformationextensions.cpp:646-648: player rotates on Z regardless of axis.
        // rotation = DegreesToRadians(90 * 0.5 frame) = 45 degrees = PI/4 radians.
        FakeTransform fake = new FakeTransform();
        fake.player = true;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "x");
        runtime.push(90f);
        runtime.push(0);
        new TransformationExtensions.OpRotate(false, fake).execute(runtime);
        assertEquals(0f, fake.rotated[0]);
        assertEquals((float) (Math.PI / 4), fake.rotated[2], 1e-6);
    }

    @Test
    void placeAtRejectsInvalidDirectionAndScalesPlacements() {
        // transformationextensions.cpp:609-627: direction 4 throws; each placed copy takes
        // the actor's scale (fake scaleOf = 2).
        FakeTransform fake = new FakeTransform();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "item1");
        runtime.push(4);
        runtime.push(10f);
        runtime.push(1);
        runtime.push(0);
        assertThrows(RuntimeException.class,
            () -> new TransformationExtensions.OpPlaceAt(false, false, fake).execute(runtime));

        MwRuntime runtime2 = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "item1");
        runtime2.push(0);
        runtime2.push(10f);
        runtime2.push(2);
        runtime2.push(0);
        new TransformationExtensions.OpPlaceAt(false, false, fake).execute(runtime2);
        assertEquals(0, fake.direction);
        assertEquals(2, fake.scaleCalls);
        assertEquals("item1", fake.placedItem);
    }

    // Batch next26 Slice 1 rows. Implicit target in every row is the
    // FakeContext default "actor1"; the rider is "rider1". Stack for
    // Move/MoveWorld: speed pushed first, axis literal index on top
    // (OpMove reads get(0) as axis, pops, then get(0) as speed).
    // Fake frame duration defaults to 0.5.

    @Test
    void moveWorldCarriesStandingActorsFirst() {
        // transformationextensions.cpp:760-793: diff = 4 * 0.5 = 2.0 on z;
        // standing actors move BEFORE the platform itself.
        FakeTransform fake = new FakeTransform();
        fake.standingOn.add("rider1");
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "z");
        runtime.push(4f);
        runtime.push(0);
        new TransformationExtensions.OpMoveWorld(false, fake).execute(runtime);
        assertEquals(List.of("rider1", "actor1"), fake.moveIds);
        for (float[] diff : fake.moveDiffs) {
            assertEquals(0f, diff[0]);
            assertEquals(0f, diff[1]);
            assertEquals(2f, diff[2]);
        }
    }

    @Test
    void moveRotatesDiffByAttitudeAndCarriesSameDiff() {
        // transformationextensions.cpp:714-758: Move diff = attitude * (axis * speed * dt).
        // Attitude = +90 degrees about Z, axis x, speed 8 * dt 0.5 = 4 -> diff (0, 4, 0);
        // the standing rider receives the identical rotated diff.
        FakeTransform fake = new FakeTransform();
        fake.standingOn.add("rider1");
        fake.attitude = new float[] {0f, 0f, 0.7071068f, 0.7071068f};
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "x");
        runtime.push(8f);
        runtime.push(0);
        new TransformationExtensions.OpMove(false, fake).execute(runtime);
        assertEquals(List.of("rider1", "actor1"), fake.moveIds);
        for (float[] diff : fake.moveDiffs) {
            assertEquals(0f, diff[0], 1e-4);
            assertEquals(4f, diff[1], 1e-4);
            assertEquals(0f, diff[2], 1e-4);
        }
    }

    @Test
    void moveRequiresBaseNodeButMoveWorldDoesNot() {
        // transformationextensions.cpp:747-748: Move silently no-ops without a base
        // node; MoveWorld (760-793) has no such gate.
        FakeTransform fake = new FakeTransform();
        fake.baseNode = false;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "z");
        runtime.push(4f);
        runtime.push(0);
        new TransformationExtensions.OpMove(false, fake).execute(runtime);
        assertEquals(List.of(), fake.moveIds);

        MwRuntime runtime2 = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "z");
        runtime2.push(4f);
        runtime2.push(0);
        new TransformationExtensions.OpMoveWorld(false, fake).execute(runtime2);
        assertEquals(List.of("actor1"), fake.moveIds);
    }

    @Test
    void moveBadAxisDoesNothing() {
        // Axis "w" matches no branch after both args are popped: no carry, no self move.
        FakeTransform fake = new FakeTransform();
        fake.standingOn.add("rider1");
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "w");
        runtime.push(4f);
        runtime.push(0);
        new TransformationExtensions.OpMove(false, fake).execute(runtime);
        assertEquals(List.of(), fake.moveIds);

        MwRuntime runtime2 = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "w");
        runtime2.push(4f);
        runtime2.push(0);
        new TransformationExtensions.OpMoveWorld(false, fake).execute(runtime2);
        assertEquals(List.of(), fake.moveIds);
    }

    @Test
    void moveWorldEmptyStandingListMovesSelfOnly() {
        FakeTransform fake = new FakeTransform();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "z");
        runtime.push(4f);
        runtime.push(0);
        new TransformationExtensions.OpMoveWorld(false, fake).execute(runtime);
        assertEquals(List.of("actor1"), fake.moveIds);
        assertEquals(2f, fake.moveDiffs.get(0)[2]);
    }

    @Test
    void moveZeroDurationStillCarriesWithZeroDiff() {
        // movement = speed * 0 = 0; upstream still fires carry + self calls.
        FakeTransform fake = new FakeTransform();
        fake.frameDuration = 0f;
        fake.standingOn.add("rider1");
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "z");
        runtime.push(4f);
        runtime.push(0);
        new TransformationExtensions.OpMoveWorld(false, fake).execute(runtime);
        assertEquals(List.of("rider1", "actor1"), fake.moveIds);
        assertEquals(0f, fake.moveDiffs.get(0)[2]);
    }

    @Test
    void setPosPlatformDoesNotClamp() {
        // transformationextensions.cpp:315-329 clamp is actor-only: a platform
        // (actor=false) set to z=5 from z=30 moves by (0, 0, -25) even though
        // terrain height 12 would clamp an actor (contrast setPosZClampsActorsToTerrainHeight).
        FakeTransform fake = new FakeTransform();
        fake.actor = false;
        fake.exterior = true;
        fake.terrain = 12f;
        fake.fromPos = new float[] {10f, 20f, 30f};
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "z");
        runtime.push(5f);
        runtime.push(0);
        new TransformationExtensions.OpSetPos(false, fake).execute(runtime);
        assertEquals(0f, fake.movedDiff[0]);
        assertEquals(0f, fake.movedDiff[1]);
        assertEquals(-25f, fake.movedDiff[2]);
    }

    @Test
    void rotateNonPlayerAppliesToNamedAxis() {
        // transformationextensions.cpp:646-656: non-player x rotation adds
        // DegreesToRadians(90 * 0.5) = PI/4 to rot.x; rot.z untouched.
        FakeTransform fake = new FakeTransform();
        fake.player = false;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "x");
        runtime.push(90f);
        runtime.push(0);
        new TransformationExtensions.OpRotate(false, fake).execute(runtime);
        assertEquals((float) (Math.PI / 4), fake.rotated[0], 1e-6);
        assertEquals(0f, fake.rotated[2]);
    }

    @Test
    void quaternionHelpersKeepIdentity() {
        // Identity attitude (0,0,0,1) leaves vectors unchanged; radiansToDegrees(PI) = 180.
        float[] diff = TransformationExtensions.quatRotateVec(
            new float[] {0f, 0f, 0f, 1f}, new float[] {1f, 2f, 3f});
        assertEquals(1f, diff[0]);
        assertEquals(2f, diff[1]);
        assertEquals(3f, diff[2]);
        assertEquals(180f, TransformationExtensions.radiansToDegrees((float) Math.PI), 1e-4);
        assertTrue(TransformationExtensions.quatMultiply(
            new float[] {0f, 0f, 0f, 1f}, new float[] {1f, 0f, 0f, 0f})[0] == 1f);
    }
}
