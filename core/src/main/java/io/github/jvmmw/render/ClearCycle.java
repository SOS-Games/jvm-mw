package io.github.jvmmw.render;

import io.github.jvmmw.debug.DebugVars;

/**
 * Weather hour: sky, fog, sun color, sun in the sky, night flag.
 * Clear/Overcast/Rain/Thunderstorm blends plus REGN regional picks
 * (batch next30); the HUD slider, [ ], and Play scrub the hour
 * (stars after sunset).
 * hoursPassed counts hours moved forward by Play, ], or dragging the
 * slider later. Dragging earlier does not add. Colors come from the
 * fallback defaults (files/openmw.cfg Weather blocks @ f4bec41),
 * overridable in jvmmw.cfg.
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
    /** Blended Glare_View of the active weathers (sun disc, stars, moons, water). */
    public float glareView = 1f;
    /**
     * Cloud-layer opacity. Slice 1 keeps one cloud layer, so this stays
     * 1 and the emission colour carries the blend; the two-layer
     * crossfade arrives with the cloud-texture swap slice.
     */
    public float cloudOpacity = 1f;
    /** Blended exterior fog depth 0..1 (drives CellLighting fog per frame). */
    public float fogDensity;
    /** Precipitation amount 0..1 (weather.cpp:1272,1376-1412 @ f4bec41). */
    public float precipAlpha;
    /** Row supplying precipitation parameters right now. */
    public WeatherTable.Row precipRow;
    /** Blended wind speed after the per-frame walk (weather.cpp:772-786 @ f4bec41). */
    public float windSpeed;
    /** Summed thunder flash added to fog/ambient/sun this frame. */
    public float thunderFlash;
    /** Real seconds of the current frame (set by tickWeather). */
    private float frameDt;
    /** Rain fall speed (Weather_Precip_Gravity via the table). */
    public float precipGravity = 575f;

    // Lazily built on first evaluate(): the app seeds the fallback map in
    // buildUi, which may run after this cycle is constructed.
    private WeatherTable table;
    private WeatherState weather;
    private final float[][] curScratch = new float[4][3];
    private final float[][] nxtScratch = new float[4][3];

    private void ensureTable() {
        if (table == null) {
            table = WeatherTable.fromFallback();
            weather = new WeatherState(table);
        }
    }

    /** The weather transition state (built on first use). */
    /** Weather table backing {@link #weather()} (Lua core.weather reads). */
    public WeatherTable weatherTable() {
        ensureTable();
        return table;
    }

    public WeatherState weather() {
        ensureTable();
        return weather;
    }

    /**
     * Per-frame weather tick (batch next30 slice 1): the debug force
     * queues its target through the normal transition, then real
     * seconds advance the blend.
     */
    private WeatherRegions regions;
    private float lastHoursPassed;

    /** Regional weather table (built on first use, batch next30 slice 4). */
    public WeatherRegions regions() {
        ensureTable();
        if (regions == null) {
            lastHoursPassed = hoursPassed;
            regions = new WeatherRegions(weather, weather.rng(),
                    io.github.jvmmw.fallback.FallbackMap.f(
                            "Weather_Hours_Between_Weather_Changes",
                            WeatherRegions.DEFAULT_HOURS_BETWEEN));
        }
        return regions;
    }

    /** Seeds region chances from ESM REGN rows (cell-enter hook). */
    public void seedRegions(java.util.Map<String, int[]> chancesByRegion) {
        regions().seed(chancesByRegion);
    }

    /** Walking cell entered a region (weather.cpp:1144-1154 @ f4bec41). */
    public void onEnterRegion(String regionId) {
        if (regions != null) {
            regions.onPlayerRegion(regionId);
        }
    }

    /** Teleport into a region: snap weather (weather.cpp:758-770 @ f4bec41). */
    public void onTeleportRegion(String regionId) {
        if (regions != null) {
            regions.playerTeleported(regionId);
        }
    }

    /** Save-load region tracking without a transition. */
    public void onLoadRegion(String regionId) {
        if (regions != null) {
            regions.setCurrentRegionQuiet(regionId);
        }
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:718-756 @ f4bec41 (script surface)
    public void changeWeather(String regionId, int weatherId) {
        regions().changeWeather(regionId, weatherId);
    }

    public void modRegion(String regionId, java.util.List<Integer> chances) {
        regions().modRegion(regionId, chances);
    }

    /** Wait/rest/travel promotion (weather.cpp:1184-1198 @ f4bec41). */
    public void fastForwardWeather() {
        ensureTable();
        weather.fastForward();
    }

    public void tickWeather(float dt) {
        ensureTable();
        frameDt = dt;
        int forced = DebugVars.weatherForce;
        if (forced >= 0 && forced < WeatherState.WEATHER_COUNT
                && forced != weather.current() && forced != weather.next()) {
            weather.queueWeather(forced);
        }
        weather.update(dt);
        weather.stepWind();
        // Game-clock expiry (weather.cpp:1123-1142 @ f4bec41), fed by
        // the forward hour flow (rest/wait/travel/Play all land here).
        if (regions != null) {
            float dh = hoursPassed - lastHoursPassed;
            lastHoursPassed = hoursPassed;
            if (dh > 0f) {
                regions.advanceGameHours(dh);
            }
        }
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
        ensureTable();
        wrapHour();
        sunAlpha = sunPercentage(hour);
        WeatherTable.Row cur = table.row(weather.current());
        sampleRow(cur, curScratch);
        float blend = weather.blendFactor();
        if (weather.next() >= 0 && blend > 0f) {
            WeatherTable.Row nxt = table.row(weather.next());
            sampleRow(nxt, nxtScratch);
            mix3(curScratch[0], nxtScratch[0], blend, sky);
            mix3(curScratch[1], nxtScratch[1], blend, fog);
            mix3(curScratch[2], nxtScratch[2], blend, ambient);
            mix3(curScratch[3], nxtScratch[3], blend, sun);
            glareView = cur.glareView + (nxt.glareView - cur.glareView) * blend;
            fogDensity = depthOf(cur) + (depthOf(nxt) - depthOf(cur)) * blend;
        } else {
            copy3(curScratch[0], sky);
            copy3(curScratch[1], fog);
            copy3(curScratch[2], ambient);
            copy3(curScratch[3], sun);
            glareView = cur.glareView;
            fogDensity = depthOf(cur);
        }
        // Thunder flash added to fog+ambient+sun after the colour mix
        // (weather.cpp:1250-1254 @ f4bec41); cloud emission below reads
        // the flashed fog, as upstream sky emission does.
        thunderFlash = weather.updateThunder(frameDt);
        for (int i = 0; i < 3; i++) {
            fog[i] += thunderFlash;
            ambient[i] += thunderFlash;
            sun[i] += thunderFlash;
        }
        precipAlpha = weather.precipitationAlpha();
        precipRow = table.row(weather.precipSource());
        precipGravity = table.precipGravity();
        windSpeed = weather.windSpeed();
        nightFade = floatAt(hour, STAR_T, 0f, 0f, 0f, 1f);
        night = hour < SUNRISE || hour > NIGHT_START + STARS_POST_SUNSET - STARS_FADING;
        sunVis = glareFade(hour) * glareView;
        cloudOpacity = 1f;
        // Upstream sky cloud emission is fog color lifted by 0.13 (sky.cpp:237 @ f4bec41).
        cloudEmission[0] = fog[0] + 0.13f;
        cloudEmission[1] = fog[1] + 0.13f;
        cloudEmission[2] = fog[2] + 0.13f;
        orbit(hour, sunPosTes, lightDirGl);
    }

    /** Samples one weather row's four channels at the current hour. */
    private void sampleRow(WeatherTable.Row row, float[][] out) {
        colorAt(hour, SKY_T, row.colors[0][0], row.colors[0][1], row.colors[0][2], row.colors[0][3], out[0]);
        colorAt(hour, FOG_T, row.colors[1][0], row.colors[1][1], row.colors[1][2], row.colors[1][3], out[1]);
        colorAt(hour, AMB_T, row.colors[2][0], row.colors[2][1], row.colors[2][2], row.colors[2][3], out[2]);
        colorAt(hour, SUN_T, row.colors[3][0], row.colors[3][1], row.colors[3][2], row.colors[3][3], out[3]);
    }

    /** Fog depth for the row at this hour: night depth raised toward day by sunPercentage. */
    private float depthOf(WeatherTable.Row row) {
        return row.fogDepthNight + (row.fogDepthDay - row.fogDepthNight) * sunAlpha;
    }

    private static void mix3(float[] a, float[] b, float t, float[] out) {
        for (int i = 0; i < 3; i++) {
            out[i] = a[i] + (b[i] - a[i]) * t;
        }
    }

    private static void copy3(float[] a, float[] out) {
        out[0] = a[0];
        out[1] = a[1];
        out[2] = a[2];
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
        // Exterior fog follows the weather blend every frame (batch
        // next30); Clear carries depth 0, so the shipped clear look is
        // unchanged until a foggier weather blends in.
        lighting.configureFog(fog, fogDensity);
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
