package io.github.jvmmw.resource;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;

import io.github.sosgames.engine.gl.GlStateCache;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Uploads one Morrowind .dds to the GPU. The cache keeps one copy per
 * path so swapping cells reuses the same texture.
 *
 * Decoding the file is CPU-only and may run on a worker. The GL upload
 * stays on the main thread. The mipmap filter is turned on only after
 * every level is uploaded. Setting it earlier leaves the texture
 * incomplete, and the first time a new outdoor cell is drawn that ground
 * reads as white.
 */
public final class DdsTexture {
    /** Upload-time filter/wrap memory. {@link #dispose} invalidates it, because GL may recycle a deleted id. */
    private static final GlStateCache UPLOAD_CACHE = new GlStateCache(1);

    public final int textureId;
    public final int width;
    public final int height;

    private DdsTexture(int textureId, int width, int height) {
        this.textureId = textureId;
        this.width = width;
        this.height = height;
    }

    /** Decoded mip levels, ready to upload. No GL. */
    public static final class Cpu {
        public final int width;
        public final int height;
        public final int mipMapCount;
        public final boolean compressed;
        public final int format;
        public final int bpp;
        public final List<ByteBuffer> levels;

        public Cpu(int width, int height, int mipMapCount, boolean compressed, int format, int bpp,
            List<ByteBuffer> levels) {
            this.width = width;
            this.height = height;
            this.mipMapCount = mipMapCount;
            this.compressed = compressed;
            this.format = format;
            this.bpp = bpp;
            this.levels = levels;
        }
    }

    public static DdsTexture load(Path path) throws Exception {
        return upload(decode(path));
    }

    /** Read and slice one .dds. Safe off the GL thread. */
    public static Cpu decode(Path path) throws Exception {
        return decode(Files.readAllBytes(path), path.toString());
    }

    /** Slice DDS bytes that were already read. Safe off the GL thread. */
    public static Cpu decode(byte[] data, String name) {
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if (buf.getInt() != 0x20534444) {
            throw new IllegalArgumentException("Not a DDS file: " + name);
        }
        int headerSize = buf.getInt();
        if (headerSize != 124) {
            throw new IllegalArgumentException("Bad DDS header size in " + name);
        }
        buf.getInt(); // flags
        int height = buf.getInt();
        int width = buf.getInt();
        buf.getInt(); // pitch
        buf.getInt(); // depth
        int mipMapCount = Math.max(1, buf.getInt());
        buf.position(buf.position() + 44); // reserved
        buf.getInt(); // pfSize
        int pfFlags = buf.getInt();
        int fourCC = buf.getInt();
        int rgbBits = buf.getInt();
        buf.getInt(); // rMask
        buf.getInt(); // gMask
        buf.getInt(); // bMask
        buf.getInt(); // aMask
        buf.position(4 + headerSize);

        boolean compressed = (pfFlags & 0x4) != 0;
        int format = 0;
        int bpp = 0;
        List<ByteBuffer> levels = new ArrayList<>();
        if (compressed) {
            format = switch (fourCC) {
                case 0x31545844 -> 0x83F0; // DXT1
                case 0x33545844 -> 0x83F2; // DXT3
                case 0x35545844 -> 0x83F3; // DXT5
                default -> throw new IllegalArgumentException("Unsupported DDS FourCC in " + name);
            };
            int blockSize = (format == 0x83F0) ? 8 : 16;
            int w = width;
            int h = height;
            for (int level = 0; level < mipMapCount; level++) {
                int size = Math.max(1, (w + 3) / 4) * Math.max(1, (h + 3) / 4) * blockSize;
                levels.add(copyLevel(buf, size));
                w = Math.max(1, w / 2);
                h = Math.max(1, h / 2);
            }
        } else {
            bpp = rgbBits / 8;
            int w = width;
            int h = height;
            for (int level = 0; level < mipMapCount; level++) {
                int size = w * h * bpp;
                levels.add(copyLevel(buf, size));
                w = Math.max(1, w / 2);
                h = Math.max(1, h / 2);
            }
        }
        return new Cpu(width, height, mipMapCount, compressed, format, bpp, levels);
    }

    /** Upload a decoded image. Main thread only. */
    public static DdsTexture upload(Cpu cpu) {
        int id = Gdx.gl.glGenTexture();
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, id);
        if (UPLOAD_CACHE.setTextureFilter(id, GL20.GL_LINEAR, GL20.GL_LINEAR)) {
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR);
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
        }
        if (UPLOAD_CACHE.setTextureWrap(id, GL20.GL_REPEAT, GL20.GL_REPEAT)) {
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_REPEAT);
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_REPEAT);
        }
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_BASE_LEVEL, 0);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, 0);

        int w = cpu.width;
        int h = cpu.height;
        if (cpu.compressed) {
            int blockSize = (cpu.format == 0x83F0) ? 8 : 16;
            for (int level = 0; level < cpu.levels.size(); level++) {
                ByteBuffer pixels = cpu.levels.get(level);
                pixels.position(0);
                int size = Math.max(1, (w + 3) / 4) * Math.max(1, (h + 3) / 4) * blockSize;
                Gdx.gl.glCompressedTexImage2D(GL20.GL_TEXTURE_2D, level, cpu.format, w, h, 0, size, pixels);
                w = Math.max(1, w / 2);
                h = Math.max(1, h / 2);
            }
        } else {
            int glFmt = cpu.bpp == 4 ? GL20.GL_RGBA : GL20.GL_RGB;
            for (int level = 0; level < cpu.levels.size(); level++) {
                ByteBuffer pixels = cpu.levels.get(level);
                pixels.position(0);
                Gdx.gl.glTexImage2D(GL20.GL_TEXTURE_2D, level, glFmt, w, h, 0, glFmt, GL20.GL_UNSIGNED_BYTE, pixels);
                w = Math.max(1, w / 2);
                h = Math.max(1, h / 2);
            }
            if (cpu.mipMapCount == 1) {
                Gdx.gl.glGenerateMipmap(GL20.GL_TEXTURE_2D);
            }
        }
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, Math.max(0, cpu.mipMapCount - 1));
        if (cpu.mipMapCount > 1 && UPLOAD_CACHE.setTextureFilter(id, GL20.GL_LINEAR_MIPMAP_LINEAR, GL20.GL_LINEAR)) {
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR_MIPMAP_LINEAR);
        }
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
        return new DdsTexture(id, cpu.width, cpu.height);
    }

    private static ByteBuffer copyLevel(ByteBuffer buf, int size) {
        byte[] chunk = new byte[size];
        buf.get(chunk);
        ByteBuffer pixels = ByteBuffer.allocateDirect(size);
        pixels.put(chunk).flip();
        return pixels;
    }

    public void dispose() {
        Gdx.gl.glDeleteTexture(textureId);
        UPLOAD_CACHE.invalidate();
    }
}
