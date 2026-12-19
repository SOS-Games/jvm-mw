package io.github.jvmmw.actor;

/**
 * AiPackage to have an actor resurface to breathe (aibreathe.hpp:8-9
 * @ f4bec41): "The AI will go up if lesser than half breath left."
 * This is the NPC package, not the player drowning drain: OpenMW stacks
 * it onto non-player NPCs whose time-to-start-drowning falls below half
 * of fHoldBreathTime (actors.cpp:977-982 @ f4bec41).
 */
public final class AiBreathe {
    // OpenMW aipackagetypeid.hpp:22 (Breathe = 9)
    public static final int TYPE_ID = 9;
    // OpenMW aibreathe.hpp:18-25 (makeDefaultOptions: priority 2, no cancel, no cancel-previous)
    public static final int PRIORITY = 2;
    public static final boolean CAN_CANCEL = false;
    public static final boolean SHOULD_CANCEL_PREVIOUS_AI = false;

    /** Environment calls OpenMW makes through the actor class and steering. */
    public interface Env {
        /** actor.getClass().isNpc() */
        boolean isNpc();

        /** NpcStats.getTimeToStartDrowning(). */
        float timeToStartDrowning();

        /** CreatureStats.setMovementFlag(Flag_Run, true). */
        void setRun(boolean run);

        /** MovementSettings.mPosition[1] = value. */
        void setMovementPositionY(float value);

        /** steering smoothTurn(actor, targetAngleRadians, axis) with the default 0.5-degree epsilon. */
        boolean smoothTurn(float targetAngleRadians, int axis);
    }

    // OpenMW aibreathe.cpp:13-34 @ f4bec41
    public boolean execute(Env env) {
        // GMST fHoldBreathTime, read once (static) in OpenMW; the vanilla
        // 20s value already ported with the player breath drain.
        float fHoldBreathTime = StatsWatcher.F_HOLD_BREATH_TIME;

        if (env.isNpc()) {
            if (env.timeToStartDrowning() < fHoldBreathTime / 2) {
                env.setRun(true);

                env.setMovementPositionY(1);
                env.smoothTurn((float) -Math.PI / 2, 0);

                return false;
            }
        }

        return true;
    }
}
