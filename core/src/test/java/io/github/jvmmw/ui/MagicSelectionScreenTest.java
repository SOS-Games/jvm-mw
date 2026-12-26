package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.ui.Label;

import io.github.sosgames.engine.ui.UiTestSupport;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Magic picker shell: spell rows report {@code onPicked}, enchanted
 * item rows report {@code onItemPicked}, the legacy spell-only
 * {@code show} still works, and empty feeds show the combined
 * placeholder. Visual layout beyond on-stage presence is
 * unverified headlessly.
 */
class MagicSelectionScreenTest {

    private static final class Recorder implements MagicSelectionScreen.Listener {
        final AtomicReference<MagicSelectionScreen.SpellOption> spell = new AtomicReference<>();
        final AtomicReference<MagicSelectionScreen.ItemOption> item = new AtomicReference<>();
        final AtomicBoolean cancelled = new AtomicBoolean();

        @Override
        public void onPicked(MagicSelectionScreen.SpellOption picked) {
            spell.set(picked);
        }

        @Override
        public void onItemPicked(MagicSelectionScreen.ItemOption picked) {
            item.set(picked);
        }

        @Override
        public void onCancel() {
            cancelled.set(true);
        }
    }

    private static MagicSelectionScreen screenWith(Recorder recorder) {
        MagicSelectionScreen screen = new MagicSelectionScreen(UiTestSupport.testSkin(), null, null);
        screen.setListener(recorder);
        return screen;
    }

    @Test
    void spellRowReportsSpellCallbackAndItemRowReportsItemCallback() {
        Recorder recorder = new Recorder();
        MagicSelectionScreen screen = screenWith(recorder);
        screen.show(
            List.of(new MagicSelectionScreen.SpellOption("fireball", "Fireball")),
            List.of(new MagicSelectionScreen.ItemOption("amulet_fire", "Amulet of Fire")));
        UiTestSupport.layout(screen);

        UiTestSupport.click(UiTestSupport.button(screen.root(), "Amulet of Fire"));
        assertEquals(new MagicSelectionScreen.ItemOption("amulet_fire", "Amulet of Fire"), recorder.item.get());
        assertNull(recorder.spell.get(), "item click must not report a spell pick");

        UiTestSupport.click(UiTestSupport.button(screen.root(), "Fireball"));
        assertEquals(new MagicSelectionScreen.SpellOption("fireball", "Fireball"), recorder.spell.get());
    }

    @Test
    void legacyShowStillReportsSpellCallback() {
        Recorder recorder = new Recorder();
        MagicSelectionScreen screen = screenWith(recorder);
        screen.show(List.of(new MagicSelectionScreen.SpellOption("heal", "Heal")));
        UiTestSupport.layout(screen);

        UiTestSupport.click(UiTestSupport.button(screen.root(), "Heal"));
        assertEquals(new MagicSelectionScreen.SpellOption("heal", "Heal"), recorder.spell.get());
        assertNull(recorder.item.get(), "spell-only feed must not report an item pick");
    }

    @Test
    void emptyBothListsShowsPlaceholder() {
        Recorder recorder = new Recorder();
        MagicSelectionScreen screen = screenWith(recorder);
        screen.show(List.of(), List.of());
        UiTestSupport.layout(screen);

        assertTrue(UiTestSupport.findAll(screen.root(), Label.class).stream()
                .anyMatch(label -> label.getText().toString().contains("No spells or enchanted items")),
            "empty feeds must show the combined placeholder");
        UiTestSupport.assertButtonsOnStage(screen, "magic selection empty", "Cancel");

        UiTestSupport.click(UiTestSupport.button(screen.root(), "Cancel"));
        assertTrue(recorder.cancelled.get(), "cancel must still report onCancel");
    }
}
