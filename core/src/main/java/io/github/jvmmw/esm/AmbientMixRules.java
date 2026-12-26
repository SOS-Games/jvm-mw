package io.github.jvmmw.esm;

import java.util.List;
import java.util.Random;

/**
 * Pure ambient mix resolution: from cell/weather/time state to the
 * ambient play decision (sound id, play volume, loop). Nothing here
 * touches playback; the integrator applies the decision (final gain
 * is the play volume here times {@link EsmSound#decodedVolume()},
 * times the ambient base setting, as upstream composes record volume
 * with the passed volume and the type base volume at
 * soundmanagerimp.cpp:78-102, 474-475 @ f4bec41). Empty ids mean
 * silence/stop, mirroring upstream's empty RefId checks. Every method
 * is fail-open: null, NaN, or missing data resolves to silence (or,
 * for the weather transition, the steady current weather), never a
 * throw, matching the house fail-open idiom in
 * {@link CombatSoundRules}.
 *
 * <p>Upstream has four ambient mechanisms, all mirrored here:
 * weather loops (per-weather ambient and rain loop SOUN ids from
 * fallback keys, exterior only), timed region one-shots (REGN SNAM
 * rows by chance roll), the near-water loop (distance/grid volume),
 * and the underwater loop. Two things upstream does <em>not</em>
 * have, verified against the pin: no cell ambient sound field
 * (loadcell.hpp carries no sound member; cell {@code ambient} in
 * this codebase is light colour, not sound), and no day/night
 * weather sound variants (loop ids are per-weather only,
 * weather.cpp:204-218; time-of-day interpolators exist for colours
 * and fog only). There is also no volume GMST: the GMST audio
 * settings are distance defaults/multipliers only
 * (soundbuffer.cpp:33-41 @ f4bec41); volume scaling is the SOUN
 * record curve ({@link EsmSound#decodedVolume()}) times the play
 * volume returned here, times the settings base volume.
 */
public final class AmbientMixRules {

    /** Underwater loop SOUN id (soundmanagerimp.cpp:1063 @ f4bec41). */
    public static final String UNDERWATER_SOUND = "Underwater";
    /** Rain loop id when precip is on and no key is set (weather.cpp:209-210 @ f4bec41). */
    public static final String RAIN_DEFAULT = "rain";
    /** Fallback-key default when the key is absent, {@code "None"} (weather.cpp:217-218 @ f4bec41). */
    public static final String NONE_ID = "None";
    /** Environment-sound interval defaults (files/openmw.cfg:225-226 @ f4bec41). */
    public static final float DEFAULT_MIN_ENV_SECONDS = 1f;
    public static final float DEFAULT_MAX_ENV_SECONDS = 5f;
    /** Rain threshold when the next weather carries none (weather.cpp:1377-1378 @ f4bec41). */
    public static final float FALLBACK_RAIN_THRESHOLD = 0.5f;
    /** Near-water settings defaults (files/openmw.cfg:51-52, 55-56 @ f4bec41). */
    public static final int DEFAULT_NEAR_WATER_RADIUS = 1000;
    public static final int DEFAULT_NEAR_WATER_POINTS = 8;
    public static final float DEFAULT_NEAR_WATER_INDOOR_TOLERANCE = 512f;
    public static final float DEFAULT_NEAR_WATER_OUTDOOR_TOLERANCE = 1024f;

    private AmbientMixRules() {
    }

    /**
     * One weather's normalized loop ids: ambient and rain SOUN ids,
     * {@code ""} for silence. Handed to {@link #weatherLoops} per
     * weather; the integrator builds these from the fallback keys
     * {@code Weather_<Name>_Ambient_Loop_Sound_ID} and
     * {@code Weather_<Name>_Rain_Loop_Sound_ID} through
     * {@link #normalizeLoopIds}.
     */
    public record LoopIds(String ambientId, String rainId) {
    }

    /**
     * The weather-loop play decision for one frame: ambient and rain
     * loop SOUN ids ({@code ""} stops that voice) sharing one play
     * volume (upstream drives both voices with
     * {@code mAmbientSoundVolume}, weather.cpp:915-916, 930-931,
     * 919-920, 934-935 @ f4bec41). Both voices loop at pitch 1 when
     * the id is non-empty.
     */
    public record WeatherDecision(String ambientId, String rainId, float volume) {
    }

