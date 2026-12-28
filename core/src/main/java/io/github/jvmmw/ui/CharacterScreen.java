package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.sosgames.engine.ui.WindowMaximizeGesture;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.TitlePlate;

import io.github.sosgames.engine.ui.StatRow;

import io.github.sosgames.engine.ui.DynamicStatBar;

import io.github.sosgames.engine.ui.Divider;

import io.github.sosgames.engine.ui.UiScale;

import io.github.sosgames.engine.ui.PinState;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Character sheet, rebuilt at the literal OpenMW layout geometry
 * (root 500x342 design px). {@link #show(SheetData, Skin)}
 * builds the pane layout from a structured snapshot; the older
 * {@link #show(List, Skin)} plain-lines mode stays as a fallback.
 * There is no Close button (OpenMW has none here): Esc / the UI
 * stack pops this screen, and {@link Listener#onCloseRequest()}
 * stays in the API for existing callers.
 *
 * <p>Geometry source: openmw_stats_window.layout (shipped MyGUI
 * copy). Data mapping source: statswindow.cpp. Both @ f4bec41.
 */
public final class CharacterScreen extends UiScreen {
    public interface Listener {
        /** Kept for API compatibility; no button fires it any more. */
        void onCloseRequest();
    }

    // OpenMW openmw_stats_window.layout:4 @ f4bec41 (root Window 500x342)
    private static final float WINDOW_W = 500f;
    private static final float WINDOW_H = 342f;
    // Layout boxes sit 8px from the window edge (layout:11,72,115,125);
    // the panel frame padding already insets content by 8, so box
    // columns start at the content origin.
    private static final float BOX_GAP = 8f;
    private static final float BOX_W = 212f;
    // Children sit 4px inside their box (layout:13,73,117,126).
    private static final float BOX_PAD = 4f;
    private static final float INNER_W = 204f;
    // Vitals rows: label 70 wide, bar at x74, 130x18 (layout:18-27 etc.).
    private static final float VITAL_LABEL_W = 70f;
    private static final float VITAL_BAR_W = 130f;
    private static final float ROW_H = 18f;
    // Skill area coords (statswindow.cpp:551-553 @ f4bec41): name starts
    // at x10, name+value span is 206 (166 + 40 value), inside the
    // 240-wide SkillView (layout:126).
    private static final float SKILL_X = 10f;
    private static final float SKILL_SPAN_W = 206f;
    private static final float SEPARATOR_W = 202f;
    // Fallback plain-lines list size (pre-rebuild geometry, kept).
    private static final float LIST_WIDTH = 460f;
    private static final float LIST_HEIGHT = 420f;
    // Bar fills: deepened toward the OpenMW bar textures
    // (MW_HealthBar etc. read darker than the HUD house colours).
    private static final float HEALTH_R = 0.62f;
    private static final float HEALTH_G = 0.08f;
    private static final float HEALTH_B = 0.08f;
    private static final float MAGICKA_R = 0.08f;
    private static final float MAGICKA_G = 0.14f;
    private static final float MAGICKA_B = 0.62f;
    private static final float FATIGUE_R = 0.1f;
    private static final float FATIGUE_G = 0.5f;
    private static final float FATIGUE_B = 0.16f;

    private final Table window;
    private final Table body;
    private final Skin skin;
    private final Drawable background;
    private final Drawable boxBackground;
    private final Drawable divider;
    private final TitlePlate titlePlate;
    // WindowPinnableBase pin (windowpinnablebase.cpp @ f4bec41), mirroring MapScreen.
    private final PinState pinState = new PinState();
    private final Image pinButton;
    private final Drawable pinUpArt;
    private final Drawable pinDownArt;
    private Runnable pinToggleCallback;
    private Runnable hiddenToggleCallback;
    private Listener listener;
    private Texture whiteTexture;
    private TextureRegion whiteRegion;
    // Last pane-mode show, for fraction relayout on resize.
    private SheetData lastInput;
    private Skin lastSkin;
    private boolean paneMode;
    private float curW = WINDOW_W;
    private float curH = WINDOW_H;
    // Border-resize adoption (WindowChrome.resizeListener), mirroring
    // MapScreen: hover maps zones via MwCursors.cursorForZone,
    // drag proposals apply through applyResize. Suppressed while an
    // item drag is active (drop_ground precedence, DragAndDrop.java:109):
    // the integrator wires the supplier to DragAndDrop.isOnDragAndDrop;
    // unwired, hover and resize behave as if no item drag is active.
    private BooleanSupplier itemDragActive = () -> false;
    // User-resized window size (0 = design size). onResize
    // re-applies it, clamped [design size, stage], unless the
    // maximized rect wins.
    private float userW;
    private float userH;
    private float lastStageW;
    private float lastStageH;
    // Last resize pointer name applied by hover, or null.
    private String hoverCursor;
    // Retained so border resizes persist through the same store the
    // move drag uses (bound in setSettingsStore).
    private WindowRectStore rectStore;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    public CharacterScreen(Skin skin, Drawable background, Drawable divider) {
        this(skin, background, divider, null, null, null);
    }

    /**
     * @param titlePlateBackground caption plate drawable
     *        (MenuTextures.titlePlate()), or null for a text-only plate
     */
    public CharacterScreen(Skin skin, Drawable background, Drawable divider,
        Drawable titlePlateBackground) {
        this(skin, background, divider, titlePlateBackground, null, null);
    }

    /**
     * Layout ctor with pin-button art (MenuTextures.pinUp()/pinDown(),
     * or null for an artless pin button).
     */
    public CharacterScreen(Skin skin, Drawable background, Drawable divider,
        Drawable titlePlateBackground, Drawable pinUpArt, Drawable pinDownArt) {
        this(skin, background, null, divider, titlePlateBackground, pinUpArt, pinDownArt);
    }

    /**
     * Layout ctor with the UiWindow frame: thinBorder is the inner
     * ring (MenuTextures.thinPanel()) around the client area.
     */
    public CharacterScreen(Skin skin, Drawable background, Drawable thinBorder, Drawable divider,
        Drawable titlePlateBackground, Drawable pinUpArt, Drawable pinDownArt) {
        super("character", new Group());
        this.skin = skin;
        this.background = background;
        this.boxBackground = thinBorder;
        this.divider = divider;
        this.pinUpArt = pinUpArt;
        this.pinDownArt = pinDownArt;
        UiWindow.Frame frame = UiWindow.frame(skin, background, thinBorder, titlePlateBackground);
        window = frame.window();
        body = frame.body();
        frame.bodyCell().expand().fill();
        titlePlate = new TitlePlate(skin, titlePlateBackground);
        // Pin button rides the caption row at the right
        // (windowpinnablebase.cpp @ f4bec41), mirroring MapScreen.
        // The caption row lives in the window table, outside the
        // body, so pane rebuilds (body.clearChildren) leave it be.
        pinButton = new Image(pinUpArt);
        pinButton.setSize(19f, 19f);
        pinButton.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                // Left button only toggles (windowpinnablebase.cpp:17-30 @ f4bec41).
                if (pinState.onPinButtonPressed(event.getButton() == 0)) {
                    refreshPinSkin();
                }
            }
        });
        UiWindow.captionCells(frame.caption(), frame.captionCell(), titlePlate, pinButton);
        ((Group) root()).addActor(window);
        attachResizeAndHover();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    // OpenMW mwgui/windowpinnablebase.cpp:17-36 @ f4bec41 (pin toggle).
    @Override
    public boolean isPinned() {
        return pinState.pinned();
    }

    /** App hook after every pin toggle (flush settings, drop retention when unpinned). */
    public void setPinToggleCallback(Runnable callback) {
        this.pinToggleCallback = callback;
    }

    /** App hook after every hidden toggle (flush settings). */
    public void setHiddenToggleCallback(Runnable callback) {
        this.hiddenToggleCallback = callback;
    }

    private void refreshPinSkin() {
        pinButton.setDrawable(pinState.pinned() ? pinDownArt : pinUpArt);
    }

    /**
     * Integrator seam for drop_ground precedence, mirroring
     * MapScreen: wire to {@code dragAndDrop::isOnDragAndDrop}.
     * While it reports an active item drag, border hover sets no
     * resize cursor and border drags propose no resize.
     */
    public void setItemDragActiveSupplier(BooleanSupplier itemDragActive) {
        this.itemDragActive = Objects.requireNonNull(itemDragActive, "itemDragActive");
    }

    private float stageW() {
        var stage = window.getStage();
        return stage != null ? stage.getWidth() : lastStageW;
    }

    private float stageH() {
        var stage = window.getStage();
        return stage != null ? stage.getHeight() : lastStageH;
    }

    // MW_Window border hover + drag (openmw_windows.skin.xml
    // @ f4bec41; engine WindowChrome.zoneAt/resizeListener).
    // Hover maps the zone through MwCursors.cursorForZone and
    // restores the arrow when leaving the zones; suppressed
    // entirely while an item drag is active (drop_ground wins).
    // Drag proposals are applied by applyResize.
    //
    // Like the map window, this window also carries bubble
    // gestures in setSettingsStore (move drag, maximize, hidden
    // toggle), and one border press must not start two gestures:
    // the resize listener and the guard are capture listeners, in
    // that order, so a border press records the resize grab and
    // then stops before the bubble phase. Interior presses pass
    // through untouched; border double-clicks no longer reach the
    // bubble-phase maximize/hidden gestures (8px strip only).
    private void attachResizeAndHover() {
        window.addCaptureListener(WindowChrome.resizeListener(window,
                () -> WINDOW_W, () -> WINDOW_H,
                this::stageW, this::stageH, this::applyResize));
        window.addCaptureListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (button != 0 || itemDragActive.getAsBoolean()) {
                    return false;
                }
                if (WindowChrome.zoneAt(x, y, window.getWidth(), window.getHeight())
                        == WindowChrome.Edge.NONE) {
                    return false;
                }
                event.stop();
                return true;
            }
        });
        window.addListener(new InputListener() {
            @Override
            public boolean mouseMoved(InputEvent event, float x, float y) {
                boolean dragging = itemDragActive.getAsBoolean();
                if (dragging) {
                    hoverCursor = null;
                    return false;
                }
                String name = hoverCursorAt(x, y, false);
                if (name != null) {
                    MwCursors.set(name);
                    hoverCursor = name;
                } else if (hoverCursor != null) {
                    MwCursors.set("arrow");
                    hoverCursor = null;
                }
                return false;
            }

            @Override
            public void exit(InputEvent event, float x, float y, int pointer,
                             com.badlogic.gdx.scenes.scene2d.Actor fromActor) {
                if (pointer == -1 && hoverCursor != null && !itemDragActive.getAsBoolean()) {
                    MwCursors.set("arrow");
                    hoverCursor = null;
                }
            }
        });
    }

    /**
     * Pure hover decision for a window-local point: the resize
     * pointer name for the border zone there, or null in the
     * interior and while an item drag is active (drop_ground
     * precedence). Uses the window's current size.
     */
    String hoverCursorAt(float localX, float localY, boolean dragActive) {
        return MwCursors.cursorForZone(
                WindowChrome.zoneAt(localX, localY, window.getWidth(), window.getHeight()),
                dragActive);
    }

    // Applies one engine resize proposal. The design size
    // (500x342, openmw_stats_window.layout:4 @ f4bec41) is the
    // floor and the stage the ceiling. The panes rebuild at the
    // proposed size first so the pane split derives from it
    // (statswindow.cpp:104-148 @ f4bec41, onWindowResize, via
    // UiScale.statsPanes in buildPane). The accepted rect
    // persists through the same WindowRectStore the move drag
    // uses, and the cached winSettings follow it, so the next
    // onResize loads the grown rect instead of snapping back.
    // Ignored while an item drag is active.
    void applyResize(WindowChrome.Edge zone, float x, float y, float w, float h) {
        if (itemDragActive.getAsBoolean()) {
            return;
        }
        float sw = stageW();
        float sh = stageH();
        if (sw <= 0f || sh <= 0f) {
            return;
        }
        float cw = clampUserSize(w, WINDOW_W, sw);
        float ch = clampUserSize(h, WINDOW_H, sh);
        userW = cw;
        userH = ch;
        if (paneMode && lastInput != null) {
            buildPaneAt(cw, ch);
            curW = cw;
            curH = ch;
        }
        window.setSize(cw, ch);
        window.setPosition(WindowChrome.clampX(x, cw, sw), WindowChrome.clampY(y, ch, sh));
        window.validate();
        persistResizeRect(sw, sh);
    }

    private void persistResizeRect(float sw, float sh) {
        if (rectStore == null) {
            return;
        }
        var fractions = WindowChrome.toFractions(
                window.getX(), window.getY(), window.getWidth(), window.getHeight(), sw, sh);
        rectStore.save("character", fractions);
        if (winSettings != null) {
            winSettings = new io.github.jvmmw.settings.WindowRectSettings.WindowSettings(
                    new io.github.jvmmw.settings.WindowRectSettings.WindowRect(
                            fractions.x(), fractions.y(), fractions.w(), fractions.h()),
                    winSettings.maximized(), false);
        }
    }

    private static float clampUserSize(float proposed, float floor, float stage) {
        float f = Math.min(Math.max(0f, floor), stage);
        return Math.min(stage, Math.max(proposed, f));
    }

    /** Fallback plain-lines sheet. Rebuilt on open only. */
    public void show(List<String> lines, Skin skin) {
        paneMode = false;
        Skin useSkin = skin != null ? skin : this.skin;
        body.clearChildren();
        Table rows = new Table(useSkin);
        if (lines != null) {
            for (String line : lines) {
                rows.add(new Label(line, useSkin)).align(Align.left).expandX().row();
            }
        }
        ScrollPane list = new ScrollPane(rows, useSkin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);
        Table content = new Table(useSkin);
        content.add(list).width(LIST_WIDTH).height(LIST_HEIGHT);
        body.add(content);
        titlePlate.setText("Character");
        window.pack();
        // pack() shrinks the frame back to the content, losing a
        // user-grown size until the next onResize re-applies it.
        // Pane mode has no such gap (show(SheetData) builds at
        // curW/curH), so re-apply here as onResize's fallback
        // branch does.
        applyFallbackUserSize(stageW(), stageH());
    }

    // Fallback-frame user size after a pack (see show(List, Skin)
    // and onResize): the grown size clamped [design size, stage],
    // unless the maximized tracked rect wins.
    private void applyFallbackUserSize(float sw, float sh) {
        if (sw <= 0f || sh <= 0f || (userW <= 0f && userH <= 0f)) {
            return;
        }
        if (winSettings != null && winSettings.isMaximized()) {
            return;
        }
        float uw = userW > 0f
            ? clampUserSize(userW, WINDOW_W, sw) : window.getWidth();
        float uh = userH > 0f
            ? clampUserSize(userH, WINDOW_H, sh) : window.getHeight();
        window.setSize(uw, uh);
    }

    /**
     * Pane sheet at the current window size (500x342 design px until
     * the first fraction onResize). Title plate text is the player
     * name, as the window caption in OpenMW (statswindow.cpp:163-166).
     */
    public void show(SheetData input, Skin skin) {
        Skin useSkin = skin != null ? skin : this.skin;
        SheetData data = input != null ? input : StatsSheetModel.toSheetData(null);
        paneMode = true;
        lastInput = data;
        lastSkin = useSkin;
        buildPaneAt(curW, curH);
        titlePlate.setText(data.playerName() == null ? "" : data.playerName());
    }

    private void buildPaneAt(float w, float h) {
        body.clearChildren();
        body.add(buildPane(lastInput, lastSkin, w, h)).expand().fill();
        window.setSize(w, h);
        window.invalidate();
    }

    /**
     * Root content: left column (vitals, level/race/class, attributes)
     * plus the right skills scroll box. The window panel frame insets
     * content by 8px, matching the layout's 8px box margins, so local
     * x=0 is layout x=8 and the right pane starts at local x=212
     * (layout x=220; layout:6,122).
     */
    private Table buildPane(SheetData input, Skin skin, float w, float h) {
        float inL = background == null ? 0f : background.getLeftWidth();
        float inR = background == null ? 0f : background.getRightWidth();
        float inT = background == null ? 0f : background.getTopHeight();
        float inB = background == null ? 0f : background.getBottomHeight();
        float contentW = Math.max(0f, w - inL - inR);
        float thinT = boxBackground == null ? 0f : boxBackground.getTopHeight();
        float thinB = boxBackground == null ? 0f : boxBackground.getBottomHeight();
        // Panel top border (inT), caption row, and the top bar's
        // bottom edge strip (inT again) all consume height.
        float contentH = Math.max(0f, h - inT - UiWindow.CAPTION_H - inT - inB - thinT - thinB);
        // statswindow.cpp:104-139 @ f4bec41 (onWindowResize pane split).
        float[] panes = UiScale.statsPanes(w);
        float leftW = panes[0];
        boolean rightVisible = panes[1] > 0f;
        float boxW = Math.max(60f, leftW - BOX_GAP);
        float innerW = Math.max(40f, boxW - 2f * BOX_PAD);
        float barW = Math.max(36f, innerW - VITAL_LABEL_W - 8f);
        float designContentH = Math.max(1f, WINDOW_H - inT - UiWindow.CAPTION_H - inT - inB - thinT - thinB);
        float k = contentH / designContentH;
        float vitalsH = Math.max(54f, 62f * k);
        float levelH = Math.max(54f, 62f * k);
        float attrsH = Math.max(50f, contentH - vitalsH - levelH - 2f * BOX_GAP);

        Table left = new Table(skin);
        left.add(buildVitalsBox(input, skin, innerW, barW)).width(boxW).height(vitalsH)
            .padBottom(BOX_GAP).align(Align.left).row();
        left.add(buildLevelBox(input, skin, innerW)).width(boxW).height(levelH)
            .padBottom(BOX_GAP).align(Align.left).row();
        float attrRowH = Math.max(13f, Math.min(ROW_H, (attrsH - 14f) / 8f));
        left.add(buildAttributesBox(input, skin, innerW, attrRowH)).width(boxW).height(attrsH)
            .align(Align.left).row();
        // OpenMW openmw_stats_window.layout:11,72,115 @ f4bec41 (heights 62/62/152)

        float rightW = rightVisible ? Math.max(80f, contentW - leftW) : 0f;
        float skillsBoxW = Math.max(60f, rightW - BOX_GAP);
        float skillPaneW = Math.max(40f, skillsBoxW - 16f);
        float skillPaneH = Math.max(40f, contentH - 16f);
        float spanW = Math.max(48f, skillPaneW - 34f);
        Table skillsBox = boxTable(skin, BOX_PAD, BOX_PAD, BOX_PAD, BOX_PAD);
        ScrollPane skillPane = new ScrollPane(buildSkillContent(input, skin, spanW), skin);
        skillPane.setFadeScrollBars(false);
        skillPane.setScrollingDisabled(true, false);
        hoverScrollFocus(skillPane);
        // OpenMW openmw_stats_window.layout:125-126 @ f4bec41 (248x292 box, 240x284 view)
        skillsBox.add(skillPane).width(skillPaneW).height(skillPaneH);
        Table right = new Table(skin);
        right.add(skillsBox).width(skillsBoxW).height(contentH).padLeft(BOX_GAP).align(Align.left);
        right.setVisible(rightVisible);

        Table content = new Table(skin);
        content.add(left).width(boxW).align(Align.topLeft);
        content.add(right).width(rightW).align(Align.topLeft);
        return content;
    }

    /**
     * Vitals box (layout:11): three 18px rows at rel y 4/22/40, each a
     * 70px label plus a 130x18 bar with centered cur/max text
     * (layout:13-68). Values follow statswindow.cpp:150-193: int
     * truncation, health/magicka current clamped at 0, fatigue raw.
     */
    private Table buildVitalsBox(SheetData input, Skin skin, float innerW, float barW) {
        Table box = boxTable(skin, BOX_PAD, BOX_PAD, BOX_PAD, BOX_PAD);
        // OpenMW openmw_stats_window.layout:20,38,58 @ f4bec41 (sHealth/sMagic/sFatigue)
        box.add(vitalRow(skin, "Health", Math.max(0, (int) input.health()), (int) input.maxHealth(),
            HEALTH_R, HEALTH_G, HEALTH_B, barW)).width(innerW).height(ROW_H).row();
        box.add(vitalRow(skin, "Magicka", Math.max(0, (int) input.magicka()), (int) input.maxMagicka(),
            MAGICKA_R, MAGICKA_G, MAGICKA_B, barW)).width(innerW).height(ROW_H).row();
        box.add(vitalRow(skin, "Fatigue", (int) input.fatigue(), (int) input.maxFatigue(),
            FATIGUE_R, FATIGUE_G, FATIGUE_B, barW)).width(innerW).height(ROW_H).row();
        return box;
    }

    private Table vitalRow(Skin skin, String name, int current, int max,
        float red, float green, float blue, float barW) {
        Table row = new Table(skin);
        row.add(new Label(name, skin)).width(VITAL_LABEL_W).height(ROW_H).align(Align.left);
        row.add(new VitalBar(skin, red, green, blue,
            DynamicStatBar.barText(current, max), DynamicStatBar.fraction(current, max), whiteRegion()))
            .width(barW).height(ROW_H).padLeft(4f);
        return row;
    }

    /**
     * Level/race/class box (layout:72): rows at rel y 4/24/42, label
     * left, value right-aligned (layout:73-112). Widget names map to
     * statswindow.cpp:219-232 (RaceText/ClassText/LevelText). The
     * Level value is the absolute level when set, else the
     * progress/total fallback carried on the snapshot.
     */
    private Table buildLevelBox(SheetData input, Skin skin, float innerW) {
        Table box = boxTable(skin, BOX_PAD, BOX_PAD, BOX_PAD, 2f);
        String levelText = input.level() > 0 ? String.valueOf(input.level())
            : input.levelProgress() + "/" + input.levelUpTotal();
        box.add(infoRow(skin, "Level", levelText))
            .width(innerW).height(ROW_H).row();
        box.add(infoRow(skin, "Race", input.raceName() == null ? "" : input.raceName()))
            .width(innerW).height(ROW_H).padTop(2f).row();
        box.add(infoRow(skin, "Class", input.className() == null ? "" : input.className()))
            .width(innerW).height(ROW_H).row();
        return box;
    }

    private Table infoRow(Skin skin, String label, String value) {
        Table row = new Table(skin);
        row.add(new Label(label, skin)).align(Align.left);
        row.add(new Label(value, skin)).align(Align.right).expandX();
        return row;
    }

    /**
     * Attributes box (layout:115-118): one 204x18 row per attribute,
     * name left in 160px, value right-aligned, stacked from the top
     * (statswindow.cpp:50-69). Caption truncates like the C++ cast
     * (statswindow.cpp:174). Bonus/malus state colours need skin
     * state colours this screen is not given, so rows stay plain.
     */
    private Table buildAttributesBox(SheetData input, Skin skin, float innerW, float rowH) {
        Table box = boxTable(skin, BOX_PAD, BOX_PAD, BOX_PAD, BOX_PAD);
        List<String> names = input.attributeNames();
        List<Integer> modified = input.attributeModified();
        List<Integer> bases = input.attributeBases();
        int count = Math.min(names.size(), modified.size());
        for (int i = 0; i < count; i++) {
            String name = names.get(i) == null ? "" : names.get(i);
            int base = i < bases.size() ? bases.get(i) : modified.get(i);
            StatRow row = new StatRow(skin);
            row.setRowId(name, name);
            row.setValue(modified.get(i), base);
            box.add(row).width(innerW).height(rowH).row();
        }
        return box;
    }

    /**
     * Right-pane scroll content in updateSkillArea order
     * (statswindow.cpp:541-715): Major/Minor/Misc skill groups,
     * faction names, birth sign, reputation, bounty. Sections are
     * separated by MW_HLine rows once any row exists
     * (statswindow.cpp:411-421,494-497,602-604,674-676,686-688).
     * Faction rank detail and skill progress live in OpenMW
     * tooltips (statswindow.cpp:612-668,282-296) and are deferred.
     */
    private Table buildSkillContent(SheetData input, Skin skin, float spanW) {
        Table content = new Table(skin);
        boolean hasRows = false;
        for (SheetData.SkillGroup group : input.skillGroups()) {
            hasRows = addSkillGroup(content, skin, group, hasRows, spanW);
        }
        hasRows = addFactionSection(content, skin, input, hasRows, spanW);
        hasRows = addSignSection(content, skin, input, hasRows, spanW);
        if (hasRows) {
            addSeparator(content, spanW);
        }
        content.add(valueRow(skin, "Reputation", input.reputation()))
            .padLeft(SKILL_X).width(spanW).row();
        content.add(valueRow(skin, "Bounty", input.bounty()))
            .padLeft(SKILL_X).width(spanW).row();
        return content;
    }

    // statswindow.cpp:490-539 @ f4bec41 (addSkills): heading stands
    // when the group exists (the builder omits empty id lists);
    // unknown skills skip.
    private boolean addSkillGroup(Table content, Skin skin, SheetData.SkillGroup group,
        boolean hasRows, float spanW) {
        if (hasRows) {
            addSeparator(content, spanW);
        }
        content.add(new Label(group.title() == null ? "" : group.title(), skin))
            .width(spanW).align(Align.left).row();
        for (SheetData.SkillRow skill : group.rows()) {
            if (skill == null || !skill.known()) {
                continue;
            }
            StatRow row = new StatRow(skin);
            row.setRowId(skill.id(), skill.name() == null ? "" : skill.name());
            row.setValue((int) skill.modified(), (int) skill.base());
            content.add(row).padLeft(SKILL_X).width(spanW).row();
        }
        return true;
    }

    // statswindow.cpp:587-670 @ f4bec41: section omitted when no
    // faction is visible; hidden factions skip (:597-598). Inline
    // rows are faction names only (:612); detail is tooltip text.
    private boolean addFactionSection(Table content, Skin skin, SheetData input,
        boolean hasRows, float spanW) {
        List<SheetData.FactionRow> visible = new ArrayList<>();
        for (SheetData.FactionRow faction : input.factions()) {
            if (faction != null && !faction.hidden()) {
                visible.add(faction);
            }
        }
        if (visible.isEmpty()) {
            return hasRows;
        }
        if (hasRows) {
            addSeparator(content, spanW);
        }
        content.add(new Label(StatsSheetModel.TITLE_FACTION, skin))
            .width(spanW).align(Align.left).row();
        for (SheetData.FactionRow faction : visible) {
            content.add(new Label(faction.name() == null ? "" : faction.name(), skin))
                .padLeft(SKILL_X).align(Align.left).row();
        }
        return true;
    }

    // statswindow.cpp:672-684 @ f4bec41: omitted when no birth sign.
    private boolean addSignSection(Table content, Skin skin, SheetData input,
        boolean hasRows, float spanW) {
        if (input.birthSignName() == null || input.birthSignName().isEmpty()) {
            return hasRows;
        }
        if (hasRows) {
            addSeparator(content, spanW);
        }
        content.add(new Label(StatsSheetModel.TITLE_SIGN, skin))
            .width(spanW).align(Align.left).row();
        content.add(new Label(input.birthSignName(), skin)).padLeft(SKILL_X).align(Align.left).row();
        return true;
    }

    private StatRow valueRow(Skin skin, String name, int value) {
        StatRow row = new StatRow(skin);
        row.setRowId(name, name);
        row.setValue(value, value);
        return row;
    }

    // MW_HLine separator: x10, span wide, 18 tall (statswindow.cpp:413-415).
    private void addSeparator(Table content, float spanW) {
        if (divider == null) {
            return;
        }
        content.add(new Divider(divider)).padLeft(SKILL_X).width(Math.max(20f, spanW - 4f))
            .padTop(8f).padBottom(8f).row();
    }

    /**
     * Inner MW_Box table with the thin ring background; cell
     * padding compensates the ring's inset so children land at
     * the layout's 4px offsets inside the border.
     */
    private Table boxTable(Skin skin, float padLeft, float padTop, float padRight, float padBottom) {
        Table box = new Table(skin);
        // MW_Box section borders (openmw_stats_window.layout:12,72,115,125
        // @ f4bec41): the thin ring backgrounds each section box. The
        // ring's own insets come out of the pads so children keep the
        // layout's 4px box margin.
        if (boxBackground != null) {
            box.setBackground(boxBackground);
            padLeft = Math.max(0f, padLeft - boxBackground.getLeftWidth());
            padRight = Math.max(0f, padRight - boxBackground.getRightWidth());
            padTop = Math.max(0f, padTop - boxBackground.getTopHeight());
            padBottom = Math.max(0f, padBottom - boxBackground.getBottomHeight());
        }
        box.padLeft(padLeft);
        box.padTop(padTop);
        box.padRight(padRight);
        box.padBottom(padBottom);
        return box;
    }

    private TextureRegion whiteRegion() {
        if (whiteRegion == null) {
            Pixmap px = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
            px.setColor(1f, 1f, 1f, 1f);
            px.fill();
            whiteTexture = new Texture(px);
            px.dispose();
            whiteRegion = new TextureRegion(whiteTexture);
        }
        return whiteRegion;
    }

    // Tracked-window rects from [Windows] settings (windowmanagerimp.cpp:1924-1940 @ f4bec41); null = shipped defaults.
    private io.github.jvmmw.settings.WindowRectSettings.WindowSettings winSettings;

    /** Load this window's rects once; never reloaded on resize. */
    public void setSettingsStore(io.github.jvmmw.settings.SettingsStore store) {
        winSettings = io.github.jvmmw.settings.WindowRectSettings.load(store, io.github.jvmmw.settings.WindowRectSettings.Window.STATS);
        // Batch-next22 slice 3: shift+double-click toggles maximize
        // (windowbase.cpp:65-69 @ f4bec41; statswindow.cpp:724-736
        // @ f4bec41), attached before the toggle and drag listeners
        // so tap 2 never starts a drag.
        window.addListener(WindowMaximizeGesture.maximizeListener(
            new WindowMaximizeGesture(() -> System.nanoTime(),
                () -> com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                    || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT)),
            () -> {
                winSettings = io.github.jvmmw.settings.WindowRectSettings.toggleMaximized(store,
                    io.github.jvmmw.settings.WindowRectSettings.Window.STATS, winSettings);
                if (window.getStage() != null) {
                    onResize(window.getStage().getWidth(), window.getStage().getHeight());
                }
            }));
        // Batch-next21 slice 3: plain double-click toggles [Windows]
        // hidden (windowmanagerimp.cpp:1709-1719 @ f4bec41) before the
        // drag listener so tap 2 never starts a drag. Batch-next22
        // slice 2: boot seeding from cfg below mirrors
        // updatePinnedWindows (windowmanagerimp.cpp:2214-2241 @ f4bec41;
        // assignment equals the hidden XOR mShown given the default-false
        // field). The writer stays unconditional (no !pinned gate) so a
        // seeded pinned-hidden pane recovers in-session.
        window.addListener(WindowMaximizeGesture.toggleListener(
            new WindowMaximizeGesture(() -> System.nanoTime(),
                () -> com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                    || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT)),
            () -> {
                setHidden(!isHidden());
                io.github.jvmmw.settings.WindowRectSettings.saveHidden(store,
                    io.github.jvmmw.settings.WindowRectSettings.Window.STATS, isHidden());
                if (hiddenToggleCallback != null) {
                    hiddenToggleCallback.run();
                }
            }));
        // Non-button areas drag the window; release persists the regular rect (windowmanagerimp.cpp:1962-1986 @ f4bec41).
        rectStore = new WindowRectStore(store, io.github.jvmmw.settings.WindowRectSettings.Window.STATS);
        window.addListener(WindowChrome.dragListener(window,
            rectStore, "character",
            () -> window.getStage() == null ? 0f : window.getStage().getWidth(),
            () -> window.getStage() == null ? 0f : window.getStage().getHeight()));
        // Pin state from [Windows] (windowmanagerimp.cpp:2226-2240 @ f4bec41):
        // listener first so a restored true also refreshes the skin.
        pinState.setListener(() -> {
            io.github.jvmmw.settings.WindowRectSettings.savePin(store,
                io.github.jvmmw.settings.WindowRectSettings.Window.STATS, pinState.pinned());
            refreshPinSkin();
            if (pinToggleCallback != null) {
                pinToggleCallback.run();
            }
        });
        pinState.setPinned(io.github.jvmmw.settings.WindowRectSettings.loadPin(store,
            io.github.jvmmw.settings.WindowRectSettings.Window.STATS));
        setHidden(io.github.jvmmw.settings.WindowRectSettings.loadHidden(store, io.github.jvmmw.settings.WindowRectSettings.Window.STATS));
    }

    private io.github.jvmmw.settings.WindowRectSettings.WindowRect windowRect() {
        return winSettings != null
            ? io.github.jvmmw.settings.WindowRectSettings.activeRect(winSettings)
            : io.github.jvmmw.settings.WindowRectSettings.activeRect(
                io.github.jvmmw.settings.WindowRectSettings.load(null, io.github.jvmmw.settings.WindowRectSettings.Window.STATS));
    }

    /**
     * Tracked-window placement (statswindow.cpp via trackWindow
     * @ f4bec41): the regular fraction rect (.015,.015,.4275,.45 of
     * the view, settings-default.cfg:698-705) anchors the
     * position only. The outer size packs to the pane content
     * floored at the design size (box heights and row heights
     * are the layout's at that size), and panes are rebuilt at
     * the packed size (onWindowResize pane split) so smaller
     * stages adapt instead of crushing rows onto each other.
     * Stage size arrives in design units (gui-scaled viewport).
     * The plain-lines fallback keeps its packed size at the
     * top-left.
     */
    public void onResize(float stageWidth, float stageHeight) {
        lastStageW = stageWidth;
        lastStageH = stageHeight;
        if (paneMode) {
            var trackedRect = windowRect();
        float[] rect = UiScale.fractionRect(new io.github.sosgames.engine.core.WindowRect(trackedRect.x(), trackedRect.y(), trackedRect.w(), trackedRect.h()), stageWidth, stageHeight);
            // Border-resize adoption: a user-grown size (applyResize)
            // overrides the design size so the panes rebuild at it
            // (statswindow.cpp:104-148 @ f4bec41); a maximized
            // tracked rect still wins (mirrors MapScreen.onResize).
            boolean maximized = winSettings != null && winSettings.isMaximized();
            float targetW = WINDOW_W;
            float targetH = WINDOW_H;
            if (!maximized && (userW > 0f || userH > 0f)) {
                if (userW > 0f) {
                    targetW = clampUserSize(userW, WINDOW_W, stageWidth);
                }
                if (userH > 0f) {
                    targetH = clampUserSize(userH, WINDOW_H, stageHeight);
                }
            }
            buildPaneAt(targetW, targetH);
            UiWindow.packFit(window, stageWidth, stageHeight, WINDOW_W, WINDOW_H);
            curW = window.getWidth();
            curH = window.getHeight();
            float packedW = curW;
            float packedH = curH;
            if (!maximized && (userW > 0f || userH > 0f)) {
                // packFit packs to the pane pref, which can fall
                // short of the user size; restore it (the
                // InventoryWindow applyUserSize pattern).
                if (userW > 0f) {
                    curW = clampUserSize(userW, WINDOW_W, stageWidth);
                }
                if (userH > 0f) {
                    curH = clampUserSize(userH, WINDOW_H, stageHeight);
                }
            }
            if (curW != targetW || curH != targetH) {
                buildPaneAt(curW, curH);
            } else if (curW != packedW || curH != packedH) {
                // Panes already built at the target size; only the
                // frame fell short of it in packFit.
                window.setSize(curW, curH);
            }
            window.setPosition(
                Math.max(0f, Math.min(rect[0], stageWidth - curW)),
                Math.max(0f, Math.min(rect[1] + rect[3] - curH, stageHeight - curH)));
        } else {
            UiWindow.packFit(window, stageWidth, stageHeight);
            applyFallbackUserSize(stageWidth, stageHeight);
            // Inset 12px at top so the caption plate stays on screen.
            window.setPosition(0f, stageHeight - window.getHeight() - 12f);
        }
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

    /**
     * One compact vital bar: dark track, coloured fill, centered
     * cur/max caption (layout ProgressBar + ProgressText,
     * openmw_stats_window.layout:22-27 @ f4bec41). DynamicStatBar's
     * title-row-plus-bar layout cannot fit these 18px rows or
     * center its text, so the row is drawn here from its fraction
     * and caption helpers instead.
     */
    private final class VitalBar extends Group {
        private final Bar bar = new Bar();
        private final Label caption;

        VitalBar(Skin skin, float red, float green, float blue, String text, float fraction,
            TextureRegion white) {
            bar.red = red;
            bar.green = green;
            bar.blue = blue;
            bar.fraction = Math.max(0f, Math.min(1f, fraction));
            bar.white = white;
            bar.setTouchable(Touchable.disabled);
            caption = new Label(text, skin);
            caption.setAlignment(Align.center);
            caption.setTouchable(Touchable.disabled);
            setTouchable(Touchable.disabled);
            addActor(bar);
            addActor(caption);
        }

        @Override
        protected void sizeChanged() {
            bar.setBounds(0f, 0f, getWidth(), getHeight());
            caption.setBounds(0f, 0f, getWidth(), getHeight());
        }

        private final class Bar extends Actor {
            private TextureRegion white;
            private float fraction;
            private float red = 1f;
            private float green = 1f;
            private float blue = 1f;

            @Override
            public void draw(Batch batch, float parentAlpha) {
                if (white == null) {
                    return;
                }
                float x = getX();
                float y = getY();
                float w = getWidth();
                float h = getHeight();
                float oldR = batch.getColor().r;
                float oldG = batch.getColor().g;
                float oldB = batch.getColor().b;
                float oldA = batch.getColor().a;
                batch.setColor(0.14f, 0.14f, 0.2f, parentAlpha);
                batch.draw(white, x, y, w, h);
                batch.setColor(red, green, blue, parentAlpha);
                batch.draw(white, x, y, w * fraction, h);
                batch.setColor(oldR, oldG, oldB, oldA);
            }
        }
    }
}


