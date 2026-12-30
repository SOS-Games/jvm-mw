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
 * the grass fade uniforms (u_grassFade*, Batch AL) landed, and again
 * for the whiteBackground test uniform (u_whiteOut) landing.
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
        assertEquals("b7271fd348c18292051704baa014b48f6219165346a19978cbed8d80473fd906", hashes[0]);
        assertEquals("fb2119e87387690ac52fbb5b97a5f7b914521e9f332b6f5e3e445627988d7479", hashes[1]);
        assertEquals("266a2211a74d369cc1d9f36437935d0d097c2b6b4f61c57ffd3d0ff2acad8b82", hashes[2]);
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
