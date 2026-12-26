package io.github.jvmmw.render;

import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmPartRef;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Wear-break dressing refresh, knockout loop gate, and forced flee
 * entry in {@code NpcMannequin}: broken armor frees only the part
 * types no remaining worn piece covers (combat.cpp:441-442,
 * globalcontroller.lua:29-32 @ f4bec41 unequip at zero); the
 * knockout pose loops only while fatigue stays at zero
 * (character.cpp:392,425-426 @ f4bec41); forced flee needs an
 * unfightable player-side target with a hit attempt exchanged
 * (aicombat.cpp:199-201 @ f4bec41).
 */
class NpcMannequinBreakRefreshTest {

    private static EsmObject piece(int... parts) {
        EsmObject obj = new EsmObject();
        obj.id = "test piece";
        obj.rec = "ARMO";
        for (int part : parts) {
            EsmPartRef ref = new EsmPartRef();
            ref.part = part;
            obj.parts.add(ref);
        }
        return obj;
    }

    @Test
    void brokenPieceFreesUncoveredPartsInRecordOrder() {
        EsmObject cuirass = piece(NpcMannequin.PRT_CUIRASS, NpcMannequin.PRT_NECK,
            NpcMannequin.PRT_CUIRASS);
        assertEquals(List.of(NpcMannequin.PRT_CUIRASS, NpcMannequin.PRT_NECK),
            NpcMannequin.skinPartsToRestore(cuirass, Set.of(), Set.of()));
    }

    @Test
    void coveredOrAlreadySkinnedPartsStayCovered() {
        EsmObject cuirass = piece(NpcMannequin.PRT_CUIRASS, NpcMannequin.PRT_NECK,
            NpcMannequin.PRT_GROIN);
        // Robe still covers the groin; neck skin already shows.
        assertEquals(List.of(NpcMannequin.PRT_CUIRASS),
            NpcMannequin.skinPartsToRestore(cuirass,
                Set.of(NpcMannequin.PRT_GROIN), Set.of(NpcMannequin.PRT_NECK)));
        assertEquals(List.of(),
            NpcMannequin.skinPartsToRestore(cuirass,
                Set.of(NpcMannequin.PRT_CUIRASS, NpcMannequin.PRT_NECK, NpcMannequin.PRT_GROIN),
                Set.of()));
    }

    @Test
    void nullAndEmptyPiecesRestoreNothing() {
        assertEquals(List.of(), NpcMannequin.skinPartsToRestore(null, Set.of(), Set.of()));
        assertEquals(List.of(), NpcMannequin.skinPartsToRestore(piece(), Set.of(), Set.of()));
        assertEquals(List.of(),
            NpcMannequin.skinPartsToRestore(piece(-1), Set.of(), Set.of()));
    }

    @Test
    void knockoutPoseLoopsOnlyWhileFatigueIsZero() {
        // character.cpp:392,425-426 @ f4bec41, clamped-pool translation.
        assertTrue(NpcMannequin.shouldRestartKnockoutPose(true, 0f, 150f));
        assertTrue(NpcMannequin.shouldRestartKnockoutPose(true, -5f, 150f));
        assertTrue(NpcMannequin.shouldRestartKnockoutPose(true, 10f, 0f));
        // Fatigue recovered: the pose ends like a damage knockdown.
        assertFalse(NpcMannequin.shouldRestartKnockoutPose(true, 0.5f, 150f));
        // Pose still playing: no restart mid-clip.
        assertFalse(NpcMannequin.shouldRestartKnockoutPose(false, 0f, 150f));
        assertFalse(NpcMannequin.shouldRestartKnockoutPose(false, 0.5f, 150f));
    }

    @Test
    void forcedFleeNeedsUnfightablePlayerTargetWithExchange() {
        // aicombat.cpp:199-201 @ f4bec41: either direction counts.
        assertTrue(NpcMannequin.forcedFleeEntry(false, true, false));
        assertTrue(NpcMannequin.forcedFleeEntry(false, false, true));
        assertTrue(NpcMannequin.forcedFleeEntry(false, true, true));
        // No hit attempt exchanged: combat ends upstream instead.
        assertFalse(NpcMannequin.forcedFleeEntry(false, false, false));
        // Can fight: the rating decision governs, never forced.
        assertFalse(NpcMannequin.forcedFleeEntry(true, true, true));
        assertFalse(NpcMannequin.forcedFleeEntry(true, false, false));
    }
}
