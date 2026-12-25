package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Per-layer cloud storm rotation (apps/openmw/mwrender/sky.cpp:562-568,
 * apps/openmw/mwworld/weather.cpp:48-61,139-143,1348-1349 @ f4bec41):
 * each layer rotates from the default direction (0,1) toward its
 * weather's storm direction, which deviates only for the
 * ashcloud/blightcloud particle effects (away from Red Mountain
 * 25000,70000). Hand values: due east of the mountain the direction
 * is (1,0), the angle from (0,1) is atan2(-1,0) = -PI/2; offset
 * (-3000,4000) normalizes to (-0.6,0.8), angle atan2(0.6,0.8).
 */
class CloudStormRotationTest {

    private static final String ASH = "meshes/ashcloud.nif";
    private static final String BLIGHT = "meshes/blightcloud.nif";
    private static final float RM_X = CloudStormRotation.RED_MOUNTAIN_X;
    private static final float RM_Y = CloudStormRotation.RED_MOUNTAIN_Y;

    @Test
    void noStormEffectsKeepIdentity() {
        // Clear/Rain/Thunderstorm carry no particle effect; Snow and
        // Blizzard carry theirs. Upstream deviates only for
        // ashcloud/blightcloud (weather.cpp:51-52 @ f4bec41).
        for (String effect : new String[] {"", null, "meshes/snow.nif", "meshes/blizzard.nif"}) {
            CloudStormRotation.Result r =
                    CloudStormRotation.compute(effect, effect, RM_X + 5000f, RM_Y);
            assertEquals(0f, r.currentAngle, 1e-6f, "effect=" + effect);
            assertEquals(0f, r.nextAngle, 1e-6f, "effect=" + effect);
            assertFalse(CloudStormRotation.isAshOrBlightEffect(effect));
        }
        assertEquals(0f, CloudStormRotation.angleFromDefault(0f, 1f), 1e-6f);
        assertEquals(0f, CloudStormRotation.angleFromDefault(0f, 7f), 1e-6f);
    }

    @Test
    void ashstormEastOfRedMountainRotatesMinusQuarterTurn() {
        float[] dir = CloudStormRotation.stormDirection(ASH, RM_X + 1000f, RM_Y, new float[2]);
        assertEquals(1f, dir[0], 1e-6f);
        assertEquals(0f, dir[1], 1e-6f);
        CloudStormRotation.Result r =
                CloudStormRotation.compute(ASH, ASH, RM_X + 1000f, RM_Y);
        assertEquals(-Math.PI / 2f, r.currentAngle, 1e-5f);
        assertEquals(-Math.PI / 2f, r.nextAngle, 1e-5f);
        assertTrue(CloudStormRotation.isAshOrBlightEffect(ASH));
        assertTrue(CloudStormRotation.isAshOrBlightEffect(BLIGHT));
    }

    @Test
    void blightDirectionNormalizesPlayerMinusMountain() {
        // Player 3000 west, 4000 north of Red Mountain: (-0.6, 0.8).
        float[] dir = CloudStormRotation.stormDirection(BLIGHT, RM_X - 3000f, RM_Y + 4000f, new float[2]);
        assertEquals(-0.6f, dir[0], 1e-6f);
        assertEquals(0.8f, dir[1], 1e-6f);
        float angle = CloudStormRotation.compute(BLIGHT, "", RM_X - 3000f, RM_Y + 4000f).currentAngle;
        assertEquals((float) Math.atan2(0.6, 0.8), angle, 1e-5f);
        // Due north of the mountain the storm direction is the default.
        assertEquals(0f, CloudStormRotation.compute(ASH, "", RM_X, RM_Y + 9000f).currentAngle, 1e-6f);
    }

    @Test
    void layersRotateIndependently() {
        // Current Ashstorm, next Clear: only layer one turns.
        CloudStormRotation.Result into =
                CloudStormRotation.compute(ASH, "", RM_X + 1000f, RM_Y);
        assertEquals(-Math.PI / 2f, into.currentAngle, 1e-5f);
        assertEquals(0f, into.nextAngle, 1e-6f);
        // Current Clear, next Blight: only layer two turns.
        CloudStormRotation.Result out =
                CloudStormRotation.compute("", BLIGHT, RM_X + 1000f, RM_Y);
        assertEquals(0f, out.currentAngle, 1e-6f);
        assertEquals(-Math.PI / 2f, out.nextAngle, 1e-5f);
    }

