package io.github.jvmmw.esm;

/**
 * Stateful wrapper over StatelessUtf8Encoder (components/toutf8/
 * toutf8.hpp:57-77, components/toutf8/toutf8.cpp:345-359
 * @ f4bec41), limited to the getLegacyEnc remainder.
 *
 * <p>The C++ 50*1024 internal buffer and its view-invalidation
 * semantics (toutf8.hpp:63-70 @ f4bec41) are not reproduced:
 * every call returns a fresh byte[] that stays valid. getUtf8 is
 * deliberately not added: TextEncoding.decode already is that
 * port (toutf8.cpp:105-141 @ f4bec41), and adding it here would
 * duplicate it.
 */
public class Utf8Encoder {
    private final StatelessUtf8Encoder impl;

    // OpenMW toutf8.cpp:345-349 @ f4bec41.
    public Utf8Encoder(TextEncoding sourceEncoding) {
        this.impl = new StatelessUtf8Encoder(sourceEncoding);
    }

    // OpenMW toutf8.cpp:356-359 @ f4bec41.
    public byte[] getLegacyEnc(byte[] input) {
        return getLegacyEnc(input, 0, input.length);
    }

    // OpenMW toutf8.cpp:356-359 @ f4bec41.
    public byte[] getLegacyEnc(byte[] input, int offset, int length) {
        return impl.getLegacyEnc(input, offset, length,
                StatelessUtf8Encoder.BufferAllocationPolicy.UseGrowFactor);
    }

    // OpenMW toutf8.hpp:72 @ f4bec41.
    public StatelessUtf8Encoder getStatelessEncoder() {
        return impl;
    }
}
