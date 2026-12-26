package io.github.jvmmw.actor;

import io.github.jvmmw.esm.AlchemyRules;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.MagicRules;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Alchemy station flow over the shipped {@link AlchemyRules} math:
 * which held apparatus fills each tool slot, whether a slotted
 * combine may brew and how many at once, what one brew attempt
 * spends and earns, and the generated potion record inputs.
 *
 * <p>There is no placed-station activation upstream: an apparatus
 * record activates as a takeable item and only its inventory use
 * opens alchemy (mwclass/apparatus.cpp:49-52,111-114 @ f4bec41;
 * mwworld/actionalchemy.cpp:16-28 @ f4bec41). The "station" is the
 * apparatus the alchemist holds, resolved here from the held set.
 * Skill gains are reported, not applied: the integrator feeds
 * {@link Attempt#gainSkill()} successes to the live skill seam
 * (mwmechanics/alchemy.cpp:334-337,586-592 @ f4bec41).
 */
public final class AlchemyStationRules {
    /** Potion mesh kinds by dice roll (alchemy.cpp:317-323 @ f4bec41). */
    private static final String[] POTION_KINDS = {
        "standard", "bargain", "cheap", "fresh", "exclusive", "quality"
    };

    /**
     * Tool slots resolved from held apparatus: quality, record id,
     * and record per type (AlchemyRules.TOOL_*); NaN quality and
     * null id/record mark an empty slot.
     */
    public record ResolvedTools(float[] qualities, String[] toolIds, EsmObject[] byType) {
    }

    /**
     * One combine evaluated for creation: readiness, the shared
     * effects, the quantified brew, the scarcest-ingredient brew
     * cap, and how many of the requested attempts may run.
     */
    public record BrewPlan(AlchemyRules.Result ready, List<AlchemyRules.EffectKey> sharedEffects,
                           AlchemyRules.Brew brew, int maxBrewable, int attempted) {
    }

    /**
     * Outcome of one brew attempt: its result, whether one unit of
     * every slotted ingredient is spent, whether a potion is
     * created, and whether Alchemy_CreatePotion is trained.
     */
    public record Attempt(AlchemyRules.Result result, boolean consumeIngredients,
                          boolean createPotion, boolean gainSkill) {
    }

    /**
     * Generated potion record inputs for one successful attempt:
     * name, average weight, value, flags, effect lines, and the
     * rolled mesh and icon paths.
     */
    public record PotionInputs(String name, float weight, int value, int flags,
                               List<EsmEffect> effects, String model, String icon) {
    }

    private AlchemyStationRules() {
    }

    /** Tool resolution with no previous tools (setAlchemist fresh open). */
    public static ResolvedTools resolveTools(Collection<EsmObject> held) {
        return resolveTools(held, null);
    }

    /**
     * Best held apparatus per type. OpenMW alchemy.cpp:378-417
     * @ f4bec41 (setAlchemist): scans the alchemist's apparatus,
     * keeps the highest quality per type, and a still-held
     * previous tool wins its slot outright (the continue at
     * :408-409 skips every later candidate for that type).
     * {@code previousToolIds} is indexed by AlchemyRules.TOOL_*;
     * null entries, a null array, or ids no longer held fall back
     * to best quality. Java pools held units per record id, so
     * the previous tool is matched by id, case-insensitively.
     * Non-APPA records are ignored; an APPA record whose type
     * falls outside the four slots throws, as upstream does
     * (alchemy.cpp:400-403 @ f4bec41).
     */
    public static ResolvedTools resolveTools(Collection<EsmObject> held, String[] previousToolIds) {
        float[] qualities = AlchemyRules.emptyTools();
        String[] toolIds = new String[AlchemyRules.TOOL_COUNT];
        EsmObject[] byType = new EsmObject[AlchemyRules.TOOL_COUNT];
        boolean[] previousLocked = new boolean[AlchemyRules.TOOL_COUNT];
        if (held != null) {
            for (EsmObject obj : held) {
                if (obj == null || !"APPA".equals(obj.rec)) {
                    continue;
                }
                int type = obj.apparatusType;
                if (type < 0 || type >= AlchemyRules.TOOL_COUNT) {
                    throw new IllegalArgumentException("invalid apparatus type");
                }
                if (previousLocked[type]) {
                    continue;
                }
                String previousId = previousToolIds != null && type < previousToolIds.length
                    ? previousToolIds[type] : null;
                boolean isPrevious = previousId != null && obj.id != null
                    && previousId.equalsIgnoreCase(obj.id);
                if (isPrevious) {
                    previousLocked[type] = true;
                    setSlot(qualities, toolIds, byType, type, obj);
                } else if (byType[type] == null || obj.apparatusQuality > qualities[type]) {
                    setSlot(qualities, toolIds, byType, type, obj);
                }
            }
        }
        return new ResolvedTools(qualities, toolIds, byType);
    }

    private static void setSlot(float[] qualities, String[] toolIds, EsmObject[] byType,
                                int type, EsmObject obj) {
        qualities[type] = obj.apparatusQuality;
        toolIds[type] = obj.id;
        byType[type] = obj;
    }

    /**
     * Evaluates one combine for creation, delegating every
     * quantity to AlchemyRules: shared effects (listEffects),
     * quantified brew (computeBrew), readiness in upstream check
     * order (readyStatus, alchemy.cpp:526-541 @ f4bec41), and the
     * scarcest-ingredient cap (countPotionsToBrew,
     * alchemy.cpp:359-376 @ f4bec41). {@code attempted} is the
     * requested count capped by that brew cap on success, else 0
     * (alchemywindow.cpp:120-126 @ f4bec41: min of brewable and
     * the brew-count edit). A non-positive requested count
     * attempts nothing.
     */
    public static BrewPlan planCreate(List<EsmObject> slots, float[] tools, String name,
                                      List<Integer> slotCounts, int requestedCount,
                                      float alchemySkill, float intelligence, float luck,
                                      EsmMagicEffect[] byIndex) {
        List<AlchemyRules.EffectKey> shared = AlchemyRules.listEffects(slots);
        AlchemyRules.Brew brew = AlchemyRules.computeBrew(slots, tools, alchemySkill, intelligence,
            luck, byIndex);
        AlchemyRules.Result ready = AlchemyRules.readyStatus(slots, tools, name, shared);
        int maxBrewable = AlchemyRules.countPotionsToBrew(ready, slotCounts);
        int attempted = ready == AlchemyRules.Result.SUCCESS
            ? Math.min(maxBrewable, Math.max(0, requestedCount)) : 0;
        return new BrewPlan(ready, shared, brew, maxBrewable, attempted);
    }

    /**
     * One brew attempt against a plan, in upstream order. OpenMW
     * alchemy.cpp:543-593 @ f4bec41 (create/createSingle): a
     * no-effects readiness still spends one set of ingredients
     * (:548-549); the other refusals spend nothing (:551-552);
     * a success-ready plan whose quantified effects all dropped
     * (beginEffects == endEffects) fails and spends (:573-578);
     * a failed skill roll fails and spends (:580-584); a passed
     * roll creates the potion, spends, and trains
     * Alchemy_CreatePotion (:586-592). The roll passes when the
     * live alchemy factor reaches it (AlchemyRules.brewSucceeds,
     * alchemy.cpp:339-346,580-584 @ f4bec41); the caller re-reads
     * the factor per attempt so mid-batch gains feed later rolls.
     */
    public static Attempt attempt(BrewPlan plan, float alchemyFactor, int roll0to99) {
        Objects.requireNonNull(plan, "plan");
        AlchemyRules.Result ready = plan.ready();
        if (ready == AlchemyRules.Result.NO_EFFECTS) {
            return new Attempt(ready, true, false, false);
        }
        if (ready != AlchemyRules.Result.SUCCESS) {
            return new Attempt(ready, false, false, false);
        }
        if (plan.brew() == null || plan.brew().effects() == null || plan.brew().effects().isEmpty()) {
            return new Attempt(AlchemyRules.Result.RANDOM_FAILURE, true, false, false);
        }
        if (!AlchemyRules.brewSucceeds(alchemyFactor, roll0to99)) {
            return new Attempt(AlchemyRules.Result.RANDOM_FAILURE, true, false, false);
        }
        return new Attempt(AlchemyRules.Result.SUCCESS, true, true, true);
    }

    /**
     * The one effect a brew purges: Invisibility (index 39,
     * {@link MagicRules#EFFECT_INVISIBILITY}). OpenMW
     * World::breakInvisibility purges exactly this effect
     * (worldimp.cpp:3041-3047 @ f4bec41); Chameleon (index 40)
     * and every other live effect survive the brew.
     */
    public static final int BREW_PURGED_EFFECT = MagicRules.EFFECT_INVISIBILITY;

    /**
     * Whether one create call breaks invisibility. OpenMW
     * Alchemy::create breaks it once, after the readiness check
     * passes and before the attempt loop (alchemy.cpp:548-554
     * @ f4bec41), so a SUCCESS-ready plan breaks it even when
     * every attempt then fails; the NO_EFFECTS spend and the
     * other refusals return first and leave it standing. The
     * integrator asks once per brew, before the attempt loop.
     */
    public static boolean brewBreaksInvisibility(BrewPlan plan) {
        Objects.requireNonNull(plan, "plan");
        return plan.ready() == AlchemyRules.Result.SUCCESS;
    }

    /**
     * Removes every brew-purged instance from a live effect
     * list in place and returns how many were removed; a null
     * list removes nothing. The integrator passes the player's
     * live list once per brew, guarded by
     * {@link #brewBreaksInvisibility}.
     */
    public static int removeBrewPurgedEffects(List<EffectInstance> effects) {
        if (effects == null) {
            return 0;
        }
        int before = effects.size();
        effects.removeIf(inst -> inst != null && inst.effectId == BREW_PURGED_EFFECT);
        return before - effects.size();
    }

    /**
     * Potion kind for a six-way dice roll (alchemy.cpp:316-323
     * @ f4bec41, rollDice(6)): 0 standard through 5 quality.
     * Out-of-range rolls throw where upstream asserts.
     */
    public static String potionKindForRoll(int roll0to5) {
        if (roll0to5 < 0 || roll0to5 >= POTION_KINDS.length) {
            throw new IllegalArgumentException("invalid potion mesh roll: " + roll0to5);
        }
        return POTION_KINDS[roll0to5];
    }

    /** Potion model path for a mesh roll (alchemy.cpp:322 @ f4bec41). */
    public static String potionModelForRoll(int roll0to5) {
        return "m\\misc_potion_" + potionKindForRoll(roll0to5) + "_01.nif";
    }

    /** Potion icon path for a mesh roll (alchemy.cpp:323 @ f4bec41). */
    public static String potionIconForRoll(int roll0to5) {
        return "m\\tx_potion_" + potionKindForRoll(roll0to5) + "_01.dds";
    }

    /**
     * Generated potion inputs for a plan's quantified brew.
     * OpenMW alchemy.cpp:297-332 @ f4bec41 (addPotion): weight is
     * the filled-slot average (AlchemyRules.averageIngredientWeight,
     * :303-308), value is the brew value (:310), flags are 0
     * (:311), and model/icon come from one mesh roll (:316-323).
     * The mesh is rolled per created record upstream and dropped
     * on a dedup hit (getRecord ignores model/icon, :249-257),
     * so the caller applies model/icon only to a fresh insert.
     */
    public static PotionInputs potionInputs(BrewPlan plan, String name, List<EsmObject> slots,
                                            int meshRoll) {
        Objects.requireNonNull(plan, "plan");
        AlchemyRules.Brew brew = Objects.requireNonNull(plan.brew(), "brew");
        return new PotionInputs(name == null ? "" : name,
            AlchemyRules.averageIngredientWeight(slots), brew.value(), 0,
            brew.effects() == null ? List.of() : new ArrayList<>(brew.effects()),
            potionModelForRoll(meshRoll), potionIconForRoll(meshRoll));
    }
}
