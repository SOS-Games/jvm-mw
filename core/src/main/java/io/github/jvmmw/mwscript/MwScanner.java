/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * Scanner (components/compiler/scanner.hpp:182-319,
 * scanner.cpp:29-672 @ f4bec41): translates a char-stream to a token
 * stream. OpenMW delivers tokens through Parser callbacks; Java
 * parsers pull {@link Token}s instead, with the same token rules,
 * the same mode flags and a token putback stack standing in for
 * Scanner::putback* (scanner.cpp:610-643).
 *
 * <p>MultiChar (scanner.hpp:23-180) reads one UTF-8 sequence per
 * character; Java source text is already decoded, so one char is
 * one unit here. isAlpha/isDigit therefore use Character.isLetter
 * and ASCII digits, and the en-dash minus sign (scanner.hpp:79-85)
 * is kept as U+2013.
 */
public final class MwScanner {

    // OpenMW components/compiler/scanner.hpp:212-229 @ f4bec41
    public static final int K_BEGIN = 0;
    public static final int K_END = 1;
    public static final int K_SHORT = 2;
    public static final int K_LONG = 3;
    public static final int K_FLOAT = 4;
    public static final int K_IF = 5;
    public static final int K_ENDIF = 6;
    public static final int K_ELSE = 7;
    public static final int K_ELSEIF = 8;
    public static final int K_WHILE = 9;
    public static final int K_ENDWHILE = 10;
    public static final int K_RETURN = 11;
    public static final int K_MESSAGEBOX = 12;
    public static final int K_SET = 13;
    public static final int K_TO = 14;

    // OpenMW components/compiler/scanner.hpp:231-248 @ f4bec41
    public static final int S_NEWLINE = 0;
    public static final int S_OPEN = 1;
    public static final int S_CLOSE = 2;
    public static final int S_CMPEQ = 3;
    public static final int S_CMPNE = 4;
    public static final int S_CMPLT = 5;
    public static final int S_CMPLE = 6;
    public static final int S_CMPGT = 7;
    public static final int S_CMPGE = 8;
    public static final int S_PLUS = 9;
    public static final int S_MINUS = 10;
    public static final int S_MULT = 11;
    public static final int S_DIV = 12;
    public static final int S_REF = 13;
    public static final int S_MEMBER = 14;

    // OpenMW components/compiler/scanner.cpp:271-288 @ f4bec41
    static final String[] KEYWORDS = {
        "begin", "end", "short", "long", "float", "if", "endif", "else",
        "elseif", "while", "endwhile", "return", "messagebox", "set", "to"
    };

    /** Location of a token (components/compiler/tokenloc.hpp:10-22). */
    public static final class TokenLoc {
        public int column;
        public int line;
        public String literal;

        public TokenLoc() {
            this(0, 0, "");
        }

        public TokenLoc(int column, int line, String literal) {
            this.column = column;
            this.line = line;
            this.literal = literal == null ? "" : literal;
        }
    }

    public enum Kind {
        EOF, INT, FLOAT, NAME, KEYWORD, SPECIAL, NONE
    }

    /** One scanned token, delivered to a parser. */
    public static final class Token {
        public final Kind kind;
        public final int intValue;
        public final float floatValue;
        public final String name;
        public final int keyword;
        public final int special;
        public final TokenLoc loc;

        private Token(Kind kind, int intValue, float floatValue, String name,
                      int keyword, int special, TokenLoc loc) {
            this.kind = kind;
            this.intValue = intValue;
            this.floatValue = floatValue;
            this.name = name;
            this.keyword = keyword;
            this.special = special;
            this.loc = loc == null ? new TokenLoc() : loc;
        }

        public static Token eof(TokenLoc loc) {
            return new Token(Kind.EOF, 0, 0f, "", 0, 0, loc);
        }

        public static Token integer(int value, TokenLoc loc) {
            return new Token(Kind.INT, value, 0f, "", 0, 0, loc);
        }

        public static Token floating(float value, TokenLoc loc) {
            return new Token(Kind.FLOAT, 0, value, "", 0, 0, loc);
        }

