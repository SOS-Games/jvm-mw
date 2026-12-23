package io.github.jvmmw.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

import java.util.ArrayList;
import java.util.List;

/**
 * Screenshot-mode batch for layout debugging: textured quads are not
 * drawn; instead every quad's 1px border and center pixel are stroked
 * in the tint it was drawn with. Text glyphs (the float-array draw
 * path) are dropped entirely, so the result is pure widget geometry
 * on whatever clear color the frame used (gray in preview mode).
 */
public final class GeometryBatch extends SpriteBatch {
    private record Rect(float x, float y, float w, float h, Color color) {
    }

    private final List<Rect> rects = new ArrayList<>();
    private SpriteBatch borderBatch;
    private Texture dot;

    @Override
    public void begin() {
        rects.clear();
        super.begin();
    }

    @Override
    public void end() {
        List<Rect> snapshot = new ArrayList<>(rects);
        super.end();
        if (snapshot.isEmpty()) {
            return;
        }
        if (borderBatch == null) {
            borderBatch = new SpriteBatch();
            Pixmap px = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
            px.setColor(Color.WHITE);
            px.fill();
            dot = new Texture(px);
            px.dispose();
        }
        borderBatch.setProjectionMatrix(getProjectionMatrix());
        borderBatch.begin();
        for (Rect r : snapshot) {
            if (r.w() < 2f || r.h() < 2f) {
                continue;
            }
            borderBatch.setColor(r.color());
            // Border: four 1px strips. Center: 1px dot.
            borderBatch.draw(dot, r.x(), r.y() + r.h() - 1f, r.w(), 1f);
            borderBatch.draw(dot, r.x(), r.y(), r.w(), 1f);
            borderBatch.draw(dot, r.x(), r.y(), 1f, r.h());
            borderBatch.draw(dot, r.x() + r.w() - 1f, r.y(), 1f, r.h());
            borderBatch.draw(dot, r.x() + r.w() / 2f - 0.5f, r.y() + r.h() / 2f - 0.5f, 1f, 1f);
        }
        borderBatch.end();
    }

    private void record(float x, float y, float w, float h) {
        if (w > 0f && h > 0f) {
            rects.add(new Rect(x, y, w, h, new Color(getColor())));
        }
    }

    // Texture-region draws: the widget/background/icon path.
    @Override
    public void draw(TextureRegion region, float x, float y) {
        record(x, y, region.getRegionWidth(), region.getRegionHeight());
    }

    @Override
    public void draw(TextureRegion region, float x, float y, float width, float height) {
        record(x, y, width, height);
    }

    @Override
    public void draw(TextureRegion region, float x, float y, float originX, float originY,
            float width, float height, float scaleX, float scaleY, float rotation) {
        record(x, y, width * scaleX, height * scaleY);
    }

    @Override
    public void draw(TextureRegion region, float x, float y, float originX, float originY,
            float width, float height, float scaleX, float scaleY, float rotation, boolean flipX) {
        record(x, y, width * scaleX, height * scaleY);
    }

    // Affine-transform draws carry their own basis; approximate with the
    // translated size when the basis is axis-aligned.
    @Override
    public void draw(TextureRegion region, float x, float y, com.badlogic.gdx.math.Affine2 transform) {
        float w = region.getRegionWidth() * (float) Math.hypot(transform.m00, transform.m10);
        float h = region.getRegionHeight() * (float) Math.hypot(transform.m01, transform.m11);
        record(x + transform.m02, y + transform.m12, w, h);
    }

    // Direct texture draws (custom widgets): same treatment.
    @Override
    public void draw(Texture texture, float x, float y, float width, float height) {
        record(x, y, width, height);
    }

    @Override
    public void draw(Texture texture, float x, float y, int width, int height, int srcX, int srcY) {
        record(x, y, width, height);
    }

    @Override
    public void draw(Texture texture, float x, float y, float originX, float originY,
            float width, float height, float scaleX, float scaleY) {
        record(x, y, width * scaleX, height * scaleY);
    }

    @Override
    public void draw(Texture texture, float x, float y) {
        record(x, y, texture.getWidth(), texture.getHeight());
    }

    @Override
    public void draw(Texture texture, float x, float y, float originX, float originY,
            float width, float height, float scaleX, float scaleY, float rotation,
            int srcX, int srcY, int srcWidth, int srcHeight, boolean flipX, boolean flipY) {
        record(x, y, width * scaleX, height * scaleY);
    }

    @Override
    public void draw(Texture texture, float x, float y, float width, float height,
            int srcX, int srcY, int srcWidth, int srcHeight, boolean flipX, boolean flipY) {
        record(x, y, width, height);
    }

    // Glyph runs and other pre-baked vertex arrays: dropped, so text
    // never becomes border noise in geometry mode.
    @Override
    public void draw(Texture texture, float[] spriteVertices, int offset, int count) {
    }

    /** Free the border pass resources (preview mode only). */
    public void dispose() {
        if (borderBatch != null) {
            borderBatch.dispose();
            borderBatch = null;
        }
        if (dot != null) {
            dot.dispose();
            dot = null;
        }
    }
}
