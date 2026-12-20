package io.github.jvmmw.world;

/**
 * In-game time stamp from the {@code GameHour} and {@code DaysPassed} globals.
 *
 * <p>Port of {@code apps/openmw/mwworld/timestamp.hpp:19-33} and
 * {@code timestamp.cpp:13-124} @ f4bec41. Exception mapping: upstream
 * {@code std::runtime_error} becomes {@link IllegalArgumentException} with the
 * upstream message verbatim.
 *
 * <p>Upstream {@code <=}, {@code >} and {@code >=}
 * ({@code timestamp.cpp:65-78}) are not separate Java operators; they follow
 * from {@link #compareTo(TimeStamp)} and {@link #equals(Object)} exactly as
 * upstream defines them: {@code <=} is {@code < || ==}, {@code >} is
 * {@code !(<=)}, and {@code >=} is {@code !(<)}.
 */
public final class TimeStamp implements Comparable<TimeStamp> {

    private float mHour;
    private int mDay;

    /** ESM {@code TimeStamp} shape ({@code components/esm3/timestamp.hpp:14-15}). */
    public static final class EsmTimeStamp {
        public float mHour;
        public int mDay;
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:13-19 @ f4bec41
    public TimeStamp(float hour, int day) {
        mHour = hour;
        mDay = day;

        if (hour < 0 || hour >= 24)
            throw new IllegalArgumentException("invalid time stamp hour: " + hour);
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:120-124 @ f4bec41
    public TimeStamp(EsmTimeStamp esm) {
        mDay = esm.mDay;
        mHour = esm.mHour;
    }

    // Java copy for operator+ (upstream copy construction, timestamp.cpp:80-88);
    // copies without re-running the validating constructor.
    private TimeStamp(TimeStamp other) {
        mHour = other.mHour;
        mDay = other.mDay;
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:21-24 @ f4bec41
    public float getHour() {
        return mHour;
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:26-29 @ f4bec41
    public int getDay() {
        return mDay;
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:31-42 @ f4bec41
    public TimeStamp addTo(double hours) {
        if (hours < 0)
            throw new IllegalArgumentException("can't move time stamp backwards in time");

        Duration duration = Duration.fromHours(mHour + hours);

        mHour = duration.getHours();
        mDay += duration.getDays();

        return this;
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:44-47 @ f4bec41
    @Override
    public boolean equals(Object other) {
        if (!(other instanceof TimeStamp that))
            return false;

        return getHour() == that.getHour() && getDay() == that.getDay();
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:44-47 @ f4bec41
    @Override
    public int hashCode() {
        return 31 * Float.floatToIntBits(mHour) + mDay;
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:54-63 @ f4bec41
    @Override
    public int compareTo(TimeStamp other) {
        if (getDay() < other.getDay())
            return -1;

        if (getDay() > other.getDay())
            return 1;

        return (getHour() < other.getHour()) ? -1 : (getHour() > other.getHour() ? 1 : 0);
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:80-83 @ f4bec41
    public static TimeStamp plus(TimeStamp stamp, double hours) {
        return new TimeStamp(stamp).addTo(hours);
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:85-88 @ f4bec41
    public static TimeStamp plus(double hours, TimeStamp stamp) {
        return new TimeStamp(stamp).addTo(hours);
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:90-110 @ f4bec41
    public static double minus(TimeStamp left, TimeStamp right) {
        if (left.compareTo(right) < 0)
            return -(minus(right, left));

        int days = left.getDay() - right.getDay();

        double hours = 0;

        if (left.getHour() < right.getHour()) {
            hours = 24 - right.getHour() + left.getHour();
            --days;
        } else {
            hours = left.getHour() - right.getHour();
        }

        return hours + 24 * days;
    }

    // OpenMW apps/openmw/mwworld/timestamp.cpp:112-118 @ f4bec41
    public EsmTimeStamp toEsm() {
        EsmTimeStamp ret = new EsmTimeStamp();
        ret.mDay = mDay;
        ret.mHour = mHour;
        return ret;
    }
}
