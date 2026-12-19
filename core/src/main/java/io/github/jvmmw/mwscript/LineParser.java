/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;

/**
 * Line parser (components/compiler/lineparser.hpp:20-83,
 * lineparser.cpp:19-518 @ f4bec41): one script line — assignment,
 * declaration, messagebox, return, or an extension call. Script and
 * control parsers construct it with allowExpression=false, so the
 * naked-expression branches stay dormant here exactly as in C++.
 */
final class LineParser extends MwParser {

    private enum State {
        BeginState, SetState, SetLocalVarState, SetGlobalVarState,
        SetPotentialMemberVarState, SetMemberVarState, SetMemberVarState2,
        MessageState, MessageButtonState, EndState,
        PotentialExplicitState, ExplicitState, MemberState
    }

    private final Locals.Declarations locals;
    private final MwLiterals literals;
    private final List<Integer> code;
    private State state = State.BeginState;
    private String name = "";
    private String memberName = "";
    private boolean referenceMember;
    private final List<String> potentialButtons = new ArrayList<>();
    private int numButtons;
    private String explicit = "";
    private char type;
    private final ExprParser exprParser;
    private final boolean allowExpression;

    // OpenMW components/compiler/lineparser.cpp:19-53 @ f4bec41
    private void parseExpression(MwScanner scanner, MwScanner.TokenLoc loc) {
        exprParser.reset();
        if (!explicit.isEmpty()) {
            exprParser.handleName(
                MwScanner.Token.named(explicit, loc), scanner);
            if (state == State.MemberState) {
                exprParser.handleSpecial(MwScanner.Token.specialToken(
                    MwScanner.S_MEMBER, loc), scanner);
            } else {
                exprParser.handleSpecial(MwScanner.Token.specialToken(
                    MwScanner.S_REF, loc), scanner);
            }
        }
        exprParser.scanRest(scanner);
        char resultType = exprParser.append(code);
        state = State.EndState;
        switch (resultType) {
            case 'l':
                Generator.report(code, literals, "%d");
                break;
            case 'f':
                Generator.report(code, literals, "%f");
                break;
            default:
                throw new RuntimeException("Unknown expression result type");
        }
    }

    // OpenMW components/compiler/lineparser.cpp:55-67 @ f4bec41
    LineParser(MwErrors errorHandler, CompilerContext context,
               Locals.Declarations locals, MwLiterals literals,
               List<Integer> code) {
        this(errorHandler, context, locals, literals, code, false);
    }

    LineParser(MwErrors errorHandler, CompilerContext context,
               Locals.Declarations locals, MwLiterals literals,
               List<Integer> code, boolean allowExpression) {
        super(errorHandler, context);
        this.locals = locals;
        this.literals = literals;
        this.code = code;
        this.allowExpression = allowExpression;
        this.exprParser = new ExprParser(errorHandler, context, locals, literals);
    }

    // OpenMW components/compiler/lineparser.cpp:69-84 @ f4bec41
    @Override
    boolean handleInt(MwScanner.Token token, MwScanner scanner) {
        if (allowExpression && state == State.BeginState) {
            scanner.putbackToken(token);
            parseExpression(scanner, token.loc);
            return true;
        } else if (state == State.SetState) {
            return handleName(MwScanner.Token.named(
                token.loc.literal, token.loc), scanner);
        }
        return super.handleInt(token, scanner);
    }

    // OpenMW components/compiler/lineparser.cpp:86-96 @ f4bec41
    @Override
    boolean handleFloat(MwScanner.Token token, MwScanner scanner) {
        if (allowExpression && state == State.BeginState) {
            scanner.putbackToken(token);
            parseExpression(scanner, token.loc);
            return true;
        }
        return super.handleFloat(token, scanner);
    }

