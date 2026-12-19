package io.github.jvmmw.actor;

import java.util.List;

/**
 * Steers an actor around obstacles blocking its path (obstacle.hpp:
 * 25-57 @ f4bec41), plus the nearby-door proximity test the base
 * package uses to open doors and avoid walking through doorways
 * (obstacle.hpp:18-23). Standalone port: the mannequin's stepPath has
 * no per-actor destination/speed/supported-direction triple to feed
 * {@link ObstacleCheck#update} yet, so the parent wires it (see the
 * update parameter list, which mirrors aipackage.cpp:223,254-266).
 */
public final class AiObstacle {
    private AiObstacle() {
    }

    // OpenMW obstacle.cpp:21-24 (NOTE: determined empirically but probably need further tweaking)
    static final float DISTANCE_SAME_SPOT = 0.5f;
    static final float DURATION_SAME_SPOT = 1.5f;
    static final float DURATION_TO_EVADE = 1f;

    // OpenMW movementdirection.hpp:8-14 (MovementDirectionFlag bits)
    public static final int FLAG_FORWARD = 1 << 0;
    public static final int FLAG_BACK = 1 << 1;
    public static final int FLAG_LEFT = 1 << 2;
    public static final int FLAG_RIGHT = 1 << 3;

    /** One row of the evade table (obstacle.cpp:26-31). */
    record EvadeDirection(float movementX, float movementY, int requiredAnimation) {
    }

    // OpenMW obstacle.cpp:33-41 @ f4bec41
    static final EvadeDirection[] EVADE_DIRECTIONS = {
        new EvadeDirection(1.0f, 1.0f, FLAG_FORWARD),   // move to right and forward
        new EvadeDirection(1.0f, 0.0f, FLAG_RIGHT),     // move to right
        new EvadeDirection(1.0f, -1.0f, FLAG_BACK),     // move to right and backwards
        new EvadeDirection(0.0f, -1.0f, FLAG_BACK),     // move backwards
        new EvadeDirection(-1.0f, -1.0f, FLAG_BACK),    // move to left and backwards
        new EvadeDirection(-1.0f, 0.0f, FLAG_LEFT),     // move to left
        new EvadeDirection(-1.0f, 1.0f, FLAG_FORWARD),  // move to left and forward
    };

    /** A door as the GetNearbyDoorVisitor sees it (obstacle.cpp:52-95). */
    public record Door(Object ptr, boolean enabled, boolean deleted, boolean idle,
                       float doorRot, float x, float y, float z) {
    }

    // OpenMW obstacle.cpp:44-50 @ f4bec41
    public static boolean proximityToDoor(List<Door> doors, float actorX, float actorY, float actorZ,
                                          float dirX, float dirY, float dirZ, float minDist) {
        if (getNearbyDoor(doors, actorX, actorY, actorZ, dirX, dirY, dirZ, minDist) == null) {
            return false;
        } else {
            return true;
        }
    }

    // OpenMW obstacle.cpp:102-107 @ f4bec41 (GetNearbyDoorVisitor over the cell's doors, obstacle.cpp:52-100)
    public static Object getNearbyDoor(List<Door> doors, float actorX, float actorY, float actorZ,
                                       float dirX, float dirY, float dirZ, float minDist) {
        float posX = actorX;
        float posY = actorY;
        float posZ = 0f;
        float facingX = dirX;
        float facingY = dirY;
        float facingZ = dirZ;
        float dirLen = (float) Math.sqrt(facingX * facingX + facingY * facingY + facingZ * facingZ);
        if (dirLen != 0f) {
            facingX /= dirLen;
            facingY /= dirLen;
            facingZ /= dirLen;
        }

        for (Door door : doors) {
            if (!door.enabled() || door.deleted()) {
                continue;
            }

            if (!door.idle()) {
                continue;
            }

            if (door.doorRot() != 0) {
                continue;
            }

            float doorPosX = door.x();
            float doorPosY = door.y();
            float doorPosZ = 0f;

            float actorToDoorX = doorPosX - posX;
            float actorToDoorY = doorPosY - posY;
            float actorToDoorZ = doorPosZ - posZ;
            // Door is not close enough
            if (actorToDoorX * actorToDoorX + actorToDoorY * actorToDoorY + actorToDoorZ * actorToDoorZ
                > minDist * minDist) {
                continue;
            }

            float toLen = (float) Math.sqrt(actorToDoorX * actorToDoorX + actorToDoorY * actorToDoorY
                + actorToDoorZ * actorToDoorZ);
            if (toLen != 0f) {
                actorToDoorX /= toLen;
                actorToDoorY /= toLen;
                actorToDoorZ /= toLen;
            }
            float angle = (float) Math.acos(facingX * actorToDoorX + facingY * actorToDoorY
                + facingZ * actorToDoorZ);

            // Allow 60 degrees angle between actor and door
            if (angle < -(float) Math.PI / 3 || angle > (float) Math.PI / 3) {
                continue;
            }

            return door.ptr(); // found, stop searching
        }
        return null;
    }

