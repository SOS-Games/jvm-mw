package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * getLegacyEnc cases adapted from OpenMW
 * apps/components_tests/toutf8/toutf8.cpp:92-140 @ f4bec41 to
 * byte[] inputs, plus hand conversions with arithmetic from the
 * TextEncoding tables. The file-driven TEST_P cases (:133-144)
 * are not ported here (data files deferred to the parent), and
 * the StatelessUtf8Encoder buffer-policy tests (:146-165) are
 * not ported: they assert caller-buffer size and NUL growth,
 * which are unobservable with Java byte[] returns.
 */
class Utf8EncoderTest {
    private static byte[] bytes(int... values) {
        byte[] result = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = (byte) values[i];
        }
        return result;
    }

    // OpenMW toutf8.cpp tests :92-96 @ f4bec41: empty as-is.
    @Test
    void legacyEmptyAsIs() {
        assertArrayEquals(new byte[0],
                new Utf8Encoder(TextEncoding.CP437).getLegacyEnc(new byte[0]));
        assertArrayEquals(new byte[0],
                new StatelessUtf8Encoder(TextEncoding.CP437).getLegacyEnc(new byte[0]));
    }

    // OpenMW toutf8.cpp tests :98-107 @ f4bec41: bytes 1..127
    // pass through unchanged (no NUL in the range).
    @Test
    void legacyAsciiOnlyAsIs() {
        byte[] input = new byte[127];
        for (int c = 1; c <= 127; c++) {
            input[c - 1] = (byte) c;
        }
        assertArrayEquals(input, new Utf8Encoder(TextEncoding.CP437).getLegacyEnc(input));
    }

    // OpenMW toutf8.cpp tests :109-115 @ f4bec41: conversion
    // stops at the first NUL (toutf8.cpp:168 @ f4bec41).
    @Test
    void legacyLooksUpUntilZero() {
        assertArrayEquals(bytes('a'),
                new Utf8Encoder(TextEncoding.CP437).getLegacyEnc(bytes('a', 0, 'b')));
    }

    // OpenMW toutf8.cpp tests :117-123 @ f4bec41: offset+length
    // view of the first 2 bytes of "abc".
    @Test
    void legacyOffsetLength() {
        assertArrayEquals(bytes('a', 'b'),
                new Utf8Encoder(TextEncoding.CP437).getLegacyEnc(bytes('a', 'b', 'c'), 0, 2));
    }

    // OpenMW toutf8.cpp tests :125-131 @ f4bec41: input
    // a,C3,A2,E2,80. C3 A2 is U+00E2, win1252 byte 0xE2; the
    // trailing E2 80 is a truncated 3-byte sequence whose second
    // byte is consumed and then dropped (toutf8.cpp:324-325
    // @ f4bec41), giving {0x61, 0xE2}.
    @Test
    void legacyStripsIncompleteCharacters() {
        byte[] input = bytes('a', 0xC3, 0xA2, 0xE2, 0x80);
        assertArrayEquals(bytes(0x61, 0xE2),
                new Utf8Encoder(TextEncoding.WINDOWS_1252).getLegacyEnc(input, 0, 5));
    }

    // Hand conversions; each cites the TextEncoding table entry
    // (unicodeForByte) whose UTF-8 form is the input.
    @Test
    void legacyHandConversions() {
        // E2 80 99 is U+2019; win1252[0x92] = U+2019 (3-byte path).
        assertArrayEquals(bytes(0x92), new Utf8Encoder(TextEncoding.WINDOWS_1252)
                .getLegacyEnc(bytes(0xE2, 0x80, 0x99)));
        // C3 A9 is U+00E9; win1252[0xE9] = U+00E9.
        assertArrayEquals(bytes(0xE9), new Utf8Encoder(TextEncoding.WINDOWS_1252)
                .getLegacyEnc(bytes(0xC3, 0xA9)));
        // E2 82 AC is U+20AC; win1252[0x80] = U+20AC (3-byte path).
        assertArrayEquals(bytes(0x80), new Utf8Encoder(TextEncoding.WINDOWS_1252)
                .getLegacyEnc(bytes(0xE2, 0x82, 0xAC)));
        // D0 90 is U+0410; win1251[0xC0] = U+0410.
        assertArrayEquals(bytes(0xC0), new Utf8Encoder(TextEncoding.WINDOWS_1251)
                .getLegacyEnc(bytes(0xD0, 0x90)));
        // D1 91 is U+0451; win1251[0xB8] = U+0451.
        assertArrayEquals(bytes(0xB8), new Utf8Encoder(TextEncoding.WINDOWS_1251)
                .getLegacyEnc(bytes(0xD1, 0x91)));
        // C5 A0 is U+0160; win1250[0x8A] = U+0160.
        assertArrayEquals(bytes(0x8A), new Utf8Encoder(TextEncoding.WINDOWS_1250)
                .getLegacyEnc(bytes(0xC5, 0xA0)));
        // C3 87 is U+00C7; cp437[0x80] = U+00C7.
        assertArrayEquals(bytes(0x80), new Utf8Encoder(TextEncoding.CP437)
                .getLegacyEnc(bytes(0xC3, 0x87)));
    }

    // Quirk (toutf8.cpp:311-315 @ f4bec41): a len==1 lead byte is
    // output raw with no lookup, even though win1252[0x81] is the
    // U+0020 fallback, so 0x81 passes through, not a space.
    @Test
    void legacyLenOneLeadPassesThroughRaw() {
        assertArrayEquals(bytes(0x41, 0x81, 0x42), new Utf8Encoder(TextEncoding.WINDOWS_1252)
                .getLegacyEnc(bytes(0x41, 0x81, 0x42)));
    }

    // Quirk (toutf8.cpp:340-342 @ f4bec41): C3 28 matches no table
    // entry (no entry has second byte 0x28), so the lead byte is
    // output alone and the consumed 0x28 is not reprocessed.
    @Test
    void legacyUnmappedLeadDropsContinuation() {
        assertArrayEquals(bytes(0xC3), new Utf8Encoder(TextEncoding.WINDOWS_1252)
                .getLegacyEnc(bytes(0xC3, 0x28)));
    }

    // Truncation (toutf8.cpp:317-325 @ f4bec41): a lone E2 lead,
    // and E2 80 with the third byte missing, write nothing.
    @Test
    void legacyTruncatedSequencesWriteNothing() {
        Utf8Encoder encoder = new Utf8Encoder(TextEncoding.WINDOWS_1252);
        assertArrayEquals(bytes('a'), encoder.getLegacyEnc(bytes('a', 0xE2)));
        assertArrayEquals(bytes('a'), encoder.getLegacyEnc(bytes('a', 0xE2, 0x80)));
    }

    // NUL stops the copy loop after a converted symbol
    // (toutf8.cpp:168 @ f4bec41): C3 A9,0,C3 A9 -> {0xE9}.
    @Test
    void legacyNulStopAfterConversion() {
        byte[] input = bytes(0xC3, 0xA9, 0, 0xC3, 0xA9);
        assertArrayEquals(bytes(0xE9),
                new Utf8Encoder(TextEncoding.WINDOWS_1252).getLegacyEnc(input));
        assertArrayEquals(bytes(0xE9),
                new StatelessUtf8Encoder(TextEncoding.WINDOWS_1252).getLegacyEnc(input));
    }

    // The policy only sizes the C++ caller buffer (toutf8.cpp:
    // 73-97 @ f4bec41); with byte[] returns both policies and the
    // simple overloads must agree byte for byte.
    @Test
    void statelessPoliciesAgree() {
        StatelessUtf8Encoder stateless = new StatelessUtf8Encoder(TextEncoding.WINDOWS_1252);
        byte[] input = bytes('a', 0xC3, 0xA9, 0xE2, 0x80, 0x99);
        byte[] expected = bytes('a', 0xE9, 0x92);
        assertArrayEquals(expected, stateless.getLegacyEnc(input));
        assertArrayEquals(expected, stateless.getLegacyEnc(input, 0, input.length));
        assertArrayEquals(expected, stateless.getLegacyEnc(input,
                StatelessUtf8Encoder.BufferAllocationPolicy.FitToRequiredSize));
        assertArrayEquals(expected, stateless.getLegacyEnc(input,
                StatelessUtf8Encoder.BufferAllocationPolicy.UseGrowFactor));
        assertArrayEquals(expected, stateless.getLegacyEnc(input, 0, input.length,
                StatelessUtf8Encoder.BufferAllocationPolicy.UseGrowFactor));
    }

    // Utf8Encoder delegates with UseGrowFactor (toutf8.cpp:
    // 356-359 @ f4bec41), so it agrees with the stateless encoder
    // under that policy, and exposes it (toutf8.hpp:72).
    @Test
    void utf8EncoderDelegatesWithGrowFactor() {
        Utf8Encoder encoder = new Utf8Encoder(TextEncoding.WINDOWS_1251);
        byte[] input = bytes(0xD0, 0x90, 0xD1, 0x91);
        byte[] expected = bytes(0xC0, 0xB8);
        assertArrayEquals(expected, encoder.getLegacyEnc(input));
        assertArrayEquals(expected, encoder.getLegacyEnc(input, 0, input.length));
        assertArrayEquals(expected, encoder.getStatelessEncoder().getLegacyEnc(input, 0, input.length,
                StatelessUtf8Encoder.BufferAllocationPolicy.UseGrowFactor));
        assertSame(encoder.getStatelessEncoder(), encoder.getStatelessEncoder());
    }
}
