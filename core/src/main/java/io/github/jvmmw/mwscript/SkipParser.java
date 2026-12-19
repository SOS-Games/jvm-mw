/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Skip-parser (components/compiler/skipparser.hpp,
 * skipparser.cpp:8-54 @ f4bec41): consumes the rest of the line.
 */
final class SkipParser extends MwParser {
    private final boolean reportStrayArguments;

    // OpenMW components/compiler/skipparser.cpp:8-12 @ f4bec41
    SkipParser(MwErrors errorHandler, CompilerContext context) {
        this(errorHandler, context, false);
    }

    SkipParser(MwErrors errorHandler, CompilerContext context,
               boolean reportStrayArguments) {
        super(errorHandler, context);
        this.reportStrayArguments = reportStrayArguments;
    }

    // OpenMW components/compiler/skipparser.cpp:14-18 @ f4bec41
    private void reportStrayArgument(MwScanner.TokenLoc loc) {
        if (reportStrayArguments) {
            getErrorHandler().warning("Extra argument", loc);
        }
    }

    // OpenMW components/compiler/skipparser.cpp:20-42 @ f4bec41
    @Override
    boolean handleInt(MwScanner.Token token, MwScanner scanner) {
        reportStrayArgument(token.loc);
        return true;
    }

    @Override
    boolean handleFloat(MwScanner.Token token, MwScanner scanner) {
        reportStrayArgument(token.loc);
        return true;
    }

    @Override
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        reportStrayArgument(token.loc);
        return true;
    }

    @Override
    boolean handleKeyword(MwScanner.Token token, MwScanner scanner) {
        reportStrayArgument(token.loc);
        return true;
    }

    // OpenMW components/compiler/skipparser.cpp:44-54 @ f4bec41
    @Override
    boolean handleSpecial(MwScanner.Token token, MwScanner scanner) {
        if (token.special == MwScanner.S_NEWLINE) {
            if (reportStrayArguments) {
                scanner.putbackToken(token);
            }
            return false;
        }
        reportStrayArgument(token.loc);
        return true;
    }
}
