/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Control structure parser (components/compiler/controlparser.hpp:19-75,
 * controlparser.cpp:14-291 @ f4bec41): if/elseif/else/endif cascades
 * and while loops, assembled from condition + body blocks with the
 * same relative jump offsets as C++.
 */
final class ControlParser extends MwParser {

    private enum State {
        StartState, IfEndState, IfBodyState, IfElseifEndState,
        IfElseifBodyState, IfElseEndState, IfElseBodyState, IfEndifState,
        WhileEndState, WhileBodyState, WhileEndwhileState, IfElseJunkState
    }

    private final Locals.Declarations locals;
    private final MwLiterals literals;
    private final List<Integer> code = new ArrayList<>();
    private final List<Integer> codeBlock = new ArrayList<>();
    private final List<Map.Entry<List<Integer>, List<Integer>>> ifCode =
        new ArrayList<>();
    private final LineParser lineParser;
    private final ExprParser exprParser;
    private State state = State.StartState;

    // OpenMW components/compiler/controlparser.cpp:151-159 @ f4bec41
    ControlParser(MwErrors errorHandler, CompilerContext context,
                  Locals.Declarations locals, MwLiterals literals) {
        super(errorHandler, context);
        this.locals = locals;
        this.literals = literals;
        this.lineParser = new LineParser(
            errorHandler, context, locals, literals, codeBlock);
        this.exprParser = new ExprParser(
            errorHandler, context, locals, literals);
    }

    // OpenMW components/compiler/controlparser.cpp:161-164 @ f4bec41
    void appendCode(List<Integer> out) {
        out.addAll(code);
    }

    // OpenMW components/compiler/controlparser.cpp:14-94 @ f4bec41
    private boolean parseIfBody(MwScanner.Token token, MwScanner scanner) {
        int keyword = token.keyword;
        MwScanner.TokenLoc loc = token.loc;
        if (keyword == MwScanner.K_ENDIF || keyword == MwScanner.K_ELSEIF
            || keyword == MwScanner.K_ELSE) {
            Map.Entry<List<Integer>, List<Integer>> entry =
                new AbstractMap.SimpleEntry<>(
                    new ArrayList<Integer>(), new ArrayList<Integer>());
            if (state != State.IfElseBodyState) {
                exprParser.append(entry.getKey());
            }
            entry.getValue().addAll(codeBlock);
            ifCode.add(entry);
            codeBlock.clear();

            if (keyword == MwScanner.K_ENDIF) {
                List<Integer> codes = new ArrayList<>();
                for (int index = ifCode.size() - 1; index >= 0; --index) {
                    Map.Entry<List<Integer>, List<Integer>> iter =
                        ifCode.get(index);
                    List<Integer> block = new ArrayList<>();
                    if (index != ifCode.size() - 1) {
                        Generator.jump(iter.getValue(), codes.size() + 1);
                    }
                    if (!iter.getKey().isEmpty()) {
                        block.addAll(iter.getKey());
                        Generator.jumpOnZero(block, iter.getValue().size() + 1);
                    }
                    block.addAll(iter.getValue());
                    List<Integer> merged = new ArrayList<>(block);
                    merged.addAll(codes);
                    codes = merged;
                }
                code.addAll(codes);
                ifCode.clear();
                state = State.IfEndifState;
            } else if (keyword == MwScanner.K_ELSEIF) {
                exprParser.reset();
                exprParser.scanRest(scanner);
                state = State.IfElseifEndState;
            } else if (keyword == MwScanner.K_ELSE) {
                state = State.IfElseJunkState;
            }
            return true;
        } else if (keyword == MwScanner.K_IF || keyword == MwScanner.K_WHILE) {
            ControlParser parser = new ControlParser(
                getErrorHandler(), getContext(), locals, literals);
            if (parser.handleKeyword(token, scanner)) {
                parser.scanRest(scanner);
            }
            parser.appendCode(codeBlock);
            return true;
        } else {
            lineParser.reset();
            if (lineParser.handleKeyword(token, scanner)) {
                lineParser.scanRest(scanner);
            }
            return true;
        }
    }

