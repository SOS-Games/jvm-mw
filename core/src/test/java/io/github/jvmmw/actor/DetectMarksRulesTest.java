package io.github.jvmmw.actor;

import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DetectMarksRules: effect-kind mapping, ranges, per-kind matching (worldimp.cpp @ f4bec41), and per-kind glyphs (mapwindow.cpp @ f4bec41). */
class DetectMarksRulesTest {
    private static final DetectMarksRules.Kind CREATURE = DetectMarksRules.Kind.CREATURE;
    private static final DetectMarksRules.Kind KEY = DetectMarksRules.Kind.KEY;
    private static final DetectMarksRules.Kind ENCHANTMENT = DetectMarksRules.Kind.ENCHANTMENT;

    private static EffectInstance effect(int effectId, float magnitude) {
        EffectInstance instance = new EffectInstance();
        instance.effectId = effectId;
        instance.lastRolled = magnitude;
        return instance;
    }

    private static DetectMarksRules.RefDesc ref(float x, float y, float z,
                                                DetectMarksRules.RecordKind kind,
                                                boolean dead, boolean key, boolean enchanted,
                                                List<DetectMarksRules.ItemDesc> contents) {
        return new DetectMarksRules.RefDesc(x, y, z, true, false, kind, dead, key, enchanted, contents);
    }

    private static DetectMarksRules.RefDesc creature(float x, float y, float z, boolean dead) {
        return ref(x, y, z, DetectMarksRules.RecordKind.CREATURE, dead, false, false, List.of());
    }

    private static DetectMarksRules.RefDesc npc(float x, float y, float z, boolean dead,
                                                List<DetectMarksRules.ItemDesc> contents) {
        return ref(x, y, z, DetectMarksRules.RecordKind.NPC, dead, false, false, contents);
    }

    private static DetectMarksRules.ItemDesc item(boolean key, boolean enchanted) {
        return new DetectMarksRules.ItemDesc(key, enchanted);
    }

    @Test
    void detectEffectIdsMapToKindsAndBack() {
        assertEquals(MagicRules.EFFECT_DETECT_ANIMAL, DetectMarksRules.effectIdFor(CREATURE));
        assertEquals(MagicRules.EFFECT_DETECT_KEY, DetectMarksRules.effectIdFor(KEY));
        assertEquals(MagicRules.EFFECT_DETECT_ENCHANTMENT, DetectMarksRules.effectIdFor(ENCHANTMENT));
        assertEquals(CREATURE, DetectMarksRules.kindForEffect(MagicRules.EFFECT_DETECT_ANIMAL));
        assertEquals(KEY, DetectMarksRules.kindForEffect(MagicRules.EFFECT_DETECT_KEY));
        assertEquals(ENCHANTMENT, DetectMarksRules.kindForEffect(MagicRules.EFFECT_DETECT_ENCHANTMENT));
        assertTrue(DetectMarksRules.isDetectEffect(MagicRules.EFFECT_DETECT_KEY));
        assertEquals(-1, DetectMarksRules.effectIdFor(null));
    }

    @Test
    void nonDetectEffectsMatchNothing() {
        assertNull(DetectMarksRules.kindForEffect(MagicRules.EFFECT_LIGHT));
        assertNull(DetectMarksRules.kindForEffect(MagicRules.EFFECT_MARK));
        assertNull(DetectMarksRules.kindForEffect(MagicRules.EFFECT_SHIELD));
        assertNull(DetectMarksRules.kindForEffect(-1));
        assertFalse(DetectMarksRules.isDetectEffect(MagicRules.EFFECT_NIGHT_EYE));
        List<EffectInstance> active = List.of(
            effect(MagicRules.EFFECT_LIGHT, 50f),
            effect(MagicRules.EFFECT_NIGHT_EYE, 50f));
        assertEquals(0f, DetectMarksRules.magnitudeOf(active, CREATURE), 0f);
        assertEquals(0f, DetectMarksRules.magnitudeOf(active, KEY), 0f);
        assertEquals(0f, DetectMarksRules.magnitudeOf(active, ENCHANTMENT), 0f);
        assertTrue(DetectMarksRules.compute(active, false, 0f, 0f, 0f,
            List.of(creature(1f, 1f, 1f, false))).isEmpty());
    }

