package io.github.jvmmw.settings;

import io.github.jvmmw.ui.SettingsScreen;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SettingsScreenProvider hand-computed cases (wire spec 5.3/5.5;
 * OpenMW {@code settingswindow.cpp:752-755} int truncation,
 * {@code sanitizerimpl.cpp:19-79} Clamp/Max @ f4bec41).
 */
class SettingsScreenProviderTest {
    private static SettingsScreen.SettingEntry find(SettingsScreen.Provider provider,
                                                    SettingsScreen.Tab tab, String id) {
        for (SettingsScreen.SettingEntry entry : provider.entries(tab)) {
            if (entry.id().equals(id)) {
                return entry;
            }
        }
        throw new AssertionError("no entry " + id + " on tab " + tab);
    }

    // Slice mapping (catalog): VIDEO 21 / AUDIO 7 / GAMEPLAY 8 /
    // CONTROLS 3 / CUSTOM 37; toggles carry min==max==1 with
    // value 0/1 (HUD/crosshair and Saves/autosave default true -> 1).
    @Test
    void entriesPerTabAndToggleShape() {
        SettingsScreenProvider provider =
                new SettingsScreenProvider(new SettingsStore(SettingsCatalog.slice1()));
        assertEquals(21, provider.entries(SettingsScreen.Tab.VIDEO).size());
        assertEquals(7, provider.entries(SettingsScreen.Tab.AUDIO).size());
        assertEquals(8, provider.entries(SettingsScreen.Tab.GAMEPLAY).size());
        assertEquals(3, provider.entries(SettingsScreen.Tab.CONTROLS).size());
        assertEquals(39, provider.entries(SettingsScreen.Tab.CUSTOM).size());
        assertEquals(List.of(), provider.entries(null));

        SettingsScreen.SettingEntry crosshair =
                find(provider, SettingsScreen.Tab.VIDEO, "HUD/crosshair");
        assertTrue(crosshair.toggle());
        assertEquals(1f, crosshair.min(), 0.0f);
        assertEquals(1f, crosshair.max(), 0.0f);
        assertEquals(1f, crosshair.value(), 0.0f);

        SettingsScreen.SettingEntry bestAttack =
                find(provider, SettingsScreen.Tab.GAMEPLAY, "Game/best attack");
        assertTrue(bestAttack.toggle());
        assertEquals(0f, bestAttack.value(), 0.0f);
    }

    // Custom entries carry the DebugVars defaults verbatim (the
    // boot write-through must change nothing until edited), and
    // bound writes reach the writer with kind-shaped values.
    @Test
    void customDefaultsMatchDebugVarsAndWritesReachWriter() throws Exception {
        SettingsScreenProvider provider =
                new SettingsScreenProvider(new SettingsStore(SettingsCatalog.slice1()));
        SettingsScreen.SettingEntry lua =
                find(provider, SettingsScreen.Tab.CUSTOM, "Custom/lua");
        assertTrue(lua.toggle());
        assertEquals(0f, lua.value(), 0.0f);
        SettingsScreen.SettingEntry ssaoRadius =
                find(provider, SettingsScreen.Tab.CUSTOM, "SSAO/ssao radius");
        assertEquals(90f, ssaoRadius.value(), 0.0f);
        assertEquals(240f, ssaoRadius.max(), 0.0f);
        assertEquals(240f, find(provider, SettingsScreen.Tab.CUSTOM,
                "SSAO/ssao radius max").value(), 0.0f);
        assertEquals(0.8f, find(provider, SettingsScreen.Tab.CUSTOM,
                "SSAO/ssao strength max").value(), 0.0f);
        assertEquals(0.0008f, find(provider, SettingsScreen.Tab.CUSTOM,
                "Custom/shadow bias").value(), 0.0f);
        assertEquals(1f, find(provider, SettingsScreen.Tab.AUDIO,
                "Sound/music").value(), 0.0f);
        SettingsScreen.SettingEntry weather =
                find(provider, SettingsScreen.Tab.CUSTOM, "Custom/weather force");
        assertEquals(-1f, weather.min(), 0.0f);
        assertEquals(9f, weather.max(), 0.0f);
        assertEquals(-1f, weather.value(), 0.0f);
        assertEquals(2f, find(provider, SettingsScreen.Tab.CUSTOM,
                "Custom/reflection detail").value(), 0.0f);

        List<String> written = new ArrayList<>();
        SettingsScreenProvider bound = new SettingsScreenProvider(
                new SettingsStore(SettingsCatalog.slice1()),
                (entry, value) -> written.add(entry.debugVarsKey() + "=" + value));
        bound.apply("Custom/lua", 1f);
        bound.apply("Custom/msaa", 6.9f);
        assertEquals(List.of("lua=1.0", "msaa=6.0"), written);

        // Every bound key (slice + custom) must be writable in the
        // shared registry, or the boot write-through throws.
        Class.forName("io.github.jvmmw.debug.DebugVars");
        io.github.sosgames.engine.core.DebugVars registry =
                io.github.sosgames.engine.core.DebugVars.shared();
        java.util.Set<String> writable = new java.util.HashSet<>();
        for (int i = 0; i < registry.size(); i++) {
            if (registry.writable(i)) {
                writable.add(registry.nameAt(i));
            }
        }
        for (SettingsCatalog.Entry entry : provider.debugVarsBoundEntries()) {
            assertTrue(writable.contains(entry.debugVarsKey()),
                    "bound key not writable: " + entry.debugVarsKey());
        }
    }

