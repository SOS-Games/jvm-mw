package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiStack;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.ItemTooltipText;
import io.github.jvmmw.esm.ItemTooltipText.ToolTipInfo;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;

import java.util.List;

/**
 * Hover tooltip actor over {@link ItemTooltipText}, ported from OpenMW
 * {@code ToolTips} (tooltips.cpp:35-351 update/delay/position/clear,
 * :397-642 createToolTip @ f4bec41). Only the item ToolTipInfo path is
 * rendered; the C++ focus walking over every widget user-string
 * (:149-297) and map-marker/layout branches stay with the integrator
 * that owns hover sources. Rendered on the UiStack top layer, above
 * every modal, and never takes mouse focus (:51-54).
 *
 * <p>Effect lines compose through stage-1 {@code EffectLine} when the
 * integrator supplies effect metadata via {@link EffectFormatter};
 * without one, effects render as their raw ids. The enchanted charge
 * bar (:541-576) renders when ToolTipInfo carries the enchantment type
 * (WhenStrikes/WhenUsed) and max charge; otherwise the remaining charge
 * prints as a text line.</p>
 */
public final class ItemTooltip extends Group {
    /** Resolves one effect line; null metadata falls back to the effect id. */
    public interface EffectFormatter {
        String format(EsmEffect effect);
    }

    private final Table box;
    private final Skin skin;
    private boolean enabled = true;
    private float delaySeconds;
    private float remainingDelay;
    private ToolTipInfo pending;
    private boolean pendingOwned;
    private int anchorX;
    private int anchorY;
    private int mouseX;
    private int mouseY;
    private int lastMouseX = Integer.MIN_VALUE;
    private int lastMouseY = Integer.MIN_VALUE;
    private int viewWidth;
    private int viewHeight;
    private EffectFormatter effectFormatter;
    private java.util.function.Function<String, String> tagResolver;

    /**
     * Resolves {@code #{key}} message tags (GMST strings) embedded in
     * tooltip text; wired by the app to its GMST lookup. Without one,
     * tags render resolved to their bare key (never raw #{...}).
     */
    public void setTagResolver(java.util.function.Function<String, String> resolver) {
        this.tagResolver = resolver;
    }

