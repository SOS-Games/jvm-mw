/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

/**
 * Pure wind/stomp/fade math for instanced groundcover (no GL), mirroring
 * the upstream groundcover shaders term for term so the GLSL in
 * {@link GrassInstancedMesh#VERT_INSTANCED} stays hand-checkable headless:
 * wind harmonics (groundcover.vert:62-101 @ f4bec41), stomp modes
 * (groundcover.vert:53-60,77-99 @ f4bec41; groundcover.hpp:24-26 @
 * f4bec41), and the render-distance fade (groundcover.vert:145-148,
 * groundcover.frag:56-57, renderingmanager.cpp:209-213 @ f4bec41).
 *
 * <p>All coordinates are TES cell space (x east, y north, z up): the
 * instanced shader's {@code placed} space is already TES (template verts
 * are raw NIF, instance matrices raw ESM, converted once by the cell
 * root), so no axis swizzle happens here. The player position input is
 * TES too — the GL-to-TES conversion belongs to whoever uploads the
 * uniform (see the uWaterCamTes precedent in ForwardRenderer).
 *
 * <p>Fail-open: a zero wind speed gates the wind term off (see
 * {@link #windGate}), a zero stomp range/distance disables stomping,
 * and a non-positive fade end disables the fade — every default
 * reproduces today's still, unfaded grass.
 */
public final class GrassWindRules {
    /** Gentle stomp reach (vert:82 @ f4bec41). */
    public static final float STOMP_RANGE_GENTLE = 50f;
    /** Gentle stomp push (vert:83 @ f4bec41). */
    public static final float STOMP_DISTANCE_GENTLE = 20f;
    /** Reduced stomp reach (vert:86 @ f4bec41). */
    public static final float STOMP_RANGE_REDUCED = 80f;
    /** Reduced stomp push (vert:87 @ f4bec41). */
    public static final float STOMP_DISTANCE_REDUCED = 40f;
    /** MGE-XE stomp reach (vert:90 @ f4bec41). */
    public static final float STOMP_RANGE_MGE = 150f;
    /** MGE-XE stomp push (vert:91 @ f4bec41). */
    public static final float STOMP_DISTANCE_MGE = 60f;
    /** Fade starts at this fraction of the rendering distance (renderingmanager.cpp:210 @ f4bec41). */
    public static final float FADE_START_RATIO = 0.9f;

    private GrassWindRules() {
    }

    /**
     * Wind on/off gate: 1 when wind is blowing, 0 when it is not.
     * Deliberate deviation from upstream, whose harmonics still sway at
     * windSpeed 0 via the +0.1 base in displace (groundcover.vert:66-69
     * @ f4bec41): JVM-MW ships fail-open, so zero wind is today's look
     * and the integrator can leave the uniform unwired.
     */
    public static float windGate(float windSpeed) {
        return windSpeed > 0f ? 1f : 0f;
    }

    /**
     * Upstream wind term only (groundcover.vert:64-75 @ f4bec41):
     * {@code harmonics * displace} where displace grows with windSpeed
     * and the four harmonics ride world position and simulation time.
     * Ungated — {@link #displacement} applies {@link #windGate}.
     *
     * @return two-element {@code [dx, dy]} in TES ground-plane units
     */
    public static float[] windTerm(float time, float windSpeed, float worldX, float worldY) {
        float v = (float) Math.sqrt(2f * windSpeed * windSpeed + 1f);
        float displace = 2f * windSpeed + 0.1f;
        float hx = harmonic(time, v, worldX);
        float hy = harmonic(time, v, worldY);
        return new float[] {hx * displace, hy * displace};
    }

    private static float harmonic(float time, float v, float w) {
        return (1f - 0.10f * v) * (float) Math.sin(1.0 * time + w / 1100.0)
            + (1f - 0.04f * v) * (float) Math.cos(2.0 * time + w / 750.0)
            + (1f + 0.14f * v) * (float) Math.sin(3.0 * time + w / 500.0)
            + (1f + 0.28f * v) * (float) Math.sin(5.0 * time + w / 200.0);
    }

