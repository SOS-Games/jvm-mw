package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import com.badlogic.gdx.graphics.Texture;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Regression tests for the map texture crash: the pixel buffer must
 * be rewound after packing, or the GL upload reads from the end of
 * the buffer and the driver faults (hs_err_pid30452, nvoglv64).
 */
class LocalMapViewTest {

    @Test
    void packArgbRewindsAndOrdersBytes() {
        ByteBuffer px = ByteBuffer.allocate(8);
        LocalMapView.packArgb(px, new int[] {0x11223344, 0xA0B0C0D0}, 2);
        assertEquals(0, px.position());
        assertEquals(0x22, px.get(0) & 0xff);
        assertEquals(0x33, px.get(1) & 0xff);
        assertEquals(0x44, px.get(2) & 0xff);
        assertEquals(0x11, px.get(3) & 0xff);
        assertEquals(0xB0, px.get(4) & 0xff);
        assertEquals(0xC0, px.get(5) & 0xff);
        assertEquals(0xD0, px.get(6) & 0xff);
        assertEquals(0xA0, px.get(7) & 0xff);
    }

    @Test
    void textureFromArgbUploadsHeadless() {
        UiTestSupport.initGdx();
        Texture texture = LocalMapView.textureFromArgb(new int[16], 4);
        try {
            assertEquals(4, texture.getWidth());
            assertEquals(4, texture.getHeight());
        } finally {
            texture.dispose();
        }
        Texture fog = LocalMapView.textureFromFog(new byte[32 * 32]);
        try {
            assertEquals(32, fog.getWidth());
        } finally {
            fog.dispose();
        }
    }
}
