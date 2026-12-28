package io.github.jvmmw.actor;

import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.esm.EsmSkill;
import io.github.jvmmw.esm.SkillRules;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntPredicate;

/**
 * The player attribute and skill numbers, in stored ESM order. Reads
 * return modified values (base minus damage plus modifier, truncated
 * to int) from the pools in {@link #stats()}, the same numbers OpenMW
 * mechanics use. The int arrays mirror the pool bases for the few
 * readers that want raw bases. Barter reads mercantile, personality,
 * and luck here.
 */
public final class PlayerStats {
    /** Mercantile skill index in stored order. */
    public static final int SKILL_MERCANTILE = 24;
    /** Speechcraft skill index in stored order. */
    public static final int SKILL_SPEECHCRAFT = 25;
    /** Enchant skill index in stored order. */
    public static final int SKILL_ENCHANT = 9;
    /** Alchemy skill index in stored order. */
    public static final int SKILL_ALCHEMY = 16;
    /** Athletics skill index in stored order. */
    public static final int SKILL_ATHLETICS = 8;
    /** Armorer skill index in stored order. */
    public static final int SKILL_ARMORER = 1;
    /** Acrobatics skill index in stored order (Sneak holds 19). */
    public static final int SKILL_ACROBATICS = 20;
    /** Security skill index in stored order. */
    public static final int SKILL_SECURITY = 18;
    /** Agility attribute index in stored order. */
    public static final int ATTRIBUTE_AGILITY = 3;
    /** Intelligence attribute index in stored order. */
    public static final int ATTRIBUTE_INTELLIGENCE = 1;
    /** Endurance attribute index in stored order. */
    public static final int ATTRIBUTE_ENDURANCE = 5;
    private static final int ATTRIBUTE_PERSONALITY = 6;
    public static final int ATTRIBUTE_LUCK = 7;

    public static final String[] ATTRIBUTE_NAMES = {
        "Strength", "Intelligence", "Willpower", "Agility",
        "Speed", "Endurance", "Personality", "Luck",
    };

    public static final String[] SKILL_NAMES = {
        "Block", "Armorer", "MediumArmor", "HeavyArmor", "BluntWeapon",
        "LongBlade", "Axe", "Spear", "Athletics", "Enchant", "Destruction",
        "Alteration", "Illusion", "Conjuration", "Mysticism", "Restoration",
        "Alchemy", "Unarmored", "Security", "Sneak", "Acrobatics",
        "LightArmor", "ShortBlade", "Marksman", "Mercantile", "Speechcraft",
        "HandToHand",
    };

    /** Governing attribute index per skill index, in stored order. */
    public static final int[] SKILL_GOVERNING = {
        3, 0, 5, 5, 0, 0, 0, 5, 4, 1, 2, 2, 6, 1, 2, 2, 1, 4, 1, 3, 0, 3, 4, 3, 6, 6, 4,
    };

    /** Base values, mirrored from the pools by the setters. */
    public final int[] attributes = new int[8];
    /** Base values, mirrored from the pools by the setters. */
    public final int[] skills = new int[27];

    private final ActorStats stats = ActorStats.empty(true);

    /** Character level; rises only through {@link #levelUp}. */
    private int level = 1;
    /** Level-up progress toward the next level. */
    private int levelProgress;
    /** Skill increases per attribute this level. */
    private final int[] skillIncreasesForAttribute = new int[8];
    /** Skill increases per specialization; these keep accumulating across levels. */
    private final int[] skillIncreasesForSpecialization = new int[3];
    /** Book record ids already read for their skill (npcstats hasBeenUsed, actionread.cpp:51-56 @ f4bec41), lowercase. */
    private final java.util.Set<String> usedBooks = new java.util.HashSet<>();
    /** Player reputation (npcstats.cpp:315-324 @ f4bec41). */
    private int reputation;
    /** Player faction ranks by lowercase faction id (mwmechanics/npcstats.cpp:86-153 @ f4bec41). */
    private final Map<String, Integer> factionRanks = new LinkedHashMap<>();
    /** Per-faction reputation by lowercase faction id (npcstats.cpp:155-168 @ f4bec41). */
    private final Map<String, Integer> factionReputation = new LinkedHashMap<>();
    /** Expelled faction ids, lowercase (npcstats.cpp:126-148 @ f4bec41). */
    private final java.util.Set<String> expelled = new java.util.LinkedHashSet<>();
    // mechanicsmanagerimp.cpp:481-540 @ f4bec41: player bounty, current
    // crime id handed to witnesses, and the last crime id paid for.
    private int bounty;
    private int currentCrimeId;
    private int paidCrimeId = -1;
    // mwworld/player.cpp:67-99 @ f4bec41: modified values snapped at
    // transformation time, replayed by restoreStats on the way back.
    private final float[] savedAttributes = new float[8];
    private final float[] savedSkills = new float[27];
    // Mark-spell recalled position (mwworld/player.cpp:240-251 @ f4bec41).
    private final PlayerMarkedPosition markedPosition = new PlayerMarkedPosition();

