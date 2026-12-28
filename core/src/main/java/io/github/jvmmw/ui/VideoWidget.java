package io.github.jvmmw.ui;

import io.github.sosgames.engine.gl.BinkAudio;
import io.github.sosgames.engine.gl.BinkDecoder;
import io.github.sosgames.engine.gl.BinkHeader;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.AudioDevice;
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
 *
 * <p>Track audio (when present) is decoded packet by packet as
 * the matching video frame advances and streamed through a
 * libGDX {@link AudioDevice} loosely synced to the video clock:
 * each decoded frame writes the samples due by that frame's
 * timestamp, excess queued audio beyond one second is dropped,
 * and corrupt packets are skipped. Audio is best-effort: a null
 * or failing {@code Gdx.audio} (headless runs) disables sound
 * without affecting playback.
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
    private BinkAudio audioDecoder;
    private AudioDevice audioDevice;
    private final java.util.ArrayDeque<float[]> audioQueue = new java.util.ArrayDeque<>();
    private int audioQueuePos;
    private long audioQueued;
    private long audioEmitted;
    private float[] audioWriteBuffer = new float[0];

    public VideoWidget() {
        setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.enabled);
    }

    /** Loads (or replaces) the stream and shows its first frame. */
    public void setVideo(byte[] bikBytes, boolean loop) {
        disposeTexture();
        disposeAudio();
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
        startAudio();
        playing = decoder.decodeNext();
        if (playing) {
            onVideoFrameDecoded();
            uploadFrame();
        }
    }

    /** Creates the audio decoder/device for track 0 when present; silent on any failure. */
    private void startAudio() {
        audioDecoder = null;
        audioDevice = null;
        audioQueue.clear();
        audioQueuePos = 0;
        audioQueued = 0;
        audioEmitted = 0;
        if (decoder == null || decoder.header().audioTracks() < 1
                || decoder.header().tracks().isEmpty()) {
            return;
        }
        try {
            audioDecoder = BinkAudio.fromData(data, decoder.header(), 0);
        } catch (RuntimeException e) {
            audioDecoder = null;
            return;
        }
        if (Gdx.audio == null) {
            return;
        }
        try {
            audioDevice = Gdx.audio.newAudioDevice(audioDecoder.sampleRate(),
                audioDecoder.channels() == 1);
        } catch (RuntimeException e) {
            audioDevice = null;
        }
    }

    private void disposeAudio() {
        if (audioDevice != null) {
            try {
                audioDevice.dispose();
            } catch (RuntimeException e) {
                // best-effort device teardown
            }
            audioDevice = null;
        }
        audioDecoder = null;
        audioQueue.clear();
        audioQueuePos = 0;
        audioQueued = 0;
        audioEmitted = 0;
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
        if (audioDevice != null) {
            try {
                if (this.playing) {
                    audioDevice.resume();
                } else {
                    audioDevice.pause();
                }
            } catch (RuntimeException e) {
                // best-effort device control
            }
        }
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
                    disposeAudio();
                    decoder = new BinkDecoder(data);
                    startAudio();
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
            onVideoFrameDecoded();
            uploadFrame();
        }
        if (accumulator > frameInterval * 8) {
            accumulator = 0;
        }
    }

    /**
     * Decodes the just-shown frame's audio packet into the queue
     * and writes the samples due by this frame's timestamp to the
     * audio device: loose sync on the video clock, oldest audio
     * dropped past one second of backlog.
     */
    private void onVideoFrameDecoded() {
        if (audioDecoder == null || decoder == null || audioDevice == null) {
            return;
        }
        int frameIndex = decoder.frameIndex();
        try {
            byte[] packet = BinkHeader.audioPacket(data, decoder.header(), 0, frameIndex);
            if (packet != null) {
                float[] decoded = audioDecoder.decodePacket(packet);
                if (decoded.length > 0) {
                    audioQueue.add(decoded);
                    audioQueued += decoded.length;
                }
            }
        } catch (RuntimeException e) {
            // corrupt audio packet: skip its samples, keep video running
            if (Boolean.getBoolean("bink.debug")) {
                e.printStackTrace();
            }
        }
        long maxQueued = (long) audioDecoder.sampleRate() * audioDecoder.channels();
        while (audioQueued > maxQueued && dropQueued(1)) {
            // dropped samples count as emitted for the sync target
        }
        long framesDecoded = frameIndex + 1L;
        long target = Math.round(framesDecoded * (double) frameInterval
            * audioDecoder.sampleRate() * audioDecoder.channels());
        long want = target - audioEmitted;
        if (want <= 0) {
            return;
        }
        int toWrite = (int) Math.min(want, audioQueued);
        if (toWrite <= 0) {
            return;
        }
        if (audioWriteBuffer.length < toWrite) {
            audioWriteBuffer = new float[toWrite];
        }
        int copied = 0;
        while (copied < toWrite) {
            float[] head = audioQueue.peek();
            int take = Math.min(toWrite - copied, head.length - audioQueuePos);
            System.arraycopy(head, audioQueuePos, audioWriteBuffer, copied, take);
            copied += take;
            audioQueuePos += take;
            if (audioQueuePos >= head.length) {
                audioQueue.poll();
                audioQueuePos = 0;
            }
        }
        audioQueued -= toWrite;
        audioEmitted += toWrite;
        try {
            audioDevice.writeSamples(audioWriteBuffer, 0, toWrite);
        } catch (RuntimeException e) {
            audioDevice = null;
        }
    }

    /** Drops the oldest queued sample; true while a sample was dropped. */
    private boolean dropQueued(int samples) {
        float[] head = audioQueue.peek();
        if (head == null) {
            return false;
        }
        int drop = Math.min(samples, head.length - audioQueuePos);
        audioQueuePos += drop;
        audioQueued -= drop;
        audioEmitted += drop;
        if (audioQueuePos >= head.length) {
            audioQueue.poll();
            audioQueuePos = 0;
        }
        return drop > 0;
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

    /** Releases the GPU texture, pixmap, and audio device. */
    public void dispose() {
        disposeTexture();
        disposeAudio();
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
