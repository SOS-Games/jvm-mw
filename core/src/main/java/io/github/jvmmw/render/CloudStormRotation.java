package io.github.jvmmw.render;

import java.util.Locale;

/**
 * Per-layer cloud-mesh storm rotation, pure and headless (no GL).
 * <p>
 * Upstream (apps/openmw/mwrender/sky.cpp:560-569 @ f4bec41): each
 * cloud mesh gets its own attitude, the quaternion rotating
 * {@code Weather::defaultDirection()} (0,1,0)
 * (apps/openmw/mwworld/weather.cpp:139-143 @ f4bec41) onto that
 * layer's storm direction. The storm direction
 * (weather.cpp:48-61,1338,1348-1349 @ f4bec41) is the default for
 * every weather except Ashstorm and Blight, whose particle effects
 * (meshes/ashcloud.nif, meshes/blightcloud.nif;
 * files/settings-default.cfg:1144 @ f4bec41) blow away from Red
 * Mountain: normalize(player - (25000,70000,0)) in the ground plane.
 * Rain and Thunderstorm therefore keep the identity rotation
 * upstream, exactly as {@link WeatherParticles#stormDirection}
 * already does for the particle node (sky.cpp:536-544 @ f4bec41,
 * a separate rotation from the clouds, sky.hpp:164-167).
 * <p>
 * Drift is NOT part of this rotation upstream: both layers scroll
 * one shared UV timer (sky.cpp:548-558 @ f4bec41), kept here as
 * {@code CloudBlend.timerForHour}. {@link #compose} exists for
 * callers that add rotational drift on top of the storm angle;
 * the current wiring passes none.
 * <p>
 * DIFFERS (sky.cpp:786 @ f4bec41): on the frame the next layer's
 * texture changes, upstream overwrites the next storm direction
 * with the current one, then resyncs it on the next
 * {@code setWeather}. Not replicated: the Java layers are computed
 * from their own weather rows every frame, so there is no
 * transient frame to reproduce.
 * <p>
 * Angles are TES3 rotations about +Z: the angle from (0,1) to the
 * storm direction, wrapped to (-PI, PI]. The GL dome root already
 * carries the builder's Z-up to Y-up rotate (Rx -90,
 * NifSceneBuilder), so SkyClouds applies the same angle about GL
 * +Y, which is that conjugation.
 */
public final class CloudStormRotation {
    /** Red Mountain position (weather.cpp:56 @ f4bec41). */
    public static final float RED_MOUNTAIN_X = 25000f;
    public static final float RED_MOUNTAIN_Y = 70000f;

    private CloudStormRotation() {
    }

    /** Per-layer storm angles in radians (TES3 about +Z, wrapped). */
    public static final class Result {
        /** Layer one (current weather) rotation from the default direction. */
        public final float currentAngle;
        /** Layer two (next weather) rotation from the default direction. */
        public final float nextAngle;

        Result(float currentAngle, float nextAngle) {
            this.currentAngle = currentAngle;
            this.nextAngle = nextAngle;
        }
    }

    /** True for the ashcloud/blightcloud particle effects (weather.cpp:51-52 @ f4bec41). */
    public static boolean isAshOrBlightEffect(String particleEffect) {
        if (particleEffect == null || particleEffect.isEmpty()) {
            return false;
        }
        String name = particleEffect.toLowerCase(Locale.ROOT);
        return name.contains("ashcloud") || name.contains("blightcloud");
    }

    /**
     * Storm direction in TES ground axes (x, y) written to {@code out}
     * (length at least 2): away from Red Mountain for ash/blight,
     * the default (0,1) otherwise, and also for a non-finite player
     * position or a player standing on Red Mountain, where the
     * upstream normalize has no direction to give.
     */
    public static float[] stormDirection(String particleEffect, float playerX, float playerY, float[] out) {
        float[] dst = out != null && out.length >= 2 ? out : new float[2];
        if (isAshOrBlightEffect(particleEffect) && Float.isFinite(playerX) && Float.isFinite(playerY)) {
            float dx = playerX - RED_MOUNTAIN_X;
            float dy = playerY - RED_MOUNTAIN_Y;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len > 1e-6f) {
                dst[0] = dx / len;
                dst[1] = dy / len;
                return dst;
            }
        }
        dst[0] = 0f;
        dst[1] = 1f;
        return dst;
    }

    /**
     * Signed angle from the default direction (0,1) to {@code (dirX,dirY)}
     * in the TES ground plane: atan2(-x, y) on the normalized
     * direction, so (1,0) reads -PI/2 and (0,-1) reads +PI. A zero or
     * non-finite direction reads 0 (identity, as the default does).
     */
    public static float angleFromDefault(float dirX, float dirY) {
        if (!Float.isFinite(dirX) || !Float.isFinite(dirY)) {
            return 0f;
        }
        float len = (float) Math.sqrt(dirX * dirX + dirY * dirY);
        if (len < 1e-6f) {
            return 0f;
        }
        float angle = (float) Math.atan2(-dirX / len, dirY / len);
        return wrapRadians(angle);
    }

    /** Wraps an angle to (-PI, PI]; non-finite reads as 0. */
    public static float wrapRadians(float angle) {
        if (!Float.isFinite(angle)) {
            return 0f;
        }
        float twoPi = 2f * (float) Math.PI;
        float wrapped = angle % twoPi;
        if (wrapped <= -(float) Math.PI) {
            wrapped += twoPi;
        } else if (wrapped > (float) Math.PI) {
            wrapped -= twoPi;
        }
        return wrapped;
    }

    /**
     * Storm angle plus rotational drift, wrapped. Non-finite inputs
     * read as 0, so with no drift this is the plain storm angle and
     * with no storm it is the drift alone.
     */
    public static float compose(float stormAngleRad, float driftRad) {
        float storm = Float.isFinite(stormAngleRad) ? stormAngleRad : 0f;
        float drift = Float.isFinite(driftRad) ? driftRad : 0f;
        return wrapRadians(storm + drift);
    }

    /**
     * Per-layer angles for one frame (weather.cpp:1348-1349 and
     * sky.cpp:562-568 @ f4bec41): layer one from the current
     * weather's particle effect, layer two from the next weather's,
     * each against the same player position. Both angles are always
     * computed; the caller applies layer two only while it draws.
     */
    public static Result compute(String currentEffect, String nextEffect,
                                 float playerX, float playerY) {
        float[] cur = stormDirection(currentEffect, playerX, playerY, new float[2]);
        float[] nxt = stormDirection(nextEffect, playerX, playerY, new float[2]);
        return new Result(angleFromDefault(cur[0], cur[1]), angleFromDefault(nxt[0], nxt[1]));
    }
}
