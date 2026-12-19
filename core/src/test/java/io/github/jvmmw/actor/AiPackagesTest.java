package io.github.jvmmw.actor;

import io.github.jvmmw.esm.ItemRefNum;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Hand-computed from the OpenMW sources cited per test; no OpenMW unit
// tests cover these packages (searched components_tests/openmw_tests).
class AiPackagesTest {
    private static final double TOL = 0.001;

    // ---- AiSteering (steering.hpp:17-24, steering.cpp:16-43, mathutil.hpp:16-20, pathfinding.hpp:45-54)

    @Test
    void normalizeAngleWrapsToMinusPiPi() {
        // 3PI/2: fullTurns = 0.75 + 0.5 = 1.25; (1.25 - 1 - 0.5) * 2PI = -PI/2.
        assertEquals(-Math.PI / 2, AiSteering.normalizeAngle(3 * Math.PI / 2), 1e-12);
        assertEquals(0.0, AiSteering.normalizeAngle(0.0), 1e-12);
        // 2PI: fullTurns = 1.5; (1.5 - 1 - 0.5) * 2PI = 0.
        assertEquals(0.0, AiSteering.normalizeAngle(2 * Math.PI), 1e-12);
    }

    @Test
    void angularVelocityFloorsMultiplierAtOne() {
        // Base: DegreesToRadians(15 * 60) = 900 * PI/180 = 5PI = 15.707963.
        // Speed 100: max(100/200, 1) = 1, so still 5PI. Speed 400: max(2, 1) = 2, so 10PI.
        assertEquals(15.707963, AiSteering.getAngularVelocity(200f), TOL);
        assertEquals(15.707963, AiSteering.getAngularVelocity(100f), TOL);
        assertEquals(31.415927, AiSteering.getAngularVelocity(400f), TOL);
    }

    @Test
    void angleToDirConversions() {
        // getZAngleToDir = atan2(x, y): (1,0) -> PI/2, (0,1) -> 0.
        assertEquals(Math.PI / 2, AiSteering.getZAngleToDir(1f, 0f, 0f), TOL);
        assertEquals(0.0, AiSteering.getZAngleToDir(0f, 1f, 0f), TOL);
        // getXAngleToDir = -asin(z/len): (0,0,5) -> -asin(1) = -PI/2; (3,0,4) -> -asin(0.8) = -0.927295.
        assertEquals(-Math.PI / 2, AiSteering.getXAngleToDir(0f, 0f, 5f), TOL);
        assertEquals(-0.927295, AiSteering.getXAngleToDir(3f, 0f, 4f), TOL);
        // Zero direction is the guarded case: 0.
        assertEquals(0.0, AiSteering.getXAngleToDir(0f, 0f, 0f), TOL);
    }

    @Test
    void smoothTurnClampsToLimitAndRespectsEpsilon() {
        FakeTurnActor actor = new FakeTurnActor();
        // frameDuration 1/60 at speed 200: limit = 5PI * (1/60) = 0.261799.
        boolean turned = AiSteering.smoothTurn(actor, 1.0f, 2, AiSteering.degreesToRadians(0.5f), 1f / 60f, false);
        assertFalse(turned);
        assertEquals(0.261799, actor.rotation[2], TOL);

        // Within epsilon (0.5 degrees = 0.008727): reached, rotation untouched.
        actor.rotation[2] = 0f;
        turned = AiSteering.smoothTurn(actor, 0.001f, 2, AiSteering.degreesToRadians(0.5f), 1f / 60f, false);
        assertTrue(turned);
        assertEquals(0f, actor.rotation[2], TOL);

        // Inside the limit: the full diff is written.
        turned = AiSteering.smoothTurn(actor, 0.1f, 2, AiSteering.degreesToRadians(0.5f), 1f / 60f, false);
        assertFalse(turned);
        assertEquals(0.1, actor.rotation[2], TOL);
    }

    // ---- AiFace (aiface.cpp:13-18)

