package io.github.jvmmw.render;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Headless adapter state only: MeshGpu construction needs a GL context,
 * so these tests run with visible=false (plus guard checks that must
 * not touch GL) and never attach successfully.
 */
class RecastMeshGlDebugTest {
    @BeforeEach
    void hideFixture() {
        RecastMeshGlDebug.visible = false;
    }

    @AfterEach
    void hideAfter() {
        RecastMeshGlDebug.visible = false;
    }

    private static RecastMeshDebug enabledSource() {
        var source = new RecastMeshDebug(true);
        source.update(List.of(new RecastMeshDebug.TileInput(0, 0, 1, 0,
            new float[] {0, 0, 0, 2, 0, 0, 0, 2, 0}, new int[] {0, 1, 2}, List.of(), 10f, 90f)));
        return source;
    }

    @Test
    void hiddenAttachAndRefreshBuildNothing() {
        var adapter = new RecastMeshGlDebug(enabledSource());
        SceneNode cellRoot = new SceneNode();
        assertFalse(RecastMeshGlDebug.visible);
        assertNull(adapter.attach(cellRoot));
        assertFalse(adapter.attached());
        assertEquals(0, cellRoot.children.size());
        assertFalse(adapter.refreshIfChanged(cellRoot));
        assertFalse(adapter.attached());
    }

    @Test
    void refreshWithoutAttachIsFalseEvenWhenVisible() {
        RecastMeshGlDebug.visible = true;
        var adapter = new RecastMeshGlDebug(enabledSource());
        assertFalse(adapter.refreshIfChanged(new SceneNode()));
        assertFalse(adapter.attached());
    }

    @Test
    void toggleVisibleFlipsStaticFlag() {
        assertTrue(RecastMeshGlDebug.toggleVisible());
        assertTrue(RecastMeshGlDebug.visible);
        assertFalse(RecastMeshGlDebug.toggleVisible());
        assertFalse(RecastMeshGlDebug.visible);
    }

    @Test
    void nullSourceCreatesUsableSource() {
        var adapter = new RecastMeshGlDebug(null);
        assertNotNull(adapter.source());
        assertFalse(adapter.attached());
        // Hidden: no GL touched, no exception.
        assertNull(adapter.attach(new SceneNode()));
        adapter.detach();
        assertFalse(adapter.attached());
    }

    @Test
    void detachWithoutAttachIsSafe() {
        var adapter = new RecastMeshGlDebug(enabledSource());
        adapter.detach();
        assertFalse(adapter.attached());
    }
}
