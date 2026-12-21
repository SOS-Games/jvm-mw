package io.github.jvmmw.render;

import java.util.Random;
import java.util.function.IntConsumer;

/**
 * One weather's lightning flash envelope
 * (apps/openmw/mwworld/weather.cpp:234-288 @ f4bec41). Each weather
 * type owns one instance upstream (mFlashBrightness lives on the
 * Weather setting); both participants of a transition run every
 * frame and their flashes sum (weather.cpp:1243-1248 @ f4bec41).
 * No pause gate here: the caller owns pacing (DIFFERS, the upstream
 * {@code !isPaused} freeze has no renderer-side pause source yet).
 */
public final class Thunder {
    private final float frequency;
    private final float threshold;
    private final float decrement;
    private float flash;

    public Thunder(WeatherTable.Row row) {
        this(row.thunderFrequency, row.thunderThreshold, row.flashDecrement);
    }

    public Thunder(float frequency, float threshold, float decrement) {
        this.frequency = frequency;
        this.threshold = threshold;
        this.decrement = decrement;
    }

    public float flash() {
        return flash;
    }

    /** Restores a saved flash (save v11); upstream persists it in REC_WTHR. */
    public void setFlash(float value) {
        flash = value;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:241-254 @ f4bec41
    public float update(float elapsedSeconds, float transitionRatio, Random rng, IntConsumer onStrike) {
        if (transitionRatio >= threshold && frequency > 0f) {
            flashDecrement(elapsedSeconds);
            if (rng.nextFloat() <= chance(frequency, threshold, transitionRatio, elapsedSeconds)) {
                int distance = rng.nextInt(4);
                strike(distance);
                if (onStrike != null) {
                    onStrike.accept(distance);
                }
            }
        } else {
            flash = 0f;
        }
        return flash;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:259-265 @ f4bec41
    public void flashDecrement(float elapsedSeconds) {
        float step = decrement * elapsedSeconds;
        flash = step > flash ? 0f : flash - step;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:267-275 @ f4bec41
    public static float chance(float frequency, float threshold, float transitionRatio, float elapsedSeconds) {
        float scaleFactor = (transitionRatio - threshold) / (1f - threshold);
        return ((frequency * 10f) / 60f) * elapsedSeconds * scaleFactor;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:277-288 @ f4bec41
    public void strike(int distance) {
        flash += 1f - distance * 0.25f;
    }
}
