package io.github.jvmmw.esm;

import java.util.Locale;

/**
 * Soul-gem identity and filled checks. The creature record behind a
 * captured soul is resolved by the caller (Java has no store search
 * seam here); recharge and enchanting spend rules stay in their
 * mechanics classes.
 */
public final class SoulGemUse {
    /** Record-id prefix marking a soul gem (RefId startsWith). */
    // OpenMW mwclass/misc.cpp:260-263 @ f4bec41 (isSoulGem)
    public static final String SOUL_GEM_PREFIX = "misc_soulgem";

    /**
     * Azura's Star record id (lowercase RefId form). Recharge and
     * enchanting remove the spent gem, then re-add this id.
     */
    // OpenMW mwmechanics/recharge.cpp:101-104 @ f4bec41 (re-add when count hits 0)
    // OpenMW mwmechanics/enchanting.cpp:77-79 @ f4bec41 (re-add after remove)
    public static final String AZURA_STAR_ID = "misc_soulgem_azura";

    private SoulGemUse() {
    }

    /**
     * True when the record id starts with the soul-gem prefix.
     * RefId comparison is case-insensitive; Java ids keep ESM case,
     * so the check lowercases first.
     */
    // OpenMW mwclass/misc.cpp:260-263 @ f4bec41
    public static boolean isSoulGemId(String id) {
        return id != null && id.toLowerCase(Locale.ROOT).startsWith(SOUL_GEM_PREFIX);
    }

    /** True for Azura's Star, case-insensitive like RefId equality. */
    // OpenMW mwmechanics/recharge.cpp:101-104 @ f4bec41
    // OpenMW mwmechanics/enchanting.cpp:77-79 @ f4bec41
    public static boolean isAzuraStarId(String id) {
        return AZURA_STAR_ID.equalsIgnoreCase(id);
    }

    /** True when the instance record is Azura's Star. */
    // OpenMW mwmechanics/enchanting.cpp:78 @ f4bec41 (base record id compare)
    public static boolean isAzuraStar(ItemInstance inst) {
        return inst != null && isAzuraStarId(inst.recordId);
    }

    /** True when the gem instance carries a captured soul id. */
    // OpenMW mwworld/actionsoulgem.cpp:33-35 @ f4bec41 (targetSoul.empty())
    public static boolean soulPresent(ItemInstance inst) {
        return inst != null && inst.soul != null && !inst.soul.isEmpty();
    }

    /**
     * True when the gem is filled and its creature exists: soul
     * present first, then the creature search, in executeImp order.
     * {@code creatureFound} is the caller's store search result for
     * the captured soul id.
     */
    // OpenMW mwworld/actionsoulgem.cpp:35-46 @ f4bec41
    public static boolean filledGem(ItemInstance inst, boolean creatureFound) {
        return soulPresent(inst) && creatureFound;
    }

    /**
     * Charge carried by a filled gem: the captured creature's soul
     * value. Callers resolve EsmCreature.soul (0 when the gem slot,
     * the soul, or the creature record is absent, matching the
     * empty branches of OpenMW's getter).
     */
    // OpenMW mwmechanics/enchanting.cpp:307-319 @ f4bec41 (getGemCharge)
    // OpenMW mwmechanics/recharge.cpp:66-69 @ f4bec41 (creature mSoul)
    public static int gemCharge(int creatureSoul) {
        return creatureSoul;
    }
}
