package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.nif.NiParticleNode;
import io.github.jvmmw.nif.NiParticleSystemController;
import io.github.jvmmw.nif.NiSourceTexture;
import io.github.jvmmw.nif.NiTexturingProperty;
import io.github.jvmmw.nif.PixelDataImage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * NiFlipController attach for particle meshes synthesized outside
 * NifSceneBuilder (Batch BK W3 seam): bind retains the node
 * texturing property's flip controller and sources onto
 * {@link NifParticleRules.Definition} (upstream applies texturing
 * properties to particle nodes before particle handling:
 * applyNodeProperties nifloader.cpp:788, handleParticleSystem
 * :790-791, FlipController StateSet attach :1162-1164 @ f4bec41),
 * and the synthesis sites in {@link NifParticlePlayer} /
 * {@link ParticleBursts} set MeshGpu flip fields by reference, so
 * {@link FlipTextureRules} swaps their diffuse per frame exactly
 * like geometry-built meshes. Absent flip stays byte-identical
 * (flipTex/flip null, textureFor -1). GL half runs under a stub
 * GL (MeshGpu construction is the only GL touch); the stub is
 * saved in {@link #captureGl} and restored in {@link #restoreGl}
 * so it cannot leak into suites sharing the JVM.
 */
class ParticleFlipAttachTest {

    // The stub GL installed by these tests must not leak into other
    // suites sharing the JVM (RainEmitter/grass gate on Gdx.gl null).
    private static GL20 prevGl;
    private static GL20 prevGl20;
    private static GL30 prevGl30;
    private static com.badlogic.gdx.Application prevApp;

    @BeforeAll
    static void captureGl() {
        prevGl = Gdx.gl;
        prevGl20 = Gdx.gl20;
        prevGl30 = Gdx.gl30;
        prevApp = Gdx.app;
    }

    @AfterAll
    static void restoreGl() {
        Gdx.gl = prevGl;
        Gdx.gl20 = prevGl20;
        Gdx.gl30 = prevGl30;
        Gdx.app = prevApp;
    }

    /** No-op GL/app stand-ins: every generated id is fresh, so texture uploads resolve to distinct ids. */
    private static void installStubGl() {
        AtomicInteger ids = new AtomicInteger(1);
        InvocationHandler h = (proxy, method, args) -> {
            String name = method.getName();
            if (name.startsWith("glGen") && args != null) {
                for (Object a : args) {
                    if (a instanceof IntBuffer buf) {
                        while (buf.hasRemaining()) {
                            buf.put(ids.getAndIncrement());
                        }
                        buf.rewind();
                    }
                }
                return null;
            }
            Class<?> r = method.getReturnType();
            if (r == boolean.class) return false;
            if (r == int.class) {
                return name.startsWith("glGen") || name.startsWith("glCreate")
                    ? ids.getAndIncrement() : 0;
            }
            if (r == long.class) return 0L;
            if (r == float.class) return 0f;
            if (r == double.class) return 0d;
            if (r == short.class) return (short) 0;
            if (r == byte.class) return (byte) 0;
            if (r == char.class) return (char) 0;
            return null;
        };
        ClassLoader cl = ParticleFlipAttachTest.class.getClassLoader();
        Gdx.gl = (GL20) Proxy.newProxyInstance(cl, new Class<?>[] {GL20.class}, h);
        Gdx.gl20 = Gdx.gl;
        Gdx.gl30 = (GL30) Proxy.newProxyInstance(cl, new Class<?>[] {GL30.class}, h);
        Gdx.app = (com.badlogic.gdx.Application) Proxy.newProxyInstance(cl,
            new Class<?>[] {com.badlogic.gdx.Application.class}, h);
    }

    /** FlipControllerStub via reflection: its constructor is package-private to io.github.jvmmw.nif. */
    private static NifFile.FlipControllerStub flip(float delta, float flipStart, float timeStop, int flags) {
        try {
            var ctor = NifFile.FlipControllerStub.class.getDeclaredConstructor(String.class);
            ctor.setAccessible(true);
            NifFile.FlipControllerStub f = ctor.newInstance("NiFlipController");
            f.recordName = "NiFlipController";
            f.delta = delta;
            f.flipStart = flipStart;
            f.timeStop = timeStop;
            f.flags = flags;
            f.frequency = 1f;
            f.phase = 0f;
            return f;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** One decoded 1x1 RGB image (PixelData ctor is package-private to io.github.jvmmw.nif). */
    private static PixelDataImage.Image decodedImage(byte v) {
        try {
            var ctor = NifFile.PixelData.class.getDeclaredConstructor(String.class);
            ctor.setAccessible(true);
            NifFile.PixelData p = ctor.newInstance("NiPixelData");
            p.format = PixelDataImage.FORMAT_RGB;
            p.bitsPerPixel = 24;
            p.palette = -1;
            NifFile.PixelData.Mipmap m = new NifFile.PixelData.Mipmap();
            m.width = 1;
            m.height = 1;
            m.offset = 0;
            p.mipmaps.add(m);
            p.data = new byte[] {v, v, v};
            PixelDataImage.Image img = PixelDataImage.decode(p, null);
            assertNotNull(img);
            return img;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static NifParticleRules.FlipSource embeddedSource(String key, byte v) {
        NifParticleRules.FlipSource s = new NifParticleRules.FlipSource();
        s.embedded = decodedImage(v);
        s.embeddedKey = key;
        return s;
    }

    /** Hand-supplied flipping definition: delta 0.5 cycle over [0, 10], two embedded sources. */
    private static NifParticleRules.Definition flipDef(String keyPrefix) {
        NifParticleRules.Definition def =
            NifParticleRules.point(0f, 2f, 0f, 10f, 0f, 0f, 1f, 1f, 1f, 1f);
        def.flip = flip(0.5f, 0f, 10f, 0);
        def.flipSources.add(embeddedSource(keyPrefix + "0", (byte) 10));
        def.flipSources.add(embeddedSource(keyPrefix + "1", (byte) 20));
        return def;
    }

    private static void assertSwaps(MeshGpu mesh) {
        assertNotNull(mesh.flipTex);
        assertEquals(2, mesh.flipTex.length);
        assertNotEquals(mesh.flipTex[0], mesh.flipTex[1]);
        assertEquals(mesh.flipTex[0],
            FlipTextureRules.textureFor(mesh.flipTex, mesh.flip, 0f, mesh.flipInterp));
        assertEquals(mesh.flipTex[1],
            FlipTextureRules.textureFor(mesh.flipTex, mesh.flip, 0.5f, mesh.flipInterp));
        assertEquals(mesh.flipTex[0],
            FlipTextureRules.textureFor(mesh.flipTex, mesh.flip, 1.0f, mesh.flipInterp));
    }

    private static void assertNoFlip(MeshGpu mesh) {
        assertNull(mesh.flip);
        assertNull(mesh.flipTex);
        assertNull(mesh.flipInterp);
        assertEquals(-1, FlipTextureRules.textureFor(mesh.flipTex, mesh.flip, 1f, mesh.flipInterp));
    }

    private static NiSourceTexture externalSource(String file) {
        NiSourceTexture s = new NiSourceTexture();
        s.external = true;
        s.file = file;
        return s;
    }

    /**
     * Records layout: 0 node, 1 controller, 2 texturing
     * (controller=3, slot0=4), 3 flip (active, sources 5,6),
     * 4 base source, 5 flip source 0, 6 flip source 1.
     */
    private static List<NifRecord> bindRecords(NifFile.FlipControllerStub flip) {
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.data = -1;
        node.properties.add(2);
        NiParticleSystemController ctrl = new NiParticleSystemController();
        ctrl.lifetime = 2f;
        ctrl.initialSize = 4f;
        NiTexturingProperty texturing = new NiTexturingProperty();
        NiTexturingProperty.TextureSlot slot = new NiTexturingProperty.TextureSlot();
        slot.enabled = true;
        slot.source = 4;
        texturing.textures.add(slot);
        texturing.controller = 3;
        List<NifRecord> records = new ArrayList<>(List.of(node, ctrl, texturing, flip,
            externalSource("textures\\base.dds"),
            externalSource("textures\\f0.dds"),
            externalSource("textures\\f1.dds"),
            externalSource("textures\\f2.dds")));
        return records;
    }

    private static NifParticleRules.Definition bind(List<NifRecord> records) {
        return NifParticleRules.bind(records, (NiParticleNode) records.get(0));
    }

    @Test
    void bindRetainsFlipControllerAndSourcesInOrder() {
        NifFile.FlipControllerStub flip = flip(0.5f, 0f, 10f, 0x8);
        flip.sources.add(5);
        flip.sources.add(6);
        NifParticleRules.Definition def = bind(bindRecords(flip));
        assertNotNull(def);
        assertSame(flip, def.flip);
        assertNull(def.flipInterp);
        assertEquals(2, def.flipSources.size());
        assertEquals("textures\\f0.dds", def.flipSources.get(0).path);
        assertEquals("textures\\f1.dds", def.flipSources.get(1).path);
        assertNull(def.flipSources.get(0).embedded);
        // Slot texture hint unchanged beside the retained flip.
        assertEquals("textures\\base.dds", def.texturePath);
    }

    @Test
    void bindFlipGatesMirrorAttachSeam() {
        // Inactive controller (nifloader :1124-1125): nothing retained.
        NifFile.FlipControllerStub inactive = flip(0.5f, 0f, 10f, 0);
        inactive.sources.add(5);
        inactive.sources.add(6);
        NifParticleRules.Definition off = bind(bindRecords(inactive));
        assertNotNull(off);
        assertNull(off.flip);
        assertEquals(0, off.flipSources.size());

        // Single source record: no swap (prior behavior).
        NifFile.FlipControllerStub single = flip(0.5f, 0f, 10f, 0x8);
        single.sources.add(5);
        assertNull(bind(bindRecords(single)).flip);

        // Dangling source indices are skipped (upstream :1154-1155);
        // two surviving sources still qualify.
        NifFile.FlipControllerStub dangling = flip(0.5f, 0f, 10f, 0x8);
        dangling.sources.add(99);
        dangling.sources.add(5);
        dangling.sources.add(6);
        NifParticleRules.Definition kept = bind(bindRecords(dangling));
        assertSame(dangling, kept.flip);
        assertEquals(2, kept.flipSources.size());

        // Chain: last qualifying active controller wins.
        NifFile.FlipControllerStub first = flip(0.5f, 0f, 10f, 0x8);
        first.sources.add(5);
        first.sources.add(6);
        NifFile.FlipControllerStub second = flip(0.25f, 0f, 10f, 0x8);
        second.sources.add(6);
        second.sources.add(7);
        List<NifRecord> records = bindRecords(first);
        records.add(second);
        first.next = records.size() - 1;
        ((NiTexturingProperty) records.get(2)).controller = 3;
        NifParticleRules.Definition chained = bind(records);
        assertSame(second, chained.flip);
        assertEquals("textures\\f1.dds", chained.flipSources.get(0).path);
        assertEquals("textures\\f2.dds", chained.flipSources.get(1).path);
    }

    @Test
    void bindRetainsFlipOnlyTexturingAndEmbeddedSource() {
        // Records layout: 0 node, 1 controller, 2 texturing
        // (controller=3, no slots), 3 flip (sources 4,6),
        // 4 internal source (pixelData=5), 5 pixel record,
        // 6 external flip source.
        try {
            var ctor = NifFile.PixelData.class.getDeclaredConstructor(String.class);
            ctor.setAccessible(true);
            NifFile.PixelData pixel = ctor.newInstance("NiPixelData");
            pixel.format = PixelDataImage.FORMAT_RGB;
            pixel.bitsPerPixel = 24;
            pixel.palette = -1;
            NifFile.PixelData.Mipmap m = new NifFile.PixelData.Mipmap();
            m.width = 1;
            m.height = 1;
            m.offset = 0;
            pixel.mipmaps.add(m);
            pixel.data = new byte[] {3, 4, 5};

            NiSourceTexture internal = new NiSourceTexture();
            internal.external = false;
            internal.file = "";
            internal.pixelData = 5;

            NifFile.FlipControllerStub flip = flip(0.5f, 0f, 10f, 0x8);
            flip.sources.add(4);
            flip.sources.add(6);

            NiParticleNode node = new NiParticleNode();
            node.controller = 1;
            node.data = -1;
            node.properties.add(2);
            NiParticleSystemController ctrl = new NiParticleSystemController();
            NiTexturingProperty texturing = new NiTexturingProperty();
            texturing.controller = 3;
            List<NifRecord> records = new ArrayList<>(List.of(node, ctrl, texturing, flip,
                internal, pixel, externalSource("textures\\f1.dds")));
            // Flip-only texturing (nifloader :2080): retained despite
            // the empty slot list, and no slot texture is hinted.
            NifParticleRules.Definition def = bind(records);
            assertSame(flip, def.flip);
            assertEquals("", def.texturePath);
            assertEquals(2, def.flipSources.size());
            assertNotNull(def.flipSources.get(0).embedded);
            assertEquals(5, def.flipSources.get(0).embeddedPixelData);
            assertEquals(3, def.flipSources.get(0).embedded.bpp);
            assertEquals("nif-embedded:" + System.identityHashCode(pixel) + ":5",
                def.flipSources.get(0).embeddedKey);
            assertEquals("textures\\f1.dds", def.flipSources.get(1).path);
            assertNull(def.flipSources.get(1).embedded);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void playerOctaMeshCarriesFlipAndSwaps() {
        installStubGl();
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            NifParticleRules.Definition def = flipDef("pflip-");
            NifParticlePlayer player = new NifParticlePlayer(def, new Random(1L));
            SceneNode holder = new SceneNode();
            player.attach(holder);
            player.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            player.emitBurst(1);
            MeshGpu mesh = player.node().children.get(0).meshes.get(0).mesh;
            assertSame(def.flip, mesh.flip);
            assertSwaps(mesh);
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void playerOctaMeshWithoutFlipStaysIdentical() {
        installStubGl();
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            NifParticleRules.Definition def =
                NifParticleRules.point(0f, 2f, 0f, 10f, 0f, 0f, 1f, 1f, 1f, 1f);
            NifParticlePlayer player = new NifParticlePlayer(def, new Random(1L));
            player.attach(new SceneNode());
            player.spawn(0f, 0f, 0f, NifParticlePlayer.IDENTITY_BASIS);
            player.emitBurst(1);
            assertNoFlip(player.node().children.get(0).meshes.get(0).mesh);
        } finally {
            DebugVars.particles = was;
        }
    }

    private static MeshGpu burstMesh(SceneNode holder, int particle) {
        return holder.children.get(0).children.get(particle).meshes.get(0).mesh;
    }

    @Test
    void burstsBillboardMeshCarriesFlipAndSwaps() {
        installStubGl();
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            NifParticleRules.Definition def = flipDef("bflip-");
            def.embeddedTexture = decodedImage((byte) 99);
            def.embeddedPixelData = 3;
            def.embeddedTextureKey = "bflip-base";
            ParticleBursts bursts = new ParticleBursts();
            SceneNode holder = new SceneNode();
            bursts.attach(holder);
            bursts.spawnFromEmitter(def, 0f, 0f, 0f, 0, 0f, 0f, 0f, 0f);
            MeshGpu mesh = burstMesh(holder, 0);
            // Textured path: unit quad (4 verts), not the octahedron.
            assertEquals(4, mesh.verts.length / MeshGpu.STRIDE_FLOATS);
            assertSame(def.flip, mesh.flip);
            assertSwaps(mesh);
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void burstsFlipOnlyOctaMeshCarriesFlipAndSwaps() {
        installStubGl();
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            // No base texture anywhere: flip sources alone carry it.
            NifParticleRules.Definition def = flipDef("oflip-");
            ParticleBursts bursts = new ParticleBursts();
            SceneNode holder = new SceneNode();
            bursts.attach(holder);
            bursts.spawnFromEmitter(def, 0f, 0f, 0f, 0, 0f, 0f, 0f, 0f);
            MeshGpu mesh = burstMesh(holder, 0);
            assertEquals(6, mesh.verts.length / MeshGpu.STRIDE_FLOATS);
            assertSame(def.flip, mesh.flip);
            assertSwaps(mesh);
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void burstsMeshesWithoutFlipStayIdentical() {
        installStubGl();
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            ParticleBursts bursts = new ParticleBursts();
            SceneNode holder = new SceneNode();
            bursts.attach(holder);
            // Textured (billboard) slot without flip.
            NifParticleRules.Definition textured =
                NifParticleRules.point(0f, 2f, 0f, 10f, 0f, 0f, 1f, 1f, 1f, 1f);
            textured.embeddedTexture = decodedImage((byte) 77);
            textured.embeddedPixelData = 4;
            textured.embeddedTextureKey = "noflip-base";
            bursts.spawnFromEmitter(textured, 0f, 0f, 0f, 0, 0f, 0f, 0f, 0f);
            assertEquals(4, burstMesh(holder, 0).verts.length / MeshGpu.STRIDE_FLOATS);
            assertNoFlip(burstMesh(holder, 0));
            // Procedural octahedron slot without flip.
            NifParticleRules.Definition plain =
                NifParticleRules.point(0f, 2f, 0f, 10f, 0f, 0f, 1f, 1f, 1f, 1f);
            bursts.spawnFromEmitter(plain, 0f, 0f, 0f, 0, 0f, 0f, 0f, 0f);
            int octaParticle = ParticleBursts.PARTS_PER_BURST;
            assertEquals(6, burstMesh(holder, octaParticle).verts.length / MeshGpu.STRIDE_FLOATS);
            assertNoFlip(burstMesh(holder, octaParticle));
        } finally {
            DebugVars.particles = was;
        }
    }
}
