package io.github.jvmmw.debug;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/**
 * Viewer knobs you can flip while testing. Add a public static here, then
 * read it from the code that needs it. Override without a rebuild:
 * jvmmw.debug.NAME in gitignored local.properties, -Djvmmw.debug.NAME, or
 * env JVMMW_DEBUG_NAME (dots to underscores).
 *
 * Dump / F4 list these. Vanilla wander is speed 1, turn 900, radius 0 and
 * node radius 0 (ESM AI_W), frequency 1. The same names are on the engine
 * console (debug.vars). That listing does not change this text or the F4 line.
 */
public final class DebugVars {
    /**
     * Wander move speed. 1 is the walk clip's own stride (feet match the
     * ground). 3 is a fast walk, not a 3× moonwalk.
     */
    public static final float wanderSpeed = f("wanderSpeed", 3f);

    /**
     * Creature wander move speed. Same units as wanderSpeed. NPCs keep
     * wanderSpeed.
     */
    public static final float creaWanderSpeed = f("creaWanderSpeed", 9f);

    /**
     * Pivot degrees per second. OpenMW is 900. Does not follow wanderSpeed.
     */
    public static final float wanderTurn = f("wanderTurn", 270f);

    /** TES-unit cap from spawn for random (no-grid) dests. 0 uses ESM AI_W. */
    public static final float wanderRadius = f("wanderRadius", 900f);

    /** TES-unit hop cap from where they stand now, for pathgrid dests. 0 uses ESM AI_W. */
    public static final float nodeWanderRadius = f("nodeWanderRadius", 900f);

    /** How often they pick a new point. 1 is a 2–5 s pause; 2 is twice as often. */
    public static final float wanderFrequency = f("wanderFrequency", 5f);

    /**
     * Seconds an idle2–idle9 clip may play. 0 plays it through to the end.
     */
    public static final float idleDuration = f("idleDuration", 2f);

    /**
     * GPU pass timers. Off, so the harbor is not waiting on timer queries.
     * Set jvmmw.debug.gpuTimers to 1 to turn them on.
     */
    public static boolean gpuTimers = b("gpuTimers", false);

    /**
     * Exterior view distance in TES units: fog end, non-terrain cull distance,
     * and far ring radius derive from it. Applies on the next cell load.
     */
    public static float exteriorViewDistance = f("exteriorViewDistance", 7168f);

    /**
     * Distant-fog mode (OpenMW [Fog] use distant fog, default false,
     * files/settings-default.cfg @ f4bec41): land fog range comes from
     * the distant settings below instead of the view distance.
     */
    public static boolean useDistantFog = b("useDistantFog", false);
    /** Distant land fog start (settings-default 16384 @ f4bec41). */
    public static float distantLandFogStart = f("distantLandFogStart", 16384f);
    /** Distant land fog end (settings-default 40960 @ f4bec41). */
    public static float distantLandFogEnd = f("distantLandFogEnd", 40960f);

    /**
     * Texture anisotropy (OpenMW [General] anisotropy, default 4,
     * clamped 0..16 upstream; files/settings-default.cfg @ f4bec41).
     * Applied at texture upload in LwjglTextureBackend.
     */
    public static float textureAnisotropy = f("textureAnisotropy", 4f);

    /**
     * MSAA samples for the scene target (OpenMW [General] antialiasing,
     * default 0 upstream; files/settings-default.cfg:645 @ f4bec41).
     * On by default here (4). Accepted steps are 0/1/2/4/8 with 0 or 1
     * off; other values snap down at use in ForwardRenderer. Live: the
     * scene target is recreated when the effective count changes.
     */
    public static int msaa = i("msaa", 4);

    /**
     * Screen-space ambient occlusion on/off. On by default: an opaque
     * normal+depth prepass feeds a 16-tap hemisphere SSAO pass whose
     * result multiplies the scene color at present. Off keeps the plain
     * MSAA-resolving blit. Any SSAO target/program failure also falls
     * back to that blit (see ForwardRenderer).
     */
    public static boolean ssao = b("ssao", true);

    /** SSAO sample radius in TES units (SsaoRules.DEFAULT_RADIUS). Live. */
    public static float ssaoRadius = f("ssaoRadius", io.github.jvmmw.render.SsaoRules.DEFAULT_RADIUS);

    /** SSAO strength, 0..2 (SsaoRules.DEFAULT_STRENGTH). Live. */
    public static float ssaoStrength = f("ssaoStrength", io.github.jvmmw.render.SsaoRules.DEFAULT_STRENGTH);

    /** SSAO radius ceiling in TES units (menu "ssao radius max"). Live. */
    public static float ssaoRadiusMax = f("ssaoRadiusMax", io.github.jvmmw.render.SsaoRules.MAX_RADIUS);

    /** SSAO strength ceiling (menu "ssao strength max"). Live. */
    public static float ssaoStrengthMax = f("ssaoStrengthMax", io.github.jvmmw.render.SsaoRules.MAX_STRENGTH);

    /** SSAO depth-comparison bias growth per unit of distance: tap bias = 2 + centerDist x ssaoBiasK. Higher values make distant taps register more (and flat-ground self-shadowing likelier). Live. */
    public static float ssaoBiasK = f("ssaoBiasK", 0.002f);

    /** SSAO reach multiplier (menu "ssao fade"): taps extend ssaoRadius x ssaoFade into the scene, full credit within one radius, easing to zero at the reach. Live. */
    public static float ssaoFade = f("ssaoFade", io.github.jvmmw.render.SsaoRules.DEFAULT_FADE);

    /** White-background test mode: flat white world + fog off, isolating AO darkening. Live. */
    public static boolean whiteBackground = b("whiteBackground", false);

    /** With whiteBackground: shade by shadow factor alone (white lit, grey shadowed) instead of flat white. Live. */
    public static boolean whiteShadows = b("whiteShadows", false);

    /**
     * Bloom post pass on/off. On by default like ssao/msaa: a half-res
     * bright-pass plus separable blur adds glow at present (upstream's
     * post stack runs the same shape as files/data/shaders/
     * bloomlinear.omwfx @ f4bec41; this LDR port adapts it in
     * ForwardRenderer). Off keeps the plain present. Any bloom
     * target/program failure also falls back (see ForwardRenderer).
     */
    public static boolean bloom = b("bloom", true);

