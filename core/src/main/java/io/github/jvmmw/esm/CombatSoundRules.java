package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Pure combat sound resolution: which SOUN record id an upstream
 * combat event plays, or {@code ""} when upstream plays nothing.
 * Nothing here touches audio playback, cells, or the screen; callers
 * hand in the weapon and shield records in hand at the event site,
 * the loaded {@code sounds} map (lowercase keys, as in
 * {@link EsmFile.LoadedCell#sounds}), and a roll source. Returned ids
 * keep the upstream canonical case; lowercase them for the sounds map,
 * as {@code playUiSound} already does. {@code ""} mirrors upstream's
 * empty RefId checks (character.cpp:1051 @ f4bec41).
 *
 * <p>Upstream has no per-weapon combat sounds and no weapon
 * SOUND_GEN rows. The swing whoosh is one fixed record
 * ({@code "Weapon Swish"}, character.cpp:3034-3053 @ f4bec41), a
 * landed weapon hit is silent, and SOUND_GEN (loadsndg.hpp:26-36)
 * holds creature foot/vocal sounds only. This class mirrors those
 * three mechanisms separately: {@link #resolve} for combat events,
 * {@link #resolveSoundGen} for creature soundgen rows.
 */
public final class CombatSoundRules {
    /** Combat event kinds a caller can already distinguish at a strike site. */
    public enum Kind {
        /** Attack released into its swing (upstream prepareHit timing). */
        SWING,
        /** Swing that found no victim or failed its hit roll. Same sound as SWING upstream. */
        MISS,
        /** Landed hit that was not blocked. */
        HIT,
        /** Landed hit stopped by the defender shield. */
        BLOCK,
        /** Landed hit on an unaware victim (the critical-strike sound). */
        CRITICAL
    }

    /** SOUND_GEN types (loadsndg.hpp:26-36 @ f4bec41). */
    public static final int SNDG_LEFT_FOOT = 0;
    public static final int SNDG_RIGHT_FOOT = 1;
    public static final int SNDG_SWIM_LEFT = 2;
    public static final int SNDG_SWIM_RIGHT = 3;
    public static final int SNDG_MOAN = 4;
    public static final int SNDG_ROAR = 5;
    public static final int SNDG_SCREAM = 6;
    public static final int SNDG_LAND = 7;

    /** Fixed SOUN ids upstream plays by literal name (@ f4bec41). */
    public static final String WEAPON_SWISH = "Weapon Swish";
    public static final String HAND_TO_HAND_HIT = "Hand To Hand Hit";
    public static final String HAND_TO_HAND_HIT_2 = "Hand To Hand Hit 2";
    public static final String LIGHT_ARMOR_HIT = "Light Armor Hit";
    public static final String MEDIUM_ARMOR_HIT = "Medium Armor Hit";
    public static final String HEAVY_ARMOR_HIT = "Heavy Armor Hit";
    public static final String CRITICAL_DAMAGE = "critical damage";
    /** Werewolf swing/hit sounds are random SOUN records under these prefixes. */
    public static final String WOLF_SWING_PREFIX = "WolfSwing";
    public static final String WOLF_HIT_PREFIX = "WolfHit";

    private CombatSoundRules() {
    }

    /**
     * One SOUND_GEN row (loadsndg.cpp:9-49 @ f4bec41): record id,
     * creature id (empty or null marks a fallback row), type
     * ({@link #SNDG_LEFT_FOOT}..{@link #SNDG_LAND}), and the SOUN id
     * it plays. The ESM parser does not produce these yet; this type
     * is the shape the parser stamp should fill.
     */
    public record SoundGen(String id, String creature, int type, String sound) {
    }

    /**
     * The SOUN id for one combat event, or {@code ""} when upstream
     * plays nothing for it. {@code weapon} is the attacker's held
     * weapon record, or null for bare hands and creature natural
     * attacks; {@code bareHands} separates those two nulls (only NPC
     * fists get hand-to-hand hit sounds, combat.cpp:518-523 @
     * f4bec41). {@code healthDamage} is the hand-to-hand health
     * result (victim paralyzed or knocked down): it suppresses the
     * hand hit sound and gates the critical sound
     * (combat.cpp:518 @ f4bec41, npc.cpp:683-687 @ f4bec41).
     * {@code shield} is the defender shield record for BLOCK.
     * SWING and MISS resolve identically: upstream plays the swish
     * inside prepareHit before the outcome is applied
     * (character.cpp:1249-1268 @ f4bec41), so a caller that only
     * learns the outcome at strike time still gets the same id.
     */
    public static String resolve(EsmObject weapon, Kind kind, boolean bareHands, boolean werewolf,
                                 boolean healthDamage, EsmObject shield,
                                 Map<String, EsmSound> sounds, Random rng) {
        if (kind == null) {
            return "";
        }
        return switch (kind) {
            case SWING, MISS -> swingSound(weapon != null ? weapon.weaponType : -3, werewolf, sounds, rng);
            case HIT -> weapon != null ? "" : bareHands ? handHitSound(werewolf, healthDamage, sounds, rng) : "";
            case BLOCK -> blockSound(shield);
            case CRITICAL -> healthDamage ? CRITICAL_DAMAGE : "";
        };
    }

    /**
     * Swing whoosh for a weapon type (character.cpp:1258-1268 and
     * 3034-3053 @ f4bec41): every class except Ranged plays it,
     * bare hands and thrown included; Ranged (bow and crossbow,
     * types 9-10) never does, and ammo types never reach a swing.
     * A werewolf attacker plays a random {@code WolfSwing*} SOUN
     * when the data has one (store.cpp:162-179 prefix search) and
     * falls back to {@code "Weapon Swish"} when it does not
     * (character.cpp:3046-3048 overrides the default only on a hit).
     */
    public static String swingSound(int weaponType, boolean werewolf,
                                    Map<String, EsmSound> sounds, Random rng) {
        int weaponClass = CombatRules.weaponClassFor(weaponType);
        if (weaponClass == CombatRules.WEAPON_CLASS_RANGED
                || weaponClass == CombatRules.WEAPON_CLASS_AMMO) {
            return "";
        }
        if (werewolf) {
            String wolf = randomByPrefix(WOLF_SWING_PREFIX, sounds, rng);
            if (!wolf.isEmpty()) {
                return wolf;
            }
        }
        return WEAPON_SWISH;
    }

    /** Swish volume at a swing strength (character.cpp:3038 @ f4bec41): 0.98 at rest strength, 1.0 at full. */
    public static float swingVolume(double attackStrength) {
        return 0.98f + (float) clamp01(attackStrength) * 0.02f;
    }

    /**
     * Swish pitch at a swing strength (character.cpp:3039 @
     * f4bec41): 0.75 at rest strength, 1.15 at full. The Java audio
     * backend has no pitch input yet, so playback cannot apply
     * this; it is exposed for the integrator step that adds one.
     */
    public static float swingPitch(double attackStrength) {
        return 0.75f + (float) clamp01(attackStrength) * 0.4f;
    }

    /**
     * Sound of a landed bare-hand hit (combat.cpp:510-523 @
     * f4bec41): a werewolf plays a random {@code WolfHit*} SOUN or
     * nothing when the data has none; anyone else plays a random
     * one of {@code "Hand To Hand Hit"} and {@code "Hand To Hand
     * Hit 2"}, except on a helpless victim, where the branch is
     * skipped entirely.
     */
    public static String handHitSound(boolean werewolf, boolean healthDamage,
                                      Map<String, EsmSound> sounds, Random rng) {
        if (werewolf) {
            return randomByPrefix(WOLF_HIT_PREFIX, sounds, rng);
        }
        if (healthDamage) {
            return "";
        }
        return rng == null || rng.nextInt(2) == 0 ? HAND_TO_HAND_HIT : HAND_TO_HAND_HIT_2;
    }

    /**
     * Sound when a shield stops a melee swing (combat.cpp:141-148
     * @ f4bec41): keyed by the blocking shield's own armor skill
     * (the same weight class {@link SkillRules#armorSkill} computes),
     * played at the blocker. Any other shield skill, a missing
     * shield, or a non-shield piece plays nothing; upstream has no
     * else branch.
     */
    public static String blockSound(EsmObject shield) {
        return switch (SkillRules.armorSkill(shield)) {
            case SkillRules.SKILL_LIGHT_ARMOR -> LIGHT_ARMOR_HIT;
            case SkillRules.SKILL_MEDIUM_ARMOR -> MEDIUM_ARMOR_HIT;
            case SkillRules.SKILL_HEAVY_ARMOR -> HEAVY_ARMOR_HIT;
            default -> "";
        };
    }

    /**
     * SOUND_GEN type for a {@code soundgen:} text-key name
     * (creature.cpp:710-750 @ f4bec41): {@code left} and {@code
     * right} need the actor grounded, become the swim variants
     * underwater or walking on water, and never resolve while
     * flying; the other names map directly. Names match exactly,
     * as upstream compares the raw key text. An unknown name
     * resolves {@code -1} here where upstream throws; callers
     * treat {@code -1} as silence.
     */
    public static int sndgTypeForName(String name, boolean flying, boolean underwater, boolean onGround) {
        if (name == null) {
            return -1;
        }
        return switch (name) {
            case "left" -> flying ? -1 : underwater ? SNDG_SWIM_LEFT : onGround ? SNDG_LEFT_FOOT : -1;
            case "right" -> flying ? -1 : underwater ? SNDG_SWIM_RIGHT : onGround ? SNDG_RIGHT_FOOT : -1;
            case "swimleft" -> SNDG_SWIM_LEFT;
            case "swimright" -> SNDG_SWIM_RIGHT;
            case "moan" -> SNDG_MOAN;
            case "roar" -> SNDG_ROAR;
            case "scream" -> SNDG_SCREAM;
            case "land" -> SNDG_LAND;
            default -> -1;
        };
    }

    /**
     * SOUN id for one creature soundgen event (creature.cpp:621-676
     * @ f4bec41), random within the winning tier: rows for this
     * creature, else rows for the same-model creature id
     * ({@code modelCreatureId}, already resolved by the caller the
     * way upstream scans CREA models and prefers {@code mOriginal},
     * creature.cpp:650-664), else rows with no creature. A type
     * outside 0..7, a null table, or no row in any tier resolves
     * {@code ""}, upstream's empty RefId.
     */
    public static String resolveSoundGen(List<SoundGen> gens, String creatureId, String modelCreatureId,
                                         int type, Random rng) {
        if (gens == null || type < SNDG_LEFT_FOOT || type > SNDG_LAND) {
            return "";
        }
        // Null means the tier had no rows; a tier with rows wins
        // even when its picked row carries an empty sound
        // (creature.cpp:670-675 returns the pick as-is).
        String sound = randomFromTier(gens, creatureId, type, rng, true);
        if (sound != null) {
            return sound;
        }
        if (modelCreatureId != null && !modelCreatureId.isEmpty()) {
            sound = randomFromTier(gens, modelCreatureId, type, rng, true);
            if (sound != null) {
                return sound;
            }
        }
        sound = randomFromTier(gens, null, type, rng, false);
        return sound == null ? "" : sound;
    }

    private static String randomFromTier(List<SoundGen> gens, String creatureId, int type,
                                         Random rng, boolean namedTier) {
        List<SoundGen> tier = new ArrayList<>();
        for (SoundGen row : gens) {
            if (row == null || row.type() != type) {
                continue;
            }
            String rowCreature = row.creature();
            boolean empty = rowCreature == null || rowCreature.isEmpty();
            if (namedTier && !empty && creatureId != null && rowCreature.equalsIgnoreCase(creatureId)) {
                tier.add(row);
            } else if (!namedTier && empty) {
                tier.add(row);
            }
        }
        if (tier.isEmpty()) {
            return null;
        }
        SoundGen row = rng == null ? tier.get(0) : tier.get(rng.nextInt(tier.size()));
        return row.sound() == null ? "" : row.sound();
    }

    /**
     * store.cpp:162-179 prefix search (@ f4bec41): random SOUN id
     * whose lowercase map key starts with the prefix, {@code ""}
     * when the data has none. Returns the record's own id case.
     */
    private static String randomByPrefix(String prefix, Map<String, EsmSound> sounds, Random rng) {
        if (sounds == null || sounds.isEmpty()) {
            return "";
        }
        String lowerPrefix = prefix.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (Map.Entry<String, EsmSound> entry : sounds.entrySet()) {
            String key = entry.getKey();
            if (key != null && key.toLowerCase(Locale.ROOT).startsWith(lowerPrefix)) {
                EsmSound sound = entry.getValue();
                matches.add(sound != null && sound.id != null && !sound.id.isEmpty() ? sound.id : key);
            }
        }
        if (matches.isEmpty()) {
            return "";
        }
        return rng == null ? matches.get(0) : matches.get(rng.nextInt(matches.size()));
    }

    private static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
