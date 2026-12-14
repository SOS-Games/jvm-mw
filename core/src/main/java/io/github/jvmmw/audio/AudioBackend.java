package io.github.jvmmw.audio;

/**
 * Playback behind an interface, so the selection logic in {@link AudioBox}
 * can be tested with fakes and no sound device. Production code uses
 * {@link GdxAudioBackend}, built on libGDX {@code Music}.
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

    /** Releases everything the backend cached. Idempotent. */
    void dispose();
}
