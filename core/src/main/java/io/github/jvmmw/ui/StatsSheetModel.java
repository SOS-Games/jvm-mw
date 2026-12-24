package io.github.jvmmw.ui;

import io.github.jvmmw.actor.PlayerStats;
import io.github.jvmmw.esm.SkillRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure character-sheet snapshot builder (no Scene2D types): identity,
 * vitals, attributes, level detail, major/minor/misc skill groups,
 * factions, sign, reputation, and bounty as plain lines. Ports the
 * data half of StatsWindow::onFrame/updateSkillArea and
 * ReviewDialog::updateSkillArea (statswindow.cpp @ f4bec41). Values
 * truncate toward zero like the C++ static_cast&lt;int&gt; captions;
 * MyGUI colour tags are dropped because lines carry no markup.
 */
public final class StatsSheetModel {
    // Default GMST caption strings (statswindow.cpp:500, 555-562,
    // 606, 678 @ f4bec41); a string store replaces them later.
    public static final String TITLE_MAJOR = "Major Skills";
    public static final String TITLE_MINOR = "Minor Skills";
    public static final String TITLE_MISC = "Misc Skills";
    public static final String TITLE_FACTION = "Faction";
    public static final String TITLE_SIGN = "Sign";
    public static final String TEXT_EXPELLED = "Expelled";
    public static final String TEXT_NEXT_RANK = "Next Rank";
    public static final String TEXT_FAVORITE_SKILLS = "Favorite Skills";
    public static final String TEXT_NEED_ONE_SKILL_AT = "Need one skill at";
    public static final String TEXT_AND = "and";
    public static final String TEXT_NEED_TWO_SKILLS_AT = "two skills at";

    /** One skill row as the sheet reads it; requirement comes from SkillRules. */
    public record SkillRow(String id, String name, float modified, float base,
                           float progress, float requirement, boolean known) {
    }

    /** One faction row; rankNames are index 0..n rank captions. */
    public record FactionRow(String id, String name, boolean hidden, boolean expelled,
                             int rank, List<String> rankNames,
                             String attribute1Name, int attribute1Requirement,
                             String attribute2Name, int attribute2Requirement,
                             List<String> favoriteSkillNames,
                             int primarySkillRequirement, int favouredSkillRequirement) {
    }

    /** Snapshot inputs; unset fields stay empty or zero. */
    public static final class Input {
        public String playerName = "";
        public String raceName = "";
        public String className = "";
        public String birthSignName = "";
        public float health;
        public float maxHealth;
        public float magicka;
        public float maxMagicka;
        public float fatigue;
        public float maxFatigue;
        public int[] attributeModified = new int[0];
        public String[] attributeNames = PlayerStats.ATTRIBUTE_NAMES.clone();
        public int[] attributeBases = new int[0];
        public int[] attributeMultipliers = new int[0];
        public List<String> majorSkillIds = List.of();
        public List<String> minorSkillIds = List.of();
        public List<String> miscSkillIds = List.of();
        public final Map<String, SkillRow> skillValues = new LinkedHashMap<>();
        public List<FactionRow> factions = List.of();
        public int reputation;
        public int bounty;
        public int levelProgress;
        /** Absolute level (LevelText, statswindow.cpp:219-232 @ f4bec41); 0 = unset. */
        public int level;
    }

    private StatsSheetModel() {
    }

    // statswindow.cpp:317-327 @ f4bec41 (configureSkills): misc skills
    // are the store skills in neither the major nor the minor list,
    // in store order. Lists compare case-insensitively (RefIds).
    public static List<String> miscSkillIds(List<String> allSkillIds, List<String> major, List<String> minor) {
        Set<String> listed = new HashSet<>();
        if (major != null) {
            for (String id : major) {
                listed.add(lower(id));
            }
        }
        if (minor != null) {
            for (String id : minor) {
                listed.add(lower(id));
            }
        }
        List<String> misc = new ArrayList<>();
        if (allSkillIds != null) {
            for (String id : allSkillIds) {
                if (!listed.contains(lower(id))) {
                    misc.add(id);
                }
            }
        }
        return misc;
    }

    // statswindow.cpp:247 @ f4bec41 (setSkillProgress): percent of
    // the requirement, rounded half up by the +0.5f term. A zero
    // requirement displays 0 (C++ casts an infinite float).
    public static int skillProgressPercent(float progress, float requirement) {
        if (requirement <= 0f) {
            return 0;
        }
        return (int) (progress / requirement * 100f + 0.5f);
    }

    // statswindow.cpp:184-193 @ f4bec41 (setValue DynamicStat) with
    // :150-161 (setBar): current truncates to int and clamps at 0
    // except fatigue, which may go negative.
    public static String barLine(String label, float current, float max, boolean clampCurrent) {
        int cur = (int) current;
        if (clampCurrent) {
            cur = Math.max(0, cur);
        }
        return label + " " + cur + "/" + (int) max;
    }

