package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Trainer pure rules: best-3 skill selection, the training
 * price, and the refusal order. Ported from
 * mwgui/trainingwindow.cpp. Skill values arrive as floats in
 * skill-table order; the caller picks base or modified values
 * per the trainers-based-on-base setting (getSkillForTraining
 * at :231-236 @ f4bec41) and supplies the governing attribute.
 * {@link #trainerSkillValues} derives those values from an NPC
 * record the way upstream seeds {@code NpcStats} (mwclass/npc.cpp
 * @ f4bec41), including the autocalc derivation whose template
 * skill bytes are zero.
 */
public final class TrainingRules {
    /**
     * Vanilla GMST iTrainingMod (shipped value 10,
     * defaultgmsts.cpp:1966 @ f4bec41), read at display time
     * (trainingwindow.cpp:118-121 @ f4bec41) and again on click
     * (:172-173 @ f4bec41). Fallback when the caller supplies no
     * loaded GMST value.
     */
    public static final int TRAINING_MOD = 10;

    /**
     * The training GMST, supplied live by the integrator from
     * the loaded cell GMSTs. {@link #VANILLA} carries the
     * shipped Morrowind.esm value and backs the legacy
     * no-override overloads.
     */
    public record Gmsts(int trainingMod) {
        public static final Gmsts VANILLA = new Gmsts(TRAINING_MOD);
    }

    /** Loaded iTrainingMod, else the vanilla value. */
    public static int trainingMod(Integer gmstValue) {
        return gmstValue == null ? TRAINING_MOD : gmstValue;
    }

    /** Skills a trainer offers (trainingwindow.cpp:77 @ f4bec41). */
    public static final int MAX_SKILLS = 3;

    /** Training refusal outcomes in onTrainingSelected order. */
    public enum Refusal {
        NO_GOLD, TRAINER_NOT_BETTER, AT_GOVERNING_ATTRIBUTE, OK
    }

    private TrainingRules() {
    }

    private record Scored(int skillIndex, float value) {
    }

    /**
     * The trainer's best three skills by value, stable in skill
     * order. OpenMW trainingwindow.cpp:85-105 @ f4bec41: a sorted
     * list capped at three; a later skill enters only when it
     * strictly beats the current lowest, then the list re-sorts
     * stably descending. Returns skill indices in value order.
     */
    public static List<Integer> bestSkills(float[] skillValues) {
        List<Scored> skills = new ArrayList<>();
        if (skillValues != null) {
            for (int i = 0; i < skillValues.length; i++) {
                float value = skillValues[i];
                if (skills.size() < MAX_SKILLS) {
                    skills.add(new Scored(i, value));
                    stableSortDescending(skills);
                } else {
                    Scored lowest = skills.get(MAX_SKILLS - 1);
                    if (lowest.value() < value) {
                        skills.set(MAX_SKILLS - 1, new Scored(i, value));
                        stableSortDescending(skills);
                    }
                }
            }
        }
        List<Integer> result = new ArrayList<>(skills.size());
        for (Scored scored : skills) {
            result.add(scored.skillIndex());
        }
        return result;
    }

    // List.sort is stable, matching std::stable_sort with the
    // greater-than comparator (trainingwindow.cpp:81-84 @ f4bec41).
    private static void stableSortDescending(List<Scored> skills) {
        Collections.sort(skills, (a, b) -> Float.compare(b.value(), a.value()));
    }

    /** ESM::Skill::Length (loadskil.hpp @ f4bec41): the NPDT skill-byte count. */
    private static final int SKILL_COUNT = 27;

    /**
     * Trainer skill bases for one NPC record, mirroring the
     * {@code NpcStats} seeding in {@code Npc::ensureCustomData}
     * (mwclass/npc.cpp:334-369 @ f4bec41) that the training
     * window reads through {@code getSkillForTraining}
     * (trainingwindow.cpp:86-89,231-236 @ f4bec41). A
     * non-autocalc record copies its NPDT skill bytes
     * (npc.cpp:338-340 @ f4bec41); an autocalc record derives
     * them via {@code autoCalculateSkills}
     * (npc.cpp:196-254 @ f4bec41), because the 12-byte NPDT
     * form zeroes the template struct
     * (components/esm3/loadnpc.cpp:95-99 @ f4bec41), so reading
     * {@code npc.skills} for an autocalc trainer offers every
     * skill at 0. The result is indexed by skill-table index,
     * the order {@link #bestSkills(float[])} consumes. Null
     * class/race/skill rows contribute no bonus. Bases only:
     * the modified branch of getSkillForTraining (the shipped
     * default, files/settings-default.cfg Game false
     * @ f4bec41) adds live effect bonuses no template record
     * carries.
     */
    public static float[] trainerSkillValues(EsmNpc npc, EsmClass clazz, EsmRace race,
                                             EsmSkill[] skillsByIndex) {
        int count = npc != null && npc.skills != null ? npc.skills.length : SKILL_COUNT;
        float[] values = new float[count];
        if (npc == null) {
            return values;
        }
        if (!npc.autocalc) {
            for (int i = 0; i < count; i++) {
                values[i] = npc.skills[i];
            }
            return values;
        }
        for (int i = 0; i < count; i++) {
            values[i] = trainerSkillValue(npc, clazz, race, skillsByIndex, i);
        }
        return values;
    }

    /**
     * One trainer skill base; see {@link #trainerSkillValues}.
     * An out-of-range index or a null record reads 0, the
     * fresh {@code SkillValue} base upstream derives from
     * (mwmechanics/npcstats.cpp:33-34 @ f4bec41).
     */
    public static float trainerSkillValue(EsmNpc npc, EsmClass clazz, EsmRace race,
                                          EsmSkill[] skillsByIndex, int skillIndex) {
        if (skillIndex < 0 || skillIndex >= SKILL_COUNT || npc == null) {
            return 0f;
        }
        if (!npc.autocalc) {
            return skillIndex < npc.skills.length ? npc.skills[skillIndex] : 0f;
        }
        // autoCalculateSkills pass 1 (npc.cpp:205-217 @ f4bec41):
        // minor +10, major +25 per class pair slot naming this
        // skill. Upstream guards each pair value through
        // Skill::indexToRefId (:212), empty outside 0..Length
        // (loadskil.cpp:131-135 @ f4bec41); equality with the
        // already-validated index subsumes that guard here, and
        // repeated pair entries accumulate, as upstream loops do.
        float base = 0f;
        if (clazz != null) {
            for (int i = 0; i < 2; i++) {
                float bonus = i == 0 ? 10f : 25f;
                for (int slot = 0; slot < clazz.skillPairs.length; slot++) {
                    if (clazz.skillAt(slot, i == 1) == skillIndex) {
                        base += bonus;
                    }
                }
            }
        }
        // Pass 2 (npc.cpp:219-254 @ f4bec41): +5, the race's
        // first matching RADT bonus, +5 specialization bonus
        // inside the class specialization, and
        // (level - 1) times (majority + specialization)
        // multipliers, rounded half-to-even and capped at 100
        // (level 0 keeps the -1 term, :252-253).
        float majorMultiplier = clazz != null && isClassSkill(clazz, skillIndex) ? 1.0f : 0.1f;
        float specMultiplier = 0f;
        int specBonus = 0;
        EsmSkill skill = skillsByIndex != null && skillIndex < skillsByIndex.length
            ? skillsByIndex[skillIndex] : null;
        if (clazz != null && skill != null && skill.specialization == clazz.specialization) {
            specMultiplier = 0.5f;
            specBonus = 5;
        }
        float derived = base + 5 + raceSkillBonus(race, skillIndex) + specBonus
            + (npc.level - 1) * (majorMultiplier + specMultiplier);
        return Math.min(roundHalfEven(derived), 100f);
    }

    // npc.cpp:233-241 @ f4bec41: either pair position counts.
    private static boolean isClassSkill(EsmClass clazz, int skillIndex) {
        for (int slot = 0; slot < clazz.skillPairs.length; slot++) {
            if (clazz.skillAt(slot, false) == skillIndex || clazz.skillAt(slot, true) == skillIndex) {
                return true;
            }
        }
        return false;
    }

    // npc.cpp:228-231 @ f4bec41: the race's first RADT bonus
    // entry naming the skill index wins.
    private static int raceSkillBonus(EsmRace race, int skillIndex) {
        if (race == null) {
            return 0;
        }
        for (int[] pair : race.skillBonuses) {
            if (pair != null && pair.length >= 2 && pair[0] == skillIndex) {
                return pair[1];
            }
        }
        return 0;
    }

    // npc.cpp:96-107 @ f4bec41 (round_ieee_754): round half to even.
    private static float roundHalfEven(float f) {
        float i = (float) Math.floor(f);
        float frac = f - i;
        if (frac < 0.5f) {
            return i;
        }
        if (frac > 0.5f) {
            return i + 1f;
        }
        return isEven(i) ? i : i + 1f;
    }

    // npc.cpp:89-94 @ f4bec41 (isEven): 2 * trunc(d / 2) == d.
    private static boolean isEven(double d) {
        double half = d / 2.0;
        double intPart = half < 0 ? Math.ceil(half) : Math.floor(half);
        return 2.0 * intPart == d;
    }

    /**
     * Raw training price before any floor or barter offer,
     * vanilla GMST. OpenMW trainingwindow.cpp:172-174 @ f4bec41
     * (onTrainingSelected): (int)(playerBase * iTrainingMod)
     * with no floor at click time.
     */
    public static int basePrice(float playerBaseSkill) {
        return basePrice((Integer) null, playerBaseSkill);
    }

    /**
     * Raw training price with the loaded iTrainingMod; null
     * falls back to the vanilla value (see basePrice(float)).
     */
    public static int basePrice(Integer trainingMod, float playerBaseSkill) {
        return (int) (playerBaseSkill * trainingMod(trainingMod));
    }

    /** Raw training price with supplied GMSTs; null reads vanilla. */
    public static int basePrice(Gmsts gmsts, float playerBaseSkill) {
        Gmsts g = gmsts == null ? Gmsts.VANILLA : gmsts;
        return basePrice(Integer.valueOf(g.trainingMod()), playerBaseSkill);
    }

    /**
     * Displayed training price before the barter offer, vanilla
     * GMST. OpenMW trainingwindow.cpp:118-121 @ f4bec41
     * (setPtr): the same product floored at 1.
     */
    public static int displayPrice(float playerBaseSkill) {
        return Math.max(1, basePrice(playerBaseSkill));
    }

    /**
     * Displayed training price with the loaded iTrainingMod;
     * null falls back to the vanilla value (see
     * displayPrice(float)).
     */
    public static int displayPrice(Integer trainingMod, float playerBaseSkill) {
        return Math.max(1, basePrice(trainingMod, playerBaseSkill));
    }

    /** Displayed training price with supplied GMSTs; null reads vanilla. */
    public static int displayPrice(Gmsts gmsts, float playerBaseSkill) {
        Gmsts g = gmsts == null ? Gmsts.VANILLA : gmsts;
        return displayPrice(Integer.valueOf(g.trainingMod()), playerBaseSkill);
    }

    /**
     * Refusal check in onTrainingSelected order. OpenMW
     * trainingwindow.cpp:163-192 @ f4bec41: price over gold
     * (silent return), trainer value at or under the player's
     * base, then player base at or over the governing attribute.
     * The price here is the post-offer price the caller computed;
     * the gold refusal is silent in OpenMW, so screens may map
     * NO_GOLD to no message.
     */
    public static Refusal refusal(int priceAfterOffer, int playerGold, float trainerValue, float playerBase,
                                  float governingAttributeModified) {
        if (priceAfterOffer > playerGold) {
            return Refusal.NO_GOLD;
        }
        if (trainerValue <= playerBase) {
            return Refusal.TRAINER_NOT_BETTER;
        }
        if (playerBase >= governingAttributeModified) {
            return Refusal.AT_GOVERNING_ATTRIBUTE;
        }
        return Refusal.OK;
    }
}
