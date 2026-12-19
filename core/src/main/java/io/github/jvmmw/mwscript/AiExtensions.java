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
 * AI opcodes (apps/openmw/mwscript/aiextensions.cpp:561-648 @ f4bec41) and their compiler
 * keywords (components/compiler/extensions0.cpp:32-66 @ f4bec41). Opcode ids are
 * components/compiler/opcodes.hpp:6-63 @ f4bec41.
 *
 * <p>AI-sequence, world-search and mechanics services with no Java source yet sit behind
 * {@link Callbacks} (default no-op/zero); wiring replaces that one install call.
 * AiSetting indexes are apps/openmw/mwmechanics/aisetting.hpp:6-12 @ f4bec41.
 */
public final class AiExtensions {

    // OpenMW components/compiler/opcodes.hpp:8-62 @ f4bec41
    public static final int OPCODE_AI_TRAVEL = 0x20000;
    public static final int OPCODE_AI_TRAVEL_EXPLICIT = 0x20001;
    public static final int OPCODE_AI_ESCORT = 0x20002;
    public static final int OPCODE_AI_ESCORT_EXPLICIT = 0x20003;
    public static final int OPCODE_AI_ESCORT_CELL = 0x20020;
    public static final int OPCODE_AI_ESCORT_CELL_EXPLICIT = 0x20021;
    public static final int OPCODE_AI_FOLLOW = 0x20022;
    public static final int OPCODE_AI_FOLLOW_EXPLICIT = 0x20023;
    public static final int OPCODE_AI_FOLLOW_CELL = 0x20024;
    public static final int OPCODE_AI_FOLLOW_CELL_EXPLICIT = 0x20025;
    public static final int OPCODE_AI_WANDER = 0x20010;
    public static final int OPCODE_AI_WANDER_EXPLICIT = 0x20011;
    public static final int OPCODE_AI_ACTIVATE = 0x2001e;
    public static final int OPCODE_AI_ACTIVATE_EXPLICIT = 0x2001f;
    public static final int OPCODE_GET_AI_PACKAGE_DONE = 0x200007c;
    public static final int OPCODE_GET_AI_PACKAGE_DONE_EXPLICIT = 0x200007d;
    public static final int OPCODE_GET_CURRENT_AI_PACKAGE = 0x20001ef;
    public static final int OPCODE_GET_CURRENT_AI_PACKAGE_EXPLICIT = 0x20001f0;
    public static final int OPCODE_GET_DETECTED = 0x20001f1;
    public static final int OPCODE_GET_DETECTED_EXPLICIT = 0x20001f2;
    public static final int OPCODE_SET_HELLO = 0x200015c;
    public static final int OPCODE_SET_HELLO_EXPLICIT = 0x200015d;
    public static final int OPCODE_SET_FIGHT = 0x200015e;
    public static final int OPCODE_SET_FIGHT_EXPLICIT = 0x200015f;
    public static final int OPCODE_SET_FLEE = 0x2000160;
    public static final int OPCODE_SET_FLEE_EXPLICIT = 0x2000161;
    public static final int OPCODE_SET_ALARM = 0x2000162;
    public static final int OPCODE_SET_ALARM_EXPLICIT = 0x2000163;
    public static final int OPCODE_MOD_HELLO = 0x20001b7;
    public static final int OPCODE_MOD_HELLO_EXPLICIT = 0x20001b8;
    public static final int OPCODE_MOD_FIGHT = 0x20001b9;
    public static final int OPCODE_MOD_FIGHT_EXPLICIT = 0x20001ba;
    public static final int OPCODE_MOD_FLEE = 0x20001bb;
    public static final int OPCODE_MOD_FLEE_EXPLICIT = 0x20001bc;
    public static final int OPCODE_MOD_ALARM = 0x20001bd;
    public static final int OPCODE_MOD_ALARM_EXPLICIT = 0x20001be;
    public static final int OPCODE_GET_HELLO = 0x20001bf;
    public static final int OPCODE_GET_HELLO_EXPLICIT = 0x20001c0;
    public static final int OPCODE_GET_FIGHT = 0x20001c1;
    public static final int OPCODE_GET_FIGHT_EXPLICIT = 0x20001c2;
    public static final int OPCODE_GET_FLEE = 0x20001c3;
    public static final int OPCODE_GET_FLEE_EXPLICIT = 0x20001c4;
    public static final int OPCODE_GET_ALARM = 0x20001c5;
    public static final int OPCODE_GET_ALARM_EXPLICIT = 0x20001c6;
    public static final int OPCODE_GET_LINE_OF_SIGHT = 0x2000222;
    public static final int OPCODE_GET_LINE_OF_SIGHT_EXPLICIT = 0x2000223;
    public static final int OPCODE_TOGGLE_AI = 0x2000224;
    public static final int OPCODE_GET_TARGET = 0x2000238;
    public static final int OPCODE_GET_TARGET_EXPLICIT = 0x2000239;
    public static final int OPCODE_START_COMBAT = 0x200023a;
    public static final int OPCODE_START_COMBAT_EXPLICIT = 0x200023b;
    public static final int OPCODE_STOP_COMBAT = 0x200023c;
    public static final int OPCODE_STOP_COMBAT_EXPLICIT = 0x200023d;
    public static final int OPCODE_FACE = 0x200024c;
    public static final int OPCODE_FACE_EXPLICIT = 0x200024d;

