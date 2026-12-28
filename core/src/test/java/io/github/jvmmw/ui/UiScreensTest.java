package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import io.github.sosgames.engine.ui.CountDialog;

import io.github.sosgames.engine.ui.UiScreen;

import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;

import io.github.jvmmw.esm.BookFormatter;
import io.github.jvmmw.esm.BookTypeset;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemModel;
import io.github.jvmmw.esm.JournalBooks;
import io.github.jvmmw.esm.JournalModel;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Layout and interaction contracts for the wired windows: every
 * named control exists, sits inside the stage with positive size,
 * and reports clicks through its Listener as the game expects.
 */
class UiScreensTest {

    /** Fixed-metric measurer stand-in (6px per char, 14px lines). */
    static final class FakeMeasurer implements BookFormatter.BlockMeasurer,
        BookTypeset.Measurer, BookTypeset.FontResolver,
        BookFormatter.ImageResolver, BookFormatter.FaceResolver {
        @Override
        public int advance(String font, int codePoint) {
            return 6;
        }

        @Override
        public int fontHeight(String font) {
            return 14;
        }

        @Override
        public int textHeight(String text, String font, int pageWidth) {
            return lines(text, pageWidth) * 14;
        }

        @Override
        public int[] lineWidths(String text, String font, int pageWidth) {
            int[] widths = new int[lines(text, pageWidth)];
            java.util.Arrays.fill(widths, Math.min(pageWidth, text.length() * 6));
            return widths;
        }

        // Greedy word wrap at 6px/char, so formatter blocks carry
        // the breaks the book screen paints line by line.
        @Override
        public java.util.List<String> wrappedLines(String text, String font, int pageWidth) {
            java.util.List<String> out = new java.util.ArrayList<>();
            int maxChars = Math.max(1, pageWidth / 6);
            for (String paragraph : text.split("\n", -1)) {
                if (paragraph.isEmpty()) {
                    out.add("");
                    continue;
                }
                StringBuilder current = null;
                for (String word : paragraph.split(" ", -1)) {
                    if (current == null) {
                        current = new StringBuilder(word);
                    } else if (current.length() + 1 + word.length() <= maxChars) {
                        current.append(' ').append(word);
                    } else {
                        out.add(current.toString());
                        current = new StringBuilder(word);
                    }
                }
                out.add(current.toString());
            }
            return out;
        }

        @Override
        public int lineHeight() {
            return 14;
        }

        @Override
        public boolean exists(String path) {
            // Serves FontResolver (needs true) and ImageResolver;
            // these tests use plain text, so no image lookups happen.
            return true;
        }

        @Override
        public String correctBookartPath(String path, int width, int height) {
            return path;
        }

        @Override
        public String fontForFace(String face) {
            return "DefaultFont";
        }

        private static int lines(String text, int pageWidth) {
            return Math.max(1, (int) Math.ceil(text.length() * 6.0 / Math.max(1, pageWidth)));
        }
    }

    static final FakeMeasurer FAKE = new FakeMeasurer();

