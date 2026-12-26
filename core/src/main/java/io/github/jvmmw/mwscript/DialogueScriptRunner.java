/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import io.github.jvmmw.esm.DialogueManager;
import io.github.jvmmw.esm.DialogueScripts;

/**
 * Dialogue result-script (BNAM) runner on the real VM: compile fresh
 * with the actor's locals declarations, run to completion through the
 * host interpreter (apps/openmw/mwdialogue/dialoguemanagerimp.cpp:199-269
 * @ f4bec41). Choice does not pause: OpChoice appends through the
 * parent-wired dialogue callback bridge
 * (dialoguemanagerimp.cpp:511-515 @ f4bec41) and execution continues;
 * there is no BNAM choice variable and no resume
 * (dialoguemanagerimp.cpp:464-509 @ f4bec41).
 *
 * <p>Stage 1: until the parent wires the dialogue callbacks onto the
 * {@link DialogueScripts.Sink} targets, VM side effects other than
 * Choice (journal, items, disposition) land only where the host
 * callbacks already point. A null host, world, or dialogue context
 * falls back to the {@link DialogueScripts} mini-executor.
 *
 */
public final class DialogueScriptRunner implements DialogueManager.ScriptRunner {

    private final MwScriptHost mHost;
    private final InterpreterContextImpl.World mWorld;
    private final CompilerContext mDialogueContext;
    private final java.util.function.Supplier<String> mCellKey;

    public DialogueScriptRunner(MwScriptHost host, InterpreterContextImpl.World world,
                                CompilerContext dialogueContext) {
        this(host, world, dialogueContext, null);
    }

    public DialogueScriptRunner(MwScriptHost host, InterpreterContextImpl.World world,
                                CompilerContext dialogueContext,
                                java.util.function.Supplier<String> cellKey) {
        mHost = host;
        mWorld = world;
        mDialogueContext = dialogueContext;
        mCellKey = cellKey;
    }

    // OpenMW dialoguemanagerimp.cpp:199-269 @ f4bec41 (compile + executeScript)
    @Override
    public DialogueScripts.Result run(String script, String speakerId, DialogueScripts.Sink sink) {
        if (mHost == null || mWorld == null || mDialogueContext == null) {
            return DialogueScripts.run(script, speakerId, sink);
        }
        if (script == null || script.isEmpty()) {
            return new DialogueScripts.Result();
        }
        try {
            Object ref = speakerId == null || speakerId.isEmpty()
                ? null : mWorld.resolveExplicit(speakerId, false);
            String scriptId = ref == null ? null : mWorld.scriptOf(ref);
            Locals.Declarations declarations;
            Locals locals;
            if (scriptId == null || scriptId.isEmpty()) {
                // Scriptless actor: empty declarations and uninitialised
                // locals (dialoguemanagerimp.cpp:214-222 @ f4bec41).
                declarations = new Locals.Declarations();
                locals = new Locals();
            } else {
                declarations = mHost.manager().getLocals(scriptId);
                locals = mHost.localsForRef(ref, mCellKey == null ? null : mCellKey.get());
            }
            MwProgram program = MwCompiler.compileDialogue(speakerId, script, mDialogueContext, declarations);
            mHost.interpreter().run(program, mHost.contextFor(locals, ref));
        } catch (RuntimeException e) {
            // All-or-nothing: a failed compile or a thrown run yields no
            // partial counts (dialoguemanagerimp.cpp:245-269 @ f4bec41).
            return new DialogueScripts.Result();
        }
        DialogueScripts.Result result = new DialogueScripts.Result();
        result.executed = 1;
        return result;
    }
}
