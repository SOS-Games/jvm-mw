package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import io.github.sosgames.engine.ui.UiStack;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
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
}
