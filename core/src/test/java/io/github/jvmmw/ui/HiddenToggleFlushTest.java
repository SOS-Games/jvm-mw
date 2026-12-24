package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import io.github.sosgames.engine.ui.WindowMaximizeGesture;

import io.github.sosgames.engine.ui.UiStack;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.TitlePlate;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;

import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemModel;
import io.github.jvmmw.settings.SettingsCatalog;
import io.github.jvmmw.settings.SettingsStore;
import io.github.jvmmw.settings.WindowRectSettings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch-next23 Slice 1 (decision B: flush settings on every hidden
 * toggle). A plain double-click on a tracked window flips
 * {@code UiScreen.hidden} and {@code saveHidden(...)} in memory
 * (batch-next21 slice 3); this slice adds the null-guarded
 * {@code hiddenToggleCallback} fire after {@code saveHidden} in
 * the four screens' hidden lambdas, mirroring the pin precedent
 * ({@code setPinToggleCallback} beside it: CharacterScreen.java:162-165,
 * InventoryWindow.java:349-352), and JvmMwApp wires the callback
 * to {@code saveSettingsUser()} after {@code setSettingsStore}.
 *
 * <p>Upstream analogue for the gesture only:
 * {@code apps/openmw/mwgui/windowmanagerimp.cpp:1709-1719 @ f4bec41}
 * ({@code toggleVisible}: GM_Inventory gate :1711-1712, hidden flip
 * :1714-1715, mShown XOR :1717, updateVisible :1718). Java already
 * diverges on the gate (UiStack derive); this slice changes only
 * disk-flush timing and makes no upstream timing claim.
 *
 * <p>Honest limits: the {@code setHiddenToggleCallback(Runnable)}
 * setters do not exist in the tree yet (parent wiring follows);
 * these rows are written against the contract signatures. No row
 * constructs MapScreen/SpellListScreen (0 test hits today; same
 * Skin/null-drawable pattern unproven this batch — parent drops
 * to the GL-manual half if it bites). {@code Gdx.input} under
 * headless is assumed MockInput (non-null, shift false) so the
 * production plain-double-click lambdas read shiftDown=false;
 * unverified without a gradle run. The real flush-to-disk wiring
 * (JvmMwApp callback -> saveSettingsUser) stays GL-manual per
 * precedent (UiStackTest, PinnedWindowFeedTest); rows assert the
 * callback count, the in-memory saveHidden value, and a
 * saveUser/load round-trip of the flipped value.
 */
class HiddenToggleFlushTest {

    @TempDir
    Path tempDir;

    private static SettingsStore newStore() {
        return new SettingsStore(SettingsCatalog.slice1());
    }

