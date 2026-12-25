package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Area splash selection: who explodeSpell queues past the direct victim.
 * Radius area x 22 TES, boundary inclusive, caster and direct target
 * excluded, dead excluded, no falloff or line-of-sight.
 */
class AreaEffectSelectionTest {
    // spellcasting.cpp:95-97 @ f4bec41: radius is area times
    // ceil(UnitsPerFoot)=22 (constants.hpp:11 UnitsPerFoot 21.33333333f).
    @Test
    void radiusUsesCeilUnitsPerFoot() {
        assertEquals(22, AreaEffectSelection.UNITS_PER_FOOT);
        assertEquals(220f, AreaEffectSelection.radiusTes(10), 0.0001f);
        assertEquals(22f, AreaEffectSelection.radiusTes(1), 0.0001f);
        assertEquals(0f, AreaEffectSelection.radiusTes(0), 0.0001f);
        assertEquals(0f, AreaEffectSelection.radiusTes(-3), 0.0001f);
    }

    // actors.cpp:2107 @ f4bec41: length2 <= radius*radius, so exactly
    // on the radius counts, on either a single axis or a diagonal.
    @Test
    void boundaryIsInclusive() {
        float radius = AreaEffectSelection.radiusTes(10);
        assertTrue(AreaEffectSelection.inRange(220f, 0f, 0f, radius));
        assertTrue(AreaEffectSelection.inRange(132f, 176f, 0f, radius)); // 132-176-220 triangle
        assertFalse(AreaEffectSelection.inRange(221f, 0f, 0f, radius));
        assertFalse(AreaEffectSelection.inRange(0f, 0f, 221f, radius));
        assertTrue(AreaEffectSelection.inRange(100f, 100f, 50f, radius));
        assertFalse(AreaEffectSelection.inRange(100f, 200f, 100f, radius));
    }

    @Test
    void insideAffectedOutsideUntouched() {
        float radius = AreaEffectSelection.radiusTes(10);
        assertTrue(AreaEffectSelection.isAffected(50f, 0f, 0f, true, false, false,
            0f, 0f, 0f, radius));
        assertFalse(AreaEffectSelection.isAffected(500f, 0f, 0f, true, false, false,
            0f, 0f, 0f, radius));
    }

    // spellcasting.cpp:115-119 @ f4bec41: the caster never splashes
    // itself, and the direct target is dropped from the splash queue
    // (it already got the line from the direct inflict).
    @Test
    void casterAndDirectVictimExcluded() {
        float radius = AreaEffectSelection.radiusTes(10);
        // Both stand at the center; neither is selected.
        assertFalse(AreaEffectSelection.isAffected(0f, 0f, 0f, true, true, false,
            0f, 0f, 0f, radius));
        assertFalse(AreaEffectSelection.isAffected(0f, 0f, 0f, true, false, true,
            0f, 0f, 0f, radius));
        assertTrue(AreaEffectSelection.isAffected(0f, 0f, 0f, true, false, false,
            0f, 0f, 0f, radius));
    }

    @Test
    void deadExcluded() {
        float radius = AreaEffectSelection.radiusTes(10);
        assertFalse(AreaEffectSelection.isAffected(0f, 0f, 0f, false, false, false,
            0f, 0f, 0f, radius));
    }

    // TES order is (x, y, z-up) for actor and center alike: an offset
    // in TES Y and the same offset in TES Z both measure against the
    // center's own axes, so swapping Y and Z on either side changes
    // the answer and is caught here.
    @Test
    void tesAxisOrderMatters() {
        float radius = AreaEffectSelection.radiusTes(10);
        // Center high above the origin in TES Z.
        assertTrue(AreaEffectSelection.isAffected(0f, 220f, 1000f, true, false, false,
            0f, 0f, 1000f, radius));
        assertTrue(AreaEffectSelection.isAffected(0f, 0f, 1220f, true, false, false,
            0f, 0f, 1000f, radius));
        assertFalse(AreaEffectSelection.isAffected(0f, 1000f, 220f, true, false, false,
            0f, 0f, 1000f, radius));
        assertFalse(AreaEffectSelection.isAffected(0f, 0f, 1000f, true, false, false,
            0f, 220f, 0f, radius + 1f));
    }

    // Bulk selection over a mixed crowd at center origin, area 10
    // (radius 220): caster index 0 and direct index 1 stand at the
    // center and drop out, index 2 is dead, index 3 is out of range,
    // indices 4 and 5 splash in input order.
    @Test
    void affectedIndicesMixedCrowd() {
        float[] positions = {
            0f, 0f, 0f,        // 0 caster
            0f, 0f, 0f,        // 1 direct victim
            10f, 0f, 0f,       // 2 dead
            500f, 0f, 0f,      // 3 outside
            220f, 0f, 0f,      // 4 exactly on the radius
            0f, 100f, 100f,    // 5 inside
        };
        boolean[] alive = {true, true, false, true, true, true};
        assertEquals(List.of(4, 5),
            AreaEffectSelection.affectedIndices(positions, alive, 0, 1, 0f, 0f, 0f, 10));
        // Terrain hit: no direct victim, so index 1 splashes too.
        assertEquals(List.of(1, 4, 5),
            AreaEffectSelection.affectedIndices(positions, alive, 0, -1, 0f, 0f, 0f, 10));
        // Self cast: caster is also the direct target, so only index 0
        // drops out; the bystander at the center (index 1) still splashes
        // (spellcasting.cpp:96-119 @ f4bec41 queues every other actor).
        assertEquals(List.of(1, 4, 5),
            AreaEffectSelection.affectedIndices(positions, alive, 0, 0, 0f, 0f, 0f, 10));
    }

    @Test
    void emptyWorldAndZeroAreaAreSafe() {
        assertTrue(AreaEffectSelection.affectedIndices(null, null, -1, -1, 0f, 0f, 0f, 10).isEmpty());
        assertTrue(AreaEffectSelection.affectedIndices(new float[0], new boolean[0],
            -1, -1, 0f, 0f, 0f, 10).isEmpty());
        // Area-0 lines never splash anyone (spellcasting.cpp:71-81).
        assertTrue(AreaEffectSelection.affectedIndices(new float[]{0f, 0f, 0f},
            new boolean[]{true}, -1, -1, 0f, 0f, 0f, 0).isEmpty());
        assertTrue(AreaEffectSelection.affectedIndices(new float[]{0f, 0f, 0f},
            new boolean[]{true}, -1, -1, 0f, 0f, 0f, -5).isEmpty());
        // A missing alive flag reads as dead, not as a crash.
        assertTrue(AreaEffectSelection.affectedIndices(new float[]{0f, 0f, 0f},
            null, -1, -1, 0f, 0f, 0f, 10).isEmpty());
    }
}
