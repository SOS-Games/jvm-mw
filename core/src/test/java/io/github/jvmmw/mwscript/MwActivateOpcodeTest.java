package io.github.jvmmw.mwscript;

import io.github.jvmmw.esm.CellRef;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Activate/OnActivate flag protocol and opcode dispatch.
 * OpenMW apps/openmw/mwworld/refdata.cpp:17-23,277-303 and
 * apps/openmw/mwscript/miscextensions.cpp:341-366 @ f4bec41.
 */
class MwActivateOpcodeTest {

    // refdata.cpp:17-23 @ f4bec41: Flag_SuppressActivate / Flag_OnActivate / Flag_ActivationBuffered.
    private static final int FLAG_SUPPRESS_ACTIVATE = 1;
    private static final int FLAG_ON_ACTIVATE = 2;
    private static final int FLAG_ACTIVATION_BUFFERED = 4;

    private static final class FakeActivate implements MiscExtensions.Callbacks {
        boolean onActivateResult;
        boolean activateByScriptResult;
        boolean containerStoreResult;
        final List<String> calls = new ArrayList<>();
        final List<String> executed = new ArrayList<>();
        String onActivateId;
        String activateByScriptId;
        String hasContainerStoreId;

        @Override public boolean onActivate(String id) {
            calls.add("onActivate");
            onActivateId = id;
            return onActivateResult;
        }

        @Override public boolean activateByScript(String id) {
            calls.add("activateByScript");
            activateByScriptId = id;
            return activateByScriptResult;
        }

        @Override public boolean hasContainerStore(String id) {
            calls.add("hasContainerStore");
            hasContainerStoreId = id;
            return containerStoreResult;
        }

        @Override public void executeActivation(String id) {
            calls.add("executeActivation");
            executed.add(id);
        }
    }

    /** Delegates to one CellRef's flag protocol, mirroring the JvmMwApp misc wiring. */
    private static final class CellRefActivate implements MiscExtensions.Callbacks {
        final CellRef ref = new CellRef();
        final List<String> executed = new ArrayList<>();

        @Override public boolean onActivate(String id) { return ref.onActivate(); }
        @Override public boolean activateByScript(String id) { return ref.activateByScript(); }
        @Override public boolean hasContainerStore(String id) { return false; }
        @Override public void executeActivation(String id) { executed.add(id); }
    }

    @Test
    void flagConstantsMatchRefData() {
        // refdata.cpp:19-22 @ f4bec41.
        assertEquals(1, FLAG_SUPPRESS_ACTIVATE);
        assertEquals(2, FLAG_ON_ACTIVATE);
        assertEquals(4, FLAG_ACTIVATION_BUFFERED);
    }

    @Test
    void freshRefActivatesImmediatelyAndReportsNoBufferedActivation() {
        // refdata.cpp:79,284-295,277-282 @ f4bec41: mFlags starts 0; without
        // Flag_SuppressActivate activate() runs and changes nothing, and
        // activateByScript() reports Flag_ActivationBuffered (unset here).
        CellRef ref = new CellRef();
        assertEquals(0, ref.mFlags);
        assertTrue(ref.activate());
        assertEquals(0, ref.mFlags);
        assertFalse(ref.activateByScript());
        assertEquals(0, ref.mFlags);
    }