        public static Token named(String name, TokenLoc loc) {
            return new Token(Kind.NAME, 0, 0f, name, 0, 0, loc);
        }

        public static Token keywordToken(int keyword, TokenLoc loc) {
            return new Token(Kind.KEYWORD, 0, 0f, "", keyword, 0, loc);
        }

        public static Token specialToken(int special, TokenLoc loc) {
            return new Token(Kind.SPECIAL, 0, 0f, "", 0, special, loc);
        }

        static Token none() {
            return new Token(Kind.NONE, 0, 0f, "", 0, 0, new TokenLoc());
        }
    }

    private final MwErrors errorHandler;
    private final String input;
    private int pos;
    private final KeywordRegistry extensions;
    private final Deque<Token> tokenStack = new ArrayDeque<>();
    private final Deque<Character> charStack = new ArrayDeque<>();
    private int line = 1;
    private int column;
    private int prevLine;
    private int prevColumn;
    private boolean strictKeywords;
    private boolean tolerantNames;
    private boolean ignoreNewline;
    private boolean expectName;
    private boolean ignoreSpecial = true;

    // OpenMW components/compiler/scanner.cpp:587-601 @ f4bec41
    public MwScanner(MwErrors errorHandler, String input,
                     KeywordRegistry extensions) {
        this.errorHandler = errorHandler;
        this.input = input == null ? "" : input;
        this.extensions = extensions;
    }

    MwErrors errors() {
        return errorHandler;
    }

    // OpenMW components/compiler/scanner.hpp:67-94 @ f4bec41
    static boolean isWhitespace(char c) {
        return c == ' ' || c == '\t' || c == ',';
    }

    static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    static boolean isMinusSign(char c) {
        return c == '-' || c == '\u2013';
    }

    static boolean isAlpha(char c) {
        if (isMinusSign(c)) {
            return false;
        }
        return Character.isLetter(c);
    }

    // OpenMW components/compiler/scanner.cpp:568-583 @ f4bec41
    boolean isStringCharacter(char c, boolean lookAhead) {
        if (lookAhead && isMinusSign(c)) {
            int next = peekChar();
            if (next >= 0 && isStringCharacter((char) next, false)) {
                return true;
            }
        }
        return isAlpha(c) || isDigit(c) || c == '_' || c == '`' || c == '\'';
    }

    // OpenMW components/compiler/scanner.cpp:29-59 @ f4bec41
    private int getChar() {
        prevLine = line;
        prevColumn = column;
        int c;
        if (!charStack.isEmpty()) {
            c = charStack.pop();
        } else if (pos < input.length()) {
            c = input.charAt(pos++);
        } else {
            return -1;
        }
        if (c == '\n') {
            strictKeywords = false;
            tolerantNames = false;
            expectName = false;
            column = 0;
            ++line;
            ignoreSpecial = true;
        } else {
            ++column;
        }
        return c;
    }

    private void putbackChar(char c) {
        charStack.push(c);
        line = prevLine;
        column = prevColumn;
    }

    private int peekChar() {
        int c = getChar();
        if (c >= 0) {
            putbackChar((char) c);
        }
        return c;
    }

    private TokenLoc locNow(String literal) {
        return new TokenLoc(column, line, literal);
    }

    static String lowerCase(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }

    // toNumeric fallbacks (scanner.cpp:230, 266): unparsable formats
    // to 0 in C++; Java mirrors that with catch-to-zero.
    static int toNumericInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static float toNumericFloat(String value) {
        try {
            return Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return 0f;
        }
    }

    // OpenMW components/compiler/scanner.cpp:603-608 @ f4bec41
    public Token nextToken() {
        while (true) {
            Token token = nextTokenOnce();
            if (token.kind != Kind.NONE) {
                return token;
            }
        }
    }

