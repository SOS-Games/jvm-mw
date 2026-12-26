package io.github.jvmmw.render;

import io.github.jvmmw.fallback.FallbackMap;

/**
 * Per-weather sampled colours and scalars
 * (apps/openmw/mwworld/weather.cpp:150-218 ctor keys @ f4bec41;
 * defaults files/openmw.cfg Weather blocks @ f4bec41). All ten rows
 * ship: batch next30 added Overcast, Rain, and Thunderstorm; slice E
 * adds Cloudy, Foggy, Ashstorm, Blight, Snow, and Blizzard.
 * <p>
 * DIFFERS (fog depth): upstream Clear Land_Fog depths are .69, which
 * at this game's default 7168 view distance would fog from ~2200
 * units and change the shipped Clear look, so the Clear row carries
 * 0 here (exterior fog stays off in Clear, as before). Overcast
 * carries the upstream .70.
 * <p>
 * DIFFERS (Ashstorm/Blight defaults): files/openmw.cfg @ f4bec41
 * carries no Ashstorm or Blight block, so their defaults are
 * transcribed from the vanilla Morrowind.ini [Weather Ashstorm] /
 * [Weather Blight] sections the fallback import reads
 * (Weather ctor keys weather.cpp:150-191). The same fallback keys
 * still override them when a cfg supplies values.
 * <p>
 * DIFFERS (Snow precip): upstream Snow spawns the snow.nif particle
 * system (settings-default.cfg weathersnow) and leaves the Rain
 * effect empty (weather.cpp:184). Here Snow reuses the RainEmitter
 * streaks with the Snow_* diameter/height/count keys at
 * Weather_Snow_Gravity_Scale (files/openmw.cfg:262 @ f4bec41), the
 * small clean extension slice E allows. Ashstorm, Blight, and
 * Blizzard record their particleEffect model (weather.cpp:664-667)
 * and spawn through WeatherParticles (pooled billboards; true NIF
 * emitter playback awaits parser support, rates are provisional).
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
        /** Ambient loop SOUN id (weather.cpp:204-218 @ f4bec41); "" = silent. */
        public final String ambientLoopSoundId;
        /** Rain loop SOUN id (weather.cpp:204-218 @ f4bec41); "" = silent. */
        public final String rainLoopSoundId;
        /** Weather_&lt;Name&gt;_Cloud_Texture (weather.cpp:150); "" on hand-built stubs. */
        public final String cloudTexture;
        /** Weather_&lt;Name&gt;_Cloud_Speed (weather.cpp:173); 0 on hand-built stubs. */
        public final float cloudSpeed;
        /**
         * Particle-effect model (weather.cpp:664-667: ashcloud,
         * blightcloud, snow, blizzard NIFs); "" where upstream spawns
         * none. Recorded only: spawning these NIF systems is deferred.
         */
        public final String particleEffect;
        /**
         * Fall-speed scale on the shared precip gravity: 1 for rain,
         * Weather_Snow_Gravity_Scale (.1) for Snow.
         */
        public final float precipGravityScale;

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
            this(colors, fogDepthDay, fogDepthNight, windSpeed, cloudsMax, transitionDelta, glareView,
                    usingPrecip, rainDiameter, rainMinHeight, rainMaxHeight,
                    rainThreshold, rainEntranceSpeed, maxRaindrops,
                    thunderFrequency, thunderThreshold, flashDecrement, thunderSoundIds,
                    "", 0f, "", 1f, "", "");
        }

        public Row(float[][][] colors, float fogDepthDay, float fogDepthNight, float windSpeed,
                   float cloudsMax, float transitionDelta, float glareView,
                   boolean usingPrecip, float rainDiameter, float rainMinHeight, float rainMaxHeight,
                   float rainThreshold, float rainEntranceSpeed, int maxRaindrops,
                   float thunderFrequency, float thunderThreshold, float flashDecrement,
                   String[] thunderSoundIds, String cloudTexture, float cloudSpeed,
                   String particleEffect, float precipGravityScale,
                   String ambientLoopSoundId, String rainLoopSoundId) {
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
            this.cloudTexture = cloudTexture == null ? "" : cloudTexture;
            this.cloudSpeed = cloudSpeed;
            this.particleEffect = particleEffect == null ? "" : particleEffect;
            this.precipGravityScale = precipGravityScale;
            this.ambientLoopSoundId = ambientLoopSoundId == null ? "" : ambientLoopSoundId;
            this.rainLoopSoundId = rainLoopSoundId == null ? "" : rainLoopSoundId;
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
            0f, 0f, 0.1f, 1.0f, 0.015f, 1f, 1.25f, "Tx_Sky_Clear.dds", "");
        rows[WeatherState.OVERCAST] = load("Overcast",
            new int[][] {
                {91, 99, 106}, {143, 146, 149}, {108, 115, 121}, {19, 22, 25},
                {91, 99, 106}, {143, 146, 149}, {108, 115, 121}, {19, 22, 25},
                {84, 88, 92}, {93, 96, 105}, {83, 77, 75}, {57, 60, 66},
                {87, 125, 163}, {163, 169, 183}, {85, 103, 157}, {32, 54, 100}},
            0.70f, 0.70f, 0.2f, 1.0f, 0.015f, 0f, 1.5f, "Tx_Sky_Overcast.dds", "");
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
            0f, 0f, 0f, new String[0],
            "Rain_Diameter", "Rain_Height_Min", "Rain_Height_Max", "Rain_Threshold",
            "Rain_Entrance_Speed", "Max_Raindrops",
            2f, "Tx_Sky_Rainy.dds", "", 1f);
        rows[WeatherState.THUNDERSTORM] = loadPrecip("Thunderstorm",
            new int[][] {
                {35, 36, 39}, {97, 104, 115}, {35, 36, 39}, {19, 20, 22},
                {70, 74, 85}, {97, 104, 115}, {70, 74, 85}, {19, 20, 22},
                {54, 54, 54}, {90, 90, 90}, {54, 54, 54}, {49, 51, 54},
                {91, 99, 122}, {138, 144, 155}, {96, 101, 117}, {55, 76, 110}},
            1f, 1.15f, 0.5f, 0.66f, 0.030f, 0f,
            600f, 200f, 700f, 0.6f, 5f, 650,
            0.4f, 0.6f, 4f, new String[] {"Thunder0", "Thunder1", "Thunder2", "Thunder3"},
            "Rain_Diameter", "Rain_Height_Min", "Rain_Height_Max", "Rain_Threshold",
            "Rain_Entrance_Speed", "Max_Raindrops",
            3f, "Tx_Sky_Thunder.dds", "", 1f);
        // Slice E (files/openmw.cfg Cloudy/Foggy blocks @ f4bec41):
        // Cloudy fog .72, glare 1, cloud speed 2; Foggy fog 1.0/1.9,
        // wind 0, glare .25.
        rows[WeatherState.CLOUDY] = load("Cloudy",
            new int[][] {
                {126, 158, 173}, {117, 160, 215}, {111, 114, 159}, {9, 10, 11},
                {255, 207, 149}, {245, 235, 224}, {255, 155, 106}, {9, 10, 11},
                {66, 74, 87}, {137, 145, 160}, {71, 80, 92}, {32, 39, 54},
                {241, 177, 99}, {255, 236, 221}, {255, 89, 0}, {77, 91, 124}},
            0.72f, 0.72f, 0.2f, 1.0f, 0.015f, 1f, 2f, "Tx_Sky_Cloudy.dds", "");
        rows[WeatherState.FOGGY] = load("Foggy",
            new int[][] {
                {197, 190, 180}, {184, 211, 228}, {142, 159, 176}, {18, 23, 28},
                {173, 164, 148}, {150, 187, 209}, {113, 135, 157}, {19, 24, 29},
                {48, 43, 37}, {92, 109, 120}, {29, 53, 76}, {28, 33, 39},
                {177, 162, 137}, {111, 131, 151}, {125, 157, 189}, {81, 100, 119}},
            1.0f, 1.9f, 0f, 1.0f, 0.015f, 0.25f, 1.25f, "Tx_Sky_Foggy.dds", "");
        // Slice E (Morrowind.ini [Weather Ashstorm]/[Weather Blight];
        // files/openmw.cfg @ f4bec41 has no blocks for either):
        // Ashstorm delta .035, wind .8, cloud speed 7, red-brown day
        // fog 124,73,58; Blight delta .040, wind .9, speed 9, fog day
        // 128,19,19. Particle NIFs recorded, spawning deferred (see
        // class javadoc).
        rows[WeatherState.ASHSTORM] = load("Ashstorm",
            new int[][] {
                {91, 56, 51}, {124, 73, 58}, {106, 55, 40}, {20, 21, 22},
                {91, 56, 51}, {124, 73, 58}, {106, 55, 40}, {20, 21, 22},
                {54, 42, 37}, {75, 49, 41}, {48, 39, 35}, {36, 42, 49},
                {184, 91, 71}, {228, 139, 114}, {185, 86, 57}, {54, 66, 74}},
            1.1f, 1.2f, 0.8f, 1.0f, 0.035f, 0f, 7f, "Tx_Sky_Ashstorm.dds", "meshes/ashcloud.nif");
        rows[WeatherState.BLIGHT] = load("Blight",
            new int[][] {
                {90, 35, 35}, {90, 35, 35}, {92, 33, 33}, {44, 14, 14},
                {90, 35, 35}, {128, 19, 19}, {92, 33, 33}, {44, 14, 14},
                {61, 40, 40}, {79, 54, 54}, {61, 40, 40}, {56, 58, 62},
                {180, 78, 78}, {224, 84, 84}, {180, 78, 78}, {61, 91, 143}},
            1.1f, 1.2f, 0.9f, 1.0f, 0.040f, 0f, 9f, "Tx_Sky_Blight.dds", "meshes/blightcloud.nif");
        // Slice E (files/openmw.cfg Snow/Blizzard blocks @ f4bec41):
        // Snow reuses the precip streaks on the Snow_* keys at gravity
        // scale .1 (see class javadoc); Blizzard fog 2.8/3.0, delta
        // .030, wind .9, cloud speed 7.5, particle NIF recorded only.
        rows[WeatherState.SNOW] = loadPrecip("Snow",
            new int[][] {
                {106, 91, 91}, {153, 158, 166}, {96, 115, 134}, {31, 35, 39},
                {106, 91, 91}, {153, 158, 166}, {96, 115, 134}, {31, 35, 39},
                {92, 84, 84}, {93, 96, 105}, {70, 79, 87}, {49, 58, 68},
                {141, 109, 109}, {163, 169, 183}, {101, 121, 141}, {55, 66, 77}},
            1.0f, 1.2f, 0f, 1.0f, 0.015f, 0f,
            800f, 400f, 700f, 0.5f, 6f, 750,
            0f, 0f, 0f, new String[0],
            "Snow_Diameter", "Snow_Height_Min", "Snow_Height_Max", "Snow_Threshold",
            "Snow_Entrance_Speed", "Max_Snowflakes",
            1.5f, "Tx_Sky_Snow.dds", "meshes/snow.nif",
            FallbackMap.f("Weather_Snow_Gravity_Scale", 0.1f));
        rows[WeatherState.BLIZZARD] = load("Blizzard",
            new int[][] {
                {91, 99, 106}, {121, 133, 145}, {108, 115, 121}, {27, 29, 31},
                {91, 99, 106}, {121, 133, 145}, {108, 115, 121}, {21, 24, 28},
                {84, 88, 92}, {93, 96, 105}, {83, 77, 75}, {53, 62, 70},
                {114, 128, 146}, {163, 169, 183}, {106, 114, 136}, {57, 66, 74}},
            2.8f, 3.0f, 0.9f, 1.0f, 0.030f, 0f, 7.5f, "Tx_Sky_Blizzard.dds", "meshes/blizzard.nif");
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
                                  String[] thunderSounds,
                                  String diameterKey, String minHeightKey, String maxHeightKey,
                                  String thresholdKey, String entranceKey, String maxKey,
                                  float cloudSpeed, String cloudTexture, String particleEffect,
                                  float gravityScale) {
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
            FallbackMap.f(base + diameterKey, diameter),
            FallbackMap.f(base + minHeightKey, minH),
            FallbackMap.f(base + maxHeightKey, maxH),
            FallbackMap.f(base + thresholdKey, threshold),
            FallbackMap.f(base + entranceKey, entrance),
            (int) FallbackMap.f(base + maxKey, maxDrops),
            FallbackMap.f(base + "Thunder_Frequency", thunderFreq),
            FallbackMap.f(base + "Thunder_Threshold", thunderThreshold),
            FallbackMap.f(base + "Flash_Decrement", flashDec),
            thunderSounds,
            cloudTextureOf(name, cloudTexture),
            FallbackMap.f(base + "Cloud_Speed", cloudSpeed),
            particleEffect,
            gravityScale,
            loopIdsOf(name, true).ambientId(),
            loopIdsOf(name, true).rainId());
    }

    private static Row load(String name, int[][] defaults, float fogDay, float fogNight,
                            float wind, float cloudsMax, float delta, float glare,
                            float cloudSpeed, String cloudTexture, String particleEffect) {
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
            transitionDelta, glareView,
            false, 0f, 0f, 0f, 0f, 0f, 0,
            0f, 0f, 0f, new String[0],
            cloudTextureOf(name, cloudTexture),
            FallbackMap.f("Weather_" + name + "_Cloud_Speed", cloudSpeed),
            particleEffect, 1f,
            loopIdsOf(name, false).ambientId(),
            loopIdsOf(name, false).rainId());
    }

    /** Ambient/rain loop ids for a weather (weather.cpp:204-218 @ f4bec41). */
    private static io.github.jvmmw.esm.AmbientMixRules.LoopIds loopIdsOf(String name,
            boolean usingPrecip) {
        java.util.Map<String, String> map = FallbackMap.shared().getNonNumericFallbackMap();
        return io.github.jvmmw.esm.AmbientMixRules.normalizeLoopIds(
            map.get("Weather_" + name + "_Ambient_Loop_Sound_ID"),
            map.get("Weather_" + name + "_Rain_Loop_Sound_ID"),
            usingPrecip);
    }

    /** Cloud texture name for a weather (weather.cpp:150), cfg value over the shipped default. */
    private static String cloudTextureOf(String name, String dflt) {
        String value = FallbackMap.shared().getNonNumericFallbackMap()
            .get("Weather_" + name + "_Cloud_Texture");
        return value != null && !value.isEmpty() ? value : dflt;
    }

    private static float[] rgb(int r, int g, int b) {
        return new float[] {r / 255f, g / 255f, b / 255f};
    }
}
