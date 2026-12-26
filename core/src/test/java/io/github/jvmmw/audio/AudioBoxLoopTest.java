package io.github.jvmmw.audio;

import io.github.jvmmw.esm.CombatSoundRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch AG W3: {@code AudioBox.updateLoop} keyed actor loops (the
 * werewolf run loop, character.cpp:1506-1516 @ f4bec41: start once
 * while running unarmed on land, stop otherwise, never restart while
 * playing). Expectations are hand-computed from that block: the want
 * path comes from {@link CombatSoundRules#werewolfRunSound} (already
 * table-tested in CombatSoundRulesTest); here an empty want must stop
 * the voice, a held want must not re-play it, and gain 0 (past max
 * distance) must leave it playing inaudibly. Transform-off stops too:
 * upstream evaluates the stop only inside its werewolf branch, and the
 * empty-want stop closes that leak. No grounded condition exists
 * upstream (isRunning is a movement state, character.cpp:2957-2963),
 * so airborne frames ride on the caller's running flag and are not
 * tested here. Limitation: no real device; the fake's synchronous
 * isPlaying stands in for libGDX start latency and loop rendering.
 */
class AudioBoxLoopTest {

    private static final class FakeVoice implements AudioBackend.Voice {
        String path;
        boolean playing;
        boolean disposed;
        boolean stopped;
        float volume = -1f;
        float pan = Float.NaN;
        boolean looping;
        int playCount;

        @Override public void play() { playing = true; playCount++; }
        @Override public void stop() { stopped = true; playing = false; }
        @Override public boolean isPlaying() { return playing; }
        @Override public void setVolume(float v) { volume = v; }
        @Override public void setPan(float pan) { this.pan = pan; }
        @Override public void setLooping(boolean looping) { this.looping = looping; }
        @Override public void dispose() { disposed = true; playing = false; }
    }

    private static final class FakeBackend implements AudioBackend {
        final List<FakeVoice> voices = new ArrayList<>();
        final Set<String> missingPaths = new HashSet<>();
        boolean failLoads;
        int loadAttempts;

        @Override public AudioBackend.Voice load(String path) {
            loadAttempts++;
            if (failLoads) {
                throw new IllegalStateException("nope");
            }
            if (missingPaths.contains(path)) {
                return null;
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
    void startsLoopingOnceAtGainAndPan() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.updateLoop("player", "sound/wolf.wav", 0.8f, -0.25f);
        assertEquals(1, backend.voices.size());
        FakeVoice voice = backend.voices.get(0);
        assertEquals("sound/wolf.wav", voice.path);
        assertTrue(voice.looping);
        assertEquals(1, voice.playCount);
        assertEquals(0.8f, voice.volume, 0.0001f);
        assertEquals(-0.25f, voice.pan, 0.0001f);
        assertTrue(box.isLoopPlaying("player"));
        box.dispose();
    }

    @Test
    void heldWantDoesNotRestartAndGainPanUpdateInPlace() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.updateLoop("player", "sound/wolf.wav", 0.8f, 0f);
        box.updateLoop("player", "sound/wolf.wav", 0.8f, 0f);
        box.updateLoop("player", "sound/wolf.wav", 0.8f, 0f);
        assertEquals(1, backend.voices.size());
        FakeVoice voice = backend.voices.get(0);
        assertEquals(1, voice.playCount);
        box.updateLoop("player", "sound/wolf.wav", 0.4f, -0.5f);
        assertEquals(1, backend.voices.size());
        assertEquals(1, voice.playCount);
        assertEquals(0.4f, voice.volume, 0.0001f);
        assertEquals(-0.5f, voice.pan, 0.0001f);
        box.dispose();
    }

    @Test
    void emptyWantStopsAndReleasesVoice() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.updateLoop("player", "sound/wolf.wav", 1f, 0f);
        FakeVoice voice = backend.voices.get(0);
        box.updateLoop("player", "", 0f, 0f);
        assertTrue(voice.stopped);
        assertTrue(voice.disposed);
        assertFalse(box.isLoopPlaying("player"));
        // Stopping again (or a null want) is a silent no-op.
        box.updateLoop("player", null, 0f, 0f);
        box.stopLoop("player");
        assertEquals(1, backend.voices.size());
        box.dispose();
    }