    // OpenMW apps/openmw/mwmechanics/aisetting.hpp:8-11 @ f4bec41
    public static final int AI_HELLO = 0;
    public static final int AI_FIGHT = 1;
    public static final int AI_FLEE = 2;
    public static final int AI_ALARM = 3;

    /** AI-sequence/world/mechanics services (no Java source yet). Ids are RefId strings. */
    public interface Callbacks {
        default boolean isActor(String id) {
            return false;
        }

        default boolean isPlayer(String id) {
            return false;
        }

        // aiextensions.cpp:57-59,88-91,126-129,173-176,248-249,355-358,396-398,556-557: AiSequence::stack.
        default void stackAiActivate(String id, String objectId, boolean repeat) {
        }

        default void stackAiTravel(String id, float x, float y, float z, boolean repeat) {
        }

        default void stackAiEscort(String id, String actorId, String cellId, int duration,
                                   float x, float y, float z, boolean repeat) {
        }

        default void stackAiWander(String id, int range, int duration, int time, List<Integer> idleList,
                                   boolean repeat) {
        }

        default void stackAiFollow(String id, String actorId, String cellId, float duration,
                                   float x, float y, float z, boolean repeat) {
        }

        default void stackAiFace(String id, float x, float y) {
        }

        // aiextensions.cpp:170: ESMStore Cell search; empty cell id also returns early (:167-168).
        default boolean cellExists(String cellId) {
            return false;
        }

        // aiextensions.cpp:188-192,410-420: package state.
        default boolean isAiPackageDone(String id) {
            return false;
        }

        default int getLastRunTypeId(String id) {
            return 0;
        }

        default boolean isDead(String id) {
            return false;
        }

        default boolean isDeathAnimationFinished(String id) {
            return false;
        }

        // aiextensions.cpp:268-321: CreatureStats AiSettings plus base-record writes.
        default int getAiSettingModified(String id, int setting) {
            return 0;
        }

        default int getAiSettingBase(String id, int setting) {
            return 0;
        }

        default void setAiSetting(String id, int setting, int value) {
        }

        default void setBaseAiSetting(String refId, int setting, int value) {
        }

        // aiextensions.cpp:435-442,457-462,508-511: World::searchPtr ("" when not found).
        default String searchActor(String id) {
            return "";
        }

        default boolean isActorDetected(String actorId, String observerId) {
            return false;
        }

        default boolean hasLineOfSight(String sourceId, String destId) {
            return false;
        }

        // aiextensions.cpp:480-493: combat target id ("" when none) and greeting state.
        default String getCombatTargetId(String id) {
            return "";
        }

