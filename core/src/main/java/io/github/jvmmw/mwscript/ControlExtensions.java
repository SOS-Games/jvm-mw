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
 * Control opcodes (apps/openmw/mwscript/controlextensions.cpp:26-246 @ f4bec41) and their
 * compiler keywords (components/compiler/extensions0.cpp:119-157 @ f4bec41). Opcode ids and
 * the control-name table are components/compiler/opcodes.hpp:114-158 @ f4bec41; movement-flag
 * values are apps/openmw/mwmechanics/creaturestats.hpp:238-243 @ f4bec41.
 *
 * <p>Input-manager, world and creature-stats services with no Java source yet sit behind
 * {@link Callbacks} (default no-op/false); wiring replaces that one install call. References
 * travel as ref-id strings, as in the other extension sets.
 */
public final class ControlExtensions {

    // OpenMW components/compiler/opcodes.hpp:128-157 @ f4bec41
    public static final int OPCODE_ENABLE = 0x200007e;
    public static final int OPCODE_DISABLE = 0x2000085;
    public static final int OPCODE_TOGGLE_COLLISION = 0x2000130;
    public static final int OPCODE_CLEAR_FORCE_RUN = 0x2000154;
    public static final int OPCODE_CLEAR_FORCE_RUN_EXPLICIT = 0x2000155;
    public static final int OPCODE_FORCE_RUN = 0x2000156;
    public static final int OPCODE_FORCE_RUN_EXPLICIT = 0x2000157;
    public static final int OPCODE_CLEAR_FORCE_JUMP = 0x2000258;
    public static final int OPCODE_CLEAR_FORCE_JUMP_EXPLICIT = 0x2000259;
    public static final int OPCODE_FORCE_JUMP = 0x200025a;
    public static final int OPCODE_FORCE_JUMP_EXPLICIT = 0x200025b;
    public static final int OPCODE_CLEAR_FORCE_MOVE_JUMP = 0x200025c;
    public static final int OPCODE_CLEAR_FORCE_MOVE_JUMP_EXPLICIT = 0x200025d;
    public static final int OPCODE_FORCE_MOVE_JUMP = 0x200025e;
    public static final int OPCODE_FORCE_MOVE_JUMP_EXPLICIT = 0x200025f;
    public static final int OPCODE_CLEAR_FORCE_SNEAK = 0x2000158;
    public static final int OPCODE_CLEAR_FORCE_SNEAK_EXPLICIT = 0x2000159;
    public static final int OPCODE_FORCE_SNEAK = 0x200015a;
    public static final int OPCODE_FORCE_SNEAK_EXPLICIT = 0x200015b;
    public static final int OPCODE_GET_DISABLED = 0x2000175;
    public static final int OPCODE_GET_PC_RUNNING = 0x20001c9;
    public static final int OPCODE_GET_PC_SNEAKING = 0x20001ca;
    public static final int OPCODE_GET_FORCE_RUN = 0x20001cb;
    public static final int OPCODE_GET_FORCE_SNEAK = 0x20001cc;
    public static final int OPCODE_GET_FORCE_RUN_EXPLICIT = 0x20001cd;
    public static final int OPCODE_GET_FORCE_SNEAK_EXPLICIT = 0x20001ce;
    public static final int OPCODE_GET_FORCE_JUMP = 0x2000260;
    public static final int OPCODE_GET_FORCE_MOVE_JUMP = 0x2000262;
    public static final int OPCODE_GET_FORCE_JUMP_EXPLICIT = 0x2000261;
    public static final int OPCODE_GET_FORCE_MOVE_JUMP_EXPLICIT = 0x2000263;

    public static final int NUMBER_OF_CONTROLS = 7;

    // OpenMW components/compiler/opcodes.hpp:118-126 @ f4bec41
    public static final String[] CONTROLS = {
        "playercontrols",
        "playerfighting",
        "playerjumping",
        "playerlooking",
        "playermagic",
        "playerviewswitch",
        "vanitymode",
    };

