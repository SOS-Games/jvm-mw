package io.github.jvmmw.actor;

import io.github.jvmmw.esm.MagicRules;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure detect-effect map marks (World::listDetectedReferences,
 * mwworld/worldimp.cpp @ f4bec41): which loaded references the
 * player's active DetectAnimal / DetectKey / DetectEnchantment
 * effects mark, fed to the local map like upstream's
 * LocalMapBase::addDetectionMarkers (mwgui/mapwindow.cpp:550-585
 * @ f4bec41), whose per-kind marker glyph is {@link #iconTexture}
 * (mapwindow.cpp:559-570 @ f4bec41). Nothing here reads cells or stores live effects; the
 * caller hands in the detector position, its werewolf state, the
 * live effect list, and one descriptor per active-cell reference.
 *
 * <p>Range comes from the aggregated magnitude of the matching
 * effect (worldimp.cpp:3406-3413 @ f4bec41, read here through the
 * summed {@link MagicEffects} pools, identical for the untargeted
 * detect kinds): zero magnitude marks nothing (:3415-3416), the
 * magnitude is feet converted at ceil(21.33333333) = 22 units per
 * foot (:3428-3433; components/misc/constants.hpp:11 @ f4bec41),
 * and only references strictly inside that range count, on 3D
 * squared distance (:3323-3325). Scope is every active cell
 * (:3422-3425): the caller passes all loaded-cell references and
 * this class applies no cell filter; the detector's own reference
 * is not a cell reference upstream, so the caller excludes it.
 *
 * <p>Per kind (AddDetectedReferenceVisitor::needToAdd,
 * worldimp.cpp:3380-3401 @ f4bec41): Detect_Creature matches
 * Creature-record references, or NPC-record references when the
 * detector is a werewolf NPC, and never dead actors (:3382-3394);
 * Detect_Key matches keys only, where {@code Class::isKey} is
 * false unless the miscellaneous record carries the Key flag
 * (mwworld/class.hpp:306, mwclass/misc.cpp:254-258 @ f4bec41);
 * Detect_Enchantment matches references whose enchantment id is
 * non-empty, the {@code Class::getEnchantment} default being
 * empty (class.cpp:302-305 @ f4bec41; weapon.cpp:249-254 and the
 * armor/clothing/book overrides return the base record's
 * enchantment). For the key and enchantment kinds, actor and
 * container references are also scanned for a matching contained
 * item and marked once at the host position when one matches
 * (:3330-3372); creatures are never scanned for in containers.
 * Disabled or deleted references are skipped for every kind
 * (:3327-3328); contained items carry no live-state check.
 */
public final class DetectMarksRules {

    /** Upstream DetectionType kinds (mwbase/world.hpp:504-509 @ f4bec41). */
    public enum Kind {
        CREATURE,
        KEY,
        ENCHANTMENT
    }

    /** Record-family gate behind the upstream type checks (worldimp.cpp:3332-3391 @ f4bec41). */
    public enum RecordKind {
        CREATURE,
        NPC,
        CONTAINER,
        OTHER
    }

    /** One contained item of an actor/container host, by its two match flags. */
    public record ItemDesc(boolean key, boolean enchanted) {
    }

    /**
     * One active-cell reference as the visitor sees it: world
     * position, live-state flags, record family, the creature-kind
     * dead gate, the direct key/enchantment flags, and (for actor
     * and container hosts) the contained items. The caller resolves
     * contents the way upstream does: the live container store, or
     * the base inventory for an unresolved container, skipping
     * zero-count entries (worldimp.cpp:3336-3358 @ f4bec41).
     */
    public record RefDesc(float x, float y, float z, boolean enabled, boolean deleted,
                          RecordKind recordKind, boolean dead, boolean key, boolean enchanted,
                          List<ItemDesc> contents) {
        public RefDesc {
            if (recordKind == null) {
                recordKind = RecordKind.OTHER;
            }
            if (contents == null) {
                contents = List.of();
            }
        }

        /** Upstream {@code Class::isActor}: NPC or Creature records (worldimp.cpp:3333 @ f4bec41). */
        public boolean isActor() {
            return recordKind == RecordKind.CREATURE || recordKind == RecordKind.NPC;
        }

        /** Upstream container-record check (worldimp.cpp:3332 @ f4bec41). */
        public boolean isContainer() {
            return recordKind == RecordKind.CONTAINER;
        }
    }

    /** One matched reference: world position plus the detect kind that matched it. */
    public record Mark(float worldX, float worldY, float worldZ, Kind kind) {
        /** Upstream marker glyph for this mark's kind; see {@link #iconTexture(Kind)}. */
        public String iconTexture() {
            return DetectMarksRules.iconTexture(kind);
        }
    }

    // ceil of components/misc/constants.hpp:11 (21.33333333) @ f4bec41,
    // per World::feetToGameUnits (worldimp.cpp:3428-3433 @ f4bec41).
    public static final float UNITS_PER_FOOT = 22f;

    // MapWindow refresh order (mapwindow.cpp:733-735 @ f4bec41).
    private static final Kind[] MARK_ORDER = {Kind.CREATURE, Kind.KEY, Kind.ENCHANTMENT};

    private DetectMarksRules() {
    }

    /** Effect id behind a detect kind ({@code MagicRules} detect constants); -1 for a null kind. */
    public static int effectIdFor(Kind kind) {
        if (kind == null) {
            return -1;
        }
        return switch (kind) {
            case CREATURE -> MagicRules.EFFECT_DETECT_ANIMAL;
            case KEY -> MagicRules.EFFECT_DETECT_KEY;
            case ENCHANTMENT -> MagicRules.EFFECT_DETECT_ENCHANTMENT;
        };
    }

    /** Detect kind behind an effect id, or null when the effect detects nothing. */
    public static Kind kindForEffect(int effectId) {
        if (effectId == MagicRules.EFFECT_DETECT_ANIMAL) {
            return Kind.CREATURE;
        }
        if (effectId == MagicRules.EFFECT_DETECT_KEY) {
            return Kind.KEY;
        }
        if (effectId == MagicRules.EFFECT_DETECT_ENCHANTMENT) {
            return Kind.ENCHANTMENT;
        }
        return null;
    }

    /** True when the effect id is one of the three detect kinds. */
    public static boolean isDetectEffect(int effectId) {
        return kindForEffect(effectId) != null;
    }

    // Detection marker widget size in pixels: the 8x8 image coord
    // (mapwindow.cpp:577,580 @ f4bec41).
    public static final int MARKER_SIZE = 8;

    /**
     * Upstream local-map marker texture for one detect kind
     * (LocalMapBase::addDetectionMarkers, mapwindow.cpp:558-570
     * @ f4bec41): Detect_Creature plots the animal glyph,
     * Detect_Key the key glyph, and Detect_Enchantment the
     * enchantment glyph, each in its own 8x8 widget
     * (:576-583). A null kind reads the empty texture upstream
     * leaves for unknown types (:558).
     */
    public static String iconTexture(Kind kind) {
        if (kind == null) {
            return "";
        }
        return switch (kind) {
            case CREATURE -> "textures\\detect_animal_icon.dds";
            case KEY -> "textures\\detect_key_icon.dds";
            case ENCHANTMENT -> "textures\\detect_enchantment_icon.dds";
        };
    }

    /**
     * Aggregated magnitude (feet) of one detect kind over the live
     * effects, or 0 when absent (worldimp.cpp:3406-3416 @ f4bec41).
     */
    public static float magnitudeOf(List<EffectInstance> activeEffects, Kind kind) {
        if (kind == null || activeEffects == null || activeEffects.isEmpty()) {
            return 0f;
        }
        return MagicEffects.magnitudeOf(activeEffects, effectIdFor(kind));
    }

    /** Detect magnitude in feet to game units (worldimp.cpp:3428-3433 @ f4bec41). */
    public static float feetToGameUnits(float feet) {
        return feet * UNITS_PER_FOOT;
    }

    /**
     * Direct match for one kind, the needToAdd body
     * (worldimp.cpp:3380-3401 @ f4bec41): no distance or live-state
     * gate, and no contained-item scan.
     */
    public static boolean matches(Kind kind, boolean werewolfDetector, RefDesc ref) {
        if (kind == null || ref == null) {
            return false;
        }
        return switch (kind) {
            case CREATURE -> {
                // Werewolf detectors see NPCs only, others creatures only (:3384-3391).
                if (werewolfDetector) {
                    if (ref.recordKind() != RecordKind.NPC) {
                        yield false;
                    }
                } else if (ref.recordKind() != RecordKind.CREATURE) {
                    yield false;
                }
                yield !ref.dead();
            }
            case KEY -> ref.key();
            case ENCHANTMENT -> ref.enchanted();
        };
    }

    /**
     * Contained-item match for the key/enchantment kinds: actor and
     * container hosts only, never for creatures
     * (worldimp.cpp:3330-3372 @ f4bec41).
     */
    public static boolean containsMatch(Kind kind, RefDesc ref) {
        if (kind == null || ref == null || kind == Kind.CREATURE) {
            return false;
        }
        if (!ref.isActor() && !ref.isContainer()) {
            return false;
        }
        for (ItemDesc item : ref.contents()) {
            if (item == null) {
                continue;
            }
            if (kind == Kind.KEY ? item.key() : item.enchanted()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Every mark for one detector over the supplied references, in
     * upstream order: kinds creature, key, enchantment
     * (mapwindow.cpp:733-735 @ f4bec41), references in list order
     * within a kind, at most one mark per reference per kind.
     * Null lists and null entries mark nothing.
     */
    public static List<Mark> compute(List<EffectInstance> activeEffects, boolean werewolfDetector,
                                     float detectorX, float detectorY, float detectorZ,
                                     List<RefDesc> refs) {
        List<Mark> out = new ArrayList<>();
        if (refs == null || refs.isEmpty()) {
            return out;
        }
        for (Kind kind : MARK_ORDER) {
            float magnitude = magnitudeOf(activeEffects, kind);
            if (magnitude == 0f) {
                continue;
            }
            float range = feetToGameUnits(magnitude);
            float rangeSq = range * range;
            for (RefDesc ref : refs) {
                if (ref == null) {
                    continue;
                }
                float dx = ref.x() - detectorX;
                float dy = ref.y() - detectorY;
                float dz = ref.z() - detectorZ;
                if (dx * dx + dy * dy + dz * dz >= rangeSq) {
                    continue;
                }
                if (!ref.enabled() || ref.deleted()) {
                    continue;
                }
                if (matches(kind, werewolfDetector, ref) || containsMatch(kind, ref)) {
                    out.add(new Mark(ref.x(), ref.y(), ref.z(), kind));
                }
            }
        }
        return out;
    }
}
