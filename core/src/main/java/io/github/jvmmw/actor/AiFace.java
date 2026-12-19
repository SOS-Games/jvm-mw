package io.github.jvmmw.actor;

/**
 * AiPackage which makes an actor face a certain direction
 * (aiface.hpp:8-10 @ f4bec41). Standalone port: the ESM package list
 * (esm/AiPackage.Kind) has no FACE row, so the mannequin cannot hold one
 * yet; the parent stacks this directly (script OpFace, aiextensions.cpp:
 * 540-559) and calls {@link #execute} until it returns true.
 */
public final class AiFace {
    // OpenMW aipackagetypeid.hpp:21 (Face = 8)
    public static final int TYPE_ID = 8;
    // OpenMW aiface.hpp:19-26 (makeDefaultOptions: priority 2, no cancel, no cancel-previous)
    public static final int PRIORITY = 2;
    public static final boolean CAN_CANCEL = false;
    public static final boolean SHOULD_CANCEL_PREVIOUS_AI = false;

    /** Environment calls OpenMW makes through the actor and steering. */
    public interface Env {
        float actorX();

        float actorY();

        float actorZ();

        /** steering zTurn(actor, targetAngleRadians, epsilonRadians). */
        boolean zTurn(float targetAngleRadians, float epsilonRadians);
    }

    private final float targetX;
    private final float targetY;

    // OpenMW aiface.cpp:7-11 @ f4bec41
    public AiFace(float targetX, float targetY) {
        this.targetX = targetX;
        this.targetY = targetY;
    }

    // OpenMW aiface.cpp:13-18 @ f4bec41
    public boolean execute(Env env) {
        float dirX = targetX - env.actorX();
        float dirY = targetY - env.actorY();
        float dirZ = 0f - env.actorZ();
        // dirZ is part of OpenMW's Vec3f subtraction but atan2 never reads it.
        return env.zTurn((float) Math.atan2(dirX, dirY), AiSteering.degreesToRadians(3.f));
    }

    public float targetX() {
        return targetX;
    }

    public float targetY() {
        return targetY;
    }
}