    // OpenMW components/compiler/lineparser.cpp:98-213 @ f4bec41
    @Override
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        String nameArg = token.name;
        MwScanner.TokenLoc loc = token.loc;
        if (state == State.SetState) {
            String name2 = toLower(nameArg);
            name = name2;
            char localsType = locals.getType(name2);
            if (localsType != ' ') {
                type = localsType;
                state = State.SetLocalVarState;
                return true;
            }
            localsType = getContext().getGlobalType(name2);
            if (localsType != ' ') {
                type = localsType;
                state = State.SetGlobalVarState;
                return true;
            }
            state = State.SetPotentialMemberVarState;
            return true;
        }
        if (state == State.SetMemberVarState) {
            memberName = toLower(nameArg);
            CompilerContext.MemberType memberType =
                getContext().getMemberType(memberName, name);
            if (memberType.type != ' ') {
                state = State.SetMemberVarState2;
                type = memberType.type;
                referenceMember = memberType.reference;
                return true;
            }
            getErrorHandler().error("Unknown variable", loc);
            SkipParser skip = new SkipParser(getErrorHandler(), getContext());
            skip.scanRest(scanner);
            return false;
        }
        if (state == State.MessageState) {
            String arguments = argumentsFromMessageFormat(nameArg);
            if (!arguments.isEmpty()) {
                exprParser.reset();
                exprParser.parseArguments(arguments, scanner, code, -1, true);
            }
            name = nameArg;
            state = State.MessageButtonState;
            scanner.enableExpectName();
            scanner.enableTolerantNames();
            return true;
        }
        if (state == State.MessageButtonState) {
            potentialButtons.add(nameArg);
            if (loc.literal.length() >= 2
                && loc.literal.charAt(0) == '"'
                && loc.literal.charAt(loc.literal.length() - 1) == '"') {
                ++numButtons;
            }
            scanner.enableExpectName();
            return true;
        }
        if (state == State.BeginState && getContext().isId(nameArg)) {
            state = State.PotentialExplicitState;
            explicit = toLower(nameArg);
            return true;
        }
        if (state == State.BeginState && allowExpression) {
            String name2 = toLower(nameArg);
            char localsType = locals.getType(name2);
            if (localsType != ' ') {
                scanner.putbackToken(token);
                parseExpression(scanner, loc);
                return true;
            }
            localsType = getContext().getGlobalType(name2);
            if (localsType != ' ') {
                scanner.putbackToken(token);
                parseExpression(scanner, loc);
                return true;
            }
        }
        return super.handleName(token, scanner);
    }

    private static String stripQuotes(String value) {
        if (value.length() >= 2 && value.charAt(0) == '"'
            && value.charAt(value.length() - 1) == '"') {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    // OpenMW components/compiler/lineparser.cpp:215-427 @ f4bec41
    @Override
    boolean handleKeyword(MwScanner.Token token, MwScanner scanner) {
        int keyword = token.keyword;
        MwScanner.TokenLoc loc = token.loc;
        KeywordRegistry extensions = getContext() == null
            ? null : getContext().getExtensions();

        if (state == State.MessageState && extensions != null) {
            if (extensions.instructionDef(keyword) != null) {
                return handleName(MwScanner.Token.named(
                    stripQuotes(loc.literal), loc), scanner);
            }
        }

        if (state == State.SetMemberVarState) {
            memberName = loc.literal;
            CompilerContext.MemberType memberType =
                getContext().getMemberType(memberName, name);
            if (memberType.type != ' ') {
                state = State.SetMemberVarState2;
                type = memberType.type;
                referenceMember = memberType.reference;
                return true;
            }
        }

        if (state == State.SetPotentialMemberVarState
            && keyword == MwScanner.K_TO) {
            getErrorHandler().warning("Unknown variable", loc);
            SkipParser skip = new SkipParser(getErrorHandler(), getContext());
            skip.scanRest(scanner);
            return false;
        }

        if (state == State.SetState || state == State.MessageButtonState) {
            return handleName(
                MwScanner.Token.named(loc.literal, loc), scanner);
        }

        if (state == State.BeginState || state == State.ExplicitState) {
            if (extensions != null) {
                KeywordRegistry.InstructionDef instruction =
                    extensions.instructionDef(keyword);
                if (instruction != null) {
                    boolean hasExplicit = state == State.ExplicitState
                        && instruction.codeExplicit != -1;
                    if (!hasExplicit && state == State.ExplicitState) {
                        getErrorHandler().warning(
                            "Stray explicit reference", loc);
                        explicit = "";
                    }
                    List<Integer> instructionCode = new ArrayList<>();
                    int optionals = exprParser.parseArguments(
                        instruction.argumentType, scanner, instructionCode, keyword);
                    code.addAll(instructionCode);
                    extensions.generateInstructionCode(
                        keyword, code, literals, explicit, optionals);
                    SkipParser skip = new SkipParser(
                        getErrorHandler(), getContext(), true);
                    skip.scanRest(scanner);
                    state = State.EndState;
                    return true;
                }
                KeywordRegistry.FunctionDef function =
                    extensions.functionDef(keyword);
                if (function != null) {
                    boolean hasExplicit = state == State.ExplicitState
                        && function.codeExplicit != -1;
                    if (!hasExplicit && state == State.ExplicitState) {
                        getErrorHandler().warning(
                            "Stray explicit reference", loc);
                        explicit = "";
                    }
                    if (allowExpression) {
                        scanner.putbackToken(token);
                        parseExpression(scanner, loc);
                    } else {
                        List<Integer> functionCode = new ArrayList<>();
                        int optionals = exprParser.parseArguments(
                            function.argumentType, scanner, functionCode, keyword);
                        code.addAll(functionCode);
                        extensions.generateFunctionCode(
                            keyword, code, literals, explicit, optionals);
                        SkipParser skip = new SkipParser(
                            getErrorHandler(), getContext(), true);
                        skip.scanRest(scanner);
                    }
                    state = State.EndState;
                    return true;
                }
            }
        }

        if (state == State.ExplicitState) {
            getErrorHandler().warning("Stray explicit reference", loc);
            state = State.BeginState;
            explicit = "";
        }

        if (state == State.BeginState) {
            switch (keyword) {
                case MwScanner.K_SHORT:
                case MwScanner.K_LONG:
                case MwScanner.K_FLOAT: {
                    if (!getContext().canDeclareLocals()) {
                        getErrorHandler().error(
                            "Local variables cannot be declared in this context",
                            loc);
                        SkipParser skip = new SkipParser(
                            getErrorHandler(), getContext());
                        skip.scanRest(scanner);
                        return true;
                    }
                    DeclarationParser declaration = new DeclarationParser(
                        getErrorHandler(), getContext(), locals);
                    if (declaration.handleKeyword(token, scanner)) {
                        declaration.scanRest(scanner);
                    }
                    return false;
                }
                case MwScanner.K_SET:
                    state = State.SetState;
                    return true;
                case MwScanner.K_MESSAGEBOX:
                    state = State.MessageState;
                    scanner.enableStrictKeywords();
                    return true;
                case MwScanner.K_RETURN:
                    Generator.exit(code);
                    state = State.EndState;
                    return true;
                case MwScanner.K_ELSE:
                    getErrorHandler().warning("Stray else", loc);
                    state = State.EndState;
                    return true;
                case MwScanner.K_ENDIF:
                    getErrorHandler().warning("Stray endif", loc);
                    state = State.EndState;
                    return true;
                case MwScanner.K_BEGIN:
                    getErrorHandler().warning("Stray begin", loc);
                    state = State.EndState;
                    return true;
                default:
                    break;
            }
        } else if (state == State.SetLocalVarState
            && keyword == MwScanner.K_TO) {
            exprParser.reset();
            exprParser.scanRest(scanner);
            List<Integer> valueCode = new ArrayList<>();
            char valueType = exprParser.append(valueCode);
            Generator.assignToLocal(code, locals.getType(name),
                locals.getIndex(name), valueCode, valueType);
            state = State.EndState;
            return true;
        } else if (state == State.SetGlobalVarState
            && keyword == MwScanner.K_TO) {
            exprParser.reset();
            exprParser.scanRest(scanner);
            List<Integer> valueCode = new ArrayList<>();
            char valueType = exprParser.append(valueCode);
            Generator.assignToGlobal(code, literals, type, name,
                valueCode, valueType);
            state = State.EndState;
            return true;
        } else if (state == State.SetMemberVarState2
            && keyword == MwScanner.K_TO) {
            exprParser.reset();
            exprParser.scanRest(scanner);
            List<Integer> valueCode = new ArrayList<>();
            char valueType = exprParser.append(valueCode);
            Generator.assignToMember(code, literals, type, memberName, name,
                valueCode, valueType, !referenceMember);
            state = State.EndState;
            return true;
        }
        return super.handleKeyword(token, scanner);
    }

    // OpenMW components/compiler/lineparser.cpp:429-492 @ f4bec41
    @Override
    boolean handleSpecial(MwScanner.Token token, MwScanner scanner) {
        int special = token.special;
        MwScanner.TokenLoc loc = token.loc;
        if (state == State.EndState && special == MwScanner.S_OPEN) {
            getErrorHandler().warning(
                "Stray '[' or '(' at the end of the line", loc);
            return true;
        }
        if (special == MwScanner.S_NEWLINE
            && (state == State.EndState || state == State.BeginState)) {
            return false;
        }
        if (special == MwScanner.S_REF
            && state == State.SetPotentialMemberVarState) {
            getErrorHandler().warning("Stray explicit reference", loc);
            state = State.SetState;
            return true;
        }
        if (special == MwScanner.S_REF
            && state == State.PotentialExplicitState) {
            state = State.ExplicitState;
            return true;
        }
        if (special == MwScanner.S_MEMBER
            && state == State.PotentialExplicitState && allowExpression) {
            state = State.MemberState;
            parseExpression(scanner, loc);
            state = State.EndState;
            return true;
        }
        if (special == MwScanner.S_NEWLINE
            && state == State.MessageButtonState) {
            if (numButtons > 10) {
                getErrorHandler().warning(
                    "Only 10 message box buttons can be used", loc);
                numButtons = 10;
            }
            for (int i = 0; i < numButtons; i++) {
                Generator.pushString(code, literals, potentialButtons.get(i));
            }
            Generator.message(code, literals, name, numButtons);
            potentialButtons.clear();
            numButtons = 0;
            return false;
        }
        if (special == MwScanner.S_MEMBER
            && state == State.SetPotentialMemberVarState) {
            state = State.SetMemberVarState;
            return true;
        }
        if (allowExpression && state == State.BeginState
            && (special == MwScanner.S_OPEN || special == MwScanner.S_MINUS
                || special == MwScanner.S_PLUS)) {
            scanner.putbackToken(token);
            parseExpression(scanner, loc);
            state = State.EndState;
            return true;
        }
        return super.handleSpecial(token, scanner);
    }

    // OpenMW components/compiler/lineparser.cpp:494-499 @ f4bec41
    @Override
    void reset() {
        state = State.BeginState;
        name = "";
        explicit = "";
        super.reset();
    }

    // OpenMW components/misc/messageformatparser.cpp:26-97 @ f4bec41
    // plus GetArgumentsFromMessageFormat (lineparser.cpp:501-518).
    static String argumentsFromMessageFormat(String message) {
        StringBuilder arguments = new StringBuilder();
        int size = message.length();
        for (int i = 0; i < size; ++i) {
            if (message.charAt(i) != '%') {
                continue;
            }
            if (++i == size) {
                break;
            }
            if (message.charAt(i) == '%') {
                continue;
            }
            while (i < size) {
                char flag = message.charAt(i);
                if (flag == '-' || flag == '+' || flag == ' '
                    || flag == '0' || flag == '#') {
                    ++i;
                } else {
                    break;
                }
            }
            i = parseFormatNumber(message, i, -1);
            if (i < size) {
                if (message.charAt(i) == '.') {
                    ++i;
                    i = parseFormatNumber(message, i, 0);
                }
                if (i < size) {
                    char conversion = message.charAt(i);
                    if (conversion == 'S' || conversion == 's') {
                        arguments.append('S');
                    } else if (conversion == 'd' || conversion == 'i') {
                        arguments.append('l');
                    } else if (conversion == 'f' || conversion == 'F'
                        || conversion == 'e' || conversion == 'E'
                        || conversion == 'g' || conversion == 'G'
                        || conversion == 'a' || conversion == 'A') {
                        arguments.append('f');
                    }
                }
            }
        }
        return arguments.toString();
    }

    private static int parseFormatNumber(String message, int i, int fallback) {
        if (i < message.length() && message.charAt(i) >= '0'
            && message.charAt(i) <= '9') {
            int start = i;
            while (i < message.length() && message.charAt(i) >= '0'
                && message.charAt(i) <= '9') {
                ++i;
            }
            try {
                return Integer.parseInt(message.substring(start, i));
            } catch (NumberFormatException e) {
                return start;
            }
        }
        return i;
    }
}