    public PlayerStats() {
    }

    /** Player bounty in gold (mechanicsmanagerimp.cpp:481-495 @ f4bec41). */
    public int getBounty() {
        return bounty;
    }

    /** Unclamped setter (setBounty :491-495); commitCrime clamps on add. */
    public void setBounty(int bounty) {
        this.bounty = bounty;
    }

    /** Current crime id handed to witnesses (getNewCrimeId :497-501). */
    public int getCurrentCrimeId() {
        return currentCrimeId;
    }

    /** Increments and returns the current crime id (:497-501). */
    public int getNewCrimeId() {
        return ++currentCrimeId;
    }

    /** Last paid crime id (getPaidCrimeId :503-506). */
    public int getPaidCrimeId() {
        return paidCrimeId;
    }

    /** Pins paid = current (recordCrimeId :508-511). */
    public void recordCrimeId() {
        paidCrimeId = currentCrimeId;
    }

    /** Save-rehydration seam for the two saved ids. */
    public void restoreCrimeIds(int current, int paid) {
        this.currentCrimeId = current;
        this.paidCrimeId = paid;
    }

    /** Mark-spell recalled position state (mwworld/player.cpp:240-251 @ f4bec41). */
    public PlayerMarkedPosition markedPosition() {
        return markedPosition;
    }

    // Werewolf flag and kills ride the ActorStats pools
    // (npcstats.cpp:378-403 @ f4bec41).

    public boolean isWerewolf() {
        return stats.isWerewolf();
    }

    public void setWerewolf(boolean set) {
        stats.setWerewolf(set);
    }

    public int getWerewolfKills() {
        return stats.getWerewolfKills();
    }

    public void addWerewolfKill() {
        stats.addWerewolfKill();
    }

    /** Save-load restore of flag and kills (raw assign, no kill reset). */
    public void restoreWerewolfState(boolean werewolf, int kills,
                                     float[] savedAttrs, float[] savedSkills) {
        stats.restoreWerewolf(werewolf, kills);
        if (savedAttrs != null) {
            System.arraycopy(savedAttrs, 0, savedAttributes, 0,
                Math.min(savedAttrs.length, savedAttributes.length));
        }
        if (savedSkills != null) {
            System.arraycopy(savedSkills, 0, savedSkills, 0,
                Math.min(savedSkills.length, savedSkills.length));
        }
    }

    /** Snapshot of the transformation-time saves, for the save file. */
    public float[] savedAttributesSnapshot() {
        return savedAttributes.clone();
    }

    /** Snapshot of the transformation-time saves, for the save file. */
    public float[] savedSkillsSnapshot() {
        return savedSkills.clone();
    }

    // OpenMW mwworld/player.cpp:67-75 @ f4bec41 (Player::saveStats).
    public void saveStats() {
        for (int i = 0; i < savedSkills.length; i++) {
            savedSkills[i] = stats.skills[i].getModified();
        }
        for (int i = 0; i < savedAttributes.length; i++) {
            savedAttributes[i] = stats.attributes[i].getModified();
        }
    }

    // OpenMW mwworld/player.cpp:101-127 @ f4bec41 (Player::setWerewolfStats):
    // health current becomes base times the multiplier, then every
    // attribute and skill pool re-bases (damage and modifier cleared)
    // and takes modifier = werewolf value - base. Acrobatics is
    // skipped here; applyWerewolfAcrobatics handles it separately.
    public void setWerewolfStats(ActorVitals vitals, float[] attributeWerewolfValues,
                                 float[] skillWerewolfValues, float healthMult) {
        if (vitals != null) {
            vitals.health = vitals.baseHealth * healthMult;
        }
        stats.setWerewolfPools(attributeWerewolfValues, skillWerewolfValues);
    }

