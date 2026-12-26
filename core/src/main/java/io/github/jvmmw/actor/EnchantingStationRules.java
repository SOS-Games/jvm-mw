package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EnchantingRules;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Self-enchanting ("station") decisions over one draft: which
 * items may take an enchantment, which soul gem may back it, and
 * what charge the result carries. There is no altar activator
 * upstream: using a filled soul gem opens the choice dialog and
 * the Enchanting dialog in self mode (soulgemdialog.cpp:21-30,
 * enchantingdialog.cpp:168-179 @ f4bec41), so these rules are the
 * pure gate between that dialog and creation. All cost, points,
 * count and charge math delegates to {@link EnchantingRules};
 * this class adds only the self-mode eligibility matrix, the
 * gem-size boundaries, and the refusal order. Inputs arrive as
 * primitives: the record type is {@code EsmObject.rec}, the
 * already-enchanted flag is a non-empty {@code EsmObject.enchantId},
 * the scroll flag is {@code EsmObject.isScroll}, and the soul
 * value is the captured creature's soul ({@code SoulGemUse.gemCharge}
 * over {@code EsmCreature.soul}, via the gem unit's soul id).
 */
public final class EnchantingStationRules {

    /** Self-enchant refusal outcomes, in dialog check order. */
    public enum Refusal {
        NO_EFFECTS, NO_NAME, NO_SOUL_GEM, EMPTY_GEM, NO_ITEM,
        ALREADY_ENCHANTED, ITEM_NOT_ENCHANTABLE, POINTS_OVER_MAX, OK
    }

    /**
     * Creation outcome sizes for one accepted draft. {@code itemCount}
     * is how many of the old item become enchanted (thrown/ammo
     * batches split the gem); {@code chargePerItem} is the charge
     * stored on the enchantment record and each new unit.
     */
    public record CreationPlan(int itemCount, int chargePerItem, int baseCastCost,
                               int effectiveCastCost, int displayedPoints, int maxPoints) {
    }

    private EnchantingStationRules() {
    }

    /**
     * Enchanting item kind for one record type (EnchantingRules
     * KIND_*). Mirrors the app's picker mapping; KIND_OTHER covers
     * everything the eligibility matrix rejects.
     */
    public static int kindOf(String recordType) {
        if (recordType == null) {
            return EnchantingRules.KIND_OTHER;
        }
        return switch (recordType) {
            case "ARMO" -> EnchantingRules.KIND_ARMOR;
            case "CLOT" -> EnchantingRules.KIND_CLOTHING;
            case "WEAP" -> EnchantingRules.KIND_WEAPON;
            case "BOOK" -> EnchantingRules.KIND_BOOK;
            default -> EnchantingRules.KIND_OTHER;
        };
    }

    /**
     * Whether one item may take an enchantment. OpenMW
     * sortfilteritemmodel.cpp:279-286 @ f4bec41
     * (Filter_OnlyEnchantable): armor, clothing and weapons
     * always; books only when scrolls; an already-enchanted item
     * never. Every other record type is rejected.
     */
    public static boolean isItemEligible(String recordType, boolean alreadyEnchanted, boolean isScroll) {
        if (alreadyEnchanted || recordType == null) {
            return false;
        }
        return switch (recordType) {
            case "ARMO", "CLOT", "WEAP" -> true;
            case "BOOK" -> isScroll;
            default -> false;
        };
    }

    /**
     * Whether the gem slot may back a draft. Upstream sets a
     * picked gem only when its charge is non-zero
     * (enchantingdialog.cpp:243-248 @ f4bec41) and the picker
     * filter admits filled gems only (sortfilteritemmodel.cpp:273-276
     * @ f4bec41). There is no minimum soul per draft cost: any
     * positive soul backs any draft the item's points allow, and
     * the stored charge is simply whatever the gem carried.
     */
    public static boolean gemAcceptable(boolean gemPresent, int soulValue) {
        return gemPresent && soulValue > 0;
    }

    /**
     * Whether a gem charge clears the constant-effect soul bar,
     * GMST iSoulAmountForConstantEffect (enchanting.cpp:124-128
     * @ f4bec41). Gates offering Cast Constant in cast-style
     * cycling; it is not a creation refusal.
     */
    public static boolean constantSoulOk(int gemCharge) {
        return EnchantingRules.powerfulSoul(gemCharge);
    }

