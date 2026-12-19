/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Error while parsing script source
 * (components/compiler/exception.hpp:10-15 @ f4bec41).
 */
public class MwCompileException extends RuntimeException {

    /** EOF condition encountered (exception.hpp:28-33). */
    public static final class EOFException extends MwCompileException {
        public EOFException() {
            super("End of file");
        }
    }

    public MwCompileException(String message) {
        super(message);
    }
}
