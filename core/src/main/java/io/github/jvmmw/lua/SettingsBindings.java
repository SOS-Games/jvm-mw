package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaApiModule;
import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code openmw.storage} package ported from OpenMW
 * {@code components/lua/storage.cpp} @ f4bec41 (the Lua settings
 * storage used by {@code scripts/omw/settings/*}) onto the engine
 * {@link LuaBindings} allow-list.
 *
 * <p>DIFFERS (engine limit): upstream {@code globalSection(name)} /
 * {@code playerSection(name)} return a {@code Section} userdata
 * with {@code get/getCopy/set/asTable/subscribe/reset/
 * removeOnExit/setLifeTime} methods (storage.cpp:127-169). Engine
 * callbacks can only return data (boolean/number/string/List/Map),
 * never callable tables, so the section getters here return a
 * snapshot map of the section values (the {@code asTable} /
 * {@code getCopy} semantics, storage.cpp:118-125,133-137) and the
 * section operations are exposed flattened on the package as
 * {@code globalSectionGet}, {@code playerSectionSet}, etc.
 * {@code subscribe} is SKIPPED: Lua function values cannot cross
 * into Java at all (engine {@code LuaValues.fromLua}). Read-only
 * sections reject writes with the upstream message
 * {@code "Access to storage is read only"} (storage.cpp:151,156,
 * 161,166), enforced here before the seam is touched.</p>
 *
 * <p>Values sit behind {@link Store}; the no-arg constructor uses
 * empty, active, no-op stores in PLAYER mode (the mode of player
 * scripts, storage.cpp:194-208).</p>
 */
public final class SettingsBindings implements LuaApiModule, LuaBindingPackage {
    public static final String MODULE_NAME = "openmw.storage";

    /** Shared-contract alias (sibling slices name this MODULE). */
    public static final String MODULE = MODULE_NAME;

    // OpenMW components/lua/storage.hpp:84-89 @ f4bec41 (LifeTime order).
    public static final int LIFE_TIME_PERSISTENT = 0;
    public static final int LIFE_TIME_GAME_SESSION = 1;
    public static final int LIFE_TIME_TEMPORARY = 2;

    /** Script-context variants of the package (storage.cpp:171-234). */
    public enum Mode {
        GLOBAL,
        LOCAL,
        PLAYER,
        MENU,
        LOAD
    }

    /** Java backing for one storage side (global or player). */
    public interface Store {
        // storage.hpp:127-131 (checkIfActive).
        default boolean active() {
            return true;
        }

        // storage.cpp:130-135 (Section::get / getCopy; nil when absent).
        default Object get(String section, String key) {
            return null;
        }

        // storage.cpp:164-168 (Section::set; null value erases upstream).
        default void set(String section, String key, Object value) {
        }

        // storage.cpp:118-125 (Section::asTable copy).
        default Map<String, Object> sectionValues(String section) {
            return Map.of();
        }

        // storage.cpp:316-323 (getAllSections keys).
        default List<String> sectionNames() {
            return List.of();
        }

        // storage.cpp:149-153 (Section::reset; null clears upstream).
        default void reset(String section, Map<String, Object> values) {
        }

        // storage.hpp:109 (default LifeTime::Persistent).
        default int lifeTime(String section) {
            return LIFE_TIME_PERSISTENT;
        }

        // storage.cpp:159-163 (Section::setLifeTime).
        default void setLifeTime(String section, int lifeTime) {
        }
    }

    private final Store globalStore;
    private final Store playerStore;
    private final Mode mode;

    public SettingsBindings() {
        this(emptyStore(), emptyStore(), Mode.PLAYER);
    }

    public SettingsBindings(Store globalStore, Store playerStore, Mode mode) {
        this.globalStore = globalStore == null ? emptyStore() : globalStore;
        this.playerStore = playerStore == null ? emptyStore() : playerStore;
        this.mode = mode == null ? Mode.PLAYER : mode;
    }

    /** Register with safe defaults into an existing bindings table. */
    public static void register(LuaBindings bindings) {
        new SettingsBindings().install(bindings);
    }

    /** Static-install form matching the sibling slices. */
    public static void install(LuaBindings bindings, Store globalStore, Store playerStore, Mode mode) {
        new SettingsBindings(globalStore, playerStore, mode).install(bindings);
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, globalStore, playerStore, mode));
    }

    public static Store emptyStore() {
        return new Store() {
        };
    }

    @Override
    public String name() {
        return MODULE_NAME;
    }

    // OpenMW components/lua/storage.cpp:171-234 @ f4bec41
    // (initGlobal/Local/Player/Menu/LoadPackage, mode-switched).
    @Override
    public void install(LuaBindings api) {
        // storage.cpp:22-30 (registerLifeTime).
        api.table("LIFE_TIME", lifeTime -> {
            lifeTime.number("Persistent", LIFE_TIME_PERSISTENT);
            lifeTime.number("GameSession", LIFE_TIME_GAME_SESSION);
            lifeTime.number("Temporary", LIFE_TIME_TEMPORARY);
        });

        boolean globalMutable = mode == Mode.GLOBAL;
        boolean playerMutable = mode == Mode.PLAYER || mode == Mode.MENU;

        // storage.cpp:176-179 (GLOBAL), 188-190 (LOCAL, read-only),
        // 200-202 (PLAYER), 218-220 (MENU), 230-232 (LOAD has none).
        // DIFFERS: one registry serves every container, so section objects
        // stay writable in PLAYER mode too (the settings framework writes
        // global sections there); read-only applies to the flattened ops.
        if (mode != Mode.LOAD) {
            api.function("globalSection", args -> sectionObject(globalStore, args.string(1), false));
        }
        // storage.cpp:203-205 (PLAYER), 215-217 (MENU), 230-232 (LOAD).
        if (mode == Mode.PLAYER || mode == Mode.MENU || mode == Mode.LOAD) {
            api.function("playerSection", args -> sectionObject(playerStore, args.string(1), mode == Mode.LOAD));
        }
        // storage.cpp:179 (GLOBAL allGlobalSections).
        if (mode == Mode.GLOBAL) {
            api.function("allGlobalSections", args -> allSnapshots(globalStore, false));
        }
        // storage.cpp:206 (PLAYER), 221 (MENU) allPlayerSections.
        if (mode == Mode.PLAYER || mode == Mode.MENU) {
            api.function("allPlayerSections", args -> allSnapshots(playerStore, !playerMutable));
        }

        installSectionOps(api, "global", globalStore, globalMutable, mode != Mode.LOAD);
        installSectionOps(api, "player", playerStore, playerMutable,
                mode == Mode.PLAYER || mode == Mode.MENU || mode == Mode.LOAD);
    }

    /**
     * Flattened Section methods (storage.cpp:127-169) for one side:
     * {@code <side>SectionGet/GetCopy/AsTable} always (read-only
     * sections allow reads), the mutators only when mutable.
     */
    private void installSectionOps(LuaBindings api, String side, Store store, boolean mutable, boolean present) {
        if (!present) {
            return;
        }
        String prefix = side + "Section";
        api.function(prefix + "Get", args -> {
            checkActive(store);
            return store.get(args.string(1), args.string(2));
        });
        api.function(prefix + "GetCopy", args -> {
            checkActive(store);
            return store.get(args.string(1), args.string(2));
        });
        api.function(prefix + "AsTable", args -> snapshot(store, args.string(1)));
        if (!mutable) {
            return;
        }
        api.function(prefix + "Set", args -> {
            checkActive(store);
            store.set(args.string(1), args.string(2), args.count() > 2 ? args.value(3) : null);
            return null;
        });
        api.function(prefix + "Reset", args -> {
            checkActive(store);
            store.reset(args.string(1), tableArg(args, 2));
            return null;
        });
        // storage.cpp:154-158 (removeOnExit == LifeTime::Temporary).
        api.function(prefix + "RemoveOnExit", args -> {
            checkActive(store);
            store.setLifeTime(args.string(1), LIFE_TIME_TEMPORARY);
            return null;
        });
        // storage.cpp:159-163 (setLifeTime).
        api.function(prefix + "SetLifeTime", args -> {
            checkActive(store);
            store.setLifeTime(args.string(1), (int) args.number(2));
            return null;
        });
    }

    private static Map<String, Object> tableArg(io.github.sosgames.engine.lua.LuaArgs args, int index) {
        if (args.count() < index || args.isNil(index)) {
            return null;
        }
        Object value = args.value(index);
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                copy.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return copy;
        }
        // An empty Lua table crosses as an empty list (engine
        // LuaValues sequence test); accept it as an empty table.
        if (value instanceof List<?> list && list.isEmpty()) {
            return new LinkedHashMap<>();
        }
        throw new IllegalStateException("table expected, got " + value.getClass().getSimpleName());
    }

    // storage.hpp:127-131 @ f4bec41 (inactive storage message).
    private static void checkActive(Store store) {
        if (!store.active()) {
            throw new IllegalStateException("Trying to access inactive storage");
        }
    }

    private static Map<String, Object> snapshot(Store store, String section) {
        checkActive(store);
        Map<String, Object> values = store.sectionValues(section);
        return values == null ? Map.of() : new LinkedHashMap<>(values);
    }

    /**
     * Section userdata shape (storage.cpp:127-169 @ f4bec41): data fields
     * plus get/getCopy/asTable/subscribe/reset/removeOnExit/setLifeTime/set
     * methods. Colon calls pass the section as argument 1 (ignored here).
     * DIFFERS: data fields are a snapshot (upstream is a live view; get()
     * reads live), and subscribe callbacks never fire (Lua functions
     * cannot cross into Java).
     */
    private static io.github.sosgames.engine.lua.LuaObjectTable sectionObject(
            Store store, String section, boolean readOnly) {
        checkActive(store);
        io.github.sosgames.engine.lua.LuaObjectTable table =
            new io.github.sosgames.engine.lua.LuaObjectTable();
        Map<String, Object> values = store.sectionValues(section);
        if (values != null) {
            table.putAll(values);
        }
        table.putIfAbsent("get", (io.github.sosgames.engine.lua.LuaFunction) args -> {
            checkActive(store);
            return store.get(section, args.string(2));
        });
        table.putIfAbsent("getCopy", (io.github.sosgames.engine.lua.LuaFunction) args -> {
            checkActive(store);
            return store.get(section, args.string(2));
        });
        table.putIfAbsent("asTable", (io.github.sosgames.engine.lua.LuaFunction) args -> {
            checkActive(store);
            return snapshot(store, section);
        });
        table.putIfAbsent("subscribe", (io.github.sosgames.engine.lua.LuaFunction) args -> null);
        table.putIfAbsent("set", (io.github.sosgames.engine.lua.LuaFunction) args -> {
            checkActive(store);
            checkWritable(readOnly);
            store.set(section, args.string(2), args.count() > 2 ? args.value(3) : null);
            return null;
        });
        table.putIfAbsent("reset", (io.github.sosgames.engine.lua.LuaFunction) args -> {
            checkActive(store);
            checkWritable(readOnly);
            store.reset(section, tableArg(args, 2));
            return null;
        });
        table.putIfAbsent("removeOnExit", (io.github.sosgames.engine.lua.LuaFunction) args -> {
            checkActive(store);
            checkWritable(readOnly);
            store.setLifeTime(section, LIFE_TIME_TEMPORARY);
            return null;
        });
        table.putIfAbsent("setLifeTime", (io.github.sosgames.engine.lua.LuaFunction) args -> {
            checkActive(store);
            checkWritable(readOnly);
            store.setLifeTime(section, (int) args.number(2));
            return null;
        });
        return table;
    }

    private static void checkWritable(boolean readOnly) {
        if (readOnly) {
            throw new IllegalStateException("Access to storage is read only");
        }
    }

    // storage.cpp:316-323 @ f4bec41 (getAllSections), as section objects.
    private static Map<String, Object> allSnapshots(Store store, boolean readOnly) {
        checkActive(store);
        Map<String, Object> all = new LinkedHashMap<>();
        List<String> names = store.sectionNames();
        if (names != null) {
            for (String name : names) {
                all.put(name, sectionObject(store, name, readOnly));
            }
        }
        return all;
    }

    /** Names of sections known to a store, for wiring/tests. */
    public List<String> globalSectionNames() {
        List<String> names = globalStore.sectionNames();
        return names == null ? new ArrayList<>() : names;
    }

    public List<String> playerSectionNames() {
        List<String> names = playerStore.sectionNames();
        return names == null ? new ArrayList<>() : names;
    }
}
