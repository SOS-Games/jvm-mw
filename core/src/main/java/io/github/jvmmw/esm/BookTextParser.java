package io.github.jvmmw.esm;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tag-event parser for book and scroll markup. Literal port of
 * BookTextParser from OpenMW formatting.cpp:26-226 @ f4bec41
 * (event enum from formatting.hpp:41-51).
 *
 * <p>OpenMW runs the text through Interpreter::fixDefinesBook with an
 * empty interpreter context before parsing (formatting.cpp:33-35).
 * Java has no script-define expansion for book text yet, so the fixer
 * arrives as an injected {@link DefinesFixer}; the two-argument
 * constructor uses the identity fixer.
 *
 * <p>OpenMW indexes bytes; this port indexes Java chars. Tag names and
 * the {@code [pagebreak]} marker are ASCII, where the two agree.
 */
public final class BookTextParser {
    /** formatting.hpp:41-51 @ f4bec41. */
    public enum Event {
        NONE(-2),
        EOF(-1),
        BR_TAG(0),
        P_TAG(1),
        IMG_TAG(2),
        DIV_TAG(3),
        FONT_TAG(4),
        PAGE_BREAK(5);

        public final int value;

        Event(int value) {
            this.value = value;
        }
    }

    /** Stand-in for Interpreter::fixDefinesBook (formatting.cpp:35). */
    public interface DefinesFixer {
        String fixDefinesBook(String text);
    }

    private int index;
    private final String text;
    private String readyText = "";
    private boolean ignoreNewlineTags = true;
    private boolean ignoreLineEndings = true;
    private final Map<String, String> attributes = new LinkedHashMap<>();
    private String tag = "";
    private boolean closingTag;
    private final Map<String, Event> tagTypes = new HashMap<>();
    private final StringBuilder buffer = new StringBuilder();
    private final int plainTextEnd;

    // OpenMW formatting.cpp:26-64 @ f4bec41.
    public BookTextParser(String text, boolean shrinkTextAtLastTag) {
        this(text, shrinkTextAtLastTag, t -> t);
    }

    // OpenMW formatting.cpp:26-64 @ f4bec41. The fixer stands in for
    // Interpreter::fixDefinesBook applied with an empty context.
    public BookTextParser(String text, boolean shrinkTextAtLastTag, DefinesFixer fixer) {
        String fixed = fixer.fixDefinesBook(text);
        this.text = fixed.replace("\r", "");
        if (shrinkTextAtLastTag) {
            // Vanilla does not show text after the last EOL tag. When
            // neither tag exists both rfinds fail equally and
            // plainTextEnd stays 0, so no plain text is buffered at
            // all; that OpenMW outcome is preserved literally.
            String lowerText = lowerAscii(this.text);
            int brIndex = lowerText.lastIndexOf("<br>");
            int pIndex = lowerText.lastIndexOf("<p>");
            int end = 0;
            if (brIndex != pIndex) {
                if (brIndex >= 0 && pIndex >= 0) {
                    end = Math.max(brIndex, pIndex);
                } else if (brIndex >= 0) {
                    end = brIndex;
                } else {
                    end = pIndex;
                }
            }
            plainTextEnd = end;
        } else {
            plainTextEnd = this.text.length();
        }
        registerTag("br", Event.BR_TAG);
        registerTag("p", Event.P_TAG);
        registerTag("img", Event.IMG_TAG);
        registerTag("div", Event.DIV_TAG);
        registerTag("font", Event.FONT_TAG);
    }

    // OpenMW formatting.cpp:66-69 @ f4bec41.
    private void registerTag(String tag, Event type) {
        tagTypes.put(tag, type);
    }

    // OpenMW formatting.cpp:71-74 @ f4bec41.
    public String getReadyText() {
        return readyText;
    }

