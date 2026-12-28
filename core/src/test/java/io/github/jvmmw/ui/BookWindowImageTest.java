package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.ClippedGroup;
import io.github.sosgames.engine.ui.UiTestSupport;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;

import io.github.jvmmw.esm.BookFormatter;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Formatter images on the rendered page: a provider hit paints
 * the ImageBox at markup size (formatting.cpp:542-547
 * @ f4bec41), a miss keeps the caption fallback; text paints as
 * the measurer's own lines.
 */
class BookWindowImageTest {
    private static final class StubDrawable implements Drawable {
        @Override public void draw(Batch batch, float x, float y, float width, float height) { }
        @Override public float getLeftWidth() { return 0f; }
        @Override public float getRightWidth() { return 0f; }
        @Override public float getTopHeight() { return 0f; }
        @Override public float getBottomHeight() { return 0f; }
        @Override public float getMinWidth() { return 0f; }
        @Override public float getMinHeight() { return 0f; }
        @Override public void setLeftWidth(float leftWidth) { }
        @Override public void setRightWidth(float rightWidth) { }
        @Override public void setTopHeight(float topHeight) { }
        @Override public void setBottomHeight(float bottomHeight) { }
        @Override public void setMinWidth(float minWidth) { }
        @Override public void setMinHeight(float minHeight) { }
    }

    private static BookWindowScreen book(BookWindowScreen.ImageProvider images) {
        Skin skin = UiTestSupport.testSkin();
        BookFormatter formatter = new BookFormatter(UiScreensTest.FAKE, UiScreensTest.FAKE,
            UiScreensTest.FAKE);
        BookWindowScreen book = new BookWindowScreen(skin, null, null,
            BookWindowScreen.SoundHook.NO_OP, formatter, images, 240, 320);
        book.setListener(new BookWindowScreen.Listener() {
            @Override public void onCloseRequest() { }
            @Override public void onTake() { }
        });
        return book;
    }

    private static List<String> pageLabelTexts(BookWindowScreen book) {
        List<String> texts = new ArrayList<>();
        for (ClippedGroup page : UiTestSupport.findAll(book.root(), ClippedGroup.class)) {
            if (!page.isVisible()) {
                continue;
            }
            for (Label label : UiTestSupport.findAll(page, Label.class)) {
                texts.add(String.valueOf(label.getText()));
            }
        }
        return texts;
    }

    @Test
    void providedImagePaintsAtMarkupSize() {
        StubDrawable art = new StubDrawable();
        BookWindowScreen book = book(new BookImageProvider(path -> "pic".equals(path) ? art : null));
        book.showMarkup("Test Book", "<img src=\"pic\" width=40 height=30>aa", true, false);
        UiTestSupport.layout(book);
        List<Image> images = UiTestSupport.findAll(book.root(), Image.class);
        assertEquals(1, images.size());
        assertEquals(40f, images.get(0).getWidth(), 0.001f);
        assertEquals(30f, images.get(0).getHeight(), 0.001f);
        assertFalse(pageLabelTexts(book).contains("[image: pic]"),
            "provided image must not fall back to a caption");
    }

    @Test
    void missingImageKeepsCaption() {
        BookWindowScreen book = book(new BookImageProvider(path -> null));
        book.showMarkup("Test Book", "<img src=\"pic\" width=40 height=30>aa", true, false);
        UiTestSupport.layout(book);
        assertTrue(pageLabelTexts(book).contains("[image: pic]"),
            "missing image must keep the caption fallback");
        assertTrue(UiTestSupport.findAll(book.root(), Image.class).isEmpty());
    }

    @Test
    void noProviderKeepsCaption() {
        BookWindowScreen book = book(null);
        book.showMarkup("Test Book", "<img src=\"pic\" width=40 height=30>aa", true, false);
        UiTestSupport.layout(book);
        assertTrue(pageLabelTexts(book).contains("[image: pic]"));
    }

    // The screen paints the measurer's breaks (24 chars at the
    // fake's 6px over the 144px text width), not a re-wrap.
    @Test
    void textPaintsMeasurerLines() {
        BookWindowScreen book = book(null);
        book.showMarkup("Test Book", "aa bb cc dd ee ff gg hh ii jj kk", true, false);
        UiTestSupport.layout(book);
        assertEquals(List.of("aa bb cc dd ee ff gg hh", "ii jj kk"), pageLabelTexts(book));
    }
}