    // OpenMW components/compiler/scanner.cpp:61-197 @ f4bec41
    private Token nextTokenOnce() {
        if (!tokenStack.isEmpty()) {
            Token token = tokenStack.pop();
            // Replicate the putback behaviour of scanToken
            // (scanner.cpp:65-87).
            if (token.kind == Kind.SPECIAL && expectName
                && (token.special == S_MEMBER || token.special == S_MINUS)) {
                expectName = false;
                boolean tolerant = tolerantNames;
                tolerantNames = true;
                char first = token.loc.literal.isEmpty()
                    ? (token.special == S_MEMBER ? '.' : '-')
                    : token.loc.literal.charAt(0);
                Token named = scanNameToken(first, "");
                tolerantNames = tolerant;
                return named;
            }
            if (token.kind == Kind.SPECIAL && token.special == S_NEWLINE) {
                tolerantNames = false;
                expectName = false;
            }
            return token;
        }
        return scanFreshToken();
    }

    // OpenMW components/compiler/scanner.cpp:61-197 @ f4bec41
    private Token scanFreshToken() {
        while (true) {
            int ci = getChar();
            if (ci < 0) {
                return Token.eof(locNow(""));
            }
            char c = (char) ci;
            if (c == ';') {
                // Comment: consume to just before the newline
                // (scanner.cpp:121-142); the newline stays a token.
                while (true) {
                    int next = peekChar();
                    if (next < 0 || next == '\n') {
                        break;
                    }
                    getChar();
                }
                continue;
            } else if (isWhitespace(c)) {
                continue;
            } else if (c == ':') {
                continue;
            } else if (isAlpha(c) || c == '_' || c == '"') {
                ignoreSpecial = false;
                return scanNameToken(c, "");
            } else if (isDigit(c)) {
                ignoreSpecial = false;
                return expectName ? scanNameToken(c, "")
                                  : scanIntToken(c);
            } else if (c == 13) {
                continue;
            } else {
                Token token = scanSpecialToken(c);
                if (token.kind == Kind.NONE) {
                    continue;
                }
                return token;
            }
        }
    }

    // OpenMW components/compiler/scanner.cpp:199-233 @ f4bec41
    private Token scanIntToken(char first) {
        StringBuilder value = new StringBuilder();
        value.append(first);
        while (true) {
            int ci = getChar();
            if (ci < 0) {
                break;
            }
            char c = (char) ci;
            if (isDigit(c)) {
                value.append(c);
            } else if (!isMinusSign(c) && isStringCharacter(c, true)) {
                return scanNameToken(c, value.toString());
            } else if (c == '.') {
                return scanFloatToken(value.toString());
            } else {
                putbackChar(c);
                break;
            }
        }
        String text = value.toString();
        return Token.integer(toNumericInt(text), locNow(text));
    }

    // OpenMW components/compiler/scanner.cpp:235-269 @ f4bec41
    private Token scanFloatToken(String intValue) {
        StringBuilder value = new StringBuilder(intValue);
        value.append('.');
        boolean empty = intValue.isEmpty() || intValue.equals("-");
        boolean error = false;
        while (true) {
            int ci = getChar();
            if (ci < 0) {
                break;
            }
            char c = (char) ci;
            if (isDigit(c)) {
                value.append(c);
                empty = false;
            } else if (isAlpha(c) || c == '_') {
                error = true;
            } else {
                putbackChar(c);
                break;
            }
        }
        if (empty || error) {
            errorHandler.error("Syntax error", locNow(value.toString()));
        }
        String text = value.toString();
        return Token.floating(toNumericFloat(text), locNow(text));
    }

