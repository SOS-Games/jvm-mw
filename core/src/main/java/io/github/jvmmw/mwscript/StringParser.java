/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.List;

/**
 * String-parser (components/compiler/stringparser.hpp,
 * stringparser.cpp:15-104 @ f4bec41): consumes one string argument,
 * pushing it as a string literal unless discarding.
 */
final class StringParser extends MwParser {
    private final MwLiterals literals;
    private final List<Integer> code = new java.util.ArrayList<>();
    private boolean smashCase;
    private boolean discard;
    private MwScanner.TokenLoc tokenLoc = new MwScanner.TokenLoc();

    // OpenMW components/compiler/stringparser.cpp:15-21 @ f4bec41
    StringParser(MwErrors errorHandler, CompilerContext context, MwLiterals literals) {
        super(errorHandler, context);
        this.literals = literals;
    }

    // OpenMW components/compiler/stringparser.cpp:23-37 @ f4bec41
    @Override
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        start();
        tokenLoc = token.loc;
        if (!discard) {
            if (smashCase) {
                Generator.pushString(code, literals, toLower(token.name));
            } else {
                Generator.pushString(code, literals, token.name);
            }
        }
        return false;
    }

    // OpenMW components/compiler/stringparser.cpp:39-69 @ f4bec41
    @Override
    boolean handleKeyword(MwScanner.Token token, MwScanner scanner) {
        KeywordRegistry extensions = getContext() == null
            ? null : getContext().getExtensions();
        if (extensions != null) {
            if (extensions.instructionDef(token.keyword) != null) {
                return handleName(namedFromLiteral(token), scanner);
            }
        }
        int keyword = token.keyword;
        if (keyword == MwScanner.K_END || keyword == MwScanner.K_BEGIN
            || keyword == MwScanner.K_SHORT || keyword == MwScanner.K_LONG
            || keyword == MwScanner.K_FLOAT || keyword == MwScanner.K_IF
            || keyword == MwScanner.K_ENDIF || keyword == MwScanner.K_ELSE
            || keyword == MwScanner.K_ELSEIF || keyword == MwScanner.K_WHILE
            || keyword == MwScanner.K_ENDWHILE || keyword == MwScanner.K_RETURN
            || keyword == MwScanner.K_MESSAGEBOX || keyword == MwScanner.K_SET
            || keyword == MwScanner.K_TO) {
            return handleName(namedFromLiteral(token), scanner);
        }
        return super.handleKeyword(token, scanner);
    }

    private static MwScanner.Token namedFromLiteral(MwScanner.Token token) {
        String name = token.loc.literal;
        if (name.length() >= 2 && name.charAt(0) == '"'
            && name.charAt(name.length() - 1) == '"') {
            name = name.substring(1, name.length() - 1);
        }
        return MwScanner.Token.named(name, token.loc);
    }

    // OpenMW components/compiler/stringparser.cpp:71-75 @ f4bec41
    @Override
    boolean handleInt(MwScanner.Token token, MwScanner scanner) {
        reportWarning("Treating integer argument as a string", token.loc);
        return handleName(MwScanner.Token.named(token.loc.literal, token.loc), scanner);
    }

    // OpenMW components/compiler/stringparser.cpp:77-80 @ f4bec41
    void append(List<Integer> out) {
        out.addAll(code);
    }

    // OpenMW components/compiler/stringparser.cpp:82-89 @ f4bec41
    @Override
    void reset() {
        code.clear();
        smashCase = false;
        tokenLoc = new MwScanner.TokenLoc();
        discard = false;
        super.reset();
    }

    // OpenMW components/compiler/stringparser.cpp:91-94 @ f4bec41
    void smashCase() {
        smashCase = true;
    }

    MwScanner.TokenLoc getTokenLoc() {
        return tokenLoc;
    }

    // OpenMW components/compiler/stringparser.cpp:101-104 @ f4bec41
    void discard() {
        discard = true;
    }
}
