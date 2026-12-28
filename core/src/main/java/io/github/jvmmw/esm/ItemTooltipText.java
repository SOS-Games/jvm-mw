package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Tooltip string builders and placement geometry, ported from
 * {@code ToolTips} (tooltips.cpp:321-336 position, 644-803 string
 * builders @ f4bec41) plus the ToolTipInfo defaults
 * (tooltips.hpp:18-49 @ f4bec41). Rendering (widgets, skins, hover
 * delay) belongs to the ui tooltip actor; this class owns only the
 * text values it consumes.
 *
 * <p>Prefixes stay OpenMW message keys ({@code #{sWeight}} and friends)
 * exactly as the mwclass builders pass them; duration units render as
 * English literals because Java has no localisation catalogue yet.
 * Widget tag markup (MyGUI TextIterator) is not applied: captions carry
 * the plain display name.</p>
 */
public final class ItemTooltipText {
    /**
     * ToolTipInfo (tooltips.hpp:18-49 @ f4bec41) with its constructor
     * defaults: imageSize 32, remainingEnchantCharge -1, wordWrap on.
     * Effects are EsmEffect lines (C++ SpellEffectList).
     */
    public static final class ToolTipInfo {
        public String caption = "";
        public String text = "";
        public String extra = "";
        public String icon = "";
        public int imageSize = 32;
        public String enchant = "";
        public int remainingEnchantCharge = -1;
        public int maxEnchantCharge = -1;
        public int enchantType = -1;
        public final List<EsmEffect> effects = new ArrayList<>();
        public final List<String> notes = new ArrayList<>();
        public boolean isPotion;
        public boolean isIngredient;
        public boolean wordWrap = true;
    }

    /** One stolen-item owner line input (tooltips.cpp:733-742 @ f4bec41). */
    public record StolenEntry(String ownerId, int count) {
    }

    /**
     * Resolved cell-ref fields for getCellRefString. {@code factionName}
     * empty falls back to the faction id; {@code rankName} empty falls
     * back to the numeric rank. Counts of Integer.MAX_VALUE mark legacy
     * savegame entries.
     */
    public record CellRefInfo(String owner, String factionId, String factionName,
                              int factionRank, String rankName, List<StolenEntry> stolen,
                              String globalVariable) {
    }

    /** Placement result (ToolTips::position, tooltips.cpp:321-336). */
    public record Position(int left, int top) {
    }

    private boolean fullHelp;

    public ItemTooltipText() {
    }

    /** toggleFullHelp (tooltips.cpp:805-809 @ f4bec41); starts false (tooltips.cpp:44). */
    public boolean toggleFullHelp() {
        fullHelp = !fullHelp;
        return fullHelp;
    }

    /** getFullHelp (tooltips.cpp:811-814 @ f4bec41). */
    public boolean getFullHelp() {
        return fullHelp;
    }

    /**
     * toString(float) (tooltips.cpp:644-653 @ f4bec41): two-decimal
     * format, trailing zeros then a trailing dot trimmed, so 1.00
     * becomes "1". Java's formatter rounds half-up where std::format
     * rounds the exact binary value; casual weights never sit on a
     * two-decimal halfway point.
     */
    public static String toString(float value) {
        String s = String.format(Locale.ROOT, "%.2f", value);
        while (!s.isEmpty() && s.charAt(s.length() - 1) == '0') {
            s = s.substring(0, s.length() - 1);
        }
        if (!s.isEmpty() && s.charAt(s.length() - 1) == '.') {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    /** toString(int) (tooltips.cpp:655-658 @ f4bec41). */
    public static String toString(int value) {
        return Integer.toString(value);
    }

    /** getWeightString (tooltips.cpp:660-665 @ f4bec41): zero weight prints nothing. */
    public static String getWeightString(float weight, String prefix) {
        if (weight == 0) {
            return "";
        }
        return "\n" + prefix + ": " + toString(weight);
    }

    /** getPercentString (tooltips.cpp:667-672 @ f4bec41): zero prints nothing. */
    public static String getPercentString(float value, String prefix) {
        if (value == 0) {
            return "";
        }
        return "\n" + prefix + ": " + toString(value * 100) + "%";
    }

    /** getValueString (tooltips.cpp:674-679 @ f4bec41): zero value prints nothing. */
    public static String getValueString(int value, String prefix) {
        if (value == 0) {
            return "";
        }
        return "\n" + prefix + ": " + value;
    }

    /** getMiscString (tooltips.cpp:681-686 @ f4bec41): empty text prints nothing. */
    public static String getMiscString(String text, String prefix) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return "\n" + prefix + ": " + text;
    }

    /** getCountString (tooltips.cpp:688-693 @ f4bec41): only a count of 1 prints nothing. */
    public static String getCountString(int value) {
        if (value == 1) {
            return "";
        }
        return " (" + value + ")";
    }

    /**
     * getSoulString (tooltips.cpp:695-707 @ f4bec41). {@code soulId} is
     * the gem's soul ref; {@code creatureName} is the resolved creature
     * name, null when the creature lookup misses, empty when the
     * creature record has no name (the id prints instead).
     */
    public static String getSoulString(String soulId, String creatureName) {
        if (soulId == null || soulId.isEmpty()) {
            return "";
        }
        if (creatureName == null) {
            return "";
        }
        if (creatureName.isEmpty()) {
            return " (" + soulId + ")";
        }
        return " (" + creatureName + ")";
    }

    /**
     * getCellRefString (tooltips.cpp:709-746 @ f4bec41) in assembly
     * order: owner, owner faction and rank (rank only at rank >= 0;
     * rank 0 with an empty rank name prints nothing because
     * getValueString suppresses zero), stolen-from lines, global.
     */
    public static String getCellRefString(CellRefInfo info) {
        if (info == null) {
            return "";
        }
        StringBuilder ret = new StringBuilder();
        ret.append(getMiscString(info.owner(), "Owner"));
        String factionId = info.factionId() == null ? "" : info.factionId();
        if (!factionId.isEmpty()) {
            String factionName = info.factionName() == null || info.factionName().isEmpty()
                ? factionId : info.factionName();
            ret.append(getMiscString(factionName, "Owner Faction"));
            if (info.factionRank() >= 0) {
                String rankName = info.rankName() == null ? "" : info.rankName();
                if (rankName.isEmpty()) {
                    ret.append(getValueString(info.factionRank(), "Rank"));
                } else {
                    ret.append(getMiscString(rankName, "Rank"));
                }
            }
        }
        if (info.stolen() != null) {
            for (StolenEntry owner : info.stolen()) {
                if (owner.count() == Integer.MAX_VALUE) {
                    ret.append("\nStolen from ").append(owner.ownerId());
                } else {
                    ret.append("\nStolen ").append(owner.count()).append(" from ").append(owner.ownerId());
                }
            }
        }
        ret.append(getMiscString(info.globalVariable(), "Global"));
        return ret.toString();
    }

    /**
     * getDurationString (tooltips.cpp:748-803 @ f4bec41): the two
     * largest units, truncated. A year is 365 days while the month
     * divisor is 30 days inside the remainder, exactly as the C++
     * ladder computes. Units render as English literals joined by
     * spaces (no localisation catalogue yet).
     */
    public static String getDurationString(float duration, String prefix) {
        StringBuilder ret = new StringBuilder(prefix).append(": ");
        if (duration < 1f) {
            ret.append(durationUnit(0, "second"));
            return ret.toString();
        }
        final int secondsPerMinute = 60;
        final int secondsPerHour = secondsPerMinute * 60;
        final int secondsPerDay = secondsPerHour * 24;
        final int secondsPerMonth = secondsPerDay * 30;
        final int secondsPerYear = secondsPerDay * 365;
        int fullDuration = (int) duration;
        int units = 0;
        int years = fullDuration / secondsPerYear;
        int months = fullDuration % secondsPerYear / secondsPerMonth;
        int days = fullDuration % secondsPerYear % secondsPerMonth / secondsPerDay;
        int hours = fullDuration % secondsPerDay / secondsPerHour;
        int minutes = fullDuration % secondsPerHour / secondsPerMinute;
        int seconds = fullDuration % secondsPerMinute;
        if (years != 0) {
            units++;
            appendUnit(ret, years, "year");
        }
        if (months != 0) {
            units++;
            appendUnit(ret, months, "month");
        }
        if (units < 2 && days != 0) {
            units++;
            appendUnit(ret, days, "day");
        }
        if (units < 2 && hours != 0) {
            units++;
            appendUnit(ret, hours, "hour");
        }
        if (units >= 2) {
            return ret.toString();
        }
        if (minutes != 0) {
            appendUnit(ret, minutes, "minute");
        }
        if (seconds != 0) {
            appendUnit(ret, seconds, "second");
        }
        return ret.toString();
    }

    private static String durationUnit(int count, String singular) {
        return count + " " + singular + (count == 1 ? "" : "s");
    }

    private static void appendUnit(StringBuilder ret, int count, String singular) {
        if (ret.length() > 0 && ret.charAt(ret.length() - 1) != ' ') {
            ret.append(' ');
        }
        ret.append(durationUnit(count, singular));
    }

    /**
     * Enchant-type caption line (tooltips.cpp:429-437 @ f4bec41), for
     * the rendering actor to append to the text block.
     */
    public static String enchantCastLine(int enchantType) {
        return switch (enchantType) {
            case EsmEnchantment.CAST_ONCE -> "\n#{sItemCastOnce}";
            case EsmEnchantment.WHEN_STRIKES -> "\n#{sItemCastWhenStrikes}";
            case EsmEnchantment.WHEN_USED -> "\n#{sItemCastWhenUsed}";
            case EsmEnchantment.CONSTANT_EFFECT -> "\n#{sItemCastConstant}";
            default -> "";
        };
    }

    /**
     * position (tooltips.cpp:321-336 @ f4bec41): 32px below the anchor,
     * shifted left proportionally to the mouse x over the viewport,
     * clamped at the right edge, flipped above the mouse (8px gap) when
     * it would cross the bottom. C++ reads the live mouse position;
     * both coordinates arrive as parameters here.
     */
    public static Position position(int x, int y, int width, int height,
                                    int viewWidth, int viewHeight, int mouseX, int mouseY) {
        int left = x - (int) ((float) mouseX / (float) viewWidth * (float) width);
        int top = y + 32;
        if (left + width > viewWidth) {
            left = viewWidth - width;
        }
        if (top + height > viewHeight) {
            top = mouseY - height - 8;
        }
        return new Position(left, top);
    }

    /**
     * Resolved inputs buildText cannot read off EsmObject yet: icon
     * path (no record field), soul resolution, live enchant charge,
     * full-help state and cell-ref fields, gold/key misc flags, live
     * item health, skill-adjusted armor rating and armor type text,
     * and ingredient effect lines. {@code effectLines} null falls back
     * to the record's own potion effects.
     */
    public record BuildInputs(String icon, String soulId, String soulCreatureName,
                              float enchantCharge, boolean fullHelp, CellRefInfo cellRef,
                              String scriptId, boolean gold, boolean key,
                              boolean hasItemHealth, int itemHealth, int armorRating,
                              String armorTypeText, List<EsmEffect> effectLines,
                              float maxEnchantCharge, int enchantType) {
        public static final BuildInputs EMPTY = new BuildInputs(
            "", "", null, -1f, false, null, "", false, false, false, 0, 0, "", null, -1f, -1);
    }

    /**
     * Builds the ToolTipInfo text block for one item from its record
     * and resolved inputs, following the mwclass getToolTipInfo
     * skeleton verified at misc.cpp:135-171, potion.cpp:89-121,
     * armor.cpp:229-291, and the weapon condition line
     * (weapon.cpp:206-211 @ f4bec41). Per-class bespoke lines that need
     * inputs Java does not have (weapon damage/skill lines, reach and
     * speed settings, clothing/book/light specifics) are not emitted;
     * the integrator supplies them when those inputs land. The leading
     * newline conventions are kept; the rendering actor strips the
     * first newline as createToolTip does (tooltips.cpp:416-420).
     */
    public static ToolTipInfo buildText(EsmObject obj, int count, BuildInputs inputs) {
        BuildInputs in = inputs == null ? BuildInputs.EMPTY : inputs;
        ToolTipInfo info = new ToolTipInfo();
        info.icon = in.icon() == null ? "" : in.icon();
        String rec = obj == null || obj.rec == null ? "" : obj.rec;
        String name = obj == null || obj.name == null ? "" : obj.name;
        info.caption = name + getCountString(count);
        if ("MISC".equals(rec)) {
            info.caption += getSoulString(in.soulId(), in.soulCreatureName());
        }

        StringBuilder text = new StringBuilder();
        if (obj != null) {
            switch (rec) {
                case "ALCH" -> {
                    // Potion prints weight directly, even zero (potion.cpp:100).
                    text.append("\n#{sWeight}: ").append(toString(obj.weight));
                    text.append(getValueString(obj.value, "#{sValue}"));
                    info.isPotion = true;
                    info.effects.addAll(in.effectLines() != null ? in.effectLines() : obj.effects);
                }
                case "ARMO" -> {
                    text.append("\n#{sArmorRating}: ").append(toString(in.armorRating()));
                    text.append("\n#{sCondition}: ").append(toString(in.itemHealth()))
                        .append("/").append(toString(obj.armorHealth));
                    String typeText = in.armorTypeText() == null ? "" : in.armorTypeText();
                    if (!typeText.isEmpty()) {
                        text.append("\n#{sWeight}: ").append(toString(obj.weight))
                            .append(" (").append(typeText).append(")");
                    }
                    text.append(getValueString(obj.value, "#{sValue}"));
                }
                case "INGR" -> {
                    info.isIngredient = true;
                    text.append(getWeightString(obj.weight, "#{sWeight}"));
                    text.append(getValueString(obj.value, "#{sValue}"));
                    if (in.effectLines() != null) {
                        info.effects.addAll(in.effectLines());
                    }
                }
                case "MISC" -> {
                    text.append(getWeightString(obj.weight, "#{sWeight}"));
                    if (!in.gold() && !in.key()) {
                        text.append(getValueString(obj.value, "#{sValue}"));
                    }
                }
                case "WEAP" -> {
                    if (in.hasItemHealth()) {
                        text.append("\n#{sCondition}: ").append(toString(in.itemHealth()))
                            .append("/").append(toString(obj.weaponHealth));
                    }
                    text.append(getWeightString(obj.weight, "#{sWeight}"));
                    text.append(getValueString(obj.value, "#{sValue}"));
                }
                default -> {
                    text.append(getWeightString(obj.weight, "#{sWeight}"));
                    text.append(getValueString(obj.value, "#{sValue}"));
                }
            }
            if (obj.enchantId != null && !obj.enchantId.isEmpty()) {
                info.enchant = obj.enchantId;
                info.remainingEnchantCharge = (int) in.enchantCharge();
                info.maxEnchantCharge = (int) in.maxEnchantCharge();
                info.enchantType = in.enchantType();
            }
        }
        if (in.fullHelp()) {
            info.extra += getCellRefString(in.cellRef());
            info.extra += getMiscString(in.scriptId(), "Script");
        }
        info.text = text.toString();
        return info;
    }
}