    // Values read live from the store: catalog defaults 0.84 /
    // 0.5, and a store seeded with the tuned DebugVars music
    // static reads 0.24 through the provider.
    @Test
    void entryValuesReadLiveFromStore() {
        SettingsScreenProvider provider =
                new SettingsScreenProvider(new SettingsStore(SettingsCatalog.slice1()));
        assertEquals(0.84f, find(provider, SettingsScreen.Tab.VIDEO,
                "GUI/menu transparency").value(), 0.0f);
        assertEquals(0.5f, find(provider, SettingsScreen.Tab.AUDIO,
                "Sound/music volume").value(), 0.0f);

        SettingsStore seeded = new SettingsStore(SettingsCatalog.slice1(),
                Map.of(new SettingsStore.SettingKey("Sound", "music volume"),
                        Float.toString(0.24f)));
        SettingsScreenProvider seededProvider = new SettingsScreenProvider(seeded);
        assertEquals(0.24f, find(seededProvider, SettingsScreen.Tab.AUDIO,
                "Sound/music volume").value(), 0.0f);
    }

    // Display ranges: layout ranges @ f4bec41 (viewing distance
    // Float slider 2500..7168, gamma 0.1..3.0, camera sensitivity
    // 0.2..5.0, difficulty -100..100); sanitizer bounds elsewhere
    // (font size Clamp 12..18); max quicksaves display cap 16.
    @Test
    void displayRangesFollowLayoutThenSanitizer() {
        SettingsScreenProvider provider =
                new SettingsScreenProvider(new SettingsStore(SettingsCatalog.slice1()));
        SettingsScreen.SettingEntry viewing = find(provider, SettingsScreen.Tab.VIDEO,
                "Camera/viewing distance");
        assertEquals(2500f, viewing.min(), 0.0f);
        assertEquals(7168f, viewing.max(), 0.0f);
        assertEquals(7168f, viewing.value(), 0.0f);
        SettingsScreen.SettingEntry gamma =
                find(provider, SettingsScreen.Tab.VIDEO, "Video/gamma");
        assertEquals(0.1f, gamma.min(), 0.0f);
        assertEquals(3.0f, gamma.max(), 0.0f);
        SettingsScreen.SettingEntry sensitivity = find(provider,
                SettingsScreen.Tab.CONTROLS, "Input/camera sensitivity");
        assertEquals(0.2f, sensitivity.min(), 0.0f);
        assertEquals(5.0f, sensitivity.max(), 0.0f);
        SettingsScreen.SettingEntry difficulty = find(provider,
                SettingsScreen.Tab.GAMEPLAY, "Game/difficulty");
        assertEquals(-100f, difficulty.min(), 0.0f);
        assertEquals(100f, difficulty.max(), 0.0f);
        SettingsScreen.SettingEntry fontSize =
                find(provider, SettingsScreen.Tab.GAMEPLAY, "GUI/font size");
        assertEquals(12f, fontSize.min(), 0.0f);
        assertEquals(18f, fontSize.max(), 0.0f);
        SettingsScreen.SettingEntry maxQuick = find(provider,
                SettingsScreen.Tab.GAMEPLAY, "Saves/max quicksaves");
        assertEquals(1f, maxQuick.min(), 0.0f);
        assertEquals(16f, maxQuick.max(), 0.0f);
        // Actors processing range: layout Integer slider 3584..7168
        // (openmw_settings_window.layout:83-91 @ f4bec41) equals the
        // catalog sanitizer clamp, so the sanitizer fallback shows it.
        SettingsScreen.SettingEntry procRange = find(provider,
                SettingsScreen.Tab.GAMEPLAY, "Game/actors processing range");
        assertEquals(3584f, procRange.min(), 0.0f);
        assertEquals(7168f, procRange.max(), 0.0f);
        assertEquals(7168f, procRange.value(), 0.0f);
    }