    /**
     * One REGN SNAM row (loadregn.cpp:52-60 @ f4bec41): SOUN id and
     * chance byte 0-255 (rolls of 0-99 are compared, so a chance of
     * 100 or more always wins and 0 never does). The ESM parser does
     * not produce these yet; this type is the shape the parser stamp
     * should fill, as with {@link CombatSoundRules.SoundGen}.
     */
    public record SoundRef(String soundId, int chance) {
    }

    /**
     * Near-water loop decision: SOUN id (indoor/outdoor by cell kind)
     * and play volume in [0, 1] (0 stops the voice upstream through
     * its fade-out action, soundmanagerimp.cpp:874-875 @ f4bec41;
     * the integrator reads 0 as stop).
     */
    public record NearWater(String soundId, float volume) {
    }

    /**
     * Normalizes raw loop ids the way the Weather constructor does
     * (weather.cpp:204-218 @ f4bec41): the ambient id is the raw key
     * value with {@code "None"} (and null/empty) reading as silence;
     * the rain id exists only when the weather uses precipitation,
     * defaults to {@code "rain"} when unset under precip, and also
     * reads {@code "None"} as silence. Values are kept verbatim (no
     * trimming), exactly as upstream keeps the fallback string, so
     * a malformed cfg value simply misses its SOUN lookup at
     * playback and stays silent.
     */
    public static LoopIds normalizeLoopIds(String ambientRaw, String rainRaw, boolean usingPrecip) {
        String ambient = noneToEmpty(ambientRaw);
        String rain;
        if (!usingPrecip) {
            rain = "";
        } else if (rainRaw == null || rainRaw.isEmpty()) {
            rain = RAIN_DEFAULT;
        } else {
            rain = noneToEmpty(rainRaw);
        }
        return new LoopIds(ambient, rain);
    }

    /**
     * Weather-loop decision for one frame (calculateResult
     * weather.cpp:1269-1271 and calculateTransitionResult
     * weather.cpp:1376-1406 @ f4bec41). {@code exterior} false stops
     * both loops (stopSounds, weather.cpp:815-822 @ f4bec41).
     * {@code next} null is the steady state: current ids at volume
     * 1. During a transition {@code blend} is upstream's
     * {@code 1 - mTransitionFactor} (weather.cpp:1243 @ f4bec41):
     * 0 shows the current weather, 1 the next. Below the next
     * weather's rain threshold (0.5 when unset) the current ids
     * play at {@code 1 - blend/threshold}; at or above it the next
     * ids play at {@code (blend-threshold)/(1-threshold)}. The
     * switch is a dip to silence at the threshold, not a
     * simultaneous crossfade: playback stops the old voice and
     * starts the new one (weather.cpp:907-935 @ f4bec41). Note
     * {@code WeatherState.factor()} in this codebase is the inverse
     * variable (1 at transition start); pass its
     * {@code blendFactor()} here. A null {@code current}, a NaN
     * blend, or null ids fail open to the steady current decision
     * (silence when there are no current ids).
     */
    public static WeatherDecision weatherLoops(boolean exterior, LoopIds current, LoopIds next,
                                               float blend, float nextRainThreshold) {
        if (!exterior || current == null) {
            return new WeatherDecision("", "", 0f);
        }
        String curAmbient = current.ambientId() == null ? "" : current.ambientId();
        String curRain = current.rainId() == null ? "" : current.rainId();
        if (next == null || !Float.isFinite(blend)) {
            return new WeatherDecision(curAmbient, curRain, 1f);
        }
        float b = clamp01(blend);
        float threshold = nextRainThreshold;
        if (!Float.isFinite(threshold) || threshold <= 0f) {
            threshold = FALLBACK_RAIN_THRESHOLD;
        }
        if (b < threshold) {
            return new WeatherDecision(curAmbient, curRain, 1f - b / threshold);
        }
        String nextAmbient = next.ambientId() == null ? "" : next.ambientId();
        String nextRain = next.rainId() == null ? "" : next.rainId();
        float denom = 1f - threshold;
        float volume = denom == 0f ? 0f : (b - threshold) / denom;
        return new WeatherDecision(nextAmbient, nextRain, clamp01(volume));
    }

