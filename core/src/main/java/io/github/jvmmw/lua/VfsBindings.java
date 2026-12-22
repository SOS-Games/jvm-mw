package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.List;

/**
 * {@code openmw.vfs} package subset: OpenMW
 * {@code apps/openmw/mwlua/vfsbindings.cpp} @ f4bec41 exposes file
 * objects (open/lines with stream userdata). This port provides
 * {@code fileExists}, {@code pathsWithPrefix}, {@code type}, and
 * {@code lines} as a whole-file list (DIFFERS: no streaming file
 * userdata; {@code open} reads the file into a table with
 * {@code content}).
 */
public final class VfsBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.vfs";

    /** VFS queries. */
    public interface Callbacks {
        default boolean fileExists(String path) { return false; }
        default List<String> pathsWithPrefix(String prefix) { return List.of(); }
        /** "file", "directory", or null when absent (vfsbindings.cpp:330-338). */
        default String type(String path) { return null; }
        default String readText(String path) { return null; }
        default List<String> lines(String path) { return List.of(); }
    }

    private final Callbacks callbacks;

    public VfsBindings() {
        this(new Callbacks() { });
    }

    public VfsBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // vfsbindings.cpp:202-345 initVFSPackage @ f4bec41 (subset, see class doc).
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.function("fileExists", args -> callbacks.fileExists(args.string(1)));
        api.function("pathsWithPrefix", args -> callbacks.pathsWithPrefix(args.string(1)));
        api.function("type", args -> callbacks.type(args.string(1)));
        api.function("lines", args -> callbacks.lines(args.string(1)));
        api.function("open", args -> {
            String path = args.string(1);
            String content = callbacks.readText(path);
            if (content == null) {
                return null;
            }
            java.util.Map<String, Object> file = new java.util.LinkedHashMap<>();
            file.put("content", content);
            file.put("path", path);
            return file;
        });
    }
}
