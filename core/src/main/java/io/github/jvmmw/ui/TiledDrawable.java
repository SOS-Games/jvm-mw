package io.github.jvmmw.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;

/**
 * A strip texture repeated sideways at natural size instead of stretched:
 * the original divider is a repeating segment pattern.
 */
public final class TiledDrawable implements Drawable {
    private final TextureRegion region;
    private final Color saved = new Color();

    public TiledDrawable(TextureRegion region) {
        this.region = region;
    }

    @Override
    public void draw(Batch batch, float x, float y, float width, float height) {
        saved.set(batch.getColor());
        float tileW = region.getRegionWidth();
        float tileH = region.getRegionHeight();
        float remaining = width;
        float at = x;
        while (remaining > 0f) {
            float drawW = Math.min(tileW, remaining);
            if (drawW >= tileW - 0.5f) {
                batch.draw(region, at, y, tileW, height);
            } else {
                int texels = Math.max(1, Math.round(drawW));
                TextureRegion part = new TextureRegion(region, 0, 0, texels, region.getRegionHeight());
                batch.draw(part, at, y, drawW, height);
            }
            at += drawW;
            remaining -= drawW;
        }
        batch.setColor(saved);
        if (tileH != height) {
            // Height is the caller's; the strip is drawn at requested height.
        }
    }

    @Override
    public float getLeftWidth() {
        return 0f;
    }

    @Override
    public float getRightWidth() {
        return 0f;
    }

    @Override
    public float getTopHeight() {
        return 0f;
    }

    @Override
    public float getBottomHeight() {
        return 0f;
    }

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
        return region.getRegionWidth();
    }

    @Override
    public float getMinHeight() {
        return region.getRegionHeight();
    }
}
