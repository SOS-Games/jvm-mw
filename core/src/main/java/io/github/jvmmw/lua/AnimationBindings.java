package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.Locale;
import java.util.Map;

/**
 * Animation table: OpenMW {@code openmw.animation} package
 * (animationbindings.cpp @ f4bec41; registered at luabindings.cpp:62).
 * Functions take an object handle map as argument 1, as in OpenMW.
 */
public final class AnimationBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.animation";

    // mwrender/bonegroup.hpp:8-11 and mwrender/blendmask.hpp:10-17 @ f4bec41.
    public static final int BONE_GROUP_LOWER_BODY = 0;
    public static final int BONE_GROUP_TORSO = 1;
    public static final int BONE_GROUP_LEFT_ARM = 2;
    public static final int BONE_GROUP_RIGHT_ARM = 3;
    public static final int NUM_BONE_GROUPS = 4;

    public static final int BLEND_MASK_LOWER_BODY = 1 << 0;
    public static final int BLEND_MASK_TORSO = 1 << 1;
    public static final int BLEND_MASK_LEFT_ARM = 1 << 2;
    public static final int BLEND_MASK_RIGHT_ARM = 1 << 3;
    public static final int BLEND_MASK_UPPER_BODY = BLEND_MASK_TORSO | BLEND_MASK_LEFT_ARM | BLEND_MASK_RIGHT_ARM;
    public static final int BLEND_MASK_ALL = BLEND_MASK_LOWER_BODY | BLEND_MASK_UPPER_BODY;

    /** Live-animation operations. Every default is the empty result. */
    public interface Callbacks {
        // animationbindings.cpp:126-128 hasAnimation. Wiring: render.NpcMannequin actor clones.
        default boolean hasAnimation(long handle) { return false; }

        // animationbindings.cpp:24-31 getMutablePtrOrThrow (enabled check).
        // Wiring: live actor enabled state.
        default boolean isEnabled(long handle) { return false; }

        // animationbindings.cpp:131-136 skipAnimationThisFrame. Wiring: mechanics skip flag.
        default void skipAnimation(long handle) { }

        // Text-key and group queries (animationbindings.cpp:138-188).
        // Wiring: render.NpcMannequin kf groups/text keys for the actor.
        default double textKeyTime(long handle, String key) { return -1; }
        default boolean isPlaying(long handle, String group) { return false; }
        default double currentTime(long handle, String group) { return -1; }
        default boolean isLooping(long handle, String group) { return false; }
        default boolean hasGroup(long handle, String group) { return false; }
        default boolean hasBone(long handle, String bone) { return false; }
        default String activeGroup(long handle, int boneGroup) { return ""; }

        // Group info triple (animationbindings.cpp:163-180): null means not playing.
        default Double completion(long handle, String group) { return null; }
        default Long loopCount(long handle, String group) { return null; }
        default Double speed(long handle, String group) { return null; }

        // Mutations (animationbindings.cpp:156-230). Wiring: NpcMannequin kf playback.
        default boolean cancel(long handle, String group) { return false; }
        default boolean setLoopingEnabled(long handle, String group, boolean enabled) { return false; }
        default void setSpeed(long handle, String group, double speed) { }
        default void clearQueue(long handle, boolean clearScripted) { }
        default void playQueued(long handle, String group, long loops, double speed,
                                String startKey, String stopKey, boolean forceLoop) { }
        default void playBlended(long handle, String group, long loops, int[] priorities, int blendMask,
                                 boolean autoDisable, double speed, String startKey, String stopKey,
                                 double startPoint, boolean forceLoop) { }

        // animationbindings.cpp:243-285 VFX on the object. Wiring: render VFX attach.
        default void addVfx(long handle, String model, String vfxId, boolean loop,
                            String boneName, String particleTexture, boolean useAmbientLight) { }
        default void removeVfx(long handle, String effectId) { }
        default void removeAllVfx(long handle) { }
    }

    private final Callbacks callbacks;

    public AnimationBindings() {
        this(new Callbacks() { });
    }

    public AnimationBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // animationbindings.cpp:80-288 initAnimationPackage @ f4bec41.
    // Priority values are mwmechanics/character.hpp:30-43 in declaration order.
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.table("PRIORITY", table -> {
            String[] names = {"Default", "WeaponLowerBody", "SneakIdleLowerBody", "SwimIdle", "Jump",
                    "Movement", "Hit", "Weapon", "Block", "Knockdown", "Torch", "Storm", "Death", "Scripted"};
            for (int i = 0; i < names.length; i++) {
                table.number(names[i], i);
            }
        });
        api.table("BLEND_MASK", table -> {
            table.number("LowerBody", BLEND_MASK_LOWER_BODY);
            table.number("Torso", BLEND_MASK_TORSO);
            table.number("LeftArm", BLEND_MASK_LEFT_ARM);
            table.number("RightArm", BLEND_MASK_RIGHT_ARM);
            table.number("UpperBody", BLEND_MASK_UPPER_BODY);
            table.number("All", BLEND_MASK_ALL);
        });
        api.table("BONE_GROUP", table -> {
            table.number("LowerBody", BONE_GROUP_LOWER_BODY);
            table.number("Torso", BONE_GROUP_TORSO);
            table.number("LeftArm", BONE_GROUP_LEFT_ARM);
            table.number("RightArm", BONE_GROUP_RIGHT_ARM);
        });
        api.function("hasAnimation", args -> callbacks.hasAnimation(ObjectBindings.handleId(args, 1)));
        api.function("skipAnimationThisFrame", args -> {
            long handle = ObjectBindings.handleId(args, 1);
            requireEnabled(callbacks, handle);
            callbacks.skipAnimation(handle);
            return null;
        });
        api.function("getTextKeyTime", args -> {
            double time = callbacks.textKeyTime(
                    requireAnimation(callbacks, ObjectBindings.handleId(args, 1)), args.string(2));
            // animationbindings.cpp:140-142: negative time is nil.
            return time >= 0f ? time : null;
        });
        api.function("isPlaying", args -> callbacks.isPlaying(
                requireAnimation(callbacks, ObjectBindings.handleId(args, 1)), args.string(2)));
        api.function("getCurrentTime", args -> {
            double time = callbacks.currentTime(
                    requireAnimation(callbacks, ObjectBindings.handleId(args, 1)), args.string(2));
            // animationbindings.cpp:149-151: negative time is nil.
            return time >= 0f ? time : null;
        });
        api.function("isLoopingAnimation", args -> callbacks.isLooping(
                requireAnimation(callbacks, ObjectBindings.handleId(args, 1)), args.string(2)));
        api.function("cancel", args -> callbacks.cancel(
                requireMutableAnimation(callbacks, ObjectBindings.handleId(args, 1)), args.string(2)));
        api.function("setLoopingEnabled", args -> callbacks.setLoopingEnabled(
                requireMutableAnimation(callbacks, ObjectBindings.handleId(args, 1)), args.string(2), args.bool(3)));
        api.function("getCompletion", args -> callbacks.completion(
                requireAnimation(callbacks, ObjectBindings.handleId(args, 1)), args.string(2)));
        api.function("getLoopCount", args -> callbacks.loopCount(
                requireAnimation(callbacks, ObjectBindings.handleId(args, 1)), args.string(2)));
        api.function("getSpeed", args -> callbacks.speed(
                requireAnimation(callbacks, ObjectBindings.handleId(args, 1)), args.string(2)));
        api.function("setSpeed", args -> {
            callbacks.setSpeed(requireMutableAnimation(callbacks, ObjectBindings.handleId(args, 1)),
                    args.string(2), args.number(3));
            return null;
        });
        api.function("getActiveGroup", args -> {
            int boneGroup = (int) args.number(2);
            // animationbindings.cpp:185-186.
            if (boneGroup < 0 || boneGroup >= NUM_BONE_GROUPS) {
                throw new IllegalArgumentException("Invalid bonegroup: " + boneGroup);
            }
            return callbacks.activeGroup(requireAnimation(callbacks, ObjectBindings.handleId(args, 1)), boneGroup);
        });
        api.function("clearAnimationQueue", args -> {
            long handle = ObjectBindings.handleId(args, 1);
            requireEnabled(callbacks, handle);
            callbacks.clearQueue(handle, args.bool(2));
            return null;
        });
        installPlay(api, callbacks);
        api.function("hasGroup", args -> callbacks.hasGroup(
                requireAnimation(callbacks, ObjectBindings.handleId(args, 1)), args.string(2)));
        api.function("hasBone", args -> callbacks.hasBone(
                requireAnimation(callbacks, ObjectBindings.handleId(args, 1)), args.string(2)));
        installVfx(api, callbacks);
    }

    // animationbindings.cpp:24-50 getMutablePtrOrThrow/get*AnimationOrThrow @ f4bec41.
    private static long requireEnabled(Callbacks callbacks, long handle) {
        if (!callbacks.isEnabled(handle)) {
            throw new IllegalArgumentException("Can't use a disabled object");
        }
        return handle;
    }

    private static long requireAnimation(Callbacks callbacks, long handle) {
        if (!callbacks.hasAnimation(handle)) {
            throw new IllegalArgumentException("Object has no animation");
        }
        return handle;
    }

    private static long requireMutableAnimation(Callbacks callbacks, long handle) {
        requireEnabled(callbacks, handle);
        return requireAnimation(callbacks, handle);
    }

    // animationbindings.cpp:52-77 getPriorityArgument and 197-230 playQueued/playBlended @ f4bec41.
    static int[] priorityArgument(Map<String, Object> options) {
        int[] priorities = new int[NUM_BONE_GROUPS];
        Object priority = options == null ? null : options.get("priority");
        if (priority instanceof Number number) {
            // animationbindings.cpp:61-62: a plain priority fills every bone group.
            java.util.Arrays.fill(priorities, number.intValue());
            return priorities;
        }
        if (priority instanceof Map<?, ?> table) {
            for (Map.Entry<?, ?> entry : table.entrySet()) {
                int group;
                int value;
                try {
                    group = Integer.parseInt(String.valueOf(entry.getKey()));
                    value = ((Number) entry.getValue()).intValue();
                } catch (RuntimeException ex) {
                    throw new IllegalArgumentException(
                            "Priority table must consist of BoneGroup-Priority pairs only");
                }
                if (group < 0 || group >= NUM_BONE_GROUPS) {
                    throw new IllegalArgumentException("Invalid bonegroup: " + group);
                }
                priorities[group] = value;
            }
            return priorities;
        }
        return priorities;
    }

    private static void installPlay(LuaBindings api, Callbacks callbacks) {
        api.function("playQueued", args -> {
            long handle = requireEnabled(callbacks, ObjectBindings.handleId(args, 1));
            String group = args.string(2);
            Map<String, Object> options = ObjectBindings.mapValue(args, 3);
            if (options == null) {
                // animationbindings.cpp:208-212 overload without options.
                callbacks.playQueued(handle, group, Integer.MAX_VALUE, 1, "start", "stop", false);
            } else {
                // animationbindings.cpp:199-203: loops defaults to uint32 max.
                long loops = options.get("loops") instanceof Number n ? n.longValue() : 4294967295L;
                callbacks.playQueued(handle, group, loops,
                        ObjectBindings.optDouble(options, "speed", 1.0),
                        ObjectBindings.optString(options, "startKey", "start"),
                        ObjectBindings.optString(options, "stopKey", "stop"),
                        ObjectBindings.optBool(options, "forceLoop", false));
            }
            return null;
        });
        api.function("playBlended", args -> {
            long handle = requireMutableAnimation(callbacks, ObjectBindings.handleId(args, 1));
            String group = args.string(2);
            Map<String, Object> options = ObjectBindings.mapValue(args, 3);
            // animationbindings.cpp:215-223 defaults; group is lower-cased (225).
            long loops = options != null && options.get("loops") instanceof Number n ? n.longValue() : 0L;
            int blendMask = options != null && options.get("blendMask") instanceof Number n
                    ? n.intValue() : BLEND_MASK_ALL;
            boolean looping = callbacks.isLooping(handle, group.toLowerCase(Locale.ROOT));
            callbacks.playBlended(handle, group.toLowerCase(Locale.ROOT), loops, priorityArgument(options),
                    blendMask, ObjectBindings.optBool(options, "autoDisable", true),
                    ObjectBindings.optDouble(options, "speed", 1.0),
                    ObjectBindings.optString(options, "startKey", "start"),
                    ObjectBindings.optString(options, "stopKey", "stop"),
                    ObjectBindings.optDouble(options, "startPoint", 0.0),
                    ObjectBindings.optBool(options, "forceLoop", false) || looping);
            return null;
        });
    }

    // animationbindings.cpp:243-285 addVfx/removeVfx/removeAllVfx @ f4bec41.
    private static void installVfx(LuaBindings api, Callbacks callbacks) {
        api.function("addVfx", args -> {
            long handle = ObjectBindings.handleId(args, 1);
            Map<String, Object> options = ObjectBindings.mapValue(args, 3);
            callbacks.addVfx(handle, args.string(2),
                    ObjectBindings.optString(options, "vfxId", ""),
                    ObjectBindings.optBool(options, "loop", false),
                    ObjectBindings.optString(options, "boneName", ""),
                    ObjectBindings.optString(options, "particleTextureOverride", ""),
                    ObjectBindings.optBool(options, "useAmbientLight", true));
            return null;
        });
        api.function("removeVfx", args -> {
            callbacks.removeVfx(ObjectBindings.handleId(args, 1), args.string(2));
            return null;
        });
        api.function("removeAllVfx", args -> {
            callbacks.removeAllVfx(ObjectBindings.handleId(args, 1));
            return null;
        });
    }
}

