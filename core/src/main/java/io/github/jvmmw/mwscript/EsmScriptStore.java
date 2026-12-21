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
 * <p>Startup scripts: upstream {@code GlobalScripts::addStartup}
 * (globalscripts.cpp:192-218 @ f4bec41) starts "main" (:197) plus every
 * {@code Store<StartScript>} id (:199-203). Java keeps the SSCR ids parsed
 * into {@code EsmFile.startupScripts} (loadsscr.cpp:8-42 @ f4bec41) and
 * {@link #startupScriptIds()} returns them in file order.
 * {@link GlobalScripts#addStartup()} prepends "main" itself; a "main" SSCR
 * row would re-add a running desc, which is a no-op there.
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

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:199-203 @ f4bec41
    // (StartScript store iteration; "main" is prepended by addStartup at :197)
    @Override
    public List<String> startupScriptIds() {
        return new ArrayList<>(mEsmFile.startupScripts);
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
