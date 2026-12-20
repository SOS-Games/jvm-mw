/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.function.Supplier;

import io.github.jvmmw.esm.CellRef;

/**
 * App-side {@link InterpreterContextImpl.Activation} (apps/openmw/mwscript/interpretercontext.cpp:440-459
 * @ f4bec41): a scripted activation runs the reference script inline; otherwise the
 * class default activation produces the action whose target (when non-empty and
 * different from the activated reference) the context writes back via updatePtr
 * (InterpreterContextImpl.java:483-491).
 *
 * <p>DIFFERS-by-design: upstream reaches the script manager and the class
 * activation through Environment singletons; Java injects both as seams. The
 * host is built WITH this activation, so it is late-bound through
 * {@code hostNow} and the runner closure reads the host slot at call time
 * (parent wiring precedent in MwScriptHost/AppWorld). {@code ScriptRunner}
 * returning false (compile failure, inactive target, or a caught runtime
 * failure — MwScriptManager.run, scriptmanagerimp.cpp:87-127 @ f4bec41) falls
 * through to the default activation below instead of reporting handled.
 *
 * <p>References are {@link CellRef} handles; a non-CellRef handle has no
 * script and no default activation here and yields null. This seam alone does
 * not enable the script {@code activate} opcode in MiscExtensions, which gates
 * on its own callbacks (parent follow-up, not this class).
 */
public final class AppActivation implements InterpreterContextImpl.Activation {

    /** Runs a reference script inline; false = not handled (interpretercontext.cpp:440-459 @ f4bec41). */
    public interface ScriptRunner {
        boolean run(CellRef ref);
    }

    /** Default (non-scripted) activation by reference; returns the action target or null. */
    public interface ByRefActivator {
        Object activateByRef(CellRef ref, CellRef actor);
    }

    private final Supplier<MwScriptHost> mHostNow;
    private final AppWorld mWorld;
    private final ScriptRunner mRunner;
    private final ByRefActivator mActivator;

    public AppActivation(Supplier<MwScriptHost> hostNow, AppWorld world,
                         ScriptRunner runner, ByRefActivator activator) {
        mHostNow = hostNow;
        mWorld = world;
        mRunner = runner;
        mActivator = activator;
    }

    /** Late-bound host slot (Java accessor; the host is constructed with this activation). */
    public MwScriptHost hostNow() {
        return mHostNow == null ? null : mHostNow.get();
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:440-459 @ f4bec41 (scripted branch of Class::activate)
    // The script id comes from Class::getScript (interpretercontext.cpp:57 @ f4bec41),
    // answered here by AppWorld.scriptOf over the live cell.
    public boolean tryScriptedActivation(Object ptr) {
        if (!(ptr instanceof CellRef ref) || mWorld == null || mRunner == null) {
            return false;
        }
        String scriptId = mWorld.scriptOf(ref);
        if (scriptId == null || scriptId.isEmpty()) {
            return false;
        }
        return mRunner.run(ref);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:440-459 @ f4bec41
    // action->execute(actor) runs inside the activator; a non-null target
    // different from ptr is returned verbatim so the context updatePtr's it.
    @Override
    public Object executeActivation(Object ptr, Object actor) {
        if (tryScriptedActivation(ptr)) {
            return ptr;
        }
        if (ptr instanceof CellRef ref && mActivator != null) {
            CellRef actorRef = actor instanceof CellRef cellRef ? cellRef : null;
            return mActivator.activateByRef(ref, actorRef);
        }
        return null;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:440-459 @ f4bec41 (E-key convenience over the two branches)
    public boolean activateByRef(CellRef ref, CellRef actor) {
        if (tryScriptedActivation(ref)) {
            return true;
        }
        return ref != null && mActivator != null && mActivator.activateByRef(ref, actor) != null;
    }
}
