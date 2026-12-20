package io.github.jvmmw.audio;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-segment RMS loudness of a PCM stream, computed a segment at a time
 * from queued bytes. Pure library-only port: no Java PCM decode feed and
 * no {@code say()}/lip-sync consumer uses it yet.
 *
 * <p>The channel count arrives directly instead of upstream's
 * {@code ChannelConfig} enum, until that enum mapping is ported.
 */
public final class SoundLoudness {

    // OpenMW apps/openmw/mwsound/sounddecoder.hpp:16-21 @ f4bec41
    public enum SampleType {
        UINT8,
        INT16,
        FLOAT32
    }

    private final float samplesPerSec;
    private final int sampleRate;
    private final int channels;
    private final SampleType sampleType;

    // Loudness sample info
    private final List<Float> samples = new ArrayList<>();

    private byte[] queue = new byte[0];
    private int queueSize;

    // OpenMW apps/openmw/mwsound/loudness.hpp:31-37 @ f4bec41
    public SoundLoudness(float samplesPerSecond, int sampleRate, int channels, SampleType type) {
        this.samplesPerSec = samplesPerSecond;
        this.sampleRate = sampleRate;
        this.channels = channels;
        this.sampleType = type;
    }

    // OpenMW apps/openmw/mwsound/loudness.cpp:11-66 @ f4bec41
    public void analyzeLoudness(byte[] data) {
        appendToQueue(data);
        if (queueSize == 0) {
            return;
        }

        int samplesPerSegment = (int) (sampleRate / samplesPerSec);
        int numSamples = bytesToFrames(queueSize, channels, sampleType);
        int advance = framesToBytes(1, channels, sampleType);

        int segment = 0;
        int sample = 0;
        while (segment < numSamples / samplesPerSegment) {
            float sum = 0;
            int samplesAdded = 0;
            while (sample < numSamples && sample < (segment + 1) * samplesPerSegment) {
                // get sample on a scale from -1 to 1
                float value = 0;
                if (sampleType == SampleType.UINT8) {
                    value = ((byte) (queue[sample * advance] ^ 0x80)) / 128f;
                } else if (sampleType == SampleType.INT16) {
                    int offset = sample * advance;
                    // Little-endian signed 16-bit (upstream reinterprets the bytes).
                    value = (short) ((queue[offset] & 0xFF) | (queue[offset + 1] << 8));
                    value /= 32767f;
                } else if (sampleType == SampleType.FLOAT32) {
                    int offset = sample * advance;
                    int bits = (queue[offset] & 0xFF)
                        | ((queue[offset + 1] & 0xFF) << 8)
                        | ((queue[offset + 2] & 0xFF) << 16)
                        | ((queue[offset + 3] & 0xFF) << 24);
                    value = Float.intBitsToFloat(bits);
                    value = Math.max(-1f, Math.min(1f, value)); // Float samples *should* be scaled to [-1,1] already.
                }

                sum += value * value;
                ++samplesAdded;
                ++sample;
            }

            float rms = 0; // root mean square
            if (samplesAdded > 0) {
                rms = (float) Math.sqrt(sum / samplesAdded);
            }
            samples.add(rms);
            ++segment;
        }

        eraseConsumed(sample * advance);
    }

    // OpenMW apps/openmw/mwsound/loudness.cpp:59-66 @ f4bec41
    public float getLoudnessAtTime(float sec) {
        if (samplesPerSec <= 0.0f || samples.isEmpty() || sec < 0.0f) {
            return 0.0f;
        }

        int index = Math.min((int) (sec * samplesPerSec), samples.size() - 1);
        return samples.get(index);
    }

    // OpenMW apps/openmw/mwsound/soundmanagerimp.cpp:1227-1260 @ f4bec41
    // ChannelConfig collapses to the channel count; the sample-type
    // multipliers stay literal.
    private static int framesToBytes(int frames, int channels, SampleType type) {
        frames *= channels;
        switch (type) {
            case UINT8:
                frames *= 1;
                break;
            case INT16:
                frames *= 2;
                break;
            case FLOAT32:
                frames *= 4;
                break;
        }
        return frames;
    }

    // OpenMW apps/openmw/mwsound/soundmanagerimp.cpp:1262-1265 @ f4bec41
    private static int bytesToFrames(int bytes, int channels, SampleType type) {
        return bytes / framesToBytes(1, channels, type);
    }

    private void appendToQueue(byte[] data) {
        if (data.length == 0) {
            return;
        }
        if (queueSize + data.length > queue.length) {
            byte[] grown = new byte[queueSize + data.length];
            System.arraycopy(queue, 0, grown, 0, queueSize);
            queue = grown;
        }
        System.arraycopy(data, 0, queue, queueSize, data.length);
        queueSize += data.length;
    }

    private void eraseConsumed(int consumed) {
        if (consumed == 0) {
            return;
        }
        System.arraycopy(queue, consumed, queue, 0, queueSize - consumed);
        queueSize -= consumed;
    }
}
