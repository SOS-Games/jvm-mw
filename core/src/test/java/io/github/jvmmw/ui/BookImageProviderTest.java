package io.github.jvmmw.ui;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Production book image loading seam: normalized VFS lookups,
 * per-path caching (hits and misses), and the .tga to .dds
 * spelling fallback item icons use.
 */
class BookImageProviderTest {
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

    @Test
    void loadsNormalizedPathOnceAndCaches() {
        List<String> calls = new ArrayList<>();
        StubDrawable art = new StubDrawable();
        BookImageProvider provider = new BookImageProvider(path -> {
            calls.add(path);
            return "bookart/pic.dds".equals(path) ? art : null;
        });
        assertSame(art, provider.drawableFor("bookart\\Pic.DDS", 40, 30));
        assertSame(art, provider.drawableFor("bookart/pic.dds", 40, 30));
        assertEquals(List.of("bookart/pic.dds"), calls);
    }

    @Test
    void missingImageIsNullAndCached() {
        List<String> calls = new ArrayList<>();
        BookImageProvider provider = new BookImageProvider(path -> {
            calls.add(path);
            return null;
        });
        assertNull(provider.drawableFor("bookart/nope.dds", 10, 10));
        assertNull(provider.drawableFor("bookart/nope.dds", 10, 10));
        assertEquals(1, calls.size());
    }

    @Test
    void tgaNameFallsBackToDdsSpelling() {
        StubDrawable art = new StubDrawable();
        BookImageProvider provider = new BookImageProvider(
            path -> "pic.dds".equals(path) ? art : null);
        assertNotNull(provider.drawableFor("pic.tga", 10, 10));
        assertSame(art, provider.drawableFor("pic.dds", 10, 10));
    }

    @Test
    void emptySourceIsNullWithoutLoading() {
        BookImageProvider provider = new BookImageProvider(path -> {
            throw new AssertionError("loader must not run for empty src");
        });
        assertNull(provider.drawableFor("", 10, 10));
        assertNull(provider.drawableFor(null, 10, 10));
    }
}
