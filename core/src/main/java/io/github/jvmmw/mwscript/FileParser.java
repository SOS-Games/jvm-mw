/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Top-level parser (components/compiler/fileparser.hpp:12-32,
 * fileparser.cpp:10-131 @ f4bec41): Begin &lt;name&gt; framing around
 * the script body, with an optional repeated name after End.
 */
final class FileParser extends MwParser {

    private enum State {
        BeginState, NameState, BeginCompleteState, EndNameState,
        EndCompleteState
    }

    private final ScriptParser scriptParser;
    private final Locals.Declarations locals = new Locals.Declarations();
    private State state = State.BeginState;
    private String name = "";

    // OpenMW components/compiler/fileparser.cpp:10-15 @ f4bec41
    FileParser(MwErrors errorHandler, CompilerContext context) {
        super(errorHandler, context);
        this.scriptParser = new ScriptParser(
            errorHandler, context, locals, true);
    }

    // OpenMW components/compiler/fileparser.cpp:17-20 @ f4bec41
    MwProgram getProgram(String id) {
        return scriptParser.getProgram(id);
    }

    Locals.Declarations getLocals() {
        return locals;
    }

    // OpenMW components/compiler/fileparser.cpp:27-56 @ f4bec41
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        String tokenName = token.name;
        MwScanner.TokenLoc loc = token.loc;
        if (state == State.NameState) {
            name = tokenName;
            state = State.BeginCompleteState;
            return true;
        }
        if (state == State.EndNameState) {
            if (!name.equalsIgnoreCase(tokenName)) {
                reportWarning(
                    "Names for script " + name + " do not match", loc);
            }
            state = State.EndCompleteState;
            return false;
        }
        if (state == State.BeginCompleteState) {
            reportWarning(
                "Stray string (" + tokenName + ") after begin statement", loc);
            return true;
        }
        return super.handleName(token, scanner);
    }

    // OpenMW components/compiler/fileparser.cpp:58-90 @ f4bec41
    boolean handleKeyword(MwScanner.Token token, MwScanner scanner) {
        int keyword = token.keyword;
        MwScanner.TokenLoc loc = token.loc;
        if (state == State.BeginState && keyword == MwScanner.K_BEGIN) {
            state = State.NameState;
            scanner.enableTolerantNames();
            return true;
        }
        if (state == State.NameState) {
            name = loc.literal;
            state = State.BeginCompleteState;
            return true;
        }
        if (state == State.EndNameState) {
            if (!name.equalsIgnoreCase(loc.literal)) {
                reportWarning(
                    "Names for script " + name + " do not match", loc);
            }
            state = State.EndCompleteState;
            return false;
        }
        return super.handleKeyword(token, scanner);
    }

    // OpenMW components/compiler/fileparser.cpp:92-117 @ f4bec41
    boolean handleSpecial(MwScanner.Token token, MwScanner scanner) {
        int special = token.special;
        if (special == MwScanner.S_NEWLINE) {
            if (state == State.BeginState) {
                return true;
            }
            if (state == State.BeginCompleteState) {
                scriptParser.reset();
                scriptParser.scanBody(scanner);
                state = State.EndNameState;
                return true;
            }
            if (state == State.EndCompleteState
                || state == State.EndNameState) {
                return false;
            }
        }
        return super.handleSpecial(token, scanner);
    }

    // OpenMW components/compiler/fileparser.cpp:119-123 @ f4bec41
    @Override
    void parseEOF(MwScanner scanner) {
        if (state != State.EndNameState && state != State.EndCompleteState) {
            super.parseEOF(scanner);
        }
    }

    // OpenMW components/compiler/fileparser.cpp:125-131 @ f4bec41
    @Override
    void reset() {
        state = State.BeginState;
        name = "";
        scriptParser.reset();
        super.reset();
    }

    /** Pull driver (Scanner::scan(parser) in ScriptManager::compile). */
    void scan(MwScanner scanner) {
        while (true) {
            MwScanner.Token token = scanner.nextToken();
            if (token.kind == MwScanner.Kind.EOF) {
                parseEOF(scanner);
                return;
            }
            if (!dispatch(token, scanner)) {
                return;
            }
        }
    }
}