        default boolean greetingInProgress(String id) {
            return false;
        }

        // aiextensions.cpp:509-511: StartCombat target guards (deleted / dead).
        default boolean isDeleted(String id) {
            return false;
        }

        default void startCombat(String actorId, String targetId) {
        }

        default void stopCombat(String actorId) {
        }

        // aiextensions.cpp:533: MechanicsManager::toggleAI returns the new enabled state.
        default boolean toggleAI() {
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

    private AiExtensions() {
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:38-61 @ f4bec41
    public static final class OpAiActivate implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpAiActivate(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            String objectId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            boolean repeat = arg0 != 0;
            for (int i = 0; i < arg0; ++i) {
                runtime.pop();
            }
            if (!callbacks.isActor(ptr) || callbacks.isPlayer(ptr)) {
                return;
            }
            callbacks.stackAiActivate(ptr, objectId, repeat);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:63-93 @ f4bec41
    public static final class OpAiTravel implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpAiTravel(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            float x = runtime.get(0).floatValue;
            runtime.pop();
            float y = runtime.get(0).floatValue;
            runtime.pop();
            float z = runtime.get(0).floatValue;
            runtime.pop();
            boolean repeat = arg0 != 0;
            for (int i = 0; i < arg0; ++i) {
                runtime.pop();
            }
            if (!callbacks.isActor(ptr) || callbacks.isPlayer(ptr)) {
                return;
            }
            callbacks.stackAiTravel(ptr, x, y, z, repeat);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:95-131 @ f4bec41
    public static final class OpAiEscort implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpAiEscort(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            String actorId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float duration = runtime.get(0).floatValue;
            runtime.pop();
            float x = runtime.get(0).floatValue;
            runtime.pop();
            float y = runtime.get(0).floatValue;
            runtime.pop();
            float z = runtime.get(0).floatValue;
            runtime.pop();
            boolean repeat = arg0 != 0;
            for (int i = 0; i < arg0; ++i) {
                runtime.pop();
            }
            if (!callbacks.isActor(ptr) || callbacks.isPlayer(ptr)) {
                return;
            }
            callbacks.stackAiEscort(ptr, actorId, "", (int) duration, x, y, z, repeat);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:133-178 @ f4bec41
    public static final class OpAiEscortCell implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpAiEscortCell(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            String actorId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String cellId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float duration = runtime.get(0).floatValue;
            runtime.pop();
            float x = runtime.get(0).floatValue;
            runtime.pop();
            float y = runtime.get(0).floatValue;
            runtime.pop();
            float z = runtime.get(0).floatValue;
            runtime.pop();
            boolean repeat = arg0 != 0;
            for (int i = 0; i < arg0; ++i) {
                runtime.pop();
            }
            if (!callbacks.isActor(ptr) || callbacks.isPlayer(ptr)) {
                return;
            }
            if (cellId.isEmpty()) {
                return;
            }
            if (!callbacks.cellExists(cellId)) {
                return;
            }
            callbacks.stackAiEscort(ptr, actorId, cellId, (int) duration, x, y, z, repeat);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:180-194 @ f4bec41
    public static final class OpGetAiPackageDone implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetAiPackageDone(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            boolean done = false;
            if (callbacks.isActor(ptr)) {
                done = callbacks.isAiPackageDone(ptr);
            }
            runtime.push(done ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:196-251 @ f4bec41
    public static final class OpAiWander implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpAiWander(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            int range = (int) runtime.get(0).floatValue;
            runtime.pop();
            int duration = (int) runtime.get(0).floatValue;
            runtime.pop();
            int time = (int) runtime.get(0).floatValue;
            runtime.pop();
            if (arg0 != 0) {
                arg0--;
                runtime.pop();
            }
            List<Integer> idleList = new ArrayList<>();
            boolean repeat = false;
            for (int i = 2; i <= 9 && arg0 != 0; ++i) {
                if (!repeat) {
                    repeat = true;
                }
                int idleValue = Math.max(0, Math.min(255, runtime.get(0).intValue));
                idleList.add(idleValue);
                runtime.pop();
                --arg0;
            }
            if (arg0 != 0) {
                repeat = runtime.get(0).intValue != 0;
                runtime.pop();
                --arg0;
            }
            for (int i = 0; i < arg0; ++i) {
                runtime.pop();
            }
            if (!callbacks.isActor(ptr) || callbacks.isPlayer(ptr)) {
                return;
            }
            callbacks.stackAiWander(ptr, range, duration, time, idleList, repeat);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:253-273 @ f4bec41
    public static final class OpGetAiSetting implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpGetAiSetting(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = 0;
            if (callbacks.isActor(ptr)) {
                value = callbacks.getAiSettingModified(ptr, index);
            }
            runtime.push(value);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:274-299 @ f4bec41
    public static final class OpModAiSetting implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpModAiSetting(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = runtime.get(0).intValue;
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            int modified = callbacks.getAiSettingBase(ptr, index) + value;
            callbacks.setAiSetting(ptr, index, modified);
            callbacks.setBaseAiSetting(ptr, index, modified);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:300-322 @ f4bec41
    public static final class OpSetAiSetting implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpSetAiSetting(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = runtime.get(0).intValue;
            runtime.pop();
            if (callbacks.isActor(ptr)) {
                callbacks.setAiSetting(ptr, index, value);
                callbacks.setBaseAiSetting(ptr, index, value);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:324-360 @ f4bec41
    public static final class OpAiFollow implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpAiFollow(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            String actorId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float duration = runtime.get(0).floatValue;
            runtime.pop();
            float x = runtime.get(0).floatValue;
            runtime.pop();
            float y = runtime.get(0).floatValue;
            runtime.pop();
            float z = runtime.get(0).floatValue;
            runtime.pop();
            boolean repeat = arg0 != 0;
            for (int i = 0; i < arg0; ++i) {
                runtime.pop();
            }
            if (!callbacks.isActor(ptr) || callbacks.isPlayer(ptr)) {
                return;
            }
            callbacks.stackAiFollow(ptr, actorId, "", duration, x, y, z, repeat);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:362-400 @ f4bec41
    public static final class OpAiFollowCell implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpAiFollowCell(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            String actorId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String cellId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float duration = runtime.get(0).floatValue;
            runtime.pop();
            float x = runtime.get(0).floatValue;
            runtime.pop();
            float y = runtime.get(0).floatValue;
            runtime.pop();
            float z = runtime.get(0).floatValue;
            runtime.pop();
            boolean repeat = arg0 != 0;
            for (int i = 0; i < arg0; ++i) {
                runtime.pop();
            }
            if (!callbacks.isActor(ptr) || callbacks.isPlayer(ptr)) {
                return;
            }
            callbacks.stackAiFollow(ptr, actorId, cellId, duration, x, y, z, repeat);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:402-422 @ f4bec41
    public static final class OpGetCurrentAiPackage implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetCurrentAiPackage(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = -1;
            if (callbacks.isActor(ptr)) {
                if (!callbacks.isDead(ptr) || !callbacks.isDeathAnimationFinished(ptr)) {
                    value = callbacks.getLastRunTypeId(ptr);
                }
            }
            runtime.push(value);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:424-443 @ f4bec41
    public static final class OpGetDetected implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetDetected(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String observer = target(runtime, explicit);
            String actorId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String actor = callbacks.searchActor(actorId);
            int value = 0;
            if (actor != null && !actor.isEmpty()) {
                value = callbacks.isActorDetected(actor, observer) ? 1 : 0;
            }
            runtime.push(value);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:445-465 @ f4bec41
    public static final class OpGetLineOfSight implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetLineOfSight(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String source = target(runtime, explicit);
            String actorId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String dest = callbacks.searchActor(actorId);
            boolean value = false;
            if (dest != null && !dest.isEmpty() && callbacks.isActor(source) && callbacks.isActor(dest)) {
                value = callbacks.hasLineOfSight(source, dest);
            }
            runtime.push(value ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:467-496 @ f4bec41
    public static final class OpGetTarget implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetTarget(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String actor = target(runtime, explicit);
            String testedTargetId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            boolean targetsAreEqual = false;
            if (callbacks.isActor(actor)) {
                String targetPtr = callbacks.getCombatTargetId(actor);
                if (targetPtr != null && !targetPtr.isEmpty()) {
                    if (targetPtr.equalsIgnoreCase(testedTargetId)) {
                        targetsAreEqual = true;
                    }
                } else if (testedTargetId.equalsIgnoreCase("Player")) {
                    if (callbacks.greetingInProgress(actor)) {
                        targetsAreEqual = true;
                    }
                }
            }
            runtime.push(targetsAreEqual ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:498-513 @ f4bec41
    public static final class OpStartCombat implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpStartCombat(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String actor = target(runtime, explicit);
            String targetId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String target = callbacks.searchActor(targetId);
            if (target != null && !target.isEmpty() && !callbacks.isDeleted(target) && !callbacks.isDead(target)) {
                callbacks.startCombat(actor, target);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:515-526 @ f4bec41
    public static final class OpStopCombat implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpStopCombat(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String actor = target(runtime, explicit);
            if (!callbacks.isActor(actor)) {
                return;
            }
            callbacks.stopCombat(actor);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:528-537 @ f4bec41
    public static final class OpToggleAi implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleAi(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleAI();
            runtime.getContext().report(enabled ? "AI -> On" : "AI -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:539-559 @ f4bec41
    public static final class OpFace implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpFace(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String actor = target(runtime, explicit);
            float x = runtime.get(0).floatValue;
            runtime.pop();
            float y = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isActor(actor) || callbacks.isPlayer(actor)) {
                return;
            }
            callbacks.stackAiFace(actor, x, y);
        }
    }

    // OpenMW apps/openmw/mwscript/aiextensions.cpp:561-648 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        put3(segment3, OPCODE_AI_ACTIVATE, new OpAiActivate(false, callbacks));
        put3(segment3, OPCODE_AI_ACTIVATE_EXPLICIT, new OpAiActivate(true, callbacks));
        put3(segment3, OPCODE_AI_TRAVEL, new OpAiTravel(false, callbacks));
        put3(segment3, OPCODE_AI_TRAVEL_EXPLICIT, new OpAiTravel(true, callbacks));
        put3(segment3, OPCODE_AI_ESCORT, new OpAiEscort(false, callbacks));
        put3(segment3, OPCODE_AI_ESCORT_EXPLICIT, new OpAiEscort(true, callbacks));
        put3(segment3, OPCODE_AI_ESCORT_CELL, new OpAiEscortCell(false, callbacks));
        put3(segment3, OPCODE_AI_ESCORT_CELL_EXPLICIT, new OpAiEscortCell(true, callbacks));
        put3(segment3, OPCODE_AI_WANDER, new OpAiWander(false, callbacks));
        put3(segment3, OPCODE_AI_WANDER_EXPLICIT, new OpAiWander(true, callbacks));
        put3(segment3, OPCODE_AI_FOLLOW, new OpAiFollow(false, callbacks));
        put3(segment3, OPCODE_AI_FOLLOW_EXPLICIT, new OpAiFollow(true, callbacks));
        put3(segment3, OPCODE_AI_FOLLOW_CELL, new OpAiFollowCell(false, callbacks));
        put3(segment3, OPCODE_AI_FOLLOW_CELL_EXPLICIT, new OpAiFollowCell(true, callbacks));
        put5(segment5, OPCODE_GET_AI_PACKAGE_DONE, new OpGetAiPackageDone(false, callbacks));
        put5(segment5, OPCODE_GET_AI_PACKAGE_DONE_EXPLICIT, new OpGetAiPackageDone(true, callbacks));
        put5(segment5, OPCODE_GET_CURRENT_AI_PACKAGE, new OpGetCurrentAiPackage(false, callbacks));
        put5(segment5, OPCODE_GET_CURRENT_AI_PACKAGE_EXPLICIT, new OpGetCurrentAiPackage(true, callbacks));
        put5(segment5, OPCODE_GET_DETECTED, new OpGetDetected(false, callbacks));
        put5(segment5, OPCODE_GET_DETECTED_EXPLICIT, new OpGetDetected(true, callbacks));
        put5(segment5, OPCODE_GET_LINE_OF_SIGHT, new OpGetLineOfSight(false, callbacks));
        put5(segment5, OPCODE_GET_LINE_OF_SIGHT_EXPLICIT, new OpGetLineOfSight(true, callbacks));
        put5(segment5, OPCODE_GET_TARGET, new OpGetTarget(false, callbacks));
        put5(segment5, OPCODE_GET_TARGET_EXPLICIT, new OpGetTarget(true, callbacks));
        put5(segment5, OPCODE_START_COMBAT, new OpStartCombat(false, callbacks));
        put5(segment5, OPCODE_START_COMBAT_EXPLICIT, new OpStartCombat(true, callbacks));
        put5(segment5, OPCODE_STOP_COMBAT, new OpStopCombat(false, callbacks));
        put5(segment5, OPCODE_STOP_COMBAT_EXPLICIT, new OpStopCombat(true, callbacks));
        put5(segment5, OPCODE_TOGGLE_AI, new OpToggleAi(callbacks));
        int[] setters = { OPCODE_SET_HELLO, OPCODE_SET_FIGHT, OPCODE_SET_FLEE, OPCODE_SET_ALARM };
        int[] modifiers = { OPCODE_MOD_HELLO, OPCODE_MOD_FIGHT, OPCODE_MOD_FLEE, OPCODE_MOD_ALARM };
        int[] getters = { OPCODE_GET_HELLO, OPCODE_GET_FIGHT, OPCODE_GET_FLEE, OPCODE_GET_ALARM };
        for (int i = 0; i < 4; i++) {
            put5(segment5, setters[i], new OpSetAiSetting(false, i, callbacks));
            put5(segment5, setters[i] + 1, new OpSetAiSetting(true, i, callbacks));
            put5(segment5, modifiers[i], new OpModAiSetting(false, i, callbacks));
            put5(segment5, modifiers[i] + 1, new OpModAiSetting(true, i, callbacks));
            put5(segment5, getters[i], new OpGetAiSetting(false, i, callbacks));
            put5(segment5, getters[i] + 1, new OpGetAiSetting(true, i, callbacks));
        }
        put5(segment5, OPCODE_FACE, new OpFace(false, callbacks));
        put5(segment5, OPCODE_FACE_EXPLICIT, new OpFace(true, callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:32-66 @ f4bec41
    public static List<Keyword> keywords() {
        List<Keyword> keywords = new ArrayList<>();
        keywords.add(new Keyword("aiactivate", false, '\0', "c/l", OPCODE_AI_ACTIVATE, OPCODE_AI_ACTIVATE_EXPLICIT));
        keywords.add(new Keyword("aitravel", false, '\0', "fff/lx", OPCODE_AI_TRAVEL, OPCODE_AI_TRAVEL_EXPLICIT));
        keywords.add(new Keyword("aiescort", false, '\0', "cffff/l", OPCODE_AI_ESCORT, OPCODE_AI_ESCORT_EXPLICIT));
        keywords.add(new Keyword("aiescortcell", false, '\0', "ccffff/l",
            OPCODE_AI_ESCORT_CELL, OPCODE_AI_ESCORT_CELL_EXPLICIT));
        keywords.add(new Keyword("aiwander", false, '\0', "fff/llllllllll",
            OPCODE_AI_WANDER, OPCODE_AI_WANDER_EXPLICIT));
        keywords.add(new Keyword("aifollow", false, '\0', "cffff/llllllll",
            OPCODE_AI_FOLLOW, OPCODE_AI_FOLLOW_EXPLICIT));
        keywords.add(new Keyword("aifollowcell", false, '\0', "ccffff/l",
            OPCODE_AI_FOLLOW_CELL, OPCODE_AI_FOLLOW_CELL_EXPLICIT));
        keywords.add(new Keyword("getaipackagedone", true, 'l', "",
            OPCODE_GET_AI_PACKAGE_DONE, OPCODE_GET_AI_PACKAGE_DONE_EXPLICIT));
        keywords.add(new Keyword("getcurrentaipackage", true, 'l', "",
            OPCODE_GET_CURRENT_AI_PACKAGE, OPCODE_GET_CURRENT_AI_PACKAGE_EXPLICIT));
        keywords.add(new Keyword("getdetected", true, 'l', "c", OPCODE_GET_DETECTED, OPCODE_GET_DETECTED_EXPLICIT));
        keywords.add(new Keyword("sethello", false, '\0', "l", OPCODE_SET_HELLO, OPCODE_SET_HELLO_EXPLICIT));
        keywords.add(new Keyword("setfight", false, '\0', "l", OPCODE_SET_FIGHT, OPCODE_SET_FIGHT_EXPLICIT));
        keywords.add(new Keyword("setflee", false, '\0', "l", OPCODE_SET_FLEE, OPCODE_SET_FLEE_EXPLICIT));
        keywords.add(new Keyword("setalarm", false, '\0', "l", OPCODE_SET_ALARM, OPCODE_SET_ALARM_EXPLICIT));
        keywords.add(new Keyword("modhello", false, '\0', "l", OPCODE_MOD_HELLO, OPCODE_MOD_HELLO_EXPLICIT));
        keywords.add(new Keyword("modfight", false, '\0', "l", OPCODE_MOD_FIGHT, OPCODE_MOD_FIGHT_EXPLICIT));
        keywords.add(new Keyword("modflee", false, '\0', "l", OPCODE_MOD_FLEE, OPCODE_MOD_FLEE_EXPLICIT));
        keywords.add(new Keyword("modalarm", false, '\0', "l", OPCODE_MOD_ALARM, OPCODE_MOD_ALARM_EXPLICIT));
        keywords.add(new Keyword("toggleai", false, '\0', "", OPCODE_TOGGLE_AI, -1));
        keywords.add(new Keyword("tai", false, '\0', "", OPCODE_TOGGLE_AI, -1));
        keywords.add(new Keyword("startcombat", false, '\0', "c",
            OPCODE_START_COMBAT, OPCODE_START_COMBAT_EXPLICIT));
        keywords.add(new Keyword("stopcombat", false, '\0', "x",
            OPCODE_STOP_COMBAT, OPCODE_STOP_COMBAT_EXPLICIT));
        keywords.add(new Keyword("gethello", true, 'l', "", OPCODE_GET_HELLO, OPCODE_GET_HELLO_EXPLICIT));
        keywords.add(new Keyword("getfight", true, 'l', "", OPCODE_GET_FIGHT, OPCODE_GET_FIGHT_EXPLICIT));
        keywords.add(new Keyword("getflee", true, 'l', "", OPCODE_GET_FLEE, OPCODE_GET_FLEE_EXPLICIT));
        keywords.add(new Keyword("getalarm", true, 'l', "", OPCODE_GET_ALARM, OPCODE_GET_ALARM_EXPLICIT));
        keywords.add(new Keyword("getlineofsight", true, 'l', "c",
            OPCODE_GET_LINE_OF_SIGHT, OPCODE_GET_LINE_OF_SIGHT_EXPLICIT));
        keywords.add(new Keyword("getlos", true, 'l', "c",
            OPCODE_GET_LINE_OF_SIGHT, OPCODE_GET_LINE_OF_SIGHT_EXPLICIT));
        keywords.add(new Keyword("gettarget", true, 'l', "c", OPCODE_GET_TARGET, OPCODE_GET_TARGET_EXPLICIT));
        keywords.add(new Keyword("face", false, '\0', "ffX", OPCODE_FACE, OPCODE_FACE_EXPLICIT));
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
