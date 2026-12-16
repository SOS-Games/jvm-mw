package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The shadows-off world fragment source must stay byte-identical to the
 * old hand-built prefix: "#version 330\n" + define line + FRAG. The
 * driver then compiles exactly the source it compiled before the
 * ShaderVariants adoption.
 */
class WorldFragTest {
    @Test
    void shadowsOffAlphaTestMatchesHandBuiltPrefix() {
        assertEquals("#version 330\n#define ALPHA_TEST 1\n" + ForwardRenderer.FRAG,
            ForwardRenderer.worldFrag(true, false, false));
    }

    @Test
    void shadowsOffLandBlendMatchesHandBuiltPrefix() {
        assertEquals("#version 330\n#define LAND_BLEND 1\n" + ForwardRenderer.FRAG,
            ForwardRenderer.worldFrag(false, true, false));
    }

    @Test
    void shadowsOffPlainMatchesHandBuiltPrefix() {
        assertEquals("#version 330\n" + ForwardRenderer.FRAG,
            ForwardRenderer.worldFrag(false, false, false));
    }
}
