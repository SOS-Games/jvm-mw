package io.github.jvmmw.debug;

import io.github.jvmmw.render.FramePasses;
import io.github.jvmmw.render.SceneNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Headless checks for the render.inspect trace buffer: subtree
 * membership, per-pass counts, per-draw detail lines, the event cap,
 * and the one-shot dump flag.
 */
class RenderInspectProbeTest {

    @AfterEach
    void reset() {
        RenderInspectProbe.clearTrace();
        RenderInspectProbe.consumeDumpRequest();
    }

    private static SceneNode[] tree() {
        SceneNode root = new SceneNode();
        root.name = "root";
        SceneNode child = new SceneNode();
        child.name = "child";
        SceneNode grandchild = new SceneNode();
        grandchild.name = "grandchild";
        root.addChild(child);
        child.addChild(grandchild);
        return new SceneNode[] {root, child, grandchild};
    }

    @Test
    void countsOnlyTracedSubtree() {
        SceneNode[] nodes = tree();
        SceneNode other = new SceneNode();
        RenderInspectProbe.trace(nodes[0], "root");
        RenderInspectProbe.beginFrame();

        assertTrue(RenderInspectProbe.isTraced(nodes[0]));
        assertTrue(RenderInspectProbe.isTraced(nodes[2]));
        assertFalse(RenderInspectProbe.isTraced(other));

        RenderInspectProbe.recordDrawTraced(FramePasses.OPAQUE, 300, "child", "prog=solid tris=100");
        RenderInspectProbe.record(FramePasses.ALPHA, 30, nodes[2]);
        RenderInspectProbe.record(FramePasses.OPAQUE, 300, other);

        RenderInspectProbe.Snapshot snapshot = RenderInspectProbe.snapshot();
        assertEquals(1, snapshot.draws()[FramePasses.OPAQUE]);
        assertEquals(100, snapshot.tris()[FramePasses.OPAQUE]);
        assertEquals(1, snapshot.draws()[FramePasses.ALPHA]);
        assertEquals(10, snapshot.tris()[FramePasses.ALPHA]);
        assertEquals(1, snapshot.events().size());
        assertEquals(FramePasses.OPAQUE, snapshot.events().get(0).pass());
        assertEquals("child", snapshot.events().get(0).node());
        assertEquals("prog=solid tris=100", snapshot.events().get(0).detail());
    }

    @Test
    void beginFrameResetsAndCapsEvents() {
        SceneNode[] nodes = tree();
        RenderInspectProbe.trace(nodes[0], "root");
        long first = RenderInspectProbe.snapshot().frame();
        RenderInspectProbe.beginFrame();
        assertEquals(first + 1, RenderInspectProbe.snapshot().frame());

        for (int i = 0; i < RenderInspectProbe.MAX_EVENTS + 5; i++) {
            RenderInspectProbe.recordDrawTraced(FramePasses.SHADOW, 3, "root", "d" + i);
        }
        RenderInspectProbe.Snapshot capped = RenderInspectProbe.snapshot();
        assertEquals(RenderInspectProbe.MAX_EVENTS, capped.events().size());
        assertEquals(5, capped.droppedEvents());
        assertEquals(RenderInspectProbe.MAX_EVENTS + 5, capped.draws()[FramePasses.SHADOW]);

        RenderInspectProbe.beginFrame();
        RenderInspectProbe.Snapshot reset = RenderInspectProbe.snapshot();
        assertEquals(0, reset.draws()[FramePasses.SHADOW]);
        assertEquals(0, reset.events().size());
        assertEquals(0, reset.droppedEvents());
    }

    @Test
    void untracedIgnoresRecordsAndDumpIsOneShot() {
        SceneNode[] nodes = tree();
        // Zero counters left by earlier tests, then drop the trace.
        RenderInspectProbe.trace(nodes[0], "root");
        RenderInspectProbe.beginFrame();
        RenderInspectProbe.clearTrace();
        RenderInspectProbe.record(FramePasses.OPAQUE, 300, nodes[1]);
        assertEquals(0, RenderInspectProbe.snapshot().draws()[FramePasses.OPAQUE]);

        RenderInspectProbe.requestDump();
        assertTrue(RenderInspectProbe.consumeDumpRequest());
        assertFalse(RenderInspectProbe.consumeDumpRequest());
    }
}
