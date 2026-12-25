package io.github.jvmmw.actor;

/**
 * Pure knockdown and knockout decisions for a damaging hit (@ f4bec41).
 *
 * <p>Upstream has two distinct down states, and the slice title's
 * "fatigue-zero" trigger is only one of them:
 *
 * <ul>
 *   <li><b>Knockdown</b> is a health-damage roll in the damage
 *       receiver, identical for NPCs (npc.cpp:813-822 @ f4bec41) and
 *       creatures (creature.cpp:444-454 @ f4bec41): the hit must carry
 *       health damage and a non-empty attacker, the health damage must
 *       reach {@code agility * fKnockDownMult}, and a 0-99 roll must
 *       reach {@code agility * iKnockDownOddsMult * 0.01 +
 *       iKnockDownOddsBase}. Anything else on that path sets hit
 *       recovery instead (the else branch at npc.cpp:822 /
 *       creature.cpp:454).</li>
 *   <li><b>Knockout</b> is fatigue-driven and state-based, read every
 *       refresh in the character controller: knockout holds while
 *       {@code fatigue.getCurrent() < 0 || fatigue.getBase() == 0}
 *       (character.cpp:392 @ f4bec41), enters the knockout hit state
 *       and sets knocked-down (character.cpp:436-439 @ f4bec41), and
 *       loops the animation while it holds (character.cpp:425-426
 *       @ f4bec41). Fatigue damage upstream allows going below zero
 *       (npc.cpp:786-790 @ f4bec41 with stat.cpp:81-84 @ f4bec41), so
 *       an overshoot below zero is the normal trigger.</li>
 * </ul>
 *
 * <p>Java deviations, both at seams owned outside this class: the
 * mannequin fatigue cost sites clamp fatigue at zero
 * ({@code Math.max(0f, ...)}), so the upstream {@code < 0} overshoot
 * is unreachable and {@link #isKnockedOut} reads {@code <= 0} at the
 * clamped pool; and upstream has no knockdown duration formula — the
 * state ends when the knockdown animation stops playing
 * (character.cpp:412-424 @ f4bec41) — so Java keeps the fixed timer
 * stand-in in {@link ActorStats#KNOCKDOWN_SECONDS}, exposed here as
 * {@link #knockdownDurationSeconds()}. Blocked-by-knockdown gates
 * already live at the strike sites (combat.cpp:79-81 @ f4bec41).
 */
public final class KnockdownRules {

    /**
     * The three GMST values the damage roll reads (npc.cpp:814-818,
     * creature.cpp:445-449 @ f4bec41), supplied live by the integrator.
     * {@link #VANILLA} carries the shipped Morrowind.esm values:
     * fKnockDownMult 0.5 (defaultgmsts.cpp:1745 @ f4bec41),
     * iKnockDownOddsBase 50 and iKnockDownOddsMult 50
     * (defaultgmsts.cpp:1932-1933 @ f4bec41).
     */
    public record Gmsts(float knockDownMult, int knockDownOddsMult, int knockDownOddsBase) {
        public static final Gmsts VANILLA = new Gmsts(0.5f, 50, 50);
    }

    private KnockdownRules() {
    }

    /** Agility gate on health damage (npc.cpp:814-815 @ f4bec41). */
    public static float agilityTerm(Gmsts gmsts, float agilityModified) {
        Gmsts g = gmsts == null ? Gmsts.VANILLA : gmsts;
        return agilityModified * g.knockDownMult();
    }

    /** Roll threshold (npc.cpp:816-818 @ f4bec41). */
    public static float knockdownTerm(Gmsts gmsts, float agilityModified) {
        Gmsts g = gmsts == null ? Gmsts.VANILLA : gmsts;
        return agilityModified * g.knockDownOddsMult() * 0.01f + g.knockDownOddsBase();
    }

    /**
     * Damage knockdown with vanilla GMSTs (npc.cpp:813-820,
     * creature.cpp:444-452 @ f4bec41). The damage loop upstream skips
     * entries under 0.001 (npc.cpp:774 @ f4bec41), so health damage
     * below that never sets the health-damage flag; the whole check
     * also needs a non-empty attacker (npc.cpp:800 @ f4bec41).
     */
    public static boolean knockDownFromDamage(float agilityModified, float healthDamage,
                                              boolean hasAttacker, int roll0to99) {
        return knockDownFromDamage(Gmsts.VANILLA, agilityModified, healthDamage, hasAttacker, roll0to99);
    }

    /** Damage knockdown with supplied GMSTs (see the vanilla overload). */
    public static boolean knockDownFromDamage(Gmsts gmsts, float agilityModified, float healthDamage,
                                              boolean hasAttacker, int roll0to99) {
        if (!hasAttacker || !(healthDamage >= 0.001f)) {
            return false;
        }
        Gmsts g = gmsts == null ? Gmsts.VANILLA : gmsts;
        return agilityTerm(g, agilityModified) <= healthDamage
            && knockdownTerm(g, agilityModified) <= roll0to99;
    }

    /**
     * Knockout fatigue predicate (character.cpp:392 @ f4bec41:
     * {@code current < 0 || base == 0}), translated to Java's clamped
     * pools as {@code base == 0 || current <= 0}: every Java fatigue
     * cost site clamps at zero, so zero is the reachable overshoot.
     */
    public static boolean isKnockedOut(float fatigueCurrent, float fatigueBase) {
        return fatigueBase == 0f || fatigueCurrent <= 0f;
    }

    /**
     * Seconds a knocked-down actor stays down. Upstream ends the
     * state with the animation, not a formula (character.cpp:412-424
     * @ f4bec41); Java's stand-in timer lives on {@link ActorStats}.
     */
    public static float knockdownDurationSeconds() {
        return ActorStats.KNOCKDOWN_SECONDS;
    }
}
