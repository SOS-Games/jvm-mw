package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.List;

import io.github.jvmmw.esm.ChargenRules;

/**
 * Chargen quiz (message + 3 answers over 10 questions) and the
 * generated-class result view in one screen. Tallies feed
 * {@code ChargenRules.generatedClassId}; question texts arrive
 * injected (Java has no Fallback store).
 */
// OpenMW mwgui/class.cpp:41 @ f4bec41 (GenerateClassResultDialog); charactercreation.cpp:542 (showClassQuestionDialog)
public final class ClassQuestionScreen extends UiScreen {
    public interface Listener {
        /** An answer was chosen for question {@code step} (0-based). */
        void onAnswer(int step, int responseIndex);

        /** Quiz finished; the generated class id is ready. */
        void onGenerated(String classId);

        /** Back pressed (quiz or result). */
        void onBack();
    }

    private final Skin skin;
    private final Table window;
    private final Label questionLabel;
    private final Table answerRows;
    private final TextButton okButton;
    private Listener listener;
    private List<ChargenRules.QuestionStep> steps = List.of();
    private int stepIndex;
    private final int[] tallies = new int[3];
    private String generatedClassId;

    // OpenMW mwgui/charactercreation.cpp:542 @ f4bec41 (showClassQuestionDialog)
    public ClassQuestionScreen(Skin skin, Drawable background, Drawable divider) {
        super("chargen-class-question", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        questionLabel = new Label("", skin);
        answerRows = new Table(skin);

        okButton = new TextButton("Next", skin);
        okButton.setVisible(false);
        okButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null && generatedClassId != null) {
                    listener.onGenerated(generatedClassId);
                }
            }
        });
        TextButton backButton = new TextButton("Back", skin);
        backButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onBack();
                }
            }
        });

        Table buttons = new Table();
        buttons.add(backButton).padRight(8f);
        buttons.add(okButton);

        window.add(questionLabel).align(Align.center).padBottom(8f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(8f).row();
        }
        window.add(answerRows).padBottom(10f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Start the quiz at question 0. */
    // OpenMW mwgui/charactercreation.cpp:518 @ f4bec41 (onClassQuestionChosen)
    public void showQuiz(List<ChargenRules.QuestionStep> steps) {
        this.steps = steps == null ? List.of() : steps;
        this.stepIndex = 0;
        this.tallies[0] = 0;
        this.tallies[1] = 0;
        this.tallies[2] = 0;
        this.generatedClassId = null;
        okButton.setVisible(false);
        rebuildQuestion();
        window.pack();
        root().setVisible(true);
    }

    /** Show the generated-class result (GenerateClassResultDialog). */
    // OpenMW mwgui/class.cpp:69 @ f4bec41 (setClassId)
    public void showResult(String classId, String className, String description) {
        this.generatedClassId = classId;
        answerRows.clear();
        String text = (className == null ? "" : className)
            + (description == null || description.isEmpty() ? "" : "\n\n" + description);
        questionLabel.setText(text);
        okButton.setVisible(true);
        window.pack();
        root().setVisible(true);
    }

    private void rebuildQuestion() {
        answerRows.clear();
        if (steps.isEmpty()) {
            questionLabel.setText("");
            return;
        }
        ChargenRules.QuestionStep step = steps.get(stepIndex);
        questionLabel.setText(step.text());
        for (int i = 0; i < step.responses().size(); i++) {
            final int index = i;
            TextButton button = new TextButton(step.responses().get(i).text(), skin);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    choose(index);
                }
            });
            answerRows.add(button).align(Align.left).fillX().padBottom(4f).row();
        }
    }

    private void choose(int responseIndex) {
        if (stepIndex >= steps.size()) {
            return;
        }
        ChargenRules.tallyAnswer(tallies, steps.get(stepIndex).responses(), responseIndex);
        if (listener != null) {
            listener.onAnswer(stepIndex, responseIndex);
        }
        stepIndex++;
        if (stepIndex >= steps.size()) {
            generatedClassId = ChargenRules.generatedClassId(tallies[0], tallies[1], tallies[2]);
            if (listener != null) {
                listener.onGenerated(generatedClassId);
            }
        } else {
            rebuildQuestion();
            window.pack();
        }
    }

    /** Current tallies copy [combat, magic, stealth]; pure accessor for tests. */
    public List<Integer> tallies() {
        List<Integer> copy = new ArrayList<>();
        copy.add(tallies[0]);
        copy.add(tallies[1]);
        copy.add(tallies[2]);
        return copy;
    }

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
