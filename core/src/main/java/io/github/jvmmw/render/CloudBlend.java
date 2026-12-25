package io.github.jvmmw.render;

/**
 * Two-layer cloud crossfade maths, pure and headless (no GL).
 * <p>
 * Upstream (apps/openmw/mwworld/weather.cpp:228-232,1351-1370 @ f4bec41):
 * the next weather's cloud blend is the transition ratio divided by
 * its Clouds_Maximum_Percent, the shared cloud speed lerps by the
 * plain transition ratio, and the sky clamps the blend to 0..1 and
 * fades layer one out as layer two fades in
 * (apps/openmw/mwrender/sky.cpp:790-797 @ f4bec41). Both layers
 * scroll by the same timer upstream (sky.cpp:557-558), so there is
 * one blended speed, not one speed per layer.
 */
public final class CloudBlend {
    private CloudBlend() {
    }

    /** One crossfade step: per-layer opacities, shared scroll speed, visibility. */
    public static final class Result {
        /** Layer one (current weather) opacity, 0..1. */
        public final float currentAlpha;
        /** Layer two (next weather) opacity, 0..1. */
        public final float nextAlpha;
        /** Shared scroll speed: current lerped toward next by the transition ratio. */
        public final float blendedSpeed;
        /** True when layer two draws at all (blend past zero with its own texture). */
        public final boolean nextVisible;

        Result(float currentAlpha, float nextAlpha, float blendedSpeed, boolean nextVisible) {
            this.currentAlpha = currentAlpha;
            this.nextAlpha = nextAlpha;
            this.blendedSpeed = blendedSpeed;
            this.nextVisible = nextVisible;
        }
    }

    /** Cloud blend clamped to 0..1 (sky.cpp:792 @ f4bec41); NaN reads as 0. */
    public static float clampBlend(float cloudBlend) {
        if (!Float.isFinite(cloudBlend)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, cloudBlend));
    }

    /** True when both names name the same texture (null reads as empty). */
    public static boolean sameTexture(String a, String b) {
        return normalize(a).equalsIgnoreCase(normalize(b));
    }

    /**
     * Shared scroll speed (weather.cpp:1370 @ f4bec41): current speed
     * lerped toward next by the transition ratio, clamped to 0..1.
     * Non-finite speeds read as 0.
     */
    public static float blendedSpeed(float currentSpeed, float nextSpeed, float blendFactor) {
        float cur = finiteOrZero(currentSpeed);
        float nxt = finiteOrZero(nextSpeed);
        float t = clampBlend(blendFactor);
        return cur + (nxt - cur) * t;
    }

    /**
     * Crossfade for one frame. {@code cloudBlend} is the transition
     * ratio already divided by the next weather's Clouds_Maximum_Percent
     * ({@code WeatherState.cloudBlend()}); {@code blendFactor} is the
     * plain ratio used for the speed lerp. An empty next texture, or
     * the same texture on both sides, keeps layer one at full opacity
     * so the swap never dips.
     */
    public static Result compute(String currentTexture, String nextTexture,
                                 float currentSpeed, float nextSpeed,
                                 float cloudBlend, float blendFactor) {
        String next = normalize(nextTexture);
        float speed = next.isEmpty()
                ? finiteOrZero(currentSpeed)
                : blendedSpeed(currentSpeed, nextSpeed, blendFactor);
        if (next.isEmpty() || sameTexture(currentTexture, next)) {
            return new Result(1f, 0f, speed, false);
        }
        float c = clampBlend(cloudBlend);
        return new Result(1f - c, c, speed, c > 0f);
    }

    /**
     * Scroll offset for a game hour at the given speed, wrapped to
     * [0, 4) so the REPEAT-wrapped dome scrolls seamlessly. This is
     * the day-clock form of the SkyClouds timer: upstream scrolls the
     * same V offset on both cloud layers (sky.cpp:557-558 @ f4bec41).
     */
    public static float timerForHour(float hour, float speed) {
        float s = Float.isFinite(speed) ? speed : 0f;
        float h = Float.isFinite(hour) ? hour : 0f;
        float timer = h * s / 6f;
        timer -= 4f * (float) Math.floor(timer / 4f);
        if (timer < 0f) {
            timer += 4f;
        }
        return timer;
    }

    private static String normalize(String name) {
        return name == null ? "" : name;
    }

    private static float finiteOrZero(float v) {
        return Float.isFinite(v) ? v : 0f;
    }
}
