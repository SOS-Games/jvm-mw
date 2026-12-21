package io.github.jvmmw.render;

import io.github.jvmmw.fallback.FallbackMap;

/**
 * Pure moon math: rise/set angles, phase, shadow blend, and hourly
 * alpha for Masser and Secunda. Literal port of the upstream model;
 * drawing lives in {@link SkyMoon} (batch next23 slice 2).
 */
// OpenMW apps/openmw/mwworld/weather.hpp:263-294 @ f4bec41 (fields)
// OpenMW apps/openmw/mwworld/weather.cpp:359-596 @ f4bec41 (model)
public final class MoonModel {
    // OpenMW apps/openmw/mwrender/skyutil.hpp:88-99 @ f4bec41 (order)
    public enum Phase {
        Full,
        WaningGibbous,
        ThirdQuarter,
        WaningCrescent,
        New,
        WaxingCrescent,
        FirstQuarter,
        WaxingGibbous,
        Unspecified
    }

    /** One frame of moon state (skyutil.hpp MoonState @ f4bec41). */
    public static final class MoonState {
        public final float rotationFromHorizon;
        public final float rotationFromNorth;
        public final Phase phase;
        public final float shadowBlend;
        public final float moonAlpha;

        MoonState(float rotationFromHorizon, float rotationFromNorth, Phase phase,
                float shadowBlend, float moonAlpha) {
            this.rotationFromHorizon = rotationFromHorizon;
            this.rotationFromNorth = rotationFromNorth;
            this.phase = phase;
            this.shadowBlend = shadowBlend;
            this.moonAlpha = moonAlpha;
        }
    }

    private final float fadeInStart;
    private final float fadeInFinish;
    private final float fadeOutStart;
    private final float fadeOutFinish;
    private final float axisOffset;
    private final float speed;
    private final float dailyIncrement;
    private final float fadeStartAngle;
    private final float fadeEndAngle;
    private final float moonShadowEarlyFadeAngle;

    // OpenMW apps/openmw/mwworld/weather.cpp:359-381 @ f4bec41.
    public MoonModel(float fadeInStart, float fadeInFinish, float fadeOutStart, float fadeOutFinish,
            float axisOffset, float speed, float dailyIncrement, float fadeStartAngle, float fadeEndAngle,
            float moonShadowEarlyFadeAngle) {
        this.fadeInStart = fadeInStart;
        this.fadeInFinish = fadeInFinish;
        this.fadeOutStart = fadeOutStart;
        this.fadeOutFinish = fadeOutFinish;
        this.axisOffset = axisOffset;
        this.fadeStartAngle = fadeStartAngle;
        this.fadeEndAngle = fadeEndAngle;
        this.moonShadowEarlyFadeAngle = moonShadowEarlyFadeAngle;
        // Reverse-engineered minimum speed (weather.cpp:373-376).
        this.speed = Math.max(speed, 180.0f / 23.0f / 15.0f);
        this.dailyIncrement = dailyIncrement % 24.0f;
    }

    /**
     * Fallback-backed factory (weather.cpp:383-403 @ f4bec41).
     * DIFFERS: upstream getFloat returns 0 for an absent key; baked
     * openmw.cfg defaults keep moons sane before seeding (same
     * pattern as {@code SkyClouds.cloudSpeed()}).
     */
    public static MoonModel fromFallback(String name) {
        boolean masser = "Masser".equals(name);
        String p = "Moons_" + name + "_";
        return new MoonModel(
            FallbackMap.f(p + "Fade_In_Start", 14f),
            FallbackMap.f(p + "Fade_In_Finish", 15f),
            FallbackMap.f(p + "Fade_Out_Start", 7f),
            FallbackMap.f(p + "Fade_Out_Finish", 10f),
            FallbackMap.f(p + "Axis_Offset", masser ? 35f : 50f),
            FallbackMap.f(p + "Speed", masser ? 0.5f : 0.6f),
            FallbackMap.f(p + "Daily_Increment", masser ? 1f : 1.2f),
            FallbackMap.f(p + "Fade_Start_Angle", 50f),
            FallbackMap.f(p + "Fade_End_Angle", masser ? 40f : 30f),
            FallbackMap.f(p + "Moon_Shadow_Early_Fade_Angle", 0.5f));
    }

