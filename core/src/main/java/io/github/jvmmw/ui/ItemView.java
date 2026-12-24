package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.jvmmw.esm.ItemModel.ItemStack;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Scrollable 42px icon grid with column flow, ported from OpenMW
 * {@code ItemView} (itemview.cpp:22-169, itemview.hpp:20,38 @ f4bec41).
 * The C++ scrolls horizontally (columns overflow right); libGDX gets
 * the same canvas geometry with horizontal scrolling enabled and the
 * vertical wheel folded onto the horizontal offset (:162-169). The
 * controller-focus members (:83-90, :141-149 controller half, :192-299)
 * are SKIPPED controller glue.
 */
public final class ItemView extends Group {
    public interface Listener {
        /** An item cell was clicked (eventItemClicked, itemview.cpp:151-155). */
        void onItemClicked(int index);

        /** Empty canvas was clicked (eventBackgroundClicked, :157-160). */
        void onBackgroundClicked();

        /** Press-and-move past the slop on a cell: item pickup drag starts. */
        default void onItemDragStart(int index, float stageX, float stageY) {
        }

        /** The pickup ghost follows the pointer/stage position. */
        default void onItemDragMoved(float stageX, float stageY) {
        }

        /** Press released after a drag, at the given stage position. */
        default void onItemDragEnd(int index, float stageX, float stageY) {
        }

        /** Pointer entered a cell (hover tooltip pending). */
        default void onItemHovered(int index, float stageX, float stageY) {
        }

        /** Pointer moved while over a cell. */
        default void onItemHoverMoved(float stageX, float stageY) {
        }

        /** Pointer left the cell (tooltip clears). */
        default void onItemHoverEnd() {
        }
    }

    private final ScrollPane scrollView;
    private final Group dragArea;
    private final List<ItemStack> widgets = new ArrayList<>();
    private List<ItemStack> model = List.of();
    private int itemCount;
    private int rows = 1;
    private Listener listener;
    // Pane table carrying the ring background (setPaneBackground);
    // the scroll view fills its padded cell, inside the ring.
    private final Table paneTable;