    /** Bloom mean-luminance threshold, 0..1 (BloomRules.DEFAULT_THRESHOLD). Live. */
    public static float bloomThreshold = f("bloomThreshold", io.github.jvmmw.render.BloomRules.DEFAULT_THRESHOLD);

    /** Bloom add strength, 0..1 (BloomRules.DEFAULT_STRENGTH). Live. */
    public static float bloomStrength = f("bloomStrength", io.github.jvmmw.render.BloomRules.DEFAULT_STRENGTH);

    /** Bloom luma clamp, 0..1 (BloomRules.DEFAULT_CLAMP). Live. */
    public static float bloomClamp = f("bloomClamp", io.github.jvmmw.render.BloomRules.DEFAULT_CLAMP);

    /**
     * Eye adaptation (auto-exposure) on/off. On by default like
     * ssao/bloom: a 16x16 tile luminance reduction of the resolved
     * scene color steers a smoothed exposure multiplier applied at
     * present (composite shader exposure uniform, or a multiply
     * pass on the blit path; see ForwardRenderer). Upstream runs
     * the same adaptation in its HDR post stack (luminancecalculator
     * .cpp, auto exposure speed default 0.9, settings-default.cfg:
     * 1276-1277 @ f4bec41) but leaves post-processing off by
     * default; this LDR port follows the ssao/bloom precedent of
     * on-by-default post passes. Any eye-adaptation target/program
     * failure also falls back to exposure 1.0 (plain present).
     */
    public static boolean eyeAdaptation = b("eyeAdaptation", true);

    /** Adaptation speed per second, attack and release (EyeAdaptationRules.DEFAULT_SPEED). Live. */
    public static float eyeAdaptationSpeed = f("eyeAdaptationSpeed", io.github.jvmmw.render.EyeAdaptationRules.DEFAULT_SPEED);

    /** Exposure curve strength, 0..1 (EyeAdaptationRules.DEFAULT_STRENGTH). Live. */
    public static float eyeAdaptationStrength = f("eyeAdaptationStrength", io.github.jvmmw.render.EyeAdaptationRules.DEFAULT_STRENGTH);

    /** Key luminance the curve steers toward (EyeAdaptationRules.DEFAULT_KEY_LUMINANCE). Live. */
    public static float eyeAdaptationKey = f("eyeAdaptationKey", io.github.jvmmw.render.EyeAdaptationRules.DEFAULT_KEY_LUMINANCE);

    /** Dimmest exposure limit (EyeAdaptationRules.DEFAULT_MIN_EXPOSURE). Live. */
    public static float eyeExposureMin = f("eyeExposureMin", io.github.jvmmw.render.EyeAdaptationRules.DEFAULT_MIN_EXPOSURE);

    /** Brightest exposure limit (EyeAdaptationRules.DEFAULT_MAX_EXPOSURE). Live. */
    public static float eyeExposureMax = f("eyeExposureMax", io.github.jvmmw.render.EyeAdaptationRules.DEFAULT_MAX_EXPOSURE);

    /**
     * First-person depth-cleared pass on/off. On by default: FP-avatar
     * meshes leave the main pool and draw after the alpha pass into the
     * scene target with depth cleared and their own FOV, so hands and
     * weapons never clip walls (FBO_FirstPerson, postprocessor.cpp:
     * 495-534 @ f4bec41). Off keeps the old main-pool draw exactly.
     */
    public static boolean firstPersonPass = b("firstPersonPass", true);

    /**
     * First-person field of view in degrees (settings-default.cfg:27
     * @ f4bec41, default 60, separate from the main FOV). Clamped via
     * FirstPersonRules at write and at use. Live.
     */
    public static float firstPersonFov = f("firstPersonFov", io.github.jvmmw.render.FirstPersonRules.DEFAULT_FOV);

    /**
     * Rain ripple detail 0..2 ([Water] rain ripple detail,
     * water.hpp:25 @ f4bec41, settings-default.cfg:676-678 default 1).
     * Detail 2 adds the dense extra shader layers. Clamped at write
     * and at upload. Live.
     */
    public static int rainRippleDetail = i("rainRippleDetail", 1);

    /**
     * Simple-water fallback on/off ([Water] shader, settings-default.
     * cfg:664-665 @ f4bec41; water.hpp:21 @ f4bec41). Upstream the
     * default false means simple water; this port inverts it because
     * its only water is the full WATER_FRAG shader, so off (default,
     * sysprop jvmmw.debug.simpleWater) keeps that shader exactly and
     * on draws a flat unlit transparent plane (Water_World_Alpha 0.75,
     * files/openmw.cfg:37 @ f4bec41). No SettingsCatalog entry yet;
     * this DebugVars lever is the setting. Live at drawWater.
     */
    public static boolean simpleWater = b("simpleWater", false);

    /** Land isolation for renderer debugging: draw only terrain-pass meshes. */
    public static boolean landOnly = b("landOnly", false);
    /** Land isolation: draw only coarse (stride-4) terrain meshes. */
    public static boolean landCoarseOnly = b("landCoarseOnly", false);
    /** Land isolation: draw only full-detail terrain meshes. */
    public static boolean landFullOnly = b("landFullOnly", false);
    /** Land isolation: skip additive merged terrain chunks. */
    public static boolean landNoAdditive = b("landNoAdditive", false);
    /** Land isolation: only this tile grid X draws terrain (99999 = off). */
    public static int landTileGx = i("landTileGx", 99999);
    /** Land isolation: only this tile grid Y draws terrain (99999 = off). */
    public static int landTileGy = i("landTileGy", 99999);
    /** Shot mode: also dump reflection/refraction/shadow targets to build/target-*.png. */
    public static boolean dumpTargets = b("dumpTargets", false);
    /** Shot mode: dump the scene target after each main pass to build/step-*.png. */
    public static boolean dumpSteps = b("dumpSteps", false);
    /** Shot mode: refId to auto-trace with RenderInspectProbe (render.inspect). */
    public static String inspectRef = value("inspectRef");
    /** Shot mode: log the landTileGx/landTileGy tile mesh dump at frame dump. */
    public static boolean landDump = b("landDump", false);
    /** Shot mode: open the inventory pane before the frame capture. */
    public static boolean shotInventory = b("shotInventory", false);

