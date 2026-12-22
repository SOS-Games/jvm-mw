package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

/**
 * {@code openmw.interfaces} package: scripts publish an interface by
 * returning {@code {interfaceName = ..., interface = {...}}}
 * (scriptscontainer.cpp:139-154 @ f4bec41); consumers read
 * {@code require("openmw.interfaces").<Name>}. The engine host keeps
 * the registry and installs each published table into every script
 * env at {@code openmw.interfaces.<Name>}, so this module is an empty
 * table that the host fills. Registered for every container
 * (luamanagerimp.cpp @ f4bec41 adds it to each sandbox's loaded{}).
 */
public final class InterfacesBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.interfaces";

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> {
        });
    }

    public static void install(LuaBindings api) {
        // Intentionally empty: interfaces are installed by the engine host.
    }
}
