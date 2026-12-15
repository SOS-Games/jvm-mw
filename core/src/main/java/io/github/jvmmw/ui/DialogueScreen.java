package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.List;

/**
 * Dialogue pane, laid out like OpenMW's dialogue window: a
 * scrolling history on the left (speaker name, greeting, then each
 * reply appended), and a right column with the disposition value,
 * the topic list, and the Goodbye button. The app owns the
 * conversation state; this screen only shows text and reports
 * clicks. Rebuild happens on show only, never per frame.
 */
public final class DialogueScreen extends UiScreen {
    public interface Listener {
        void onTopic(int index);
        /** The Goodbye button was clicked: pop this screen off the stack. */
        void onCloseRequest();
        /** This screen left the stack, by button or Esc. */
        void onPaneClosed();
    }

    private static final float HISTORY_WIDTH = 334f;
    private static final float HISTORY_HEIGHT = 330f;
    private static final float SIDE_WIDTH = 196f;
    private static final float TOPICS_HEIGHT = 272f;

    private final Table window;
    private final Table topics;
    private final Label response;
    private final Label dispositionLabel;
    private final ScrollPane responsePane;
    private Listener listener;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    public DialogueScreen(Skin skin, Drawable background, Drawable divider) {
        super("dialogue", new Group());
        window = new Table(skin);
        window.setBackground(background);
        response = new Label("", skin);
        response.setWrap(true);
        response.setWidth(HISTORY_WIDTH);
        response.setAlignment(Align.topLeft);
        dispositionLabel = new Label("Disposition", skin);
        topics = new Table(skin);

        responsePane = new ScrollPane(response, skin);
        responsePane.setFadeScrollBars(false);
        responsePane.setScrollingDisabled(true, false);
        hoverScrollFocus(responsePane);

        ScrollPane topicList = new ScrollPane(topics, skin);
        topicList.setFadeScrollBars(false);
        topicList.setScrollingDisabled(true, false);
        hoverScrollFocus(topicList);

        Table right = new Table(skin);
        right.add(dispositionLabel).align(Align.left).expandX().padBottom(6f).row();
        right.add(topicList).width(SIDE_WIDTH).height(TOPICS_HEIGHT).padBottom(8f).row();
        TextButton goodbye = new TextButton("Goodbye", skin);
        goodbye.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });
        right.add(goodbye).width(SIDE_WIDTH).height(23f).align(Align.left);

        window.add(responsePane).width(HISTORY_WIDTH).height(HISTORY_HEIGHT).padRight(12f);
        window.add(right);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override
    public void onExit() {
        if (listener != null) {
            listener.onPaneClosed();
        }
    }

    /** Show a greeting and its topics. Topic order matches the given list. */
    public void show(String heading, String greetingText, List<String> topicLabels, Skin skin) {
        response.setText(heading == null || heading.isEmpty()
            ? greetingText : heading + "\n\n" + greetingText);
        responsePane.setScrollY(Float.MAX_VALUE);
        topics.clear();
        for (int i = 0; i < topicLabels.size(); i++) {
            final int index = i;
            TextButton topic = new TextButton(topicLabels.get(i), skin);
            topic.getLabel().setAlignment(Align.left);
            topic.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    if (listener != null) {
                        listener.onTopic(index);
                    }
                }
            });
            topics.add(topic).align(Align.left).expandX().padLeft(4f).row();
        }
        window.pack();
    }

    /** Append a reply to the history and scroll to the newest text. */
    public void setResponse(String text) {
        String current = response.getText().toString();
        response.setText(current.isEmpty() ? text : current + "\n\n" + text);
        // Layout clamps this to the bottom on the next frame.
        responsePane.setScrollY(Float.MAX_VALUE);
    }

    /** Disposition shown at the top of the right column. */
    public void setDisposition(int value) {
        dispositionLabel.setText("Disposition " + value);
    }

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
