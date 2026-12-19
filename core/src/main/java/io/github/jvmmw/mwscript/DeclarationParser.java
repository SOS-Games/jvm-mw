/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Declaration-parser (components/compiler/declarationparser.hpp,
 * declarationparser.cpp:12-127 @ f4bec41): one
 * {@code short|long|float <name>} line.
 */
final class DeclarationParser extends MwParser {

    private enum State {
        State_Begin, State_Name, State_End
    }

    private final Locals.Declarations locals;
    private State state = State.State_Begin;
    private char type;

    // OpenMW components/compiler/declarationparser.cpp:12-18 @ f4bec41
    DeclarationParser(MwErrors errorHandler, CompilerContext context,
                      Locals.Declarations locals) {
        super(errorHandler, context);
        this.locals = locals;
    }

    // OpenMW components/compiler/declarationparser.cpp:20-45 @ f4bec41
    @Override
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        if (state == State.State_Name) {
            String name2 = toLower(token.name);
            char localsType = locals.getType(name2);
            if (localsType != ' ') {
                getErrorHandler().warning(
                    "Local variable re-declaration", token.loc);
            } else {
                locals.declare(type, name2);
            }
            state = State.State_End;
            return true;
        } else if (state == State.State_End) {
            getErrorHandler().warning(
                "Extra text after local variable declaration", token.loc);
            SkipParser skip = new SkipParser(getErrorHandler(), getContext());
            skip.scanRest(scanner);
            return false;
        }
        return super.handleName(token, scanner);
    }

    // OpenMW components/compiler/declarationparser.cpp:47-95 @ f4bec41
    @Override
    boolean handleKeyword(MwScanner.Token token, MwScanner scanner) {
        int keyword = token.keyword;
        MwScanner.TokenLoc loc = token.loc;
        if (state == State.State_Begin) {
            switch (keyword) {
                case MwScanner.K_SHORT:
                    type = 's';
                    break;
                case MwScanner.K_LONG:
                    type = 'l';
                    break;
                case MwScanner.K_FLOAT:
                    type = 'f';
                    break;
                default:
                    type = 0;
                    break;
            }
            if (type != 0) {
                state = State.State_Name;
                return true;
            }
        } else if (state == State.State_Name) {
            KeywordRegistry extensions = getContext() == null
                ? null : getContext().getExtensions();
            if (extensions != null) {
                if (extensions.functionDef(keyword) != null) {
                    getErrorHandler().warning(
                        "Local variable declaration shadows a function", loc);
                }
            }
            return handleName(
                MwScanner.Token.named(loc.literal, loc), scanner);
        } else if (state == State.State_End) {
            getErrorHandler().warning(
                "Extra text after local variable declaration", loc);
            SkipParser skip = new SkipParser(getErrorHandler(), getContext());
            skip.scanRest(scanner);
            return false;
        }
        return super.handleKeyword(token, scanner);
    }

    // OpenMW components/compiler/declarationparser.cpp:97-111 @ f4bec41
    @Override
    boolean handleSpecial(MwScanner.Token token, MwScanner scanner) {
        if (state == State.State_End) {
            if (token.special != MwScanner.S_NEWLINE) {
                getErrorHandler().warning(
                    "Extra text after local variable declaration", token.loc);
                SkipParser skip = new SkipParser(getErrorHandler(), getContext());
                skip.scanRest(scanner);
            }
            return false;
        }
        return super.handleSpecial(token, scanner);
    }

    // OpenMW components/compiler/declarationparser.cpp:113-122 @ f4bec41
    @Override
    boolean handleInt(MwScanner.Token token, MwScanner scanner) {
        if (state == State.State_Name) {
            getErrorHandler().warning(
                "Integer is used as a local variable name", token.loc);
            return handleName(
                MwScanner.Token.named(token.loc.literal, token.loc), scanner);
        }
        return super.handleInt(token, scanner);
    }

    // OpenMW components/compiler/declarationparser.cpp:124-127 @ f4bec41
    @Override
    void reset() {
        state = State.State_Begin;
        super.reset();
    }
}
