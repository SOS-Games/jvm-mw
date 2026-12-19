package io.github.jvmmw.actor;

import io.github.jvmmw.esm.MagicRules;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Pure decisions ported from OpenMW spelleffects.cpp and summoning.cpp:
 * protection rolls, AI-setting deltas, lock and disintegrate math, and
 * the summon and bound-item GMST key tables. World-facing effects
 * (teleport, summon spawn, bound items, AI packages) stay with their
 * callers; this class only decides and computes.
 */
public final class SpellEffects {
    private SpellEffects() {
    }

    /** Protection outcome for one incoming effect line (spelleffects.cpp:323-392 @ f4bec41). */
    public enum Protection {
        APPLIED, REFLECTED, ABSORBED
    }

    // spelleffects.cpp:332-336 @ f4bec41: reflect needs a temporary spell
    // from another caster, a reflectable kind, no ignore-reflect flag,
    // and a live reflect pool; absorb mirrors it without the caster test.
    public static boolean canReflect(boolean targetIsCaster, boolean temporary, int effectFlags,
                                     boolean ignoreReflect, float reflectMagnitude, boolean hasCaster) {
        return !targetIsCaster && temporary
            && (effectFlags & MagicRules.FLAG_UNREFLECTABLE) == 0
            && !ignoreReflect && reflectMagnitude > 0f && hasCaster;
    }

    // spelleffects.cpp:335-336 @ f4bec41
    public static boolean canAbsorb(boolean targetIsCaster, boolean temporary,
                                    boolean ignoreAbsorb, float absorbMagnitude) {
        return !targetIsCaster && temporary && !ignoreAbsorb && absorbMagnitude > 0f;
    }

    /**
     * OpenMW spelleffects.cpp:340-362 @ f4bec41 (applyProtections rolls):
     * applied reflect and absorption instances roll in list order, one
     * 0..99 roll each, first success wins. {@code roll0To99} supplies
     * the rolls; unapplied instances are skipped, as in C++.
     */
    public static Protection protectionOutcome(List<EffectInstance> activeEffects, boolean canReflect,
                                               boolean canAbsorb, IntSupplier roll0To99) {
        if ((!canReflect && !canAbsorb) || activeEffects == null) {
            return Protection.APPLIED;
        }
        for (EffectInstance active : activeEffects) {
            if (active == null || !active.appliedOnceDone) {
                continue;
            }
            if (active.effectId == MagicRules.EFFECT_REFLECT) {
                if (canReflect && roll0To99.getAsInt() < active.lastRolled) {
                    return Protection.REFLECTED;
                }
            } else if (active.effectId == MagicRules.EFFECT_SPELL_ABSORPTION) {
                if (canAbsorb && roll0To99.getAsInt() < active.lastRolled) {
                    return Protection.ABSORBED;
                }
            }
        }
        return Protection.APPLIED;
    }

    // spelleffects.cpp:316-320 @ f4bec41 (absorbSpell): the target gains
    // the absorbed spell's cost in magicka (caller computes the cost).
    public static float absorbedMagickaGain(int spellCost) {
        return spellCost;
    }

    // spelleffects.cpp:56-60 @ f4bec41 (modifyAiSetting gate): invalid
    // for the player, and when (effect is the creature kind) equals
    // (target is NPC); valid only on the mismatch diagonal.
    public static boolean aiSettingApplies(boolean targetIsPlayer, boolean effectIsCreatureKind,
                                           boolean targetIsNpc) {
        return !targetIsPlayer && (effectIsCreatureKind != targetIsNpc);
    }

    // spelleffects.cpp:63 @ f4bec41: Stat<int> setModifier truncates the
    // float sum toward zero, as a Java cast does.
    public static int aiSettingModifier(int currentModifier, float magnitude) {
        return (int) (currentModifier + magnitude);
    }

    // spelleffects.cpp:537 @ f4bec41 (Command): magnitude reaches level.
    public static boolean commandSucceeds(float magnitude, int targetLevel) {
        return magnitude >= targetLevel;
    }

