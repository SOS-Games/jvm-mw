package io.github.jvmmw.esm;

import io.github.jvmmw.esm.DialogueKeywords.Match;
import io.github.jvmmw.esm.DialogueKeywords.Substitution;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** KeywordSearch seeding, matching, overlap and substitution. */
class DialogueKeywordsTest {
    // keywordsearch.cpp:36-64 @ f4bec41: "A greeting, ashlander!"
    // indices: greeting at 2..10, ashlander at 12..21 (offsets
    // hand-counted: "A " =2, "greeting" =8 -> 10, ", "=2 -> 12,
    // "ashlander" =9 -> 21).
    @Test
    void seedAndParseOffsets() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("greeting", "greeting");
        keywords.seed("ashlander", "ashlander");
        List<Match> matches = keywords.parseHyperText("A greeting, ashlander!");
        assertEquals(2, matches.size());
        assertEquals(2, matches.get(0).beg);
        assertEquals(10, matches.get(0).end);
        assertEquals("greeting", matches.get(0).topicId);
        assertFalse(matches.get(0).explicit);
        assertEquals("greeting", matches.get(0).getDisplayName());
        assertEquals(12, matches.get(1).beg);
        assertEquals(21, matches.get(1).end);
        assertEquals("ashlander", matches.get(1).topicId);
    }

    // keywordsearch.cpp:41-48 @ f4bec41: a hit must start at the
    // range start or after a separator "\n\r \t'\"([". In
    // "bash ash" the 'a' at 1 follows 'b' (not a separator) and
    // is skipped; the hit at 5 follows the space.
    @Test
    void wordSeparatorBoundary() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("ash", "ash");
        List<Match> matches = keywords.parseHyperText("bash ash");
        assertEquals(1, matches.size());
        assertEquals(5, matches.get(0).beg);
        assertEquals(8, matches.get(0).end);
    }

    // keywordsearch.cpp:53-63 @ f4bec41: trie keys and the tail
    // check are case-insensitive (ASCII lowering), while the
    // reported topic id is the seeded value.
    @Test
    void caseInsensitiveMatching() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("Dwemer", "dwemer");
        List<Match> matches = keywords.parseHyperText("a DWEMER ruin");
        assertEquals(1, matches.size());
        assertEquals(2, matches.get(0).beg);
        assertEquals(8, matches.get(0).end);
        assertEquals("dwemer", matches.get(0).topicId);
        assertEquals("DWEMER", matches.get(0).getDisplayName());
    }

    // keywordsearch.cpp:67-97 @ f4bec41: overlapping hits resolve
    // to the longest: "ash" [0,3) loses to "ashlander" [0,9).
    @Test
    void longestOverlapWins() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("ash", "ash");
        keywords.seed("ashlander", "ashlander");
        List<Match> matches = keywords.parseHyperText("ashlander");
        assertEquals(1, matches.size());
        assertEquals(0, matches.get(0).beg);
        assertEquals(9, matches.get(0).end);
        assertEquals("ashlander", matches.get(0).topicId);
    }

    // keywordsearch.cpp:140-190 @ f4bec41: "@topic#" is an
    // explicit match spanning the tags; display name drops them.
    // "ask @Ashlander# about x": '@' at 4, '#' at 14, end 15.
    @Test
    void explicitLinkMatch() {
        DialogueKeywords keywords = new DialogueKeywords();
        List<Match> matches = keywords.parseHyperText("ask @Ashlander# about x");
        assertEquals(1, matches.size());
        Match match = matches.get(0);
        assertEquals(4, match.beg);
        assertEquals(15, match.end);
        assertTrue(match.explicit);
        assertEquals("ashlander", match.topicId);
        assertEquals("Ashlander", match.getDisplayName());
    }

    // keywordsearch.cpp:12-18, :166-168 @ f4bec41: trailing DEL
    // pseudo-asterisks are stripped for the display name but
    // restored as '*' padding before the standard form: id
    // "Dwemer<DEL><DEL>" -> stripped "Dwemer", padded
    // "Dwemer**", identity standard form, lowered "dwemer**".
    @Test
    void pseudoAsterisksPaddedBeforeStandardForm() {
        DialogueKeywords keywords = new DialogueKeywords();
        List<Match> matches = keywords.parseHyperText("@Dwemer\u007F\u007F#");
        assertEquals(1, matches.size());
        assertEquals("dwemer**", matches.get(0).topicId);
        assertEquals("Dwemer", matches.get(0).getDisplayName());
    }

    // The injected standard form replaces
    // Translation::Storage::topicStandardForm (keywordsearch.cpp:168).
    @Test
    void standardFormApplied() {
        DialogueKeywords keywords = new DialogueKeywords();
        List<Match> matches = keywords.parseHyperText("@Dwemer**#", s -> "dwemer");
        assertEquals("dwemer", matches.get(0).topicId);
    }

    // journalviewmodel.cpp:108-125 @ f4bec41 via substitute():
    // "@A# and greeting" with greeting seeded. Explicit match
    // [0,3) displays "A"; implicit [8,16). Body "A and greeting"
    // (14 chars); tokens (0,1) and (6,14): "A"+" and " = 6 chars
    // precede the greeting token.
    @Test
    void substitutionRecomputesOffsets() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("greeting", "greeting");
        String text = "@A# and greeting";
        List<Match> matches = keywords.parseHyperText(text);
        Substitution substitution = DialogueKeywords.substitute(text, matches);
        assertEquals("A and greeting", substitution.body());
        assertEquals(2, substitution.tokens().size());
        assertEquals("a", substitution.tokens().get(0).topicId());
        assertEquals(0, substitution.tokens().get(0).begin());
        assertEquals(1, substitution.tokens().get(0).end());
        assertEquals("greeting", substitution.tokens().get(1).topicId());
        assertEquals(6, substitution.tokens().get(1).begin());
        assertEquals(14, substitution.tokens().get(1).end());
    }

    // No hits: empty matches and the body passes through
    // unchanged (journalviewmodel.cpp:125 appends the tail).
    @Test
    void noMatchPassthrough() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("greeting", "greeting");
        List<Match> matches = keywords.parseHyperText("nothing here");
        assertTrue(matches.isEmpty());
        Substitution substitution = DialogueKeywords.substitute("nothing here", matches);
        assertEquals("nothing here", substitution.body());
        assertTrue(substitution.tokens().isEmpty());

        keywords.clear();
        assertTrue(keywords.parseHyperText("greeting").isEmpty());
        List<Match> explicitOnly = keywords.parseHyperText("@greeting#");
        assertEquals(1, explicitOnly.size());
        assertTrue(explicitOnly.get(0).explicit);
    }
}
