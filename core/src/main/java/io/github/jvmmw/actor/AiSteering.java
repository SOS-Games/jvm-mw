package io.github.jvmmw.actor;

/**
 * Shared steering callees for the AI packages in this package: angle
 * normalization, turn-rate limiting, and direction-to-angle conversion.
 * The turning itself is integrator-owned: {@link TurnActor} supplies the
 * current rotation, the max speed, and receives the per-frame rotation
 * delta, mirroring OpenMW's Movement rotation writes.
 */
public final class AiSteering {
    private AiSteering() {
    }

    /** Rotation source/sink mirroring the parts of Movement smoothTurn touches. */
    public interface TurnActor {
        /** Current rotation on an axis (0=X, 1=Y, 2=Z). */
        float rotation(int axis);

        /** Movement.mRotation[axis] = value. */
        void setRotation(int axis, float value);

        /** Class.getMaxSpeed(actor). */
        float maxSpeed();
    }

    // OpenMW mathutil.hpp:16-20 @ f4bec41
    public static double normalizeAngle(double angle) {
        double fullTurns = angle / (2 * Math.PI) + 0.5;
        return (fullTurns - Math.floor(fullTurns) - 0.5) * (2 * Math.PI);
    }

    // OpenMW steering.hpp:17-24 @ f4bec41
    public static float getAngularVelocity(float actorSpeed) {
        float degreesPerFrame = 15.f;
        int framesPerSecond = 60;
        float baseAngularVelocity = degreesToRadians(degreesPerFrame * framesPerSecond);
        float baseSpeed = 200;
        return baseAngularVelocity * Math.max(actorSpeed / baseSpeed, 1.0f);
    }

    // OpenMW steering.cpp:16-38 @ f4bec41
    public static boolean smoothTurn(TurnActor actor, float targetAngleRadians, int axis,
                                     float epsilonRadians, float frameDuration, boolean smoothMovement) {
        float diff = (float) normalizeAngle(targetAngleRadians - actor.rotation(axis));
        float absDiff = Math.abs(diff);

        // The turning animation actually moves you slightly, so the angle will be wrong again.
        // Use epsilon to prevent jerkiness.
        if (absDiff < epsilonRadians) {
            return true;
        }

        float limit = getAngularVelocity(actor.maxSpeed()) * frameDuration;
        if (smoothMovement) {
            limit *= Math.min(absDiff / (float) Math.PI + 0.1f, 0.5f);
        }

        if (absDiff > limit) {
            diff = Math.signum(diff) * limit;
        }

        actor.setRotation(axis, diff);
        return false;
    }

    // OpenMW steering.cpp:40-43 @ f4bec41
    public static boolean zTurn(TurnActor actor, float targetAngleRadians, float epsilonRadians,
                                float frameDuration, boolean smoothMovement) {
        return smoothTurn(actor, targetAngleRadians, 2, epsilonRadians, frameDuration, smoothMovement);
    }

    // OpenMW steering.hpp:28 @ f4bec41 (default epsilon DegreesToRadians(0.5))
    public static boolean zTurn(TurnActor actor, float targetAngleRadians,
                                float frameDuration, boolean smoothMovement) {
        return zTurn(actor, targetAngleRadians, degreesToRadians(0.5f), frameDuration, smoothMovement);
    }

    // OpenMW pathfinding.hpp:45-48 @ f4bec41
    public static float getZAngleToDir(float x, float y, float z) {
        return (float) Math.atan2(x, y);
    }

    // OpenMW pathfinding.hpp:50-54 @ f4bec41
    public static float getXAngleToDir(float x, float y, float z) {
        float dirLen = length(x, y, z);
        return (dirLen != 0) ? -(float) Math.asin(z / dirLen) : 0;
    }

    // OpenMW osg::Vec3f::length (pathfinding.hpp:52 uses dir.length())
    static float length(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    // OpenMW osg::DegreesToRadians(float) (osg/Math): deg * PI / 180 in float.
    public static float degreesToRadians(float degrees) {
        return degrees * ((float) Math.PI / 180f);
    }
}
