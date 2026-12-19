/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Local/global/member variable and literal opcodes
 * (components/interpreter/localopcodes.hpp @ f4bec41). The C++
 * OpStoreMemberXXX&lt;TGlobal&gt; templates take the global flag as a
 * constructor argument; ESM::RefId::stringRefId(s) is the string s itself.
 */
public final class LocalOpcodes {

    private LocalOpcodes() {
    }

    // OpenMW components/interpreter/localopcodes.hpp:10-23 @ f4bec41
    public static final class OpStoreLocalShort implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int data = runtime.get(0).intValue;
            int index = runtime.get(1).intValue;
            runtime.getContext().setLocalShort(index, data);
            runtime.pop();
            runtime.pop();
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:25-38 @ f4bec41
    public static final class OpStoreLocalLong implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int data = runtime.get(0).intValue;
            int index = runtime.get(1).intValue;
            runtime.getContext().setLocalLong(index, data);
            runtime.pop();
            runtime.pop();
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:40-53 @ f4bec41
    public static final class OpStoreLocalFloat implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            float data = runtime.get(0).floatValue;
            int index = runtime.get(1).intValue;
            runtime.getContext().setLocalFloat(index, data);
            runtime.pop();
            runtime.pop();
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:55-63 @ f4bec41
    public static final class OpFetchIntLiteral implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int intValue = runtime.getIntegerLiteral(runtime.get(0).intValue);
            runtime.get(0).intValue = intValue;
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:65-73 @ f4bec41
    public static final class OpFetchFloatLiteral implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            float floatValue = runtime.getFloatLiteral(runtime.get(0).intValue);
            runtime.get(0).floatValue = floatValue;
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:75-84 @ f4bec41
    public static final class OpFetchLocalShort implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int index = runtime.get(0).intValue;
            int value = runtime.getContext().getLocalShort(index);
            runtime.get(0).intValue = value;
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:86-95 @ f4bec41
    public static final class OpFetchLocalLong implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int index = runtime.get(0).intValue;
            int value = runtime.getContext().getLocalLong(index);
            runtime.get(0).intValue = value;
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:97-106 @ f4bec41
    public static final class OpFetchLocalFloat implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int index = runtime.get(0).intValue;
            float value = runtime.getContext().getLocalFloat(index);
            runtime.get(0).floatValue = value;
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:108-123 @ f4bec41
    public static final class OpStoreGlobalShort implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int data = runtime.get(0).intValue;
            int index = runtime.get(1).intValue;
            String name = runtime.getStringLiteral(index);
            runtime.getContext().setGlobalShort(name, data);
            runtime.pop();
            runtime.pop();
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:125-140 @ f4bec41
    public static final class OpStoreGlobalLong implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int data = runtime.get(0).intValue;
            int index = runtime.get(1).intValue;
            String name = runtime.getStringLiteral(index);
            runtime.getContext().setGlobalLong(name, data);
            runtime.pop();
            runtime.pop();
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:142-157 @ f4bec41
    public static final class OpStoreGlobalFloat implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            float data = runtime.get(0).floatValue;
            int index = runtime.get(1).intValue;
            String name = runtime.getStringLiteral(index);
            runtime.getContext().setGlobalFloat(name, data);
            runtime.pop();
            runtime.pop();
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:159-169 @ f4bec41
    public static final class OpFetchGlobalShort implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int index = runtime.get(0).intValue;
            String name = runtime.getStringLiteral(index);
            int value = runtime.getContext().getGlobalShort(name);
            runtime.get(0).intValue = value;
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:171-181 @ f4bec41
    public static final class OpFetchGlobalLong implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int index = runtime.get(0).intValue;
            String name = runtime.getStringLiteral(index);
            int value = runtime.getContext().getGlobalLong(name);
            runtime.get(0).intValue = value;
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:183-193 @ f4bec41
    public static final class OpFetchGlobalFloat implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int index = runtime.get(0).intValue;
            String name = runtime.getStringLiteral(index);
            float value = runtime.getContext().getGlobalFloat(name);
            runtime.get(0).floatValue = value;
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:195-213 @ f4bec41
    public static final class OpStoreMemberShort implements MwOpcode.Opcode0 {
        private final boolean global;

        public OpStoreMemberShort(boolean global) {
            this.global = global;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int data = runtime.get(0).intValue;
            int index = runtime.get(1).intValue;
            String id = runtime.getStringLiteral(index);
            index = runtime.get(2).intValue;
            String variable = runtime.getStringLiteral(index);
            runtime.getContext().setMemberShort(id, variable, data, global);
            runtime.pop();
            runtime.pop();
            runtime.pop();
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:215-233 @ f4bec41
    public static final class OpStoreMemberLong implements MwOpcode.Opcode0 {
        private final boolean global;

        public OpStoreMemberLong(boolean global) {
            this.global = global;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int data = runtime.get(0).intValue;
            int index = runtime.get(1).intValue;
            String id = runtime.getStringLiteral(index);
            index = runtime.get(2).intValue;
            String variable = runtime.getStringLiteral(index);
            runtime.getContext().setMemberLong(id, variable, data, global);
            runtime.pop();
            runtime.pop();
            runtime.pop();
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:235-253 @ f4bec41
    public static final class OpStoreMemberFloat implements MwOpcode.Opcode0 {
        private final boolean global;

        public OpStoreMemberFloat(boolean global) {
            this.global = global;
        }

        @Override
        public void execute(MwRuntime runtime) {
            float data = runtime.get(0).floatValue;
            int index = runtime.get(1).intValue;
            String id = runtime.getStringLiteral(index);
            index = runtime.get(2).intValue;
            String variable = runtime.getStringLiteral(index);
            runtime.getContext().setMemberFloat(id, variable, data, global);
            runtime.pop();
            runtime.pop();
            runtime.pop();
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:255-270 @ f4bec41
    public static final class OpFetchMemberShort implements MwOpcode.Opcode0 {
        private final boolean global;

        public OpFetchMemberShort(boolean global) {
            this.global = global;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int index = runtime.get(0).intValue;
            String id = runtime.getStringLiteral(index);
            index = runtime.get(1).intValue;
            String variable = runtime.getStringLiteral(index);
            runtime.pop();
            int value = runtime.getContext().getMemberShort(id, variable, global);
            runtime.get(0).intValue = value;
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:272-287 @ f4bec41
    public static final class OpFetchMemberLong implements MwOpcode.Opcode0 {
        private final boolean global;

        public OpFetchMemberLong(boolean global) {
            this.global = global;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int index = runtime.get(0).intValue;
            String id = runtime.getStringLiteral(index);
            index = runtime.get(1).intValue;
            String variable = runtime.getStringLiteral(index);
            runtime.pop();
            int value = runtime.getContext().getMemberLong(id, variable, global);
            runtime.get(0).intValue = value;
        }
    }

    // OpenMW components/interpreter/localopcodes.hpp:289-304 @ f4bec41
    public static final class OpFetchMemberFloat implements MwOpcode.Opcode0 {
        private final boolean global;

        public OpFetchMemberFloat(boolean global) {
            this.global = global;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int index = runtime.get(0).intValue;
            String id = runtime.getStringLiteral(index);
            index = runtime.get(1).intValue;
            String variable = runtime.getStringLiteral(index);
            runtime.pop();
            float value = runtime.getContext().getMemberFloat(id, variable, global);
            runtime.get(0).floatValue = value;
        }
    }
}
