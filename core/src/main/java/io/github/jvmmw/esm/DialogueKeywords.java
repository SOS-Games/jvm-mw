package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Keyword trie that finds topic keywords inside dialogue and journal
 * text. Literal port of MWDialogue::KeywordSearch from OpenMW
 * keywordsearch.cpp:1-191 @ f4bec41 (interface in keywordsearch.hpp).
 *
 * <p>OpenMW reports matches as byte iterators into the source string;
 * this port reports Java char indices. The two agree on ASCII text.
 * The trie folds keys with the same ASCII-only lowering as
 * Misc::StringUtils::toLower (components/misc/strings/lower.hpp:26-29
 * @ f4bec41), so non-ASCII letters never fold here either.
 *
 * <p>The translation storage behind parseHyperText
 * (Translation::Storage::topicStandardForm) does not exist in Java
 * yet, so it arrives as an injected function.
 */
public final class DialogueKeywords {
    /** One keyword hit. keywordsearch.hpp:32-40 @ f4bec41. */
    public static final class Match {
        public final int beg;
        public final int end;
        public final String topicId;
        public final boolean explicit;
        private final String text;

        Match(String text, int beg, int end, String topicId, boolean explicit) {
            this.text = text;
            this.beg = beg;
            this.end = end;
            this.topicId = topicId;
            this.explicit = explicit;
        }

        // OpenMW keywordsearch.cpp:185-190 @ f4bec41.
        public String getDisplayName() {
            if (explicit) {
                return removePseudoAsterisks(text.substring(beg + 1, end - 1));
            }
            return text.substring(beg, end);
        }
    }

    /** A match range inside substituted display text. */
    public record Token(String topicId, int begin, int end) {
    }

    /** Display text plus the keyword ranges inside it. */
    public record Substitution(String body, List<Token> tokens) {
    }

    private static final class Entry {
        String keyword = "";
        String topicId = "";
        final Map<Character, Entry> children = new HashMap<>();
    }

    private final Entry root = new Entry();

    // OpenMW keywordsearch.cpp:23-28 @ f4bec41.
    public void seed(String keyword, String value) {
        if (keyword.isEmpty()) {
            return;
        }
        buildTrie(keyword, value, 0, root);
    }

    // OpenMW keywordsearch.cpp:30-34 @ f4bec41 (root topicId is not
    // cleared there either; it is never read).
    public void clear() {
        root.children.clear();
        root.keyword = "";
    }

    // OpenMW keywordsearch.cpp:36-100 @ f4bec41. Matches are
    // appended to out; overlapping hits resolve to the longest.
    public void highlightKeywords(String text, int beg, int end, List<Match> out) {
        List<Match> matches = new ArrayList<>();
        for (int i = beg; i < end; i++) {
            if (i != beg) {
                char prev = text.charAt(i - 1);
                String wordSeparators = "\n\r \t'\"([";
                if (wordSeparators.indexOf(prev) < 0) {
                    continue;
                }
            }
            Entry current = root;
            for (int it = i; it < end; it++) {
                Entry found = current.children.get(BookTextParser.lowerAscii(text.charAt(it)));
                if (found == null) {
                    break;
                }
                current = found;
                if (!current.keyword.isEmpty()) {
                    String remainingText = text.substring(it + 1, end);
                    String remainingKeyword = current.keyword.substring(it + 1 - i);
                    if (ciStartsWith(remainingText, remainingKeyword)) {
                        matches.add(new Match(text, i, i + current.keyword.length(), current.topicId, false));
                    }
                }
            }
        }
        // Resolve overlapping keywords. The scan for the longest
        // hit stops at the first non-overlapping pair, exactly as
        // in OpenMW (keywordsearch.cpp:71-89).
        while (!matches.isEmpty()) {
            int longestKeywordSize = 0;
            int longestKeyword = 0;
            for (int idx = 0; idx < matches.size(); idx++) {
                Match m = matches.get(idx);
                int size = m.end - m.beg;
                if (size > longestKeywordSize) {
                    longestKeywordSize = size;
                    longestKeyword = idx;
                }
                if (idx + 1 >= matches.size()) {
                    break;
                }
                if (m.end <= matches.get(idx + 1).beg) {
                    break;
                }
            }
            Match keyword = matches.remove(longestKeyword);
            out.add(keyword);
            matches.removeIf(match -> match.beg < keyword.end && match.end > keyword.beg);
        }
        out.sort(Comparator.comparingInt(m -> m.beg));
    }

