package io.github.jvmmw.fallback;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fallback store cases, hand-computed from OpenMW
 * {@code components/fallback/validate.cpp} and {@code fallback.cpp}
 * @ f4bec41 (no upstream fallback test exists).
 */
class FallbackMapTest {
    @Test
    void validateAcceptsKeyValueTokens() {
        // validate.cpp:260-268: sep at index of ','; key before, value after.
        Map<String, String> map = FallbackValidate.validate(List.of("Weather_Sunrise_Time,6"));
        assertEquals("6", map.get("Weather_Sunrise_Time"));
    }

    @Test
    void validateRejectsMalformedTokens() {
        // validate.cpp:261: sep < 1 (",6" sep 0, "NoComma" sep -1) or
        // sep == length-1 ("Key,") throws validation_error.
        assertThrows(IllegalArgumentException.class,
                () -> FallbackValidate.validate(List.of(",6")));
        assertThrows(IllegalArgumentException.class,
                () -> FallbackValidate.validate(List.of("Key,")));
        assertThrows(IllegalArgumentException.class,
                () -> FallbackValidate.validate(List.of("NoComma")));
    }

    @Test
    void validateDuplicateKeyOverwrites() {
        // validate.cpp:268 map[key] = value: later duplicate wins.
        Map<String, String> map = FallbackValidate.validate(List.of("Some_Key,1", "Some_Key,2"));
        assertEquals("2", map.get("Some_Key"));
        assertEquals(1, map.size());
    }

    @Test
    void initClassifiesByAllowedSets() {
        // fallback.cpp:22-27 branch order int -> float -> non-numeric;
        // Blood_Texture_/Level_Up_Level pass by prefix (validate.cpp:240-241).
        FallbackMap map = new FallbackMap();
        map.init(Map.of(
                "LightAttenuation_UseLinear", "1",
                "Water_World_Alpha", "0.5",
                "Blood_Model_0", "meshes\\blood",
                "Blood_Texture_1", "blood_tex",
                "Level_Up_Level3", "level_up",
                "Inventory_UniformScaling", "1",
                "Totally_Unknown_Key", "1"));
        assertEquals(1, map.getInt("LightAttenuation_UseLinear"));
        assertEquals(0.5f, map.getFloat("Water_World_Alpha"), 0.0f);
        assertEquals("meshes\\blood", map.getString("Blood_Model_0"));
        assertEquals("blood_tex", map.getString("Blood_Texture_1"));
        assertEquals("level_up", map.getString("Level_Up_Level3"));
        // Unused (fallback.cpp:28-29 silent) and unknown keys store nothing.
        assertFalse(map.getIntFallbackMap().containsKey("Inventory_UniformScaling"));
        assertFalse(map.getFloatFallbackMap().containsKey("Inventory_UniformScaling"));
        assertFalse(map.getNonNumericFallbackMap().containsKey("Inventory_UniformScaling"));
        assertFalse(map.getIntFallbackMap().containsKey("Totally_Unknown_Key"));
        assertFalse(map.getFloatFallbackMap().containsKey("Totally_Unknown_Key"));
        assertFalse(map.getNonNumericFallbackMap().containsKey("Totally_Unknown_Key"));
    }

    @Test
    void initDefaultsUnparsableNumbersToZero() {
        // fallback.cpp:23,25: toNumeric(value, 0) prefix-parse defaults.
        // "12abc" -> 12 (from_chars prefix), "abc" -> 0, "0.25xyz" -> 0.25.
        FallbackMap map = new FallbackMap();
        map.init(Map.of("LightAttenuation_UseLinear", "12abc"));
        assertEquals(12, map.getInt("LightAttenuation_UseLinear"));
        FallbackMap other = new FallbackMap();
        other.init(Map.of(
                "LightAttenuation_UseLinear", "abc",
                "Water_World_Alpha", "0.25xyz"));
        assertEquals(0, other.getInt("LightAttenuation_UseLinear"));
        assertEquals(0.25f, other.getFloat("Water_World_Alpha"), 0.0f);
    }

