package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;

import java.util.List;
import java.util.Locale;

/**
 * Live-effect storage operations: landing effect lines on one
 * actor's list with refresh-not-stack semantics, and the pure
 * tick that moves {@link ActorVitals} pools over time. Every
 * actor owns one list; this class holds no state of its own.
 * A tick allocates nothing.
 */
public final class EffectInstances {
    private EffectInstances() {
    }

    /**
     * Lands effect lines on {@code list}. Magnitude rolls once per
     * application, then scales by the resistance multiplier unless
     * the target is the caster or the kind has no resistance entry;
     * a zero multiplier creates nothing. An entry with the same
     * effect, skill, attribute, and source refreshes in place; a
     * different source coexists. {@code magnitudeRolls} and
     * {@code resistRolls} run parallel to {@code lines}; missing
     * entries read as 0.
     */
    public static void applyLines(List<EffectInstance> list, List<EsmEffect> lines,
                                  EsmMagicEffect[] mgefs, String sourceId,
                                  MagicRules.Caster caster, MagicRules.Target target,
                                  int[] magnitudeRolls, int[] resistRolls) {
        if (list == null || lines == null) {
            return;
        }
        String source = sourceId == null ? "" : sourceId.toLowerCase(Locale.ROOT);
        double casterUncapped = caster == null ? 100.0 : caster.uncappedChance;
        boolean targetIsCaster = target != null && target.isCaster;
        double targetWillpower = target == null ? 0.0 : target.willpower;
        double targetLuck = target == null ? 0.0 : target.luck;
        double targetFatigueTerm = target == null ? 1.0 : target.fatigueTerm;
        for (int i = 0; i < lines.size(); i++) {
            EsmEffect line = lines.get(i);
            EsmMagicEffect mgef = MagicRules.mgefAt(mgefs, line.effectId);
            if (mgef == null) {
                continue;
            }
            float durationTotal = (mgef.flags & MagicRules.FLAG_NO_DURATION) != 0
                ? 1f : line.duration;
            int magnitudeRoll = magnitudeRolls != null && i < magnitudeRolls.length ? magnitudeRolls[i] : 0;
            float rolled = MagicRules.magnitudeFor(line, mgef, magnitudeRoll);
            float resistMultiplier = 1f;
            if (!targetIsCaster && MagicRules.hasResistEntry(line.effectId)) {
                int resistRoll = resistRolls != null && i < resistRolls.length ? resistRolls[i] : 0;
                boolean noMagnitude = (mgef.flags & MagicRules.FLAG_NO_MAGNITUDE) != 0;
                double percent = MagicRules.resistancePercent(line.effectId,
                    MagicRules.resistanceAttr(list, line.effectId), noMagnitude,
                    targetWillpower, targetLuck, targetFatigueTerm, casterUncapped, resistRoll);
                double multiplier = 1.0 - percent / 100.0;
                if (multiplier == 0.0) {
                    continue;
                }
                resistMultiplier = (float) multiplier;
                rolled = (float) (rolled * multiplier);
            }
            EffectInstance existing = find(list, line.effectId, line.skill, line.attribute, source);
            EffectInstance instance = existing != null ? existing : new EffectInstance();
            // OpenMW spelleffects.cpp:1251-1255 @ f4bec41: a landed applied-once effect
            // ignores later applications, so a refresh keeps its roll and only
            // restarts the clock. Re-rolling here would double-apply the pools.
            boolean keepLanded = existing != null && existing.appliedOnceDone
                && (mgef.flags & MagicRules.FLAG_APPLIED_ONCE) != 0;
            instance.effectId = line.effectId;
            instance.skill = line.skill;
            instance.attribute = line.attribute;
            instance.magnMin = line.magnMin;
            instance.magnMax = line.magnMax;
            if (!keepLanded) {
                instance.lastRolled = rolled;
                instance.resistMultiplier = resistMultiplier;
                instance.appliedOnceDone = false;
            }
            instance.flags = mgef.flags;
            instance.harmful = (mgef.flags & MagicRules.FLAG_HARMFUL) != 0;
            instance.sourceId = source;
            instance.durationTotal = durationTotal;
            instance.timeLeft = durationTotal;
            if (existing == null) {
                list.add(instance);
            }
        }
    }

    private static EffectInstance find(List<EffectInstance> list, int effectId, int skill,
                                       int attribute, String sourceId) {
        for (EffectInstance instance : list) {
            if (instance != null
                && instance.effectId == effectId
                && instance.skill == skill
                && instance.attribute == attribute
                && sourceId.equals(instance.sourceId)) {
                return instance;
            }
        }
        return null;
    }