    /** ObstacleCheck state machine (obstacle.hpp:25-57, obstacle.cpp:109-222). */
    public static final class ObstacleCheck {
        // OpenMW obstacle.hpp:43-49
        enum WalkState {
            Initial, Norm, CheckStuck, Evade
        }

        private WalkState walkState = WalkState.Initial;
        private float stateDuration = 0;
        private float initialDistance = 0;
        private int evadeDirectionIndex;
        private float prevX;
        private float prevY;
        private float prevZ;
        private float destinationX;
        private float destinationY;
        private float destinationZ;

        // OpenMW obstacle.cpp:109-112 @ f4bec41 (mEvadeDirectionIndex = size(evadeDirections) - 1)
        public ObstacleCheck() {
            this.evadeDirectionIndex = EVADE_DIRECTIONS.length - 1;
        }

        // OpenMW obstacle.cpp:114-117 @ f4bec41
        public void clear() {
            walkState = WalkState.Initial;
        }

        // OpenMW obstacle.cpp:119-122 @ f4bec41
        public boolean isEvading() {
            return walkState == WalkState.Evade;
        }

        /*
         * OpenMW obstacle.cpp:124-141 (state diagram comment) and
         * obstacle.cpp:142-216 @ f4bec41 (update). position/destination
         * are the actor-detoured values OpenMW reads from the actor;
         * currentSpeed is Class.getCurrentSpeed(actor) (obstacle.cpp:165)
         * and supportedMovementDirection is the caller's flag bits
         * (movementdirection.hpp:8-14).
         */
        public void update(float posX, float posY, float posZ,
                           float destX, float destY, float destZ,
                           float duration, int supportedMovementDirection, float currentSpeed) {
            if (walkState == WalkState.Initial) {
                walkState = WalkState.Norm;
                stateDuration = 0;
                prevX = posX;
                prevY = posY;
                prevZ = posZ;
                initialDistance = length(destX - posX, destY - posY, destZ - posZ);
                destinationX = destX;
                destinationY = destY;
                destinationZ = destZ;
                return;
            }

            if (walkState != WalkState.Evade) {
                if (destinationX != destX || destinationY != destY || destinationZ != destZ) {
                    initialDistance = length(destX - prevX, destY - prevY, destZ - prevZ);
                    destinationX = destX;
                    destinationY = destY;
                    destinationZ = destZ;
                }

                float distSameSpot = DISTANCE_SAME_SPOT * currentSpeed * duration;
                float prevDistance = length(destX - prevX, destY - prevY, destZ - prevZ);
                float currentDistance = length(destX - posX, destY - posY, destZ - posZ);
                float movedDistance = prevDistance - currentDistance;
                float movedFromInitialDistance = initialDistance - currentDistance;

                prevX = posX;
                prevY = posY;
                prevZ = posZ;

                if (movedDistance >= distSameSpot && movedFromInitialDistance >= distSameSpot) {
                    walkState = WalkState.Norm;
                    stateDuration = 0;
                    return;
                }

                if (walkState == WalkState.Norm) {
                    walkState = WalkState.CheckStuck;
                    stateDuration = duration;
                    initialDistance = length(destX - posX, destY - posY, destZ - posZ);
                    return;
                }

                stateDuration += duration;
                if (stateDuration < DURATION_SAME_SPOT) {
                    return;
                }

                walkState = WalkState.Evade;
                stateDuration = 0;
                // OpenMW walks this local copy but never stores it back into
                // mEvadeDirectionIndex (obstacle.cpp:196-205), so the member
                // keeps its previous value for takeEvasiveAction.
                int newEvadeDirectionIndex = evadeDirectionIndex;
                do {
                    ++newEvadeDirectionIndex;
                    if (newEvadeDirectionIndex == EVADE_DIRECTIONS.length) {
                        newEvadeDirectionIndex = 0;
                    }
                    if ((EVADE_DIRECTIONS[newEvadeDirectionIndex].requiredAnimation()
                        & supportedMovementDirection) != 0) {
                        break;
                    }
                } while (evadeDirectionIndex != newEvadeDirectionIndex);
                return;
            }

            stateDuration += duration;
            if (stateDuration >= DURATION_TO_EVADE) {
                // tried to evade, assume all is ok and start again
                walkState = WalkState.Norm;
                stateDuration = 0;
                prevX = posX;
                prevY = posY;
                prevZ = posZ;
            }
        }

        // OpenMW obstacle.cpp:218-222 @ f4bec41
        public void takeEvasiveAction(float[] actorMovementPosition) {
            actorMovementPosition[0] = EVADE_DIRECTIONS[evadeDirectionIndex].movementX;
            actorMovementPosition[1] = EVADE_DIRECTIONS[evadeDirectionIndex].movementY;
        }

        private static float length(float x, float y, float z) {
            return (float) Math.sqrt(x * x + y * y + z * z);
        }
    }
}
