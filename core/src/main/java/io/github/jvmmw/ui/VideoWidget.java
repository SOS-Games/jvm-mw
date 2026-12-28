package io.github.jvmmw.ui;

import io.github.sosgames.engine.gl.BinkDecoder;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;

/**
 * Plays a Bink video file as an actor texture: decodes frames on
 * the act clock at the stream frame rate, converts YUV420 to RGB
 * (BT.601 limited range), and uploads into a persistent texture.
 * Missing or undecodable data leaves the actor transparent.
 * Looping restarts the stream; a finished non-looping stream
 * fires {@link #setOnFinished(Runnable)} once.
 */
public final class VideoWidget extends Actor {
    private byte[] data;
    private BinkDecoder decoder;
    private Pixmap pixmap;
    private Texture texture;
    private float frameInterval = 1f / 24f;
    private double accumulator;
    private boolean playing;
    private boolean loop;
    private boolean finishedFired;
    private Runnable onFinished;

    public VideoWidget() {
        setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.enabled);
    }

    /** Loads (or replaces) the stream and shows its first frame. */
    public void setVideo(byte[] bikBytes, boolean loop) {
        disposeTexture();
        this.data = bikBytes;
        this.loop = loop;
        this.finishedFired = false;
        this.accumulator = 0;
        try {
            decoder = new BinkDecoder(bikBytes);
        } catch (RuntimeException e) {
            decoder = null;
            playing = false;
            return;
        }
        int num = decoder.header().fpsNumerator();
        int den = decoder.header().fpsDenominator();
        if (num > 0 && den > 0) {
            frameInterval = (float) den / num;
        }
        playing = decoder.decodeNext();
        if (playing) {
            uploadFrame();
        }
    }

    public void setOnFinished(Runnable onFinished) {
        this.onFinished = onFinished;
    }

    public boolean isPlaying() {
        return playing && decoder != null;
    }

    /** Freezes on the current frame (preview captures). */
    public void setPlaying(boolean playing) {
        this.playing = playing && decoder != null;
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        if (!isPlaying()) {
            return;
        }
        accumulator += delta;
        int steps = 0;
        while (accumulator >= frameInterval && steps < 8) {
            accumulator -= frameInterval;
            steps++;
            if (!decoder.decodeNext()) {
                if (loop) {
                    decoder = new BinkDecoder(data);
                    if (!decoder.decodeNext()) {
                        playing = false;
                        break;
                    }
                } else {
                    playing = false;
                    if (!finishedFired) {
                        finishedFired = true;
                        if (onFinished != null) {
                            onFinished.run();
                        }
                    }
                    break;
                }
            }
            uploadFrame();
        }
        if (accumulator > frameInterval * 8) {
            accumulator = 0;
        }
    }

    private void uploadFrame() {
        BinkDecoder.Frame frame = decoder.frame();
        if (frame == null) {
            return;
        }
        if (pixmap == null || pixmap.getWidth() != frame.width() || pixmap.getHeight() != frame.height()) {
            disposeTexture();
            pixmap = new Pixmap(frame.width(), frame.height(), Pixmap.Format.RGBA8888);
            texture = new Texture(pixmap);
        }
        java.nio.ByteBuffer pixels = pixmap.getPixels();
        pixels.clear();
        int w = frame.width();
        int h = frame.height();
        int cw = w / 2;
        byte[] y = frame.y();
        byte[] cb = frame.cb();
        byte[] cr = frame.cr();
        for (int sy = 0; sy < h; sy++) {
            int srcY = sy;
            int yRow = srcY * w;
            int cRow = (srcY / 2) * cw;
            for (int x = 0; x < w; x++) {
                int c = y[yRow + x] & 0xFF;
                int u = (cb[cRow + (x / 2)] & 0xFF) - 128;
                int v = (cr[cRow + (x / 2)] & 0xFF) - 128;
                float yy = Math.max(0, c - 16) * 1.164f;
                int r = clamp((int) (yy + 1.596f * v));
                int g = clamp((int) (yy - 0.392f * u - 0.813f * v));
                int b = clamp((int) (yy + 2.017f * u));
                pixels.put((byte) r);
                pixels.put((byte) g);
                pixels.put((byte) b);
                pixels.put((byte) 255);
            }
        }
        pixels.rewind();
        texture.bind();
        Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, w, h,
            GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, pixels);
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : Math.min(255, v);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        if (texture != null) {
            batch.draw(texture, getX(), getY(), getWidth(), getHeight());
        }
    }

    /** Releases the GPU texture and pixmap. */
    public void dispose() {
        disposeTexture();
        playing = false;
    }

    private void disposeTexture() {
        if (texture != null) {
            texture.dispose();
            texture = null;
        }
        if (pixmap != null) {
            pixmap.dispose();
            pixmap = null;
        }
    }
}
