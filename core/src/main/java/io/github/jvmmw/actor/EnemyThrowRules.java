package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;

/**
 * Pure throw-versus-fallback decision for an enemy whose selected
 * weapon is thrown (weapon type 11). Nothing here rolls dice, reads
 * a cell, or touches a store: the caller hands in the live stack
 * count and the distance band answers, and lifts a THROW verdict
 * into one store removal plus one projectile spawn.
 *
 * Upstream shape (@ f4bec41): weaponpriority.cpp:62-68 rates thrown
 * at twice its chop because the weapon is its own projectile;
 * ActionWeapon::getCombatRange (aicombataction.cpp:146-150) treats
 * every non-melee weapon, thrown included, as ranged at
 * fProjectileMaxSpeed; getMaxAttackDistance (aicombataction.cpp:
 * 397-405) applies the ammunition speed term only when an ammo-slot
 * item exists, which a thrown stack never has. At release,
 * weaponanimation.cpp:133-143 launches the weapon as its own
 * projectile at the fThrownWeapon speed band and removes one unit
 * from the inventory. The band top here is inclusive, matching the
 * ready-to-attack test distToTarget <= rangeAttack
 * (aicombat.cpp:256 @ f4bec41); canFight's strict greater-than gate
 * (CombatRules.canFight) runs ahead of this helper in the caller.
 * Inside melee reach the melee branch owns the frame, so this
 * helper answers MELEE there instead of a point-blank throw.
 */
public final class EnemyThrowRules {

    /** What the combat step should do with a thrown-selected actor this frame. */
    public enum Action {
        /** Stand, aim, and throw one unit (see {@link Decision#consume}). */
        THROW,
        /** Inside melee reach (or stack spent there): the melee branch owns it. */
        MELEE,
        /** Advance on the target: out of band, no line of sight, or stack spent at range. */
        CHASE
    }

    /** One decision plus its stack accounting. {@code remaining} never goes below zero. */
    public static final class Decision {
        public Action action = Action.CHASE;
        /** Units to remove from the store when the throw fires: 1 on THROW, else 0. */
        public int consume;
        /** Stack count after this decision applies its consumption. */
        public int remaining;
    }

    private EnemyThrowRules() {
    }

    /**
     * Thrown attack band in TES units: fProjectileMaxSpeed with no
     * ammunition speed term (aicombataction.cpp:397-405 @ f4bec41).
     * Routed through {@link CombatRules#maxAttackDistance} so the
     * band has one owner.
     */
    public static float thrownMaxAttackDistance() {
        return CombatRules.maxAttackDistance(1f, true, 1f, false, 0f, false, false);
    }

    /**
     * Decide one frame for a thrown-selected actor. A non-thrown
     * weapon type never throws here (bows and melee keep their own
     * branches in the caller). Distances are bounds distance and
     * absolute height difference against the same band, as in
     * canFight (aicombataction.cpp:428-505 @ f4bec41).
     */
    public static Decision decide(int weaponType, int throwableCount,
                                  float distMinusHalfExtents, float absDz,
                                  float maxAttackDistance, boolean losClear,
                                  boolean inMeleeReach) {
        Decision decision = new Decision();
        int count = Math.max(0, throwableCount);
        decision.remaining = count;
        if (!CombatRules.isThrownWeaponType(weaponType)) {
            decision.action = Action.CHASE;
            return decision;
        }
        if (count <= 0) {
            decision.action = inMeleeReach ? Action.MELEE : Action.CHASE;
            return decision;
        }
        if (inMeleeReach) {
            decision.action = Action.MELEE;
            return decision;
        }
        if (!losClear || Float.isNaN(distMinusHalfExtents) || Float.isNaN(absDz)
                || !(maxAttackDistance > 0f)
                || distMinusHalfExtents > maxAttackDistance || absDz > maxAttackDistance) {
            decision.action = Action.CHASE;
            return decision;
        }
        decision.action = Action.THROW;
        decision.consume = 1;
        decision.remaining = count - 1;
        return decision;
    }

    /** Stack count after one throw (weaponanimation.cpp:143 @ f4bec41 removes one unit). */
    public static int remainingAfterThrow(int throwableCount) {
        return Math.max(0, throwableCount - 1);
    }
}
