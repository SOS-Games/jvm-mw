package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Input table: OpenMW {@code openmw.input} package (inputbindings.cpp @ f4bec41;
 * registered at luabindings.cpp:75,88).
 *
 * <p>Script-callback registration (bindAction, registerActionHandler,
 * registerTriggerHandler) is not installed: the engine host cannot cross a
 * Lua function into Java (LuaValues rejects functions), so no Java callback
 * could ever receive the script function. The action/trigger registries are
 * plain data tables here instead of OpenMW's indexed usertypes.
 */
public final class InputBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.input";

    // SDL_keycode.h KMOD masks and SDL_gamecontroller.h axis count @ f4bec41 pin.
    public static final int KMOD_SHIFT = 0x0003;
    public static final int KMOD_CTRL = 0x0040 | 0x0080;
    public static final int KMOD_ALT = 0x0100 | 0x0200;
    public static final int KMOD_GUI = 0x0400 | 0x0800;
    public static final int CONTROLLER_AXIS_MAX = 6;

    /** Live-input operations. Every default is the empty result. */
    public interface Callbacks {
        // inputbindings.cpp:165-222 actions/triggers registries (data only).
        // Wiring: a Java InputAction/InputTrigger registry (none in jvm-mw yet).
        default List<Map<String, Object>> actions() { return List.of(); }
        default void registerAction(Map<String, Object> options) { }
        default Object booleanActionValue(String key) { return false; }
        default Object numberActionValue(String key) { return 0; }
        default Object rangeActionValue(String key) { return 0; }
        default List<Map<String, Object>> triggers() { return List.of(); }
        default void registerTrigger(Map<String, Object> options) { }
        default void activateTrigger(String key) { }

        // inputbindings.cpp:224-256 live device state.
        // Wiring: JvmMwApp libGDX input (keys, mouse, controller).
        default boolean isIdle() { return true; }
        default boolean isActionPressed(int action) { return false; }
        default int keyStateLength() { return 0; }
        default boolean isKeyDown(int scancode) { return false; }
        default int modifiers() { return 0; }
        default boolean isControllerButtonPressed(int button) { return false; }
        default boolean isMouseButtonPressed(int button) { return false; }
        default boolean isGamepadCursorActive() { return false; }
        default boolean controllerMenus() { return false; }
        default void setGamepadCursorActive(boolean active) { }
        default double mouseMoveX() { return 0; }
        default double mouseMoveY() { return 0; }
        default double controllerAxis(int axis) { return 0; }
        default double actionValue(int action) { return 0; }

        // inputbindings.cpp:259-262 control switches / key names (deprecated pair).
        // Wiring: JvmMwApp control switches; SDL scancode names.
        default boolean getControlSwitch(String key) { return false; }
        default void setControlSwitch(String key, boolean value) { }
        default String keyName(int scancode) { return ""; }
    }

    private final Callbacks callbacks;

    public InputBindings() {
        this(new Callbacks() { });
    }

    public InputBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // inputbindings.cpp:50-55 KeyEvent.symbol @ f4bec41.
    public static String keySymbol(int keysym) {
        return keysym > 0 && keysym <= 255 ? String.valueOf((char) keysym) : "";
    }

    /** KeyEvent snapshot map (inputbindings.cpp:48-66). */
    public static Map<String, Object> keyEventTable(int sym, int code, int mod) {
        Map<String, Object> table = new LinkedHashMap<>();
        table.put("symbol", keySymbol(sym));
        table.put("code", code);
        table.put("withShift", (mod & KMOD_SHIFT) != 0);
        table.put("withCtrl", (mod & KMOD_CTRL) != 0);
        table.put("withAlt", (mod & KMOD_ALT) != 0);
        table.put("withSuper", (mod & KMOD_GUI) != 0);
        return table;
    }

    /** TouchpadEvent snapshot map (inputbindings.cpp:68-80). */
    public static Map<String, Object> touchpadEventTable(int device, int finger,
                                                         double x, double y, double pressure) {
        Map<String, Object> table = new LinkedHashMap<>();
        table.put("device", device);
        table.put("finger", finger);
        table.put("position", List.of(x, y));
        table.put("pressure", pressure);
        return table;
    }

    // inputbindings.cpp:41-486 initInputPackage @ f4bec41.
    // ACTION values: mwinput/actions.hpp:10-69. Scancodes/buttons/axes: SDL pin headers.
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.table("ACTION_TYPE", table -> {
            // components/lua/inputactions.hpp:19-21 enum class Type order.
            table.number("Boolean", 0);
            table.number("Number", 1);
            table.number("Range", 2);
        });
        api.function("actions", args -> callbacks.actions());
        api.function("registerAction", args -> {
            callbacks.registerAction(ObjectBindings.mapValue(args, 1));
            return null;
        });
        api.function("getBooleanActionValue", args -> callbacks.booleanActionValue(args.string(1)));
        api.function("getNumberActionValue", args -> callbacks.numberActionValue(args.string(1)));
        api.function("getRangeActionValue", args -> callbacks.rangeActionValue(args.string(1)));
        api.function("triggers", args -> callbacks.triggers());
        api.function("registerTrigger", args -> {
            callbacks.registerTrigger(ObjectBindings.mapValue(args, 1));
            return null;
        });
        api.function("activateTrigger", args -> {
            callbacks.activateTrigger(args.string(1));
            return null;
        });
        api.function("isIdle", args -> callbacks.isIdle());
        api.function("isActionPressed", args -> callbacks.isActionPressed((int) args.number(1)));
        api.function("isKeyPressed", args -> {
            int code = (int) args.number(1);
            // inputbindings.cpp:226-233: out-of-range scancode is false.
            return code >= 0 && code < callbacks.keyStateLength() && callbacks.isKeyDown(code);
        });
        api.function("isShiftPressed", args -> (callbacks.modifiers() & KMOD_SHIFT) != 0);
        api.function("isCtrlPressed", args -> (callbacks.modifiers() & KMOD_CTRL) != 0);
        api.function("isAltPressed", args -> (callbacks.modifiers() & KMOD_ALT) != 0);
        api.function("isSuperPressed", args -> (callbacks.modifiers() & KMOD_GUI) != 0);
        api.function("isControllerButtonPressed", args -> callbacks.isControllerButtonPressed((int) args.number(1)));
        api.function("isMouseButtonPressed", args -> callbacks.isMouseButtonPressed((int) args.number(1)));
        api.function("_isGamepadCursorActive", args -> callbacks.isGamepadCursorActive());
        api.function("_isControllerMenusEnabled", args -> callbacks.controllerMenus());
        api.function("_setGamepadCursorActive", args -> {
            callbacks.setGamepadCursorActive(args.bool(1));
            return null;
        });
        api.function("getMouseMoveX", args -> callbacks.mouseMoveX());
        api.function("getMouseMoveY", args -> callbacks.mouseMoveY());
        api.function("getAxisValue", args -> {
            int axis = (int) args.number(1);
            // inputbindings.cpp:251-256: action axes map value*2-1 past the controller range.
            if (axis < CONTROLLER_AXIS_MAX) {
                return callbacks.controllerAxis(axis);
            }
            return callbacks.actionValue(axis - CONTROLLER_AXIS_MAX) * 2 - 1;
        });
        api.function("getControlSwitch", args -> callbacks.getControlSwitch(args.string(1)));
        api.function("setControlSwitch", args -> {
            callbacks.setControlSwitch(args.string(1), args.bool(2));
            return null;
        });
        api.function("getKeyName", args -> callbacks.keyName((int) args.number(1)));
        installConstants(api);
    }

    // inputbindings.cpp:264-482 ACTION/CONTROL_SWITCH/CONTROLLER_*/KEY @ f4bec41.
    private static void installConstants(LuaBindings api) {
        api.table("ACTION", table -> {
            table.number("GameMenu", 0);
            table.number("Screenshot", 2);
            table.number("Inventory", 3);
            table.number("Console", 4);
            table.number("MoveLeft", 5);
            table.number("MoveRight", 6);
            table.number("MoveForward", 7);
            table.number("MoveBackward", 8);
            table.number("Activate", 9);
            table.number("Use", 10);
            table.number("Jump", 11);
            table.number("AutoMove", 12);
            table.number("Rest", 13);
            table.number("Journal", 14);
            table.number("Run", 17);
            table.number("CycleSpellLeft", 18);
            table.number("CycleSpellRight", 19);
            table.number("CycleWeaponLeft", 20);
            table.number("CycleWeaponRight", 21);
            table.number("AlwaysRun", 23);
            table.number("Sneak", 24);
            table.number("QuickSave", 25);
            table.number("QuickLoad", 26);
            table.number("QuickMenu", 27);
            table.number("ToggleWeapon", 28);
            table.number("ToggleSpell", 29);
            table.number("TogglePOV", 30);
            for (int i = 1; i <= 10; i++) {
                table.number("QuickKey" + i, 30 + i);
            }
            table.number("QuickKeysMenu", 41);
            table.number("ToggleHUD", 42);
            table.number("ToggleDebug", 43);
            table.number("TogglePostProcessorHUD", 50);
            table.number("ZoomIn", 48);
            table.number("ZoomOut", 49);
        });
        api.table("CONTROL_SWITCH", table -> {
            table.string("Controls", "playercontrols");
            table.string("Fighting", "playerfighting");
            table.string("Jumping", "playerjumping");
            table.string("Looking", "playerlooking");
            table.string("Magic", "playermagic");
            table.string("ViewMode", "playerviewswitch");
            table.string("VanityMode", "vanitymode");
        });
        api.table("CONTROLLER_BUTTON", table -> {
            String[] names = {"A", "B", "X", "Y", "Back", "Guide", "Start", "LeftStick", "RightStick",
                    "LeftShoulder", "RightShoulder", "DPadUp", "DPadDown", "DPadLeft", "DPadRight",
                    "Misc1", "Paddle1", "Paddle2", "Paddle3", "Paddle4", "Touchpad", "Max"};
            for (int i = 0; i < names.length; i++) {
                table.number(names[i], i);
            }
        });
        api.table("CONTROLLER_AXIS", table -> {
            String[] names = {"LeftX", "LeftY", "RightX", "RightY", "TriggerLeft", "TriggerRight"};
            for (int i = 0; i < names.length; i++) {
                table.number(names[i], i);
            }
            // inputbindings.cpp:366-369: SDL_CONTROLLER_AXIS_MAX (6) + MWInput action id.
            table.number("LookUpDown", CONTROLLER_AXIS_MAX + 44);
            table.number("LookLeftRight", CONTROLLER_AXIS_MAX + 45);
            table.number("MoveForwardBackward", CONTROLLER_AXIS_MAX + 46);
            table.number("MoveLeftRight", CONTROLLER_AXIS_MAX + 47);
        });
        api.table("KEY", table -> installKeys(table));
    }

    // inputbindings.cpp:372-482 KEY table @ f4bec41 (SDL scancode values).
    private static void installKeys(LuaBindings table) {
        table.number("_0", 39);
        for (int i = 1; i <= 9; i++) {
            table.number("_" + i, 29 + i);
        }
        table.number("NP_0", 98);
        for (int i = 1; i <= 9; i++) {
            table.number("NP_" + i, 88 + i);
        }
        table.number("NP_Divide", 84);
        table.number("NP_Enter", 88);
        table.number("NP_Minus", 86);
        table.number("NP_Multiply", 85);
        table.number("NP_Delete", 99);
        table.number("NP_Plus", 87);
        for (int i = 1; i <= 12; i++) {
            table.number("F" + i, 57 + i);
        }
        for (char c = 'A'; c <= 'Z'; c++) {
            table.number(String.valueOf(c), c - 'A' + 4);
        }
        table.number("LeftArrow", 80);
        table.number("RightArrow", 79);
        table.number("UpArrow", 82);
        table.number("DownArrow", 81);
        table.number("LeftAlt", 226);
        table.number("LeftCtrl", 224);
        table.number("LeftBracket", 47);
        table.number("LeftSuper", 227);
        table.number("LeftShift", 225);
        table.number("RightAlt", 230);
        table.number("RightCtrl", 228);
        table.number("RightBracket", 48);
        table.number("RightShift", 229);
        table.number("Apostrophe", 52);
        table.number("BackSlash", 49);
        table.number("Backspace", 42);
        table.number("CapsLock", 57);
        table.number("Comma", 54);
        table.number("Delete", 40);
        table.number("End", 77);
        table.number("Enter", 40);
        table.number("Equals", 46);
        table.number("Escape", 41);
        table.number("Home", 74);
        table.number("Insert", 73);
        table.number("Minus", 45);
        table.number("NumLock", 83);
        table.number("PageDown", 78);
        table.number("PageUp", 75);
        table.number("Period", 55);
        table.number("Pause", 72);
        table.number("PrintScreen", 70);
        table.number("ScrollLock", 71);
        table.number("Semicolon", 51);
        table.number("Slash", 56);
        table.number("Space", 44);
        table.number("Tab", 43);
    }
}