    private static ItemModel.ItemStack stack(String id, String rec, int count) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = rec;
        obj.name = id;
        return new ItemModel.ItemStack(obj, null, count, false);
    }

    // Production `window` (the gestured Table) is private in both
    // screens; each ctor adds it to the root Group before the
    // titlePlate (CharacterScreen.java:148, InventoryWindow.java:318-319),
    // so root child 0 is the window Table the hidden lambda listens on.
    private static Actor windowOf(UiScreen screen) {
        Actor window = ((Group) screen.root()).getChildren().get(0);
        assertTrue(window instanceof Table, "root child 0 is the window Table");
        return window;
    }

    // Proven constructions: UiScreensTest.java:205-208 (Character),
    // UiScreensTest.java:146,182-184 (Inventory).
    private static CharacterScreen characterShown(Skin skin) {
        CharacterScreen screen = new CharacterScreen(skin, null, null);
        screen.setListener(() -> {
        });
        screen.show(List.of("Attributes", "Strength 40"), skin);
        return screen;
    }

    private static InventoryWindow inventoryShown(Skin skin) {
        InventoryWindow window = new InventoryWindow(skin, null, null, null);
        window.setListener(new InventoryWindow.Listener() {
            @Override
            public void onCloseRequest() {
            }

            @Override
            public void onUseEquip(ItemModel.ItemStack stack, int count) {
            }

            @Override
            public void onDropItem(ItemModel.ItemStack stack, int count) {
            }

            @Override
            public void onTransferItem(ItemModel.ItemStack stack, int count) {
            }

            @Override
            public void onSellItem(ItemModel.ItemStack stack, int count) {
            }

            @Override
            public void onDragItem(ItemModel.ItemStack stack, int count) {
            }

            @Override
            public void onSlotClicked(String slotLabel) {
            }
        });
        window.updatePlayer(List.of(stack("iron sword", "WEAP", 1)),
            List.of(new InventoryWindow.WornSlot("cuirass", "Iron Cuirass")), 10, 100, 5);
        return window;
    }

    private static void assertRoundTrip(SettingsStore store, Path tempDir,
                                        String setting, String expected) throws Exception {
        Path file = tempDir.resolve("settings.cfg");
        store.saveUser(file);
        SettingsStore reloaded = newStore();
        reloaded.load(file);
        assertEquals(expected, reloaded.getUserString(setting, "Windows"),
            setting + " round-trip via saveUser/load");
    }

    // Row 1 (Character): callback fires once per plain double-tap.
    // Hand-computed gesture trace (production lambdas read real
    // nanoTime; DOUBLE_TAP_NANOS = 400_000_000L,
    // WindowMaximizeGesture.java:50; touchDownPlainDoubleTap :105-124):
    //   tap1 touchDown: tapCount 0 -> 1, returns false (no fire).
    //   tap2 touchDown (~0ns later, <= 400ms window, shift false):
    //     fires, tapCount -> 0. Hidden false -> true;
    //     saveHidden writes "stats hidden"="true"
    //     (WindowRectSettings.java:97 prefix "stats" + " hidden" :222;
    //     SettingsStore.setBool :308-310 writes "true"/"false").
    //   tap3/tap4 repeat: fires again. Hidden true -> false;
    //     "stats hidden"="false". Expected counts: 1 after tap2, 2 after tap4.
    // Initial state: empty store -> loadHidden default false
    // (WindowRectSettings.java:199-202), UiScreen default false
    // (UiScreen.java:71).
    @Test
    void characterDoubleTapFiresHiddenCallbackOncePerToggle() throws Exception {
        Skin skin = UiTestSupport.testSkin();
        SettingsStore store = newStore();
        CharacterScreen screen = characterShown(skin);
        screen.setSettingsStore(store);
        assertFalse(screen.isHidden(), "empty store seeds hidden=false");
        AtomicInteger flushes = new AtomicInteger();
        screen.setHiddenToggleCallback(flushes::incrementAndGet);
        UiTestSupport.layout(screen);
        Actor window = windowOf(screen);

        UiTestSupport.tap(window);
        UiTestSupport.tap(window);
        assertEquals(1, flushes.get(), "one plain double-tap fires once");
        assertTrue(screen.isHidden());
        assertEquals("true", store.getUserString("stats hidden", "Windows"));
        assertRoundTrip(store, tempDir, "stats hidden", "true");

        UiTestSupport.tap(window);
        UiTestSupport.tap(window);
        assertEquals(2, flushes.get(), "second double-tap fires once more");
        assertFalse(screen.isHidden());
        assertEquals("false", store.getUserString("stats hidden", "Windows"));
        assertRoundTrip(store, tempDir, "stats hidden", "false");
    }

    // Row 1 mirror (Inventory): same trace, prefix "inventory"
    // (WindowRectSettings.java:73), window INVENTORY.
    @Test
    void inventoryDoubleTapFiresHiddenCallbackOncePerToggle() throws Exception {
        Skin skin = UiTestSupport.testSkin();
        SettingsStore store = newStore();
        InventoryWindow window = inventoryShown(skin);
        window.setSettingsStore(store);
        assertFalse(window.isHidden(), "empty store seeds hidden=false");
        AtomicInteger flushes = new AtomicInteger();
        window.setHiddenToggleCallback(flushes::incrementAndGet);
        UiTestSupport.layout(window);
        Actor frame = windowOf(window);

        UiTestSupport.tap(frame);
        UiTestSupport.tap(frame);
        assertEquals(1, flushes.get(), "one plain double-tap fires once");
        assertTrue(window.isHidden());
        assertEquals("true", store.getUserString("inventory hidden", "Windows"));
        assertRoundTrip(store, tempDir, "inventory hidden", "true");

        UiTestSupport.tap(frame);
        UiTestSupport.tap(frame);
        assertEquals(2, flushes.get(), "second double-tap fires once more");
        assertFalse(window.isHidden());
        assertEquals("false", store.getUserString("inventory hidden", "Windows"));
        assertRoundTrip(store, tempDir, "inventory hidden", "false");
    }

    // Row 2 (Character): unregistered toggle still works exactly as
    // today — flag flips, saveHidden lands in memory, no throw, and
    // nothing reaches disk (the flush lives in the callback only).
    @Test
    void characterUnregisteredDoubleTapStillFlipsAndSavesInMemory() {
        Skin skin = UiTestSupport.testSkin();
        SettingsStore store = newStore();
        CharacterScreen screen = characterShown(skin);
        screen.setSettingsStore(store);
        UiTestSupport.layout(screen);
        Actor window = windowOf(screen);

        UiTestSupport.tap(window);
        UiTestSupport.tap(window);
        assertTrue(screen.isHidden());
        assertEquals("true", store.getUserString("stats hidden", "Windows"));
        assertFalse(Files.exists(tempDir.resolve("settings.cfg")),
            "no callback registered: lambda alone writes no file");
    }

    // Row 2 mirror (Inventory).
    @Test
    void inventoryUnregisteredDoubleTapStillFlipsAndSavesInMemory() {
        Skin skin = UiTestSupport.testSkin();
        SettingsStore store = newStore();
        InventoryWindow window = inventoryShown(skin);
        window.setSettingsStore(store);
        UiTestSupport.layout(window);
        Actor frame = windowOf(window);

        UiTestSupport.tap(frame);
        UiTestSupport.tap(frame);
        assertTrue(window.isHidden());
        assertEquals("true", store.getUserString("inventory hidden", "Windows"));
        assertFalse(Files.exists(tempDir.resolve("settings.cfg")),
            "no callback registered: lambda alone writes no file");
    }

    // Row 3 (Character): boot seeding never fires. Seeding is the
    // plain UiScreen setter at the end of setSettingsStore
    // (CharacterScreen.java:588 setHidden(loadHidden(...))); it has
    // no callback, so registration order cannot matter: callback
    // set before setSettingsStore, or after, count stays 0. The
    // seeded true (store pre-written via saveHidden :216-222)
    // proves the seeding line actually ran.
    @Test
    void characterBootSeedingNeverFiresHiddenCallback() {
        Skin skin = UiTestSupport.testSkin();
        SettingsStore store = newStore();
        WindowRectSettings.saveHidden(store,
            WindowRectSettings.Window.STATS, true);

        CharacterScreen before = characterShown(skin);
        AtomicInteger beforeFlushes = new AtomicInteger();
        before.setHiddenToggleCallback(beforeFlushes::incrementAndGet);
        before.setSettingsStore(store);
        assertEquals(0, beforeFlushes.get(), "callback-first: seeding must not fire");
        assertTrue(before.isHidden(), "callback-first: seeded hidden=true");

        CharacterScreen after = characterShown(skin);
        after.setSettingsStore(store);
        AtomicInteger afterFlushes = new AtomicInteger();
        after.setHiddenToggleCallback(afterFlushes::incrementAndGet);
        assertEquals(0, afterFlushes.get(), "callback-after: seeding must not fire");
        assertTrue(after.isHidden(), "callback-after: seeded hidden=true");
    }

    // Row 3 mirror (Inventory): seeding line
    // InventoryWindow.java:777, prefix "inventory"
    // (WindowRectSettings.java:73).
    @Test
    void inventoryBootSeedingNeverFiresHiddenCallback() {
        Skin skin = UiTestSupport.testSkin();
        SettingsStore store = newStore();
        WindowRectSettings.saveHidden(store,
            WindowRectSettings.Window.INVENTORY, true);

        InventoryWindow before = inventoryShown(skin);
        AtomicInteger beforeFlushes = new AtomicInteger();
        before.setHiddenToggleCallback(beforeFlushes::incrementAndGet);
        before.setSettingsStore(store);
        assertEquals(0, beforeFlushes.get(), "callback-first: seeding must not fire");
        assertTrue(before.isHidden(), "callback-first: seeded hidden=true");

        InventoryWindow after = inventoryShown(skin);
        after.setSettingsStore(store);
        AtomicInteger afterFlushes = new AtomicInteger();
        after.setHiddenToggleCallback(afterFlushes::incrementAndGet);
        assertEquals(0, afterFlushes.get(), "callback-after: seeding must not fire");
        assertTrue(after.isHidden(), "callback-after: seeded hidden=true");
    }
}
