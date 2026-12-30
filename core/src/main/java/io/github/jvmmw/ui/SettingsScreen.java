package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.sosgames.engine.ui.UiScale;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tabbed options (Video/Audio/Gameplay/Controls) against an
 * in-file provider. The store and apply fan-out are
 * integrator-owned; this screen only edits staged values and
 * reports them through {@link Provider#apply}. First slice may
 * bind only existing DebugVars knobs.
 */
// OpenMW mwgui/settingswindow.cpp @ f4bec41 (SettingsWindow widget half)
public final class SettingsScreen extends UiScreen {
    /** Options tab. */
    public enum Tab { VIDEO, AUDIO, GAMEPLAY, CONTROLS, CUSTOM }

    /** One dial: slider (min..max) or toggle (min==max==1). */
    public record SettingEntry(String id, String caption, float value, float min, float max, float step, boolean toggle) {
    }

    /** Settings store the integrator supplies. */
    public interface Provider {
        List<SettingEntry> entries(Tab tab);

        void apply(String settingId, float value);
    }

    public interface Listener {
        /** OK pressed; staged values were applied. */
        void onOk();

        /** Cancel pressed; the show-time snapshot was restored first. */
        void onCancel();
    }

    private final Skin skin;
    private final Table window;
    private final Table tabRows;
    private final Table dialRows;
    private Listener listener;
    private Provider provider;
    private Tab tab = Tab.VIDEO;
    // Provider values captured on show(); Cancel re-applies them.
    private Map<String, Float> stagedSnapshot;

    // OpenMW mwgui/settingswindow.cpp @ f4bec41 (SettingsWindow ctor)
    public SettingsScreen(Skin skin, Drawable background, Drawable divider) {
        super("settings", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        window.pad(6f);
        tabRows = new Table(skin);
        dialRows = new Table(skin);

        ScrollPane list = new ScrollPane(dialRows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        // No drag-to-scroll: a mouse-down drag on a slider must adjust
        // the slider, never drag the list out from under the pointer.
        // Wheel (hoverScrollFocus) and the scrollbar still scroll.
        list.setFlickScroll(false);
        hoverScrollFocus(list);

        TextButton okButton = new TextButton("OK", skin);
        okButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onOk();
                }
            }
        });
        TextButton cancelButton = new TextButton("Cancel", skin);
        cancelButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                restoreStaged();
                if (listener != null) {
                    listener.onCancel();
                }
            }
        });

        Table buttons = new Table();
        buttons.add(cancelButton).padRight(8f);
        buttons.add(okButton);

        window.add(new Label("Options", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(tabRows).padBottom(6f).row();
        window.add(list).width(380f).height(280f).padBottom(8f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setProvider(Provider provider) {
        this.provider = provider;
    }

    /** Show the Video tab (SettingsWindow opens on video). */
    public void show() {
        tab = Tab.VIDEO;
        snapshotStaged();
        rebuild();
        window.pack();
        root().setVisible(true);
    }

    private void snapshotStaged() {
        if (provider == null) {
            stagedSnapshot = null;
            return;
        }
        Map<String, Float> snapshot = new LinkedHashMap<>();
        for (Tab entryTab : Tab.values()) {
            for (SettingEntry entry : provider.entries(entryTab)) {
                snapshot.put(entry.id(), entry.value());
            }
        }
        stagedSnapshot = snapshot;
    }

    private void restoreStaged() {
        if (provider == null || stagedSnapshot == null) {
            return;
        }
        for (Map.Entry<String, Float> staged : stagedSnapshot.entrySet()) {
            provider.apply(staged.getKey(), staged.getValue());
        }
        rebuild();
    }

    private void rebuild() {
        tabRows.clear();
        for (Tab entry : Tab.values()) {
            final Tab target = entry;
            TextButton button = new TextButton(tabCaption(entry), skin);
            button.setDisabled(entry == tab);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    tab = target;
                    rebuild();
                }
            });
            tabRows.add(button).padRight(6f);
        }
        dialRows.clear();
        List<SettingEntry> entries = provider == null ? List.of() : provider.entries(tab);
        for (SettingEntry entry : entries) {
            dialRows.add(new Label(entry.caption(), skin)).align(Align.left).width(215f).padBottom(3f);
            if (entry.toggle()) {
                TextButton toggle = new TextButton(entry.value() > 0.5f ? "On" : "Off", skin);
                toggle.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        apply(entry.id(), entry.value() > 0.5f ? 0f : 1f);
                    }
                });
                dialRows.add(toggle).padLeft(6f).padBottom(3f).row();
            } else {
                Slider slider = new Slider(entry.min(), entry.max(),
                    entry.step() > 0f ? entry.step() : 0.01f, false, skin);
                slider.setValue(entry.value());
                Label valueLabel = new Label(formatSettingValue(entry.value()), skin);
                slider.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        // No rebuild here: recreating the row mid-drag would drop the slider.
                        valueLabel.setText(formatSettingValue(slider.getValue()));
                        if (provider != null) {
                            provider.apply(entry.id(), slider.getValue());
                        }
                    }
                });
                dialRows.add(slider).width(80f).padLeft(6f).padBottom(3f);
                dialRows.add(valueLabel).width(52f).padLeft(6f).padBottom(3f).row();
            }
        }
        if (entries.isEmpty()) {
            dialRows.add(new Label("No settings", skin)).align(Align.left).row();
        }
    }

    private void apply(String settingId, float value) {
        if (provider != null) {
            provider.apply(settingId, value);
        }
        rebuild();
    }

    /**
     * Slider value readout text: integers plain, fractions trimmed
     * to the precision their magnitude can show ("0.85", "2500.5",
     * "0.0008"). Pure helper for headless tests.
     */
    static String formatSettingValue(float v) {
        if (!Float.isFinite(v)) {
            return "0";
        }
        double rounded = Math.rint(v);
        if (Math.abs(v - rounded) < 1e-4) {
            return Long.toString((long) rounded);
        }
        double a = Math.abs(v);
        int decimals = a >= 100 ? 1 : a >= 10 ? 2 : a >= 1 ? 3 : 4;
        String s = String.format(java.util.Locale.US, "%." + decimals + "f", v);
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '0') {
            end--;
        }
        if (end > 0 && s.charAt(end - 1) == '.') {
            end--;
        }
        return s.substring(0, end);
    }

    /** Tab caption; pure helper for headless tests. */
    public static String tabCaption(Tab tab) {
        return switch (tab) {
            case VIDEO -> "Video";
            case AUDIO -> "Audio";
            case GAMEPLAY -> "Gameplay";
            case CONTROLS -> "Controls";
            case CUSTOM -> "Custom";
        };
    }

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    // Tracked-window rects from [Windows] settings (windowmanagerimp.cpp:1924-1940 @ f4bec41); null = shipped defaults.
    private io.github.jvmmw.settings.WindowRectSettings.WindowSettings winSettings;

    /** Load this window's rects once; never reloaded on resize. */
    public void setSettingsStore(io.github.jvmmw.settings.SettingsStore store) {
        winSettings = io.github.jvmmw.settings.WindowRectSettings.load(store, io.github.jvmmw.settings.WindowRectSettings.Window.SETTINGS);
        // Non-button areas drag the window; release persists the regular rect (windowmanagerimp.cpp:1962-1986 @ f4bec41).
        window.addListener(WindowChrome.dragListener(window,
            new WindowRectStore(store, io.github.jvmmw.settings.WindowRectSettings.Window.SETTINGS), "settings",
            () -> window.getStage() == null ? 0f : window.getStage().getWidth(),
            () -> window.getStage() == null ? 0f : window.getStage().getHeight()));
    }

    private io.github.jvmmw.settings.WindowRectSettings.WindowRect windowRect() {
        return winSettings != null
            ? io.github.jvmmw.settings.WindowRectSettings.activeRect(winSettings)
            : io.github.jvmmw.settings.WindowRectSettings.activeRect(
                io.github.jvmmw.settings.WindowRectSettings.load(null, io.github.jvmmw.settings.WindowRectSettings.Window.SETTINGS));
    }

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        // Tracked-window anchor (settings-default.cfg:849-852 settings
        // x/y/w/h .1/.1/.8/.8 via trackWindow @ f4bec41): position
        // only; the fixed content size does not stretch to the rect.
        var trackedRect = windowRect();
        float[] rect = UiScale.fractionRect(new io.github.sosgames.engine.core.WindowRect(trackedRect.x(), trackedRect.y(), trackedRect.w(), trackedRect.h()), stageWidth, stageHeight);
        float wx = Math.max(0f, Math.min(rect[0], stageWidth - window.getWidth()));
        float wy = Math.max(0f, Math.min(rect[1] + rect[3] - window.getHeight(),
            stageHeight - window.getHeight()));
        window.setPosition(wx, wy, Align.bottomLeft);
    }
}
