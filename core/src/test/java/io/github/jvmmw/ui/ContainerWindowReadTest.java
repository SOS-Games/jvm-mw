package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import com.badlogic.gdx.scenes.scene2d.ui.Skin;

import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemModel;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Double-click book read in the loot pane: the pure row+timing
 * decision ({@link ContainerWindow#decideClickAction}) plus the
 * wired screen taps (a second tap on a BOOK cell fires onReadItem
 * once, after the first tap's normal take/drag report; non-books
 * and different-row taps never read).
 */
class ContainerWindowReadTest {

    private static ItemModel.ItemStack stack(String id, String rec, int count) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = rec;
        obj.name = id;
        return new ItemModel.ItemStack(obj, null, count, false);
    }

    private static final class Recording implements ContainerWindow.Listener {
        final AtomicReference<ItemModel.ItemStack> read = new AtomicReference<>();
        final AtomicInteger drags = new AtomicInteger();
        final AtomicInteger takes = new AtomicInteger();

        @Override
        public void onCloseRequest() {
        }

        @Override
        public void onPaneClosed() {
        }

        @Override
        public void onTakeItem(ItemModel.ItemStack stack, int count) {
            takes.incrementAndGet();
        }

        @Override
        public void onDragItem(ItemModel.ItemStack stack, int count) {
            drags.incrementAndGet();
        }

        @Override
        public void onReadItem(ItemModel.ItemStack stack) {
            read.set(stack);
        }

        @Override
        public void onTakeAll() {
        }

        @Override
        public void onDisposeCorpse() {
        }
    }

    private static ContainerWindow windowWith(Recording recording, ItemModel.ItemStack... stacks) {
        Skin skin = UiTestSupport.testSkin();
        ContainerWindow window = new ContainerWindow(skin, null, null, null);
        window.setListener(recording);
        window.show("Barrel", List.of(stacks), ContainerWindow.Mode.Loot, false);
        UiTestSupport.layout(window);
        return window;
    }

    @Test
    void bookDoubleClickReads() {
        assertEquals(ContainerWindow.ClickAction.READ,
            ContainerWindow.decideClickAction(2, true, 2, 1_000L, 1_200L));
        // Boundary: exactly at the window edge still reads.
        assertEquals(ContainerWindow.ClickAction.READ,
            ContainerWindow.decideClickAction(2, true, 2, 1_000L,
                1_000L + ContainerWindow.DOUBLE_CLICK_WINDOW_MS));
    }

    @Test
    void bookSingleClickTakes() {
        assertEquals(ContainerWindow.ClickAction.TAKE,
            ContainerWindow.decideClickAction(2, true, -1, 0L, 1_000L));
        // Same row but after the window expired: a fresh single click.
        assertEquals(ContainerWindow.ClickAction.TAKE,
            ContainerWindow.decideClickAction(2, true, 2, 1_000L,
                1_000L + ContainerWindow.DOUBLE_CLICK_WINDOW_MS + 1));
        // Clock going backwards never reads.
        assertEquals(ContainerWindow.ClickAction.TAKE,
            ContainerWindow.decideClickAction(2, true, 2, 2_000L, 1_000L));
    }

    @Test
    void nonBookDoubleClickKeepsTake() {
        assertEquals(ContainerWindow.ClickAction.TAKE,
            ContainerWindow.decideClickAction(0, false, 0, 1_000L, 1_100L));
    }

    @Test
    void secondClickOnDifferentRowDoesNotRead() {
        assertEquals(ContainerWindow.ClickAction.TAKE,
            ContainerWindow.decideClickAction(1, true, 2, 1_000L, 1_100L));
    }

    @Test
    void outOfRangeRowIsNone() {
        assertEquals(ContainerWindow.ClickAction.NONE,
            ContainerWindow.decideClickAction(-1, true, -1, 0L, 100L));
    }

    @Test
    void isBookByRecordType() {
        assertTrue(ContainerWindow.isBook(stack("book_common", "BOOK", 1)));
        assertFalse(ContainerWindow.isBook(stack("iron sword", "WEAP", 1)));
        assertFalse(ContainerWindow.isBook(
            new ItemModel.ItemStack("book_common", null, 1, false, false)));
        assertFalse(ContainerWindow.isBook(null));
    }

    @Test
    void bookCellDoubleTapReadsOnceAfterFirstTake() {
        Recording recording = new Recording();
        ContainerWindow window = windowWith(recording, stack("book_common", "BOOK", 1));
        List<ItemWidget> cells = UiTestSupport.findAll(window.root(), ItemWidget.class);
        assertEquals(1, cells.size());

        UiTestSupport.tap(cells.get(0));
        assertEquals(1, recording.drags.get(), "first tap keeps the take/drag report");
        assertNull(recording.read.get(), "single tap must not read");

        UiTestSupport.tap(cells.get(0));
        assertEquals("book_common",
            recording.read.get() == null ? null : recording.read.get().recordId);
        assertEquals(1, recording.drags.get(), "second tap reads instead of taking again");
        assertEquals(0, recording.takes.get());
    }

    @Test
    void nonBookCellDoubleTapNeverReads() {
        Recording recording = new Recording();
        ContainerWindow window = windowWith(recording, stack("iron sword", "WEAP", 1));
        List<ItemWidget> cells = UiTestSupport.findAll(window.root(), ItemWidget.class);
        assertEquals(1, cells.size());

        UiTestSupport.tap(cells.get(0));
        UiTestSupport.tap(cells.get(0));
        assertNull(recording.read.get());
        assertEquals(2, recording.drags.get(), "non-book keeps the existing take/drag behavior");
    }

    @Test
    void tapsOnDifferentRowsNeverRead() {
        Recording recording = new Recording();
        ContainerWindow window = windowWith(recording,
            stack("book_common", "BOOK", 1), stack("iron sword", "WEAP", 1));
        List<ItemWidget> cells = UiTestSupport.findAll(window.root(), ItemWidget.class);
        assertEquals(2, cells.size());

        UiTestSupport.tap(cells.get(0));
        UiTestSupport.tap(cells.get(1));
        assertNull(recording.read.get(), "second tap on a different row is not a double-click");
        assertEquals(2, recording.drags.get());
    }
}
