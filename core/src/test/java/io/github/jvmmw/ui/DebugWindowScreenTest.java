package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import io.github.sosgames.engine.ui.UiTestSupport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertTrue;

class DebugWindowScreenTest {

    @Test
    void tabsReadProvidersAndCloseRunsAction() {
        Skin skin = UiTestSupport.testSkin();
        DebugWindowScreen screen = new DebugWindowScreen(skin, null, null);
        screen.setLogProvider(() -> List.of("JVM-MW: hello log"));
        screen.setProfilerProvider(() -> List.of("update cpu 1.23"));
        AtomicBoolean closed = new AtomicBoolean(false);
        screen.setCloseAction(() -> closed.set(true));

        screen.show();
        UiTestSupport.layout(screen);
        assertTrue(UiScreensTest.labelTextContains(screen, "hello log"), "log line not shown");

        UiTestSupport.click(UiTestSupport.button(screen.root(), "Bullet Profiler"));
        UiTestSupport.layout(screen);
        assertTrue(UiScreensTest.labelTextContains(screen, "update cpu 1.23"), "profiler row not shown");

        UiTestSupport.click(UiTestSupport.button(screen.root(), "Close"));
        assertTrue(closed.get(), "close action did not run");
    }
}