    // OpenMW mwworld/player.cpp:77-99 @ f4bec41 (Player::restoreStats):
    // health current becomes base over the multiplier, then each pool
    // restores its damage and replays the saved modified value as
    // modifier over base.
    public void restoreStats(ActorVitals vitals, float healthMult) {
        if (vitals != null) {
            vitals.health = vitals.baseHealth / healthMult;
        }
        for (int i = 0; i < stats.skills.length; i++) {
            SkillValue skill = stats.skills[i];
            skill.restore(skill.getDamage());
            skill.setModifier(savedSkills[i] - skill.getBase());
        }
        for (int i = 0; i < stats.attributes.length; i++) {
            AttributeValue attribute = stats.attributes[i];
            attribute.restore(attribute.getDamage());
            attribute.setModifier(savedAttributes[i] - attribute.getBase());
        }
    }

    // OpenMW mwmechanics/mechanicsmanagerimp.cpp:2036-2044 @ f4bec41
    // (applyWerewolfAcrobatics): the Acrobatics pool alone, same swap.
    public void applyWerewolfAcrobatics(float acrobaticsWerewolfValue) {
        stats.applyWerewolfAcrobatics(acrobaticsWerewolfValue);
    }

    /**
     * Level-1 base before race and class choices: every attribute 40 and
     * every skill 5, except mercantile seeded from the debug tuning knob so
     * barter tests keep their old lever.
     */
    public static PlayerStats person() {
        PlayerStats stats = new PlayerStats();
        Arrays.fill(stats.attributes, 40);
        Arrays.fill(stats.skills, 5);
        for (int i = 0; i < stats.attributes.length; i++) {
            stats.stats.attributes[i].setBase(40);
        }
        for (int i = 0; i < stats.skills.length; i++) {
            stats.stats.skills[i].setBase(5);
        }
        stats.setSkill(SKILL_MERCANTILE, Math.round(DebugVars.mercantile));
        return stats;
    }

    /** The live pools effect kinds write to. */
    public ActorStats stats() {
        return stats;
    }

    /** Modified attribute value, or 0 when the index is out of range. */
    public int attribute(int index) {
        return (int) stats.modifiedAttribute(index);
    }

    /** Modified skill value, or 0 when the index is out of range. */
    public int skill(int index) {
        return (int) stats.modifiedSkill(index);
    }

    /** Modified attributes as a fresh int array, for readers that take a table. */
    public int[] modifiedAttributes() {
        int[] out = new int[attributes.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = attribute(i);
        }
        return out;
    }

    /** Modified skills as a fresh int array, for readers that take a table. */
    public int[] modifiedSkills() {
        int[] out = new int[skills.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = skill(i);
        }
        return out;
    }

    /** Character level, 1 until {@link #levelUp} runs. */
    public int level() {
        return level;
    }

    /** Level-up progress collected toward the next level. */
    public int levelProgress() {
        return levelProgress;
    }

    /** Player reputation (npcstats.cpp:315-324 @ f4bec41). */
    public int getReputation() {
        return reputation;
    }

    // OpenMW components/esm3/npcstats.cpp:320-324 @ f4bec41 (capped in original engine).
    public void setReputation(int value) {
        reputation = Math.max(0, Math.min(255, value));
    }

    // OpenMW apps/openmw/mwmechanics/npcstats.cpp:91-153 @ f4bec41.
    // Keys are lowercase faction ids; absent reads -1.

    public int getFactionRank(String factionId) {
        Integer rank = factionId == null ? null
            : factionRanks.get(factionId.toLowerCase(Locale.ROOT));
        return rank == null ? -1 : rank;
    }

    public boolean isInFaction(String factionId) {
        return factionId != null
            && factionRanks.containsKey(factionId.toLowerCase(Locale.ROOT));
    }

    public void joinFaction(String factionId) {
        if (factionId != null) {
            factionRanks.putIfAbsent(factionId.toLowerCase(Locale.ROOT), 0);
        }
    }

    /**
     * Sets a member's rank with the upstream walk-down: a negative
     * rank erases membership, otherwise the rank settles on the
     * highest non-empty rank name at or below the request (rank 0
     * always lands). {@code rankNameExists} replaces upstream's
     * ESMStore rank-name lookup; a request of 10 or more changes
     * nothing, as upstream's size guard does.
     */
    public void setFactionRank(String factionId, int rank, IntPredicate rankNameExists) {
        if (factionId == null) {
            return;
        }
        String key = factionId.toLowerCase(Locale.ROOT);
        if (!factionRanks.containsKey(key)) {
            return;
        }
        if (rank < 0) {
            factionRanks.remove(key);
            expelled.remove(key);
            return;
        }
        if (rank >= 10) {
            return;
        }
        int settled = rank;
        while (settled > 0 && (rankNameExists == null || !rankNameExists.test(settled))) {
            settled--;
        }
        factionRanks.put(key, settled);
    }

