package io.github.jvmmw.settings;

import io.github.jvmmw.ui.SettingsScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Slice-1 settings entry table (wire spec section 5.3): category,
 * name, kind, default string from {@code files/settings-default.cfg}
 * @ f4bec41, sanitizer bounds from the declaration headers (not the
 * layout slider ranges), {@code SettingsScreen.Tab} bucket, and an
 * optional DebugVars binding key for the integrator. Everything
 * else in the 489-entry whole store stays uncatalogued in slice 1.
 *
 * <p>Slice sanitizers cover only the {@code Max} and {@code Clamp}
 * kinds ({@code sanitizerimpl.cpp:19-79} @ f4bec41). Three upstream
 * {@code MaxStrict} entries ({@code >0} via nextafter,
 * {@code sanitizerimpl.cpp:32-45}) are encoded as non-strict
 * {@code MAX(0)} floors pending strict support: Camera/viewing
 * distance ({@code camera.hpp:25}), Video/gamma
 * ({@code video.hpp:33}), Input/camera sensitivity
 * ({@code input.hpp:22}). Game/difficulty uses the declaration
 * clamp -500..500 ({@code game.hpp:27}), not the layout -100..100.
 */
public final class SettingsCatalog {
    /** Typed value kinds carried by the store. */
    public enum Kind { STRING, BOOL, INT, FLOAT }

    /** Slice sanitizer kinds (Max/Clamp only). */
    public enum SanitizerKind { NONE, MAX, CLAMP }

    /**
     * One catalog entry. For {@code MAX}, {@code sanitizerMin} is
     * the floor bound ({@code std::max(value, bound)} upstream);
     * for {@code CLAMP}, min/max are both bounds. {@code tab} null
     * means internal/store-only (never shown as a dial).
     * {@code debugVarsKey} names the bound DebugVars static when
     * the integrator wires write-through; null means store-only.
     */
    public record Entry(String category, String name, Kind kind, String defaultValue,
                        SanitizerKind sanitizerKind, double sanitizerMin, double sanitizerMax,
                        SettingsScreen.Tab tab, String debugVarsKey) {
        public Entry {
            Objects.requireNonNull(category, "category");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(kind, "kind");
            defaultValue = defaultValue == null ? "" : defaultValue;
            Objects.requireNonNull(sanitizerKind, "sanitizerKind");
        }

        public SettingsStore.SettingKey key() {
            return new SettingsStore.SettingKey(category, name);
        }
    }

    private final List<Entry> entries;

    public SettingsCatalog(List<Entry> entries) {
        this.entries = List.copyOf(entries);
    }

