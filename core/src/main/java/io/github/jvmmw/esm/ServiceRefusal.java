package io.github.jvmmw.esm;

import java.util.List;
import java.util.Objects;

/**
 * Thin adapter for service refusal (wire_batch_plan C-2). The single
 * authority scan is {@code DialogueFilter.list(..., invert=true)}
 * (filter.cpp:737-780 @ f4bec41) owned by the dialogue chunk; this class
 * only carries the service choice into that scan and applies the
 * Any-then-specific gate order. No refusal scan lives here.
 */
public final class ServiceRefusal {
    /** Service kinds OpenMW passes as the filter choice. */
    // OpenMW mwbase/dialoguemanager.hpp:81-91 @ f4bec41
    public enum ServiceType {
        ANY(-1), BARTER(1), REPAIR(2), SPELLS(3), TRAINING(4), TRAVEL(5),
        SPELLMAKING(6), ENCHANTING(7);

        public final int value;

        ServiceType(int value) {
            this.value = value;
        }

        /** Matching service for an OpenMW value, or null when none matches. */
        public static ServiceType fromValue(int value) {
            for (ServiceType type : values()) {
                if (type.value == value) {
                    return type;
                }
            }
            return null;
        }
    }

    /**
     * GMST name whose value titles a refusal response. The value itself
     * is resolved by the integrator GMST store (Phase 1); no English
     * text is hardcoded here.
     */
    // OpenMW mwdialogue/dialoguemanagerimp.cpp:615 @ f4bec41 (GMST sServiceRefusal)
    public static final String REFUSAL_TITLE_KEY = "sServiceRefusal";

    /**
     * One refusal outcome: the first matching INFO, or null info when
     * the service is not refused.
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
     * The inverted-disposition scan, bound by the integrator to
     * DialogueFilter (list with invert=true, first match wins). The
     * exact DialogueFilter Java signature is not specified in
     * wire_dialogue.md section 4a (only method names and a Conditions
     * interface), so this adapter defines the seam against that spec
     * text; see the chunk unresolved list.
     */
    @FunctionalInterface
    public interface RefusalFinder {
        /**
         * First INFO in {@code infos} (the "Service Refusal" dial) that
         * passes actor/player/select tests with inverted disposition
         * and choice {@code serviceChoice}, or null when none does.
         */
        // OpenMW mwdialogue/filter.cpp:737-780 @ f4bec41 (list, invertDisposition=true)
        // OpenMW mwdialogue/filter.cpp:714-719 @ f4bec41 (choice ctor arg)
        EsmDialInfo firstRefusal(List<EsmDialInfo> infos, DialogueSelect.Snapshot snapshot,
                                 int serviceChoice);
    }

    private final RefusalFinder finder;

    public ServiceRefusal(RefusalFinder finder) {
        this.finder = Objects.requireNonNull(finder, "finder");
    }

    /**
     * Refusal for one service: delegates the scan to the finder with
     * this service as the filter choice. Speaking the INFO (response
     * text, defines fix, result script) stays with the integrator,
     * mirroring the live-actor side effects OpenMW performs at
     * dialoguemanagerimp.cpp:608-619 @ f4bec41.
     */
    // OpenMW mwdialogue/dialoguemanagerimp.cpp:595-623 @ f4bec41
    public Refusal refusalFor(List<EsmDialInfo> infos, DialogueSelect.Snapshot snapshot,
                              ServiceType service) {
        Objects.requireNonNull(service, "service");
        return new Refusal(finder.firstRefusal(infos, snapshot, service.value));
    }

    /**
     * Any-then-specific gate: the Any refusal is consulted first and
     * the specific service only when Any passes, in dialogue window
     * branch order.
     */
    // OpenMW mwgui/dialogue.cpp:443-465 @ f4bec41 (checkServiceRefused Any, then specific)
    public Refusal refusalAnyThenSpecific(List<EsmDialInfo> infos, DialogueSelect.Snapshot snapshot,
                                          ServiceType specific) {
        Refusal any = refusalFor(infos, snapshot, ServiceType.ANY);
        if (any.refused()) {
            return any;
        }
        return refusalFor(infos, snapshot, specific);
    }
}
