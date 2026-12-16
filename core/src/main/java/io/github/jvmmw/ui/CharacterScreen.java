package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.List;

/**
 * Character sheet: vitals with numbers plus pack totals. The app formats
 * the lines on open; this screen only shows them.
 */
public final class CharacterScreen extends UiScreen {
    public interface Listener {
        /** The Close button was clicked: pop this screen off the stack. */
        void onCloseRequest();
    }

    private static final float LIST_WIDTH = 460f;
    private static final float LIST_HEIGHT = 420f;

    private final Table window;
    private final Table rows;
    private Listener listener;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    public CharacterScreen(Skin skin, Drawable background, Drawable divider) {
        super("character", new Group());
        window = new Table(skin);
        window.setBackground(background);
        rows = new Table(skin);

        TextButton close = new TextButton("Close", skin);
        close.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        ScrollPane list = new ScrollPane(rows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        window.add(new Label("Character", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Image(divider)).fillX().height(2f).padBottom(6f).row();
        }
        window.add(list).width(LIST_WIDTH).height(LIST_HEIGHT).padBottom(8f).row();
        window.add(close).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show the sheet lines. Rebuilt on open only. */
    public void show(List<String> lines, Skin skin) {
        rows.clear();
        for (String line : lines) {
            rows.add(new Label(line, skin)).align(Align.left).expandX().row();
        }
        window.pack();
    }

    /** Center the sheet for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }

    /** One vitals line, for example "Health 84 / 100". */
    public static String vitalsLine(String name, float current, float max) {
        return name + " " + Math.round(current) + " / " + Math.round(max);
    }

    /** The whole sheet's lines from raw numbers. Gold shows only when held. */
    public static List<String> sheetLines(float health, float maxHealth, float magicka,
        float maxMagicka, float fatigue, float maxFatigue, int carried, int gold) {
        List<String> lines = new ArrayList<>(5);
        lines.add(vitalsLine("Health", health, maxHealth));
        lines.add(vitalsLine("Magicka", magicka, maxMagicka));
        lines.add(vitalsLine("Fatigue", fatigue, maxFatigue));
        lines.add("Items carried: " + carried);
        if (gold > 0) {
            lines.add("Gold: " + gold);
        }
        return lines;
    }
}
