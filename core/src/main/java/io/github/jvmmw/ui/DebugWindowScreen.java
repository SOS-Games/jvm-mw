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
 * Log Viewer + Bullet Profiler + Lua tabs. The app supplies a
 * bounded log ring buffer, FrameProfiler rows, and Lua stage
 * rows behind the in-file providers, opens the window from
 * the F11 debug toggles through the UiStack, and refreshes it
 * on a throttle while visible.
 */
// OpenMW mwgui/debugwindow.cpp @ f4bec41 (DebugWindow widget half)
public final class DebugWindowScreen extends UiScreen {
    /** Debug tab. */
    public enum Tab { LOG, PROFILER, LUA }

    /** Log lines source (integrator hook; the app binds its ring buffer). */
    public interface LogProvider {
        List<String> logLines();
    }

    /** Profiler rows source (integrator maps FrameProfiler counters). */
    public interface ProfilerProvider {
        List<String> profilerRows();
    }

    /** Lua rows source (integrator maps load/stage counters; plain strings). */
    public interface LuaProvider {
        List<String> luaRows();
    }

    private final Skin skin;
    private final Table window;
    private final Table tabRows;
    private final Table bodyRows;
    private LogProvider logProvider;
    private ProfilerProvider profilerProvider;
    private LuaProvider luaProvider;
    private Runnable closeAction;
    private Tab tab = Tab.LOG;

    // OpenMW mwgui/debugwindow.cpp @ f4bec41 (DebugWindow ctor)
    public DebugWindowScreen(Skin skin, Drawable background, Drawable divider) {
        super("debugwindow", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        tabRows = new Table(skin);
        bodyRows = new Table(skin);

        ScrollPane list = new ScrollPane(bodyRows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton close = new TextButton("Close", skin);
        close.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (closeAction != null) {
                    closeAction.run();
                } else {
                    root().setVisible(false);
                }
            }
        });

        window.add(new Label("Debug", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(tabRows).padBottom(6f).row();
        window.add(list).width(440f).height(300f).padBottom(8f).row();
        window.add(close).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setLogProvider(LogProvider provider) {
        this.logProvider = provider;
    }

    public void setProfilerProvider(ProfilerProvider provider) {
        this.profilerProvider = provider;
    }

    public void setLuaProvider(LuaProvider provider) {
        this.luaProvider = provider;
    }

    /** Stack pop wiring: runs instead of hiding the root when set. */
    public void setCloseAction(Runnable closeAction) {
        this.closeAction = closeAction;
    }

    /** Show the Log Viewer tab. */
    public void show() {
        tab = Tab.LOG;
        rebuild();
        window.pack();
        root().setVisible(true);
    }

    /** Re-read the active provider (call per frame or on demand). */
    public void refresh() {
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
        bodyRows.clear();
        List<String> lines = switch (tab) {
            case LOG -> logProvider == null ? List.of() : logProvider.logLines();
            case PROFILER -> profilerProvider == null ? List.of() : profilerProvider.profilerRows();
            case LUA -> luaProvider == null ? List.of() : luaProvider.luaRows();
        };
        for (String line : lines) {
            bodyRows.add(new Label(line, skin)).align(Align.left).row();
        }
        if (lines.isEmpty()) {
            bodyRows.add(new Label(switch (tab) {
                case LOG -> "No log lines";
                case PROFILER -> "No profiler rows";
                case LUA -> "No Lua rows";
            }, skin)).align(Align.left).row();
        }
    }

    /** Tab caption; pure helper for headless tests. */
    public static String tabCaption(Tab tab) {
        return switch (tab) {
            case LOG -> "Log Viewer";
            case PROFILER -> "Bullet Profiler";
            case LUA -> "Lua";
        };
    }

    public Tab currentTab() {
        return tab;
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