    // spelleffects.cpp:574-576 @ f4bec41 (TurnUndead): undead creatures only.
    public static boolean turnUndeadApplies(boolean targetIsNpc, boolean targetIsUndeadCreature) {
        return !targetIsNpc && targetIsUndeadCreature;
    }

    // spelleffects.cpp:612-613 @ f4bec41 (Charm): NPC targets only.
    public static boolean charmApplies(boolean targetIsNpc) {
        return targetIsNpc;
    }

    // spelleffects.cpp:1267-1275 @ f4bec41 (Lock): raises a lower lock.
    public static boolean lockRaises(int currentLockLevel, int rolledMagnitude) {
        return currentLockLevel < rolledMagnitude;
    }

    // spelleffects.cpp:1292 @ f4bec41 (Open): opens at or below the roll.
    public static boolean openSucceeds(int currentLockLevel, int rolledMagnitude) {
        return currentLockLevel <= rolledMagnitude;
    }

    // spelleffects.cpp:154-159 @ f4bec41 (disintegrateSlot): the item
    // charge loses min((int) amount, charge) health.
    public static int disintegratedCharge(int charge, float disintegrate) {
        return charge - Math.min((int) disintegrate, charge);
    }

    // spelleffects.cpp:155 @ f4bec41: the fractional remainder carries
    // to the next hit (std::floor, so negatives round down too).
    public static float disintegrateRemainder(float disintegrate) {
        return disintegrate - (float) Math.floor(disintegrate);
    }

    // spelleffects.cpp:927-937 @ f4bec41: armor slot priority order,
    // named as in InventoryStore. Callers map names to their slots.
    public static final String[] DISINTEGRATE_ARMOR_SLOTS = {
        "CarriedLeft", "Cuirass", "LeftPauldron", "RightPauldron",
        "LeftGauntlet", "RightGauntlet", "Helmet", "Greaves", "Boots",
    };

    // spelleffects.cpp:1031-1044 @ f4bec41 (NightEye removal): when the
    // pool magnitude and base both read negative, the base gains
    // clamp(-magnitude, 0, -base) as an int; otherwise no change.
    public static int nightEyeBaseDelta(float poolMagnitude, int poolBase) {
        if (poolMagnitude < 0f && poolBase < 0) {
            float delta = Math.max(0f, Math.min(-poolMagnitude, -(float) poolBase));
            return (int) delta;
        }
        return 0;
    }

    // spelleffects.cpp:960-974 @ f4bec41 (shouldRemoveEffect): teleport
    // kinds drop once applied; levitate drops when levitation is off.
    public static boolean teleportEffectRemoves(boolean applied) {
        return applied;
    }

    public static boolean levitateRemoves(boolean levitationEnabled) {
        return !levitationEnabled;
    }

