package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmNpc;

/**
 * One actor's attribute and skill pools, the data half of OpenMW's
 * CreatureStats attributes and NpcStats skills. Bases copy from the
 * record at spawn; effect kinds move the damage and modifier pools
 * through {@link EffectInstances}. Skill kinds only land on NPC-kind
 * actors ({@link #npcKind}), matching OpenMW's isNpc guards.
 */
public final class ActorStats {
    public static final int ATTRIBUTE_COUNT = 8;
    public static final int SKILL_COUNT = 27;

    public final AttributeValue[] attributes = new AttributeValue[ATTRIBUTE_COUNT];
    public final SkillValue[] skills = new SkillValue[SKILL_COUNT];
    public final boolean npcKind;

    /**
     * Knockdown length stand-in (creaturestats.cpp:419-448 getKnockedDown
     * @ f4bec41): OpenMW holds the state for the knockdown animation;
     * Java has no knockdown pose wiring yet, so a fixed timer stands in.
     */
    public static final float KNOCKDOWN_SECONDS = 2.5f;

    private float knockedDownLeft;

    // OpenMW npcstats.cpp:378-403 @ f4bec41: werewolf flag and kill
    // count. Only meaningful on NPC-kind pools, like upstream.
    private boolean werewolf;
    private int werewolfKills;

    private ActorStats(boolean npcKind) {
        this.npcKind = npcKind;
        for (int i = 0; i < attributes.length; i++) {
            attributes[i] = new AttributeValue();
        }
        for (int i = 0; i < skills.length; i++) {
            skills[i] = new SkillValue();
        }
    }

    /** Zero pools for tests and unspawned actors. */
    public static ActorStats empty(boolean npcKind) {
        return new ActorStats(npcKind);
    }

    /** NPC-kind pools with the record numbers as bases. */
    public static ActorStats fromNpc(EsmNpc npc) {
        ActorStats stats = new ActorStats(true);
        if (npc != null) {
            for (int i = 0; i < ATTRIBUTE_COUNT && i < npc.attributes.length; i++) {
                stats.attributes[i].setBase(npc.attributes[i]);
            }
            for (int i = 0; i < SKILL_COUNT && i < npc.skills.length; i++) {
                stats.skills[i].setBase(npc.skills[i]);
            }
        }
        return stats;
    }

    /** Creature pools: attributes from the record, skills stay zero and unused. */
    public static ActorStats fromCreature(EsmCreature crea) {
        ActorStats stats = new ActorStats(false);
        if (crea != null) {
            for (int i = 0; i < ATTRIBUTE_COUNT && i < crea.attributes.length; i++) {
                stats.attributes[i].setBase(crea.attributes[i]);
            }
        }
        return stats;
    }

    /** Modified attribute value, or 0 out of range. */
    public float modifiedAttribute(int index) {
        return index < 0 || index >= attributes.length ? 0f : attributes[index].getModified();
    }

    /** Modified skill value, or 0 out of range. */
    public float modifiedSkill(int index) {
        return index < 0 || index >= skills.length ? 0f : skills[index].getModified();
    }

    /** Whether the actor is knocked down (creaturestats.cpp:426-429 @ f4bec41). */
    public boolean getKnockedDown() {
        return knockedDownLeft > 0f;
    }

    /** Starts or extends knockdown for {@code seconds} (creaturestats.cpp:419-425 @ f4bec41). */
    public void setKnockedDown(float seconds) {
        knockedDownLeft = Math.max(0f, seconds);
    }

    // OpenMW npcstats.cpp:378-381 @ f4bec41.
    public boolean isWerewolf() {
        return werewolf;
    }

    // OpenMW npcstats.cpp:383-393 @ f4bec41: same value is a no-op;
    // turning werewolf resets the kill count, turning back keeps it.
    public void setWerewolf(boolean set) {
        if (werewolf == set) {
            return;
        }
        if (set) {
            werewolfKills = 0;
        }
        werewolf = set;
    }

    // OpenMW npcstats.cpp:395-403 @ f4bec41.
    public int getWerewolfKills() {
        return werewolfKills;
    }

    public void addWerewolfKill() {
        werewolfKills++;
    }

    /** Save-load restore: both fields assign raw (npcstats.cpp:501-506 @ f4bec41). */
    public void restoreWerewolf(boolean werewolf, int werewolfKills) {
        this.werewolf = werewolf;
        this.werewolfKills = werewolfKills;
    }

    // Stored-order Acrobatics pool (loadskil.cpp sSkills @ f4bec41:
    // Sneak 19, Acrobatics 20).
    public static final int ACROBATICS_POOL = 20;

    /**
     * The pool half of Player::setWerewolfStats
     * (mwworld/player.cpp:109-126 @ f4bec41): every pool re-bases with
     * damage and modifier cleared, then modifier becomes the werewolf
     * value minus base. Acrobatics (pool 20) is skipped; the separate
     * {@link #applyWerewolfAcrobatics(float)} handles it.
     */
    public void setWerewolfPools(float[] attributeWerewolfValues, float[] skillWerewolfValues) {
        int attrCount = Math.min(attributes.length,
            attributeWerewolfValues == null ? 0 : attributeWerewolfValues.length);
        for (int i = 0; i < attrCount; i++) {
            AttributeValue value = attributes[i];
            value.setBase(value.getBase(), true);
            value.setModifier(attributeWerewolfValues[i] - value.getBase());
        }
        int skillCount = Math.min(skills.length,
            skillWerewolfValues == null ? 0 : skillWerewolfValues.length);
        for (int i = 0; i < skillCount; i++) {
            if (i == ACROBATICS_POOL) {
                continue;
            }
            SkillValue value = skills[i];
            value.setBase(value.getBase(), true);
            value.setModifier(skillWerewolfValues[i] - value.getBase());
        }
    }

    // OpenMW mwmechanics/mechanicsmanagerimp.cpp:2036-2044 @ f4bec41
    // (applyWerewolfAcrobatics): the Acrobatics pool alone, same swap.
    public void applyWerewolfAcrobatics(float acrobaticsWerewolfValue) {
        SkillValue skill = skills[ACROBATICS_POOL];
        skill.setBase(skill.getBase(), true);
        skill.setModifier(acrobaticsWerewolfValue - skill.getBase());
    }

    /** Advances the knockdown timer; called once per tick beside the effect tick. */
    public void tickKnockdown(float dt) {
        if (knockedDownLeft > 0f) {
            knockedDownLeft = Math.max(0f, knockedDownLeft - dt);
        }
    }
}
