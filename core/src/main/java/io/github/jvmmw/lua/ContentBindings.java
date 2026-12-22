package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.Map;

/**
 * {@code openmw.content} package, minimal: OpenMW
 * {@code apps/openmw/mwlua/contentbindings.cpp} @ f4bec41 (LOAD context
 * only, luabindings.cpp:96) exposes 15 mutable record stores plus
 * {@code getFallbacks}. Engine static tables cannot be mutated by Lua
 * scripts, so stores here are read views: each store functions
 * {@code record(id)}/{@code records()}/{@code has(id)} answered from the
 * seam, and {@code getFallbacks()} returns the fallback map.
 *
 * <p>DIFFERS heavily: script writes into stores (esmfallbacks.lua) do
 * not persist, and record fields are the Java record maps. This package
 * exists so load scripts can read content at startup instead of failing
 * on a missing module.</p>
 */
public final class ContentBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.content";

    /** Content lookups. Defaults are empty. */
    public interface Callbacks {
        default Map<String, Object> record(String store, String id) { return null; }
        default Map<String, Object> records(String store) { return Map.of(); }
        default boolean has(String store, String id) { return false; }
        default Map<String, Object> fallbacks() { return Map.of(); }
        default Map<String, Object> gmsts() { return Map.of(); }
    }

    private static final String[] STORES = {
            "activators", "books", "doors", "enchantments", "gameSettings", "globals",
            "ingredients", "lights", "magicEffects", "miscs", "potions", "probes",
            "spells", "statics", "sounds"};

    private final Callbacks callbacks;

    public ContentBindings() {
        this(new Callbacks() { });
    }

    public ContentBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // contentbindings.cpp:407-430 initContentPackage @ f4bec41 (store names)
    // and :161 getFallbacks, :329 _getGMSTs.
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        for (String store : STORES) {
            api.table(store, table -> {
                table.function("record", args -> callbacks.record(store, args.string(1)));
                table.function("records", args -> callbacks.records(store));
                table.function("has", args -> callbacks.has(store, args.string(1)));
            });
        }
        api.function("getFallbacks", args -> callbacks.fallbacks());
        api.function("_getGMSTs", args -> callbacks.gmsts());
    }
}
