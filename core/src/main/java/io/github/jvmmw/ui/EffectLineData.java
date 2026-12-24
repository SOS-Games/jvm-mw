package io.github.jvmmw.ui;

/**
 * Plain spell-effect line inputs for {@link EffectLine}: effect
 * params, magic-effect info, and resolved display strings.
 * Game builders fill these from ESM and magic data, and the
 * composer reads them back.
 */
public final class EffectLineData {

    private EffectLineData() {
    }

    /** -1 magn/range/duration means unavailable; ids are effect indices, 0 = none. */
    public record Params(int effectId, int skill, int attribute, int magnMin, int magnMax, int range,
                         int duration, int area, boolean noTarget, boolean isConstant, boolean noMagnitude,
                         boolean known) {
        /** Constructor defaults: magnitudes/range/duration -1, area 0, known true, display flags false. */
        public static Params defaults() {
            return new Params(0, 0, 0, -1, -1, -1, -1, 0, false, false, false, true);
        }
    }

    /** Magic-effect inputs for one line: display name, flags, display type, target names (null = none). */
    public record MagicEffectInfo(int effectId, String name, int flags, int displayType, String skillName,
                                  String attributeName) {
    }

    /** Resolved display strings, one field per word the composer needs. */
    public record Strings(String absorb, String damage, String drain, String fortify, String restore,
                          String point, String points, String percent, String feet, String level, String levels,
                          String to, String second, String seconds, String timesInt, String forMagic,
                          String onWord, String rangeSelf, String rangeTouch, String rangeTarget) {
    }
}
