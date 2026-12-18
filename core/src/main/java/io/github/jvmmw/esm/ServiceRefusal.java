package io.github.jvmmw.esm;

import java.util.List;

/**
 * Thin adapter over the live service-refusal scan (wire_batch_plan
 * C-2). The single authority is DialogueManager.checkServiceRefused,
 * wired in JvmMwApp: it runs the inverted-disposition
 * DialogueFilter list and performs the speak side effects (response
 * text, defines fix, result script). This class only finds the
 * first refusing INFO for pure callers, carrying the service choice
 * into that same list call; it owns no scan and no ServiceType of
 * its own (the single enum is DialogueManager.ServiceType).
 */
public final class ServiceRefusal {
    /**
     * GMST name whose value titles a refusal response. The value
     * itself is resolved by the integrator GMST store; speaking the
     * INFO stays with DialogueManager (see class note).
     */
    // OpenMW mwdialogue/dialoguemanagerimp.cpp:615 @ f4bec41 (GMST sServiceRefusal)
    public static final String REFUSAL_TITLE_KEY = "sServiceRefusal";

    private static final DialogueFilter.Conditions EMPTY_CONDITIONS = new DialogueFilter.Conditions() {
    };

    private ServiceRefusal() {
    }

    /**
     * One refusal outcome: the first matching INFO, or null info
     * when the service is not refused.
     */
    // OpenMW mwdialogue/dialoguemanagerimp.cpp:595-623 @ f4bec41
    public record Refusal(EsmDialInfo info) {
        public boolean refused() {
            return info != null;
        }

        public String titleKey() {
            return REFUSAL_TITLE_KEY;
        }
    }

    /**
     * First INFO in the "Service Refusal" dialogue that refuses
     * {@code service}: the DialogueFilter list with the service as
     * its choice and inverted disposition, first match wins. A
     * null service reads as Any and a null dialogue refuses
     * nothing, mirroring DialogueManager.checkServiceRefused.
     */
    // OpenMW mwdialogue/dialoguemanagerimp.cpp:595-606 @ f4bec41 (choice ctor, list invert, first info)
    // OpenMW mwdialogue/filter.cpp:714-719 @ f4bec41 (choice ctor arg)
    // OpenMW mwdialogue/filter.cpp:737-780 @ f4bec41 (list, invertDisposition=true)
    public static Refusal refusalFor(EsmDial dialogue, DialogueFilter.Conditions conditions,
                                     boolean talkedTo, DialogueManager.ServiceType service) {
        if (dialogue == null) {
            return new Refusal(null);
        }
        int choice = service == null ? DialogueManager.ServiceType.ANY.code : service.code;
        DialogueFilter.Conditions live = conditions == null ? EMPTY_CONDITIONS : conditions;
        List<DialogueFilter.Response> infos =
            new DialogueFilter(live, choice, talkedTo).list(dialogue, false, false, true);
        return new Refusal(infos.isEmpty() ? null : infos.get(0).info());
    }

    /**
     * Any-then-specific gate: the Any refusal is consulted first
     * and the specific service only when Any passes, in dialogue
     * window branch order.
     */
    // OpenMW mwgui/dialogue.cpp:443-465 @ f4bec41 (checkServiceRefused Any, then specific)
    public static Refusal refusalAnyThenSpecific(EsmDial dialogue, DialogueFilter.Conditions conditions,
                                                 boolean talkedTo, DialogueManager.ServiceType specific) {
        Refusal any = refusalFor(dialogue, conditions, talkedTo, DialogueManager.ServiceType.ANY);
        if (any.refused()) {
            return any;
        }
        return refusalFor(dialogue, conditions, talkedTo, specific);
    }
}
