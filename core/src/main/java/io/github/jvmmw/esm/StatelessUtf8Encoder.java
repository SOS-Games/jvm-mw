package io.github.jvmmw.esm;

/**
 * Literal port of the getLegacyEnc remainder of OpenMW's
 * StatelessUtf8Encoder (components/toutf8/toutf8.hpp:32-55,
 * components/toutf8/toutf8.cpp:143-179, :233-343 @ f4bec41).
 *
 * <p>The BufferAllocationPolicy parameter is accepted for
 * signature parity with toutf8.hpp:44-45, but the C++ resize()
 * buffer semantics (toutf8.cpp:73-97 @ f4bec41: FitToRequiredSize
 * exact fit, UseGrowFactor 3*size growth, NUL termination) are
 * unobservable with Java byte[] returns: every call allocates a
 * fresh array of exactly the computed output length. The policy
 * therefore does not change the returned bytes.
 *
 * <p>getUtf8 is not ported here: TextEncoding.decode already is
 * that port (toutf8.cpp:105-141 @ f4bec41). Table bytes for the
 * reverse lookup come from the public
 * TextEncoding.unicodeForByte (TextEncoding.java:117-123),
 * encoded to UTF-8 below, so no tables are duplicated.
 */
public class StatelessUtf8Encoder {
    // OpenMW toutf8.hpp:23-27 @ f4bec41.
    public enum BufferAllocationPolicy {
        FitToRequiredSize,
        UseGrowFactor
    }

    private final TextEncoding textEncoding;

    // OpenMW toutf8.cpp:100-103 @ f4bec41.
    public StatelessUtf8Encoder(TextEncoding sourceEncoding) {
        this.textEncoding = sourceEncoding;
    }

    // OpenMW toutf8.cpp:143-179 @ f4bec41.
    public byte[] getLegacyEnc(byte[] input) {
        return getLegacyEnc(input, 0, input.length, BufferAllocationPolicy.FitToRequiredSize);
    }

    // OpenMW toutf8.cpp:143-179 @ f4bec41.
    public byte[] getLegacyEnc(byte[] input, int offset, int length) {
        return getLegacyEnc(input, offset, length, BufferAllocationPolicy.FitToRequiredSize);
    }

    // OpenMW toutf8.cpp:143-179 @ f4bec41.
    public byte[] getLegacyEnc(byte[] input, BufferAllocationPolicy bufferAllocationPolicy) {
        return getLegacyEnc(input, 0, input.length, bufferAllocationPolicy);
    }

    // OpenMW toutf8.cpp:143-179 @ f4bec41.
    public byte[] getLegacyEnc(byte[] input, int offset, int length,
            BufferAllocationPolicy bufferAllocationPolicy) {
        if (length == 0) {
            return new byte[0];
        }
        int end = offset + length;
        int[] outlenAscii = getLengthLegacyEnc(input, offset, end);
        int outlen = outlenAscii[0];
        boolean ascii = outlenAscii[1] != 0;
        if (ascii) {
            byte[] result = new byte[outlen];
            System.arraycopy(input, offset, result, 0, outlen);
            return result;
        }
        byte[] buffer = new byte[outlen];
        int[] chp = {offset};
        int[] out = {0};
        while (chp[0] != end && input[chp[0]] != 0) {
            copyFromArrayLegacyEnc(input, chp, end, buffer, out);
        }
        return buffer;
    }

    // OpenMW toutf8.cpp:50-53 @ f4bec41.
    private static int skipAscii(byte[] input, int offset, int end) {
        int it = offset;
        while (it != end) {
            int v = input[it] & 0xFF;
            if (v == 0 || v >= 128) {
                return it;
            }
            it++;
        }
        return it;
    }

    // OpenMW toutf8.cpp:233-279 @ f4bec41.
    // Returns {length, ascii ? 1 : 0}; symbolLen is a Java int, so
    // the C++ size_t wrap on 1-2 is a negative intermediate here
    // that the following continuation increments restore.
    private int[] getLengthLegacyEnc(byte[] input, int offset, int end) {
        int it = skipAscii(input, offset, end);
        if (it == end || input[it] == 0) {
            return new int[] {it - offset, 1};
        }
        int len = it - offset;
        int symbolLen = 0;
        do {
            symbolLen += 1;
            switch (input[it] & 0xFF) {
                case 0xe2:
                    symbolLen -= 2;
                    break;
                case 0xc2:
                case 0xcb:
                case 0xc4:
                case 0xc6:
                case 0xc3:
                case 0xd0:
                case 0xd1:
                case 0xd2:
                case 0xc5:
                    symbolLen -= 1;
                    break;
                default:
                    len += symbolLen;
                    symbolLen = 0;
                    break;
            }
            ++it;
        } while (it != end && input[it] != 0);
        return new int[] {len, 0};
    }

    // OpenMW toutf8.cpp:281-343 @ f4bec41.
    private void copyFromArrayLegacyEnc(byte[] input, int[] chp, int end, byte[] out, int[] outPos) {
        int ch = input[chp[0]++] & 0xFF;
        if (ch < 128) {
            out[outPos[0]++] = (byte) ch;
            return;
        }
        int len = 1;
        switch (ch) {
            case 0xe2:
                len = 3;
                break;
            case 0xc2:
            case 0xcb:
            case 0xc4:
            case 0xc6:
            case 0xc3:
            case 0xd0:
            case 0xd1:
            case 0xd2:
            case 0xc5:
                len = 2;
                break;
        }
        if (len == 1) {
            out[outPos[0]++] = (byte) ch;
            return;
        }
        if (chp[0] == end) {
            return;
        }
        int ch2 = input[chp[0]++] & 0xFF;
        int ch3 = 0;
        if (len == 3) {
            if (chp[0] == end) {
                return;
            }
            ch3 = input[chp[0]++] & 0xFF;
        }
        for (int i = 128; i < 256; i++) {
            int[] utf8 = utf8Bytes(textEncoding.unicodeForByte(i));
            int b1 = utf8[0];
            int b2 = utf8.length > 1 ? utf8[1] : 0;
            int b3 = utf8.length > 2 ? utf8[2] : 0;
            if (b1 == ch && b2 == ch2 && (len != 3 || b3 == ch3)) {
                out[outPos[0]++] = (byte) i;
                return;
            }
        }
        // OpenMW toutf8.cpp:340 @ f4bec41 logs the dropped glyph
        // (Debug::Info); no Java log call is made here.
        out[outPos[0]++] = (byte) ch;
    }

    // UTF-8 bytes of one table code point, standing in for the
    // pregenerated table bytes read at toutf8.cpp:331-333
    // @ f4bec41. Every table code point is at most U+2122, so
    // the 2- and 3-byte forms are exact.
    private static int[] utf8Bytes(int codePoint) {
        if (codePoint < 0x80) {
            return new int[] {codePoint};
        }
        if (codePoint < 0x800) {
            return new int[] {0xC0 | (codePoint >> 6), 0x80 | (codePoint & 0x3F)};
        }
        return new int[] {0xE0 | (codePoint >> 12), 0x80 | ((codePoint >> 6) & 0x3F),
                0x80 | (codePoint & 0x3F)};
    }
}
