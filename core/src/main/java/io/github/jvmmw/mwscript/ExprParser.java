/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Expression parser (components/compiler/exprparser.hpp:16-106,
 * exprparser.cpp:25-762 @ f4bec41): shunting-yard over operand and
 * operator stacks, emitting Generator code as operators pop.
 */
final class ExprParser extends MwParser {
    private final Locals.Declarations locals;
    private final MwLiterals literals;
    private final List<Character> operands = new ArrayList<>();
    private final List<Character> operators = new ArrayList<>();
    private boolean nextOperand = true;
    private MwScanner.TokenLoc tokenLoc = new MwScanner.TokenLoc();
    private final List<Integer> code = new ArrayList<>();
    private boolean first = true;
    private final boolean argument;
    private String explicit = "";
    private boolean refOp;
    private boolean memberOp;

    // OpenMW components/compiler/exprparser.cpp:25-58 @ f4bec41
    static int getPriority(char op) {
        switch (op) {
            case '(':
                return 0;
            case 'e':
            case 'n':
            case 'l':
            case 'L':
            case 'g':
            case 'G':
                return 1;
            case '+':
            case '-':
                return 2;
            case '*':
            case '/':
                return 3;
            case 'm':
                return 4;
            default:
                return 0;
        }
    }

    // OpenMW components/compiler/exprparser.cpp:60-89 @ f4bec41
    private char getOperandType(int index) {
        if (operands.isEmpty() || index < 0 || index >= operands.size()) {
            throw new IllegalStateException("expression operand stack");
        }
        return operands.get(operands.size() - 1 - index);
    }

    private char getOperandType() {
        return getOperandType(0);
    }

    private char getOperator() {
        if (operators.isEmpty()) {
            throw new IllegalStateException("expression operator stack");
        }
        return operators.get(operators.size() - 1);
    }

    private boolean isOpen() {
        return operators.contains('(');
    }

    private void popOperator() {
        operators.remove(operators.size() - 1);
    }

    private void popOperand() {
        operands.remove(operands.size() - 1);
    }

    // OpenMW components/compiler/exprparser.cpp:91-105 @ f4bec41
    private void replaceBinaryOperands() {
        char t1 = getOperandType(1);
        char t2 = getOperandType();
        popOperand();
        popOperand();
        if (t1 == t2) {
            operands.add(t1);
        } else if (t1 == 'f' || t2 == 'f') {
            operands.add('f');
        } else {
            throw new IllegalStateException("Failed to determine result operand type");
        }
    }

    // OpenMW components/compiler/exprparser.cpp:107-165 @ f4bec41
    private void pop() {
        char op = getOperator();
        switch (op) {
            case 'm':
                Generator.negate(code, getOperandType());
                popOperator();
                break;
            case '+':
                Generator.add(code, getOperandType(1), getOperandType());
                popOperator();
                replaceBinaryOperands();
                break;
            case '-':
                Generator.sub(code, getOperandType(1), getOperandType());
                popOperator();
                replaceBinaryOperands();
                break;
            case '*':
                Generator.mul(code, getOperandType(1), getOperandType());
                popOperator();
                replaceBinaryOperands();
                break;
            case '/':
                Generator.div(code, getOperandType(1), getOperandType());
                popOperator();
                replaceBinaryOperands();
                break;
            case 'e':
            case 'n':
            case 'l':
            case 'L':
            case 'g':
            case 'G':
                Generator.compare(code, op, getOperandType(1), getOperandType());
                popOperator();
                popOperand();
                popOperand();
                operands.add('l');
                break;
            default:
                throw new IllegalStateException("Unknown operator");
        }
    }

    // OpenMW components/compiler/exprparser.cpp:167-188 @ f4bec41
    private void pushIntegerLiteral(int value) {
        nextOperand = false;
        operands.add('l');
        Generator.pushInt(code, literals, value);
    }

    private void pushFloatLiteral(float value) {
        nextOperand = false;
        operands.add('f');
        Generator.pushFloat(code, literals, value);
    }

    private void pushBinaryOperator(char c) {
        while (!operators.isEmpty() && getPriority(getOperator()) >= getPriority(c)) {
            pop();
        }
        operators.add(c);
        nextOperand = true;
    }

    // OpenMW components/compiler/exprparser.cpp:190-196 @ f4bec41
    private void close() {
        while (getOperator() != '(') {
            pop();
        }
        popOperator();
    }

    // OpenMW components/compiler/exprparser.cpp:198-223 @ f4bec41
    int parseArguments(String arguments, MwScanner scanner) {
        return parseArguments(arguments, scanner, code, -1, false);
    }

    // OpenMW components/compiler/exprparser.hpp:96-97 @ f4bec41
    int parseArguments(String arguments, MwScanner scanner,
                       List<Integer> code, int ignoreKeyword) {
        return parseArguments(arguments, scanner, code, ignoreKeyword, false);
    }