    @Test
    void wrapAroundStaysInMinusPiToPi() {
        assertEquals(0.5f, CloudStormRotation.wrapRadians(2f * (float) Math.PI + 0.5f), 1e-5f);
        assertEquals(-0.5f, CloudStormRotation.wrapRadians(-2f * (float) Math.PI - 0.5f), 1e-5f);
        // Opposite the default: +PI by the (-PI, PI] convention.
        assertEquals((float) Math.PI, CloudStormRotation.angleFromDefault(0f, -1f), 1e-5f);
        assertEquals((float) Math.PI, CloudStormRotation.wrapRadians(3f * (float) Math.PI), 1e-4f);
        for (float deg = -720f; deg <= 720f; deg += 37f) {
            float wrapped = CloudStormRotation.wrapRadians((float) Math.toRadians(deg));
            assertTrue(wrapped > -Math.PI && wrapped <= Math.PI, "deg=" + deg + " wrapped=" + wrapped);
        }
        assertEquals(0f, CloudStormRotation.wrapRadians(Float.NaN), 1e-6f);
        assertEquals(0f, CloudStormRotation.wrapRadians(Float.POSITIVE_INFINITY), 1e-6f);
    }

    @Test
    void composeAddsDriftAndWraps() {
        float quarter = (float) Math.PI / 2f;
        // No drift: the storm angle alone. No storm: drift alone.
        assertEquals(-quarter, CloudStormRotation.compose(-quarter, 0f), 1e-6f);
        assertEquals(quarter, CloudStormRotation.compose(0f, quarter), 1e-6f);
        // -90 + 180 = +90; 135 + 135 = 270 wraps to -90.
        assertEquals(quarter, CloudStormRotation.compose(-quarter, (float) Math.PI), 1e-5f);
        assertEquals(-quarter,
                CloudStormRotation.compose(0.75f * (float) Math.PI, 0.75f * (float) Math.PI), 1e-5f);
        // Non-finite inputs read as 0.
        assertEquals(quarter, CloudStormRotation.compose(Float.NaN, quarter), 1e-6f);
        assertEquals(-quarter, CloudStormRotation.compose(-quarter, Float.NaN), 1e-6f);
    }

    @Test
    void degenerateInputsFallBackToDefault() {
        // Standing on Red Mountain: no direction away from it.
        float[] dir = CloudStormRotation.stormDirection(ASH, RM_X, RM_Y, new float[2]);
        assertEquals(0f, dir[0], 1e-6f);
        assertEquals(1f, dir[1], 1e-6f);
        assertEquals(0f, CloudStormRotation.compute(ASH, ASH, RM_X, RM_Y).currentAngle, 1e-6f);
        // Non-finite player position, zero and non-finite directions.
        float[] nan = CloudStormRotation.stormDirection(ASH, Float.NaN, RM_Y, new float[2]);
        assertEquals(1f, nan[1], 1e-6f);
        assertEquals(0f, CloudStormRotation.angleFromDefault(0f, 0f), 1e-6f);
        assertEquals(0f, CloudStormRotation.angleFromDefault(Float.NaN, 1f), 1e-6f);
        assertEquals(0f, CloudStormRotation.angleFromDefault(1f, Float.POSITIVE_INFINITY), 1e-6f);
    }

    @Test
    void weatherTableRowsFeedTheHelper() {
        // Integrator inputs, headless: the shipped rows carry the
        // upstream model strings (files/settings-default.cfg:1144
        // @ f4bec41 for ashcloud), so Ashstorm/Blight turn while
        // Rain/Thunderstorm (precip but no particle effect) do not.
        WeatherTable table = WeatherTable.fromFallback();
        assertEquals("meshes/ashcloud.nif", table.row(WeatherState.ASHSTORM).particleEffect);
        assertEquals("meshes/blightcloud.nif", table.row(WeatherState.BLIGHT).particleEffect);
        assertEquals("", table.row(WeatherState.RAIN).particleEffect);
        assertEquals("", table.row(WeatherState.THUNDERSTORM).particleEffect);

        float px = RM_X + 1000f;
        float py = RM_Y;
        CloudStormRotation.Result ash = CloudStormRotation.compute(
                table.row(WeatherState.ASHSTORM).particleEffect,
                table.row(WeatherState.CLEAR).particleEffect, px, py);
        assertEquals(-Math.PI / 2f, ash.currentAngle, 1e-5f);
        assertEquals(0f, ash.nextAngle, 1e-6f);

        CloudStormRotation.Result rain = CloudStormRotation.compute(
                table.row(WeatherState.RAIN).particleEffect,
                table.row(WeatherState.THUNDERSTORM).particleEffect, px, py);
        assertEquals(0f, rain.currentAngle, 1e-6f);
        assertEquals(0f, rain.nextAngle, 1e-6f);
    }
}
