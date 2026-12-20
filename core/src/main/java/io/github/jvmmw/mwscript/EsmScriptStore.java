/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmScript;

/**
 * Script texts over {@code EsmFile.scripts} (apps/openmw/mwscript/
 * scriptmanagerimp.cpp:44,144,171 @ f4bec41: the ESMStore Script finds the
 * Java {@link MwScriptManager.ScriptStore} callback reads).
 *
 * <p>DIFFERS (startup scripts): upstream {@code GlobalScripts::addStartup}
 * (globalscripts.cpp:192-218 @ f4bec41) starts "main" (:197) plus every
 * {@code Store<StartScript>} id (:199-203). Java has no StartScript store and
 * {@link EsmScript} carries no startup flag (id/text/counts/names only), so
 * {@link #startupScriptIds()} returns ["main"] when a main script exists and
 * nothing otherwise. {@link GlobalScripts#addStartup()} also prepends "main"
 * itself; re-adding a running desc is a no-op there, so the overlap is silent.
 *
 * <p>Two-phase init: the store must exist before {@link MwScriptManager}, and
 * the manager needs the store, so the {@link Locals.Source} is handed out by
 * {@link #localsSource(MwScriptManager)} after construction. No static state.
 */
public final class EsmScriptStore implements MwScriptManager.ScriptStore {

    private final EsmFile mEsmFile;

    public EsmScriptStore(EsmFile esmFile) {
        mEsmFile = esmFile;
    }

    private EsmScript scriptOf(String id) {
        return mEsmFile.scripts.get(id.toLowerCase(Locale.ROOT));
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:44 @ f4bec41
    @Override
    public boolean exists(String id) {
        return scriptOf(id) != null;
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:51 @ f4bec41
    // (mScriptText of the found record; absent reads "" because compile guards with exists)
    @Override
    public String textOf(String id) {
        EsmScript script = scriptOf(id);
        return script == null || script.text == null ? "" : script.text;
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:144-152 @ f4bec41
    // (compileAll iterates the store; here: map insertion order)
    @Override
    public List<String> scriptIds() {
        return new ArrayList<>(mEsmFile.scripts.keySet());
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:192-218 @ f4bec41
    // ("main" at :197; StartScript iteration at :199-203 has no Java store — DIFFERS above)
    @Override
    public List<String> startupScriptIds() {
        return mEsmFile.scripts.containsKey("main") ? List.of("main") : List.of();
    }

    /**
     * Locals lookup delegating to the manager (apps/openmw/mwscript/
     * scriptmanagerimp.cpp:155-201 @ f4bec41 getLocals; globalscripts.cpp:287-303
     * @ f4bec41 for the registered-global branch).
     */
    public Locals.Source localsSource(MwScriptManager manager) {
        return new Locals.Source() {
            @Override
            public Locals.Declarations declarationsFor(String scriptId) {
                return manager.getLocals(scriptId);
            }

            @Override
            public Locals globalLocalsFor(String scriptId) {
                return manager.getGlobalScripts().globalLocalsFor(scriptId);
            }
        };
    }
}
