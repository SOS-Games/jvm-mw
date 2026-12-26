package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.jvmmw.esm.PluginLoadOrder;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Load-order window: every discovered content file with enable
 * toggle and move up/down, over the pure rules in
 * {@link PluginLoadOrder}. Presentational shell only — discovery
 * (filenames + header masters) and persistence (the saved
 * {@code content} list) are integrator-owned. Rows are seeded
 * from the {@link Provider} on {@link #open()}/{@link #refresh()};
 * each toggle, move, or repair fires
 * {@link Listener#onOrderChanged} with the full new enabled
 * sequence so the integrator can persist it in one place.
 *
 * <p>Upstream has no in-game equivalent: OpenMW loads the cfg
 * content list verbatim in order (worldimp.cpp:2784-2798
 * @ f4bec41) and aborts on a late/missing master
 * (esmloader.cpp:50-55 @ f4bec41), so the ordering rules here
 * mirror those loader semantics (PluginLoadOrder) rather than a
 * widget. The status line reports the first remaining violation
 * from {@link PluginLoadOrder#validate} over the enabled rows.
 */
public final class LoadOrderScreen extends UiScreen {
    /** Row source the integrator supplies (discovery + saved state). */
    public interface Provider {
        /** Discovered plugins in display order, masters as declared. */
        List<PluginLoadOrder.Plugin> plugins();

        /**
         * Enabled file names or normalized keys; null means every
         * plugin is enabled. Disabled plugins still show as rows.
         */
        Set<String> enabled();
    }

    public interface Listener {
        /** Close was clicked: pop this screen. */
        void onCloseRequest();

        /**
         * Enable/order changed: the full enabled content sequence
         * in load order (original case), ready to persist.
         */
        void onOrderChanged(List<String> enabledContentNames);
    }

    private final Skin skin;
    private final Table window;
    private final Table rowsBox;
    private final Label statusLabel;

    private Provider provider;
    private Listener listener;
    private List<PluginLoadOrder.Plugin> working = new ArrayList<>();
    private final Set<String> enabledKeys = new LinkedHashSet<>();

    public LoadOrderScreen(Skin skin, Drawable background, Drawable divider) {
        super("loadorder", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        rowsBox = new Table(skin);
        statusLabel = new Label("", skin);

        ScrollPane list = new ScrollPane(rowsBox, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton repair = new TextButton("Repair order", skin);
        repair.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onRepairClicked();
            }
        });
        TextButton close = new TextButton("Close", skin);
        close.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });
        Table buttons = new Table();
        buttons.add(repair).padRight(8f);
        buttons.add(close);

        window.add(new Label("Load Order", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(list).width(560f).height(320f).padBottom(6f).row();
        window.add(statusLabel).align(Align.center).padBottom(6f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setProvider(Provider provider) {
        this.provider = provider;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Seeds rows from the provider and shows the window. */
    public void open() {
        refresh();
        onEnter();
    }

    /** Re-reads the provider into the working rows (no callback fired). */
    public void refresh() {
        working = provider == null || provider.plugins() == null
            ? new ArrayList<>()
            : new ArrayList<>(provider.plugins());
        enabledKeys.clear();
        Set<String> enabled = provider == null ? null : provider.enabled();
        if (enabled == null) {
            for (PluginLoadOrder.Plugin plugin : working) {
                enabledKeys.add(PluginLoadOrder.normalize(plugin.name()));
            }
        } else {
            for (String name : enabled) {
                enabledKeys.add(PluginLoadOrder.normalize(name));
            }
        }
        rebuild();
    }

    /** Enabled plugin rows in current display order. */
    public List<PluginLoadOrder.Plugin> enabledOrder() {
        return PluginLoadOrder.enabledOrder(working, enabledKeys);
    }

    /** Enabled content names in load order, as persisted. */
    public List<String> enabledContentNames() {
        return PluginLoadOrder.contentNames(enabledOrder());
    }

    public boolean isEnabled(String name) {
        return enabledKeys.contains(PluginLoadOrder.normalize(name));
    }

    private void rebuild() {
        rowsBox.clear();
        if (working.isEmpty()) {
            rowsBox.add(new Label("No content files found", skin)).align(Align.left).row();
        }
        for (int i = 0; i < working.size(); i++) {
            final int index = i;
            final PluginLoadOrder.Plugin plugin = working.get(i);
            boolean enabled = isEnabled(plugin.name());
            TextButton toggle = new TextButton((enabled ? "[x] " : "[ ] ") + plugin.name(), skin);
            toggle.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    onToggleClicked(plugin);
                }
            });
            String masters = plugin.masters().isEmpty()
                ? ""
                : "after: " + String.join(", ", plugin.masters());
            TextButton up = new TextButton("Up", skin);
            up.setDisabled(index == 0);
            up.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    onMoveClicked(plugin, true);
                }
            });
            TextButton down = new TextButton("Down", skin);
            down.setDisabled(index == working.size() - 1);
            down.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    onMoveClicked(plugin, false);
                }
            });
            rowsBox.add(toggle).align(Align.left).padRight(6f);
            rowsBox.add(new Label(masters, skin)).align(Align.left).expandX().padRight(6f);
            rowsBox.add(up).padRight(4f);
            rowsBox.add(down).row();
        }
        PluginLoadOrder.Validation validation = PluginLoadOrder.validate(enabledOrder());
        if (validation.isValid()) {
            statusLabel.setText("");
        } else {
            PluginLoadOrder.Violation first = validation.violations().get(0);
            statusLabel.setText(validation.violations().size()
                + " load-order problem(s): " + first.kind() + " " + first.plugin()
                + " <- " + first.master());
        }
        window.pack();
    }

    private void onToggleClicked(PluginLoadOrder.Plugin plugin) {
        String key = PluginLoadOrder.normalize(plugin.name());
        if (!enabledKeys.remove(key)) {
            enabledKeys.add(key);
        }
        rebuild();
        fireOrderChanged();
    }

    private void onMoveClicked(PluginLoadOrder.Plugin plugin, boolean up) {
        working = up
            ? PluginLoadOrder.moveUp(working, plugin.name())
            : PluginLoadOrder.moveDown(working, plugin.name());
        rebuild();
        fireOrderChanged();
    }

    /** Masters-first repair over the enabled rows; disabled rows keep their tail positions. */
    private void onRepairClicked() {
        List<PluginLoadOrder.Plugin> repaired = PluginLoadOrder.repair(enabledOrder()).order();
        List<PluginLoadOrder.Plugin> next = new ArrayList<>(repaired);
        for (PluginLoadOrder.Plugin plugin : working) {
            if (!isEnabled(plugin.name())) {
                next.add(plugin);
            }
        }
        working = next;
        rebuild();
        fireOrderChanged();
    }

    private void fireOrderChanged() {
        if (listener != null) {
            listener.onOrderChanged(enabledContentNames());
        }
    }

    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