    /** Moons_<name>_Size baked defaults (openmw.cfg:505,516 @ f4bec41). */
    public static float sizeFromFallback(String name, float dflt) {
        return FallbackMap.f("Moons_" + name + "_Size", dflt);
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:405-414 @ f4bec41.
    MoonState calculateState(int gameDay, float gameHour) {
        float rotationFromHorizon = angle(gameDay, gameHour);
        return new MoonState(rotationFromHorizon, axisOffset,
            phase(gameDay, gameHour), shadowBlend(rotationFromHorizon),
            earlyMoonShadowAlpha(rotationFromHorizon) * hourlyAlpha(gameHour));
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:416-463 @ f4bec41.
    float angle(int gameDay, float gameHour) {
        float moonRiseHourToday = moonRiseHour(gameDay);
        float moonRiseAngleToday = 0.0f;
        if (gameHour < moonRiseHourToday) {
            float moonRiseHourYesterday = moonRiseHourToday - dailyIncrement;
            if (moonRiseHourYesterday < 24.0f) {
                float moonShadowEarlyFadeAngle1 = fadeEndAngle - moonShadowEarlyFadeAngle;
                float timeToVisible = moonShadowEarlyFadeAngle1 / rotation(1.0f);
                float cycleOffset = moonRiseHourYesterday + timeToVisible > 24.0f ? dailyIncrement : 0.0f;
                float moonRiseAngleYesterday = rotation(24.0f - (moonRiseHourYesterday + cycleOffset));
                if (moonRiseAngleYesterday < 180.0f) {
                    moonRiseAngleToday = rotation(gameHour) + moonRiseAngleYesterday;
                }
            }
        } else {
            moonRiseAngleToday = rotation(gameHour - moonRiseHourToday);
        }
        if (moonRiseAngleToday >= 180.0f) {
            moonRiseAngleToday = 0.0f;
        }
        return moonRiseAngleToday;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:465-482 @ f4bec41.
    float moonPhaseHour(int gameDay) {
        if (!isVisible(gameDay, 0.0f)) {
            return 0.0f;
        } else {
            float moonShadowEarlyFadeAngle2 = (180.0f - fadeEndAngle) + moonShadowEarlyFadeAngle;
            float midnightAngle = angle(gameDay, 0.0f);
            return ((moonShadowEarlyFadeAngle2 - midnightAngle) / rotation(1.0f)) + Math.max(dailyIncrement, 0.0f);
        }
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:484-503 @ f4bec41.
    float moonRiseHour(int gameDay) {
        if (dailyIncrement == 0.0f) {
            return 0.0f;
        }
        final int startDay = 16;
        float incrementOffset = (24.0f - Math.abs(24.0f / dailyIncrement))
            * (float) Math.floor((gameDay + startDay) / 24.0f);
        return dailyIncrement + ((gameDay - 1 + startDay - incrementOffset) * dailyIncrement) % 24.0f;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:505-511 @ f4bec41.
    float rotation(float hours) {
        return 15.0f * speed * hours;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:513-523 @ f4bec41.
    Phase phase(int gameDay, float gameHour) {
        if (gameHour < moonPhaseHour(gameDay)) {
            return Phase.values()[(gameDay / 3) % 8];
        } else {
            return Phase.values()[((gameDay + 1) / 3) % 8];
        }
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:525-529 @ f4bec41.
    boolean isVisible(int gameDay, float gameHour) {
        return hourlyAlpha(gameHour) > 0.f && earlyMoonShadowAlpha(angle(gameDay, gameHour)) > 0.f;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:531-552 @ f4bec41.
    float shadowBlend(float angle) {
        float fadeAngle = fadeStartAngle - fadeEndAngle;
        float fadeEndAngle2 = 180.0f - fadeEndAngle;
        float fadeStartAngle2 = 180.0f - fadeStartAngle;
        if ((angle >= fadeEndAngle) && (angle < fadeStartAngle)) {
            return (angle - fadeEndAngle) / fadeAngle;
        } else if ((angle >= fadeStartAngle) && (angle < fadeStartAngle2)) {
            return 1.0f;
        } else if ((angle >= fadeStartAngle2) && (angle < fadeEndAngle2)) {
            return (fadeEndAngle2 - angle) / fadeAngle;
        } else {
            return 0.0f;
        }
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:554-575 @ f4bec41.
    float hourlyAlpha(float gameHour) {
        final float oneMinute = 0.0167f;
        float adjustedFadeOutFinish = fadeOutFinish - oneMinute;
        if ((gameHour >= fadeOutStart) && (gameHour < adjustedFadeOutFinish)) {
            return (adjustedFadeOutFinish - gameHour) / (adjustedFadeOutFinish - fadeOutStart);
        } else if ((gameHour >= adjustedFadeOutFinish) && (gameHour < fadeInStart)) {
            return 0.0f;
        } else if ((gameHour >= fadeInStart) && (gameHour < fadeInFinish)) {
            return (gameHour - fadeInStart) / (fadeInFinish - fadeInStart);
        } else {
            return 1.0f;
        }
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:577-596 @ f4bec41.
    float earlyMoonShadowAlpha(float angle) {
        float moonShadowEarlyFadeAngle1 = fadeEndAngle - moonShadowEarlyFadeAngle;
        float fadeEndAngle2 = 180.0f - fadeEndAngle;
        float moonShadowEarlyFadeAngle2 = fadeEndAngle2 + moonShadowEarlyFadeAngle;
        if ((angle >= moonShadowEarlyFadeAngle1) && (angle < fadeEndAngle)) {
            return (angle - moonShadowEarlyFadeAngle1) / moonShadowEarlyFadeAngle;
        } else if ((angle >= fadeEndAngle) && (angle < fadeEndAngle2)) {
            return 1.0f;
        } else if ((angle >= fadeEndAngle2) && (angle < moonShadowEarlyFadeAngle2)) {
            return (moonShadowEarlyFadeAngle2 - angle) / moonShadowEarlyFadeAngle;
        } else {
            return 0.0f;
        }
    }

    // OpenMW apps/openmw/mwrender/skyutil.cpp:933-956 @ f4bec41.
    public static int phaseInt(Phase phase) {
        switch (phase) {
            case New:
                return 0;
            case WaxingCrescent:
                return 1;
            case WaningCrescent:
                return 1;
            case FirstQuarter:
                return 2;
            case ThirdQuarter:
                return 2;
            case WaxingGibbous:
                return 3;
            case WaningGibbous:
                return 3;
            case Full:
                return 4;
            default:
                return 0;
        }
    }

    // OpenMW apps/openmw/mwrender/skyutil.cpp:958-1016 @ f4bec41.
    public static String phaseTextureName(boolean masser, Phase phase) {
        String textureName = "textures/tx_" + (masser ? "masser_" : "secunda_");
        switch (phase) {
            case New:
                textureName += "new";
                break;
            case WaxingCrescent:
                textureName += "one_wax";
                break;
            case FirstQuarter:
                textureName += "half_wax";
                break;
            case WaxingGibbous:
                textureName += "three_wax";
                break;
            case WaningCrescent:
                textureName += "one_wan";
                break;
            case ThirdQuarter:
                textureName += "half_wan";
                break;
            case WaningGibbous:
                textureName += "three_wan";
                break;
            case Full:
                textureName += "full";
                break;
            default:
                break;
        }
        return textureName + ".dds";
    }

    // OpenMW apps/openmw/mwrender/skyutil.cpp:1006-1015 @ f4bec41.
    public static String circleMaskTextureName(boolean masser) {
        return masser ? "textures/tx_mooncircle_full_m.dds" : "textures/tx_mooncircle_full_s.dds";
    }
}
