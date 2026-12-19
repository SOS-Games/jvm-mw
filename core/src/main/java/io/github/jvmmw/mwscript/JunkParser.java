/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Junk-parser (components/compiler/junkparser.hpp,
 * junkparser.cpp:5-47 @ f4bec41): puts everything back except the
 * junk it was told to ignore.
 */
final class JunkParser extends MwParser {
    private final int ignoreKeyword;

    // OpenMW components/compiler/junkparser.cpp:5-9 @ f4bec41
    JunkParser(MwErrors errorHandler, CompilerContext context, int ignoreKeyword) {
        super(errorHandler, context);
        this.ignoreKeyword = ignoreKeyword;
    }

    // OpenMW components/compiler/junkparser.cpp:11-27 @ f4bec41
    @Override
    boolean handleInt(MwScanner.Token token, MwScanner scanner) {
        scanner.putbackToken(token);
        return false;
    }

    @Override
    boolean handleFloat(MwScanner.Token token, MwScanner scanner) {
        scanner.putbackToken(token);
        return false;
    }

    @Override
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        scanner.putbackToken(token);
        return false;
    }

    // OpenMW components/compiler/junkparser.cpp:29-37 @ f4bec41
    @Override
    boolean handleKeyword(MwScanner.Token token, MwScanner scanner) {
        if (token.keyword == ignoreKeyword) {
            reportWarning("Ignoring found junk", token.loc);
        } else {
            scanner.putbackToken(token);
        }
        return false;
    }

    // OpenMW components/compiler/junkparser.cpp:39-47 @ f4bec41
    @Override
    boolean handleSpecial(MwScanner.Token token, MwScanner scanner) {
        if (token.special == MwScanner.S_MEMBER) {
            reportWarning("Ignoring found junk", token.loc);
        } else {
            scanner.putbackToken(token);
        }
        return false;
    }
}
