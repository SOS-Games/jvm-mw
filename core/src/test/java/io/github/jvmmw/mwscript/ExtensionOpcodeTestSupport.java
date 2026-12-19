package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;

/** Shared fakes for the extension opcode tests (no direct OpenMW counterpart). */
final class ExtensionOpcodeTestSupport {

    private ExtensionOpcodeTestSupport() {
    }

    static MwRuntime runtime(FakeContext context, String... strings) {
        MwProgram program = new MwProgram();
        program.strings = strings;
        MwRuntime runtime = new MwRuntime();
        runtime.configure(program, context);
        return runtime;
    }

    static final class FakeContext implements MwContext {
        String target = "actor1";
        final List<String> reports = new ArrayList<>();
        final List<String> messages = new ArrayList<>();

        @Override public String getTarget() { return target; }
        @Override public int getLocalShort(int index) { return 0; }
        @Override public int getLocalLong(int index) { return 0; }
        @Override public float getLocalFloat(int index) { return 0f; }
        @Override public void setLocalShort(int index, int value) { }
        @Override public void setLocalLong(int index, int value) { }
        @Override public void setLocalFloat(int index, float value) { }
        @Override public void messageBox(String message, List<String> buttons) { messages.add(message); }
        @Override public void report(String message) { reports.add(message); }
        @Override public int getGlobalShort(String name) { return 0; }
        @Override public int getGlobalLong(String name) { return 0; }
        @Override public float getGlobalFloat(String name) { return 0f; }
        @Override public void setGlobalShort(String name, int value) { }
        @Override public void setGlobalLong(String name, int value) { }
        @Override public void setGlobalFloat(String name, float value) { }
        @Override public List<String> getGlobals() { return List.of(); }
        @Override public char getGlobalType(String name) { return 'l'; }
        @Override public String getActionBinding(String action) { return ""; }
        @Override public String getActorName() { return ""; }
        @Override public String getNPCRace() { return ""; }
        @Override public String getNPCClass() { return ""; }
        @Override public String getNPCFaction() { return ""; }
        @Override public String getNPCRank() { return ""; }
        @Override public String getPCName() { return ""; }
        @Override public String getPCRace() { return ""; }
        @Override public String getPCClass() { return ""; }
        @Override public String getPCRank() { return ""; }
        @Override public String getPCNextRank() { return ""; }
        @Override public int getPCBounty() { return 0; }
        @Override public String getCurrentCellName() { return ""; }
        @Override public int getMemberShort(String id, String name, boolean global) { return 0; }
        @Override public int getMemberLong(String id, String name, boolean global) { return 0; }
        @Override public float getMemberFloat(String id, String name, boolean global) { return 0f; }
        @Override public void setMemberShort(String id, String name, int value, boolean global) { }
        @Override public void setMemberLong(String id, String name, int value, boolean global) { }
        @Override public void setMemberFloat(String id, String name, float value, boolean global) { }
    }
}