    // OpenMW components/compiler/exprparser.cpp:203-223 @ f4bec41
    boolean handleMemberAccess(String name) {
        memberOp = false;
        String name2 = toLower(name);
        String id = toLower(explicit);
        CompilerContext.MemberType type = getContext().getMemberType(name2, id);
        if (type.type != ' ') {
            Generator.fetchMember(code, literals, type.type, name2, id, !type.reference);
            nextOperand = false;
            explicit = "";
            operands.add(type.type == 'f' ? 'f' : 'l');
            return true;
        }
        return false;
    }

    // OpenMW components/compiler/exprparser.cpp:225-236 @ f4bec41
    ExprParser(MwErrors errorHandler, CompilerContext context,
               Locals.Declarations locals, MwLiterals literals) {
        this(errorHandler, context, locals, literals, false);
    }

    ExprParser(MwErrors errorHandler, CompilerContext context,
               Locals.Declarations locals, MwLiterals literals, boolean argument) {
        super(errorHandler, context);
        this.locals = locals;
        this.literals = literals;
        this.argument = argument;
    }

    // OpenMW components/compiler/exprparser.cpp:238-258 @ f4bec41
    @Override
    boolean handleInt(MwScanner.Token token, MwScanner scanner) {
        if (!explicit.isEmpty()) {
            return super.handleInt(token, scanner);
        }
        first = false;
        if (nextOperand) {
            start();
            pushIntegerLiteral(token.intValue);
            tokenLoc = token.loc;
            return true;
        } else {
            scanner.putbackToken(token);
            return false;
        }
    }

    // OpenMW components/compiler/exprparser.cpp:260-280 @ f4bec41
    @Override
    boolean handleFloat(MwScanner.Token token, MwScanner scanner) {
        if (!explicit.isEmpty()) {
            return super.handleFloat(token, scanner);
        }
        first = false;
        if (nextOperand) {
            start();
            pushFloatLiteral(token.floatValue);
            tokenLoc = token.loc;
            return true;
        } else {
            scanner.putbackToken(token);
            return false;
        }
    }

    private static final Pattern LEADING_FLOAT = Pattern.compile(
        "^[-+]?(\\d+\\.?\\d*|\\.\\d+)([eE][-+]?\\d+)?");

    // OpenMW components/compiler/exprparser.cpp:282-354 @ f4bec41
    @Override
    boolean handleName(MwScanner.Token token, MwScanner scanner) {
        String name = token.name;
        MwScanner.TokenLoc loc = token.loc;
        if (!explicit.isEmpty()) {
            if (!refOp) {
                if (memberOp && handleMemberAccess(name)) {
                    return true;
                }
                return super.handleName(token, scanner);
            } else {
                explicit = "";
                getErrorHandler().warning("Stray explicit reference", loc);
            }
        }
        first = false;
        if (nextOperand) {
            start();
            String name2 = toLower(name);
            char type = locals.getType(name2);
            if (type != ' ') {
                Generator.fetchLocal(code, type, locals.getIndex(name2));
                nextOperand = false;
                operands.add(type == 'f' ? 'f' : 'l');
                return true;
            }
            type = getContext().getGlobalType(name2);
            if (type != ' ') {
                Generator.fetchGlobal(code, literals, type, name2);
                nextOperand = false;
                operands.add(type == 'f' ? 'f' : 'l');
                return true;
            }
            if (explicit.isEmpty() && getContext().isId(name2)) {
                explicit = name2;
                return true;
            }
            // Legacy fallback (exprparser.cpp:334-347): a string that
            // is no variable at all becomes a float literal.
            float number = 0f;
            Matcher matcher = LEADING_FLOAT.matcher(name2);
            if (matcher.find()) {
                try {
                    number = Float.parseFloat(matcher.group());
                } catch (NumberFormatException e) {
                    number = 0f;
                }
            }
            pushFloatLiteral(number);
            tokenLoc = loc;
            getErrorHandler().warning("Parsing a non-variable string as a number: "
                + String.format(Locale.ROOT, "%g", (double) number), loc);
            return true;
        } else {
            scanner.putbackToken(token);
            return false;
        }
    }

    private static String stripQuotes(String name) {
        if (name.length() >= 2 && name.charAt(0) == '"'
            && name.charAt(name.length() - 1) == '"') {
            return name.substring(1, name.length() - 1);
        }
        return name;
    }