    /**
     * One tick over {@code list}. Fortify bonuses recompute from
     * the live aggregates first and again after expiry, with pools
     * clamped to the fortified maxima both times. Damage kinds
     * move pools only while {@code harmfulOn} holds; restore kinds
     * always heal. A {@code dt} of 0 lands applied-once kinds in
     * full and continuous kinds not at all.
     */
    public static void tick(List<EffectInstance> list, ActorVitals vitals, float dt, boolean harmfulOn) {
        tick(list, vitals, dt, harmfulOn, null);
    }

    /**
     * Tick with per-tick re-rolls for continuous kinds.
     * OpenMW spelleffects.cpp:1354 @ f4bec41 re-rolls the magnitude on
     * every application frame; continuous kinds here re-roll each
     * tick against the resistance multiplier fixed at application,
     * and passive aggregates read the fresh roll. A null rng keeps
     * the rolled-once behavior. Applied-once kinds never re-roll.
     */
    public static void tick(List<EffectInstance> list, ActorVitals vitals, float dt, boolean harmfulOn,
                            java.util.Random rng) {
        tick(list, vitals, null, dt, harmfulOn, rng);
    }

    /**
     * Tick with attribute and skill pools. A null {@code stats} skips
     * the attribute and skill kinds (the vitals-only behavior). Landed
     * drain, fortify, and absorb instances reverse their pool writes
     * once when they expire, per removeMagicEffect.
     */
    public static void tick(List<EffectInstance> list, ActorVitals vitals, ActorStats stats, float dt,
                            boolean harmfulOn, java.util.Random rng) {
        if (list == null) {
            return;
        }
        recomputeBonuses(list, vitals);
        for (int i = 0; i < list.size(); i++) {
            EffectInstance instance = list.get(i);
            if (instance == null) {
                continue;
            }
            boolean appliedOnce = (instance.flags & MagicRules.FLAG_APPLIED_ONCE) != 0;
            // Zero-duration kinds land in full once, like the wrapper's
            // duration==0 path (spelleffects.cpp:1360 @ f4bec41).
            boolean onceKind = appliedOnce || instance.durationTotal <= 0f;
            boolean pending = onceKind && !instance.appliedOnceDone;
            float rolled = instance.lastRolled;
            if (rng != null && !appliedOnce) {
                int span = Math.max(0, instance.magnMax - instance.magnMin);
                float fresh = instance.magnMin + (span == 0 ? 0 : rng.nextInt(span + 1));
                rolled = fresh * instance.resistMultiplier;
                instance.lastRolled = rolled;
            }
            // OpenMW spelleffects.cpp:1251-1255 @ f4bec41: a landed applied-once
            // effect is not applied again while it stays active.
            float amount = onceKind && !pending ? 0f
                : MagicRules.tickAmount(rolled, dt, instance.timeLeft, pending);
            if (vitals != null && amount != 0f) {
                applyKind(instance, vitals, stats, amount, harmfulOn);
            }
            if (pending) {
                instance.appliedOnceDone = true;
            }
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            EffectInstance instance = list.get(i);
            if (instance == null) {
                list.remove(i);
                continue;
            }
            instance.timeLeft = Math.max(0f, instance.timeLeft - dt);
            if (instance.timeLeft <= 0f) {
                if (vitals != null && stats != null && instance.appliedOnceDone) {
                    reverseKind(instance, stats);
                }
                list.remove(i);
            }
        }
        recomputeBonuses(list, vitals);
    }

