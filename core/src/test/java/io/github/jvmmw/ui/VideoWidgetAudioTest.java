package io.github.jvmmw.ui;

import io.github.sosgames.engine.gl.BinkBundle;
import io.github.sosgames.engine.gl.BinkHeader;
import io.github.sosgames.engine.ui.UiTestSupport;

import com.badlogic.gdx.Audio;
import com.badlogic.gdx.Gdx;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * VideoWidget audio wiring: a synthetic file with one silent
 * stereo track plays through the headless audio device, pause
 * toggles the device, and a null {@code Gdx.audio} (headless
 * without sound) never breaks playback.
 */
class VideoWidgetAudioTest {

    /** LSB-first bit writer emitting little-endian 32-bit words. */
    private static final class BitWriter {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();
        private long bits;
        private int count;

        void put(long value, int n) {
            bits |= value << count;
            count += n;
            while (count >= 32) {
                int word = (int) bits;
                out.write(word);
                out.write(word >> 8);
                out.write(word >> 16);
                out.write(word >> 24);
                bits >>>= 32;
                count -= 32;
            }
        }

        byte[] bytes() {
            byte[] flushed = out.toByteArray();
            if (count == 0) {
                return flushed;
            }
            int word = (int) bits;
            byte[] all = new byte[flushed.length + 4];
            System.arraycopy(flushed, 0, all, 0, flushed.length);
            int at = flushed.length;
            all[at] = (byte) word;
            all[at + 1] = (byte) (word >> 8);
            all[at + 2] = (byte) (word >> 16);
            all[at + 3] = (byte) (word >> 24);
            return all;
        }
    }

    /** One plane of reference-free skip blocks for a bw x bh plane. */
    private static byte[] skipPlane(int bw, int bh, int alignedW) {
        BitWriter w = new BitWriter();
        for (int t = 0; t < 23; t++) {
            w.put(0, 4); // raw trees
        }
        for (int row = 0; row < bh; row++) {
            if (row == 0) {
                w.put(bw, BinkBundle.lenBitsFor(alignedW >> 3)); // types count (first row only)
                w.put(0, 1); // no fill
                for (int i = 0; i < bw; i++) {
                    w.put(0, 4); // symbol 0 = SKIP (raw tree)
                }
                w.put(0, BinkBundle.lenBitsFor(alignedW >> 4)); // sub dead
                w.put(0, BinkBundle.lenBitsFor(bw * 64)); // colours dead
                w.put(0, BinkBundle.lenBitsFor(bw << 3)); // patterns dead
                w.put(0, BinkBundle.lenBitsFor(alignedW >> 3)); // x dead
                w.put(0, BinkBundle.lenBitsFor(alignedW >> 3)); // y dead
                w.put(0, BinkBundle.lenBitsFor(alignedW >> 3)); // intra dead
                w.put(0, BinkBundle.lenBitsFor(alignedW >> 3)); // inter dead
                w.put(0, BinkBundle.lenBitsFor(bw * 48)); // runs dead
            } else {
                w.put(0, BinkBundle.lenBitsFor(alignedW >> 3)); // types now dead
            }
        }
        return w.bytes();
    }

    /**
     * One RDFT stereo block of silent coefficients at 44100 Hz
     * (frame length 4096 interleaved, 25 quantizer bands):
     * decodes to a full block of zero samples so the widget's
     * queue-and-write path runs against the audio device.
     */
    private static byte[] silentAudioPacket() {
        BitWriter w = new BitWriter();
        w.put(0, 32); // decoded-size word (value unused by the decoder)
        w.put(0, 29); // get_float coeffs[0]
        w.put(0, 29); // get_float coeffs[1]
        w.put(0, 25 * 8); // quantizer indices
        for (int i = 2; i < 4096; i += 8) {
            w.put(0, 1); // short run
            w.put(0, 4); // width 0: skip
        }
        return w.bytes();
    }

