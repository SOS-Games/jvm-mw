package io.github.jvmmw.settings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SettingsStore + catalog + parser hand-computed cases from
 * {@code components/settings} @ f4bec41 (arithmetic/logic shown).
 */
class SettingsStoreTest {
    @TempDir
    Path tempDir;

    private static SettingsStore.SettingKey key(String category, String setting) {
        return new SettingsStore.SettingKey(category, setting);
    }

    // Catalog defaults equal the settings-default.cfg slice values
    // (@ f4bec41): font size 16 (cfg line 192), menu transparency
    // 0.84 (195), autosave true (575), max quicksaves 1 (579),
    // music volume 0.5 (595), viewing distance 7168.0 (19).
    @Test
    void catalogDefaultsMatchConfigSlice() {
        SettingsCatalog catalog = SettingsCatalog.slice1();
        assertEquals("16", catalog.find("GUI", "font size").defaultValue());
        assertEquals("0.84", catalog.find("GUI", "menu transparency").defaultValue());
        assertEquals("true", catalog.find("Saves", "autosave").defaultValue());
        assertEquals("1", catalog.find("Saves", "max quicksaves").defaultValue());
        assertEquals("0.5", catalog.find("Sound", "music volume").defaultValue());
        assertEquals("7168.0", catalog.find("Camera", "viewing distance").defaultValue());
        assertEquals("", catalog.find("Saves", "character").defaultValue());
        // GUI/font size sanitizer is the declaration clamp 12..18
        // (gui.hpp:22), default 16 inside it: 12 <= 16 <= 18.
        SettingsCatalog.Entry fontSize = catalog.find("GUI", "font size");
        assertEquals(SettingsCatalog.Kind.INT, fontSize.kind());
        assertEquals(SettingsCatalog.SanitizerKind.CLAMP, fontSize.sanitizerKind());
        assertEquals(12.0, fontSize.sanitizerMin());
        assertEquals(18.0, fontSize.sanitizerMax());
        // Game/actors processing range (game.hpp:30-31 @ f4bec41):
        // INT clamp 3584..7168, cfg default 7168 in range.
        SettingsCatalog.Entry procRange = catalog.find("Game", "actors processing range");
        assertEquals("7168", procRange.defaultValue());
        assertEquals(SettingsCatalog.Kind.INT, procRange.kind());
        assertEquals(SettingsCatalog.SanitizerKind.CLAMP, procRange.sanitizerKind());
        assertEquals(3584.0, procRange.sanitizerMin());
        assertEquals(7168.0, procRange.sanitizerMax());
        // Water/rain ripple detail (water.hpp:25 @ f4bec41): INT
        // clamp 0..2, cfg default 1 in range, DebugVars-bound.
        SettingsCatalog.Entry rainDetail = catalog.find("Water", "rain ripple detail");
        assertEquals("1", rainDetail.defaultValue());
        assertEquals(SettingsCatalog.Kind.INT, rainDetail.kind());
        assertEquals(SettingsCatalog.SanitizerKind.CLAMP, rainDetail.sanitizerKind());
        assertEquals(0.0, rainDetail.sanitizerMin());
        assertEquals(2.0, rainDetail.sanitizerMax());
        assertEquals("rainRippleDetail", rainDetail.debugVarsKey());
        assertEquals(88, catalog.entries().size());
        assertEquals(21, catalog.entriesForTab(io.github.jvmmw.ui.SettingsScreen.Tab.VIDEO).size());
        assertEquals(7, catalog.entriesForTab(io.github.jvmmw.ui.SettingsScreen.Tab.AUDIO).size());
        assertEquals(8, catalog.entriesForTab(io.github.jvmmw.ui.SettingsScreen.Tab.GAMEPLAY).size());
        assertEquals(3, catalog.entriesForTab(io.github.jvmmw.ui.SettingsScreen.Tab.CONTROLS).size());
        assertEquals(39, catalog.entriesForTab(io.github.jvmmw.ui.SettingsScreen.Tab.CUSTOM).size());
    }

