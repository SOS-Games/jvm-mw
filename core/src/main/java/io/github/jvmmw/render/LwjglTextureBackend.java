package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.utils.BufferUtils;
import io.github.sosgames.engine.gl.DdsImage;
import io.github.sosgames.engine.gl.GlStateCache;
import io.github.jvmmw.debug.DebugVars;
import io.github.sosgames.engine.gl.TextureBackend;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * libGDX upload for engine-gl DDS images: the same GL calls, filter and
 * wrap setup, and mip handling the old DdsTexture upload used. Filter
 * and wrap memory lives in its own one-unit cache, invalidated whole on
 * every delete, exactly as before. Uncompressed uploads additionally
 * save and restore {@code GL_UNPACK_ALIGNMENT} around the level loop,
 * and a failed upload deletes its half-built texture before rethrowing.
 */
final class LwjglTextureBackend implements TextureBackend {
    private static final GlStateCache UPLOAD_CACHE = new GlStateCache(1);

    // GL_TEXTURE_MAX_ANISOTROPY_EXT / GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT:
    // not in libGDX GL20/GL30, set by literal like OpenMW's osg path.
    private static final int GL_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FE;
    private static final int GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FF;
    private static float maxAnisotropy = -1f;

    private static float maxAnisotropy() {
        if (maxAnisotropy < 0f) {
            IntBuffer out = BufferUtils.newIntBuffer(1);
            Gdx.gl.glGetIntegerv(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT, out);
            maxAnisotropy = out.get(0);
        }
        return maxAnisotropy;
    }

    @Override
    public int upload(DdsImage image) {
        int textureId = Gdx.gl.glGenTexture();
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, textureId);
        try {
            GlStateCache cache = UPLOAD_CACHE;
            // Old DdsTexture order: linear filter and zero levels first, every mip
            // uploaded, and only then the mipmap filter. Turning the mipmap filter
            // on early leaves the texture incomplete and samples white.
            if (cache.setTextureFilter(textureId, GL20.GL_LINEAR, GL20.GL_LINEAR)) {
                Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR);
                Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
            }
            if (cache.setTextureWrap(textureId, GL20.GL_REPEAT, GL20.GL_REPEAT)) {
                Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_REPEAT);
                Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_REPEAT);
            }
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_BASE_LEVEL, 0);
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, 0);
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
                // Save the caller's alignment once, upload packed rows at 1,
                // then restore it (also on failure, via the finally below).
                IntBuffer align = BufferUtils.newIntBuffer(1);
                Gdx.gl.glGetIntegerv(GL20.GL_UNPACK_ALIGNMENT, align);
                int savedAlign = align.get(0);
                try {
                    Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 1);
                    for (int level = 0; level < image.levels.size(); level++) {
                        ByteBuffer pixels = image.levels.get(level);
                        Gdx.gl.glTexImage2D(GL20.GL_TEXTURE_2D, level, format, w, h, 0,
                            format, GL20.GL_UNSIGNED_BYTE, pixels);
                        w = Math.max(1, w / 2);
                        h = Math.max(1, h / 2);
                    }
                } finally {
                    Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, savedAlign);
                }
            }
            // Compressed uploads carry their own mips; generating here would
            // mipmap-filter the DXT blocks into noise. A single-level uncompressed
            // image keeps the legacy generate rule.
            if (image.levels.size() == 1 && !image.compressed) {
                Gdx.gl30.glGenerateMipmap(GL20.GL_TEXTURE_2D);
            }
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL,
                Math.max(0, image.levels.size() - 1));
            if (image.levels.size() > 1
                && cache.setTextureFilter(textureId, GL20.GL_LINEAR_MIPMAP_LINEAR, GL20.GL_LINEAR)) {
                Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER,
                    GL20.GL_LINEAR_MIPMAP_LINEAR);
            }
            // OpenMW [General] anisotropy (default 4, settings-default.cfg
            // @ f4bec41), clamped to at least 1 like scenemanager.cpp:1137.
            float maxAniso = maxAnisotropy();
            if (maxAniso > 1f && image.levels.size() > 1) {
                float want = Math.max(1f, Math.min(16f, DebugVars.textureAnisotropy));
                Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT,
                    (int) Math.min(want, maxAniso));
            }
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