    @Test
    void keysAreIndependentPerActorVoices() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.updateLoop("player", "sound/wolf.wav", 1f, 0f);
        box.updateLoop("npc:42", "sound/wolf.wav", 0.5f, 0.75f);
        assertEquals(2, backend.voices.size());
        box.stopLoop("player");
        assertTrue(backend.voices.get(0).disposed);
        assertFalse(backend.voices.get(1).disposed);
        assertTrue(box.isLoopPlaying("npc:42"));
        box.stopAllLoops();
        assertTrue(backend.voices.get(1).disposed);
        assertFalse(box.isLoopPlaying("npc:42"));
        box.dispose();
    }

    @Test
    void pathChangeStopsOldVoiceAndStartsNew() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.updateLoop("player", "sound/a.wav", 1f, 0f);
        box.updateLoop("player", "sound/b.wav", 1f, 0f);
        assertEquals(2, backend.voices.size());
        assertTrue(backend.voices.get(0).disposed);
        FakeVoice voice = backend.voices.get(1);
        assertEquals("sound/b.wav", voice.path);
        assertEquals(1, voice.playCount);
        assertSame(voice, backend.voices.get(1));
        assertTrue(box.isLoopPlaying("player"));
        box.dispose();
    }

    @Test
    void endedVoiceReplaysUnderHeldWantWithoutReload() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.updateLoop("player", "sound/wolf.wav", 1f, 0f);
        FakeVoice voice = backend.voices.get(0);
        voice.playing = false;
        box.updateLoop("player", "sound/wolf.wav", 1f, 0f);
        assertEquals(1, backend.voices.size());
        assertEquals(2, voice.playCount);
        assertTrue(voice.looping);
        assertTrue(box.isLoopPlaying("player"));
        box.dispose();
    }

    @Test
    void zeroGainKeepsLoopPlayingInaudibly() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.updateLoop("npc:7", "sound/wolf.wav", 0.5f, 0f);
        box.updateLoop("npc:7", "sound/wolf.wav", 0f, 0f);
        FakeVoice voice = backend.voices.get(0);
        assertEquals(0f, voice.volume, 0.0001f);
        assertEquals(1, voice.playCount);
        assertTrue(box.isLoopPlaying("npc:7"));
        box.dispose();
    }

    @Test
    void clampsGainAndPanLikeOneShots() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.updateLoop("player", "sound/a.wav", 2.5f, 3f);
        FakeVoice voice = backend.voices.get(0);
        assertEquals(1f, voice.volume, 0.0001f);
        assertEquals(1f, voice.pan, 0.0001f);
        box.updateLoop("player", "sound/a.wav", Float.NaN, Float.NaN);
        assertEquals(0f, voice.volume, 0.0001f);
        assertEquals(0f, voice.pan, 0.0001f);
        assertEquals(1, voice.playCount);
        assertTrue(box.isLoopPlaying("player"));
        box.dispose();
    }

    @Test
    void unknownSoundIsSilentAndNotRetriedUntilPathChanges() {
        FakeBackend backend = new FakeBackend();
        backend.missingPaths.add("sound/missing.wav");
        AudioBox box = box(backend);
        box.updateLoop("player", "sound/missing.wav", 1f, 0f);
        box.updateLoop("player", "sound/missing.wav", 1f, 0f);
        box.updateLoop("player", "sound/missing.wav", 1f, 0f);
        assertEquals(0, backend.voices.size());
        assertEquals(1, backend.loadAttempts);
        assertFalse(box.isLoopPlaying("player"));
        box.updateLoop("player", "sound/wolf.wav", 1f, 0f);
        assertEquals(1, backend.voices.size());
        assertTrue(box.isLoopPlaying("player"));
        box.dispose();
    }

    @Test
    void failOpenDisposeNullBackendAndBadKeysAreSilent() {
        FakeBackend backend = new FakeBackend();
        backend.failLoads = true;
        AudioBox box = box(backend);
        box.updateLoop("player", "sound/wolf.wav", 1f, 0f);
        box.updateLoop(null, "sound/wolf.wav", 1f, 0f);
        box.updateLoop("", "sound/wolf.wav", 1f, 0f);
        box.stopLoop(null);
        assertEquals(0, backend.voices.size());
        assertFalse(box.isLoopPlaying(null));
        backend.failLoads = false;
        box.dispose();
        box.updateLoop("player", "sound/late.wav", 1f, 0f);
        assertEquals(0, backend.voices.size());
        AudioBox noBackend = new AudioBox(null, () -> List.of(), new Random(1));
        noBackend.updateLoop("player", "sound/wolf.wav", 1f, 0f);
        noBackend.stopLoop("player");
        noBackend.stopAllLoops();
        assertFalse(noBackend.isLoopPlaying("player"));
        noBackend.dispose();
    }

    @Test
    void disposeReleasesHeldLoops() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        box.updateLoop("player", "sound/wolf.wav", 1f, 0f);
        box.dispose();
        assertTrue(backend.voices.get(0).disposed);
        assertFalse(box.isLoopPlaying("player"));
        box.dispose();
    }

    /** One frame of the integrator drive: predicate want mapped to a resolved path. */
    private static void wolfFrame(AudioBox box, String key, boolean werewolf, boolean running,
                                  boolean swimming, int weaponType) {
        String id = CombatSoundRules.werewolfRunSound(werewolf, running, swimming, weaponType);
        box.updateLoop(key, id.isEmpty() ? "" : "sound/wolfrun.wav", 1f, 0f);
    }

    @Test
    void werewolfLifecycleTableFromPin() {
        FakeBackend backend = new FakeBackend();
        AudioBox box = box(backend);
        // Idle werewolf: silent, nothing loaded.
        wolfFrame(box, "player", true, false, false, -1);
        assertEquals(0, backend.voices.size());
        // Run starts the loop once; held frames do not restart it.
        wolfFrame(box, "player", true, true, false, -1);
        wolfFrame(box, "player", true, true, false, -1);
        wolfFrame(box, "player", true, true, false, -1);
        assertEquals(1, backend.voices.size());
        assertEquals(1, backend.voices.get(0).playCount);
        // Swimming stops it (character.cpp:1509 !isSwimming).
        wolfFrame(box, "player", true, true, true, -1);
        assertTrue(backend.voices.get(0).disposed);
        assertFalse(box.isLoopPlaying("player"));
        // Back on land it starts again; weapon drawn (HandToHand) stops it.
        wolfFrame(box, "player", true, true, false, -1);
        assertEquals(2, backend.voices.size());
        wolfFrame(box, "player", true, true, false, -3);
        assertTrue(backend.voices.get(1).disposed);
        // A real weapon type also keeps it silent.
        wolfFrame(box, "player", true, true, false, 1);
        assertEquals(2, backend.voices.size());
        // Running again, then transform-off stops (leak closed here).
        wolfFrame(box, "player", true, true, false, -1);
        assertEquals(3, backend.voices.size());
        wolfFrame(box, "player", false, true, false, -1);
        assertTrue(backend.voices.get(2).disposed);
        assertFalse(box.isLoopPlaying("player"));
        box.dispose();
    }
}
