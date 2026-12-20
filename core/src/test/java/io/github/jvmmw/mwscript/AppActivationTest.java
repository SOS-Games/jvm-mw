package io.github.jvmmw.mwscript;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.github.jvmmw.actor.PlayerIdentity;
import io.github.jvmmw.esm.CellRef;

/** AppActivation branches (interpretercontext.cpp:440-459 @ f4bec41), fakes over a real AppWorld. */
class AppActivationTest {

    private static CellRef ref(String refId, String scriptId) {
        CellRef ref = new CellRef();
        ref.refId = refId;
        ref.scriptId = scriptId;
        return ref;
    }

    /** Real AppWorld over no live cell: scriptOf answers from the ref alone. */
    private static AppWorld world() {
        return new AppWorld(() -> null, new PlayerIdentity(), null);
    }

    @Test
    void scriptedActivationReturnsPtrAndSkipsActivator() {
        AtomicInteger runs = new AtomicInteger();
        AtomicInteger activations = new AtomicInteger();
        AppActivation activation = new AppActivation(() -> null, world(),
            r -> { runs.incrementAndGet(); return true; },
            (r, a) -> { activations.incrementAndGet(); return null; });
        CellRef ref = ref("statue", "statuescript");
        CellRef actor = ref("player", "");

        // Handled by the script: the activated handle itself comes back, no default activation.
        assertSame(ref, activation.executeActivation(ref, actor));
        assertEquals(1, runs.get());
        assertEquals(0, activations.get());
    }

    @Test
    void failedScriptRunFallsThroughToActivatorVerbatim() {
        AtomicInteger activations = new AtomicInteger();
        CellRef target = ref("other", "");
        AppActivation activation = new AppActivation(() -> null, world(),
            r -> false,
            (r, a) -> { activations.incrementAndGet(); return target; });
        CellRef ref = ref("statue", "statuescript");

        // MwScriptManager.run false (compile fail/inactive) -> default activation,
        // and its target is returned verbatim for the context updatePtr.
        assertSame(target, activation.executeActivation(ref, ref("player", "")));
        assertEquals(1, activations.get());
    }

    @Test
    void emptyScriptOfGoesStraightToActivator() {
        AtomicInteger runs = new AtomicInteger();
        AtomicInteger activations = new AtomicInteger();
        AppActivation activation = new AppActivation(() -> null, world(),
            r -> { runs.incrementAndGet(); return true; },
            (r, a) -> { activations.incrementAndGet(); return r; });
        CellRef ref = ref("statue", "");

        assertSame(ref, activation.executeActivation(ref, null));
        assertEquals(0, runs.get());
        assertEquals(1, activations.get());
    }

    @Test
    void nonCellRefHasNoScriptAndNoDefaultActivation() {
        AtomicInteger runs = new AtomicInteger();
        AtomicInteger activations = new AtomicInteger();
        AppActivation activation = new AppActivation(() -> null, world(),
            r -> { runs.incrementAndGet(); return true; },
            (r, a) -> { activations.incrementAndGet(); return r; });

        assertNull(activation.executeActivation(new Object(), ref("player", "")));
        assertNull(activation.executeActivation(null, null));
        assertEquals(0, runs.get());
        assertEquals(0, activations.get());
    }

    @Test
    void activatorReturningPtrOrNullPassesThrough() {
        CellRef ref = ref("statue", "");
        AppActivation selfTarget = new AppActivation(() -> null, world(), r -> false, (r, a) -> r);
        assertSame(ref, selfTarget.executeActivation(ref, null));

        AppActivation noDefault = new AppActivation(() -> null, world(), r -> false, (r, a) -> null);
        assertNull(noDefault.executeActivation(ref, null));
        assertNull(noDefault.executeActivation(ref("statue", "s"), null));
    }

    @Test
    void activateByRefIsScriptedOrActivatorNonNull() {
        CellRef ref = ref("statue", "statuescript");
        AtomicInteger activations = new AtomicInteger();
        AppActivation scripted = new AppActivation(() -> null, world(),
            r -> true,
            (r, a) -> { activations.incrementAndGet(); return r; });
        assertEquals(true, scripted.activateByRef(ref, null));
        assertEquals(0, activations.get());

        AppActivation byDefault = new AppActivation(() -> null, world(), r -> false, (r, a) -> r);
        assertEquals(true, byDefault.activateByRef(ref, null));

        AppActivation unhandled = new AppActivation(() -> null, world(), r -> false, (r, a) -> null);
        assertEquals(false, unhandled.activateByRef(ref, null));
        assertEquals(false, unhandled.activateByRef(null, null));
    }
}
