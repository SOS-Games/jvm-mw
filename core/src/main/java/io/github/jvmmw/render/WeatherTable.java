package io.github.jvmmw.render;

import io.github.jvmmw.fallback.FallbackMap;

/**
 * Per-weather sampled colours and scalars
 * (apps/openmw/mwworld/weather.cpp:150-218 ctor keys @ f4bec41;
 * defaults files/openmw.cfg Weather blocks @ f4bec41). Batch next30
 * ships Clear (0), Overcast (3), Rain (4), and Thunderstorm (5)
 * rows; other indices fall back to the Clear row until their
 * slices land.
 * <p>
 * DIFFERS (fog depth): upstream Clear Land_Fog depths are .69, which
 * at this game's default 7168 view distance would fog from ~2200
 * units and change the shipped Clear look, so the Clear row carries
 * 0 here (exterior fog stays off in Clear, as before). Overcast
 * carries the upstream .70.
 */
public final class WeatherTable {

    /** One weather's rise/day/set/night colour sets plus its scalars. */
    public static final class Row {
        /** [channel][phase][rgb]: channel 0 sky, 1 fog, 2 ambient, 3 sun; phase 0 rise, 1 day, 2 set, 3 night. */
        public final float[][][] colors;
        public final float fogDepthDay;
        public final float fogDepthNight;
        public final float windSpeed;
        public final float cloudsMax;
        public final float transitionDelta;
        public final float glareView;
        /** Weather_&lt;Name&gt;_Using_Precip (weather.cpp:184 @ f4bec41): rain effect active. */
        public final boolean usingPrecip;
        public final float rainDiameter;
        public final float rainMinHeight;
        public final float rainMaxHeight;
        /** Rain_Threshold; 0 when the cfg carries none (transition code reads that as 0.5). */
        public final float rainThreshold;
        public final float rainEntranceSpeed;
        public final int maxRaindrops;
        /** Thunder_Frequency; 0 disables thunder (every weather except Thunderstorm). */
        public final float thunderFrequency;
        public final float thunderThreshold;
        public final float flashDecrement;
        /** Thunder sound record ids by distance 0..3; empty without thunder. */
        public final String[] thunderSoundIds;

        public Row(float[][][] colors, float fogDepthDay, float fogDepthNight, float windSpeed,
                   float cloudsMax, float transitionDelta, float glareView) {
            this(colors, fogDepthDay, fogDepthNight, windSpeed, cloudsMax, transitionDelta, glareView,
                    false, 0f, 0f, 0f, 0f, 0f, 0, 0f, 0f, 0f, new String[0]);
        }

        public Row(float[][][] colors, float fogDepthDay, float fogDepthNight, float windSpeed,
                   float cloudsMax, float transitionDelta, float glareView,
                   boolean usingPrecip, float rainDiameter, float rainMinHeight, float rainMaxHeight,
                   float rainThreshold, float rainEntranceSpeed, int maxRaindrops,
                   float thunderFrequency, float thunderThreshold, float flashDecrement,
                   String[] thunderSoundIds) {
            this.colors = colors;
            this.fogDepthDay = fogDepthDay;
            this.fogDepthNight = fogDepthNight;
            this.windSpeed = windSpeed;
            this.cloudsMax = cloudsMax;
            this.transitionDelta = transitionDelta;
            this.glareView = glareView;
            this.usingPrecip = usingPrecip;
            this.rainDiameter = rainDiameter;
            this.rainMinHeight = rainMinHeight;
            this.rainMaxHeight = rainMaxHeight;
            this.rainThreshold = rainThreshold;
            this.rainEntranceSpeed = rainEntranceSpeed;
            this.maxRaindrops = maxRaindrops;
            this.thunderFrequency = thunderFrequency;
            this.thunderThreshold = thunderThreshold;
            this.flashDecrement = flashDecrement;
            this.thunderSoundIds = thunderSoundIds;
        }
    }

