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
                rolled = (float) (rolled * multiplier);
            }
            EffectInstance existing = find(list, line.effectId, line.skill, line.attribute, source);
            EffectInstance instance = existing != null ? existing : new EffectInstance();
            instance.effectId = line.effectId;
            instance.skill = line.skill;
            instance.attribute = line.attribute;
            instance.magnMin = line.magnMin;
            instance.magnMax = line.magnMax;
            instance.lastRolled = rolled;
            instance.flags = mgef.flags;
            instance.harmful = (mgef.flags & MagicRules.FLAG_HARMFUL) != 0;
            instance.sourceId = source;
            instance.durationTotal = durationTotal;
            instance.timeLeft = durationTotal;
            instance.appliedOnceDone = false;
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
            boolean pending = appliedOnce && !instance.appliedOnceDone;
            float amount = MagicRules.tickAmount(instance.lastRolled, dt, instance.timeLeft, pending);
            if (vitals != null) {
                applyKind(instance, vitals, amount, harmfulOn);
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
                list.remove(i);
            }
        }
        recomputeBonuses(list, vitals);
    }

    private static void applyKind(EffectInstance instance, ActorVitals vitals, float amount, boolean harmfulOn) {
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
            default -> {
                // Fortify kinds feed the bonus recompute; resist, weakness,
                // shield, silence, and sound are passive aggregates.
            }
        }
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
