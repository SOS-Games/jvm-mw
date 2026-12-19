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
 * Cell opcodes (apps/openmw/mwscript/cellextensions.cpp:30-259 @ f4bec41) and their
 * compiler keywords (components/compiler/extensions0.cpp:79-96 @ f4bec41). Opcode ids are
 * components/compiler/opcodes.hpp:75-87 @ f4bec41.
 *
 * <p>World, scene, state-manager and window-manager services with no Java source yet sit
 * behind {@link Callbacks} (default no-op/zero/""); wiring replaces that one install call.
 * Positions travel as float[6] (pos xyz then rot xyz); COC/COE ref ids travel as strings
 * ("" = not found).
 */
public final class CellExtensions {

    // OpenMW components/compiler/opcodes.hpp:77-86 @ f4bec41
    public static final int OPCODE_CELL_CHANGED = 0x2000000;
    public static final int OPCODE_TEST_CELLS = 0x200030e;
    public static final int OPCODE_TEST_INTERIOR_CELLS = 0x200030f;
    public static final int OPCODE_COC = 0x2000026;
    public static final int OPCODE_COE = 0x2000226;
    public static final int OPCODE_GET_INTERIOR = 0x2000131;
    public static final int OPCODE_GET_PC_CELL = 0x2000136;
    public static final int OPCODE_GET_WATER_LEVEL = 0x2000141;
    public static final int OPCODE_SET_WATER_LEVEL = 0x2000142;
    public static final int OPCODE_MOD_WATER_LEVEL = 0x2000143;

    // OpenMW components/misc/constants.hpp CellSizeInUnits @ f4bec41 (default worldspace)
    public static final int CELL_SIZE_IN_UNITS = 8192;

    /** World/scene/state/window services (no Java source yet). */
    public interface Callbacks {
        // cellextensions.cpp:35: WorldScene::hasCellChanged
        default boolean hasCellChanged() {
            return false;
        }

        // cellextensions.cpp:44,67: StateManager::getState() == State_NoGame
        default boolean isNoGameState() {
            return false;
        }

        // cellextensions.cpp:51-58,74-81: WindowManager console toggles around the cell tests
        default boolean isConsoleMode() {
            return false;
        }

        default void toggleConsole() {
        }

        // cellextensions.cpp:55,78: WorldScene::testExteriorCells / testInteriorCells
        default void testExteriorCells() {
        }

        default void testInteriorCells() {
        }

        // cellextensions.cpp:97,104: World::findExteriorPosition / findInteriorPosition.
        // Returns the ref id ("" when not found) and fills positionOut (pos xyz, rot xyz).
        default String findExteriorPosition(String cell, float[] positionOut) {
            return "";
        }

        default String findInteriorPosition(String cell, float[] positionOut) {
            return "";
        }

        // cellextensions.cpp:99,106,136: ActionTeleport(refId, pos, false) on the player, then
        // cellextensions.cpp:101,138: World::adjustPosition(playerPtr, false) (re-fetched player).
        default void teleport(String refId, float[] position) {
        }

        default void adjustPosition() {
        }

        // cellextensions.cpp:147,167,186,209,232: MWMechanics::getPlayer().isInCell()
        default boolean isPlayerInCell() {
            return false;
        }

        // cellextensions.cpp:153,192,216,239: player cellStore exterior test
        default boolean isPlayerCellExterior() {
            return false;
        }

        // cellextensions.cpp:174: World::getCellName(playerCell)
        default String getPlayerCellName() {
            return "";
        }

        // cellextensions.cpp:194,195: cellStore hasWater / getWaterLevel
        default boolean playerCellHasWater() {
            return false;
        }

        default float getPlayerCellWaterLevel() {
            return 0f;
        }

        // cellextensions.cpp:219-220,242-243: cellStore::setWaterLevel, World::setWaterHeight
        default void setPlayerCellWaterLevel(float level) {
        }

