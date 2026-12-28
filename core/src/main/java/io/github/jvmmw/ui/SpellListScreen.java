package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.sosgames.engine.ui.WindowMaximizeGesture;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.TitlePlate;

import io.github.sosgames.engine.ui.Divider;

import io.github.sosgames.engine.ui.UiScale;

import io.github.sosgames.engine.ui.PinState;

import io.github.jvmmw.actor.EffectInstance;
import io.github.jvmmw.actor.SpellListModel;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.resource.TestData;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Magic window (OpenMW SpellWindow + SpellView), built at the exact
 * geometry of openmw_spell_window.layout @ f4bec41: root 300x600
 * (layout:4), EffectsBox 8 8 268x23 (layout:8-10), SpellView
 * 8 38 268x490 (layout:13), and the bottom FilterEdit + Delete row
 * at y535 h23 (layout:16-28). The 7px gaps above SpellView and the
 * bottom row are the layout's own spacing (38-(8+23), 535-(38+490)).
 * The panel background's 8px padding puts the first row exactly on
 * the layout's 8px edge. Group headings and the right-aligned
 * cost column follow spellview.cpp:98-103,120-136,238-268
 * @ f4bec41; rows come from SpellListModel (spellmodel.cpp
 * @ f4bec41). Delete requests go to the listener, which owns the
 * inherent-spell guard and confirmation prompt
 * (spellwindow.cpp:153-187,210-219 @ f4bec41). The active-effects
 * strip keeps its existing hosting and refresh wiring, seated in
 * the layout's EffectsBox slot (spellwindow.cpp:49,110 @ f4bec41).
 *
 * <p>School filter row: OpenMW has no school buttons anywhere in
 * this window — spellmodel.cpp:80-90,130-133 @ f4bec41 filters by
 * name-or-effect substring only. Per assignment, the six school
 * buttons at the top-left of the SpellView area instead set the
 * filter edit to the school's skill name (toggle), so the existing
 * SpellListModel.matchesFilter name/effect test applies. That is a
 * heuristic approximation of a true school filter (by
 * EsmMagicEffect.school), not OpenMW behavior.
 */
public final class SpellListScreen extends UiScreen {
    public interface Listener {
        /** A spell or power row was clicked (already selected by the integrator). */
        void onSpellSelected(String spellId);

        /** An enchanted-item row was clicked. */
        void onEnchantedItemSelected(String itemId);

        /** Delete requested for this spell (button or Shift-click). */
        void onSpellDeleteRequested(String spellId);

        /** Close was requested: pop this screen. Kept for the Esc/stack path; there is no Close button actor (no such widget in openmw_spell_window.layout @ f4bec41). */
        void onCloseRequest();
    }

    /** Snapshot source for the row model; the integrator reads live state. */
    public interface SpellListProvider {
        List<SpellListModel.SpellInput> spells();

        List<SpellListModel.ItemInput> items();

        EsmMagicEffect[] byIndex();

        String[] skillNames();

        String[] attributeNames();

        String selectedSpellId();

        String selectedItemId();

        /** Live player effects for the strip (spellwindow.cpp:115 @ f4bec41). */
        List<EffectInstance> activeEffects();

        /** Display name for an effect source id, or null for the effect name. */
        String sourceDisplayName(String sourceId);

        /** Whether tooltips carry the duration suffix (mShowEffectDuration). */
        boolean showEffectDuration();
    }

    private static final float REFRESH_SECONDS = 0.5f;

    // OpenMW openmw_spell_window.layout:4 @ f4bec41 (root Window 0 0 300 600).
    private static final float WIN_W = 300f;
    private static final float WIN_H = 600f;
    // openmw_spell_window.layout:8-10 (EffectsBox outer 8 8 268 23),
    // :13 (SpellView 8 38 268 490), :16-28 (bottom row y535 h23).
    // The 268x490 design extents now survive only as the pack
    // floors (WIN_W/WIN_H) above; cells fill and expand.
    private static final float EFFECTS_H = 23f;
    private static final float BOTTOM_H = 23f;
    private static final float GAP = 7f;
    // School row inset at the top of the SpellView area; 24 matches
    // the group-heading height in spellview.cpp:249 @ f4bec41.
    private static final float SCHOOL_ROW_H = 24f;
    private static final float SCHOOL_BUTTON = 24f;

