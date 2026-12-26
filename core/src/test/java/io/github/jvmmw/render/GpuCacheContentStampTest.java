package io.github.jvmmw.render;

import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmReader;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch AA W2 generation-stamp rows for {@link GpuCache}. The stamp
 * records the merged-content generation only: binding must never
 * clear the path-keyed mesh/texture caches (the VFS behind them is
 * built once in fixed config order, independent of the content load
 * order, and live scenes hold GL handles into them). No GL calls are
 * made here; only counts of already-cached entries are observed.
 * Generations are distinct empty {@code EsmFile} loads (TES3 header
 * only), used purely as identity tokens.
 */
class GpuCacheContentStampTest {

    private static EsmFile generation() {
        ByteBuffer header = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        byte[] name = "TES3".getBytes(StandardCharsets.US_ASCII);
        byte[] bytes = new byte[name.length + header.capacity()];
        System.arraycopy(name, 0, bytes, 0, name.length);
        System.arraycopy(header.array(), 0, bytes, name.length, header.capacity());
        return EsmFile.load(new EsmReader(bytes));
    }

    @Test
    void bindRecordsGenerationWithoutClearingOrUploading() {
        GpuCache.bindContent(null);
        assertNull(GpuCache.contentStamp());
        assertFalse(GpuCache.isContentStaleFor(generation()));

        EsmFile genA = generation();
        EsmFile genB = generation();
        int texBefore = GpuCache.texGpu();
        int nifBefore = GpuCache.nifGpu();

        GpuCache.bindContent(genA);
        assertEquals(genA, GpuCache.contentStamp());
        assertFalse(GpuCache.isContentStaleFor(genA));
        assertFalse(GpuCache.isContentStaleFor(null));

        // Generation moves: stale reads true, but entries stay put.
        assertTrue(GpuCache.isContentStaleFor(genB));
        GpuCache.bindContent(genB);
        assertEquals(genB, GpuCache.contentStamp());
        assertFalse(GpuCache.isContentStaleFor(genB));
        assertEquals(texBefore, GpuCache.texGpu());
        assertEquals(nifBefore, GpuCache.nifGpu());

        // Clearing the stamp returns to fail-open.
        GpuCache.bindContent(null);
        assertNull(GpuCache.contentStamp());
        assertFalse(GpuCache.isContentStaleFor(genA));
    }
}