    // OpenMW apps/openmw/mwmechanics/creaturestats.hpp:238-243 @ f4bec41
    public static final int FLAG_FORCE_RUN = 1;
    public static final int FLAG_FORCE_SNEAK = 2;
    public static final int FLAG_FORCE_JUMP = 16;
    public static final int FLAG_FORCE_MOVE_JUMP = 32;

    /** Input-manager/world/creature-stats services (no Java source yet). */
    public interface Callbacks {
        // controlextensions.cpp:40: InputManager::toggleControlSwitch
        default void toggleControlSwitch(String control, boolean enable) {
        }

        // controlextensions.cpp:56: InputManager::getControlSwitch
        default boolean getControlSwitch(String control) {
            return false;
        }

        // controlextensions.cpp:65: World::toggleCollisionMode (returns the new state)
        default boolean toggleCollisionMode() {
            return false;
        }

        // controlextensions.cpp:86,105,118: CreatureStats::setMovementFlag / getMovementFlag
        default void setMovementFlag(String id, int flag, boolean value) {
        }

        default boolean getMovementFlag(String id, int flag) {
            return false;
        }

        // controlextensions.cpp:166-167,176-177: MechanicsManager::isRunning / isSneaking on the player
        default boolean isPlayerRunning() {
            return false;
        }