    @Test
    void magnitudeAggregatesLiveInstancesAndDefaultsToZero() {
        assertEquals(0f, DetectMarksRules.magnitudeOf(null, KEY), 0f);
        assertEquals(0f, DetectMarksRules.magnitudeOf(List.of(), KEY), 0f);
        assertEquals(0f, DetectMarksRules.magnitudeOf(
            List.of(effect(MagicRules.EFFECT_DETECT_ANIMAL, 10f)), KEY), 0f);
        assertEquals(0f, DetectMarksRules.magnitudeOf(
            List.of(effect(MagicRules.EFFECT_DETECT_KEY, 10f)), null), 0f);
        assertEquals(30f, DetectMarksRules.magnitudeOf(List.of(
            effect(MagicRules.EFFECT_DETECT_KEY, 10f),
            effect(MagicRules.EFFECT_DETECT_KEY, 20f)), KEY), 0f);
    }

    @Test
    void feetConvertAtCeiledTwentyTwoUnits() {
        // ceil(21.33333333) per feetToGameUnits (worldimp.cpp:3428-3433).
        assertEquals(22f, DetectMarksRules.UNITS_PER_FOOT, 0f);
        assertEquals(22f, DetectMarksRules.feetToGameUnits(1f), 0f);
        assertEquals(220f, DetectMarksRules.feetToGameUnits(10f), 0f);
        assertEquals(0f, DetectMarksRules.feetToGameUnits(0f), 0f);
    }

    @Test
    void creatureKindMatchesLiveCreaturesOnly() {
        List<EffectInstance> active = List.of(effect(MagicRules.EFFECT_DETECT_ANIMAL, 10f));
        List<DetectMarksRules.Mark> marks = DetectMarksRules.compute(active, false, 0f, 0f, 0f,
            List.of(
                creature(10f, 0f, 0f, false),
                creature(20f, 0f, 0f, true),
                npc(30f, 0f, 0f, false, List.of()),
                ref(40f, 0f, 0f, DetectMarksRules.RecordKind.OTHER, false, true, true, List.of())));
        assertEquals(1, marks.size());
        assertEquals(CREATURE, marks.get(0).kind());
        assertEquals(10f, marks.get(0).worldX(), 0f);
    }

    @Test
    void werewolfDetectorMatchesNpcsOnly() {
        List<EffectInstance> active = List.of(effect(MagicRules.EFFECT_DETECT_ANIMAL, 10f));
        assertTrue(DetectMarksRules.matches(CREATURE, true,
            npc(0f, 0f, 0f, false, List.of())));
        assertFalse(DetectMarksRules.matches(CREATURE, true,
            npc(0f, 0f, 0f, true, List.of())));
        assertFalse(DetectMarksRules.matches(CREATURE, true, creature(0f, 0f, 0f, false)));
        List<DetectMarksRules.Mark> marks = DetectMarksRules.compute(active, true, 0f, 0f, 0f,
            List.of(creature(10f, 0f, 0f, false), npc(20f, 0f, 0f, false, List.of())));
        assertEquals(1, marks.size());
        assertEquals(20f, marks.get(0).worldX(), 0f);
    }

    @Test
    void creatureKindNeverScansContainerContents() {
        assertFalse(DetectMarksRules.containsMatch(CREATURE,
            ref(0f, 0f, 0f, DetectMarksRules.RecordKind.CONTAINER, false, false, false,
                List.of(item(true, true)))));
        List<EffectInstance> active = List.of(effect(MagicRules.EFFECT_DETECT_ANIMAL, 10f));
        assertTrue(DetectMarksRules.compute(active, false, 0f, 0f, 0f,
            List.of(ref(10f, 0f, 0f, DetectMarksRules.RecordKind.CONTAINER, false, false, false,
                List.of(item(true, true))))).isEmpty());
    }

    @Test
    void keyKindMatchesKeysAndHostContents() {
        List<EffectInstance> active = List.of(effect(MagicRules.EFFECT_DETECT_KEY, 10f));
        List<DetectMarksRules.RefDesc> refs = List.of(
            // Loose key.
            ref(10f, 0f, 0f, DetectMarksRules.RecordKind.OTHER, false, true, false, List.of()),
            // Plain loot.
            ref(20f, 0f, 0f, DetectMarksRules.RecordKind.OTHER, false, false, false, List.of()),
            // Enchanted is not a key.
            ref(30f, 0f, 0f, DetectMarksRules.RecordKind.OTHER, false, false, true, List.of()),
            // Dead NPC carrying a key: dead gates the creature kind only.
            npc(40f, 0f, 0f, true, List.of(item(true, false))),
            // Container with two keys marks once, at the host.
            ref(50f, 0f, 0f, DetectMarksRules.RecordKind.CONTAINER, false, false, false,
                List.of(item(false, false), item(true, false), item(true, false))),
            // Non-host (plain item) contents are never scanned.
            ref(60f, 0f, 0f, DetectMarksRules.RecordKind.OTHER, false, false, false,
                List.of(item(true, false))));
        List<DetectMarksRules.Mark> marks = DetectMarksRules.compute(active, false, 0f, 0f, 0f, refs);
        assertEquals(3, marks.size());
        assertEquals(10f, marks.get(0).worldX(), 0f);
        assertEquals(40f, marks.get(1).worldX(), 0f);
        assertEquals(50f, marks.get(2).worldX(), 0f);
        assertTrue(marks.stream().allMatch(m -> m.kind() == KEY));
    }