    // OpenMW itemview.cpp:22-26 @ f4bec41 (ItemView ctor); the ScrollView
    // child of initialiseOverride (:35-44) is built here instead.
    public ItemView(Skin skin) {
        this.cellSkin = skin;
        dragArea = new Group();
        scrollView = new ScrollPane(dragArea, skin);
        scrollView.setFadeScrollBars(false);
        scrollView.setScrollingDisabled(false, true);
        UiScreen.hoverScrollFocus(scrollView);
        // Horizontal bar like MW_ItemView's: reuse the skin's
        // vertical track/knob art with capped minimum sizes (the
        // textures' natural heights would inflate the bar).
        ScrollPane.ScrollPaneStyle skinStyle = scrollView.getStyle();
        if (skinStyle != null && skinStyle.vScroll != null && skinStyle.vScrollKnob != null) {
            ScrollPane.ScrollPaneStyle style = new ScrollPane.ScrollPaneStyle(skinStyle);
            style.hScroll = capMinSize(skinStyle.vScroll);
            style.hScrollKnob = capMinSize(skinStyle.vScrollKnob);
            scrollView.setStyle(style);
        }
        dragArea.addListener(new ClickListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                // Only empty canvas reaches this: cells consume their own clicks.
                if (listener != null) {
                    listener.onBackgroundClicked();
                }
                return true;
            }
        });
        paneTable = new Table(skin);
        paneTable.add(scrollView).expand().fill();
        addActor(paneTable);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    // Header-inline getModel (itemview.hpp:20 @ f4bec41).
    public List<ItemStack> getModel() {
        return model;
    }

    // Header-inline getItemCount (itemview.hpp:38 @ f4bec41).
    public int getItemCount() {
        return itemCount;
    }

    // Table layout calls setBounds, which sets the size fields and fires
    // sizeChanged without ever calling setSize (libGDX Actor.setBounds);
    // a setSize override alone therefore never ran under a Table and the
    // scroll area stayed at its first size forever.
    @Override
    protected void sizeChanged() {
        paneTable.setBounds(0f, 0f, getWidth(), getHeight());
        paneTable.validate();
        layoutWidgets();
    }

    private float laidOutScrollW = -1f;
    private float laidOutScrollH = -1f;

    @Override
    public void act(float delta) {
        super.act(delta);
        // sizeChanged does not fire for every late sizing path (the
        // bordered wrap settles after the first layout), so relayout
        // whenever the scroll view size moved since the last pass.
        if (scrollView.getWidth() != laidOutScrollW || scrollView.getHeight() != laidOutScrollH) {
            layoutWidgets();
        }
    }

    // OpenMW itemview.cpp:28-33 @ f4bec41 (setModel takes ownership and updates).
    public void setModel(List<ItemStack> stacks) {
        model = stacks == null ? List.of() : List.copyOf(stacks);
        update();
    }

    /** The model list as currently displayed (sorted/filtered copies). */
    public List<ItemStack> displayed() {
        return Collections.unmodifiableList(model);
    }

    // OpenMW itemview.cpp:102-139 @ f4bec41 (update rebuilds the widgets).
    // Skin for new cells is re-read from the existing cells' stage skin:
    // callers pass it once via setModelSkin-less ctor; widgets carry it.
    public void update() {
        dragArea.clearChildren();
        widgets.clear();
        if (model.isEmpty()) {
            itemCount = 0;
            layoutWidgets();
            return;
        }
        Skin skin = cellSkin;
        for (int i = 0; i < model.size(); i++) {
            final int index = i;
            ItemWidget itemWidget = new ItemWidget(skin);
            itemWidget.setItem(model.get(i));
            // One listener owns click, pickup-drag, and hover. A press on
            // a cell consumes the event so the hosting window never starts
            // dragging itself from an item press; movement past the slop
            // becomes an item drag, a still release stays a plain click.
            itemWidget.addListener(new InputListener() {
                private float downStageX;
                private float downStageY;
                private boolean dragging;

                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                    if (button != 0 || pointer != 0) {
                        return false;
                    }
                    downStageX = event.getStageX();
                    downStageY = event.getStageY();
                    dragging = false;
                    return true;
                }

                @Override
                public void touchDragged(InputEvent event, float x, float y, int pointer) {
                    if (pointer != 0 || listener == null) {
                        return;
                    }
                    if (!dragging && Math.hypot(event.getStageX() - downStageX,
                            event.getStageY() - downStageY) > 10f) {
                        dragging = true;
                        listener.onItemDragStart(index, event.getStageX(), event.getStageY());
                    }
                    if (dragging) {
                        listener.onItemDragMoved(event.getStageX(), event.getStageY());
                    }
                }

                @Override
                public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                    if (button != 0 || pointer != 0 || listener == null) {
                        return;
                    }
                    if (dragging) {
                        dragging = false;
                        listener.onItemDragEnd(index, event.getStageX(), event.getStageY());
                    } else {
                        // onSelectedItem (:151-155): report the model index.
                        listener.onItemClicked(index);
                    }
                }

                @Override
                public void enter(InputEvent event, float x, float y, int pointer, Actor fromActor) {
                    if (pointer == -1 && listener != null) {
                        listener.onItemHovered(index, event.getStageX(), event.getStageY());
                    }
                }

                @Override
                public boolean mouseMoved(InputEvent event, float x, float y) {
                    if (listener != null) {
                        listener.onItemHoverMoved(event.getStageX(), event.getStageY());
                    }
                    return false;
                }

                @Override
                public void exit(InputEvent event, float x, float y, int pointer, Actor toActor) {
                    if (pointer == -1 && listener != null) {
                        listener.onItemHoverEnd();
                    }
                }
            });
            dragArea.addActor(itemWidget);
            widgets.add(model.get(i));
        }
        layoutWidgets();
    }

    // OpenMW itemview.cpp:46-100 @ f4bec41 (layoutWidgets column flow).
    public void layoutWidgets() {
        if (widgets.isEmpty()) {
            itemCount = 0;
            dragArea.setSize(Math.max(scrollView.getWidth(), 0f), scrollView.getHeight());
            return;
        }
        int x = 0;
        int y = 0;
        int maxHeight = (int) scrollView.getHeight();
        itemCount = widgets.size();
        rows = Math.max(maxHeight / 42, 1);
        boolean showScrollbar = (int) Math.ceil(itemCount / (float) rows) > (int) (scrollView.getWidth() / 42);
        if (showScrollbar) {
            maxHeight -= 18;
            rows = Math.max(maxHeight / 42, 1);
        }
        // Stack the column from the canvas top: OpenMW's MyGUI y grows
        // downward from (0,0) (itemview.cpp:65-78 @ f4bec41, canvas
        // Align Left|Top :43); scene2d y grows upward, so invert
        // against the canvas height to keep the first item top-left.
        // The canvas ends where the viewport ends: the horizontal
        // bar (12px capped knob) is outside the canvas, so the top
        // row is not clipped by the pane's scissor.
        float canvasH = scrollView.getHeight() - (showScrollbar ? 12f : 0f);
        var children = dragArea.getChildren();
        for (int i = 0; i < itemCount; i++) {
            children.get(i).setPosition(x, canvasH - 42 - y);
            y += 42;
            if (y > maxHeight - 42 && i < itemCount - 1) {
                x += 42;
                y = 0;
            }
        }
        x += 42;
        float canvasWidth = Math.max(scrollView.getWidth(), x);
        dragArea.setSize(canvasWidth, canvasH);
        laidOutScrollW = scrollView.getWidth();
        laidOutScrollH = scrollView.getHeight();
        scrollView.invalidate();
    }

    // OpenMW itemview.cpp:141-149 @ f4bec41 (resetScrollBars; controller half SKIPPED).
    public void resetScrollBars() {
        scrollView.setScrollPercentX(0f);
        scrollView.setScrollPercentY(0f);
    }

    // OpenMW itemview.cpp:162-169 @ f4bec41 (onMouseWheelMoved): the C++
    // moves the horizontal view offset by rel * 0.3, clamped at 0. The
    // wheel amount arrives in 3-notch units here, folded onto X.
    public void onMouseWheelMoved(int rel) {
        float percent = scrollView.getScrollPercentX() - rel * 0.03f;
        scrollView.setScrollPercentX(Math.max(0f, Math.min(1f, percent)));
    }

    /**
     * MW_ItemView border: thin frame backing the pane table.
     * The scroll view fills the table's padded cell, inside
     * the frame's insets, so the border stays visible around
     * the grid (as a scroll-pane background it was painted
     * over by the icons and the horizontal scrollbar, cutting
     * off the bottom border in particular).
     */
    public void setPaneBackground(com.badlogic.gdx.scenes.scene2d.utils.Drawable background) {
        if (background == null) {
            return;
        }
        paneTable.setBackground(background);
        paneTable.pad(background.getTopHeight(), background.getLeftWidth(),
            background.getBottomHeight(), background.getRightWidth());
        if (scrollView.getStyle() != null) {
            // The ring now comes from the pane table; clear the
            // scroll pane's own background so it does not draw
            // a second frame inside the insets.
            ScrollPane.ScrollPaneStyle style = new ScrollPane.ScrollPaneStyle(scrollView.getStyle());
            style.background = null;
            scrollView.setStyle(style);
        }
        paneTable.invalidate();
    }

    /** Same art at a capped minimum size (12px bar thickness). */
    private static com.badlogic.gdx.scenes.scene2d.utils.Drawable capMinSize(
            com.badlogic.gdx.scenes.scene2d.utils.Drawable drawable) {
        if (drawable instanceof com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable trd) {
            return new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(trd.getRegion()) {
                @Override
                public float getMinWidth() {
                    return 12f;
                }

                @Override
                public float getMinHeight() {
                    return 12f;
                }
            };
        }
        return drawable;
    }

    private Skin cellSkin;

    /** Skin used for rebuilt cells; set once by the owning window. */
    public void setCellSkin(Skin skin) {
        this.cellSkin = skin;
    }
}
