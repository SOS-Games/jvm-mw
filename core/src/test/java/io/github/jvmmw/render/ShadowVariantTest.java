package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shadows-off shader text must stay byte-identical to the pre-shadow
 * programs (docs/shadows.md). Hashes were taken from the world fragment
 * variants before the SHADOWS splice existed.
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
    void shadowsOffVariantsMatchPreShadowText() {
        assertEquals("237939a470509899e590ddd698c04089028aab586b207e3599973035b32fc14b",
                sha256(ForwardRenderer.worldFrag(false, false, false)));
        assertEquals("ce6eedc10b30a312914b95442a070ffde609d2dcf2393b2a96deeb40218c3529",
                sha256(ForwardRenderer.worldFrag(true, false, false)));
        assertEquals("7fe505f505c5f4efa1f4db17dad3a09b56b65d3c28e8fd4da008c44bed8a9b14",
                sha256(ForwardRenderer.worldFrag(false, true, false)));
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