    @Test
    void enchantmentKindMatchesEnchantedAndHostContents() {
        List<EffectInstance> active = List.of(effect(MagicRules.EFFECT_DETECT_ENCHANTMENT, 10f));
        List<DetectMarksRules.Mark> marks = DetectMarksRules.compute(active, false, 0f, 0f, 0f,
            List.of(
                ref(10f, 0f, 0f, DetectMarksRules.RecordKind.OTHER, false, false, true, List.of()),
                ref(20f, 0f, 0f, DetectMarksRules.RecordKind.OTHER, false, true, false, List.of()),
                creature(30f, 0f, 0f, false),
                npc(40f, 0f, 0f, false, List.of(item(false, true))),
                ref(50f, 0f, 0f, DetectMarksRules.RecordKind.CONTAINER, false, false, false,
                    List.of(item(false, false)))));
        assertEquals(2, marks.size());
        assertEquals(10f, marks.get(0).worldX(), 0f);
        assertEquals(40f, marks.get(1).worldX(), 0f);
        assertTrue(marks.stream().allMatch(m -> m.kind() == ENCHANTMENT));
    }

    @Test
    void rangeBoundaryIsStrictAndThreeDimensional() {
        // 10 feet * 22 = 220 units; exactly at range is out (>=, worldimp.cpp:3323-3325).
        List<EffectInstance> active = List.of(effect(MagicRules.EFFECT_DETECT_ANIMAL, 10f));
        assertEquals(1, DetectMarksRules.compute(active, false, 0f, 0f, 0f,
            List.of(creature(219f, 0f, 0f, false))).size());
        assertTrue(DetectMarksRules.compute(active, false, 0f, 0f, 0f,
            List.of(creature(220f, 0f, 0f, false))).isEmpty());
        assertTrue(DetectMarksRules.compute(active, false, 0f, 0f, 0f,
            List.of(creature(0f, 0f, 220f, false))).isEmpty());
        // 132^2 + 176^2 = 220^2 exactly.
        assertTrue(DetectMarksRules.compute(active, false, 0f, 0f, 0f,
            List.of(creature(132f, 176f, 0f, false))).isEmpty());
        assertEquals(1, DetectMarksRules.compute(active, false, 0f, 0f, 0f,
            List.of(creature(132f, 175f, 0f, false))).size());
    }

    @Test
    void zeroMagnitudeMarksNothing() {
        assertTrue(DetectMarksRules.compute(List.of(), false, 0f, 0f, 0f,
            List.of(creature(0f, 0f, 0f, false))).isEmpty());
        assertTrue(DetectMarksRules.compute(
            List.of(effect(MagicRules.EFFECT_DETECT_ANIMAL, 0f)), false, 0f, 0f, 0f,
            List.of(creature(0f, 0f, 0f, false))).isEmpty());
    }

    @Test
    void disabledAndDeletedRefsAreSkippedForEveryKind() {
        List<EffectInstance> active = List.of(
            effect(MagicRules.EFFECT_DETECT_ANIMAL, 10f),
            effect(MagicRules.EFFECT_DETECT_KEY, 10f),
            effect(MagicRules.EFFECT_DETECT_ENCHANTMENT, 10f));
        DetectMarksRules.RefDesc disabledCreature = new DetectMarksRules.RefDesc(
            10f, 0f, 0f, false, false, DetectMarksRules.RecordKind.CREATURE,
            false, false, false, List.of());
        DetectMarksRules.RefDesc deletedKey = new DetectMarksRules.RefDesc(
            20f, 0f, 0f, true, true, DetectMarksRules.RecordKind.OTHER,
            false, true, false, List.of());
        DetectMarksRules.RefDesc disabledHost = new DetectMarksRules.RefDesc(
            30f, 0f, 0f, false, false, DetectMarksRules.RecordKind.CONTAINER,
            false, false, false, List.of(item(true, true)));
        assertTrue(DetectMarksRules.compute(active, false, 0f, 0f, 0f,
            List.of(disabledCreature, deletedKey, disabledHost)).isEmpty());
    }