    // OpenMW components/compiler/exprparser.cpp:356-461 @ f4bec41
    @Override
    boolean handleKeyword(MwScanner.Token token, MwScanner scanner) {
        int keyword = token.keyword;
        MwScanner.TokenLoc loc = token.loc;
        KeywordRegistry extensions = getContext() == null
            ? null : getContext().getExtensions();
        if (extensions != null) {
            boolean foundInstruction = extensions.instructionDef(keyword) != null;
            boolean foundFunction = extensions.functionDef(keyword) != null;
            if (foundInstruction || (explicit.isEmpty() && foundFunction)) {
                String name = stripQuotes(loc.literal);
                if (foundInstruction
                    || locals.getType(toLower(name)) != ' ') {
                    return handleName(
                        MwScanner.Token.named(name, loc), scanner);
                }
            }
        }
        if (keyword == MwScanner.K_END || keyword == MwScanner.K_BEGIN
            || keyword == MwScanner.K_SHORT || keyword == MwScanner.K_LONG
            || keyword == MwScanner.K_FLOAT || keyword == MwScanner.K_IF
            || keyword == MwScanner.K_ENDIF || keyword == MwScanner.K_ELSE
            || keyword == MwScanner.K_ELSEIF || keyword == MwScanner.K_WHILE
            || keyword == MwScanner.K_ENDWHILE || keyword == MwScanner.K_RETURN
            || keyword == MwScanner.K_MESSAGEBOX || keyword == MwScanner.K_SET
            || keyword == MwScanner.K_TO) {
            return handleName(
                MwScanner.Token.named(loc.literal, loc), scanner);
        }
        first = false;
        if (!explicit.isEmpty()) {
            if (refOp && nextOperand) {
                if (extensions != null) {
                    KeywordRegistry.FunctionDef function =
                        extensions.functionDef(keyword);
                    if (function != null) {
                        boolean hasExplicit = function.codeExplicit != -1;
                        String id = explicit;
                        if (!hasExplicit) {
                            getErrorHandler().warning(
                                "Stray explicit reference", loc);
                            explicit = "";
                            id = "";
                        }
                        start();
                        tokenLoc = loc;
                        int optionals =
                            parseArguments(function.argumentType, scanner);
                        extensions.generateFunctionCode(
                            keyword, code, literals, id, optionals);
                        operands.add(function.returnType);
                        explicit = "";
                        refOp = false;
                        nextOperand = false;
                        return true;
                    }
                }
            }
            return super.handleKeyword(token, scanner);
        }
        if (nextOperand) {
            if (extensions != null) {
                start();
                KeywordRegistry.FunctionDef function =
                    extensions.functionDef(keyword);
                if (function != null) {
                    tokenLoc = loc;
                    int optionals =
                        parseArguments(function.argumentType, scanner);
                    extensions.generateFunctionCode(
                        keyword, code, literals, "", optionals);
                    operands.add(function.returnType);
                    nextOperand = false;
                    return true;
                }
            }
        } else {
            scanner.putbackToken(token);
            return false;
        }
        return super.handleKeyword(token, scanner);
    }

    // OpenMW components/compiler/exprparser.cpp:463-599 @ f4bec41
    @Override
    boolean handleSpecial(MwScanner.Token token, MwScanner scanner) {
        int code = token.special;
        MwScanner.TokenLoc loc = token.loc;
        if (!explicit.isEmpty()) {
            if (refOp && code == MwScanner.S_OPEN) {
                operators.add('(');
                tokenLoc = loc;
                return true;
            }
            if (!refOp && code == MwScanner.S_REF) {
                refOp = true;
                return true;
            }
            if (!memberOp && code == MwScanner.S_MEMBER) {
                memberOp = true;
                return true;
            }
            return super.handleSpecial(token, scanner);
        }
        first = false;
        if (code == MwScanner.S_NEWLINE) {
            if (tokenLoc.literal.isEmpty()) {
                tokenLoc = loc;
            }
            scanner.putbackToken(token);
            return false;
        }
        if (code == MwScanner.S_MINUS && nextOperand) {
            operators.add('m');
            tokenLoc = loc;
            return true;
        }
        if (code == MwScanner.S_PLUS && nextOperand) {
            tokenLoc = loc;
            return true;
        }
        if (code == MwScanner.S_OPEN) {
            if (nextOperand) {
                operators.add('(');
                tokenLoc = loc;
                return true;
            } else {
                scanner.putbackToken(token);
                return false;
            }
        }
        if (code == MwScanner.S_CLOSE && !nextOperand) {
            if (isOpen()) {
                close();
                return true;
            }
            tokenLoc = loc;
            scanner.putbackToken(token);
            return false;
        }
        if (!nextOperand) {
            tokenLoc = loc;
            char c = 0;
            switch (code) {
                case MwScanner.S_PLUS:
                    c = '+';
                    break;
                case MwScanner.S_MINUS:
                    c = '-';
                    break;
                case MwScanner.S_MULT:
                    pushBinaryOperator('*');
                    return true;
                case MwScanner.S_DIV:
                    pushBinaryOperator('/');
                    return true;
                case MwScanner.S_CMPEQ:
                    c = 'e';
                    break;
                case MwScanner.S_CMPNE:
                    c = 'n';
                    break;
                case MwScanner.S_CMPLT:
                    c = 'l';
                    break;
                case MwScanner.S_CMPLE:
                    c = 'L';
                    break;
                case MwScanner.S_CMPGT:
                    c = 'g';
                    break;
                case MwScanner.S_CMPGE:
                    c = 'G';
                    break;
                default:
                    break;
            }
            if (c != 0) {
                if (argument && !isOpen()) {
                    scanner.putbackToken(token);
                    return false;
                }
                pushBinaryOperator(c);
                return true;
            }
        }
        return super.handleSpecial(token, scanner);
    }