    // summoning.cpp:64-87 @ f4bec41: summon effect to GMST key holding
    // the creature record id. Bound gloves take two keys (both hands).
    public static final Map<Integer, String> SUMMON_GMST_KEYS = Map.ofEntries(
        Map.entry(MagicRules.EFFECT_SUMMON_ANCESTRAL_GHOST, "sMagicAncestralGhostID"),
        Map.entry(MagicRules.EFFECT_SUMMON_BONELORD, "sMagicBonelordID"),
        Map.entry(MagicRules.EFFECT_SUMMON_BONEWALKER, "sMagicLeastBonewalkerID"),
        Map.entry(MagicRules.EFFECT_SUMMON_CENTURION_SPHERE, "sMagicCenturionSphereID"),
        Map.entry(MagicRules.EFFECT_SUMMON_CLANNFEAR, "sMagicClannfearID"),
        Map.entry(MagicRules.EFFECT_SUMMON_DAEDROTH, "sMagicDaedrothID"),
        Map.entry(MagicRules.EFFECT_SUMMON_DREMORA, "sMagicDremoraID"),
        Map.entry(MagicRules.EFFECT_SUMMON_FABRICANT, "sMagicFabricantID"),
        Map.entry(MagicRules.EFFECT_SUMMON_FLAME_ATRONACH, "sMagicFlameAtronachID"),
        Map.entry(MagicRules.EFFECT_SUMMON_FROST_ATRONACH, "sMagicFrostAtronachID"),
        Map.entry(MagicRules.EFFECT_SUMMON_GOLDEN_SAINT, "sMagicGoldenSaintID"),
        Map.entry(MagicRules.EFFECT_SUMMON_GREATER_BONEWALKER, "sMagicGreaterBonewalkerID"),
        Map.entry(MagicRules.EFFECT_SUMMON_HUNGER, "sMagicHungerID"),
        Map.entry(MagicRules.EFFECT_SUMMON_SCAMP, "sMagicScampID"),
        Map.entry(MagicRules.EFFECT_SUMMON_SKELETAL_MINION, "sMagicSkeletalMinionID"),
        Map.entry(MagicRules.EFFECT_SUMMON_STORM_ATRONACH, "sMagicStormAtronachID"),
        Map.entry(MagicRules.EFFECT_SUMMON_WINGED_TWILIGHT, "sMagicWingedTwilightID"),
        Map.entry(MagicRules.EFFECT_SUMMON_WOLF, "sMagicCreature01ID"),
        Map.entry(MagicRules.EFFECT_SUMMON_BEAR, "sMagicCreature02ID"),
        Map.entry(MagicRules.EFFECT_SUMMON_BONEWOLF, "sMagicCreature03ID"),
        Map.entry(MagicRules.EFFECT_SUMMON_CREATURE04, "sMagicCreature04ID"),
        Map.entry(MagicRules.EFFECT_SUMMON_CREATURE05, "sMagicCreature05ID")
    );

    // summoning.cpp:97-106 @ f4bec41 (getSummonedCreature): the GMST
    // value for the effect, empty when the effect summons nothing or
    // the caller has no value for its key.
    public static String summonedCreatureId(int effectId, Map<String, String> gmstValues) {
        String key = SUMMON_GMST_KEYS.get(effectId);
        if (key == null || gmstValues == null) {
            return "";
        }
        String value = gmstValues.get(key.toLowerCase(Locale.ROOT));
        if (value == null) {
            value = gmstValues.get(key);
        }
        return value == null ? "" : value;
    }

    // spelleffects.cpp:394-409 @ f4bec41 (getBoundItemsMap): bound
    // effect to the GMST key holding its item record id. Bound gloves
    // take the right and left gauntlet keys instead (lines 658-667).
    public static final Map<Integer, String> BOUND_GMST_KEYS = Map.ofEntries(
        Map.entry(MagicRules.EFFECT_BOUND_BATTLE_AXE, "sMagicBoundBattleAxeID"),
        Map.entry(MagicRules.EFFECT_BOUND_BOOTS, "sMagicBoundBootsID"),
        Map.entry(MagicRules.EFFECT_BOUND_CUIRASS, "sMagicBoundCuirassID"),
        Map.entry(MagicRules.EFFECT_BOUND_DAGGER, "sMagicBoundDaggerID"),
        Map.entry(MagicRules.EFFECT_BOUND_HELM, "sMagicBoundHelmID"),
        Map.entry(MagicRules.EFFECT_BOUND_LONGBOW, "sMagicBoundLongbowID"),
        Map.entry(MagicRules.EFFECT_BOUND_LONGSWORD, "sMagicBoundLongswordID"),
        Map.entry(MagicRules.EFFECT_BOUND_MACE, "sMagicBoundMaceID"),
        Map.entry(MagicRules.EFFECT_BOUND_SHIELD, "sMagicBoundShieldID"),
        Map.entry(MagicRules.EFFECT_BOUND_SPEAR, "sMagicBoundSpearID")
    );

    /** GMST key for a bound effect, or null when the effect binds nothing. */
    public static String boundGmstKey(int effectId) {
        return BOUND_GMST_KEYS.get(effectId);
    }

    /** Bound gloves spawn both gauntlets (spelleffects.cpp:654-668 @ f4bec41). */
    public static boolean isBoundGloves(int effectId) {
        return effectId == MagicRules.EFFECT_BOUND_GLOVES;
    }
}
