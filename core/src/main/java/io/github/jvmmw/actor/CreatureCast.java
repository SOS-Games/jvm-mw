package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Pure cast choice for a hostile creature: its known spells plus the
 * target's range band and engagement state in, one spell and its
 * delivery kind out. No rolling here — upstream choice is a rating
 * contest with a strict greater-than (first best wins), and the cast
 * roll happens at fire time.
 *
 * <p>Upstream shape ({@code f4bec41}): {@code prepareNextAction} rates
 * spells for every actor, creatures included
 * (aicombataction.cpp:231-240), gated to plain spells with a live
 * success chance (spellpriority.cpp:141-167, spellutil.cpp:289-290
 * magicka check). This helper deliberately does not rate. The caller
 * pre-filters by affordability, chance, and already-active lines (the
 * {@code pickCastSpell} pattern in NpcMannequin); this class applies
 * only the range ordering and the combat-range standoff upstream
 * attaches to the choice (aicombataction.cpp:26-48 suggestCombatRange,
 * :61-68 getCombatRange, where Self counts as ranged). Upstream makes
 * no range-band preference when picking (rating alone decides, then
 * the caster closes or backs to the stand-off); the ordering here is
 * a local simplification for pre-filtered lists. Band eligibility
 * tests the full range bitfield, as upstream does everywhere
 * (spellpriority.hpp:18-24, aicombataction.cpp:42,66): a mixed-range
 * spell counts in every band it carries a line for, not only its
 * primary delivery. Within one delivery kind the first spell in
 * input order wins, matching the strict-greater-than contest; pass a
 * rating-sorted list to keep upstream's winner.
 *
 * <p>Delivery kinds map to the mannequin's existing helpers for the
 * integrator to fire: BOLT flies as a bolt (range-2 lines land through
 * spellStrike / spellHitPlayer), TOUCH lands range-1 lines on the
 * target in reach, SELF lands range-0 lines on the caster's own list.
 * A mixed-range spell reports its primary kind for the choice but
 * keeps the full rangeTypes bitfield, so the minor ranges can still
 * land on cast (the fireEnchantCast pattern).
 */
public final class CreatureCast {

    /** How the chosen spell reaches its target, by dominant effect range. */
    public enum Delivery {
        SELF,
        TOUCH,
        BOLT
    }

    /** One chosen cast: the spell, its primary delivery, and where to stand for it. */
    public static final class Decision {
        public final EsmSpell spell;
        public final Delivery delivery;
        /** Full range bitfield ({@link MagicRules#getRangeTypes}), minor ranges included. */
        public final int rangeTypes;
        /** Stand-off distance from suggestCombatRange: 128 touch, 1024 otherwise (vanilla GMSTs). */
        public final float standoff;
        /** True when the target already sits inside melee reach. */
        public final boolean meleeBand;

        private Decision(EsmSpell spell, Delivery delivery, int rangeTypes, float standoff,
                         boolean meleeBand) {
            this.spell = spell;
            this.delivery = delivery;
            this.rangeTypes = rangeTypes;
            this.standoff = standoff;
            this.meleeBand = meleeBand;
        }
    }

    private CreatureCast() {
    }

    /**
     * Primary delivery for one range bitfield: Target beats Touch beats
     * Self. Null when no range bit is set (an effect-less spell).
     */
    public static Delivery primaryDelivery(int rangeTypes) {
        if ((rangeTypes & MagicRules.RANGE_TARGET) != 0) {
            return Delivery.BOLT;
        }
        if ((rangeTypes & MagicRules.RANGE_TOUCH) != 0) {
            return Delivery.TOUCH;
        }
        if ((rangeTypes & MagicRules.RANGE_SELF) != 0) {
            return Delivery.SELF;
        }
        return null;
    }

    /** True when the range bitfield carries a line for this delivery band. */
    private static boolean hasRangeBit(int rangeTypes, Delivery wanted) {
        return switch (wanted) {
            case SELF -> (rangeTypes & MagicRules.RANGE_SELF) != 0;
            case TOUCH -> (rangeTypes & MagicRules.RANGE_TOUCH) != 0;
            case BOLT -> (rangeTypes & MagicRules.RANGE_TARGET) != 0;
        };
    }

    /** Inside melee reach: a non-positive reach never bands (callers pass the actor reach, always above zero). */
    public static boolean isMeleeBand(float boundsDist, float meleeReach) {
        return meleeReach > 0f && boundsDist <= meleeReach;
    }

    /**
     * Choose the creature's next cast, or null when it must not cast:
     * dead or not engaged (upstream AiCombat only runs once engaged,
     * and the mannequin only fights hostile actors), no plain spells
     * known, or every known spell effect-less. In melee reach Touch
     * then Self beat Bolt; out of reach Bolt then Self beat Touch (a
     * Touch choice still returns at range with its 128 stand-off, so
     * the caller closes before firing). A mixed-range spell is
     * eligible in every band its bitfield touches; the returned
     * delivery stays its primary kind. {@code boundsDist} is the
     * bounds distance (CombatRules.distanceToBounds), {@code meleeReach}
     * the attacker's melee reach (actorReach); both in TES units.
     */
    public static Decision choose(List<EsmSpell> spells, float boundsDist, float meleeReach,
                                  boolean alive, boolean hostile) {
        if (!alive || !hostile || spells == null || spells.isEmpty()) {
            return null;
        }
        boolean melee = isMeleeBand(boundsDist, meleeReach);
        Delivery[] order = melee
            ? new Delivery[] {Delivery.TOUCH, Delivery.SELF, Delivery.BOLT}
            : new Delivery[] {Delivery.BOLT, Delivery.SELF, Delivery.TOUCH};
        for (Delivery wanted : order) {
            for (EsmSpell spell : spells) {
                if (spell == null || spell.type != EsmSpell.TYPE_SPELL) {
                    continue;
                }
                int types = MagicRules.getRangeTypes(spell.effects);
                if (hasRangeBit(types, wanted)) {
                    return new Decision(spell, primaryDelivery(types), types,
                        CombatRules.suggestCombatRange(types), melee);
                }
            }
        }
        return null;
    }

    /**
     * Record form: resolves the creature's spell ids in file order
     * through {@code resolver} (null results skipped), then chooses as
     * above. A missing record or resolver chooses nothing.
     */
    public static Decision choose(EsmCreature crea, Function<String, EsmSpell> resolver,
                                  float boundsDist, float meleeReach, boolean alive, boolean hostile) {
        if (crea == null || resolver == null) {
            return null;
        }
        List<EsmSpell> resolved = new ArrayList<>(crea.spells.size());
        for (String id : crea.spells) {
            EsmSpell spell = resolver.apply(id);
            if (spell != null) {
                resolved.add(spell);
            }
        }
        return choose(resolved, boundsDist, meleeReach, alive, hostile);
    }
}
