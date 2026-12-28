package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Production {@link BookWindowScreen.ImageProvider} for formatter
 * image blocks: loads the corrected VFS path through the same
 * {@link MenuTextures#region} decode as menu art and item icons
 * (ItemWidget.resolveDirect), cached per path. Upstream creates a
 * MyGUI ImageBox with setImageTexture(src) at the markup size
 * (mwgui/formatting.cpp:542-547 @ f4bec41); the block size comes
 * from the markup, so the screen stretches the drawable into it
 * and width/height here only name the already-corrected bookart
 * file. A missing or undecodable file answers null and the screen
 * falls back to its "[image: ...]" caption.
 */
public final class BookImageProvider implements BookWindowScreen.ImageProvider {
    private final Function<String, Drawable> loader;
    private final Map<String, Drawable> cache = new HashMap<>();

    /** Production loader: VFS DDS decode via {@link MenuTextures#region}. */
    public BookImageProvider() {
        this(path -> {
            try {
                return new TextureRegionDrawable(MenuTextures.region(path));
            } catch (Exception e) {
                return null;
            }
        });
    }

    /** Loader seam for tests: VFS path in, drawable or null out. */
    public BookImageProvider(Function<String, Drawable> loader) {
        this.loader = loader;
    }

    @Override
    public Drawable drawableFor(String src, int width, int height) {
        if (src == null || src.isEmpty()) {
            return null;
        }
        String path = src.replace('\\', '/').toLowerCase(Locale.ROOT);
        if (cache.containsKey(path)) {
            return cache.get(path);
        }
        Drawable drawable = loader.apply(path);
        if (drawable == null && path.endsWith(".tga")) {
            // ESM/markup may name .tga while the archive ships
            // .dds, as with item icons (ItemWidget.resolve).
            String ddsPath = path.substring(0, path.length() - 4) + ".dds";
            drawable = loader.apply(ddsPath);
            if (drawable != null) {
                cache.put(ddsPath, drawable);
            }
        }
        cache.put(path, drawable);
        return drawable;
    }
}