    /**
     * Water-reflection range in TES units: land tiles farther than this
     * from the eye are skipped in the mirror pass (half-res + wavy normal
     * map hides them). The main view is unaffected. Raise toward
     * {@link #exteriorViewDistance} for exact far-shore reflections.
     */
    public static float reflectionDistance = f("reflectionDistance", 49152f);

    /** Water reflection detail tier 0..5 (settings-default.cfg:674 @ f4bec41);
     *  groundcover enters the mirror at 5. Default 2 matches upstream. */
    public static int reflectionDetail = i("reflectionDetail",
        io.github.jvmmw.render.GrassReflectionRules.DEFAULT_REFLECTION_DETAIL);

    /**
     * Horizon culling inside the water reflection (docs/fps-improvement.md
     * lever 5): meshes hidden behind a ridge from the real eye also skip
     * the mirror pass (ReflectionHorizonRules). Off by default, so the
     * reflection walk is unchanged until a GL shot check enables it.
     */
    public static boolean reflectionHorizon = b("reflectionHorizon", false);

    /**
     * Quarter-resolution water reflection (docs/fps-improvement.md
     * lever 2): the mirror target is window/4 instead of window/2
     * (ReflectionSizeRules). Off by default, so the target is exactly
     * the pre-lever half size until a GL shot check enables it.
     */
    public static boolean reflectionQuarter = b("reflectionQuarter", false);

    /**
     * Alternate-frame water reflection (docs/fps-improvement.md
     * lever 2, second option): render the mirror on even frames only
     * and reuse the previous target on odd frames
     * (ReflectionCadenceRules). Size changes (window resize or
     * {@link #reflectionQuarter} toggle) and water-state changes
     * force a fresh render. Off by default, so the mirror renders
     * every frame the water is visible exactly as before, until a
     * GL shot check enables it. No upstream counterpart @ f4bec41:
     * upstream renders its reflection every visible frame
     * (water.cpp:809-816), so this is a perf option, no parity claim.
     */
    public static boolean reflectionAlternateFrame = b("reflectionAlternateFrame", false);

    /**
     * Debug weather force (batch next30): -1 = auto (Clear until the
     * weather system rolls its own), otherwise a weather index
     * (0 Clear, 3 Overcast) queued through the normal transition.
     */
    public static int weatherForce = i("weatherForce", -1);

    /**
     * Groundcover (grass from plugin files) on/off. Off by default
     * (Groundcover/enabled, settings-default.cfg:1155-1180 @ f4bec41).
     * Read at store build on cell load; toggling takes effect on the
     * next exterior load.
     */
    public static boolean groundcover = b("groundcover", false);

    /** Groundcover density 0..1 (Groundcover/density @ f4bec41). Applied when the store builds. */
    public static float groundcoverDensity = f("groundcoverDensity", 1f);

    /**
     * Groundcover rendering distance in TES units, no upper clamp
     * (Groundcover/rendering distance @ f4bec41). Read live per frame.
     */
    public static float groundcoverRenderingDistance = f("groundcoverRenderingDistance", 6144f);

    /** Groundcover stomp mode 0..2 (categories/groundcover.hpp:24-26 @ f4bec41); 0 = off. */
    public static int groundcoverStompMode = i("groundcoverStompMode", 0);

    /** Groundcover stomp intensity 0..2 (categories/groundcover.hpp:24-26 @ f4bec41). */
    public static int groundcoverStompIntensity = i("groundcoverStompIntensity", 0);

    /**
     * Script-driven object motion (Move/Rotate) freeze for A/B checks
     * (batch next26; docs/kinematic-objects.md promise). Off = scripts
     * still run but Move/Rotate application is skipped. No upstream
     * setting exists; debug-only, never saved.
     */
    public static boolean kinematic = b("kinematic", true);

    /** Sun shadow pass on/off. Off keeps the plain pre-shadow programs. */
    public static boolean shadows = b("shadows", true);

    /** Player mercantile for barter prices until a stats system exists. */
    public static float mercantile = f("mercantile", 0f);

    /** Merchant gold override for tuning tests. Negative: use the record pool. */
    public static float merchantGold = f("merchantGold", -1f);

    /** Activation-distance override (worldimp.cpp:883-891 @ f4bec41).
     *  -1/absent: GMST iMaxActivateDist; >= 0 wins (0 = nothing in range). */
    public static float activateDist = f("activateDist", -1f);

    /** Shadow camera half-size in TES units, centered on the eye. */
    public static float shadowBoxHalf = f("shadowBoxHalf", 2500f);

    /** Depth bias for shadow sampling. */
    public static float shadowBias = f("shadowBias", 0.0008f);

    /** Normal-direction bias in TES units for shadow sampling. */
    public static float shadowNormalBias = f("shadowNormalBias", 3f);

    /** Region music on/off. */
    public static boolean music = b("music", true);

    /** Music gain, 0 to 1. Default is 30% of the old 0.8. */
    public static float musicVolume = f("musicVolume", 0.24f);

    /** GUI scaling factor user value, 0.5 to 8 (windowmanagerimp.cpp:207-212). */
    public static float guiScale = f("guiScale", 1f);

    /** In-game HUD (bars and crosshair) on/off. */
    public static boolean hud = b("hud", true);

    /** Debug windows (top-left JVM-MW panel, top-right perf stats) shown. The FPS readout stays visible either way. */
    public static boolean debugWindows = b("debugWindows", false);

    /** E on a person opens dialogue. Off logs AI packages again (old behavior). */
    public static boolean dialogue = b("dialogue", true);

    /** Crime system (bounty, witness memory, guard arrest, jail) on/off. Off records nothing. */
    public static boolean crime = b("crime", true);

    /** Lua mod runtime on/off. Off skips Lua host init entirely. Development
     * default is off while other systems land; Lua work resumes after.
     * Set jvmmw.debug.lua=1 to re-enable. */
    public static boolean lua = b("lua", false);

    /** Heavy per-call Lua profiler hook on/off (lua.profile rows). Default off. */
    public static boolean luaProfile = b("luaProfile", false);

    /** Spell-hit particle bursts on/off. Off hides bursts; glow flashes stay. */
    public static boolean particles = b("particles", true);

    /** GPU skinning for NPC/player bodies on/off. Off keeps the CPU Skinning.apply path. */
    public static boolean gpuSkinning = b("gpuSkinning", true);

