package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

/**
 * {@code openmw.async} package placeholder: OpenMW registers a
 * per-script AsyncPackage userdata here
 * (components/lua/asyncpackage.cpp:63 @ f4bec41) whose timer callbacks
 * are Lua functions tracked by the container. Lua functions cannot
 * cross into Java on the engine host, so timer registration is not
 * implementable yet; the module exists (empty) so
 * {@code require("openmw.async")} succeeds instead of failing the
 * whole script load. MISSING functions: callback,
 * registerTimerCallback, newSimulationTimer, newGameTimer,
 * newUnsavableSimulationTimer, newUnsavableGameTimer.
 */
public final class AsyncBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.async";

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> {
        });
    }

    public static void install(LuaBindings api) {
        // Intentionally empty, see class doc.
    }
}