    /** The slice-1 table in wire-spec section 5.3 order. */
    public static SettingsCatalog slice1() {
        List<Entry> table = new ArrayList<>();
        // VIDEO (bound viewing distance uses the DebugVars writer
        // clamp 4096..40960 = 5 cells, unified with the far ring).
        table.add(new Entry("Camera", "viewing distance", Kind.FLOAT, "7168.0",
                SanitizerKind.MAX, 0, 0, SettingsScreen.Tab.VIDEO, "exteriorViewDistance"));
        // FOG (distant-fog mode; defaults files/settings-default.cfg @ f4bec41).
        table.add(new Entry("Fog", "use distant fog", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.VIDEO, "useDistantFog"));
        table.add(new Entry("Fog", "distant land fog start", Kind.FLOAT, "16384",
                SanitizerKind.MAX, 0, 0, SettingsScreen.Tab.VIDEO, "distantLandFogStart"));
        table.add(new Entry("Fog", "distant land fog end", Kind.FLOAT, "40960",
                SanitizerKind.MAX, 0, 0, SettingsScreen.Tab.VIDEO, "distantLandFogEnd"));
        table.add(new Entry("Video", "gamma", Kind.FLOAT, "1.0",
                SanitizerKind.MAX, 0, 0, SettingsScreen.Tab.VIDEO, null));
        table.add(new Entry("GUI", "menu transparency", Kind.FLOAT, "0.84",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.VIDEO, null));
        // GUI scaling factor, clamp 0.5..8 default 1.0 (gui.hpp:21,
        // settings-default.cfg:188-189 @ f4bec41).
        table.add(new Entry("GUI", "scaling factor", Kind.FLOAT, "1.0",
                SanitizerKind.CLAMP, 0.5, 8, SettingsScreen.Tab.VIDEO, "guiScale"));
        // Bound candidate: maps to the DebugVars.hud master toggle
        // (no crosshair-only knob exists); integrator picks.
        table.add(new Entry("HUD", "crosshair", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.VIDEO, "hud"));
        // Water/rain ripple detail (water.hpp:25 INT clamp 0..2
        // @ f4bec41; settings-default.cfg:676-678 default 1).
        table.add(new Entry("Water", "rain ripple detail", Kind.INT, "1",
                SanitizerKind.CLAMP, 0, 2, SettingsScreen.Tab.VIDEO, "rainRippleDetail"));
        // Water/simple water (upstream [Water] shader=false selects
        // the simple material, water.hpp:21 @ f4bec41; named by its
        // effect here so polarity matches DebugVars.simpleWater).
        table.add(new Entry("Water", "simple water", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.VIDEO, "simpleWater"));
        // Bloom (omwfx adaptation, bloomlinear.omwfx @ f4bec41
        // defaults threshold 0.35 / clamp 1.0 / strength 0.25).
        table.add(new Entry("Video", "bloom", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.VIDEO, "bloom"));
        table.add(new Entry("Video", "bloom threshold", Kind.FLOAT, "0.35",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.VIDEO, "bloomThreshold"));
        table.add(new Entry("Video", "bloom strength", Kind.FLOAT, "0.25",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.VIDEO, "bloomStrength"));
        table.add(new Entry("Video", "bloom clamp", Kind.FLOAT, "1.0",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.VIDEO, "bloomClamp"));
        // Eye adaptation (luminancecalculator.cpp:95-137 @ f4bec41;
        // auto exposure speed default 0.9, settings-default.cfg:1276).
        table.add(new Entry("Video", "eye adaptation", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.VIDEO, "eyeAdaptation"));
        table.add(new Entry("Video", "eye adaptation speed", Kind.FLOAT, "0.9",
                SanitizerKind.CLAMP, 0.0001, 10, SettingsScreen.Tab.VIDEO, "eyeAdaptationSpeed"));
        table.add(new Entry("Video", "eye adaptation strength", Kind.FLOAT, "0.5",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.VIDEO, "eyeAdaptationStrength"));
        table.add(new Entry("Video", "eye adaptation key", Kind.FLOAT, "0.18",
                SanitizerKind.CLAMP, 0.01, 1, SettingsScreen.Tab.VIDEO, "eyeAdaptationKey"));
        table.add(new Entry("Video", "eye exposure min", Kind.FLOAT, "0.35",
                SanitizerKind.CLAMP, 0.05, 1, SettingsScreen.Tab.VIDEO, "eyeExposureMin"));
        table.add(new Entry("Video", "eye exposure max", Kind.FLOAT, "2.5",
                SanitizerKind.CLAMP, 1, 8, SettingsScreen.Tab.VIDEO, "eyeExposureMax"));
        // GUI/werewolf overlay (gui.hpp:34 @ f4bec41;
        // settings-default.cfg:224 default true). Store-only read.
        table.add(new Entry("GUI", "werewolf overlay", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.VIDEO, null));
        // AUDIO. Music catalog default is the cfg 0.5; the store
        // default stays the tuned DebugVars 0.24 via override.
        table.add(new Entry("Sound", "music volume", Kind.FLOAT, "0.5",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.AUDIO, "musicVolume"));
        table.add(new Entry("Sound", "master volume", Kind.FLOAT, "1.0",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.AUDIO, null));
        table.add(new Entry("Sound", "sfx volume", Kind.FLOAT, "1.0",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.AUDIO, null));
        table.add(new Entry("Sound", "voice volume", Kind.FLOAT, "0.8",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.AUDIO, null));
        table.add(new Entry("Sound", "footsteps volume", Kind.FLOAT, "0.2",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.AUDIO, null));
        // GAMEPLAY.
        table.add(new Entry("Saves", "autosave", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.GAMEPLAY, null));
        table.add(new Entry("Saves", "max quicksaves", Kind.INT, "1",
                SanitizerKind.MAX, 1, 1, SettingsScreen.Tab.GAMEPLAY, null));
        table.add(new Entry("Game", "difficulty", Kind.INT, "0",
                SanitizerKind.CLAMP, -500, 500, SettingsScreen.Tab.GAMEPLAY, null));
        // Game/actors processing range (game.hpp:30-31 INT clamp
        // 3584..7168 @ f4bec41; settings-default.cfg:273 default
        // 7168; layout slider Integer 3584..7168 :83-91).
        table.add(new Entry("Game", "actors processing range", Kind.INT, "7168",
                SanitizerKind.CLAMP, 3584, 7168, SettingsScreen.Tab.GAMEPLAY, null));
        table.add(new Entry("Game", "best attack", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.GAMEPLAY, null));
        table.add(new Entry("Game", "rebalance soul gem values", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.GAMEPLAY, null));
        table.add(new Entry("Game", "projectiles enchant multiplier", Kind.FLOAT, "0",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.GAMEPLAY, null));
        // GUI/font size, clamp 12..18 default 16 (gui.hpp:22 @
        // f4bec41; settings-default.cfg "font size = 16").
        table.add(new Entry("GUI", "font size", Kind.INT, "16",
                SanitizerKind.CLAMP, 12, 18, SettingsScreen.Tab.GAMEPLAY, null));
        // CONTROLS.
        table.add(new Entry("Input", "camera sensitivity", Kind.FLOAT, "1.0",
                SanitizerKind.MAX, 0, 0, SettingsScreen.Tab.CONTROLS, null));
        table.add(new Entry("Input", "invert x axis", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CONTROLS, null));
        table.add(new Entry("Input", "invert y axis", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CONTROLS, null));
        // CUSTOM (our DebugVars knobs with no upstream setting;
        // defaults are the DebugVars defaults verbatim, so the
        // boot write-through changes nothing until edited here).
        // Render quality.
        table.add(new Entry("Custom", "texture anisotropy", Kind.FLOAT, "4",
                SanitizerKind.CLAMP, 1, 16, SettingsScreen.Tab.CUSTOM, "textureAnisotropy"));
        table.add(new Entry("Custom", "msaa", Kind.INT, "4",
                SanitizerKind.CLAMP, 0, 8, SettingsScreen.Tab.CUSTOM, "msaa"));
        // SSAO group (Custom tab): toggle, radius, strength — one
        // contiguous block. Radius is the tap reach in centimetres,
        // strength how dark occlusion gets. The reach multiplier
        // (DebugVars.ssaoFade) and the radius/strength ceilings stay
        // internal (sysprop-settable): fade measured no footprint
        // effect beyond what radius already does, so it is not a
        // menu slider.
        table.add(new Entry("SSAO", "ssao", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "ssao"));
        table.add(new Entry("SSAO", "ssao tap radius", Kind.INT, "90",
                SanitizerKind.CLAMP, 10, 240, SettingsScreen.Tab.CUSTOM, "ssaoRadius"));
        table.add(new Entry("SSAO", "ssao strength", Kind.FLOAT, "0.6",
                SanitizerKind.CLAMP, 0, 0.8, SettingsScreen.Tab.CUSTOM, "ssaoStrength"));
        table.add(new Entry("Custom", "white background test", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "whiteBackground"));
        table.add(new Entry("Custom", "white background shadows", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "whiteShadows"));
        table.add(new Entry("Custom", "debug windows", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "debugWindows"));
        table.add(new Entry("Custom", "shadows", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "shadows"));
        table.add(new Entry("Custom", "shadow box half", Kind.FLOAT, "2500",
                SanitizerKind.CLAMP, 500, 10000, SettingsScreen.Tab.CUSTOM, "shadowBoxHalf"));
        table.add(new Entry("Custom", "shadow bias", Kind.FLOAT, "0.0008",
                SanitizerKind.CLAMP, 0, 0.01, SettingsScreen.Tab.CUSTOM, "shadowBias"));
        table.add(new Entry("Custom", "shadow normal bias", Kind.FLOAT, "3",
                SanitizerKind.CLAMP, 0.5, 10, SettingsScreen.Tab.CUSTOM, "shadowNormalBias"));
        table.add(new Entry("Custom", "reflection distance", Kind.FLOAT, "49152",
                SanitizerKind.CLAMP, 4096, 131072, SettingsScreen.Tab.CUSTOM, "reflectionDistance"));
        table.add(new Entry("Custom", "reflection detail", Kind.INT, "2",
                SanitizerKind.CLAMP, 0, 5, SettingsScreen.Tab.CUSTOM, "reflectionDetail"));
        table.add(new Entry("Custom", "reflection horizon", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "reflectionHorizon"));
        table.add(new Entry("Custom", "reflection quarter", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "reflectionQuarter"));
        table.add(new Entry("Custom", "reflection alternate frame", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "reflectionAlternateFrame"));
        table.add(new Entry("Custom", "particles", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "particles"));
        table.add(new Entry("Custom", "gpu skinning", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "gpuSkinning"));
        table.add(new Entry("Custom", "precip occlusion", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "precipOcclusion"));
        table.add(new Entry("Custom", "sunglare", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "sunglare"));
        table.add(new Entry("Custom", "first person pass", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "firstPersonPass"));
        table.add(new Entry("Custom", "first person fov", Kind.FLOAT, "60",
                SanitizerKind.CLAMP, 50, 110, SettingsScreen.Tab.CUSTOM, "firstPersonFov"));
        table.add(new Entry("Custom", "groundcover", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "groundcover"));
        table.add(new Entry("Custom", "groundcover density", Kind.FLOAT, "1",
                SanitizerKind.CLAMP, 0, 2, SettingsScreen.Tab.CUSTOM, "groundcoverDensity"));
        table.add(new Entry("Custom", "groundcover rendering distance", Kind.FLOAT, "6144",
                SanitizerKind.CLAMP, 512, 16384, SettingsScreen.Tab.CUSTOM, "groundcoverRenderingDistance"));
        table.add(new Entry("Custom", "groundcover stomp mode", Kind.INT, "0",
                SanitizerKind.CLAMP, 0, 2, SettingsScreen.Tab.CUSTOM, "groundcoverStompMode"));
        table.add(new Entry("Custom", "groundcover stomp intensity", Kind.INT, "0",
                SanitizerKind.CLAMP, 0, 2, SettingsScreen.Tab.CUSTOM, "groundcoverStompIntensity"));
        table.add(new Entry("Custom", "gpu timers", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "gpuTimers"));
        table.add(new Entry("Custom", "kinematic", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "kinematic"));
        // Gameplay.
        table.add(new Entry("Custom", "balanced combat", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "balancedCombat"));
        table.add(new Entry("Custom", "combat", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "combat"));
        table.add(new Entry("Custom", "crime", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "crime"));
        table.add(new Entry("Custom", "dialogue", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "dialogue"));
        table.add(new Entry("Custom", "travel mode", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "travelMode"));
        table.add(new Entry("Custom", "ranged speed mult", Kind.FLOAT, "1",
                SanitizerKind.CLAMP, 0.1, 3, SettingsScreen.Tab.CUSTOM, "rangedSpeedMult"));
        table.add(new Entry("Custom", "weather force", Kind.INT, "-1",
                SanitizerKind.CLAMP, -1, 9, SettingsScreen.Tab.CUSTOM, "weatherForce"));
        // Lua (default off, as wired; toggling here is the only
        // intended enable path besides the debug flag).
        table.add(new Entry("Custom", "lua", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "lua"));
        table.add(new Entry("Custom", "lua profile", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.CUSTOM, "luaProfile"));
        // Audio toggles beside the upstream volume sliders.
        table.add(new Entry("Sound", "music", Kind.BOOL, "true",
                SanitizerKind.NONE, 0, 0, SettingsScreen.Tab.AUDIO, "music"));
        table.add(new Entry("Sound", "ambient volume", Kind.FLOAT, "0.12",
                SanitizerKind.CLAMP, 0, 1, SettingsScreen.Tab.AUDIO, "ambientVolume"));
        // No tab: internal / store-only round-trip entries.
        table.add(new Entry("Saves", "character", Kind.STRING, "",
                SanitizerKind.NONE, 0, 0, null, null));
        table.add(new Entry("GUI", "controller menus", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, null, null));
        table.add(new Entry("GUI", "color topic enable", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, null, null));
        // MAP (components/settings/categories/map.hpp @ f4bec41;
        // defaults settings-default.cfg:164-184). Store-only.
        table.add(new Entry("Map", "global map cell size", Kind.INT, "18",
                SanitizerKind.CLAMP, 1, 50, null, null));
        table.add(new Entry("Map", "local map hud fog of war", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, null, null));
        table.add(new Entry("Map", "local map resolution", Kind.INT, "256",
                SanitizerKind.MAX, 1, 1, null, null));
        table.add(new Entry("Map", "local map widget size", Kind.INT, "512",
                SanitizerKind.MAX, 1, 1, null, null));
        table.add(new Entry("Map", "global", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, null, null));
        table.add(new Entry("Map", "allow zooming", Kind.BOOL, "false",
                SanitizerKind.NONE, 0, 0, null, null));
        table.add(new Entry("Map", "max local viewing distance", Kind.INT, "10",
                SanitizerKind.MAX, 1, 1, null, null));
        return new SettingsCatalog(table);
    }

    public List<Entry> entries() {
        return entries;
    }

    public Entry find(String category, String name) {
        for (Entry entry : entries) {
            if (entry.category().equals(category) && entry.name().equals(name)) {
                return entry;
            }
        }
        return null;
    }

    public List<Entry> entriesForTab(SettingsScreen.Tab tab) {
        List<Entry> result = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry.tab() == tab) {
                result.add(entry);
            }
        }
        return List.copyOf(result);
    }
}
