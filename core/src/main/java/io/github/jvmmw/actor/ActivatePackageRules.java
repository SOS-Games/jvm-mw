/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.actor;

/**
 * Front AiActivate decisions (mwmechanics/aiactivate.cpp:23-51 @ f4bec41).
 * The actor walks to the target object and activates it in range. The
 * package ends only when the target is gone: missing, disabled, or a
 * stack count of zero ends it. Activating does not end it; upstream
 * returns false after objectActivated (aiactivate.cpp:44-50), so the
 * package stays in front and activates again whenever the actor is in
 * range. In range means the 3D distance fits the max activation
 * distance (aiactivate.cpp:44; worldimp.cpp:883-891 GMST
 * iMaxActivateDist).
 */
public final class ActivatePackageRules {

    public enum Decision {
        /** Drop the front package (upstream execute returns true). */
        END_PACKAGE,
        /** In range of a live target: face it and activate. */
        ACTIVATE,
        /** Target lives but is out of range: walk toward it. */
        APPROACH
    }

    private ActivatePackageRules() {
    }

    /**
     * True when the package completes (aiactivate.cpp:33-34): no target,
     * a disabled target, or {@code !target.getCellRef().getCount()}.
     */
    public static boolean endsPackage(boolean found, boolean enabled, int count) {
        return !found || !enabled || count == 0;
    }

    /**
     * True when the 3D target offset fits the max activation distance
     * (aiactivate.cpp:44: distance &gt;= targetDir.length()). Squared, so
     * exactly maxDist away counts as in range.
     */
    public static boolean inRange(float dx, float dy, float dz, float maxDist) {
        return dx * dx + dy * dy + dz * dz <= maxDist * maxDist;
    }

    /** End beats activate beats approach, in upstream order. */
    public static Decision decide(boolean found, boolean enabled, int count,
        float dx, float dy, float dz, float maxDist) {
        if (endsPackage(found, enabled, count)) {
            return Decision.END_PACKAGE;
        }
        if (inRange(dx, dy, dz, maxDist)) {
            return Decision.ACTIVATE;
        }
        return Decision.APPROACH;
    }

    /** Headless check pinning the three upstream branches. Throws if any move. */
    public static void checkDecide() {
        if (decide(false, true, 1, 0f, 0f, 0f, 192f) != Decision.END_PACKAGE) {
            throw new IllegalStateException("activate missing ends");
        }
        if (decide(true, false, 1, 0f, 0f, 0f, 192f) != Decision.END_PACKAGE) {
            throw new IllegalStateException("activate disabled ends");
        }
        if (decide(true, true, 0, 0f, 0f, 0f, 192f) != Decision.END_PACKAGE) {
            throw new IllegalStateException("activate count0 ends");
        }
        if (decide(true, true, 1, 192f, 0f, 0f, 192f) != Decision.ACTIVATE) {
            throw new IllegalStateException("activate exact range");
        }
        if (decide(true, true, 1, 193f, 0f, 0f, 192f) != Decision.APPROACH) {
            throw new IllegalStateException("activate approach");
        }
        // 3D length, not ground distance: (100,100,100) is ~173.2 long.
        if (decide(true, true, 1, 100f, 100f, 100f, 174f) != Decision.ACTIVATE) {
            throw new IllegalStateException("activate 3d in range");
        }
        if (decide(true, true, 1, 100f, 100f, 100f, 173f) != Decision.APPROACH) {
            throw new IllegalStateException("activate 3d approach");
        }
    }
}
