package io.github.jvmmw.render;

/**
 * Pure alternate-frame cadence for the water reflection (fps-improvement
 * lever 2, second option), so the render/skip decision is testable
 * headless. {@code ForwardRenderer.render} is the only caller site
 * (integrator seam): on a frame the rules skip, the previous
 * {@code reflectTarget} contents stay bound for the water shader,
 * which samples {@code u_reflectionMap} every frame the water plane
 * draws. The main view re-syncs its cull frustum itself
 * (ForwardRenderer {@code syncFrustum} before the main collect), so a
 * skipped mirror pass cannot stale main-view culling; the mirror
 * pass's own frustum refreshes only matter while it runs.
 *
 * <p>Gate off (default) the answer is always render, byte-identical
 * to the pre-lever every-frame mirror. Gate on, the mirror renders on
 * even frames and the odd frame reuses the previous target, unless a
 * forced-refresh condition holds: no valid (ever-rendered, or
 * gap-invalidated) reflection yet, a target size change this frame
 * (window resize or the {@code reflectionQuarter} divisor toggle,
 * via {@link ReflectionSizeRules}), or a water-state change (the
 * reflection was not wanted last frame, or the scene root changed).
 * Those force a render on any parity, so a stale or wrong-size or
 * wrong-cell map is never sampled.
 *
 * <p>No parity claim: upstream OpenMW renders its reflection every
 * frame the water is visible — {@code Reflection} is an RTT scene
 * node added to the parent ({@code apps/openmw/mwrender/water.cpp:
 * 316-352, 530-535 @ f4bec41}) whose mask is toggled per visible
 * frame ({@code water.cpp:809-816 @ f4bec41}); there is no upstream
 * alternate-frame cadence. This lever is a perf option only; no fps
 * claim, and the GL shot protocol in docs/fps-improvement.md is
 * still owed before enabling by default.
 */
public final class ReflectionCadenceRules {

    private ReflectionCadenceRules() {
    }

    /**
     * True when this frame must render the mirror (caller already
     * knows the reflection is wanted this frame: water present, plane
     * in frustum, eye above it, surface not known-hidden).
     *
     * @param alternateFrame  {@code DebugVars.reflectionAlternateFrame}
     * @param frame           renderer frame counter (even renders when gated)
     * @param hasValidReflection  a previous render's target is still usable
     * @param sizeChanged     {@code ensureReflectSize} resized the target now
     * @param waterStateChanged  reflection unwanted last frame, or root changed
     */
    public static boolean shouldRender(boolean alternateFrame, long frame,
            boolean hasValidReflection, boolean sizeChanged, boolean waterStateChanged) {
        if (!alternateFrame) {
            return true;
        }
        if (!hasValidReflection || sizeChanged || waterStateChanged) {
            return true;
        }
        return (frame & 1L) == 0L;
    }
}
