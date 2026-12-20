package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * World table: OpenMW {@code openmw.world} package (worldbindings.cpp @ f4bec41;
 * registered at luabindings.cpp:52). Time controls, cell getters, object
 * creation, and the vfx sub-table. The mwscript sub-table and core time
 * bindings are other slices (worldbindings.cpp:160,163) and stay empty here.
 */
public final class WorldBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.world";

    /** Live-world operations. Every default is the empty result. */
    public interface Callbacks {
        // worldbindings.cpp:74-82 advanceTime. Wiring: actor.TimeAdvancer / ClearCycle hour.
        default void advanceTime(double hours) { }

        // worldbindings.cpp:84 setGameTimeScale. Wiring: game clock scale.
        default void setGameTimeScale(double scale) { }

        // worldbindings.cpp:85-87 setSimulationTimeScale. Wiring: simulation clock scale.
        default void setSimulationTimeScale(double scale) { }

        // worldbindings.cpp:89-92 pause/unpause(tag); "paused" when tag is nil.
        default void pause(String tag) { }
        default void unpause(String tag) { }
        default List<String> pausedTags() { return List.of(); }

        // worldbindings.cpp:60-65 checkGameInitialized gate for createObject/createRecord.
        // Wiring: app started state.
        default boolean gameInitialized() { return false; }

        // worldbindings.cpp:103-124 cell getters. Return CellBindings snapshots.
        // Wiring: esm.EsmFile / render.CellSceneBuilder loaded cells.
        default Map<String, Object> cellByName(String name) { return null; }
        default Map<String, Object> cellById(String stringId) { return null; }
        default Map<String, Object> exteriorCell(int x, int y, Object cellOrName) { return null; }
        default List<Map<String, Object>> cells() { return List.of(); }

        // worldbindings.cpp:166-167 activeActors/players.
        // Wiring: render.NpcMannequin live actors; player handle.
        default List<Map<String, Object>> activeActors() { return List.of(); }
        default List<Map<String, Object>> players() { return List.of(); }

        // worldbindings.cpp:169-177 createObject (draft-cell object, disabled).
        // Wiring: placed-object creation in render.CellSceneBuilder.
        default Map<String, Object> createObject(String recordId, int count) { return null; }

        // worldbindings.cpp:178-183 getObjectByFormId. Wiring: ESM4 form-id lookup.
        default Map<String, Object> objectByFormId(String formId) { return null; }

        // worldbindings.cpp:186-254 createRecord overloads; here type + field map.
        // Wiring: esm generated-record store (esm.GeneratedRecords).
        default Map<String, Object> createRecord(String type, Map<String, Object> fields) { return null; }

        // worldbindings.cpp:256-281 standard activation/use actions.
        // Wiring: render.CellSceneBuilder activation (doors, containers, items).
        default void runStandardActivation(long objectHandle, long actorHandle) { }
        default void runStandardUse(long objectHandle, long actorHandle, boolean force) { }

        // animationbindings.cpp:290-329 openmw.vfx (initWorldVfxBindings).
        // Wiring: render projectile/VFX spawn (render.ProjectilePool).
        default void vfxRemove(String vfxId) { }
        default void vfxSpawn(String model, double[] pos, String texture, double scale,
                              boolean magicVfx, boolean useAmbientLight, String vfxId, boolean loop) { }
    }

    private final Callbacks callbacks;

    public WorldBindings() {
        this(new Callbacks() { });
    }

    public WorldBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // worldbindings.cpp:67-286 initWorldPackage @ f4bec41.
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.function("advanceTime", args -> {
            double hours = args.number(1);
            // worldbindings.cpp:75-76.
            if (hours <= 0.0) {
                throw new IllegalArgumentException("Time may only be advanced forward");
            }
            callbacks.advanceTime(hours);
            return null;
        });
        api.function("setGameTimeScale", args -> {
            callbacks.setGameTimeScale(args.number(1));
            return null;
        });
        api.function("setSimulationTimeScale", args -> {
            callbacks.setSimulationTimeScale(args.number(1));
            return null;
        });
        api.function("pause", args -> {
            callbacks.pause(args.isNil(1) ? "paused" : args.string(1));
            return null;
        });
        api.function("unpause", args -> {
            callbacks.unpause(args.isNil(1) ? "paused" : args.string(1));
            return null;
        });
        api.function("getPausedTags", args -> {
            // worldbindings.cpp:93-98: table mapping each tag to itself.
            Map<String, Object> result = new LinkedHashMap<>();
            for (String tag : callbacks.pausedTags()) {
                result.put(tag, tag);
            }
            return result;
        });
        api.function("getCellByName", args -> callbacks.cellByName(args.string(1)));
        api.function("getCellById", args -> callbacks.cellById(args.string(1)));
        api.function("getExteriorCell", args -> callbacks.exteriorCell(
                (int) args.number(1), (int) args.number(2), args.value(3)));
        api.function("cells", args -> callbacks.cells());
        api.function("activeActors", args -> callbacks.activeActors());
        api.function("players", args -> callbacks.players());
        api.function("createObject", args -> {
            checkGameInitialized(callbacks);
            int count = args.isNil(2) ? 1 : (int) args.number(2);
            return callbacks.createObject(args.string(1), count);
        });
        api.function("getObjectByFormId", args -> callbacks.objectByFormId(args.string(1)));
        api.function("createRecord", args -> {
            checkGameInitialized(callbacks);
            return callbacks.createRecord(args.string(1), ObjectBindings.mapValue(args, 2));
        });
        api.function("_runStandardActivationAction", args -> {
            callbacks.runStandardActivation(ObjectBindings.handleId(args, 1), ObjectBindings.handleId(args, 2));
            return null;
        });
        api.function("_runStandardUseAction", args -> {
            callbacks.runStandardUse(ObjectBindings.handleId(args, 1),
                    ObjectBindings.handleId(args, 2), args.bool(3));
            return null;
        });
        installVfx(api, callbacks);
        // worldbindings.cpp:163 mwscript sub-package belongs to the MWScript slice.
        api.table("mwscript", unused -> { });
    }

    // worldbindings.cpp:60-65 checkGameInitialized @ f4bec41.
    private static void checkGameInitialized(Callbacks callbacks) {
        if (!callbacks.gameInitialized()) {
            throw new IllegalArgumentException("This function cannot be used until the game is fully initialized.");
        }
    }

    // animationbindings.cpp:300-326 vfx.spawn with options @ f4bec41.
    private static void installVfx(LuaBindings api, Callbacks callbacks) {
        api.table("vfx", vfx -> {
            vfx.function("remove", args -> {
                callbacks.vfxRemove(args.string(1));
                return null;
            });
            vfx.function("spawn", args -> {
                Map<String, Object> options = ObjectBindings.mapValue(args, 3);
                boolean magicVfx = ObjectBindings.optBool(options, "mwMagicVfx", true);
                String texture = ObjectBindings.optString(options, "particleTextureOverride", "");
                double scale = ObjectBindings.optDouble(options, "scale", 1.0);
                String vfxId = ObjectBindings.optString(options, "vfxId", "");
                boolean loop = ObjectBindings.optBool(options, "loop", false);
                boolean useAmbientLight = ObjectBindings.optBool(options, "useAmbientLight", true);
                callbacks.vfxSpawn(args.string(1), vecArg(args, 2), texture, scale,
                        magicVfx, useAmbientLight, vfxId, loop);
                return null;
            });
        });
    }

    private static double[] vecArg(io.github.sosgames.engine.lua.LuaArgs args, int index) {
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
}
