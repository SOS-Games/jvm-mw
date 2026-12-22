package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static io.github.jvmmw.actor.PickpocketGate.Outcome.COMBAT_REFUSAL;
import static io.github.jvmmw.actor.PickpocketGate.Outcome.OPEN_KNOCKED_DOWN;
import static io.github.jvmmw.actor.PickpocketGate.Outcome.OPEN_SNEAKING;
import static io.github.jvmmw.actor.PickpocketGate.Outcome.SILENT;
import static io.github.jvmmw.actor.PickpocketGate.Outcome.TALK;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Entry decision table.
 *
 * <p>Anchor @ f4bec41: mwclass/npc.cpp:884-898 (branch order:
 * knocked-down open needs not-in-combat, sneaking open needs
 * not-in-combat, talking needs not-in-combat and not werewolf,
 * combat refuses, else silent). Stack listing lives in
 * PickpocketItemModel and is tested there.
 */
class PickpocketGateTest {

    @Test
    void entryDecisionTable() {
        // npc.cpp:884-898 @ f4bec41, hand table.
        // (knockedDown, sneaking, inCombat, targetWerewolf)
        assertEquals(OPEN_KNOCKED_DOWN, PickpocketGate.decide(true, false, false, false));
        assertEquals(OPEN_KNOCKED_DOWN, PickpocketGate.decide(true, true, false, false));
        assertEquals(OPEN_SNEAKING, PickpocketGate.decide(false, true, false, false));
        // In combat blocks both opens; combat refusal wins over talk.
        assertEquals(COMBAT_REFUSAL, PickpocketGate.decide(true, false, true, false));
        assertEquals(COMBAT_REFUSAL, PickpocketGate.decide(false, true, true, false));
        assertEquals(COMBAT_REFUSAL, PickpocketGate.decide(false, false, true, true));
        assertEquals(TALK, PickpocketGate.decide(false, false, false, false));
        // Werewolf target, no combat: silent failed action.
        assertEquals(SILENT, PickpocketGate.decide(false, false, false, true));
        // A sneaking player still opens on a werewolf victim.
        assertEquals(OPEN_SNEAKING, PickpocketGate.decide(false, true, false, true));
    }
}
