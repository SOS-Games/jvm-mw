package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.nif.NiAlphaProperty;
import io.github.jvmmw.nif.NiAvObject;
import io.github.jvmmw.nif.NiNode;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ancestor texturing-property retention for particles (slice W3):
 * {@code NifParticleRules.bind} retained texturePath/embedded/flip
 * from the particle node's own properties only, while upstream
 * applies texturing properties to every ancestor node onto its
 * StateSet before particle handling (applyNodeProperties
 * nifloader.cpp:788, then :790-791 @ f4bec41; nearer texturing
 * displaces the parent binding, :2072-2073), exactly as geometry
 * flattening already inherits here (NifSceneBuilder.flattenOnto
 * last-wins along the ancestor path). Bind now walks the NiNode
 * ancestor chain (derived from the record list,
 * {@link NifSceneBuilder#ancestorChain}) when the particle node
 * itself has no NiTexturingProperty: own property wins, then the
 * nearest ancestor carrying one, fail-open otherwise. The GL half
 * (one burst-mesh attach through the Batch BL attachFlip path)
 * runs under a stub GL saved in {@link #captureGl} and restored
 * in {@link #restoreGl} so it cannot leak into other suites.
 */
class ParticleAncestorTextureTest {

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

    /** No-op GL/app stand-ins: every generated id is fresh. */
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
        ClassLoader cl = ParticleAncestorTextureTest.class.getClassLoader();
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

    /** One 1x1 RGB NiPixelData record (ctor is package-private to io.github.jvmmw.nif). */
    private static NifFile.PixelData pixelData(byte v) {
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
            return p;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static NiSourceTexture externalSource(String file) {
        NiSourceTexture s = new NiSourceTexture();
        s.external = true;
        s.file = file;
        return s;
    }

    private static NiSourceTexture internalSource(int pixelDataIdx) {
        NiSourceTexture s = new NiSourceTexture();
        s.external = false;
        s.file = "";
        s.pixelData = pixelDataIdx;
        return s;
    }

    /** Texturing property: slot0 source index (-1 = no slots, flip-only), controller index. */
    private static NiTexturingProperty texturing(int slotSource, int controller) {
        NiTexturingProperty t = new NiTexturingProperty();
        if (slotSource >= 0) {
            NiTexturingProperty.TextureSlot slot = new NiTexturingProperty.TextureSlot();
            slot.enabled = true;
            slot.source = slotSource;
            t.textures.add(slot);
        }
        t.controller = controller;
        return t;
    }

    private static NiParticleSystemController controller() {
        NiParticleSystemController ctrl = new NiParticleSystemController();
        ctrl.lifetime = 2f;
        ctrl.initialSize = 4f;
        return ctrl;
    }

    @Test
    void ancestorOnlyTextureRetainedThroughNesting() {
        // 0 particle (no props), 1 ctrl, 2 parent (no props),
        // 3 grandparent (props [4]), 4 texturing (slot 5), 5 source.
        // Children: parent->[0], grandparent->[2].
        NiParticleNode node = new NiParticleNode();
        NiTexturingProperty ancTex = texturing(5, -1);
        NiNode parent = new NiNode();
        NiNode grandparent = new NiNode();
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(), parent,
            grandparent, ancTex, externalSource("textures\\anc.dds")));
        node.controller = 1;
        node.data = -1;
        parent.children.add(0);
        grandparent.children.add(2);
        grandparent.properties.add(4);

        List<NiAvObject> chain = NifSceneBuilder.ancestorChain(records, node);
        assertEquals(2, chain.size());
        assertSame(parent, chain.get(0));
        assertSame(grandparent, chain.get(1));

        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertEquals("textures\\anc.dds", def.texturePath);
        assertNull(def.embeddedTexture);
        assertNull(def.flip);
        assertTrue(def.flipSources.isEmpty());
    }

    @Test
    void ancestorOnlyFlipRetained() {
        // Records: 0 node (no props), 1 ctrl, 2 flip-only texturing
        // (controller 4), 3 ancestor NiNode (props [2], children [0]),
        // 4 flip (active, sources 5,6), 5/6 external sources.
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.data = -1;
        NifFile.FlipControllerStub flip = flip(0.5f, 0f, 10f, 0x8);
        flip.sources.add(5);
        flip.sources.add(6);
        NiTexturingProperty flipOnly = texturing(-1, 4);
        NiNode anc = new NiNode();
        anc.children.add(0);
        anc.properties.add(2);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(), flipOnly, anc, flip,
            externalSource("textures\\f0.dds"), externalSource("textures\\f1.dds")));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertSame(flip, def.flip);
        assertEquals("", def.texturePath);
        assertEquals(2, def.flipSources.size());
        assertEquals("textures\\f0.dds", def.flipSources.get(0).path);
        assertEquals("textures\\f1.dds", def.flipSources.get(1).path);
        assertNotEquals("", NifParticleRules.flipCacheKey(def));
    }

    @Test
    void ancestorFlipAttachesToBurstOctaMesh() {
        // Ancestor flip-only texturing with embedded sources; the
        // retained flip must reach the burst octa mesh through the
        // Batch BL attachFlip path in ParticleBursts.
        // Records: 0 node, 1 ctrl, 2 flip-only texturing (ctrl=4),
        // 3 ancestor (props [2], children [0]), 4 flip (sources 5,7),
        // 5 internal0 (pixel 6), 6 pixel0, 7 internal1 (pixel 8), 8 pixel1.
        NifFile.FlipControllerStub flip = flip(0.5f, 0f, 10f, 0x8);
        flip.sources.add(5);
        flip.sources.add(7);
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.data = -1;
        NiTexturingProperty flipOnly = texturing(-1, 4);
        NiNode anc = new NiNode();
        anc.children.add(0);
        anc.properties.add(2);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(), flipOnly, anc, flip,
            internalSource(6), pixelData((byte) 10), internalSource(8), pixelData((byte) 20)));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertSame(flip, def.flip);
        assertEquals(2, def.flipSources.size());
        assertNotNull(def.flipSources.get(0).embedded);
        assertNotNull(def.flipSources.get(1).embedded);

        installStubGl();
        boolean was = DebugVars.particles;
        DebugVars.particles = true;
        try {
            ParticleBursts bursts = new ParticleBursts();
            SceneNode holder = new SceneNode();
            bursts.attach(holder);
            bursts.spawnFromEmitter(def, 0f, 0f, 0f, 0, 0f, 0f, 0f, 0f);
            MeshGpu mesh = holder.children.get(0).children.get(0).meshes.get(0).mesh;
            // No base texture anywhere: flip sources alone carry it.
            assertEquals(6, mesh.verts.length / MeshGpu.STRIDE_FLOATS);
            assertSame(def.flip, mesh.flip);
            assertNotNull(mesh.flipTex);
            assertEquals(2, mesh.flipTex.length);
            assertNotEquals(mesh.flipTex[0], mesh.flipTex[1]);
            assertEquals(mesh.flipTex[0],
                FlipTextureRules.textureFor(mesh.flipTex, mesh.flip, 0f, mesh.flipInterp));
            assertEquals(mesh.flipTex[1],
                FlipTextureRules.textureFor(mesh.flipTex, mesh.flip, 0.5f, mesh.flipInterp));
        } finally {
            DebugVars.particles = was;
        }
    }

    @Test
    void ownTexturingWinsOverAncestor() {
        // Records: 0 particle (props [2]), 1 ctrl, 2 own texturing
        // (slot 3), 3 own source, 4 ancestor (props [5], children [0]),
        // 5 ancestor texturing (slot 6, controller 7), 6 ancestor
        // source, 7 ancestor flip (sources 8,9), 8/9 flip sources.
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.data = -1;
        node.properties.add(2);
        NifFile.FlipControllerStub ancFlip = flip(0.5f, 0f, 10f, 0x8);
        ancFlip.sources.add(8);
        ancFlip.sources.add(9);
        NiNode anc = new NiNode();
        anc.children.add(0);
        anc.properties.add(5);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(),
            texturing(3, -1), externalSource("textures\\own.dds"), anc,
            texturing(6, 7), externalSource("textures\\anc.dds"), ancFlip,
            externalSource("textures\\af0.dds"), externalSource("textures\\af1.dds")));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        // Own-property behavior byte-identical: ancestor texture and
        // ancestor flip are both ignored.
        assertEquals("textures\\own.dds", def.texturePath);
        assertNull(def.embeddedTexture);
        assertNull(def.flip);
        assertTrue(def.flipSources.isEmpty());
    }

    @Test
    void ownFlipOnlyTexturingSuppressesAncestorTexture() {
        // Own flip-only texturing still counts as the node's
        // texturing property (qualifying = present, mirroring
        // flattenOnto last-wins): ancestor slot texture ignored,
        // own flip retained.
        // Records: 0 particle (props [2]), 1 ctrl, 2 own flip-only
        // texturing (controller 3), 3 own flip (sources 4,5),
        // 4/5 own flip sources, 6 ancestor (props [7], children [0]),
        // 7 ancestor texturing (slot 8), 8 ancestor source.
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.data = -1;
        node.properties.add(2);
        NifFile.FlipControllerStub ownFlip = flip(0.5f, 0f, 10f, 0x8);
        ownFlip.sources.add(4);
        ownFlip.sources.add(5);
        NiNode anc = new NiNode();
        anc.children.add(0);
        anc.properties.add(7);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(),
            texturing(-1, 3), ownFlip,
            externalSource("textures\\of0.dds"), externalSource("textures\\of1.dds"),
            anc, texturing(8, -1), externalSource("textures\\anc.dds")));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertEquals("", def.texturePath);
        assertSame(ownFlip, def.flip);
        assertEquals(2, def.flipSources.size());
        assertEquals("textures\\of0.dds", def.flipSources.get(0).path);
    }

    @Test
    void nearestAncestorWins() {
        // Records: 0 particle (no props), 1 ctrl, 2 parent
        // (props [4], children [0]), 3 grandparent (props [6],
        // children [2]), 4 parent texturing (slot 5), 5 near source,
        // 6 grandparent texturing (slot 7, controller 8), 7 far
        // source, 8 grandparent flip (sources 9,10), 9/10 sources.
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.data = -1;
        NifFile.FlipControllerStub farFlip = flip(0.5f, 0f, 10f, 0x8);
        farFlip.sources.add(9);
        farFlip.sources.add(10);
        NiNode parent = new NiNode();
        parent.children.add(0);
        parent.properties.add(4);
        NiNode grandparent = new NiNode();
        grandparent.children.add(2);
        grandparent.properties.add(6);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(), parent, grandparent,
            texturing(5, -1), externalSource("textures\\near.dds"),
            texturing(7, 8), externalSource("textures\\far.dds"), farFlip,
            externalSource("textures\\ff0.dds"), externalSource("textures\\ff1.dds")));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertEquals("textures\\near.dds", def.texturePath);
        assertNull(def.flip);
        assertTrue(def.flipSources.isEmpty());
    }

    @Test
    void ancestorEmbeddedTextureRetained() {
        // Records: 0 particle (no props), 1 ctrl, 2 ancestor
        // (props [3], children [0]), 3 ancestor texturing (slot 4),
        // 4 internal source (pixel 5), 5 pixel record.
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.data = -1;
        NiNode anc = new NiNode();
        anc.children.add(0);
        anc.properties.add(3);
        NifFile.PixelData pixel = pixelData((byte) 42);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(), anc,
            texturing(4, -1), internalSource(5), pixel));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertEquals("", def.texturePath);
        assertNotNull(def.embeddedTexture);
        assertEquals(5, def.embeddedPixelData);
        assertEquals("nif-embedded:" + System.identityHashCode(pixel) + ":5", def.embeddedTextureKey);
        assertEquals(1, def.embeddedTexture.width);
    }

    @Test
    void noTexturingAnywhereUnchanged() {
        // Ancestor chain without any texturing property: today's
        // empty hints stand, and the node's own alpha still applies
        // on the ancestor-walk path (flags 0 = blending off).
        // Records: 0 particle (props [4]), 1 ctrl, 2 parent
        // (children [0]), 3 grandparent (children [2]), 4 alpha.
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.data = -1;
        node.properties.add(4);
        NiAlphaProperty alpha = new NiAlphaProperty();
        alpha.flags = 0;
        NiNode parent = new NiNode();
        parent.children.add(0);
        NiNode grandparent = new NiNode();
        grandparent.children.add(2);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(), parent, grandparent, alpha));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertEquals("", def.texturePath);
        assertNull(def.embeddedTexture);
        assertEquals(-1, def.embeddedPixelData);
        assertNull(def.flip);
        assertTrue(def.flipSources.isEmpty());
        assertFalse(def.alphaBlend);
    }

    @Test
    void ownDanglingTexturingSuppressesAncestor() {
        // Own texturing property with a dangling slot source:
        // pre-slice behavior (no hint) is preserved byte-for-byte;
        // the ancestor texture is not consulted.
        // Records: 0 particle (props [2]), 1 ctrl, 2 own texturing
        // (slot 99), 3 ancestor (props [4], children [0]),
        // 4 ancestor texturing (slot 5), 5 ancestor source.
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.data = -1;
        node.properties.add(2);
        NiNode anc = new NiNode();
        anc.children.add(0);
        anc.properties.add(4);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(),
            texturing(99, -1), anc, texturing(5, -1),
            externalSource("textures\\anc.dds")));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertEquals("", def.texturePath);
        assertNull(def.flip);
    }

    @Test
    void detachedNodeFailsOpen() {
        // Particle node absent from the record list (hand-built
        // callers): no ancestor chain, today's hints only.
        NiParticleNode detached = new NiParticleNode();
        detached.controller = 0;
        detached.data = -1;
        NiNode anc = new NiNode();
        anc.children.add(3);
        anc.properties.add(2);
        List<NifRecord> records = new ArrayList<>(List.of(controller(),
            externalSource("textures\\other.dds"), texturing(1, -1), anc));
        // Records: 0 ctrl, 1 other source, 2 texturing (slot 1),
        // 3 ancestor (props [2], children [3] self-link only).
        NifParticleRules.Definition def = NifParticleRules.bind(records, detached);
        assertNotNull(def);
        assertEquals("", def.texturePath);
        assertNull(def.flip);
        assertTrue(NifSceneBuilder.ancestorChain(records, detached).isEmpty());
    }

    @Test
    void cyclicAncestorsTerminateWithNearestTexturing() {
        // Malformed cycle A<->B above the particle node: the walk
        // stops at the repeated link and still resolves B's
        // texturing (A carries none).
        // Records: 0 particle (no props), 1 ctrl, 2 A (children
        // [3,0]), 3 B (props [4], children [2]), 4 texturing (slot 5),
        // 5 source. Parent map: 0->2, 3->2, 2->3 (cycle).
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.data = -1;
        NiNode a = new NiNode();
        a.children.add(3);
        a.children.add(0);
        NiNode b = new NiNode();
        b.children.add(2);
        b.properties.add(4);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(), a, b,
            texturing(5, -1), externalSource("textures\\b.dds")));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertEquals("textures\\b.dds", def.texturePath);
    }
}
