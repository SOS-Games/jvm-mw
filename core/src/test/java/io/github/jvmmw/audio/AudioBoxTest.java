package io.github.jvmmw.audio;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The {@link AudioBox} state machine against fakes. No sound device, no
 * game data: the fake backend records loads and plays, and tests flip a
 * voice to not-playing to simulate a track ending.
 */
class AudioBoxTest {

    private static final List<String> FILES = List.of(
        "music/explore/mx_explore_1.mp3",
        "music/explore/mx_explore_2.mp3",
        "music/bitter-coast/theme.mp3",
        "sound/fx/envrn/wind_lt.wav",
        "sound/fx/envrn/swamp01.wav",
        "sound/fx/envrn/undrwatr.wav");

    static final class FakeVoice implements AudioBackend.Voice {
        final String path;
        final FakeBackend backend;
        boolean playing;
        boolean looping;
        boolean stopped;
        boolean disposed;
        float volume;

        FakeVoice(String path, FakeBackend backend) {
            this.path = path;
            this.backend = backend;
        }

        @Override public void play() {
            if (!backend.neverPlay.contains(path)) {
                playing = true;
            }
        }
        @Override public void stop() { playing = false; stopped = true; }
        @Override public void setVolume(float v) { volume = v; }
        @Override public void setLooping(boolean l) { looping = l; }
        @Override public boolean isPlaying() { return playing && !disposed; }
        @Override public void dispose() { disposed = true; playing = false; }
    }

    static final class FakeBackend implements AudioBackend {
        final List<String> attempts = new ArrayList<>();
        final List<FakeVoice> voices = new ArrayList<>();
        final Set<String> failPaths = new HashSet<>();
        final Set<String> neverPlay = new HashSet<>();
        boolean failAll;
        boolean disposed;

        @Override public Voice load(String vfsPath) {
            attempts.add(vfsPath);
            if (failAll || failPaths.contains(vfsPath)) {
                return null;
            }
            FakeVoice v = new FakeVoice(vfsPath, this);
            voices.add(v);
            return v;
        }

        @Override public void dispose() { disposed = true; }

        FakeVoice lastVoiceFor(String path) {
            for (int i = voices.size() - 1; i >= 0; i--) {
                if (voices.get(i).path.equals(path)) {
                    return voices.get(i);
                }
            }
            return null;
        }

        long musicAttempts() {
            return attempts.stream().filter(p -> p.startsWith("music/")).count();
        }
    }

    private static AudioBox box(FakeBackend backend) {
        AudioBox box = new AudioBox(backend, () -> FILES, new Random(1234));
        box.setMusicVolume(1f);
        box.setAmbientVolume(0.5f);
        return box;
    }

    private static void settle(AudioBox box, String region) {
        for (int i = 0; i < 5; i++) {
            box.update(region, false, false, 0.5f);
        }
    }