    @Test
    void faceTurnsTowardPointWithThreeDegreeEpsilon() {
        FakeFaceEnv env = new FakeFaceEnv(0f, 0f, 0f);
        AiFace face = new AiFace(10f, 0f);
        // dir = (10, 0, 0) - (0,0,0); atan2(dir.x, dir.y) = atan2(10, 0) = PI/2. Epsilon = 3 degrees.
        assertTrue(face.execute(env));
        assertEquals(Math.PI / 2, env.lastTarget, TOL);
        assertEquals(0.052360, env.lastEpsilon, TOL);

        env.result = false;
        new AiFace(0f, 10f).execute(env);
        // atan2(0, 10) = 0.
        assertEquals(0.0, env.lastTarget, TOL);

        new AiFace(-10f, 0f).execute(env);
        // atan2(-10, 0) = -PI/2.
        assertEquals(-Math.PI / 2, env.lastTarget, TOL);
    }

    // ---- AiBreathe (aibreathe.cpp:13-34; fHoldBreathTime = 20, half = 10)

    @Test
    void breatheRunsUpUnderHalfBreathOnlyForNpcs() {
        FakeBreatheEnv env = new FakeBreatheEnv(true, 9.99f);
        // 9.99 < 20/2 = 10: run, swim up (movement Y = 1), pitch to -PI/2 on axis 0, not finished.
        assertFalse(new AiBreathe().execute(env));
        assertTrue(env.run);
        assertEquals(1f, env.movementY, TOL);
        assertEquals(-Math.PI / 2, env.lastTurnTarget, TOL);
        assertEquals(0, env.lastTurnAxis);

        // Exactly half breath left is not lesser than half: finished, nothing touched.
        env = new FakeBreatheEnv(true, 10f);
        assertTrue(new AiBreathe().execute(env));
        assertFalse(env.run);
        assertEquals(0, env.turnCalls);

        // Creatures never take this branch.
        env = new FakeBreatheEnv(false, 0f);
        assertTrue(new AiBreathe().execute(env));
        assertFalse(env.run);
    }

    // ---- AiAvoidDoor (aiavoiddoor.cpp:16-92)

    @Test
    void avoidDoorTurnsAwayAndStacksNeighbours() {
        FakeAvoidDoorEnv env = new FakeAvoidDoorEnv(0f, 0f, 0f);
        env.doorX = 10f;
        AiAvoidDoor door = new AiAvoidDoor("doorRef");
        // Timer 1 - 0.1 = 0.9 (not < 0). x = posY - doorY = 0; y = posX - doorX = -10.
        // atan2(-10, 0) = -PI/2, direction 0 adds 0. Epsilon = 5 degrees = 0.087266.
        assertFalse(door.execute(env, 0.1f));
        assertEquals(-Math.PI / 2, env.lastZTurnTarget, TOL);
        assertEquals(0.087266, env.lastZTurnEpsilon, TOL);
        assertTrue(env.run);
        assertEquals(1f, env.movement[1], TOL);
        assertEquals(0f, env.movement[0], TOL);
        // Player skipped, front AvoidDoor (type 7) skipped, the other neighbour stacked.
        assertEquals(1, env.stacked);
        assertEquals(0.9, door.durationLeft(), TOL);
    }

    @Test
    void avoidDoorStuckBoundaryAndTimerExpiry() {
        AiAvoidDoor door = new AiAvoidDoor("doorRef");
        // mLastPos is (0,0,0) before the first execute seeds it: len2(9,0,0) = 81 < 100 stuck;
        // len2(10,0,0) = 100 is not < 100.
        assertTrue(door.isStuck(9f, 0f, 0f));
        assertFalse(door.isStuck(10f, 0f, 0f));

        FakeAvoidDoorEnv env = new FakeAvoidDoorEnv(30f, 0f, 0f);
        // First frame seeds mLastPos = (30,0,0), timer 1 - 1.5 = -0.5 < 0, moved 0 < 100: stuck,
        // so direction re-rolls (fake dice 2) and the timer resets to 1 instead of finishing.
        env.diceResult = 2;
        assertFalse(door.execute(env, 1.5f));
        assertEquals(2, door.direction());
        assertEquals(1f, door.durationLeft(), TOL);
        // Adjusted angle = 2 * PI / 4 * 2 = PI, added to atan2(y, x) of the door offset.
        // Door at (0,0), actor (30,0): x = 0 - 0 = 0, y = 30 - 0 = 30, atan2(30, 0) = PI/2; PI/2 + PI = 3PI/2.
        assertEquals(3 * Math.PI / 2, env.lastZTurnTarget, TOL);
    }