    // Icon texture cache (null value = tried and unavailable).
    private static final Map<String, TextureRegion> SCHOOL_ICONS = new HashMap<>();

    private final Skin skin;
    private final Drawable divider;
    private final float inL;
    private final float inR;
    private final float inT;
    private final float inB;
    private Cell effectsCell;
    private Cell spellAreaCell;
    private Cell schoolRowCell;
    private Cell listCell;
    private Cell bottomCell;
    private final Table window;
    private final Table rows;
    private final TextField filterEdit;
    private final TextButton deleteButton;
    private final ActiveEffectsStrip effectsStrip;
    private final TitlePlate titlePlate;
    // WindowPinnableBase pin (windowpinnablebase.cpp @ f4bec41), mirroring MapScreen.
    private final PinState pinState = new PinState();
    private final Image pinButton;
    private final Drawable pinUpArt;
    private final Drawable pinDownArt;
    private Runnable pinToggleCallback;
    private Runnable hiddenToggleCallback;
    // Border-resize adoption (WindowChrome.resizeListener), mirroring
    // MapScreen: hover maps zones via MwCursors.cursorForZone,
    // drag proposals apply through applyResize. Suppressed while an
    // item drag is active (drop_ground precedence, DragAndDrop.java:109):
    // the integrator wires the supplier to DragAndDrop.isOnDragAndDrop;
    // unwired, hover and resize behave as if no item drag is active.
    private BooleanSupplier itemDragActive = () -> false;
    // User-resized window size (0 = packed size). onResize
    // re-applies it after packFit, clamped [design size, stage],
    // unless the maximized rect wins.
    private float userW;
    private float userH;
    // Last resize pointer name applied by hover, or null.
    private String hoverCursor;
    // Retained so border resizes persist through the same store the
    // move drag uses (bound in setSettingsStore).
    private WindowRectStore rectStore;

    private Listener listener;
    private SpellListProvider provider;
    private SpellListModel model;
    private float refreshAccumulator;
    private float stageWidth;
    private float stageHeight;

    /** Legacy constructor kept for existing call sites; no title-plate art. */
    public SpellListScreen(Skin skin, Drawable background, Drawable divider) {
        this(skin, background, divider, null, null, null);
    }

    /**
     * @param titlePlateBackground caption plate drawable
     *                             (MenuTextures.titlePlate()), or null
     *                             for a text-only plate
     */
    public SpellListScreen(Skin skin, Drawable background, Drawable divider,
                           Drawable titlePlateBackground) {
        this(skin, background, divider, titlePlateBackground, null, null);
    }

