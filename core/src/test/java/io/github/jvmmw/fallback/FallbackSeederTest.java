package io.github.jvmmw.fallback;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Seeder cases, hand-computed from OpenMW
 * {@code components/fallback/validate.cpp:258-268} (first-comma token,
 * sep guards) and {@code fallback.cpp:18-31} (init classification,
 * first-wins) @ f4bec41.
 */
class FallbackSeederTest {
    @TempDir
    Path tempDir;

    @Test
    void tokenFromLineStripsPrefixAndKeepsCommasInValue() {
        // validate.cpp:265-266: key before first ',', rest is value verbatim.
        assertEquals("Question_1_Question,Do, you?",
                FallbackSeeder.tokenFromLine("fallback=Question_1_Question,Do, you?"));
        assertEquals("Weather_Sunrise_Time,6",
                FallbackSeeder.tokenFromLine("fallback=Weather_Sunrise_Time,6"));
    }

    @Test
    void tokenFromLineAllowsSpacesAroundEqualsAndTrims() {
        assertEquals("Weather_Sunrise_Time,6",
                FallbackSeeder.tokenFromLine("  fallback = Weather_Sunrise_Time,6  "));
        assertEquals("Weather_Sunrise_Time,6",
                FallbackSeeder.tokenFromLine("\tfallback= Weather_Sunrise_Time,6\t"));
    }

    @Test
    void tokenFromLineReturnsNullForNonFallbackAndMalformed() {
        // Comments, blank lines, and other keys are skipped per line.
        assertNull(FallbackSeeder.tokenFromLine("# fallback=Weather_Sunrise_Time,6"));
        assertNull(FallbackSeeder.tokenFromLine("   # comment"));
        assertNull(FallbackSeeder.tokenFromLine(""));
        assertNull(FallbackSeeder.tokenFromLine("   "));
        assertNull(FallbackSeeder.tokenFromLine("data=Weather_Sunrise_Time,6"));
        assertNull(FallbackSeeder.tokenFromLine("fallbackx=Weather_Sunrise_Time,6"));
        assertNull(FallbackSeeder.tokenFromLine("fallback"));
        assertNull(FallbackSeeder.tokenFromLine("fallback="));
        // validate.cpp:261 guards, pre-filtered here: no comma, sep 0, sep last.
        assertNull(FallbackSeeder.tokenFromLine("fallback=NoComma"));
        assertNull(FallbackSeeder.tokenFromLine("fallback=Key,"));
        assertNull(FallbackSeeder.tokenFromLine("fallback=,6"));
    }

    @Test
    void harvestTokensPreservesFileOrderSkippingNullLines() {
        List<String> lines = List.of(
                "# header",
                "fallback=Weather_Sunrise_Time,6",
                "data=ignored,1",
                "fallback=LightAttenuation_UseLinear,1",
                "fallback=NoComma",
                "fallback=Question_1_Question,Who are you?",
                "");
        assertEquals(List.of(
                "Weather_Sunrise_Time,6",
                "LightAttenuation_UseLinear,1",
                "Question_1_Question,Who are you?"),
                FallbackSeeder.harvestTokens(lines));
    }

    @Test
    void harvestTokensFromReaderPreservesOrder() throws IOException {
        String text = "fallback=Weather_Sunrise_Time,6\n# c\nfallback=Key,\nfallback=Water_World_Alpha,0.5\n";
        assertEquals(List.of("Weather_Sunrise_Time,6", "Water_World_Alpha,0.5"),
                FallbackSeeder.harvestTokens(new BufferedReader(new StringReader(text))));
    }

    @Test
    void seedTwoFilesFirstFileWinsAndClassifies() throws IOException {
        // fallback.cpp:22-27 classify int -> float -> non-numeric;
        // emplace is first-wins across files (init never clears).
        Path first = tempDir.resolve("first.cfg");
        Files.writeString(first, String.join("\n",
                "fallback=Weather_Sunrise_Time,6",
                "fallback=LightAttenuation_UseLinear,1",
                "fallback=Question_1_Question,Hello, world?",
                "fallback=Totally_Unknown_Key,5"));
        Path second = tempDir.resolve("second.cfg");
        Files.writeString(second, String.join("\n",
                "fallback=Weather_Sunrise_Time,9",
                "fallback=LightAttenuation_UseLinear,0"));

        FallbackMap map = new FallbackMap();
        int seeded = FallbackSeeder.seed(map, List.of(first, second));

        assertEquals(6, seeded);
        assertEquals(6.0f, map.getFloat("Weather_Sunrise_Time"), 0.0f);
        assertEquals(1, map.getInt("LightAttenuation_UseLinear"));
        assertEquals("Hello, world?", map.getString("Question_1_Question"));
        // Unknown keys store nothing (fallback.cpp:28-29 logs and skips).
        assertFalse(map.getFloatFallbackMap().containsKey("Totally_Unknown_Key"));
        assertFalse(map.getIntFallbackMap().containsKey("Totally_Unknown_Key"));
        assertFalse(map.getNonNumericFallbackMap().containsKey("Totally_Unknown_Key"));
    }

    @Test
    void seedMissingFileSkippedAndEmptySourcesLeaveMapEmpty() {
        // Missing-allowed getString is "" (fallback.cpp:40): documents why
        // consumer swaps stay deferred until shipped defaults exist.
        FallbackMap map = new FallbackMap();
        int seeded = FallbackSeeder.seed(map, List.of(tempDir.resolve("missing.cfg")));
        assertEquals(0, seeded);
        assertEquals(0, FallbackSeeder.seed(map, List.of()));
        assertEquals("", map.getString("Question_1_Question"));
        assertTrue(map.getIntFallbackMap().isEmpty());
        assertTrue(map.getFloatFallbackMap().isEmpty());
        assertTrue(map.getNonNumericFallbackMap().isEmpty());
    }

    @Test
    void defaultSourcesKeepsOnlyExistingRegularFiles() throws IOException {
        Path dataRoot = tempDir.resolve("data");
        Files.createDirectory(dataRoot);
        Path inData = dataRoot.resolve("openmw.cfg");
        Files.writeString(inData, "fallback=Weather_Sunrise_Time,6\n");

        List<Path> sources = FallbackSeeder.defaultSources(null, dataRoot);
        assertTrue(sources.contains(inData));
        for (Path source : sources) {
            assertTrue(Files.isRegularFile(source), "expected regular file: " + source);
        }
        // Null dataRoot and null settingsCfg contribute nothing.
        assertFalse(FallbackSeeder.defaultSources(null, null).contains(inData));
    }
}
