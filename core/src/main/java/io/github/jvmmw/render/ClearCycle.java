package io.github.jvmmw.render;

import io.github.jvmmw.fallback.FallbackMap;

/**
 * Clear-weather hour: sky, fog, sun color, sun in the sky, night flag.
 * No other weathers yet. The HUD slider, [ ], and Play scrub the hour
 * (stars after sunset). hoursPassed counts hours moved forward by Play,
 * ], or dragging the slider later. Dragging earlier does not add.
 * Colors come from the fallback defaults (files/openmw.cfg:268-283
 * @ f4bec41), overridable in jvmmw.cfg.
 */
public final class ClearCycle {
    public static final float SUNRISE = 6f;
    public static final float SUNSET = 18f;
    public static final float SUNRISE_DUR = 2f;
    public static final float SUNSET_DUR = 2f;
    public static final float NIGHT_END = SUNRISE;
    public static final float DAY_START = SUNRISE + SUNRISE_DUR;
    public static final float DAY_END = SUNSET;
    public static final float NIGHT_START = SUNSET + SUNSET_DUR;
    /** Peak of the day orbit. */
    public static final float DEFAULT_HOUR = 13f;
    public static final float PLAY_HOURS_PER_SEC = 1f;
    public static final float STARS_POST_SUNSET = 1f;
    public static final float STARS_FADING = 2f;

    public float hour = DEFAULT_HOUR;
    /**
     * Days passed, for moon phase (batch next23 slice 2). Synced
     * from DateTimeManager when present; otherwise counted here on
     * forward midnight wraps. Session-derived only, never saved.
     */
    public int day;
    /** Clear hours moved forward. Wander duration spends this, not real seconds. */
    public float hoursPassed;
    public boolean playing;

    /** Move the clock. Only a positive step counts toward wander duration. */
    public void advance(float delta) {
        if (delta > 0f) {
            hoursPassed += delta;
        }
        hour += delta;
        wrapHour();
    }

    /** Slider jump. Moving later spends the gap. Moving earlier does not. */
    public void advanceTo(float next) {
        float delta = next - hour;
        if (delta > 0f) {
            hoursPassed += delta;
        }
        hour = next;
        wrapHour();
    }

    public final float[] sky = new float[3];
    public final float[] fog = new float[3];
    public final float[] ambient = new float[3];
    public final float[] sun = new float[3];
    public final float[] cloudEmission = new float[3];
    public final float[] sunPosTes = new float[3];
    public final float[] lightDirGl = new float[3];
    public float nightFade;
    public float sunAlpha;
    /** {@code Glare_View * glareFade}; water specular alpha. Clear glare is 1. */
    public float sunVis;
    public boolean night;

    // Lazily filled on first evaluate(): the app seeds the fallback map in
    // buildUi, which may run after this cycle is constructed.
    private float[] skyRise;
    private float[] skyDay;
    private float[] skySet;
    private float[] skyNight;
    private float[] fogRise;
    private float[] fogDay;
    private float[] fogSet;
    private float[] fogNight;
    private float[] ambRise;
    private float[] ambDay;
    private float[] ambSet;
    private float[] ambNight;
    private float[] sunRise;
    private float[] sunDay;
    private float[] sunSet;
    private float[] sunNight;

