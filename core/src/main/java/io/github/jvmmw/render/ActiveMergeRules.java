package io.github.jvmmw.render;

/**
 * Pure gate/ring/ref predicates for merging active-tile placements
 * (fps-improvement lever 1 first slice: outermost active ring only;
 * BJ W3 extends the record set to benign ACTI). No GL, no ESM types,
 * so the gate-off identity and ring bound are headless-testable.
 * The builder passes already-resolved facts in.
 */
final class ActiveMergeRules {

    private ActiveMergeRules() {
    }

    /** Gate on only for an explicit {@code 1} or {@code true} (case-insensitive); absent/other is off. */
    static boolean parseGate(String raw) {
        return "1".equals(raw) || "true".equalsIgnoreCase(raw);
    }

    /** Chebyshev distance between two grid coords. */
    static int chebyshev(int dx, int dy) {
        return Math.max(Math.abs(dx), Math.abs(dy));
    }

    /**
     * BJ W3 benign-record predicate. STAT keeps the BH arm unchanged
     * (scripted STATs still fall to {@code livePose} in
     * {@link #eligible}). ACTI joins only when script-less (no SCRI on
     * the ref or the record) and not a bed: a scripted activator may
     * move or act, and even a script-less bed is interactive on the
     * standard activation path (sleep/refuse decision), so both stay
     * individual. Every other record (DOOR, CONT, takeables, actors,
     * leveled refs) stays individual. Upstream has no merge concept
     * (activator.cpp activate is NullAction for non-werewolves
     * @ f4bec41); this lever is ours, so the claim is geometry and
     * activation equivalence only, never upstream parity.
     */
    static boolean mergeableRecord(String rec, boolean scripted, boolean bedRecord) {
        if ("STAT".equals(rec)) {
            return true;
        }
        if ("ACTI".equals(rec)) {
            return !scripted && !bedRecord;
        }
        return false;
    }

    /**
     * Active-merge eligibility for one placed ref. {@code benignRecord}
     * must already mean {@link #mergeableRecord} passed;
     * {@code livePose} is the builder's scripted/moving test.
     */
    static boolean eligible(boolean gateOn, boolean interior, boolean farTile,
            int cheb, int activeRadius, boolean benignRecord,
            boolean takeableOrBook, boolean livePose) {
        return gateOn && !interior && !farTile && benignRecord
            && !takeableOrBook && !livePose
            && activeRadius >= 1 && cheb == activeRadius;
    }
}
