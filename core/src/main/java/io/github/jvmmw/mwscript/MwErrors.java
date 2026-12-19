/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;

/**
 * Pull-parser adaptation of Compiler::ErrorHandler
 * (components/compiler/errorhandler.hpp:14-70,
 * errorhandler.cpp:5-101 @ f4bec41). Warnings are collected;
 * errors are collected and then thrown as {@link MwCompileException},
 * matching reportSeriousError (parser.cpp:13-17), so a failed compile
 * never produces a program. The C++ warnings-mode/downgrade switches
 * (errorhandler.cpp:38-50, 54-64) have no Java counterpart yet.
 */
final class MwErrors {
    final List<String> warnings = new ArrayList<>();
    final List<String> errors = new ArrayList<>();

    // OpenMW components/compiler/errorhandler.cpp:38-50 @ f4bec41
    void warning(String message, MwScanner.TokenLoc loc) {
        warnings.add(format(message, loc));
    }

    // OpenMW components/compiler/errorhandler.cpp:54-64 @ f4bec41
    void error(String message, MwScanner.TokenLoc loc) {
        errors.add(format(message, loc));
        throw new MwCompileException(message);
    }

    // OpenMW components/compiler/errorhandler.cpp:68-72 @ f4bec41
    void endOfFile() {
        errors.add("unexpected end of file");
        throw new MwCompileException.EOFException();
    }

    private static String format(String message, MwScanner.TokenLoc loc) {
        if (loc == null) {
            return message;
        }
        return "line " + loc.line + ", column " + loc.column + ": " + message;
    }
}
