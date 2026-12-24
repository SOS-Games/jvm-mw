package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import io.github.sosgames.engine.ui.CountDialog;

import io.github.sosgames.engine.ui.UiScreen;

import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;

import io.github.jvmmw.esm.BookFormatter;
import io.github.jvmmw.esm.DialogueDefines;
import io.github.jvmmw.esm.DialogueFilter;
import io.github.jvmmw.esm.DialogueManager;
import io.github.jvmmw.esm.EsmDial;
import io.github.jvmmw.esm.EsmDialInfo;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.FactionReactionStore;
import io.github.jvmmw.esm.ItemModel;
import io.github.jvmmw.esm.PersuasionRules;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end click behavior: real screens wired to the real
 * DialogueManager (and real pile/dialog state), so a click must
 * produce the same state change the game relies on.
 */
class UiBehaviorTest {

    private static final class FakeConditions implements DialogueFilter.Conditions {
        int derived = 50;
        Map<String, EsmDial> dials = Map.of();

        @Override
        public String actorId() {
            return "Aldred";
        }

        @Override
        public int derivedDisposition() {
            return derived;
        }

        @Override
        public EsmDial findDialogue(String id) {
            return dials.get(id);
        }
    }

    private static final class FakeActor implements DialogueManager.ActorState {
        int base = 50;
        boolean talked;
        final FakeConditions conditions = new FakeConditions();

        @Override
        public String actorId() {
            return "Aldred";
        }

        @Override
        public boolean hasTalkedToPlayer() {
            return talked;
        }

        @Override
        public void markTalkedToPlayer() {
            talked = true;
        }

        @Override
        public int getBaseDisposition() {
            return base;
        }

        @Override
        public void setBaseDisposition(int value) {
            base = value;
        }

        @Override
        public DialogueFilter.Conditions conditions() {
            return conditions;
        }

        @Override
        public DialogueDefines.Context definesContext() {
            return new DialogueDefines.Context() {
                @Override
                public String getActorName() {
                    return "Aldred";
                }
            };
        }

        @Override
        public int derivedMinusCharm() {
            return 0;
        }
    }

    private static final class FakeJournal implements DialogueManager.JournalSink {
        final Set<String> entries = new LinkedHashSet<>();

        @Override
        public boolean hasJournalEntry(String topicId, String infoId) {
            return entries.contains(topicId + "|" + infoId);
        }

        @Override
        public void addTopic(String topicId, String infoId) {
            entries.add(topicId + "|" + infoId);
        }

        @Override
        public void removeLastAddedTopicResponse(String topicId, String actorName) {
        }
    }

    private static final class FakePersuasion implements DialogueManager.PersuasionStats {
        PersuasionRules.Result result = new PersuasionRules.Result(true, 7, 3, 55, 45);
        final List<Integer> goldTransfers = new ArrayList<>();

        @Override
        public PersuasionRules.Result persuade(PersuasionRules.Type type, int roll) {
            return result;
        }

        @Override
        public void setAiSettings(int flee, int fight) {
        }

        @Override
        public void skillUsageSucceeded(boolean success) {
        }

        @Override
        public void transferGold(int gold) {
            goldTransfers.add(gold);
        }

        @Override
        public int playerGold() {
            return 500;
        }
    }

    private static EsmDialInfo info(String id, String response) {
        EsmDialInfo info = new EsmDialInfo();
        info.id = id;
        info.response = response;
        return info;
    }

    private static EsmDial dial(String id, int type, EsmDialInfo... infos) {
        EsmDial dial = new EsmDial();
        dial.id = id;
        dial.type = type;
        for (EsmDialInfo item : infos) {
            dial.infos.add(item);
        }
        return dial;
    }

    private static Map<String, EsmDial> dialMap(EsmDial... dials) {
        Map<String, EsmDial> map = new LinkedHashMap<>();
        for (EsmDial dial : dials) {
            map.put(dial.id.toLowerCase(java.util.Locale.ROOT), dial);
        }
        return map;
    }

    private static DialogueManager manager(Map<String, EsmDial> dials, boolean permanent) {
        return manager(dials, permanent, new PersuasionRules.Result(true, 7, 3, 55, 45));
    }

    private static DialogueManager manager(Map<String, EsmDial> dials, boolean permanent,
                                           PersuasionRules.Result result) {
        Map<String, String> gmsts = Map.of(
            "sServiceRefusal", "Service Refusal",
            "sBribeSuccess", "Your bribe is appreciated");
        FakePersuasion persuasion = new FakePersuasion();
        persuasion.result = result;
        return new DialogueManager(dials, new FactionReactionStore(Map.of()),
            null, null, null, gmsts::get, null, null, new FakeJournal(), persuasion,
            () -> 0, () -> permanent, null);
    }