    /** CPU precipitation occlusion (rain/storm spawn roof+terrain test) on/off. */
    public static boolean precipOcclusion = b("precipOcclusion", true);

    /** Sunglare flash and sun visibility queries on/off. */
    public static boolean sunglare = b("sunglare", true);

    /**
     * Better Balanced Combat mode (Nexus 46596): every swing connects
     * unless blocked, +20 Speed as a stat only (walk speed does not
     * scale with it any more; see {@code travelMode} for fast travel),
     * player Strength rises 1 per 5 weapon skill (cap 20), actors gain
     * 10 Strength, and fatigue and magicka regen 1 point per second.
     */
    public static boolean balancedCombat = b("balancedCombat", true);

    /**
     * Harmful effect-instance ticks land (phase 84). Off blocks
     * damage application only: instances still tick and expire,
     * and healing kinds still apply, so healing stays testable
     * with combat damage off. Casts still pay and roll.
     */
    public static boolean combat = b("combat", true);

    /**
     * Dev travel mode: fast player movement for crossing the map while
     * testing. Off keeps normal walking pace, close to NPC speed.
     * Set jvmmw.debug.travelMode to 1 to turn it on.
     */
    public static boolean travelMode = b("travelMode", false);

    /**
     * Testing shortcut: skip the menu and create-new-character screens
     * and spawn at the Seyda Neen arrival in the square. Off keeps the
     * normal new-game flow. Takes effect at boot; set
     * jvmmw.debug.quickSquare to 1 to turn it on.
     */
    public static boolean quickSquare = b("quickSquare", false);

    /**
     * Read-only save mode: every save write (manual save, quicksave,
     * autosave on wait/rest, overwrite, delete) is refused with an
     * error, while loads keep working. Use while testing a save file
     * that must not change. Set jvmmw.debug.noSaveWrites to 1.
     */
    public static boolean noSaveWrites = b("noSaveWrites", false);

    /**
     * Path to an OpenMW {@code .omwsave} file to convert and load at
     * boot instead of the chargen screens (read-only on the source
     * file; pair with noSaveWrites to keep every save untouched).
     * Empty keeps the normal boot. Takes effect at boot; set
     * jvmmw.debug.loadOmwSave to the file path.
     */
    public static String loadOmwSave = value("loadOmwSave");

    /**
     * Item id issued into the player inventory at spawn (carry only, not
     * worn), for testing a weapon type without finding one in the world.
     * Unset: nothing extra spawns.
     */
    public static String startItem = value("startItem");

    /**
     * Seed one weapon of every type (0..13) into the player inventory at
     * spawn, carry only. Picks the first object id per type in sorted
     * order, which may come from a mod. For swing-animation testing.
     */
    public static boolean startAllWeapons = b("startAllWeapons", false);

    /**
     * Bow/crossbow draw and cooldown speed multiplier (1 = vanilla). Test
     * aid: 10 draws and re-fires ten times faster at full strength.
     */
    public static float rangedSpeedMult = f("rangedSpeedMult", 1f);

    /**
     * Bisect switches from the vanishing-skin hunt (root cause was posing
     * stranding rigid pieces at the origin; all off by default now).
     * noCull draws every mesh in surviving chunks; noDepth forces the
     * depth func always; noCullFace disables back-face culling;
     * bodiesOnTop lets body skins always pass the depth test.
     */
    public static boolean noCull = b("noCull", false);
    public static boolean noDepth = b("noDepth", false);
    public static boolean noCullFace = b("noCullFace", false);
    public static boolean bodiesOnTop = b("bodiesOnTop", false);

    /**
     * Extra F3 dump diagnostics: hostile list, every actor, unregistered
     * roots, and GL error passes. Off by default; set
     * jvmmw.debug.dumpDiagnostics to 1 to bring them back.
     */
    public static boolean dumpDiagnostics = b("dumpDiagnostics", false);

    /** Ambient loop gain, 0 to 1. Default is 30% of the old 0.4. */
    public static float ambientVolume = f("ambientVolume", 0.12f);

    private static boolean engineRegistered;
    private static Properties localProps;

    static {
        registerEngine();
    }

