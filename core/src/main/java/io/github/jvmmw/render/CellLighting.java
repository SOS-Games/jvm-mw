package io.github.jvmmw.render;

import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.fallback.FallbackMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Mood for one cell: ambient, sun, fog, and placed point lights. The
 * renderer binds the eight closest lights. Fog end follows
 * {@link DebugVars#exteriorViewDistance} (7168 unless set).
 * Town exteriors turn fog off when density is 0.
 */
public final class CellLighting {
    public static final float VIEW_DISTANCE = 7168f;
    /** {@code Water_UnderwaterDayFog}. */
    public static final float UNDERWATER_DAY_FOG = 2.5f;
    /** {@code Water_UnderwaterColorWeight}. */
    public static final float UNDERWATER_WEIGHT = 0.85f;
    /** {@code Water_UnderwaterColor} 012,030,037 / 255. */
    public static final float[] UNDERWATER_COLOR = {12f / 255f, 30f / 255f, 37f / 255f};

    public final float[] ambient = {0.35f, 0.35f, 0.35f};
    public final float[] sunDiffuse = {1f, 1f, 1f};
    public final float[] sunDir = {0.35f, 0.8f, 0.45f};
    public final float[] fogColor = {0.08f, 0.09f, 0.12f};
    public boolean exterior;
    public float fogDensity;
    public boolean fogEnabled;
    public float fogStart;
    public float fogEnd = VIEW_DISTANCE;
    public float fogScale;
    public final List<CellLight> lights = new ArrayList<>();

    /**
     * Terrain height samples for culling far draws behind ridges. One sample
     * every 1024 TES units over the loaded lands, bilinear between samples.
     * Null until the builder fills it for an exterior cell. Coordinates are TES.
     */
    public float[] horizonHeights;
    public float horizonOriginX;
    public float horizonOriginY;
    public int horizonWidthPts;
    public int horizonHeightPts;

    private static final float HORIZON_STEP = 1024f;

    /** Terrain height at this TES point (bilinear), or -inf outside the grid. */
    public float horizonAt(float tesX, float tesY) {
        if (horizonHeights == null) {
            return Float.NEGATIVE_INFINITY;
        }
        float fx = (tesX - horizonOriginX) / HORIZON_STEP;
        float fy = (tesY - horizonOriginY) / HORIZON_STEP;
        int ix = (int) Math.floor(fx);
        int iy = (int) Math.floor(fy);
        if (ix < 0 || iy < 0 || ix >= horizonWidthPts - 1 || iy >= horizonHeightPts - 1) {
            return Float.NEGATIVE_INFINITY;
        }
        float tx = fx - ix;
        float ty = fy - iy;
        int row = iy * horizonWidthPts + ix;
        float h00 = horizonHeights[row];
        float h10 = horizonHeights[row + 1];
        float h01 = horizonHeights[row + horizonWidthPts];
        float h11 = horizonHeights[row + horizonWidthPts + 1];
        if (h00 == Float.NEGATIVE_INFINITY || h10 == Float.NEGATIVE_INFINITY
            || h01 == Float.NEGATIVE_INFINITY || h11 == Float.NEGATIVE_INFINITY) {
            return Float.NEGATIVE_INFINITY;
        }
        return h00 + (h10 - h00) * tx + (h01 - h00) * ty + (h00 - h10 - h01 + h11) * tx * ty;
    }

    /**
     * True when terrain along the eye-to-target sight line rises above it by
     * more than {@code margin}, so the target cannot be seen. GL axes in, TES
     * conversion inside. Targets within 12288 units, and the first 8192 units
     * of the ray, never block: near ground must always draw, and the eye's own
     * slope is unreliable. Callers pass a negative margin to release a target
     * they previously blocked (hysteresis against flicker at the threshold).
     */
    public boolean horizonBlocked(float eyeX, float eyeY, float eyeZ, float targetX, float targetY,
        float targetZ, float margin) {
        if (horizonHeights == null) {
            return false;
        }
        float dx = targetX - eyeX;
        float dz = targetZ - eyeZ;
        float len = (float) Math.hypot(dx, dz);
        if (len < 12288f) {
            return false;
        }
        int steps = Math.min(200, (int) (len / 1024f) + 1);
        for (int i = 1; i <= steps; i++) {
            float t = i / (float) steps;
            float traveled = len * t;
            if (traveled < 8192f) {
                continue;
            }
            float sightY = eyeY + (targetY - eyeY) * t;
            float terrain = horizonAt(eyeX + dx * t, -(eyeZ + dz * t));
            if (terrain > sightY + margin) {
                return true;
            }
        }
        return false;
    }
    private final Random rng = new Random();
    private float simTime;
    private float startTime;
    private float lastTime;

    public void resetTime() {
        simTime = 0f;
        startTime = 0f;
        lastTime = 0f;
    }

    public float rollPhase() {
        return 0.25f + rng.nextFloat() * 0.75f;
    }

    public void configureFog(float[] color, float density) {
        System.arraycopy(color, 0, fogColor, 0, 3);
        fogDensity = density;
        if (density == 0f) {
            fogEnabled = false;
            fogStart = 0f;
            fogEnd = Float.MAX_VALUE;
            fogScale = 0f;
        } else if (DebugVars.useDistantFog) {
            // Distant-fog mode (fogmanager.cpp:50-55 @ f4bec41, main view
            // dlFactor 1 / dlOffset 0): land range from [Fog] settings.
            fogEnabled = true;
            fogStart = DebugVars.distantLandFogStart;
            fogEnd = DebugVars.distantLandFogEnd;
            fogScale = fogEnd > fogStart ? 1f / (fogEnd - fogStart) : 0f;
        } else {
            fogEnabled = true;
            fogStart = DebugVars.exteriorViewDistance * (1f - density);
            fogEnd = DebugVars.exteriorViewDistance;
            fogScale = 1f / (fogEnd - fogStart);
        }
    }

    public static float underwaterFogEnd() {
        return Math.min(DebugVars.exteriorViewDistance, 7168f);
    }

    /** {@code Water_UnderwaterDayFog} from fallback defaults (files/openmw.cfg:171 @ f4bec41). */
    public static float underwaterDayFog() {
        return FallbackMap.f("Water_UnderwaterDayFog", UNDERWATER_DAY_FOG);
    }

    /** {@code Water_UnderwaterColorWeight} (files/openmw.cfg:170 @ f4bec41). */
    public static float underwaterWeight() {
        return FallbackMap.f("Water_UnderwaterColorWeight", UNDERWATER_WEIGHT);
    }

    /** {@code Water_UnderwaterColor} (files/openmw.cfg:169 @ f4bec41). */
    public static float[] underwaterColor() {
        return FallbackMap.color256("Water_UnderwaterColor", UNDERWATER_COLOR);
    }

    public static float underwaterFogStart() {
        return underwaterFogEnd() * (1f - underwaterDayFog());
    }

    public static float underwaterFogScale() {
        return 1f / (underwaterFogEnd() - underwaterFogStart());
    }

    public void underwaterFogColor(float[] out) {
        float w = underwaterWeight();
        float[] c = underwaterColor();
        out[0] = c[0] * w + fogColor[0] * (1f - w);
        out[1] = c[1] * w + fogColor[1] * (1f - w);
        out[2] = c[2] * w + fogColor[2] * (1f - w);
    }

    public void updateFlicker(float dt) {
        simTime += dt;
        if (startTime == 0f) {
            startTime = simTime;
        }
        float ticksAdvance = (simTime - startTime - lastTime) * 15f * 0.25f;
        lastTime = simTime - startTime;
        for (CellLight light : lights) {
            if (!light.enabled) {
                continue;
            }
            if (light.type == CellLight.TYPE_NORMAL) {
                System.arraycopy(light.baseDiffuse, 0, light.diffuse, 0, 3);
                continue;
            }
            light.ticks = ticksAdvance + light.ticks * 0.75f;
            float speed = (light.type == CellLight.TYPE_FLICKER || light.type == CellLight.TYPE_PULSE) ? 0.1f : 0.05f;
            if (light.brightness >= light.phase) {
                light.brightness -= light.ticks * speed;
            } else {
                light.brightness += light.ticks * speed;
            }
            if (Math.abs(light.brightness - light.phase) < speed) {
                if (light.type == CellLight.TYPE_FLICKER || light.type == CellLight.TYPE_FLICKER_SLOW) {
                    light.phase = 0.25f + rng.nextFloat() * 0.75f;
                } else {
                    light.phase = light.phase <= 0.5f ? 1f : 0.25f;
                }
            }
            float result = light.brightness;
            light.diffuse[0] = light.baseDiffuse[0] * result;
            light.diffuse[1] = light.baseDiffuse[1] * result;
            light.diffuse[2] = light.baseDiffuse[2] * result;
        }
    }
}
