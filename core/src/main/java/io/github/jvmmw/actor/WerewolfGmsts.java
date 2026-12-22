package io.github.jvmmw.actor;

import java.util.Locale;
import java.util.function.Function;

/**
 * The werewolf GMST name tables, in stored attribute and skill order.
 * OpenMW fills the attribute and skill werewolf values from these
 * settings at store setup (mwworld/store.cpp:876-933 skills and
 * :957-1000 attributes @ f4bec41), keeping Bethesda's spellings
 * "fWerewolfIntellegence" and "fWerewolfMerchantile" literal. A
 * missing or non-numeric setting reads 0 (store.cpp:41-47
 * getGMSTFloat @ f4bec41). Lookups go through the caller's GMST
 * function, which receives the lowercase setting name, matching
 * the keying of {@code EsmFile.gmsts}.
 */
public final class WerewolfGmsts {

    /** Attribute GMSTs in stored order (store.cpp:959-999 @ f4bec41). */
    public static final String[] ATTRIBUTE_GMST = {
        "fWerewolfStrength",
        "fWerewolfIntellegence",
        "fWerewolfWillpower",
        "fWerewolfAgility",
        "fWerewolfSpeed",
        "fWerewolfEndurance",
        "fWerewolfPersonality",
        "fWerewolfLuck",
    };

    /** Skill GMSTs in stored order (store.cpp:879-906 @ f4bec41). */
    public static final String[] SKILL_GMST = {
        "fWerewolfBlock",
        "fWerewolfArmorer",
        "fWerewolfMediumarmor",
        "fWerewolfHeavyarmor",
        "fWerewolfBluntweapon",
        "fWerewolfLongblade",
        "fWerewolfAxe",
        "fWerewolfSpear",
        "fWerewolfAthletics",
        "fWerewolfEnchant",
        "fWerewolfDestruction",
        "fWerewolfAlteration",
        "fWerewolfIllusion",
        "fWerewolfConjuration",
        "fWerewolfMysticism",
        "fWerewolfRestoration",
        "fWerewolfAlchemy",
        "fWerewolfUnarmored",
        "fWerewolfSecurity",
        "fWerewolfSneak",
        "fWerewolfAcrobatics",
        "fWerewolfLightarmor",
        "fWerewolfShortblade",
        "fWerewolfMarksman",
        "fWerewolfMerchantile",
        "fWerewolfSpeechcraft",
        "fWerewolfHandtohand",
    };

    private WerewolfGmsts() {
    }

    /** Werewolf attribute values in stored order (store.cpp:41-47 @ f4bec41). */
    public static float[] attributeValues(Function<String, Object> gmst) {
        return values(gmst, ATTRIBUTE_GMST);
    }

    /** Werewolf skill values in stored order (store.cpp:41-47 @ f4bec41). */
    public static float[] skillValues(Function<String, Object> gmst) {
        return values(gmst, SKILL_GMST);
    }

    /** One setting as a float; absent or non-numeric reads 0. */
    public static float gmstFloat(Function<String, Object> gmst, String name) {
        if (gmst == null || name == null) {
            return 0f;
        }
        Object value = gmst.apply(name.toLowerCase(Locale.ROOT));
        return value instanceof Number number ? number.floatValue() : 0f;
    }

    private static float[] values(Function<String, Object> gmst, String[] names) {
        float[] out = new float[names.length];
        for (int i = 0; i < names.length; i++) {
            out[i] = gmstFloat(gmst, names[i]);
        }
        return out;
    }
}