    @Test
    void startsMusicOutdoorsWithAmbientLoop() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.update("Bitter Coast", false, false, 0.1f);
        assertEquals("theme.mp3", box.currentTrack());
        assertEquals("swamp01.wav", box.currentAmbience());
        FakeVoice amb = backend.lastVoiceFor("sound/fx/envrn/swamp01.wav");
        assertTrue(amb.looping);
        assertTrue(amb.playing);
        settle(box, "Bitter Coast");
        assertEquals(1f, backend.lastVoiceFor("music/bitter-coast/theme.mp3").volume, 0.001f);
        assertEquals(0.5f, amb.volume, 0.001f);
        box.dispose();
    }

    @Test
    void sameExploreSetRegionChangeDoesNotRestartTrack() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.update("Ascadian Isles", false, false, 0.1f);
        settle(box, "Ascadian Isles");
        String track = box.currentTrack();
        long loads = backend.musicAttempts();
        box.update("Molag Amur", false, false, 0.1f);
        box.update("Molag Amur", false, false, 0.5f);
        assertEquals(track, box.currentTrack());
        assertEquals(loads, backend.musicAttempts());
        box.dispose();
    }

    @Test
    void regionBorderCrossfadesToNewSet() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.update("Ascadian Isles", false, false, 0.1f);
        settle(box, "Ascadian Isles");
        String oldTrack = box.currentTrack();
        FakeVoice oldVoice = backend.voices.stream()
            .filter(v -> v.path.endsWith(oldTrack)).findFirst().orElseThrow();

        box.update("Bitter Coast", false, false, 0.1f);
        assertEquals("theme.mp3", box.currentTrack());
        assertFalse(oldVoice.disposed, "old track must still be fading out");
        assertTrue(oldVoice.playing);

        for (int i = 0; i < 6; i++) {
            box.update("Bitter Coast", false, false, 0.5f);
        }
        assertTrue(oldVoice.disposed);
        assertEquals(1f, backend.lastVoiceFor("music/bitter-coast/theme.mp3").volume, 0.001f);
        box.dispose();
    }

    @Test
    void interiorFadesMusicOutAndStopsAmbient() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.update("Ascadian Isles", false, false, 0.1f);
        settle(box, "Ascadian Isles");
        String track = box.currentTrack();
        FakeVoice amb = backend.lastVoiceFor("sound/fx/envrn/wind_lt.wav");

        box.update("Ascadian Isles", true, false, 0.1f);
        assertEquals("-", box.currentAmbience());
        assertTrue(amb.disposed);
        assertEquals(track, box.currentTrack(), "fading-out track is still the audible one");

        for (int i = 0; i < 4; i++) {
            box.update("Ascadian Isles", true, false, 0.5f);
        }
        assertEquals("-", box.currentTrack());

        box.update("Ascadian Isles", false, false, 0.1f);
        assertNotEquals("-", box.currentTrack());
        box.dispose();
    }

    @Test
    void trackEndWaitsGapThenPlaysDifferentTrack() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.update("Ascadian Isles", false, false, 0.1f);
        settle(box, "Ascadian Isles");
        String first = box.currentTrack();
        FakeVoice voice = backend.voices.stream()
            .filter(v -> v.path.endsWith(first)).findFirst().orElseThrow();
        voice.playing = false;

        box.update("Ascadian Isles", false, false, 0.1f);
        assertEquals("-", box.currentTrack());
        box.update("Ascadian Isles", false, false, 1f);
        assertEquals("-", box.currentTrack(), "gap has not elapsed yet");

        box.update("Ascadian Isles", false, false, 1.5f);
        assertNotEquals("-", box.currentTrack());
        assertNotEquals(first, box.currentTrack());
        box.dispose();
    }

    @Test
    void disabledMusicStaysSilentUntilEnabled() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.setMusicEnabled(false);
        box.update("Ascadian Isles", false, false, 0.5f);
        box.update("Ascadian Isles", false, false, 0.5f);
        assertEquals("-", box.currentTrack());
        assertEquals("-", box.currentAmbience());
        assertEquals(0, backend.attempts.size());

        box.setMusicEnabled(true);
        box.update("Ascadian Isles", false, false, 0.1f);
        assertNotEquals("-", box.currentTrack());
        box.dispose();
    }

    @Test
    void zeroMusicVolumeIsSilent() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.setMusicVolume(0f);
        box.update("Ascadian Isles", false, false, 0.5f);
        assertEquals("-", box.currentTrack());
        assertEquals(0, backend.musicAttempts());
        box.dispose();
    }

    @Test
    void missingFilesAreSkippedSilentlyWithoutRetrySpam() {
        FakeBackend backend = new FakeBackend();
        backend.failAll = true;
        AudioBox box = box(backend);
        for (int i = 0; i < 30; i++) {
            box.update("Ascadian Isles", false, false, 0.5f);
        }
        assertEquals("-", box.currentTrack());
        assertEquals("-", box.currentAmbience());
        assertEquals(3, backend.attempts.size(),
            "two explore tracks plus one ambient, then no per-frame retries");
        box.dispose();
    }

    @Test
    void corruptTrackFallsThroughToNextCandidate() {
        FakeBackend backend = new FakeBackend();
        backend.failPaths.add("music/explore/mx_explore_1.mp3");
        backend.failPaths.add("music/explore/mx_explore_2.mp3");
        AudioBox box = box(backend);
        box.update("Ascadian Isles", false, false, 0.1f);
        assertEquals("-", box.currentTrack());
        box.dispose();
    }

    @Test
    void neverPlayingTrackIsRetiredAndSkipped() {
        FakeBackend backend = new FakeBackend();
        backend.neverPlay.add("music/explore/mx_explore_1.mp3");
        backend.neverPlay.add("music/explore/mx_explore_2.mp3");
        AudioBox box = box(backend);
        box.update("Ascadian Isles", false, false, 0.1f);
        for (int i = 0; i < 8; i++) {
            box.update("Ascadian Isles", false, false, 0.5f);
        }
        assertEquals("-", box.currentTrack());
        box.dispose();
    }

    @Test
    void underwaterSwapsAmbientAndMufflesGains() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.update("Ascadian Isles", false, false, 0.1f);
        settle(box, "Ascadian Isles");
        String track = box.currentTrack();
        FakeVoice music = backend.voices.stream()
            .filter(v -> v.path.endsWith(track)).findFirst().orElseThrow();

        box.update("Ascadian Isles", false, true, 0.1f);
        assertEquals("undrwatr.wav", box.currentAmbience());
        FakeVoice wet = backend.lastVoiceFor("sound/fx/envrn/undrwatr.wav");
        assertEquals(0.5f * AudioBox.UNDERWATER_AMBIENT_GAIN, wet.volume, 0.001f);
        assertEquals(1f * AudioBox.UNDERWATER_MUSIC_GAIN, music.volume, 0.001f);
        assertEquals(track, box.currentTrack(), "music keeps playing, muffled");

        box.update("Ascadian Isles", false, false, 0.1f);
        assertEquals("wind_lt.wav", box.currentAmbience());
        assertEquals(1f, music.volume, 0.001f);
        box.dispose();
    }

    @Test
    void disposeStopsVoicesAndEndsUpdates() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.update("Ascadian Isles", false, false, 0.1f);
        box.dispose();
        assertTrue(backend.disposed);
        assertTrue(backend.voices.stream().allMatch(v -> v.disposed));
        assertEquals("-", box.currentTrack());
        long attempts = backend.attempts.size();
        box.update("Ascadian Isles", false, false, 0.5f);
        box.dispose();
        assertEquals(attempts, backend.attempts.size());
    }

    @Test
    void volumesClampToZeroOne() {
        AudioBox box = box(new FakeBackend());
        box.setMusicVolume(2.5f);
        box.setAmbientVolume(-1f);
        assertEquals(1f, box.musicVolume());
        assertEquals(0f, box.ambientVolume());
        box.dispose();
    }
}
