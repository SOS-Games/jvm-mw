package io.github.jvmmw.actor;

import java.util.Map;

import io.github.jvmmw.esm.ItemTransferRules.WeightOf;
import io.github.jvmmw.esm.MovementRules;

/**
 * Carry-weight capacity decisions for adds to an actor inventory.
 *
 * <p>Upstream @ f4bec41 has NO pickup refusal for a player inventory:
 * world pickup (actiontake.cpp:37-39, inventorywindow.cpp:841-844) and
 * container/corpse/barter adds (inventoryitemmodel.cpp:50-55, whose
 * onDropItem inherits the always-true base at itemmodel.cpp:72-75) land
 * unconditionally. Over-capacity is consequence-only: speed stops
 * (MovementRules.npcMaxSpeed) and the sNotifyMessage59 toast fires on
 * attempted movement (windowmanagerimp.cpp:1084-1097). The only capacity
 * refusal upstream is dropping INTO a placed container
 * (containeritemmodel.cpp:235-250), already ported as
 * ItemTransferRules.canDropIntoContainer.</p>
 *
 * <p>So {@link #allowsPickup} defaults to upstream behavior (always
 * true). The strict {@link #canCarry} check is the seam a future
 * hard-cap mode flips on; it mirrors the container rule's one-float-step
 * tolerance (containeritemmodel.cpp:243-246). Capacity itself is
 * Strength x fEncumbranceStrMult (npc.cpp:1057-1065 @ f4bec41 via
 * MovementRules.capacity), encumbrance weight is inventory minus Feather
 * plus Burden floored at zero (actor.cpp:50-58 @ f4bec41 via
 * MovementRules.encumbrance), and a werewolf carries weightlessly
 * (npc.cpp:1068-1073 @ f4bec41).</p>
 */
public final class EncumbranceRules {

    /** Overencumbered move toast (windowmanagerimp.cpp:1097 @ f4bec41). */
    public static final String MSG_OVERENCUMBERED_MOVE = "#{sNotifyMessage59}";

    private EncumbranceRules() {
    }

    /** Carrying capacity: modified Strength times fEncumbranceStrMult (npc.cpp:1057-1065 @ f4bec41). */
    public static float capacity(int strength, float encumbranceStrMult) {
        return strength * encumbranceStrMult;
    }

    /**
     * Inventory weight over a counts map (containerstore.cpp:860-883
     * @ f4bec41, via ContainerStore.getWeight): every held unit counts,
     * worn units included (worn gear stays in the counts), at its signed
     * count when positive. Zero/negative entries contribute nothing, as
     * ContainerStore.totalWeightOf does.
     */
    public static float currentWeight(Map<String, Integer> counts, WeightOf weightOf) {
        float sum = 0.0f;
        if (counts == null || weightOf == null) {
            return sum;
        }
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue() <= 0) {
                continue;
            }
            sum += weightOf.weightOf(entry.getKey()) * entry.getValue();
        }
        return sum;
    }

    /** Feather/Burden-adjusted encumbrance weight (actor.cpp:50-58 @ f4bec41). */
    public static float adjustedWeight(float inventoryWeight, float featherMagnitude, float burdenMagnitude) {
        return MovementRules.encumbrance(inventoryWeight, featherMagnitude, burdenMagnitude);
    }

    /**
     * Strict capacity check for adding {@code addedWeight} to
     * {@code currentWeight}: the new total must fit within capacity plus
     * one float step (containeritemmodel.cpp:243-246 @ f4bec41). An exact
     * fit passes. A zero-weight add always passes (gold and weightless
     * records never refuse), and a werewolf always passes
     * (npc.cpp:1068-1073 @ f4bec41).
     */
    public static boolean canCarry(float currentWeight, float capacity, float addedWeight, boolean werewolf) {
        if (werewolf || addedWeight <= 0.0f) {
            return true;
        }
        float newWeight = currentWeight + addedWeight;
        return !(Math.nextUp(capacity) < newWeight);
    }

    /** Strict check for a stack: per-unit weight times count (count &lt;= 0 always passes). */
    public static boolean canCarryStack(float currentWeight, float capacity, float unitWeight,
                                        int count, boolean werewolf) {
        if (count <= 0) {
            return true;
        }
        return canCarry(currentWeight, capacity, unitWeight * count, werewolf);
    }

    /** Strict check over a counts map: current weight summed from the map, plus the stack. */
    public static boolean canCarry(Map<String, Integer> counts, WeightOf weightOf, float capacity,
                                   String itemId, int count, boolean werewolf) {
        if (count <= 0 || werewolf) {
            return true;
        }
        float unitWeight = weightOf == null ? 0.0f : weightOf.weightOf(itemId);
        return canCarryStack(currentWeight(counts, weightOf), capacity, unitWeight, count, false);
    }

    /**
     * How many units of {@code unitWeight} fit in the remaining capacity
     * (for partial take-all). Zero-weight units are unbounded; a
     * werewolf is unbounded. Returns 0 when already at or over capacity.
     */
    public static int maxAddable(float currentWeight, float capacity, float unitWeight, boolean werewolf) {
        if (werewolf || unitWeight <= 0.0f) {
            return Integer.MAX_VALUE;
        }
        float room = Math.nextUp(capacity) - currentWeight;
        if (room <= 0.0f) {
            return 0;
        }
        return (int) (room / unitWeight);
    }

    /**
     * The pickup decision the integrator gates on. With
     * {@code enforceCapacity} false this is upstream behavior: every add
     * lands (actiontake.cpp:37-39 @ f4bec41) and over-capacity shows up
     * only as the stopped walk plus sNotifyMessage59. Flipping enforce on
     * makes the strict {@link #canCarry} check the gate; upstream has no
     * pickup-refusal message key for that mode (sNotifyMessage59 is the
     * move toast, sContentsMessage3 is the container-full message), so
     * the integrator picks the surfaced text.
     */
    public static boolean allowsPickup(float currentWeight, float capacity, float addedWeight,
                                       boolean werewolf, boolean enforceCapacity) {
        if (!enforceCapacity) {
            return true;
        }
        return canCarry(currentWeight, capacity, addedWeight, werewolf);
    }
}
