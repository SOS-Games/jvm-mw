package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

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

import java.util.List;

/**
 * Creation review page over {@link StatsSheetModel}: name, race,
 * class, and sign rows jump back to their dialog; vitals,
 * attributes, and grouped skills render as sheet lines.
 */
// OpenMW mwgui/review.cpp:36 @ f4bec41 (ReviewDialog)
public final class ReviewScreen extends UiScreen {
    /** Chargen section a review row jumps back to. */
    public enum Section { NAME, RACE, CLASS, BIRTHSIGN }

    public interface Listener {
        /** A review row was clicked; return to that section. */
        void onJumpTo(Section section);

        /** Begin pressed: creation is complete. */
        void onBegin();

        /** Back pressed. */
        void onBack();
    }

    private final Skin skin;
    private final Table window;
    private final Table identityRows;
    private final Table sheetRows;
    private Listener listener;

    // OpenMW mwgui/review.cpp:36 @ f4bec41 (ReviewDialog ctor)
    public ReviewScreen(Skin skin, Drawable background, Drawable divider) {
        super("chargen-review", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        identityRows = new Table(skin);
        sheetRows = new Table(skin);

        ScrollPane list = new ScrollPane(sheetRows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton beginButton = new TextButton("Begin", skin);
        beginButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onBegin();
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
        buttons.add(beginButton);

        window.add(new Label("Review", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(identityRows).padBottom(6f).row();
        window.add(list).width(380f).height(300f).padBottom(8f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /**
     * Show the review. Identity rows carry the jump targets;
     * the sheet lines come from StatsSheetModel.build.
     */
    // OpenMW mwgui/review.cpp:134 @ f4bec41 (onOpen)
    public void show(String playerName, String raceName, String className, String birthSignName,
                     SheetData input) {
        identityRows.clear();
        addIdentityRow("Name: " + nullToEmpty(playerName), Section.NAME);
        addIdentityRow("Race: " + nullToEmpty(raceName), Section.RACE);
        addIdentityRow("Class: " + nullToEmpty(className), Section.CLASS);
        addIdentityRow("Sign: " + nullToEmpty(birthSignName), Section.BIRTHSIGN);
        sheetRows.clear();
        for (String line : StatsSheetModel.build(input)) {
            sheetRows.add(new Label(line, skin)).align(Align.left).row();
        }
        window.pack();
        root().setVisible(true);
    }

    private void addIdentityRow(String caption, Section section) {
        TextButton button = new TextButton(caption, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onJumpTo(section);
                }
            }
        });
        identityRows.add(button).align(Align.left).fillX().row();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    // OpenMW mwgui/review.cpp:140 @ f4bec41 (onFrame): no live tick needed; lines rebuild in show().

    /** OpenMW review never exits via Esc (review.hpp:29 exit()). */
    @Override
    public boolean canExit() {
        return false;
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