    // OpenMW components/compiler/scanner.cpp:290-352 @ f4bec41
    private Token scanNameToken(char first, String initial) {
        StringBuilder name = new StringBuilder(initial == null ? "" : initial);
        name.append(first);
        while (true) {
            int ci = getChar();
            if (ci < 0) {
                break;
            }
            char c = (char) ci;
            if (name.length() > 0 && name.charAt(0) == '"') {
                if (c == '"') {
                    name.append(c);
                    break;
                } else if (c == '\n') {
                    if (ignoreNewline) {
                        errorHandler.warning(
                            "string contains newline character, make sure that it is intended",
                            locNow(name.toString()));
                        name.append(c);
                    } else {
                        boolean allWhitespace = true;
                        for (int i = 1; i < name.length(); i++) {
                            if (name.charAt(i) == ';') {
                                break;
                            } else if (name.charAt(i) != '\t'
                                && name.charAt(i) != ' ' && name.charAt(i) != '\r') {
                                allWhitespace = false;
                                break;
                            }
                        }
                        if (allWhitespace) {
                            errorHandler.warning("unterminated empty string",
                                locNow(""));
                            return Token.none();
                        }
                        errorHandler.error("incomplete string or name",
                            locNow(name.toString()));
                    }
                } else {
                    name.append(c);
                }
            } else if (!(c == '"' && name.isEmpty())) {
                if (!isStringCharacter(c, true)
                    && !(tolerantNames && (c == '.' || c == '-'))) {
                    putbackChar(c);
                    break;
                }
                name.append(c);
            } else {
                name.append(c);
            }
        }
        String raw = name.toString();
        if (raw.isEmpty()) {
            return Token.none();
        }
        TokenLoc loc = locNow(raw);
        String tokenName = raw;
        if (tokenName.length() >= 2 && tokenName.charAt(0) == '"'
            && tokenName.charAt(tokenName.length() - 1) == '"') {
            tokenName = tokenName.substring(1, tokenName.length() - 1);
            if (strictKeywords) {
                return Token.named(tokenName, loc);
            }
        }
        String lower = lowerCase(tokenName);
        int keywordIndex = -1;
        for (int i = 0; i < KEYWORDS.length; i++) {
            if (lower.equals(KEYWORDS[i])) {
                keywordIndex = i;
                break;
            }
        }
        if (lower.equals("messagebox")) {
            enableIgnoreNewlines();
        } else if (keywordIndex >= 0) {
            ignoreNewline = false;
        }
        if (keywordIndex >= 0) {
            return Token.keywordToken(keywordIndex, loc);
        }
        if (extensions != null) {
            int keyword = extensions.searchKeyword(lower);
            if (keyword != 0) {
                return Token.keywordToken(keyword, loc);
            }
        }
        return Token.named(tokenName, loc);
    }

    private static boolean startsComparisonOperator(char c) {
        return c == '=' || c == '<' || c == '>' || c == '!';
    }

    private static boolean validComparisonOperatorCharacter(char c) {
        return startsComparisonOperator(c) || c == ' ' || c == '\t';
    }

