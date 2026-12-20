package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The ten generation questions and their three answers each, as
 * data. Java has no Fallback store, so the strings ship here in
 * one file: they are the {@code Question_N_Question},
 * {@code Question_N_AnswerOne/Two/Three} fallback values from
 * openmw/files/openmw.cfg:140-188 @ f4bec41, transcribed
 * verbatim (including upstream wording slips such as "Pull out
 * you knife"). The {@code Question_N_Sound} fallback entries are
 * not carried: the question builder constructs the voice path
 * itself (charactercreation.cpp:54 @ f4bec41, see
 * {@link ChargenRules#soundPathFor(int)}), and no voice playback
 * is seated in this port.
 */
public final class ChargenQuestionTexts {
    /** One question with its Combat/Magic/Stealth answers in AnswerOne/Two/Three order. */
    public record QuestionText(String question, String answerOne, String answerTwo, String answerThree) {
    }

    /** The 40 strings in question order 1..10 (openmw.cfg:140-188 @ f4bec41). */
    public static final List<QuestionText> TEXTS = List.of(
        new QuestionText(
            "Before you lies a creature you have never seen before. Its hind leg is caught in a hunter's trap, and you can tell that the leg is broken. What will you do?",
            "Pull out you knife for a short and merciful kill.",
            "Reach into your herbal pouch to find something to ease its suffering before putting it to sleep.",
            "Leave the leg alone, but take the time to observe and learn from this odd creature."),
        new QuestionText(
            "Your mother suggests you to help with work around your family household. Do you decide to...",
            "Help your father with fence post replacement?",
            "Collect a few herbs in the forest for tonight's supper?",
            "Help the fish to find their way into the kitchen?"),
        new QuestionText(
            "Your brother teases you mercilessly in front of everyone with embarrassing details you would rather have forgotten.",
            "Give him a black-eye and dare him to keep it up.",
            "Beat him to the punch and play it up -- if you can control the negative, then he can't embarrass you.",
            "Wait until he sleeps, put his hand in a bowl of water and call everyone around the next day to see the results."),
        new QuestionText(
            "Rumor has it that the King's security console has a new tool at their disposal for sniffing out the truth, which could be used for reading minds.",
            "You recoil at the thought of someone being able to read your thoughts. It's not that you think something that you'll ever act on it.",
            "For those who have done nothing, there is nothing to fear. This is just yet another utility for catching thieves, murderers and plots against the crown.",
            "While you loath the idea of someone reading your mind, you accept that it does have its uses if tempered by law and common sense. You wouldn't believe the mind of a madman."),
        new QuestionText(
            "You are returning home from the market after acquiring supplies, and notice that one of the merchants had given you too much back in change.",
            "How dreadful, what if it was you? You head back to the merchant.",
            "Happy days indeed. Put that extra money towards the needs of your family?",
            "You win some and you lose some. In this case you have won and they have lost, and the oversight is the merchant's problem, not yours, right?"),
        new QuestionText(
            "While at market, a noble yells out to the city watch about a theft. As you turn around a man bumps into you and drops a sack, startled he darts into the crowd.",
            "You pick up the sack and head over to the noble to return his property?",
            "Just walk away, the last thing you need is someone thinking you had anything to do with it?",
            "Finders, keepers... you whistle as you walk away with the bag hidden?"),
        new QuestionText(
            "If it's one thing you hate, it's cleaning out the stalls. It has to be done before sunset before the critters return. On your way there an old friend greets you and offers to help if you promise to help them in the future.",
            "You thank him for the offer but would rather get it over with and not make promises you can't keep?",
            "You reason that two pairs of hands are better than one regardless of the task?",
            "You say that it sounds great and anything is better than cleaning the stalls?"),
        new QuestionText(
            "You just climbed down the ladder after working on the roof. Your mother thanks you for the hard work but just at the moment you notice that a hammer is about to fall down on her head.",
            "You lunge at your mother, pushing her out the way while the hammer falls on top of you?",
            "Try to use the ladder to intercept the hammer before it lands on her?",
            "Warn her to take a step back?"),
        new QuestionText(
            "It's the end of the week, and you have just got your wages for your hard work. You decide to take the quick way back home, darting into a alley only to be confronted by ruffians who demand that you empty your pockets.",
            "You tell them to go pack sand, planting your feet and raising your fists?",
            "Acting dejected, you turn your wages over. You know that you can count on your friends to help you track these brigands down and recover what's yours?",
            "Tossing the sack into the air, you charge the leader who's attention is squarely focused on the coins in flight?"),
        new QuestionText(
            "Upon coming to town, you see a clown running at you with an angry mob following after him.",
            "Stand your ground, you hate clowns?",
            "Move out of the way, letting fate decide the clown's fate?",
            "Come to the clown's aid, clowns are people too?"));

    private ChargenQuestionTexts() {
    }

    /**
     * Texts for a 0-based generation step, the numbering
     * {@code generateClassStep} takes before its internal +1
     * (charactercreation.cpp:47 @ f4bec41). Out-of-range steps
     * answer empty strings, as a missing Fallback key does.
     */
    public static QuestionText textForStep(int step) {
        if (step < 0 || step >= TEXTS.size()) {
            return new QuestionText("", "", "", "");
        }
        return TEXTS.get(step);
    }

    // charactercreation.cpp:45-78, 544 @ f4bec41
    // (sGenerateClassSteps over 10 questions): one shuffled step
    // per question, the shuffle roll uniform in 0..5 as
    // Misc::Rng::rollDice(6) at :61. A null Random rolls 0,
    // keeping the AnswerOne/Two/Three order.
    public static List<ChargenRules.QuestionStep> buildSteps(Random random) {
        return buildSteps(null, random);
    }

    /**
     * Fallback-map variant: {@code Question_<n+1>_Question/AnswerOne/
     * AnswerTwo/AnswerThree} from the map (files/openmw.cfg:140-188
     * @ f4bec41), falling back per-field to {@link #TEXTS} when the map
     * is null or a value is empty (a missing Fallback key reads "").
     */
    public static List<ChargenRules.QuestionStep> buildSteps(io.github.jvmmw.fallback.FallbackMap map,
                                                             Random random) {
        List<ChargenRules.QuestionStep> steps = new ArrayList<>();
        for (int i = 0; i < TEXTS.size(); i++) {
            QuestionText text = TEXTS.get(i);
            String prefix = "Question_" + (i + 1) + "_";
            String question = map == null ? "" : map.getString(prefix + "Question");
            String answerOne = map == null ? "" : map.getString(prefix + "AnswerOne");
            String answerTwo = map == null ? "" : map.getString(prefix + "AnswerTwo");
            String answerThree = map == null ? "" : map.getString(prefix + "AnswerThree");
            int roll = random == null ? 0 : random.nextInt(6);
            steps.add(ChargenRules.generateClassStep(i,
                question.isEmpty() ? text.question() : question,
                answerOne.isEmpty() ? text.answerOne() : answerOne,
                answerTwo.isEmpty() ? text.answerTwo() : answerTwo,
                answerThree.isEmpty() ? text.answerThree() : answerThree, roll));
        }
        return steps;
    }
}