    /**
     * First region sound whose chance roll passes (region
     * sound selector, regionsoundselector.cpp:35-39 @ f4bec41):
     * rows are tried in order, each with a fresh roll in [0, 99]
     * (rng.hpp:41-45 @ f4bec41), and the first passing row wins,
     * empty id included (upstream returns the pick as-is). A null
     * or empty list, or no passing row, resolves {@code ""}. The
     * caller owns the timing gates upstream applies around this
     * pick: exterior or quasi-exterior cells only, and only when
     * no region sound is already playing
     * (soundmanagerimp.cpp:820-834 @ f4bec41); see
     * {@link #nextEnvDelay} for the interval roll. Played once
     * (not looping) at play volume 1 upstream
     * (soundmanagerimp.cpp:833 @ f4bec41).
     */
    public static String pickRegionSound(List<SoundRef> sounds, Random rng) {
        if (sounds == null) {
            return "";
        }
        for (SoundRef row : sounds) {
            if (row == null) {
                continue;
            }
            int roll = rng == null ? 0 : rng.nextInt(100);
            if (roll < row.chance()) {
                return row.soundId() == null ? "" : row.soundId();
            }
        }
        return "";
    }

    /**
     * Interval until the next region-sound attempt
     * (regionsoundselector.cpp:25-26 @ f4bec41):
     * {@code min + (max-min) * roll} with the roll in [0, 1].
     * Upstream rolls the next interval before looking up the
     * region, so the timer resets even when the region is missing
     * or no row passes; the caller should keep that order. Null
     * rng reads the midpoint; non-finite bounds fall back to the
     * cfg defaults (files/openmw.cfg:225-226 @ f4bec41); the result
     * is floored at 0.
     */
    public static float nextEnvDelay(float minSeconds, float maxSeconds, Random rng) {
        float min = Float.isFinite(minSeconds) ? minSeconds : DEFAULT_MIN_ENV_SECONDS;
        float max = Float.isFinite(maxSeconds) ? maxSeconds : DEFAULT_MAX_ENV_SECONDS;
        float a = rng == null ? 0.5f : rng.nextFloat();
        float delay = min + (max - min) * a;
        return Float.isFinite(delay) ? Math.max(0f, delay) : 0f;
    }

    /**
     * Underwater loop id for this frame (soundmanagerimp.cpp:
     * 1058-1063 @ f4bec41): {@code "Underwater"}, played looping
     * with no environment filtering, while the listener is
     * underwater; {@code ""} (stop) otherwise. Weather and
     * near-water loops keep their own decisions underwater; the
     * output muffling upstream applies through the listener
     * environment is a playback concern, not part of this pick.
     */
    public static String underwaterLoop(boolean underwater) {
        return underwater ? UNDERWATER_SOUND : "";
    }

    /**
     * Near-water loop decision (watersoundupdater.cpp:18-71 @
     * f4bec41). The id is the outdoor id in exterior cells, the
     * indoor id otherwise. Volume: underwater always 1 (even with
     * no cell water); no cell water 0; exterior within the outdoor
     * tolerance of the water level either scales by the sampled
     * underwater-point fraction doubled ({@code points*2/points^2},
     * so a half-submerged sample grid already reads full) or, with
     * at most one sample point, falls off linearly with distance;
     * interior within the indoor tolerance falls off linearly;
     * everything else 0. {@code dist} is the absolute gap between
     * the water level and the listener height; {@code underwaterPoints}
     * and {@code points} are the caller's terrain sample counts
     * over its radius grid ({@link #countSubmergedPoints} computes
     * the count from sampled heights). The result clamps to [0, 1] (upstream
     * clamps with a plain {@code min(1, ...)} at
     * watersoundupdater.cpp:23 @ f4bec41; negative or NaN inputs
     * fail open to 0 here).
     */
    public static NearWater nearWater(boolean exterior, boolean underwater, boolean hasWater,
                                      float dist, int underwaterPoints, int points,
                                      float indoorTolerance, float outdoorTolerance,
                                      String indoorId, String outdoorId) {
        String id = exterior ? outdoorId : indoorId;
        if (id == null) {
            id = "";
        }
        float volume;
        if (underwater) {
            volume = 1f;
        } else if (!hasWater) {
            volume = 0f;
        } else if (exterior && dist < outdoorTolerance) {
            if (points <= 1) {
                volume = outdoorTolerance > 0f ? (outdoorTolerance - dist) / outdoorTolerance : 0f;
            } else {
                volume = underwaterPoints * 2f / ((float) points * (float) points);
            }
        } else if (!exterior && dist < indoorTolerance) {
            volume = indoorTolerance > 0f ? (indoorTolerance - dist) / indoorTolerance : 0f;
        } else {
            volume = 0f;
        }
        return new NearWater(id, clamp01(volume));
    }

