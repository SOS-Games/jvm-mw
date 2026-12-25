package io.github.jvmmw.render;

import io.github.jvmmw.actor.EffectInstance;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Beyond-range trap self-cast splash (batch next13 Slice 1, Area A).
 *
 * <p>Upstream @ f4bec41: a beyond-range trap activation self-casts on
 * the trap source at the trap position
 * ({@code actiontrap.cpp:20-27}, trap cleared at {@code :34});
 * self/touch lines inflict from that cast
 * ({@code spellcasting.cpp:436-439}) and area lines deliver via
 * {@code explodeSpell} ({@code spellcasting.cpp:238-239},
 * {@code :95-123}, range filter at {@code :49-51}). Ranges 0 and 1
 * splash; a bolt (range 2) is skipped because caster == target ==
 * trap source gives a zero direction upstream
 * ({@code projectilemanager.cpp:329-333} abort).
 *
 * <p>Headless seam only: real {@link NpcMannequin} and
 * {@link NpcMannequin.NpcActor} objects over plain synthetic
 * spells/effects, no scene/GL nodes (precedent
 * {@code NpcMannequinCombatTest}). The production sink and cell
 * wrapper need Gdx/a loaded cell and stay GL-manual (same sink
 * limitation {@code TrapAimHalfZTest.java:63-65} states); compile
 * failure until the parent {@code trapExplodeAt} wiring lands is
 * expected.
 *
 * <p>Stated limitations (deferred halves): area-0 self/touch lines
 * still drop (no trap-source actor in Java; retained divergence);
 * the inherited player-branch {@code dz} sign convention is avoided
 * by the trap-Y=0 fixture; upstream orb/sound spawns are visual-only
 * and not asserted here.
 */
class TrapExplodeAtTest {
    /** Resist-free kind: no {@code RESIST_FOR} entry (MagicRules.java:302-359). */
    private static final int EFFECT = MagicRules.EFFECT_INVISIBILITY;
    // Attribute tags identify the source line on the landed instance;
    // EffectInstance carries no range/area field.
    private static final int ATTR_RANGE_0 = 0;
    private static final int ATTR_RANGE_1 = 1;
    private static final int ATTR_RANGE_2 = 2;
    private static final int ATTR_RANGE_0_AREA_0 = 3;
    private static final int DURATION = 10;
    private static final int MAGNITUDE = 5;

    private static EsmEffect line(int range, int area, int attributeTag) {
        return new EsmEffect(EFFECT, -1, attributeTag, range, area,
            DURATION, MAGNITUDE, MAGNITUDE);
    }

    private static EsmSpell spell(EsmEffect... lines) {
        EsmSpell spell = new EsmSpell();
        spell.id = "trap_splash_test";
        spell.effects.addAll(List.of(lines));
        return spell;
    }

    private static EsmMagicEffect[] mgefs() {
        EsmMagicEffect row = new EsmMagicEffect();
        row.index = EFFECT;
        row.id = "E" + EFFECT;
        row.flags = 0;
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        byIndex[row.index] = row;
        return byIndex;
    }

    private static NpcMannequin.NpcActor actorAt(NpcMannequin mannequin,
                                                 float tesX, float tesY, float tesZ) {
        NpcMannequin.NpcActor actor =
            new NpcMannequin.NpcActor(null, null, Map.of());
        actor.tesPos[0] = tesX;
        actor.tesPos[1] = tesY;
        actor.tesPos[2] = tesZ;
        mannequin.actors().add(actor);
        return actor;
    }

    private static EffectInstance byAttribute(List<EffectInstance> list, int attributeTag) {
        for (EffectInstance instance : list) {
            if (instance != null && instance.effectId == EFFECT
                && instance.attribute == attributeTag) {
                return instance;
            }
        }
        return null;
    }

    /** Exactly the range-0 and range-1 area lines, live and unscaled. */
    private static void assertSplashPair(List<EffectInstance> list, String what) {
        assertEquals(2, list.size(), what);
        for (int tag : new int[]{ATTR_RANGE_0, ATTR_RANGE_1}) {
            EffectInstance instance = byAttribute(list, tag);
            assertNotNull(instance, what + " attribute " + tag);
            assertEquals(MAGNITUDE, instance.magnMin, what);
            assertEquals(MAGNITUDE, instance.magnMax, what);
            assertEquals((float) MAGNITUDE, instance.lastRolled, 0.0001f, what);
            assertEquals(1f, instance.resistMultiplier, 0.0001f, what);
            assertEquals((float) DURATION, instance.timeLeft, 0.0001f, what);
        }
        assertNull(byAttribute(list, ATTR_RANGE_2), what + " range-2 line");
        assertNull(byAttribute(list, ATTR_RANGE_0_AREA_0), what + " area-0 line");
    }

    @Test
    void fixtureEffectIsResistFreeWithDeterministicMagnitude() {
        assertFalse(MagicRules.hasResistEntry(EFFECT));
        assertEquals(0.0, MagicRules.resistancePercent(EFFECT, 0.0, false,
            40.0, 40.0, 1.0, 100.0, 50.0), 0.0001);
        assertEquals(MAGNITUDE,
            MagicRules.magnitudeFor(line(0, 10, ATTR_RANGE_0), mgefs()[EFFECT], 0));
    }

    @Test
    void selfAndTouchAreaLinesSplashNearActorAndPlayerOnly() {
        NpcMannequin mannequin = new NpcMannequin(null);
        NpcMannequin.NpcActor near = actorAt(mannequin, 100f, 0f, 0f);
        NpcMannequin.NpcActor far = actorAt(mannequin, 10000f, 0f, 0f);
        mannequin.setPlayer(0f, 0f, 0f);

        EsmSpell spell = spell(
            line(0, 10, ATTR_RANGE_0),
            line(1, 10, ATTR_RANGE_1),
            line(2, 10, ATTR_RANGE_2),
            line(0, 0, ATTR_RANGE_0_AREA_0));
        mannequin.trapExplodeAt(0f, 0f, 0f, spell, mgefs(), new MagicRules.Caster());

        assertSplashPair(near.effects, "near actor");
        // A trap has no actor caster to retaliate against, so splash
        // bystanders do not turn hostile (retaliation needs an attacker
        // actor, mechanicsmanagerimp.cpp:1531-1555 @ f4bec41).
        assertFalse(near.hostile);
        assertTrue(far.effects.isEmpty(), "far actor");
        assertFalse(far.hostile);
        assertSplashPair(mannequin.playerEffectsLive(), "player");
    }

    @Test
    void range2OnlySpellYieldsZeroInstancesEverywhere() {
        NpcMannequin mannequin = new NpcMannequin(null);
        NpcMannequin.NpcActor near = actorAt(mannequin, 100f, 0f, 0f);
        NpcMannequin.NpcActor far = actorAt(mannequin, 10000f, 0f, 0f);
        mannequin.setPlayer(0f, 0f, 0f);

        EsmSpell boltOnly = spell(line(2, 10, ATTR_RANGE_2));
        mannequin.trapExplodeAt(0f, 0f, 0f, boltOnly, mgefs(), new MagicRules.Caster());

        assertTrue(near.effects.isEmpty(), "near actor");
        assertFalse(near.hostile);
        assertTrue(far.effects.isEmpty(), "far actor");
        assertFalse(far.hostile);
        assertTrue(mannequin.playerEffectsLive().isEmpty(), "player");
    }
}