    /**
     * Layout ctor with pin-button art (MenuTextures.pinUp()/pinDown(),
     * or null for an artless pin button).
     */
    public SpellListScreen(Skin skin, Drawable background, Drawable divider,
                           Drawable titlePlateBackground, Drawable pinUpArt,
                           Drawable pinDownArt) {
        super("spelllist", new Group());
        this.skin = skin;
        this.divider = divider;
        this.pinUpArt = pinUpArt;
        this.pinDownArt = pinDownArt;
        inL = background == null ? 0f : background.getLeftWidth();
        inR = background == null ? 0f : background.getRightWidth();
        inT = background == null ? 0f : background.getTopHeight();
        inB = background == null ? 0f : background.getBottomHeight();
        // Hand-built frame (not UiWindow.frame): windowTable carries
        // the same border-hit policy, so uncovered border strips
        // reach the resize/hover listeners; interior pass-through
        // is unchanged (MapScreen pattern).
        window = UiWindow.windowTable(skin);
        window.setBackground(background);
        rows = new Table(skin);
        filterEdit = new TextField("", skin);
        filterEdit.setMessageText("Filter");
        // OpenMW spellwindow.cpp:205-208 @ f4bec41 (onFilterChanged).
        filterEdit.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                rebuild();
            }
        });
        // Caption #{sDelete} (openmw_spell_window.layout:20 @ f4bec41).
        deleteButton = new TextButton("Delete", skin);
        deleteButton.setDisabled(true);
        deleteButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW spellwindow.cpp:210-219 @ f4bec41 (onDeleteClicked).
                requestDeleteOfSelected();
            }
        });
        effectsStrip = new ActiveEffectsStrip(skin);
        titlePlate = new TitlePlate(skin, titlePlateBackground);

        ScrollPane list = new ScrollPane(rows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        // SpellView area (layout:13): school inset row over the list.
        Table schoolRow = new Table(skin);
        for (int school = 0; school < MagicRules.SCHOOL_NAMES.length; school++) {
            Button button = makeSchoolButton(school);
            // Icon buttons are square; text fallbacks keep their
            // natural (school-name) width.
            if (button instanceof TextButton) {
                schoolRow.add(button).height(SCHOOL_ROW_H).padRight(2f);
            } else {
                schoolRow.add(button).size(SCHOOL_BUTTON, SCHOOL_ROW_H).padRight(2f);
            }
        }
        Table spellArea = new Table(skin);
        schoolRowCell = spellArea.add(schoolRow).fillX().height(SCHOOL_ROW_H).align(Align.left);
        spellArea.row();
        listCell = spellArea.add(list).fillX().fillY().expandX().expandY();
        spellArea.row();

        // Bottom row (layout:16-28 @ f4bec41): FilterEdit stretches
        // left of the auto-sized Delete button; spellwindow.cpp:59-60
        // @ f4bec41 sets the same widths (view width - delete - 3).
        Table bottomRow = new Table(skin);
        bottomRow.add(filterEdit).expandX().fillX().height(BOTTOM_H);
        bottomRow.add(deleteButton).height(BOTTOM_H);

        // Container cells fill/expand (expandX too, so a
        // border-grown frame widens the spell area and bottom
        // row instead of leaving them at pack width); only the
        // effects strip keeps an exact height (it lays its
        // icons out inside itself at a fixed row height and
        // cannot stretch).
        // Caption row first: panel top border above, effects
        // strip below (three-row top stack, no overlap).
        Table captionBar = new Table(skin);
        captionBar.setBackground(titlePlateBackground);
        Cell<?> captionCell = window.add(captionBar).fillX().height(UiWindow.CAPTION_H).align(Align.left);
        window.row();
        effectsCell = window.add(effectsStrip).fillX().height(EFFECTS_H).align(Align.left);
        window.row();
        spellAreaCell = window.add(spellArea).fillX().fillY().expandX().expandY().align(Align.left)
            .padTop(GAP);
        window.row();
        bottomCell = window.add(bottomRow).fillX().expandX().align(Align.left)
            .padTop(GAP);
        window.row();
        window.pack();
        // Pin button rides the caption row at the right
        // (windowpinnablebase.cpp @ f4bec41), mirroring MapScreen.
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
        UiWindow.captionCells(captionBar, captionCell, titlePlate, pinButton);
        ((Group) root()).addActor(window);
        attachResizeAndHover();
    }

    // School buttons are not in the OpenMW layout; see class doc.
    // Icon first: Morrowind's school icons are icons\k\magic_<school>.dds
    // in Morrowind.bsa (verified against the BSA index); text-button
    // fallback showing the school name when no texture loads.
    private Button makeSchoolButton(int school) {
        String name = MagicRules.SCHOOL_NAMES[school];
        TextureRegion region = trySchoolIcon(name.toLowerCase(Locale.ROOT));
        Button button = region != null
            ? new Button(new TextureRegionDrawable(region))
            : new TextButton(name, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onSchoolClicked(school);
            }
        });
        return button;
    }

    private static TextureRegion trySchoolIcon(String schoolLower) {
        String[] candidates = {
            "icons/k/magic_" + schoolLower + ".dds",
            "icons/k/" + schoolLower + ".dds",
            "icons/k/k_" + schoolLower + ".dds",
            "textures/icons/k/magic_" + schoolLower + ".dds",
        };
        for (String path : candidates) {
            if (SCHOOL_ICONS.containsKey(path)) {
                TextureRegion cached = SCHOOL_ICONS.get(path);
                if (cached != null) {
                    return cached;
                }
                continue;
            }
            TextureRegion region = null;
            try {
                if (TestData.vfsExists(path)) {
                    region = MenuTextures.region(path);
                }
            } catch (Exception | LinkageError e) {
                region = null;
            }
            SCHOOL_ICONS.put(path, region);
            if (region != null) {
                return region;
            }
        }
        return null;
    }

    // Toggle: clicking sets the filter text to the school's skill
    // name (resolved through the provider's skillNames at
    // MagicRules.SCHOOL_SKILL), clicking again clears it. The
    // ensuing rebuild is SpellListModel's name/effect filter.
    private void onSchoolClicked(int school) {
        String skillName = schoolSkillName(school);
        filterEdit.setText(filterEdit.getText().equals(skillName) ? "" : skillName);
        rebuild();
    }

    private String schoolSkillName(int school) {
        if (provider != null) {
            String[] names = provider.skillNames();
            int index = MagicRules.SCHOOL_SKILL[school];
            if (names != null && index >= 0 && index < names.length
                && names[index] != null && !names[index].isEmpty()) {
                return names[index];
            }
        }
        return MagicRules.SCHOOL_NAMES[school];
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
        return stage != null ? stage.getWidth() : stageWidth;
    }

    private float stageH() {
        var stage = window.getStage();
        return stage != null ? stage.getHeight() : stageHeight;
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
                () -> WIN_W, () -> WIN_H,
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
    // (300x600, openmw_spell_window.layout:4 @ f4bec41) is the
    // floor and the stage the ceiling. The container cells
    // fill/expand, so the spell list grows into the frame (the
    // SpellView area fills the MW_Window_Pinnable client,
    // openmw_spell_window.layout:13 @ f4bec41). The accepted
    // rect persists through the same WindowRectStore the move
    // drag uses, and the cached winSettings follow it, so the
    // next onResize loads the grown rect instead of snapping
    // back. Ignored while an item drag is active.
    void applyResize(WindowChrome.Edge zone, float x, float y, float w, float h) {
        if (itemDragActive.getAsBoolean()) {
            return;
        }
        float sw = stageW();
        float sh = stageH();
        if (sw <= 0f || sh <= 0f) {
            return;
        }
        float cw = clampUserSize(w, WIN_W, sw);
        float ch = clampUserSize(h, WIN_H, sh);
        userW = cw;
        userH = ch;
        window.setSize(cw, ch);
        window.setPosition(WindowChrome.clampX(x, cw, sw), WindowChrome.clampY(y, ch, sh));
        relayout(cw, ch);
        window.validate();
        persistResizeRect(sw, sh);
    }

    private void persistResizeRect(float sw, float sh) {
        if (rectStore == null) {
            return;
        }
        var fractions = WindowChrome.toFractions(
                window.getX(), window.getY(), window.getWidth(), window.getHeight(), sw, sh);
        rectStore.save("spelllist", fractions);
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

    public void setProvider(SpellListProvider spellListProvider) {
        provider = spellListProvider;
    }

    /** The hosted active-effects strip (spellwindow.cpp hosts SpellIcons). */
    public ActiveEffectsStrip effectsStrip() {
        return effectsStrip;
    }

    /** Opens the window (spellwindow.cpp:88-96 @ f4bec41, onOpen: filter focus reset). */
    public void open() {
        filterEdit.setText("");
        refreshAccumulator = 0f;
        rebuild();
        onEnter();
    }

    /** Rebuilds rows from the provider snapshot (spellwindow.cpp:113-118 @ f4bec41, updateSpells). */
    public void rebuild() {
        rows.clear();
        if (provider == null) {
            model = null;
            updateTitlePlate();
            return;
        }
        model = SpellListModel.build(provider.spells(), provider.items(), filterEdit.getText(),
            provider.selectedSpellId(), provider.selectedItemId(), provider.byIndex(),
            provider.skillNames(), provider.attributeNames());
        int lastType = -1;
        boolean firstGroup = true;
        for (int i = 0; i < model.getItemCount(); i++) {
            SpellListModel.Row row = model.getItem(i);
            if (row.type() != lastType) {
                lastType = row.type();
                if (!firstGroup && divider != null) {
                    // Group separator (spellview.cpp:240-246 @ f4bec41, MW_HLine).
                    rows.add(new Divider(divider)).fillX().padTop(4f).row();
                }
                firstGroup = false;
                rows.add(groupHeading(row.type())).fillX().padTop(6f).row();
            }
            rows.add(spellRow(row)).fillX().padBottom(2f).row();
        }
        if (model.getItemCount() == 0) {
            rows.add(new Label("No spells known", skin)).align(Align.left).row();
        }
        updateDeleteButton();
        refreshStrip();
        updateTitlePlate();
    }

    // Heading row: left caption, right cost caption right-aligned
    // (spellview.cpp:98-103,254-262 @ f4bec41, addGroup label2).
    private Table groupHeading(int type) {
        Table heading = new Table(skin);
        heading.add(new Label(groupTitleLeft(type), skin, "title")).align(Align.left).expandX();
        String right = groupTitleRight(type);
        if (!right.isEmpty()) {
            heading.add(new Label(right, skin, "title")).align(Align.right);
        }
        return heading;
    }

    // One spell line: name button left, cost column right-aligned
    // (spellview.cpp:112-136 @ f4bec41: separate right widget,
    // right-aligned; count suffix from tooltips.cpp:688-694 —
    // " (N)" unless the count is 1). The "> " selected marker and
    // the dimmed inactive label stand in for OpenMW's selected /
    // unequipped button skins (spellview.cpp:107,138 @ f4bec41).
    private Table spellRow(SpellListModel.Row row) {
        String caption = (row.selected() ? "> " : "") + row.name() + countSuffix(row.count());
        TextButton button = new TextButton(caption, skin);
        button.getLabel().setAlignment(Align.left);
        if (!row.active()) {
            button.getLabel().setColor(0.65f, 0.65f, 0.65f, 1f);
        }
        InputListener click = new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int buttonCode) {
                onRowClicked(row);
                return true;
            }
        };
        button.addListener(click);

        Table line = new Table(skin);
        line.add(button).expandX().fillX();
        if (!row.costColumn().isEmpty()) {
            Label cost = new Label(row.costColumn(), skin);
            cost.setAlignment(Align.right);
            cost.addListener(click);
            line.add(cost).align(Align.right);
        }
        return line;
    }

    private static String countSuffix(int count) {
        return count == 1 ? "" : " (" + count + ")";
    }

    // spellwindow.cpp:189-203 @ f4bec41 (onModelIndexSelected):
    // Shift-click asks to delete a spell instead of selecting it.
    private void onRowClicked(SpellListModel.Row row) {
        boolean shift = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
        if (row.type() == SpellListModel.TYPE_ENCHANTED_ITEM) {
            titlePlate.setText(row.name());
            if (listener != null) {
                listener.onEnchantedItemSelected(row.id());
            }
        } else if (shift) {
            if (listener != null) {
                listener.onSpellDeleteRequested(row.id());
            }
        } else {
            titlePlate.setText(row.name());
            if (listener != null) {
                listener.onSpellSelected(row.id());
            }
        }
    }

    // spellwindow.cpp:113-118 @ f4bec41 (updateSpells) also refreshes the icons.
    private void refreshStrip() {
        if (provider == null) {
            return;
        }
        effectsStrip.setSkillNames(provider.skillNames());
        effectsStrip.setAttributeNames(provider.attributeNames());
        effectsStrip.update(provider.activeEffects(), provider.byIndex(),
            provider::sourceDisplayName, provider.showEffectDuration());
    }

    private void updateDeleteButton() {
        boolean deletable = false;
        if (model != null && model.getSelectedIndex() >= 0) {
            // onDeleteClicked (:210-219): any non-item row asks; the
            // inherent guard (powers included) lives in askDeleteSpell.
            deletable = model.getItem(model.getSelectedIndex()).type()
                != SpellListModel.TYPE_ENCHANTED_ITEM;
        }
        deleteButton.setDisabled(!deletable);
    }

    private void requestDeleteOfSelected() {
        if (model == null || model.getSelectedIndex() < 0) {
            return;
        }
        SpellListModel.Row row = model.getItem(model.getSelectedIndex());
        if (row.type() != SpellListModel.TYPE_ENCHANTED_ITEM && listener != null) {
            listener.onSpellDeleteRequested(row.id());
        }
    }

    // OpenMW spellwindow.cpp:98-111 @ f4bec41 (onFrame): 0.5s incremental refresh,
    // with the effect icons updated every frame while unpaused. Java
    // delivers onFrame only while this screen is the top modal, so the
    // HUD-mounted strip needs its own per-frame feed from the integrator.
    @Override
    public void onFrame(float dt) {
        refreshStrip();
        refreshAccumulator += dt;
        if (refreshAccumulator >= REFRESH_SECONDS) {
            refreshAccumulator = 0f;
            rebuild();
        }
    }

    // Group captions are the GMST strings spellview.cpp:99-103
    // @ f4bec41 resolves (#{sPowers} / #{sSpells} + #{sCostChance} /
    // #{sMagicItem} + #{sCostCharge}); no GMST lookup is wired into
    // this screen, so the English values are the literals here.
    private static String groupTitleLeft(int type) {
        return switch (type) {
            case SpellListModel.TYPE_POWER -> "Powers";
            case SpellListModel.TYPE_ENCHANTED_ITEM -> "Magic Item";
            default -> "Spells";
        };
    }

    private static String groupTitleRight(int type) {
        return switch (type) {
            case SpellListModel.TYPE_SPELL -> "Cost/Chance";
            case SpellListModel.TYPE_ENCHANTED_ITEM -> "Cost/Charge";
            default -> "";
        };
    }

    // Title plate text = the currently selected spell/item name
    // (assignment; OpenMW's SpellWindow never sets a caption).
    // With no selection the plate reads "None" (spellwindow layout
    // default caption, openmw_spell_window.layout @ f4bec41).
    private void updateTitlePlate() {
        String text = "None";
        if (model != null && model.getSelectedIndex() >= 0) {
            text = model.getItem(model.getSelectedIndex()).name();
        }
        titlePlate.setText(text);
    }

    // Tracked-window rects from [Windows] settings (windowmanagerimp.cpp:1924-1940 @ f4bec41); null = shipped defaults.
    private io.github.jvmmw.settings.WindowRectSettings.WindowSettings winSettings;

    /** Load this window's rects once; never reloaded on resize. */
    public void setSettingsStore(io.github.jvmmw.settings.SettingsStore store) {
        winSettings = io.github.jvmmw.settings.WindowRectSettings.load(store, io.github.jvmmw.settings.WindowRectSettings.Window.SPELLS);
        // Shift+double-click toggles maximize (windowbase.cpp:65-69 @ f4bec41); attached before the drag listener so tap 2 never starts a drag.
        window.addListener(WindowMaximizeGesture.maximizeListener(
            new WindowMaximizeGesture(() -> System.nanoTime(),
                () -> com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                    || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT)),
            () -> {
                winSettings = io.github.jvmmw.settings.WindowRectSettings.toggleMaximized(store,
                    io.github.jvmmw.settings.WindowRectSettings.Window.SPELLS, winSettings);
                if (window.getStage() != null) {
                    onResize(window.getStage().getWidth(), window.getStage().getHeight());
                }
            }));
        // Batch-next21 slice 3: plain double-click toggles [Windows]
        // hidden (windowmanagerimp.cpp:1709-1719 @ f4bec41), attached
        // after maximize and before drag so tap 2 never starts a drag.
        // Batch-next22 slice 2: boot seeding from cfg below mirrors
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
                    io.github.jvmmw.settings.WindowRectSettings.Window.SPELLS, isHidden());
                if (hiddenToggleCallback != null) {
                    hiddenToggleCallback.run();
                }
            }));
        // Non-button areas drag the window; release persists the regular rect (windowmanagerimp.cpp:1962-1986 @ f4bec41).
        rectStore = new WindowRectStore(store, io.github.jvmmw.settings.WindowRectSettings.Window.SPELLS);
        window.addListener(WindowChrome.dragListener(window,
            rectStore, "spelllist",
            () -> window.getStage() == null ? 0f : window.getStage().getWidth(),
            () -> window.getStage() == null ? 0f : window.getStage().getHeight()));
        // Pin state from [Windows] (windowmanagerimp.cpp:2226-2240 @ f4bec41):
        // listener first so a restored true also refreshes the skin.
        pinState.setListener(() -> {
            io.github.jvmmw.settings.WindowRectSettings.savePin(store,
                io.github.jvmmw.settings.WindowRectSettings.Window.SPELLS, pinState.pinned());
            refreshPinSkin();
            if (pinToggleCallback != null) {
                pinToggleCallback.run();
            }
        });
        pinState.setPinned(io.github.jvmmw.settings.WindowRectSettings.loadPin(store,
            io.github.jvmmw.settings.WindowRectSettings.Window.SPELLS));
        setHidden(io.github.jvmmw.settings.WindowRectSettings.loadHidden(store, io.github.jvmmw.settings.WindowRectSettings.Window.SPELLS));
    }

    private io.github.jvmmw.settings.WindowRectSettings.WindowRect windowRect() {
        return winSettings != null
            ? io.github.jvmmw.settings.WindowRectSettings.activeRect(winSettings)
            : io.github.jvmmw.settings.WindowRectSettings.activeRect(
                io.github.jvmmw.settings.WindowRectSettings.load(null, io.github.jvmmw.settings.WindowRectSettings.Window.SPELLS));
    }

    /**
     * Tracked-window placement (spellwindow via trackWindow
     * @ f4bec41): the regular fraction rect (.63,.39,.36,.51 of the
     * view, settings-default.cfg:711-712) anchors the position
     * only; the outer size packs to content floored at the
     * design size and the list area fills it. Stage size arrives
     * in design units (gui-scaled viewport).
     */
    public void onResize(float stageWidth, float stageHeight) {
        this.stageWidth = stageWidth;
        this.stageHeight = stageHeight;
        // Outer size packs to content floored at the design
        // size; the fraction rect only anchors the position
        // (top-left corner at the rect's top-left).
        UiWindow.packFit(window, stageWidth, stageHeight, WIN_W, WIN_H);
        // Border-resize adoption: re-apply a user-grown size
        // (applyResize) after packFit, which packs back to the
        // content pref; a maximized tracked rect still wins
        // (mirrors MapScreen.onResize).
        boolean maximized = winSettings != null && winSettings.isMaximized();
        if (!maximized && (userW > 0f || userH > 0f)) {
            float cw = userW > 0f
                ? clampUserSize(userW, WIN_W, stageWidth) : window.getWidth();
            float ch = userH > 0f
                ? clampUserSize(userH, WIN_H, stageHeight) : window.getHeight();
            if (cw != window.getWidth() || ch != window.getHeight()) {
                window.setSize(cw, ch);
            }
        }
        var trackedRect = windowRect();
        float[] rect = UiScale.fractionRect(new io.github.sosgames.engine.core.WindowRect(trackedRect.x(), trackedRect.y(), trackedRect.w(), trackedRect.h()), stageWidth, stageHeight);
        float wx = Math.max(0f, Math.min(rect[0], stageWidth - window.getWidth()));
        float wy = Math.max(0f, Math.min(rect[1] + rect[3] - window.getHeight(),
            stageHeight - window.getHeight()));
        window.setPosition(wx, wy, Align.bottomLeft);
        relayout(window.getWidth(), window.getHeight());
    }

    // Cells fill/expand inside the packed window; no exact
    // positioning remains (the pin lives in the caption row).
    private void relayout(float w, float h) {
        window.invalidateHierarchy();
    }
}
