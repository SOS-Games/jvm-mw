package io.github.jvmmw.mwscript;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmScript;

/** EsmScriptStore over EsmFile.scripts (scriptmanagerimp.cpp:44,144-152,155-201 @ f4bec41). */
class EsmScriptStoreTest {

    private static void addScript(EsmFile esm, String id, String text) {
        // Mirrors EsmFile.readScript: keyed by lowerId().
        EsmScript script = new EsmScript();
        script.id = id;
        script.text = text;
        esm.scripts.put(script.lowerId(), script);
    }

    @Test
    void existsAndTextOfAreCaseInsensitive() {
        EsmFile esm = new EsmFile();
        addScript(esm, "MyScript", "short x\n");
        EsmScriptStore store = new EsmScriptStore(esm);
        assertTrue(store.exists("myscript"));
        assertTrue(store.exists("MYSCRIPT"));
        assertEquals("short x\n", store.textOf("MyScript"));
        assertFalse(store.exists("absent"));
        // Absent reads "" (compile guards with exists first).
        assertEquals("", store.textOf("absent"));
    }

    @Test
    void nullTextReadsEmpty() {
        EsmFile esm = new EsmFile();
        addScript(esm, "blank", null);
        assertEquals("", new EsmScriptStore(esm).textOf("blank"));
    }

    @Test
    void scriptIdsInMapOrder() {
        EsmFile esm = new EsmFile();
        addScript(esm, "zeta", "");
        addScript(esm, "alpha", "");
        assertEquals(List.of("zeta", "alpha"), new EsmScriptStore(esm).scriptIds());
    }

    @Test
    void startupIdsComeFromSscrList() {
        // SSCR ids in file order (loadsscr.cpp:8-42, globalscripts.cpp:199-203
        // @ f4bec41); 'main' itself is prepended by addStartup, not the store.
        EsmFile esm = new EsmFile();
        addScript(esm, "boot1", "");
        addScript(esm, "boot2", "");
        esm.startupScripts.addAll(List.of("boot1", "boot2"));
        assertEquals(List.of("boot1", "boot2"), new EsmScriptStore(esm).startupScriptIds());

        EsmFile empty = new EsmFile();
        addScript(empty, "other", "");
        assertEquals(List.of(), new EsmScriptStore(empty).startupScriptIds());
    }

    @Test
    void localsSourceDelegatesToManager() {
        EsmFile esm = new EsmFile();
        addScript(esm, "s1", "short a\nlong b\n");
        EsmScriptStore store = new EsmScriptStore(esm);
        MwScriptManager manager = new MwScriptManager(store, new MwCompiler(null), (program, context) -> {
        });

        Locals.Source source = store.localsSource(manager);
        Locals.Declarations declarations = source.declarationsFor("s1");
        assertTrue(declarations.search('s', "a"));
        assertTrue(declarations.search('l', "b"));
        // Not registered as a global script yet: null (globalscripts.cpp:287-303).
        assertNull(source.globalLocalsFor("s1"));

        manager.getGlobalScripts().addScript("s1");
        assertSame(manager.getGlobalScripts().getLocals("s1"), source.globalLocalsFor("s1"));
    }
}
