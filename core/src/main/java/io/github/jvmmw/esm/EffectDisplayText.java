package io.github.jvmmw.esm;

import java.util.Locale;
import java.util.function.Function;

/**
 * MDT magnitude formatting plus the duration suffix builder.
 * Ported from mwgui/spellicons.cpp (printEffectMagnitude) and
 * mwgui/tooltips.cpp (getDurationString). Per the batch plan
 * Section 2.4 this file is only the magnitude-format helper the
 * plumbing EffectLine delegates to; the GMST unit strings have
 * no Java table yet, so callers supply them (or take the GMST
 * keys from unitKey).
 */
public final class EffectDisplayText {
    /** Magnitude display types (loadmgef.hpp:63-71 @ f4bec41). */
    public static final int MDT_NONE = 0;
    public static final int MDT_FEET = 1;
    public static final int MDT_LEVEL = 2;
    public static final int MDT_PERCENTAGE = 3;
    public static final int MDT_POINTS = 4;
    public static final int MDT_TIMES_INT = 5;

    /**
     * GMST string keys by display type (spellicons.cpp:70-80
     * @ f4bec41). Level and Points pick singular or plural by
     * magnitude; None has no key and returns null.
     */
    public static String unitKey(int displayType, int magnitude) {
        switch (displayType) {
            case MDT_TIMES_INT:
                return "sXTimesINT";
            case MDT_PERCENTAGE:
                return "sPercent";
            case MDT_FEET:
                return "sFeet";
            case MDT_LEVEL:
                return magnitude > 1 ? "sLevels" : "sLevel";
            case MDT_POINTS:
                return magnitude > 1 ? "sPoints" : "sPoint";
            default:
                return null;
        }
    }

    /**
     * Numeric magnitude text before the unit. OpenMW
     * spellicons.cpp:50-68 @ f4bec41 (printEffectMagnitude): none
     * gives empty text; TimesInt prints a space then the value
     * over ten with one decimal; the rest print ": N" plus a
     * trailing space except percentages. The source magnitude
     * truncates toward zero to int first, as in OpenMW.
     */
    public static String formatMagnitude(float srcMagnitude, int displayType) {
        if (displayType == MDT_NONE) {
            return "";
        }
        int magnitude = (int) srcMagnitude;
        if (displayType == MDT_TIMES_INT) {
            return " " + String.format(Locale.ROOT, "%.1f", magnitude / 10.0f);
        }
        String result = ": " + magnitude;
        if (displayType != MDT_PERCENTAGE) {
            result += ' ';
        }
        return result;
    }

    /**
     * Full magnitude text with the unit resolved through the
     * caller's GMST-string lookup (spellicons.cpp:82 @ f4bec41).
     * A missing unit resolves to empty, matching an absent GMST.
     */
    public static String magnitudeText(float srcMagnitude, int displayType, Function<String, String> unitText) {
        if (displayType == MDT_NONE) {
            return "";
        }
        int magnitude = (int) srcMagnitude;
        String unit = unitText == null ? "" : unitText.apply(unitKey(displayType, magnitude));
        return formatMagnitude(srcMagnitude, displayType) + (unit == null ? "" : unit);
    }

    /**
     * Duration suffix text. OpenMW tooltips.cpp:748-803
     * @ f4bec41 (getDurationString) decomposed the same way:
     * prefix plus ": ", sub-second reads 0 seconds, then at most
     * two leading units from years/months/days/hours, then
     * minutes and seconds while under two units. Unit words are
     * plain English here; OpenMW resolves them through l10n,
     * which Java has no table for yet.
     */
    public static String durationString(float durationSeconds, String prefix) {
        StringBuilder ret = new StringBuilder(prefix == null ? "" : prefix);
        ret.append(": ");
        if (durationSeconds < 1f) {
            ret.append("0 seconds");
            return ret.toString();
        }
        int secondsPerMinute = 60;
        int secondsPerHour = secondsPerMinute * 60;
        int secondsPerDay = secondsPerHour * 24;
        int secondsPerMonth = secondsPerDay * 30;
        int secondsPerYear = secondsPerDay * 365;
        int full = (int) durationSeconds;
        int units = 0;
        int years = full / secondsPerYear;
        int months = full % secondsPerYear / secondsPerMonth;
        int days = full % secondsPerYear % secondsPerMonth / secondsPerDay;
        int hours = full % secondsPerDay / secondsPerHour;
        int minutes = full % secondsPerHour / secondsPerMinute;
        int seconds = full % secondsPerMinute;
        if (years != 0) {
            units++;
            ret.append(years).append(" years");
        }
        if (months != 0) {
            units++;
            appendUnit(ret, units, months, "months");
        }
        if (units < 2 && days != 0) {
            units++;
            appendUnit(ret, units, days, "days");
        }
        if (units < 2 && hours != 0) {
            units++;
            appendUnit(ret, units, hours, "hours");
        }
        if (units >= 2) {
            return ret.toString();
        }
        if (minutes != 0) {
            units++;
            appendUnit(ret, units, minutes, "minutes");
        }
        if (seconds != 0) {
            units++;
            appendUnit(ret, units, seconds, "seconds");
        }
        return ret.toString();
    }

    private static void appendUnit(StringBuilder ret, int unitsSoFar, int value, String word) {
        if (unitsSoFar > 1) {
            ret.append(' ');
        }
        ret.append(value).append(' ').append(word);
    }
}
