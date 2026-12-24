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
 * Known-spell picker for quickkey magic assignment. The
 * integrator supplies the spell rows and applies the pick to
 * {@code QuickKeys.assignMagic}.
 */
// OpenMW mwgui/quickkeysmenu.cpp @ f4bec41 (MagicSelectionDialog)
public final class MagicSelectionScreen extends UiScreen {
    /** One pickable spell row. */
    public record SpellOption(String id, String name) {
    }

    public interface Listener {
        /** A spell was picked (index into the shown list). */
        void onPicked(SpellOption spell);

        /** Cancel pressed. */
        void onCancel();
    }

    private final Skin skin;
    private final Table window;
    private final Table rows;
    private Listener listener;

    // OpenMW mwgui/quickkeysmenu.cpp @ f4bec41 (MagicSelectionDialog ctor)
    public MagicSelectionScreen(Skin skin, Drawable background, Drawable divider) {
        super("magic-selection", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        rows = new Table(skin);

        ScrollPane list = new ScrollPane(rows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton cancel = new TextButton("Cancel", skin);
        cancel.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCancel();
                }
            }
        });

        window.add(new Label("Select spell", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(list).width(320f).height(280f).padBottom(8f).row();
        window.add(cancel).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show the pickable spells. */
    // OpenMW mwgui/quickkeysmenu.cpp @ f4bec41 (MagicSelectionDialog::setSpells equivalent)
    public void show(List<SpellOption> spells) {
        rows.clear();
        for (SpellOption spell : spells) {
            TextButton button = new TextButton(spell.name(), skin);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    if (listener != null) {
                        listener.onPicked(spell);
                    }
                }
            });
            rows.add(button).align(Align.left).fillX().row();
        }
        if (spells.isEmpty()) {
            rows.add(new Label("No spells known", skin)).align(Align.left).row();
        }
        window.pack();
        root().setVisible(true);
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
