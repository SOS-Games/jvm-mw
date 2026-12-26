package io.github.jvmmw.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;

import io.github.jvmmw.resource.TestData;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * libGDX playback. A track still needs it: bytes come from the VFS
 * ({@link TestData#readBytes}, loose files first, then the BSA), are written
 * once to a temp file cached by VFS path, and the {@code Music} plays from
 * there. Temp files live outside the repo and are deleted on dispose.
 * Every failure returns {@code null} so a bad file never crashes the game.
 */
public final class GdxAudioBackend implements AudioBackend {

    private final Map<String, Path> tempByPath = new HashMap<>();
    private final List<Path> tempFiles = new ArrayList<>();
    /** Positional one-shots decoded once by VFS path; disposed with the backend. */
    private final Map<String, com.badlogic.gdx.audio.Sound> soundsByPath = new HashMap<>();
    private Path tempDir;
    private boolean disposed;

    @Override
    public synchronized Voice load(String vfsPath) {
        if (disposed || vfsPath == null || Gdx.audio == null) {
            return null;
        }
        try {
            Path file = tempFileFor(vfsPath);
            com.badlogic.gdx.audio.Music music = Gdx.audio.newMusic(new FileHandle(file.toFile()));
            if (music == null) {
                return null;
            }
            return new GdxVoice(music);
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Fire-and-forget positional play through a cached libGDX
     * {@code Sound} ({@code Gdx.audio.newSound} on the same temp file
     * {@link #load} writes). {@code Sound.play(volume, pitch, pan)}
     * does not clamp and desktop panning only affects mono sounds;
     * values are clamped here (gain [0, 1], pan [-1, 1], pitch
     * [0.5, 2.0]) and the returned source id is dropped: each play
     * obtains its own OpenAL source, so concurrent plays of one
     * cached sound overlap independently, and {@code Sound} has no
     * per-play completion signal to prune on. The cached sound (not
     * the per-play source) is the retained resource and is disposed
     * in {@link #dispose}. Every failure is silent, like {@link #load}.
     */
    @Override
    public synchronized void playPositional(String vfsPath, float gain, float pan, float pitch) {
        if (disposed || vfsPath == null || vfsPath.isEmpty() || Gdx.audio == null) {
            return;
        }
        try {
            com.badlogic.gdx.audio.Sound sound = soundsByPath.get(vfsPath);
            if (sound == null) {
                Path file = tempFileFor(vfsPath);
                sound = Gdx.audio.newSound(new FileHandle(file.toFile()));
                if (sound == null) {
                    return;
                }
                soundsByPath.put(vfsPath, sound);
            }
            sound.play(AudioBackend.clampGain(gain), AudioBackend.clampPitch(pitch),
                AudioBackend.clampPan(pan));
        } catch (Exception ignored) {
            // Missing, undecodable, or no device: stay silent.
        }
    }

    @Override
    public synchronized void dispose() {
        disposed = true;
        for (com.badlogic.gdx.audio.Sound sound : soundsByPath.values()) {
            try {
                sound.dispose();
            } catch (RuntimeException ignored) {
                // Keep disposing the rest.
            }
        }
        soundsByPath.clear();
        for (Path f : tempFiles) {
            try {
                Files.deleteIfExists(f);
            } catch (IOException ignored) {
                // Best effort: the OS reclaims the temp folder eventually.
            }
        }
        tempFiles.clear();
        tempByPath.clear();
        if (tempDir != null) {
            try {
                Files.deleteIfExists(tempDir);
            } catch (IOException ignored) {
                // Folder may still hold a file we could not delete. Fine.
            }
        }
    }

    private Path tempFileFor(String vfsPath) throws IOException {
        Path hit = tempByPath.get(vfsPath);
        if (hit != null && Files.isRegularFile(hit)) {
            return hit;
        }
        if (tempDir == null) {
            tempDir = Files.createTempDirectory("jvmmw-audio");
        }
        String base = MusicSets.displayName(vfsPath)
            .replaceAll("[^A-Za-z0-9._-]", "_");
        Path dest = tempDir.resolve(Integer.toHexString(vfsPath.hashCode()) + "-" + base);
        if (!Files.isRegularFile(dest)) {
            Files.write(dest, TestData.readBytes(vfsPath));
        }
        tempByPath.put(vfsPath, dest);
        tempFiles.add(dest);
        return dest;
    }

    private static final class GdxVoice implements Voice {
        private final com.badlogic.gdx.audio.Music music;
        private boolean disposed;
        /** Last applied gain; {@code Music.setPan} takes pan and gain together. */
        private float volume = 1f;

        GdxVoice(com.badlogic.gdx.audio.Music music) {
            this.music = music;
        }

        @Override
        public void play() {
            if (!disposed) {
                music.play();
            }
        }

        @Override
        public void stop() {
            if (!disposed) {
                music.stop();
            }
        }

        @Override
        public void setVolume(float volume) {
            if (!disposed) {
                this.volume = AudioBackend.clampGain(volume);
                music.setVolume(this.volume);
            }
        }

        @Override
        public void setPan(float pan) {
            if (!disposed) {
                music.setPan(AudioBackend.clampPan(pan), volume);
            }
        }

        // No setPitch override: Music has no pitch input, so the
        // Voice default no-op applies. Pitch reaches audio only
        // through the Sound-based playPositional path above.

        @Override
        public void setLooping(boolean looping) {
            if (!disposed) {
                music.setLooping(looping);
            }
        }

        @Override
        public boolean isPlaying() {
            return !disposed && music.isPlaying();
        }

        @Override
        public void dispose() {
            if (!disposed) {
                disposed = true;
                music.dispose();
            }
        }
    }
}