    private void ensureColors() {
        if (skyRise != null) {
            return;
        }
        skyRise = FallbackMap.color256("Weather_Clear_Sky_Sunrise_Color", rgb(117, 141, 164));
        skyDay = FallbackMap.color256("Weather_Clear_Sky_Day_Color", rgb(95, 135, 203));
        skySet = FallbackMap.color256("Weather_Clear_Sky_Sunset_Color", rgb(56, 89, 129));
        skyNight = FallbackMap.color256("Weather_Clear_Sky_Night_Color", rgb(9, 10, 11));
        fogRise = FallbackMap.color256("Weather_Clear_Fog_Sunrise_Color", rgb(255, 189, 157));
        fogDay = FallbackMap.color256("Weather_Clear_Fog_Day_Color", rgb(206, 227, 255));
        fogSet = FallbackMap.color256("Weather_Clear_Fog_Sunset_Color", rgb(255, 189, 157));
        fogNight = FallbackMap.color256("Weather_Clear_Fog_Night_Color", rgb(9, 10, 11));
        ambRise = FallbackMap.color256("Weather_Clear_Ambient_Sunrise_Color", rgb(47, 66, 96));
        ambDay = FallbackMap.color256("Weather_Clear_Ambient_Day_Color", rgb(137, 140, 160));
        ambSet = FallbackMap.color256("Weather_Clear_Ambient_Sunset_Color", rgb(68, 75, 96));
        ambNight = FallbackMap.color256("Weather_Clear_Ambient_Night_Color", rgb(32, 35, 42));
        sunRise = FallbackMap.color256("Weather_Clear_Sun_Sunrise_Color", rgb(242, 159, 119));
        sunDay = FallbackMap.color256("Weather_Clear_Sun_Day_Color", rgb(255, 252, 238));
        sunSet = FallbackMap.color256("Weather_Clear_Sun_Sunset_Color", rgb(255, 114, 79));
        sunNight = FallbackMap.color256("Weather_Clear_Sun_Night_Color", rgb(59, 97, 176));
    }

    private static final float[] SKY_T = {0.5f, 1f, 1.5f, 0.5f};
    private static final float[] FOG_T = {0.5f, 1f, 2f, 1f};
    private static final float[] AMB_T = {0.5f, 2f, 1f, 1.25f};
    private static final float[] SUN_T = {0f, 0f, 1f, 1.25f};
    private static final float[] STAR_T = {2f, 0f, 1f, 1f};

    public void wrapHour() {
        if (hour >= 24f) {
            day++;
        }
        hour = hour % 24f;
        if (hour < 0f) {
            hour += 24f;
        }
    }

    public void tick(float dt) {
        if (!playing) {
            return;
        }
        advance(dt * PLAY_HOURS_PER_SEC);
    }

    public void evaluate() {
        ensureColors();
        wrapHour();
        colorAt(hour, SKY_T, skyRise, skyDay, skySet, skyNight, sky);
        colorAt(hour, FOG_T, fogRise, fogDay, fogSet, fogNight, fog);
        colorAt(hour, AMB_T, ambRise, ambDay, ambSet, ambNight, ambient);
        colorAt(hour, SUN_T, sunRise, sunDay, sunSet, sunNight, sun);
        nightFade = floatAt(hour, STAR_T, 0f, 0f, 0f, 1f);
        night = hour < SUNRISE || hour > NIGHT_START + STARS_POST_SUNSET - STARS_FADING;
        sunAlpha = sunPercentage(hour);
        sunVis = glareFade(hour);
        cloudEmission[0] = fog[0] + 0.13f;
        cloudEmission[1] = fog[1] + 0.13f;
        cloudEmission[2] = fog[2] + 0.13f;
        orbit(hour, sunPosTes, lightDirGl);
    }

    public void applyLighting(CellLighting lighting) {
        lighting.ambient[0] = ambient[0];
        lighting.ambient[1] = ambient[1];
        lighting.ambient[2] = ambient[2];
        lighting.sunDiffuse[0] = sun[0];
        lighting.sunDiffuse[1] = sun[1];
        lighting.sunDiffuse[2] = sun[2];
        lighting.fogColor[0] = fog[0];
        lighting.fogColor[1] = fog[1];
        lighting.fogColor[2] = fog[2];
        lighting.sunDir[0] = lightDirGl[0];
        lighting.sunDir[1] = lightDirGl[1];
        lighting.sunDir[2] = lightDirGl[2];
    }

    /** OpenMW {@code WeatherManager::getSunPercentage}. */
    public static float sunPercentage(float hour) {
        if (hour <= NIGHT_END || hour >= NIGHT_START) {
            return 0f;
        }
        if (hour <= DAY_START) {
            return (hour - NIGHT_END) / SUNRISE_DUR;
        }
        if (hour > DAY_END) {
            return 1f - (hour - DAY_END) / SUNSET_DUR;
        }
        return 1f;
    }

