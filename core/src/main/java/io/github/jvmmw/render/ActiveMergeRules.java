package io.github.jvmmw.render;

/**
 * Pure gate/ring/ref predicates for merging active-tile statics
 * (fps-improvement lever 1 first slice: outermost active ring only).
 * No GL, no ESM types, so the gate-off identity and ring bound are
 * headless-testable. The builder passes already-resolved facts in.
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
     * Active-merge eligibility for one placed ref. {@code benignStatRecord}
     * must already mean rec == STAT (doors, containers, activators, actors,
     * and leveled refs stay individual per the lever text);
     * {@code livePose} is the builder's scripted/moving test.
     */
    static boolean eligible(boolean gateOn, boolean interior, boolean farTile,
            int cheb, int activeRadius, boolean benignStatRecord,
            boolean takeableOrBook, boolean livePose) {
        return gateOn && !interior && !farTile && benignStatRecord
            && !takeableOrBook && !livePose
            && activeRadius >= 1 && cheb == activeRadius;
    }
}
