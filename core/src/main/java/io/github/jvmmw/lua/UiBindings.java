package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaApiModule;
import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code openmw.ui} package ported from OpenMW
 * {@code apps/openmw/mwlua/uibindings.cpp} @ f4bec41 onto the engine
 * {@link LuaBindings} allow-list.
 *
 * <p>Real window state sits behind {@link UiSeam}; the no-arg
 * constructor uses safe defaults (HUD visible, font size 16,
 * menu transparency 0.84, empty mode stack / window lists, no-op
 * actions). {@link #withSettingsStore} backs font size, menu
 * transparency and screen size from the real Java
 * {@code SettingsStore} where its catalog has the key.</p>
 *
 * <p>SKIPPED (engine cannot return userdata/metatable tables):
 * {@code content} (LuaUi content constructor, uibindings.cpp:127),
 * the {@code UiElement} / {@code UiLayer} usertypes
 * (uibindings.cpp:304-335) and the {@code layers} metamethods
 * ({@code __len/__index/__pairs}, uibindings.cpp:180-202).
 * {@code create} is registered through the seam and returns nil
 * instead of a UiElement (DIFFERS). Colors cross as
 * {@code {r,g,b,a}} maps (Misc::Color userdata upstream).</p>
 */
public final class UiBindings implements LuaApiModule, LuaBindingPackage {
    public static final String MODULE_NAME = "openmw.ui";

    /** Shared-contract alias (sibling slices name this MODULE). */
    public static final String MODULE = MODULE_NAME;

    /** MWGui::ShowInDialogueMode (uibindings.cpp:83-94). */
    public enum ShowMode {
        IF_POSSIBLE,
        ONLY,
        NEVER
    }

    /**
     * Misc::Color as plain data (components/misc/color.hpp:21-24).
     * The compact constructor clamps each channel to 0..1, matching
     * {@code Color(float,float,float,float)} (color.cpp:13-16).
     */
    public record Color(double r, double g, double b, double a) {
        public Color {
            r = clamp01(r);
            g = clamp01(g);
            b = clamp01(b);
            a = clamp01(a);
        }

        private static double clamp01(double v) {
            return Math.max(0.0, Math.min(1.0, v));
        }

        // OpenMW components/misc/color.cpp:25-41 @ f4bec41 (fromHex):
        // exactly 6 hex chars, alpha 1, channel = byte / 255.0f.
        public static Color fromHex(String hex) {
            if (hex == null || hex.length() != 6) {
                throw new IllegalStateException("Invalid hex color: " + hex);
            }
            double[] channels = new double[3];
            for (int i = 0; i < 3; i++) {
                String sub = hex.substring(i * 2, i * 2 + 2);
                final int v;
                try {
                    v = Integer.parseInt(sub, 16);
                } catch (NumberFormatException e) {
                    throw new IllegalStateException("Invalid hex color: " + hex);
                }
                channels[i] = (float) v / 255.0f;
            }
            return new Color(channels[0], channels[1], channels[2], 1.0);
        }

        // OpenMW components/misc/color.cpp:53-67 @ f4bec41 (toHex):
        // 6 lowercase hex chars, channel byte = (int)(value * 255.0f).
        public String toHex() {
            StringBuilder out = new StringBuilder(6);
            double[] channels = {r, g, b};
            for (double channel : channels) {
                int value = (int) ((float) channel * 255.0f);
                if (value < 16) {
                    out.append('0');
                }
                out.append(Integer.toHexString(value));
            }
            return out.toString();
        }

        public Map<String, Object> asMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("r", r);
            map.put("g", g);
            map.put("b", b);
            map.put("a", a);
            return map;
        }

        /** A {@code {r,g,b,a}} map (or null) from Lua data, else null. */
        public static Color fromValue(Object value) {
            if (!(value instanceof Map<?, ?> map)) {
                return null;
            }
            return new Color(number(map.get("r")), number(map.get("g")), number(map.get("b")),
                    map.get("a") == null ? 1.0 : number(map.get("a")));
        }

        private static double number(Object value) {
            return value instanceof Number n ? n.doubleValue() : 0.0;
        }
    }

    /** Java backing for every ui value OpenMW reads from the window manager. */
    public interface UiSeam {
        // uibindings.cpp:76-79 (_setHudVisibility / _isHudVisible).
        default boolean hudVisible() {
            return true;
        }

        default void setHudVisible(boolean visible) {
        }

        // uibindings.cpp:80: Settings::gui font size (int).
        default int defaultFontSize() {
            return 16;
        }

        // uibindings.cpp:144: Settings::gui menu transparency (float).
        default double menuTransparency() {
            return 0.84;
        }

        // uibindings.cpp:81-96 (showMessage).
        default void showMessage(String message, ShowMode mode) {
        }

        // uibindings.cpp:98-100 (_showInteractiveMessage).
        default void showInteractiveMessage(String message) {
        }

        // uibindings.cpp:108-111 (printToConsole; color already clamped).
        default void printToConsole(String message, Color color) {
        }

        // uibindings.cpp:112-115 (setConsoleMode / getConsoleMode).
        default void setConsoleMode(String mode) {
        }

        default String consoleMode() {
            return "";
        }

        // uibindings.cpp:116-126: nil clears the selection upstream.
        default void setConsoleSelectedObject(Object object) {
        }

        // uibindings.cpp:136-143 (updateAll).
        default void updateAll() {
        }

        // uibindings.cpp:129-134 (create): receives the layout data;
        // the Lua-side UiElement return cannot be represented.
        default void createElement(Object layout, Object options) {
        }

        // uibindings.cpp:147-179 + layers.cpp:7-13: indexOf returns
        // count() when absent, exactly like LuaUi::Layer::indexOf.
        default int layerCount() {
            return 0;
        }

        default int layerIndexOf(String name) {
            return layerCount();
        }

        default void insertLayerAt(int index, String name, boolean interactive) {
        }

        // uibindings.cpp:217-231 (texture): returns the Lua-visible
        // resource value (data only), or null for nil.
        default Object registerTexture(String path, Object offset, Object size) {
            return null;
        }

        // uibindings.cpp:233-236 (screenSize from Video resolution).
        default int screenWidth() {
            return 0;
        }

        default int screenHeight() {
            return 0;
        }

        // uibindings.cpp:214-215 + scriptsettings.cpp:38-46.
        default void registerSettingsPage(Map<String, Object> options) {
        }

        default void removeSettingsPage(Map<String, Object> options) {
        }

        // uibindings.cpp:244-250 (_getUiModeStack).
        default List<String> uiModeStack() {
            return List.of();
        }

        // uibindings.cpp:251-275 (_setUiModeStack; the common-prefix
        // pop/push dance stays behind this seam).
        default void setUiModeStack(List<String> modes, Object arg) {
        }

        // uibindings.cpp:276-287 (_getAllWindowIds / _getAllowedWindows).
        default List<String> allWindowIds() {
            return List.of();
        }

        default List<String> allowedWindowIds(String uiMode) {
            return List.of();
        }

        // uibindings.cpp:288-294 (_setWindowDisabled / _isWindowVisible).
        default void setWindowDisabled(String window, boolean disabled) {
        }

        default boolean windowVisible(String window) {
            return false;
        }
    }

    // OpenMW uibindings.cpp:25-58 @ f4bec41 (modeToName values, in
    // declaration order; _getAllUiModes exposes exactly these names).
    private static final List<String> UI_MODE_NAMES = List.of(
            "Interface", "Container", "Companion", "MainMenu", "Journal", "Scroll", "Book",
            "Alchemy", "Repair", "Dialogue", "Barter", "Rest", "SpellBuying", "Travel",
            "SpellCreation", "Enchanting", "Recharge", "Training", "MerchantRepair", "LevelUp",
            "ChargenName", "ChargenRace", "ChargenBirth", "ChargenClass", "ChargenClassGenerate",
            "ChargenClassPick", "ChargenClassCreate", "ChargenClassReview", "Loading",
            "LoadingWallpaper", "Jail", "QuickKeysMenu");

    private static final Set<String> UI_MODE_NAME_SET = Set.copyOf(UI_MODE_NAMES);

    // OpenMW mwbase/windowmanager.hpp:176-179 @ f4bec41; the bindings
    // strip the leading '#' (uibindings.cpp:103-106) before fromHex.
    private static final Map<String, Color> CONSOLE_COLORS = new LinkedHashMap<>();

    static {
        CONSOLE_COLORS.put("Default", Color.fromHex("FFFFFF"));
        CONSOLE_COLORS.put("Error", Color.fromHex("FF2222"));
        CONSOLE_COLORS.put("Success", Color.fromHex("FF00FF"));
        CONSOLE_COLORS.put("Info", Color.fromHex("AAAAAA"));
    }

    private final UiSeam seam;

    public UiBindings() {
        this(new UiSeam() {
        });
    }

    public UiBindings(UiSeam seam) {
        this.seam = seam == null ? new UiSeam() {
        } : seam;
    }

    /**
     * Font size, menu transparency and screen size backed by the
     * real {@code SettingsStore} (GUI/font size, GUI/menu
     * transparency, Video/resolution x/y), falling back to the
     * delegate whenever a key is absent from its catalog.
     */
    public static UiBindings withSettingsStore(io.github.jvmmw.settings.SettingsStore store, UiSeam delegate) {
        UiSeam base = delegate == null ? new UiSeam() {
        } : delegate;
        return new UiBindings(new UiSeam() {
            @Override
            public boolean hudVisible() {
                return base.hudVisible();
            }

            @Override
            public void setHudVisible(boolean visible) {
                base.setHudVisible(visible);
            }

            @Override
            public int defaultFontSize() {
                if (store != null) {
                    try {
                        return store.guiFontSize();
                    } catch (RuntimeException ignored) {
                        // fall through to the delegate default
                    }
                }
                return base.defaultFontSize();
            }

            @Override
            public double menuTransparency() {
                if (store != null) {
                    try {
                        return store.getFloat("menu transparency", "GUI");
                    } catch (RuntimeException ignored) {
                        // fall through
                    }
                }
                return base.menuTransparency();
            }

            @Override
            public void showMessage(String message, ShowMode mode) {
                base.showMessage(message, mode);
            }

            @Override
            public void showInteractiveMessage(String message) {
                base.showInteractiveMessage(message);
            }

            @Override
            public void printToConsole(String message, Color color) {
                base.printToConsole(message, color);
            }

            @Override
            public void setConsoleMode(String mode) {
                base.setConsoleMode(mode);
            }

            @Override
            public String consoleMode() {
                return base.consoleMode();
            }

            @Override
            public void setConsoleSelectedObject(Object object) {
                base.setConsoleSelectedObject(object);
            }

            @Override
            public void updateAll() {
                base.updateAll();
            }

            @Override
            public void createElement(Object layout, Object options) {
                base.createElement(layout, options);
            }

            @Override
            public int layerCount() {
                return base.layerCount();
            }

            @Override
            public int layerIndexOf(String name) {
                return base.layerIndexOf(name);
            }

            @Override
            public void insertLayerAt(int index, String name, boolean interactive) {
                base.insertLayerAt(index, name, interactive);
            }

            @Override
            public Object registerTexture(String path, Object offset, Object size) {
                return base.registerTexture(path, offset, size);
            }

            @Override
            public int screenWidth() {
                if (store != null) {
                    try {
                        return store.getInt("resolution x", "Video");
                    } catch (RuntimeException ignored) {
                        // fall through
                    }
                }
                return base.screenWidth();
            }

            @Override
            public int screenHeight() {
                if (store != null) {
                    try {
                        return store.getInt("resolution y", "Video");
                    } catch (RuntimeException ignored) {
                        // fall through
                    }
                }
                return base.screenHeight();
            }

            @Override
            public void registerSettingsPage(Map<String, Object> options) {
                base.registerSettingsPage(options);
            }

            @Override
            public void removeSettingsPage(Map<String, Object> options) {
                base.removeSettingsPage(options);
            }

            @Override
            public List<String> uiModeStack() {
                return base.uiModeStack();
            }

            @Override
            public void setUiModeStack(List<String> modes, Object arg) {
                base.setUiModeStack(modes, arg);
            }

            @Override
            public List<String> allWindowIds() {
                return base.allWindowIds();
            }

            @Override
            public List<String> allowedWindowIds(String uiMode) {
                return base.allowedWindowIds(uiMode);
            }

            @Override
            public void setWindowDisabled(String window, boolean disabled) {
                base.setWindowDisabled(window, disabled);
            }

            @Override
            public boolean windowVisible(String window) {
                return base.windowVisible(window);
            }
        });
    }

    /** Register with safe defaults into an existing bindings table. */
    public static void register(LuaBindings bindings) {
        new UiBindings().install(bindings);
    }

    public static void register(LuaBindings bindings, UiSeam seam) {
        new UiBindings(seam).install(bindings);
    }

    /** Static-install form matching the sibling slices. */
    public static void install(LuaBindings bindings, UiSeam seam) {
        new UiBindings(seam).install(bindings);
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, seam));
    }

    @Override
    public String name() {
        return MODULE_NAME;
    }

    // OpenMW uibindings.cpp:68-300 @ f4bec41 (registerUiApi).
    @Override
    public void install(LuaBindings api) {
        // uibindings.cpp:76-79.
        api.function("_setHudVisibility", args -> {
            seam.setHudVisible(args.bool(1));
            return null;
        });
        api.function("_isHudVisible", args -> seam.hudVisible());
        // uibindings.cpp:80.
        api.function("_getDefaultFontSize", args -> (long) seam.defaultFontSize());

        // uibindings.cpp:81-96 (showMessage).
        api.function("showMessage", args -> {
            String message = args.string(1);
            ShowMode mode = ShowMode.IF_POSSIBLE;
            if (args.count() > 1 && !args.isNil(2)) {
                Object options = args.value(2);
                if (options instanceof Map<?, ?> map && map.get("showInDialogue") instanceof Boolean show) {
                    mode = show ? ShowMode.ONLY : ShowMode.NEVER;
                }
            }
            seam.showMessage(message, mode);
            return null;
        });

        // uibindings.cpp:98-100 (_showInteractiveMessage; options ignored).
        api.function("_showInteractiveMessage", args -> {
            seam.showInteractiveMessage(args.string(1));
            return null;
        });

        // uibindings.cpp:101-107 (CONSOLE_COLOR), colors as {r,g,b,a} maps.
        api.table("CONSOLE_COLOR", consoleColor -> {
            for (Map.Entry<String, Color> entry : CONSOLE_COLORS.entrySet()) {
                Color color = entry.getValue();
                consoleColor.table(entry.getKey(), nested -> {
                    nested.number("r", color.r());
                    nested.number("g", color.g());
                    nested.number("b", color.b());
                    nested.number("a", color.a());
                });
            }
        });

        // uibindings.cpp:108-111 (printToConsole). DIFFERS: a nil color
        // falls back to Default instead of failing sol conversion.
        api.function("printToConsole", args -> {
            Color color = args.count() > 1 ? Color.fromValue(args.value(2)) : null;
            seam.printToConsole(args.string(1), color == null ? CONSOLE_COLORS.get("Default") : color);
            return null;
        });

        // uibindings.cpp:112-115.
        api.function("setConsoleMode", args -> {
            seam.setConsoleMode(args.string(1));
            return null;
        });
        api.function("getConsoleMode", args -> seam.consoleMode());

        // uibindings.cpp:116-126 (setConsoleSelectedObject; the LObject
        // type check cannot be represented, data crosses as-is).
        api.function("setConsoleSelectedObject", args -> {
            seam.setConsoleSelectedObject(args.count() > 0 && !args.isNil(1) ? args.value(1) : null);
            return null;
        });

        // uibindings.cpp:127 content: SKIPPED (see class javadoc).

        // uibindings.cpp:129-134 (create): seam-only, returns nil.
        api.function("create", args -> {
            seam.createElement(args.count() > 0 ? args.value(1) : null, args.count() > 1 ? args.value(2) : null);
            return null;
        });

        // uibindings.cpp:136-143 (updateAll).
        api.function("updateAll", args -> {
            seam.updateAll();
            return null;
        });

        // uibindings.cpp:144.
        api.function("_getMenuTransparency", args -> seam.menuTransparency());

        installLayers(api);

        // uibindings.cpp:205-208 (TYPE): widgetTypeToName() is
        // internal-name -> Lua-name (lua_ui/util.cpp:36-44), inverted here.
        api.table("TYPE", type -> {
            type.string("Widget", "LuaWidget");
            type.string("Text", "LuaText");
            type.string("TextEdit", "LuaTextEdit");
            type.string("Window", "LuaWindow");
            type.string("Image", "LuaImage");
            type.string("Flex", "LuaFlex");
            type.string("Container", "LuaContainer");
        });

        // uibindings.cpp:210-212 (ALIGNMENT; values alignment.hpp:10-12).
        api.table("ALIGNMENT", alignment -> {
            alignment.number("Start", 0);
            alignment.number("Center", 1);
            alignment.number("End", 2);
        });

        // uibindings.cpp:214-215 (registerSettingsPage / removeSettingsPage).
        api.function("registerSettingsPage", args -> {
            seam.registerSettingsPage(tableArg(args, 1));
            return null;
        });
        api.function("removeSettingsPage", args -> {
            seam.removeSettingsPage(tableArg(args, 1));
            return null;
        });

        // uibindings.cpp:217-231 (texture).
        api.function("texture", args -> {
            Map<String, Object> options = tableArg(args, 1);
            Object path = options == null ? null : options.get("path");
            if (!(path instanceof String pathText) || pathText.isEmpty()) {
                throw new IllegalStateException("Invalid texture path");
            }
            return seam.registerTexture(pathText, options.get("offset"), options.get("size"));
        });

        // uibindings.cpp:233-236 (screenSize): Vec2f as {x,y} map.
        api.function("screenSize", args -> {
            Map<String, Object> size = new LinkedHashMap<>();
            size.put("x", (double) seam.screenWidth());
            size.put("y", (double) seam.screenHeight());
            return size;
        });

        // uibindings.cpp:238-243 (_getAllUiModes): name -> name map.
        api.function("_getAllUiModes", args -> {
            Map<String, Object> modes = new LinkedHashMap<>();
            for (String name : UI_MODE_NAMES) {
                modes.put(name, name);
            }
            return modes;
        });

        // uibindings.cpp:244-250 (_getUiModeStack).
        api.function("_getUiModeStack", args -> {
            List<String> stack = seam.uiModeStack();
            return stack == null ? List.of() : new ArrayList<>(stack);
        });

        // uibindings.cpp:251-275 (_setUiModeStack): mode names are
        // validated against nameToMode (uibindings.cpp:60-65) here;
        // the stack rewrite itself stays behind the seam.
        api.function("_setUiModeStack", args -> {
            List<String> modes = stringListArg(args.value(1));
            for (String mode : modes) {
                requireUiMode(mode);
            }
            seam.setUiModeStack(modes, args.count() > 1 && !args.isNil(2) ? args.value(2) : null);
            return null;
        });

        // uibindings.cpp:276-281 (_getAllWindowIds): name -> name map.
        api.function("_getAllWindowIds", args -> nameMap(seam.allWindowIds()));

        // uibindings.cpp:282-287 (_getAllowedWindows).
        api.function("_getAllowedWindows", args -> {
            String mode = args.string(1);
            requireUiMode(mode);
            return nameMap(seam.allowedWindowIds(mode));
        });

        // uibindings.cpp:288-294.
        api.function("_setWindowDisabled", args -> {
            seam.setWindowDisabled(args.string(1), args.bool(2));
            return null;
        });
        api.function("_isWindowVisible", args -> seam.windowVisible(args.string(1)));

        // uibindings.cpp:296-297: _showMouseCursor is a TODO upstream.
    }

    // OpenMW uibindings.cpp:146-203 @ f4bec41 (layers table). The
    // __len/__index/__pairs metamethods and UiLayer userdata cannot
    // be represented in static engine tables (DIFFERS); indexOf and
    // insertAfter/insertBefore keep the upstream semantics.
    private void installLayers(LuaBindings api) {
        api.table("layers", layers -> {
            // uibindings.cpp:147-153 (indexOf: count sentinel -> nil,
            // else toLuaIndex = i+1 per util.hpp:18-21).
            layers.function("indexOf", args -> {
                int index = seam.layerIndexOf(args.string(1));
                if (index == seam.layerCount()) {
                    return null;
                }
                return (long) (index + 1);
            });
            // uibindings.cpp:154-166 (insertAfter).
            layers.function("insertAfter", args -> {
                String afterName = args.string(1);
                String name = args.string(2);
                boolean interactive = interactiveArg(args);
                int index = seam.layerIndexOf(afterName);
                if (index == seam.layerCount()) {
                    throw new IllegalStateException("Couldn't insert after non-existent layer " + afterName);
                }
                seam.insertLayerAt(index + 1, name, interactive);
                return null;
            });
            // uibindings.cpp:167-179 (insertBefore).
            layers.function("insertBefore", args -> {
                String beforeName = args.string(1);
                String name = args.string(2);
                boolean interactive = interactiveArg(args);
                int index = seam.layerIndexOf(beforeName);
                if (index == seam.layerCount()) {
                    throw new IllegalStateException("Couldn't insert before non-existent layer " + beforeName);
                }
                seam.insertLayerAt(index, name, interactive);
                return null;
            });
        });
    }

    // uibindings.cpp:156,169: options.interactive, default true.
    private static boolean interactiveArg(io.github.sosgames.engine.lua.LuaArgs args) {
        if (args.count() > 2 && !args.isNil(3) && args.value(3) instanceof Map<?, ?> options
                && options.get("interactive") instanceof Boolean interactive) {
            return interactive;
        }
        return true;
    }

    private static Map<String, Object> tableArg(io.github.sosgames.engine.lua.LuaArgs args, int index) {
        if (args.count() < index || args.isNil(index)) {
            return null;
        }
        Object value = args.value(index);
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                copy.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return copy;
        }
        // An empty Lua table crosses as an empty list (engine
        // LuaValues sequence test); accept it as an empty table.
        if (value instanceof List<?> list && list.isEmpty()) {
            return new LinkedHashMap<>();
        }
        throw new IllegalStateException("table expected, got " + value.getClass().getSimpleName());
    }

    private static List<String> stringListArg(Object value) {
        if (!(value instanceof List<?> list)) {
            throw new IllegalStateException("array of strings expected");
        }
        List<String> modes = new ArrayList<>(list.size());
        for (Object item : list) {
            if (!(item instanceof String mode)) {
                throw new IllegalStateException("array of strings expected");
            }
            modes.add(mode);
        }
        return modes;
    }

    // uibindings.cpp:283,285: nameToMode.at(mode) throws for unknowns.
    private static void requireUiMode(String mode) {
        if (!UI_MODE_NAME_SET.contains(mode)) {
            throw new IllegalStateException("unknown UI mode: " + mode);
        }
    }

    private static Map<String, Object> nameMap(List<String> names) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (names != null) {
            for (String name : names) {
                map.put(name, name);
            }
        }
        return map;
    }
}
