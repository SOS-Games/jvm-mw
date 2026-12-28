package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import io.github.sosgames.engine.ui.UiStack;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import io.github.jvmmw.actor.ChargenController;
import io.github.jvmmw.actor.PlayerIdentity;
import io.github.jvmmw.esm.ChargenRules;
import io.github.jvmmw.esm.EsmClass;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chargen boot seating: New (start) resets stale identity and lands
 * on the name screen; Next writes the name through the callback.
 */
class UiChargenFlowTest {

    @Test
    void startResetsIdentityAndShowsNameScreen() {
        Skin skin = UiTestSupport.testSkin();
        UiStack stack = new UiStack(new Group(), new Group());
        PlayerIdentity identity = new PlayerIdentity();
        identity.name = "Stale Hero";
        ChargenNameScreen nameScreen = new ChargenNameScreen(skin, null, null);
        RaceDialogScreen raceScreen = new RaceDialogScreen(skin, null, null);
        MainMenuScreen mainMenu = new MainMenuScreen(skin, null, null);
        AtomicReference<String> named = new AtomicReference<>();
        ChargenController controller = new ChargenController(stack, identity,
            nameScreen, raceScreen,
            new ClassChoiceScreen(skin, null, null),
            new PickClassScreen(skin, null, null),
            new CreateClassScreen(skin, null, null),
            new ClassQuestionScreen(skin, null, null),
            new BirthDialogScreen(skin, null, null),
            new ReviewScreen(skin, null, null),
            mainMenu,
            List.of(), List.of(), List.of(), List.of(),
            java.util.Map.of(), List.of(), null,
            List.of(),
            new ChargenController.ApplyCallback() {
                @Override
                public void onName(String name) {
                    named.set(name);
                }

                @Override
                public void onRace(String raceId, boolean female, String headId, String hairId) {
                }

                @Override
                public void onClass(EsmClass clazz) {
                }

                @Override
                public void onBirthsign(String birthsignId) {
                }

                @Override
                public void onBuild(PlayerIdentity id,
                                    io.github.jvmmw.esm.PlayerBuildRules.BuildResult result) {
                }

                @Override
                public void onFinished() {
                }
            });
        stack.push(mainMenu);

        controller.start();

        assertEquals("", identity.name);
        assertSame(nameScreen, stack.topScreen());

        List<TextField> fields = UiTestSupport.findAll(nameScreen.root(), TextField.class);
        assertEquals(1, fields.size());
        fields.get(0).setText("Test Hero");
        UiTestSupport.layout(nameScreen);
        UiTestSupport.click(UiTestSupport.button(nameScreen.root(), "Next"));

        assertEquals("Test Hero", named.get());
        assertEquals("Test Hero", identity.name);
        assertNotNull(stack.topScreen());
    }

    // mainmenu.cpp:297-322 @ f4bec41: Save/Return only while a
    // game runs, Credits only pre-game, Load only with saves.
    // Save/Return clicks route to the controller callback.
    @Test
    void mainMenuSaveReturnRoutingAndVisibility() {
        Skin skin = UiTestSupport.testSkin();
        UiStack stack = new UiStack(new Group(), new Group());
        MainMenuScreen mainMenu = new MainMenuScreen(skin, null, null);
        assertEquals(List.of("New", "Load", "Options", "Data Files", "Credits", "Exit"),
            mainMenu.visibleCaptions());
        mainMenu.setLoadAvailable(false);
        assertEquals(List.of("New", "Options", "Data Files", "Credits", "Exit"),
            mainMenu.visibleCaptions());
        mainMenu.setInGame(true);
        mainMenu.setLoadAvailable(true);
        assertEquals(List.of("Return", "New", "Save", "Load", "Options", "Data Files", "Exit"),
            mainMenu.visibleCaptions());
        java.util.concurrent.atomic.AtomicBoolean saved = new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.atomic.AtomicBoolean returned = new java.util.concurrent.atomic.AtomicBoolean();
        ChargenController controller = new ChargenController(stack, new PlayerIdentity(),
            new ChargenNameScreen(skin, null, null), new RaceDialogScreen(skin, null, null),
            new ClassChoiceScreen(skin, null, null),
            new PickClassScreen(skin, null, null),
            new CreateClassScreen(skin, null, null),
            new ClassQuestionScreen(skin, null, null),
            new BirthDialogScreen(skin, null, null),
            new ReviewScreen(skin, null, null),
            mainMenu,
            List.of(), List.of(), List.of(), List.of(),
            java.util.Map.of(), List.of(), null,
            List.of(),
            new ChargenController.ApplyCallback() {
                @Override public void onName(String name) { }
                @Override public void onRace(String raceId, boolean female, String headId, String hairId) { }
                @Override public void onClass(EsmClass clazz) { }
                @Override public void onBirthsign(String birthsignId) { }
                @Override public void onBuild(PlayerIdentity id,
                    io.github.jvmmw.esm.PlayerBuildRules.BuildResult result) { }
                @Override public void onFinished() { }
                @Override public void onSaveGame() {
                    saved.set(true);
                }
                @Override public void onReturnGame() {
                    returned.set(true);
                }
            });
        UiTestSupport.layout(mainMenu);
        UiTestSupport.click(UiTestSupport.button(mainMenu.root(), "Save"));
        assertTrue(saved.get(), "Save click routes to onSaveGame");
        UiTestSupport.click(UiTestSupport.button(mainMenu.root(), "Return"));
        assertTrue(returned.get(), "Return click routes to onReturnGame");
    }

