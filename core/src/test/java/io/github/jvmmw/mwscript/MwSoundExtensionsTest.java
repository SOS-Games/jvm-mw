package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Sound keywords/ids from extensions0.cpp:350-369 and opcodes.hpp:347-369 @ f4bec41. */
class MwSoundExtensionsTest {

    private static final class FakeSound implements SoundExtensions.Callbacks {
        String saidId;
        String saidFile;
        boolean subtitles = true;
        String played;
        float playedVolume;
        float playedPitch;
        boolean playedLoop;
        boolean playingResult;
        String container = "";
        boolean equipped;
        String playingId;

        @Override public void say(String id, String soundPath) {
            saidId = id;
            saidFile = soundPath;
        }

        @Override public boolean subtitlesEnabled() { return subtitles; }
        @Override public void playSound(String soundId, float volume, float pitch) {
            played = soundId;
            playedVolume = volume;
            playedPitch = pitch;
        }

        @Override public void playSound3D(String id, String soundId, float volume, float pitch, boolean loop) {
            played = soundId;
            playedLoop = loop;
        }

        @Override public boolean getSoundPlaying(String id, String soundId) {
            playingId = id;
            return playingResult;
        }

        @Override public boolean hasContainerStore(String id) { return true; }
        @Override public String findContainer(String id) { return container; }
        @Override public boolean isEquippedBy(String containerId, String itemId) { return equipped; }
        @Override public String searchPtr(String id) { return id; }
    }

    private static SoundExtensions.Keyword keyword(String name) {
        for (SoundExtensions.Keyword keyword : SoundExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    @Test
    void keywordTablesMatchOpenMW() {
        assertEquals("SS", keyword("say").args);
        assertEquals(0x2000001, keyword("say").code);
        assertEquals(0x2000019, keyword("say").codeExplicit);
        assertEquals("cXX", keyword("playsound").args);
        assertEquals(0x2000008, keyword("playloopsound3d").code);
        assertEquals(11, SoundExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        // soundextensions.cpp:196-221: nineteen segment5 installs.
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        SoundExtensions.installOpcodes(segment5, segment3);
        assertEquals(19, segment5.size());
        assertEquals(0, segment3.size());
    }

    @Test
    void pathHelpersPrefixSoundAndMusic() {
        // resourcehelpers.cpp: correctSoundPath/correctMusicPath prepend the prefix directory.
        assertEquals("sound/voice/x.wav", SoundExtensions.correctSoundPath("voice/x.wav"));
        assertEquals("music/explore.mp3", SoundExtensions.correctMusicPath("explore.mp3"));
    }

    @Test
    void sayUsesCorrectedPathAndSubtitleMessageBox() {
        // soundextensions.cpp:36-45: file on top of stack, text below; subtitles -> messageBox.
        FakeSound fake = new FakeSound();
        ExtensionOpcodeTestSupport.FakeContext context = new ExtensionOpcodeTestSupport.FakeContext();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(context, "Hello there", "voice/a.wav");
        runtime.push(0);
        runtime.push(1);
        new SoundExtensions.OpSay(false, fake).execute(runtime);
        assertEquals("actor1", fake.saidId);
        assertEquals("sound/voice/a.wav", fake.saidFile);
        assertEquals("Hello there", context.messages.get(0));
    }

    @Test
    void playSoundVPReadsVolumeThenPitch() {
        // soundextensions.cpp:92-102: sound popped first, then volume, then pitch.
        FakeSound fake = new FakeSound();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "hit.wav");
        runtime.push(0.5f);
        runtime.push(2.0f);
        runtime.push(0);
        new SoundExtensions.OpPlaySoundVP(fake).execute(runtime);
        assertEquals("hit.wav", fake.played);
        assertEquals(2.0f, fake.playedVolume);
        assertEquals(0.5f, fake.playedPitch);
    }

    @Test
    void getSoundPlayingFallsBackToEquippingActor() {
        // soundextensions.cpp:176-192: miss on the item, container's equipped check, retry.
        FakeSound fake = new FakeSound();
        fake.container = "actor9";
        fake.equipped = true;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "hum.wav");
        runtime.push(0);
        new SoundExtensions.OpGetSoundPlaying(false, fake).execute(runtime);
        assertEquals(0, runtime.get(0).intValue);
        assertEquals("actor9", fake.playingId);
    }
}
