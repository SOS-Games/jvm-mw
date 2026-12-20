package io.github.jvmmw.world;

/**
 * Hours split into whole days plus a remainder hour below 24.
 *
 * <p>Port of {@code apps/openmw/mwworld/duration.hpp:9-36} @ f4bec41.
 * Exception mapping: upstream {@code std::runtime_error} becomes
 * {@link IllegalArgumentException} with the upstream message verbatim.
 */
public final class Duration {

    // OpenMW apps/openmw/mwworld/duration.hpp:9-9 @ f4bec41
    public static final double MAX_FLOAT_HOUR = (double) Math.nextAfter(24.0f, 0.0f);

    private final int mDays;
    private final float mHours;

    // OpenMW apps/openmw/mwworld/duration.hpp:31-35 @ f4bec41
    private Duration(int days, float hours) {
        mDays = days;
        mHours = hours;
    }

    // OpenMW apps/openmw/mwworld/duration.hpp:14-21 @ f4bec41
    public static Duration fromHours(double hours) {
        if (hours < 0)
            throw new IllegalArgumentException("Negative hours is not supported Duration");

        return new Duration(
                (int) (hours / 24), (float) Math.min(hours % 24, MAX_FLOAT_HOUR));
    }

    // OpenMW apps/openmw/mwworld/duration.hpp:23-23 @ f4bec41
    public int getDays() {
        return mDays;
    }

    // OpenMW apps/openmw/mwworld/duration.hpp:25-25 @ f4bec41
    public float getHours() {
        return mHours;
    }
}
