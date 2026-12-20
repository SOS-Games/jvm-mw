package io.github.jvmmw.audio;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Hand-computed RMS cases for {@link SoundLoudness}: OpenMW has no
 * loudness unit tests at f4bec41, so every expected value below is
 * worked out in the comments from loudness.cpp:11-66.
 *
 * <p>Unless noted otherwise the analyzer is mono at
 * {@code samplesPerSec = 10} and {@code sampleRate = 100}, so
 * {@code samplesPerSegment = (int) (100 / 10) = 10} frames per segment
 * (loudness.cpp:17) and loudness index 0 covers t in [0, 0.1).
 */
class SoundLoudnessTest {

    private static SoundLoudness int16Mono() {
        return new SoundLoudness(10f, 100, 1, SoundLoudness.SampleType.INT16);
    }

    private static byte[] int16Le(int... values) {
        ByteBuffer buffer = ByteBuffer.allocate(values.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (int value : values) {
            buffer.putShort((short) value);
        }
        return buffer.array();
    }

    private static int[] filled(int value, int count) {
        int[] values = new int[count];
        Arrays.fill(values, value);
        return values;
    }

    private static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] part : parts) {
            total += part.length;
        }
        byte[] joined = new byte[total];
        int offset = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, joined, offset, part.length);
            offset += part.length;
        }
        return joined;
    }

    @Test
    void int16SilenceHasZeroRms() {
        // 10 frames of 0: value 0 / 32767 = 0, sum 0, rms sqrt(0 / 10) = 0.
        SoundLoudness loudness = int16Mono();
        loudness.analyzeLoudness(int16Le(filled(0, 10)));
        assertEquals(0f, loudness.getLoudnessAtTime(0f), 0.000001f);
    }

    @Test
    void int16FullScaleHasUnitRms() {
        // 10 frames of 32767: value 32767 / 32767 = 1, sum 10, rms sqrt(10 / 10) = 1.
        SoundLoudness loudness = int16Mono();
        loudness.analyzeLoudness(int16Le(filled(32767, 10)));
        assertEquals(1f, loudness.getLoudnessAtTime(0f), 0.000001f);

        // -32767 squares the same: value -1, rms 1.
        SoundLoudness negative = int16Mono();
        negative.analyzeLoudness(int16Le(filled(-32767, 10)));
        assertEquals(1f, negative.getLoudnessAtTime(0f), 0.000001f);
    }

    @Test
    void int16HalfFullSegmentRmsIsSqrtHalf() {
        // 5 frames at 1.0 and 5 at 0.0: sum 5, rms sqrt(5 / 10) = sqrt(0.5).
        SoundLoudness loudness = int16Mono();
        loudness.analyzeLoudness(concat(int16Le(filled(32767, 5)), int16Le(filled(0, 5))));
        assertEquals(0.7071068f, loudness.getLoudnessAtTime(0f), 0.000001f);
    }

    @Test
    void uint8CenterIsZeroAndExtremesNearUnit() {
        // Unsigned 128: (byte) (0x80 ^ 0x80) = 0, value 0 / 128 = 0, rms 0.
        SoundLoudness center = new SoundLoudness(10f, 100, 1, SoundLoudness.SampleType.UINT8);
        byte[] centered = new byte[10];
        Arrays.fill(centered, (byte) 0x80);
        center.analyzeLoudness(centered);
        assertEquals(0f, center.getLoudnessAtTime(0f), 0.000001f);

        // Unsigned 255: (byte) (0xFF ^ 0x80) = 127, value 127 / 128 = 0.9921875, rms that.
        SoundLoudness loud = new SoundLoudness(10f, 100, 1, SoundLoudness.SampleType.UINT8);
        byte[] maxed = new byte[10];
        Arrays.fill(maxed, (byte) 0xFF);
        loud.analyzeLoudness(maxed);
        assertEquals(0.9921875f, loud.getLoudnessAtTime(0f), 0.000001f);

        // Unsigned 0: (byte) (0x00 ^ 0x80) = -128, value -128 / 128 = -1, rms 1.
        SoundLoudness quiet = new SoundLoudness(10f, 100, 1, SoundLoudness.SampleType.UINT8);
        quiet.analyzeLoudness(new byte[10]);
        assertEquals(1f, quiet.getLoudnessAtTime(0f), 0.000001f);
    }

    @Test
    void float32HalfAndClampedFullScale() {
        // 10 floats of 0.5: sum 10 * 0.25 = 2.5, rms sqrt(2.5 / 10) = 0.5.
        SoundLoudness half = new SoundLoudness(10f, 100, 1, SoundLoudness.SampleType.FLOAT32);
        half.analyzeLoudness(floatLe(0.5f, 10));
        assertEquals(0.5f, half.getLoudnessAtTime(0f), 0.000001f);

        // 10 floats of 2.0 clamp to 1 (loudness.cpp:41): sum 10, rms 1.
        SoundLoudness clamped = new SoundLoudness(10f, 100, 1, SoundLoudness.SampleType.FLOAT32);
        clamped.analyzeLoudness(floatLe(2.0f, 10));
        assertEquals(1f, clamped.getLoudnessAtTime(0f), 0.000001f);

        // 10 floats of -2.0 clamp to -1: rms 1.
        SoundLoudness clampedNegative = new SoundLoudness(10f, 100, 1, SoundLoudness.SampleType.FLOAT32);
        clampedNegative.analyzeLoudness(floatLe(-2.0f, 10));
        assertEquals(1f, clampedNegative.getLoudnessAtTime(0f), 0.000001f);
    }

    private static byte[] floatLe(float value, int count) {
        ByteBuffer buffer = ByteBuffer.allocate(count * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < count; i++) {
            buffer.putFloat(value);
        }
        return buffer.array();
    }

    @Test
    void stereoReadsOnlyTheFirstChannel() {
        // advance = 2 channels * 2 bytes = 4 (loudness.cpp:19): only
        // offsets 0, 4, 8, ... are read. First channel 32767, second 0:
        // rms sqrt(10 * 1 * 1 / 10) = 1.
        SoundLoudness loudness = new SoundLoudness(10f, 100, 2, SoundLoudness.SampleType.INT16);
        byte[] frames = new byte[10 * 4];
        ByteBuffer buffer = ByteBuffer.wrap(frames).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < 10; i++) {
            buffer.putShort((short) 32767);
            buffer.putShort((short) 0);
        }
        loudness.analyzeLoudness(frames);
        assertEquals(1f, loudness.getLoudnessAtTime(0f), 0.000001f);

        // First channel 0, second 32767: every read value is 0, rms 0.
        SoundLoudness swapped = new SoundLoudness(10f, 100, 2, SoundLoudness.SampleType.INT16);
        ByteBuffer swappedBuffer = ByteBuffer.wrap(frames).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < 10; i++) {
            swappedBuffer.putShort((short) 0);
            swappedBuffer.putShort((short) 32767);
        }
        swapped.analyzeLoudness(frames);
        assertEquals(0f, swapped.getLoudnessAtTime(0f), 0.000001f);
    }

    @Test
    void partialSegmentRemainderIsCarriedAcrossCalls() {
        SoundLoudness loudness = int16Mono();

        // 6 full-scale frames: 6 / 10 = 0 whole segments, nothing consumed.
        loudness.analyzeLoudness(int16Le(filled(32767, 6)));
        assertEquals(0f, loudness.getLoudnessAtTime(0f), 0.000001f);

        // 6 more: 12 queued, 1 segment of 10 at 1.0 -> rms 1; 2 frames remain.
        loudness.analyzeLoudness(int16Le(filled(32767, 6)));
        assertEquals(1f, loudness.getLoudnessAtTime(0f), 0.000001f);

        // 8 silent frames complete the carried 2: sum 2 * 1 = 2,
        // rms sqrt(2 / 10) = sqrt(0.2) at index 1.
        loudness.analyzeLoudness(int16Le(filled(0, 8)));
        assertEquals(0.4472136f, loudness.getLoudnessAtTime(0.1f), 0.000001f);
    }

    @Test
    void partialFrameByteIsCarriedAcrossCalls() {
        SoundLoudness loudness = int16Mono();

        // 10 silent frames plus the low byte (0xFF) of a 32767 frame:
        // 21 bytes -> 10 whole frames, the stray byte stays queued (:56).
        loudness.analyzeLoudness(concat(int16Le(filled(0, 10)), new byte[] {(byte) 0xFF}));
        assertEquals(0f, loudness.getLoudnessAtTime(0f), 0.000001f);

        // 0x7F completes the queued byte into 32767; 9 silent frames follow:
        // sum 1, rms sqrt(1 / 10) at index 1.
        loudness.analyzeLoudness(concat(new byte[] {0x7F}, int16Le(filled(0, 9))));
        assertEquals(0.3162278f, loudness.getLoudnessAtTime(0.1f), 0.000001f);
    }

    @Test
    void getLoudnessAtTimeClampsIndexAndRejectsNegativeTime() {
        SoundLoudness loudness = int16Mono();
        // Segment 0: all 1.0 -> rms 1. Segment 1: all 0 -> rms 0.
        loudness.analyzeLoudness(int16Le(filled(32767, 10)));
        loudness.analyzeLoudness(int16Le(filled(0, 10)));

        assertEquals(0f, loudness.getLoudnessAtTime(-1f), 0.000001f);
        assertEquals(1f, loudness.getLoudnessAtTime(0f), 0.000001f);
        // (int) (0.05 * 10) = 0; (int) (0.15 * 10) = 1.
        assertEquals(1f, loudness.getLoudnessAtTime(0.05f), 0.000001f);
        assertEquals(0f, loudness.getLoudnessAtTime(0.15f), 0.000001f);
        // Index clamps to the last sample (loudness.cpp:64).
        assertEquals(0f, loudness.getLoudnessAtTime(100f), 0.000001f);
    }

    @Test
    void getLoudnessAtTimeIsZeroWhenEmptyOrRateNotPositive() {
        SoundLoudness empty = int16Mono();
        assertEquals(0f, empty.getLoudnessAtTime(0f), 0.000001f);
        empty.analyzeLoudness(new byte[0]);
        assertEquals(0f, empty.getLoudnessAtTime(0f), 0.000001f);

        SoundLoudness zeroRate = new SoundLoudness(0f, 100, 1, SoundLoudness.SampleType.INT16);
        assertEquals(0f, zeroRate.getLoudnessAtTime(1f), 0.000001f);

        SoundLoudness negativeRate = new SoundLoudness(-5f, 100, 1, SoundLoudness.SampleType.INT16);
        assertEquals(0f, negativeRate.getLoudnessAtTime(1f), 0.000001f);
    }
}
