package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spell-service screens with hand-seated listeners, the same shape
 * the app wiring uses: travel rows, merchant repair rows, spell
 * buying rows, and editor pick forwarding.
 */
class UiSpellServicesTest {

    @Test
    void travelRowClickFiresOnTravel() {
        Skin skin = UiTestSupport.testSkin();
        TravelScreen screen = new TravelScreen(skin, null, null);
        AtomicReference<TravelScreen.Destination> picked = new AtomicReference<>();
        screen.setListener(new TravelScreen.Listener() {
            @Override
            public void onTravel(TravelScreen.Destination destination) {
                picked.set(destination);
            }

            @Override
            public void onCloseRequest() {
            }
        });
        TravelScreen.Destination first =
            new TravelScreen.Destination("0", "Seyda Neen, Dock", 40, 3);
        TravelScreen.Destination second =
            new TravelScreen.Destination("1", "Ebonheart, Dock", 120, 9);
        screen.show(List.of(first, second), 200);
        UiTestSupport.layout(screen);

        UiTestSupport.click(UiTestSupport.button(screen.root(),
            TravelScreen.destinationLine(second)));

        assertNotNull(picked.get());
        assertEquals("1", picked.get().id());
        assertEquals(120, picked.get().price());
        assertEquals(9, picked.get().hours());
    }

    @Test
    void merchantRepairRowClickFiresOnRepairItem() {
        Skin skin = UiTestSupport.testSkin();
        MerchantRepairScreen screen = new MerchantRepairScreen(skin, null, null);
        AtomicReference<String> pickedId = new AtomicReference<>();
        AtomicReference<Integer> pickedPrice = new AtomicReference<>();
        screen.setBarterOffer(base -> base);
        screen.setListener(new MerchantRepairScreen.Listener() {
            @Override
            public void onCloseRequest() {
            }

            @Override
            public void onRepairItem(String itemId, int price) {
                pickedId.set(itemId);
                pickedPrice.set(price);
            }
        });
        screen.open(List.of(
            new MerchantRepairScreen.DamagedRow("iron sword", "Iron Sword", 10, 100, 50),
            new MerchantRepairScreen.DamagedRow("full sword", "Full Sword", 100, 100, 50)), 500);
        UiTestSupport.layout(screen);

        String rowText = UiTestSupport.buttonTexts(screen.root()).stream()
            .filter(text -> text.contains("Iron Sword")).findFirst().orElse(null);
        assertNotNull(rowText, "damaged row button not found");
        UiTestSupport.click(UiTestSupport.button(screen.root(), rowText));

        assertEquals("iron sword", pickedId.get());
        assertNotNull(pickedPrice.get());
        assertTrue(pickedPrice.get() > 0);
    }

    @Test
    void spellBuyingRowClickFiresOnBuySpell() {
        Skin skin = UiTestSupport.testSkin();
        SpellBuyingScreen screen = new SpellBuyingScreen(skin, null, null);
        AtomicReference<String> pickedId = new AtomicReference<>();
        screen.setListener(new SpellBuyingScreen.Listener() {
            @Override
            public void onCloseRequest() {
            }

            @Override
            public void onBuySpell(String spellId, int price) {
                pickedId.set(spellId);
            }
        });
        EsmSpell spell = new EsmSpell();
        spell.id = "test_flame";
        spell.name = "Test Flame";
        spell.type = EsmSpell.TYPE_SPELL;
        screen.open(List.of(spell), new EsmMagicEffect[0], 500);
        UiTestSupport.layout(screen);

        String rowText = UiTestSupport.buttonTexts(screen.root()).stream()
            .filter(text -> text.contains("Test Flame")).findFirst().orElse(null);
        assertNotNull(rowText, "spell row button not found");
        UiTestSupport.click(UiTestSupport.button(screen.root(), rowText));

        assertEquals("test_flame", pickedId.get());
    }

    @Test
    void spellCreationForwardsEditorPicks() throws Exception {
        Skin skin = UiTestSupport.testSkin();
        SpellCreationScreen screen = new SpellCreationScreen(skin, null, null);
        AtomicReference<Integer> pickedEffect = new AtomicReference<>();
        screen.setEffectPickListener(new SpellCreationScreen.EffectPickListener() {
            @Override
            public void onSkillPick(int effectId) {
                pickedEffect.set(effectId);
            }

            @Override
            public void onAttributePick(int effectId) {
            }
        });
        // Fire the host-internal editor listener the way the widget does.
        Field editorField = SpellCreationScreen.class.getDeclaredField("editor");
        editorField.setAccessible(true);
        EffectEditorWidget editor = (EffectEditorWidget) editorField.get(screen);
        Field listenerField = EffectEditorWidget.class.getDeclaredField("listener");
        listenerField.setAccessible(true);
        EffectEditorWidget.Listener widgetListener =
            (EffectEditorWidget.Listener) listenerField.get(editor);
        assertNotNull(widgetListener);
        widgetListener.onSkillPickRequested(42);

        assertEquals(42, pickedEffect.get());
    }
}