    /** Idempotent. DebugCli and class init both call this. */
    static void registerEngine() {
        if (engineRegistered) {
            return;
        }
        io.github.sosgames.engine.core.DebugVars shared = io.github.sosgames.engine.core.DebugVars.shared();
        shared.register("wanderSpeed", () -> Float.toString(wanderSpeed), null);
        shared.register("creaWanderSpeed", () -> Float.toString(creaWanderSpeed), null);
        shared.register("wanderTurn", () -> Float.toString(wanderTurn), null);
        shared.register("wanderRadius", () -> Float.toString(wanderRadius), null);
        shared.register("nodeWanderRadius", () -> Float.toString(nodeWanderRadius), null);
        shared.register("wanderFrequency", () -> Float.toString(wanderFrequency), null);
        shared.register("idleDuration", () -> Float.toString(idleDuration), null);
        shared.register("gpuTimers", () -> gpuTimers ? "1" : "0", DebugVars::writeGpuTimers);
        shared.register("dumpDiagnostics", () -> dumpDiagnostics ? "1" : "0", null);
        shared.register("exteriorViewDistance", () -> Float.toString(exteriorViewDistance),
                DebugVars::writeExteriorViewDistance);
        shared.register("useDistantFog", () -> useDistantFog ? "1" : "0",
                DebugVars::writeUseDistantFog);
        shared.register("distantLandFogStart", () -> Float.toString(distantLandFogStart),
                DebugVars::writeDistantLandFogStart);
        shared.register("distantLandFogEnd", () -> Float.toString(distantLandFogEnd),
                DebugVars::writeDistantLandFogEnd);
        shared.register("textureAnisotropy", () -> Float.toString(textureAnisotropy),
                DebugVars::writeTextureAnisotropy);
        shared.register("msaa", () -> Integer.toString(msaa), DebugVars::writeMsaa);
        shared.register("rainRippleDetail", () -> Integer.toString(rainRippleDetail),
                DebugVars::writeRainRippleDetail);
        shared.register("simpleWater", () -> simpleWater ? "1" : "0", DebugVars::writeSimpleWater);
        shared.register("ssao", () -> ssao ? "1" : "0", DebugVars::writeSsao);
        shared.register("ssaoRadius", () -> Float.toString(ssaoRadius), DebugVars::writeSsaoRadius);
        shared.register("ssaoStrength", () -> Float.toString(ssaoStrength), DebugVars::writeSsaoStrength);
        shared.register("ssaoRadiusMax", () -> Float.toString(ssaoRadiusMax), DebugVars::writeSsaoRadiusMax);
        shared.register("ssaoStrengthMax", () -> Float.toString(ssaoStrengthMax), DebugVars::writeSsaoStrengthMax);
        shared.register("ssaoFade", () -> Float.toString(ssaoFade), DebugVars::writeSsaoFade);
        shared.register("whiteBackground", () -> whiteBackground ? "1" : "0", DebugVars::writeWhiteBackground);
        shared.register("whiteShadows", () -> whiteShadows ? "1" : "0", DebugVars::writeWhiteShadows);
        shared.register("bloom", () -> bloom ? "1" : "0", DebugVars::writeBloom);
        shared.register("bloomThreshold", () -> Float.toString(bloomThreshold), DebugVars::writeBloomThreshold);
        shared.register("bloomStrength", () -> Float.toString(bloomStrength), DebugVars::writeBloomStrength);
        shared.register("bloomClamp", () -> Float.toString(bloomClamp), DebugVars::writeBloomClamp);
        shared.register("eyeAdaptation", () -> eyeAdaptation ? "1" : "0", DebugVars::writeEyeAdaptation);
        shared.register("eyeAdaptationSpeed", () -> Float.toString(eyeAdaptationSpeed), DebugVars::writeEyeAdaptationSpeed);
        shared.register("eyeAdaptationStrength", () -> Float.toString(eyeAdaptationStrength), DebugVars::writeEyeAdaptationStrength);
        shared.register("eyeAdaptationKey", () -> Float.toString(eyeAdaptationKey), DebugVars::writeEyeAdaptationKey);
        shared.register("eyeExposureMin", () -> Float.toString(eyeExposureMin), DebugVars::writeEyeExposureMin);
        shared.register("eyeExposureMax", () -> Float.toString(eyeExposureMax), DebugVars::writeEyeExposureMax);
        shared.register("firstPersonPass", () -> firstPersonPass ? "1" : "0", DebugVars::writeFirstPersonPass);
        shared.register("firstPersonFov", () -> Float.toString(firstPersonFov), DebugVars::writeFirstPersonFov);
        shared.register("reflectionDistance", () -> Float.toString(reflectionDistance),
                DebugVars::writeReflectionDistance);
        shared.register("reflectionDetail", () -> Integer.toString(reflectionDetail),
                DebugVars::writeReflectionDetail);
        shared.register("reflectionHorizon", () -> reflectionHorizon ? "1" : "0", DebugVars::writeReflectionHorizon);
        shared.register("reflectionQuarter", () -> reflectionQuarter ? "1" : "0", DebugVars::writeReflectionQuarter);
        shared.register("reflectionAlternateFrame", () -> reflectionAlternateFrame ? "1" : "0", DebugVars::writeReflectionAlternateFrame);
        shared.register("weatherForce", () -> Integer.toString(weatherForce),
                DebugVars::writeWeatherForce);
        shared.register("groundcover", () -> groundcover ? "1" : "0", DebugVars::writeGroundcover);
        shared.register("groundcoverDensity", () -> Float.toString(groundcoverDensity),
                DebugVars::writeGroundcoverDensity);
        shared.register("groundcoverRenderingDistance", () -> Float.toString(groundcoverRenderingDistance),
                DebugVars::writeGroundcoverRenderingDistance);
        shared.register("groundcoverStompMode", () -> Integer.toString(groundcoverStompMode),
                DebugVars::writeGroundcoverStompMode);
        shared.register("groundcoverStompIntensity", () -> Integer.toString(groundcoverStompIntensity),
                DebugVars::writeGroundcoverStompIntensity);
        shared.register("kinematic", () -> kinematic ? "1" : "0", DebugVars::writeKinematic);
        shared.register("shadows", () -> shadows ? "1" : "0", DebugVars::writeShadows);
        shared.register("landOnly", () -> landOnly ? "1" : "0", DebugVars::writeLandOnly);
        shared.register("landCoarseOnly", () -> landCoarseOnly ? "1" : "0", DebugVars::writeLandCoarseOnly);
        shared.register("landFullOnly", () -> landFullOnly ? "1" : "0", DebugVars::writeLandFullOnly);
        shared.register("landNoAdditive", () -> landNoAdditive ? "1" : "0", DebugVars::writeLandNoAdditive);
        shared.register("landTileGx", () -> Integer.toString(landTileGx), DebugVars::writeLandTileGx);
        shared.register("landTileGy", () -> Integer.toString(landTileGy), DebugVars::writeLandTileGy);
        shared.register("dumpTargets", () -> dumpTargets ? "1" : "0", DebugVars::writeDumpTargets);
        shared.register("dumpSteps", () -> dumpSteps ? "1" : "0", DebugVars::writeDumpSteps);
        shared.register("inspectRef", () -> inspectRef == null ? "" : inspectRef, null);
        shared.register("landDump", () -> landDump ? "1" : "0", DebugVars::writeLandDump);
        shared.register("mercantile", () -> Float.toString(mercantile), DebugVars::writeMercantile);
        shared.register("merchantGold", () -> Float.toString(merchantGold), DebugVars::writeMerchantGold);
        shared.register("activateDist", () -> Float.toString(activateDist), DebugVars::writeActivateDist);
        shared.register("shadowBoxHalf", () -> Float.toString(shadowBoxHalf), DebugVars::writeShadowBoxHalf);
        shared.register("shadowBias", () -> Float.toString(shadowBias), DebugVars::writeShadowBias);
        shared.register("shadowNormalBias", () -> Float.toString(shadowNormalBias), DebugVars::writeShadowNormalBias);
        shared.register("music", () -> music ? "1" : "0", DebugVars::writeMusic);
        shared.register("musicVolume", () -> Float.toString(musicVolume), DebugVars::writeMusicVolume);
        shared.register("guiScale", () -> Float.toString(guiScale), DebugVars::writeGuiScale);
        shared.register("ambientVolume", () -> Float.toString(ambientVolume), DebugVars::writeAmbientVolume);
        shared.register("hud", () -> hud ? "1" : "0", DebugVars::writeHud);
        shared.register("debugWindows", () -> debugWindows ? "1" : "0", DebugVars::writeDebugWindows);
        shared.register("dialogue", () -> dialogue ? "1" : "0", DebugVars::writeDialogue);
        shared.register("crime", () -> crime ? "1" : "0", DebugVars::writeCrime);
        shared.register("lua", () -> lua ? "1" : "0", DebugVars::writeLua);
        shared.register("luaProfile", () -> luaProfile ? "1" : "0", DebugVars::writeLuaProfile);
        shared.register("precipOcclusion", () -> precipOcclusion ? "1" : "0", DebugVars::writePrecipOcclusion);
        shared.register("sunglare", () -> sunglare ? "1" : "0", DebugVars::writeSunglare);
        shared.register("particles", () -> particles ? "1" : "0", DebugVars::writeParticles);
        shared.register("gpuSkinning", () -> gpuSkinning ? "1" : "0", DebugVars::writeGpuSkinning);
        shared.register("balancedCombat", () -> balancedCombat ? "1" : "0", DebugVars::writeBalancedCombat);
        shared.register("combat", () -> combat ? "1" : "0", DebugVars::writeCombat);
        shared.register("travelMode", () -> travelMode ? "1" : "0", DebugVars::writeTravelMode);
        shared.register("quickSquare", () -> quickSquare ? "1" : "0", DebugVars::writeQuickSquare);
        shared.register("noSaveWrites", () -> noSaveWrites ? "1" : "0", DebugVars::writeNoSaveWrites);
        shared.register("loadOmwSave", () -> loadOmwSave == null ? "" : loadOmwSave, null);
        shared.register("startItem", () -> startItem == null ? "" : startItem, null);
        shared.register("startAllWeapons", () -> startAllWeapons ? "1" : "0", null);
        shared.register("rangedSpeedMult", () -> Float.toString(rangedSpeedMult), DebugVars::writeRangedSpeedMult);
        shared.register("noCull", () -> noCull ? "1" : "0", DebugVars::writeNoCull);
        shared.register("noDepth", () -> noDepth ? "1" : "0", DebugVars::writeNoDepth);
        shared.register("noCullFace", () -> noCullFace ? "1" : "0", DebugVars::writeNoCullFace);
        shared.register("bodiesOnTop", () -> bodiesOnTop ? "1" : "0", DebugVars::writeBodiesOnTop);
        engineRegistered = true;
    }

