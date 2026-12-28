package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.ImageButton;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;

import io.github.jvmmw.esm.BookFormatter;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Book window buttons: textured ImageButtons when tx_menubook_*
 * art is supplied (openmw_book.layout:11-32 @ f4bec41), skin
 * TextButtons otherwise; handlers and visibility are unchanged.
 */
class BookWindowButtonArtTest {
    private static final class StubDrawable implements Drawable {
        private final float minWidth;
        private final float minHeight;

        StubDrawable(float minWidth, float minHeight) {
            this.minWidth = minWidth;
            this.minHeight = minHeight;
        }

        @Override public void draw(Batch batch, float x, float y, float width, float height) { }
        @Override public float getLeftWidth() { return 0f; }
        @Override public float getRightWidth() { return 0f; }
        @Override public float getTopHeight() { return 0f; }
        @Override public float getBottomHeight() { return 0f; }
        @Override public float getMinWidth() { return minWidth; }
        @Override public float getMinHeight() { return minHeight; }
        @Override public void setLeftWidth(float leftWidth) { }
        @Override public void setRightWidth(float rightWidth) { }
        @Override public void setTopHeight(float topHeight) { }
        @Override public void setBottomHeight(float bottomHeight) { }
        @Override public void setMinWidth(float minWidth) { }
        @Override public void setMinHeight(float minHeight) { }
    }

    private static MenuTextures.BookButtonArt art(float w, float h) {
        return new MenuTextures.BookButtonArt(
            new StubDrawable(w, h), new StubDrawable(w, h), new StubDrawable(w, h));
    }

    private static MenuTextures.BookButtons fullArt() {
        return new MenuTextures.BookButtons(
            art(64, 32), art(48, 32), art(48, 32), art(48, 32));
    }

    private static BookWindowScreen book(MenuTextures.BookButtons buttonArt) {
        return book(buttonArt, BookWindowScreen.SoundHook.NO_OP);
    }

    private static BookWindowScreen book(MenuTextures.BookButtons buttonArt,
            BookWindowScreen.SoundHook sound) {
        Skin skin = UiTestSupport.testSkin();
        BookFormatter formatter = new BookFormatter(UiScreensTest.FAKE, UiScreensTest.FAKE,
            UiScreensTest.FAKE);
        return new BookWindowScreen(skin, null, null, null, sound, formatter, null, 240, 320, buttonArt);
    }

    private static BookWindowScreen bookNoArtCtor() {
        Skin skin = UiTestSupport.testSkin();
        BookFormatter formatter = new BookFormatter(UiScreensTest.FAKE, UiScreensTest.FAKE,
            UiScreensTest.FAKE);
        return new BookWindowScreen(skin, null, null,
            BookWindowScreen.SoundHook.NO_OP, formatter, null, 240, 320);
    }

    private static String longText() {
        return "firstpage ".repeat(2000);
    }

    @Test
    void noArtKeepsTextButtons() {
        BookWindowScreen book = bookNoArtCtor();
        assertEquals("Prev", String.valueOf(((TextButton) assertInstanceOf(TextButton.class,
            book.prevButton())).getText()));
        assertEquals("Next", String.valueOf(((TextButton) assertInstanceOf(TextButton.class,
            book.nextButton())).getText()));
        assertEquals("Take", String.valueOf(((TextButton) assertInstanceOf(TextButton.class,
            book.takeButton())).getText()));
        assertEquals("Close", String.valueOf(((TextButton) assertInstanceOf(TextButton.class,
            book.closeButton())).getText()));
        assertEquals("TakeButton", book.takeButton().getName());
        assertEquals("PrevPageBTN", book.prevButton().getName());
        assertEquals("NextPageBTN", book.nextButton().getName());
        assertEquals("CloseButton", book.closeButton().getName());
    }

    @Test
    void nullHolderKeepsTextButtons() {
        BookWindowScreen book = book(null);
        assertInstanceOf(TextButton.class, book.takeButton());
        assertInstanceOf(TextButton.class, book.nextButton());
    }