    @Test
    void secondInitDoesNotOverwrite() {
        // fallback.cpp:23,25,27 emplace is first-wins; init never clears.
        FallbackMap map = new FallbackMap();
        map.init(Map.of("LightAttenuation_UseLinear", "1"));
        map.init(Map.of("LightAttenuation_UseLinear", "2"));
        assertEquals(1, map.getInt("LightAttenuation_UseLinear"));
    }

    @Test
    void missingAllowedKeysReturnDefaults() {
        // fallback.cpp:40,52,64: missing + allowed -> "" / 0 / 0.0f.
        FallbackMap map = new FallbackMap();
        assertEquals("", map.getString("Question_1_Question"));
        assertEquals(0, map.getInt("LightAttenuation_UseLinear"));
        assertEquals(0.0f, map.getFloat("Water_World_Alpha"), 0.0f);
    }

    @Test
    void missingDisallowedKeysThrowWithUpstreamMessages() {
        // fallback.cpp:39,51,63 logic_error texts verbatim.
        FallbackMap map = new FallbackMap();
        IllegalStateException stringError = assertThrows(IllegalStateException.class,
                () -> map.getString("LightAttenuation_UseLinear"));
        assertEquals("Requested invalid string fallback: LightAttenuation_UseLinear",
                stringError.getMessage());
        IllegalStateException floatError = assertThrows(IllegalStateException.class,
                () -> map.getFloat("LightAttenuation_UseLinear"));
        assertEquals("Requested invalid float fallback: LightAttenuation_UseLinear",
                floatError.getMessage());
        IllegalStateException intError = assertThrows(IllegalStateException.class,
                () -> map.getInt("Water_World_Alpha"));
        assertEquals("Requested invalid int fallback: Water_World_Alpha", intError.getMessage());
    }

    @Test
    void getBoolIsGetIntNonZero() {
        // fallback.cpp:69-72: getInt(fall) != 0.
        FallbackMap zero = new FallbackMap();
        zero.init(Map.of("LightAttenuation_UseLinear", "0"));
        assertFalse(zero.getBool("LightAttenuation_UseLinear"));
        FallbackMap two = new FallbackMap();
        two.init(Map.of("LightAttenuation_UseLinear", "2"));
        assertTrue(two.getBool("LightAttenuation_UseLinear"));
    }

    @Test
    void getColourSplitsAndScalesBy255() {
        // fallback.cpp:91: {r/255.0f, g/255.0f, b/255.0f, 1.0f};
        // 12/255, 30/255, 37/255 by hand from "012,030,037".
        FallbackMap map = new FallbackMap();
        map.init(Map.of("Weather_Clear_Sky_Day_Color", "012,030,037"));
        float[] expected = {12f / 255f, 30f / 255f, 37f / 255f, 1f};
        assertArrayEquals(expected, map.getColour("Weather_Clear_Sky_Day_Color"), 0.0f);
    }

    @Test
    void getColourMissingReturnsMiddleGray() {
        // fallback.cpp:78 empty sum -> gray at :99 without the error log.
        FallbackMap map = new FallbackMap();
        assertArrayEquals(new float[] {0.5f, 0.5f, 0.5f, 1.0f},
                map.getColour("Weather_Clear_Sky_Day_Color"), 0.0f);
    }

    @Test
    void getColourMalformedReturnsMiddleGray() {
        // fallback.cpp:83-96: size != 3 or a part fails toNumeric -> gray.
        // "1,2" size 2; "a,b,c" parts null; "1,2,3,4" size 4;
        // "1,2," parts [1,2,""] and "" -> null.
        String[] badValues = {"1,2", "a,b,c", "1,2,3,4", "1,2,"};
        for (String bad : badValues) {
            FallbackMap map = new FallbackMap();
            map.init(Map.of("Weather_Clear_Sky_Day_Color", bad));
            assertArrayEquals(new float[] {0.5f, 0.5f, 0.5f, 1.0f},
                    map.getColour("Weather_Clear_Sky_Day_Color"), 0.0f);
        }
    }
}
