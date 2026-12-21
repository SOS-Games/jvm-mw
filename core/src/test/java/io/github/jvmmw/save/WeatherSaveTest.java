package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Save v11 weather tail (batch next30 slice 4): transition state,
 * flashes, regions, timer round-trip; v10 bodies (no tail) load with
 * defaults. Upstream anchor: weather.cpp:1022-1077 @ f4bec41 (REC_WTHR).
 */
class WeatherSaveTest {

    private static SaveFormat.Header header(String description) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName("Test Hero")
                .playerLevel(3)
                .playerClassName("Adventurer")
                .playerRaceId("dark elf")
                .playerBirthsignId("the steed")
                .playerFemale(false)
                .playerHeadId("b_head_1")
                .playerHairId("b_hair_1")
                .playerCellName("Seyda Neen")
                .currentDay(2)
                .currentHealth(80f)
                .maximumHealth(100f)
                .timePlayedSeconds(60.0)
                .contentFiles(List.of("Morrowind.esm"))
                .build();
    }

    private static WeatherSection.Tail sampleTail() {
        return new WeatherSection.Tail(
                3, 4, 5, 0.42f, 2.5f, 3.5f,
                WeatherSection.flashList(new float[] {0f, 0f, 0f, 0f, 0f, 0.75f, 0f, 0f, 0f, 0f}),
                "bitter coast", 11.25f,
                List.of(new WeatherSection.RegionRow("bitter coast", 4,
                                List.of(40, 10, 5, 15, 20, 10, 0, 0, 0, 0)),
                        new WeatherSection.RegionRow("molag mar", -1,
                                List.of(100, 0, 0, 0, 0, 0, 0, 0, 0, 0))));
    }

    @Test
    void weatherTailRoundTrips() throws IOException {
        SaveSnapshot snapshot = SaveSnapshot.builder(header("Storm"))
                .weather(sampleTail())
                .build();
        SaveSnapshot loaded = SaveFormat.deserialize(SaveFormat.serialize(snapshot));
        assertEquals(sampleTail(), loaded.weather());
        assertEquals(12, SaveFormat.serialize(snapshot)[7]);
    }

    @Test
    void midTransitionStateSurvives() throws IOException {
        // current Overcast(3) -> Rain(4), queued Thunderstorm(5),
        // factor 0.42: the exact mid-blend a save can land in.
        WeatherSection.Tail tail = sampleTail();
        SaveSnapshot loaded = SaveFormat.deserialize(SaveFormat.serialize(
                SaveSnapshot.builder(header("MidBlend")).weather(tail).build()));
        assertEquals(3, loaded.weather().current());
        assertEquals(4, loaded.weather().next());
        assertEquals(5, loaded.weather().queued());
        assertEquals(0.42f, loaded.weather().factor(), 1e-6f);
        assertEquals(0.75f, loaded.weather().thunderFlash().get(5), 1e-6f);
        assertEquals("bitter coast", loaded.weather().currentRegion());
        assertEquals(11.25f, loaded.weather().updateTimerHours(), 1e-6f);
        assertEquals(2, loaded.weather().regions().size());
        assertEquals(20, loaded.weather().regions().get(0).chances().get(4));
        assertEquals(-1, loaded.weather().regions().get(1).weather());
    }

    @Test
    void v10BodyLoadsWithDefaultWeather() throws IOException {
        // Prefix property: a v11 body re-labelled v10 reads every
        // section through v10 and leaves the weather tail unread,
        // yielding defaults (Clear, no regions).
        byte[] v11 = SaveFormat.serialize(
                SaveSnapshot.builder(header("Old")).weather(sampleTail()).build());
        byte[] v10 = Arrays.copyOf(v11, v11.length);
        v10[7] = 10;
        SaveSnapshot loaded = SaveFormat.deserialize(v10);
        assertEquals(WeatherSection.Tail.defaults(), loaded.weather());
        assertEquals(0, loaded.weather().current());
        assertEquals(-1, loaded.weather().next());
        assertEquals("", loaded.weather().currentRegion());
        assertEquals(20f, loaded.weather().updateTimerHours(), 1e-6f);
    }

    @Test
    void truncatedWeatherTailThrows() throws IOException {
        // Final int in the body is the last region's last chance
        // (0); dropping one byte must fail the read.
        byte[] bytes = SaveFormat.serialize(
                SaveSnapshot.builder(header("Truncated")).weather(sampleTail()).build());
        byte[] truncated = Arrays.copyOf(bytes, bytes.length - 1);
        org.junit.jupiter.api.Assertions.assertThrows(IOException.class,
                () -> SaveFormat.deserialize(truncated));
    }
}