    // OpenMW keywordsearch.cpp:102-138 @ f4bec41.
    private void buildTrie(String keyword, String topicId, int depth, Entry entry) {
        char ch = BookTextParser.lowerAscii(keyword.charAt(depth));
        Entry found = entry.children.get(ch);
        if (found == null) {
            Entry child = new Entry();
            child.topicId = topicId;
            child.keyword = keyword;
            entry.children.put(ch, child);
        } else {
            if (!found.keyword.isEmpty()) {
                String existingKeyword = found.keyword;
                if (ciEqual(keyword, existingKeyword)) {
                    return;
                }
                if (depth >= existingKeyword.length()) {
                    throw new IllegalStateException("unexpected trie depth");
                }
                // Turn this Entry into a branch and append a leaf
                // to hold its current ID.
                if (depth + 1 < existingKeyword.length()) {
                    buildTrie(existingKeyword, found.topicId, depth + 1, found);
                    found.keyword = "";
                }
            }
            if (depth + 1 == keyword.length()) {
                found.topicId = topicId;
                found.keyword = keyword;
            } else {
                buildTrie(keyword, topicId, depth + 1, found);
            }
        }
    }

    /**
     * Finds implicit keywords and explicit {@code @topic#} links.
     * topicStandardForm stands in for
     * Translation::Storage::topicStandardForm (keywordsearch.cpp:168).
     */
    public List<Match> parseHyperText(String text, Function<String, String> topicStandardForm) {
        // OpenMW keywordsearch.cpp:140-183 @ f4bec41.
        List<Match> matches = new ArrayList<>();
        int posEnd = -1;
        int iterationPos = 0;
        for (;;) {
            int posBegin = text.indexOf('@', iterationPos);
            if (posBegin >= 0) {
                posEnd = text.indexOf('#', posBegin);
            }
            if (posBegin >= 0 && posEnd >= 0) {
                if (posBegin != iterationPos) {
                    highlightKeywords(text, iterationPos, posBegin, matches);
                }
                // Covers the entire link including the tags. The
                // pseudo-asterisk padding is restored before the
                // standard form is taken, as in OpenMW.
                String id = text.substring(posBegin + 1, posEnd);
                String stripped = removePseudoAsterisks(id);
                String topicId = stripped + "*".repeat(id.length() - stripped.length());
                topicId = BookTextParser.lowerAscii(topicStandardForm.apply(topicId));
                matches.add(new Match(text, posBegin, posEnd + 1, topicId, true));
                iterationPos = posEnd + 1;
            } else {
                if (iterationPos < text.length()) {
                    highlightKeywords(text, iterationPos, text.length(), matches);
                }
                break;
            }
        }
        return matches;
    }

    /** parseHyperText with the identity standard form. */
    public List<Match> parseHyperText(String text) {
        return parseHyperText(text, s -> s);
    }

    /**
     * Builds the displayed text with every match replaced by its
     * display name, and the keyword ranges inside that text.
     * Literal port of the substitution loop in
     * journalviewmodel.cpp:108-125 @ f4bec41 (the display-name half
     * of dialogue.cpp:236-256). Callers drop tokens whose topicId
     * they cannot resolve, as BaseEntry::ensureLoaded does.
     */
    public static Substitution substitute(String text, List<Match> matches) {
        StringBuilder body = new StringBuilder();
        List<Token> tokens = new ArrayList<>();
        int pos = 0;
        for (Match match : matches) {
            String displayName = match.getDisplayName();
            body.append(text, pos, match.beg);
            body.append(displayName);
            pos = match.end;
            tokens.add(new Token(match.topicId, body.length() - displayName.length(), body.length()));
        }
        body.append(text, pos, text.length());
        return new Substitution(body.toString(), tokens);
    }

    // OpenMW keywordsearch.cpp:12-18 @ f4bec41. Note '\x7F' there
    // is the DEL character used as the pseudo-asterisk marker.
    static String removePseudoAsterisks(String phrase) {
        int lastNonAsteriskPos = -1;
        for (int i = phrase.length() - 1; i >= 0; i--) {
            if (phrase.charAt(i) != '\u007F') {
                lastNonAsteriskPos = i;
                break;
            }
        }
        if (lastNonAsteriskPos < 0) {
            return "";
        }
        return phrase.substring(0, lastNonAsteriskPos + 1);
    }

    // Misc::StringUtils::ciEqual / ciStartsWith
    // (components/misc/strings/algorithm.hpp) @ f4bec41, over the
    // ASCII lowering above.
    private static boolean ciEqual(String a, String b) {
        if (a.length() != b.length()) {
            return false;
        }
        for (int i = 0; i < a.length(); i++) {
            if (BookTextParser.lowerAscii(a.charAt(i)) != BookTextParser.lowerAscii(b.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean ciStartsWith(String text, String prefix) {
        if (prefix.length() > text.length()) {
            return false;
        }
        for (int i = 0; i < prefix.length(); i++) {
            if (BookTextParser.lowerAscii(text.charAt(i)) != BookTextParser.lowerAscii(prefix.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