    private static final String[] CHANNELS = {"Sky", "Fog", "Ambient", "Sun"};
    private static final String[] PHASES = {"Sunrise", "Day", "Sunset", "Night"};

    private final Row[] rows;

    WeatherTable(Row[] rows) {
        this.rows = rows;
    }

    /** Row for a weather index; Clear when the index has no row yet. */
    public Row row(int weather) {
        Row row = weather >= 0 && weather < rows.length ? rows[weather] : null;
        return row != null ? row : rows[WeatherState.CLEAR];
    }

    public float transitionDelta(int weather) {
        return row(weather).transitionDelta;
    }

    public float cloudsMaximum(int weather) {
        return row(weather).cloudsMax;
    }

    /** Loads the shipped rows through the fallback map (jvmmw.cfg may override). */
    public static WeatherTable fromFallback() {
        Row[] rows = new Row[WeatherState.WEATHER_COUNT];
        rows[WeatherState.CLEAR] = load("Clear",
            new int[][] {
                {117, 141, 164}, {95, 135, 203}, {56, 89, 129}, {9, 10, 11},
                {255, 189, 157}, {206, 227, 255}, {255, 189, 157}, {9, 10, 11},
                {47, 66, 96}, {137, 140, 160}, {68, 75, 96}, {32, 35, 42},
                {242, 159, 119}, {255, 252, 238}, {255, 114, 79}, {59, 97, 176}},
            0f, 0f, 0.1f, 1.0f, 0.015f, 1f);
        rows[WeatherState.OVERCAST] = load("Overcast",
            new int[][] {
                {91, 99, 106}, {143, 146, 149}, {108, 115, 121}, {19, 22, 25},
                {91, 99, 106}, {143, 146, 149}, {108, 115, 121}, {19, 22, 25},
                {84, 88, 92}, {93, 96, 105}, {83, 77, 75}, {57, 60, 66},
                {87, 125, 163}, {163, 169, 183}, {85, 103, 157}, {32, 54, 100}},
            0.70f, 0.70f, 0.2f, 1.0f, 0.015f, 0f);
        // Batch next30 slices 2-3 (files/openmw.cfg Rain/Thunderstorm
        // blocks @ f4bec41): Rain_Threshold .6, entrance 7, max 450;
        // Thunderstorm entrance 5, max 650, freq .4, threshold .6,
        // flash decrement 4, sounds Thunder0-3.
        rows[WeatherState.RAIN] = loadPrecip("Rain",
            new int[][] {
                {71, 74, 75}, {116, 120, 122}, {73, 73, 73}, {24, 25, 26},
                {71, 74, 75}, {116, 120, 122}, {73, 73, 73}, {24, 25, 26},
                {97, 90, 88}, {105, 110, 113}, {88, 97, 97}, {50, 55, 67},
                {131, 122, 120}, {149, 157, 170}, {120, 126, 131}, {50, 62, 101}},
            0.8f, 0.8f, 0.3f, 0.66f, 0.015f, 0f,
            600f, 200f, 700f, 0.6f, 7f, 450,
            0f, 0f, 0f, new String[0]);
        rows[WeatherState.THUNDERSTORM] = loadPrecip("Thunderstorm",
            new int[][] {
                {35, 36, 39}, {97, 104, 115}, {35, 36, 39}, {19, 20, 22},
                {70, 74, 85}, {97, 104, 115}, {70, 74, 85}, {19, 20, 22},
                {54, 54, 54}, {90, 90, 90}, {54, 54, 54}, {49, 51, 54},
                {91, 99, 122}, {138, 144, 155}, {96, 101, 117}, {55, 76, 110}},
            1f, 1.15f, 0.5f, 0.66f, 0.030f, 0f,
            600f, 200f, 700f, 0.6f, 5f, 650,
            0.4f, 0.6f, 4f, new String[] {"Thunder0", "Thunder1", "Thunder2", "Thunder3"});
        return new WeatherTable(rows);
    }

