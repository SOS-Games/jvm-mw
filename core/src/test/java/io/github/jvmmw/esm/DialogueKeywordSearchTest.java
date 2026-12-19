package io.github.jvmmw.esm;

import io.github.jvmmw.esm.DialogueKeywords.Match;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Remaining OpenMW KeywordSearchTest cases
 * (apps/openmw_tests/mwdialogue/testkeywordsearch.cpp @ f4bec41)
 * not already covered by DialogueKeywordsTest. OpenMW reports
 * byte offsets; Java reports char offsets. On ASCII text the two
 * agree and beg/end are asserted exactly; on non-ASCII text the
 * display names are asserted instead, as upstream asserts
 * string(beg, end).
 */
class DialogueKeywordSearchTest {
    private static List<Match> highlight(DialogueKeywords keywords, String text) {
        List<Match> matches = new ArrayList<>();
        keywords.highlightKeywords(text, 0, text.length(), matches);
        return matches;
    }

    private static List<String> displays(List<Match> matches) {
        List<String> displays = new ArrayList<>();
        for (Match match : matches) {
            displays.add(match.getDisplayName());
        }
        return displays;
    }

    // keyword_test_conflict_resolution: "foo bar lock switch"
    // hand-counted: "foo bar" [0,7), "lock switch" [8,19).
    @Test
    void conflictResolutionChain() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("foo bar", "");
        keywords.seed("bar lock", "");
        keywords.seed("lock switch", "");
        List<Match> matches = highlight(keywords, "foo bar lock switch");
        assertEquals(2, matches.size());
        assertEquals("foo bar", matches.get(0).getDisplayName());
        assertEquals(0, matches.get(0).beg);
        assertEquals(7, matches.get(0).end);
        assertEquals("lock switch", matches.get(1).getDisplayName());
        assertEquals(8, matches.get(1).beg);
        assertEquals(19, matches.get(1).end);
    }

    // keyword_test_conflict_resolution2: "the dwemer language";
    // "dwemer language" [4,19) beats "the dwemer" [0,10).
    @Test
    void conflictResolutionLongestWins() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("the dwemer", "");
        keywords.seed("dwemer language", "");
        List<Match> matches = highlight(keywords, "the dwemer language");
        assertEquals(1, matches.size());
        assertEquals("dwemer language", matches.get(0).getDisplayName());
        assertEquals(4, matches.get(0).beg);
        assertEquals(19, matches.get(0).end);
    }

    // keyword_test_conflict_resolution3: "foo bar lock so";
    // middle "bar lock" [4,12) is longest, not first+last.
    @Test
    void conflictResolutionMiddleLongestWins() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("foo bar", "");
        keywords.seed("bar lock", "");
        keywords.seed("lock so", "");
        List<Match> matches = highlight(keywords, "foo bar lock so");
        assertEquals(1, matches.size());
        assertEquals("bar lock", matches.get(0).getDisplayName());
        assertEquals(4, matches.get(0).beg);
        assertEquals(12, matches.get(0).end);
    }

    // keyword_test_substrings_without_word_separators.
    @Test
    void substringsWithoutSeparatorsDoNotMatch() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("orc", "");
        keywords.seed("ring", "");
        assertTrue(highlight(keywords, "Bring the Force, Lucan!").isEmpty());
    }

    // keyword_test_initial_substrings_match: "Bring the Orcs ..."
    // hand-counted: "Bring" [0,5), space 5, "the" [6,9), space 9,
    // "Orcs" [10,14); the "orc" hit is [10,13).
    @Test
    void initialSubstringsMatch() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("orc", "");
        List<Match> matches = highlight(keywords, "Bring the Orcs some gold-rings.");
        assertEquals(1, matches.size());
        assertEquals("Orc", matches.get(0).getDisplayName());
        assertEquals(10, matches.get(0).beg);
        assertEquals(13, matches.get(0).end);
    }

    // keyword_test_single_char_strings: "a ab" -> "a" [0,1),
    // "ab" [2,4).
    @Test
    void singleCharStrings() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("AB", "");
        keywords.seed("a", "");
        List<Match> matches = highlight(keywords, "a ab");
        assertEquals(List.of("a", "ab"), displays(matches));
        assertEquals(0, matches.get(0).beg);
        assertEquals(1, matches.get(0).end);
        assertEquals(2, matches.get(1).beg);
        assertEquals(4, matches.get(1).end);
    }

    // keyword_test_french_substrings: "ages"/"orc" sit mid-word.
    @Test
    void frenchSubstringsDoNotMatch() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("ages", "");
        keywords.seed("orc", "");
        assertTrue(highlight(keywords, "traçages et forces").isEmpty());
    }

    // keyword_test_utf8_word_begin (display names, char offsets
    // differ from upstream byte offsets on non-ASCII text).
    @Test
    void utf8WordBegin() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("états", "");
        keywords.seed("ïrradiés", "");
        keywords.seed("ça nous déçois", "");
        keywords.seed("nous", "");
        String text = "les nations unis ont réunis le monde entier, états units inclus pour parler du problème "
            + "des gens ïrradiés et ça nous déçois";
        assertEquals(List.of("états", "ïrradiés", "ça nous déçois"), displays(highlight(keywords, text)));
    }

    // keyword_test_polish_word_separators: '(' and '[' separate.
    @Test
    void polishWordSeparators() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("Jim Stacey", "");
        keywords.seed("gildia wojowników", "");
        String text = "Dżentelmen (Jim Stacey) kazał mi zabić człowieka imieniem Sjoring Kamienne Serce, "
            + "mistrza gildii wojowników [gildia wojowników] w mieście Vivek.";
        assertEquals(List.of("Jim Stacey", "gildia wojowników"), displays(highlight(keywords, text)));
    }

    // keyword_test_russian_ascii_before.
    @Test
    void russianAsciiBefore() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("Доложить Каю Косадесу", "");
        String text = "Что? Да. Я Кай Косадес. То есть как это, вам велели 'Доложить Каю Косадесу'? "
            + "О чем вы говорите?";
        assertEquals(List.of("Доложить Каю Косадесу"), displays(highlight(keywords, text)));
    }

    // parse_hypertext_broken_tags: "@" with no "#" leaves the
    // implicit keyword search over the whole text. Hand-counted:
    // "This" [0,4), "is" [5,7), "@broken" [8,15), "text" [16,20).
    @Test
    void brokenTagsFallBackToImplicit() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("text", "text_id");
        List<Match> matches = keywords.parseHyperText("This is @broken text.");
        assertEquals(1, matches.size());
        assertFalse(matches.get(0).explicit);
        assertEquals("text_id", matches.get(0).topicId);
        assertEquals("text", matches.get(0).getDisplayName());
        assertEquals(16, matches.get(0).beg);
        assertEquals(20, matches.get(0).end);
    }

    // parse_hypertext_keywords_ignored_inside_explicit.
    @Test
    void keywordsIgnoredInsideExplicit() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("test", "test_id");
        List<Match> matches = keywords.parseHyperText("This is a @test#.");
        assertEquals(1, matches.size());
        assertTrue(matches.get(0).explicit);
        assertEquals("test", matches.get(0).topicId);
    }

    // parse_hypertext_explicit_pseudo_asterisks_only: stripped
    // display is empty; padded "****" hits the standard form.
    @Test
    void pseudoAsterisksOnly() {
        DialogueKeywords keywords = new DialogueKeywords();
        List<Match> matches = keywords.parseHyperText("@\u007F\u007F\u007F\u007F#.",
            s -> "****".equals(s) ? "tier two swear word" : s);
        assertEquals(1, matches.size());
        assertTrue(matches.get(0).explicit);
        assertEquals("", matches.get(0).getDisplayName());
        assertEquals("tier two swear word", matches.get(0).topicId);
    }

    // parse_hypertext_preserve_untranslated_links. ASCII lowering
    // leaves Cyrillic untouched, as upstream lowerCase does.
    @Test
    void preserveUntranslatedLinks() {
        DialogueKeywords keywords = new DialogueKeywords();
        List<Match> matches = keywords.parseHyperText("@Двемеры# и @данмеры#.",
            s -> "Двемеры".equals(s) ? "Двемер" : s);
        assertEquals(2, matches.size());
        assertEquals("Двемеры", matches.get(0).getDisplayName());
        assertEquals("Двемер", matches.get(0).topicId);
        assertEquals("данмеры", matches.get(1).getDisplayName());
        assertEquals("данмеры", matches.get(1).topicId);
    }

    // parse_hypertext_mark_file_overrides_keyword (Bloodmoon).
    @Test
    void markFileOverridesKeyword() {
        DialogueKeywords keywords = new DialogueKeywords();
        keywords.seed("assassinated", "убит");
        keywords.seed("proof", "доказательство");
        String text = "Конечно же, у меня нет @доказательств#, что он был убит or assassinated";
        List<Match> matches = keywords.parseHyperText(text,
            s -> "доказательств".equals(s) ? "доказательство" : s);
        assertEquals(2, matches.size());
        assertTrue(matches.get(0).explicit);
        assertEquals("доказательств", matches.get(0).getDisplayName());
        assertEquals("доказательство", matches.get(0).topicId);
        assertFalse(matches.get(1).explicit);
        assertEquals("assassinated", matches.get(1).getDisplayName());
        assertEquals("убит", matches.get(1).topicId);
    }
}
