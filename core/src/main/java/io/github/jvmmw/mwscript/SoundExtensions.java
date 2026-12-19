/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Sound opcodes (apps/openmw/mwscript/soundextensions.cpp:25-221 @ f4bec41) and their
 * compiler keywords (components/compiler/extensions0.cpp:350-369 @ f4bec41). Opcode ids are
 * components/compiler/opcodes.hpp:347-369 @ f4bec41.
 *
 * <p>Sound-manager services with no Java source yet sit behind {@link Callbacks}
 * (default no-op/false/""); wiring replaces that one install call. References and sound ids
 * travel as ref-id strings; "" from {@link Callbacks#searchPtr} is the empty Ptr.
 * MWSound Type/PlayMode tags (Sfx, NoEnv/Normal/LoopRemoveAtDistance) travel only as the
 * loop boolean of {@link Callbacks#playSound3D}.
 */
public final class SoundExtensions {

    // OpenMW components/compiler/opcodes.hpp:349-368 @ f4bec41
    public static final int OPCODE_SAY = 0x2000001;
    public static final int OPCODE_SAY_DONE = 0x2000002;
    public static final int OPCODE_STREAM_MUSIC = 0x2000003;
    public static final int OPCODE_PLAY_SOUND = 0x2000004;
    public static final int OPCODE_PLAY_SOUND_VP = 0x2000005;
    public static final int OPCODE_PLAY_SOUND_3D = 0x2000006;
    public static final int OPCODE_PLAY_SOUND_3D_VP = 0x2000007;
    public static final int OPCODE_PLAY_LOOP_SOUND_3D = 0x2000008;
    public static final int OPCODE_PLAY_LOOP_SOUND_3D_VP = 0x2000009;
    public static final int OPCODE_STOP_SOUND = 0x200000a;
    public static final int OPCODE_GET_SOUND_PLAYING = 0x200000b;
    public static final int OPCODE_SAY_EXPLICIT = 0x2000019;
    public static final int OPCODE_SAY_DONE_EXPLICIT = 0x200001a;
    public static final int OPCODE_PLAY_SOUND_3D_EXPLICIT = 0x200001b;
    public static final int OPCODE_PLAY_SOUND_3D_VP_EXPLICIT = 0x200001c;
    public static final int OPCODE_PLAY_LOOP_SOUND_3D_EXPLICIT = 0x200001d;
    public static final int OPCODE_PLAY_LOOP_SOUND_3D_VP_EXPLICIT = 0x200001e;
    public static final int OPCODE_STOP_SOUND_EXPLICIT = 0x200001f;
    public static final int OPCODE_GET_SOUND_PLAYING_EXPLICIT = 0x2000020;

    /** Sound-manager/world services (no Java source yet). */
    public interface Callbacks {
        // soundextensions.cpp:44: SoundManager::say(ptr, correctSoundPath(file))
        default void say(String id, String soundPath) {
        }

        // soundextensions.cpp:44: Settings::gui().mSubtitles
        default boolean subtitlesEnabled() {
            return false;
        }

        // soundextensions.cpp:57: SoundManager::sayDone
        default boolean sayDone(String id) {
            return false;
        }

        // soundextensions.cpp:69-70: SoundManager::streamMusic(correctMusicPath(music), MusicType::MWScript)
        default void streamMusic(String musicPath) {
        }

        // soundextensions.cpp:82-83,101-102: SoundManager::playSound(sound, volume, pitch, Sfx, NoEnv)
        default void playSound(String soundId, float volume, float pitch) {
        }

        // soundextensions.cpp:117-118,139-140: SoundManager::playSound3D (loop: LoopRemoveAtDistance, else Normal)
        default void playSound3D(String id, String soundId, float volume, float pitch, boolean loop) {
        }

        // soundextensions.cpp:155: SoundManager::stopSound3D
        default void stopSound3D(String id, String soundId) {
        }

        // soundextensions.cpp:165,176,187: SoundManager::getSoundPlaying and the
        // equipped-item container fallback (World::findContainer, InventoryStore::isEquipped).
        // soundextensions.cpp:165: R()(runtime, false) explicit lookup (searchPtr); "" = empty.
        default String searchPtr(String id) {
            return "";
        }

        default boolean getSoundPlaying(String id, String soundId) {
            return false;
        }

        // soundextensions.cpp:180: ptr.getContainerStore() non-null test before findContainer
        default boolean hasContainerStore(String id) {
            return false;
        }

        default String findContainer(String id) {
            return "";
        }

        default boolean isEquippedBy(String containerId, String itemId) {
            return false;
        }
    }

    /** One compiler keyword row (components/compiler/extensions.hpp:42-57 @ f4bec41). */
    public static final class Keyword {
        public final String name;
        public final boolean function;
        public final char returnType;
        public final String args;
        public final int code;
        public final int codeExplicit;

        public Keyword(String name, boolean function, char returnType, String args, int code, int codeExplicit) {
            this.name = name;
            this.function = function;
            this.returnType = returnType;
            this.args = args;
            this.code = code;
            this.codeExplicit = codeExplicit;
        }
    }

    private SoundExtensions() {
    }

    // OpenMW components/misc/resourcehelpers.cpp correctSoundPath/correctMusicPath @ f4bec41:
    // prefix / resPath on Normalized paths; the opcode-side files are plain relative paths.
    public static String correctSoundPath(String path) {
        return "sound/" + path;
    }

    public static String correctMusicPath(String path) {
        return "music/" + path;
    }

    // OpenMW apps/openmw/mwscript/soundextensions.cpp:25-47 @ f4bec41
    public static final class OpSay implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSay(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String file = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String text = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            callbacks.say(ptr, correctSoundPath(file));
            if (callbacks.subtitlesEnabled()) {
                runtime.getContext().messageBox(text);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/soundextensions.cpp:49-59 @ f4bec41
    public static final class OpSayDone implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSayDone(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.sayDone(ptr) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/soundextensions.cpp:61-72 @ f4bec41
    public static final class OpStreamMusic implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpStreamMusic(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String music = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            callbacks.streamMusic(correctMusicPath(music));
        }
    }

    // OpenMW apps/openmw/mwscript/soundextensions.cpp:74-85 @ f4bec41
    public static final class OpPlaySound implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpPlaySound(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String sound = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            callbacks.playSound(sound, 1.0f, 1.0f);
        }
    }

    // OpenMW apps/openmw/mwscript/soundextensions.cpp:87-104 @ f4bec41
    public static final class OpPlaySoundVP implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpPlaySoundVP(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String sound = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float volume = runtime.get(0).floatValue;
            runtime.pop();
            float pitch = runtime.get(0).floatValue;
            runtime.pop();
            callbacks.playSound(sound, volume, pitch);
        }
    }

    // OpenMW apps/openmw/mwscript/soundextensions.cpp:106-120 @ f4bec41
    public static final class OpPlaySound3D implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final boolean loop;
        private final Callbacks callbacks;

        public OpPlaySound3D(boolean explicit, boolean loop, Callbacks callbacks) {
            this.explicit = explicit;
            this.loop = loop;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String sound = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            callbacks.playSound3D(ptr, sound, 1.0f, 1.0f, loop);
        }
    }

    // OpenMW apps/openmw/mwscript/soundextensions.cpp:122-142 @ f4bec41
    public static final class OpPlaySoundVP3D implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final boolean loop;
        private final Callbacks callbacks;

        public OpPlaySoundVP3D(boolean explicit, boolean loop, Callbacks callbacks) {
            this.explicit = explicit;
            this.loop = loop;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String sound = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float volume = runtime.get(0).floatValue;
            runtime.pop();
            float pitch = runtime.get(0).floatValue;
            runtime.pop();
            callbacks.playSound3D(ptr, sound, volume, pitch, loop);
        }
    }

    // OpenMW apps/openmw/mwscript/soundextensions.cpp:144-157 @ f4bec41
    public static final class OpStopSound implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpStopSound(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String sound = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            callbacks.stopSound3D(ptr, sound);
        }
    }

    // OpenMW apps/openmw/mwscript/soundextensions.cpp:159-194 @ f4bec41
    public static final class OpGetSoundPlaying implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetSoundPlaying(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = optionalTarget(runtime, explicit, callbacks);
            int index = runtime.get(0).intValue;
            runtime.pop();
            if (ptr.isEmpty()) {
                runtime.push(0);
                return;
            }
            String sound = runtime.getStringLiteral(index);
            boolean ret = callbacks.getSoundPlaying(ptr, sound);
            // GetSoundPlaying called on an equipped item should also look for sounds played by the equipping actor.
            if (!ret && callbacks.hasContainerStore(ptr)) {
                String cont = callbacks.findContainer(ptr);
                if (!cont.isEmpty() && callbacks.isEquippedBy(cont, ptr)) {
                    ret = callbacks.getSoundPlaying(cont, sound);
                }
            }
            runtime.push(ret ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/soundextensions.cpp:196-221 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        put5(segment5, OPCODE_SAY, new OpSay(false, callbacks));
        put5(segment5, OPCODE_SAY_DONE, new OpSayDone(false, callbacks));
        put5(segment5, OPCODE_STREAM_MUSIC, new OpStreamMusic(callbacks));
        put5(segment5, OPCODE_PLAY_SOUND, new OpPlaySound(callbacks));
        put5(segment5, OPCODE_PLAY_SOUND_VP, new OpPlaySoundVP(callbacks));
        put5(segment5, OPCODE_PLAY_SOUND_3D, new OpPlaySound3D(false, false, callbacks));
        put5(segment5, OPCODE_PLAY_SOUND_3D_VP, new OpPlaySoundVP3D(false, false, callbacks));
        put5(segment5, OPCODE_PLAY_LOOP_SOUND_3D, new OpPlaySound3D(false, true, callbacks));
        put5(segment5, OPCODE_PLAY_LOOP_SOUND_3D_VP, new OpPlaySoundVP3D(false, true, callbacks));
        put5(segment5, OPCODE_STOP_SOUND, new OpStopSound(false, callbacks));
        put5(segment5, OPCODE_GET_SOUND_PLAYING, new OpGetSoundPlaying(false, callbacks));

        put5(segment5, OPCODE_SAY_EXPLICIT, new OpSay(true, callbacks));
        put5(segment5, OPCODE_SAY_DONE_EXPLICIT, new OpSayDone(true, callbacks));
        put5(segment5, OPCODE_PLAY_SOUND_3D_EXPLICIT, new OpPlaySound3D(true, false, callbacks));
        put5(segment5, OPCODE_PLAY_SOUND_3D_VP_EXPLICIT, new OpPlaySoundVP3D(true, false, callbacks));
        put5(segment5, OPCODE_PLAY_LOOP_SOUND_3D_EXPLICIT, new OpPlaySound3D(true, true, callbacks));
        put5(segment5, OPCODE_PLAY_LOOP_SOUND_3D_VP_EXPLICIT, new OpPlaySoundVP3D(true, true, callbacks));
        put5(segment5, OPCODE_STOP_SOUND_EXPLICIT, new OpStopSound(true, callbacks));
        put5(segment5, OPCODE_GET_SOUND_PLAYING_EXPLICIT, new OpGetSoundPlaying(true, callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:350-369 @ f4bec41
    public static List<Keyword> keywords() {
        List<Keyword> keywords = new ArrayList<>();
        keywords.add(new Keyword("say", false, '\0', "SS", OPCODE_SAY, OPCODE_SAY_EXPLICIT));
        keywords.add(new Keyword("saydone", true, 'l', "", OPCODE_SAY_DONE, OPCODE_SAY_DONE_EXPLICIT));
        keywords.add(new Keyword("streammusic", false, '\0', "S", OPCODE_STREAM_MUSIC, -1));
        keywords.add(new Keyword("playsound", false, '\0', "cXX", OPCODE_PLAY_SOUND, -1));
        keywords.add(new Keyword("playsoundvp", false, '\0', "cff", OPCODE_PLAY_SOUND_VP, -1));
        keywords.add(new Keyword("playsound3d", false, '\0', "cXX", OPCODE_PLAY_SOUND_3D, OPCODE_PLAY_SOUND_3D_EXPLICIT));
        keywords.add(new Keyword("playsound3dvp", false, '\0', "cff", OPCODE_PLAY_SOUND_3D_VP, OPCODE_PLAY_SOUND_3D_VP_EXPLICIT));
        keywords.add(new Keyword("playloopsound3d", false, '\0', "cXX", OPCODE_PLAY_LOOP_SOUND_3D, OPCODE_PLAY_LOOP_SOUND_3D_EXPLICIT));
        keywords.add(new Keyword("playloopsound3dvp", false, '\0', "cff", OPCODE_PLAY_LOOP_SOUND_3D_VP, OPCODE_PLAY_LOOP_SOUND_3D_VP_EXPLICIT));
        keywords.add(new Keyword("stopsound", false, '\0', "cXX", OPCODE_STOP_SOUND, OPCODE_STOP_SOUND_EXPLICIT));
        keywords.add(new Keyword("getsoundplaying", true, 'l', "c", OPCODE_GET_SOUND_PLAYING, OPCODE_GET_SOUND_PLAYING_EXPLICIT));
        return keywords;
    }

    /** Target resolution (apps/openmw/mwscript/ref.cpp:10-26 @ f4bec41); see AnimationExtensions. */
    private static String target(MwRuntime runtime, boolean explicit) {
        if (explicit) {
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            return id;
        }
        return runtime.getContext().getTarget();
    }

    // R()(runtime, false) form (ref.cpp:10-25 @ f4bec41): explicit goes through searchPtr
    // ("" = empty); implicit is the context reference ("" when InterpreterContextImpl has none).
    private static String optionalTarget(MwRuntime runtime, boolean explicit, Callbacks callbacks) {
        if (explicit) {
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String found = callbacks.searchPtr(id);
            return found == null ? "" : found;
        }
        if (runtime.getContext() instanceof InterpreterContextImpl impl) {
            return impl.getReference(false) == null ? "" : runtime.getContext().getTarget();
        }
        return runtime.getContext().getTarget();
    }

    private static void put5(Map<Integer, MwOpcode.Opcode0> segment, int code, MwOpcode.Opcode0 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 5:" + code);
        }
        segment.put(code, opcode);
    }

    private static void put3(Map<Integer, MwOpcode.Opcode1> segment, int code, MwOpcode.Opcode1 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 3:" + code);
        }
        segment.put(code, opcode);
    }
}
