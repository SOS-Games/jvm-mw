package io.github.jvmmw.actor;

/**
 * Splash-center choice for a landed spell bolt: the exact physics
 * hit point when the caller has one, else the victim-chest fallback
 * the mannequin used before bolt hits carried a point.
 *
 * <p>Upstream ({@code f4bec41}): a magic bolt that meets its target
 * stamps the physics hit position on the cast
 * (projectilemanager.cpp:598), delivery inflicts the target lines
 * and then explodes the area lines around that same point
 * (spellcasting.cpp:238-239, 96-97), with the caster and the direct
 * target excluded from their own splash (spellcasting.cpp:115-119).
 * The hit point only chooses the center; exclusion stays with the
 * splash pass.</p>
 *
 * <p>Melee-enchant strikes center identically: the melee hit
 * resolves a hit position ({@code Npc::evaluateHit}
 * npc.cpp:572,587-594 @ f4bec41; {@code Creature::evaluateHit}
 * creature.cpp:227,245-252 @ f4bec41, both from
 * {@code getHitContact} combat.cpp:608-710 @ f4bec41), the strike
 * passes it to {@code applyOnStrikeEnchantment}
 * (npc.cpp:695 @ f4bec41; creature.cpp:335 @ f4bec41, weapon in
 * hand only), which stamps the same {@code CastSpell::mHitPosition}
 * a bolt uses (combat.cpp:59-61 @ f4bec41;
 * spellcasting.hpp:39 @ f4bec41). The item cast then inflicts its
 * self/touch/target lines (spellcasting.cpp:354-365 @ f4bec41),
 * each exploding around that point with caster and direct target
 * excluded (spellcasting.cpp:96-97,115-123,238-239 @ f4bec41).
 * The melee point is synthetic (a randomized point on the plane
 * in front of the victim, combat.cpp:694-707 @ f4bec41) where the
 * bolt point is the projectile's physics hit
 * (projectilemanager.cpp:598 @ f4bec41); once a hit point exists
 * the centering is the same code path, so the melee entry below
 * is a thin delegate, not a copy.</p>
 *
 * <p>Coordinates: the hit point arrives in GL space (y up), like the
 * mannequin's terrain-explosion entry point; the fallback and the
 * output are in the splash pass's TES center order (x, z-up, y).
 * GL maps to that order as (x, y, -z), the same conversion the
 * terrain entry applies. A missing point is any non-finite
 * component (legacy callers pass a NaN triple); the fallback then
 * passes through verbatim and the caller guarantees it is finite.</p>
 */
public final class BoltHitCenteringRules {

    private BoltHitCenteringRules() {
    }

    /** Whether a GL hit point can center a splash: every component finite. */
    public static boolean isUsableHitPoint(float glHitX, float glHitY, float glHitZ) {
        return Float.isFinite(glHitX) && Float.isFinite(glHitY) && Float.isFinite(glHitZ);
    }

    /**
     * Writes the splash center in TES order (x, z-up, y) into
     * {@code outCenter[0..2]}: the GL hit point converted when usable,
     * else the fallback chest center verbatim. Returns true when the
     * hit point was used. A null or short output writes nothing and
     * returns false.
     */
    public static boolean splashCenterTes(float glHitX, float glHitY, float glHitZ,
                                          float fallbackCx, float fallbackCy, float fallbackCz,
                                          float[] outCenter) {
        if (outCenter == null || outCenter.length < 3) {
            return false;
        }
        if (isUsableHitPoint(glHitX, glHitY, glHitZ)) {
            outCenter[0] = glHitX;
            outCenter[1] = glHitY;
            outCenter[2] = -glHitZ;
            return true;
        }
        outCenter[0] = fallbackCx;
        outCenter[1] = fallbackCy;
        outCenter[2] = fallbackCz;
        return false;
    }

    /**
     * Splash center for a landed melee-enchant strike (a
     * when-strikes weapon enchantment on a melee hit): the same
     * choice as {@link #splashCenterTes}, over the melee hit point
     * in GL space with the victim-chest fallback in TES order.
     * Upstream both deliveries stamp the one
     * {@code CastSpell::mHitPosition} (combat.cpp:60 @ f4bec41 for
     * melee enchantments, projectilemanager.cpp:598 @ f4bec41 for
     * bolts) and explode their area lines around it
     * (spellcasting.cpp:96-97 @ f4bec41), caster and direct target
     * excluded by the splash pass (spellcasting.cpp:115-119
     * @ f4bec41). Thin delegate only — no divergent centering.
     */
    public static boolean meleeSplashCenterTes(float glHitX, float glHitY, float glHitZ,
                                               float fallbackCx, float fallbackCy, float fallbackCz,
                                               float[] outCenter) {
        return splashCenterTes(glHitX, glHitY, glHitZ, fallbackCx, fallbackCy, fallbackCz, outCenter);
    }
}