    private static void writeTextureAnisotropy(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                textureAnisotropy = Math.max(0f, Math.min(16f, value));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeMsaa(String raw) {
        try {
            msaa = Math.max(0, Math.min(8, Integer.parseInt(raw.trim())));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeRainRippleDetail(String raw) {
        try {
            rainRippleDetail = io.github.jvmmw.render.WaterRipples.clampRainRippleDetail(
                Integer.parseInt(raw.trim()));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeSimpleWater(String raw) {
        simpleWater = parseOn(raw);
    }

    private static void writeSsao(String raw) {
        ssao = parseOn(raw);
    }

    private static void writeWhiteBackground(String raw) {
        whiteBackground = parseOn(raw);
    }

    private static void writeWhiteShadows(String raw) {
        whiteShadows = parseOn(raw);
    }

    private static void writeSsaoRadius(String raw) {
        try {
            ssaoRadius = io.github.jvmmw.render.SsaoRules.clampRadius(Float.parseFloat(raw.trim()), ssaoRadiusMax);
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeSsaoRadiusMax(String raw) {
        try {
            float v = Float.parseFloat(raw.trim());
            if (Float.isFinite(v)) {
                ssaoRadiusMax = Math.max(10f, Math.min(1000f, v));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeSsaoStrengthMax(String raw) {
        try {
            float v = Float.parseFloat(raw.trim());
            if (Float.isFinite(v)) {
                ssaoStrengthMax = Math.max(0f, Math.min(2f, v));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeSsaoFade(String raw) {
        try {
            ssaoFade = io.github.jvmmw.render.SsaoRules.clampFade(Float.parseFloat(raw.trim()));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeSsaoStrength(String raw) {
        try {
            ssaoStrength = io.github.jvmmw.render.SsaoRules.clampStrength(Float.parseFloat(raw.trim()), ssaoStrengthMax);
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeBloom(String raw) {
        bloom = parseOn(raw);
    }

    private static void writeLua(String raw) {
        lua = parseOn(raw);
    }

    private static void writePrecipOcclusion(String raw) {
        precipOcclusion = parseOn(raw);
    }

    private static void writeSunglare(String raw) {
        sunglare = parseOn(raw);
    }

    private static void writeShadowBoxHalf(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                shadowBoxHalf = Math.max(500f, Math.min(10000f, value));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeShadowBias(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                shadowBias = Math.max(0f, Math.min(0.01f, value));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeShadowNormalBias(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                shadowNormalBias = Math.max(0.5f, Math.min(10f, value));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeBloomThreshold(String raw) {
        try {
            bloomThreshold = io.github.jvmmw.render.BloomRules.clampThreshold(Float.parseFloat(raw.trim()));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeBloomStrength(String raw) {
        try {
            bloomStrength = io.github.jvmmw.render.BloomRules.clampStrength(Float.parseFloat(raw.trim()));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeBloomClamp(String raw) {
        try {
            bloomClamp = io.github.jvmmw.render.BloomRules.clampClamp(Float.parseFloat(raw.trim()));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeEyeAdaptation(String raw) {
        eyeAdaptation = parseOn(raw);
    }

    private static void writeEyeAdaptationSpeed(String raw) {
        try {
            eyeAdaptationSpeed = io.github.jvmmw.render.EyeAdaptationRules.clampSpeed(Float.parseFloat(raw.trim()));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeEyeAdaptationStrength(String raw) {
        try {
            eyeAdaptationStrength = io.github.jvmmw.render.EyeAdaptationRules.clampStrength(Float.parseFloat(raw.trim()));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeEyeAdaptationKey(String raw) {
        try {
            eyeAdaptationKey = io.github.jvmmw.render.EyeAdaptationRules.clampKeyLuminance(Float.parseFloat(raw.trim()));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeEyeExposureMin(String raw) {
        try {
            eyeExposureMin = io.github.jvmmw.render.EyeAdaptationRules.clampMinExposure(Float.parseFloat(raw.trim()));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeEyeExposureMax(String raw) {
        try {
            eyeExposureMax = io.github.jvmmw.render.EyeAdaptationRules.clampMaxExposure(Float.parseFloat(raw.trim()));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeFirstPersonPass(String raw) {
        firstPersonPass = parseOn(raw);
    }

    private static void writeFirstPersonFov(String raw) {
        try {
            firstPersonFov = io.github.jvmmw.render.FirstPersonRules.clampFov(Float.parseFloat(raw.trim()));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeUseDistantFog(String raw) {
        useDistantFog = parseOn(raw);
    }

    private static void writeDistantLandFogStart(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value) && value >= 0f) {
                distantLandFogStart = value;
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeDistantLandFogEnd(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value) && value >= 0f) {
                distantLandFogEnd = value;
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeExteriorViewDistance(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                // Unified with the far ring: at most 5 cells out
                // (EsmFile.FAR_RADIUS_CAP), so fog end, loaded far
                // tiles, and this setting cannot disagree.
                exteriorViewDistance = Math.max(4096f, Math.min(40960f, value));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeWeatherForce(String raw) {
        try {
            int value = Integer.parseInt(raw.trim());
            weatherForce = Math.max(-1, Math.min(9, value));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    /** Water reflection detail clamp 0..5 (GrassReflectionRules). */
    private static void writeReflectionDetail(String raw) {
        try {
            int value = Integer.parseInt(raw.trim());
            reflectionDetail =
                io.github.jvmmw.render.GrassReflectionRules.clampReflectionDetail(value);
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeReflectionHorizon(String raw) {
        reflectionHorizon = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeReflectionQuarter(String raw) {
        reflectionQuarter = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeReflectionAlternateFrame(String raw) {
        reflectionAlternateFrame = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeReflectionDistance(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                reflectionDistance = Math.max(4096f, Math.min(163840f, value));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeMercantile(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                mercantile = Math.max(0f, Math.min(100f, value));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeMerchantGold(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                merchantGold = Math.max(-1f, value);
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeActivateDist(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                activateDist = Math.max(-1f, value);
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeKinematic(String raw) {
        kinematic = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeGroundcover(String raw) {
        groundcover = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    /** Groundcover/density clamp [0,1] (categories/groundcover.hpp:22 @ f4bec41). */
    private static void writeGroundcoverDensity(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                groundcoverDensity = Math.max(0f, Math.min(1f, value));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    /** Groundcover/rendering distance floor 0, no upper clamp (sanitizerimpl.cpp:29 @ f4bec41). */
    private static void writeGroundcoverRenderingDistance(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                groundcoverRenderingDistance = Math.max(0f, value);
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    /** Groundcover stomp mode clamp 0..2 (categories/groundcover.hpp:24-26 @ f4bec41). */
    private static void writeGroundcoverStompMode(String raw) {
        try {
            int value = Integer.parseInt(raw.trim());
            groundcoverStompMode = Math.max(0, Math.min(2, value));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    /** Groundcover stomp intensity clamp 0..2 (categories/groundcover.hpp:24-26 @ f4bec41). */
    private static void writeGroundcoverStompIntensity(String raw) {
        try {
            int value = Integer.parseInt(raw.trim());
            groundcoverStompIntensity = Math.max(0, Math.min(2, value));
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static boolean parseOn(String raw) {
        return raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeLandOnly(String raw) {
        landOnly = parseOn(raw);
    }

    private static void writeLandCoarseOnly(String raw) {
        landCoarseOnly = parseOn(raw);
    }

    private static void writeLandFullOnly(String raw) {
        landFullOnly = parseOn(raw);
    }

    private static void writeLandNoAdditive(String raw) {
        landNoAdditive = parseOn(raw);
    }

    private static void writeDumpTargets(String raw) {
        dumpTargets = parseOn(raw);
    }

    private static void writeDumpSteps(String raw) {
        dumpSteps = parseOn(raw);
    }

    private static void writeLandDump(String raw) {
        landDump = parseOn(raw);
    }

    private static void writeLandTileGx(String raw) {
        try {
            landTileGx = Integer.parseInt(raw.trim());
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeLandTileGy(String raw) {
        try {
            landTileGy = Integer.parseInt(raw.trim());
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeShadows(String raw) {
        shadows = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeBalancedCombat(String raw) {
        balancedCombat = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeCombat(String raw) {
        combat = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeRangedSpeedMult(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                rangedSpeedMult = Math.max(0.05f, value);
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeTravelMode(String raw) {
        travelMode = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeQuickSquare(String raw) {
        quickSquare = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeNoSaveWrites(String raw) {
        noSaveWrites = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeNoCull(String raw) {
        noCull = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeNoDepth(String raw) {
        noDepth = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeNoCullFace(String raw) {
        noCullFace = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeBodiesOnTop(String raw) {
        bodiesOnTop = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeDialogue(String raw) {
        dialogue = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeLuaProfile(String raw) {
        luaProfile = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeCrime(String raw) {
        crime = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeParticles(String raw) {
        particles = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeGpuSkinning(String raw) {
        gpuSkinning = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeHud(String raw) {
        hud = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeDebugWindows(String raw) {
        debugWindows = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeMusic(String raw) {
        music = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private static void writeMusicVolume(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                musicVolume = Math.max(0f, Math.min(1f, value));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeGuiScale(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                guiScale = Math.max(0.5f, Math.min(8f, value));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeAmbientVolume(String raw) {
        try {
            float value = Float.parseFloat(raw.trim());
            if (Float.isFinite(value)) {
                ambientVolume = Math.max(0f, Math.min(1f, value));
            }
        } catch (RuntimeException ignored) {
            // Keep the current value.
        }
    }

    private static void writeGpuTimers(String raw) {
        gpuTimers = raw != null && (raw.equals("1") || raw.equalsIgnoreCase("true")
            || raw.equalsIgnoreCase("yes") || raw.equalsIgnoreCase("on"));
    }

    private DebugVars() {
    }

    public static void appendDump(StringBuilder sb) {
        sb.append("debug.wanderSpeed=").append(wanderSpeed)
            .append(" creaWanderSpeed=").append(creaWanderSpeed)
            .append(" wanderTurn=").append(wanderTurn)
            .append(" wanderRadius=").append(wanderRadius)
            .append(" nodeWanderRadius=").append(nodeWanderRadius)
            .append(" wanderFrequency=").append(wanderFrequency)
            .append(" idleDuration=").append(idleDuration)
            .append(" gpuTimers=").append(gpuTimers ? 1 : 0)
            .append(" exteriorViewDistance=").append(exteriorViewDistance)
            .append(" reflectionDistance=").append(reflectionDistance)
            .append(" reflectionHorizon=").append(reflectionHorizon ? 1 : 0)
            .append(" reflectionQuarter=").append(reflectionQuarter ? 1 : 0)
            .append(" reflectionAlternateFrame=").append(reflectionAlternateFrame ? 1 : 0)
            .append(" weatherForce=").append(weatherForce)
            .append(" groundcover=").append(groundcover ? 1 : 0)
            .append(" groundcoverDensity=").append(groundcoverDensity)
            .append(" groundcoverRenderingDistance=").append(groundcoverRenderingDistance)
            .append(" kinematic=").append(kinematic ? 1 : 0)
            .append(" shadows=").append(shadows ? 1 : 0)
            .append(" msaa=").append(msaa)
            .append(" ssao=").append(ssao ? 1 : 0)
            .append(" ssaoRadius=").append(ssaoRadius)
            .append(" ssaoStrength=").append(ssaoStrength)
            .append(" ssaoRadiusMax=").append(ssaoRadiusMax)
            .append(" ssaoStrengthMax=").append(ssaoStrengthMax)
            .append(" ssaoFade=").append(ssaoFade)
            .append(" bloom=").append(bloom ? 1 : 0)
            .append(" bloomThreshold=").append(bloomThreshold)
            .append(" bloomStrength=").append(bloomStrength)
            .append(" bloomClamp=").append(bloomClamp)
            .append(" eyeAdaptation=").append(eyeAdaptation ? 1 : 0)
            .append(" eyeAdaptationSpeed=").append(eyeAdaptationSpeed)
            .append(" eyeAdaptationStrength=").append(eyeAdaptationStrength)
            .append(" eyeAdaptationKey=").append(eyeAdaptationKey)
            .append(" eyeExposureMin=").append(eyeExposureMin)
            .append(" eyeExposureMax=").append(eyeExposureMax)
            .append(" firstPersonPass=").append(firstPersonPass ? 1 : 0)
            .append(" firstPersonFov=").append(firstPersonFov)
            .append(" simpleWater=").append(simpleWater ? 1 : 0)
            .append(" mercantile=").append(mercantile)
            .append(" merchantGold=").append(merchantGold)
            .append(" activateDist=").append(activateDist)
            .append(" shadowBoxHalf=").append(shadowBoxHalf)
            .append(" shadowBias=").append(shadowBias)
            .append(" shadowNormalBias=").append(shadowNormalBias)
            .append(" music=").append(music ? 1 : 0)
            .append(" musicVolume=").append(musicVolume)
            .append(" guiScale=").append(guiScale)
            .append(" ambientVolume=").append(ambientVolume)
            .append(" hud=").append(hud ? 1 : 0)
            .append(" dialogue=").append(dialogue ? 1 : 0)
            .append(" crime=").append(crime ? 1 : 0)
            .append(" particles=").append(particles ? 1 : 0)
            .append(" balancedCombat=").append(balancedCombat ? 1 : 0)
            .append(" combat=").append(combat ? 1 : 0)
            .append(" travelMode=").append(travelMode ? 1 : 0)
            .append(" quickSquare=").append(quickSquare ? 1 : 0)
            .append(" noCull=").append(noCull ? 1 : 0)
            .append(" noDepth=").append(noDepth ? 1 : 0)
            .append(" noCullFace=").append(noCullFace ? 1 : 0)
            .append(" bodiesOnTop=").append(bodiesOnTop ? 1 : 0)
            .append(" startItem=").append(startItem == null ? "" : startItem)
            .append(" noSaveWrites=").append(noSaveWrites ? 1 : 0)
            .append(" loadOmwSave=").append(loadOmwSave == null ? "" : loadOmwSave)
            .append(" startAllWeapons=").append(startAllWeapons ? 1 : 0)
            .append(" rangedSpeedMult=").append(rangedSpeedMult)
            .append('\n');
    }

    public static String hudLine() {
        return String.format(Locale.US,
            "debug spd=%.2g crea=%.2g turn=%.2g r=%.0f node=%.0f freq=%.2g idle=%.2g gpu=%d vd=%.0f sh=%d mus=%d",
            wanderSpeed, creaWanderSpeed, wanderTurn, wanderRadius, nodeWanderRadius, wanderFrequency,
            idleDuration, gpuTimers ? 1 : 0, exteriorViewDistance, shadows ? 1 : 0, music ? 1 : 0);
    }

    private static boolean b(String name, boolean fallback) {
        String raw = value(name);
        if (raw == null) {
            return fallback;
        }
        return raw.equals("1") || raw.equalsIgnoreCase("true") || raw.equalsIgnoreCase("yes")
            || raw.equalsIgnoreCase("on");
    }

    private static int i(String name, int fallback) {
        String raw = value(name);
        if (raw == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static float f(String name, float fallback) {
        String raw = value(name);
        if (raw == null) {
            return fallback;
        }
        try {
            return Float.parseFloat(raw);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String value(String name) {
        String key = "jvmmw.debug." + name;
        String env = System.getenv("JVMMW_DEBUG_" + name.replace('.', '_').toUpperCase(Locale.ROOT));
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        String prop = System.getProperty(key);
        if (prop != null && !prop.isBlank()) {
            return prop.trim();
        }
        Properties p = localProperties();
        if (p != null) {
            String v = p.getProperty(key);
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private static Properties localProperties() {
        if (localProps != null) {
            return localProps;
        }
        Path local = Path.of("local.properties");
        if (!Files.isRegularFile(local)) {
            localProps = new Properties();
            return localProps;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(local)) {
            p.load(in);
        } catch (IOException e) {
            localProps = new Properties();
            return localProps;
        }
        localProps = p;
        return p;
    }
}