        default void setWaterHeight(float level) {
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

    private CellExtensions() {
    }

    // OpenMW components/esm/util.cpp indexToPosition (centre=true branch) + util.hpp getCellSize
    // @ f4bec41: default-worldspace cell size is CellSizeInUnits; centre adds cellSize / 2 (int div).
    public static float[] indexToPosition(int cellX, int cellY) {
        float x = (float) (CELL_SIZE_IN_UNITS * cellX);
        float y = (float) (CELL_SIZE_IN_UNITS * cellY);
        x += CELL_SIZE_IN_UNITS / 2;
        y += CELL_SIZE_IN_UNITS / 2;
        return new float[] {x, y};
    }

    // OpenMW components/misc/strings/algorithm.hpp ciCompareLen @ f4bec41: compares lowercased
    // chars pairwise until either side ends or len reaches 0; returns the first differing
    // (left - right) in CiCharLess char terms, else 0. Only the == 0 test is used by OpGetPCCell.
    public static int ciCompareLen(String x, String y, int len) {
        int xi = 0;
        int yi = 0;
        int remaining = len;
        while (xi < x.length() && yi < y.length() && remaining > 0) {
            char left = x.charAt(xi);
            char right = y.charAt(yi);
            if (left == right) {
                xi++;
                yi++;
                remaining--;
                continue;
            }
            return ciChar(left) - ciChar(right);
        }
        return 0;
    }

    private static char ciChar(char c) {
        return (char) (c >= 'A' && c <= 'Z' ? c + ('a' - 'A') : c);
    }

    // OpenMW apps/openmw/mwscript/cellextensions.cpp:30-37 @ f4bec41
    public static final class OpCellChanged implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpCellChanged(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.hasCellChanged() ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/cellextensions.cpp:39-60 @ f4bec41
    public static final class OpTestCells implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpTestCells(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            if (!callbacks.isNoGameState()) {
                runtime.getContext().report(
                    "Use TestCells from the main menu, when there is no active game session.");
                return;
            }
            boolean wasConsole = callbacks.isConsoleMode();
            if (wasConsole) {
                callbacks.toggleConsole();
            }
            callbacks.testExteriorCells();
            if (wasConsole) {
                callbacks.toggleConsole();
            }
        }
    }

    // OpenMW apps/openmw/mwscript/cellextensions.cpp:62-83 @ f4bec41
    public static final class OpTestInteriorCells implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpTestInteriorCells(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            if (!callbacks.isNoGameState()) {
                runtime.getContext().report(
                    "Use TestInteriorCells from the main menu, when there is no active game session.");
                return;
            }
            boolean wasConsole = callbacks.isConsoleMode();
            if (wasConsole) {
                callbacks.toggleConsole();
            }
            callbacks.testInteriorCells();
            if (wasConsole) {
                callbacks.toggleConsole();
            }
        }
    }

    // OpenMW apps/openmw/mwscript/cellextensions.cpp:85-111 @ f4bec41
    public static final class OpCOC implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpCOC(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String cell = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float[] position = new float[6];
            String refId = callbacks.findExteriorPosition(cell, position);
            if (!refId.isEmpty()) {
                callbacks.teleport(refId, position);
                callbacks.adjustPosition();
                return;
            }
            String interiorRefId = callbacks.findInteriorPosition(cell, position);
            if (!interiorRefId.isEmpty()) {
                callbacks.teleport(interiorRefId, position);
                return;
            }
            throw new RuntimeException("Cell " + cell + " is not found");
        }
    }