    /** 16x16, two frames; frame 0 carries a silent-coefficient audio packet, frame 1 is silent. */
    private static byte[] syntheticFile() {
        ByteArrayOutputStream video = new ByteArrayOutputStream();
        video.write(new byte[4], 0, 4); // luma plane size word (skipped)
        writeAll(video, skipPlane(2, 2, 16)); // Y
        writeAll(video, skipPlane(1, 1, 8)); // Cr (stream) -> cb slot
        writeAll(video, skipPlane(1, 1, 8)); // Cb (stream) -> cr slot
        byte[] videoBytes = video.toByteArray();
        byte[] audio = silentAudioPacket();

        ByteArrayOutputStream frame0Out = new ByteArrayOutputStream();
        ByteBuffer sizeWord = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN);
        sizeWord.putInt(audio.length);
        writeAll(frame0Out, sizeWord.array());
        writeAll(frame0Out, audio);
        writeAll(frame0Out, videoBytes);
        if ((frame0Out.size() & 1) != 0) {
            frame0Out.write(0); // pad to even length for the next key-bit offset
        }
        byte[] frame0 = frame0Out.toByteArray();

        ByteArrayOutputStream frame1Out = new ByteArrayOutputStream();
        ByteBuffer silentWord = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN);
        silentWord.putInt(0); // silent audio track
        writeAll(frame1Out, silentWord.array());
        writeAll(frame1Out, videoBytes);
        if ((frame1Out.size() & 1) != 0) {
            frame1Out.write(0);
        }
        byte[] frame1 = frame1Out.toByteArray();

        int indexAt = BinkHeader.FIXED_BYTES + 12;
        int firstFrame = indexAt + 3 * 4;
        int total = firstFrame + frame0.length + frame1.length;
        ByteBuffer buf = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("BIKi".getBytes(StandardCharsets.US_ASCII));
        buf.putInt(total - 8);
        buf.putInt(2);
        buf.putInt(frame0.length);
        buf.putInt(2);
        buf.putInt(16);
        buf.putInt(16);
        buf.putInt(24);
        buf.putInt(1);
        buf.putInt(0);
        buf.putInt(1); // audio tracks
        buf.putInt(1000); // largest packet
        buf.putShort((short) 44100);
        buf.putShort((short) 0x6000); // 16-bit + stereo, RDFT
        buf.putInt(0); // track id
        buf.putInt(indexAt, firstFrame | 1);
        buf.putInt(indexAt + 4, firstFrame + frame0.length);
        buf.putInt(indexAt + 8, total);
        buf.position(firstFrame);
        buf.put(frame0);
        buf.put(frame1);
        return buf.array();
    }

    private static void writeAll(ByteArrayOutputStream out, byte[] bytes) {
        out.write(bytes, 0, bytes.length);
    }

    @Test
    void playsSilentTrackToFinish() {
        UiTestSupport.initGdx();
        VideoWidget widget = new VideoWidget();
        AtomicBoolean finished = new AtomicBoolean();
        widget.setOnFinished(() -> finished.set(true));
        widget.setVideo(syntheticFile(), false);
        assertTrue(widget.isPlaying(), "silent-track file should start playing");
        widget.setPlaying(false);
        widget.act(1f);
        assertFalse(finished.get(), "paused widget must not advance");
        widget.setPlaying(true);
        widget.act(1f / 24f);
        widget.act(1f / 24f);
        assertTrue(finished.get(), "finished callback should fire at stream end");
        assertFalse(widget.isPlaying());
        widget.dispose();
    }

    @Test
    void playsWithNullAudioDevice() {
        UiTestSupport.initGdx();
        Audio saved = Gdx.audio;
        Gdx.audio = null;
        try {
            VideoWidget widget = new VideoWidget();
            widget.setVideo(syntheticFile(), true);
            assertTrue(widget.isPlaying(), "null audio must not block playback");
            widget.act(0.05f);
            widget.setPlaying(false);
            widget.setPlaying(true);
            widget.dispose();
        } finally {
            Gdx.audio = saved;
        }
    }
}