    @Test
    void avoidDoorFinishedWhenClearOrDoorIdle() {
        // Stuck check passes once clear: seed at origin, then jump far and expire the timer.
        FakeAvoidDoorEnv env = new FakeAvoidDoorEnv(0f, 0f, 0f);
        AiAvoidDoor door = new AiAvoidDoor("doorRef");
        door.execute(env, 0.1f);
        env.actorX = 30f;
        int idleCallsBefore = env.doorIdleCalls;
        // Timer 0.9 - 1.0 = -0.1 < 0; len2(30,0,0) = 900, not < 100: finished before the idle check.
        assertTrue(door.execute(env, 1.0f));
        assertEquals(idleCallsBefore, env.doorIdleCalls);

        FakeAvoidDoorEnv idleEnv = new FakeAvoidDoorEnv(0f, 0f, 0f);
        idleEnv.doorIdle = true;
        assertTrue(new AiAvoidDoor("doorRef").execute(idleEnv, 0.1f));
    }

    // ---- AiCast (aicast.cpp:19-102, aicombataction.cpp:26-48,61-68)

    @Test
    void castInitialDistanceFromRangeTypes() {
        // suggestCombatRange: Touch -> fCombatDistance 128; else 128 * max(2, 0.7460938) * 4 = 1024.
        assertEquals(128.0, AiCast.getInitialDistance(AiCast.RANGE_TOUCH), TOL);
        assertEquals(1024.0, AiCast.getInitialDistance(AiCast.RANGE_TARGET), TOL);
        assertEquals(1024.0, AiCast.getInitialDistance(AiCast.RANGE_SELF), TOL);
    }

    @Test
    void castSelfTargetSkipsPathingAndCastsOnce() {
        FakeCastEnv env = new FakeCastEnv();
        env.selfToken = new Object();
        env.actorId = "caster";
        env.actorHalfZ = 20f;
        AiCast cast = new AiCast("caster", "heal", false, 100f);
        // Same id as caster: target is the caster, no pathTo. Torso lift: 20 * 2 * 0.75 = 30 on both
        // actor and (self) target is skipped for the target, so dir = (0,0,-30):
        // Z angle atan2(0,0) = 0, X angle -asin(-30/30) = PI/2.
        assertFalse(cast.execute(env, 0.1f));
        assertEquals(0, env.pathCalls);
        assertEquals(0.0, env.turnTargets[0], TOL);
        assertEquals(Math.PI / 2, env.turnTargets[1], TOL);
        assertEquals(1, env.castCalls);
        assertTrue(cast.isCasting());

        // Still casting (other spell in flight is ours): not finished, no second cast.
        env.castingNow = true;
        assertFalse(cast.execute(env, 0.1f));
        assertEquals(1, env.castCalls);

        // Cast finished: package finishes.
        env.castingNow = false;
        assertTrue(cast.execute(env, 0.1f));
    }

