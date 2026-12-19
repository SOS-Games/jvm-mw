/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Discard-parser (components/compiler/discardparser.hpp,
 * discardparser.cpp:7-81 @ f4bec41): consumes one discarded token.
 */
final class DiscardParser extends MwParser {

    private enum State {
        StartState, MinusState
    }

    private State state = State.StartState;
    private MwScanner.TokenLoc tokenLoc = new MwScanner.TokenLoc();

    // OpenMW components/compiler/discardparser.cpp:7-11 @ f4bec41
    DiscardParser(MwErrors errorHandler, CompilerContext context) {
        super(errorHandler, context);
    }

    // OpenMW components/compiler/discardparser.cpp:13-25 @ f4bec41
    @Override
    boolean handleInt(MwScanner.Token token, MwScanner scanner) {
        if (state == State.StartState || state == State.MinusState) {
            if (isEmpty()) {
                tokenLoc = token.loc;
            }
            start();
            return false;
        }
        return super.handleInt(token, scanner);
    }

    // OpenMW components/compiler/discardparser.cpp:27-39 @ f4bec41
    @Override
    boolean handleFloat(MwScanner.Token token, MwScanner scanner) {
        if (state == State.StartState || state == State.MinusState) {
            if (isEmpty()) {
                tokenLoc = token.loc;
            }
            start();
            return false;
        }
        return super.handleFloat(token, scanner);
    }

    // OpenMW components/compiler/discardparser.cpp:41-53 @ f4bec41
    @Override
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        if (state == State.StartState) {
            if (isEmpty()) {
                tokenLoc = token.loc;
            }
            start();
            return false;
        }
        return super.handleName(token, scanner);
    }

    // OpenMW components/compiler/discardparser.cpp:55-69 @ f4bec41
    @Override
    boolean handleSpecial(MwScanner.Token token, MwScanner scanner) {
        if (token.special == MwScanner.S_MINUS && state == State.StartState) {
            if (isEmpty()) {
                tokenLoc = token.loc;
            }
            start();
            state = State.MinusState;
            return true;
        }
        return super.handleSpecial(token, scanner);
    }

    // OpenMW components/compiler/discardparser.cpp:71-81 @ f4bec41
    @Override
    void reset() {
        state = State.StartState;
        tokenLoc = new MwScanner.TokenLoc();
        super.reset();
    }

    MwScanner.TokenLoc getTokenLoc() {
        return tokenLoc;
    }
}
