package io.github.jvmmw.actor;

import io.github.jvmmw.esm.ItemRefNum;

/**
 * Makes the actor very closely follow the actor (aipursue.hpp:16-19
 * @ f4bec41). Used for arresting players: run to the pursued actor and,
 * only when very close with line of sight, open dialogue to arrest
 * them. Unlike AiActivate it never activates on path completion.
 * Standalone port: combat chasing in the mannequin is the separate
 * aicombat behaviour, and the ESM package list (esm/AiPackage.Kind) has
 * no PURSUE row, so the parent stacks this directly (actors.cpp:1169
 * stacks it on a witnessed crime below the arrest threshold;
 * mechanicsmanagerimp.cpp:1425 and localscripts.cpp:179-182 too).
 */
public final class AiPursue {
    // OpenMW aipackagetypeid.hpp:19 (Pursue = 6)
    public static final int TYPE_ID = 6;
    // OpenMW aipursue.hpp:34-40 (makeDefaultOptions: priority 0 default, no cancel, no cancel-previous)
    public static final int PRIORITY = 0;
    public static final boolean CAN_CANCEL = false;
    public static final boolean SHOULD_CANCEL_PREVIOUS_AI = false;

    /** Saved form written by writeState (aisequence.hpp:34: Ai_Pursue = fourCC("PURS")). */
    public record PursueState(String typeFourCc, ItemRefNum targetActor) {
    }

    /** Environment calls OpenMW makes through the actor, target, world, and window manager. */
    public interface Env {
        /** actor.getClass().getCreatureStats(actor).isDead() */
        boolean actorDead();

        /** AiPackage.getTarget() base lookup (aipackage.cpp:58-73): ptr for a set refnum, else null. */
        Object ptrForRefNum(ItemRefNum refNum);

        /** target.isEmpty() */
        boolean targetIsEmpty(Object target);

        /** target.getCellRef().getCount() */
        int targetCount(Object target);

        /** target.getRefData().isEnabled() */
        boolean targetEnabled(Object target);

        /** target.getRefData().getBaseNode() != null */
        boolean targetHasBaseNode(Object target);

        /** isTargetMagicallyHidden(target) */
        boolean targetMagicallyHidden(Object target);

        /** MechanicsManager.awarenessCheck(target, actor, false) */
        boolean awarenessCheck(Object target);

        /** target.getClass().getCreatureStats(target).isDead() */
        boolean targetDead(Object target);

        /** target.getClass().getNpcStats(target).getBounty() */
        int targetBounty(Object target);

        /** CreatureStats.setDrawState(DrawState::Nothing) */
        void setDrawStateNothing();

        float targetX(Object target);

        float targetY(Object target);

        float targetZ(Object target);

        float actorX();

        float actorY();

        float actorZ();

        /**
         * AiPackage.pathTo(actor, dest, duration, supportedMovementDirections,
         * destTolerance, endTolerance, PathType::Partial); the parent
         * supplies the supported directions it resolved for the actor.
         */
        boolean pathTo(float destX, float destY, float destZ, float duration,
                       float destTolerance, float endTolerance);

        /** World.getLOS(target, actor) */
        boolean hasLineOfSight(Object target);

        /** WindowManager.pushGuiMode(GM_Dialogue, actor): arrest the player. */
        void arrestPlayerDialogue();

        /** CreatureStats.setMovementFlag(Flag_Run, true) */
        void setRun(boolean run);
    }

    private ItemRefNum targetActor;

    // OpenMW aipursue.cpp:20-23 @ f4bec41 (mTargetActor = actor.getCellRef().getRefNum())
    public AiPursue(ItemRefNum targetActorRefNum) {
        this.targetActor = targetActorRefNum == null ? ItemRefNum.UNSET : targetActorRefNum;
    }

    // OpenMW aipursue.cpp:25-28 @ f4bec41 (mTargetActor = pursue->mTargetActor)
    public static AiPursue fromState(PursueState state) {
        return new AiPursue(state.targetActor());
    }

    // OpenMW aipackage.cpp:58-73 @ f4bec41 (getTarget; mTargetActorRefId is never set by AiPursue)
    public Object getTarget(Env env) {
        if (targetActor.isSet()) {
            return env.ptrForRefNum(targetActor);
        }
        return null;
    }

    // OpenMW aipursue.cpp:30-79 @ f4bec41
    public boolean execute(Env env, float duration) {
        if (env.actorDead()) {
            return true;
        }

        Object target = getTarget(env); // The target to follow

        // Stop if the target doesn't exist
        if (target == null || env.targetIsEmpty(target) || env.targetCount(target) == 0
            || !env.targetEnabled(target) || !env.targetHasBaseNode(target)) {
            return true;
        }

        if (env.targetMagicallyHidden(target) && !env.awarenessCheck(target)) {
            return false;
        }

        if (env.targetDead(target)) {
            return true;
        }

        if (env.targetBounty(target) <= 0) {
            return true;
        }

        env.setDrawStateNothing();

        // Set the target destination
        float destX = env.targetX(target);
        float destY = env.targetY(target);
        float destZ = env.targetZ(target);
        float actorX = env.actorX();
        float actorY = env.actorY();
        float actorZ = env.actorZ();

        float pathTolerance = 100.f;

        // check the true distance in case the target is far away in Z-direction
        float dx = actorX - destX;
        float dy = actorY - destY;
        float dz = actorZ - destZ;
        float trueDistance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        boolean reached = env.pathTo(destX, destY, destZ, duration, pathTolerance, trueDistance)
            && Math.abs(destZ - actorZ) < pathTolerance;

        if (reached) {
            if (!env.hasLineOfSight(target)) {
                return false;
            }
            env.arrestPlayerDialogue(); // Arrest player when reached
            return true;
        }

        env.setRun(true); // Make NPC run

        return false;
    }

    // OpenMW aipursue.cpp:81-90 @ f4bec41 (writeState -> AiSequence container, type Ai_Pursue)
    public PursueState writeState() {
        return new PursueState("PURS", targetActor);
    }

    public ItemRefNum targetActor() {
        return targetActor;
    }
}