    @Test
    void activateBuffersOnlyWhenSuppressed() {
        // refdata.cpp:284-295 @ f4bec41: the suppressed branch sets
        // Flag_OnActivate|Flag_ActivationBuffered and returns false.
        CellRef ref = new CellRef();
        ref.mFlags = FLAG_ACTIVATION_BUFFERED;
        assertTrue(ref.activate());
        assertEquals(FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        ref.mFlags = FLAG_SUPPRESS_ACTIVATE;
        assertFalse(ref.activate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE | FLAG_ON_ACTIVATE | FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        ref.mFlags = FLAG_SUPPRESS_ACTIVATE | FLAG_ACTIVATION_BUFFERED;
        assertFalse(ref.activate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE | FLAG_ON_ACTIVATE | FLAG_ACTIVATION_BUFFERED, ref.mFlags);
    }

    @Test
    void onActivateReportsAndConsumesOnActivateFlag() {
        // refdata.cpp:297-303 @ f4bec41: returns Flag_OnActivate, always sets
        // Flag_SuppressActivate, then clears Flag_OnActivate; buffered survives.
        CellRef ref = new CellRef();
        ref.mFlags = FLAG_ON_ACTIVATE | FLAG_ACTIVATION_BUFFERED;
        assertTrue(ref.onActivate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE | FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        ref.mFlags = FLAG_ACTIVATION_BUFFERED;
        assertFalse(ref.onActivate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE | FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        ref.mFlags = 0;
        assertFalse(ref.onActivate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE, ref.mFlags);
    }

    @Test
    void activateByScriptReportsBufferedAndClearsSuppressSignals() {
        // refdata.cpp:277-282 @ f4bec41: returns Flag_ActivationBuffered and
        // clears Flag_SuppressActivate|Flag_OnActivate; the buffered bit itself stays.
        CellRef ref = new CellRef();
        ref.mFlags = FLAG_SUPPRESS_ACTIVATE | FLAG_ON_ACTIVATE | FLAG_ACTIVATION_BUFFERED;
        assertTrue(ref.activateByScript());
        assertEquals(FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        ref.mFlags = FLAG_SUPPRESS_ACTIVATE | FLAG_ON_ACTIVATE;
        assertFalse(ref.activateByScript());
        assertEquals(0, ref.mFlags);
    }

    @Test
    void suppressedActivationBuffersUntilScriptRunsIt() {
        // Full cycle through refdata.cpp:277-303 @ f4bec41 using only the three
        // protocol methods, starting from the fresh mFlags=0 (refdata.cpp:79).
        CellRef ref = new CellRef();
        assertTrue(ref.activate());
        assertEquals(0, ref.mFlags);

        assertFalse(ref.onActivate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE, ref.mFlags);

        assertFalse(ref.activate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE | FLAG_ON_ACTIVATE | FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        assertTrue(ref.onActivate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE | FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        assertTrue(ref.activateByScript());
        assertEquals(FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        // Literal quirk: nothing in refdata.cpp:277-303 clears
        // Flag_ActivationBuffered, so it keeps reporting true until suppressed again.
        assertTrue(ref.activateByScript());
        assertEquals(FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        assertTrue(ref.activate());
        assertEquals(FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        assertFalse(ref.onActivate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE | FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        assertFalse(ref.activate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE | FLAG_ON_ACTIVATE | FLAG_ACTIVATION_BUFFERED, ref.mFlags);

        assertTrue(ref.activateByScript());
        assertEquals(FLAG_ACTIVATION_BUFFERED, ref.mFlags);
    }

    @Test
    void refsDoNotShareFlags() {
        CellRef first = new CellRef();
        CellRef second = new CellRef();
        assertFalse(first.onActivate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE, first.mFlags);
        assertEquals(0, second.mFlags);
        assertTrue(second.activate());
        assertEquals(0, second.mFlags);
    }

    @Test
    void onActivatePushesCallbackResult() {
        // miscextensions.cpp:341-351 @ f4bec41: OpOnActivate pushes onActivate() at :349.
        FakeActivate fake = new FakeActivate();
        fake.onActivateResult = true;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        new MiscExtensions.OpOnActivate(false, fake).execute(runtime);
        assertEquals(1, runtime.get(0).intValue);
        assertEquals(1, runtime.getStackSize());
        assertEquals("actor1", fake.onActivateId);

        fake.onActivateResult = false;
        MwRuntime runtime2 = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        new MiscExtensions.OpOnActivate(false, fake).execute(runtime2);
        assertEquals(0, runtime2.get(0).intValue);
        assertEquals(1, runtime2.getStackSize());
    }

    @Test
    void onActivateExplicitResolvesLiteralTarget() {
        // miscextensions.cpp:347 @ f4bec41: R()(runtime) resolves the explicit
        // literal and pops it before onActivate() runs at :349.
        FakeActivate fake = new FakeActivate();
        fake.onActivateResult = true;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "door1");
        runtime.push(0);
        new MiscExtensions.OpOnActivate(true, fake).execute(runtime);
        assertEquals("door1", fake.onActivateId);
        assertEquals(1, runtime.getStackSize());
        assertEquals(1, runtime.get(0).intValue);
    }

    @Test
    void activateExecutesWhenBufferedByScriptAndSkipsContainerCheck() {
        // miscextensions.cpp:363-364 @ f4bec41: activateByScript() || getContainerStore(),
        // so a true first operand executes without consulting the container store.
        FakeActivate fake = new FakeActivate();
        fake.activateByScriptResult = true;
        fake.containerStoreResult = true;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        new MiscExtensions.OpActivate(false, fake).execute(runtime);
        assertEquals(List.of("activateByScript", "executeActivation"), fake.calls);
        assertEquals(List.of("actor1"), fake.executed);
        assertEquals("actor1", fake.activateByScriptId);
        assertTrue(fake.hasContainerStoreId == null);
    }

    @Test
    void activateExecutesWhenContainerStorePresent() {
        // miscextensions.cpp:363-364 @ f4bec41: second operand admits execution,
        // always with the player actor upstream (Java callback carries only the id).
        FakeActivate fake = new FakeActivate();
        fake.activateByScriptResult = false;
        fake.containerStoreResult = true;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        new MiscExtensions.OpActivate(false, fake).execute(runtime);
        assertEquals(List.of("activateByScript", "hasContainerStore", "executeActivation"), fake.calls);
        assertEquals(List.of("actor1"), fake.executed);
        assertEquals("actor1", fake.hasContainerStoreId);
    }

    @Test
    void activateSkipsExecutionWhenNeitherCondition() {
        // miscextensions.cpp:363-364 @ f4bec41: both operands false, no execution.
        FakeActivate fake = new FakeActivate();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        new MiscExtensions.OpActivate(false, fake).execute(runtime);
        assertEquals(List.of("activateByScript", "hasContainerStore"), fake.calls);
        assertTrue(fake.executed.isEmpty());
    }

    @Test
    void activateExplicitPassesLiteralTarget() {
        // miscextensions.cpp:361-364 @ f4bec41: explicit ptr goes to both the
        // activateByScript() check and executeActivation(ptr, getPlayer()).
        FakeActivate fake = new FakeActivate();
        fake.activateByScriptResult = true;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "door9");
        runtime.push(0);
        new MiscExtensions.OpActivate(true, fake).execute(runtime);
        assertEquals("door9", fake.activateByScriptId);
        assertEquals(List.of("door9"), fake.executed);
        assertEquals(0, runtime.getStackSize());
    }

    @Test
    void defaultCallbacksAreInert() {
        // MiscExtensions.Callbacks defaults (MiscExtensions.java:228-244) mirror
        // miscextensions.cpp:349,363-364 with false operands and a no-op in Java.
        MiscExtensions.Callbacks callbacks = new MiscExtensions.Callbacks() { };
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        new MiscExtensions.OpOnActivate(false, callbacks).execute(runtime);
        assertEquals(0, runtime.get(0).intValue);
        new MiscExtensions.OpActivate(false, callbacks).execute(runtime);
        assertEquals(1, runtime.getStackSize());
    }

    @Test
    void scriptSequenceBuffersSuppressedActivation() {
        // End to end over refdata.cpp:277-303 + miscextensions.cpp:341-366 @ f4bec41:
        // OnActivate arms suppression, the world gate buffers, OnActivate then
        // reports the buffered activation and Activate runs it.
        CellRefActivate callbacks = new CellRefActivate();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());

        new MiscExtensions.OpOnActivate(false, callbacks).execute(runtime);
        assertEquals(0, runtime.get(0).intValue);
        assertEquals(FLAG_SUPPRESS_ACTIVATE, callbacks.ref.mFlags);
        assertTrue(callbacks.executed.isEmpty());

        assertFalse(callbacks.ref.activate());
        new MiscExtensions.OpOnActivate(false, callbacks).execute(runtime);
        assertEquals(1, runtime.get(0).intValue);
        assertEquals(2, runtime.getStackSize());
        assertEquals(FLAG_SUPPRESS_ACTIVATE | FLAG_ACTIVATION_BUFFERED, callbacks.ref.mFlags);

        new MiscExtensions.OpActivate(false, callbacks).execute(runtime);
        assertEquals(List.of("actor1"), callbacks.executed);
        assertEquals(FLAG_ACTIVATION_BUFFERED, callbacks.ref.mFlags);

        assertFalse(callbacks.ref.onActivate());
        assertEquals(FLAG_SUPPRESS_ACTIVATE | FLAG_ACTIVATION_BUFFERED, callbacks.ref.mFlags);
        new MiscExtensions.OpActivate(false, callbacks).execute(runtime);
        assertEquals(List.of("actor1", "actor1"), callbacks.executed);
        assertEquals(FLAG_ACTIVATION_BUFFERED, callbacks.ref.mFlags);
    }
}