    /** Replaces every {@code #{key}} token with its resolved string. */
    private String resolveTags(String text) {
        if (text == null || !text.contains("#{")) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            int open = text.indexOf("#{", i);
            if (open < 0) {
                out.append(text, i, text.length());
                break;
            }
            int close = text.indexOf('}', open + 2);
            if (close < 0) {
                out.append(text, i, text.length());
                break;
            }
            out.append(text, i, open);
            String key = text.substring(open + 2, close);
            String resolved = tagResolver == null ? null : tagResolver.apply(key);
            out.append(resolved == null || resolved.isEmpty() ? key : resolved);
            i = close + 1;
        }
        return out.toString();
    }

    // OpenMW tooltips.cpp:35-60 @ f4bec41 (ToolTips ctor: hidden, no mouse focus).
    public ItemTooltip(Skin skin, Drawable background) {
        this.skin = skin;
        setTouchable(Touchable.disabled);
        box = new Table(skin);
        box.setBackground(background);
        box.setTouchable(Touchable.disabled);
        addActor(box);
        setVisible(false);
    }

    // OpenMW tooltips.cpp:62-65 @ f4bec41 (setEnabled).
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            hide();
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** Hover delay in seconds (Settings tooltipDelay :40); 0 shows at once. */
    public void setDelaySeconds(float seconds) {
        delaySeconds = Math.max(0f, seconds);
    }

    public void setEffectFormatter(EffectFormatter formatter) {
        this.effectFormatter = formatter;
    }

    /**
     * Queue an item tooltip for hover at ({@code mouseX},{@code mouseY})
     * in a {@code viewWidth}x{@code viewHeight} stage. Mouse motion
     * restarts the delay, as in update (:134-147).
     */
    public void show(ToolTipInfo info, boolean owned, int mouseX, int mouseY, int viewWidth, int viewHeight) {
        pending = info;
        pendingOwned = owned;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        anchorX = mouseX;
        anchorY = mouseY;
        this.viewWidth = viewWidth;
        this.viewHeight = viewHeight;
        remainingDelay = delaySeconds;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        setVisible(false);
    }

    /** Track the pointer while a tooltip is pending (delay restart :138-144). */
    public void trackMouse(int x, int y) {
        mouseX = x;
        mouseY = y;
        if (pending != null && !isVisible()) {
            if (x != lastMouseX || y != lastMouseY) {
                remainingDelay = delaySeconds;
            }
            lastMouseX = x;
            lastMouseY = y;
        }
    }

    // OpenMW tooltips.cpp:67-70 + :134-147 @ f4bec41 (onFrame store, delay countdown).
    public void onFrame(float frameDuration) {
        if (pending == null || isVisible() || !enabled) {
            return;
        }
        if (remainingDelay > 0f) {
            remainingDelay -= frameDuration;
            if (remainingDelay > 0f) {
                return;
            }
        }
        render(pending, pendingOwned);
    }

    // OpenMW tooltips.cpp:338-351 @ f4bec41 (clear hides and drops the info).
    public void clear() {
        pending = null;
        hide();
    }

    public void hide() {
        setVisible(false);
        box.clear();
    }

    // OpenMW tooltips.cpp:397-642 @ f4bec41 (createToolTip), item path only:
    // leading-newline strip (:416-420), caption, text, notes (:479-498),
    // effects (:500-520), extra (:579-595). Owned skin (:401-408) tints
    // the box; the charge bar renders for strike/use enchants (class note).
    private void render(ToolTipInfo info, boolean owned) {
        box.clear();
        box.setColor(owned ? 1f : 0.85f, owned ? 0.85f : 1f, owned ? 0.85f : 1f, 1f);
        String text = stripFirstNewline(info.text);
        if (!info.enchant.isEmpty()) {
            text += ItemTooltipText.enchantCastLine(enchantTypeOf(info));
        }
        text = resolveTags(text);
        String extra = resolveTags(stripFirstNewline(info.extra));
        Table head = new Table(skin);
        if (!info.icon.isEmpty()) {
            ItemWidget icon = new ItemWidget(skin);
            icon.setIcon(info.icon);
            icon.setSize(info.imageSize, info.imageSize);
            head.add(icon).size(info.imageSize, info.imageSize).padRight(8f);
        }
        head.add(new Label(info.caption, skin, "title")).align(Align.center);
        box.add(head).align(Align.center).padBottom(4f).row();
        if (!text.isEmpty()) {
            Label body = new Label(text, skin);
            body.setWrap(info.wordWrap);
            box.add(body).width(300f).align(Align.center).row();
        }
        for (String note : info.notes) {
            box.add(new Label(resolveTags(shorten(note)), skin)).align(Align.left).row();
        }
        for (String line : effectLines(info.effects)) {
            box.add(new Label(resolveTags(line), skin)).align(Align.left).row();
        }
        boolean chargeBarType = info.enchantType == EsmEnchantment.WHEN_STRIKES
            || info.enchantType == EsmEnchantment.WHEN_USED;
        if (chargeBarType && info.maxEnchantCharge > 0) {
            int charge = info.remainingEnchantCharge < 0
                ? info.maxEnchantCharge : info.remainingEnchantCharge;
            float fraction = Math.max(0f, Math.min(1f, (float) charge / info.maxEnchantCharge));
            Table chargeRow = new Table(skin);
            chargeRow.add(new Label(resolveTags("#{sCharges}"), skin)).padRight(5f);
            Image bar = new Image(white());
            bar.setColor(Color.valueOf("558855"));
            chargeRow.add(bar).width(Math.max(1f, fraction * 199f)).height(12f).align(Align.left);
            box.add(chargeRow).align(Align.center).row();
        } else if (!info.enchant.isEmpty() && info.remainingEnchantCharge >= 0) {
            box.add(new Label(resolveTags("#{sCharges}") + ": " + info.remainingEnchantCharge, skin))
                .align(Align.center).row();
        }
        if (!extra.isEmpty()) {
            Label extraLabel = new Label(extra, skin);
            extraLabel.setWrap(info.wordWrap);
            box.add(extraLabel).width(300f).align(Align.center).padTop(8f).row();
        }
        box.pack();
        // position (:321-336) via the stage-1 pure geometry.
        ItemTooltipText.Position pos = ItemTooltipText.position(
            anchorX, anchorY, (int) box.getWidth(), (int) box.getHeight(), viewWidth, viewHeight, mouseX, mouseY);
        setPosition(pos.left(), pos.top());
        setSize(box.getWidth(), box.getHeight());
        setVisible(true);
    }

    private int enchantTypeOf(ToolTipInfo info) {
        return info.enchantType;
    }

    private static TextureRegionDrawable whitePixel;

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

    private List<String> effectLines(List<EsmEffect> effects) {
        return effects.stream().map(effect -> {
            if (effectFormatter != null) {
                return effectFormatter.format(effect);
            }
            return "Effect " + effect.effectId;
        }).toList();
    }

    private static String stripFirstNewline(String s) {
        if (s != null && s.startsWith("\n")) {
            return s.substring(1);
        }
        return s == null ? "" : s;
    }

    // Notes shorten at 60 chars on the first line (tooltips.cpp:488-491).
    private static String shorten(String note) {
        String first = note;
        int newline = note.indexOf('\n');
        if (newline >= 0) {
            first = note.substring(0, newline);
        }
        String shortened = first.substring(0, Math.min(60, first.length()));
        if (shortened.length() < note.length()) {
            shortened += " ...";
        }
        return shortened;
    }
}
