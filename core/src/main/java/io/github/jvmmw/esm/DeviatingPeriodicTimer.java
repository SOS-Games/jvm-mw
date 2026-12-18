/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.Random;

/**
 * components/misc/timer.hpp:14-42 @ f4bec41 (DeviatingPeriodicTimer):
 * while time remains it counts down and waits; the frame after it
 * runs out it re-deviates and reports elapsed, discarding the
 * overshoot. deviate is rng.cpp @ f4bec41: uniform on
 * [mean - deviation, mean + deviation].
 */
public final class DeviatingPeriodicTimer {

    public enum Status {
        WAITING,
        ELAPSED
    }

    private final float period;
    private final float deviation;
    private float timeLeft;

    public DeviatingPeriodicTimer(float period, float deviation, float timeLeft) {
        this.period = period;
        this.deviation = deviation;
        this.timeLeft = timeLeft;
    }

    /** OpenMW rng.cpp deviate @ f4bec41. */
    public static float deviate(float mean, float deviation, Random rng) {
        return mean - deviation + rng.nextFloat() * 2f * deviation;
    }

    public Status update(float duration, Random rng) {
        if (timeLeft > 0f) {
            timeLeft -= duration;
            return Status.WAITING;
        }
        timeLeft = deviate(period, deviation, rng);
        return Status.ELAPSED;
    }

    public void reset(float newTimeLeft) {
        timeLeft = newTimeLeft;
    }

    public float timeLeft() {
        return timeLeft;
    }
}
