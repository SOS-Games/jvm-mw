package io.github.jvmmw.render;

/**
 * Pure water-reflection target sizing (docs/fps-improvement.md lever 2,
 * quarter-resolution option), so the divisor decision is testable
 * headless. {@link ForwardRenderer#ensureReflectSize} is the only
 * caller site (integrator seam).
 *
 * <p>With {@code DebugVars.reflectionQuarter} off (default) the
 * divisor is 2 and {@link #dimension} reproduces the pre-lever
 * {@code Math.max(1, window / 2)} exactly, odd window sizes included.
 * On, the divisor is 4. The target keeps the window aspect either way,
 * so screen UVs still land on the same place in the map; only the
 * texel count changes. The reflection walk's tiny-mesh cull already
 * reads the live target height, and the lever-5 horizon gate
 * ({@code DebugVars.reflectionHorizon}) keys off the same walk, so
 * neither needs changes when the map shrinks.
 *
 * <p>The alternate-frame option from the same lever lives in
 * {@link ReflectionCadenceRules} (gate {@code reflectionAlternateFrame},
 * off by default): a frame counter plus stale-target validity rules
 * (first frame, resize or divisor toggle, water-state change) on top
 * of the water-hold bookkeeping. Sizing stays here so the two levers
 * compose: a divisor change reports as a size change and forces a
 * fresh mirror that frame.
 */
public final class ReflectionSizeRules {
    /** Window divisor at the default (half resolution). */
    public static final int DEFAULT_DIVISOR = 2;
    /** Window divisor with the quarter-resolution gate on. */
    public static final int QUARTER_DIVISOR = 4;

    private ReflectionSizeRules() {
    }

    /** Window divisor for the reflection target under {@code quarter}. */
    public static int divisor(boolean quarter) {
        return quarter ? QUARTER_DIVISOR : DEFAULT_DIVISOR;
    }

    /**
     * One target dimension for a window dimension: integer-divided by
     * {@link #divisor(boolean)}, floored at 1 so a tiny or empty window
     * still gets a legal target. Fail-open: non-positive input yields 1.
     */
    public static int dimension(int window, boolean quarter) {
        return Math.max(1, window / divisor(quarter));
    }
}
