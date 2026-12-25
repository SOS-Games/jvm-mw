package io.github.jvmmw.fallback;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.jvmmw.esm.ChargenQuestionTexts;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Shipped-default cases, hand-computed from OpenMW
 * {@code files/openmw.cfg} @ f4bec41 against the constants this port
 * hardcodes today ({@code ChargenQuestionTexts.TEXTS},
 * {@code CellLighting}, {@code ClearCycle}, {@code SkyClouds}).
 */
class FallbackDefaultsTest {
    private static FallbackMap seededMap() {
        FallbackMap map = new FallbackMap();
        FallbackDefaults.seedInto(map);
        return map;
    }

    private static void assertFloat(FallbackMap map, String key, float expected) {
        assertEquals(expected, map.getFloat(key), 0.0f);
    }

    private static void assertColour(FallbackMap map, String key, int r, int g, int b) {
        float[] expected = {r / 255f, g / 255f, b / 255f, 1f};
        assertArrayEquals(expected, map.getColour(key), 0.0f);
    }

    @Test
    void seedIntoReturnsTokenCount86AndOmitsSound() {
        // openmw.cfg:60,64-65,140-188 excl Sound,214-217,232,238-256,257,265,268-283,288.
        FallbackMap map = new FallbackMap();
        assertEquals(86, FallbackDefaults.seedInto(map));
        assertEquals(86, FallbackDefaults.TOKENS.size());
        assertFalse(FallbackDefaults.TOKENS.stream().anyMatch(t -> t.contains("_Sound,")));
        assertFalse(map.getNonNumericFallbackMap().containsKey("Question_1_Sound"));
    }

    @Test
    void seedsAllFortyQuestionStringsFromChargenTexts() {
        // openmw.cfg:140-188 excl Sound == ChargenQuestionTexts.TEXTS today.
        FallbackMap map = seededMap();
        for (int i = 1; i <= 10; i++) {
            ChargenQuestionTexts.QuestionText text = ChargenQuestionTexts.TEXTS.get(i - 1);
            assertEquals(text.question(), map.getString("Question_" + i + "_Question"));
            assertEquals(text.answerOne(), map.getString("Question_" + i + "_AnswerOne"));
            assertEquals(text.answerTwo(), map.getString("Question_" + i + "_AnswerTwo"));
            assertEquals(text.answerThree(), map.getString("Question_" + i + "_AnswerThree"));
        }
    }

    @Test
    void seedsWaterFloatsAndColour() {
        // openmw.cfg:60,64,65 == CellLighting UNDERWATER_DAY_FOG/WEIGHT/COLOR.
        FallbackMap map = seededMap();
        assertFloat(map, "Water_UnderwaterDayFog", 2.5f);
        assertFloat(map, "Water_UnderwaterColorWeight", 0.85f);
        assertColour(map, "Water_UnderwaterColor", 12, 30, 37);
    }

    @Test
    void seedsSunTimesStarsAndCloudSpeed() {
        // openmw.cfg:214-217,254-256,288 == ClearCycle times + SkyClouds.SPEED.
        FallbackMap map = seededMap();
        assertFloat(map, "Weather_Sunrise_Time", 6f);
        assertFloat(map, "Weather_Sunset_Time", 18f);
        assertFloat(map, "Weather_Sunrise_Duration", 2f);
        assertFloat(map, "Weather_Sunset_Duration", 2f);
        assertFloat(map, "Weather_Stars_Post-Sunset_Start", 1f);
        assertFloat(map, "Weather_Stars_Pre-Sunrise_Finish", 2f);
        assertFloat(map, "Weather_Stars_Fading_Duration", 2f);
        assertFloat(map, "Weather_Clear_Cloud_Speed", 1.25f);
    }