        default boolean isPlayerSneaking() {
            return false;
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

    private ControlExtensions() {
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:26-42 @ f4bec41
    public static final class OpSetControl implements MwOpcode.Opcode0 {
        private final String control;
        private final boolean enable;
        private final Callbacks callbacks;

        public OpSetControl(String control, boolean enable, Callbacks callbacks) {
            this.control = control;
            this.enable = enable;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.toggleControlSwitch(control, enable);
        }
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:44-58 @ f4bec41
    public static final class OpGetDisabled implements MwOpcode.Opcode0 {
        private final String control;
        private final Callbacks callbacks;

        public OpGetDisabled(String control, Callbacks callbacks) {
            this.control = control;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(!callbacks.getControlSwitch(control) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:60-69 @ f4bec41
    public static final class OpToggleCollision implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleCollision(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleCollisionMode();
            runtime.getContext().report(enabled ? "Collision -> On" : "Collision -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:71-88 @ f4bec41
    public static final class OpClearMovementFlag implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int flag;
        private final Callbacks callbacks;

        public OpClearMovementFlag(boolean explicit, int flag, Callbacks callbacks) {
            this.explicit = explicit;
            this.flag = flag;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            callbacks.setMovementFlag(ptr, flag, false);
        }
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:90-107 @ f4bec41
    public static final class OpSetMovementFlag implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int flag;
        private final Callbacks callbacks;

        public OpSetMovementFlag(boolean explicit, int flag, Callbacks callbacks) {
            this.explicit = explicit;
            this.flag = flag;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            callbacks.setMovementFlag(ptr, flag, true);
        }
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:109-120 @ f4bec41
    public static final class OpGetForceRun implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetForceRun(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getMovementFlag(ptr, FLAG_FORCE_RUN) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:122-133 @ f4bec41
    public static final class OpGetForceJump implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetForceJump(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getMovementFlag(ptr, FLAG_FORCE_JUMP) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:135-146 @ f4bec41
    public static final class OpGetForceMoveJump implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetForceMoveJump(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getMovementFlag(ptr, FLAG_FORCE_MOVE_JUMP) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:148-159 @ f4bec41
    public static final class OpGetForceSneak implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetForceSneak(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getMovementFlag(ptr, FLAG_FORCE_SNEAK) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:161-169 @ f4bec41
    public static final class OpGetPcRunning implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetPcRunning(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.isPlayerRunning() ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:171-179 @ f4bec41
    public static final class OpGetPcSneaking implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetPcSneaking(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.isPlayerSneaking() ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/controlextensions.cpp:181-246 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        for (int i = 0; i < NUMBER_OF_CONTROLS; i++) {
            put5(segment5, OPCODE_ENABLE + i, new OpSetControl(CONTROLS[i], true, callbacks));
            put5(segment5, OPCODE_DISABLE + i, new OpSetControl(CONTROLS[i], false, callbacks));
            put5(segment5, OPCODE_GET_DISABLED + i, new OpGetDisabled(CONTROLS[i], callbacks));
        }
        put5(segment5, OPCODE_TOGGLE_COLLISION, new OpToggleCollision(callbacks));
        // Force Run
        put5(segment5, OPCODE_CLEAR_FORCE_RUN, new OpClearMovementFlag(false, FLAG_FORCE_RUN, callbacks));
        put5(segment5, OPCODE_CLEAR_FORCE_RUN_EXPLICIT, new OpClearMovementFlag(true, FLAG_FORCE_RUN, callbacks));
        put5(segment5, OPCODE_FORCE_RUN, new OpSetMovementFlag(false, FLAG_FORCE_RUN, callbacks));
        put5(segment5, OPCODE_FORCE_RUN_EXPLICIT, new OpSetMovementFlag(true, FLAG_FORCE_RUN, callbacks));
        // Force Jump
        put5(segment5, OPCODE_CLEAR_FORCE_JUMP, new OpClearMovementFlag(false, FLAG_FORCE_JUMP, callbacks));
        put5(segment5, OPCODE_CLEAR_FORCE_JUMP_EXPLICIT, new OpClearMovementFlag(true, FLAG_FORCE_JUMP, callbacks));
        put5(segment5, OPCODE_FORCE_JUMP, new OpSetMovementFlag(false, FLAG_FORCE_JUMP, callbacks));
        put5(segment5, OPCODE_FORCE_JUMP_EXPLICIT, new OpSetMovementFlag(true, FLAG_FORCE_JUMP, callbacks));
        // Force MoveJump
        put5(segment5, OPCODE_CLEAR_FORCE_MOVE_JUMP, new OpClearMovementFlag(false, FLAG_FORCE_MOVE_JUMP, callbacks));
        put5(segment5, OPCODE_CLEAR_FORCE_MOVE_JUMP_EXPLICIT,
            new OpClearMovementFlag(true, FLAG_FORCE_MOVE_JUMP, callbacks));
        put5(segment5, OPCODE_FORCE_MOVE_JUMP, new OpSetMovementFlag(false, FLAG_FORCE_MOVE_JUMP, callbacks));
        put5(segment5, OPCODE_FORCE_MOVE_JUMP_EXPLICIT,
            new OpSetMovementFlag(true, FLAG_FORCE_MOVE_JUMP, callbacks));
        // Force Sneak
        put5(segment5, OPCODE_CLEAR_FORCE_SNEAK, new OpClearMovementFlag(false, FLAG_FORCE_SNEAK, callbacks));
        put5(segment5, OPCODE_CLEAR_FORCE_SNEAK_EXPLICIT, new OpClearMovementFlag(true, FLAG_FORCE_SNEAK, callbacks));
        put5(segment5, OPCODE_FORCE_SNEAK, new OpSetMovementFlag(false, FLAG_FORCE_SNEAK, callbacks));
        put5(segment5, OPCODE_FORCE_SNEAK_EXPLICIT, new OpSetMovementFlag(true, FLAG_FORCE_SNEAK, callbacks));

        put5(segment5, OPCODE_GET_PC_RUNNING, new OpGetPcRunning(callbacks));
        put5(segment5, OPCODE_GET_PC_SNEAKING, new OpGetPcSneaking(callbacks));
        put5(segment5, OPCODE_GET_FORCE_RUN, new OpGetForceRun(false, callbacks));
        put5(segment5, OPCODE_GET_FORCE_RUN_EXPLICIT, new OpGetForceRun(true, callbacks));
        put5(segment5, OPCODE_GET_FORCE_JUMP, new OpGetForceJump(false, callbacks));
        put5(segment5, OPCODE_GET_FORCE_JUMP_EXPLICIT, new OpGetForceJump(true, callbacks));
        put5(segment5, OPCODE_GET_FORCE_MOVE_JUMP, new OpGetForceMoveJump(false, callbacks));
        put5(segment5, OPCODE_GET_FORCE_MOVE_JUMP_EXPLICIT, new OpGetForceMoveJump(true, callbacks));
        put5(segment5, OPCODE_GET_FORCE_SNEAK, new OpGetForceSneak(false, callbacks));
        put5(segment5, OPCODE_GET_FORCE_SNEAK_EXPLICIT, new OpGetForceSneak(true, callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:119-157 @ f4bec41
    public static List<Keyword> keywords() {
        List<Keyword> keywords = new ArrayList<>();
        for (int i = 0; i < NUMBER_OF_CONTROLS; i++) {
            keywords.add(new Keyword("enable" + CONTROLS[i], false, '\0', "", OPCODE_ENABLE + i, -1));
            keywords.add(new Keyword("disable" + CONTROLS[i], false, '\0', "", OPCODE_DISABLE + i, -1));
            keywords.add(new Keyword("get" + CONTROLS[i] + "disabled", true, 'l', "", OPCODE_GET_DISABLED + i, -1));
        }
        keywords.add(new Keyword("togglecollision", false, '\0', "", OPCODE_TOGGLE_COLLISION, -1));
        keywords.add(new Keyword("tcl", false, '\0', "", OPCODE_TOGGLE_COLLISION, -1));
        keywords.add(new Keyword("clearforcerun", false, '\0', "", OPCODE_CLEAR_FORCE_RUN, OPCODE_CLEAR_FORCE_RUN_EXPLICIT));
        keywords.add(new Keyword("forcerun", false, '\0', "", OPCODE_FORCE_RUN, OPCODE_FORCE_RUN_EXPLICIT));
        keywords.add(new Keyword("clearforcejump", false, '\0', "", OPCODE_CLEAR_FORCE_JUMP, OPCODE_CLEAR_FORCE_JUMP_EXPLICIT));
        keywords.add(new Keyword("forcejump", false, '\0', "", OPCODE_FORCE_JUMP, OPCODE_FORCE_JUMP_EXPLICIT));
        keywords.add(new Keyword("clearforcemovejump", false, '\0', "", OPCODE_CLEAR_FORCE_MOVE_JUMP, OPCODE_CLEAR_FORCE_MOVE_JUMP_EXPLICIT));
        keywords.add(new Keyword("forcemovejump", false, '\0', "", OPCODE_FORCE_MOVE_JUMP, OPCODE_FORCE_MOVE_JUMP_EXPLICIT));
        keywords.add(new Keyword("clearforcesneak", false, '\0', "", OPCODE_CLEAR_FORCE_SNEAK, OPCODE_CLEAR_FORCE_SNEAK_EXPLICIT));
        keywords.add(new Keyword("forcesneak", false, '\0', "", OPCODE_FORCE_SNEAK, OPCODE_FORCE_SNEAK_EXPLICIT));
        keywords.add(new Keyword("getpcrunning", true, 'l', "", OPCODE_GET_PC_RUNNING, -1));
        keywords.add(new Keyword("getpcsneaking", true, 'l', "", OPCODE_GET_PC_SNEAKING, -1));
        keywords.add(new Keyword("getforcerun", true, 'l', "", OPCODE_GET_FORCE_RUN, OPCODE_GET_FORCE_RUN_EXPLICIT));
        keywords.add(new Keyword("getforcejump", true, 'l', "", OPCODE_GET_FORCE_JUMP, OPCODE_GET_FORCE_JUMP_EXPLICIT));
        keywords.add(new Keyword("getforcemovejump", true, 'l', "", OPCODE_GET_FORCE_MOVE_JUMP, OPCODE_GET_FORCE_MOVE_JUMP_EXPLICIT));
        keywords.add(new Keyword("getforcesneak", true, 'l', "", OPCODE_GET_FORCE_SNEAK, OPCODE_GET_FORCE_SNEAK_EXPLICIT));
        return keywords;
    }

    /** Target resolution (apps/openmw/mwscript/ref.cpp:10-26 @ f4bec41); see AnimationExtensions. */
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