    // OpenMW components/compiler/exprparser.cpp:601-635 @ f4bec41
    @Override
    void reset() {
        operands.clear();
        operators.clear();
        nextOperand = true;
        code.clear();
        first = true;
        explicit = "";
        refOp = false;
        memberOp = false;
        super.reset();
    }

    // OpenMW components/compiler/exprparser.cpp:614-635 @ f4bec41
    char append(List<Integer> out) {
        if (operands.isEmpty() && operators.isEmpty()) {
            getErrorHandler().error("Missing expression", tokenLoc);
            return 'l';
        }
        if (nextOperand || operands.isEmpty()) {
            getErrorHandler().error("Syntax error in expression", tokenLoc);
            return 'l';
        }
        while (!operators.isEmpty()) {
            pop();
        }
        out.addAll(code);
        if (operands.size() != 1) {
            throw new IllegalStateException("expression operand count");
        }
        return operands.get(0);
    }

    // OpenMW components/compiler/exprparser.cpp:637-756 @ f4bec41
    int parseArguments(String arguments, MwScanner scanner, List<Integer> code,
                       int ignoreKeyword, boolean expectNames) {
        boolean optional = false;
        int optionalCount = 0;
        ExprParser parser = new ExprParser(
            getErrorHandler(), getContext(), locals, literals, true);
        StringParser stringParser = new StringParser(
            getErrorHandler(), getContext(), literals);
        DiscardParser discardParser = new DiscardParser(
            getErrorHandler(), getContext());
        JunkParser junkParser = new JunkParser(
            getErrorHandler(), getContext(), ignoreKeyword);
        Deque<List<Integer>> stack = new ArrayDeque<>();

        for (int ai = 0; ai < arguments.length(); ai++) {
            char argument = arguments.charAt(ai);
            if (argument == '/') {
                optional = true;
            } else if (argument == 'S' || argument == 'c' || argument == 'x') {
                stringParser.reset();
                if (optional || argument == 'x') {
                    stringParser.setOptional(true);
                }
                if (argument == 'c') {
                    stringParser.smashCase();
                }
                if (argument == 'x') {
                    stringParser.discard();
                }
                scanner.enableExpectName();
                stringParser.scanRest(scanner);
                if ((optional || argument == 'x') && stringParser.isEmpty()) {
                    break;
                }
                if (argument != 'x') {
                    List<Integer> tmp = new ArrayList<>();
                    stringParser.append(tmp);
                    stack.push(tmp);
                    if (optional) {
                        ++optionalCount;
                    }
                } else {
                    getErrorHandler().warning("Extra argument",
                        stringParser.getTokenLoc());
                }
            } else if (argument == 'X') {
                parser.reset();
                parser.setOptional(true);
                parser.scanRest(scanner);
                if (parser.isEmpty()) {
                    break;
                } else {
                    getErrorHandler().warning("Extra argument",
                        parser.getTokenLoc());
                }
            } else if (argument == 'z') {
                discardParser.reset();
                discardParser.setOptional(true);
                discardParser.scanRest(scanner);
                if (discardParser.isEmpty()) {
                    break;
                } else {
                    getErrorHandler().warning("Extra argument",
                        discardParser.getTokenLoc());
                }
            } else if (argument == 'j') {
                junkParser.reset();
                junkParser.scanRest(scanner);
            } else {
                parser.reset();
                if (optional) {
                    parser.setOptional(true);
                }
                if (expectNames) {
                    scanner.enableExpectName();
                }
                parser.scanRest(scanner);
                if (optional && parser.isEmpty()) {
                    break;
                }
                List<Integer> tmp = new ArrayList<>();
                char type = parser.append(tmp);
                if (type != argument) {
                    Generator.convert(tmp, type, argument);
                }
                stack.push(tmp);
                if (optional) {
                    ++optionalCount;
                }
            }
        }

        while (!stack.isEmpty()) {
            code.addAll(stack.pop());
        }
        return optionalCount;
    }

    // OpenMW components/compiler/exprparser.cpp:758-761 @ f4bec41
    MwScanner.TokenLoc getTokenLoc() {
        return tokenLoc;
    }
}