    /**
     * Upstream stomp term only (groundcover.vert:77-99 @ f4bec41):
     * grass within {@code range} of the player is pushed radially away,
     * strongest at the player's feet, fading to zero at the range edge.
     * No per-instance data feeds this upstream — only the world
     * position and the player position (aOffset/aRotation at
     * groundcover.cpp:251-252 @ f4bec41 carry placement only).
     *
     * @param h template-local height of the vertex (gl_Vertex.z upstream)
     * @return two-element {@code [dx, dy]} in TES ground-plane units
     */
    public static float[] stompTerm(float worldX, float worldY, float worldZ,
            float playerX, float playerY, float playerZ, float h,
            float range, float distance, boolean heightSensitive) {
        if (range <= 0f || distance <= 0f) {
            return new float[] {0f, 0f};
        }
        float dx = worldX - playerX;
        float dy = worldY - playerY;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (!(d > 0f) || d >= range) {
            return new float[] {0f, 0f};
        }
        float push = distance / d - distance / range;
        float sx = push * dx;
        float sy = push * dy;
        if (heightSensitive) {
            // Upstream divides by h raw (vert:97 @ f4bec41); h<=0 is
            // undefined there and already zeroed by displacement's
            // outer factor, so fail open to no push here.
            float f = h <= 0f ? 0f : clamp((worldZ - playerZ) / h, 0f, 1f);
            sx *= f;
            sy *= f;
        }
        return new float[] {sx, sy};
    }

    /**
     * Full upstream displacement (groundcover.vert:101 @ f4bec41):
     * {@code clamp(0.02h, 0, 1) * (harmonics*displace*gated + stomp)},
     * applied to worldPos.xy with h the template-local vertex height.
     *
     * @return two-element {@code [dx, dy]} in TES ground-plane units
     */
    public static float[] displacement(float time, float windSpeed,
            float worldX, float worldY, float worldZ,
            float playerX, float playerY, float playerZ, float h,
            float stompRange, float stompDistance, boolean heightSensitive) {
        float[] wind = windTerm(time, windSpeed, worldX, worldY);
        float[] stomp = stompTerm(worldX, worldY, worldZ,
            playerX, playerY, playerZ, h, stompRange, stompDistance, heightSensitive);
        float gate = windGate(windSpeed);
        float f = clamp(0.02f * h, 0f, 1f);
        return new float[] {
            f * (wind[0] * gate + stomp[0]),
            f * (wind[1] * gate + stomp[1]),
        };
    }

    /**
     * Stomp reach for a settings mode/intensity pair
     * (groundcover.vert:80-92 @ f4bec41; groundcover.hpp:24-26 @
     * f4bec41): mode 0 (off) and any out-of-range value fail open to 0.
     */
    public static float stompRangeFor(int mode, int intensity) {
        if (mode < 1 || mode > 2) {
            return 0f;
        }
        return switch (intensity) {
            case 0 -> STOMP_RANGE_GENTLE;
            case 1 -> STOMP_RANGE_REDUCED;
            case 2 -> STOMP_RANGE_MGE;
            default -> 0f;
        };
    }

    /** Stomp push for a settings mode/intensity pair; see {@link #stompRangeFor}. */
    public static float stompDistanceFor(int mode, int intensity) {
        if (mode < 1 || mode > 2) {
            return 0f;
        }
        return switch (intensity) {
            case 0 -> STOMP_DISTANCE_GENTLE;
            case 1 -> STOMP_DISTANCE_REDUCED;
            case 2 -> STOMP_DISTANCE_MGE;
            default -> 0f;
        };
    }

    /** Mode 2 is height-sensitive (groundcover.vert:56-58 @ f4bec41). */
    public static boolean stompHeightSensitive(int mode) {
        return mode == 2;
    }

    /** Fade start for a rendering distance (renderingmanager.cpp:210 @ f4bec41). */
    public static float fadeStartFor(float renderingDistance) {
        return renderingDistance > 0f ? FADE_START_RATIO * renderingDistance : 0f;
    }

    /**
     * Fragment alpha multiplier between fade start and end
     * (groundcover.frag:56-57 @ f4bec41):
     * {@code 1 - smoothstep(start, end, depth)}. A non-positive end, or
     * a start at/after the end, disables the fade (alpha 1).
     */
    public static float fadeAlpha(float depth, float start, float end) {
        if (!(end > 0f) || start >= end) {
            return 1f;
        }
        float t = clamp((depth - start) / (end - start), 0f, 1f);
        float s = t * t * (3f - 2f * t);
        return 1f - s;
    }

    /**
     * Vertex-side collapse test (groundcover.vert:145-146 @ f4bec41):
     * instances whose origin sits beyond the fade end are drawn at the
     * clip origin (zero-area). A non-positive end disables it.
     */
    public static boolean fadeCollapsed(float originViewDistance, float fadeEnd) {
        return fadeEnd > 0f && originViewDistance > fadeEnd;
    }

    private static float clamp(float x, float lo, float hi) {
        return Math.max(lo, Math.min(hi, x));
    }
}
