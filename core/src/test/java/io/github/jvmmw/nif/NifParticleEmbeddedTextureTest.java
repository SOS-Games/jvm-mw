package io.github.jvmmw.nif;

import java.util.ArrayList;
import java.util.List;

import io.github.jvmmw.render.NifParticleRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Embedded particle textures (batch BE W2): bind resolves the
 * node texturing slot's embedded NiPixelData through the batch BD
 * decoder ({@link PixelDataImage}), following upstream
 * handleSourceTexture (nifloader.cpp:567-579 @ f4bec41) as applied
 * to particle systems via drawable properties (:1438-1440). The GL
 * upload half (NifParticleRules.embeddedTextureId ->
 * GpuCache.textureImage, external-first at the mesh sites) stays
 * unpinned here, per the PixelDataConsumerTest precedent; absent or
 * invalid embedded data must leave the prior external/white hints
 * byte-identical.
 */
class NifParticleEmbeddedTextureTest {

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            out[i] = (byte) values[i];
        }
        return out;
    }

    private static NifFile.PixelData pixel(int format, int bitsPerPixel, int palette,
                                           int[][] mipmaps, byte[] data) {
        NifFile.PixelData pixel = new NifFile.PixelData("NiPixelData");
        pixel.format = format;
        pixel.bitsPerPixel = bitsPerPixel;
        pixel.palette = palette;
        for (int[] mip : mipmaps) {
            NifFile.PixelData.Mipmap m = new NifFile.PixelData.Mipmap();
            m.width = mip[0];
            m.height = mip[1];
            m.offset = mip[2];
            pixel.mipmaps.add(m);
        }
        pixel.data = data;
        return pixel;
    }

    private static NifFile.PaletteData palette(int... colors) {
        NifFile.PaletteData palette = new NifFile.PaletteData("NiPalette");
        palette.colors = colors.clone();
        return palette;
    }

    /**
     * Records layout: 0 node, 1 controller, 2 texturing, 3 source,
     * then any extra records (palette/pixel) starting at 4.
     */
    private static List<NifRecord> bindRecords(NiSourceTexture source, NifRecord... extra) {
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.properties.add(2);
        NiParticleSystemController ctrl = new NiParticleSystemController();
        ctrl.lifetime = 2f;
        ctrl.initialSize = 4f;
        NiTexturingProperty texturing = new NiTexturingProperty();
        NiTexturingProperty.TextureSlot slot = new NiTexturingProperty.TextureSlot();
        slot.enabled = true;
        slot.source = 3;
        texturing.textures.add(slot);
        List<NifRecord> records = new ArrayList<>(List.of(node, ctrl, texturing, source));
        records.addAll(List.of(extra));
        return records;
    }

    private static NifParticleRules.Definition bind(List<NifRecord> records) {
        return NifParticleRules.bind(records, (NiParticleNode) records.get(0));
    }

    private static NiSourceTexture source(boolean external, String file, int pixelData) {
        NiSourceTexture source = new NiSourceTexture();
        source.external = external;
        source.file = file;
        source.pixelData = pixelData;
        return source;
    }

    @Test
    void embeddedSourceDecodesAtBind() {
        // RGB 2x1 + 1x1 mips behind an internal source (pixel record 4).
        NifFile.PixelData pixel = pixel(PixelDataImage.FORMAT_RGB, 24, -1,
            new int[][] {{2, 1, 0}, {1, 1, 6}}, bytes(1, 2, 3, 4, 5, 6, 7, 8, 9));
        List<NifRecord> records = bindRecords(source(false, "", 4), pixel);

        NifParticleRules.Definition def = bind(records);
        assertNotNull(def);
        assertEquals("", def.texturePath);
        assertNotNull(def.embeddedTexture);
        assertEquals(4, def.embeddedPixelData);
        assertEquals(2, def.embeddedTexture.width);
        assertEquals(1, def.embeddedTexture.height);
        assertEquals(3, def.embeddedTexture.bpp);
        assertEquals(2, def.embeddedTexture.levels.size());
        assertArrayEquals(bytes(1, 2, 3, 4, 5, 6), def.embeddedTexture.levels.get(0));
        assertArrayEquals(bytes(7, 8, 9), def.embeddedTexture.levels.get(1));

        String key = NifParticleRules.embeddedCacheKey(def);
        assertTrue(key.startsWith("nif-embedded:"), key);
        // Same parsed records rebind to the same cache key (one upload).
        assertEquals(key, NifParticleRules.embeddedCacheKey(bind(records)));
    }

    @Test
    void palettizedEmbeddedDecodesThroughPalette() {
        NifFile.PaletteData palette = palette(0x00332211, 0x00664455);
        NifFile.PixelData pixel = pixel(PixelDataImage.FORMAT_PALETTE, 8, 4,
            new int[][] {{2, 1, 0}}, bytes(0, 1));
        List<NifRecord> records = bindRecords(source(false, "", 5), palette, pixel);

        NifParticleRules.Definition def = bind(records);
        assertNotNull(def);
        assertNotNull(def.embeddedTexture);
        assertEquals(5, def.embeddedPixelData);
        assertArrayEquals(bytes(0x11, 0x22, 0x33, 0x55, 0x44, 0x66),
            def.embeddedTexture.levels.get(0));
    }

    @Test
    void externalSourceKeepsPriorHintsAndNoEmbedded() {
        List<NifRecord> records = bindRecords(source(true, "textures\\smoke.dds", -1));

        NifParticleRules.Definition def = bind(records);
        assertNotNull(def);
        assertEquals("textures\\smoke.dds", def.texturePath);
        assertNull(def.embeddedTexture);
        assertEquals(-1, def.embeddedPixelData);
        assertEquals("", def.embeddedTextureKey);
        assertEquals("", NifParticleRules.embeddedCacheKey(def));
        // No embedded texture: the upload half fails open to 0 without GL.
        assertEquals(0, NifParticleRules.embeddedTextureId(def));
    }

    @Test
    void externalAndEmbeddedBothRecordedExternalResolvesFirst() {
        // Hand-built both-set records (the parser never produces these:
        // NiSourceTexture sets pixelData only for internal sources).
        // Bind records both hints; the mesh sites resolve external
        // first, then embedded, then white/procedural
        // (NifSceneBuilder.resolveSource order; upstream
        // handleSourceTexture external branch, nifloader.cpp:571-572
        // @ f4bec41). That GL-half order is unpinned here.
        NifFile.PixelData pixel = pixel(PixelDataImage.FORMAT_RGB, 24, -1,
            new int[][] {{1, 1, 0}}, bytes(9, 8, 7));
        List<NifRecord> records = bindRecords(source(true, "textures\\smoke.dds", 4), pixel);

        NifParticleRules.Definition def = bind(records);
        assertNotNull(def);
        assertEquals("textures\\smoke.dds", def.texturePath);
        assertNotNull(def.embeddedTexture);
        assertArrayEquals(bytes(9, 8, 7), def.embeddedTexture.levels.get(0));
    }

    @Test
    void invalidEmbeddedFailsOpenToPriorHints() {
        // Dangling pixel-data index.
        NifParticleRules.Definition dangling = bind(
            bindRecords(source(false, "", 99)));
        assertNotNull(dangling);
        assertEquals("", dangling.texturePath);
        assertNull(dangling.embeddedTexture);
        assertEquals(-1, dangling.embeddedPixelData);
        assertEquals(0, NifParticleRules.embeddedTextureId(dangling));

        // Index resolves to a non-NiPixelData record (the controller).
        NifParticleRules.Definition wrongType = bind(
            bindRecords(source(false, "", 1)));
        assertNotNull(wrongType);
        assertNull(wrongType.embeddedTexture);

        // Unhandled format value in the pixel table.
        NifFile.PixelData badFormat = pixel(99, 24, -1,
            new int[][] {{1, 1, 0}}, bytes(1, 2, 3));
        NifParticleRules.Definition bad = bind(
            bindRecords(source(false, "", 4), badFormat));
        assertNotNull(bad);
        assertNull(bad.embeddedTexture);
        assertEquals("", bad.texturePath);

        // Empty mipmaps.
        NifFile.PixelData empty = pixel(PixelDataImage.FORMAT_RGB, 24, -1,
            new int[0][], bytes(1, 2, 3));
        NifParticleRules.Definition emptyDef = bind(
            bindRecords(source(false, "", 4), empty));
        assertNotNull(emptyDef);
        assertNull(emptyDef.embeddedTexture);

        // Invalid embedded behind an external file: external hint kept.
        NifParticleRules.Definition extBad = bind(
            bindRecords(source(true, "textures\\smoke.dds", 4), badFormat));
        assertNotNull(extBad);
        assertEquals("textures\\smoke.dds", extBad.texturePath);
        assertNull(extBad.embeddedTexture);
    }

    @Test
    void datalessAndDefaultDefinitionsCarryNoEmbedded() {
        // Internal source without data (hasData=false at parse: pixelData -1).
        NifParticleRules.Definition dataless = bind(
            bindRecords(source(false, "", -1)));
        assertNotNull(dataless);
        assertNull(dataless.embeddedTexture);
        assertEquals("", dataless.texturePath);

        // Hand-built definitions never gain embedded data implicitly.
        NifParticleRules.Definition plain = new NifParticleRules.Definition();
        assertNull(plain.embeddedTexture);
        assertEquals(-1, plain.embeddedPixelData);
        assertEquals("", plain.embeddedTextureKey);
        assertNull(NifParticleRules.point(1f, 1f, 0f, 4f, 0f, 0f, 1f, 1f, 1f, 1f).embeddedTexture);
        assertNull(NifParticleRules.fromController(
            new NiParticleSystemController(), null).embeddedTexture);
        assertEquals(0, NifParticleRules.embeddedTextureId(null));
        assertEquals("", NifParticleRules.embeddedCacheKey(null));

        // Direct decoder entry points fail open the same way.
        assertNull(NifParticleRules.decodeEmbedded(null, source(false, "", 0)));
        assertNull(NifParticleRules.decodeEmbedded(List.of(), null));
        assertNull(NifParticleRules.decodeEmbedded(List.of(), source(false, "", -1)));
    }

    @Test
    void handSuppliedEmbeddedDerivesStableKey() {
        NifFile.PixelData pixel = pixel(PixelDataImage.FORMAT_RGB, 24, -1,
            new int[][] {{1, 1, 0}}, bytes(1, 2, 3));
        NifParticleRules.Definition def = new NifParticleRules.Definition();
        def.embeddedTexture = PixelDataImage.decode(pixel, null);
        def.embeddedPixelData = 7;
        String key = NifParticleRules.embeddedCacheKey(def);
        assertTrue(key.startsWith("nif-embedded:particle:7:"), key);
        assertEquals(key, NifParticleRules.embeddedCacheKey(def));
        assertFalse(key.isEmpty());
    }
}