    // charactercreation.cpp:707-722 @ f4bec41: with script
    // sequencing on, a banked completion (live stage below
    // CSE_NameChosen) pops the name dialog and pushes nothing;
    // the script's EnableRaceMenu advance shows the race
    // dialog. Sequencing off keeps the direct push above.
    @Test
    void scriptSequencingBanksNameCompletionUntilScriptAdvances() {
        Skin skin = UiTestSupport.testSkin();
        UiStack stack = new UiStack(new Group(), new Group());
        PlayerIdentity identity = new PlayerIdentity();
        ChargenNameScreen nameScreen = new ChargenNameScreen(skin, null, null);
        RaceDialogScreen raceScreen = new RaceDialogScreen(skin, null, null);
        MainMenuScreen mainMenu = new MainMenuScreen(skin, null, null);
        AtomicReference<String> named = new AtomicReference<>();
        ChargenController controller = new ChargenController(stack, identity,
            nameScreen, raceScreen,
            new ClassChoiceScreen(skin, null, null),
            new PickClassScreen(skin, null, null),
            new CreateClassScreen(skin, null, null),
            new ClassQuestionScreen(skin, null, null),
            new BirthDialogScreen(skin, null, null),
            new ReviewScreen(skin, null, null),
            mainMenu,
            List.of(), List.of(), List.of(), List.of(),
            java.util.Map.of(), List.of(), null,
            List.of(),
            new ChargenController.ApplyCallback() {
                @Override
                public void onName(String name) {
                    named.set(name);
                }

                @Override
                public void onRace(String raceId, boolean female, String headId, String hairId) {
                }

                @Override
                public void onClass(EsmClass clazz) {
                }

                @Override
                public void onBirthsign(String birthsignId) {
                }

                @Override
                public void onBuild(PlayerIdentity id,
                                    io.github.jvmmw.esm.PlayerBuildRules.BuildResult result) {
                }

                @Override
                public void onFinished() {
                }
            });
        controller.setScriptSequencingEnabled(true);
        stack.push(mainMenu);

        controller.start();

        List<TextField> fields = UiTestSupport.findAll(nameScreen.root(), TextField.class);
        assertEquals(1, fields.size());
        fields.get(0).setText("Script Hero");
        UiTestSupport.layout(nameScreen);
        UiTestSupport.click(UiTestSupport.button(nameScreen.root(), "Next"));

        assertEquals("Script Hero", named.get());
        assertEquals(ChargenRules.CreationStage.CSE_NAME_CHOSEN, controller.stage());
        assertNull(stack.topScreen());

        controller.showScriptMode(ChargenRules.GuiMode.GM_RACE);

        assertSame(raceScreen, stack.topScreen());
    }

    // Scripted Random: values are consumed in queue order, each
    // reduced modulo the requested bound; draws() counts them.
    private static final class ScriptedRandom extends Random {
        private static final long serialVersionUID = 1L;
        private final int[] values;
        private int pos;

        ScriptedRandom(int... values) {
            this.values = values;
        }

