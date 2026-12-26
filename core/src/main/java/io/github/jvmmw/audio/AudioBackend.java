package io.github.jvmmw.audio;

/**
 * Playback behind an interface, so the selection logic in {@link AudioBox}
 * can be tested with fakes and no sound device. Production code uses
 * {@link GdxAudioBackend}, built on libGDX {@code Music} for tracks
 * and loops and on {@code Sound} for positional one-shots.
 *
 * <p>One {@link Voice} is one loaded track or loop. The owner disposes a
 * voice when it retires it. Loading must never throw: a missing or corrupt
 * file returns {@code null} and is skipped silently.
 */
public interface AudioBackend {

    /** One playable track or ambient loop. */
    interface Voice {
        void play();

        void stop();

        void setVolume(float volume);

        void setLooping(boolean looping);

        /**
         * Stereo pan in [-1, 1] (-1 full left, +1 full right). Default
         * no-op for backends whose player cannot pan per voice; the
         * production {@code Music} voice overrides it.
         */
        default void setPan(float pan) {
        }

        /**
         * Pitch multiplier in [0.5, 2.0] (1 is the recorded speed).
         * Default no-op: {@code Music} has no pitch input, so only
         * {@code Sound}-based voices can honor it.
         */
        default void setPitch(float pitch) {
        }

        boolean isPlaying();

        /** Release the underlying player. The voice must not be used after this. */
        void dispose();
    }

    /**
     * Loads the track at a VFS path and returns a ready-to-play voice.
     *
     * @return a voice, or {@code null} when the file is missing, undecodable,
     *         or no audio device exists. Never throws.
     */
    Voice load(String vfsPath);

    /**
     * Plays one short sound at the given gain, pan and pitch, without
     * handing back a voice to retain or prune. {@code gain} is in
     * [0, 1], {@code pan} in [-1, 1] (+1 full right), {@code pitch} is
     * a multiplier in [0.5, 2.0] (1 is the recorded speed); callers
     * clamp, implementations clamp again defensively.
     *
     * <p>Fire-and-forget by design: the production backend plays
     * through a cached libGDX {@code Sound}, whose concurrent plays
     * are independent sources and which exposes no completion signal,
     * so there is nothing to retain until the sound ends. This
     * default exists for simple backends and test fakes: it loads a
     * voice, applies gain/pan/pitch, plays, and disposes it at once,
     * which is only correct for voices that render from memory in
     * {@code play()}. A backend whose voices stream (like the
     * production {@code Music} voices) must override this instead of
     * inheriting the dispose-after-play. Never throws: a missing or
     * undecodable file is silent, exactly like {@link #load}.
     */
    default void playPositional(String vfsPath, float gain, float pan, float pitch) {
        if (vfsPath == null || vfsPath.isEmpty()) {
            return;
        }
        Voice voice;
        try {
            voice = load(vfsPath);
        } catch (RuntimeException ignored) {
            return;
        }
        if (voice == null) {
            return;
        }
        try {
            voice.setLooping(false);
            voice.setVolume(clampGain(gain));
            voice.setPan(clampPan(pan));
            voice.setPitch(clampPitch(pitch));
            voice.play();
        } catch (RuntimeException ignored) {
            // A failed play leaves nothing audible; still dispose below.
        } finally {
            try {
                voice.dispose();
            } catch (RuntimeException ignored) {
                // Disposal is best effort.
            }
        }
    }

    /** Gain in [0, 1]; non-finite reads as silence. */
    static float clampGain(float gain) {
        return Float.isFinite(gain) ? Math.max(0f, Math.min(1f, gain)) : 0f;
    }

    /** Pan in [-1, 1]; non-finite reads as center. */
    static float clampPan(float pan) {
        return Float.isFinite(pan) ? Math.max(-1f, Math.min(1f, pan)) : 0f;
    }

    /** Pitch in the libGDX {@code Sound} range [0.5, 2.0]; non-finite or non-positive reads as 1. */
    static float clampPitch(float pitch) {
        if (!Float.isFinite(pitch) || pitch <= 0f) {
            return 1f;
        }
        return Math.max(0.5f, Math.min(2f, pitch));
    }

    /** Releases everything the backend cached. Idempotent. */
    void dispose();
}
