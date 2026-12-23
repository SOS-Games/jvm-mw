package io.github.jvmmw.ui;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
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
import java.util.Map;

/**
 * Character sheet, rebuilt at the literal OpenMW layout geometry
 * (root 500x342 design px). {@link #show(StatsSheetModel.Input, Skin)}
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
    private StatsSheetModel.Input lastInput;
    private Skin lastSkin;
    private boolean paneMode;
    private float curW = WINDOW_W;
    private float curH = WINDOW_H;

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
     * Layout ctor with the MwWindow frame: thinBorder is the inner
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
        MwWindow.Frame frame = MwWindow.frame(skin, background, thinBorder, titlePlateBackground);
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
        MwWindow.captionCells(frame.caption(), frame.captionCell(), titlePlate, pinButton);
        ((Group) root()).addActor(window);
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
    }

    /**
     * Pane sheet at the current window size (500x342 design px until
     * the first fraction onResize). Title plate text is the player
     * name, as the window caption in OpenMW (statswindow.cpp:163-166).
     */
    public void show(StatsSheetModel.Input input, Skin skin) {
        Skin useSkin = skin != null ? skin : this.skin;
        StatsSheetModel.Input data = input != null ? input : new StatsSheetModel.Input();
        paneMode = true;
        lastInput = data;
        lastSkin = useSkin;
        buildPaneAt(curW, curH);
        titlePlate.setText(data.playerName == null ? "" : data.playerName);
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
    private Table buildPane(StatsSheetModel.Input input, Skin skin, float w, float h) {
        float inL = background == null ? 0f : background.getLeftWidth();
        float inR = background == null ? 0f : background.getRightWidth();
        float inT = background == null ? 0f : background.getTopHeight();
        float inB = background == null ? 0f : background.getBottomHeight();
        float contentW = Math.max(0f, w - inL - inR);
        float thinT = boxBackground == null ? 0f : boxBackground.getTopHeight();
        float thinB = boxBackground == null ? 0f : boxBackground.getBottomHeight();
        float contentH = Math.max(0f, h - inT - MwWindow.CAPTION_H - inB - thinT - thinB);
        // statswindow.cpp:104-139 @ f4bec41 (onWindowResize pane split).
        float[] panes = UiScale.statsPanes(w);
        float leftW = panes[0];
        boolean rightVisible = panes[1] > 0f;
        float boxW = Math.max(60f, leftW - BOX_GAP);
        float innerW = Math.max(40f, boxW - 2f * BOX_PAD);
        float barW = Math.max(36f, innerW - VITAL_LABEL_W - 8f);
        float designContentH = Math.max(1f, WINDOW_H - inT - MwWindow.CAPTION_H - inB - thinT - thinB);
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
    private Table buildVitalsBox(StatsSheetModel.Input input, Skin skin, float innerW, float barW) {
        Table box = boxTable(skin, BOX_PAD, BOX_PAD, BOX_PAD, BOX_PAD);
        // OpenMW openmw_stats_window.layout:20,38,58 @ f4bec41 (sHealth/sMagic/sFatigue)
        box.add(vitalRow(skin, "Health", Math.max(0, (int) input.health), (int) input.maxHealth,
            HEALTH_R, HEALTH_G, HEALTH_B, barW)).width(innerW).height(ROW_H).row();
        box.add(vitalRow(skin, "Magicka", Math.max(0, (int) input.magicka), (int) input.maxMagicka,
            MAGICKA_R, MAGICKA_G, MAGICKA_B, barW)).width(innerW).height(ROW_H).row();
        box.add(vitalRow(skin, "Fatigue", (int) input.fatigue, (int) input.maxFatigue,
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
     * progress/total fallback (StatsSheetModel.levelProgressLine).
     */
    private Table buildLevelBox(StatsSheetModel.Input input, Skin skin, float innerW) {
        Table box = boxTable(skin, BOX_PAD, BOX_PAD, BOX_PAD, 2f);
        String levelText = input.level > 0 ? String.valueOf(input.level)
            : StatsSheetModel.levelProgressLine(input.levelProgress);
        box.add(infoRow(skin, "Level", levelText))
            .width(innerW).height(ROW_H).row();
        box.add(infoRow(skin, "Race", input.raceName == null ? "" : input.raceName))
            .width(innerW).height(ROW_H).padTop(2f).row();
        box.add(infoRow(skin, "Class", input.className == null ? "" : input.className))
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
    private Table buildAttributesBox(StatsSheetModel.Input input, Skin skin, float innerW, float rowH) {
        Table box = boxTable(skin, BOX_PAD, BOX_PAD, BOX_PAD, BOX_PAD);
        String[] names = input.attributeNames;
        int[] modified = input.attributeModified;
        int[] bases = input.attributeBases;
        int count = 0;
        if (names != null && modified != null) {
            count = Math.min(names.length, modified.length);
        }
        for (int i = 0; i < count; i++) {
            String name = names[i] == null ? "" : names[i];
            int base = bases != null && i < bases.length ? bases[i] : modified[i];
            StatRow row = new StatRow(skin);
            row.setAttributeId(name, name);
            row.setAttributeValue(modified[i], base);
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
    private Table buildSkillContent(StatsSheetModel.Input input, Skin skin, float spanW) {
        Table content = new Table(skin);
        boolean hasRows = addSkillGroup(content, skin, input, input.majorSkillIds,
            StatsSheetModel.TITLE_MAJOR, false, spanW);
        hasRows = addSkillGroup(content, skin, input, input.minorSkillIds,
            StatsSheetModel.TITLE_MINOR, hasRows, spanW);
        hasRows = addSkillGroup(content, skin, input, input.miscSkillIds,
            StatsSheetModel.TITLE_MISC, hasRows, spanW);
        hasRows = addFactionSection(content, skin, input, hasRows, spanW);
        hasRows = addSignSection(content, skin, input, hasRows, spanW);
        if (hasRows) {
            addSeparator(content, spanW);
        }
        content.add(valueRow(skin, "Reputation", input.reputation))
            .padLeft(SKILL_X).width(spanW).row();
        content.add(valueRow(skin, "Bounty", input.bounty))
            .padLeft(SKILL_X).width(spanW).row();
        return content;
    }

    // statswindow.cpp:490-539 @ f4bec41 (addSkills): heading stands
    // when the id list is non-empty; unknown/unvalued skills skip.
    private boolean addSkillGroup(Table content, Skin skin, StatsSheetModel.Input input,
        List<String> skillIds, String title, boolean hasRows, float spanW) {
        if (skillIds == null || skillIds.isEmpty()) {
            return hasRows;
        }
        if (hasRows) {
            addSeparator(content, spanW);
        }
        content.add(new Label(title, skin)).width(spanW).align(Align.left).row();
        for (String skillId : skillIds) {
            StatsSheetModel.SkillRow skill = findSkill(input, skillId);
            if (skill == null || !skill.known()) {
                continue;
            }
            StatRow row = new StatRow(skin);
            row.setSkillId(skillId, skill.name() == null ? "" : skill.name());
            row.setSkillValue((int) skill.modified(), (int) skill.base());
            content.add(row).padLeft(SKILL_X).width(spanW).row();
        }
        return true;
    }

    // statswindow.cpp:587-670 @ f4bec41: section omitted when no
    // faction is visible; hidden factions skip (:597-598). Inline
    // rows are faction names only (:612); detail is tooltip text.
    private boolean addFactionSection(Table content, Skin skin, StatsSheetModel.Input input,
        boolean hasRows, float spanW) {
        List<StatsSheetModel.FactionRow> visible = new ArrayList<>();
        if (input.factions != null) {
            for (StatsSheetModel.FactionRow faction : input.factions) {
                if (faction != null && !faction.hidden()) {
                    visible.add(faction);
                }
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
        for (StatsSheetModel.FactionRow faction : visible) {
            content.add(new Label(faction.name() == null ? "" : faction.name(), skin))
                .padLeft(SKILL_X).align(Align.left).row();
        }
        return true;
    }

    // statswindow.cpp:672-684 @ f4bec41: omitted when no birth sign.
    private boolean addSignSection(Table content, Skin skin, StatsSheetModel.Input input,
        boolean hasRows, float spanW) {
        if (input.birthSignName == null || input.birthSignName.isEmpty()) {
            return hasRows;
        }
        if (hasRows) {
            addSeparator(content, spanW);
        }
        content.add(new Label(StatsSheetModel.TITLE_SIGN, skin))
            .width(spanW).align(Align.left).row();
        content.add(new Label(input.birthSignName, skin)).padLeft(SKILL_X).align(Align.left).row();
        return true;
    }

    private StatRow valueRow(Skin skin, String name, int value) {
        StatRow row = new StatRow(skin);
        row.setSkillId(name, name);
        row.setSkillValue(value, value);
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

    private static StatsSheetModel.SkillRow findSkill(StatsSheetModel.Input input, String skillId) {
        if (skillId == null || input.skillValues == null) {
            return null;
        }
        StatsSheetModel.SkillRow direct = input.skillValues.get(skillId);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, StatsSheetModel.SkillRow> entry : input.skillValues.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(skillId)) {
                return entry.getValue();
            }
        }
        return null;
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
        window.addListener(WindowChrome.dragListener(window,
            io.github.jvmmw.settings.WindowRectSettings.Window.STATS, store, () -> winSettings,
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
        if (paneMode) {
            float[] rect = UiScale.fractionRect(windowRect(), stageWidth, stageHeight);
            buildPaneAt(WINDOW_W, WINDOW_H);
            MwWindow.packFit(window, stageWidth, stageHeight, WINDOW_W, WINDOW_H);
            curW = window.getWidth();
            curH = window.getHeight();
            if (curW != WINDOW_W || curH != WINDOW_H) {
                buildPaneAt(curW, curH);
            }
            window.setPosition(
                Math.max(0f, Math.min(rect[0], stageWidth - curW)),
                Math.max(0f, Math.min(rect[1] + rect[3] - curH, stageHeight - curH)));
        } else {
            MwWindow.packFit(window, stageWidth, stageHeight);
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