    // OpenMW formatting.cpp:76-148 @ f4bec41.
    public Event next() {
        while (index < text.length()) {
            char ch = text.charAt(index);
            if (ch == '[') {
                String pageBreakTag = "[pagebreak]\n";
                if (text.startsWith(pageBreakTag, index)) {
                    index += pageBreakTag.length();
                    flushBuffer();
                    ignoreNewlineTags = false;
                    return Event.PAGE_BREAK;
                }
            }
            if (ch == '<') {
                int tagStart = index + 1;
                int tagEnd = text.indexOf('>', tagStart);
                if (tagEnd < 0) {
                    throw new IllegalStateException("BookTextParser Error: Tag is not terminated");
                }
                parseTag(text.substring(tagStart, tagEnd));
                index = tagEnd;
                Event type = tagTypes.get(tag);
                if (type != null) {
                    if (type == Event.BR_TAG || type == Event.P_TAG) {
                        if (!ignoreNewlineTags) {
                            if (type == Event.BR_TAG) {
                                buffer.append('\n');
                            } else {
                                buffer.append("\n\n");
                            }
                        }
                        ignoreLineEndings = true;
                        if (type == Event.P_TAG && !attributes.isEmpty()) {
                            flushBuffer();
                        }
                    } else {
                        flushBuffer();
                    }
                    if (type == Event.IMG_TAG) {
                        ignoreNewlineTags = false;
                    }
                    index++;
                    return type;
                }
                // Unknown tag: OpenMW falls through and resumes
                // scanning right after the '>' as plain text.
            } else {
                if (!ignoreLineEndings || ch != '\n') {
                    if (index < plainTextEnd) {
                        buffer.append(ch);
                    }
                    ignoreLineEndings = false;
                    ignoreNewlineTags = false;
                }
            }
            index++;
        }
        flushBuffer();
        return Event.EOF;
    }

    // OpenMW formatting.cpp:150-154 @ f4bec41.
    private void flushBuffer() {
        readyText = buffer.toString();
        buffer.setLength(0);
    }

    // OpenMW formatting.cpp:156-159 @ f4bec41.
    public Map<String, String> getAttributes() {
        return Collections.unmodifiableMap(attributes);
    }

    // OpenMW formatting.cpp:161-164 @ f4bec41.
    public boolean isClosingTag() {
        return closingTag;
    }

    // OpenMW formatting.cpp:166-226 @ f4bec41.
    private void parseTag(String tag) {
        int tagNameEndPos = tag.indexOf(' ');
        attributes.clear();
        this.tag = tagNameEndPos < 0 ? tag : tag.substring(0, tagNameEndPos);
        this.tag = lowerAscii(this.tag);
        if (this.tag.isEmpty()) {
            // OpenMW returns here with closingTag left at its
            // previous value; preserved literally.
            return;
        }
        closingTag = this.tag.charAt(0) == '/';
        if (closingTag) {
            this.tag = this.tag.substring(1);
            return;
        }
        if (tagNameEndPos < 0) {
            return;
        }
        String rest = tag.substring(tagNameEndPos + 1);
        while (!rest.isEmpty()) {
            int sepPos = rest.indexOf('=');
            if (sepPos < 0) {
                return;
            }
            String key = lowerAscii(rest.substring(0, sepPos));
            rest = rest.substring(sepPos + 1);
            if (rest.isEmpty()) {
                return;
            }
            String value;
            if (rest.charAt(0) == '"' || rest.charAt(0) == '\'') {
                int quoteEndPos = rest.indexOf(rest.charAt(0), 1);
                if (quoteEndPos < 0) {
                    throw new IllegalStateException("BookTextParser Error: Missing end quote in tag");
                }
                value = rest.substring(1, quoteEndPos);
                // C++ erase(0, quoteEndPos + 2) clamps at the end
                // when the closing quote is the last character.
                rest = quoteEndPos + 2 <= rest.length() ? rest.substring(quoteEndPos + 2) : "";
            } else {
                int valEndPos = rest.indexOf(' ');
                if (valEndPos < 0) {
                    value = rest;
                    rest = "";
                } else {
                    value = rest.substring(0, valEndPos);
                    rest = rest.substring(valEndPos + 1);
                }
            }
            attributes.put(key, value);
        }
    }

    /**
     * ASCII-only lowercasing, matching Misc::StringUtils::lowerCase
     * (components/misc/strings/lower.hpp:26-52 @ f4bec41): 'A'-'Z'
     * fold, every other char is unchanged.
     */
    static String lowerAscii(String s) {
        StringBuilder out = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                if (out == null) {
                    out = new StringBuilder(s.length());
                    out.append(s, 0, i);
                }
                out.append((char) (c + ('a' - 'A')));
            } else if (out != null) {
                out.append(c);
            }
        }
        return out == null ? s : out.toString();
    }

    static char lowerAscii(char c) {
        return c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c;
    }
}