    /** Precipitation fall speed (Weather_Precip_Gravity, files/openmw.cfg:231 @ f4bec41). */
    public float precipGravity() {
        return FallbackMap.f("Weather_Precip_Gravity", 575f);
    }

    private static Row loadPrecip(String name, int[][] defaults, float fogDay, float fogNight,
                                  float wind, float cloudsMax, float delta, float glare,
                                  float diameter, float minH, float maxH, float threshold,
                                  float entrance, int maxDrops,
                                  float thunderFreq, float thunderThreshold, float flashDec,
                                  String[] thunderSounds) {
        float[][][] colors = new float[4][4][];
        int k = 0;
        for (int channel = 0; channel < 4; channel++) {
            for (int phase = 0; phase < 4; phase++) {
                int[] d = defaults[k++];
                colors[channel][phase] = FallbackMap.color256(
                    "Weather_" + name + "_" + CHANNELS[channel] + "_" + PHASES[phase] + "_Color",
                    rgb(d[0], d[1], d[2]));
            }
        }
        String base = "Weather_" + name + "_";
        return new Row(colors,
            FallbackMap.f(base + "Land_Fog_Day_Depth", fogDay),
            FallbackMap.f(base + "Land_Fog_Night_Depth", fogNight),
            FallbackMap.f(base + "Wind_Speed", wind),
            FallbackMap.f(base + "Clouds_Maximum_Percent", cloudsMax),
            FallbackMap.f(base + "Transition_Delta", delta),
            FallbackMap.f(base + "Glare_View", glare),
            true,
            FallbackMap.f(base + "Rain_Diameter", diameter),
            FallbackMap.f(base + "Rain_Height_Min", minH),
            FallbackMap.f(base + "Rain_Height_Max", maxH),
            FallbackMap.f(base + "Rain_Threshold", threshold),
            FallbackMap.f(base + "Rain_Entrance_Speed", entrance),
            (int) FallbackMap.f(base + "Max_Raindrops", maxDrops),
            FallbackMap.f(base + "Thunder_Frequency", thunderFreq),
            FallbackMap.f(base + "Thunder_Threshold", thunderThreshold),
            FallbackMap.f(base + "Flash_Decrement", flashDec),
            thunderSounds);
    }

    private static Row load(String name, int[][] defaults, float fogDay, float fogNight,
                            float wind, float cloudsMax, float delta, float glare) {
        float[][][] colors = new float[4][4][];
        int k = 0;
        for (int channel = 0; channel < 4; channel++) {
            for (int phase = 0; phase < 4; phase++) {
                int[] d = defaults[k++];
                colors[channel][phase] = FallbackMap.color256(
                    "Weather_" + name + "_" + CHANNELS[channel] + "_" + PHASES[phase] + "_Color",
                    rgb(d[0], d[1], d[2]));
            }
        }
        float fogDepthDay = FallbackMap.f("Weather_" + name + "_Land_Fog_Day_Depth", fogDay);
        float fogDepthNight = FallbackMap.f("Weather_" + name + "_Land_Fog_Night_Depth", fogNight);
        float windSpeed = FallbackMap.f("Weather_" + name + "_Wind_Speed", wind);
        float cloudsMaximum = FallbackMap.f("Weather_" + name + "_Clouds_Maximum_Percent", cloudsMax);
        float transitionDelta = FallbackMap.f("Weather_" + name + "_Transition_Delta", delta);
        float glareView = FallbackMap.f("Weather_" + name + "_Glare_View", glare);
        return new Row(colors, fogDepthDay, fogDepthNight, windSpeed, cloudsMaximum,
            transitionDelta, glareView);
    }

    private static float[] rgb(int r, int g, int b) {
        return new float[] {r / 255f, g / 255f, b / 255f};
    }
}
