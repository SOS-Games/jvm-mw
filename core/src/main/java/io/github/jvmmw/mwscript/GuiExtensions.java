/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Gui opcodes (apps/openmw/mwscript/guiextensions.cpp:24-242 @ f4bec41) and their
 * compiler keywords (components/compiler/extensions0.cpp:183-217 @ f4bec41). Opcode ids are
 * components/compiler/opcodes.hpp:187-209 @ f4bec41.
 *
 * <p>Window-manager, mechanics-manager and ESMStore services with no Java source yet sit
 * behind {@link Callbacks} (default no-op/false/""); wiring replaces that one install call.
 * MWGui::GuiMode/GuiWindow values travel as their enum-name strings ("GM_Rest", "GW_Magic",
 * ...); "" from {@link Callbacks#searchPtr} is the empty Ptr.
 */
public final class GuiExtensions {

    // OpenMW components/compiler/opcodes.hpp:189-208 @ f4bec41
    public static final int OPCODE_ENABLE_BIRTH_MENU = 0x200000e;
    public static final int OPCODE_ENABLE_CLASS_MENU = 0x200000f;
    public static final int OPCODE_ENABLE_NAME_MENU = 0x2000010;
    public static final int OPCODE_ENABLE_RACE_MENU = 0x2000011;
    public static final int OPCODE_ENABLE_STATS_REVIEW_MENU = 0x2000012;
    public static final int OPCODE_ENABLE_INVENTORY_MENU = 0x2000013;
    public static final int OPCODE_ENABLE_MAGIC_MENU = 0x2000014;
    public static final int OPCODE_ENABLE_MAP_MENU = 0x2000015;
    public static final int OPCODE_ENABLE_STATS_MENU = 0x2000016;
    public static final int OPCODE_ENABLE_REST = 0x2000017;
    public static final int OPCODE_ENABLE_LEVELUP_MENU = 0x2000300;
    public static final int OPCODE_SHOW_REST_MENU = 0x2000018;
    public static final int OPCODE_SHOW_REST_MENU_EXPLICIT = 0x2000234;
    public static final int OPCODE_GET_BUTTON_PRESSED = 0x2000137;
    public static final int OPCODE_TOGGLE_FOG_OF_WAR = 0x2000145;
    public static final int OPCODE_TOGGLE_FULL_HELP = 0x2000151;
    public static final int OPCODE_SHOW_MAP = 0x20001a0;
    public static final int OPCODE_FILL_MAP = 0x20001a1;
    public static final int OPCODE_MENU_TEST = 0x2002c;
    public static final int OPCODE_TOGGLE_MENUS = 0x200024b;

    /** WindowManager/mechanics/ESMStore services (no Java source yet). */
    public interface Callbacks {
        // guiextensions.cpp:36: WindowManager::allow(GuiWindow)
        default void allowWindow(String window) {
        }

        // guiextensions.cpp:45: WindowManager::enableRest
        default void enableRest() {
        }

        // guiextensions.cpp:55: R()(runtime, false) explicit lookup (searchPtr); "" = empty
        default String searchPtr(String id) {
            return "";
        }

        // guiextensions.cpp:58: MechanicsManager::sleepInBed(getPlayer(), bed)
        default boolean sleepInBed(String bedId) {
            return false;
        }

        // guiextensions.cpp:59: WindowManager::pushGuiMode(GM_Rest, bed)
        default void pushRestMenu(String bedId) {
        }

        // guiextensions.cpp:75: WindowManager::pushGuiMode(mode)
        default void pushGuiMode(String mode) {
        }

        // guiextensions.cpp:84: WindowManager::readPressedButton
        default int readPressedButton() {
            return 0;
        }

        // guiextensions.cpp:93,104: WindowManager::toggleFogOfWar / toggleFullHelp (new state)
        default boolean toggleFogOfWar() {
            return false;
        }

        default boolean toggleFullHelp() {
            return false;
        }

        // guiextensions.cpp:126-134,144-151: ESMStore exterior cells walked by ShowMap/FillMap,
        // WindowManager::addVisitedLocation(name, gridX, gridY) per ciStartsWith match.
        default List<ExteriorCell> exteriorCells() {
            return List.of();
        }

        default void addVisitedLocation(String name, int gridX, int gridY) {
        }

        // guiextensions.cpp:174-190: WindowManager::containsMode / removeGuiMode / pinWindow
        default boolean containsMode(String mode) {
            return false;
        }

        default void removeGuiMode(String mode) {
        }

        default void pinWindow(String window) {
        }

        // guiextensions.cpp:200-208: WindowManager::setHudVisibility / isHudVisible /
        // getMode (GM_None) / popGuiMode
        default boolean setHudVisibility(boolean visible) {
            return false;
        }

        default boolean isHudVisible() {
            return false;
        }

        default String getGuiMode() {
            return "GM_None";
        }

        default void popGuiMode() {
        }
    }

    /** One exterior ESM::Cell row for ShowMap/FillMap (guiextensions.cpp:130-134 @ f4bec41). */
    public static final class ExteriorCell {
        public final String name;
        public final int gridX;
        public final int gridY;

        public ExteriorCell(String name, int gridX, int gridY) {
            this.name = name;
            this.gridX = gridX;
            this.gridY = gridY;
        }
    }

    /** One compiler keyword row (components/compiler/extensions.hpp:42-57 @ f4bec41). */
    public static final class Keyword {
        public final String name;
        public final boolean function;
        public final char returnType;
        public final String args;
        public final int code;
        public final int codeExplicit;

        public Keyword(String name, boolean function, char returnType, String args, int code, int codeExplicit) {
            this.name = name;
            this.function = function;
            this.returnType = returnType;
            this.args = args;
            this.code = code;
            this.codeExplicit = codeExplicit;
        }
    }

    private GuiExtensions() {
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:24-38 @ f4bec41
    public static final class OpEnableWindow implements MwOpcode.Opcode0 {
        private final String window;
        private final Callbacks callbacks;

        public OpEnableWindow(String window, Callbacks callbacks) {
            this.window = window;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.allowWindow(window);
        }
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:40-47 @ f4bec41
    public static final class OpEnableRest implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpEnableRest(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.enableRest();
        }
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:49-61 @ f4bec41
    public static final class OpShowRestMenu implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpShowRestMenu(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String bed = optionalTarget(runtime, explicit, callbacks);
            if (bed.isEmpty() || !callbacks.sleepInBed(bed)) {
                callbacks.pushRestMenu(bed);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:63-77 @ f4bec41
    public static final class OpShowDialogue implements MwOpcode.Opcode0 {
        private final String dialogue;
        private final Callbacks callbacks;

        public OpShowDialogue(String dialogue, Callbacks callbacks) {
            this.dialogue = dialogue;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.pushGuiMode(dialogue);
        }
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:79-86 @ f4bec41
    public static final class OpGetButtonPressed implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetButtonPressed(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.readPressedButton());
        }
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:88-97 @ f4bec41
    public static final class OpToggleFogOfWar implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleFogOfWar(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.getContext().report(callbacks.toggleFogOfWar() ? "Fog of war -> On" : "Fog of war -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:99-108 @ f4bec41
    public static final class OpToggleFullHelp implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleFullHelp(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.getContext().report(callbacks.toggleFullHelp() ? "Full help -> On" : "Full help -> Off");
        }
    }

    // OpenMW components/misc/strings/algorithm.hpp ciStartsWith/ciEqual @ f4bec41:
    // case-insensitive equality of the value's prefix of prefix length.
    public static boolean ciStartsWith(String value, String prefix) {
        if (value.length() < prefix.length()) {
            return false;
        }
        for (int i = 0; i < prefix.length(); i++) {
            if (ciChar(value.charAt(i)) != ciChar(prefix.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static char ciChar(char c) {
        return (char) (c >= 'A' && c <= 'Z' ? c + ('a' - 'A') : c);
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:110-137 @ f4bec41
    public static final class OpShowMap implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpShowMap(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String cell = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            // In Morrowind, using an empty string either errors out (e.g. console) or kills the game
            // so it should be reasonable to interrupt the script
            if (cell.isEmpty()) {
                throw new RuntimeException("ShowMap substring must not be empty");
            }
            for (ExteriorCell exterior : callbacks.exteriorCells()) {
                if (ciStartsWith(exterior.name, cell)) {
                    callbacks.addVisitedLocation(exterior.name, exterior.gridX, exterior.gridY);
                }
            }
        }
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:139-154 @ f4bec41
    public static final class OpFillMap implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpFillMap(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            for (ExteriorCell exterior : callbacks.exteriorCells()) {
                if (!exterior.name.isEmpty()) {
                    callbacks.addVisitedLocation(exterior.name, exterior.gridX, exterior.gridY);
                }
            }
        }
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:156-193 @ f4bec41
    public static final class OpMenuTest implements MwOpcode.Opcode1 {
        private final Callbacks callbacks;

        public OpMenuTest(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            int arg = 0;
            if (arg0 > 0) {
                arg = runtime.get(0).intValue;
                runtime.pop();
            }
            if (arg == 0) {
                String[] modes = {"GM_Inventory", "GM_Container"};
                for (int i = 0; i < 2; i++) {
                    if (callbacks.containsMode(modes[i])) {
                        callbacks.removeGuiMode(modes[i]);
                    }
                }
            } else {
                String gw = "GW_None";
                if (arg == 3) {
                    gw = "GW_Stats";
                }
                if (arg == 4) {
                    gw = "GW_Inventory";
                }
                if (arg == 5) {
                    gw = "GW_Magic";
                }
                if (arg == 6) {
                    gw = "GW_Map";
                }
                callbacks.pinWindow(gw);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:195-211 @ f4bec41
    public static final class OpToggleMenus implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleMenus(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean state = callbacks.setHudVisibility(!callbacks.isHudVisible());
            runtime.getContext().report(state ? "GUI -> On" : "GUI -> Off");
            if (!state) {
                while (!"GM_None".equals(callbacks.getGuiMode())) {
                    // don't use isGuiMode, or we get an infinite loop for modal message boxes!
                    callbacks.popGuiMode();
                }
            }
        }
    }

    // OpenMW apps/openmw/mwscript/guiextensions.cpp:213-242 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        put5(segment5, OPCODE_ENABLE_BIRTH_MENU, new OpShowDialogue("GM_Birth", callbacks));
        put5(segment5, OPCODE_ENABLE_CLASS_MENU, new OpShowDialogue("GM_Class", callbacks));
        put5(segment5, OPCODE_ENABLE_NAME_MENU, new OpShowDialogue("GM_Name", callbacks));
        put5(segment5, OPCODE_ENABLE_RACE_MENU, new OpShowDialogue("GM_Race", callbacks));
        put5(segment5, OPCODE_ENABLE_STATS_REVIEW_MENU, new OpShowDialogue("GM_Review", callbacks));
        put5(segment5, OPCODE_ENABLE_LEVELUP_MENU, new OpShowDialogue("GM_Levelup", callbacks));

        put5(segment5, OPCODE_ENABLE_INVENTORY_MENU, new OpEnableWindow("GW_Inventory", callbacks));
        put5(segment5, OPCODE_ENABLE_MAGIC_MENU, new OpEnableWindow("GW_Magic", callbacks));
        put5(segment5, OPCODE_ENABLE_MAP_MENU, new OpEnableWindow("GW_Map", callbacks));
        put5(segment5, OPCODE_ENABLE_STATS_MENU, new OpEnableWindow("GW_Stats", callbacks));

        put5(segment5, OPCODE_ENABLE_REST, new OpEnableRest(callbacks));

        put5(segment5, OPCODE_SHOW_REST_MENU, new OpShowRestMenu(false, callbacks));
        put5(segment5, OPCODE_SHOW_REST_MENU_EXPLICIT, new OpShowRestMenu(true, callbacks));

        put5(segment5, OPCODE_GET_BUTTON_PRESSED, new OpGetButtonPressed(callbacks));

        put5(segment5, OPCODE_TOGGLE_FOG_OF_WAR, new OpToggleFogOfWar(callbacks));

        put5(segment5, OPCODE_TOGGLE_FULL_HELP, new OpToggleFullHelp(callbacks));

        put5(segment5, OPCODE_SHOW_MAP, new OpShowMap(callbacks));
        put5(segment5, OPCODE_FILL_MAP, new OpFillMap(callbacks));
        put3(segment3, OPCODE_MENU_TEST, new OpMenuTest(callbacks));
        put5(segment5, OPCODE_TOGGLE_MENUS, new OpToggleMenus(callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:183-217 @ f4bec41
    public static List<Keyword> keywords() {
        List<Keyword> keywords = new ArrayList<>();
        keywords.add(new Keyword("enablebirthmenu", false, '\0', "", OPCODE_ENABLE_BIRTH_MENU, -1));
        keywords.add(new Keyword("enableclassmenu", false, '\0', "", OPCODE_ENABLE_CLASS_MENU, -1));
        keywords.add(new Keyword("enablenamemenu", false, '\0', "", OPCODE_ENABLE_NAME_MENU, -1));
        keywords.add(new Keyword("enableracemenu", false, '\0', "", OPCODE_ENABLE_RACE_MENU, -1));
        keywords.add(new Keyword("enablestatreviewmenu", false, '\0', "", OPCODE_ENABLE_STATS_REVIEW_MENU, -1));

        keywords.add(new Keyword("enableinventorymenu", false, '\0', "", OPCODE_ENABLE_INVENTORY_MENU, -1));
        keywords.add(new Keyword("enablemagicmenu", false, '\0', "", OPCODE_ENABLE_MAGIC_MENU, -1));
        keywords.add(new Keyword("enablemapmenu", false, '\0', "", OPCODE_ENABLE_MAP_MENU, -1));
        keywords.add(new Keyword("enablestatsmenu", false, '\0', "", OPCODE_ENABLE_STATS_MENU, -1));

        keywords.add(new Keyword("enablerest", false, '\0', "", OPCODE_ENABLE_REST, -1));
        keywords.add(new Keyword("enablelevelupmenu", false, '\0', "", OPCODE_ENABLE_LEVELUP_MENU, -1));

        keywords.add(new Keyword("showrestmenu", false, '\0', "", OPCODE_SHOW_REST_MENU, OPCODE_SHOW_REST_MENU_EXPLICIT));

        keywords.add(new Keyword("getbuttonpressed", true, 'l', "", OPCODE_GET_BUTTON_PRESSED, -1));

        keywords.add(new Keyword("togglefogofwar", false, '\0', "", OPCODE_TOGGLE_FOG_OF_WAR, -1));
        keywords.add(new Keyword("tfow", false, '\0', "", OPCODE_TOGGLE_FOG_OF_WAR, -1));

        keywords.add(new Keyword("togglefullhelp", false, '\0', "", OPCODE_TOGGLE_FULL_HELP, -1));
        keywords.add(new Keyword("tfh", false, '\0', "", OPCODE_TOGGLE_FULL_HELP, -1));

        keywords.add(new Keyword("showmap", false, '\0', "Sxxxx", OPCODE_SHOW_MAP, -1));
        keywords.add(new Keyword("fillmap", false, '\0', "", OPCODE_FILL_MAP, -1));
        keywords.add(new Keyword("menutest", false, '\0', "/l", OPCODE_MENU_TEST, -1));
        keywords.add(new Keyword("togglemenus", false, '\0', "", OPCODE_TOGGLE_MENUS, -1));
        keywords.add(new Keyword("tm", false, '\0', "", OPCODE_TOGGLE_MENUS, -1));
        return keywords;
    }

    // R()(runtime, false) form (ref.cpp:10-25 @ f4bec41): explicit goes through searchPtr
    // ("" = empty); implicit is the context reference ("" when InterpreterContextImpl has none).
    private static String optionalTarget(MwRuntime runtime, boolean explicit, Callbacks callbacks) {
        if (explicit) {
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String found = callbacks.searchPtr(id);
            return found == null ? "" : found;
        }
        if (runtime.getContext() instanceof InterpreterContextImpl impl) {
            return impl.getReference(false) == null ? "" : runtime.getContext().getTarget();
        }
        return runtime.getContext().getTarget();
    }

    private static void put5(Map<Integer, MwOpcode.Opcode0> segment, int code, MwOpcode.Opcode0 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 5:" + code);
        }
        segment.put(code, opcode);
    }

    private static void put3(Map<Integer, MwOpcode.Opcode1> segment, int code, MwOpcode.Opcode1 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 3:" + code);
        }
        segment.put(code, opcode);
    }
}
