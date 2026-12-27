/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Decodes embedded NiPixelData (plus its NiPalette) into upload-ready
 * mip levels, following upstream handleInternalTexture
 * (nifloader.cpp:1919-2051 @ f4bec41): each retained mipmap is sliced
 * from the pixel bytes at its table offset, palettized indices are
 * expanded through the palette (:2018-2042), and any invalid table
 * (empty mipmaps, zero base size, out-of-bounds level, unhandled
 * format, missing palette) returns null so the caller keeps the
 * previous white-texture behavior.
 *
 * <p>One local difference: upstream uploads BGR/BGRA with the GL
 * swizzle formats (:1945-1949), while our upload backend takes RGB or
 * RGBA only (LwjglTextureBackend), so those formats are channel-
 * swapped here instead. Compressed levels pass through verbatim.
 */
public final class PixelDataImage {
    // NiPixelFormat::Format (data.hpp:96-107 @ f4bec41).
    public static final int FORMAT_RGB = 0;
    public static final int FORMAT_RGBA = 1;
    public static final int FORMAT_PALETTE = 2;
    public static final int FORMAT_PALETTE_ALPHA = 3;
    public static final int FORMAT_BGR = 4;
    public static final int FORMAT_BGRA = 5;
    public static final int FORMAT_DXT1 = 6;
    public static final int FORMAT_DXT3 = 7;
    public static final int FORMAT_DXT5 = 8;

    // GL compressed-format enums, matching DdsImage FORMAT_DXT1/3/5.
    public static final int GL_DXT1 = 0x83F0;
    public static final int GL_DXT3 = 0x83F2;
    public static final int GL_DXT5 = 0x83F3;

    /** Decoded levels ready to wrap into an upload image. */
    public static final class Image {
        public final int width;
        public final int height;
        public final boolean compressed;
        /** GL compressed format when {@link #compressed}, else 0. */
        public final int format;
        /** Bytes per pixel of the upload format (3 RGB, 4 RGBA); 0 when compressed. */
        public final int bpp;
        public final List<byte[]> levels;

        Image(int width, int height, boolean compressed, int format, int bpp, List<byte[]> levels) {
            this.width = width;
            this.height = height;
            this.compressed = compressed;
            this.format = format;
            this.bpp = bpp;
            this.levels = levels;
        }
    }

    private PixelDataImage() {
    }

    /**
     * @param pixel retained NiPixelData, may be null
     * @param palette retained NiPalette for palettized formats, else ignored
     * @return decoded image, or null when the input is invalid (fail-open)
     */
    public static Image decode(NifFile.PixelData pixel, NifFile.PaletteData palette) {
        if (pixel == null || pixel.mipmaps.isEmpty()) {
            return null;
        }
        int format = pixel.format;
        boolean palettized = format == FORMAT_PALETTE || format == FORMAT_PALETTE_ALPHA;
        if (palettized && (palette == null || pixel.bitsPerPixel != 8)) {
            return null;
        }
        int rawChannels;
        int blockBytes = 0;
        int glFormat = 0;
        boolean compressed = false;
        switch (format) {
            case FORMAT_RGB, FORMAT_BGR -> rawChannels = 3;
            case FORMAT_RGBA, FORMAT_BGRA -> rawChannels = 4;
            case FORMAT_PALETTE, FORMAT_PALETTE_ALPHA -> rawChannels = 1;
            case FORMAT_DXT1 -> {
                rawChannels = 0;
                compressed = true;
                blockBytes = 8;
                glFormat = GL_DXT1;
            }
            case FORMAT_DXT3 -> {
                rawChannels = 0;
                compressed = true;
                blockBytes = 16;
                glFormat = GL_DXT3;
            }
            case FORMAT_DXT5 -> {
                rawChannels = 0;
                compressed = true;
                blockBytes = 16;
                glFormat = GL_DXT5;
            }
            default -> {
                return null;
            }
        }
        int baseWidth = pixel.mipmaps.get(0).width;
        int baseHeight = pixel.mipmaps.get(0).height;
        if (baseWidth <= 0 || baseHeight <= 0) {
            return null;
        }
        int expandedChannels = format == FORMAT_PALETTE ? 3 : format == FORMAT_PALETTE_ALPHA ? 4 : rawChannels;
        List<byte[]> levels = new ArrayList<>(pixel.mipmaps.size());
        for (NifFile.PixelData.Mipmap mip : pixel.mipmaps) {
            if (mip.width < 0 || mip.height < 0 || mip.offset < 0) {
                return null;
            }
            long size = compressed
                ? ((mip.width + 3L) / 4) * ((mip.height + 3L) / 4) * blockBytes
                : (long) mip.width * mip.height * rawChannels;
            if (size > Integer.MAX_VALUE || mip.offset + size > pixel.data.length) {
                return null;
            }
            byte[] raw = Arrays.copyOfRange(pixel.data, mip.offset, mip.offset + (int) size);
            byte[] level;
            if (palettized) {
                if (raw.length > (Integer.MAX_VALUE - 8) / expandedChannels) {
                    return null;
                }
                level = new byte[raw.length * expandedChannels];
                for (int i = 0; i < raw.length; i++) {
                    int index = raw[i] & 0xFF;
                    if (index >= palette.colors.length) {
                        return null;
                    }
                    int color = palette.colors[index];
                    int o = i * expandedChannels;
                    level[o] = (byte) color;
                    level[o + 1] = (byte) (color >> 8);
                    level[o + 2] = (byte) (color >> 16);
                    if (expandedChannels == 4) {
                        level[o + 3] = (byte) (color >> 24);
                    }
                }
            } else if (format == FORMAT_BGR || format == FORMAT_BGRA) {
                level = raw;
                for (int o = 0; o + 2 < level.length; o += rawChannels) {
                    byte swap = level[o];
                    level[o] = level[o + 2];
                    level[o + 2] = swap;
                }
            } else {
                level = raw;
            }
            levels.add(level);
        }
        int bpp = compressed ? 0 : expandedChannels;
        return new Image(baseWidth, baseHeight, compressed, glFormat, bpp, levels);
    }
}
