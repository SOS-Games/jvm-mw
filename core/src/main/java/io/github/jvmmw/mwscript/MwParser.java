/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Parser base (components/compiler/parser.hpp:17-102,
 * parser.cpp:13-175 @ f4bec41), adapted to pull scanning: handlers
 * receive the {@link MwScanner.Token} the callback parser would get
 * (value + TokenLoc packed in the token) plus the scanner, and
 * return whether to fetch another token. EOF tokens dispatch to
 * {@link #parseEOF} exactly where Scanner::scanToken would call
 * Parser::parseEOF.
 */
abstract class MwParser {
    protected final MwErrors errorHandler;
    protected final CompilerContext context;
    private boolean optional;
    private boolean empty = true;

    protected MwParser(MwErrors errorHandler, CompilerContext context) {
        this.errorHandler = errorHandler;
        this.context = context;
    }

    // OpenMW components/compiler/parser.cpp:13-32 @ f4bec41
    protected void reportSeriousError(String message, MwScanner.TokenLoc loc) {
        errorHandler.error(message, loc);
    }

    protected void reportWarning(String message, MwScanner.TokenLoc loc) {
        errorHandler.warning(message, loc);
    }

    protected void reportEOF() {
        errorHandler.endOfFile();
    }

    MwErrors getErrorHandler() {
        return errorHandler;
    }

    CompilerContext getContext() {
        return context;
    }

    // OpenMW components/compiler/parser.cpp:48-53 @ f4bec41
    static String toLower(String name) {
        return MwScanner.lowerCase(name);
    }

    // OpenMW components/compiler/parser.cpp:72-80 @ f4bec41
    boolean handleInt(MwScanner.Token token, MwScanner scanner) {
        if (!(optional && empty)) {
            reportSeriousError("Unexpected numeric value", token.loc);
        } else {
            scanner.putbackToken(token);
        }
        return false;
    }

    // OpenMW components/compiler/parser.cpp:87-95 @ f4bec41
    boolean handleFloat(MwScanner.Token token, MwScanner scanner) {
        if (!(optional && empty)) {
            reportSeriousError("Unexpected floating point value", token.loc);
        } else {
            scanner.putbackToken(token);
        }
        return false;
    }

    // OpenMW components/compiler/parser.cpp:102-110 @ f4bec41
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        if (!(optional && empty)) {
            reportSeriousError("Unexpected name", token.loc);
        } else {
            scanner.putbackToken(token);
        }
        return false;
    }

    // OpenMW components/compiler/parser.cpp:117-125 @ f4bec41
    boolean handleKeyword(MwScanner.Token token, MwScanner scanner) {
        if (!(optional && empty)) {
            reportSeriousError("Unexpected keyword", token.loc);
        } else {
            scanner.putbackToken(token);
        }
        return false;
    }

    // OpenMW components/compiler/parser.cpp:132-140 @ f4bec41
    boolean handleSpecial(MwScanner.Token token, MwScanner scanner) {
        if (!(optional && empty)) {
            reportSeriousError("Unexpected special token", token.loc);
        } else {
            scanner.putbackToken(token);
        }
        return false;
    }

    // OpenMW components/compiler/parser.cpp:142-145 @ f4bec41
    boolean handleComment(MwScanner.Token token, MwScanner scanner) {
        return true;
    }

    // OpenMW components/compiler/parser.cpp:151-154 @ f4bec41
    void parseEOF(MwScanner scanner) {
        reportEOF();
    }

    // OpenMW components/compiler/parser.cpp:156-175 @ f4bec41
    void reset() {
        optional = false;
        empty = true;
    }

    void setOptional(boolean optional) {
        this.optional = optional;
    }

    void start() {
        empty = false;
    }

    boolean isEmpty() {
        return empty;
    }

    boolean dispatch(MwScanner.Token token, MwScanner scanner) {
        switch (token.kind) {
            case INT:
                return handleInt(token, scanner);
            case FLOAT:
                return handleFloat(token, scanner);
            case NAME:
                return handleName(token, scanner);
            case KEYWORD:
                return handleKeyword(token, scanner);
            case SPECIAL:
                return handleSpecial(token, scanner);
            default:
                return false;
        }
    }

    /** Pull loop standing in for Scanner::scan(parser). */
    final void scanRest(MwScanner scanner) {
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
