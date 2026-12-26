package io.github.jvmmw.actor;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Pure two-phase jail state (mwworld/worldimp.cpp:3499-3533 and
 * mwgui/jailscreen.cpp:36-91 @ f4bec41). Phase 1 runs inside
 * dialogue: the bounty is captured into a day count, zeroed, and
 * the crime id recorded; the jail screen itself opens on the next
 * unpaused frame, teleports the player to the closest
 * prisonmarker, and runs a fixed 100-tick clock. The sentence
 * length is accounted by the finish rest of {@code days * 24}
 * hours, never by the screen clock.
 */
public final class JailFlow {

    /** Gold stack record id: never part of the stolen registry by construction. */
    public static final String GOLD_ITEM_ID = "gold_001";

    // playerskillhandlers.lua:57 @ f4bec41: jail skill loss spares
    // security and sneak (stored-order indices 18 and 19).
    private static final int SKILL_SECURITY = 18;
    private static final int SKILL_SNEAK = 19;

    private boolean pending;
    private boolean inJail;
    private int days;

    /** Phase 1: capture the sentence length from the pre-zeroing bounty. */
    public int phase1(int bountyBefore) {
        return phase1(CrimeRules.Gmsts.VANILLA, bountyBefore);
    }

    public int phase1(CrimeRules.Gmsts gmsts, int bountyBefore) {
        days = CrimeRules.jailDays(gmsts, bountyBefore);
        pending = true;
        inJail = true;
        return days;
    }

    /** True exactly once, on the first frame after phase 1 (phase 2 starts). */
    public boolean nextFrame() {
        if (!pending) {
            return false;
        }
        pending = false;
        return true;
    }

    /** Ends the sentence: the player is simply no longer in jail. */
    public void finished() {
        inJail = false;
    }

    /** New-game reset: no pending or serving sentence survives (StateManager cleanup @ f4bec41). */
    public void reset() {
        pending = false;
        inJail = false;
        days = 0;
    }

    public boolean pending() {
        return pending;
    }

    public boolean inJail() {
        return inJail;
    }

    /** {@code GetPcInJail} reading: pending or serving (worldimp.cpp:1555-1565). */
    public boolean isPlayerInJail() {
        return pending || inJail;
    }

    public int days() {
        return days;
    }

    /**
     * Confiscate move counts per item id from a stolen registry
     * snapshot (itemId -&gt; ownerId -&gt; count): every owner's count
     * moves, gold never does (it is never registered). Chest
     * contents do not change the counts; the caller erases the
     * drained item entries after applying the moves.
     */
    public static Map<String, Integer> confiscatePlan(
            Map<String, Map<String, Integer>> registry) {
        Map<String, Integer> moves = new LinkedHashMap<>();
        if (registry == null) {
            return moves;
        }
        for (Map.Entry<String, Map<String, Integer>> item : registry.entrySet()) {
            String itemId = item.getKey();
            if (itemId == null || GOLD_ITEM_ID.equals(itemId) || item.getValue() == null) {
                continue;
            }
            int total = 0;
            for (Integer count : item.getValue().values()) {
                if (count != null && count > 0) {
                    total += count;
                }
            }
            if (total > 0) {
                moves.put(itemId, total);
            }
        }
        return moves;
    }

    /**
     * One jail skill-change step (playerskillhandlers.lua:56-66,72-79
     * @ f4bec41): −1 for every skill except security/sneak at +1, and
     * no change at the caps (the handler returns false at base
     * &le; 0 going down or &ge; 100 going up).
     */
    public static int jailSkillDelta(int skillIndex, int base) {
        if (skillIndex == SKILL_SECURITY || skillIndex == SKILL_SNEAK) {
            return base >= 100 ? 0 : 1;
        }
        if (base <= 0) {
            return 0;
        }
        return -1;
    }

    /**
     * Applies {@code days} daily jail skill losses to a copy of the
     * skill bases (playerskillhandlers.lua:119-136): each day picks
     * one skill via {@code picks} (a uniform index source) and steps
     * it through {@link #jailSkillDelta}. Returns the new bases; the
     * input array is untouched.
     */
    public static int[] applyJailSkillLoss(int[] bases, int days, IntSupplier picks) {
        int[] out = java.util.Arrays.copyOf(bases, bases.length);
        if (days <= 0 || picks == null || out.length == 0) {
            return out;
        }
        for (int day = 0; day < days; day++) {
            int index = Math.floorMod(picks.getAsInt(), out.length);
            out[index] += jailSkillDelta(index, out[index]);
        }
        return out;
    }
}
