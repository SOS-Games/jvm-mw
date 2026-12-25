package io.github.jvmmw.actor;

/**
 * One live effect on one actor: the effect kind and the skill or
 * attribute it targets, the rolled magnitude after resistance,
 * the effect flags it landed with, the spell or enchantment it
 * came from, and the time left. Built by
 * {@link EffectInstances#applyLines} and advanced by
 * {@link EffectInstances#tick}; plain fields on purpose, so a
 * tick reads and writes them in place.
 */
public final class EffectInstance {
    public int effectId;
    public int skill;
    public int attribute;
    public int magnMin;
    public int magnMax;
    /** Magnitude rolled once at application, after the resistance multiplier. */
    public float lastRolled;
    /** Resistance multiplier fixed at application (1 - percent/100); continuous kinds re-roll against it each tick. */
    public float resistMultiplier = 1f;
    /** Set on instances created by a reflection; blocks re-reflection (OpenMW Flag_Ignore_Reflect). */
    public boolean ignoreReflect;
    /** Effect-row flags snapshot from application time. */
    public int flags;
    /** Harmful flag (0x10) cached from {@link #flags}. */
    public boolean harmful;
    /** Lowercase spell or enchantment id; empty for none. */
    public String sourceId = "";
    public float durationTotal;
    public float timeLeft;
    /** Applied-once kinds set this after their one landing. */
    public boolean appliedOnceDone;
    /** Lowercase caster identity ("player" or the actor placed identity); merge and purge key. */
    public String casterRef = "";
    /**
     * Equipment identity: the per-physical-unit key for worn-constant
     * grants (see WornConstantEffects.unitKeyOf), the lowercase item
     * record id on the legacy map refresh, and the item id for item
     * casts; empty otherwise.
     */
    public String itemRef = "";
    /** OpenMW Flag_Temporary: a landed spell effect still ticking. */
    public boolean temporary = true;
    /** OpenMW Flag_Stackable (potions, ingredients): each use adds a new group. */
    public boolean stackable;
    /** OpenMW Flag_Equipment: constant effect of a worn item. */
    public boolean equipment;
    /** OpenMW Flag_SpellStore: ability or birthsign granted by the spell store. */
    public boolean spellStore;
    /** OpenMW Flag_Ignore_Resistances (spell-store grants). */
    public boolean ignoreResistances;
    /** Permanent while live (upstream mDuration -1): durationTotal and timeLeft read -1 and the tick never expires it. */
    public boolean permanent;
    /** Set on reflected copies; blocks re-absorption. */
    public boolean ignoreAbsorb;
    /** Resistance-scaled magnitude range; per-tick protections scale these in place. */
    public float magnMinF;
    public float magnMaxF;
    /** Caster uncapped cast chance captured at application, for per-tick resistance. */
    public float casterUncapped = 100f;
    /**
     * Caster pools for absorb-kind gains (spelleffects.cpp:862-920 @ f4bec41).
     * Null until the delivery site carries them; absorb kinds then land
     * target-side only, as before.
     */
    public ActorVitals casterVitals;
    /** Caster attribute and skill pools for absorb kinds; null like {@link #casterVitals}. */
    public ActorStats casterStats;
}
