package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.Map;

/**
 * {@code openmw.ambient} package: OpenMW
 * {@code apps/openmw/mwlua/soundbindings.cpp} initAmbientPackage
 * @ f4bec41 (player/menu contexts). Sound arguments accept a record id
 * string or a file path string (upstream takes Sound record userdata or
 * a file name; plain strings cover both here).
 */
public final class AmbientBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.ambient";

    /** Live audio operations. Defaults play nothing. */
    public interface Callbacks {
        // soundbindings.cpp:147 playSound(sound, options)
        default void playSound(String soundId, Map<String, Object> options) { }
        // soundbindings.cpp:151 playSoundFile(file, options)
        default void playSoundFile(String fileName, Map<String, Object> options) { }
        default void stopSound(String soundId) { }
        default void stopSoundFile(String fileName) { }
        default boolean isSoundPlaying(String soundId) { return false; }
        default boolean isSoundFilePlaying(String fileName) { return false; }
        // soundbindings.cpp streamMusic/say/stopSay/isSayActive/isMusicPlaying/stopMusic
        default void streamMusic(String fileName, Map<String, Object> options) { }
        default void say(String text, Map<String, Object> options) { }
        default void stopSay() { }
        default boolean isSayActive() { return false; }
        default boolean isMusicPlaying() { return false; }
        default void stopMusic() { }
    }

    private final Callbacks callbacks;

    public AmbientBindings() {
        this(new Callbacks() { });
    }

    public AmbientBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // soundbindings.cpp:139-209 initAmbientPackage @ f4bec41.
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.function("playSound", args -> {
            callbacks.playSound(args.string(1), ObjectBindings.mapValue(args, 2));
            return null;
        });
        api.function("playSoundFile", args -> {
            callbacks.playSoundFile(args.string(1), ObjectBindings.mapValue(args, 2));
            return null;
        });
        api.function("stopSound", args -> {
            callbacks.stopSound(args.string(1));
            return null;
        });
        api.function("stopSoundFile", args -> {
            callbacks.stopSoundFile(args.string(1));
            return null;
        });
        api.function("isSoundPlaying", args -> callbacks.isSoundPlaying(args.string(1)));
        api.function("isSoundFilePlaying", args -> callbacks.isSoundFilePlaying(args.string(1)));
        api.function("streamMusic", args -> {
            callbacks.streamMusic(args.string(1), ObjectBindings.mapValue(args, 2));
            return null;
        });
        api.function("say", args -> {
            callbacks.say(args.string(1), ObjectBindings.mapValue(args, 2));
            return null;
        });
        api.function("stopSay", args -> {
            callbacks.stopSay();
            return null;
        });
        api.function("isSayActive", args -> callbacks.isSayActive());
        api.function("isMusicPlaying", args -> callbacks.isMusicPlaying());
        api.function("stopMusic", args -> {
            callbacks.stopMusic();
            return null;
        });
    }
}
