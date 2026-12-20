package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaArgs;
import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * GameObject table: OpenMW {@code MWLua::GObject}/{@code LObject} usertype
 * (objectbindings.cpp @ f4bec41) on the engine host.
 *
 * <p>The engine host crosses only plain data (LuaValues: nil, boolean,
 * number, string, list, map), so a game object is a Lua table handle: a map
 * whose {@code "handle"} entry is the callback's long id for the live object,
 * plus snapshot fields the callback chose to include. Functions here take
 * that map as argument 1 and pass the long handle to {@link Callbacks}; the
 * callback owns the live object. OpenMW userdata behaviour that plain tables
 * cannot carry (metatable equality, {@code tostring}, live field reads) is
 * not reproduced; property reads are functions named as in OpenMW.
 *
 * <p>Register with module name {@code "openmw.objects"} (there is no such
 * OpenMW package; OpenMW registers usertypes instead, objectbindings.cpp:692-713).
 * All callback defaults are no-op/zero/false/null so a host with no game
 * systems wired still loads scripts.
 */
public final class ObjectBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.objects";
    public static final String HANDLE_KEY = "handle";

    /** Live-object operations. Every default is the empty result. */
    public interface Callbacks {
        // ObjectId text (object.hpp:17-20 getId; objectbindings.cpp:282 id).
        // Wiring: render.CellSceneBuilder registrations / esm.CellRef ref numbers.
        default String objectId(long handle) { return ""; }

        // objectbindings.cpp:283-289 contentFile. Wiring: esm store content-file list.
        default String contentFile(long handle) { return null; }

        // objectbindings.cpp:290 isValid (!ptrOrEmpty().isEmpty()).
        // Wiring: render.SceneNode / CellSceneBuilder live-object registry.
        default boolean isValid(long handle) { return false; }

        // objectbindings.cpp:291-292 recordId. Wiring: esm.CellRef.getRefId().
        default String recordId(long handle) { return ""; }

        // objectbindings.cpp:293-299 globalVariable. Wiring: esm.CellRef global variable.
        default String globalVariable(long handle) { return null; }

        // objectbindings.cpp:300-307 cell (null in draft cell).
        // Wiring: render.CellSceneBuilder current cell for the handle.
        default Map<String, Object> cell(long handle) { return null; }

        // objectbindings.cpp:308-314 parentContainer. Wiring: esm.ContainerStore owner.
        default Map<String, Object> parentContainer(long handle) { return null; }

        // objectbindings.cpp:315-316 position. Wiring: live SceneNode world pose (TES units).
        default double[] position(long handle) { return new double[]{0, 0, 0}; }

        // objectbindings.cpp:317-318 scale. Wiring: esm.CellRef XSCL.
        default double scale(long handle) { return 0; }

        // objectbindings.cpp:319-321 rotation (quaternion x,y,z,w).
        // Wiring: live pose; actor XZ vs non-actor ZYX euler split stays in the game.
        default double[] rotation(long handle) { return new double[]{0, 0, 0, 1}; }

        // objectbindings.cpp:322-328 startingCell. Wiring: CellSceneBuilder origin cell.
        default Map<String, Object> startingCell(long handle) { return null; }

        // objectbindings.cpp:329-330 startingPosition. Wiring: esm.CellRef placement.
        default double[] startingPosition(long handle) { return new double[]{0, 0, 0}; }

        // objectbindings.cpp:331-333 startingRotation (quaternion x,y,z,w).
        default double[] startingRotation(long handle) { return new double[]{0, 0, 0, 1}; }

        // objectbindings.cpp:334-339 getBoundingBox: map with center and halfExtents lists.
        // Wiring: render collision/render bounds for the object.
        default Map<String, Object> boundingBox(long handle) { return null; }

        // objectbindings.cpp:341-343 type (record type name, e.g. "Creature").
        // Wiring: esm record type of the placed ref.
        default String type(long handle) { return ""; }

        // objectbindings.cpp:345 count. Wiring: esm.CellRef count.
        default int count(long handle) { return 0; }

        // Signed raw count (CellRef.getCount(false)); defaults to count.
        // Wiring: esm.CellRef signed count for stacked items.
        default int rawCount(long handle) { return count(handle); }

        default boolean isRemoved(long handle) { return false; }

        // objectbindings.cpp:365 enabled read. Wiring: SceneNode visibility / RefData enabled.
        default boolean isEnabled(long handle) { return false; }

        // objectbindings.cpp:366-387 enabled write (global only).
        // Wiring: render.CellSceneBuilder enable/disable of the placed object.
        default void setEnabled(long handle, boolean enable) { }

        // objectbindings.cpp:395-398 setScale (global only). Wiring: world scaleObject.
        default void setScale(long handle, double scale) { }

        // objectbindings.cpp:348-351 sendEvent. Wiring: LuaGameHost local-script event queue.
        default void sendEvent(long handle, String eventName, Object eventData) { }

        // objectbindings.cpp:353-363 activateBy. Wiring: activation path (CellSceneBuilder).
        default void activateBy(long handle, long actorHandle) { }

        // objectbindings.cpp:510-557 teleport (global only). cellOrName is a cell
        // handle map or a cell-name string; rotation is a quaternion list, an
        // euler list, or null (keep current). Wiring: JvmMwApp door/teleport placement.
        default void teleport(long handle, Object cellOrName, double[] pos, Object rotation, boolean onGround) { }

        // objectbindings.cpp:468-473 remove (global only), after binding-side
        // count validation mirroring removeFn (443-467).
        // Wiring: item take / container removal (render.ItemTake, esm.ContainerStore).
        default void removeObject(long handle, int countToRemove) { }

        // objectbindings.cpp:474-487 split (global only). Returns the new handle map.
        default Map<String, Object> split(long handle, int count) { return null; }

        // objectbindings.cpp:488-509 moveInto (global only). Wiring: esm.ContainerStore.add.
        default void moveInto(long handle, long destHandle) { }

        // objectbindings.cpp:399-415 addScript (global only). Wiring: LuaGameHost local scripts.
        default void addScript(long handle, String path, Object initData) { }

        // objectbindings.cpp:416-427 hasScript.
        default boolean hasScript(long handle, String path) { return false; }

        // objectbindings.cpp:428-440 removeScript (binding-side checks mirror OpenMW).
        default void removeScript(long handle, String path) { }

        // Script-config lookups for addScript/hasScript/removeScript checks.
        // Wiring: LuaGameHost script configuration (CUSTOM tag, autostart set).
        default boolean scriptKnown(String path) { return false; }
        default boolean scriptCustom(String path) { return false; }
        default boolean scriptAutostart(String path) { return false; }
        default boolean isStaticType(long handle) { return false; }

        // Owner block, objectbindings.cpp:213-274. Wiring: esm.CellRef owner/faction/rank.
        default String ownerRecordId(long handle) { return null; }
        default void setOwnerRecordId(long handle, String ownerId) { }
        default String ownerFactionId(long handle) { return null; }
        default void setOwnerFactionId(long handle, String factionId) { }
        default Long ownerFactionRank(long handle) { return null; }
        default void setOwnerFactionRank(long handle, long rank) { }

        // Inventory block, objectbindings.cpp:570-689. typeName null means all.
        // Wiring: esm.ContainerStore contents of the handle.
        default List<Map<String, Object>> inventoryAll(long handle, String typeName) { return List.of(); }
        default int inventoryCountOf(long handle, String recordId) { return 0; }
        default void inventoryResolve(long handle) { }
        default boolean inventoryIsResolved(long handle) { return false; }
        default Map<String, Object> inventoryFind(long handle, String recordId) { return null; }
        default List<Map<String, Object>> inventoryFindAll(long handle, String recordId) { return List.of(); }
    }

    private final Callbacks callbacks;
    private final boolean globalScripts;

    public ObjectBindings() {
        this(new Callbacks() { }, true);
    }

    public ObjectBindings(Callbacks callbacks) {
        this(callbacks, true);
    }

    public ObjectBindings(Callbacks callbacks, boolean globalScripts) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
        this.globalScripts = globalScripts;
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks, globalScripts));
    }

    // ---- shared handle helpers (used by the other binding tables) ----

    /** The long handle in a handle map passed from Lua. */
    public static long handleId(LuaArgs args, int index) {
        Object value = args.value(index);
        if (!(value instanceof Map<?, ?> map) || !(map.get(HANDLE_KEY) instanceof Number number)) {
            throw new IllegalArgumentException("object handle expected");
        }
        return number.longValue();
    }

    /** A handle map built from a callback snapshot plus its long handle. */
    public static Map<String, Object> handleTable(long handle, Map<String, Object> fields) {
        Map<String, Object> table = new LinkedHashMap<>();
        if (fields != null) {
            table.putAll(fields);
        }
        table.put(HANDLE_KEY, handle);
        return table;
    }

    public static String stringField(LuaArgs args, int index, String key) {
        Object value = args.value(index);
        if (value instanceof Map<?, ?> map && map.get(key) != null) {
            return String.valueOf(map.get(key));
        }
        return null;
    }

    public static List<Double> vec(double[] values) {
        List<Double> list = new ArrayList<>(values.length);
        for (double value : values) {
            list.add(value);
        }
        return list;
    }

    // util.hpp:13-21 fromLuaIndex/toLuaIndex @ f4bec41: i-1 and i+1.
    public static long fromLuaIndex(long index) { return index - 1; }

    public static long toLuaIndex(long index) { return index + 1; }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> mapValue(LuaArgs args, int index) {
        Object value = args.value(index);
        if (value == null) {
            return null;
        }
        // An empty Lua table crosses as an empty list; treat it as empty options.
        if (value instanceof List<?> list && list.isEmpty()) {
            return Map.of();
        }
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("table expected");
        }
        return (Map<String, Object>) map;
    }

    public static String optString(Map<String, Object> map, String key, String fallback) {
        if (map == null || map.get(key) == null) {
            return fallback;
        }
        return String.valueOf(map.get(key));
    }

    public static double optDouble(Map<String, Object> map, String key, double fallback) {
        if (map == null || !(map.get(key) instanceof Number number)) {
            return fallback;
        }
        return number.doubleValue();
    }

    public static boolean optBool(Map<String, Object> map, String key, boolean fallback) {
        if (map == null || !(map.get(key) instanceof Boolean bool)) {
            return fallback;
        }
        return bool;
    }

    // objectbindings.cpp:279-702 addBasicBindings/addOwnerbindings/addInventoryBindings @ f4bec41.
    public static void install(LuaBindings api, Callbacks cb, boolean globalScripts) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.function("id", args -> callbacks.objectId(handleId(args, 1)));
        api.function("contentFile", args -> callbacks.contentFile(handleId(args, 1)));
        api.function("isValid", args -> callbacks.isValid(handleId(args, 1)));
        api.function("recordId", args -> callbacks.recordId(handleId(args, 1)));
        api.function("globalVariable", args -> callbacks.globalVariable(handleId(args, 1)));
        api.function("cell", args -> callbacks.cell(handleId(args, 1)));
        api.function("parentContainer", args -> callbacks.parentContainer(handleId(args, 1)));
        api.function("position", args -> vec(callbacks.position(handleId(args, 1))));
        api.function("scale", args -> callbacks.scale(handleId(args, 1)));
        api.function("rotation", args -> vec(callbacks.rotation(handleId(args, 1))));
        api.function("startingCell", args -> callbacks.startingCell(handleId(args, 1)));
        api.function("startingPosition", args -> vec(callbacks.startingPosition(handleId(args, 1))));
        api.function("startingRotation", args -> vec(callbacks.startingRotation(handleId(args, 1))));
        api.function("getBoundingBox", args -> callbacks.boundingBox(handleId(args, 1)));
        api.function("type", args -> callbacks.type(handleId(args, 1)));
        api.function("count", args -> callbacks.count(handleId(args, 1)));
        api.function("sendEvent", args -> {
            callbacks.sendEvent(handleId(args, 1), args.string(2), args.value(3));
            return null;
        });
        api.function("activateBy", args -> {
            callbacks.activateBy(handleId(args, 1), handleId(args, 2));
            return null;
        });
        api.function("isEnabled", args -> callbacks.isEnabled(handleId(args, 1)));
        api.function("setEnabled", args -> {
            requireGlobal(globalScripts, "enabled");
            long handle = handleId(args, 1);
            boolean enable = args.bool(2);
            // objectbindings.cpp:367-368: enabling a removed object is an error.
            if (enable && callbacks.isRemoved(handle)) {
                throw new IllegalArgumentException("Object is removed");
            }
            callbacks.setEnabled(handle, enable);
            return null;
        });
        // Owner block, objectbindings.cpp:236,260,274 (recordId/factionId/factionRank).
        api.function("getOwnerRecordId", args -> callbacks.ownerRecordId(handleId(args, 1)));
        api.function("setOwnerRecordId", args -> {
            callbacks.setOwnerRecordId(handleId(args, 1), args.isNil(2) ? null : args.string(2));
            return null;
        });
        api.function("getOwnerFactionId", args -> callbacks.ownerFactionId(handleId(args, 1)));
        api.function("setOwnerFactionId", args -> {
            callbacks.setOwnerFactionId(handleId(args, 1), args.isNil(2) ? null : args.string(2));
            return null;
        });
        // objectbindings.cpp:262-267: negative rank is nil, else toLuaIndex(rank) = rank + 1.
        api.function("getOwnerFactionRank", args -> {
            Long rank = callbacks.ownerFactionRank(handleId(args, 1));
            return rank == null || rank < 0 ? null : toLuaIndex(rank);
        });
        api.function("setOwnerFactionRank", args -> {
            long rank = Math.max(0L, args.isNil(2) ? 0L : fromLuaIndex((long) args.number(2)));
            callbacks.setOwnerFactionRank(handleId(args, 1), rank);
            return null;
        });
        installGlobal(api, callbacks, globalScripts);
        installInventory(api, callbacks);
    }

    private static void requireGlobal(boolean globalScripts, String name) {
        if (!globalScripts) {
            throw new IllegalArgumentException(name + " is available to global scripts only");
        }
    }

    private static double[] vecArg(LuaArgs args, int index) {
        Object value = args.value(index);
        if (!(value instanceof List<?> list)) {
            throw new IllegalArgumentException("vector expected");
        }
        double[] result = new double[list.size()];
        for (int i = 0; i < list.size(); i++) {
            result[i] = ((Number) list.get(i)).doubleValue();
        }
        return result;
    }

    // objectbindings.cpp:393-558 (global-only GObject methods) @ f4bec41.
    private static void installGlobal(LuaBindings api, Callbacks callbacks, boolean globalScripts) {
        api.function("setScale", args -> {
            requireGlobal(globalScripts, "setScale");
            callbacks.setScale(handleId(args, 1), args.number(2));
            return null;
        });
        api.function("addScript", args -> {
            requireGlobal(globalScripts, "addScript");
            long handle = handleId(args, 1);
            String path = args.string(2);
            // objectbindings.cpp:401-408: unknown, non-CUSTOM, and Static checks.
            if (!callbacks.scriptKnown(path)) {
                throw new IllegalArgumentException("Unknown script: " + path);
            }
            if (!callbacks.scriptCustom(path)) {
                throw new IllegalArgumentException("Script without CUSTOM tag can not be added dynamically: " + path);
            }
            if (callbacks.isStaticType(handle)) {
                throw new IllegalArgumentException("Attaching scripts to Static is not allowed: " + path);
            }
            callbacks.addScript(handle, path, args.value(3));
            return null;
        });
        api.function("hasScript", args -> {
            String path = args.string(2);
            if (!callbacks.scriptKnown(path)) {
                return false;
            }
            return callbacks.hasScript(handleId(args, 1), path);
        });
        api.function("removeScript", args -> {
            requireGlobal(globalScripts, "removeScript");
            long handle = handleId(args, 1);
            String path = args.string(2);
            // objectbindings.cpp:431-438: unknown / missing / autostarted checks.
            if (!callbacks.scriptKnown(path)) {
                throw new IllegalArgumentException("Unknown script: " + path);
            }
            if (!callbacks.hasScript(handle, path)) {
                throw new IllegalArgumentException("There is no script " + path + " on " + callbacks.objectId(handle));
            }
            if (callbacks.scriptAutostart(path)) {
                throw new IllegalArgumentException("Autostarted script can not be removed: " + path);
            }
            callbacks.removeScript(handle, path);
            return null;
        });
        api.function("remove", args -> {
            requireGlobal(globalScripts, "remove");
            long handle = handleId(args, 1);
            int count = args.isNil(2) ? callbacks.count(handle) : (int) args.number(2);
            checkRemoval(callbacks, handle, count);
            callbacks.removeObject(handle, count);
            return null;
        });
        api.function("split", args -> {
            requireGlobal(globalScripts, "split");
            long handle = handleId(args, 1);
            int count = (int) args.number(2);
            checkRemoval(callbacks, handle, count);
            return callbacks.split(handle, count);
        });
        api.function("moveInto", args -> {
            requireGlobal(globalScripts, "moveInto");
            callbacks.moveInto(handleId(args, 1), handleId(args, 2));
            return null;
        });
        api.function("teleport", args -> {
            requireGlobal(globalScripts, "teleport");
            long handle = handleId(args, 1);
            // objectbindings.cpp:514-516: count 0 means removed or mid-teleport.
            if (callbacks.count(handle) == 0) {
                throw new IllegalArgumentException("Object is either removed or already in the process of teleporting");
            }
            Object rotation = null;
            boolean onGround = false;
            Object options = args.value(4);
            if (options instanceof Map<?, ?>) {
                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) options;
                rotation = map.get("rotation");
                onGround = optBool(map, "onGround", false);
            } else if (options != null) {
                rotation = options;
            }
            callbacks.teleport(handle, args.value(2), vecArg(args, 3), rotation, onGround);
            return null;
        });
    }

    // objectbindings.cpp:443-451 removeFn validation @ f4bec41.
    private static void checkRemoval(Callbacks callbacks, long handle, int countToRemove) {
        int rawCount = callbacks.rawCount(handle);
        int currentCount = Math.abs(rawCount);
        if (countToRemove <= 0 || countToRemove > currentCount) {
            throw new IllegalArgumentException(
                    "Can't remove " + countToRemove + " of " + currentCount + " items");
        }
    }

    // objectbindings.cpp:561-690 addInventoryBindings @ f4bec41.
    private static void installInventory(LuaBindings api, Callbacks callbacks) {
        api.table("inventory", inventory -> {
            inventory.function("getAll", args -> callbacks.inventoryAll(
                    handleId(args, 1), args.isNil(2) ? null : args.string(2)));
            inventory.function("countOf", args -> callbacks.inventoryCountOf(handleId(args, 1), args.string(2)));
            inventory.function("resolve", args -> {
                callbacks.inventoryResolve(handleId(args, 1));
                return null;
            });
            inventory.function("isResolved", args -> callbacks.inventoryIsResolved(handleId(args, 1)));
            inventory.function("find", args -> callbacks.inventoryFind(handleId(args, 1), args.string(2)));
            inventory.function("findAll", args -> callbacks.inventoryFindAll(handleId(args, 1), args.string(2)));
        });
    }
}