    /** Live ranks snapshot by lowercase faction id, for dialogue conditions and saves. */
    public Map<String, Integer> factionRanks() {
        return new LinkedHashMap<>(factionRanks);
    }

    // OpenMW npcstats.cpp:155-168 @ f4bec41: absent reads 0; set is
    // unconditional (no membership check) and unclamped.

    public int getFactionReputation(String factionId) {
        Integer rep = factionId == null ? null
            : factionReputation.get(factionId.toLowerCase(Locale.ROOT));
        return rep == null ? 0 : rep;
    }

    public void setFactionReputation(String factionId, int value) {
        if (factionId != null) {
            factionReputation.put(factionId.toLowerCase(Locale.ROOT), value);
        }
    }

    /** Live reputation snapshot by lowercase faction id, for saves. */
    public Map<String, Integer> factionReputations() {
        return new LinkedHashMap<>(factionReputation);
    }

    // OpenMW npcstats.cpp:126-148 @ f4bec41.

    public boolean getExpelled(String factionId) {
        return factionId != null
            && expelled.contains(factionId.toLowerCase(Locale.ROOT));
    }

    /**
     * Inserts into the expelled set when absent and reports whether
     * this call newly inserted it (the bridge's one-time message);
     * rank and membership are untouched. Never prints.
     */
    public boolean expell(String factionId) {
        if (factionId == null) {
            return false;
        }
        return expelled.add(factionId.toLowerCase(Locale.ROOT));
    }

    public void clearExpelled(String factionId) {
        if (factionId != null) {
            expelled.remove(factionId.toLowerCase(Locale.ROOT));
        }
    }

    /** Live expelled snapshot (lowercase ids), for derived terms and saves. */
    public java.util.Set<String> expelledFactions() {
        return new java.util.LinkedHashSet<>(expelled);
    }

    // npcstats.cpp:217-220 @ f4bec41
    public void setLevelProgress(int progress) {
        levelProgress = progress;
    }

    /** Save-load restore: level rides the save header (statemanagerimp load path @ f4bec41). */
    public void setLevel(int value) {
        level = Math.max(1, value);
    }

    /** Save-load restore of both skill-increase counter lists (missing entries read as 0). */
    public void restoreSkillIncreases(java.util.List<Integer> forAttribute,
                                      java.util.List<Integer> forSpecialization) {
        Arrays.fill(skillIncreasesForAttribute, 0);
        if (forAttribute != null) {
            for (int i = 0; i < Math.min(forAttribute.size(), skillIncreasesForAttribute.length); i++) {
                Integer v = forAttribute.get(i);
                skillIncreasesForAttribute[i] = v == null ? 0 : v;
            }
        }
        Arrays.fill(skillIncreasesForSpecialization, 0);
        if (forSpecialization != null) {
            for (int i = 0; i < Math.min(forSpecialization.size(), skillIncreasesForSpecialization.length); i++) {
                Integer v = forSpecialization.get(i);
                skillIncreasesForSpecialization[i] = v == null ? 0 : v;
            }
        }
    }

    /** Book already read for its skill (actionread.cpp:51 @ f4bec41). */
    public boolean hasBeenUsed(String bookId) {
        return bookId != null && usedBooks.contains(bookId.toLowerCase(java.util.Locale.ROOT));
    }

    /** Marks a book read for its skill (actionread.cpp:55 @ f4bec41). */
    public void flagAsUsed(String bookId) {
        if (bookId != null && !bookId.isEmpty()) {
            usedBooks.add(bookId.toLowerCase(java.util.Locale.ROOT));
        }
    }

    /** Save snapshot of read book ids (save v12 tail). */
    public java.util.List<String> usedBooksSnapshot() {
        return new java.util.ArrayList<>(usedBooks);
    }

    /** Save-load restore of read book ids (replaces, never appends). */
    public void restoreUsedBooks(java.util.List<String> books) {
        usedBooks.clear();
        if (books != null) {
            for (String book : books) {
                flagAsUsed(book);
            }
        }
    }

