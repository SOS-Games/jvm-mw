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

    /** Advances the knockdown timer; called once per tick beside the effect tick. */
    public void tickKnockdown(float dt) {
        if (knockedDownLeft > 0f) {
            knockedDownLeft = Math.max(0f, knockedDownLeft - dt);
        }
    }
}
