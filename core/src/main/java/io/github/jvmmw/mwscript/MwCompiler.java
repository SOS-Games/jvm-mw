/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * MWScript compiler entry point (apps/openmw/mwscript/
 * scriptmanagerimp.cpp:39-85 @ f4bec41): a Scanner over the full
 * script text driving the FileParser, yielding the program and its
 * locals. Text beginning with {@code Begin} takes that literal
 * framing; body-only text (the BEGIN..END body of
 * {@link io.github.jvmmw.esm.EsmScript#text} without framing) takes
 * the ScriptParser directly with end=false.
 *
 * <p>Compile failures throw {@link MwCompileException}; warnings are
 * collected during the scan and dropped at this boundary (OpenMW
 * keeps them in its ErrorHandler for isGood/countErrors queries).
 */
public final class MwCompiler implements MwScriptManager.Compiler {

    private static final CompilerContext EMPTY_CONTEXT = new CompilerContext() {
        @Override
        public boolean canDeclareLocals() {
            return true;
        }

        @Override
        public KeywordRegistry getExtensions() {
            return null;
        }

        @Override
        public char getGlobalType(String name) {
            return ' ';
        }

        @Override
        public MemberType getMemberType(String name, String id) {
            return MemberType.NONE;
        }

        @Override
        public boolean isId(String id) {
            return false;
        }
    };

    private final CompilerContext context;

    public MwCompiler(CompilerContext context) {
        this.context = context == null ? EMPTY_CONTEXT : context;
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:51-58 @ f4bec41
    public static MwProgram compile(String id, String source,
                                    CompilerContext context) {
        CompilerContext ctx = context == null ? EMPTY_CONTEXT : context;
        MwErrors errors = new MwErrors();
        MwScanner scanner = new MwScanner(errors, source, ctx.getExtensions());

        MwScanner.Token first;
        do {
            first = scanner.nextToken();
        } while (first.kind == MwScanner.Kind.SPECIAL
            && first.special == MwScanner.S_NEWLINE);
        scanner.putbackToken(first);

        if (first.kind == MwScanner.Kind.KEYWORD
            && first.keyword == MwScanner.K_BEGIN) {
            FileParser parser = new FileParser(errors, ctx);
            parser.scan(scanner);
            return parser.getProgram(id);
        }
        ScriptParser parser = new ScriptParser(
            errors, ctx, new Locals.Declarations(), false);
        parser.scanBody(scanner);
        return parser.getProgram(id);
    }

    /**
     * Dialogue result-script (BNAM) compile: body only, no BEGIN peek,
     * with the actor's declarations (dialoguemanagerimp.cpp:199-251
     * @ f4bec41). The context must be the dialogue variant
     * (canDeclareLocals false, compilercontext.cpp:43-46).
     */
    // OpenMW apps/openmw/mwdialogue/dialoguemanagerimp.cpp:199-251 @ f4bec41
    public static MwProgram compileDialogue(String id, String source,
                                            CompilerContext context,
                                            Locals.Declarations declarations) {
        CompilerContext ctx = context == null ? EMPTY_CONTEXT : context;
        MwErrors errors = new MwErrors();
        MwScanner scanner = new MwScanner(errors, source, ctx.getExtensions());
        ScriptParser parser = new ScriptParser(errors, ctx,
            declarations == null ? new Locals.Declarations() : declarations, false);
        parser.scanBody(scanner);
        return parser.getProgram(id);
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:177-179 @ f4bec41
    public static Locals.Declarations extractLocals(
            String source, CompilerContext context) {
        CompilerContext ctx = context == null ? EMPTY_CONTEXT : context;
        MwErrors errors = new MwErrors();
        Locals.Declarations locals = new Locals.Declarations();
        MwScanner scanner = new MwScanner(errors, source, ctx.getExtensions());
        QuickFileParser parser = new QuickFileParser(errors, ctx, locals);
        try {
            parser.scan(scanner);
        } catch (MwCompileException e) {
            locals.clear();
        }
        return locals;
    }

    // MwScriptManager.Compiler: compile failure already reported -> null
    // (scriptmanagerimp.cpp:60-64 @ f4bec41).
    @Override
    public MwScriptManager.CompiledScript compile(String name, String text) {
        try {
            MwProgram program = compile(name, text, context);
            return new MwScriptManager.CompiledScript(program, program.locals);
        } catch (MwCompileException e) {
            return null;
        }
    }

    @Override
    public Locals.Declarations quickLocals(String name, String text) {
        return extractLocals(text, context);
    }
}
