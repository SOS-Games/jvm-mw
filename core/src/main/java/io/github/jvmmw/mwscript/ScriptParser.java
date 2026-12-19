/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Script parser (components/compiler/scriptparser.hpp:15-45,
 * scriptparser.cpp:9-96 @ f4bec41): top-level dispatch of one
 * script body to the line and control parsers. With end=true the
 * end keyword stops the body (FileParser framing); with end=false
 * EOF stops it instead.
 */
final class ScriptParser extends MwParser {
    private final Output output;
    private final LineParser lineParser;
    private final ControlParser controlParser;
    private final boolean end;

    // OpenMW components/compiler/scriptparser.cpp:9-16 @ f4bec41
    ScriptParser(MwErrors errorHandler, CompilerContext context,
                 Locals.Declarations locals, boolean end) {
        super(errorHandler, context);
        this.output = new Output(locals);
        this.lineParser = new LineParser(errorHandler, context, locals,
            output.getLiterals(), output.getCode());
        this.controlParser = new ControlParser(
            errorHandler, context, locals, output.getLiterals());
        this.end = end;
    }

    // OpenMW components/compiler/scriptparser.cpp:18-21 @ f4bec41
    MwProgram getProgram(String id) {
        return output.getProgram(id);
    }

    // OpenMW components/compiler/scriptparser.cpp:23-30 @ f4bec41
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        lineParser.reset();
        if (lineParser.handleName(token, scanner)) {
            lineParser.scanRest(scanner);
        }
        return true;
    }

    // OpenMW components/compiler/scriptparser.cpp:32-66 @ f4bec41
    boolean handleKeyword(MwScanner.Token token, MwScanner scanner) {
        int keyword = token.keyword;
        MwScanner.TokenLoc loc = token.loc;
        if (keyword == MwScanner.K_WHILE || keyword == MwScanner.K_IF
            || keyword == MwScanner.K_ELSEIF) {
            controlParser.reset();
            if (controlParser.handleKeyword(token, scanner)) {
                controlParser.scanRest(scanner);
            }
            controlParser.appendCode(output.getCode());
            return true;
        }
        if (keyword == MwScanner.K_ENDIF) {
            getErrorHandler().warning(
                "endif without matching if/elseif", loc);
            SkipParser skip = new SkipParser(getErrorHandler(), getContext());
            skip.scanRest(scanner);
            return true;
        }
        if (keyword == MwScanner.K_END && end) {
            return false;
        }
        lineParser.reset();
        if (lineParser.handleKeyword(token, scanner)) {
            lineParser.scanRest(scanner);
        }
        return true;
    }

    // OpenMW components/compiler/scriptparser.cpp:68-84 @ f4bec41
    boolean handleSpecial(MwScanner.Token token, MwScanner scanner) {
        int special = token.special;
        if (special == MwScanner.S_NEWLINE) {
            return true;
        }
        if (special == MwScanner.S_OPEN) {
            scanner.putbackToken(token);
            return handleKeyword(MwScanner.Token.keywordToken(
                MwScanner.K_IF, token.loc), scanner);
        }
        lineParser.reset();
        if (lineParser.handleSpecial(token, scanner)) {
            lineParser.scanRest(scanner);
        }
        return true;
    }

    @Override
    boolean handleInt(MwScanner.Token token, MwScanner scanner) {
        return super.handleInt(token, scanner);
    }

    @Override
    boolean handleFloat(MwScanner.Token token, MwScanner scanner) {
        return super.handleFloat(token, scanner);
    }

    // OpenMW components/compiler/scriptparser.cpp:86-90 @ f4bec41
    @Override
    void parseEOF(MwScanner scanner) {
        if (end) {
            super.parseEOF(scanner);
        }
    }

    // OpenMW components/compiler/scriptparser.cpp:92-96 @ f4bec41
    @Override
    void reset() {
        lineParser.reset();
        output.clear();
        super.reset();
    }

    /** Pull driver for one body (Scanner::scan(mScriptParser)). */
    void scanBody(MwScanner scanner) {
        while (true) {
            MwScanner.Token token = scanner.nextToken();
            if (token.kind == MwScanner.Kind.EOF) {
                parseEOF(scanner);
                return;
            }
            boolean cont = dispatch(token, scanner);
            if (!cont) {
                return;
            }
        }
    }
}
