package io.github.jvmmw.render;

/**
 * Pure budget/admission rules for fps-improvement lever 3 (hitch
 * smoothing). Today's per-step budgets already exist at the app call
 * sites ({@code JvmMwApp} boot 40 ms / play 3 ms into
 * {@code CellSceneBuilder.step}); this file adds only the missing
 * pre-unit admission decision. Gate {@code jvmmw.debug.hitchSmooth},
 * default off: with the gate off every admission below is true, so
 * the existing post-unit budget checks run unchanged. No clock or
 * GL here; the caller passes measured elapsed/predicted values in.
 * GL upload spreading and the shot-mode measurement protocol in
 * docs/fps-improvement.md stay owed by the integrator slice.
 */
public final class HitchBudgetRules {

    private HitchBudgetRules() {
    }

    /** Boot (loading screen up) step budget; matches {@code JvmMwApp.LOAD_BUDGET_BOOT_NS} today. */
    public static final long BOOT_BUDGET_NS = 40_000_000L;

    /** In-world (walk-load) step budget; matches {@code JvmMwApp.LOAD_BUDGET_PLAY_NS} today. */
    public static final long PLAY_BUDGET_NS = 3_000_000L;

    /** Side budgets hardcoded today, single-sourced here for the integrator. */
    static final long ADOPT_BUDGET_NS = 3_000_000L;
    static final long COLLISION_PUMP_BUDGET_NS = 4_000_000L;
    static final long NAV_DRAIN_BUDGET_NS = 4_000_000L;

    /** Gate on only for an explicit {@code 1} or {@code true} (case-insensitive); absent/other is off. */
    public static boolean parseGate(String raw) {
        return "1".equals(raw) || "true".equalsIgnoreCase(raw);
    }

    /** Step budget for the current phase; gate-independent (today's numbers). */
    static long budgetNs(boolean loadingScreenUp) {
        return loadingScreenUp ? BOOT_BUDGET_NS : PLAY_BUDGET_NS;
    }

    /** Nanoseconds left in this slice, clamped at 0; negative elapsed counts as 0. */
    static long remainingNs(long elapsedNs, long budgetNs) {
        long elapsed = Math.max(0L, elapsedNs);
        return elapsed >= budgetNs ? 0L : budgetNs - elapsed;
    }

    /**
     * Admit one more work unit into this slice. Gate off always admits
     * (today's check-after-unit path). With the gate on, the first unit
     * of a slice always admits ({@code progressMade} false), so a unit
     * costlier than the whole budget still runs once per slice instead
     * of deadlocking the load; later units admit only while they fit.
     * A positive {@code predictedNs} must fit in the remaining budget
     * (exact fit admits); unknown cost ({@code <= 0}) admits only while
     * elapsed is still under budget, mirroring today's {@code >=} stop.
     */
    public static boolean admitUnit(boolean gateOn, boolean progressMade,
            long elapsedNs, long budgetNs, long predictedNs) {
        if (!gateOn || !progressMade) {
            return true;
        }
        if (predictedNs > 0) {
            return predictedNs <= remainingNs(elapsedNs, budgetNs);
        }
        return Math.max(0L, elapsedNs) < budgetNs;
    }
}