    private static void applyKind(EffectInstance instance, ActorVitals vitals, ActorStats stats, float amount,
                                  boolean harmfulOn) {
        switch (instance.effectId) {
            case MagicRules.EFFECT_FIRE_DAMAGE, MagicRules.EFFECT_SHOCK_DAMAGE,
                 MagicRules.EFFECT_FROST_DAMAGE, MagicRules.EFFECT_DAMAGE_HEALTH,
                 MagicRules.EFFECT_POISON -> {
                if (harmfulOn) {
                    vitals.damage(amount);
                }
            }
            case MagicRules.EFFECT_DAMAGE_MAGICKA -> {
                if (harmfulOn) {
                    vitals.magicka = Math.max(0f, vitals.magicka - amount);
                }
            }
            case MagicRules.EFFECT_DAMAGE_FATIGUE -> {
                if (harmfulOn) {
                    vitals.fatigue = Math.max(0f, vitals.fatigue - amount);
                }
            }
            case MagicRules.EFFECT_RESTORE_HEALTH -> {
                if (amount > 0f) {
                    vitals.health = Math.min(vitals.maxHealth(), vitals.health + amount);
                }
            }
            case MagicRules.EFFECT_RESTORE_MAGICKA -> {
                if (amount > 0f) {
                    vitals.magicka = Math.min(vitals.maxMagicka(), vitals.magicka + amount);
                }
            }
            case MagicRules.EFFECT_RESTORE_FATIGUE -> {
                if (amount > 0f) {
                    vitals.fatigue = Math.min(vitals.maxFatigue(), vitals.fatigue + amount);
                }
            }
            case MagicRules.EFFECT_DAMAGE_ATTRIBUTE -> {
                if (harmfulOn && stats != null) {
                    damageAttribute(instance, stats, amount);
                }
            }
            case MagicRules.EFFECT_DRAIN_ATTRIBUTE -> {
                if (harmfulOn && stats != null) {
                    AttributeValue pool = attributePool(stats, instance.attribute);
                    if (pool != null) {
                        pool.damage(amount);
                    }
                }
            }
            case MagicRules.EFFECT_FORTIFY_ATTRIBUTE -> {
                if (stats != null) {
                    fortifyAttribute(instance, stats, amount);
                }
            }
            case MagicRules.EFFECT_RESTORE_ATTRIBUTE -> {
                if (stats != null) {
                    restoreAttribute(instance, stats, amount);
                }
            }
            case MagicRules.EFFECT_ABSORB_ATTRIBUTE -> {
                // Target side only; the caster gain needs a caster stats
                // reference no live instance carries (ledger DIFFERS).
                if (harmfulOn && stats != null) {
                    AttributeValue pool = attributePool(stats, instance.attribute);
                    if (pool != null) {
                        pool.damage(amount);
                    }
                }
            }
            case MagicRules.EFFECT_DAMAGE_SKILL -> {
                if (harmfulOn && stats != null && stats.npcKind) {
                    damageSkill(instance, stats, amount);
                }
            }
            case MagicRules.EFFECT_DRAIN_SKILL -> {
                if (harmfulOn && stats != null && stats.npcKind) {
                    SkillValue pool = skillPool(stats, instance.skill);
                    if (pool != null) {
                        pool.damage(amount);
                    }
                }
            }
            case MagicRules.EFFECT_FORTIFY_SKILL -> {
                if (stats != null && stats.npcKind) {
                    fortifySkill(instance, stats, amount);
                }
            }
            case MagicRules.EFFECT_RESTORE_SKILL -> {
                if (stats != null && stats.npcKind) {
                    restoreSkill(instance, stats, amount);
                }
            }
            case MagicRules.EFFECT_ABSORB_SKILL -> {
                if (harmfulOn && stats != null && stats.npcKind) {
                    SkillValue pool = skillPool(stats, instance.skill);
                    if (pool != null) {
                        pool.damage(amount);
                    }
                }
            }
            default -> {
                // Fortify pool kinds feed the bonus recompute; resist, weakness,
                // shield, silence, and sound are passive aggregates.
            }
        }
    }

    /**
     * Drops every instance, reversing landed pool writes first. Used when
     * a whole list goes away at once (respawn, cell change) instead of
     * expiring one by one.
     */
    public static void clear(List<EffectInstance> list, ActorStats stats) {
        if (list == null) {
            return;
        }
        if (stats != null) {
            for (EffectInstance instance : list) {
                if (instance != null && instance.appliedOnceDone) {
                    reverseKind(instance, stats);
                }
            }
        }
        list.clear();
    }

    /**
     * Undoes a landed instance's pool writes once at expiry, per
     * removeMagicEffect (spelleffects.cpp:1145-1197 @ f4bec41). Damage
     * and restore kinds are permanent or instant and never reverse.
     * Absorb reverses the target side only.
     */
    private static void reverseKind(EffectInstance instance, ActorStats stats) {
        float roll = instance.lastRolled;
        switch (instance.effectId) {
            case MagicRules.EFFECT_DRAIN_ATTRIBUTE, MagicRules.EFFECT_ABSORB_ATTRIBUTE ->
                restoreAttribute(instance, stats, roll);
            case MagicRules.EFFECT_FORTIFY_ATTRIBUTE -> fortifyAttribute(instance, stats, -roll);
            case MagicRules.EFFECT_DRAIN_SKILL -> {
                if (stats.npcKind) {
                    restoreSkill(instance, stats, roll);
                }
            }
            case MagicRules.EFFECT_ABSORB_SKILL -> {
                if (stats.npcKind) {
                    restoreSkill(instance, stats, roll);
                }
            }
            case MagicRules.EFFECT_FORTIFY_SKILL -> {
                if (stats.npcKind) {
                    fortifySkill(instance, stats, -roll);
                }
            }
            default -> {
            }
        }
    }

