package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;

import io.github.jvmmw.esm.PluginLoadOrder;
import io.github.sosgames.engine.ui.UiTestSupport;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Load-order window shell: rows seed from the provider, toggle
 * and move clicks report the full new enabled order through the
 * listener, and Close pops through {@code onCloseRequest}.
 * Visual layout beyond on-stage presence is unverified
 * headlessly.
 */
class LoadOrderScreenTest {

    private static PluginLoadOrder.Plugin plugin(String name, String... masters) {
        return new PluginLoadOrder.Plugin(name, List.of(masters));
    }

    private static TextButton nthButton(LoadOrderScreen screen, String text, int index) {
        return UiTestSupport.findAll(screen.root(), TextButton.class).stream()
            .filter(b -> text.equals(b.getText().toString()))
            .skip(index)
            .findFirst()
            .orElseThrow(() -> new AssertionError("no button " + text + " #" + index));
    }

    @Test
    void toggleAndMoveReportNewEnabledOrder() {
        Skin skin = UiTestSupport.testSkin();
        LoadOrderScreen screen = new LoadOrderScreen(skin, null, null);
        List<PluginLoadOrder.Plugin> plugins = List.of(
            plugin("Morrowind.esm"),
            plugin("Tribunal.esm", "Morrowind.esm"),
            plugin("Mod.esp", "Tribunal.esm"));
        screen.setProvider(new LoadOrderScreen.Provider() {
            @Override
            public List<PluginLoadOrder.Plugin> plugins() {
                return plugins;
            }

            @Override
            public Set<String> enabled() {
                return null; // all enabled
            }
        });
        AtomicReference<List<String>> reported = new AtomicReference<>();
        AtomicBoolean closed = new AtomicBoolean();
        screen.setListener(new LoadOrderScreen.Listener() {
            @Override
            public void onCloseRequest() {
                closed.set(true);
            }

            @Override
            public void onOrderChanged(List<String> enabledContentNames) {
                reported.set(enabledContentNames);
            }
        });
        screen.open();
        UiTestSupport.layout(screen);

        UiTestSupport.assertButtonsOnStage(screen, "load order",
            "[x] Morrowind.esm", "[x] Mod.esp", "Up", "Down", "Close");
        assertEquals(List.of("Morrowind.esm", "Tribunal.esm", "Mod.esp"),
            screen.enabledContentNames());

        // Disable Tribunal: Mod stays enabled (its master now missing is the status warning).
        UiTestSupport.click(UiTestSupport.button(screen.root(), "[x] Tribunal.esm"));
        assertEquals(List.of("Morrowind.esm", "Mod.esp"), reported.get());
        assertFalse(screen.isEnabled("Tribunal.esm"));
        UiTestSupport.click(UiTestSupport.button(screen.root(), "[ ] Tribunal.esm"));
        assertEquals(List.of("Morrowind.esm", "Tribunal.esm", "Mod.esp"), reported.get());

        // Move Mod (third row) up past Tribunal.
        UiTestSupport.click(nthButton(screen, "Up", 2));
        assertEquals(List.of("Morrowind.esm", "Mod.esp", "Tribunal.esm"), reported.get());
        assertEquals(reported.get(), screen.enabledContentNames());

        // Repair restores masters-first over the enabled rows.
        UiTestSupport.click(UiTestSupport.button(screen.root(), "Repair order"));
        assertEquals(List.of("Morrowind.esm", "Tribunal.esm", "Mod.esp"), reported.get());

        UiTestSupport.click(UiTestSupport.button(screen.root(), "Close"));
        assertTrue(closed.get());
    }

    @Test
    void emptyProviderShowsPlaceholderRow() {
        Skin skin = UiTestSupport.testSkin();
        LoadOrderScreen screen = new LoadOrderScreen(skin, null, null);
        screen.open();
        UiTestSupport.layout(screen);
        assertTrue(screen.enabledContentNames().isEmpty());
        UiTestSupport.assertButtonsOnStage(screen, "load order empty", "Close");
    }
}
