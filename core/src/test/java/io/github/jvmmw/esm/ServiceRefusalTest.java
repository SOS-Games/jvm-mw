package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Thin-adapter refusal scan over DialogueFilter: inverted
 * disposition, Function_Choice gating, and the Any-then-specific
 * order. The live authority stays DialogueManager.checkServiceRefused.
 */
class ServiceRefusalTest {
    private static final class Fake implements DialogueFilter.Conditions {
        int derived = 30;

        @Override
        public int derivedDisposition() {
            return derived;
        }
    }

    private static EsmDialInfo info(String id, int disposition) {
        EsmDialInfo info = new EsmDialInfo();
        info.id = id;
        info.disposition = disposition;
        return info;
    }

    private static EsmDialInfo choiceInfo(String id, int choiceValue) {
        // Disposition 0 always passes the inverted test, isolating
        // the Function_Choice (50) gate (filter.cpp:268-270,352-353).
        EsmDialInfo info = info(id, 0);
        EsmDialCondition condition = new EsmDialCondition();
        condition.function = 50;
        condition.comparison = '0';
        condition.value = choiceValue;
        info.conditions.add(condition);
        return info;
    }

    private static EsmDial dial(EsmDialInfo... infos) {
        EsmDial dial = new EsmDial();
        dial.id = "Service Refusal";
        dial.type = EsmDial.TYPE_TOPIC;
        for (EsmDialInfo info : infos) {
            dial.infos.add(info);
        }
        return dial;
    }

    @Test
    void invertedDispositionRefusesBelowRequired() {
        // dialoguemanagerimp.cpp:603 @ f4bec41: list with
        // invertDisposition=true; filter.cpp:226 inverts the test,
        // so derived 30 refuses against required 80, derived 90 passes.
        EsmDialInfo needy = info("refusal_barter", 80);
        EsmDial dial = dial(needy);
        Fake fake = new Fake();

        ServiceRefusal.Refusal hit = ServiceRefusal.refusalFor(dial, fake, false,
            DialogueManager.ServiceType.BARTER);
        assertTrue(hit.refused());
        assertSame(needy, hit.info());
        // GMST sServiceRefusal titles the response (dialoguemanagerimp.cpp:615).
        assertEquals("sServiceRefusal", hit.titleKey());
        assertEquals("sServiceRefusal", ServiceRefusal.REFUSAL_TITLE_KEY);

        fake.derived = 90;
        ServiceRefusal.Refusal miss = ServiceRefusal.refusalFor(dial, fake, false,
            DialogueManager.ServiceType.BARTER);
        assertFalse(miss.refused());
        assertNull(miss.info());
    }

    @Test
    void choiceConditionSelectsSpecificService() {
        // filter.cpp:268-270 @ f4bec41: choice -1 (Any) rejects
        // every Choice condition; otherwise the comparison decides.
        EsmDialInfo barter = choiceInfo("refusal_barter", 1);
        EsmDialInfo enchanting = choiceInfo("refusal_enchanting", 7);
        EsmDial dial = dial(barter, enchanting);
        Fake fake = new Fake();

        assertSame(barter, ServiceRefusal.refusalFor(dial, fake, false,
            DialogueManager.ServiceType.BARTER).info());
        assertSame(enchanting, ServiceRefusal.refusalFor(dial, fake, false,
            DialogueManager.ServiceType.ENCHANTING).info());
        assertFalse(ServiceRefusal.refusalFor(dial, fake, false,
            DialogueManager.ServiceType.ANY).refused());
        // Null service reads as Any, as in DialogueManager (:621).
        assertFalse(ServiceRefusal.refusalFor(dial, fake, false, null).refused());
    }

    @Test
    void anyRefusalShortCircuitsSpecificCheck() {
        // dialogue.cpp:443 @ f4bec41: Any refused, specific never asked.
        // The choice-free INFO refuses under Any (choice -1) and wins
        // over the later Barter-only INFO.
        EsmDialInfo anyInfo = info("refusal_any", 0);
        EsmDialInfo barter = choiceInfo("refusal_barter", 1);
        EsmDial dial = dial(anyInfo, barter);
        ServiceRefusal.Refusal result = ServiceRefusal.refusalAnyThenSpecific(dial, new Fake(), false,
            DialogueManager.ServiceType.BARTER);
        assertTrue(result.refused());
        assertSame(anyInfo, result.info());
    }

    @Test
    void specificRefusalRunsOnlyAfterAnyPasses() {
        // dialogue.cpp:443-446 @ f4bec41: Any (choice -1) rejects the
        // Choice condition and passes, then the specific scan decides.
        EsmDialInfo barter = choiceInfo("refusal_barter", 1);
        EsmDial dial = dial(barter);
        assertSame(barter, ServiceRefusal.refusalAnyThenSpecific(dial, new Fake(), false,
            DialogueManager.ServiceType.BARTER).info());
        assertFalse(ServiceRefusal.refusalAnyThenSpecific(dial, new Fake(), false,
            DialogueManager.ServiceType.ENCHANTING).refused());
    }

    @Test
    void nullDialogueIsNotRefused() {
        // DialogueManager returns false on a missing dialogue (:622-625).
        assertFalse(ServiceRefusal.refusalFor(null, new Fake(), false,
            DialogueManager.ServiceType.BARTER).refused());
        assertFalse(ServiceRefusal.refusalFor(null, null, false, null).refused());
        assertFalse(ServiceRefusal.refusalAnyThenSpecific(null, null, false,
            DialogueManager.ServiceType.BARTER).refused());
    }
}
