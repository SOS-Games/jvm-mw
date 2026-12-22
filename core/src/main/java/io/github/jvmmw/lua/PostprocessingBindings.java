package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.List;
import java.util.Map;

/**
 * {@code openmw.postprocessing} package: OpenMW
 * {@code apps/openmw/mwlua/postprocessingbindings.cpp} @ f4bec41
 * (player context). {@code load} takes a chain file name and returns a
 * chain table whose shaders are plain data maps (upstream Shader
 * userdata with enable/set* methods is not reproducible on the engine
 * host; DIFFERS).
 */
public final class PostprocessingBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.postprocessing";

    /** Post-processing chains. Defaults: no chain. */
    public interface Callbacks {
        default Map<String, Object> load(String fileName) { return null; }
        default Map<String, Object> chain() { return null; }
    }

    private final Callbacks callbacks;

    public PostprocessingBindings() {
        this(new Callbacks() { });
    }

    public PostprocessingBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // postprocessingbindings.cpp:109-200 initPostprocessingPackage @ f4bec41.
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.function("load", args -> callbacks.load(args.string(1)));
        api.function("getChain", args -> callbacks.chain());
    }

    /** Empty chain shape ({shaders = {}}), for hosts with no post chain. */
    public static Map<String, Object> emptyChain() {
        return Map.of("shaders", List.of());
    }
}
