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
        float pan = Float.NaN;
        float pitch = Float.NaN;
        boolean looping;
        int playCount;

        @Override public void play() { playing = true; playCount++; }
        @Override public void stop() { stopped = true; playing = false; }
        @Override public boolean isPlaying() { return playing; }
        @Override public void setVolume(float v) { volume = v; }
        @Override public void setPan(float pan) { this.pan = pan; }
        @Override public void setPitch(float pitch) { this.pitch = pitch; }
        @Override public void setLooping(boolean looping) { this.looping = looping; }
        @Override public void dispose() { disposed = true; playing = false; }
    }

    /** One recorded {@code playPositional} forward (path, gain, pan, pitch). */
    private record Positional(String path, float gain, float pan, float pitch) {
    }

    private static final class FakeBackend implements AudioBackend {
        final List<FakeVoice> voices = new ArrayList<>();
        final List<Positional> positionalPlays = new ArrayList<>();
        boolean failLoads;
        boolean failPositional;

        @Override public AudioBackend.Voice load(String path) {
            if (failLoads) {
                throw new IllegalStateException("nope");
            }
            FakeVoice voice = new FakeVoice();
            voice.path = path;
            voices.add(voice);
            return voice;
        }

        @Override public void playPositional(String path, float gain, float pan, float pitch) {
            if (failPositional) {
                throw new IllegalStateException("nope");
            }
            positionalPlays.add(new Positional(path, gain, pan, pitch));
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

    @Test
    void flatOverloadPlaysAtCenterPanAndUnitPitch() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.playOneShot("sound/lock.wav", 0.5f);
        FakeVoice voice = backend.voices.get(0);
        assertEquals(0f, voice.pan, 0.0001f);
        assertEquals(1f, voice.pitch, 0.0001f);
        assertEquals(0, backend.positionalPlays.size());
        box.dispose();
    }

    @Test
    void positionalOverloadForwardsInRangeValuesWithoutVoiceLoad() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.playOneShot("sound/swing.wav", 0.5f, -0.25f, 0.9f);
        box.playOneShot("sound/swing.wav", 1f, 1f, 0.75f);
        box.playOneShot("sound/swing.wav", 1f, -1f, 1.15f);
        assertEquals(3, backend.positionalPlays.size());
        Positional first = backend.positionalPlays.get(0);
        assertEquals("sound/swing.wav", first.path());
        assertEquals(0.5f, first.gain(), 0.0001f);
        assertEquals(-0.25f, first.pan(), 0.0001f);
        assertEquals(0.9f, first.pitch(), 0.0001f);
        assertEquals(0.75f, backend.positionalPlays.get(1).pitch(), 0.0001f);
        assertEquals(1.15f, backend.positionalPlays.get(2).pitch(), 0.0001f);
        // Fire-and-forget: no voice is loaded or retained for pruning.
        assertEquals(0, backend.voices.size());
        box.update(null, true, false, 0.1f);
        assertEquals(3, backend.positionalPlays.size());
        box.dispose();
    }

    @Test
    void positionalOverloadClampsOutOfRangeValues() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.playOneShot("sound/a.wav", 2.5f, 3f, 9f);
        box.playOneShot("sound/b.wav", -1f, -3f, 0.1f);
        Positional hi = backend.positionalPlays.get(0);
        assertEquals(1f, hi.gain(), 0.0001f);
        assertEquals(1f, hi.pan(), 0.0001f);
        assertEquals(2.0f, hi.pitch(), 0.0001f);
        Positional lo = backend.positionalPlays.get(1);
        assertEquals(0f, lo.gain(), 0.0001f);
        assertEquals(-1f, lo.pan(), 0.0001f);
        assertEquals(0.5f, lo.pitch(), 0.0001f);
        box.dispose();
    }

    @Test
    void positionalOverloadClampsDegenerateValues() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.playOneShot("sound/a.wav", Float.NaN, Float.NaN, Float.NaN);
        box.playOneShot("sound/b.wav", Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, 0f);
        box.playOneShot("sound/c.wav", Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, -2f);
        box.playOneShot("sound/d.wav", 0.5f, 0f, Float.POSITIVE_INFINITY);
        Positional nan = backend.positionalPlays.get(0);
        assertEquals(0f, nan.gain(), 0.0001f);
        assertEquals(0f, nan.pan(), 0.0001f);
        assertEquals(1f, nan.pitch(), 0.0001f);
        Positional inf = backend.positionalPlays.get(1);
        assertEquals(0f, inf.gain(), 0.0001f);
        assertEquals(0f, inf.pan(), 0.0001f);
        assertEquals(1f, inf.pitch(), 0.0001f);
        Positional negInf = backend.positionalPlays.get(2);
        assertEquals(0f, negInf.gain(), 0.0001f);
        assertEquals(0f, negInf.pan(), 0.0001f);
        assertEquals(1f, negInf.pitch(), 0.0001f);
        assertEquals(1f, backend.positionalPlays.get(3).pitch(), 0.0001f);
        box.dispose();
    }

    @Test
    void positionalBadArgsFailuresAndDisposeAreSilent() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.playOneShot(null, 1f, 0f, 1f);
        box.playOneShot("", 1f, 0f, 1f);
        assertEquals(0, backend.positionalPlays.size());
        backend.failPositional = true;
        box.playOneShot("sound/boom.wav", 1f, 0f, 1f);
        assertEquals(0, backend.positionalPlays.size());
        assertEquals(0, backend.voices.size());
        backend.failPositional = false;
        box.dispose();
        box.playOneShot("sound/late.wav", 1f, 0f, 1f);
        assertEquals(0, backend.positionalPlays.size());
        // A null backend is silent too, on both overloads.
        AudioBox noBackend = new AudioBox(null, () -> List.of(), new Random(1));
        noBackend.playOneShot("sound/x.wav", 1f, 0f, 1f);
        noBackend.playOneShot("sound/x.wav", 1f);
        noBackend.dispose();
    }

    @Test
    void defaultPositionalLoadsPlaysAndDisposesVoice() {
        // A backend that only implements load/dispose inherits the
        // interface default: load, apply gain/pan/pitch, play, dispose.
        List<FakeVoice> loaded = new ArrayList<>();
        AudioBackend backend = new AudioBackend() {
            @Override public AudioBackend.Voice load(String path) {
                FakeVoice voice = new FakeVoice();
                voice.path = path;
                loaded.add(voice);
                return voice;
            }

            @Override public void dispose() {
            }
        };
        AudioBox box = new AudioBox(backend, () -> List.of(), new Random(1));
        box.playOneShot("sound/swing.wav", 0.5f, -0.5f, 1.1f);
        assertEquals(1, loaded.size());
        FakeVoice voice = loaded.get(0);
        assertEquals(1, voice.playCount);
        assertFalse(voice.looping);
        assertEquals(0.5f, voice.volume, 0.0001f);
        assertEquals(-0.5f, voice.pan, 0.0001f);
        assertEquals(1.1f, voice.pitch, 0.0001f);
        assertTrue(voice.disposed);
        box.dispose();
    }
}