    @Test
    void castWaitsForPathAndForOtherCasts() {
        FakeCastEnv env = new FakeCastEnv();
        env.selfToken = new Object();
        env.actorId = "caster";
        env.targetToken = new Object();
        env.targetIsActor = true;
        env.targetX = 100f;
        env.targetHalfZ = 20f;
        env.actorHalfZ = 20f;
        AiCast cast = new AiCast("victim", "firebite", false, 100f);

        // Not in range yet and not scripted: pathTo false holds the package, no turns.
        env.pathResult = false;
        assertFalse(cast.execute(env, 0.1f));
        assertEquals(1, env.pathCalls);
        assertEquals(100.0, env.lastPathTolerance, TOL);
        assertEquals(0, env.turnCalls);

        // In range: target torso lift 20 * 2 * 0.75 = 30 matches the actor lift, dir = (100,0,0):
        // Z angle atan2(100,0) = PI/2, X angle -asin(0) = 0. Epsilon 3 degrees.
        env.pathResult = true;
        assertFalse(cast.execute(env, 0.1f));
        assertEquals(Math.PI / 2, env.turnTargets[0], TOL);
        assertEquals(0.0, env.turnTargets[1], TOL);
        assertEquals(0.052360, env.turnEpsilon, TOL);

        // Someone else is already casting: wait without casting.
        FakeCastEnv busy = new FakeCastEnv();
        busy.selfToken = env.selfToken;
        busy.actorId = "caster";
        busy.targetToken = env.targetToken;
        busy.targetIsActor = true;
        busy.targetX = 100f;
        busy.targetHalfZ = 20f;
        busy.actorHalfZ = 20f;
        busy.castingNow = true;
        AiCast busyCast = new AiCast("victim", "firebite", false, 100f);
        assertFalse(busyCast.execute(busy, 0.1f));
        assertEquals(0, busy.castCalls);
    }

    @Test
    void castMissingTargetFinishesAndScriptedSkipsPath() {
        FakeCastEnv env = new FakeCastEnv();
        env.selfToken = new Object();
        env.actorId = "caster";
        env.targetToken = null;
        assertTrue(new AiCast("ghost", "firebite", false, 100f).execute(env, 0.1f));

        env.targetToken = new Object();
        env.targetIsActor = false;
        env.targetX = 100f;
        // Scripted: pathTo is never consulted even though it would say false.
        env.pathResult = false;
        AiCast scripted = new AiCast("victim", "firebite", true, 100f);
        assertFalse(scripted.execute(env, 0.1f));
        assertEquals(0, env.pathCalls);
        assertEquals(1, env.castCalls);
        assertTrue(env.lastCastScripted);
    }

    // ---- AiPursue (aipursue.cpp:20-90, aipackage.cpp:58-73)

    @Test
    void pursueStopsOnDeadActorMissingOrDeadTargetAndNoBounty() {
        FakePursueEnv env = new FakePursueEnv();
        AiPursue pursue = new AiPursue(new ItemRefNum(7, 0));

        env.actorDead = true;
        assertTrue(pursue.execute(env, 0.1f));

        env.actorDead = false;
        env.targetToken = null;
        assertTrue(pursue.execute(env, 0.1f));

        env.targetToken = new Object();
        env.targetCount = 0;
        assertTrue(pursue.execute(env, 0.1f));
        env.targetCount = 1;
        env.targetEnabled = false;
        assertTrue(pursue.execute(env, 0.1f));
        env.targetEnabled = true;
        env.targetHasBaseNode = false;
        assertTrue(pursue.execute(env, 0.1f));
        env.targetHasBaseNode = true;
        env.targetDead = true;
        assertTrue(pursue.execute(env, 0.1f));
        env.targetDead = false;
        env.targetBounty = 0;
        assertTrue(pursue.execute(env, 0.1f));
    }

    @Test
    void pursueHiddenTargetNeedsAwarenessCheck() {
        FakePursueEnv env = new FakePursueEnv();
        env.targetMagicallyHidden = true;
        env.awareness = false;
        AiPursue pursue = new AiPursue(new ItemRefNum(7, 0));
        // Hidden and not spotted: hold position (false), draw state untouched.
        assertFalse(pursue.execute(env, 0.1f));
        assertFalse(env.drawNothing);

        // Spotted: falls through to the run below.
        env.awareness = true;
        assertFalse(pursue.execute(env, 0.1f));
        assertTrue(env.drawNothing);
        assertTrue(env.run);
    }

