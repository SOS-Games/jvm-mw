package io.github.jvmmw.misc.strings;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * String helper cases, hand-computed from OpenMW
 * {@code components/misc/strings/algorithm.hpp:173-185} (split) and
 * {@code components/misc/strings/conversion.hpp:62-85} (from_chars
 * toNumeric) @ f4bec41.
 */
class StringUtilsTest {
    @Test
    void splitKeepsEmptyFields() {
        // algorithm.hpp:176-184: every delim ends a field; trailing
        // delim still appends the final empty substr.
        assertEquals(List.of("a", "", "b", ""), StringUtils.split("a,,b,", ","));
        assertEquals(List.of(""), StringUtils.split("", ","));
        assertEquals(List.of("abc"), StringUtils.split("abc", ","));
    }

    @Test
    void toNumericIntUsesPrefixParse() {
        // conversion.hpp:66-73 from_chars: digits prefix, ptr ignored.
        assertEquals(Integer.valueOf(-12), StringUtils.toNumericInt("-12x"));
        assertEquals(Integer.valueOf(12), StringUtils.toNumericInt("12abc"));
        assertEquals(-12, StringUtils.toNumericInt("-12x", 7));
    }

    @Test
    void toNumericIntRejectsNonDigitStartsAndOverflow() {
        // from_chars int grammar: optional '-' + digits only; no '+',
        // no leading space; overflow sets ec, result discarded.
        assertNull(StringUtils.toNumericInt("+12"));
        assertNull(StringUtils.toNumericInt(" 12"));
        assertNull(StringUtils.toNumericInt(""));
        assertNull(StringUtils.toNumericInt("9999999999999999"));
        assertEquals(7, StringUtils.toNumericInt("+12", 7));
    }

    @Test
    void toNumericFloatUsesDecimalPrefixParse() {
        // Incomplete exponent excluded from the match: "1e" -> 1.
        assertEquals(Float.valueOf(1.0f), StringUtils.toNumericFloat("1e"));
        assertEquals(Float.valueOf(0.5f), StringUtils.toNumericFloat(".5"));
        assertEquals(Float.valueOf(5.0f), StringUtils.toNumericFloat("5."));
        // Trailing junk after the matched prefix "1.5" is ignored.
        assertEquals(Float.valueOf(1.5f), StringUtils.toNumericFloat("1.5f"));
    }

    @Test
    void toNumericFloatRejectsLeadingSpaceAndHex() {
        // No leading-space skip in from_chars; hex spellings are the
        // binding exclusion pending parent verification.
        assertNull(StringUtils.toNumericFloat(" 1.5"));
        assertNull(StringUtils.toNumericFloat(""));
        assertNull(StringUtils.toNumericFloat("0x10"));
        assertEquals(2.5f, StringUtils.toNumericFloat(" 1.5", 2.5f), 0.0f);
    }
}
