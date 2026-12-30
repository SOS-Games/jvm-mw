package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import io.github.sosgames.engine.ui.CountDialog;

import io.github.sosgames.engine.ui.UiScreen;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;

import io.github.sosgames.engine.ui.ClippedGroup;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.BookFormatter;
import io.github.jvmmw.esm.BookTypeset;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemModel;
import io.github.jvmmw.esm.JournalBooks;
import io.github.jvmmw.esm.JournalModel;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * No actor may leak outside its parent or its window frame, or
 * intrude into a container border (parent/window background
 * insets shrink the allowed rect), on any screen, at normal
 * and small stage sizes. Inventory and the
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
    // 640x480 is the preview stage size (800x600 framebuffer at gui
    // scale): barter/dialogue/journal overflow their frames there
    // while fitting larger sizes, so only those screens run it.
    private static final float[][] SIZES_SMALL = {{1280f, 720f}, {800f, 600f}, {640f, 480f}};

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
    void borderIntrusionIsFlagged() {
        // Deliberate intrusion: a child sitting on the panel
        // border (inside the mock panel insets) stays inside the
        // parent rect but must still fail the inner-rect check;
        // the same child moved inside the insets passes.
        // testSkin first: loads natives and seats the stub GL.
        UiTestSupport.testSkin();
        Table window = new Table();
        window.setBackground(UiTestSupport.mockPanel());
        window.setSize(200f, 200f);
        com.badlogic.gdx.scenes.scene2d.Group probeRoot = new com.badlogic.gdx.scenes.scene2d.Group();
        probeRoot.addActor(window);
        UiTestSupport.layoutAt(new UiScreen("border-probe", probeRoot), 200f, 200f);
        Actor intruder = new Actor();
        intruder.setSize(20f, 20f);
        intruder.setPosition(0f, 0f);
        window.addActor(intruder);
        window.validate();
        intruder.setPosition(0f, 0f);
        List<String> violations = new ArrayList<>();
        UiTestSupport.collectViolations(window, violations);
        UiTestSupport.collectWindowViolations(window, window, violations);
        assertFalse(violations.isEmpty(), "border intrusion must be flagged");
        assertTrue(violations.stream().anyMatch(v -> v.contains("inner rect")),
            "expected an inner-rect violation, got: " + violations);
        intruder.setPosition(50f, 50f);
        List<String> clean = new ArrayList<>();
        UiTestSupport.collectViolations(window, clean);
        UiTestSupport.collectWindowViolations(window, window, clean);
        assertTrue(clean.isEmpty(), "child inside the insets must pass, got: " + clean);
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

    private static JournalWindowScreen journalShown(Skin skin) {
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
        return journal;
    }

    private static boolean chainVisible(Actor actor) {
        for (Actor cursor = actor; cursor != null; cursor = cursor.getParent()) {
            if (!cursor.isVisible()) {
                return false;
            }
        }
        return true;
    }

    /** The options-pane button with this label (the book pane's hidden namesake loses). */
    private static TextButton visibleButton(Actor root, String text) {
        for (TextButton candidate : UiTestSupport.findAll(root, TextButton.class)) {
            if (text.equals(String.valueOf(candidate.getText())) && chainVisible(candidate)) {
                return candidate;
            }
        }
        throw new AssertionError("no visible button labelled '" + text + "'");
    }

    /** Visible index run labels (inside a page group in a clipping container). */
    private static List<Label> indexLabels(Actor root) {
        List<Label> labels = new ArrayList<>();
        for (Label label : UiTestSupport.findAll(root, Label.class)) {
            Actor page = label.getParent();
            if (chainVisible(label) && page != null && page.getParent() instanceof ClippedGroup) {
                labels.add(label);
            }
        }
        return labels;
    }

    @Test
    void journalContainedAtAnySize() {
        for (float[] size : SIZES_SMALL) {
            Skin skin = UiTestSupport.testSkin();
            JournalWindowScreen journal = journalShown(skin);
            Stage stage = UiTestSupport.layoutAt(journal, size[0], size[1]);
            check(journal, stage, "journal book pane at " + size[0] + "x" + size[1]);

            // Options pane (index/topics) rebuilds the window body.
            UiTestSupport.click(UiTestSupport.button(journal.root(), "Options"));
            check(journal, stage, "journal options index at " + size[0] + "x" + size[1]);

            UiTestSupport.click(visibleButton(journal.root(), "Quests"));
            check(journal, stage, "journal options quests at " + size[0] + "x" + size[1]);

            UiTestSupport.click(visibleButton(journal.root(), "Topics"));
            check(journal, stage, "journal options index again at " + size[0] + "x" + size[1]);

            // An index letter swaps the index for the per-letter topics list.
            List<Label> letters = indexLabels(journal.root());
            assertFalse(letters.isEmpty(), "journal index letters must exist");
            Label tapped = null;
            for (Label letter : letters) {
                UiTestSupport.tap(letter);
                if (!chainVisible(letter)) {
                    tapped = letter;
                    break;
                }
            }
            assertTrue(tapped != null, "an index letter tap must open the topics list");
            check(journal, stage, "journal options topics at " + size[0] + "x" + size[1]);
        }
        // Short-stage probe (test font packs shorter than the game
        // font, so the preview-size overflow needs forcing): a
        // stage just below packed height must shrink the options
        // lists instead of pushing them over the bottom border.
        Skin skin = UiTestSupport.testSkin();
        JournalWindowScreen tall = journalShown(skin);
        UiTestSupport.click(UiTestSupport.button(tall.root(), "Options"));
        UiTestSupport.click(visibleButton(tall.root(), "Quests"));
        UiTestSupport.layoutAt(tall, 1280f, 720f);
        for (Table t : UiTestSupport.findAll(tall.root(), Table.class)) {
            t.validate();
        }
        float packedH = UiTestSupport.windowOf(tall).getHeight();
        JournalWindowScreen shortJournal = journalShown(skin);
        UiTestSupport.click(UiTestSupport.button(shortJournal.root(), "Options"));
        UiTestSupport.click(visibleButton(shortJournal.root(), "Quests"));
        Stage shortStage = UiTestSupport.layoutAt(shortJournal, 640f, packedH - 16f);
        check(shortJournal, shortStage, "journal short stage");
    }

    @Test
    void dialogueContainedAtAnySize() {
        for (float[] size : SIZES_SMALL) {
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
        for (float[] size : SIZES_SMALL) {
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
        // Short-stage probe (test font packs shorter than the game
        // font, so the preview-size overflow needs forcing): a
        // stage just below packed height must shrink the lists
        // instead of pushing Offer/Cancel over the bottom border.
        Skin skin = UiTestSupport.testSkin();
        BarterScreen tall = barterShown(skin);
        UiTestSupport.layoutAt(tall, 1280f, 720f);
        for (Table t : UiTestSupport.findAll(tall.root(), Table.class)) {
            t.validate();
        }
        float packedH = UiTestSupport.windowOf(tall).getHeight();
        BarterScreen shortBarter = barterShown(skin);
        Stage shortStage = UiTestSupport.layoutAt(shortBarter, 640f, packedH - 16f);
        check(shortBarter, shortStage, "barter short stage");
    }

    private static BarterScreen barterShown(Skin skin) {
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
        return barter;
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
    void bookTextInsidePageMargins() {
        // Visible page text must sit inside the readable area
        // (page rect shrunk by BookWindowScreen text margins);
        // split-block fragments are clipped to the page rect
        // before comparing, horizontally and at the bottom.
        Skin skin = UiTestSupport.testSkin();
        BookFormatter formatter = new BookFormatter(UiScreensTest.FAKE, UiScreensTest.FAKE,
            UiScreensTest.FAKE);
        BookWindowScreen book = new BookWindowScreen(skin, UiTestSupport.mockPanel(), null, null,
            BookWindowScreen.SoundHook.NO_OP, formatter, null, 240, 320);
        book.setListener(new BookWindowScreen.Listener() {
            @Override public void onCloseRequest() { }
            @Override public void onTake() { }
        });
        book.showMarkup("Test Book", "It was a bright cold day in December. ".repeat(30),
            true, false);
        UiTestSupport.layoutAt(book, 800f, 600f);
        for (Table t : UiTestSupport.findAll(book.root(), Table.class)) {
            t.validate();
        }
        int checked = 0;
        for (ClippedGroup page : UiTestSupport.findAll(book.root(), ClippedGroup.class)) {
            if (!page.isVisible()) {
                continue;
            }
            Vector2 p0 = page.localToStageCoordinates(new Vector2(0, 0));
            Vector2 p1 = page.localToStageCoordinates(
                new Vector2(page.getWidth(), page.getHeight()));
            float pageMinX = Math.min(p0.x, p1.x), pageMaxX = Math.max(p0.x, p1.x);
            float pageMinY = Math.min(p0.y, p1.y), pageMaxY = Math.max(p0.y, p1.y);
            for (Label label : UiTestSupport.findAll(page, Label.class)) {
                if (!label.isVisible()) {
                    continue;
                }
                Vector2 a0 = label.localToStageCoordinates(new Vector2(0, 0));
                Vector2 a1 = label.localToStageCoordinates(
                    new Vector2(label.getWidth(), label.getHeight()));
                float rawMinX = Math.min(a0.x, a1.x), rawMaxX = Math.max(a0.x, a1.x);
                float rawMinY = Math.min(a0.y, a1.y);
                float lx = Math.max(rawMinX, pageMinX);
                float rx = Math.min(rawMaxX, pageMaxX);
                float by = Math.max(rawMinY, pageMinY);
                if (rx <= lx) {
                    continue;
                }
                float eps = 1.5f;
                assertTrue(lx >= pageMinX + BookWindowScreen.TEXT_MARGIN_X - eps
                        && rx <= pageMaxX - BookWindowScreen.TEXT_MARGIN_X + eps,
                    "book text outside readable side margins: [" + lx + "," + rx
                        + "] page [" + pageMinX + "," + pageMaxX + "]");
                // Split-paragraph fragments clip at the page bottom
                // by design; the bottom margin binds labels that
                // lie fully inside the page vertically.
                if (rawMinY >= pageMinY - eps) {
                    assertTrue(by >= pageMinY + BookWindowScreen.TEXT_MARGIN_BOTTOM - eps,
                        "book text below readable bottom margin: " + by
                            + " page bottom " + pageMinY);
                }
                checked++;
            }
        }
        assertTrue(checked > 0, "book text labels must exist");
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

    // Breathing-room minima for the options menu: no two elements in
    // a row may touch, successive dial rows need a visible seam, and
    // content must clear the window border on every side. Measured on
    // laid-out actor bounds (stage coordinates via local bounds), so a
    // lost pad in the screen code fails here even when nothing
    // overflows. Thresholds are the layout contract, not snapshots of
    // current pads.
    private static final float MIN_EDGE_PAD = 6f;
    private static final float MIN_GAP_X = 6f;
    private static final float MIN_GAP_Y = 3f;
    private static final float SPACING_EPS = 1.5f;

    private static float[] stageBounds(Actor actor) {
        Vector2 a = actor.localToStageCoordinates(new Vector2(0f, 0f));
        Vector2 b = actor.localToStageCoordinates(
            new Vector2(actor.getWidth(), actor.getHeight()));
        return new float[] {Math.min(a.x, b.x), Math.min(a.y, b.y),
            Math.max(a.x, b.x), Math.max(a.y, b.y)};
    }

    /**
     * Row bands over stage bounds: member lists, top band first.
     * Actors in one table row share (nearly) one top edge — vertical
     * centering shifts shorter actors down by a few px — so cluster
     * by top proximity (8px: centering puts a short slider's top up
     * to ~6px below its label's, well under half the row pitch)
     * rather than y-overlap, which chains tightly stacked rows.
     */
    private static List<List<float[]>> yBands(List<float[]> bounds) {
        List<float[]> sorted = new ArrayList<>(bounds);
        sorted.sort((p, q) -> Float.compare(q[3], p[3]));
        List<List<float[]>> bands = new ArrayList<>();
        float bandTop = 0f;
        for (float[] b : sorted) {
            if (bands.isEmpty() || bandTop - b[3] > 8f) {
                List<float[]> band = new ArrayList<>();
                band.add(b);
                bands.add(band);
                bandTop = b[3];
            } else {
                bands.get(bands.size() - 1).add(b);
            }
        }
        return bands;
    }

    private static String describeBand(List<float[]> band) {
        StringBuilder sb = new StringBuilder("[");
        for (float[] b : band) {
            sb.append("(").append((int) b[0]).append(",").append((int) b[1])
                .append(")-(").append((int) b[2]).append(",").append((int) b[3]).append(") ");
        }
        return sb.append("]").toString();
    }

    private static float bandMinY(List<float[]> band) {
        float min = Float.MAX_VALUE;
        for (float[] b : band) {
            min = Math.min(min, b[1]);
        }
        return min;
    }

    private static float bandMaxY(List<float[]> band) {
        float max = -Float.MAX_VALUE;
        for (float[] b : band) {
            max = Math.max(max, b[3]);
        }
        return max;
    }

    /** Side-by-side actors in each band keep the minimum x gap. */
    private static void assertHorizontalGaps(List<List<float[]>> bands, String what) {
        for (List<float[]> band : bands) {
            List<float[]> members = new ArrayList<>(band);
            members.sort((p, q) -> Float.compare(p[0], q[0]));
            for (int i = 1; i < members.size(); i++) {
                float gap = members.get(i)[0] - members.get(i - 1)[2];
                assertTrue(gap >= MIN_GAP_X - SPACING_EPS,
                    what + ": side-by-side gap " + gap + " below " + MIN_GAP_X
                        + " at x=" + members.get(i)[0]);
            }
        }
    }

    private static void assertSpacing(UiScreen screen, String what) {
        Actor window = UiTestSupport.windowOf(screen);
        float[] wb = stageBounds(window);
        // Direct children clear the window border on every side.
        for (Actor child : ((com.badlogic.gdx.scenes.scene2d.Group) window).getChildren()) {
            if (!child.isVisible()) {
                continue;
            }
            float[] cb = stageBounds(child);
            assertTrue(cb[0] >= wb[0] + MIN_EDGE_PAD - SPACING_EPS
                    && cb[1] >= wb[1] + MIN_EDGE_PAD - SPACING_EPS
                    && cb[2] <= wb[2] - MIN_EDGE_PAD + SPACING_EPS
                    && cb[3] <= wb[3] - MIN_EDGE_PAD + SPACING_EPS,
                what + ": element " + child.getClass().getSimpleName()
                    + " within " + MIN_EDGE_PAD + "px of the window edge: ["
                    + cb[0] + "," + cb[1] + "x" + cb[2] + "," + cb[3]
                    + "] window [" + wb[0] + "," + wb[1] + "x" + wb[2] + "," + wb[3] + "]");
        }
        // Buttons sharing a row keep a horizontal gap.
        List<float[]> buttons = new ArrayList<>();
        for (TextButton button : UiTestSupport.findAll(screen.root(), TextButton.class)) {
            if (chainVisible(button)) {
                buttons.add(stageBounds(button));
            }
        }
        assertHorizontalGaps(yBands(buttons), what + " buttons");
        // Dial rows: side-by-side gap within a row, seam between rows.
        for (com.badlogic.gdx.scenes.scene2d.ui.ScrollPane pane : UiTestSupport.findAll(
                screen.root(), com.badlogic.gdx.scenes.scene2d.ui.ScrollPane.class)) {
            Table rows = (Table) pane.getWidget();
            List<float[]> cells = new ArrayList<>();
            for (Actor cell : rows.getChildren()) {
                if (cell.isVisible()) {
                    cells.add(stageBounds(cell));
                }
            }
            assertFalse(cells.isEmpty(), what + ": dial rows must exist");
            List<List<float[]>> bands = yBands(cells);
            assertHorizontalGaps(bands, what + " dial row");
            for (int i = 1; i < bands.size(); i++) {
                float gap = bandMinY(bands.get(i - 1)) - bandMaxY(bands.get(i));
                assertTrue(gap >= MIN_GAP_Y - SPACING_EPS,
                    what + ": dial rows " + (i - 1) + "/" + i + " gap " + gap
                        + " below " + MIN_GAP_Y + " bandA=" + describeBand(bands.get(i - 1))
                        + " bandB=" + describeBand(bands.get(i)));
            }
        }
    }

    @Test
    void sliderValueReadoutsFormatPlainly() {
        org.junit.jupiter.api.Assertions.assertEquals("90",
            SettingsScreen.formatSettingValue(90f));
        org.junit.jupiter.api.Assertions.assertEquals("7168",
            SettingsScreen.formatSettingValue(7168f));
        org.junit.jupiter.api.Assertions.assertEquals("2500.5",
            SettingsScreen.formatSettingValue(2500.5f));
        org.junit.jupiter.api.Assertions.assertEquals("0.85",
            SettingsScreen.formatSettingValue(0.85f));
        org.junit.jupiter.api.Assertions.assertEquals("0.6",
            SettingsScreen.formatSettingValue(0.6f));
        org.junit.jupiter.api.Assertions.assertEquals("0.0008",
            SettingsScreen.formatSettingValue(0.0008f));
        org.junit.jupiter.api.Assertions.assertEquals("-1",
            SettingsScreen.formatSettingValue(-1f));
        org.junit.jupiter.api.Assertions.assertEquals("0",
            SettingsScreen.formatSettingValue(Float.NaN));
    }

    @Test
    void settingsElementsKeepMinimumSpacing() {
        for (float[] size : SIZES) {
            Skin skin = UiTestSupport.testSkin();
            SettingsScreen screen = new SettingsScreen(skin, UiTestSupport.mockPanel(), null);
            screen.setProvider(new io.github.jvmmw.settings.SettingsScreenProvider(
                new io.github.jvmmw.settings.SettingsStore(
                    io.github.jvmmw.settings.SettingsCatalog.slice1())));
            screen.show();
            Stage stage = UiTestSupport.layoutAt(screen, size[0], size[1]);
            for (SettingsScreen.Tab tab : SettingsScreen.Tab.values()) {
                if (tab != SettingsScreen.Tab.VIDEO) {
                    UiTestSupport.click(UiTestSupport.button(screen.root(),
                        SettingsScreen.tabCaption(tab)));
                }
                for (Table t : UiTestSupport.findAll(screen.root(), Table.class)) {
                    t.validate();
                }
                stage.act(0f);
                assertSpacing(screen, "settings " + tab + " at " + size[0] + "x" + size[1]);
            }
        }
    }

    /**
     * Settings rows inside the scroll pane are exempt from the generic
     * containment walk, so pin the pane fit directly: the rows table
     * must not be wider than the pane viewport (overflow centers the
     * content and clips label starts), and no label may be narrower
     * than its text or start left of the pane.
     */
    @Test
    void settingsRowsFitPaneWithoutTextOverflow() {
        for (float[] size : SIZES) {
            Skin skin = UiTestSupport.testSkin();
            SettingsScreen screen = new SettingsScreen(skin, UiTestSupport.mockPanel(), null);
            screen.setProvider(new io.github.jvmmw.settings.SettingsScreenProvider(
                new io.github.jvmmw.settings.SettingsStore(
                    io.github.jvmmw.settings.SettingsCatalog.slice1())));
            screen.show();
            Stage stage = UiTestSupport.layoutAt(screen, size[0], size[1]);
            check(screen, stage, "settings at " + size[0] + "x" + size[1]);

            List<com.badlogic.gdx.scenes.scene2d.ui.ScrollPane> panes =
                UiTestSupport.findAll(screen.root(), com.badlogic.gdx.scenes.scene2d.ui.ScrollPane.class);
            assertFalse(panes.isEmpty(), "settings list pane must exist");
            com.badlogic.gdx.scenes.scene2d.ui.ScrollPane pane = panes.get(0);
            pane.setScrollX(0f);
            pane.setScrollY(0f);
            stage.act(0f);
            Table rows = (Table) pane.getWidget();
            assertTrue(rows.getPrefWidth() <= pane.getWidth() - 18f,
                "settings rows prefWidth " + rows.getPrefWidth() + " exceeds pane width "
                    + pane.getWidth() + " at " + size[0] + "x" + size[1]);
            Vector2 paneOrigin = pane.localToStageCoordinates(new Vector2(0f, 0f));
            for (Label label : UiTestSupport.findAll(rows, Label.class)) {
                assertTrue(label.getPrefWidth() <= label.getWidth() + 1f,
                    "label '" + label.getText() + "' prefWidth " + label.getPrefWidth()
                        + " exceeds its width " + label.getWidth());
                Vector2 origin = label.localToStageCoordinates(new Vector2(0f, 0f));
                assertTrue(origin.x >= paneOrigin.x - 1f,
                    "label '" + label.getText() + "' starts left of the pane: label x="
                        + origin.x + " pane x=" + paneOrigin.x);
            }
        }
    }
}
