package io.github.jvmmw.ui;

import java.util.List;

/**
 * Plain character-sheet snapshot for the Morrowind screens:
 * names and values as strings and numbers. Builders fill one
 * from live game state; sheet formatting and widgets read it
 * back. Null lists normalize to empty and all lists are
 * copied, so a snapshot never changes under its holder.
 */
public record SheetData(
        String playerName, String raceName, String className, String birthSignName,
        float health, float maxHealth, float magicka, float maxMagicka,
        float fatigue, float maxFatigue,
        List<String> attributeNames, List<Integer> attributeModified,
        List<Integer> attributeBases, List<Integer> attributeMultipliers,
        List<SkillGroup> skillGroups, List<FactionRow> factions,
        int reputation, int bounty, int levelProgress, int levelUpTotal, int level) {

    public SheetData {
        attributeNames = attributeNames == null ? List.of() : List.copyOf(attributeNames);
        attributeModified = attributeModified == null ? List.of() : List.copyOf(attributeModified);
        attributeBases = attributeBases == null ? List.of() : List.copyOf(attributeBases);
        attributeMultipliers = attributeMultipliers == null ? List.of() : List.copyOf(attributeMultipliers);
        skillGroups = skillGroups == null ? List.of() : List.copyOf(skillGroups);
        factions = factions == null ? List.of() : List.copyOf(factions);
    }

    /** One titled skill group in display order; rows keep their known flag. */
    public record SkillGroup(String title, List<SkillRow> rows) {
        public SkillGroup {
            rows = rows == null ? List.of() : List.copyOf(rows);
        }
    }

    /** One skill row as the sheet reads it. */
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
        public FactionRow {
            rankNames = rankNames == null ? List.of() : List.copyOf(rankNames);
            favoriteSkillNames = favoriteSkillNames == null ? List.of() : List.copyOf(favoriteSkillNames);
        }
    }
}