    // statswindow.cpp:340-354 @ f4bec41 (onFrame detail): one
    // "Name xN" line per attribute whose 100-capped multiplier
    // exceeds 1, in attribute order.
    public static List<String> levelDetailLines(String[] attributeNames, int[] bases, int[] multipliers) {
        List<String> lines = new ArrayList<>();
        if (attributeNames == null || bases == null || multipliers == null) {
            return lines;
        }
        int count = Math.min(attributeNames.length, Math.min(bases.length, multipliers.length));
        for (int i = 0; i < count; i++) {
            int mult = Math.min(multipliers[i], 100 - bases[i]);
            if (mult > 1) {
                lines.add(attributeNames[i] + " x" + mult);
            }
        }
        return lines;
    }

    // statswindow.cpp:360-368 @ f4bec41: "progress/iLevelUpTotal".
    public static String levelProgressLine(int progress) {
        return progress + "/" + SkillRules.LEVEL_UP_TOTAL;
    }

    // statswindow.cpp:612-664 @ f4bec41 (faction text, tags dropped):
    // name, expelled or current rank, then next-rank requirements.
    public static List<String> factionLines(FactionRow faction) {
        List<String> lines = new ArrayList<>();
        if (faction == null || faction.hidden()) {
            return lines;
        }
        lines.add(faction.name() == null ? "" : faction.name());
        if (faction.expelled()) {
            lines.add(TEXT_EXPELLED);
            return lines;
        }
        List<String> ranks = faction.rankNames() == null ? List.of() : faction.rankNames();
        int rank = Math.max(0, faction.rank());
        if (rank < ranks.size() && ranks.get(rank) != null) {
            lines.add(ranks.get(rank));
        }
        if (rank + 1 < ranks.size() && ranks.get(rank + 1) != null && !ranks.get(rank + 1).isEmpty()) {
            lines.add(TEXT_NEXT_RANK + " " + ranks.get(rank + 1));
            lines.add((faction.attribute1Name() == null ? "" : faction.attribute1Name())
                + ": " + faction.attribute1Requirement() + ", "
                + (faction.attribute2Name() == null ? "" : faction.attribute2Name())
                + ": " + faction.attribute2Requirement());
            lines.add(TEXT_FAVORITE_SKILLS);
            List<String> favorites = faction.favoriteSkillNames() == null
                ? List.of() : faction.favoriteSkillNames();
            lines.add(String.join(", ", favorites));
            String need = "";
            if (faction.primarySkillRequirement() > 0) {
                need = TEXT_NEED_ONE_SKILL_AT + " " + faction.primarySkillRequirement();
            }
            if (faction.favouredSkillRequirement() > 0) {
                String favoured = TEXT_NEED_TWO_SKILLS_AT + " " + faction.favouredSkillRequirement();
                need = need.isEmpty() ? favoured : need + " " + TEXT_AND + " " + favoured;
            }
            if (!need.isEmpty()) {
                lines.add(need);
            }
        }
        return lines;
    }

    // statswindow.cpp:253-310 @ f4bec41 (setValue SkillValue caption
    // half): modified truncates to int; progress shows only below
    // base 100.
    public static String skillLine(SkillRow skill) {
        StringBuilder line = new StringBuilder();
        line.append(skill.name() == null ? "" : skill.name());
        line.append(' ').append((int) skill.modified());
        if (skill.base() < 100f) {
            line.append(' ').append(skillProgressPercent(skill.progress(), skill.requirement())).append("/100");
        }
        return line.toString();
    }

    /**
     * statswindow.cpp:541-715 @ f4bec41 (updateSkillArea) plus the
     * onFrame level detail (:332-382): identity, vitals, attributes,
     * level progress and detail, skill groups (unknown or unvalued
     * skills skipped per :506-514), factions, sign, reputation, and
     * bounty, in sheet order.
     */
    public static List<String> build(Input input) {
        if (input == null) {
            return new ArrayList<>();
        }
        return build(toSheetData(input));
    }

