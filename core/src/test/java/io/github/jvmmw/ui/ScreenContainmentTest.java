package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import io.github.sosgames.engine.ui.CountDialog;

import io.github.sosgames.engine.ui.UiScreen;

import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;

import io.github.jvmmw.esm.BookFormatter;
import io.github.jvmmw.esm.BookTypeset;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemModel;
import io.github.jvmmw.esm.JournalBooks;
import io.github.jvmmw.esm.JournalModel;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

/**
 * No actor may leak outside its parent or its window frame, on
 * any screen, at normal and small stage sizes. Inventory and the
 * character sheet have their own copies of this check in
 * InventoryInteractionTest; this covers the remaining tracked
 * windows (container, journal, dialogue, barter, book, count
 * dialog) through the shared UiTestSupport collectors.
 * Constructions use the mock panel/ring drawables so insets
 * are nonzero, as in game (null art zeroes them and hides
 * inset-driven overflow).
 */
class ScreenContainmentTest {

    private static final float[][] SIZES = {{1280f, 720f}, {800f, 600f}};

    private static ItemModel.ItemStack stack(String id, String rec, int count) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = rec;
        obj.name = id;
        return new ItemModel.ItemStack(obj, null, count, false);
    }

    private static void check(UiScreen screen, Stage stage, String what) {
        for (Table t : UiTestSupport.findAll(screen.root(), Table.class)) {
            t.validate();
        }
        stage.act(0f);
        UiTestSupport.assertContained(UiTestSupport.windowOf(screen), what);
    }

    @Test
    void containerContainedAtAnySize() {
        for (float[] size : SIZES) {
            Skin skin = UiTestSupport.testSkin();
            ContainerWindow window = new ContainerWindow(skin, UiTestSupport.mockPanel(),
                UiTestSupport.mockThinPanel(), null, null);
            window.show("Barrel", List.of(
                stack("iron sword", "WEAP", 1),
                stack("bread", "INGR", 3),
                stack("iron shield", "ARMO", 1)),
                ContainerWindow.Mode.Loot, false);
            Stage stage = UiTestSupport.layoutAt(window, size[0], size[1]);
            check(window, stage, "container at " + size[0] + "x" + size[1]);
        }
    }

    @Test
    void journalContainedAtAnySize() {
        for (float[] size : SIZES) {
            Skin skin = UiTestSupport.testSkin();
            JournalModel model = new JournalModel(
                List.of(new JournalModel.StampedEntry("mwtest", "info1", 3, 5, 12, "Do the thing.")),
                List.of(new JournalModel.QuestInfo("mwtest", "Test Quest", false, Set.of("info1"))),
                List.of(), List.of(), name -> name, form -> form);
            BookTypeset.Colour black = new BookTypeset.Colour(0f, 0f, 0f);
            JournalBooks books = new JournalBooks(model, false, 16, UiScreensTest.FAKE, UiScreensTest.FAKE,
                "DefaultFont",
                new JournalBooks.LinkColours(black, black, black, black, black, black),
                month -> "Month" + month, "Day");
            JournalWindowScreen journal = new JournalWindowScreen(skin, UiTestSupport.mockPanel(),
                UiTestSupport.mockThinPanel(), null, BookWindowScreen.SoundHook.NO_OP, true);
            journal.setListener(() -> { });
            journal.open(books, model, false);
            Stage stage = UiTestSupport.layoutAt(journal, size[0], size[1]);
            check(journal, stage, "journal book pane at " + size[0] + "x" + size[1]);

            // Options pane (index/topics) rebuilds the window body.
            UiTestSupport.click(UiTestSupport.button(journal.root(), "Options"));
            check(journal, stage, "journal options pane at " + size[0] + "x" + size[1]);
        }
    }

    @Test
    void dialogueContainedAtAnySize() {
        for (float[] size : SIZES) {
            Skin skin = UiTestSupport.testSkin();
            DialogueWindowScreen dialogue = new DialogueWindowScreen(skin, UiTestSupport.mockPanel(),
                UiTestSupport.mockThinPanel(), null, null, null, null,
                UiScreensTest.FAKE, UiScreensTest.FAKE, "DefaultFont", null);
            dialogue.setListener(new DialogueWindowScreen.Listener() {
                @Override public void onTopicActivated(String topicId) { }
                @Override public void onChoiceActivated(int choiceId) { }
                @Override public void onGoodbyeActivated() { }
                @Override public void onCloseRequest() { }
                @Override public void onServiceSelected(DialogueWindowScreen.Service selected) { }
                @Override public void onPersuasionAction(PersuasionScreen.Action action) { }
                @Override public void onPaneClosed() { }
            });
            dialogue.setProvider(new DialogueWindowScreen.Provider() {
                @Override public List<String> availableTopics() {
                    return List.of("my papers", "Seyda Neen");
                }

                @Override public int derivedDisposition() {
                    return 66;
                }

                @Override public int playerGold() {
                    return 250;
                }
            });
            int services = DialogueWindowScreen.NPC_ALL_ITEMS | DialogueWindowScreen.NPC_SPELLS;
            dialogue.openConversation("Sellus Gravius",
                new DialogueWindowScreen.ActorServices(services, true, false, false), "", "");
            dialogue.addResponse("Greeting", "Welcome to Seyda Neen.");
            Stage stage = UiTestSupport.layoutAt(dialogue, size[0], size[1]);
            dialogue.onFrame(0.016f); // history renders on the frame tick
            check(dialogue, stage, "dialogue at " + size[0] + "x" + size[1]);
        }
    }

    @Test
    void barterContainedAtAnySize() {
        for (float[] size : SIZES) {
            Skin skin = UiTestSupport.testSkin();
            BarterScreen barter = new BarterScreen(skin, UiTestSupport.mockPanel(),
                UiTestSupport.mockThinPanel(), null, null);
            barter.setListener(new BarterScreen.Listener() {
                @Override public void onBuyRow(int index) { }
                @Override public void onSellRow(int index) { }
                @Override public void onPileRow(boolean buying, int index) { }
                @Override public void onOffer() { }
                @Override public void onCancel() { }
                @Override public void onPaneClosed() { }
            });
            barter.show("Sellus Gravius",
                List.of("Iron Sword - 100"), List.of("Bread - 5"),
                List.of(), List.of(),
                "Gold: 10", "Gold: 50", "Balance: 0", "", skin);
            Stage stage = UiTestSupport.layoutAt(barter, size[0], size[1]);
            check(barter, stage, "barter at " + size[0] + "x" + size[1]);
        }
    }

    @Test
    void bookContainedAtAnySize() {
        for (float[] size : SIZES) {
            Skin skin = UiTestSupport.testSkin();
            BookFormatter formatter = new BookFormatter(UiScreensTest.FAKE, UiScreensTest.FAKE,
                UiScreensTest.FAKE);
            BookWindowScreen book = new BookWindowScreen(skin, UiTestSupport.mockPanel(), null, null,
                BookWindowScreen.SoundHook.NO_OP, formatter, null, 240, 320);
            book.setListener(new BookWindowScreen.Listener() {
                @Override public void onCloseRequest() { }
                @Override public void onTake() { }
            });
            String text = "It was a bright cold day in December. ".repeat(30);
            book.showMarkup("Test Book", text, true, false);
            Stage stage = UiTestSupport.layoutAt(book, size[0], size[1]);
            check(book, stage, "book at " + size[0] + "x" + size[1]);
        }
    }

    @Test
    void countDialogContainedAtAnySize() {
        for (float[] size : SIZES) {
            Skin skin = UiTestSupport.testSkin();
            CountDialog dialog = new CountDialog(skin, UiTestSupport.mockPanel(), null);
            dialog.setListener(new CountDialog.Listener() {
                @Override public void onOkClicked(int count) { }
                @Override public void onCancelClicked() { }
            });
            dialog.openCountDialog("iron sword", "How many?", 10);
            Stage stage = UiTestSupport.layoutAt(dialog, size[0], size[1]);
            check(dialog, stage, "count dialog at " + size[0] + "x" + size[1]);
        }
    }
}
