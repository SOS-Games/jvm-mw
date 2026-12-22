package io.github.jvmmw.world;

import java.util.Collections;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Calendar clock behind the {@code gamehour}/{@code dayspassed}/{@code day}/
 * {@code month}/{@code year}/{@code timescale} globals.
 *
 * <p>Port of {@code apps/openmw/mwworld/datetimemanager.hpp:20-75} and
 * {@code datetimemanager.cpp:53-160,186-253} @ f4bec41. Exception mapping:
 * upstream {@code std::runtime_error} becomes {@link IllegalArgumentException}
 * with the upstream message verbatim.
 *
 * <p>DIFFERS: {@link #setup(float, int, int, int, int, float)} takes the six
 * global values in upstream read order instead of a {@code Globals&} (no
 * ported Globals class exists). {@link #advanceTime(double)} is the
 * arithmetic of {@code datetimemanager.cpp:146-160} only; the Globals
 * write-back at :155-159 is split out for the parent to do.
 * {@link #setSimulationTimeScale(float)} drops the SoundManager call at
 * {@code datetimemanager.cpp:245} (no sound seam in this slice).
 * {@code getMonthName(s)} (:162-184, L10n), {@code updateIsPaused}
 * (:255-261, WindowManager/StateManager) and {@code setGameTimeScale}
 * (:113-116, {@code World.setGlobalFloat}) are excluded; see the batch
 * contract deferrals.
 */
public final class DateTimeManager {

    // OpenMW apps/openmw/mwworld/globals.hpp:41-46 @ f4bec41
    public static final String S_DAYS_PASSED = "dayspassed";
    public static final String S_GAME_HOUR = "gamehour";
    public static final String S_DAY = "day";
    public static final String S_MONTH = "month";
    public static final String S_YEAR = "year";
    public static final String S_TIME_SCALE = "timescale";

    /** ESM {@code EpochTimeStamp} shape ({@code components/esm/defs.hpp:14-20}). */
    public static final class EpochTimeStamp {
        public float mGameHour;
        public int mDay;
        public int mMonth;
        public int mYear;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:64-74 @ f4bec41
    private int mDaysPassed = 0;
    private int mDay = 0;
    private int mMonth = 0;
    private int mYear = 0;
    private float mGameHour = 0.f;
    private float mGameTimeScale = 0.f;
    private float mSimulationTimeScale = 1.0f;
    private double mRenderingSimulationTime = 0.0;
    private double mSimulationTime = 0.0;
    private boolean mPaused = false;
    private final TreeSet<String> mPausedTags = new TreeSet<>();

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:17-48 @ f4bec41
    private static int getDaysPerMonth(int month) {
        switch (month) {
            case 0:
                return 31;
            case 1:
                return 28;
            case 2:
                return 31;
            case 3:
                return 30;
            case 4:
                return 31;
            case 5:
                return 30;
            case 6:
                return 31;
            case 7:
                return 31;
            case 8:
                return 30;
            case 9:
                return 31;
            case 10:
                return 30;
            case 11:
                return 31;
        }

        throw new IllegalArgumentException("month out of range");
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:53-64 @ f4bec41
    public void setup(float gameHour, int daysPassed, int day, int month, int year, float timeScale) {
        mGameHour = gameHour;
        mDaysPassed = daysPassed;
        mDay = day;
        mMonth = month;
        mYear = year;
        mGameTimeScale = timeScale;
        setSimulationTimeScale(1.0f);
        mPaused = false;
        mPausedTags.clear();
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:66-77 @ f4bec41
    private void setHour(double hour) {
        if (hour < 0)
            hour = 0;

        Duration duration = Duration.fromHours(hour);

        mGameHour = duration.getHours();

        int days = duration.getDays();
        if (days > 0)
            setDay(days + mDay);
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:79-106 @ f4bec41
    private void setDay(int day) {
        if (day < 1)
            day = 1;

        int month = mMonth;
        while (true) {
            int days = getDaysPerMonth(month);
            if (day <= days)
                break;

            if (month < 11) {
                ++month;
            } else {
                month = 0;
                mYear++;
            }

            day -= days;
        }

        mDay = day;
        mMonth = month;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:108-111 @ f4bec41
    public TimeStamp getTimeStamp() {
        return new TimeStamp(mGameHour, mDaysPassed);
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:118-126 @ f4bec41
    public EpochTimeStamp getEpochTimeStamp() {
        EpochTimeStamp timeStamp = new EpochTimeStamp();
        timeStamp.mGameHour = mGameHour;
        timeStamp.mDay = mDay;
        timeStamp.mMonth = mMonth;
        timeStamp.mYear = mYear;
        return timeStamp;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:128-144 @ f4bec41
    private void setMonth(int month) {
        if (month < 0)
            month = 0;

        int years = month / 12;
        month = month % 12;

        int days = getDaysPerMonth(month);
        if (mDay > days)
            mDay = days;

        mMonth = month;

        if (years > 0)
            mYear += years;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:146-160 @ f4bec41
    public void advanceTime(double hours) {
        hours += mGameHour;
        setHour(hours);

        int days = (int) (hours / 24);
        if (days > 0)
            mDaysPassed += days;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:186-212 @ f4bec41
    public void updateGlobalFloat(String name, float value) {
        if (S_GAME_HOUR.equals(name)) {
            setHour(value);
        } else if (S_DAY.equals(name)) {
            setDay((int) value);
        } else if (S_MONTH.equals(name)) {
            setMonth((int) value);
        } else if (S_YEAR.equals(name)) {
            mYear = (int) value;
        } else if (S_TIME_SCALE.equals(name)) {
            mGameTimeScale = value;
        } else if (S_DAYS_PASSED.equals(name)) {
            mDaysPassed = (int) value;
        }
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:214-240 @ f4bec41
    public void updateGlobalInt(String name, int value) {
        if (S_GAME_HOUR.equals(name)) {
            setHour((double) (float) value);
        } else if (S_DAY.equals(name)) {
            setDay(value);
        } else if (S_MONTH.equals(name)) {
            setMonth(value);
        } else if (S_YEAR.equals(name)) {
            mYear = value;
        } else if (S_TIME_SCALE.equals(name)) {
            mGameTimeScale = (float) value;
        } else if (S_DAYS_PASSED.equals(name)) {
            mDaysPassed = value;
        }
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:242-246 @ f4bec41
    public void setSimulationTimeScale(float scale) {
        mSimulationTimeScale = Math.max(0f, scale);
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp (setGameTimeScale) @ f4bec41
    public void setGameTimeScale(float scale) {
        mGameTimeScale = Math.max(0f, scale);
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:248-253 @ f4bec41
    public void unpause(String tag) {
        if (mPausedTags.contains(tag))
            mPausedTags.remove(tag);
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:28-28 @ f4bec41
    public double getGameTime() {
        return ((double) mDaysPassed * 24 + mGameHour) * 3600.0;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:29-29 @ f4bec41
    public float getGameTimeScale() {
        return mGameTimeScale;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:33-33 @ f4bec41
    public double getRenderingSimulationTime() {
        return mRenderingSimulationTime;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:34-34 @ f4bec41
    public void setRenderingSimulationTime(double t) {
        mRenderingSimulationTime = t;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:37-37 @ f4bec41
    public double getSimulationTime() {
        return mSimulationTime;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:38-38 @ f4bec41
    public void setSimulationTime(double t) {
        mSimulationTime = t;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:39-39 @ f4bec41
    public float getSimulationTimeScale() {
        return mSimulationTimeScale;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:43-43 @ f4bec41
    public boolean isPaused() {
        return mPaused;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:46-46 @ f4bec41
    public void pause(String tag) {
        mPausedTags.add(tag);
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:48-48 @ f4bec41
    public SortedSet<String> getPausedTags() {
        return Collections.unmodifiableSortedSet(mPausedTags);
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:64-74 @ f4bec41
    public int getDaysPassed() {
        return mDaysPassed;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:64-74 @ f4bec41
    public int getDay() {
        return mDay;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:64-74 @ f4bec41
    public int getMonth() {
        return mMonth;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:64-74 @ f4bec41
    public int getYear() {
        return mYear;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.hpp:64-74 @ f4bec41
    public float getGameHour() {
        return mGameHour;
    }
}
