package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;

/**
 * AiPackage which makes an actor cast given spell (aicast.hpp:14
 * @ f4bec41). Script-driven (miscextensions.cpp:1328,1375 stack it with
 * scriptedSpell=true). Standalone port: the ESM package list
 * (esm/AiPackage.Kind) has no CAST row, so the parent stacks this
 * directly and supplies the pathing/casting callees through {@link Env}.
 */
public final class AiCast {
    // OpenMW aipackagetypeid.hpp:24 (Cast = 11)
    public static final int TYPE_ID = 11;
    // OpenMW aicast.hpp:27-34 (makeDefaultOptions: priority 3, no cancel, no cancel-previous)
    public static final int PRIORITY = 3;
    public static final boolean CAN_CANCEL = false;
    public static final boolean SHOULD_CANCEL_PREVIOUS_AI = false;

    // OpenMW spellpriority.hpp:19-24 (RangeTypes bitflags)
    public static final int RANGE_SELF = 0x1;
    public static final int RANGE_TOUCH = 0x10;
    public static final int RANGE_TARGET = 0x100;

    // OpenMW constants.hpp:41 (TorsoHeight = 0.75f)
    static final float TORSO_HEIGHT = 0.75f;

    /** Environment calls OpenMW makes through the actor, world, mechanics manager, and steering. */
    public interface Env {
        /** The caster itself, as an identity token for target == actor checks. */
        Object self();

        /** actor.getCellRef().getRefId() */
        String actorId();

        /** World.searchPtr(targetId, false); null when empty. */
        Object findTarget(String targetId);

        /** target.getClass().isActor() */
        boolean targetIsActor(Object target);

        float targetX(Object target);

        float targetY(Object target);

        float targetZ(Object target);

        /** World.getHalfExtents(target).z() */
        float targetHalfExtentsZ(Object target);

        float actorX();

        float actorY();

        float actorZ();

        /** World.getHalfExtents(actor).z() */
        float actorHalfExtentsZ();

        /**
         * AiPackage.pathTo(actor, dest, duration, supportedMovementDirections,
         * destTolerance) with the directions the parent resolved for the actor.
         */
        boolean pathTo(float destX, float destY, float destZ, float duration, float destTolerance);

        /** steering smoothTurn(actor, targetAngleRadians, axis, epsilonRadians). */
        boolean smoothTurn(float targetAngleRadians, int axis, float epsilonRadians);

        /** MechanicsManager.isCastingSpell(actor). */
        boolean isCastingSpell();

        /** MechanicsManager.castSpell(actor, spellId, scripted). */
        void castSpell(String spellId, boolean scripted);
    }

    private final String targetId;
    private final String spellId;
    private boolean casting;
    private final boolean scripted;
    private final float distance;

    // OpenMW aicast.cpp:28-35 @ f4bec41 (mDistance = getInitialDistance(spellId))
    public AiCast(String targetId, String spellId, boolean scriptedSpell, float distance) {
        this.targetId = targetId;
        this.spellId = spellId;
        this.casting = false;
        this.scripted = scriptedSpell;
        this.distance = distance;
    }

    // OpenMW aicast.cpp:19-24 @ f4bec41 (getInitialDistance: ActionSpell.getCombatRange, isRanged unused)
    public static float getInitialDistance(int rangeTypes) {
        return CombatRules.suggestCombatRange((rangeTypes & RANGE_TOUCH) != 0);
    }

    // OpenMW aicombataction.cpp:61-68 @ f4bec41 (ActionSpell::getCombatRange -> suggestCombatRange)
    public static float getInitialDistance(boolean touch) {
        return CombatRules.suggestCombatRange(touch);
    }

    // OpenMW aicast.cpp:97-102 @ f4bec41 (AiCast::getTarget: searchPtr(mTargetId, false))
    public Object getTarget(Env env) {
        return env.findTarget(targetId);
    }

    // OpenMW aicast.cpp:37-95 @ f4bec41
    public boolean execute(Env env, float duration) {
        Object target;
        if (targetId != null && targetId.equalsIgnoreCase(env.actorId())) {
            // If the target has the same ID as caster, consider that actor casts spell with Self range.
            target = env.self();
        } else {
            target = getTarget(env);
            if (target == null) {
                return true;
            }

            if (!scripted
                && !env.pathTo(env.targetX(target), env.targetY(target), env.targetZ(target), duration, distance)) {
                return false;
            }
        }

        float targetX = env.targetX(target);
        float targetY = env.targetY(target);
        float targetZ = env.targetZ(target);
        // If the target of an on-target spell is an actor that is not the caster
        // the target position must be adjusted so that it's not casted at the actor's feet.
        if (target != env.self() && env.targetIsActor(target)) {
            targetZ += env.targetHalfExtentsZ(target) * 2 * TORSO_HEIGHT;
        }

        float actorX = env.actorX();
        float actorY = env.actorY();
        float actorZ = env.actorZ() + env.actorHalfExtentsZ() * 2 * TORSO_HEIGHT;

        float dirX = targetX - actorX;
        float dirY = targetY - actorY;
        float dirZ = targetZ - actorZ;

        boolean turnedZ = env.smoothTurn(AiSteering.getZAngleToDir(dirX, dirY, dirZ), 2,
            AiSteering.degreesToRadians(3.f));
        boolean turnedX = env.smoothTurn(AiSteering.getXAngleToDir(dirX, dirY, dirZ), 0,
            AiSteering.degreesToRadians(3.f));
        boolean turned = turnedZ & turnedX;

        if (!turned) {
            return false;
        }

        // Check if the actor is already casting another spell
        boolean isCasting = env.isCastingSpell();
        if (isCasting && !casting) {
            return false;
        }

        if (!casting) {
            env.castSpell(spellId, scripted);
            casting = true;
            return false;
        }

        // Finish package, if actor finished spellcasting
        return !isCasting;
    }

    public String targetId() {
        return targetId;
    }

    public String spellId() {
        return spellId;
    }

    public boolean isCasting() {
        return casting;
    }

    public boolean scripted() {
        return scripted;
    }

    public float distance() {
        return distance;
    }
}
