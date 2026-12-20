package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaHost;

/**
 * Seam for one binding slice to register its packages on the engine host.
 *
 * <p>OpenMW equivalent: one {@code init*Packages} function in
 * apps/openmw/mwlua/luabindings.cpp (for example {@code initGlobalPackages},
 * luabindings.cpp:45-54 @ f4bec41), whose returned packages LuaManager adds to
 * the script container (luamanagerimp.cpp:154-162 @ f4bec41). The shared
 * contract for this slice named no binding classes, so slices register through
 * this interface instead: a slice hands {@link LuaGameHost} a method reference
 * such as {@code CoreBindings::register} and is called once from
 * {@link LuaGameHost#init()}.
 */
@FunctionalInterface
public interface LuaBindingPackage {
    /** Add this slice's modules to {@code host} (for example {@code host.addModule("openmw.core", ...)}). */
    void register(LuaHost host);
}