    @Test
    void seedsAllSixteenTransitionTimes() {
        // openmw.cfg:238-253 == ClearCycle SKY_T/AMB_T/FOG_T/SUN_T quads.
        FallbackMap map = seededMap();
        assertFloat(map, "Weather_Sky_Pre-Sunrise_Time", 0.5f);
        assertFloat(map, "Weather_Sky_Post-Sunrise_Time", 1f);
        assertFloat(map, "Weather_Sky_Pre-Sunset_Time", 1.5f);
        assertFloat(map, "Weather_Sky_Post-Sunset_Time", 0.5f);
        assertFloat(map, "Weather_Ambient_Pre-Sunrise_Time", 0.5f);
        assertFloat(map, "Weather_Ambient_Post-Sunrise_Time", 2f);
        assertFloat(map, "Weather_Ambient_Pre-Sunset_Time", 1f);
        assertFloat(map, "Weather_Ambient_Post-Sunset_Time", 1.25f);
        assertFloat(map, "Weather_Fog_Pre-Sunrise_Time", 0.5f);
        assertFloat(map, "Weather_Fog_Post-Sunrise_Time", 1f);
        assertFloat(map, "Weather_Fog_Pre-Sunset_Time", 2f);
        assertFloat(map, "Weather_Fog_Post-Sunset_Time", 1f);
        assertFloat(map, "Weather_Sun_Pre-Sunrise_Time", 0f);
        assertFloat(map, "Weather_Sun_Post-Sunrise_Time", 0f);
        assertFloat(map, "Weather_Sun_Pre-Sunset_Time", 1f);
        assertFloat(map, "Weather_Sun_Post-Sunset_Time", 1.25f);
    }

    @Test
    void seedsCloudTextureAndAllSixteenClearColours() {
        // openmw.cfg:265,268-283 == SkyClouds.TEXTURE/CLEAR_FOG + ClearCycle colors.
        FallbackMap map = seededMap();
        assertEquals("Tx_Sky_Clear.dds", map.getString("Weather_Clear_Cloud_Texture"));
        assertColour(map, "Weather_Clear_Sky_Sunrise_Color", 117, 141, 164);
        assertColour(map, "Weather_Clear_Sky_Day_Color", 95, 135, 203);
        assertColour(map, "Weather_Clear_Sky_Sunset_Color", 56, 89, 129);
        assertColour(map, "Weather_Clear_Sky_Night_Color", 9, 10, 11);
        assertColour(map, "Weather_Clear_Fog_Sunrise_Color", 255, 189, 157);
        assertColour(map, "Weather_Clear_Fog_Day_Color", 206, 227, 255);
        assertColour(map, "Weather_Clear_Fog_Sunset_Color", 255, 189, 157);
        assertColour(map, "Weather_Clear_Fog_Night_Color", 9, 10, 11);
        assertColour(map, "Weather_Clear_Ambient_Sunrise_Color", 47, 66, 96);
        assertColour(map, "Weather_Clear_Ambient_Day_Color", 137, 140, 160);
        assertColour(map, "Weather_Clear_Ambient_Sunset_Color", 68, 75, 96);
        assertColour(map, "Weather_Clear_Ambient_Night_Color", 32, 35, 42);
        assertColour(map, "Weather_Clear_Sun_Sunrise_Color", 242, 159, 119);
        assertColour(map, "Weather_Clear_Sun_Day_Color", 255, 252, 238);
        assertColour(map, "Weather_Clear_Sun_Sunset_Color", 255, 114, 79);
        assertColour(map, "Weather_Clear_Sun_Night_Color", 59, 97, 176);
    }

    @Test
    void defaultsThenUserKeepsDefault() {
        // fallback.cpp:18-31 putIfAbsent: first seed wins, later init no-ops.
        FallbackMap map = new FallbackMap();
        FallbackDefaults.seedInto(map);
        map.init(FallbackValidate.validate(List.of(
                "Question_1_Question,User override?",
                "Weather_Sunrise_Time,9")));
        assertEquals(ChargenQuestionTexts.TEXTS.get(0).question(),
                map.getString("Question_1_Question"));
        assertFloat(map, "Weather_Sunrise_Time", 6f);
    }

    @Test
    void userThenDefaultsKeepsUser() {
        // fallback.cpp:18-31 putIfAbsent: user seeded first is never overwritten.
        FallbackMap map = new FallbackMap();
        map.init(FallbackValidate.validate(List.of(
                "Question_1_Question,User override?",
                "Weather_Sunrise_Time,9")));
        FallbackDefaults.seedInto(map);
        assertEquals("User override?", map.getString("Question_1_Question"));
        assertFloat(map, "Weather_Sunrise_Time", 9f);
    }

    @Test
    void seedIntoValidatesThroughFallbackValidate() {
        // validate.cpp:249-270: TOKENS pass validate and classify by allowed sets.
        Map<String, String> validated = FallbackValidate.validate(FallbackDefaults.TOKENS);
        assertEquals(86, validated.size());
        assertEquals("2.5", validated.get("Water_UnderwaterDayFog"));
        assertEquals("012,030,037", validated.get("Water_UnderwaterColor"));
    }
}
