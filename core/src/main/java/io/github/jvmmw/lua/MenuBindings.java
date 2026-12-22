package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaHost;

/**
 * {@code openmw.menu} package placeholder: OpenMW registers the menu
 * context package in luabindings.cpp initMenuPackages @ f4bec41
 * (menu userdata with game state). The module exists (empty) so menu
 * scripts can require it; its userdata surface is not implemented.
 */
public final class MenuBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.menu";

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> {
        });
    }
}
