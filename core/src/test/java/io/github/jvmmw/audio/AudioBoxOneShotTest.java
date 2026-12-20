package io.github.jvmmw.audio;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch-next10 slice 1: {@code AudioBox.playOneShot} (trap/lock
 * gate sounds).
 *
 * <p>Upstream anchors @ f4bec41: apps/openmw/mwclass/door.cpp:162-169
 * (Disarm Trap after unlock), door.cpp:175-181 + container.cpp:200-209
 * (FailedAction locked sound), container.cpp:182-189 (Disarm Trap
 * Fail), mwworld/actiontrap.cpp:26-34 (Disarm Trap on fire);
 * mwsound/soundbuffer.cpp:181 (pow10-decoded volume is the gain the
 * app passes in; base master/sfx factors have no Java counterpart).
 * Playback sits behind AudioBackend with a fake below (shape copied
 * from AudioBoxTest's FakeBackend, unmodified). Limitation: no real
 * device; start-latency and natural-end behavior follow the fake's
 * synchronous isPlaying, which is exactly the guard under test.
 */
class AudioBoxOneShotTest {

    private static final class FakeVoice implements AudioBackend.Voice {
        String path;
        boolean playing;
        boolean disposed;
        boolean stopped;
        float volume = -1f;
        boolean looping;
        int playCount;

        @Override public void play() { playing = true; playCount++; }
        @Override public void stop() { stopped = true; playing = false; }
        @Override public boolean isPlaying() { return playing; }
        @Override public void setVolume(float v) { volume = v; }
        @Override public void setLooping(boolean looping) { this.looping = looping; }
        @Override public void dispose() { disposed = true; playing = false; }
    }

    private static final class FakeBackend implements AudioBackend {
        final List<FakeVoice> voices = new ArrayList<>();
        boolean failLoads;

        @Override public AudioBackend.Voice load(String path) {
            if (failLoads) {
                throw new IllegalStateException("nope");
            }
            FakeVoice voice = new FakeVoice();
            voice.path = path;
            voices.add(voice);
            return voice;
        }

        @Override public void dispose() {
        }
    }

    private static AudioBox box(FakeBackend backend) {
        return new AudioBox(backend, () -> List.of(), new Random(1));
    }

    @Test
    void playOneShotLoadsPlaysOnceNonLoopingAtGain() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.playOneShot("sound/lock.wav", 0.5f);
        assertEquals(1, backend.voices.size());
        FakeVoice voice = backend.voices.get(0);
        assertEquals("sound/lock.wav", voice.path);
        assertEquals(1, voice.playCount);
        assertFalse(voice.looping);
        assertEquals(0.5f, voice.volume, 0.0001f);
        assertTrue(voice.isPlaying());
        box.dispose();
    }

    @Test
    void playOneShotClampsGain() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.playOneShot("sound/a.wav", 2.5f);
        box.playOneShot("sound/b.wav", -1f);
        assertEquals(1f, backend.voices.get(0).volume, 0.0001f);
        assertEquals(0f, backend.voices.get(1).volume, 0.0001f);
        box.dispose();
    }

    @Test
    void finishedOneShotIsDisposedOnLaterUpdate() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.playOneShot("sound/lock.wav", 1f);
        FakeVoice voice = backend.voices.get(0);
        // Observed playing once (start-latency guard), then finishes:
        // the next update disposes and forgets it.
        box.update(null, true, false, 0.1f);
        assertFalse(voice.disposed);
        voice.playing = false;
        box.update(null, true, false, 0.1f);
        assertTrue(voice.disposed);
        assertTrue(voice.stopped);
        // A later update does not touch it again, and dispose stays quiet.
        box.dispose();
        box.dispose();
    }

    @Test
    void stillPlayingOneShotSurvivesDisposeOnlyOnce() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.playOneShot("sound/lock.wav", 1f);
        FakeVoice voice = backend.voices.get(0);
        box.update(null, true, false, 0.1f);
        assertFalse(voice.disposed);
        box.dispose();
        assertTrue(voice.disposed);
        // Second dispose is a no-op for the retained list (cleared).
        box.dispose();
        assertEquals(1, backend.voices.size());
    }

    @Test
    void loadFailureAndBadArgsAreSilent() {
        FakeBackend backend = new FakeBackend();
        backend.failLoads = true;
        AudioBox box = box(backend);
        box.playOneShot("sound/missing.wav", 1f);
        box.playOneShot(null, 1f);
        box.playOneShot("", 1f);
        assertEquals(0, backend.voices.size());
        box.update(null, true, false, 0.1f);
        box.dispose();
    }

    @Test
    void playOneShotAfterDisposeIsNoOp() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.dispose();
        box.playOneShot("sound/late.wav", 1f);
        assertEquals(0, backend.voices.size());
    }
}
