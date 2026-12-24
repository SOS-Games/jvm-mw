package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.jvmmw.esm.ItemModel.ItemStack;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Charge/health line list: caption, small icon, bar per stack. Ported
 * from OpenMW {@code ItemChargeView} (itemchargeview.cpp:28-238,
 * itemchargeview.hpp:28-32 @ f4bec41). Lines rebuild on update instead
 * of the C++ widget reuse (:78-132); the caption sort (:134-137) and
 * the per-mode bar visibility (:194-224) are kept. The C++ bar widget
 * becomes a filled strip here.
 * Per-unit values arrive on the stacks (stage-1 ItemModel fields).
 */
public final class ItemChargeView extends Group {
    /** DisplayMode (itemchargeview.hpp:28-32 @ f4bec41). */
    public enum DisplayMode {
        Health,
        EnchantmentCharge
    }

    public interface Listener {
        /** eventItemClicked (itemchargeview.cpp:226-229). */
        void onItemClicked(ItemStack stack);
    }

    private static final float BAR_WIDTH = 199f;
    private static TextureRegionDrawable whitePixel;

    private final ScrollPane scrollView;
    private final Table lines;
    private final Skin skin;
    private List<ItemStack> model = List.of();
    private DisplayMode displayMode = DisplayMode.Health;
    private Listener listener;

    // OpenMW itemchargeview.cpp:28-48 @ f4bec41 (ctor + initialiseOverride);
    // the ScrollView child is built here instead of from layout.
    public ItemChargeView(Skin skin) {
        this.skin = skin;
        lines = new Table(skin);
        lines.top();
        scrollView = new ScrollPane(lines, skin);
        scrollView.setFadeScrollBars(false);
        scrollView.setScrollingDisabled(true, false);
        UiScreen.hoverScrollFocus(scrollView);
        addActor(scrollView);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    // Table layout uses setBounds -> sizeChanged, never setSize (see ItemView).
    @Override
    protected void sizeChanged() {
        scrollView.setSize(getWidth(), getHeight());
        layoutWidgets();
    }

    // OpenMW itemchargeview.cpp:50-53 @ f4bec41 (setModel).
    public void setModel(List<ItemStack> stacks) {
        model = stacks == null ? List.of() : List.copyOf(stacks);
    }

    // OpenMW itemchargeview.cpp:55-59 @ f4bec41 (setDisplayMode updates).
    public void setDisplayMode(DisplayMode type) {
        displayMode = type == null ? DisplayMode.Health : type;
        update();
    }

    public DisplayMode displayMode() {
        return displayMode;
    }

    // OpenMW itemchargeview.cpp:61-140 @ f4bec41 (update). The C++ reuses
    // line widgets matched by pointer (:79-91) and destroys unvisited
    // ones (:121-130); Java rebuilds the rows, the same end state.
    public void update() {
        lines.clear();
        List<ItemStack> sorted = new ArrayList<>(model);
        // stable_sort by caption, case-insensitive (:134-137).
        sorted.sort(Comparator.comparing(ItemChargeView::captionOf, String.CASE_INSENSITIVE_ORDER));
        for (ItemStack stack : sorted) {
            lines.add(new Label(captionOf(stack), skin)).align(Align.left).row();
            Table row = new Table(skin);
            ItemWidget icon = new ItemWidget(skin);
            icon.setItem(stack);
            icon.setSize(32f, 32f);
            icon.addListener(new ClickListener() {
                @Override
                public void clicked(com.badlogic.gdx.scenes.scene2d.InputEvent event, float x, float y) {
                    // onIconClicked (:226-229).
                    if (listener != null) {
                        listener.onItemClicked(stack);
                    }
                }
            });
            row.add(icon).size(32f, 32f).padRight(8f);
            row.add(barOf(stack)).width(barWidthOf(stack)).height(12f).align(Align.left);
            lines.add(row).align(Align.left).padBottom(4f).row();
        }
        layoutWidgets();
    }

    // OpenMW itemchargeview.cpp:194-224 @ f4bec41 (updateLine bar values).
    // Returns the max for the bar, or 0 when the bar stays hidden (:199).
    private float barMaxOf(ItemStack stack) {
        return switch (displayMode) {
            case Health -> stack.hasItemHealth ? stack.maxItemHealth : 0f;
            case EnchantmentCharge -> stack.hasEnchantment ? Math.max(0f, stack.maxEnchantCharge) : 0f;
        };
    }

    private float barValueOf(ItemStack stack) {
        return switch (displayMode) {
            case Health -> stack.hasItemHealth ? stack.itemHealth : 0f;
            case EnchantmentCharge -> stack.enchantCharge == -1f
                ? stack.maxEnchantCharge : Math.max(0f, stack.enchantCharge);
        };
    }

    private float barWidthOf(ItemStack stack) {
        float max = barMaxOf(stack);
        if (max <= 0f) {
            return 0f;
        }
        float fraction = Math.max(0f, Math.min(1f, barValueOf(stack) / max));
        return Math.max(1f, fraction * BAR_WIDTH);
    }

    private Image barOf(ItemStack stack) {
        Image bar = new Image(white());
        bar.setColor(Color.valueOf("558855"));
        bar.setVisible(barMaxOf(stack) > 0f);
        return bar;
    }

    private static TextureRegionDrawable white() {
        if (whitePixel == null) {
            Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
            pixmap.setColor(1f, 1f, 1f, 1f);
            pixmap.fill();
            whitePixel = new TextureRegionDrawable(new TextureRegion(new Texture(pixmap)));
            pixmap.dispose();
        }
        return whitePixel;
    }

    private static String captionOf(ItemStack stack) {
        if (stack == null) {
            return "";
        }
        if (stack.obj != null && stack.obj.name != null && !stack.obj.name.isEmpty()) {
            return stack.obj.name;
        }
        return stack.recordId == null ? "" : stack.recordId;
    }

    // OpenMW itemchargeview.cpp:142-165 @ f4bec41 (layoutWidgets): caption
    // 19px, icon+bar row 36px. Table rows carry the same rhythm.
    public void layoutWidgets() {
        lines.invalidate();
    }

    // OpenMW itemchargeview.cpp:167-176 @ f4bec41 (resetScrollbars).
    public void resetScrollbars() {
        scrollView.setScrollPercentX(0f);
        scrollView.setScrollPercentY(0f);
    }

    // OpenMW itemchargeview.cpp:231-238 @ f4bec41 (onMouseWheelMoved):
    // vertical offset by rel * 0.3, clamped at the top. libGDX ScrollPane
    // owns the vertical wheel; this mirrors the offset math for callers
    // that drive the wheel themselves (percent of the scroll range).
    public void onMouseWheelMoved(int rel) {
        float percent = Math.max(0f, scrollView.getScrollPercentY() - rel * 0.03f);
        scrollView.setScrollPercentY(Math.min(1f, percent));
    }

    static String lowerCaption(ItemStack stack) {
        return captionOf(stack).toLowerCase(Locale.ROOT);
    }
}
