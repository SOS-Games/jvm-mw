/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Quick file parser (components/compiler/quickfileparser.hpp,
 * quickfileparser.cpp:6-48 @ f4bec41): declarations only, everything
 * else skipped to end of line.
 */
final class QuickFileParser extends MwParser {
    private final DeclarationParser declarationParser;

    // OpenMW components/compiler/quickfileparser.cpp:6-10 @ f4bec41
    QuickFileParser(MwErrors errorHandler, CompilerContext context,
                    Locals.Declarations locals) {
        super(errorHandler, context);
        this.declarationParser = new DeclarationParser(
            errorHandler, context, locals);
    }

    // OpenMW components/compiler/quickfileparser.cpp:12-17 @ f4bec41
    @Override
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        SkipParser skip = new SkipParser(getErrorHandler(), getContext());
        skip.scanRest(scanner);
        return true;
    }

    // OpenMW components/compiler/quickfileparser.cpp:19-35 @ f4bec41
    @Override
    boolean handleKeyword(MwScanner.Token token, MwScanner scanner) {
        int keyword = token.keyword;
        if (keyword == MwScanner.K_END) {
            return false;
        }
        if (keyword == MwScanner.K_SHORT || keyword == MwScanner.K_LONG
            || keyword == MwScanner.K_FLOAT) {
            declarationParser.reset();
            scanner.putbackToken(token);
            declarationParser.scanRest(scanner);
            return true;
        }
        SkipParser skip = new SkipParser(getErrorHandler(), getContext());
        skip.scanRest(scanner);
        return true;
    }

    // OpenMW components/compiler/quickfileparser.cpp:37-46 @ f4bec41
    @Override
    boolean handleSpecial(MwScanner.Token token, MwScanner scanner) {
        if (token.special != MwScanner.S_NEWLINE) {
            SkipParser skip = new SkipParser(getErrorHandler(), getContext());
            skip.scanRest(scanner);
        }
        return true;
    }

    // OpenMW components/compiler/quickfileparser.cpp:48 @ f4bec41
    @Override
    void parseEOF(MwScanner scanner) {
    }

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