    /**
     * Self-enchant validation in dialog order. OpenMW
     * enchantingdialog.cpp:304-345 @ f4bec41 (onBuyButtonClicked):
     * no effects, no name, empty soul slot, empty item slot,
     * displayed points over the item maximum; the gold gate is
     * NPC-mode only and never fires here. The picker gates run
     * where the slots were filled: an empty gem refuses at pick
     * (:243-248), and the enchantable filter excludes
     * already-enchanted and wrong-kind items (:215 with
     * sortfilteritemmodel.cpp:279-286 @ f4bec41), checked after
     * the item slot itself. The displayed points and the item's
     * raw enchant points arrive as parameters, as in
     * {@link EnchantingRules#validateBuy}; the maximum itself
     * comes from {@link EnchantingRules#maxEnchantValue}.
     */
    public static Refusal validate(int effectCount, String name, boolean gemPresent, int soulValue,
                                   boolean itemPresent, String itemRecordType, boolean itemEnchanted,
                                   boolean itemIsScroll, int displayedPoints, int itemEnchantPoints) {
        if (effectCount <= 0) {
            return Refusal.NO_EFFECTS;
        }
        if (name == null || name.isEmpty()) {
            return Refusal.NO_NAME;
        }
        if (!gemPresent) {
            return Refusal.NO_SOUL_GEM;
        }
        if (soulValue <= 0) {
            return Refusal.EMPTY_GEM;
        }
        if (!itemPresent) {
            return Refusal.NO_ITEM;
        }
        if (itemEnchanted) {
            return Refusal.ALREADY_ENCHANTED;
        }
        if (!isItemEligible(itemRecordType, false, itemIsScroll)) {
            return Refusal.ITEM_NOT_ENCHANTABLE;
        }
        if (displayedPoints > EnchantingRules.maxEnchantValue(true, itemEnchantPoints)) {
            return Refusal.POINTS_OVER_MAX;
        }
        return Refusal.OK;
    }

    /**
     * Engine setting key for the projectiles-enchant multiplier
     * (game.hpp:53-54 @ f4bec41: category "Game", name
     * "projectiles enchant multiplier"). This is an OpenMW
     * settings value, not a GMST: no fProjectilesEnchantMult
     * game setting exists in the pin.
     */
    public static final String PROJECTILES_SETTING_KEY = "projectiles enchant multiplier";

    /**
     * Upstream default for the projectiles-enchant multiplier
     * (settings-default.cfg:333 @ f4bec41): 0, which enchants
     * one projectile at a time (settings-default.cfg:330-332
     * @ f4bec41).
     */
    public static final float PROJECTILES_MULT_DEFAULT = 0f;

    /**
     * Resolves one raw setting value: null reads the upstream
     * default, any other value clamps to [0, 1] as the settings
     * sanitizer does (game.hpp:53-54 @ f4bec41,
     * makeClampSanitizerFloat(0, 1)). Feed the result to
     * {@link #plan} in place of a literal.
     */
    public static float projectilesEnchantMultiplier(Float settingValue) {
        if (settingValue == null) {
            return PROJECTILES_MULT_DEFAULT;
        }
        return Math.max(0f, Math.min(1f, settingValue));
    }

    /**
     * Resolves the multiplier from a settings map keyed by
     * {@link #PROJECTILES_SETTING_KEY}; a missing, null or
     * non-numeric entry reads the upstream default.
     */
    public static float projectilesEnchantMultiplier(Map<String, ?> settings) {
        if (settings == null) {
            return PROJECTILES_MULT_DEFAULT;
        }
        Object value = settings.get(PROJECTILES_SETTING_KEY);
        return value instanceof Number number
            ? projectilesEnchantMultiplier(number.floatValue())
            : PROJECTILES_MULT_DEFAULT;
    }

    /**
     * Resolves the multiplier through a settings lookup keyed
     * by {@link #PROJECTILES_SETTING_KEY} (the WerewolfGmsts
     * function shape); a missing, null or non-numeric entry
     * reads the upstream default.
     */
    public static float projectilesEnchantMultiplier(Function<String, Object> settings) {
        if (settings == null) {
            return PROJECTILES_MULT_DEFAULT;
        }
        Object value = settings.apply(PROJECTILES_SETTING_KEY);
        return value instanceof Number number
            ? projectilesEnchantMultiplier(number.floatValue())
            : PROJECTILES_MULT_DEFAULT;
    }

    /**
     * Sizes for one creation. OpenMW enchanting.cpp:93-98
     * @ f4bec41 (create): the item count comes from
     * getEnchantItemsCount and the stored charge is the gem
     * charge over that count, 0 for constant effects. Costs and
     * points delegate to EnchantingRules unchanged. Assumes
     * {@link #validate} returned OK; the math stays total for an
     * empty gem (charge 0) so a refused draft can still be sized
     * for display.
     */
    public static CreationPlan plan(List<EsmEffect> effects, EsmMagicEffect[] byIndex, int castStyle,
                                    float projectilesSetting, int weaponClass, boolean isWeapon,
                                    int ownedCount, boolean gemPresent, int soulValue,
                                    boolean itemPresent, int itemEnchantPoints, int enchantingSkill) {
        int charge = EnchantingRules.gemCharge(gemPresent, soulValue);
        float precisePoints = EnchantingRules.enchantPoints(effects, byIndex, castStyle, true);
        int count = EnchantingRules.enchantItemsCount(projectilesSetting, weaponClass, isWeapon,
            precisePoints, charge, ownedCount);
        return new CreationPlan(
            count,
            EnchantingRules.createdCharge(castStyle, charge, count),
            EnchantingRules.baseCastCost(effects, byIndex, castStyle),
            EnchantingRules.effectiveCastCost(effects, byIndex, castStyle, enchantingSkill),
            EnchantingRules.enchantPointsDisplay(effects, byIndex, castStyle),
            EnchantingRules.maxEnchantValue(itemPresent, itemEnchantPoints));
    }
}
