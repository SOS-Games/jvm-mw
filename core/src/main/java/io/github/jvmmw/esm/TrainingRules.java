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
 */
public final class TrainingRules {
    /** Vanilla GMST iTrainingMod (trainingwindow.cpp:118-121 @ f4bec41). */
    public static final int TRAINING_MOD = 10;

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

    /**
     * Raw training price before any floor or barter offer.
     * OpenMW trainingwindow.cpp:172-174 @ f4bec41
     * (onTrainingSelected): (int)(playerBase * iTrainingMod)
     * with no floor at click time.
     */
    public static int basePrice(float playerBaseSkill) {
        return (int) (playerBaseSkill * TRAINING_MOD);
    }

    /**
     * Displayed training price before the barter offer. OpenMW
     * trainingwindow.cpp:118-121 @ f4bec41 (setPtr): the same
     * product floored at 1.
     */
    public static int displayPrice(float playerBaseSkill) {
        return Math.max(1, basePrice(playerBaseSkill));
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
