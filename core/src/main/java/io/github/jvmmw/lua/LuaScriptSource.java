package io.github.jvmmw.lua;

/**
 * Reads Lua source by virtual path. Returns {@code null} when the path is absent.
 *
 * <p>OpenMW reads script source from the virtual file system and treats a missing
 * file as "script not added" (components/lua/scriptscontainer.hpp:130-134
 * @ f4bec41: returns false if the file is not found). The engine host's
 * {@code ScriptResolver} has the same shape, so {@link LuaGameHost} installs this
 * source as the resolver for {@code require} as well.
 */
@FunctionalInterface
public interface LuaScriptSource {
    /** Source for {@code path} (forward slashes), or {@code null} when absent. */
    String read(String path);
}
