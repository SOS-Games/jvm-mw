/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Animation opcodes (apps/openmw/mwscript/animationextensions.cpp:98-106
 * @ f4bec41) and their compiler keywords (components/compiler/extensions0.cpp:69-77
 * @ f4bec41). Opcode ids are components/compiler/opcodes.hpp:65-73 @ f4bec41.
 *
 * <p>Game services with no Java source yet sit behind {@link Callbacks}
 * (default no-op); wiring replaces that one install call.
 */
public final class AnimationExtensions {

    // OpenMW components/compiler/opcodes.hpp:67-72 @ f4bec41
    public static final int OPCODE_SKIP_ANIM = 0x2000138;
    public static final int OPCODE_SKIP_ANIM_EXPLICIT = 0x2000139;
    public static final int OPCODE_PLAY_ANIM = 0x20006;
    public static final int OPCODE_PLAY_ANIM_EXPLICIT = 0x20007;
    public static final int OPCODE_LOOP_ANIM = 0x20008;
    public static final int OPCODE_LOOP_ANIM_EXPLICIT = 0x20009;

    /** Mechanics-manager animation services (no Java source yet). */
    public interface Callbacks {
        // animationextensions.cpp:41,71: ptr.getRefData().isEnabled()
        default boolean isEnabled(String id) {
            return false;
        }

        // animationextensions.cpp:29: MechanicsManager::skipAnimation
        default void skipAnimation(String id) {
        }

        // animationextensions.cpp:58-59,94: MechanicsManager::playAnimationGroup(ptr, group, mode, loops, true).
        // Play's std::numeric_limits<uint32_t>::max() loops travel as -1L.
        default void playAnimationGroup(String id, String group, int mode, long loops) {
        }
    }

    /** One compiler keyword row (components/compiler/extensions.hpp:42-57 @ f4bec41). */
    public static final class Keyword {
        public final String name;
        public final boolean function;
        public final char returnType;
        public final String args;
        public final int code;
        public final int codeExplicit;

        public Keyword(String name, boolean function, char returnType, String args, int code, int codeExplicit) {
            this.name = name;
            this.function = function;
            this.returnType = returnType;
            this.args = args;
            this.code = code;
            this.codeExplicit = codeExplicit;
        }
    }

    private AnimationExtensions() {
    }

    // OpenMW apps/openmw/mwscript/animationextensions.cpp:21-31 @ f4bec41
    public static final class OpSkipAnim implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSkipAnim(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            callbacks.skipAnimation(ptr);
        }
    }

    // OpenMW apps/openmw/mwscript/animationextensions.cpp:33-61 @ f4bec41
    public static final class OpPlayAnim implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpPlayAnim(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            if (!callbacks.isEnabled(ptr)) {
                return;
            }
            String group = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int mode = 0;
            if (arg0 == 1) {
                mode = runtime.get(0).intValue;
                runtime.pop();
                if (mode < 0 || mode > 2) {
                    throw new RuntimeException("animation mode out of range");
                }
            }
            callbacks.playAnimationGroup(ptr, group, mode, -1L);
        }
    }

    // OpenMW apps/openmw/mwscript/animationextensions.cpp:63-96 @ f4bec41
    public static final class OpLoopAnim implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpLoopAnim(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            if (!callbacks.isEnabled(ptr)) {
                return;
            }
            String group = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int loops = runtime.get(0).intValue;
            runtime.pop();
            if (loops < 0) {
                throw new RuntimeException("number of animation loops must be non-negative");
            }
            int mode = 0;
            if (arg0 == 1) {
                mode = runtime.get(0).intValue;
                runtime.pop();
                if (mode < 0 || mode > 2) {
                    throw new RuntimeException("animation mode out of range");
                }
            }
            callbacks.playAnimationGroup(ptr, group, mode, loops);
        }
    }

    // OpenMW apps/openmw/mwscript/animationextensions.cpp:98-106 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        put5(segment5, OPCODE_SKIP_ANIM, new OpSkipAnim(false, callbacks));
        put5(segment5, OPCODE_SKIP_ANIM_EXPLICIT, new OpSkipAnim(true, callbacks));
        put3(segment3, OPCODE_PLAY_ANIM, new OpPlayAnim(false, callbacks));
        put3(segment3, OPCODE_PLAY_ANIM_EXPLICIT, new OpPlayAnim(true, callbacks));
        put3(segment3, OPCODE_LOOP_ANIM, new OpLoopAnim(false, callbacks));
        put3(segment3, OPCODE_LOOP_ANIM_EXPLICIT, new OpLoopAnim(true, callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:69-77 @ f4bec41
    public static List<Keyword> keywords() {
        List<Keyword> keywords = new ArrayList<>();
        keywords.add(new Keyword("skipanim", false, '\0', "", OPCODE_SKIP_ANIM, OPCODE_SKIP_ANIM_EXPLICIT));
        keywords.add(new Keyword("playgroup", false, '\0', "c/l", OPCODE_PLAY_ANIM, OPCODE_PLAY_ANIM_EXPLICIT));
        keywords.add(new Keyword("loopgroup", false, '\0', "cl/l", OPCODE_LOOP_ANIM, OPCODE_LOOP_ANIM_EXPLICIT));
        return keywords;
    }

    /**
     * Target resolution (apps/openmw/mwscript/ref.cpp:10-26 @ f4bec41): explicit pops a
     * string-literal id; implicit uses the script execution target. World lookup by id
     * (getPtr/searchPtr) has no Java source yet, so the id itself travels to the callbacks.
     */
    private static String target(MwRuntime runtime, boolean explicit) {
        if (explicit) {
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            return id;
        }
        return runtime.getContext().getTarget();
    }

    private static void put5(Map<Integer, MwOpcode.Opcode0> segment, int code, MwOpcode.Opcode0 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 5:" + code);
        }
        segment.put(code, opcode);
    }

    private static void put3(Map<Integer, MwOpcode.Opcode1> segment, int code, MwOpcode.Opcode1 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 3:" + code);
        }
        segment.put(code, opcode);
    }
}
