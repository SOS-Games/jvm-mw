package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * Level-up coin model: how many attribute coins the player may spend,
 * toggle/replace-oldest selection, preview values with the 100 caps,
 * apply-on-OK increments, and the class-image vote. Multipliers come
 * from {@link SkillRules#levelUpAttributeMultiplier(int)}; bases are
 * the attribute base values passed in by the caller.
 */
public final class LevelUpRules {
    /** levelupdialog.cpp:32 @ f4bec41 (sMaxCoins). */
    public static final int MAX_COINS = 3;

    /** Attribute value ceiling (levelupdialog.cpp:120, 256 @ f4bec41). */
    public static final int MAX_ATTRIBUTE = 100;

    /**
     * Spent-coin selection in click order (levelupdialog.cpp
     * mSpentAttributes). {@link #toggle(int)} mirrors
     * onAttributeClicked: a spent attribute is removed, a new one is
     * appended, and picking past the coin count replaces the last
     * entry in place.
     */
    public static final class Coins {
        private final int coinCount;
        private final List<Integer> spent = new ArrayList<>();

        public Coins(int coinCount) {
            this.coinCount = Math.max(0, coinCount);
        }

        /** Coins available for this dialog (levelupdialog.cpp:221 @ f4bec41). */
        public int coinCount() {
            return coinCount;
        }

        /** Spent attribute indices in click order, as a copy. */
        public List<Integer> spent() {
            return List.copyOf(spent);
        }

        /** True when every coin is spent (levelupdialog.cpp:246 @ f4bec41). */
        public boolean isComplete() {
            return spent.size() >= coinCount;
        }

        public boolean isSpent(int attribute) {
            return spent.contains(attribute);
        }

        // levelupdialog.cpp:267-282 @ f4bec41 (onAttributeClicked).
        // The coinCount == 0 arm is unreachable in OpenMW (every
        // button is disabled then); Java leaves the selection empty.
        public void toggle(int attribute) {
            int found = spent.indexOf(attribute);
            if (found >= 0) {
                spent.remove(found);
            } else if (coinCount > 0 && spent.size() == coinCount) {
                spent.set(coinCount - 1, attribute);
            } else if (spent.size() < coinCount) {
                spent.add(attribute);
            }
        }
    }

    private LevelUpRules() {
    }

    // levelupdialog.cpp:195-203, 221 @ f4bec41 (onOpen): attributes
    // with base below 100 count as available; coins are the smaller
    // of sMaxCoins and that count.
    public static int coinCount(int[] baseAttributes) {
        int available = 0;
        if (baseAttributes != null) {
            for (int base : baseAttributes) {
                if (base < MAX_ATTRIBUTE) {
                    available++;
                }
            }
        }
        return Math.min(MAX_COINS, available);
    }

    // levelupdialog.cpp:199-218 @ f4bec41 (onOpen): an attribute at
    // or over 100 is disabled.
    public static boolean isEnabled(int base) {
        return base < MAX_ATTRIBUTE;
    }

    // levelupdialog.cpp:205-206 @ f4bec41: the displayed multiplier
    // is capped at 100 - base.
    public static int cappedMultiplier(int base, int multiplier) {
        return Math.min(multiplier, MAX_ATTRIBUTE - base);
    }

    // levelupdialog.cpp:207-218 @ f4bec41: the "xN" caption shows
    // only when the capped multiplier exceeds 1; disabled rows and
    // capped multipliers of 1 or less show nothing.
    public static String multiplierCaption(int base, int multiplier) {
        if (!isEnabled(base)) {
            return "";
        }
        int capped = cappedMultiplier(base, multiplier);
        return capped <= 1 ? "" : "x" + capped;
    }

    // levelupdialog.cpp:106-125 @ f4bec41 (setAttributeValues): the
    // preview starts from (int) base, adds the raw multiplier when
    // spent, and caps at 100 with no lower clamp.
    public static int previewValue(float base, int multiplier, boolean spent) {
        int value = (int) base;
        if (spent) {
            value += multiplier;
        }
        if (value >= MAX_ATTRIBUTE) {
            value = MAX_ATTRIBUTE;
        }
        return value;
    }

    // levelupdialog.cpp:241-265 @ f4bec41 (onOkButtonClicked): each
    // spent attribute gains its raw multiplier, clamped at 100.
    // Returns a fresh array; the caller applies it and then calls
    // PlayerStats.levelUp. Fewer spent entries than coins refuse.
    public static int[] appliedBases(int[] bases, int[] multipliers, List<Integer> spent) {
        if (bases == null || multipliers == null || spent == null) {
            return null;
        }
        int[] result = bases.clone();
        for (int attribute : spent) {
            if (attribute < 0 || attribute >= result.length || attribute >= multipliers.length) {
                return null;
            }
            int value = result[attribute] + multipliers[attribute];
            if (value >= MAX_ATTRIBUTE) {
                value = MAX_ATTRIBUTE;
            }
            result[attribute] = value;
        }
        return result;
    }

    // levelupdialog.cpp:284-382 @ f4bec41 (getLevelupClassImage).
    // Fractions truncate toward zero. Branch order and the two raw
    // count comparisons (combatIncreases == 3 at :338, magicIncreases
    // == 3 at :362 and :368, where the fraction is used elsewhere)
    // are literal, quirks included. Returns the image id.
    public static String levelupClassImage(int combatIncreases, int magicIncreases, int stealthIncreases) {
        String ret = "acrobat";
        int total = combatIncreases + magicIncreases + stealthIncreases;
        if (total == 0) {
            return ret;
        }
        int combatFraction = (int) ((float) combatIncreases / total * 10f);
        int magicFraction = (int) ((float) magicIncreases / total * 10f);
        int stealthFraction = (int) ((float) stealthIncreases / total * 10f);

        if (combatFraction > 7) {
            ret = "warrior";
        } else if (magicFraction > 7) {
            ret = "mage";
        } else if (stealthFraction > 7) {
            ret = "thief";
        }

        switch (combatFraction) {
            case 7:
                ret = "warrior";
                break;
            case 6:
                if (stealthFraction == 1) {
                    ret = "barbarian";
                } else if (stealthFraction == 3) {
                    ret = "crusader";
                } else {
                    ret = "knight";
                }
                break;
            case 5:
                if (stealthFraction == 3) {
                    ret = "scout";
                } else {
                    ret = "archer";
                }
                break;
            case 4:
                ret = "rogue";
                break;
            default:
                break;
        }

        switch (magicFraction) {
            case 7:
                ret = "mage";
                break;
            case 6:
                if (combatFraction == 2) {
                    ret = "sorcerer";
                } else if (combatIncreases == 3) {
                    ret = "healer";
                } else {
                    ret = "battlemage";
                }
                break;
            case 5:
                ret = "witchhunter";
                break;
            case 4:
                ret = "spellsword";
                break;
            default:
                break;
        }

        switch (stealthFraction) {
            case 7:
                ret = "thief";
                break;
            case 6:
                if (magicFraction == 1) {
                    ret = "agent";
                } else if (magicIncreases == 3) {
                    ret = "assassin";
                } else {
                    ret = "acrobat";
                }
                break;
            case 5:
                if (magicIncreases == 3) {
                    ret = "monk";
                } else {
                    ret = "pilgrim";
                }
                break;
            case 3:
                if (magicFraction == 3) {
                    ret = "bard";
                }
                break;
            default:
                break;
        }

        return ret;
    }
}