    // OpenMW spelleffects.cpp:87-96 @ f4bec41: Damage Attribute caps at the modified value.
    private static void damageAttribute(EffectInstance instance, ActorStats stats, float amount) {
        AttributeValue pool = attributePool(stats, instance.attribute);
        if (pool != null) {
            pool.damage(Math.min(pool.getModified(), amount));
        }
    }

    // OpenMW spelleffects.cpp:98-105 @ f4bec41
    private static void restoreAttribute(EffectInstance instance, ActorStats stats, float amount) {
        AttributeValue pool = attributePool(stats, instance.attribute);
        if (pool != null) {
            pool.restore(amount);
        }
    }

    // OpenMW spelleffects.cpp:107-114 @ f4bec41
    private static void fortifyAttribute(EffectInstance instance, ActorStats stats, float amount) {
        AttributeValue pool = attributePool(stats, instance.attribute);
        if (pool != null) {
            pool.setModifier(pool.getModifier() + amount);
        }
    }

    // OpenMW spelleffects.cpp:116-123 @ f4bec41: Damage Skill caps at the modified value.
    private static void damageSkill(EffectInstance instance, ActorStats stats, float amount) {
        SkillValue pool = skillPool(stats, instance.skill);
        if (pool != null) {
            pool.damage(Math.min(pool.getModified(), amount));
        }
    }

    // OpenMW spelleffects.cpp:125-130 @ f4bec41
    private static void restoreSkill(EffectInstance instance, ActorStats stats, float amount) {
        SkillValue pool = skillPool(stats, instance.skill);
        if (pool != null) {
            pool.restore(amount);
        }
    }

    // OpenMW spelleffects.cpp:132-137 @ f4bec41
    private static void fortifySkill(EffectInstance instance, ActorStats stats, float amount) {
        SkillValue pool = skillPool(stats, instance.skill);
        if (pool != null) {
            pool.setModifier(pool.getModifier() + amount);
        }
    }

    private static AttributeValue attributePool(ActorStats stats, int index) {
        return index >= 0 && index < stats.attributes.length ? stats.attributes[index] : null;
    }

    private static SkillValue skillPool(ActorStats stats, int index) {
        return index >= 0 && index < stats.skills.length ? stats.skills[index] : null;
    }

    /** Fortify pool bonuses are the live kind sums, never a stored delta. */
    private static void recomputeBonuses(List<EffectInstance> list, ActorVitals vitals) {
        if (vitals == null) {
            return;
        }
        vitals.bonusHealth = sumKind(list, MagicRules.EFFECT_FORTIFY_HEALTH);
        vitals.bonusMagicka = sumKind(list, MagicRules.EFFECT_FORTIFY_MAGICKA);
        vitals.bonusFatigue = sumKind(list, MagicRules.EFFECT_FORTIFY_FATIGUE);
        vitals.clampPools();
    }

    private static float sumKind(List<EffectInstance> list, int effectId) {
        float sum = 0f;
        for (int i = 0; i < list.size(); i++) {
            EffectInstance instance = list.get(i);
            if (instance != null && instance.effectId == effectId) {
                sum += instance.lastRolled;
            }
        }
        return sum;
    }

    /** Sum of rolled magnitudes over entries matching kind, skill, and attribute. */
    public static float aggregate(List<EffectInstance> list, int effectId, int skill, int attribute) {
        if (list == null) {
            return 0f;
        }
        float sum = 0f;
        for (EffectInstance instance : list) {
            if (instance != null
                && instance.effectId == effectId
                && instance.skill == skill
                && instance.attribute == attribute) {
                sum += instance.lastRolled;
            }
        }
        return sum;
    }

    /**
     * False only when the spell has at least one line, every line's
     * effect row carries the non-recastable flag, and an instance
     * from this spell is already live.
     */
    public static boolean canRecast(List<EffectInstance> list, EsmSpell spell, EsmMagicEffect[] mgefs) {
        if (spell == null || spell.effects.isEmpty() || list == null) {
            return true;
        }
        for (EsmEffect line : spell.effects) {
            EsmMagicEffect mgef = MagicRules.mgefAt(mgefs, line.effectId);
            if (mgef == null || (mgef.flags & MagicRules.FLAG_NON_RECASTABLE) == 0) {
                return true;
            }
        }
        String source = spell.id == null ? "" : spell.id.toLowerCase(Locale.ROOT);
        for (EffectInstance instance : list) {
            if (instance != null && source.equals(instance.sourceId)) {
                return false;
            }
        }
        return true;
    }
}