    // OpenMW components/compiler/controlparser.cpp:96-149 @ f4bec41
    private boolean parseWhileBody(MwScanner.Token token, MwScanner scanner) {
        int keyword = token.keyword;
        if (keyword == MwScanner.K_ENDWHILE) {
            List<Integer> loop = new ArrayList<>();
            List<Integer> expr = new ArrayList<>();
            exprParser.append(expr);
            Generator.jump(loop, -(codeBlock.size() + expr.size()));
            code.addAll(expr);

            List<Integer> skip = new ArrayList<>();
            Generator.jumpOnZero(skip,
                codeBlock.size() + loop.size() + 1);
            code.addAll(skip);
            code.addAll(codeBlock);

            List<Integer> loop2 = new ArrayList<>();
            Generator.jump(loop2,
                -(codeBlock.size() + expr.size() + skip.size()));
            if (loop.size() != loop2.size()) {
                throw new IllegalStateException(
                    "Internal compiler error: failed to generate a while loop");
            }
            code.addAll(loop2);
            state = State.WhileEndwhileState;
            return true;
        } else if (keyword == MwScanner.K_IF
            || keyword == MwScanner.K_WHILE) {
            ControlParser parser = new ControlParser(
                getErrorHandler(), getContext(), locals, literals);
            if (parser.handleKeyword(token, scanner)) {
                parser.scanRest(scanner);
            }
            parser.appendCode(codeBlock);
            return true;
        } else {
            lineParser.reset();
            if (lineParser.handleKeyword(token, scanner)) {
                lineParser.scanRest(scanner);
            }
            return true;
        }
    }

    // OpenMW components/compiler/controlparser.cpp:166-186 @ f4bec41
    @Override
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        if (state == State.IfBodyState || state == State.IfElseifBodyState
            || state == State.IfElseBodyState
            || state == State.WhileBodyState) {
            scanner.putbackToken(token);
            lineParser.reset();
            lineParser.scanRest(scanner);
            return true;
        } else if (state == State.IfElseJunkState) {
            getErrorHandler().warning("Extra text after else", token.loc);
            SkipParser skip = new SkipParser(getErrorHandler(), getContext());
            skip.scanRest(scanner);
            state = State.IfElseBodyState;
            return true;
        }
        return super.handleName(token, scanner);
    }

    // OpenMW components/compiler/controlparser.cpp:188-232 @ f4bec41
    @Override
    boolean handleKeyword(MwScanner.Token token, MwScanner scanner) {
        int keyword = token.keyword;
        MwScanner.TokenLoc loc = token.loc;
        if (state == State.StartState) {
            if (keyword == MwScanner.K_IF || keyword == MwScanner.K_ELSEIF) {
                if (keyword == MwScanner.K_ELSEIF) {
                    getErrorHandler().warning(
                        "elseif without matching if", loc);
                }
                exprParser.reset();
                exprParser.scanRest(scanner);
                state = State.IfEndState;
                return true;
            } else if (keyword == MwScanner.K_WHILE) {
                exprParser.reset();
                exprParser.scanRest(scanner);
                state = State.WhileEndState;
                return true;
            }
        } else if (state == State.IfBodyState
            || state == State.IfElseifBodyState
            || state == State.IfElseBodyState) {
            if (parseIfBody(token, scanner)) {
                return true;
            }
        } else if (state == State.WhileBodyState) {
            if (parseWhileBody(token, scanner)) {
                return true;
            }
        } else if (state == State.IfElseJunkState) {
            getErrorHandler().warning("Extra text after else", loc);
            SkipParser skip = new SkipParser(getErrorHandler(), getContext());
            skip.scanRest(scanner);
            state = State.IfElseBodyState;
            return true;
        }
        return super.handleKeyword(token, scanner);
    }

    // OpenMW components/compiler/controlparser.cpp:234-282 @ f4bec41
    @Override
    boolean handleSpecial(MwScanner.Token token, MwScanner scanner) {
        int special = token.special;
        MwScanner.TokenLoc loc = token.loc;
        if (special == MwScanner.S_NEWLINE) {
            switch (state) {
                case IfEndState:
                    state = State.IfBodyState;
                    return true;
                case IfElseifEndState:
                    state = State.IfElseifBodyState;
                    return true;
                case IfElseEndState:
                    state = State.IfElseBodyState;
                    return true;
                case IfElseJunkState:
                    state = State.IfElseBodyState;
                    return true;
                case WhileEndState:
                    state = State.WhileBodyState;
                    return true;
                case IfBodyState:
                case IfElseifBodyState:
                case IfElseBodyState:
                case WhileBodyState:
                    return true;
                case IfEndifState:
                case WhileEndwhileState:
                    return false;
                default:
                    break;
            }
        } else if (state == State.IfElseJunkState) {
            getErrorHandler().warning("Extra text after else", loc);
            SkipParser skip = new SkipParser(getErrorHandler(), getContext());
            skip.scanRest(scanner);
            state = State.IfElseBodyState;
            return true;
        }
        return super.handleSpecial(token, scanner);
    }

    // OpenMW components/compiler/controlparser.cpp:284-291 @ f4bec41
    @Override
    void reset() {
        code.clear();
        codeBlock.clear();
        ifCode.clear();
        state = State.StartState;
        super.reset();
    }
}