    /**
     * Same sheet lines from the plain sheet snapshot, in the
     * same order: identity, vitals, attributes, level progress over
     * the snapshot's own total and detail, skill groups (unknown
     * rows skipped), factions, sign, reputation, and bounty.
     */
    public static List<String> build(SheetData data) {
        List<String> lines = new ArrayList<>();
        if (data == null) {
            return lines;
        }
        if (data.playerName() != null && !data.playerName().isEmpty()) {
            lines.add(data.playerName());
        }
        if (data.raceName() != null && !data.raceName().isEmpty()) {
            lines.add(data.raceName());
        }
        if (data.className() != null && !data.className().isEmpty()) {
            lines.add(data.className());
        }
        lines.add(barLine("Health", data.health(), data.maxHealth(), true));
        lines.add(barLine("Magicka", data.magicka(), data.maxMagicka(), true));
        lines.add(barLine("Fatigue", data.fatigue(), data.maxFatigue(), false));
        int attributeCount = Math.min(data.attributeNames().size(), data.attributeModified().size());
        for (int i = 0; i < attributeCount; i++) {
            lines.add(data.attributeNames().get(i) + " " + data.attributeModified().get(i));
        }
        lines.add(data.levelProgress() + "/" + data.levelUpTotal());
        lines.addAll(levelDetailLines(
            data.attributeNames().toArray(new String[0]),
            data.attributeBases().stream().mapToInt(Integer::intValue).toArray(),
            data.attributeMultipliers().stream().mapToInt(Integer::intValue).toArray()));
        for (SheetData.SkillGroup group : data.skillGroups()) {
            lines.add(group.title());
            for (SheetData.SkillRow row : group.rows()) {
                if (row == null || !row.known()) {
                    continue;
                }
                lines.add(skillLine(new SkillRow(row.id(), row.name(), row.modified(), row.base(),
                    row.progress(), row.requirement(), row.known())));
            }
        }
        boolean factionHeader = false;
        for (SheetData.FactionRow faction : data.factions()) {
            if (faction == null || faction.hidden()) {
                continue;
            }
            if (!factionHeader) {
                lines.add(TITLE_FACTION);
                factionHeader = true;
            }
            lines.addAll(factionLines(new FactionRow(faction.id(), faction.name(), faction.hidden(),
                faction.expelled(), faction.rank(), faction.rankNames(),
                faction.attribute1Name(), faction.attribute1Requirement(),
                faction.attribute2Name(), faction.attribute2Requirement(),
                faction.favoriteSkillNames(), faction.primarySkillRequirement(),
                faction.favouredSkillRequirement())));
        }
        if (data.birthSignName() != null && !data.birthSignName().isEmpty()) {
            lines.add(TITLE_SIGN);
            lines.add(data.birthSignName());
        }
        lines.add("Reputation " + data.reputation());
        lines.add("Bounty " + data.bounty());
        return lines;
    }

    /**
     * Fills the plain sheet snapshot from this sheet's
     * Morrowind-typed input: a pure reshape. Skill groups keep the
     * titled, non-empty lists and every found row (known flag kept);
     * factions copy verbatim, hidden ones included.
     */
    public static SheetData toSheetData(Input input) {
        if (input == null) {
            return new SheetData("", "", "", "", 0f, 0f, 0f, 0f, 0f, 0f,
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                0, 0, 0, SkillRules.LEVEL_UP_TOTAL, 0);
        }
        List<SheetData.SkillGroup> groups = new ArrayList<>();
        addDtoGroup(groups, input, input.majorSkillIds, TITLE_MAJOR);
        addDtoGroup(groups, input, input.minorSkillIds, TITLE_MINOR);
        addDtoGroup(groups, input, input.miscSkillIds, TITLE_MISC);
        List<SheetData.FactionRow> factions = new ArrayList<>();
        if (input.factions != null) {
            for (FactionRow faction : input.factions) {
                if (faction != null) {
                    factions.add(new SheetData.FactionRow(faction.id(), faction.name(), faction.hidden(),
                        faction.expelled(), faction.rank(), faction.rankNames(),
                        faction.attribute1Name(), faction.attribute1Requirement(),
                        faction.attribute2Name(), faction.attribute2Requirement(),
                        faction.favoriteSkillNames(), faction.primarySkillRequirement(),
                        faction.favouredSkillRequirement()));
                }
            }
        }
        return new SheetData(nz(input.playerName), nz(input.raceName), nz(input.className),
            nz(input.birthSignName),
            input.health, input.maxHealth, input.magicka, input.maxMagicka, input.fatigue, input.maxFatigue,
            boxedStrings(input.attributeNames), boxedInts(input.attributeModified),
            boxedInts(input.attributeBases), boxedInts(input.attributeMultipliers), groups, factions,
            input.reputation, input.bounty, input.levelProgress, SkillRules.LEVEL_UP_TOTAL, input.level);
    }

    private static void addDtoGroup(List<SheetData.SkillGroup> groups, Input input,
                                    List<String> skillIds, String title) {
        if (skillIds == null || skillIds.isEmpty()) {
            return;
        }
        List<SheetData.SkillRow> rows = new ArrayList<>();
        for (String skillId : skillIds) {
            SkillRow skill = findSkill(input, skillId);
            if (skill != null) {
                rows.add(new SheetData.SkillRow(skillId, skill.name(), skill.modified(), skill.base(),
                    skill.progress(), skill.requirement(), skill.known()));
            }
        }
        groups.add(new SheetData.SkillGroup(title, rows));
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }

    private static List<String> boxedStrings(String[] values) {
        if (values == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>(values.length);
        for (String value : values) {
            result.add(nz(value));
        }
        return result;
    }

    private static List<Integer> boxedInts(int[] values) {
        if (values == null) {
            return List.of();
        }
        List<Integer> result = new ArrayList<>(values.length);
        for (int value : values) {
            result.add(value);
        }
        return result;
    }

    private static SkillRow findSkill(Input input, String skillId) {
        if (skillId == null) {
            return null;
        }
        SkillRow direct = input.skillValues.get(skillId);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, SkillRow> entry : input.skillValues.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(skillId)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(java.util.Locale.ROOT);
    }
}