    // apply -> store setters with sanitizers (sanitizerimpl.cpp:29
    // Max floor, :78 Clamp): menu transparency Clamp(0,1) 2.0->1.0,
    // -1.0->0.0; font size Clamp(12,18) 99->18; max quicksaves
    // Max(1) 0->1. Difficulty stores past the layout display max
    // (declaration clamp -500..500 wins in the store): 150 stays.
    @Test
    void applyWritesThroughStoreSanitizers() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        SettingsScreenProvider provider = new SettingsScreenProvider(store);
        provider.apply("GUI/menu transparency", 2.0f);
        assertEquals(1.0f, store.getFloat("menu transparency", "GUI"), 0.0f);
        provider.apply("GUI/menu transparency", -1.0f);
        assertEquals(0.0f, store.getFloat("menu transparency", "GUI"), 0.0f);
        provider.apply("GUI/font size", 99f);
        assertEquals(18, store.getInt("font size", "GUI"));
        provider.apply("Saves/max quicksaves", 0f);
        assertEquals(1, store.getInt("max quicksaves", "Saves"));
        provider.apply("Game/difficulty", 150f);
        assertEquals(150, store.getInt("difficulty", "Game"));
    }

    // Int sliders truncate (settingswindow.cpp:754
    // static_cast<int>): 14.9 -> 14, -3.7 -> -3 (toward zero).
    @Test
    void applyIntTruncatesTowardZero() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        SettingsScreenProvider provider = new SettingsScreenProvider(store);
        provider.apply("GUI/font size", 14.9f);
        assertEquals(14, store.getInt("font size", "GUI"));
        provider.apply("Game/difficulty", -3.7f);
        assertEquals(-3, store.getInt("difficulty", "Game"));
    }

    // Toggles: >0.5 is on (screen renders value>0.5 as On);
    // store strings are strict "true"/"false".
    @Test
    void applyBoolThresholdAndStrings() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        SettingsScreenProvider provider = new SettingsScreenProvider(store);
        provider.apply("Saves/autosave", 0f);
        assertFalse(store.getBool("autosave", "Saves"));
        assertEquals("false", store.getUserString("autosave", "Saves"));
        provider.apply("Saves/autosave", 1f);
        assertTrue(store.getBool("autosave", "Saves"));
        assertEquals("true", store.getUserString("autosave", "Saves"));
        provider.apply("HUD/crosshair", 0.4f);
        assertFalse(store.getBool("crosshair", "HUD"));
    }

    // Unknown ids and the internal string setting are rejected.
    @Test
    void applyRejectsUnknownAndStringIds() {
        SettingsScreenProvider provider =
                new SettingsScreenProvider(new SettingsStore(SettingsCatalog.slice1()));
        assertThrows(IllegalArgumentException.class,
                () -> provider.apply("Nope/nothing", 1f));
        assertThrows(IllegalArgumentException.class,
                () -> provider.apply("garbage", 1f));
        assertThrows(IllegalArgumentException.class,
                () -> provider.apply("Saves/character", 1f));
    }

    // Bound entries in catalog order: viewing distance
    // (exteriorViewDistance), the three distant-fog keys, scaling
    // factor (guiScale), crosshair (hud), music volume (musicVolume).
    // The writer fires only for bound applies and receives the screen
    // float; store-only applies never fire it.
    @Test
    void boundEntriesListedAndWriterNotifiedOnlyForBound() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        List<String> calls = new ArrayList<>();
        SettingsScreenProvider provider = new SettingsScreenProvider(store,
                (entry, value) -> calls.add(entry.debugVarsKey() + "=" + value));
        List<SettingsCatalog.Entry> bound = provider.debugVarsBoundEntries();
        assertEquals(60, bound.size());
        assertEquals("exteriorViewDistance", bound.get(0).debugVarsKey());
        assertEquals("useDistantFog", bound.get(1).debugVarsKey());
        assertEquals("distantLandFogStart", bound.get(2).debugVarsKey());
        assertEquals("distantLandFogEnd", bound.get(3).debugVarsKey());
        assertEquals("guiScale", bound.get(4).debugVarsKey());
        assertEquals("hud", bound.get(5).debugVarsKey());
        assertEquals("rainRippleDetail", bound.get(6).debugVarsKey());
        assertEquals("simpleWater", bound.get(7).debugVarsKey());
        assertEquals("bloom", bound.get(8).debugVarsKey());
        assertEquals("bloomThreshold", bound.get(9).debugVarsKey());
        assertEquals("bloomStrength", bound.get(10).debugVarsKey());
        assertEquals("bloomClamp", bound.get(11).debugVarsKey());
        assertEquals("eyeAdaptation", bound.get(12).debugVarsKey());
        assertEquals("eyeAdaptationSpeed", bound.get(13).debugVarsKey());
        assertEquals("eyeAdaptationStrength", bound.get(14).debugVarsKey());
        assertEquals("eyeAdaptationKey", bound.get(15).debugVarsKey());
        assertEquals("eyeExposureMin", bound.get(16).debugVarsKey());
        assertEquals("eyeExposureMax", bound.get(17).debugVarsKey());
        assertEquals("musicVolume", bound.get(18).debugVarsKey());

        provider.apply("Video/gamma", 2.0f);
        assertEquals(List.of(), calls);
        provider.apply("Sound/music volume", 0.7f);
        provider.apply("HUD/crosshair", 0f);
        provider.apply("GUI/scaling factor", 2f);
        assertEquals(List.of("musicVolume=0.7", "hud=0.0", "guiScale=2.0"), calls);
        assertEquals(0.7f, store.getFloat("music volume", "Sound"), 0.0f);
        assertEquals(2f, store.guiScalingFactor(), 0.0f);
    }

    // Cancel-restore primitive the screen performs: snapshot all
    // entry values, change them, re-apply the snapshot -> store
    // reads the originals again.
    @Test
    void snapshotReapplyRestoresOriginalValues() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        SettingsScreenProvider provider = new SettingsScreenProvider(store);
        Map<String, Float> snapshot = new LinkedHashMap<>();
        for (SettingsScreen.Tab tab : SettingsScreen.Tab.values()) {
            for (SettingsScreen.SettingEntry entry : provider.entries(tab)) {
                snapshot.put(entry.id(), entry.value());
            }
        }
        assertEquals(78, snapshot.size());

        provider.apply("GUI/menu transparency", 0.1f);
        provider.apply("GUI/font size", 13f);
        provider.apply("Saves/autosave", 0f);
        provider.apply("Sound/music volume", 0.9f);

        for (Map.Entry<String, Float> staged : snapshot.entrySet()) {
            provider.apply(staged.getKey(), staged.getValue());
        }
        assertEquals(0.84f, store.getFloat("menu transparency", "GUI"), 0.0f);
        assertEquals(16, store.getInt("font size", "GUI"));
        assertTrue(store.getBool("autosave", "Saves"));
        assertEquals(0.5f, store.getFloat("music volume", "Sound"), 0.0f);
    }
}