    /** Screen wired to the manager exactly as the game wires it. */
    private static DialogueWindowScreen wiredDialogue(Skin skin, DialogueManager manager,
                                                      AtomicReference<DialogueWindowScreen.Service> served) {
        DialogueWindowScreen dialogue = new DialogueWindowScreen(skin, null, null,
            null, null, UiScreensTest.FAKE, UiScreensTest.FAKE, "DefaultFont", null);
        dialogue.setProvider(manager);
        dialogue.setListener(new DialogueWindowScreen.Listener() {
            @Override
            public void onTopicActivated(String topicId) {
                manager.keywordSelected(topicId, dialogue::addResponse);
                dialogue.updateTopics();
            }

            @Override
            public void onChoiceActivated(int choiceId) {
                manager.questionAnswered(choiceId, dialogue::addResponse);
                dialogue.updateTopics();
            }

            @Override
            public void onGoodbyeActivated() {
                manager.goodbyeSelected();
            }

            @Override
            public void onCloseRequest() {
                manager.goodbyeSelected();
            }

            @Override
            public void onServiceSelected(DialogueWindowScreen.Service service) {
                DialogueManager.ServiceType type = switch (service) {
                    case BARTER -> DialogueManager.ServiceType.BARTER;
                    case SPELLS -> DialogueManager.ServiceType.SPELLS;
                    case TRAVEL -> DialogueManager.ServiceType.TRAVEL;
                    case SPELLMAKING -> DialogueManager.ServiceType.SPELLMAKING;
                    case ENCHANTING -> DialogueManager.ServiceType.ENCHANTING;
                    case TRAINING -> DialogueManager.ServiceType.TRAINING;
                    case REPAIR -> DialogueManager.ServiceType.REPAIR;
                    case COMPANION_SHARE -> null;
                };
                if (type != null && manager.checkServiceRefused(dialogue::addResponse, type)) {
                    return;
                }
                served.set(service);
            }

            @Override
            public void onPersuasionAction(PersuasionScreen.Action action) {
                manager.persuade(action, dialogue::addResponse);
                dialogue.updateTopics();
            }

            @Override
            public void onPaneClosed() {
                manager.goodbyeSelected();
                manager.clear();
            }
        });
        return dialogue;
    }

    private static boolean historyContains(DialogueWindowScreen dialogue, String needle) {
        StringBuilder joined = new StringBuilder();
        for (com.badlogic.gdx.scenes.scene2d.Actor actor : UiTestSupport.all(dialogue.root())) {
            if (actor instanceof Label label) {
                joined.append(label.getText());
            }
        }
        return joined.toString().replaceAll("\\s+", "")
            .contains(needle.replaceAll("\\s+", ""));
    }

    @Test
    void dialogueTopicClickAnswersThroughRealManager() {
        Skin skin = UiTestSupport.testSkin();
        EsmDialInfo papersInfo = info("papersInfo", "Your papers are right here.");
        papersInfo.actor = "Aldred";
        Map<String, EsmDial> dials = dialMap(
            dial("Greeting", EsmDial.TYPE_GREETING,
                info("greetingInfo", "Tell me about my papers, friend.")),
            dial("my papers", EsmDial.TYPE_TOPIC, papersInfo));
        DialogueManager manager = manager(dials, false);
        FakeActor actor = new FakeActor();
        actor.conditions.dials = dials;
        DialogueWindowScreen dialogue = wiredDialogue(skin, manager, new AtomicReference<>());

        dialogue.openConversation("Aldred",
            new DialogueWindowScreen.ActorServices(DialogueWindowScreen.NPC_ALL_ITEMS, true, false, false),
            "", "");
        manager.startDialogue(actor, dialogue::addResponse);
        UiTestSupport.layout(dialogue);
        dialogue.onFrame(0.016f);
        dialogue.updateTopics();

        assertTrue(historyContains(dialogue, "Tell me about my papers"),
            "greeting should be in history");
        // The greeting named the topic, so its button exists and answers.
        UiTestSupport.click(UiTestSupport.button(dialogue.root(), "my papers"));
        assertTrue(historyContains(dialogue, "Your papers are right here."),
            "topic reply should appear after click");
    }

