package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

/**
 * {@code openmw.debug} package: OpenMW
 * {@code apps/openmw/mwlua/debugbindings.cpp} @ f4bec41
 * (player context). Toggles sit behind the seam; the app backs them
 * with its debug flags where they exist.
 */
public final class DebugBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.debug";

    /** Debug toggles. Defaults: god mode off, AI/collision/scripts on. */
    public interface Callbacks {
        default void toggleRenderMode(int mode) { }
        default void toggleGodMode() { }
        default boolean isGodMode() { return false; }
        default void toggleAI() { }
        default boolean isAIEnabled() { return true; }
        default void toggleCollision() { }
        default boolean isCollisionEnabled() { return true; }
        default void toggleMWScript() { }
        default boolean isMWScriptEnabled() { return true; }
        default void reloadLua() { }
        default void setNavMeshRenderMode(int mode) { }
        default void triggerShaderReload() { }
        default void setShaderHotReloadEnabled(boolean enabled) { }
    }

    private final Callbacks callbacks;

    public DebugBindings() {
        this(new Callbacks() { });
    }

    public DebugBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // debugbindings.cpp:43-86 initDebugPackage @ f4bec41.
    // RenderMode order: mwrender/rendermode.hpp:9-18 (CollisionDebug=0 ... RecastMesh=7).
    // NavMeshRenderMode: settings/navmeshrendermode.hpp (AreaType=0, UpdateFrequency=1).
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.table("RENDER_MODE", table -> {
            String[] names = {"CollisionDebug", "Wireframe", "Pathgrid", "Water", "Scene",
                    "NavMesh", "ActorsPaths", "RecastMesh"};
            for (int i = 0; i < names.length; i++) {
                table.number(names[i], i);
            }
        });
        api.function("toggleRenderMode", args -> {
            callbacks.toggleRenderMode((int) args.number(1));
            return null;
        });
        api.function("toggleGodMode", args -> {
            callbacks.toggleGodMode();
            return null;
        });
        api.function("isGodMode", args -> callbacks.isGodMode());
        api.function("toggleAI", args -> {
            callbacks.toggleAI();
            return null;
        });
        api.function("isAIEnabled", args -> callbacks.isAIEnabled());
        api.function("toggleCollision", args -> {
            callbacks.toggleCollision();
            return null;
        });
        api.function("isCollisionEnabled", args -> callbacks.isCollisionEnabled());
        api.function("toggleMWScript", args -> {
            callbacks.toggleMWScript();
            return null;
        });
        api.function("isMWScriptEnabled", args -> callbacks.isMWScriptEnabled());
        api.function("reloadLua", args -> {
            callbacks.reloadLua();
            return null;
        });
        api.table("NAV_MESH_RENDER_MODE", table -> {
            table.number("AreaType", 0);
            table.number("UpdateFrequency", 1);
        });
        api.function("setNavMeshRenderMode", args -> {
            callbacks.setNavMeshRenderMode((int) args.number(1));
            return null;
        });
        api.function("triggerShaderReload", args -> {
            callbacks.triggerShaderReload();
            return null;
        });
        api.function("setShaderHotReloadEnabled", args -> {
            callbacks.setShaderHotReloadEnabled(args.bool(1));
            return null;
        });
    }
}
