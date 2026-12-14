package io.github.jvmmw.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;

/**
 * A window or button frame drawn from the nine Morrowind pieces: four
 * corners at natural size, edges TILED between them (the original strips
 * are repeating segment patterns — stretching them makes rainbow dots),
 * and a center. This is how the original menus stretch their borders.
 */
public final class FrameDrawable implements Drawable {
    private final TextureRegion topLeft;
    private final TextureRegion top;
    private final TextureRegion topRight;
    private final TextureRegion left;
    private final TextureRegion right;
    private final TextureRegion bottomLeft;
    private final TextureRegion bottom;
    private final TextureRegion bottomRight;
    private final TextureRegion center;
    private final Color fill;
    private final Color tint = new Color(1f, 1f, 1f, 1f);
    private final Color saved = new Color();
    private float padX;
    private float padY;
    private float scale = 1f;
    private static TextureRegion white;

    /**
     * @param pieces 3x3 row-major pieces: TL T TR / L C R / BL B BR.
     *               The center piece may be null (flat fill color instead).
     */
    public FrameDrawable(TextureRegion[] pieces, Color fill) {
        topLeft = pieces[0];
        top = pieces[1];
        topRight = pieces[2];
        left = pieces[3];
        center = pieces[4];
        right = pieces[5];
        bottomLeft = pieces[6];
        bottom = pieces[7];
        bottomRight = pieces[8];
        this.fill = fill;
    }

    /** One white pixel region used for flat fills. Set once at load time. */
    public static void setWhitePixel(TextureRegion region) {
        white = region;
    }

    /** Extra inset between the frame and the content, beyond the frame itself. */
    public void setPadding(float x, float y) {
        padX = x;
        padY = y;
    }

    /** Draw the whole frame this many times bigger than the texture pixels. */
    public void setScale(float scale) {
        this.scale = scale;
    }

    /** Multiply every drawn pixel by this color (hover brightening). */
    public void setTint(float r, float g, float b, float a) {
        tint.set(r, g, b, a);
    }

    @Override
    public void draw(Batch batch, float x, float y, float width, float height) {
        float lw = topLeft.getRegionWidth() * scale;
        float rw = topRight.getRegionWidth() * scale;
        float th = topLeft.getRegionHeight() * scale;
        float bh = bottomLeft.getRegionHeight() * scale;
        saved.set(batch.getColor());
        if (center != null) {
            batch.setColor(saved.r * tint.r, saved.g * tint.g, saved.b * tint.b, saved.a * tint.a);
            batch.draw(center, x + lw, y + bh, width - lw - rw, height - bh - th);
        } else if (fill != null && white != null) {
            batch.setColor(fill.r * tint.r * saved.r, fill.g * tint.g * saved.g,
                fill.b * tint.b * saved.b, fill.a * tint.a * saved.a);
            batch.draw(white, x + lw, y + bh, width - lw - rw, height - bh - th);
        }
        batch.setColor(saved.r * tint.r, saved.g * tint.g, saved.b * tint.b, saved.a * tint.a);
        tileHorizontal(batch, top, x + lw, y + height - th, width - lw - rw, th);
        tileHorizontal(batch, bottom, x + lw, y, width - lw - rw, bh);
        tileVertical(batch, left, x, y + bh, lw, height - bh - th);
        tileVertical(batch, right, x + width - rw, y + bh, rw, height - bh - th);
        batch.draw(topLeft, x, y + height - th, lw, th);
        batch.draw(topRight, x + width - rw, y + height - th, rw, th);
        batch.draw(bottomLeft, x, y, lw, bh);
        batch.draw(bottomRight, x + width - rw, y, rw, bh);
        batch.setColor(saved);
    }

    /** Repeat a horizontal strip along its length; the last tile is cropped. */
    private void tileHorizontal(Batch batch, TextureRegion region, float x, float y, float length, float thick) {
        float tileW = region.getRegionWidth() * scale;
        float remaining = length;
        float at = x;
        while (remaining > 0f) {
            float drawW = Math.min(tileW, remaining);
            if (drawW >= tileW - 0.5f) {
                batch.draw(region, at, y, tileW, thick);
            } else {
                int texels = Math.max(1, Math.round(drawW / scale));
                TextureRegion part = new TextureRegion(region, 0, 0, texels, region.getRegionHeight());
                batch.draw(part, at, y, drawW, thick);
            }
            at += drawW;
            remaining -= drawW;
        }
    }

    /** Repeat a vertical strip along its length; the last tile is cropped. */
    private void tileVertical(Batch batch, TextureRegion region, float x, float y, float thick, float length) {
        float tileH = region.getRegionHeight() * scale;
        float remaining = length;
        float at = y;
        while (remaining > 0f) {
            float drawH = Math.min(tileH, remaining);
            if (drawH >= tileH - 0.5f) {
                batch.draw(region, x, at, thick, tileH);
            } else {
                int texels = Math.max(1, Math.round(drawH / scale));
                TextureRegion part = new TextureRegion(region, 0, 0, region.getRegionWidth(), texels);
                batch.draw(part, x, at, thick, drawH);
            }
            at += drawH;
            remaining -= drawH;
        }
    }

    @Override
    public float getLeftWidth() {
        return topLeft.getRegionWidth() * scale + padX;
    }

    @Override
    public float getRightWidth() {
        return topRight.getRegionWidth() * scale + padX;
    }

    @Override
    public float getTopHeight() {
        return topLeft.getRegionHeight() * scale + padY;
    }

    @Override
    public float getBottomHeight() {
        return bottomLeft.getRegionHeight() * scale + padY;
    }

    // This libGDX version's Drawable asks for setters; sizes here are fixed
    // by the pieces, so they are deliberately no-ops.

    @Override
    public void setLeftWidth(float leftWidth) {
    }

    @Override
    public void setRightWidth(float rightWidth) {
    }

    @Override
    public void setTopHeight(float topHeight) {
    }

    @Override
    public void setBottomHeight(float bottomHeight) {
    }

    @Override
    public void setMinWidth(float minWidth) {
    }

    @Override
    public void setMinHeight(float minHeight) {
    }

    @Override
    public float getMinWidth() {
        return (topLeft.getRegionWidth() + topRight.getRegionWidth()) * scale;
    }

    @Override
    public float getMinHeight() {
        return (topLeft.getRegionHeight() + bottomLeft.getRegionHeight()) * scale;
    }
}
