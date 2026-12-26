package io.github.jvmmw.render;

import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmReader;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch AA W2 generation-stamp rows for the mannequin player avatar.
 * A persistent mannequin (inventory preview) keeps its built body
 * across a live load-order rebuild unless the generation moves it:
 * same generation keeps, new generation drops the body + seed list
 * and restamps, either side null stays fail-open. No body is built
 * here (that needs game meshes); the stamp logic is exercised
 * directly, with {@code playerAvatarBuilt()} pinning that no phantom
 * body appears. Generations are distinct empty {@code EsmFile}
 * loads (TES3 header only), used purely as identity tokens.
 */
class NpcMannequinContentStampTest {

    private static EsmFile generation() {
        ByteBuffer header = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        byte[] name = "TES3".getBytes(StandardCharsets.US_ASCII);
        byte[] bytes = new byte[name.length + header.capacity()];
        System.arraycopy(name, 0, bytes, 0, name.length);
        System.arraycopy(header.array(), 0, bytes, name.length, header.capacity());
        return EsmFile.load(new EsmReader(bytes));
    }

    @Test
    void sameGenerationKeepsNewGenerationInvalidatesAndRestamps() {
        NpcMannequin mannequin = new NpcMannequin(Path.of("."));
        EsmFile genA = generation();
        EsmFile genB = generation();

        // Unstamped: fail-open against any generation.
        assertNull(mannequin.avatarContentStamp());
        assertFalse(mannequin.playerAvatarStaleFor(genA));
        assertFalse(mannequin.invalidatePlayerAvatarFor(genA));

        mannequin.bindContent(genA);
        assertEquals(genA, mannequin.avatarContentStamp());
        assertFalse(mannequin.playerAvatarStaleFor(genA));
        assertFalse(mannequin.playerAvatarStaleFor(null));
        assertFalse(mannequin.invalidatePlayerAvatarFor(genA));
        assertFalse(mannequin.invalidatePlayerAvatarFor(null));

        // Load order rebuilt as genB: stale, invalidate restamps.
        assertTrue(mannequin.playerAvatarStaleFor(genB));
        assertTrue(mannequin.invalidatePlayerAvatarFor(genB));
        assertEquals(genB, mannequin.avatarContentStamp());
        assertFalse(mannequin.playerAvatarStaleFor(genB));
        assertFalse(mannequin.invalidatePlayerAvatarFor(genB));
        assertFalse(mannequin.playerAvatarBuilt());

        // Clearing the stamp returns to fail-open.
        mannequin.bindContent(null);
        assertNull(mannequin.avatarContentStamp());
        assertFalse(mannequin.playerAvatarStaleFor(genA));
        assertFalse(mannequin.invalidatePlayerAvatarFor(genA));
    }
}