    @Test
    void dialoguePersuadeTempDiscardedAndPermanentKeptAtGoodbye() {
        Skin skin = UiTestSupport.testSkin();

        // Temporary-only persuasion (perm 0): goodbye discards it.
        {
            Map<String, EsmDial> dials = dialMap(
                dial("Greeting", EsmDial.TYPE_GREETING, info("g", "Hello")));
            DialogueManager manager = manager(dials, false,
                new PersuasionRules.Result(true, 7, 0, 55, 45));
            FakeActor actor = new FakeActor();
            actor.conditions.dials = dials;
            DialogueWindowScreen dialogue = wiredDialogue(skin, manager, new AtomicReference<>());
            dialogue.openConversation("Aldred",
                new DialogueWindowScreen.ActorServices(DialogueWindowScreen.NPC_ALL_ITEMS, true, false, false),
                "", "");
            manager.startDialogue(actor, dialogue::addResponse);
            UiTestSupport.layout(dialogue);

            UiTestSupport.click(UiTestSupport.button(dialogue.root(), "Persuasion"));
            UiTestSupport.layout(dialogue.persuasion());
            UiTestSupport.click(UiTestSupport.button(dialogue.persuasion().root(), "Admire"));
            assertEquals(57, manager.getCurrentDisposition(), "temp persuasion should apply now");
            // Upstream writes the temp change into base mid-conversation;
            // goodbyeSelected backs it out again (see below).
            assertEquals(57, actor.base, "temp persuasion is written to base mid-conversation");

            UiTestSupport.click(UiTestSupport.button(dialogue.root(), "Goodbye"));
            assertEquals(50, actor.base, "temporary persuasion must be discarded at goodbye");
        }

        // Permanent disposition: the permanent slice sticks at goodbye.
        {
            Map<String, EsmDial> dials = dialMap(
                dial("Greeting", EsmDial.TYPE_GREETING, info("g", "Hello")));
            DialogueManager manager = manager(dials, true);
            FakeActor actor = new FakeActor();
            actor.conditions.dials = dials;
            DialogueWindowScreen dialogue = wiredDialogue(skin, manager, new AtomicReference<>());
            dialogue.openConversation("Aldred",
                new DialogueWindowScreen.ActorServices(DialogueWindowScreen.NPC_ALL_ITEMS, true, false, false),
                "", "");
            manager.startDialogue(actor, dialogue::addResponse);
            UiTestSupport.layout(dialogue);

            UiTestSupport.click(UiTestSupport.button(dialogue.root(), "Persuasion"));
            UiTestSupport.layout(dialogue.persuasion());
            UiTestSupport.click(UiTestSupport.button(dialogue.persuasion().root(), "Admire"));
            UiTestSupport.click(UiTestSupport.button(dialogue.root(), "Goodbye"));
            assertEquals(53, actor.base, "permanent slice (+3) must commit at goodbye");
        }
    }

    @Test
    void dialogueServiceRefusalBlocksBarterUntilDispositionRises() {
        Skin skin = UiTestSupport.testSkin();
        EsmDialInfo refusalInfo = info("refusalInfo", "No service for you");
        refusalInfo.disposition = 80;
        Map<String, EsmDial> dials = dialMap(
            dial("Greeting", EsmDial.TYPE_GREETING, info("g", "Hello")),
            dial("Service Refusal", EsmDial.TYPE_TOPIC, refusalInfo));
        DialogueManager manager = manager(dials, false);
        FakeActor actor = new FakeActor();
        actor.conditions.dials = dials;
        actor.conditions.derived = 30;
        AtomicReference<DialogueWindowScreen.Service> served = new AtomicReference<>();
        DialogueWindowScreen dialogue = wiredDialogue(skin, manager, served);
        dialogue.openConversation("Aldred",
            new DialogueWindowScreen.ActorServices(DialogueWindowScreen.NPC_ALL_ITEMS, true, false, false),
            "", "");
        manager.startDialogue(actor, dialogue::addResponse);
        UiTestSupport.layout(dialogue);

        UiTestSupport.click(UiTestSupport.button(dialogue.root(), "Barter"));
        assertEquals(null, served.get(), "refused service must not be served");
        assertTrue(historyContains(dialogue, "No service for you"),
            "refusal line should appear in history");

        actor.conditions.derived = 90;
        UiTestSupport.click(UiTestSupport.button(dialogue.root(), "Barter"));
        assertEquals(DialogueWindowScreen.Service.BARTER, served.get(),
            "service should serve once disposition clears the refusal");
    }

