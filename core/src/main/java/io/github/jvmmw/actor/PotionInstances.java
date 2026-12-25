package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.UseRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Drinking a potion at the model layer: one ALCH record in, its
 * effect lines landed on the drinker's live list. The caller owns
 * spending the inventory unit; this class owns which instance
 * group a drink creates and how its magnitudes roll.
 *
 * <p>Upstream a potion use is an apply action with no combat
 * guard (mwclass/potion.cpp:123-132 @ f4bec41; the consume path
 * removes one unit, then casts on self, mwclass/actor.cpp:79-92
 * @ f4bec41). The cast ignores range: self, touch, and target
 * lines each land once on the caster, and the group is Temporary
 * and Stackable, so a second drink adds a second group instead
 * of refreshing the first (mwmechanics/spellcasting.cpp:370-383
 * @ f4bec41). Magnitudes roll fresh on every drink, in each
 * line's own min..max span, the same roll the delivery path
 * makes per application frame. Duration is the line's own,
 * except no-duration kinds, which upstream pins to one tick
 * (spellcasting.cpp:215-216 @ f4bec41; {@link EffectInstances}
 * applies that rule when it fills the instance).</p>
 */
public final class PotionInstances {
    private PotionInstances() {
    }

    /** True for an ALCH record; every other kind resolves to nothing. */
    public static boolean isPotion(EsmObject obj) {
        return UseRules.isPotion(obj);
    }

    /**
     * The lines one drink lands: the potion's own effect lines in
     * file order, whatever their range (upstream ignores range).
     * Empty for a null or non-potion record and for a potion with
     * no effects.
     */
    public static List<EsmEffect> linesFor(EsmObject obj) {
        List<EsmEffect> out = new ArrayList<>();
        if (!isPotion(obj) || obj.effects == null) {
            return out;
        }
        for (EsmEffect line : obj.effects) {
            if (line != null) {
                out.add(line);
            }
        }
        return out;
    }

    /**
     * The instance identity of one drink: temporary and
     * stackable, never equipment, spell-store, or permanent, and
     * resistances apply as for any cast. {@code itemRef} is the
     * item identity beside caster and source; upstream potions
     * carry no item refnum (only enchanted-item casts set one,
     * spellcasting.cpp:291 @ f4bec41), so callers pass "" unless
     * they already key a live group by the potion record.
     */
    public static EffectInstances.Ctx ctxFor(String casterRef, String itemRef) {
        EffectInstances.Ctx ctx = new EffectInstances.Ctx(casterRef, itemRef, true);
        ctx.stackable = true;
        return ctx;
    }

    /**
     * Drinks one potion onto {@code list} under the drinker's own
     * identity (upstream casts with caster and target both the
     * drinker), rolling each line's magnitude in its span from
     * {@code rng} and rating resistance per line. A null rng
     * rolls the span minimum and a zero resistance roll.
     * Returns how many instances landed; zero for a null or
     * non-potion record, an empty-effect potion, or when every
     * line was resisted away. Spending the inventory unit is the
     * caller's job, before or after this call.
     */
    public static int drink(List<EffectInstance> list, EsmObject potion, EsmMagicEffect[] mgefs,
                            MagicRules.Caster caster, MagicRules.Target target, String casterRef,
                            Random rng) {
        return drink(list, potion, mgefs, caster, target, casterRef, "", rng);
    }

    /** {@link #drink(List, EsmObject, EsmMagicEffect[], MagicRules.Caster, MagicRules.Target, String, Random)} with an explicit item identity. */
    public static int drink(List<EffectInstance> list, EsmObject potion, EsmMagicEffect[] mgefs,
                            MagicRules.Caster caster, MagicRules.Target target, String casterRef,
                            String itemRef, Random rng) {
        List<EsmEffect> lines = linesFor(potion);
        if (list == null || lines.isEmpty()) {
            return 0;
        }
        int[] magnitudeRolls = new int[lines.size()];
        float[] resistRolls = new float[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            EsmEffect line = lines.get(i);
            int span = Math.max(0, line.magnMax - line.magnMin);
            magnitudeRolls[i] = rng == null || span == 0 ? 0 : rng.nextInt(span + 1);
            resistRolls[i] = rng == null ? 0f : rng.nextFloat() * 100f;
        }
        return drink(list, potion, mgefs, caster, target, casterRef, itemRef,
            magnitudeRolls, resistRolls);
    }

    /**
     * Drinks one potion with caller-supplied rolls, parallel to
     * the potion's lines (missing entries read as zero, as in
     * {@link EffectInstances#applyLinesEx}). Delivery sites that
     * already roll rolls for their whole spell path use this form
     * so a drink draws from the same stream.
     */
    public static int drink(List<EffectInstance> list, EsmObject potion, EsmMagicEffect[] mgefs,
                            MagicRules.Caster caster, MagicRules.Target target, String casterRef,
                            String itemRef, int[] magnitudeRolls, float[] resistRolls) {
        List<EsmEffect> lines = linesFor(potion);
        if (list == null || lines.isEmpty()) {
            return 0;
        }
        int before = list.size();
        EffectInstances.applyLinesEx(list, lines, mgefs, potion.id, caster, target,
            magnitudeRolls, resistRolls, ctxFor(casterRef, itemRef));
        return list.size() - before;
    }
}