        @Override
        public int nextInt(int bound) {
            return Math.floorMod(values[pos++], bound);
        }

        int draws() {
            return pos;
        }
    }

    private static void clickFirstAnswer(ClassQuestionScreen questionScreen) {
        UiTestSupport.layout(questionScreen);
        for (com.badlogic.gdx.scenes.scene2d.ui.TextButton button
                : UiTestSupport.findAll(questionScreen.root(), TextButton.class)) {
            String text = button.getText().toString();
            if (!text.equals("Back") && !text.equals("Next")) {
                UiTestSupport.click(button);
                return;
            }
        }
        throw new AssertionError("no answer button");
    }

    // charactercreation.cpp:660, 61, 544 @ f4bec41: each question
    // rolls when reached, interleaved with other draws on the
    // shared source. Queue: Q1 roll 1 (first answer Combat), an
    // interleaved draw 4, Q2 roll 2 (first answer Magic; a
    // pre-roll would have dealt Q2 the 4 -> first answer
    // Stealth), then Q3..Q10 roll 0 (first answer Combat).
    // Ten first-answer clicks tally Combat 9, Magic 1 -> Warrior
    // (charactercreation.cpp:550-552 @ f4bec41).
    @Test
    void lazyQuizRollsPerQuestionThroughController() {
        Skin skin = UiTestSupport.testSkin();
        UiStack stack = new UiStack(new Group(), new Group());
        PlayerIdentity identity = new PlayerIdentity();
        ClassQuestionScreen questionScreen = new ClassQuestionScreen(skin, null, null);
        ScriptedRandom quizRandom = new ScriptedRandom(1, 4, 2, 0, 0, 0, 0, 0, 0, 0, 0);
        ChargenController controller = new ChargenController(stack, identity,
            new ChargenNameScreen(skin, null, null),
            new RaceDialogScreen(skin, null, null),
            new ClassChoiceScreen(skin, null, null),
            new PickClassScreen(skin, null, null),
            new CreateClassScreen(skin, null, null),
            questionScreen,
            new BirthDialogScreen(skin, null, null),
            new ReviewScreen(skin, null, null),
            new MainMenuScreen(skin, null, null),
            List.of(), List.of(), List.of(), List.of(),
            java.util.Map.of(), List.of(), null,
            List.of(),
            new ChargenController.ApplyCallback() {
                @Override
                public void onName(String name) {
                }

                @Override
                public void onRace(String raceId, boolean female, String headId, String hairId) {
                }

                @Override
                public void onClass(EsmClass clazz) {
                }

                @Override
                public void onBirthsign(String birthsignId) {
                }

                @Override
                public void onBuild(PlayerIdentity id,
                                    io.github.jvmmw.esm.PlayerBuildRules.BuildResult result) {
                }

                @Override
                public void onFinished() {
                }
            });
        controller.setQuizRandom(quizRandom);

        controller.showScriptMode(ChargenRules.GuiMode.GM_CLASS_GENERATE);

        assertSame(questionScreen, stack.topScreen());
        // Only Q1 has rolled; the other nine are untouched.
        assertEquals(1, quizRandom.draws());
        // Interleaved draw on the shared source between questions.
        assertEquals(4, quizRandom.nextInt(100));

        clickFirstAnswer(questionScreen);
        // Q2 rolled after the first answer, from the post-interleave state.
        assertEquals(3, quizRandom.draws());
        assertEquals(List.of(1, 0, 0), questionScreen.tallies());

        clickFirstAnswer(questionScreen);
        assertEquals(4, quizRandom.draws());
        assertEquals(List.of(1, 1, 0), questionScreen.tallies());

        for (int i = 0; i < 8; i++) {
            clickFirstAnswer(questionScreen);
        }
        // Ten quiz rolls + the one interleave; the result rolls nothing.
        assertEquals(11, quizRandom.draws());
        assertEquals(List.of(9, 1, 0), questionScreen.tallies());
        boolean warriorShown = false;
        for (Label label : UiTestSupport.findAll(questionScreen.root(), Label.class)) {
            if (label.getText().toString().equals("Warrior")) {
                warriorShown = true;
            }
        }
        org.junit.jupiter.api.Assertions.assertTrue(warriorShown);
    }
}
