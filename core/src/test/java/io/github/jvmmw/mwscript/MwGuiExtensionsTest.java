package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Gui keywords/ids from extensions0.cpp:183-217 and opcodes.hpp:187-209 @ f4bec41. */
class MwGuiExtensionsTest {

    private static final class FakeGui implements GuiExtensions.Callbacks {
        boolean sleepResult;
        String pushedRest;
        boolean restPushed;
        String foundBed = "";
        final List<String> visited = new ArrayList<>();
        boolean containsInventory;
        String removedMode;
        String pinned;
        boolean hudVisible = true;
        String mode = "GM_None";
        int pops;

        @Override public String searchPtr(String id) { return foundBed; }
        @Override public boolean sleepInBed(String bedId) { return sleepResult; }
        @Override public void pushRestMenu(String bedId) {
            restPushed = true;
            pushedRest = bedId;
        }

        @Override public List<GuiExtensions.ExteriorCell> exteriorCells() {
            return List.of(
                new GuiExtensions.ExteriorCell("Vivec", 1, 2),
                new GuiExtensions.ExteriorCell("Vivec, Fred's House", 1, 2),
                new GuiExtensions.ExteriorCell("", 0, 0),
                new GuiExtensions.ExteriorCell("Balmora", -3, 4));
        }

        @Override public void addVisitedLocation(String name, int gridX, int gridY) {
            visited.add(name + "@" + gridX + "," + gridY);
        }

        @Override public boolean containsMode(String mode) {
            return "GM_Inventory".equals(mode) && containsInventory;
        }

        @Override public void removeGuiMode(String mode) { removedMode = mode; }
        @Override public void pinWindow(String window) { pinned = window; }
        @Override public boolean isHudVisible() { return hudVisible; }
        @Override public boolean setHudVisibility(boolean visible) {
            hudVisible = visible;
            return visible;
        }

        @Override public String getGuiMode() { return mode; }
        @Override public void popGuiMode() { pops++; }
    }

    private static GuiExtensions.Keyword keyword(String name) {
        for (GuiExtensions.Keyword keyword : GuiExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    @Test
    void keywordTablesMatchOpenMW() {
        assertEquals(0x200000e, keyword("enablebirthmenu").code);
        assertEquals(0x2000300, keyword("enablelevelupmenu").code);
        assertEquals("Sxxxx", keyword("showmap").args);
        assertEquals("/l", keyword("menutest").args);
        assertEquals(keyword("togglemenus").code, keyword("tm").code);
        assertEquals(keyword("togglefogofwar").code, keyword("tfow").code);
        assertEquals(keyword("togglefullhelp").code, keyword("tfh").code);
        assertEquals(22, GuiExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        // guiextensions.cpp:213-242: 19 segment5 installs + MenuTest on segment3.
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        GuiExtensions.installOpcodes(segment5, segment3);
        assertEquals(19, segment5.size());
        assertEquals(1, segment3.size());
    }

    @Test
    void showMapRejectsEmptyAndMatchesCaseInsensitivePrefix() {
        // guiextensions.cpp:120-134: empty substring throws; ciStartsWith over exterior cells.
        FakeGui fake = new FakeGui();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "", "vivec");
        runtime.push(0);
        assertThrows(RuntimeException.class, () -> new GuiExtensions.OpShowMap(fake).execute(runtime));

        runtime.push(1);
        new GuiExtensions.OpShowMap(fake).execute(runtime);
        assertEquals(List.of("Vivec@1,2", "Vivec, Fred's House@1,2"), fake.visited);
    }

    @Test
    void fillMapSkipsUnnamedCells() {
        // guiextensions.cpp:149: only non-empty names are added (3 of the 4 fake cells).
        FakeGui fake = new FakeGui();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        new GuiExtensions.OpFillMap(fake).execute(runtime);
        assertEquals(3, fake.visited.size());
    }

    @Test
    void showRestMenuPushesOnlyWhenSleepFailsOrBedEmpty() {
        // guiextensions.cpp:57-59: empty bed short-circuits sleepInBed; success pushes nothing.
        FakeGui fake = new FakeGui();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "bed1");
        runtime.push(0);
        new GuiExtensions.OpShowRestMenu(true, fake).execute(runtime);
        assertTrue(fake.restPushed);
        assertEquals("", fake.pushedRest);

        fake.foundBed = "bed1";
        fake.restPushed = false;
        fake.sleepResult = true;
        runtime.push(0);
        new GuiExtensions.OpShowRestMenu(true, fake).execute(runtime);
        assertTrue(!fake.restPushed);
    }

    @Test
    void menuTestPinsWindowOrRemovesModes() {
        // guiextensions.cpp:168-191: arg 4 -> GW_Inventory; arg 0 removes Inventory/Container.
        FakeGui fake = new FakeGui();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        runtime.push(4);
        new GuiExtensions.OpMenuTest(fake).execute(runtime, 1);
        assertEquals("GW_Inventory", fake.pinned);

        fake.containsInventory = true;
        new GuiExtensions.OpMenuTest(fake).execute(runtime, 0);
        assertEquals("GM_Inventory", fake.removedMode);
    }
}