    @Test
    void pursueArrestsOnlyWhenCloseWithLineOfSight() {
        FakePursueEnv env = new FakePursueEnv();
        env.targetX = 30f;
        env.targetY = 40f;
        AiPursue pursue = new AiPursue(new ItemRefNum(7, 0));

        // pathTo args: tolerance 100, end tolerance = true distance sqrt(30^2 + 40^2) = 50.
        // Reached without LOS: keep trying, no arrest.
        env.pathResult = true;
        env.los = false;
        assertFalse(pursue.execute(env, 0.1f));
        assertEquals(100.0, env.lastPathTolerance, TOL);
        assertEquals(50.0, env.lastEndTolerance, TOL);
        assertFalse(env.arrested);

        // Reached with LOS: arrest dialogue and finish; the run flag is never set on this path.
        env.los = true;
        assertTrue(pursue.execute(env, 0.1f));
        assertTrue(env.arrested);
        assertFalse(env.run);

        // Z separation defeats the arrival check even when pathTo says reached:
        // |150 - 0| = 150 is not < 100, so it runs instead.
        FakePursueEnv high = new FakePursueEnv();
        high.targetZ = 150f;
        high.pathResult = true;
        assertFalse(new AiPursue(new ItemRefNum(7, 0)).execute(high, 0.1f));
        assertTrue(high.run);
        assertFalse(high.arrested);
    }

    @Test
    void pursueWriteStateRoundTripsTargetRefNum() {
        AiPursue pursue = new AiPursue(new ItemRefNum(42, 3));
        AiPursue.PursueState state = pursue.writeState();
        assertEquals("PURS", state.typeFourCc());
        assertEquals(new ItemRefNum(42, 3), state.targetActor());
        assertEquals(new ItemRefNum(42, 3), AiPursue.fromState(state).targetActor());

        // Null refnum stores as UNSET, whose getTarget is the empty result.
        AiPursue unset = new AiPursue(null);
        assertEquals(ItemRefNum.UNSET, unset.targetActor());
        FakePursueEnv env = new FakePursueEnv();
        assertNull(unset.getTarget(env));
        assertEquals(0, env.ptrCalls);
    }

    // ---- AiObstacle (obstacle.cpp:44-222)

    @Test
    void obstacleCheckStuckTimelineAndEvadeDuration() {
        AiObstacle.ObstacleCheck check = new AiObstacle.ObstacleCheck();
        // Frame 1 (Initial -> Norm): prev = (0,0,0), initial distance to (100,0,0) = 100.
        check.update(0f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD | AiObstacle.FLAG_RIGHT, 200f);
        assertFalse(check.isEvading());
        // Frame 2: moved 0 < distSameSpot 0.5 * 200 * 0.5 = 50, so Norm -> CheckStuck (state 0.5).
        check.update(0f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD | AiObstacle.FLAG_RIGHT, 200f);
        assertFalse(check.isEvading());
        // Frame 3: state 0.5 + 0.5 = 1.0 < durationSameSpot 1.5: still checking.
        check.update(0f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD | AiObstacle.FLAG_RIGHT, 200f);
        assertFalse(check.isEvading());
        // Frame 4: state 1.5 is not < 1.5: Evade.
        check.update(0f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD | AiObstacle.FLAG_RIGHT, 200f);
        assertTrue(check.isEvading());

        // OpenMW quirk (obstacle.cpp:194-205): the loop walks a local
        // newEvadeDirectionIndex (6 -> 0, Forward, supported) but never
        // stores it back, so takeEvasiveAction still reads entry 6:
        // (-1, 1) = left and forward.
        float[] movement = new float[2];
        check.takeEvasiveAction(movement);
        assertEquals(-1f, movement[0], TOL);
        assertEquals(1f, movement[1], TOL);

        // Evade lasts durationToEvade 1: 0.5 keeps evading, the next 0.5 ends it.
        check.update(0f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD, 200f);
        assertTrue(check.isEvading());
        check.update(0f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD, 200f);
        assertFalse(check.isEvading());
    }

    @Test
    void obstacleCheckProgressResetsAndClearRestarts() {
        AiObstacle.ObstacleCheck check = new AiObstacle.ObstacleCheck();
        check.update(0f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD, 200f);
        // Moved 60 toward the destination: movedDistance 100 - 40 = 60 >= 50 and
        // movedFromInitial 100 - 40 = 60 >= 50, so back to Norm, not CheckStuck.
        check.update(60f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD, 200f);
        // Standing still now enters CheckStuck from Norm.
        check.update(60f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD, 200f);
        check.update(60f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD, 200f);
        check.update(60f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD, 200f);
        assertTrue(check.isEvading());

        // clear() returns to Initial whatever the state was.
        check.clear();
        assertFalse(check.isEvading());
        check.update(60f, 0f, 0f, 100f, 0f, 0f, 0.5f, AiObstacle.FLAG_FORWARD, 200f);
        assertFalse(check.isEvading());
    }