    /**
     * Save-load restore of player reputation: upstream readState
     * assigns mReputation unclamped (npcstats.cpp:505 @ f4bec41),
     * so no clamp here.
     */
    public void restoreReputation(int value) {
        reputation = value;
    }

    /**
     * Save-load restore of faction ranks: replaces the map with
     * raw values (keys lowercased), mirroring restoreReputation.
     */
    public void restoreFactionRanks(Map<String, Integer> ranks) {
        factionRanks.clear();
        if (ranks != null) {
            for (Map.Entry<String, Integer> e : ranks.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    factionRanks.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue());
                }
            }
        }
    }

    /**
     * Save-load restore of faction reputation: replaces the map
     * with raw values (keys lowercased), mirroring
     * restoreFactionRanks. Upstream readState drops zero entries
     * (esm3/npcstats.cpp:486-487 @ f4bec41); the Java raw-restore
     * convention keeps them (documented DIFFERS, unobservable).
     */
    public void restoreFactionReputation(Map<String, Integer> reputations) {
        factionReputation.clear();
        if (reputations != null) {
            for (Map.Entry<String, Integer> e : reputations.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    factionReputation.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue());
                }
            }
        }
    }

    /** Save-load restore of the expelled set: replaces with lowercased raw ids. */
    public void restoreExpelled(java.util.Collection<String> factionIds) {
        expelled.clear();
        if (factionIds != null) {
            for (String id : factionIds) {
                if (id != null) {
                    expelled.add(id.toLowerCase(Locale.ROOT));
                }
            }
        }
    }

    /**
     * New-game reset of every run-scoped number (StateManager cleanup,
     * statemanagerimp.cpp:53-78 @ f4bec41): level and progress return
     * to fresh, skill counters, used books, reputation, factions,
     * bounty and crime ids, and the werewolf flag, kills, and saved
     * snapshots clear; pool damage, modifier, and skill progress
     * clear under the standing bases. The bases themselves stand for
     * the chargen rebuild ({@link #applyBases}).
     */
    public void resetForNewGame() {
        level = 1;
        levelProgress = 0;
        restoreSkillIncreases(null, null);
        restoreUsedBooks(null);
        restoreReputation(0);
        restoreFactionRanks(null);
        restoreFactionReputation(null);
        restoreExpelled(null);
        setBounty(0);
        restoreCrimeIds(0, -1);
        restoreWerewolfState(false, 0, new float[savedAttributes.length],
            new float[savedSkills.length]);
        for (AttributeValue pool : stats.attributes) {
            pool.setBase(pool.getBase(), true);
        }
        for (SkillValue pool : stats.skills) {
            pool.setBase(pool.getBase(), true);
            pool.setProgress(0f);
        }
    }

    /** Skill increases banked for one attribute this level, or 0 out of range. */
    public int skillIncreasesForAttribute(int attribute) {
        return attribute < 0 || attribute >= skillIncreasesForAttribute.length
            ? 0 : skillIncreasesForAttribute[attribute];
    }

    /** Skill increases banked for one specialization, or 0 out of range. */
    public int skillIncreasesForSpecialization(int spec) {
        return spec < 0 || spec >= skillIncreasesForSpecialization.length
            ? 0 : skillIncreasesForSpecialization[spec];
    }

    /**
     * One successful skill use: progress grows by gain over requirement,
     * and a full bar raises the skill. Returns true when the skill rose.
     * OpenMW skillhandlers.lua:49-74 and playerskillhandlers.lua:154-171
     * @ f4bec41. The class flags are all false until character creation
     * exists, so every skill counts as misc here.
     */
    public boolean skillUsed(int skillIdx, EsmSkill skill, int useType, float scale,
                             boolean major, boolean minor, boolean sameSpec) {
        if (skillIdx < 0 || skillIdx >= stats.skills.length || skill == null) {
            return false;
        }
        float gain = SkillRules.skillGain(skill, useType, scale);
        SkillValue pool = stats.skills[skillIdx];
        if ((pool.getBase() >= 100 && gain > 0) || (pool.getBase() <= 0 && gain < 0)) {
            return false;
        }
        float requirement = SkillRules.progressRequirement(pool.getBase(), major, minor, sameSpec);
        pool.setProgress(pool.getProgress() + gain / requirement);
        if (pool.getProgress() >= 1f) {
            return skillLevelUp(skillIdx, skill, major, minor);
        }
        return false;
    }

    // playerskillhandlers.lua:70-117 (usage source) @ f4bec41. A skill at
    // the cap refuses the raise and keeps its progress.
    private boolean skillLevelUp(int skillIdx, EsmSkill skill, boolean major, boolean minor) {
        return skillLevelUpFromSource(skillIdx, skill, major, minor, true);
    }

    /**
     * One skill raise from training or a book
     * (playerskillhandlers.lua:70-116 @ f4bec41): same caps and
     * counters as usage, but the use-progress pool only resets for
     * the usage source (:115), so trainer/book pass false.
     */
    public boolean skillLevelUpFromSource(int skillIdx, EsmSkill skill, boolean major, boolean minor,
                                          boolean resetProgress) {
        if (skillIdx < 0 || skillIdx >= stats.skills.length || skill == null) {
            return false;
        }
        SkillValue pool = stats.skills[skillIdx];
        if (pool.getBase() >= 100) {
            return false;
        }
        pool.setBase(pool.getBase() + 1);
        skills[skillIdx] = (int) pool.getBase();
        levelProgress += SkillRules.levelUpProgress(major, minor);
        if (skill.attribute >= 0 && skill.attribute < skillIncreasesForAttribute.length) {
            skillIncreasesForAttribute[skill.attribute] += SkillRules.levelUpAttributeIncrease(major, minor);
        }
        if (skill.specialization >= 0 && skill.specialization < skillIncreasesForSpecialization.length) {
            skillIncreasesForSpecialization[skill.specialization] += SkillRules.LEVEL_UP_SPECIALIZATION;
        }
        if (resetProgress) {
            pool.setProgress(0);
        }
        return true;
    }

    // npcstats.cpp:222-244 @ f4bec41. Attribute gains themselves are
    // applied by the level-up dialog first (applyBases in the app);
    // this banks the health gain and clears the counters.
    public void levelUp(ActorVitals vitals) {
        levelUp(vitals, SkillRules.LEVEL_UP_TOTAL);
    }

    // OpenMW apps/openmw/mwmechanics/npcstats.cpp:222-244 @ f4bec41:
    // progress pays the GMST total (iLevelUpTotal), not a hardcoded 10.
    public void levelUp(ActorVitals vitals, int levelUpTotal) {
        levelProgress = Math.max(0, levelProgress - levelUpTotal);
        Arrays.fill(skillIncreasesForAttribute, 0);
        float healthGain = stats.attributes[ATTRIBUTE_ENDURANCE].getBase()
            * SkillRules.LEVEL_UP_HEALTH_END_MULT;
        vitals.baseHealth += healthGain;
        // npcstats.cpp:240 @ f4bec41: setCurrent(max(1, current+gain))
        // caps at the (raised) modified maximum, preserving above-max.
        vitals.setCurrentHealth(Math.max(1f, vitals.health + healthGain));
        level++;
    }

    public int mercantile() {
        return skill(SKILL_MERCANTILE);
    }

    public int personality() {
        return attribute(ATTRIBUTE_PERSONALITY);
    }

    public int luck() {
        return attribute(ATTRIBUTE_LUCK);
    }

    /** Sets the base attribute, clamped to 0..100. Out-of-range indices are ignored. */
    public void setAttribute(int index, int value) {
        if (index >= 0 && index < attributes.length) {
            attributes[index] = clamp(value);
            stats.attributes[index].setBase(attributes[index]);
        }
    }

    /** Sets the base skill, clamped to 0..100. Out-of-range indices are ignored. */
    public void setSkill(int index, int value) {
        if (index >= 0 && index < skills.length) {
            skills[index] = clamp(value);
            stats.skills[index].setBase(skills[index]);
        }
    }

    /**
     * Bulk base setter for character creation builds: applies attrs[i]
     * to attribute i and skills[i] to skill i through the same clamping
     * and pool writes as {@link #setAttribute} and {@link #setSkill}.
     * Null or short arrays apply only the entries present; entries past
     * the table lengths are ignored.
     */
    public void applyBases(int[] attrs, int[] skills) {
        if (attrs != null) {
            int n = Math.min(attrs.length, attributes.length);
            for (int i = 0; i < n; i++) {
                setAttribute(i, attrs[i]);
            }
        }
        if (skills != null) {
            int n = Math.min(skills.length, this.skills.length);
            for (int i = 0; i < n; i++) {
                setSkill(i, skills[i]);
            }
        }
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }
}
