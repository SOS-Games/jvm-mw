package io.github.jvmmw.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EffectLineDataTest {

    @Test
    void paramsDefaultsMatchComposerContract() {
        EffectLineData.Params params = EffectLineData.Params.defaults();
        assertEquals(0, params.effectId());
        assertEquals(0, params.skill());
        assertEquals(0, params.attribute());
        assertEquals(-1, params.magnMin());
        assertEquals(-1, params.magnMax());
        assertEquals(-1, params.range());
        assertEquals(-1, params.duration());
        assertEquals(0, params.area());
        assertTrue(params.known());
    }
}
