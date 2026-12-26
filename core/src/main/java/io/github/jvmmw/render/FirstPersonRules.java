package io.github.jvmmw.render;

/**
 * Pure first-person pass decisions (no GL): the FP field-of-view clamp
 * and the collect-routing choice, so both are testable headless.
 * {@link ForwardRenderer} draws first-person subtrees depth-cleared
 * into the scene colour target with this FOV, mirroring OpenMW's
 * FBO_FirstPerson (postprocessor.cpp:495-534 @ f4bec41), which shares
 * the scene colour target and is given its own cleared depth. The
 * default follows {@code first person field of view = 60.0}
 * (settings-default.cfg:27 @ f4bec41; renderingmanager.cpp:140,
 * :1078-1079 @ f4bec41), separate from the main camera FOV.
 */
public final class FirstPersonRules {
    /** Default first-person field of view in degrees. */
    public static final float DEFAULT_FOV = 60f;
    /** Smallest accepted field of view in degrees. */
    public static final float MIN_FOV = 10f;
    /** Largest accepted field of view in degrees. */
    public static final float MAX_FOV = 170f;

    private FirstPersonRules() {
    }

    /** FOV clamped to [{@link #MIN_FOV}, {@link #MAX_FOV}]; non-finite takes the default. */
    public static float clampFov(float fov) {
        if (!Float.isFinite(fov)) {
            return DEFAULT_FOV;
        }
        return Math.max(MIN_FOV, Math.min(MAX_FOV, fov));
    }

    /**
     * True when a collect walk routes first-person subtrees into the
     * separate FP list instead of the main pooled list. Reflection
     * collects never separate (the renderer drops FP subtrees there
     * entirely while the pass is on); the inventory preview collect
     * is excluded by the renderer's preview flag, not here.
     */
    public static boolean shouldSeparate(boolean passEnabled, boolean reflection) {
        return passEnabled && !reflection;
    }
}
