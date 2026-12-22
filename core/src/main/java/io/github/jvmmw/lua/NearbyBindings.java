package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.List;
import java.util.Map;

/**
 * {@code openmw.nearby} package ported from OpenMW
 * {@code apps/openmw/mwlua/nearbybindings.cpp} @ f4bec41 (local scripts
 * upstream, luabindings.cpp:65; installed for every container here).
 *
 * <p>DIFFERS: the six object lists are functions returning fresh lists
 * instead of snapshot list userdata (engine static tables), ray casts are
 * terrain/actor approximations behind the seam, and the async variants
 * are no-ops (Lua callbacks cannot cross into Java timers).</p>
 */
public final class NearbyBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.nearby";

    /** Live-world queries. Every default is the empty result. */
    public interface Callbacks {
        // nearbybindings.cpp:112 castRay -> {hit, hitPos, hitNormal, hitObject}
        default Map<String, Object> castRay(double[] from, double[] to, Map<String, Object> options) {
            return miss();
        }

        // nearbybindings.cpp:153 castRenderingRay
        default Map<String, Object> castRenderingRay(double[] from, double[] to, Map<String, Object> options) {
            return castRay(from, to, options);
        }

        // nearbybindings.cpp:242 getObjectByFormId
        default Map<String, Object> objectByFormId(String formId) { return null; }

        // Object lists (nearbybindings.cpp:159-175).
        default List<Map<String, Object>> activators() { return List.of(); }
        default List<Map<String, Object>> actors() { return List.of(); }
        default List<Map<String, Object>> containers() { return List.of(); }
        default List<Map<String, Object>> doors() { return List.of(); }
        default List<Map<String, Object>> items() { return List.of(); }
        default List<Map<String, Object>> players() { return List.of(); }

        // nearbybindings.cpp findPath -> {path, status}; status mirrors
        // DetourNavigator::Status declaration order (Success=0 ...).
        default Map<String, Object> findPath(double[] from, double[] to, Map<String, Object> options) {
            return Map.of("path", List.of(), "status", 2L);
        }

        // nearbybindings.cpp findRandomPointAroundCircle
        default double[] findRandomPointAroundCircle(double[] position, double maxRadius,
                Map<String, Object> options) {
            return null;
        }

        // nearbybindings.cpp castNavigationRay
        default double[] castNavigationRay(double[] from, double[] to, Map<String, Object> options) {
            return null;
        }

        // nearbybindings.cpp findNearestNavMeshPosition
        default double[] findNearestNavMeshPosition(double[] position, Map<String, Object> options) {
            return null;
        }
    }

    private final Callbacks callbacks;

    public NearbyBindings() {
        this(new Callbacks() { });
    }

    public NearbyBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // nearbybindings.cpp:66-352 initNearbyPackage @ f4bec41.
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        // MWPhysics::CollisionType bits (mwphysics/collisiontype.hpp:9-21 @ f4bec41).
        api.table("COLLISION_TYPE", table -> {
            table.number("World", 1);
            table.number("Door", 2);
            table.number("Actor", 4);
            table.number("HeightMap", 8);
            table.number("Projectile", 16);
            table.number("Water", 32);
            table.number("Default", 1 | 8 | 4 | 2);
            table.number("AnyPhysical", 1 | 8 | 4 | 2 | 16 | 32);
            table.number("Camera", 64);
            table.number("VisualOnly", 128);
        });
        api.function("castRay", args -> callbacks.castRay(vec(args, 1), vec(args, 2), ObjectBindings.mapValue(args, 3)));
        api.function("castRenderingRay", args -> callbacks.castRenderingRay(vec(args, 1), vec(args, 2), ObjectBindings.mapValue(args, 3)));
        // Async variants take a Lua callback table; functions cannot cross, so they are no-ops.
        api.function("asyncCastRay", args -> null);
        api.function("asyncCastRenderingRay", args -> null);
        api.function("getObjectByFormId", args -> callbacks.objectByFormId(args.string(1)));
        // Object lists: DIFFERS (functions returning fresh lists).
        api.function("activators", args -> callbacks.activators());
        api.function("actors", args -> callbacks.actors());
        api.function("containers", args -> callbacks.containers());
        api.function("doors", args -> callbacks.doors());
        api.function("items", args -> callbacks.items());
        api.function("players", args -> callbacks.players());
        // DetourNavigator::Flag bits (detournavigator/flags.hpp:9-16 @ f4bec41).
        api.table("NAVIGATOR_FLAGS", table -> {
            table.number("Walk", 1);
            table.number("Swim", 2);
            table.number("OpenDoor", 4);
            table.number("UsePathgrid", 8);
        });
        // DetourNavigator::CollisionShapeType (0,1,2 in declaration order).
        api.table("COLLISION_SHAPE_TYPE", table -> {
            table.number("Aabb", 0);
            table.number("RotatingBox", 1);
            table.number("Cylinder", 2);
        });
        // DetourNavigator::Status declaration order (Success=0 ... FindStraightPathFailed=9).
        api.table("FIND_PATH_STATUS", table -> {
            String[] names = {"Success", "PartialPath", "NavMeshNotFound", "StartPolygonNotFound",
                    "EndPolygonNotFound", "TargetPolygonNotFound", "MoveAlongSurfaceFailed",
                    "FindPathOverPolygonsFailed", "InitNavMeshQueryFailed", "FindStraightPathFailed"};
            for (int i = 0; i < names.length; i++) {
                table.number(names[i], i);
            }
        });
        api.function("findPath", args -> callbacks.findPath(vec(args, 1), vec(args, 2), ObjectBindings.mapValue(args, 3)));
        api.function("findRandomPointAroundCircle", args -> {
            double radius = args.isNil(2) ? 0 : args.number(2);
            double[] point = callbacks.findRandomPointAroundCircle(vec(args, 1), radius, ObjectBindings.mapValue(args, 3));
            return point == null ? null : ObjectBindings.vec(point);
        });
        api.function("castNavigationRay", args -> {
            double[] point = callbacks.castNavigationRay(vec(args, 1), vec(args, 2), ObjectBindings.mapValue(args, 3));
            return point == null ? null : ObjectBindings.vec(point);
        });
        api.function("findNearestNavMeshPosition", args -> {
            double[] point = callbacks.findNearestNavMeshPosition(vec(args, 1), ObjectBindings.mapValue(args, 2));
            return point == null ? null : ObjectBindings.vec(point);
        });
    }

    public static Map<String, Object> miss() {
        java.util.LinkedHashMap<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("hit", false);
        return result;
    }

    public static double[] vec(io.github.sosgames.engine.lua.LuaArgs args, int index) {
        Object value = args.value(index);
        if (!(value instanceof List<?> list)) {
            throw new IllegalArgumentException("vector expected");
        }
        double[] out = new double[list.size()];
        for (int i = 0; i < list.size(); i++) {
            out[i] = ((Number) list.get(i)).doubleValue();
        }
        return out;
    }
}
