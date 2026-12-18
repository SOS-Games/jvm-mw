package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ServiceType values, finder delegation, and the Any-then-specific gate. */
class ServiceRefusalTest {
    @Test
    void serviceTypeValuesMirrorDialoguemanagerHpp() {
        // mwbase/dialoguemanager.hpp:83-90 @ f4bec41: Any=-1, Barter=1,
        // Repair=2, Spells=3, Training=4, Travel=5, Spellmaking=6,
        // Enchanting=7 (value 0 is unused).
        assertEquals(-1, ServiceRefusal.ServiceType.ANY.value);
        assertEquals(1, ServiceRefusal.ServiceType.BARTER.value);
        assertEquals(2, ServiceRefusal.ServiceType.REPAIR.value);
        assertEquals(3, ServiceRefusal.ServiceType.SPELLS.value);
        assertEquals(4, ServiceRefusal.ServiceType.TRAINING.value);
        assertEquals(5, ServiceRefusal.ServiceType.TRAVEL.value);
        assertEquals(6, ServiceRefusal.ServiceType.SPELLMAKING.value);
        assertEquals(7, ServiceRefusal.ServiceType.ENCHANTING.value);
        assertSame(ServiceRefusal.ServiceType.SPELLS, ServiceRefusal.ServiceType.fromValue(3));
        assertSame(ServiceRefusal.ServiceType.ANY, ServiceRefusal.ServiceType.fromValue(-1));
        assertNull(ServiceRefusal.ServiceType.fromValue(0));
        assertNull(ServiceRefusal.ServiceType.fromValue(99));
    }

    @Test
    void refusalForDelegatesChoiceAndCarriesTitleKey() {
        EsmDialInfo canned = new EsmDialInfo();
        canned.id = "refusal_enchanting";
        List<Integer> seenChoices = new ArrayList<>();
        ServiceRefusal refusal = new ServiceRefusal((infos, snapshot, choice) -> {
            seenChoices.add(choice);
            // Only the Enchanting choice (7) refuses in this fake scan.
            return choice == 7 ? canned : null;
        });
        DialogueSelect.Snapshot snapshot = new DialogueSelect.Snapshot();

        ServiceRefusal.Refusal hit = refusal.refusalFor(List.of(), snapshot,
            ServiceRefusal.ServiceType.ENCHANTING);
        assertTrue(hit.refused());
        assertSame(canned, hit.info());
        // GMST sServiceRefusal titles the response (dialoguemanagerimp.cpp:615).
        assertEquals("sServiceRefusal", hit.titleKey());
        assertEquals("sServiceRefusal", ServiceRefusal.REFUSAL_TITLE_KEY);

        ServiceRefusal.Refusal miss = refusal.refusalFor(List.of(), snapshot,
            ServiceRefusal.ServiceType.BARTER);
        assertFalse(miss.refused());
        assertNull(miss.info());
        // Choices reached the finder verbatim: 7 then 1.
        assertEquals(List.of(7, 1), seenChoices);
    }

    @Test
    void anyRefusalShortCircuitsSpecificCheck() {
        EsmDialInfo anyInfo = new EsmDialInfo();
        anyInfo.id = "refusal_any";
        List<Integer> seenChoices = new ArrayList<>();
        ServiceRefusal refusal = new ServiceRefusal((infos, snapshot, choice) -> {
            seenChoices.add(choice);
            return choice == -1 ? anyInfo : null;
        });
        ServiceRefusal.Refusal result = refusal.refusalAnyThenSpecific(List.of(),
            new DialogueSelect.Snapshot(), ServiceRefusal.ServiceType.BARTER);
        assertTrue(result.refused());
        assertSame(anyInfo, result.info());
        // dialogue.cpp:443 @ f4bec41: Any refused, specific (1) never asked.
        assertEquals(List.of(-1), seenChoices);
    }

    @Test
    void specificRefusalRunsOnlyAfterAnyPasses() {
        EsmDialInfo barterInfo = new EsmDialInfo();
        barterInfo.id = "refusal_barter";
        List<Integer> seenChoices = new ArrayList<>();
        ServiceRefusal refusal = new ServiceRefusal((infos, snapshot, choice) -> {
            seenChoices.add(choice);
            return choice == 1 ? barterInfo : null;
        });
        ServiceRefusal.Refusal result = refusal.refusalAnyThenSpecific(List.of(),
            new DialogueSelect.Snapshot(), ServiceRefusal.ServiceType.BARTER);
        assertTrue(result.refused());
        assertSame(barterInfo, result.info());
        // dialogue.cpp:443-447 @ f4bec41: Any (-1) passes, then Barter (1).
        assertEquals(List.of(-1, 1), seenChoices);
    }
}
