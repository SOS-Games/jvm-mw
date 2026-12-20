package io.github.jvmmw.lua;

import io.github.jvmmw.vfs.VfsManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * {@link LuaScriptSource} over the jvm-mw {@link VfsManager} (BSA archives plus
 * loose data directories, last registered source wins).
 */
public final class VfsLuaScriptSource implements LuaScriptSource {
    private final VfsManager vfs;

    public VfsLuaScriptSource(VfsManager vfs) {
        if (vfs == null) {
            throw new IllegalArgumentException("vfs");
        }
        this.vfs = vfs;
    }

    // OpenMW scriptscontainer.hpp:130-134 @ f4bec41 (file not found -> script not added;
    // here: absent or unreadable -> null, so the caller fails safe)
    @Override
    public String read(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        VfsManager.Source source = vfs.get(path);
        if (source == null || !vfs.exists(path)) {
            return null;
        }
        try {
            return new String(source.readBytes(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }
}
