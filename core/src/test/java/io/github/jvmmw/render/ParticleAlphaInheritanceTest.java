package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import io.github.jvmmw.nif.NiAlphaProperty;
import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.nif.NiParticleNode;
import io.github.jvmmw.nif.NiParticleSystemController;
import io.github.jvmmw.nif.NiSourceTexture;
import io.github.jvmmw.nif.NiTexturingProperty;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ancestor alpha-property retention for particles (slice W3):
 * {@code NifParticleRules.bind} retained {@code alphaBlend} from
 * the particle node's own NiAlphaProperty only, while upstream
 * collects drawable properties (including NiAlphaProperty,
 * nifloader.cpp:137 @ f4bec41) recursively from the parent first
 * (collectDrawableProperties :123-144), so nearer properties
 * apply last and win in applyDrawableProperties (:2753-2760),
 * applied for particles at :1438-1440 @ f4bec41 -- exactly as
 * geometry flattening already inherits here
 * (NifSceneBuilder.flattenOnto last-wins along the ancestor
 * path). Bind now walks the NiNode ancestor chain (derived from
 * the record list, {@link NifSceneBuilder#ancestorChain}) for
 * alpha independently of the Batch BM texturing walk: own
 * property wins, then the nearest ancestor carrying one,
 * fail-open otherwise. Upstream keeps the channels separate
 * (NiAlphaProperty is a drawable property, :495, never part of
 * applyNodeProperties :788), so an own texturing property must
 * not suppress ancestor alpha, and vice versa. Bind is pure
 * (no GL), so no stub GL is installed; the save/restore pair
 * mirrors ParticleAncestorTextureTest (Batch BK lesson) so a
 * future GL-touching case here cannot leak into other suites.
 */
class ParticleAlphaInheritanceTest {

    // The stub GL installed by ParticleAncestorTextureTest must
    // not leak into other suites sharing the JVM
    // (RainEmitter/grass gate on Gdx.gl null); capture and
    // restore whatever this suite finds, per the BM pattern.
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

    private static NiSourceTexture externalSource(String file) {
        NiSourceTexture s = new NiSourceTexture();
        s.external = true;
        s.file = file;
        return s;
    }

    /** Texturing property: slot0 source index (-1 = no slots), controller index. */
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

    private static NiAlphaProperty alpha(int flags) {
        NiAlphaProperty a = new NiAlphaProperty();
        a.flags = flags;
        return a;
    }

    private static NiParticleSystemController controller() {
        NiParticleSystemController ctrl = new NiParticleSystemController();
        ctrl.lifetime = 2f;
        ctrl.initialSize = 4f;
        return ctrl;
    }

    private static NiParticleNode particleNode() {
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        node.data = -1;
        return node;
    }

    @Test
    void ancestorOnlyAlphaRetainedThroughNesting() {
        // 0 particle (no props), 1 ctrl, 2 parent (no props),
        // 3 grandparent (props [4], children [2]), 4 alpha
        // (blending off). Children: parent->[0].
        NiParticleNode node = particleNode();
        NiNode parent = new NiNode();
        NiNode grandparent = new NiNode();
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(), parent,
            grandparent, alpha(0)));
        parent.children.add(0);
        grandparent.children.add(2);
        grandparent.properties.add(4);

        var chain = NifSceneBuilder.ancestorChain(records, node);
        assertEquals(2, chain.size());
        assertSame(parent, chain.get(0));
        assertSame(grandparent, chain.get(1));

        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertFalse(def.alphaBlend);
        assertEquals("", def.texturePath);
    }

    @Test
    void ownAlphaWinsOverAncestor() {
        // Records: 0 particle (props [2]), 1 ctrl, 2 own alpha
        // (blending on), 3 ancestor (props [4], children [0]),
        // 4 ancestor alpha (blending off).
        NiParticleNode node = particleNode();
        node.properties.add(2);
        NiNode anc = new NiNode();
        anc.children.add(0);
        anc.properties.add(4);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(),
            alpha(NiAlphaProperty.FLAG_BLEND), anc, alpha(0)));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertTrue(def.alphaBlend);
    }

    @Test
    void nearestAncestorAlphaWins() {
        // Records: 0 particle (no props), 1 ctrl, 2 parent
        // (props [4], children [0]), 3 grandparent (props [5],
        // children [2]), 4 parent alpha (blending on),
        // 5 grandparent alpha (blending off).
        NiParticleNode node = particleNode();
        NiNode parent = new NiNode();
        parent.children.add(0);
        parent.properties.add(4);
        NiNode grandparent = new NiNode();
        grandparent.children.add(2);
        grandparent.properties.add(5);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(), parent,
            grandparent, alpha(NiAlphaProperty.FLAG_BLEND), alpha(0)));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertTrue(def.alphaBlend);
    }

    @Test
    void noAlphaAnywhereUnchanged() {
        // Ancestor chain without any alpha property: today's
        // default (alphaBlend true) stands.
        // Records: 0 particle (no props), 1 ctrl, 2 parent
        // (children [0], no props).
        NiParticleNode node = particleNode();
        NiNode parent = new NiNode();
        parent.children.add(0);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(), parent));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertTrue(def.alphaBlend);
        assertEquals("", def.texturePath);
    }

    @Test
    void ownTexturingDoesNotSuppressAncestorAlpha() {
        // Own texturing property (no own alpha): the BM
        // texturing gate must not suppress the alpha walk.
        // Records: 0 particle (props [2]), 1 ctrl, 2 own
        // texturing (slot 3), 3 own source, 4 ancestor
        // (props [5], children [0]), 5 ancestor alpha (off).
        NiParticleNode node = particleNode();
        node.properties.add(2);
        NiNode anc = new NiNode();
        anc.children.add(0);
        anc.properties.add(5);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(),
            texturing(3, -1), externalSource("textures\\own.dds"), anc, alpha(0)));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertEquals("textures\\own.dds", def.texturePath);
        assertFalse(def.alphaBlend);
    }

    @Test
    void ownAlphaDoesNotSuppressAncestorTexturing() {
        // Own alpha property (no own texturing): ancestor
        // texturing still retained, own alpha stands.
        // Records: 0 particle (props [2]), 1 ctrl, 2 own alpha
        // (off), 3 ancestor (props [4], children [0]),
        // 4 ancestor texturing (slot 5), 5 ancestor source.
        NiParticleNode node = particleNode();
        node.properties.add(2);
        NiNode anc = new NiNode();
        anc.children.add(0);
        anc.properties.add(4);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(),
            alpha(0), anc, texturing(5, -1), externalSource("textures\\anc.dds")));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertEquals("textures\\anc.dds", def.texturePath);
        assertFalse(def.alphaBlend);
    }

    @Test
    void ancestorAlphaFoundPastTexturingOnlyAncestor() {
        // Nearest ancestor carries texturing only; the alpha
        // walk continues to the grandparent. Both channels
        // resolve, each from its nearest carrier.
        // Records: 0 particle (no props), 1 ctrl, 2 parent
        // (props [4], children [0]), 3 grandparent (props [6],
        // children [2]), 4 parent texturing (slot 5),
        // 5 parent source, 6 grandparent alpha (off).
        NiParticleNode node = particleNode();
        NiNode parent = new NiNode();
        parent.children.add(0);
        parent.properties.add(4);
        NiNode grandparent = new NiNode();
        grandparent.children.add(2);
        grandparent.properties.add(6);
        List<NifRecord> records = new ArrayList<>(List.of(node, controller(), parent,
            grandparent, texturing(5, -1), externalSource("textures\\parent.dds"),
            alpha(0)));
        NifParticleRules.Definition def = NifParticleRules.bind(records, node);
        assertNotNull(def);
        assertEquals("textures\\parent.dds", def.texturePath);
        assertFalse(def.alphaBlend);
    }
}
