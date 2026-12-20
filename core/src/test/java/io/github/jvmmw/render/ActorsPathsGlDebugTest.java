package io.github.jvmmw.render;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
class ActorsPathsGlDebugTest {
    @BeforeEach
    void hideFixture() {
        ActorsPathsGlDebug.visible = false;
    }

    @AfterEach
    void hideAfter() {
        ActorsPathsGlDebug.visible = false;
    }

    private static ActorsPathsDebug enabledSource() {
        var source = new ActorsPathsDebug(true);
        source.update(new Object(), new Object(), new float[0], 0, 0, 0, 1, 1, 1,
            ActorsPathsDebug.ShapeType.CYLINDER, 1, 1, 1, 4f);
        return source;
    }

    @Test
    void hiddenAttachAndRefreshBuildNothing() {
        var adapter = new ActorsPathsGlDebug(enabledSource());
        SceneNode cellRoot = new SceneNode();
        assertFalse(ActorsPathsGlDebug.visible);
        assertNull(adapter.attach(cellRoot));
        assertFalse(adapter.attached());
        assertEquals(0, cellRoot.children.size());
        assertFalse(adapter.refreshIfChanged(cellRoot));
        assertFalse(adapter.attached());
    }

    @Test
    void refreshWithoutAttachIsFalseEvenWhenVisible() {
        ActorsPathsGlDebug.visible = true;
        var adapter = new ActorsPathsGlDebug(enabledSource());
        assertFalse(adapter.refreshIfChanged(new SceneNode()));
        assertFalse(adapter.attached());
    }

    @Test
    void toggleVisibleFlipsStaticFlag() {
        assertTrue(ActorsPathsGlDebug.toggleVisible());
        assertTrue(ActorsPathsGlDebug.visible);
        assertFalse(ActorsPathsGlDebug.toggleVisible());
        assertFalse(ActorsPathsGlDebug.visible);
    }

    @Test
    void nullSourceCreatesUsableSource() {
        var adapter = new ActorsPathsGlDebug(null);
        assertNotNull(adapter.source());
        assertFalse(adapter.attached());
        // Hidden: no GL touched, no exception.
        assertNull(adapter.attach(new SceneNode()));
        adapter.detach();
        assertFalse(adapter.attached());
    }

    @Test
    void detachWithoutAttachIsSafe() {
        var adapter = new ActorsPathsGlDebug(enabledSource());
        adapter.detach();
        assertFalse(adapter.attached());
    }

}
