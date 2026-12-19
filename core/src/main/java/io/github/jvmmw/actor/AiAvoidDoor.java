package io.github.jvmmw.actor;

import java.util.List;

/**
 * AiPackage to have an actor avoid an opening door (aiavoiddoor.hpp:
 * 8-11 @ f4bec41): retreat from the door until it has finished opening,
 * the actor has walked clear, or one second has passed. Standalone port:
 * the ESM package list (esm/AiPackage.Kind) has no AVOIDDOOR row, so the
 * parent stacks this on door collision (worldimp.cpp:1447-1453) and on
 * neighbours (this package's own execute, aiavoiddoor.cpp:62-73).
 */
public final class AiAvoidDoor {
    // OpenMW aipackagetypeid.hpp:20 (AvoidDoor = 7)
    public static final int TYPE_ID = 7;
    // OpenMW aiavoiddoor.hpp:23-30 (makeDefaultOptions: priority 2, no cancel, no cancel-previous)
    public static final int PRIORITY = 2;
    public static final boolean CAN_CANCEL = false;
    public static final boolean SHOULD_CANCEL_PREVIOUS_AI = false;

    // OpenMW aiavoiddoor.cpp:16 (static const int MAX_DIRECTIONS = 4)
    static final int MAX_DIRECTIONS = 4;

    /** One neighbouring actor as execute() sees it (aiavoiddoor.cpp:65-73). */
    public interface Neighbor {
        /** neighbor == getPlayer() */
        boolean isPlayer();

        /** seq.getTypeId() of the neighbour's front AI package. */
        int frontTypeId();

        /** seq.stack(AiAvoidDoor(door), neighbor). */
        void stackAvoidDoor();
    }

    /** Environment calls OpenMW makes through the actor, door, world, and RNG. */
    public interface Env {
        float actorX();

        float actorY();

        float actorZ();

        /** door.getClass().getDoorState(door) == DoorState::Idle */
        boolean doorIdle();

        float doorX();

        float doorY();

        float doorZ();

        /** CreatureStats.setMovementFlag(Flag_Run, true). */
        void setRun(boolean run);

        /** steering zTurn(actor, targetAngleRadians, epsilonRadians). */
        boolean zTurn(float targetAngleRadians, float epsilonRadians);

        /** MovementSettings.mPosition[index] = value. */
        void setMovementPosition(int index, float value);

        /** MechanicsManager.getActorsInRange(pos, 100, actors) (aiavoiddoor.cpp:64). */
        List<? extends Neighbor> actorsInRange(float x, float y, float z, float range);

        /** Misc::Rng::rollDice(max, prng): a value in [0, max). */
        int rollDice(int max);
    }

    private final Object doorPtr;
    private float duration;
    private float lastPosX;
    private float lastPosY;
    private float lastPosZ;
    private int direction;

    // OpenMW aiavoiddoor.cpp:18-23 @ f4bec41 (mDuration=1, mDirection=0)
    public AiAvoidDoor(Object doorPtr) {
        this.duration = 1;
        this.doorPtr = doorPtr;
        this.direction = 0;
    }

    // OpenMW aiavoiddoor.cpp:25-76 @ f4bec41
    public boolean execute(Env env, float frameDuration) {
        float posX = env.actorX();
        float posY = env.actorY();
        float posZ = env.actorZ();

        if (duration == 1) { // If it just started, get the actor position as the stuck detection thing
            lastPosX = posX;
            lastPosY = posY;
            lastPosZ = posZ;
        }

        duration -= frameDuration; // Update timer

        if (duration < 0) {
            if (isStuck(posX, posY, posZ)) {
                adjustDirection(env);
                duration = 1; // reset timer
            } else {
                return true; // We have tried backing up for more than one second, we've probably cleared it
            }
        }

        if (env.doorIdle()) {
            return true; // Door is no longer opening
        }

        float doorX = env.doorX();
        float doorY = env.doorY();
        float x = posY - doorY;
        float y = posX - doorX;

        env.setRun(true);

        // Turn away from the door and move when turn completed
        if (env.zTurn((float) Math.atan2(y, x) + getAdjustedAngle(), AiSteering.degreesToRadians(5.f))) {
            env.setMovementPosition(1, 1);
        } else {
            env.setMovementPosition(1, 0);
        }
        env.setMovementPosition(0, 0);

        // Make all nearby actors also avoid the door
        for (Neighbor neighbor : env.actorsInRange(posX, posY, posZ, 100)) {
            if (neighbor.isPlayer()) {
                continue;
            }

            if (neighbor.frontTypeId() != TYPE_ID) {
                neighbor.stackAvoidDoor();
            }
        }

        return false;
    }

    // OpenMW aiavoiddoor.cpp:78-81 @ f4bec41
    public boolean isStuck(float actorX, float actorY, float actorZ) {
        float dx = actorX - lastPosX;
        float dy = actorY - lastPosY;
        float dz = actorZ - lastPosZ;
        return dx * dx + dy * dy + dz * dz < 10 * 10;
    }

    // OpenMW aiavoiddoor.cpp:83-87 @ f4bec41
    void adjustDirection(Env env) {
        direction = env.rollDice(MAX_DIRECTIONS);
    }

    // OpenMW aiavoiddoor.cpp:89-92 @ f4bec41
    float getAdjustedAngle() {
        return 2 * (float) Math.PI / MAX_DIRECTIONS * direction;
    }

    public Object doorPtr() {
        return doorPtr;
    }

    public float durationLeft() {
        return duration;
    }

    public int direction() {
        return direction;
    }
}