    /**
     * Terrain height lookup at a TES ({@code tesX}, {@code tesY})
     * point, the {@code World::getTerrainHeightAt} analog the
     * integrator supplies from indexed lands (upstream
     * watersoundupdater.cpp:56-57 @ f4bec41, through
     * renderingmanager.cpp:1387-1390 to terrain
     * {@code Storage::getHeightAt}, storage.cpp:568 @ f4bec41).
     * Heights are TES z values; upstream returns
     * {@code DEFAULT_HEIGHT} (-2048) for a missing land or missing
     * VHGT data (storage.cpp:576-580, loadland.hpp:77 @ f4bec41).
     */
    @FunctionalInterface
    public interface TerrainHeightAt {
        float heightAt(float tesX, float tesY);
    }

    /**
     * Absolute gap between the cell water level and the listener
     * height (watersoundupdater.cpp:38-39 @ f4bec41:
     * {@code abs(cell.getWaterLevel() - pos.z())}), the {@code dist}
     * {@link #nearWater} gates on. Non-finite inputs propagate as
     * NaN, which {@code nearWater} reads as out of tolerance
     * (silence off-water, full volume underwater).
     */
    public static float nearWaterDist(float waterLevel, float listenerZ) {
        return Math.abs(waterLevel - listenerZ);
    }

    /**
     * Submerged-point count over the listener's radius grid
     * (watersoundupdater.cpp:46-62 @ f4bec41): step
     * {@code radius*2/(points-1)}, samples at
     * {@code listener +/- radius} on both axes, counting a sample
     * whose terrain height is below zero. Upstream compares
     * against literal 0, not the cell water level (:59); exterior
     * cells gate the grid call on {@code dist < outdoorTolerance}
     * first (:41), and the single-point case never reaches the
     * grid (:43-44), so this returns 0 for {@code points <= 1}.
     * A NaN sample counts as submerged: upstream's missing-land
     * height is -2048 (storage.cpp:576-580 @ f4bec41), below zero,
     * and the indexed-land sampler in this codebase signals
     * missing land with NaN, so {@code !(height >= 0)} reproduces
     * the upstream count for both. Null sampler or non-finite
     * listener/radius resolve 0 (fail open to the linear branch's
     * discard in {@link #nearWater}).
     */
    public static int countSubmergedPoints(float listenerX, float listenerY, float radius,
                                           int points, TerrainHeightAt sampler) {
        if (sampler == null || points <= 1
                || !Float.isFinite(listenerX) || !Float.isFinite(listenerY)
                || !Float.isFinite(radius)) {
            return 0;
        }
        float step = radius * 2f / (points - 1);
        int underwaterPoints = 0;
        for (int x = 0; x < points; x++) {
            for (int y = 0; y < points; y++) {
                float terrainX = listenerX - radius + x * step;
                float terrainY = listenerY - radius + y * step;
                if (!(sampler.heightAt(terrainX, terrainY) >= 0f)) {
                    underwaterPoints++;
                }
            }
        }
        return underwaterPoints;
    }

    private static String noneToEmpty(String raw) {
        return raw == null || raw.isEmpty() || NONE_ID.equals(raw) ? "" : raw;
    }

    private static float clamp01(float v) {
        if (!Float.isFinite(v)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, v));
    }
}
