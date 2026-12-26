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
 * {@link #resolveSoundGen} for creature soundgen rows. Bow equip
 * (draw/sheathe) and projectile-impact sounds resolve by weapon
 * type and hit state ({@link #weaponEquipUpSound},
 * {@link #projectileHitSound}); the bowstring draw/loose sounds
 * have no record source upstream and stay unresolved (see
 * {@link #bowLooseSound}).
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
    /** Werewolf equip sound: random SOUN records under this prefix. */
    public static final String WOLF_EQUIP_PREFIX = "WolfEquip";
    /** Werewolf run loop: one fixed SOUN id, played looping (character.cpp:1508 @ f4bec41). */
    public static final String WOLF_RUN = "WolfRun";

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

    /** MEDT school indices (loadskil.cpp:148-155 @ f4bec41): Alteration, Conjuration, Destruction, Illusion, Mysticism, Restoration. */
    public static final int SCHOOL_ALTERATION = 0;
    public static final int SCHOOL_CONJURATION = 1;
    public static final int SCHOOL_DESTRUCTION = 2;
    public static final int SCHOOL_ILLUSION = 3;
    public static final int SCHOOL_MYSTICISM = 4;
    public static final int SCHOOL_RESTORATION = 5;
    /** {@code MagicSchool::Length} (loadskil.hpp:29 @ f4bec41). */
    public static final int SCHOOL_COUNT = 6;

    /** Lowercase school ids upstream synthesizes sound names from (store.cpp:889-894 @ f4bec41), in MEDT order. */
    private static final String[] SCHOOL_SOUND_IDS = {
        "alteration", "conjuration", "destruction", "illusion", "mysticism", "restoration",
    };

    /**
     * Per-school failure SOUN ids in MEDT order (0 Alteration ..
     * 5 Restoration), ready to hand to {@link #insufficientChargeSound}.
     * Upstream synthesizes them with no SKIL subrecord involved:
     * {@code "Spell Failure " + id} where {@code id} is the lowercase
     * school name (store.cpp:889-894, 926 @ f4bec41; the {@code
     * MagicSchool} fields are declared at loadskil.hpp:19-33), e.g.
     * {@code "Spell Failure alteration"}. The same synthesis builds
     * the area/bolt/cast/hit sounds (store.cpp:923-927). A fresh
     * array each call, so callers may keep or mutate it freely.
     */
    public static String[] schoolFailureSounds() {
        String[] sounds = new String[SCHOOL_COUNT];
        for (int school = 0; school < SCHOOL_COUNT; school++) {
            sounds[school] = "Spell Failure " + SCHOOL_SOUND_IDS[school];
        }
        return sounds;
    }

    /**
     * Failure SOUN id for one MEDT school index, or {@code ""} for
     * a school outside 0..5 (upstream's {@code MagicSchool} lookup
     * bounds, loadskil.cpp:157-162 @ f4bec41).
     */
    public static String schoolFailureSound(int school) {
        return school < 0 || school >= SCHOOL_COUNT ? "" : "Spell Failure " + SCHOOL_SOUND_IDS[school];
    }

    /**
     * School whose failure sound an insufficient-charge refusal
     * plays (spellcasting.cpp:320-326 @ f4bec41): the school of the
     * enchantment's first effect line, or Alteration when the
     * enchantment carries no lines. An unknown effect id keeps the
     * default here; upstream dereferences the store lookup.
     */
    public static int schoolForInsufficientCharge(EsmEnchantment enchantment, EsmMagicEffect[] byIndex) {
        if (enchantment == null || enchantment.effects == null || enchantment.effects.isEmpty()) {
            return SCHOOL_ALTERATION;
        }
        EsmMagicEffect first = MagicRules.mgefAt(byIndex, enchantment.effects.get(0).effectId);
        return first == null ? SCHOOL_ALTERATION : first.school;
    }

    /**
     * SOUN id played when a player cast-on-use firing refuses for
     * insufficient charge (spellcasting.cpp:313-330 @ f4bec41):
     * the failure sound of {@link #schoolForInsufficientCharge}'s
     * school, the skill's {@code MagicSchool.mFailureSound}
     * (loadskil.hpp:19-33 @ f4bec41). {@code failureSoundBySchool}
     * is indexed by MEDT school (0 Alteration .. 5 Restoration, as
     * in {@link EsmMagicEffect#school}); pass {@link #schoolFailureSounds()},
     * since upstream synthesizes the names and no SKIL subrecord
     * carries them. A null table, a school past its
     * end, or an empty entry resolves {@code ""}, upstream's empty
     * RefId; playback stays with the caller ({@code playUiSound}
     * no-ops on a missing SOUN record either way).
     */
    public static String insufficientChargeSound(EsmEnchantment enchantment, EsmMagicEffect[] byIndex,
                                                 String[] failureSoundBySchool) {
        int school = schoolForInsufficientCharge(enchantment, byIndex);
        if (failureSoundBySchool == null || school < 0 || school >= failureSoundBySchool.length) {
            return "";
        }
        String sound = failureSoundBySchool[school];
        return sound == null ? "" : sound;
    }

    /** Weapon-type sound bases for the equip up/down ids (weapontype.cpp @ f4bec41): bow, crossbow, and ammo. */
    public static final String ITEM_WEAPON_BOW = "Item Weapon Bow";
    public static final String ITEM_WEAPON_CROSSBOW = "Item Weapon Crossbow";
    public static final String ITEM_AMMO = "Item Ammo";

    /**
     * Sound id played when a weapon of this type is drawn/equipped
     * (the "Up" sound, weapon.cpp:123-128 @ f4bec41), keyed purely
     * by weapon type: the type's base id (weapontype.cpp:261 for
     * the bow, 279 crossbow, 315/333 ammo) plus {@code " Up"}
     * (loadweap.hpp:120-121). For a bow this is the draw-from-
     * inventory sound ({@code "Item Weapon Bow Up"}), played at the
     * actor on equip (character.cpp:1474-1478, only for a real
     * weapon) and, for thrown weapons, again at shoot-attach
     * (weaponanimation.cpp:70-77 @ f4bec41; type 11 resolves the
     * Blunt base there). Types whose base is empty upstream
     * (PickProbe -4, HandToHand -3, Spell -2, None -1) resolve
     * {@code ""}; unknown types take the ShortBlade fallback
     * (weapontype.cpp:419), as in {@link CombatRules#weaponClassFor}.
     * This is not the bowstring pull: see {@link #bowLooseSound}.
     */
    public static String weaponEquipUpSound(int weaponType) {
        String base = weaponSoundBase(weaponType);
        return base.isEmpty() ? "" : base + " Up";
    }

    /**
     * Sound id played when a weapon of this type is sheathed/put
     * away (the "Down" sound, weapon.cpp:130-135 @ f4bec41): the
     * type's base id plus {@code " Down"} (loadweap.hpp:120), at the
     * actor on unequip (character.cpp:1308-1313, 1415-1417 @
     * f4bec41). Same type table and {@code ""} cases as
     * {@link #weaponEquipUpSound}.
     */
    public static String weaponEquipDownSound(int weaponType) {
        String base = weaponSoundBase(weaponType);
        return base.isEmpty() ? "" : base + " Down";
    }

    /**
     * Bowstring loose (and string-draw) sound: always {@code ""}
     * here, because upstream resolves no record field for it. The
     * bow/crossbow animation carries {@code sound: <SOUN id>} text
     * keys that the character controller plays verbatim at the
     * actor (character.cpp:1017-1021 @ f4bec41), for player and NPC
     * bows alike; the {@code shoot release} key itself only looses
     * the projectile (character.cpp:1154-1161, weaponanimation.cpp:
     * 102-173, neither plays a ranged sound). Until the Java KF
     * text-key dispatch plays {@code sound:} keys, no pure resolver
     * can name this sound; this method pins that gap at the release
     * site so wiring stays in one place.
     */
    public static String bowLooseSound(int weaponType) {
        return "";
    }

    /**
     * Sound of a physical projectile landing (arrow, bolt, or
     * thrown weapon): upstream plays no generic hit sound
     * (projectileHit, combat.cpp:224-308 @ f4bec41, and the launch
     * in projectilemanager.cpp:364-386 is silent too); the only
     * impact sound is {@code "critical damage"} when the shot
     * lands on a victim unaware of the player attacker and not
     * knocked down (combat.cpp:281-288). {@code unaware} already
     * carries the player-attacker condition upstream
     * (combat.cpp:278-279), matching the ranged gate the mannequin
     * applies before playing {@link Kind#CRITICAL}. Everything
     * else, including a miss (combat.cpp:244-250) and a knocked-
     * down victim, resolves {@code ""}. Thrown-weapon whooshes are
     * not this method's concern: they already ship through
     * {@link #swingSound} (Thrown is never the Ranged exclusion).
     */
    public static String projectileHitSound(boolean hit, boolean unaware, boolean knockedDown) {
        return hit && unaware && !knockedDown ? CRITICAL_DAMAGE : "";
    }

    /**
     * Werewolf equip one-shot (character.cpp:1483-1491 @ f4bec41):
     * a random {@code WolfEquip*} SOUN (store searchRandom prefix,
     * store.cpp:162-179 @ f4bec41), played positional at the actor
     * when the actor is a werewolf and the weapon type just changed
     * (the transition block at character.cpp:1427, inside
     * {@code updateWeaponState} at character.cpp:1273). The
     * transformation itself plays nothing: {@code setWerewolf}
     * (mechanicsmanagerimp.cpp:1936-2034 @ f4bec41) has no sound
     * call, only the unchanged-state early return (1941-1942), the
     * draw-state reset to Nothing (1947-1948), and the player
     * overlay (1992; windowmanagerimp.cpp:2305-2312 @ f4bec41 is
     * alpha only). Transforming while a weapon or spell was drawn
     * therefore fires this once on the next equipment update (the
     * reset makes the type change to None); transforming unarmed,
     * transforming back, and re-setting the same form are silent.
     * {@code werewolf} is the form after the change and
     * {@code weaponTypeChanged} whether the current weapon type
     * differs from the previous frame's; the caller owns that
     * dedup, as upstream rewrites its weapon type after firing.
     * No {@code WolfEquip*} record resolves {@code ""}, upstream's
     * null searchRandom result. Playback is a positional one-shot
     * at the actor, volume and pitch 1 (character.cpp:1489).
     */
    public static String werewolfEquipSound(boolean werewolf, boolean weaponTypeChanged,
                                            Map<String, EsmSound> sounds, Random rng) {
        return werewolf && weaponTypeChanged ? randomByPrefix(WOLF_EQUIP_PREFIX, sounds, rng) : "";
    }

    /**
     * Werewolf run loop id (character.cpp:1506-1516 @ f4bec41):
     * the fixed {@code "WolfRun"} record, played positional at the
     * actor with {@code PlayMode::Loop} while the werewolf actor
     * is running, not swimming, and its current weapon type is
     * None ({@code -1} in the Java weapon-type mapping, see
     * {@link #weaponSoundBase}); otherwise {@code ""}, which the
     * caller reads as stop the loop (upstream stopSound3D at
     * character.cpp:1515, evaluated only inside the werewolf
     * branch, so an integrator should also stop on transform-off).
     * The id is not prefix-random and is returned whether or not
     * the data carries the record; playback no-ops on a missing
     * SOUN row. No other while-transformed sound exists upstream:
     * vocals while werewolf are the swing/hit prefixes above.
     */
    public static String werewolfRunSound(boolean werewolf, boolean running, boolean swimming, int weaponType) {
        return werewolf && running && !swimming && weaponType == -1 ? WOLF_RUN : "";
    }

    /** Per-weapon-type equip sound base (the weapontype.cpp statics @ f4bec41); empty for the soundless pseudo types. */
    private static String weaponSoundBase(int weaponType) {
        return switch (weaponType) {
            case 9 -> ITEM_WEAPON_BOW;
            case 10 -> ITEM_WEAPON_CROSSBOW;
            case 12, 13 -> ITEM_AMMO;
            case 1, 2 -> "Item Weapon Longblade";
            case 6 -> "Item Weapon Spear";
            case 3, 4, 5, 7, 8, 11 -> "Item Weapon Blunt";
            case -4, -3, -2, -1 -> "";
            default -> "Item Weapon Shortblade";
        };
    }

    /** Min-distance fallback when the GMST defaults are absent (the no-DATA byte curve). */
    public static final float FALLBACK_MIN_DISTANCE = 1.0f;
    /** Max-distance fallback when the GMST defaults are absent (the no-DATA byte curve). */
    public static final float FALLBACK_MAX_DISTANCE = 255.0f;

    /**
     * One already-resolved positional combat play: the SOUN id in
     * canonical case ({@code ""} when {@link #resolve} is silent,
     * e.g. a bow swing), the gain to apply on top of the record's
     * decoded volume (distance factor times the caller's volume,
     * {@link #swingVolume} for swishes, 1 otherwise), a pan in
     * [-1, 1] (+1 hard right of the listener), and the pitch to
     * request ({@link #swingPitch} for swishes, 1 otherwise).
     * Playback stays with the caller: the Java backend's one-shot
     * takes gain only today ({@code AudioBox.playOneShot}), so pan
     * and pitch ride along for the step that adds them. A zero gain
     * (beyond the record's max distance) is silence even with a
     * non-empty id, mirroring upstream's fade-to-zero cull
     * (soundmanagerimp.cpp:65-66, 915-919 @ f4bec41).
     *
     * <p>Upstream plays every combat sound through
     * {@code playSound3D(ptr, ...)} at the acting or struck actor
     * (character.cpp:3052, combat.cpp:144-148, 516, 522 @ f4bec41);
     * only the player's own copy flattens to 2D
     * (soundmanagerimp.cpp:532-542 @ f4bec41), which the unity gain
     * at zero distance mirrors.
     */
    public record PositionalPlay(String soundId, float gain, float pan, float pitch) {
        /** True when this play should reach the audio backend. */
        public boolean audible() {
            return soundId != null && !soundId.isEmpty() && gain > 0f;
        }
    }

    /**
     * Reference (min) distance for one SOUN row
     * (soundbuffer.cpp:182-193 @ f4bec41): the raw min-range byte,
     * or {@code defaultMinDistance} (the fAudioDefaultMinDistance
     * GMST) when both range bytes are zero, clamped to at least 1.
     * The GMST distance multipliers fold to 1 here; the caller
     * passes the defaults it read. A null row decodes from the
     * defaults alone.
     */
    public static float decodedMinDistance(EsmSound sound, float defaultMinDistance) {
        float min = sound != null && !(sound.minRange == 0 && sound.maxRange == 0)
            ? sound.minRange : defaultMinDistance;
        return Math.max(min, 1.0f);
    }

    /**
     * Max distance for one SOUN row (soundbuffer.cpp:183-193 @
     * f4bec41): the raw max-range byte, or
     * {@code defaultMaxDistance} (fAudioDefaultMaxDistance) when
     * both range bytes are zero, never below the decoded min.
     */
    public static float decodedMaxDistance(EsmSound sound, float defaultMaxDistance, float minDistance) {
        float max = sound != null && !(sound.minRange == 0 && sound.maxRange == 0)
            ? sound.maxRange : defaultMaxDistance;
        return Math.max(minDistance, max);
    }

    /**
     * OpenAL inverse-distance gain at rolloff 1 with the SOUN
     * ranges as reference/max distance (openaloutput.cpp:1150-1152
     * @ f4bec41): 1 inside the min distance, min/distance beyond
     * it, and 0 past the max distance (the one-shot shape of
     * upstream's fade-to-zero cull at soundmanagerimp.cpp:65-66,
     * 915-919 @ f4bec41; a Java one-shot cannot fade in as the
     * listener approaches). Non-finite distances read as local
     * (unity), matching the player-local 2D flattening.
     */
    public static float distanceGain(double distance, float minDistance, float maxDistance) {
        if (!Double.isFinite(distance) || distance <= minDistance) {
            return 1.0f;
        }
        if (distance > maxDistance) {
            return 0.0f;
        }
        return (float) (minDistance / distance);
    }

    /**
     * Listener-relative pan in [-1, 1] for a source at
     * ({@code actorX}, {@code actorY}) against a listener facing
     * ({@code listenerFwdX}, {@code listenerFwdY}) in the same
     * plane (TES x/y here): the dot of the unit source direction
     * with the listener's right vector (fwdY, -fwdX). Zero when
     * the source or the facing degenerates (source on the
     * listener, ahead, or behind).
     */
    public static float panFor(double listenerX, double listenerY, double listenerFwdX, double listenerFwdY,
                               double actorX, double actorY) {
        double dx = actorX - listenerX;
        double dy = actorY - listenerY;
        double len = Math.hypot(dx, dy);
        double flen = Math.hypot(listenerFwdX, listenerFwdY);
        if (!(len > 1e-9) || !(flen > 1e-9)) {
            return 0f;
        }
        double pan = (dx / len) * (listenerFwdY / flen) + (dy / len) * (-listenerFwdX / flen);
        return (float) Math.max(-1.0, Math.min(1.0, pan));
    }

    /**
     * Positional form of {@link #resolve}: the same SOUN id plus
     * the gain/pan/pitch for a source at
     * ({@code actorX}, {@code actorY}, {@code actorZ}) heard by a
     * listener at ({@code listenerX}, {@code listenerY},
     * {@code listenerZ}) facing ({@code listenerFwdX},
     * {@code listenerFwdY}), all in one coordinate frame (TES in
     * the mannequin). {@code volume} and {@code pitch} are the
     * caller's upstream playSound3D arguments (swish:
     * {@link #swingVolume}/{@link #swingPitch} at the swing
     * strength; everything else 1/1); the returned gain folds in
     * {@link #distanceGain} over the SOUN row's decoded ranges
     * but not its decoded volume, which playback applies as
     * {@code playUiSound} already does. A missing SOUN row decodes
     * from the defaults; playback then no-ops on the lookup either
     * way. {@code defaultMinDistance}/{@code defaultMaxDistance}
     * are the fAudioDefaultMin/MaxDistance GMST values.
     */
    public static PositionalPlay resolvePositional(EsmObject weapon, Kind kind, boolean bareHands, boolean werewolf,
                                                   boolean healthDamage, EsmObject shield,
                                                   Map<String, EsmSound> sounds, Random rng,
                                                   double listenerX, double listenerY, double listenerZ,
                                                   double listenerFwdX, double listenerFwdY,
                                                   double actorX, double actorY, double actorZ,
                                                   float volume, float pitch,
                                                   float defaultMinDistance, float defaultMaxDistance) {
        String soundId = resolve(weapon, kind, bareHands, werewolf, healthDamage, shield, sounds, rng);
        if (soundId == null || soundId.isEmpty()) {
            return new PositionalPlay("", 0f, 0f, pitch);
        }
        EsmSound sound = sounds == null ? null : sounds.get(soundId.toLowerCase(Locale.ROOT));
        float minDistance = decodedMinDistance(sound, defaultMinDistance);
        float maxDistance = decodedMaxDistance(sound, defaultMaxDistance, minDistance);
        double dx = actorX - listenerX;
        double dy = actorY - listenerY;
        double dz = actorZ - listenerZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float gain = distanceGain(distance, minDistance, maxDistance) * (float) clamp01(volume);
        float pan = panFor(listenerX, listenerY, listenerFwdX, listenerFwdY, actorX, actorY);
        return new PositionalPlay(soundId, gain, pan, pitch);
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