    /**
     * OpenMW {@code WeatherManager::update} glareFade. Zero when the sun is
     * below the horizon so water specular does not keep the night orbit.
     */
    public static float glareFade(float hour) {
        if (hour < SUNRISE || hour > NIGHT_START) {
            return 0f;
        }
        float peak = SUNRISE + (NIGHT_START - SUNRISE) * 0.5f;
        if (hour < peak) {
            return 1f - (peak - hour) / (peak - SUNRISE);
        }
        return 1f - (hour - peak) / (NIGHT_START - peak);
    }

    /**
     * Weather orbit then {@code RenderingManager::setSunDirection}: disc TES3
     * position and GL light direction ({@code match sunlight to sun} false).
     */
    static void orbit(float hour, float[] sunPosTes, float[] lightDirGl) {
        float adjusted = hour < SUNRISE ? hour + 24f : hour;
        float nightStart = NIGHT_START;
        boolean isNight = adjusted >= nightStart;
        float dayDur = nightStart - SUNRISE;
        float nightDur = 24f - dayDur;
        float orbit;
        if (!isNight) {
            float t = (adjusted - SUNRISE) / dayDur;
            orbit = 1f - 2f * t;
        } else {
            float t = (adjusted - nightStart) / nightDur;
            orbit = 2f * t - 1f;
        }
        float wx = -400f * orbit;
        float wy = 75f;
        float wz = -100f;
        float px = -wx;
        float py = -wy;
        float pz = 400f - Math.abs(px);
        sunPosTes[0] = px;
        sunPosTes[1] = py;
        sunPosTes[2] = pz;
        float lx = -wx;
        float ly = -wz;
        float lz = wy;
        float len = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        if (len < 1e-6f) {
            lightDirGl[0] = 0f;
            lightDirGl[1] = 1f;
            lightDirGl[2] = 0f;
            return;
        }
        lightDirGl[0] = lx / len;
        lightDirGl[1] = ly / len;
        lightDirGl[2] = lz / len;
    }

    private static void colorAt(float hour, float[] t, float[] rise, float[] day, float[] set, float[] night,
        float[] out) {
        sample(hour, t, rise, day, set, night, out);
    }

    private static float floatAt(float hour, float[] t, float rise, float day, float set, float night) {
        float[] a = {rise};
        float[] b = {day};
        float[] c = {set};
        float[] d = {night};
        float[] o = new float[1];
        sample(hour, t, a, b, c, d, o);
        return o[0];
    }

    private static void sample(float h, float[] t, float[] rise, float[] day, float[] set, float[] night, float[] out) {
        float preRise = t[0];
        float postRise = t[1];
        float preSet = t[2];
        float postSet = t[3];
        if (h < NIGHT_END - preRise || h > NIGHT_START + postSet) {
            copy(night, out);
            return;
        }
        if (h >= NIGHT_END - preRise && h <= DAY_START + postRise) {
            float duration = DAY_START + postRise - NIGHT_END + preRise;
            float middle = NIGHT_END - preRise + duration / 2f;
            if (h <= middle) {
                float factor = duration > 0f ? (middle - h) / duration * 2f : 0f;
                mix(rise, night, factor, out);
            } else {
                float factor = duration > 0f ? (h - middle) / duration * 2f : 1f;
                mix(rise, day, factor, out);
            }
            return;
        }
        if (h > DAY_START + postRise && h < DAY_END - preSet) {
            copy(day, out);
            return;
        }
        if (h >= DAY_END - preSet && h <= NIGHT_START + postSet) {
            float duration = NIGHT_START + postSet - DAY_END + preSet;
            float middle = DAY_END - preSet + duration / 2f;
            if (h <= middle) {
                float factor = duration > 0f ? (middle - h) / duration * 2f : 0f;
                mix(set, day, factor, out);
            } else {
                float factor = duration > 0f ? (h - middle) / duration * 2f : 1f;
                mix(set, night, factor, out);
            }
            return;
        }
        copy(night, out);
    }

    private static void mix(float[] a, float[] b, float t, float[] out) {
        for (int i = 0; i < out.length; i++) {
            out[i] = a[i] + (b[i] - a[i]) * t;
        }
    }

    private static void copy(float[] src, float[] dst) {
        System.arraycopy(src, 0, dst, 0, dst.length);
    }

    private static float[] rgb(int r, int g, int b) {
        return new float[] {r / 255f, g / 255f, b / 255f};
    }
}