    // OpenMW apps/openmw/mwscript/cellextensions.cpp:113-140 @ f4bec41
    public static final class OpCOE implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpCOE(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int x = runtime.get(0).intValue;
            runtime.pop();
            int y = runtime.get(0).intValue;
            runtime.pop();
            float[] position = new float[6];
            float[] posFromIndex = indexToPosition(x, y);
            position[0] = posFromIndex[0];
            position[1] = posFromIndex[1];
            position[2] = 0;
            position[3] = 0;
            position[4] = 0;
            position[5] = 0;
            // RefId::esm3ExteriorCell(x, y) travels as its exterior-cell ref id string.
            callbacks.teleport(exteriorCellRefId(x, y), position);
            callbacks.adjustPosition();
        }
    }

    // ESM::RefId::esm3ExteriorCell(x, y) string form: the Esm3ExteriorCell: prefix with
    // decimal x:y (components/esm/serializerefid.hpp:17, refid.cpp @ f4bec41).
    private static String exteriorCellRefId(int x, int y) {
        return "Esm3ExteriorCell:" + x + ":" + y;
    }

    // OpenMW apps/openmw/mwscript/cellextensions.cpp:142-157 @ f4bec41
    public static final class OpGetInterior implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetInterior(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            if (!callbacks.isPlayerInCell()) {
                runtime.push(0);
                return;
            }
            boolean interior = !callbacks.isPlayerCellExterior();
            runtime.push(interior ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/cellextensions.cpp:159-179 @ f4bec41
    public static final class OpGetPCCell implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetPCCell(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String name = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (!callbacks.isPlayerInCell()) {
                runtime.push(0);
                return;
            }
            String current = callbacks.getPlayerCellName();
            boolean match = ciCompareLen(name, current, name.length()) == 0;
            runtime.push(match ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/cellextensions.cpp:181-199 @ f4bec41
    public static final class OpGetWaterLevel implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetWaterLevel(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            if (!callbacks.isPlayerInCell()) {
                runtime.push(0f);
                return;
            }
            if (callbacks.isPlayerCellExterior()) {
                runtime.push(0f); // vanilla oddity, return 0 even though water is actually at -1
            } else if (callbacks.playerCellHasWater()) {
                runtime.push(callbacks.getPlayerCellWaterLevel());
            } else {
                runtime.push(-Float.MAX_VALUE);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/cellextensions.cpp:201-222 @ f4bec41
    public static final class OpSetWaterLevel implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpSetWaterLevel(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            float level = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isPlayerInCell()) {
                return;
            }
            if (callbacks.isPlayerCellExterior()) {
                throw new RuntimeException("Can't set water level in exterior cell");
            }
            callbacks.setPlayerCellWaterLevel(level);
            callbacks.setWaterHeight(callbacks.getPlayerCellWaterLevel());
        }
    }

    // OpenMW apps/openmw/mwscript/cellextensions.cpp:224-245 @ f4bec41
    public static final class OpModWaterLevel implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpModWaterLevel(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            float level = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isPlayerInCell()) {
                return;
            }
            if (callbacks.isPlayerCellExterior()) {
                throw new RuntimeException("Can't set water level in exterior cell");
            }
            callbacks.setPlayerCellWaterLevel(callbacks.getPlayerCellWaterLevel() + level);
            callbacks.setWaterHeight(callbacks.getPlayerCellWaterLevel());
        }
    }

    // OpenMW apps/openmw/mwscript/cellextensions.cpp:247-259 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        put5(segment5, OPCODE_CELL_CHANGED, new OpCellChanged(callbacks));
        put5(segment5, OPCODE_TEST_CELLS, new OpTestCells(callbacks));
        put5(segment5, OPCODE_TEST_INTERIOR_CELLS, new OpTestInteriorCells(callbacks));
        put5(segment5, OPCODE_COC, new OpCOC(callbacks));
        put5(segment5, OPCODE_COE, new OpCOE(callbacks));
        put5(segment5, OPCODE_GET_INTERIOR, new OpGetInterior(callbacks));
        put5(segment5, OPCODE_GET_PC_CELL, new OpGetPCCell(callbacks));
        put5(segment5, OPCODE_GET_WATER_LEVEL, new OpGetWaterLevel(callbacks));
        put5(segment5, OPCODE_SET_WATER_LEVEL, new OpSetWaterLevel(callbacks));
        put5(segment5, OPCODE_MOD_WATER_LEVEL, new OpModWaterLevel(callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:79-96 @ f4bec41
    public static List<Keyword> keywords() {
        List<Keyword> keywords = new ArrayList<>();
        keywords.add(new Keyword("cellchanged", true, 'l', "", OPCODE_CELL_CHANGED, -1));
        keywords.add(new Keyword("testcells", false, '\0', "", OPCODE_TEST_CELLS, -1));
        keywords.add(new Keyword("testinteriorcells", false, '\0', "", OPCODE_TEST_INTERIOR_CELLS, -1));
        keywords.add(new Keyword("coc", false, '\0', "S", OPCODE_COC, -1));
        keywords.add(new Keyword("centeroncell", false, '\0', "S", OPCODE_COC, -1));
        keywords.add(new Keyword("coe", false, '\0', "ll", OPCODE_COE, -1));
        keywords.add(new Keyword("centeronexterior", false, '\0', "ll", OPCODE_COE, -1));
        keywords.add(new Keyword("setwaterlevel", false, '\0', "f", OPCODE_SET_WATER_LEVEL, -1));
        keywords.add(new Keyword("modwaterlevel", false, '\0', "f", OPCODE_MOD_WATER_LEVEL, -1));
        keywords.add(new Keyword("getinterior", true, 'l', "", OPCODE_GET_INTERIOR, -1));
        keywords.add(new Keyword("getpccell", true, 'l', "c", OPCODE_GET_PC_CELL, -1));
        keywords.add(new Keyword("getwaterlevel", true, 'f', "", OPCODE_GET_WATER_LEVEL, -1));
        return keywords;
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
