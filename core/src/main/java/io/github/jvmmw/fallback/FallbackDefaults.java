package io.github.jvmmw.fallback;

import java.util.List;
import java.util.Map;

/**
 * Shipped fallback defaults, transcribed from
 * {@code files/openmw.cfg} @ f4bec41 for the keys this port already
 * hardcodes: character-creation questions, underwater fog/color, and
 * the clear-weather cycle (sun times, transition quads, stars, and the
 * 16 Clear colors). {@code Question_N_Sound} keys are deferred: the
 * question builder constructs the voice path itself today.
 *
 * <p>Mechanism: {@link FallbackMap#init} is putIfAbsent, so defaults are
 * seeded FIRST and a user cfg value seeded afterwards never overwrites
 * them; seeding user values first keeps the user's. Parent wiring seeds
 * these before the user sources in {@code FallbackSeeder}.
 */
// OpenMW files/openmw.cfg @ f4bec41
public final class FallbackDefaults {
    private FallbackDefaults() {
    }

    // OpenMW files/openmw.cfg:60,64-65,140-188,214-217,238-256,265,268-283,288 @ f4bec41
    public static final List<String> TOKENS = List.of(
            // files/openmw.cfg:60 @ f4bec41
            "Water_UnderwaterDayFog,2.5",
            // files/openmw.cfg:64 @ f4bec41
            "Water_UnderwaterColor,012,030,037",
            // files/openmw.cfg:65 @ f4bec41
            "Water_UnderwaterColorWeight,0.85",
            // files/openmw.cfg:140-143 @ f4bec41
            "Question_1_Question,Before you lies a creature you have never seen before. Its hind leg is caught in a hunter's trap, and you can tell that the leg is broken. What will you do?",
            "Question_1_AnswerOne,Pull out you knife for a short and merciful kill.",
            "Question_1_AnswerTwo,Reach into your herbal pouch to find something to ease its suffering before putting it to sleep.",
            "Question_1_AnswerThree,Leave the leg alone, but take the time to observe and learn from this odd creature.",
            // files/openmw.cfg:145-148 @ f4bec41
            "Question_2_Question,Your mother suggests you to help with work around your family household. Do you decide to...",
            "Question_2_AnswerOne,Help your father with fence post replacement?",
            "Question_2_AnswerTwo,Collect a few herbs in the forest for tonight's supper?",
            "Question_2_AnswerThree,Help the fish to find their way into the kitchen?",
            // files/openmw.cfg:150-153 @ f4bec41
            "Question_3_Question,Your brother teases you mercilessly in front of everyone with embarrassing details you would rather have forgotten.",
            "Question_3_AnswerOne,Give him a black-eye and dare him to keep it up.",
            "Question_3_AnswerTwo,Beat him to the punch and play it up -- if you can control the negative, then he can't embarrass you.",
            "Question_3_AnswerThree,Wait until he sleeps, put his hand in a bowl of water and call everyone around the next day to see the results.",
            // files/openmw.cfg:155-158 @ f4bec41
            "Question_4_Question,Rumor has it that the King's security console has a new tool at their disposal for sniffing out the truth, which could be used for reading minds.",
            "Question_4_AnswerOne,You recoil at the thought of someone being able to read your thoughts. It's not that you think something that you'll ever act on it.",
            "Question_4_AnswerTwo,For those who have done nothing, there is nothing to fear. This is just yet another utility for catching thieves, murderers and plots against the crown.",
            "Question_4_AnswerThree,While you loath the idea of someone reading your mind, you accept that it does have its uses if tempered by law and common sense. You wouldn't believe the mind of a madman.",
            // files/openmw.cfg:160-163 @ f4bec41
            "Question_5_Question,You are returning home from the market after acquiring supplies, and notice that one of the merchants had given you too much back in change.",
            "Question_5_AnswerOne,How dreadful, what if it was you? You head back to the merchant.",
            "Question_5_AnswerTwo,Happy days indeed. Put that extra money towards the needs of your family?",
            "Question_5_AnswerThree,You win some and you lose some. In this case you have won and they have lost, and the oversight is the merchant's problem, not yours, right?",
            // files/openmw.cfg:165-168 @ f4bec41
            "Question_6_Question,While at market, a noble yells out to the city watch about a theft. As you turn around a man bumps into you and drops a sack, startled he darts into the crowd.",
            "Question_6_AnswerOne,You pick up the sack and head over to the noble to return his property?",
            "Question_6_AnswerTwo,Just walk away, the last thing you need is someone thinking you had anything to do with it?",
            "Question_6_AnswerThree,Finders, keepers... you whistle as you walk away with the bag hidden?",
            // files/openmw.cfg:170-173 @ f4bec41
            "Question_7_Question,If it's one thing you hate, it's cleaning out the stalls. It has to be done before sunset before the critters return. On your way there an old friend greets you and offers to help if you promise to help them in the future.",
            "Question_7_AnswerOne,You thank him for the offer but would rather get it over with and not make promises you can't keep?",
            "Question_7_AnswerTwo,You reason that two pairs of hands are better than one regardless of the task?",
            "Question_7_AnswerThree,You say that it sounds great and anything is better than cleaning the stalls?",
            // files/openmw.cfg:175-178 @ f4bec41
            "Question_8_Question,You just climbed down the ladder after working on the roof. Your mother thanks you for the hard work but just at the moment you notice that a hammer is about to fall down on her head.",
            "Question_8_AnswerOne,You lunge at your mother, pushing her out the way while the hammer falls on top of you?",
            "Question_8_AnswerTwo,Try to use the ladder to intercept the hammer before it lands on her?",
            "Question_8_AnswerThree,Warn her to take a step back?",
            // files/openmw.cfg:180-183 @ f4bec41
            "Question_9_Question,It's the end of the week, and you have just got your wages for your hard work. You decide to take the quick way back home, darting into a alley only to be confronted by ruffians who demand that you empty your pockets.",
            "Question_9_AnswerOne,You tell them to go pack sand, planting your feet and raising your fists?",
            "Question_9_AnswerTwo,Acting dejected, you turn your wages over. You know that you can count on your friends to help you track these brigands down and recover what's yours?",
            "Question_9_AnswerThree,Tossing the sack into the air, you charge the leader who's attention is squarely focused on the coins in flight?",
            // files/openmw.cfg:185-188 @ f4bec41
            "Question_10_Question,Upon coming to town, you see a clown running at you with an angry mob following after him.",
            "Question_10_AnswerOne,Stand your ground, you hate clowns?",
            "Question_10_AnswerTwo,Move out of the way, letting fate decide the clown's fate?",
            "Question_10_AnswerThree,Come to the clown's aid, clowns are people too?",
            // files/openmw.cfg:214-217 @ f4bec41
            "Weather_Sunrise_Time,6",
            "Weather_Sunset_Time,18",
            "Weather_Sunrise_Duration,2",
            "Weather_Sunset_Duration,2",
            // files/openmw.cfg:238-241 @ f4bec41
            "Weather_Sky_Pre-Sunrise_Time,.5",
            "Weather_Sky_Post-Sunrise_Time,1",
            "Weather_Sky_Pre-Sunset_Time,1.5",
            "Weather_Sky_Post-Sunset_Time,.5",
            // files/openmw.cfg:242-245 @ f4bec41
            "Weather_Ambient_Pre-Sunrise_Time,.5",
            "Weather_Ambient_Post-Sunrise_Time,2",
            "Weather_Ambient_Pre-Sunset_Time,1",
            "Weather_Ambient_Post-Sunset_Time,1.25",
            // files/openmw.cfg:246-249 @ f4bec41
            "Weather_Fog_Pre-Sunrise_Time,.5",
            "Weather_Fog_Post-Sunrise_Time,1",
            "Weather_Fog_Pre-Sunset_Time,2",
            "Weather_Fog_Post-Sunset_Time,1",
            // files/openmw.cfg:250-253 @ f4bec41
            "Weather_Sun_Pre-Sunrise_Time,0",
            "Weather_Sun_Post-Sunrise_Time,0",
            "Weather_Sun_Pre-Sunset_Time,1",
            "Weather_Sun_Post-Sunset_Time,1.25",
            // files/openmw.cfg:254-256 @ f4bec41
            "Weather_Stars_Post-Sunset_Start,1",
            "Weather_Stars_Pre-Sunrise_Finish,2",
            "Weather_Stars_Fading_Duration,2",
            // files/openmw.cfg:265 @ f4bec41
            "Weather_Clear_Cloud_Texture,Tx_Sky_Clear.dds",
            // files/openmw.cfg:268-271 @ f4bec41
            "Weather_Clear_Sky_Sunrise_Color,117,141,164",
            "Weather_Clear_Sky_Day_Color,095,135,203",
            "Weather_Clear_Sky_Sunset_Color,056,089,129",
            "Weather_Clear_Sky_Night_Color,009,010,011",
            // files/openmw.cfg:272-275 @ f4bec41
            "Weather_Clear_Fog_Sunrise_Color,255,189,157",
            "Weather_Clear_Fog_Day_Color,206,227,255",
            "Weather_Clear_Fog_Sunset_Color,255,189,157",
            "Weather_Clear_Fog_Night_Color,009,010,011",
            // files/openmw.cfg:276-279 @ f4bec41
            "Weather_Clear_Ambient_Sunrise_Color,047,066,096",
            "Weather_Clear_Ambient_Day_Color,137,140,160",
            "Weather_Clear_Ambient_Sunset_Color,068,075,096",
            "Weather_Clear_Ambient_Night_Color,032,035,042",
            // files/openmw.cfg:280-283 @ f4bec41
            "Weather_Clear_Sun_Sunrise_Color,242,159,119",
            "Weather_Clear_Sun_Day_Color,255,252,238",
            "Weather_Clear_Sun_Sunset_Color,255,114,079",
            "Weather_Clear_Sun_Night_Color,059,097,176",
            // files/openmw.cfg:288 @ f4bec41
            "Weather_Clear_Cloud_Speed,1.25",
            // files/openmw.cfg:232,257 @ f4bec41
            "Weather_Rain_Ripples,1",
            "Weather_Snow_Ripples,0");

    // OpenMW components/fallback/validate.cpp:249-270 @ f4bec41
    // (validate tokens) + components/fallback/fallback.cpp:18-31 @ f4bec41 (init)
    public static int seedInto(FallbackMap map) {
        Map<String, String> validated = FallbackValidate.validate(TOKENS);
        map.init(validated);
        return TOKENS.size();
    }
}