    // Defaults -> user override (settings.cpp:201-214): fresh read
    // is the catalog 16; after setInt 14 the user value wins.
    @Test
    void userValueOverridesDefault() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        assertEquals(16, store.getInt("font size", "GUI"));
        assertEquals(16, store.guiFontSize());
        store.setInt("font size", "GUI", 14);
        assertEquals(14, store.getInt("font size", "GUI"));
        assertEquals("14", store.getUserString("font size", "GUI"));
    }

    // Music volume: catalog default stays cfg 0.5, but the store
    // seeded from the tuned DebugVars static reads 0.24
    // (Float.toString(0.24f) = "0.24" -> parseFloat = 0.24f).
    @Test
    void musicVolumeDefaultStaysTuned() {
        SettingsStore plain = new SettingsStore(SettingsCatalog.slice1());
        assertEquals(0.5f, plain.getFloat("music volume", "Sound"));
        SettingsStore seeded = new SettingsStore(SettingsCatalog.slice1(),
                Map.of(key("Sound", "music volume"), Float.toString(0.24f)));
        assertEquals(0.24f, seeded.getFloat("music volume", "Sound"));
    }

    // Strict bool (settings.cpp:272-276 ciEqual "true"):
    // "True" -> true, "TRUE" -> true, "1" -> false, "yes" -> false.
    @Test
    void boolIsStrictTrueOnly() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        store.setString("crosshair", "HUD", "True");
        assertTrue(store.getBool("crosshair", "HUD"));
        store.setString("crosshair", "HUD", "TRUE");
        assertTrue(store.getBool("crosshair", "HUD"));
        store.setString("crosshair", "HUD", "1");
        assertFalse(store.getBool("crosshair", "HUD"));
        store.setString("crosshair", "HUD", "yes");
        assertFalse(store.getBool("crosshair", "HUD"));
        store.setBool("crosshair", "HUD", true);
        assertEquals("true", store.getUserString("crosshair", "HUD"));
        assertTrue(store.getBool("crosshair", "HUD"));
    }

    // No-op-if-equal (settings.cpp:326-328): first set marks
    // pending {font size}; second identical set leaves it at 1.
    // Setting menu transparency to its DEFAULT "0.84" with no user
    // value still stores + marks (upstream compares user map only).
    @Test
    void noOpSetLeavesPendingUnchanged() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        store.setString("font size", "GUI", "14");
        assertEquals(1, store.getPendingChanges().size());
        store.setString("font size", "GUI", "14");
        assertEquals(1, store.getPendingChanges().size());
        store.setString("menu transparency", "GUI", "0.84");
        assertEquals(2, store.getPendingChanges().size());
        assertTrue(store.getPendingChanges().contains(key("GUI", "menu transparency")));
    }

    // Filtered pending (settings.cpp:408-414, 421-427): reset with
    // a one-key filter removes only that key.
    @Test
    void pendingResetFilteredKeepsOthers() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        store.setString("font size", "GUI", "14");
        store.setString("menu transparency", "GUI", "0.5");
        assertEquals(2, store.getPendingChanges().size());
        var filtered = store.getPendingChanges(List.of(key("GUI", "font size")));
        assertEquals(1, filtered.size());
        store.resetPendingChanges(List.of(key("GUI", "font size")));
        assertEquals(1, store.getPendingChanges().size());
        assertTrue(store.getPendingChanges().contains(key("GUI", "menu transparency")));
        store.resetPendingChanges();
        assertEquals(0, store.getPendingChanges().size());
    }

    // Sanitizers (sanitizerimpl.cpp:29,78 @ f4bec41):
    // font size Clamp(12,18): set 99 -> min(18,99)=18 -> 18.
    // set 3 -> max(12, min(18,3)=3) = 12.
    // max quicksaves Max(1) floor: set 0 -> max(0,1) = 1.
    // menu transparency Clamp(0,1): set 2.0f -> 1.0f.
    @Test
    void typedSettersApplyCatalogSanitizers() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        store.setInt("font size", "GUI", 99);
        assertEquals(18, store.getInt("font size", "GUI"));
        store.setInt("font size", "GUI", 3);
        assertEquals(12, store.getInt("font size", "GUI"));
        store.setInt("max quicksaves", "Saves", 0);
        assertEquals(1, store.getInt("max quicksaves", "Saves"));
        // actors processing range Clamp(3584,7168) (game.hpp:30-31):
        // set 99999 -> 7168; set 1 -> 3584.
        store.setInt("actors processing range", "Game", 99999);
        assertEquals(7168, store.getInt("actors processing range", "Game"));
        store.setInt("actors processing range", "Game", 1);
        assertEquals(3584, store.getInt("actors processing range", "Game"));
        store.setFloat("menu transparency", "GUI", 2.0f);
        assertEquals(1.0f, store.getFloat("menu transparency", "GUI"));
        // Raw setString bypasses sanitizing (Manager core), then
        // the throwing parse reports it (settings.cpp:34-39 text).
        store.setString("font size", "GUI", "abc");
        NumberFormatException thrown = assertThrows(NumberFormatException.class,
                () -> store.getInt("font size", "GUI"));
        assertEquals("Failed to parse number from setting [GUI] font size value \"abc\"",
                thrown.getMessage());
    }

    // Missing setting throws the upstream runtime_error text
    // (settings.cpp:212-213).
    @Test
    void missingSettingThrowsUpstreamMessage() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> store.getString("nope", "Nope"));
        assertTrue(thrown.getMessage().contains(
                "Trying to retrieve a non-existing setting: [Nope] nope"));
    }

    // String arrays (settings.cpp:216-230, 337-354): items trimmed
    // on write, split+trim on read; empty reads empty.
    // [" en ","de"] -> joined "en,de" -> read ["en", "de"].
    @Test
    void stringArrayTrimsAndRoundTrips() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        store.setStringArray("preferred locales", "General", List.of(" en ", "de"));
        assertEquals("en,de", store.getUserString("preferred locales", "General"));
        assertEquals(List.of("en", "de"), store.getStringArray("preferred locales", "General"));
        store.setString("preferred locales", "General", "");
        assertEquals(List.of(), store.getStringArray("preferred locales", "General"));
    }

    // Vectors (settings.cpp:278-319, 389-401): setVector3 joins
    // "1.5 2.5 3.5"; getVector3 parses 3 parts; getVector2 on the
    // same value throws "Can't parse 2d vector: 1.5 2.5 3.5".
    @Test
    void vectorRoundTripAndFailures() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        store.setVector3("vec", "Cat", 1.5f, 2.5f, 3.5f);
        assertEquals("1.5 2.5 3.5", store.getUserString("vec", "Cat"));
        float[] parsed = store.getVector3("vec", "Cat");
        assertEquals(1.5f, parsed[0]);
        assertEquals(2.5f, parsed[1]);
        assertEquals(3.5f, parsed[2]);
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> store.getVector2("vec", "Cat"));
        assertEquals("Can't parse 2d vector: 1.5 2.5 3.5", thrown.getMessage());
    }

    // Duplicate entry fails load with line number (parser.cpp:81-82,
    // fail :355-360). Lines: 1 "[GUI]", 2 first font size,
    // 3 duplicate -> "Error on line 3 ... duplicate setting: [GUI]
    // font size".
    @Test
    void duplicateEntryFailsLoadWithLineNumber() throws IOException {
        Path file = tempDir.resolve("settings.cfg");
        Files.writeString(file, "[GUI]\nfont size = 14\nfont size = 15\n");
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> store.load(file));
        assertTrue(thrown.getMessage().contains("Error on line 3"));
        assertTrue(thrown.getMessage().contains("duplicate setting: [GUI] font size"));
    }

    // Canonical save preserves unknown keys; categories sorted
    // (Foo < GUI); catalog order inside GUI puts menu transparency
    // (catalog index 2) before font size (index 13). Reload into a
    // fresh store restores user values; defaults never written
    // (only the two touched keys appear).
    @Test
    void canonicalSavePreservesUnknownKeysSorted() throws IOException {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        store.setString("bar", "Foo", "baz");
        store.setInt("font size", "GUI", 14);
        store.setFloat("menu transparency", "GUI", 0.5f);
        Path file = tempDir.resolve("settings.cfg");
        store.saveUser(file);

        String text = Files.readString(file);
        assertTrue(text.indexOf("[Foo]") >= 0 && text.indexOf("[Foo]") < text.indexOf("[GUI]"));
        assertTrue(text.indexOf("menu transparency") < text.indexOf("font size"));
        assertFalse(text.contains("gamma"));
        // Write-only-if-changed: second save rewrites nothing new
        // to disk content (same bytes remain valid either way).
        String before = Files.readString(file);
        store.saveUser(file);
        assertEquals(before, Files.readString(file));

        SettingsStore reloaded = new SettingsStore(SettingsCatalog.slice1());
        reloaded.load(file);
        assertEquals("baz", reloaded.getString("bar", "Foo"));
        assertEquals(14, reloaded.getInt("font size", "GUI"));
        assertEquals(0.5f, reloaded.getFloat("menu transparency", "GUI"));
        // Untouched key still reads its catalog default.
        assertEquals(1.0f, reloaded.getFloat("gamma", "Video"));
    }

    // Parser: comments, blank lines, and category-only lines are
    // skipped (parser.cpp:44-63); values keep inline '#' text
    // (trim only, :75-77). Setting before any category fails.
    @Test
    void parserSkipsCommentsAndKeepsInlineHashInValue() throws IOException {
        Path file = tempDir.resolve("in.cfg");
        Files.writeString(file, "# comment\n\n[GUI]\n# another\nfont size = 14 # inline\n");
        Map<SettingsStore.SettingKey, String> parsed = SettingsFileParser.loadSettingsFile(file);
        assertEquals(1, parsed.size());
        assertEquals("14 # inline", parsed.get(key("GUI", "font size")));

        Path bad = tempDir.resolve("bad.cfg");
        Files.writeString(bad, "font size = 14\n");
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> SettingsFileParser.loadSettingsFile(bad));
        assertTrue(thrown.getMessage().contains("empty category name"));
    }

    // Layered user-config load: openmw.cfg sections land under
    // settings.cfg (settings.cpp:165-183 layering shape). Top-level
    // data/content lines are skipped, not errors.
    @Test
    void layeredCfgLoadsSectionsUnderSettingsCfg() throws IOException {
        Path cfg = tempDir.resolve("openmw.cfg");
        Files.writeString(cfg, "data=D:/x\ncontent=Morrowind.esm\n[Camera]\nviewing distance = 9000\n[GUI]\nfont size = 14\n");
        Path settings = tempDir.resolve("settings.cfg");
        Files.writeString(settings, "[GUI]\nfont size = 18\n[Sound]\nmusic volume = 0.9\n");
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        assertTrue(store.loadLayeredCfg(cfg));
        store.loadSettingsCfg(settings);
        assertEquals(9000.0f, store.getFloat("viewing distance", "Camera"), 1e-9);
        assertEquals(18, store.getInt("font size", "GUI"));
        assertEquals(0.9f, store.getFloat("music volume", "Sound"), 1e-9);
        assertNull(store.getUserString("data", ""));
        assertFalse(store.loadLayeredCfg(tempDir.resolve("absent.cfg")));
    }
}
