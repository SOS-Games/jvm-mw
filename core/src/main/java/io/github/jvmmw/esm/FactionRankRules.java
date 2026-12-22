package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Faction rank advancement requirements for dialogue
 * {@code Function_RankRequirement} (filter.cpp:472-492,
 * :688-712 @ f4bec41): the skill check delegates to
 * {@code NpcStats::hasSkillsForRank} (npcstats.cpp) and the two
 * favored attributes compare BASE values against the rank row.
 * Java guards the upstream {@code .at(rank)} throw with false,
 * matching the integrator's reputation-requirement override.
 */
public final class FactionRankRules {

    private FactionRankRules() {
    }

    // OpenMW npcstats.cpp hasSkillsForRank @ f4bec41: base values of
    // the faction's required skill indexes (invalid indexes
    // skipped), sorted ascending; best >= primary, second >=
    // favoured, third >= favoured, with size shortcuts.
    public static boolean hasSkillsForRank(EsmFaction faction, int rank, int[] baseSkills) {
        if (faction == null || rank < 0 || rank >= faction.rankData.length || baseSkills == null) {
            return false;
        }
        EsmFaction.RankData rankData = faction.rankData[rank];
        List<Integer> skills = new ArrayList<>();
        for (int index : faction.skills) {
            if (index >= 0 && index < baseSkills.length) {
                skills.add(baseSkills[index]);
            }
        }
        if (skills.isEmpty()) {
            return true;
        }
        Collections.sort(skills);
        int size = skills.size();
        if (skills.get(size - 1) < rankData.primarySkill) {
            return false;
        }
        if (size < 2) {
            return true;
        }
        if (skills.get(size - 2) < rankData.favouredSkill) {
            return false;
        }
        if (size < 3) {
            return true;
        }
        return skills.get(size - 3) >= rankData.favouredSkill;
    }

    // OpenMW filter.cpp:688-702 @ f4bec41.
    public static boolean hasSkillRequirements(EsmFaction faction, int rank,
                                               int[] baseSkills, int[] baseAttributes) {
        if (faction == null || rank < 0 || rank >= faction.rankData.length
                || baseAttributes == null
                || !hasSkillsForRank(faction, rank, baseSkills)) {
            return false;
        }
        int attr0 = faction.attributes[0];
        int attr1 = faction.attributes[1];
        if (attr0 < 0 || attr0 >= baseAttributes.length
                || attr1 < 0 || attr1 >= baseAttributes.length) {
            return false;
        }
        EsmFaction.RankData rankData = faction.rankData[rank];
        return baseAttributes[attr0] >= rankData.attribute1
            && baseAttributes[attr1] >= rankData.attribute2;
    }
}
