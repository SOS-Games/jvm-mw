package io.github.jvmmw.esm;

import io.github.jvmmw.nif.KfFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Pure footfall resolution: which SOUN record id an upstream stride
 * event plays, at what key volume/pitch, or {@code ""} when upstream
 * plays nothing. Nothing here touches animation playback, cells, or
 * the screen; callers hand in the KF text keys crossed this frame,
 * the actor's ground-condition flags and worn boots record, the
 * loaded {@code sounds} map (lowercase keys), and a roll source.
 * Returned ids keep the upstream canonical case; lowercase them for
 * the sounds map, as {@code playUiSound} already does. {@code ""}
 * mirrors upstream's empty RefId checks (character.cpp:1051 @
 * f4bec41) and is the fail-open answer for every unknown input.
 *
 * <p>There is no terrain or surface-material selection upstream, and
 * none here: a search of the pin finds no ground-material query on
 * the footstep path, and this codebase has no terrain-material data
 * either. The "surface" an upstream footstep depends on is the
 * actor's ground condition -- flying, swimming, a water surface
 * (underwater or walking on water), or on the ground -- plus, for
 * NPCs, the weight class of the boots worn
 * (npc.cpp:1184-1241 @ f4bec41). Stride events are animation text
 * keys, not distance accumulators: walk/run/swim clips carry
 * {@code soundgen: left} / {@code soundgen: right} keys (optionally
 * followed by volume and pitch tokens), the animation update fires
 * each key its clock crosses (animation.cpp:1378-1382, loop-wrap
 * burst :1390-1395 @ f4bec41), and the character controller resolves
 * the key through the actor class into one SOUN id played positional
 * at the actor (character.cpp:1025-1064 @ f4bec41). Volume and pitch
 * come only from those optional key tokens (default 1/1); nothing
 * upstream scales them by speed -- stride rate follows the clip
 * clock, per-step gain does not. The {@code Foot} sound type also
 * folds in the footsteps volume setting at playback
 * (soundmanagerimp.cpp:91-93 @ f4bec41), which stays with the
 * integrator's audio seam.
 *
 * <p>Two actor classes resolve the same keys differently, mirrored
 * separately here: NPCs (the player included) by the fixed NpcParts
 * ids keyed on boots weight ({@link #resolveNpcSound}), creatures by
 * SOUND_GEN rows ({@link CombatSoundRules#resolveSoundGen}, reached
 * through {@link #resolveCreatureSound}). Landing is a third,
 * separate mechanism: an NPC landing from a fall plays
 * {@code "DefaultLand"} / {@code "DefaultLandWater"}
 * (character.cpp:2276-2288 @ f4bec41, {@link #landingSound}).
 */
public final class FootstepRules {
    /** Fixed NPC footstep SOUN ids (npc.cpp:71-85 @ f4bec41), canonical case as declared there. */
    public static final String SWIM_LEFT = "Swim Left";
    public static final String SWIM_RIGHT = "Swim Right";
    public static final String FOOT_WATER_LEFT = "FootWaterLeft";
    public static final String FOOT_WATER_RIGHT = "FootWaterRight";
    public static final String FOOT_BARE_LEFT = "FootBareLeft";
    public static final String FOOT_BARE_RIGHT = "FootBareRight";
    public static final String FOOT_LIGHT_LEFT = "footLightLeft";
    public static final String FOOT_LIGHT_RIGHT = "footLightRight";
    public static final String FOOT_MEDIUM_LEFT = "FootMedLeft";
    public static final String FOOT_MEDIUM_RIGHT = "FootMedRight";
    public static final String FOOT_HEAVY_LEFT = "footHeavyLeft";
    public static final String FOOT_HEAVY_RIGHT = "footHeavyRight";
    /** NPC landing ids (character.cpp:2281-2283 @ f4bec41). */
    public static final String DEFAULT_LAND = "DefaultLand";
    public static final String DEFAULT_LAND_WATER = "DefaultLandWater";

    private FootstepRules() {
    }

    /**
     * One parsed {@code soundgen:} text key (character.cpp:1025-1048
     * @ f4bec41): the soundgen name token, and the optional volume
     * and pitch tokens (1 when absent or unparseable). {@link #SILENT}
     * marks "not a soundgen key" so callers can skip without a null
     * check; {@link #silent()} is the test.
     */
    public record SoundGenKey(String name, float volume, float pitch) {
        public static final SoundGenKey SILENT = new SoundGenKey("", 0f, 0f);

        /** True when this key carries no soundgen name (see {@link #SILENT}). */
        public boolean silent() {
            return name == null || name.isEmpty();
        }
    }

    /**
     * Parse one KF text key as a {@code soundgen:} key
     * (character.cpp:1025-1048 @ f4bec41), or {@link SoundGenKey#SILENT}
     * when it is not one. The prefix is {@code "soundgen: "} (10
     * chars upstream; matched case-insensitively here, as
     * {@code KfFile.soundIdForKey} does for {@code sound:} keys, and
     * stored keys are already lowercased by {@code KfFile.load}).
     * The name is the first whitespace token after the prefix;
     * volume and pitch are the second and third tokens parsed as
     * floats, each falling back to 1 when absent or unparseable
     * (upstream {@code toNumeric(token, 1.0f)}, conversion.hpp:77-85
     * @ f4bec41). The name token keeps its case: upstream compares
     * it exactly against {@code "left"}/{@code "right"}/..., and an
     * unrecognized casing resolves silent in {@link #resolveNpcSound}
     * where upstream would throw.
     */
    public static SoundGenKey parseSoundGenKey(String text) {
        if (text == null || text.length() <= 10
                || !text.regionMatches(true, 0, "soundgen: ", 0, 10)) {
            return SoundGenKey.SILENT;
        }
        String rest = text.substring(10).trim();
        if (rest.isEmpty()) {
            return SoundGenKey.SILENT;
        }
        String[] tokens = rest.split("\\s+");
        float volume = tokens.length >= 2 ? numericOrOne(tokens[1]) : 1.0f;
        float pitch = tokens.length >= 3 ? numericOrOne(tokens[2]) : 1.0f;
        return new SoundGenKey(tokens[0], volume, pitch);
    }

    private static float numericOrOne(String token) {
        try {
            float value = Float.parseFloat(token);
            return Float.isFinite(value) ? value : 1.0f;
        } catch (NumberFormatException e) {
            return 1.0f;
        }
    }

    /**
     * Soundgen keys in (fromExclusive, toInclusive], in file order:
     * the stride dispatch one advancing animation step owes
     * (animation.cpp:1378-1382 @ f4bec41 fires every key the new
     * time has reached), mirroring the window semantics of
     * {@code KfFile.crossedSoundIds}. An empty or reversed window
     * resolves empty, so a non-advancing caller stays silent here
     * and handles any loop-wrap legs explicitly, exactly as the
     * existing {@code sound:} dispatch in the mannequin does.
     * Non-soundgen keys in the window are skipped.
     */
    public static List<SoundGenKey> crossedSoundGenKeys(List<KfFile.TextKey> keys,
                                                        float fromExclusive, float toInclusive) {
        List<SoundGenKey> out = new ArrayList<>();
        if (keys == null || !(toInclusive > fromExclusive)) {
            return out;
        }
        for (KfFile.TextKey key : keys) {
            if (key != null && key.time > fromExclusive && key.time <= toInclusive) {
                SoundGenKey parsed = parseSoundGenKey(key.text);
                if (!parsed.silent()) {
                    out.add(parsed);
                }
            }
        }
        return out;
    }

    /**
     * SOUN id for one NPC (player included) soundgen event
     * (npc.cpp:1184-1241 @ f4bec41), or {@code ""} when upstream
     * plays nothing. {@code name} is the parsed key name
     * ({@code "left"}, {@code "right"}, {@code "swimleft"},
     * {@code "swimright"}, matched exactly); {@code waterSurface}
     * folds upstream's {@code isUnderwater(cell, pos) ||
     * isWalkingOnWater} check (npc.cpp:1194); {@code boots} is the
     * worn boots-slot record or null. For {@code left}/{@code right}:
     * flying is silent; swimming plays the swim ids even off the
     * ground; a water surface plays the water ids; on the ground,
     * a werewolf in run stance with weapon type None is silent (the
     * transformed body uses the {@code WolfRun} loop instead,
     * npc.cpp:1198-1204), a missing or non-armor boots slot plays
     * the bare ids, and armor boots play by the same weight class
     * {@link SkillRules#armorSkill} computes -- any other skill
     * (an unclassifiable armor piece) falls through to silence,
     * upstream's missing else branch (npc.cpp:1212-1220). Airborne
     * off water is silent. {@code swimleft}/{@code swimright} play
     * the swim ids directly; {@code land}, {@code moan},
     * {@code roar} and {@code scream} are silent for NPCs
     * (npc.cpp:1223-1239); unknown names are silent here where
     * upstream throws (npc.cpp:1241).
     */
    public static String resolveNpcSound(String name, boolean flying, boolean swimming,
                                         boolean waterSurface, boolean onGround,
                                         boolean werewolf, boolean stanceRun, boolean weaponTypeNone,
                                         EsmObject boots) {
        if (name == null) {
            return "";
        }
        switch (name) {
            case "left", "right" -> {
                boolean left = name.equals("left");
                if (flying) {
                    return "";
                }
                if (swimming) {
                    return left ? SWIM_LEFT : SWIM_RIGHT;
                }
                if (waterSurface) {
                    return left ? FOOT_WATER_LEFT : FOOT_WATER_RIGHT;
                }
                if (onGround) {
                    if (werewolf && stanceRun && weaponTypeNone) {
                        return "";
                    }
                    return bootsOnGroundSound(left, boots);
                }
                return "";
            }
            case "swimleft" -> {
                return SWIM_LEFT;
            }
            case "swimright" -> {
                return SWIM_RIGHT;
            }
            default -> {
                return "";
            }
        }
    }

    private static String bootsOnGroundSound(boolean left, EsmObject boots) {
        if (boots == null || !"ARMO".equals(boots.rec)) {
            return left ? FOOT_BARE_LEFT : FOOT_BARE_RIGHT;
        }
        return switch (SkillRules.armorSkill(boots)) {
            case SkillRules.SKILL_LIGHT_ARMOR -> left ? FOOT_LIGHT_LEFT : FOOT_LIGHT_RIGHT;
            case SkillRules.SKILL_MEDIUM_ARMOR -> left ? FOOT_MEDIUM_LEFT : FOOT_MEDIUM_RIGHT;
            case SkillRules.SKILL_HEAVY_ARMOR -> left ? FOOT_HEAVY_LEFT : FOOT_HEAVY_RIGHT;
            default -> "";
        };
    }

    /**
     * SOUN id for one creature soundgen stride event: the name maps
     * to a SOUND_GEN type by ground condition
     * ({@link CombatSoundRules#sndgTypeForName}, creature.cpp:710-750
     * @ f4bec41 -- {@code left}/{@code right} become the swim types
     * on a water surface, the foot types on the ground, and nothing
     * while flying or airborne), then the type resolves through the
     * creature/model/fallback SOUND_GEN tiers
     * ({@link CombatSoundRules#resolveSoundGen},
     * creature.cpp:621-676 @ f4bec41). {@code waterSurface} folds
     * upstream's {@code isUnderwater(cell, pos) ||
     * isWalkingOnWater} check (creature.cpp:718, 730). A name with
     * no type resolves {@code ""} here where upstream throws.
     */
    public static String resolveCreatureSound(List<CombatSoundRules.SoundGen> gens, String creatureId,
                                              String modelCreatureId, String name,
                                              boolean flying, boolean waterSurface, boolean onGround,
                                              Random rng) {
        int type = CombatSoundRules.sndgTypeForName(name, flying, waterSurface, onGround);
        return type < 0 ? "" : CombatSoundRules.resolveSoundGen(gens, creatureId, modelCreatureId, type, rng);
    }

    /**
     * NPC landing-from-a-fall sound (character.cpp:2276-2288 @
     * f4bec41): a water surface plays {@code "DefaultLandWater"},
     * on the ground plays {@code "DefaultLand"}, anything else
     * (and every non-NPC actor) is silent. Creatures land through
     * the {@code land} soundgen type instead, which NPCs ignore;
     * that path stays in {@link CombatSoundRules}.
     */
    public static String landingSound(boolean npc, boolean waterSurface, boolean onGround) {
        if (!npc) {
            return "";
        }
        if (waterSurface) {
            return DEFAULT_LAND_WATER;
        }
        return onGround ? DEFAULT_LAND : "";
    }

    /**
     * Positional form of {@link #resolveNpcSound}: the same SOUN id
     * plus the gain/pan/pitch for a source at
     * ({@code actorX}, {@code actorY}, {@code actorZ}) heard by a
     * listener at ({@code listenerX}, {@code listenerY},
     * {@code listenerZ}) facing ({@code listenerFwdX},
     * {@code listenerFwdY}), all in one coordinate frame. Upstream
     * plays {@code left}/{@code right} positional at the actor with
     * the key's volume and pitch as the Foot type
     * (character.cpp:1054-1057 @ f4bec41); the returned gain folds
     * in {@link CombatSoundRules#distanceGain} over the SOUN row's
     * decoded ranges times the key volume clamped to [0, 1], but
     * not the row's decoded volume or the footsteps-volume setting,
     * which playback applies. Pitch rides along unclamped, as
     * upstream passes the key token through. A silent resolve (or a
     * null/silent key) returns an inaudible play carrying the key
     * pitch (1 for a null key); a missing SOUN row still returns
     * the id with gains decoded from the defaults, and playback
     * then no-ops on the lookup either way.
     */
    public static CombatSoundRules.PositionalPlay resolvePositionalNpc(
            SoundGenKey key, boolean flying, boolean swimming, boolean waterSurface, boolean onGround,
            boolean werewolf, boolean stanceRun, boolean weaponTypeNone, EsmObject boots,
            Map<String, EsmSound> sounds,
            double listenerX, double listenerY, double listenerZ,
            double listenerFwdX, double listenerFwdY,
            double actorX, double actorY, double actorZ,
            float defaultMinDistance, float defaultMaxDistance) {
        float pitch = key == null ? 1.0f : key.pitch();
        if (key == null || key.silent()) {
            return new CombatSoundRules.PositionalPlay("", 0f, 0f, pitch);
        }
        String soundId = resolveNpcSound(key.name(), flying, swimming, waterSurface, onGround,
            werewolf, stanceRun, weaponTypeNone, boots);
        if (soundId.isEmpty()) {
            return new CombatSoundRules.PositionalPlay("", 0f, 0f, pitch);
        }
        EsmSound sound = sounds == null ? null : sounds.get(soundId.toLowerCase(Locale.ROOT));
        float minDistance = CombatSoundRules.decodedMinDistance(sound, defaultMinDistance);
        float maxDistance = CombatSoundRules.decodedMaxDistance(sound, defaultMaxDistance, minDistance);
        double dx = actorX - listenerX;
        double dy = actorY - listenerY;
        double dz = actorZ - listenerZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float gain = CombatSoundRules.distanceGain(distance, minDistance, maxDistance)
            * (float) clamp01(key.volume());
        float pan = CombatSoundRules.panFor(listenerX, listenerY, listenerFwdX, listenerFwdY, actorX, actorY);
        return new CombatSoundRules.PositionalPlay(soundId, gain, pan, pitch);
    }

    private static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
