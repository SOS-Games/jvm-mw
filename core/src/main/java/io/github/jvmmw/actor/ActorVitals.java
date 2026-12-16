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

    public float health;
    public float magicka;
    public float fatigue;
    public float baseHealth;
    public float baseMagicka;
    public float baseFatigue;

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

    /** Back to full pools. */
    public void restore() {
        health = baseHealth;
        magicka = baseMagicka;
        fatigue = baseFatigue;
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