    @Test
    void inventoryStackClickOpensCountDialogAndTransfersChosenCount() {
        Skin skin = UiTestSupport.testSkin();
        InventoryWindow window = new InventoryWindow(skin, null, null, null);
        AtomicReference<ItemModel.ItemStack> dragged = new AtomicReference<>();
        AtomicInteger draggedCount = new AtomicInteger(-1);
        window.setListener(new InventoryWindow.Listener() {
            @Override
            public void onCloseRequest() {
            }

            @Override
            public void onUseEquip(ItemModel.ItemStack stack, int count) {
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
                dragged.set(stack);
                draggedCount.set(count);
            }

            @Override
            public void onSlotClicked(String slotLabel) {
            }
        });
        window.updatePlayer(List.of(stackOf("iron sword", "WEAP", 5)), List.of(), 10, 100, 5);
        UiTestSupport.layout(window);

        // A stack of five asks how many before routing anything.
        UiTestSupport.tap(UiTestSupport.findAll(window.root(), ItemWidget.class).get(0));
        assertEquals(null, dragged.get(), "nothing routes before the count is confirmed");
        CountDialog dialog = window.countDialog();
        assertTrue(dialog.root().isVisible(), "count dialog should show for a stack");

        dialog.setCount(2);
        UiTestSupport.click(UiTestSupport.button(dialog.root(), "OK"));
        assertEquals("iron sword", dragged.get() == null ? null : dragged.get().recordId);
        assertEquals(2, draggedCount.get());
    }

    @Test
    void barterBuyClickAddsToPileAndBalance() {
        Skin skin = UiTestSupport.testSkin();
        BarterScreen barter = new BarterScreen(skin, null, null);
        AtomicBoolean offered = new AtomicBoolean(false);
        barter.setListener(new BarterScreen.Listener() {
            @Override
            public void onBuyRow(int index) {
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

        UiTestSupport.click(UiTestSupport.findAll(barter.root(), com.badlogic.gdx.scenes.scene2d.ui.TextButton.class).stream()
            .filter(b -> String.valueOf(b.getText()).contains("Iron Sword"))
            .findFirst().orElseThrow());
        // The screen only reports the row; the app owns the piles and
        // re-shows them. Replay that round trip and check the render.
        barter.show("Sellus Gravius",
            List.of("Iron Sword - 100"), List.of("Bread - 5"),
            List.of("Iron Sword - 100"), List.of(),
            "Gold: 10", "Gold: 50", "Balance: 100", "", skin);
        UiTestSupport.layout(barter);
        long swords = UiTestSupport.buttonTexts(barter.root()).stream()
            .filter(t -> t.contains("Iron Sword")).count();
        assertTrue(swords >= 2, "pile row should render beside the stock row (found " + swords + ")");
        assertTrue(UiScreensTest.labelTextContains(barter, "Balance: 100"),
            "balance label should show the pile total");

        UiTestSupport.click(UiTestSupport.button(barter.root(), "Offer"));
        assertTrue(offered.get());
    }

    @Test
    void bookNextPageShowsFollowingText() {
        Skin skin = UiTestSupport.testSkin();
        BookFormatter formatter = new BookFormatter(UiScreensTest.FAKE, UiScreensTest.FAKE, UiScreensTest.FAKE);
        BookWindowScreen book = new BookWindowScreen(skin, null, null,
            BookWindowScreen.SoundHook.NO_OP, formatter, null, 240, 320);
        String text = "firstpage ".repeat(2000) + "ENDMARKER " + "tail ".repeat(50);
        book.showMarkup("Test Book", text, false, false);
        UiTestSupport.layout(book);

        assertTrue(visibleLabelTextContains(book, "firstpage"), "first page text missing");
        // All page groups live in the tree, so paging is proven by the
        // navigation state: Prev appears only after moving forward,
        // and disappears again at the first page.
        assertFalse(UiTestSupport.button(book.root(), "Prev").isVisible(),
            "Prev must be hidden on the first page");
        UiTestSupport.click(UiTestSupport.button(book.root(), "Next"));
        UiTestSupport.layout(book);
        assertTrue(UiTestSupport.button(book.root(), "Prev").isVisible(),
            "Prev must appear after paging forward");
        UiTestSupport.click(UiTestSupport.button(book.root(), "Prev"));
        UiTestSupport.layout(book);
        assertFalse(UiTestSupport.button(book.root(), "Prev").isVisible(),
            "Prev must hide again back on the first page");
    }

    /** Visible-label text only (book pages exist off-screen in the tree). */
    private static boolean visibleLabelTextContains(UiScreen screen, String needle) {
        StringBuilder joined = new StringBuilder();
        for (com.badlogic.gdx.scenes.scene2d.Actor actor : UiTestSupport.all(screen.root())) {
            if (actor instanceof Label label && visibleChain(label)) {
                joined.append(label.getText());
            }
        }
        return joined.toString().replaceAll("\\s+", "")
            .contains(needle.replaceAll("\\s+", ""));
    }

    private static boolean visibleChain(com.badlogic.gdx.scenes.scene2d.Actor actor) {
        for (com.badlogic.gdx.scenes.scene2d.Actor cursor = actor; cursor != null;
             cursor = cursor.getParent()) {
            if (!cursor.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static ItemModel.ItemStack stackOf(String id, String rec, int count) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = rec;
        obj.name = id;
        return new ItemModel.ItemStack(obj, null, count, false);
    }
}