    @Test
    void nearbyDoorSkipsDisabledMovingRotatedFarAndOffAngleDoors() {
        Object disabled = new Object();
        Object moving = new Object();
        Object rotated = new Object();
        Object far = new Object();
        Object behind = new Object();
        Object ahead = new Object();
        List<AiObstacle.Door> doors = new ArrayList<>();
        doors.add(new AiObstacle.Door(disabled, false, true, true, 0f, 0f, 50f, 0f));
        doors.add(new AiObstacle.Door(moving, true, false, false, 0f, 0f, 50f, 0f));
        doors.add(new AiObstacle.Door(rotated, true, false, true, 0.1f, 0f, 50f, 0f));
        // Far: len2 (0,200) = 40000 > 100^2 = 10000.
        doors.add(new AiObstacle.Door(far, true, false, true, 0f, 0f, 200f, 0f));
        // Behind: facing (0,1,0), to-door (0,-1,0): angle acos(-1) = PI > PI/3.
        doors.add(new AiObstacle.Door(behind, true, false, true, 0f, 0f, -50f, 0f));
        // Ahead: Z is zeroed on both sides, so (0,50,999) still reads 50 away at angle 0.
        doors.add(new AiObstacle.Door(ahead, true, false, true, 0f, 0f, 50f, 999f));

        // Actor facing is passed unnormalized (0,10,0) as attitude * (0,1,0) may be.
        Object found = AiObstacle.getNearbyDoor(doors, 0f, 0f, 999f, 0f, 10f, 0f, 100f);
        assertSame(ahead, found);
        assertTrue(AiObstacle.proximityToDoor(doors, 0f, 0f, 999f, 0f, 10f, 0f, 100f));

        doors.remove(doors.size() - 1);
        assertNull(AiObstacle.getNearbyDoor(doors, 0f, 0f, 999f, 0f, 10f, 0f, 100f));
        assertFalse(AiObstacle.proximityToDoor(doors, 0f, 0f, 999f, 0f, 10f, 0f, 100f));
    }

    @Test
    void nearbyDoorAngleWindowIsSixtyDegrees() {
        Object inside = new Object();
        Object outside = new Object();
        List<AiObstacle.Door> doors = new ArrayList<>();
        // 70 degrees off facing: (sin70, cos70) * 50 = (46.98, 17.10), angle PI/2-ish 1.222 > PI/3 1.047.
        doors.add(new AiObstacle.Door(outside, true, false, true, 0f, 46.98f, 17.10f, 0f));
        // 50 degrees off facing: (sin50, cos50) * 50 = (38.30, 32.14), angle 0.873 < PI/3.
        doors.add(new AiObstacle.Door(inside, true, false, true, 0f, 38.30f, 32.14f, 0f));
        assertSame(inside, AiObstacle.getNearbyDoor(doors, 0f, 0f, 0f, 0f, 1f, 0f, 100f));
    }

    // ---- Fakes

    private static final class FakeTurnActor implements AiSteering.TurnActor {
        final float[] rotation = new float[3];

        @Override
        public float rotation(int axis) {
            return rotation[axis];
        }

        @Override
        public void setRotation(int axis, float value) {
            rotation[axis] = value;
        }

        @Override
        public float maxSpeed() {
            return 200f;
        }
    }

    private static final class FakeFaceEnv implements AiFace.Env {
        private final float x;
        private final float y;
        private final float z;
        boolean result = true;
        float lastTarget;
        float lastEpsilon;

        FakeFaceEnv(float x, float y, float z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public float actorX() {
            return x;
        }

        @Override
        public float actorY() {
            return y;
        }

        @Override
        public float actorZ() {
            return z;
        }

        @Override
        public boolean zTurn(float targetAngleRadians, float epsilonRadians) {
            lastTarget = targetAngleRadians;
            lastEpsilon = epsilonRadians;
            return result;
        }
    }

