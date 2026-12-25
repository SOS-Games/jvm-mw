package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Potion drinking through instances: timed and instant lines, the
 * per-drink magnitude roll, stackable groups, and the records
 * that resolve to nothing.
 */
class PotionInstancesTest {
    private static EsmMagicEffect mgef(int index, int flags) {
        EsmMagicEffect mgef = new EsmMagicEffect();
        mgef.index = index;
        mgef.id = "E" + index;
        mgef.flags = flags;
        return mgef;
    }

    private static EsmMagicEffect[] byIndex(EsmMagicEffect... rows) {
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        for (EsmMagicEffect row : rows) {
            byIndex[row.index] = row;
        }
        return byIndex;
    }

    private static EsmEffect line(int effectId, int range, int duration, int magnMin, int magnMax) {
        return new EsmEffect(effectId, -1, -1, range, 0, duration, magnMin, magnMax);
    }

    private static EsmObject potion(String id, EsmEffect... lines) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "ALCH";
        for (EsmEffect line : lines) {
            obj.effects.add(line);
        }
        return obj;
    }

    private static MagicRules.Caster caster() {
        return new MagicRules.Caster(40, 40, 1.0, 100);
    }

    private static MagicRules.Target selfTarget() {
        return new MagicRules.Target(40, 40, 1.0, 100, true);
    }

    /** A Random with a fixed span roll; resistance rolls read 100, which beats every defense here. */
    private static Random spanRoll(int offset) {
        return new Random() {
            @Override
            public int nextInt(int bound) {
                return Math.min(offset, bound - 1);
            }

            @Override
            public float nextFloat() {
                return 1f;
            }
        };
    }

    // spellcasting.cpp:370-383 @ f4bec41: a timed line lands on the
    // drinker with the line's duration, rolled in its span this drink.
    @Test
    void timedEffectLandsRolledInRangeWithLineDuration() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        EsmObject tonic = potion("Tonic A", line(14, 0, 30, 5, 9));
        List<EffectInstance> list = new ArrayList<>();
        int landed = PotionInstances.drink(list, tonic, byIndex, caster(), selfTarget(),
            "player", spanRoll(4));
        assertEquals(1, landed);
        assertEquals(1, list.size());
        EffectInstance inst = list.get(0);
        assertEquals(9f, inst.lastRolled, 0.0001f);
        assertEquals(30f, inst.durationTotal, 0.0001f);
        assertEquals(30f, inst.timeLeft, 0.0001f);
        assertEquals("tonic a", inst.sourceId);
        assertEquals("player", inst.casterRef);
        assertEquals("", inst.itemRef);
        assertTrue(inst.temporary);
        assertTrue(inst.stackable);
        assertFalse(inst.permanent);
        assertFalse(inst.equipment);
        assertFalse(inst.spellStore);
    }

    // The roll is per drink, not a record constant: low and high
    // stub rolls land the span ends, and a seeded stream stays in span.
    @Test
    void magnitudeRollsFreshPerDrink() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        EsmObject tonic = potion("tonic b", line(14, 0, 30, 5, 9));
        List<EffectInstance> low = new ArrayList<>();
        PotionInstances.drink(low, tonic, byIndex, caster(), selfTarget(), "player", spanRoll(0));
        assertEquals(5f, low.get(0).lastRolled, 0.0001f);
        List<EffectInstance> list = new ArrayList<>();
        Random seeded = new Random(1234L) {
            @Override
            public float nextFloat() {
                return 1f;
            }
        };
        for (int i = 0; i < 20; i++) {
            int at = list.size();
            assertEquals(1, PotionInstances.drink(list, tonic, byIndex, caster(), selfTarget(),
                "player", seeded));
            float rolled = list.get(at).lastRolled;
            assertTrue(rolled >= 5f && rolled <= 9f, "rolled " + rolled);
        }
    }

    // spellcasting.cpp:378-380 @ f4bec41: range is ignored for
    // potions, so a target-range line still lands on the drinker.
    @Test
    void targetRangeLineStillLands() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        EsmObject tonic = potion("tonic c", line(14, 2, 10, 5, 5));
        List<EffectInstance> list = new ArrayList<>();
        assertEquals(1, PotionInstances.drink(list, tonic, byIndex, caster(), selfTarget(),
            "player", (Random) null));
        assertEquals(5f, list.get(0).lastRolled, 0.0001f);
        assertEquals(10f, list.get(0).durationTotal, 0.0001f);
    }

    // An applied-once, zero-duration line lands in full once and
    // is gone, exactly like a directly cast one.
    @Test
    void instantEffectAppliesOnce() {
        EsmMagicEffect[] byIndex = byIndex(mgef(23, MagicRules.FLAG_APPLIED_ONCE));
        EsmObject tonic = potion("tonic d", line(23, 0, 0, 7, 7));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        assertEquals(1, PotionInstances.drink(list, tonic, byIndex, caster(), selfTarget(),
            "player", (Random) null));
        EffectInstances.tick(list, vitals, 0f, true);
        assertEquals(93f, vitals.health, 0.0001f);
        assertTrue(list.isEmpty());
        EffectInstances.tick(list, vitals, 0f, true);
        assertEquals(93f, vitals.health, 0.0001f);
    }

    // spellcasting.cpp:374-375 @ f4bec41 plus activespells.cpp:489
    // @ f4bec41: the potion group is Stackable, so a second drink
    // adds a group beside the first instead of refreshing it.
    @Test
    void secondDrinkStacksSecondGroup() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        EsmObject tonic = potion("tonic e", line(14, 0, 10, 5, 5));
        List<EffectInstance> list = new ArrayList<>();
        assertEquals(1, PotionInstances.drink(list, tonic, byIndex, caster(), selfTarget(),
            "player", (Random) null));
        assertEquals(1, PotionInstances.drink(list, tonic, byIndex, caster(), selfTarget(),
            "player", (Random) null));
        assertEquals(2, list.size());
    }

    // A non-potion record resolves to nothing even if lines were
    // hung on it, and the resolver names just the ALCH kind.
    @Test
    void nonPotionResolvesNothing() {
        EsmObject sword = new EsmObject();
        sword.id = "iron sword";
        sword.rec = "WEAP";
        sword.effects.add(line(14, 0, 10, 5, 5));
        assertFalse(PotionInstances.isPotion(sword));
        assertTrue(PotionInstances.linesFor(sword).isEmpty());
        assertFalse(PotionInstances.isPotion(null));
        assertTrue(PotionInstances.linesFor(null).isEmpty());
        List<EffectInstance> list = new ArrayList<>();
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        assertEquals(0, PotionInstances.drink(list, sword, byIndex, caster(), selfTarget(),
            "player", spanRoll(4)));
        assertTrue(list.isEmpty());
    }

    // An ALCH record with no effect lines lands nothing and
    // reports zero, so the caller can tell no group was created.
    @Test
    void emptyEffectPotionLandsNothing() {
        EsmObject tonic = potion("tonic f");
        assertTrue(PotionInstances.isPotion(tonic));
        assertTrue(PotionInstances.linesFor(tonic).isEmpty());
        List<EffectInstance> list = new ArrayList<>();
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        assertEquals(0, PotionInstances.drink(list, tonic, byIndex, caster(), selfTarget(),
            "player", spanRoll(4)));
        assertTrue(list.isEmpty());
    }

    // linesFor hands back the potion's own lines in file order,
    // range and all, without aliasing surprises for the caller.
    @Test
    void linesForReturnsPotionLinesInOrder() {
        EsmEffect first = line(14, 2, 10, 5, 5);
        EsmEffect second = line(15, 0, 20, 1, 3);
        EsmObject tonic = potion("tonic g", first, second);
        List<EsmEffect> lines = PotionInstances.linesFor(tonic);
        assertEquals(2, lines.size());
        assertEquals(14, lines.get(0).effectId);
        assertEquals(15, lines.get(1).effectId);
        lines.clear();
        assertEquals(2, tonic.effects.size());
        assertEquals(2, PotionInstances.linesFor(tonic).size());
    }

    // The explicit-rolls form: delivery-site rolls land verbatim
    // (span offset 2 over 5..9 reads 7) under the caller's item key.
    @Test
    void explicitRollsLandVerbatim() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        EsmObject tonic = potion("tonic h", line(14, 0, 10, 5, 9));
        List<EffectInstance> list = new ArrayList<>();
        int landed = PotionInstances.drink(list, tonic, byIndex, caster(), selfTarget(),
            "pl42", "tonic h", new int[]{2}, new float[]{100f});
        assertEquals(1, landed);
        assertEquals(7f, list.get(0).lastRolled, 0.0001f);
        assertEquals("pl42", list.get(0).casterRef);
        assertEquals("tonic h", list.get(0).itemRef);
    }
}
