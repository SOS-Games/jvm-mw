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
}