    @Test
    void marksGroupByKindInMapWindowOrder() {
        // mapwindow.cpp:733-735: creature, key, enchantment.
        List<EffectInstance> active = List.of(
            effect(MagicRules.EFFECT_DETECT_ENCHANTMENT, 10f),
            effect(MagicRules.EFFECT_DETECT_ANIMAL, 10f),
            effect(MagicRules.EFFECT_DETECT_KEY, 10f));
        List<DetectMarksRules.Mark> marks = DetectMarksRules.compute(active, false, 0f, 0f, 0f,
            List.of(
                ref(10f, 0f, 0f, DetectMarksRules.RecordKind.OTHER, false, false, true, List.of()),
                ref(20f, 0f, 0f, DetectMarksRules.RecordKind.OTHER, false, true, false, List.of()),
                creature(30f, 0f, 0f, false)));
        assertEquals(List.of(CREATURE, KEY, ENCHANTMENT),
            marks.stream().map(DetectMarksRules.Mark::kind).toList());
    }

    @Test
    void nullInputsMatchNothing() {
        assertFalse(DetectMarksRules.matches(null, false, creature(0f, 0f, 0f, false)));
        assertFalse(DetectMarksRules.matches(KEY, false, null));
        assertFalse(DetectMarksRules.containsMatch(KEY, null));
        assertTrue(DetectMarksRules.compute(
            List.of(effect(MagicRules.EFFECT_DETECT_ANIMAL, 10f)), false, 0f, 0f, 0f, null).isEmpty());
        List<DetectMarksRules.RefDesc> refs = new java.util.ArrayList<>();
        refs.add(null);
        refs.add(creature(10f, 0f, 0f, false));
        assertEquals(1, DetectMarksRules.compute(
            List.of(effect(MagicRules.EFFECT_DETECT_ANIMAL, 10f)), false, 0f, 0f, 0f, refs).size());
        // Null contents/record kind normalize in the compact constructor.
        DetectMarksRules.RefDesc bare = new DetectMarksRules.RefDesc(
            0f, 0f, 0f, true, false, null, false, false, false, null);
        assertEquals(DetectMarksRules.RecordKind.OTHER, bare.recordKind());
        assertTrue(bare.contents().isEmpty());
        assertFalse(bare.isActor());
        assertFalse(bare.isContainer());
    }

    @Test
    void perKindGlyphTexturesMatchUpstreamMarkers() {
        // mapwindow.cpp:559-570 @ f4bec41: one texture per kind,
        // drawn in an 8x8 widget (:577,580).
        assertEquals("textures\\detect_animal_icon.dds", DetectMarksRules.iconTexture(CREATURE));
        assertEquals("textures\\detect_key_icon.dds", DetectMarksRules.iconTexture(KEY));
        assertEquals("textures\\detect_enchantment_icon.dds",
            DetectMarksRules.iconTexture(ENCHANTMENT));
        assertEquals(8, DetectMarksRules.MARKER_SIZE);
        // The three glyphs are distinct; no shared diamond.
        String creature = DetectMarksRules.iconTexture(CREATURE);
        String key = DetectMarksRules.iconTexture(KEY);
        String enchantment = DetectMarksRules.iconTexture(ENCHANTMENT);
        assertFalse(creature.equals(key));
        assertFalse(creature.equals(enchantment));
        assertFalse(key.equals(enchantment));
    }

    @Test
    void markGlyphDelegatesAndNullKindReadsEmpty() {
        assertEquals("textures\\detect_animal_icon.dds",
            new DetectMarksRules.Mark(0f, 0f, 0f, CREATURE).iconTexture());
        assertEquals("textures\\detect_key_icon.dds",
            new DetectMarksRules.Mark(0f, 0f, 0f, KEY).iconTexture());
        assertEquals("textures\\detect_enchantment_icon.dds",
            new DetectMarksRules.Mark(0f, 0f, 0f, ENCHANTMENT).iconTexture());
        // Unknown types keep the empty upstream texture (:558).
        assertEquals("", DetectMarksRules.iconTexture(null));
        assertEquals("", new DetectMarksRules.Mark(0f, 0f, 0f, null).iconTexture());
    }
}
