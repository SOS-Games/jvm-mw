/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;

import io.github.jvmmw.esm.DialogueManager;
import io.github.jvmmw.esm.DialogueScripts;

/**
 * Dialogue result-script (BNAM) runner on the real VM: compile fresh
 * with the actor's locals declarations, run to completion through the
 * host interpreter (apps/openmw/mwdialogue/dialoguemanagerimp.cpp:199-269
 * @ f4bec41). Choice does not pause: OpChoice appends through the
 * parent-wired dialogue callback bridge into {@link #recordChoice}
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
    private final List<DialogueScripts.Choice> mCapturedChoices = new ArrayList<>();

    public DialogueScriptRunner(MwScriptHost host, InterpreterContextImpl.World world,
                                CompilerContext dialogueContext) {
        mHost = host;
        mWorld = world;
        mDialogueContext = dialogueContext;
    }

    // OpenMW dialoguemanagerimp.cpp:511-515 @ f4bec41 (addChoice appends, no pause)
    public void recordChoice(String question, int choice) {
        mCapturedChoices.add(new DialogueScripts.Choice(question, choice));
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
        mCapturedChoices.clear();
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
                locals = mHost.localsForRef(ref);
            }
            MwProgram program = MwCompiler.compileDialogue(speakerId, script, mDialogueContext, declarations);
            mHost.interpreter().run(program, mHost.contextFor(locals, ref));
        } catch (RuntimeException e) {
            // All-or-nothing: a failed compile or a thrown run yields no
            // partial counts and no choices (dialoguemanagerimp.cpp:245-269 @ f4bec41).
            mCapturedChoices.clear();
            return new DialogueScripts.Result();
        }
        DialogueScripts.Result result =
            new DialogueScripts.Result(new ArrayList<>(mCapturedChoices), List.of());
        result.executed = 1;
        return result;
    }
}