    private static ItemModel.ItemStack stack(String id, String rec, int count) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = rec;
        obj.name = id;
        return new ItemModel.ItemStack(obj, null, count, false);
    }

    static boolean labelTextContains(UiScreen screen, String needle) {
        // Typeset text arrives as many small run labels, so join them
        // and compare whitespace-free (runs split mid-phrase).
        StringBuilder joined = new StringBuilder();
        for (com.badlogic.gdx.scenes.scene2d.Actor actor : UiTestSupport.all(screen.root())) {
            if (actor instanceof Label label) {
                joined.append(label.getText());
            }
        }
        String flat = joined.toString().replaceAll("\\s+", "");
        return flat.contains(needle.replaceAll("\\s+", ""));
    }

    @Test
    void countDialogLayoutAndOkReportsSliderCount() {
        Skin skin = UiTestSupport.testSkin();
        CountDialog dialog = new CountDialog(skin, null, null);
        AtomicInteger okCount = new AtomicInteger(-1);
        dialog.setListener(new CountDialog.Listener() {
            @Override
            public void onOkClicked(int count) {
                okCount.set(count);
            }

            @Override
            public void onCancelClicked() {
            }
        });
        dialog.openCountDialog("iron sword", "How many?", 10);
        UiTestSupport.layout(dialog);

        UiTestSupport.assertButtonsOnStage(dialog, "count dialog", "OK", "Cancel");
        UiTestSupport.assertTypePresent(dialog, TextField.class, "count dialog field");

        // The slider is 0-based; setCount(4) puts it at 3 and the field at "4".
        dialog.setCount(4);
        TextField field = UiTestSupport.findAll(dialog.root(), TextField.class).get(0);
        assertEquals("4", field.getText());
        assertEquals(4, dialog.currentCount());

        UiTestSupport.click(UiTestSupport.button(dialog.root(), "OK"));
        assertEquals(4, okCount.get());
    }

    @Test
    void inventoryCellsAreOnStageAndClickable() {
        Skin skin = UiTestSupport.testSkin();
        InventoryWindow window = new InventoryWindow(skin, null, null, null);
        AtomicReference<ItemModel.ItemStack> used = new AtomicReference<>();
        AtomicReference<String> slot = new AtomicReference<>();
        window.setListener(new InventoryWindow.Listener() {
            @Override
            public void onCloseRequest() {
            }

            @Override
            public void onUseEquip(ItemModel.ItemStack stack, int count) {
                // A plain click equips/uses at once.
                used.set(stack);
            }

            @Override
            public void onDropItem(ItemModel.ItemStack stack, int count) {
            }

            @Override
            public void onTransferItem(ItemModel.ItemStack stack, int count) {
            }

            @Override
            public void onSellItem(ItemModel.ItemStack stack, int count) {
            }

            @Override
            public void onDragItem(ItemModel.ItemStack stack, int count) {
            }

            @Override
            public void onSlotClicked(String slotLabel) {
                slot.set(slotLabel);
            }
        });

        window.updatePlayer(List.of(stack("iron sword", "WEAP", 1)),
            List.of(new InventoryWindow.WornSlot("cuirass", "Iron Cuirass")), 10, 100, 5);
        UiTestSupport.layout(window);

        // No Close button: the OpenMW inventory window has none
        // (openmw_inventory_window.layout @ f4bec41); Tab/Esc pops it.
        UiTestSupport.assertTypePresent(window, ScrollPane.class, "inventory scroll");
        List<ItemWidget> cells = UiTestSupport.findAll(window.root(), ItemWidget.class);
        assertFalse(cells.isEmpty(), "inventory: no item cells");
        UiTestSupport.assertOnStage(window.root(), cells.get(0), "inventory first cell");

        UiTestSupport.tap(cells.get(0));
        assertEquals("iron sword", used.get() == null ? null : used.get().recordId);

        // No worn-item list (the OpenMW avatar box shows the preview,
        // not text buttons); onSlotClicked stays callable for callers.
        window.onSlotClicked("cuirass: Iron Cuirass");
        assertEquals("cuirass: Iron Cuirass", slot.get());
    }

    @Test
    void characterSheetShowsLines() {
        Skin skin = UiTestSupport.testSkin();
        CharacterScreen screen = new CharacterScreen(skin, null, null);
        screen.setListener(() -> {
        });
        screen.show(List.of("Attributes", "Strength 40"), skin);
        UiTestSupport.layout(screen);

        // No Close button: the OpenMW stats window has none
        // (openmw_stat_window.layout @ f4bec41); Esc/C pops it.
        assertTrue(labelTextContains(screen, "Strength 40"), "character: stats line not shown");
    }

    @Test
    void containerLootCellsTakeAllAndClose() {
        Skin skin = UiTestSupport.testSkin();
        ContainerWindow window = new ContainerWindow(skin, null, null, null);
        AtomicReference<ItemModel.ItemStack> taken = new AtomicReference<>();
        AtomicBoolean takeAll = new AtomicBoolean(false);
        AtomicBoolean closed = new AtomicBoolean(false);
        window.setListener(new ContainerWindow.Listener() {
            @Override
            public void onCloseRequest() {
                closed.set(true);
            }

            @Override
            public void onPaneClosed() {
            }

            @Override
            public void onTakeItem(ItemModel.ItemStack stack, int count) {
                taken.set(stack);
            }

            @Override
            public void onDragItem(ItemModel.ItemStack stack, int count) {
                taken.set(stack);
            }

            @Override
            public void onTakeAll() {
                takeAll.set(true);
            }

            @Override
            public void onDisposeCorpse() {
            }
        });
        window.show("Barrel", List.of(stack("iron sword", "WEAP", 1)),
            ContainerWindow.Mode.Loot, false);
        UiTestSupport.layout(window);

        UiTestSupport.assertButtonsOnStage(window, "container", "Take All", "Close");
        UiTestSupport.assertTypePresent(window, ScrollPane.class, "container scroll");
        assertTrue(labelTextContains(window, "Barrel"), "container: heading not shown");
        List<ItemWidget> cells = UiTestSupport.findAll(window.root(), ItemWidget.class);
        assertFalse(cells.isEmpty(), "container: no item cells");

        UiTestSupport.tap(cells.get(0));
        assertEquals("iron sword", taken.get() == null ? null : taken.get().recordId);

        UiTestSupport.click(UiTestSupport.button(window.root(), "Take All"));
        assertTrue(takeAll.get());
        UiTestSupport.click(UiTestSupport.button(window.root(), "Close"));
        assertTrue(closed.get());
    }

    @Test
    void barterRowsPilesOfferAndCancel() {
        Skin skin = UiTestSupport.testSkin();
        BarterScreen barter = new BarterScreen(skin, null, null);
        AtomicInteger bought = new AtomicInteger(-1);
        AtomicBoolean offered = new AtomicBoolean(false);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        barter.setListener(new BarterScreen.Listener() {
            @Override
            public void onBuyRow(int index) {
                bought.set(index);
            }

            @Override
            public void onSellRow(int index) {
            }

            @Override
            public void onPileRow(boolean buying, int index) {
            }

            @Override
            public void onOffer() {
                offered.set(true);
            }

            @Override
            public void onCancel() {
                cancelled.set(true);
            }

            @Override
            public void onPaneClosed() {
            }
        });
        barter.show("Sellus Gravius",
            List.of("Iron Sword - 100"), List.of("Bread - 5"),
            List.of(), List.of(),
            "Gold: 10", "Gold: 50", "Balance: 0", "", skin);
        UiTestSupport.layout(barter);

        UiTestSupport.assertButtonsOnStage(barter, "barter", "Offer", "Cancel");
        TextButton stockRow = UiTestSupport.findAll(barter.root(), TextButton.class).stream()
            .filter(b -> String.valueOf(b.getText()).contains("Iron Sword"))
            .findFirst().orElse(null);
        assertNotNull(stockRow, "barter: stock row not a button");
        UiTestSupport.assertOnStage(barter.root(), stockRow, "barter stock row");

        UiTestSupport.click(stockRow);
        assertEquals(0, bought.get());
        UiTestSupport.click(UiTestSupport.button(barter.root(), "Offer"));
        assertTrue(offered.get());
        UiTestSupport.click(UiTestSupport.button(barter.root(), "Cancel"));
        assertTrue(cancelled.get());
    }

    @Test
    void dialogueTopicsServicesPersuasionAndGoodbye() {
        Skin skin = UiTestSupport.testSkin();
        DialogueWindowScreen dialogue = new DialogueWindowScreen(skin, null, null,
            null, null, FAKE, FAKE, "DefaultFont", null);
        AtomicReference<String> topic = new AtomicReference<>();
        AtomicReference<DialogueWindowScreen.Service> service = new AtomicReference<>();
        AtomicReference<PersuasionScreen.Action> persuasion = new AtomicReference<>();
        AtomicBoolean goodbye = new AtomicBoolean(false);
        dialogue.setListener(new DialogueWindowScreen.Listener() {
            @Override
            public void onTopicActivated(String topicId) {
                topic.set(topicId);
            }

            @Override
            public void onChoiceActivated(int choiceId) {
            }

            @Override
            public void onGoodbyeActivated() {
                goodbye.set(true);
            }

            @Override
            public void onCloseRequest() {
                // The Goodbye button exits through here (onByeClicked).
                goodbye.set(true);
            }

            @Override
            public void onServiceSelected(DialogueWindowScreen.Service selected) {
                service.set(selected);
            }

            @Override
            public void onPersuasionAction(PersuasionScreen.Action action) {
                persuasion.set(action);
            }

            @Override
            public void onPaneClosed() {
            }
        });
        dialogue.setProvider(new DialogueWindowScreen.Provider() {
            @Override
            public List<String> availableTopics() {
                return List.of("my papers", "Seyda Neen");
            }

            @Override
            public int derivedDisposition() {
                return 66;
            }

            @Override
            public int playerGold() {
                return 250;
            }
        });
        int services = DialogueWindowScreen.NPC_ALL_ITEMS | DialogueWindowScreen.NPC_SPELLS;
        dialogue.openConversation("Sellus Gravius",
            new DialogueWindowScreen.ActorServices(services, true, false, false),
            "", "");
        // The manager emits the greeting as a response, as in game.
        dialogue.addResponse("Greeting", "Welcome to Seyda Neen.");
        UiTestSupport.layout(dialogue);
        dialogue.onFrame(0.016f); // history renders on the frame tick

        UiTestSupport.assertButtonsOnStage(dialogue, "dialogue",
            "Persuasion", "Barter", "Spells", "Goodbye", "my papers", "Seyda Neen");
        UiTestSupport.assertTypePresent(dialogue, ScrollPane.class, "dialogue history scroll");
        assertTrue(labelTextContains(dialogue, "Sellus Gravius"), "dialogue: heading missing");
        assertTrue(labelTextContains(dialogue, "Welcome to Seyda Neen."),
            "dialogue: greeting missing");

        UiTestSupport.click(UiTestSupport.button(dialogue.root(), "my papers"));
        assertEquals("my papers", topic.get());

        UiTestSupport.click(UiTestSupport.button(dialogue.root(), "Barter"));
        assertEquals(DialogueWindowScreen.Service.BARTER, service.get());

        // Persuasion opens its nested dialog; an action button reports back.
        UiTestSupport.click(UiTestSupport.button(dialogue.root(), "Persuasion"));
        PersuasionScreen nested = dialogue.persuasion();
        UiTestSupport.layout(nested);
        assertTrue(UiTestSupport.hasButton(nested.root(), "Cancel"),
            "persuasion: Cancel missing");
        TextButton admire = UiTestSupport.findAll(nested.root(), TextButton.class).stream()
            .filter(b -> String.valueOf(b.getText()).toLowerCase(java.util.Locale.ROOT).contains("admire"))
            .findFirst().orElse(null);
        assertNotNull(admire, "persuasion: Admire button missing");
        UiTestSupport.click(admire);
        assertEquals(PersuasionScreen.Action.ADMIRE, persuasion.get());

        UiTestSupport.click(UiTestSupport.button(dialogue.root(), "Goodbye"));
        assertTrue(goodbye.get());
    }

    @Test
    void journalShowsQuestAndClose() {
        Skin skin = UiTestSupport.testSkin();
        JournalModel model = new JournalModel(
            List.of(new JournalModel.StampedEntry("mwtest", "info1", 3, 5, 12, "Do the thing.")),
            List.of(new JournalModel.QuestInfo("mwtest", "Test Quest", false, Set.of("info1"))),
            List.of(), List.of(), name -> name, form -> form);
        BookTypeset.Colour black = new BookTypeset.Colour(0f, 0f, 0f);
        JournalBooks books = new JournalBooks(model, false, 16, FAKE, FAKE, "DefaultFont",
            new JournalBooks.LinkColours(black, black, black, black, black, black),
            month -> "Month" + month, "Day");
        JournalWindowScreen journal = new JournalWindowScreen(skin, null, null,
            BookWindowScreen.SoundHook.NO_OP, true);
        AtomicBoolean closed = new AtomicBoolean(false);
        journal.setListener(() -> closed.set(true));
        journal.open(books, model, false);
        UiTestSupport.layout(journal);

        UiTestSupport.assertButtonsOnStage(journal, "journal", "Close");
        assertTrue(labelTextContains(journal, "Test Quest")
                || labelTextContains(journal, "Do the thing."),
            "journal: entry text missing");

        UiTestSupport.click(UiTestSupport.button(journal.root(), "Close"));
        assertTrue(closed.get());
    }

    @Test
    void journalTopicsOpenEntry() {
        Skin skin = UiTestSupport.testSkin();
        JournalModel model = new JournalModel(
            List.of(), List.of(),
            List.of(new JournalModel.TopicInfo("background", "Background")),
            List.of(new JournalModel.TopicEntryRecord("background", "Sellus Gravius",
                "Sellus told you about his background.")),
            name -> name, form -> form);
        BookTypeset.Colour black = new BookTypeset.Colour(0f, 0f, 0f);
        JournalBooks books = new JournalBooks(model, false, 16, FAKE, FAKE, "DefaultFont",
            new JournalBooks.LinkColours(black, black, black, black, black, black),
            month -> "Month" + month, "Day");
        JournalWindowScreen journal = new JournalWindowScreen(skin, null, null,
            BookWindowScreen.SoundHook.NO_OP, true);
        journal.setListener(() -> { });
        journal.open(books, model, false);
        UiTestSupport.layout(journal);
        journal.openTopic("background");
        UiTestSupport.layout(journal);
        assertTrue(labelTextContains(journal, "about his background"),
            "journal topics: entry text missing");
    }

    @Test
    void hudSpellBoxClickFires() {
        HudScreen hud = new HudScreen();
        AtomicBoolean clicked = new AtomicBoolean(false);
        hud.setSpellBoxClicked(() -> clicked.set(true));
        UiTestSupport.layout(hud);
        hud.setSelectedSpell("Fireball", "");
        UiTestSupport.layout(hud);
        com.badlogic.gdx.scenes.scene2d.Actor box = null;
        for (com.badlogic.gdx.scenes.scene2d.Actor child :
             ((com.badlogic.gdx.scenes.scene2d.Group) hud.root()).getChildren()) {
            if (child.getWidth() == 180f && child.getHeight() == 40f && child.isVisible()) {
                box = child;
            }
        }
        assertNotNull(box, "hud: spell box not visible");
        UiTestSupport.tap(box);
        assertTrue(clicked.get(), "hud: spell box click did not fire");
    }

    @Test
    void hudWeaponBoxShowsAndClicks() {
        HudScreen hud = new HudScreen();
        AtomicBoolean clicked = new AtomicBoolean(false);
        hud.setWeaponBoxClicked(() -> clicked.set(true));
        UiTestSupport.layout(hud);
        assertFalse(hud.isWeaponBoxVisible(), "hud: weapon box visible unarmed");
        hud.setEquippedWeapon("Iron Longsword", "");
        UiTestSupport.layout(hud);
        assertTrue(hud.isWeaponBoxVisible(), "hud: weapon box hidden while armed");
        com.badlogic.gdx.scenes.scene2d.Actor box = null;
        for (com.badlogic.gdx.scenes.scene2d.Actor child :
             ((com.badlogic.gdx.scenes.scene2d.Group) hud.root()).getChildren()) {
            if (child.getWidth() == 160f && child.getHeight() == 40f && child.isVisible()) {
                box = child;
            }
        }
        assertNotNull(box, "hud: weapon box actor not found");
        UiTestSupport.tap(box);
        assertTrue(clicked.get(), "hud: weapon box click did not fire");
        hud.setEquippedWeapon("", "");
        assertFalse(hud.isWeaponBoxVisible(), "hud: weapon box stayed visible after unequip");
    }

    @Test
    void hudBreathCellNameAndEffects() {
        HudScreen hud = new HudScreen();
        UiTestSupport.layout(hud);
        hud.setBreath(0.5f, true);
        assertTrue(hud.isBreathVisible(), "hud: breath bar hidden underwater");
        assertEquals(0.5f, hud.breathFraction(), 0.001f, "hud: breath fraction");
        hud.setBreath(1f, false);
        assertFalse(hud.isBreathVisible(), "hud: breath bar visible out of water");
        hud.setCellName("Seyda Neen");
        assertTrue(hud.isCellNameVisible(), "hud: cell name not shown");
        hud.tickCellName(4f);
        assertTrue(hud.isCellNameVisible(), "hud: cell name hid before 5s");
        hud.tickCellName(2f);
        assertFalse(hud.isCellNameVisible(), "hud: cell name still visible after 5s");
        hud.setActiveEffects(List.of("icons/definitely_missing_xyz.dds"));
        assertEquals(0, hud.activeEffectCount(),
            "hud: unresolvable effect icon produced a strip entry");
        hud.setActiveEffects(List.of());
        assertEquals(0, hud.activeEffectCount(), "hud: empty effects not cleared");
    }

    @Test
    void werewolfOverlayDecisionTable() {
        // windowmanagerimp.cpp:478-484,2305-2312 @ f4bec41: player werewolf
        // form AND GUI setting on AND texture present; all else hides.
        assertFalse(HudScreen.werewolfOverlayVisible(false, false, false));
        assertFalse(HudScreen.werewolfOverlayVisible(false, false, true));
        assertFalse(HudScreen.werewolfOverlayVisible(false, true, false));
        assertFalse(HudScreen.werewolfOverlayVisible(false, true, true));
        assertFalse(HudScreen.werewolfOverlayVisible(true, false, false));
        assertFalse(HudScreen.werewolfOverlayVisible(true, false, true));
        assertFalse(HudScreen.werewolfOverlayVisible(true, true, false));
        assertTrue(HudScreen.werewolfOverlayVisible(true, true, true));
    }

    @Test
    void hudWerewolfOverlayGating() {
        HudScreen hud = new HudScreen();
        UiTestSupport.layout(hud);
        assertFalse(hud.isWerewolfOverlayVisible(), "hud: werewolf overlay visible before any push");
        hud.setWerewolfOverlay(false, true);
        assertFalse(hud.isWerewolfOverlayVisible(), "hud: werewolf overlay visible out of form");
        hud.setWerewolfOverlay(true, false);
        assertFalse(hud.isWerewolfOverlayVisible(), "hud: werewolf overlay visible with setting off");
        hud.setWerewolfOverlay(false, false);
        assertFalse(hud.isWerewolfOverlayVisible(), "hud: werewolf overlay visible off/off");
        hud.setWerewolfOverlay(true, true);
        boolean shown = hud.isWerewolfOverlayVisible();
        hud.setWerewolfOverlay(true, true);
        assertTrue(shown == hud.isWerewolfOverlayVisible(),
            "hud: repeat werewolf push changed overlay visibility");
        hud.setWerewolfOverlay(false, true);
        assertFalse(hud.isWerewolfOverlayVisible(), "hud: werewolf overlay stayed visible after form off");
    }

    @Test
    void bookPagesCloseAndTake() {
        Skin skin = UiTestSupport.testSkin();
        BookFormatter formatter = new BookFormatter(FAKE, FAKE, FAKE);
        BookWindowScreen book = new BookWindowScreen(skin, null, null,
            BookWindowScreen.SoundHook.NO_OP, formatter, null, 240, 320);
        AtomicBoolean closed = new AtomicBoolean(false);
        AtomicBoolean took = new AtomicBoolean(false);
        book.setListener(new BookWindowScreen.Listener() {
            @Override
            public void onCloseRequest() {
                closed.set(true);
            }

            @Override
            public void onTake() {
                took.set(true);
            }
        });
        String text = "It was a bright cold day in December. ".repeat(30);
        book.showMarkup("Test Book", text, true, false);
        UiTestSupport.layout(book);

        UiTestSupport.assertButtonsOnStage(book, "book", "Close", "Take");
        assertTrue(labelTextContains(book, "Test Book"), "book: title missing");
        assertTrue(labelTextContains(book, "bright cold day"), "book: body text missing");

        UiTestSupport.click(UiTestSupport.button(book.root(), "Close"));
        assertTrue(closed.get());
        UiTestSupport.click(UiTestSupport.button(book.root(), "Take"));
        assertTrue(took.get());
    }

    @Test
    void hudBarsAreOnStage() {
        HudScreen hud = new HudScreen();
        UiTestSupport.layout(hud);
        // The HUD bars are a private inner actor type; count sized
        // direct children of the root instead (bars, boxes, crosshair).
        int sized = 0;
        for (com.badlogic.gdx.scenes.scene2d.Actor child :
             ((com.badlogic.gdx.scenes.scene2d.Group) hud.root()).getChildren()) {
            if (child.isVisible() && child.getWidth() > 0f && child.getHeight() > 0f) {
                sized++;
                UiTestSupport.assertOnStage(hud.root(), child, "hud element");
            }
        }
        assertTrue(sized >= 3, "hud: expected at least 3 placed elements, found " + sized);
    }
}
