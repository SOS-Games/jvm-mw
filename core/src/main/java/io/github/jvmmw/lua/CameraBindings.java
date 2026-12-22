package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.List;

/**
 * {@code openmw.camera} package: OpenMW
 * {@code apps/openmw/mwlua/camerabindings.cpp} @ f4bec41 with the
 * function list from that file's api assignments. Angles cross in
 * radians (upstream getPitch/getYaw negate the engine values; the seam
 * owns that conversion). MODE values mirror the upstream camera mode
 * order (FirstPerson=0, ThirdPerson=1, ...); only the values the Lua
 * docs name are relied on by mods.
 */
public final class CameraBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.camera";

    /** Live camera operations. Defaults are first-person neutral values. */
    public interface Callbacks {
        // camerabindings.cpp MODE/getMode/getQueuedMode/setMode
        // MWRender::Camera::Mode (mwrender/camera.hpp:31-35 @ f4bec41): Static=0.
        default int mode() { return 1; }
        default Integer queuedMode() { return null; }
        default void setMode(int mode, boolean force) { }
        default void allowCharacterDeferredRotation(boolean allow) { }
        default void showCrosshair(boolean show) { }
        default double[] trackedPosition() { return new double[]{0, 0, 0}; }
        default double[] position() { return new double[]{0, 0, 0}; }
        default double pitch() { return 0; }
        default double yaw() { return 0; }
        default double roll() { return 0; }
        default void setStaticPosition(double[] pos) { }
        default void setPitch(double radians) { }
        default void setYaw(double radians) { }
        default void setRoll(double radians) { }
        default void setExtraPitch(double radians) { }
        default void setExtraYaw(double radians) { }
        default void setExtraRoll(double radians) { }
        default void setProjectionOffset(double[] offset) { }
        default double extraPitch() { return 0; }
        default double extraYaw() { return 0; }
        default double extraRoll() { return 0; }
        default double[] projectionOffset() { return new double[]{0, 0, 0}; }
        default double thirdPersonDistance() { return 0; }
        default void setPreferredThirdPersonDistance(double distance) { }
        default double[] firstPersonOffset() { return new double[]{0, 0, -20}; }
        default void setFirstPersonOffset(double[] offset) { }
        default double[] focalPreferredOffset() { return new double[]{0, 0}; }
        default void setFocalPreferredOffset(double[] offset) { }
        default double focalTransitionSpeed() { return 0; }
        default void setFocalTransitionSpeed(double speed) { }
        default void instantTransition() { }
        default int collisionType() { return 0; }
        default void setCollisionType(int collisionType) { }
        default double baseFieldOfView() { return 0; }
        default double fieldOfView() { return 0; }
        default void setFieldOfView(double radians) { }
        default double baseViewDistance() { return 0; }
        default double viewDistance() { return 0; }
        default void setViewDistance(double distance) { }
        default List<Double> viewTransform() { return List.of(); }
        default double[] viewportToWorldVector(double x, double y) { return new double[]{0, 0, 0}; }
        default double[] worldToViewportVector(double[] pos) { return new double[]{0, 0}; }
    }

    private final Callbacks callbacks;

    public CameraBindings() {
        this(new Callbacks() { });
    }

    public CameraBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // camerabindings.cpp:17-140 initCameraPackage @ f4bec41.
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        // MWRender::Camera::Mode (mwrender/camera.hpp:31-35 @ f4bec41).
        api.table("MODE", table -> {
            table.number("Static", 0);
            table.number("FirstPerson", 1);
            table.number("ThirdPerson", 2);
            table.number("Vanity", 3);
            table.number("Preview", 4);
        });
        api.function("getMode", args -> (long) callbacks.mode());
        api.function("getQueuedMode", args -> {
            Integer queued = callbacks.queuedMode();
            return queued == null ? null : queued.longValue();
        });
        api.function("setMode", args -> {
            callbacks.setMode((int) args.number(1), args.bool(2));
            return null;
        });
        api.function("allowCharacterDeferredRotation", args -> {
            callbacks.allowCharacterDeferredRotation(args.bool(1));
            return null;
        });
        api.function("showCrosshair", args -> {
            callbacks.showCrosshair(args.bool(1));
            return null;
        });
        api.function("getTrackedPosition", args -> ObjectBindings.vec(callbacks.trackedPosition()));
        api.function("getPosition", args -> ObjectBindings.vec(callbacks.position()));
        api.function("getPitch", args -> callbacks.pitch());
        api.function("getYaw", args -> callbacks.yaw());
        api.function("getRoll", args -> callbacks.roll());
        api.function("setStaticPosition", args -> {
            callbacks.setStaticPosition(NearbyBindings.vec(args, 1));
            return null;
        });
        api.function("setPitch", args -> {
            callbacks.setPitch(args.number(1));
            return null;
        });
        api.function("setYaw", args -> {
            callbacks.setYaw(args.number(1));
            return null;
        });
        api.function("setRoll", args -> {
            callbacks.setRoll(args.number(1));
            return null;
        });
        api.function("setExtraPitch", args -> {
            callbacks.setExtraPitch(args.number(1));
            return null;
        });
        api.function("setExtraYaw", args -> {
            callbacks.setExtraYaw(args.number(1));
            return null;
        });
        api.function("setExtraRoll", args -> {
            callbacks.setExtraRoll(args.number(1));
            return null;
        });
        api.function("setProjectionOffset", args -> {
            callbacks.setProjectionOffset(NearbyBindings.vec(args, 1));
            return null;
        });
        api.function("getExtraPitch", args -> callbacks.extraPitch());
        api.function("getExtraYaw", args -> callbacks.extraYaw());
        api.function("getExtraRoll", args -> callbacks.extraRoll());
        api.function("getProjectionOffset", args -> ObjectBindings.vec(callbacks.projectionOffset()));
        api.function("getThirdPersonDistance", args -> callbacks.thirdPersonDistance());
        api.function("setPreferredThirdPersonDistance", args -> {
            callbacks.setPreferredThirdPersonDistance(args.number(1));
            return null;
        });
        api.function("getFirstPersonOffset", args -> ObjectBindings.vec(callbacks.firstPersonOffset()));
        api.function("setFirstPersonOffset", args -> {
            callbacks.setFirstPersonOffset(NearbyBindings.vec(args, 1));
            return null;
        });
        api.function("getFocalPreferredOffset", args -> ObjectBindings.vec(callbacks.focalPreferredOffset()));
        api.function("setFocalPreferredOffset", args -> {
            callbacks.setFocalPreferredOffset(NearbyBindings.vec(args, 1));
            return null;
        });
        api.function("getFocalTransitionSpeed", args -> callbacks.focalTransitionSpeed());
        api.function("setFocalTransitionSpeed", args -> {
            callbacks.setFocalTransitionSpeed(args.number(1));
            return null;
        });
        api.function("instantTransition", args -> {
            callbacks.instantTransition();
            return null;
        });
        api.function("getCollisionType", args -> (long) callbacks.collisionType());
        api.function("setCollisionType", args -> {
            callbacks.setCollisionType((int) args.number(1));
            return null;
        });
        api.function("getBaseFieldOfView", args -> callbacks.baseFieldOfView());
        api.function("getFieldOfView", args -> callbacks.fieldOfView());
        api.function("setFieldOfView", args -> {
            callbacks.setFieldOfView(args.number(1));
            return null;
        });
        api.function("getBaseViewDistance", args -> callbacks.baseViewDistance());
        api.function("getViewDistance", args -> callbacks.viewDistance());
        api.function("setViewDistance", args -> {
            callbacks.setViewDistance(args.number(1));
            return null;
        });
        api.function("getViewTransform", args -> callbacks.viewTransform());
        api.function("viewportToWorldVector", args -> ObjectBindings.vec(
                callbacks.viewportToWorldVector(args.number(1), args.number(2))));
        api.function("worldToViewportVector", args -> ObjectBindings.vec(
                callbacks.worldToViewportVector(NearbyBindings.vec(args, 1))));
    }
}