    @Test
    void fullArtUsesImageButtonsWithStatesAndSizes() {
        StubDrawable takeIdle = new StubDrawable(64, 32);
        StubDrawable takeOver = new StubDrawable(64, 32);
        StubDrawable takePressed = new StubDrawable(64, 32);
        StubDrawable prevIdle = new StubDrawable(48, 32);
        StubDrawable prevOver = new StubDrawable(48, 32);
        StubDrawable prevPressed = new StubDrawable(48, 32);
        StubDrawable nextIdle = new StubDrawable(48, 32);
        StubDrawable nextOver = new StubDrawable(48, 32);
        StubDrawable nextPressed = new StubDrawable(48, 32);
        StubDrawable closeIdle = new StubDrawable(48, 32);
        StubDrawable closeOver = new StubDrawable(48, 32);
        StubDrawable closePressed = new StubDrawable(48, 32);
        MenuTextures.BookButtons buttons = new MenuTextures.BookButtons(
            new MenuTextures.BookButtonArt(takeIdle, takeOver, takePressed),
            new MenuTextures.BookButtonArt(prevIdle, prevOver, prevPressed),
            new MenuTextures.BookButtonArt(nextIdle, nextOver, nextPressed),
            new MenuTextures.BookButtonArt(closeIdle, closeOver, closePressed));
        BookWindowScreen book = book(buttons);
        book.showMarkup("Test Book", longText(), true, false);
        UiTestSupport.layout(book);

        ImageButton take = assertInstanceOf(ImageButton.class, book.takeButton());
        assertSame(takeIdle, take.getStyle().imageUp);
        assertSame(takeOver, take.getStyle().imageOver);
        assertSame(takePressed, take.getStyle().imageDown);
        ImageButton next = assertInstanceOf(ImageButton.class, book.nextButton());
        assertSame(nextIdle, next.getStyle().imageUp);
        assertSame(nextOver, next.getStyle().imageOver);
        assertSame(nextPressed, next.getStyle().imageDown);
        ImageButton close = assertInstanceOf(ImageButton.class, book.closeButton());
        assertSame(closeIdle, close.getStyle().imageUp);
        assertSame(closeOver, close.getStyle().imageOver);
        assertSame(closePressed, close.getStyle().imageDown);
        ImageButton prev = assertInstanceOf(ImageButton.class, book.prevButton());
        assertSame(prevIdle, prev.getStyle().imageUp);
        assertSame(prevOver, prev.getStyle().imageOver);
        assertSame(prevPressed, prev.getStyle().imageDown);

        assertEquals(BookWindowScreen.TAKE_BUTTON_WIDTH, take.getWidth(), 0.001f);
        assertEquals(BookWindowScreen.BUTTON_HEIGHT, take.getHeight(), 0.001f);
        assertEquals(BookWindowScreen.NAV_BUTTON_WIDTH, next.getWidth(), 0.001f);
        assertEquals(BookWindowScreen.BUTTON_HEIGHT, next.getHeight(), 0.001f);
        assertEquals(BookWindowScreen.NAV_BUTTON_WIDTH, close.getWidth(), 0.001f);

        UiTestSupport.click(next);
        UiTestSupport.layout(book);
        assertTrue(prev.isVisible(), "Prev must appear after paging forward");
        assertEquals(BookWindowScreen.NAV_BUTTON_WIDTH, prev.getWidth(), 0.001f);
        assertEquals(BookWindowScreen.BUTTON_HEIGHT, prev.getHeight(), 0.001f);
    }

    @Test
    void partialArtFallsBackPerButton() {
        MenuTextures.BookButtonArt incompleteNext = new MenuTextures.BookButtonArt(
            new StubDrawable(48, 32), new StubDrawable(48, 32), null);
        MenuTextures.BookButtons buttons = new MenuTextures.BookButtons(
            art(64, 32), null, incompleteNext, null);
        BookWindowScreen book = book(buttons);
        assertInstanceOf(ImageButton.class, book.takeButton());
        assertInstanceOf(TextButton.class, book.prevButton());
        assertInstanceOf(TextButton.class, book.nextButton(),
            "incomplete art (missing pressed) must keep the text fallback");
        assertInstanceOf(TextButton.class, book.closeButton());
    }

    @Test
    void visibilityUnchangedWithArt() {
        BookWindowScreen book = book(fullArt());
        book.showMarkup("Test Book", longText(), true, false);
        UiTestSupport.layout(book);

        assertFalse(book.prevButton().isVisible(), "Prev must be hidden on the first page");
        assertTrue(book.nextButton().isVisible(), "Next must show with more pages");
        assertTrue(book.takeButton().isVisible(), "Take must show when shown and allowed");

        book.setTakeButtonShow(false);
        assertFalse(book.takeButton().isVisible(), "Take must hide with show=false");
        book.setTakeButtonShow(true);
        book.setInventoryAllowed(false);
        assertFalse(book.takeButton().isVisible(), "Take must hide when not allowed");
        book.setInventoryAllowed(true);
        assertTrue(book.takeButton().isVisible(), "Take must return when allowed again");

        UiTestSupport.click(book.nextButton());
        UiTestSupport.layout(book);
        assertTrue(book.prevButton().isVisible(), "Prev must appear after paging forward");
        UiTestSupport.click(book.prevButton());
        UiTestSupport.layout(book);
        assertFalse(book.prevButton().isVisible(), "Prev must hide again on the first page");
    }

    @Test
    void handlersUnchangedWithArt() {
        List<String> sounds = new ArrayList<>();
        BookWindowScreen book = book(fullArt(), sounds::add);
        AtomicBoolean closed = new AtomicBoolean(false);
        AtomicBoolean took = new AtomicBoolean(false);
        book.setListener(new BookWindowScreen.Listener() {
            @Override public void onCloseRequest() {
                closed.set(true);
            }

            @Override public void onTake() {
                took.set(true);
            }
        });
        book.showMarkup("Test Book", longText(), true, false);
        UiTestSupport.layout(book);

        UiTestSupport.click(book.nextButton());
        assertEquals(1, book.currentPage());
        UiTestSupport.click(book.prevButton());
        assertEquals(0, book.currentPage());
        UiTestSupport.click(book.takeButton());
        assertTrue(took.get(), "Take ImageButton must fire onTake");
        UiTestSupport.click(book.closeButton());
        assertTrue(closed.get(), "Close ImageButton must fire onCloseRequest");
        assertEquals(List.of("book page2", "book page", "Item Book Up"), sounds);
    }

    @Test
    void nextStripCropsAt64Only() {
        UiTestSupport.testSkin();
        Texture wide = new Texture(new Pixmap(64, 32, Pixmap.Format.RGBA8888));
        Texture narrow = new Texture(new Pixmap(48, 32, Pixmap.Format.RGBA8888));
        try {
            TextureRegion wideRegion = new TextureRegion(wide);
            TextureRegion cropped = MenuTextures.cropNextStrip(wideRegion);
            assertEquals(57, cropped.getRegionWidth());
            assertEquals(32, cropped.getRegionHeight());
            TextureRegion narrowRegion = new TextureRegion(narrow);
            assertSame(narrowRegion, MenuTextures.cropNextStrip(narrowRegion));
        } finally {
            wide.dispose();
            narrow.dispose();
        }
    }
}
