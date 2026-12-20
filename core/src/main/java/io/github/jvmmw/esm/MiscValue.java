package io.github.jvmmw.esm;

/**
 * Miscellaneous-item value: the gold stack rule and the filled
 * soul-gem rule from {@code Miscellaneous::getValue}. The caller
 * supplies the inputs the upstream getter reads off the record and
 * the cell ref: the base record value, the gold flag
 * ({@link ContainerStore#isGoldId}), the stack count, the captured
 * soul id, and the creature record's soul value (null when the
 * creature search found nothing).
 */
public final class MiscValue {
    private MiscValue() {
    }

    /**
     * Per-unit value of a miscellaneous item. Gold stacked at any
     * count other than 1 is worth 1; a filled soul gem multiplies
     * (or, under the rebalance setting, replaces / extends) the
     * value by the captured creature's soul.
     */
    // OpenMW apps/openmw/mwclass/misc.cpp:75-107 @ f4bec41
    public static int getValue(int baseValue, boolean isGold, int count, String soulCreatureId,
            Integer creatureSoul, boolean rebalanceSoulGemValues, String refId) {
        int value = baseValue;
        if (isGold && count != 1) {
            value = 1;
        }

        if (soulCreatureId != null && !soulCreatureId.isEmpty() && creatureSoul != null) {
            int soul = creatureSoul;
            if (rebalanceSoulGemValues) {
                // use the 'soul gem value rebalance' formula from the Morrowind Code Patch
                double soulValue = 0.0001 * Math.pow(soul, 3) + 2 * soul;

                // for Azura's star add the unfilled value
                if (SoulGemUse.isAzuraStarId(refId)) {
                    value += (int) soulValue;
                } else {
                    value = (int) soulValue;
                }
            } else {
                value *= soul;
            }
        }

        return value;
    }
}