    private static final class FakeBreatheEnv implements AiBreathe.Env {
        private final boolean npc;
        private final float timeToStartDrowning;
        boolean run;
        float movementY;
        int turnCalls;
        float lastTurnTarget;
        int lastTurnAxis;

        FakeBreatheEnv(boolean npc, float timeToStartDrowning) {
            this.npc = npc;
            this.timeToStartDrowning = timeToStartDrowning;
        }

        @Override
        public boolean isNpc() {
            return npc;
        }

        @Override
        public float timeToStartDrowning() {
            return timeToStartDrowning;
        }

        @Override
        public void setRun(boolean run) {
            this.run = run;
        }

        @Override
        public void setMovementPositionY(float value) {
            movementY = value;
        }

        @Override
        public boolean smoothTurn(float targetAngleRadians, int axis) {
            turnCalls++;
            lastTurnTarget = targetAngleRadians;
            lastTurnAxis = axis;
            return true;
        }
    }

    private static final class FakeNeighbor implements AiAvoidDoor.Neighbor {
        private final FakeAvoidDoorEnv env;
        private final boolean player;
        private final int frontTypeId;

        FakeNeighbor(FakeAvoidDoorEnv env, boolean player, int frontTypeId) {
            this.env = env;
            this.player = player;
            this.frontTypeId = frontTypeId;
        }

        @Override
        public boolean isPlayer() {
            return player;
        }

        @Override
        public int frontTypeId() {
            return frontTypeId;
        }

        @Override
        public void stackAvoidDoor() {
            env.stacked++;
        }
    }

    private static final class FakeAvoidDoorEnv implements AiAvoidDoor.Env {
        float actorX;
        float actorY;
        float actorZ;
        float doorX;
        float doorY;
        float doorZ;
        boolean doorIdle;
        int doorIdleCalls;
        boolean run;
        final float[] movement = new float[2];
        float lastZTurnTarget;
        float lastZTurnEpsilon;
        int diceResult;
        int stacked;
        final List<FakeNeighbor> neighbors = new ArrayList<>();

        FakeAvoidDoorEnv(float x, float y, float z) {
            actorX = x;
            actorY = y;
            actorZ = z;
            neighbors.add(new FakeNeighbor(this, true, 0));
            neighbors.add(new FakeNeighbor(this, false, AiAvoidDoor.TYPE_ID));
            neighbors.add(new FakeNeighbor(this, false, 0));
        }

        @Override
        public float actorX() {
            return actorX;
        }

        @Override
        public float actorY() {
            return actorY;
        }

        @Override
        public float actorZ() {
            return actorZ;
        }

        @Override
        public boolean doorIdle() {
            doorIdleCalls++;
            return doorIdle;
        }

        @Override
        public float doorX() {
            return doorX;
        }

        @Override
        public float doorY() {
            return doorY;
        }

        @Override
        public float doorZ() {
            return doorZ;
        }

        @Override
        public void setRun(boolean run) {
            this.run = run;
        }

        @Override
        public boolean zTurn(float targetAngleRadians, float epsilonRadians) {
            lastZTurnTarget = targetAngleRadians;
            lastZTurnEpsilon = epsilonRadians;
            return true;
        }

        @Override
        public void setMovementPosition(int index, float value) {
            movement[index] = value;
        }

        @Override
        public List<FakeNeighbor> actorsInRange(float x, float y, float z, float range) {
            return neighbors;
        }

        @Override
        public int rollDice(int max) {
            return diceResult;
        }
    }

    private static final class FakeCastEnv implements AiCast.Env {
        Object selfToken;
        Object targetToken;
        String actorId = "";
        boolean targetIsActor;
        float targetX;
        float targetY;
        float targetZ;
        float targetHalfZ;
        float actorHalfZ;
        boolean pathResult = true;
        int pathCalls;
        float lastPathTolerance;
        int turnCalls;
        final float[] turnTargets = new float[2];
        float turnEpsilon;
        boolean castingNow;
        int castCalls;
        boolean lastCastScripted;

        @Override
        public Object self() {
            return selfToken;
        }

