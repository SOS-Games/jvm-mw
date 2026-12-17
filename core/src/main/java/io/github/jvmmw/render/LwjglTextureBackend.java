package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.utils.BufferUtils;
import io.github.sosgames.engine.gl.DdsImage;
import io.github.sosgames.engine.gl.GlStateCache;
import io.github.sosgames.engine.gl.TextureBackend;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * libGDX upload for engine-gl DDS images: the same GL calls, filter and
 * wrap setup, and mip handling the old DdsTexture upload used. Filter
 * and wrap memory lives in its own one-unit cache, invalidated whole on
 * every delete, exactly as before.
 */
final class LwjglTextureBackend implements TextureBackend {
    private static final GlStateCache UPLOAD_CACHE = new GlStateCache(1);

    @Override
    public int upload(DdsImage image) {
        int textureId = Gdx.gl.glGenTexture();
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, textureId);
        try {
            GlStateCache cache = UPLOAD_CACHE;
            boolean filter = cache.setTextureFilter(textureId, GL20.GL_LINEAR_MIPMAP_LINEAR,
                GL20.GL_LINEAR);
            if (filter) {
                Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER,
                    GL20.GL_LINEAR_MIPMAP_LINEAR);
                Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
            }
            boolean wrap = cache.setTextureWrap(textureId, GL20.GL_REPEAT, GL20.GL_REPEAT);
            if (wrap) {
                Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_REPEAT);
                Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_REPEAT);
            }
            if (image.compressed) {
                int w = image.width;
                int h = image.height;
                for (int level = 0; level < image.levels.size(); level++) {
                    ByteBuffer pixels = image.levels.get(level);
                    Gdx.gl30.glCompressedTexImage2D(GL20.GL_TEXTURE_2D, level,
                        image.format, w, h, 0, pixels.remaining(), pixels);
                    w = Math.max(1, w / 2);
                    h = Math.max(1, h / 2);
                }
            } else {
                int format = image.bpp >= 4 ? GL20.GL_RGBA : GL20.GL_RGB;
                int w = image.width;
                int h = image.height;
                IntBuffer align = BufferUtils.newIntBuffer(1);
                for (int level = 0; level < image.levels.size(); level++) {
                    ByteBuffer pixels = image.levels.get(level);
                    Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 1);
                    Gdx.gl.glGetIntegerv(GL20.GL_UNPACK_ALIGNMENT, align);
                    Gdx.gl.glTexImage2D(GL20.GL_TEXTURE_2D, level, format, w, h, 0,
                        format, GL20.GL_UNSIGNED_BYTE, pixels);
                    Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, align.get(0));
                    w = Math.max(1, w / 2);
                    h = Math.max(1, h / 2);
                }
            }
            // Compressed uploads carry their own mips; generating here would
            // mipmap-filter the DXT blocks into noise. A single-level image
            // keeps the legacy behavior of no generated mips either way.
            if (image.levels.size() == 1 && !image.compressed) {
                Gdx.gl30.glGenerateMipmap(GL20.GL_TEXTURE_2D);
            }
            // Cap sampled levels so a 1px mip never minifies to a point.
            int maxLevel = Math.max(0, image.levels.size() - 1);
            Gdx.gl30.glTexParameteri(GL20.GL_TEXTURE_2D, 0x813D, maxLevel); // BASE_LEVEL
            Gdx.gl30.glTexParameteri(GL20.GL_TEXTURE_2D, 0x8141, maxLevel); // MAX_LEVEL
            return textureId;
        } catch (RuntimeException | Error e) {
            Gdx.gl.glDeleteTexture(textureId);
            throw e;
        } finally {
            Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
        }
    }

    @Override
    public void delete(int texture) {
        Gdx.gl.glDeleteTexture(texture);
        UPLOAD_CACHE.invalidate();
    }
}
