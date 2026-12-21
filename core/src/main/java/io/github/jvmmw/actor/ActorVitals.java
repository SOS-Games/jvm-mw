package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmNpc;

/**
 * Health, magicka, and fatigue for one actor: current values over base
 * values (combat-core slice 1). Bases come from the ESM stats block when
 * the record carries one; otherwise per-kind defaults stand in until
 * race, class, and level derivation lands with character creation.
 * {@link #damage} takes health off, clamped at zero; {@link #dead} reads the result.
 */
public final class ActorVitals {
    // Placeholder kind defaults, in one table on purpose: replace with
    // derived values when character creation and level scaling land.
    private static final float PERSON_HEALTH = 100f;
    private static final float PERSON_MAGICKA = 100f;
    private static final float PERSON_FATIGUE = 150f;
    private static final float CREATURE_HEALTH = 100f;
    private static final float CREATURE_MAGICKA = 50f;
    private static final float CREATURE_FATIGUE = 100f;
    // GMST fPCbaseMagickaMult, vanilla 1.0 (defaultgmsts.cpp:1779 @ f4bec41),
    // read for the player at creaturestats.cpp:405-414 @ f4bec41.
    private static final float PC_BASE_MAGICKA_MULT = 1.0f;

    public float health;
    public float magicka;
    public float fatigue;
    public float baseHealth;
    public float baseMagicka;
    public float baseFatigue;
    /** Live fortify bonuses over the bases. Zero when nothing fortifies. */
    public float bonusHealth;
    public float bonusMagicka;
    public float bonusFatigue;

    private ActorVitals(float health, float magicka, float fatigue) {
        this.baseHealth = health;
        this.baseMagicka = magicka;
        this.baseFatigue = fatigue;
        restore();
    }

    /** Player and NPC default before any ESM stats apply. */
    public static ActorVitals person() {
        return new ActorVitals(PERSON_HEALTH, PERSON_MAGICKA, PERSON_FATIGUE);
    }

    /** Creature default before any ESM stats apply. */
    public static ActorVitals creature() {
        return new ActorVitals(CREATURE_HEALTH, CREATURE_MAGICKA, CREATURE_FATIGUE);
    }

    /** NPC vitals: its NPDT pools when present, person defaults otherwise. */
    public static ActorVitals fromNpc(EsmNpc npc) {
        if (npc == null || !npc.hasStats) {
            return person();
        }
        return new ActorVitals(
            Math.max(0f, npc.health), Math.max(0f, npc.magicka), Math.max(0f, npc.fatigue));
    }

    /** Creature vitals: its NPDT pools when present, creature defaults otherwise. */
    public static ActorVitals fromCreature(EsmCreature crea) {
        if (crea == null || !crea.hasStats) {
            return creature();
        }
        return new ActorVitals(
            Math.max(0f, crea.health), Math.max(0f, crea.magicka), Math.max(0f, crea.fatigue));
    }

    /**
     * Derived bases from the three governing attributes, for character
     * creation builds: health is floor(0.5 * (strength + endurance))
     * (npcstats.cpp:246-252 updateHealth @ f4bec41, base attributes) and
     * magicka is PC_BASE_MAGICKA_MULT * intelligence
     * (creaturestats.cpp:397-417 recalculateMagicka @ f4bec41). The
     * fatigue base is kept as it stands (buildPlayer never re-derives
     * it). Currents are then restored to the fortified maxima, the
     * buildPlayer final loop (mechanicsmanagerimp.cpp:234-239 @ f4bec41).
     */
    public void applyDerivedBases(float strength, float endurance, float intelligence) {
        baseHealth = (float) Math.floor(0.5f * (strength + endurance));
        baseMagicka = PC_BASE_MAGICKA_MULT * intelligence;
        restore();
    }

    /** Health maximum: base plus the live fortify bonus. */
    public float maxHealth() {
        return baseHealth + bonusHealth;
    }

    /** Magicka maximum: base plus the live fortify bonus. */
    public float maxMagicka() {
        return baseMagicka + bonusMagicka;
    }

    /** Fatigue maximum: base plus the live fortify bonus. */
    public float maxFatigue() {
        return baseFatigue + bonusFatigue;
    }

    /**
     * OpenMW DynamicStat::setCurrent (stat.cpp:69-91 @ f4bec41) with
     * the defaults (no decrease below zero, no increase above the
     * modified maximum): an increase past the maximum caps at the
     * maximum, unless the pool already sits above it, in which case
     * the above-maximum value is preserved untouched.
     */
    private static float setCurrentValue(float current, float value, float modified) {
        if (value > current) {
            if (value <= modified) {
                return value;
            }
            return current > modified ? current : modified;
        }
        if (value > 0f) {
            return value;
        }
        return current > 0f ? 0f : current;
    }

    public void setCurrentHealth(float value) {
        health = setCurrentValue(health, value, maxHealth());
    }

    public void setCurrentMagicka(float value) {
        magicka = setCurrentValue(magicka, value, maxMagicka());
    }

    public void setCurrentFatigue(float value) {
        fatigue = setCurrentValue(fatigue, value, maxFatigue());
    }

    /** Pulls each current pool down to its fortified maximum. */
    public void clampPools() {
        health = Math.max(0f, Math.min(health, maxHealth()));
        magicka = Math.max(0f, Math.min(magicka, maxMagicka()));
        fatigue = Math.max(0f, Math.min(fatigue, maxFatigue()));
    }

    /** Back to full pools, at the fortified maxima. */
    public void restore() {
        health = maxHealth();
        magicka = maxMagicka();
        fatigue = maxFatigue();
    }

    /** Takes health off, clamped at 0. Non-positive amounts do nothing. */
    public void damage(float amount) {
        if (amount <= 0f || Float.isNaN(amount)) {
            return;
        }
        health = Math.max(0f, health - amount);
    }

    public boolean dead() {
        return health <= 0f;
    }
}