        @Override
        public String actorId() {
            return actorId;
        }

        @Override
        public Object findTarget(String targetId) {
            return targetToken;
        }

        @Override
        public boolean targetIsActor(Object target) {
            return targetIsActor;
        }

        @Override
        public float targetX(Object target) {
            return targetX;
        }

        @Override
        public float targetY(Object target) {
            return targetY;
        }

        @Override
        public float targetZ(Object target) {
            return targetZ;
        }

        @Override
        public float targetHalfExtentsZ(Object target) {
            return targetHalfZ;
        }

        @Override
        public float actorX() {
            return 0f;
        }

        @Override
        public float actorY() {
            return 0f;
        }

        @Override
        public float actorZ() {
            return 0f;
        }

        @Override
        public float actorHalfExtentsZ() {
            return actorHalfZ;
        }

        @Override
        public boolean pathTo(float destX, float destY, float destZ, float duration, float destTolerance) {
            pathCalls++;
            lastPathTolerance = destTolerance;
            return pathResult;
        }

        @Override
        public boolean smoothTurn(float targetAngleRadians, int axis, float epsilonRadians) {
            // Slot 0 is the Z turn, slot 1 the X turn, however often execute runs.
            turnTargets[axis == 2 ? 0 : 1] = targetAngleRadians;
            turnCalls++;
            turnEpsilon = epsilonRadians;
            return true;
        }

        @Override
        public boolean isCastingSpell() {
            return castingNow;
        }

        @Override
        public void castSpell(String spellId, boolean scripted) {
            castCalls++;
            lastCastScripted = scripted;
        }
    }

    private static final class FakePursueEnv implements AiPursue.Env {
        Object targetToken = new Object();
        boolean actorDead;
        int ptrCalls;
        int targetCount = 1;
        boolean targetEnabled = true;
        boolean targetHasBaseNode = true;
        boolean targetMagicallyHidden;
        boolean awareness = true;
        boolean targetDead;
        int targetBounty = 10;
        boolean drawNothing;
        float targetX;
        float targetY;
        float targetZ;
        boolean pathResult;
        float lastPathTolerance;
        float lastEndTolerance;
        boolean los = true;
        boolean arrested;
        boolean run;

        @Override
        public boolean actorDead() {
            return actorDead;
        }

        @Override
        public Object ptrForRefNum(ItemRefNum refNum) {
            ptrCalls++;
            return targetToken;
        }

        @Override
        public boolean targetIsEmpty(Object target) {
            return target == null;
        }

        @Override
        public int targetCount(Object target) {
            return targetCount;
        }

        @Override
        public boolean targetEnabled(Object target) {
            return targetEnabled;
        }

        @Override
        public boolean targetHasBaseNode(Object target) {
            return targetHasBaseNode;
        }

        @Override
        public boolean targetMagicallyHidden(Object target) {
            return targetMagicallyHidden;
        }

        @Override
        public boolean awarenessCheck(Object target) {
            return awareness;
        }

        @Override
        public boolean targetDead(Object target) {
            return targetDead;
        }

        @Override
        public int targetBounty(Object target) {
            return targetBounty;
        }

        @Override
        public void setDrawStateNothing() {
            drawNothing = true;
        }

        @Override
        public float targetX(Object target) {
            return targetX;
        }

        @Override
        public float targetY(Object target) {
            return targetY;
        }

        @Override
        public float targetZ(Object target) {
            return targetZ;
        }

        @Override
        public float actorX() {
            return 0f;
        }

        @Override
        public float actorY() {
            return 0f;
        }

        @Override
        public float actorZ() {
            return 0f;
        }

        @Override
        public boolean pathTo(float destX, float destY, float destZ, float duration,
                              float destTolerance, float endTolerance) {
            lastPathTolerance = destTolerance;
            lastEndTolerance = endTolerance;
            return pathResult;
        }

        @Override
        public boolean hasLineOfSight(Object target) {
            return los;
        }

        @Override
        public void arrestPlayerDialogue() {
            arrested = true;
        }

        @Override
        public void setRun(boolean run) {
            this.run = run;
        }
    }
}