    // OpenMW components/compiler/scanner.cpp:425-566 @ f4bec41
    private Token scanSpecialToken(char c) {
        boolean expectNameSaved = expectName;
        expectName = false;
        int special = -1;
        String raw = String.valueOf(c);
        if (c == '\n') {
            special = S_NEWLINE;
        } else if (ignoreSpecial) {
            StringBuilder literal = new StringBuilder();
            literal.append(c);
            while (true) {
                int ci = getChar();
                if (ci < 0) {
                    break;
                }
                char cc = (char) ci;
                if (isAlpha(cc) || cc == '_' || cc == '"' || isDigit(cc)
                    || cc == ';' || cc == '\n') {
                    putbackChar(cc);
                    break;
                }
                literal.append(cc);
            }
            errorHandler.warning("Stray special character at start of line",
                locNow(literal.toString()));
            return Token.none();
        } else if (c == '(' || c == '[') {
            special = S_OPEN;
        } else if (c == ')' || c == ']') {
            special = S_CLOSE;
        } else if (c == '.') {
            int next = peekChar();
            if (next >= 0 && isDigit((char) next)) {
                return scanFloatToken("");
            }
            special = S_MEMBER;
        } else if (startsComparisonOperator(c)) {
            TokenLoc loc = locNow(raw);
            StringBuilder op = new StringBuilder();
            op.append(c);
            while (true) {
                int ci = getChar();
                if (ci < 0) {
                    break;
                }
                char cc = (char) ci;
                if (validComparisonOperatorCharacter(cc)) {
                    op.append(cc);
                } else {
                    putbackChar(cc);
                    break;
                }
            }
            raw = op.toString();
            int end = op.length();
            while (end > 0 && (op.charAt(end - 1) == '\t' || op.charAt(end - 1) == ' ')) {
                --end;
            }
            char op0 = op.charAt(0);
            char op1 = op.length() > 1 ? op.charAt(1) : '\0';
            switch (op0) {
                case '=':
                    special = S_CMPEQ;
                    if (end != 2 || op1 != '=') {
                        errorHandler.warning("invalid operator "
                            + op.substring(0, end) + ", treating it as ==", loc);
                    }
                    break;
                case '<':
                    special = S_CMPLT;
                    if (op1 == '=') {
                        special = S_CMPLE;
                        if (end != 2) {
                            errorHandler.warning("invalid operator "
                                + op.substring(0, end) + ", treating it as <=", loc);
                        }
                    } else if (end != 1) {
                        errorHandler.warning("invalid operator "
                            + op.substring(0, end) + ", treating it as <", loc);
                    }
                    break;
                case '>':
                    special = S_CMPGT;
                    if (op1 == '=') {
                        special = S_CMPGE;
                        if (end != 2) {
                            errorHandler.warning("invalid operator "
                                + op.substring(0, end) + ", treating it as >=", loc);
                        }
                    } else if (end != 1) {
                        errorHandler.warning("invalid operator "
                            + op.substring(0, end) + ", treating it as >", loc);
                    }
                    break;
                case '!':
                    special = S_CMPNE;
                    if (end != 2 || op1 != '=') {
                        errorHandler.warning("invalid operator "
                            + op.substring(0, end) + ", treating it as !=", loc);
                    }
                    break;
                default:
                    errorHandler.error("Syntax error", loc);
                    break;
            }
        } else if (isMinusSign(c)) {
            int next = getChar();
            if (next == '>') {
                special = S_REF;
                raw = "-" + ">";
            } else {
                if (next >= 0) {
                    putbackChar((char) next);
                }
                special = S_MINUS;
            }
        } else if (c == '+') {
            special = S_PLUS;
        } else if (c == '*') {
            special = S_MULT;
        } else if (c == '/') {
            special = S_DIV;
        } else {
            errorHandler.error("Syntax error", locNow(raw));
        }

        if (special == S_NEWLINE) {
            raw = "<newline>";
        } else if (expectNameSaved && (special == S_MEMBER || special == S_MINUS)) {
            boolean tolerant = tolerantNames;
            tolerantNames = true;
            Token named = scanNameToken(c, "");
            tolerantNames = tolerant;
            return named;
        }
        return Token.specialToken(special, locNow(raw));
    }

    // OpenMW components/compiler/scanner.cpp:610-643 @ f4bec41
    public void putbackToken(Token token) {
        tokenStack.push(token);
    }

    public void putbackSpecial(int code, TokenLoc loc) {
        putbackToken(Token.specialToken(code, loc));
    }

    public void putbackInt(int value, TokenLoc loc) {
        putbackToken(Token.integer(value, loc));
    }

    public void putbackFloat(float value, TokenLoc loc) {
        putbackToken(Token.floating(value, loc));
    }

    public void putbackName(String name, TokenLoc loc) {
        putbackToken(Token.named(name, loc));
    }

    public void putbackKeyword(int keyword, TokenLoc loc) {
        putbackToken(Token.keywordToken(keyword, loc));
    }

    // OpenMW components/compiler/scanner.cpp:645-652 @ f4bec41
    public void listKeywords(java.util.List<String> keywords) {
        for (String keyword : KEYWORDS) {
            keywords.add(keyword);
        }
        if (extensions != null) {
            extensions.listKeywords(keywords);
        }
    }

    // OpenMW components/compiler/scanner.cpp:654-672 @ f4bec41
    public void enableIgnoreNewlines() {
        ignoreNewline = true;
    }

    public void enableStrictKeywords() {
        strictKeywords = true;
    }

    public void enableTolerantNames() {
        tolerantNames = true;
    }

    public void enableExpectName() {
        expectName = true;
    }
}
