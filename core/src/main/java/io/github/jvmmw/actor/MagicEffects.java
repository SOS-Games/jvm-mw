package io.github.jvmmw.actor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Aggregated magic-effect pools for one actor, keyed by effect, skill,
 * and attribute. OpenMW rebuilds this store from the live effects each
 * update; the one-shot {@link #magnitudeOf(List, int)} helper rebuilds
 * a scratch store per query instead.
 * OpenMW MWMechanics::MagicEffects (magiceffects.cpp @ f4bec41).
 */
public final class MagicEffects {
    private final Map<Long, EffectParam> collection = new HashMap<>();

    /** Reused by the one-shot helpers below; the game loop is single-threaded. */
    private static final MagicEffects SCRATCH = new MagicEffects();

    private static long keyOf(int effectId, int skill, int attribute) {
        return ((long) effectId << 32) | (((long) (skill + 1)) << 16) | (attribute + 1L);
    }

    // magiceffects.cpp:117-129 @ f4bec41 (add): first insert stores the
    // param as-is; later adds merge with truncation.
    public void add(int effectId, int skill, int attribute, EffectParam param) {
        long key = keyOf(effectId, skill, attribute);
        EffectParam existing = collection.get(key);
        if (existing == null) {
            collection.put(key, param);
        } else {
            existing.add(param);
        }
    }

    // magiceffects.cpp:131-134 @ f4bec41 (modifyBase)
    public void modifyBase(int effectId, int skill, int attribute, int diff) {
        long key = keyOf(effectId, skill, attribute);
        EffectParam param = collection.get(key);
        if (param == null) {
            param = new EffectParam();
            collection.put(key, param);
        }
        param.modifyBase(diff);
    }

    // magiceffects.cpp:136-144 @ f4bec41 (getOrDefault by untargeted key).
    // Returns a fresh zero param for absent kinds, as OpenMW returns by value.
    public EffectParam getOrDefault(int effectId) {
        EffectParam param = collection.get(keyOf(effectId, -1, -1));
        return param != null ? param : new EffectParam();
    }

    /** Summed pool magnitude over every key with this effect kind (skill and attribute ignored). */
    public float magnitudeOf(int effectId) {
        float sum = 0f;
        for (Map.Entry<Long, EffectParam> entry : collection.entrySet()) {
            if ((int) (entry.getKey() >> 32) == effectId) {
                sum += entry.getValue().getMagnitude();
            }
        }
        return sum;
    }

    public void clear() {
        collection.clear();
    }

    /** Rebuilds the pools from live instances, in list order (per-add truncation included). */
    public void rebuildFrom(List<EffectInstance> instances) {
        clear();
        if (instances == null) {
            return;
        }
        for (EffectInstance instance : instances) {
            if (instance == null) {
                continue;
            }
            EffectParam param = new EffectParam();
            param.setModifier(instance.lastRolled);
            add(instance.effectId, instance.skill, instance.attribute, param);
        }
    }

    /** One-shot aggregated magnitude for a kind over a live list, via the scratch store. */
    public static float magnitudeOf(List<EffectInstance> instances, int effectId) {
        SCRATCH.rebuildFrom(instances);
        return SCRATCH.magnitudeOf(effectId);
    }
}
