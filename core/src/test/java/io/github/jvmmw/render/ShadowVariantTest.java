package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shadows-off shader text must stay byte-identical to the pre-shadow
 * programs (docs/shadows.md). Hashes were taken from the world fragment
 * variants before the SHADOWS splice existed; rebaselined when the
 * additive-terrain fog fade (u_fogAdditive), the 16-light cap, and
 * the grass fade uniforms (u_grassFade*, Batch AL) landed.
 */
class ShadowVariantTest {
    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                out.append(Character.forDigit((b >> 4) & 0xf, 16));
                out.append(Character.forDigit(b & 0xf, 16));
            }
            return out.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void shadowsOffVariantsMatchPreShadowText() throws Exception {
        String[] hashes = {
            sha256(ForwardRenderer.worldFrag(false, false, false)),
            sha256(ForwardRenderer.worldFrag(true, false, false)),
            sha256(ForwardRenderer.worldFrag(false, true, false)),
        };
        // Rebaseline capture (tools/probe-seam.ps1): -PrebaselineHashes=<file>
        // writes the three hashes, one per line, and skips the asserts. The
        // patchShadowHashes Gradle task then updates the literals below, and
        // the real test run asserts them. Normal runs just assert.
        String rebaseline = System.getProperty("jvmmw.rebaselineHashes", "");
        if (!rebaseline.isEmpty()) {
            Files.writeString(Path.of(rebaseline), String.join("\n", hashes) + "\n");
            return;
        }
        assertEquals("54f7ec496a48f25ad1f55db4c7f78713a847de5be44e76bfc37ef92db54b0a43", hashes[0]);
        assertEquals("90b7d32b05e28b9ec964fd9e244028b53cc6a1fab0246bb0d1520facfd7001ff", hashes[1]);
        assertEquals("0ca6d482b4e126bb86cb673f6585942cd0bf8df09cf2e1b0dccdcab063588124", hashes[2]);
    }

    @Test
    void shadowsOffTextCarriesNoShadowCode() {
        assertFalse(ForwardRenderer.worldFrag(false, false, false).contains("u_shadowMap"));
        assertFalse(ForwardRenderer.worldFrag(true, false, false).contains("shadowFactor"));
        assertFalse(ForwardRenderer.worldFrag(false, true, false).contains("#define SHADOWS"));
    }

    @Test
    void shadowsOnVariantsSpliceReceiver() {
        String solid = ForwardRenderer.worldFrag(false, false, true);
        assertTrue(solid.contains("#define SHADOWS 1"), solid);
        assertTrue(solid.contains("uniform sampler2D u_shadowMap;"), solid);
        assertTrue(solid.contains("* shadowFactor(n, v_worldPos)"), solid);
        assertTrue(ForwardRenderer.worldFrag(true, false, true).contains("#define ALPHA_TEST 1"));
        assertTrue(ForwardRenderer.worldFrag(false, true, true).contains("#define LAND_BLEND 1"));
    }
}
