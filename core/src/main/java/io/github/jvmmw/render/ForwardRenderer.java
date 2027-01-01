package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.BufferUtils;

import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.debug.FrameProfiler;
import io.github.jvmmw.debug.GpuPassTimer;
import io.github.jvmmw.debug.PerfTrace;
import io.github.jvmmw.debug.RenderInspectProbe;
import io.github.sosgames.engine.gl.GlStateCache;
import io.github.sosgames.engine.gl.RenderTarget;
import io.github.sosgames.engine.gl.RenderTargetBackend;
import io.github.sosgames.engine.gl.RenderTargetDesc;
import io.github.sosgames.engine.gl.RenderTargetFactory;
import io.github.sosgames.engine.gl.ShaderVariants;
import io.github.sosgames.engine.threed.DirectionalShadowMap;
import io.github.sosgames.engine.threed.FlatRenderList;
import io.github.sosgames.engine.threed.Frustum;
import io.github.sosgames.engine.threed.Light;
import io.github.sosgames.engine.threed.LightProbe;
import io.github.sosgames.engine.threed.LightSelector;
import io.github.sosgames.engine.threed.RenderPipeline;
import io.github.sosgames.engine.threed.ReversedZProjection;
import io.github.sosgames.engine.threed.RenderProbe;
import io.github.sosgames.engine.threed.ShadowGlsl;
import io.github.sosgames.engine.threed.ShadowProbe;

import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Draws one frame of the cell. Morrowind files are Z-up; the cell root
 * rotates −90° so the GPU sees Y-up. Water at −1 and clip planes live in
 * that Y-up world.
 *
 * If the water surface is in view and the eye is above it, the frame draws a
 * half-window map of what’s mirrored (no people), then sky, land, and solid
 * meshes. A copy of that image becomes the refraction texture, and then the
 * water plane draws. The mirror is skipped when the eye is under the plane.
 * Land in the way skips the mirror and the copy, and so does a look that
 * leaves the plane outside the camera frustum, after a short hold. The water
 * plane itself still draws, and the depth test hides it under land. Leaves
 * and glass come last.
 * Interiors skip the water cameras and usually skip sky.
 * Each of those draws is timed on the GPU only while debug.gpuTimers is on.
 * The numbers land in the F4 overlay a few frames later.
 *
 * Each placed object keeps one world box. A box outside the camera is
 * skipped with every mesh inside it. The reflection walk does the same
 * with the box mirrored over the water, and it skips a box that sits
 * entirely under the water. Meshes that remain are still dropped when
 * they are off-camera, smaller than 2 pixels, or small and farther than
 * 7168. Sky and the water plane always draw. Never ModelBatch.
 *
 * Depth is reversed: near is 1, far is 0, the test is greater-or-equal, and
 * the clear is 0. The scene target is a float depth buffer when the driver
 * allows it. Shaders do not write gl_FragDepth, so the GPU can drop hidden
 * pixels before the fragment shader. Solid meshes use a program with no
 * discard. Alpha-tested meshes use a second program. Clip control is put
 * back before the HUD draws.
 *
 * One sun shadow map (see docs/shadows.md) runs before the sky on exterior
 * frames: terrain and opaque meshes inside a texel-snapped ortho box around
 * the eye render depth with the world vertex shader, then the SHADOWS world
 * variants sample it with 3x3 PCF. The shadow target keeps standard depth
 * (less-than, clear 1) under its own clip mode. Off or interior frames use
 * the plain programs, byte-identical to the pre-shadow text.
 *
 * SSAO (default on, {@code jvmmw.debug.ssao}) runs an opaque-only
 * normal+depth prepass into its own target after the main visible walk,
 * a 16-tap hemisphere pass into an AO target after the alpha step, and
 * a composite present (scene color times AO) in place of the blit.
 * Any SSAO failure latches off and the blit present keeps running.
 */
public final class ForwardRenderer {
    /** Morrowind/OpenMW cap: eight dynamic lights per drawable. */
    public static final int MAX_LIGHTS = 16;
    /** OpenMW {@code [Camera] small feature culling pixel size} on the main view. */
    private static final float CAMERA_FEATURE_PIXELS = 2f;
    /** Longest AABB axis that still draws past viewing distance (trees, shacks). */
    private static final float LANDMARK_EXTENT = 128f;
    /** Extra world units on a chunk box so a mesh on the edge is not popped. */
    private static final float CHUNK_PAD = 32f;
    /** Shadow map edge, square (docs/shadows.md). */
    static final int SHADOW_SIZE = 2048;
    /** Texture unit carrying the shadow depth texture. Land layers end at 13. */
    private static final int SHADOW_UNIT = 14;
    /** Light-space distance from the snapped center to the shadow eye. */
    private static final float SHADOW_EYE_DIST = 9000f;
    /** Shadow ortho depth range from that eye. */
    private static final float SHADOW_NEAR = 100f;
    private static final float SHADOW_FAR = 21000f;
    // Not on the libGDX GL20/GL30 interfaces (checked against gdx 1.14):
    // clip-distance enable and clip-control enums, reached reflectively.
    private static final int GL_CLIP_DISTANCE0 = 0x3000;
    /** glClearBuffer target. GL_DEPTH, not GL_DEPTH_BUFFER_BIT: that is the
     *  glClear mask bit and glClearBufferfv rejects it (main view goes blue). */
    private static final int GL_DEPTH = 0x1801;
    private static final int GL_LOWER_LEFT = 0x8CA1;
    private static final int GL_ZERO_TO_ONE = 0x935F;
    private static final int GL_NEGATIVE_ONE_TO_ONE = 0x935E;
    /** Near-face edges, far-face edges, then the four edges from near to far. */
    private static final int[] FRUSTUM_EDGE = {
        0, 1, 1, 2, 2, 3, 3, 0,
        4, 5, 5, 6, 6, 7, 7, 4,
        0, 4, 1, 5, 2, 6, 3, 7
    };

    /** World-mesh programs: solid has no discard, cutout alpha-tests, land blends layers in-shader. */
    private final WorldProg solid;
    private final WorldProg cutout;
    private final WorldProg land;
    /** GPU-skinning variants of solid/cutout (locations 5/6, u_bones[64]); plain frags. */
    private final WorldProg solidSkin;
    private final WorldProg cutoutSkin;
    /** Instanced cutout variant for grass carriers (Batch AH); plain frag. */
    private final WorldProg cutoutInstanced;
    /** Instanced solid variant for placed-static batches (plain frag). */
    private final WorldProg solidInstanced;
    /** Instanced cutout variant for placed-static batches (alpha-tested frag). */
    private final WorldProg cutoutPlacedInstanced;
    /** SHADOWS variants of the three above, compiled on first use. Null until then. */
    private WorldProg solidSh;
    private WorldProg cutoutSh;
    private WorldProg landSh;
    /** SHADOWS skinning variants, compiled with the shadow set on first use. Null until then. */
    private WorldProg solidSkinSh;
    private WorldProg cutoutSkinSh;
    private WorldProg cutoutInstancedSh;
    private WorldProg solidInstancedSh;
    private WorldProg cutoutPlacedInstancedSh;
    /** Program set for this frame: the shadow variants while shadows run, else the plain ones. */
    private WorldProg progSolid;
    private WorldProg progCutout;
    private WorldProg progLand;
    /** Skinning program set for this frame, shadow variants under frameShadows like the rest. */
    private WorldProg progSolidSkin;
    private WorldProg progCutoutSkin;
    private WorldProg progCutoutInstanced;
    private WorldProg progSolidInstanced;
    private WorldProg progCutoutPlacedInstanced;
    private WorldProg world;
    /**
     * Shadow switches. {@link #shadowsWanted} starts from the
     * {@code jvmmw.debug.shadows} system property (on unless 0/false/off/no)
     * and is read again every frame, so wiring DebugVars later is setting
     * this field. The box and biases are plain fields for the same reason.
     */
    public boolean shadowsWanted = shadowWantedDefault();
    /** Ortho box half-size in world units. Default 2500. */
    public float shadowBoxHalf = floatProp("jvmmw.debug.shadowBoxHalf", 2500f);
    /** Depth bias in normalized shadow depth. Default tuned for the 21000 range. */
    public float shadowBias = floatProp("jvmmw.debug.shadowBias", 0.0008f);
    /** Normal offset in world units, about one shadow texel at the default box. */
    public float shadowNormalBias = floatProp("jvmmw.debug.shadowNormalBias", 3f);
    /** True on the last frame when the shadow pass ran. F3 reads this. */
    public boolean shadowsActive;

    /** Horizon culling on/off. Property jvmmw.debug.horizon, default on. */
    public boolean horizonWanted = !"0".equals(System.getProperty("jvmmw.debug.horizon", "1"));

    /** This frame's lighting, for the horizon grid. Set at the top of render. */
    private CellLighting frameLighting;
    /** CPU milliseconds spent in the shadow pass on the last frame. F3 reads this as ms.shadow. */
    public float shadowMs;

    /** First GL error pass and this frame's GL error count, for the F3 dump. */
    public String glErrorPass = "";
    public int glErrCount;

    private void chkGl(String tag) {
        int e;
        while ((e = Gdx.gl.glGetError()) != 0) {
            glErrCount++;
            if (glErrorPass.isEmpty()) {
                glErrorPass = tag + ":" + e;
            }
        }
    }

    /** Caster draws in the last shadow pass. */
    public int shadowDraws;
    private int skyDraws;
    private int waterDraws;
    /** Caster triangles in the last shadow pass. */
    public int shadowTris;
    private boolean frameShadows;
    private boolean shadowProgsReady;
    private boolean shadowBroken;
    /** Engine-3d shadow cascade: target, light camera, and pass state. */
    private final DirectionalShadowMap shadowMap =
        new DirectionalShadowMap(SHADOW_SIZE, SHADOW_EYE_DIST, SHADOW_NEAR, SHADOW_FAR);
    /** Depth-pass GL state for the shadow cascade, in this renderer's calls. */
    private final DirectionalShadowMap.PassState shadowPassState = new DirectionalShadowMap.PassState() {
        @Override
        public void bindTarget(RenderTarget target, int size) {
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboBackend.fbo(target.handle()));
            Gdx.gl.glViewport(0, 0, size, size);
        }

        @Override
        public void clipNegativeOneToOne() {
            clipTo(GL_NEGATIVE_ONE_TO_ONE);
        }

        @Override
        public void depthPassState() {
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
            Gdx.gl.glDepthFunc(GL20.GL_LESS);
            Gdx.gl.glDepthMask(true);
            Gdx.gl.glDisable(GL20.GL_BLEND);
            Gdx.gl.glDisable(GL20.GL_CULL_FACE);
            Gdx.gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL);
            Gdx.gl.glDisable(GL_CLIP_DISTANCE0);
            Gdx.gl.glColorMask(false, false, false, false);
        }

        @Override
        public void clearDepthToOne() {
            shadowClearOne.clear();
            shadowClearOne.put(1f);
            shadowClearOne.flip();
            Gdx.gl30.glClearBufferfv(GL_DEPTH, 0, shadowClearOne);
        }

        @Override
        public void restoreAfterPass() {
            Gdx.gl.glColorMask(true, true, true, true);
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            Gdx.gl.glDepthFunc(GL20.GL_GEQUAL);
        }

        @Override
        public void clipZeroToOne() {
            clipTo(GL_ZERO_TO_ONE);
            dirtyTextureUnits();
        }
    };
    private int depthSolidProg;
    private int depthCutoutProg;
    /** Skinning depth programs (VERT_SKIN + depth frags), compiled with the shadow set. */
    private int depthSolidSkinProg;
    private int depthCutoutSkinProg;
    /** Placed-batch depth program (instanced vert + solid depth frag). */
    private int depthSolidInstancedProg;
    private int dSolidInstMvp;
    private int dSolidInstModel;
    private int dSolidInstView;
    /** Placed-batch cutout depth program (instanced vert + cutout depth frag). */
    private int depthCutoutInstancedProg;
    private int dCutInstMvp;
    private int dCutInstModel;
    private int dCutInstView;
    private int dCutInstBase;
    private int dCutInstUvScale;
    private int dCutInstMatAlpha;
    private int dCutInstAlphaFunc;
    private int dCutInstAlphaRef;
    private int dCutInstColorMode;
    private int dSolidSkinBones;
    private int dCutSkinBones;
    // Uniform locations are per-program: the skin depth programs need
    // their own u_mvp/u_model/u_view (and cutout params), or skinned
    // casters (the torso) upload to the wrong program and draw nowhere.
    private int dSolidSkinMvp;
    private int dSolidSkinModel;
    private int dSolidSkinView;
    private int dCutSkinMvp;
    private int dCutSkinModel;
    private int dCutSkinView;
    private int dCutSkinBase;
    private int dCutSkinUvScale;
    private int dCutSkinMatAlpha;
    private int dCutSkinAlphaFunc;
    private int dCutSkinAlphaRef;
    private int dCutSkinColorMode;
    private int dSolidMvp;
    private int dSolidModel;
    private int dSolidView;
    private int dCutMvp;
    private int dCutModel;
    private int dCutView;
    private int dCutBase;
    private int dCutUvScale;
    private int dCutMatAlpha;
    private int dCutAlphaFunc;
    private int dCutAlphaRef;
    private int dCutColorMode;
    private final Matrix4 shadowView = new Matrix4();
    private final Matrix4 shadowCombined = new Matrix4();
    private final Matrix4 shadowMatrix = new Matrix4();
    private final FloatBuffer shadowClearOne = BufferUtils.newFloatBuffer(1);
    private int uMvp;
    private int uModel;
    private int uView;
    private int uLightDir;
    private int uWhiteOut;
    private int uWhiteShadow;
    private int uAmbientLight;
    private int uSunDiffuse;
    private int uFogEnabled;
    private int uFogStart;
    private int uFogScale;
    private int uFogColor;
    private int uFogAdditive;
    private int uLandWeightDebug;
    private int uLandTileDebug;
    private int uLandTileColor;
    private int uLandLayerDebug;
    private int uLandLayerColors;
    private int uPointCount;
    private int uPointPos;
    private int uPointDiffuse;
    private int uPointAtten;
    private int uBase;
    private int uDark;
    private int uDetail;
    private int uGlow;
    private int uUseDark;
    private int uUseDetail;
    private int uUseGlow;
    private int uAmbient;
    private int uDiffuse;
    private int uEmissive;
    private int uMatAlpha;
    private int uColorMode;
    private int uAlphaTest;
    private int uAlphaFunc;
    private int uAlphaRef;
    private int uBlendMap;
    private int uUseBlendMap;
    private int[] uLandLayers;
    private int uLandWeights0;
    private int uLandWeights1;
    private int uLandCount;
    private int uUvScale;
    private int uAdjustCoverage;
    private int uClipPlane;
    private int uShadowMap;
    private int uShadowMatrix;
    private int uShadowBias;
    private int uShadowEnabled;
    private int uBones;
    /** Harbor shader: waves, the 512 mirror, and a copy of the main frame. */
    private int waterProgram;
    private int uWaterMvp;
    private int uWaterModel;
    private int uWaterView;
    private int uWaterNormal;
    private int uWaterReflection;
    private int uWaterTime;
    private int uWaterCamTes;
    private int uWaterHeight;
    private int uWaterSunDir;
    private int uWaterSunDiffuse;
    private int uWaterSunVis;
    private int uWaterAmbient;
    private int uWaterNear;
    private int uWaterFar;
    private int uWaterScreen;
    private int uWaterRefraction;
    private int uWaterRefractionDepth;
    private int uWaterFogEnabled;
    private int uWaterFogStart;
    private int uWaterFogScale;
    private int uWaterFogColor;
    private int uWaterRainIntensity;
    private int uWaterRainRippleDetail;
    // Rain ripple detail gate for u_rainRippleDetail: read live from
    // DebugVars.rainRippleDetail at upload (clamped 0..2 via
    // WaterRipples.clampRainRippleDetail); default 1 keeps the
    // detail-1 rendering unchanged.
    private int uWaterActorRipples;
    private int uWaterActorRippleCount;
    // Simple-water fallback program (lazy, sunglare pattern): flat unlit
    // transparent pass over the same water meshes, used only when
    // DebugVars.simpleWater is on ([Water] shader = false upstream,
    // settings-default.cfg:665 @ f4bec41). Compile/draw failure latches
    // it off and drawWater keeps the full WATER_FRAG path (fail-open).
    private int simpleWaterProgram;
    private int uSimpleMvp;
    private int uSimpleModel;
    private int uSimpleView;
    private int uSimpleColor;
    private int uSimpleFogEnabled;
    private int uSimpleFogStart;
    private int uSimpleFogScale;
    private int uSimpleFogColor;
    private boolean simpleWaterProgsReady;
    private boolean simpleWaterBroken;
    private final float[] simpleWaterRgb = new float[3];
    /** Atmosphere, clouds, sun disc, stars. Follows the camera, never the cell origin. */
    private int skyProgram;
    private int uSkyMvp;
    private int uSkyModel;
    private int uSkyView;
    private int uSkyFar;
    private int uSkyEmission;
    private int uSkyPass;
    private int uSkyDiffuse;
    private int uSkyOpacity;
    private int uSkyFog;
    private int uSkyScroll;
    private int uSkyMask;
    private int uSkyMoonBlend;
    private int uSkyAtmoFade;
    private SkyAtmosphere sky;
    private SkySun sun;
    private SkyClouds clouds;
    private SkyStars stars;
    private SkyMoon masser;
    private SkyMoon secunda;
    private MoonModel masserModel;
    private MoonModel secundaModel;
    /** Script moon colour (skyextensions turnmoonred); Secunda only. */
    private boolean secundaRed;
    /** Last computed moon states, for the F3 dump. */
    public MoonModel.MoonState masserState;
    public MoonModel.MoonState secundaState;

    /** Script hook: Secunda script colour on/off (sky.cpp:597-602 @ f4bec41). */
    public void setSecundaRed(boolean red) {
        secundaRed = red;
    }
    /** Clear-day hour: sky color, sun position, land lighting. HUD slider drives this. */
    public final ClearCycle cycle = new ClearCycle();
    /** Persistent rain streaks (batch next30 slice 2); own storage, never the burst slots. */
    private final RainEmitter rain = new RainEmitter();
    /** Pooled ash/blight/blizzard weather particles; own storage. */
    private final WeatherParticles weatherParticles = new WeatherParticles();
    private boolean weatherEmittersBound;

    /** CPU precipitation occluder for rain/storm spawns (null: never occluded). */
    public void setPrecipOccluder(PrecipOccluder occluder) {
        rain.setOccluder(occluder);
        weatherParticles.setOccluder(occluder);
    }
    public FrameProfiler profiler;
    /** Last frame's eye Y and the two underwater flags, for the F3 line. */
    public float surfaceEyeY;
    public boolean fogUnder;
    public boolean shaderUnder;
    /** Built on the first gpuTimers-on frame; null while timers stay off. */
    private GpuPassTimer gpuTimer;
    private final Matrix4 skyView = new Matrix4();
    private final Matrix4 skyCombined = new Matrix4();
    private final Matrix4 origCombined = new Matrix4();
    private final Matrix4 origView = new Matrix4();
    /** Reversed-Z projection. The camera keeps its normal matrix for the frustum. */
    private final Matrix4 drawProj = new Matrix4();
    private final Matrix4 drawCombined = new Matrix4();
    private final Vector3 sortEye = new Vector3();
    private final BoundingBox lightBox = new BoundingBox();
    private final FloatBuffer depthClear = BufferUtils.newFloatBuffer(1);
    private static Method clipControlFn;
    /** True when glClipControl maps clip z straight to window depth. */
    private static boolean clipZeroToOne;
    private boolean floatDepth;
    private boolean sceneBroken;
    private boolean depthLogged;
    private final FboBackend fboBackend = new FboBackend();
    private RenderTarget sceneTarget;
    /** Effective MSAA samples the live sceneTarget was created with. */
    private int lastMsaa = -1;
    /** Single-sample scratch that resolves MSAA targets for shot dumps. */
    private RenderTarget dumpResolveTarget;
    /** SSAO prepass target: view-space normal color over a depth texture. */
    private RenderTarget prepassTarget;
    /** SSAO output: per-pixel occlusion, broadcast to all channels. */
    private RenderTarget aoTarget;
    /** SSAO blur ping-pong scratch (separable bilateral, depth-edged). */
    private RenderTarget blurTarget;
    /** Single-sample scene color for the SSAO composite when the scene target is multisample. */
    private RenderTarget resolveTarget;
    /** Latched once SSAO setup fails; the blit present runs from then on. */
    private boolean ssaoBroken;
    /** True this frame when the prepass and AO pass finished for the composite present. */
    private boolean ssaoPrimed;
    /** Opaque normal/depth prepass programs (solid/cutout, plain/skinned). */
    private NormalProg nSolid;
    private NormalProg nCutout;
    private NormalProg nSolidSkin;
    private NormalProg nCutoutSkin;
    private int ssaoProgram;
    private int ssaoBlurProgram;
    private int uBlurAo;
    private int uBlurDepth;
    private int uBlurDir;
    private int uBlurTexel;
    private int uBlurNearFar;
    private int uBlurRadius;
    private int uSsaoGNormal;
    private int uSsaoGDepth;
    private int uSsaoKernel;
    private int uSsaoNearFar;
    private int uSsaoTanAspect;
    private int uSsaoRadius;
    private int uSsaoStrength;
    private int uSsaoBias;
    private int uSsaoFade;
    private int uSsaoBiasK;
    private int compositeProgram;
    private int uCompositeScene;
    private int uCompositeAo;
    private int uCompositeBloom;
    private int uCompositeBloomStrength;
    private int uCompositeBloomClamp;
    private int uCompositeBloomGamma;
    private int uCompositeExposure;
    /** Fullscreen triangle VAO/VBO shared by the SSAO and composite passes. */
    private int fsVao;
    private int fsVbo;
    private boolean ssaoProgsReady;
    // Bloom post pass (DebugVars.bloom, default on like ssao/msaa):
    // half-res bright-pass + separable blur over the resolved scene
    // color, added at present (composite shader on the SSAO path, an
    // additive draw on the blit path). Shape follows the pin's
    // post-stack shader files/data/shaders/bloomlinear.omwfx
    // @ f4bec41, adapted to this LDR pipeline (see BloomRules). Any
    // bloom program/target failure latches bloomBroken and the plain
    // present runs unchanged, same pattern as SSAO.
    private RenderTarget bloomSourceTarget;
    private RenderTarget bloomBrightTarget;
    private RenderTarget bloomBlurATarget;
    private RenderTarget bloomBlurBTarget;
    private boolean bloomBroken;
    private boolean bloomPrimed;
    private int bloomBrightProgram;
    private int uBloomBrightScene;
    private int uBloomBrightThreshold;
    private int uBloomBrightGamma;
    private int bloomBlurProgram;
    private int uBloomBlurTex;
    private int uBloomBlurDir;
    private int uBloomBlurWeights;
    private int bloomAddProgram;
    private int uBloomAddTex;
    private int uBloomAddStrength;
    private int uBloomAddClamp;
    private int uBloomAddGamma;
    private int bloomVao;
    private int bloomVbo;
    private boolean bloomProgsReady;
    /** Scratch for the bloom blur weights upload (5 taps). */
    private final FloatBuffer bloomWeightsBuf =
        BufferUtils.newFloatBuffer(BloomRules.BLUR_TAPS);
    /** Bright + blur draws in the last bloom frame (present add excluded). */
    public int bloomDraws;
    // Eye adaptation post pass (DebugVars.eyeAdaptation, default on
    // like ssao/bloom): a 16x16 tile luminance reduction of the
    // resolved scene color (pre-AO, pre-bloom; same tap point as
    // bloom) maps to a smoothed exposure multiplier, applied as
    // the composite u_exposure uniform on the SSAO path and as a
    // multiply present on the blit path. Shape follows the pin's
    // HDR LuminanceCalculator (mwrender/luminancecalculator.cpp
    // @ f4bec41) adapted to this LDR pipeline (see
    // EyeAdaptationRules). Any eye program/target failure latches
    // eyeAdaptBroken and exposure pins to 1.0 (plain present),
    // same pattern as bloom.
    private RenderTarget eyeSourceTarget;
    private RenderTarget eyeLumTarget;
    private boolean eyeAdaptBroken;
    private boolean eyePrimed;
    private boolean eyeWarm;
    private int eyeLumProgram;
    private int uEyeLumScene;
    private int eyePresentProgram;
    private int uEyePresentScene;
    private int uEyePresentExposure;
    private int eyeVao;
    private int eyeVbo;
    private boolean eyeProgsReady;
    /** Resolved scene color texture for the blit-path multiply present; -1 when none this frame. */
    private int eyePresentTex = -1;
    /** Scratch for the 16x16 tile luminance readback. */
    private final ByteBuffer eyeLumBuf =
        BufferUtils.newByteBuffer(EyeAdaptationRules.LUM_TILES * EyeAdaptationRules.LUM_TILES * 4);
    /** Smoothed exposure applied this frame (1.0 = no adaptation). */
    public float eyeExposure = 1f;
    /** Reduction + present draws in the last eye-adaptation frame. */
    public int eyeDraws;
    // Sunglare full-screen wash (Pass::Sunglare, skyutil.cpp:833-869 @
    // f4bec41): dedicated program + NDC triangle, drawn on the default
    // framebuffer right after presentScene. See drawSunglareWash.
    private int sunglareProgram;
    private int uSunglareColor;
    private int sunglareVao;
    private int sunglareVbo;
    private boolean sunglareProgsReady;
    private boolean sunglareBroken;
    /** Glare colour (SkyGlareRules.glareColor), resolved once; fallback colour is static per run. */
    private final float[] sunglareRgb = new float[3];
    private boolean sunglareColorReady;
    /**
     * Fade from this frame's main-view drawSky sun branch (the same value
     * {@code SkySun.setGlareFade} receives). Reset to 0 at the top of every
     * main-view drawSky, so frames without a sun branch (underwater,
     * night, no sun) never wash with a stale fade. Reflection calls leave
     * it alone.
     */
    private float sunglareFadeNow;
    // Actor water-ripple impulses (ripplesimulation.cpp:145-185,235-264
    // @ f4bec41): fed per water draw into waterRipples; the capturing
    // Sink parks each 60 Hz tick's positions, and drawWater uploads them
    // to the water shader (u_actorRipples). See feedWaterRipples.
    private WaterRipples waterRipples;
    private int rippleTickCount;
    private float rippleTickOffsetX;
    private float rippleTickOffsetY;
    private ActorPositions actorPositions;
    private final float[] rippleActorScratch = new float[3];
    /** Packed actor impulses for the water shader (world TES triples), reused per draw. */
    private final float[] actorRippleScratch = new float[WaterRipples.SHADER_IMPULSE_CAP * 3];
    private final FloatBuffer actorRippleBuf =
        BufferUtils.newFloatBuffer(WaterRipples.SHADER_IMPULSE_CAP * 3);

    /**
     * Live actor TES positions for water-ripple impulses, supplied by the
     * integrator (e.g. over {@code NpcMannequin.actorPositionTes}). The
     * renderer only reads: implementations should reuse their output
     * buffer instead of allocating per call.
     */
    public interface ActorPositions {
        int count();

        /** Writes TES x/y/z of actor {@code i} into {@code out[0..2]}. */
        void positionTes(int i, float[] out);
    }

    /** Sets the actor-position seam for water ripples; null pauses actor impulses (player still feeds). */
    public void setActorPositions(ActorPositions positions) {
        actorPositions = positions;
    }
    /** Prepass draws in the last SSAO frame (visible-list opaque subset). */
    public int ssaoDraws;
    /** Scratch for the SSAO kernel upload (16 taps x vec3). */
    private final FloatBuffer ssaoKernelBuf =
        BufferUtils.newFloatBuffer(SsaoRules.KERNEL_TAPS * 3);
    private RenderTarget reflectTarget;
    private RenderTarget refractTarget;
    // Inventory avatar preview target (app feeds its texture to the UI box).
    private static final int PREVIEW_W = 200;
    private static final int PREVIEW_H = 400;
    private FrameBuffer previewFbo;
    private TextureRegion previewRegion;
    /** Flip Y through the water: y' = 2h − y. Multiplied onto view; the camera itself does not move. */
    private final Matrix4 reflectMat = new Matrix4();
    private final Matrix4 frustumInv = new Matrix4();
    private final BoundingBox cullBox = new BoundingBox();
    private final BoundingBox waterBox = new BoundingBox();
    /** Reflection maps stay up for a short while after the last clear view of water. */
    private boolean waterShown;
    private int waterHold;
    /** Frame counter for the alternate-frame reflection cadence (ReflectionCadenceRules); +1 per render call. */
    private long frameIndex;
    /** True when reflectTarget holds a usable mirror from an earlier frame of this water stretch. */
    private boolean reflectValid;
    /** Last frame's reflection-wanted answer, for the water-state-change forced refresh. */
    private boolean prevSeeReflect;
    /** Root the valid reflection was rendered for; a new root forces a refresh. */
    private SceneNode reflectRoot;
    /** Set by ensureReflectSize when the target size changed on that call. */
    private boolean reflectSizeChanged;
    private final Vector3 aabbMin = new Vector3();
    private final Vector3 aabbMax = new Vector3();
    /** True while filling the reflection map so tiny-mesh cull uses 20 px on that map. */
    private boolean waterRtt;
    /** True once an occlusion result has arrived. Until then the frustum test keeps the mirror. */
    private boolean occlusionKnown;
    private final WaterOcclusion occlusion = new WaterOcclusion();
    private final SunVisibility sunVisibility = new SunVisibility();
    private final float[] sunCorners = new float[12];
    private final Matrix4 sunSkyView = new Matrix4();
    private final Matrix4 sunDiscWorld = new Matrix4();
    // Frame targets live in sceneTarget / reflectTarget / refractTarget above,
    // made through fboBackend. Ids come from the backend accessors, not fields.
    private Texture waterNm;
    private float waterTime;
    /** Injected elapsed clock for FlipTextureRules; accumulated from frameDt in render(), never a wall-clock read here. */
    private float flipTime;
    private final float[] uwFog = new float[3];
    private final FloatBuffer matBuf = BufferUtils.newFloatBuffer(16);
    /** Scratch for uploadSkinBones: 64 final bone matrices, column-major. */
    private final FloatBuffer boneBuf = BufferUtils.newFloatBuffer(MeshGpu.MAX_SKIN_BONES * 16);
    private final FloatBuffer pointPosBuf = BufferUtils.newFloatBuffer(MAX_LIGHTS * 3);
    private final FloatBuffer pointDiffBuf = BufferUtils.newFloatBuffer(MAX_LIGHTS * 3);
    private final FloatBuffer pointAttenBuf = BufferUtils.newFloatBuffer(MAX_LIGHTS * 4);
    /** Engine-3d nearest-light picker; CellLights are copied into it once per frame. */
    private final LightSelector lightSelector = new LightSelector(MAX_LIGHTS);
    private Light[] engineLights = new Light[16];
    private int engineLightsCount;
    /** Bounds of this frame's light positions + longest reach (2x radius); far-mesh pick shortcut. */
    private final float[] lightBoundsMin = new float[3];
    private final float[] lightBoundsMax = new float[3];
    private float lightMaxReach;
    private final float[] pointPosArr = new float[MAX_LIGHTS * 3];
    private final float[] pointDiffArr = new float[MAX_LIGHTS * 3];
    private final float[] pointAttenArr = new float[MAX_LIGHTS * 4];
    private final Vector3 meshCenter = new Vector3();
    private final Matrix4 mvp = new Matrix4();
    /** One walk fills the pool. Reflection and the main view each collect, then draw. */
    private final Array<Visible> pool = new Array<>(512);
    private int pooled;
    /**
     * First-person pool: meshes from {@code SceneNode.firstPerson} subtrees,
     * filled only by the main-view collect while the FP pass is on. Kept out
     * of the main pool, so the SSAO prepass (which walks the main pool right
     * after collect) never sees FP meshes, and reflection/preview collects
     * drop them instead of listing them.
     */
    private final Array<Visible> fpPool = new Array<>(64);
    private int fpPooled;
    /** Scratch camera carrying the FP projection; reconfigured per FP draw. */
    private final PerspectiveCamera fpCam = new PerspectiveCamera();
    private final Matrix4 fpSavedCombined = new Matrix4();
    /** Latched once the FP pass throws; collect then falls back to today's main-pool draw. */
    private boolean firstPersonBroken;
    /** True while the preview target collects, so FP meshes stay out of its list. */
    private boolean previewCollect;
    /** FP submits in the last frame (0 while the pass is off or nothing was collected). */
    public int firstPersonDraws;
    /** Engine-3d list filled from the pool after each walk. Items stay in walk order. */
    private final FlatRenderList flatList = new FlatRenderList();
    private final RenderPipeline pipeline = FramePasses.create();
    /** Engine frustum mirroring cam.frustum, refreshed in syncFrustum for mesh and chunk culling. */
    private final Frustum cullFrustum = new Frustum();
    private int[] passOrder = new int[512];
    /** Last texture bound per unit (0–15; units 5–13 carry merged land layers). −1 means unknown. */
    private final int[] unitTex = { -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1 };
    /** Wrap already set per texture id. Unit bindings stay in {@link #unitTex} above. */
    private final GlStateCache glCache = GpuCache.TEXTURE_CACHE;
    private boolean meshUniformValid;
    private final int[] iCache = new int[9];
    private final float[] fCache = new float[21];
    private SceneNode lastModelNode;
    // Target sizes live on the RenderTarget objects.
    private final int occProgram;
    private final int uOccMvp;

    /** A mesh the walk decided to draw. Reused across frames. */
    /**
     * Per-worker collect state: scratch boxes (were renderer fields, so a
     * serial/late path keeps its own copies too), output visibles reused
     * across frames, and cull counters merged on the frame thread.
     */
    private static final class CollectCtx {
        final BoundingBox cullBox = new BoundingBox();
        final com.badlogic.gdx.math.Vector3 aabbMin = new com.badlogic.gdx.math.Vector3();
        final com.badlogic.gdx.math.Vector3 aabbMax = new com.badlogic.gdx.math.Vector3();
        final com.badlogic.gdx.math.Vector3 meshCenter = new com.badlogic.gdx.math.Vector3();
        final java.util.List<Visible> main = new java.util.ArrayList<>();
        final java.util.List<Visible> fp = new java.util.ArrayList<>();
        int mainCount;
        int fpCount;
        int culled;
        int culledChunks;
        int culledFrustum;
        int culledHorizon;
        int culledFeature;
        int covered;

        void reset() {
            mainCount = 0;
            fpCount = 0;
            culled = 0;
            culledChunks = 0;
            culledFrustum = 0;
            culledHorizon = 0;
            culledFeature = 0;
            covered = 0;
        }

        Visible take(boolean fpList) {
            java.util.List<Visible> list = fpList ? fp : main;
            int n = fpList ? fpCount++ : mainCount++;
            Visible vis;
            if (n < list.size()) {
                vis = list.get(n);
            } else {
                vis = new Visible();
                list.add(vis);
            }
            vis.batch = null;
            return vis;
        }
    }

    private final CollectCtx serialCollectCtx = new CollectCtx();
    private final java.util.List<CollectCtx> collectWorkers = new java.util.ArrayList<>();

    private static final class Visible {
        SceneNode node;
        MeshInstance inst;
        /** Placed-static batch entry (inst is the batch dummy); null for per-mesh entries. */
        GrassInstancedMesh batch;
        /** Closest-point distance squared from the eye. Smaller draws first. */
        float sortKey;
    }

    /** Solid and cutout share uniform names. Locations are copied in when bound. */
    private final class WorldProg {
        int program;
        int uMvp;
        int uModel;
        int uView;
        int uLightDir;
        int uWhiteOut;
        int uWhiteShadow;
        int uAmbientLight;
        int uSunDiffuse;
        int uFogEnabled;
        int uFogStart;
        int uFogScale;
        int uFogColor;
        int uFogAdditive;
        int uLandWeightDebug;
        int uLandTileDebug;
        int uLandTileColor;
        int uLandLayerDebug;
        int uLandLayerColors;
        int uPointCount;
        int uPointPos;
        int uPointDiffuse;
        int uPointAtten;
        int uBase;
        int uDark;
        int uDetail;
        int uGlow;
        int uUseDark;
        int uUseDetail;
        int uUseGlow;
        int uAmbient;
        int uDiffuse;
        int uEmissive;
        int uMatAlpha;
        int uColorMode;
        int uAlphaTest;
        int uAlphaFunc;
        int uAlphaRef;
        int uBlendMap;
        int uUseBlendMap;
        final boolean landBlend;
        final int[] uLandLayers = new int[8];
        int uLandWeights0;
        int uLandWeights1;
        int uLandCount;
        int uUvScale;
        int uAdjustCoverage;
        int uClipPlane;
        int uShadowMap;
        int uShadowMatrix;
        int uShadowBias;
        int uShadowEnabled;
        /** u_bones[64] base location; -1 unless this is a skinning variant. */
        int uBones;
        /** Grass wind/stomp/fade locations; -1 unless instanced variant. */
        int uGrassTime;
        int uGrassWindSpeed;
        int uGrassPlayerPos;
        int uGrassStompRange;
        int uGrassStompDistance;
        int uGrassStompHeight;
        int uGrassFadeEnd;
        int uGrassFadeStart;
        final boolean skinning;
        final boolean alphaTest;
        final boolean shadows;
        final boolean instanced;
        final boolean placedInstanced;
        boolean ready;

        WorldProg(boolean alphaTest, boolean landBlend, boolean shadows, boolean skinning) {
            this(alphaTest, landBlend, shadows, skinning, false);
        }

        WorldProg(boolean alphaTest, boolean landBlend, boolean shadows, boolean skinning,
                boolean instanced) {
            this(alphaTest, landBlend, shadows, skinning, instanced, false);
        }

        WorldProg(boolean alphaTest, boolean landBlend, boolean shadows, boolean skinning,
                boolean instanced, boolean placedInstanced) {
            this.landBlend = landBlend;
            this.skinning = skinning;
            this.alphaTest = alphaTest;
            this.shadows = shadows;
            this.instanced = instanced;
            this.placedInstanced = placedInstanced;
        }

        /** Lazy compile on first use (startup black-screen reduction). */
        void ensure() {
            if (ready) {
                return;
            }
            ready = true;
            program = compile(skinning ? VERT_SKIN
                : placedInstanced ? GrassInstancedMesh.VERT_INSTANCED_PLACED
                : instanced ? GrassInstancedMesh.VERT_INSTANCED : VERT,
                worldFrag(alphaTest, landBlend, shadows));
            uMvp = Gdx.gl.glGetUniformLocation(program, "u_mvp");
            uModel = Gdx.gl.glGetUniformLocation(program, "u_model");
            uView = Gdx.gl.glGetUniformLocation(program, "u_view");
            uLightDir = Gdx.gl.glGetUniformLocation(program, "u_lightDir");
            uWhiteOut = Gdx.gl.glGetUniformLocation(program, "u_whiteOut");
            uWhiteShadow = Gdx.gl.glGetUniformLocation(program, "u_whiteShadow");
            uAmbientLight = Gdx.gl.glGetUniformLocation(program, "u_ambientLight");
            uSunDiffuse = Gdx.gl.glGetUniformLocation(program, "u_sunDiffuse");
            uFogEnabled = Gdx.gl.glGetUniformLocation(program, "u_fogEnabled");
            uFogStart = Gdx.gl.glGetUniformLocation(program, "u_fogStart");
            uFogScale = Gdx.gl.glGetUniformLocation(program, "u_fogScale");
            uFogColor = Gdx.gl.glGetUniformLocation(program, "u_fogColor");
            uFogAdditive = Gdx.gl.glGetUniformLocation(program, "u_fogAdditive");
            uLandWeightDebug = Gdx.gl.glGetUniformLocation(program, "u_landWeightDebug");
            uLandTileDebug = Gdx.gl.glGetUniformLocation(program, "u_landTileDebug");
            uLandTileColor = Gdx.gl.glGetUniformLocation(program, "u_landTileColor");
            uLandLayerDebug = Gdx.gl.glGetUniformLocation(program, "u_landLayerDebug");
            uLandLayerColors = Gdx.gl.glGetUniformLocation(program, "u_landLayerColors[0]");
            uPointCount = Gdx.gl.glGetUniformLocation(program, "u_pointCount");
            uPointPos = Gdx.gl.glGetUniformLocation(program, "u_pointPos");
            uPointDiffuse = Gdx.gl.glGetUniformLocation(program, "u_pointDiffuse");
            uPointAtten = Gdx.gl.glGetUniformLocation(program, "u_pointAtten");
            uBase = Gdx.gl.glGetUniformLocation(program, "u_base");
            uDark = Gdx.gl.glGetUniformLocation(program, "u_dark");
            uDetail = Gdx.gl.glGetUniformLocation(program, "u_detail");
            uGlow = Gdx.gl.glGetUniformLocation(program, "u_glow");
            uUseDark = Gdx.gl.glGetUniformLocation(program, "u_useDark");
            uUseDetail = Gdx.gl.glGetUniformLocation(program, "u_useDetail");
            uUseGlow = Gdx.gl.glGetUniformLocation(program, "u_useGlow");
            uAmbient = Gdx.gl.glGetUniformLocation(program, "u_ambient");
            uDiffuse = Gdx.gl.glGetUniformLocation(program, "u_diffuse");
            uEmissive = Gdx.gl.glGetUniformLocation(program, "u_emissive");
            uMatAlpha = Gdx.gl.glGetUniformLocation(program, "u_matAlpha");
            uColorMode = Gdx.gl.glGetUniformLocation(program, "u_colorMode");
            uAlphaTest = Gdx.gl.glGetUniformLocation(program, "u_alphaTest");
            uAlphaFunc = Gdx.gl.glGetUniformLocation(program, "u_alphaFunc");
            uAlphaRef = Gdx.gl.glGetUniformLocation(program, "u_alphaRef");
            uBlendMap = Gdx.gl.glGetUniformLocation(program, "u_blendMap");
            uUseBlendMap = Gdx.gl.glGetUniformLocation(program, "u_useBlendMap");
            if (landBlend) {
                for (int i = 0; i < uLandLayers.length; i++) {
                    uLandLayers[i] = Gdx.gl.glGetUniformLocation(program, "u_landLayers[" + i + "]");
                }
                uLandWeights0 = Gdx.gl.glGetUniformLocation(program, "u_landWeights0");
                uLandWeights1 = Gdx.gl.glGetUniformLocation(program, "u_landWeights1");
                uLandCount = Gdx.gl.glGetUniformLocation(program, "u_landCount");
            } else {
                uLandWeights0 = -1;
                uLandWeights1 = -1;
                uLandCount = -1;
            }
            uUvScale = Gdx.gl.glGetUniformLocation(program, "u_uvScale");
            uAdjustCoverage = Gdx.gl.glGetUniformLocation(program, "u_adjustCoverage");
            uClipPlane = Gdx.gl.glGetUniformLocation(program, "u_clipPlane");
            uShadowMap = Gdx.gl.glGetUniformLocation(program, "u_shadowMap");
            uShadowMatrix = Gdx.gl.glGetUniformLocation(program, "u_shadowMatrix");
            uShadowBias = Gdx.gl.glGetUniformLocation(program, "u_shadowBias");
            uShadowEnabled = Gdx.gl.glGetUniformLocation(program, "u_shadowEnabled");
            uBones = skinning ? Gdx.gl.glGetUniformLocation(program, "u_bones[0]") : -1;
            uGrassTime = instanced ? Gdx.gl.glGetUniformLocation(program, "u_grassTime") : -1;
            uGrassWindSpeed = instanced ? Gdx.gl.glGetUniformLocation(program, "u_grassWindSpeed") : -1;
            uGrassPlayerPos = instanced ? Gdx.gl.glGetUniformLocation(program, "u_grassPlayerPos") : -1;
            uGrassStompRange = instanced ? Gdx.gl.glGetUniformLocation(program, "u_grassStompRange") : -1;
            uGrassStompDistance = instanced ? Gdx.gl.glGetUniformLocation(program, "u_grassStompDistance") : -1;
            uGrassStompHeight = instanced ? Gdx.gl.glGetUniformLocation(program, "u_grassStompHeight") : -1;
            uGrassFadeEnd = instanced ? Gdx.gl.glGetUniformLocation(program, "u_grassFadeEnd") : -1;
            uGrassFadeStart = instanced ? Gdx.gl.glGetUniformLocation(program, "u_grassFadeStart") : -1;
        }
    }

    /**
     * One SSAO prepass variant: a world vertex shader (VERT or VERT_SKIN,
     * so skinned actors land at their posed depth) over a fragment that
     * writes the view-space normal. The cutout fragment alpha-tests first,
     * like the shadow depth programs. {@code u_view} already exists on
     * both vertex shaders; the fragment reads it from here.
     */
    private static final class NormalProg {
        final int program;
        final int uMvp;
        final int uModel;
        final int uView;
        final int uClipPlane;
        final int uBones;
        final int uBase;
        final int uUvScale;
        final int uMatAlpha;
        final int uAlphaFunc;
        final int uAlphaRef;
        final int uColorMode;
        final boolean cutout;
        final boolean skinning;

        NormalProg(boolean cutout, boolean skinning) {
            this.cutout = cutout;
            this.skinning = skinning;
            program = compile(skinning ? VERT_SKIN : VERT, cutout ? NORMAL_FRAG_CUTOUT : NORMAL_FRAG);
            uMvp = Gdx.gl.glGetUniformLocation(program, "u_mvp");
            uModel = Gdx.gl.glGetUniformLocation(program, "u_model");
            uView = Gdx.gl.glGetUniformLocation(program, "u_view");
            uClipPlane = Gdx.gl.glGetUniformLocation(program, "u_clipPlane");
            uBones = skinning ? Gdx.gl.glGetUniformLocation(program, "u_bones[0]") : -1;
            uBase = cutout ? Gdx.gl.glGetUniformLocation(program, "u_base") : -1;
            uUvScale = cutout ? Gdx.gl.glGetUniformLocation(program, "u_uvScale") : -1;
            uMatAlpha = cutout ? Gdx.gl.glGetUniformLocation(program, "u_matAlpha") : -1;
            uAlphaFunc = cutout ? Gdx.gl.glGetUniformLocation(program, "u_alphaFunc") : -1;
            uAlphaRef = cutout ? Gdx.gl.glGetUniformLocation(program, "u_alphaRef") : -1;
            uColorMode = cutout ? Gdx.gl.glGetUniformLocation(program, "u_colorMode") : -1;
        }
    }

    public ForwardRenderer() {
        RenderProbe.bind(pipeline);
        RenderProbe.bindSteps(steps);
        steps.setListener(this::captureStep);
        LightProbe.bind(lightSelector);
        ShadowProbe.bind(shadowMap);
        solid = new WorldProg(false, false, false, false);
        cutout = new WorldProg(true, false, false, false);
        land = new WorldProg(false, true, false, false);
        solidSkin = new WorldProg(false, false, false, true);
        cutoutSkin = new WorldProg(true, false, false, true);
        cutoutInstanced = new WorldProg(true, false, false, false, true);
        solidInstanced = new WorldProg(false, false, false, false, true, true);
        cutoutPlacedInstanced = new WorldProg(true, false, false, false, true, true);
        progSolid = solid;
        progCutout = cutout;
        progLand = land;
        progSolidSkin = solidSkin;
        progCutoutSkin = cutoutSkin;
        progCutoutInstanced = cutoutInstanced;
        progSolidInstanced = solidInstanced;
        progCutoutPlacedInstanced = cutoutPlacedInstanced;
        shadowClearOne.clear();
        shadowClearOne.put(1f);
        shadowClearOne.flip();
        // Water program compiles lazily in ensureWater() (first drawWater).
        // Reflection starts tiny and grows to half the window (quarter with
        // DebugVars.reflectionQuarter). Refraction grows
        // to the full window on the first copy, so the blit is one texel per pixel.
        reflectTarget = RenderTargetFactory.create(fboBackend, RenderTargetDesc.rgba("reflection", 1, 1));
        occProgram = compile(OCC_VERT, OCC_FRAG);
        uOccMvp = Gdx.gl.glGetUniformLocation(occProgram, "u_mvp");
        occlusion.init();
        sunVisibility.init();
        refractTarget = RenderTargetFactory.create(fboBackend,
                RenderTargetDesc.rgba("refraction", 1, 1).depthTexture(true));
        // Column-major: scale Y by −1, translate Y by 2 * waterHeight.
        reflectMat.idt();
        reflectMat.val[5] = -1f;
        reflectMat.val[13] = 2f * WaterMesh.HEIGHT;
        initClipControl();
        setClearDepthZero();
    }

    public void render(PerspectiveCamera cam, SceneNode root) {
        render(cam, root, null);
    }

    /** One frame: optional water maps, then sky / land / opaque / water / alpha. */
    public void render(PerspectiveCamera cam, SceneNode root, CellLighting lighting) {
        long thisFrame = frameIndex++;
        frameLighting = lighting;
        // HUD and libGDX bound programs since the last frame. Wrap memory stays.
        glCache.invalidateProgram();
        glErrorPass = "";
        glErrCount = 0;
        // Manual passes report this frame only; a skipped pass reads 0,
        // not a stale count from an earlier frame.
        pipeline.recordDraws(FramePasses.SHADOW, 0);
        pipeline.recordDraws(FramePasses.REFLECTION_SKY, 0);
        pipeline.recordDraws(FramePasses.SKY, 0);
        pipeline.recordDraws(FramePasses.WATER, 0);
        ssaoPrimed = false;
        bloomPrimed = false;
        eyePrimed = false;
        firstPersonDraws = 0;
        // Wash fade is per-frame: drawSky refills it, and frames that
        // skip drawSky entirely (interior, no water) must not wash
        // with last frame's value. drawSky also resets on entry.
        sunglareFadeNow = 0f;
        RenderInspectProbe.beginFrame();
        MeshGpu.drawClock++;
        float frameDt = Gdx.graphics.getDeltaTime();
        waterTime += frameDt;
        flipTime += frameDt;
        cycle.tickWeather(frameDt);
        cycle.evaluate();
        if (lighting != null && lighting.exterior) {
            cycle.applyLighting(lighting);
        }
        if (sun != null) {
            sun.placeTes(cycle.sunPosTes[0], cycle.sunPosTes[1], cycle.sunPosTes[2]);
        }
        if (clouds != null) {
            WeatherState weather = cycle.weather();
            WeatherTable.Row currentRow = cycle.weatherTable().row(weather.current());
            WeatherTable.Row nextRow = weather.next() >= 0
                ? cycle.weatherTable().row(weather.next()) : null;
            // Per-layer storm attitudes (sky.cpp:562-568 @ f4bec41):
            // each weather row's particle effect against the player
            // position, here the camera in TES ground axes, the same
            // seam the rain/particle steps below use. Identity
            // outside Ashstorm/Blight, as upstream.
            clouds.setWeatherLayers(cycle.hour,
                currentRow.cloudTexture, currentRow.cloudSpeed,
                nextRow == null ? "" : nextRow.cloudTexture,
                nextRow == null ? currentRow.cloudSpeed : nextRow.cloudSpeed,
                weather.cloudBlend(), weather.blendFactor(),
                currentRow.particleEffect,
                nextRow == null ? "" : nextRow.particleEffect,
                cam.position.x, -cam.position.z);
        }
        // Moons: lazy models (fallback map seeds after construction),
        // states recomputed from day/hour every frame (batch next23 slice 2).
        if (masserModel == null) {
            masserModel = MoonModel.fromFallback("Masser");
        }
        if (secundaModel == null) {
            secundaModel = MoonModel.fromFallback("Secunda");
        }
        masserState = masserModel.calculateState(cycle.day, cycle.hour);
        secundaState = secundaModel.calculateState(cycle.day, cycle.hour);
        if (masser != null) {
            masser.place(masserState);
        }
        if (secunda != null) {
            secunda.place(secundaState);
        }
        // Shadow program set for this frame. Interiors, night, and a black sun skip the pass
        // and keep the plain programs. ensureShadowPrograms runs last so it stays lazy.
        frameShadows = shadowsWanted && lighting != null && lighting.exterior
            && cycle.sunAlpha > 0.01f && sunIsUp(lighting) && ensureShadowPrograms();
        progSolid = frameShadows ? solidSh : solid;
        progCutout = frameShadows ? cutoutSh : cutout;
        progLand = frameShadows ? landSh : land;
        progSolidSkin = frameShadows ? solidSkinSh : solidSkin;
        progCutoutSkin = frameShadows ? cutoutSkinSh : cutoutSkin;
        progCutoutInstanced = frameShadows ? cutoutInstancedSh : cutoutInstanced;
        progSolidInstanced = frameShadows ? solidInstancedSh : solidInstanced;
        progCutoutPlacedInstanced = frameShadows ? cutoutPlacedInstancedSh : cutoutPlacedInstanced;
        shadowsActive = frameShadows;
        if (!frameShadows) {
            ShadowProbe.recordFrame(false, 0, 0);
        }
        lightSelector.resetStats();
        if (lighting != null) {
            fillEngineLights(lighting.lights);
        }
        if (gpuTimer == null && io.github.jvmmw.debug.DebugVars.gpuTimers) {
            gpuTimer = new GpuPassTimer();
        }
        if (gpuTimer != null) {
            gpuTimer.beginFrame(profiler);
        } else if (profiler != null) {
            profiler.setGpuEnabled(false);
            profiler.setGpuWaterFrame(false);
        }
        try {
            clipTo(GL_ZERO_TO_ONE);
            boolean water = collectWater(root);
            // One cut: eye strictly under WaterMesh.HEIGHT. The shader uses that same height.
            surfaceEyeY = cam.position.y;
            shaderUnder = WaterMesh.eyeBelow(cam.position.y);
            boolean underwater = water && shaderUnder;
            fogUnder = underwater;
            // Underwater the sun's hard shadow shapes read wrong on the seabed
            // (long dark smudges from casters above the surface). Drop shadow
            // receiving for this frame; fog + diffuse carry the depth cue.
            if (underwater && frameShadows) {
                frameShadows = false;
                progSolid = solid;
                progCutout = cutout;
                progLand = land;
                progSolidSkin = solidSkin;
                progCutoutSkin = cutoutSkin;
                progCutoutInstanced = cutoutInstanced;
                progSolidInstanced = solidInstanced;
                progCutoutPlacedInstanced = cutoutPlacedInstanced;
                shadowsActive = false;
                ShadowProbe.recordFrame(false, 0, 0);
            }
            // Rain streaks ride the normal alpha pool (batch next30
            // slice 2): exterior main view only, never reflection
            // (node.actor), never underwater/interior.
            rain.attach(root);
            rain.step(frameDt,
                    cam.position.x, -cam.position.z, cam.position.y,
                    cam.direction.x, -cam.direction.z, cam.direction.y,
                    cycle.precipRow, cycle.precipAlpha, cycle.windSpeed, cycle.precipGravity,
                    lighting != null && lighting.exterior && !underwater);
            bindWeatherEmitters();
            weatherParticles.attach(root);
            weatherParticles.step(frameDt,
                    cam.position.x, -cam.position.z, cam.position.y,
                    cam.direction.x, -cam.direction.z, cam.direction.y,
                    cycle.precipRow, cycle.precipAlpha, cycle.windSpeed,
                    lighting != null && lighting.exterior && !underwater);
            occlusion.advanceFrame();
            sunVisibility.advanceFrame(frameDt);
            PerfTrace.begin("water.query");
            try {
                noteOcclusion(occlusion.poll());
            } finally {
                PerfTrace.end();
            }
            boolean plane = water && waterPlaneInFrustum(cam);
            if (!plane) {
                holdWater(false);
            }
            // Until the first answer, a plane inside the camera still gets a mirror.
            boolean surfaceVisible = waterShown || !occlusion.supported() || !occlusionKnown;
            boolean seeSurface = plane && surfaceVisible;
            boolean seeReflect = RedrawCull.shouldRenderReflection(water, plane, underwater, surfaceVisible);
            if (frameShadows) {
                long shadowStart = System.nanoTime();
                renderShadowPass(cam, root, lighting);
                shadowMs = (System.nanoTime() - shadowStart) / 1_000_000f;
                chkGl("shadow");
                if (shadowMap.target() != null) {
                    steps.report("00-shadow-depth", DebugVars.dumpSteps);
                }
            } else {
                shadowMs = 0f;
            }
            // Alternate-frame gate (ReflectionCadenceRules, off by
            // default): with it on, odd frames reuse the previous
            // reflectTarget (the water shader samples it every frame
            // it draws) unless validity rules force a render — first
            // frame of a stretch, size change, or water-state change.
            // Gate off always renders here, exactly as before; the
            // main-view frustum re-sync below keeps culling correct
            // on frames the mirror is skipped.
            if (seeReflect && ensureReflectSize()) {
                boolean waterStateChanged = !prevSeeReflect || root != reflectRoot;
                if (ReflectionCadenceRules.shouldRender(DebugVars.reflectionAlternateFrame,
                        thisFrame, reflectValid, reflectSizeChanged, waterStateChanged)) {
                    waterRtt = true;
                    if (profiler != null) {
                        profiler.setRtt(true);
                    }
                    beginTimed(FrameProfiler.RTT_REFLECT);
                    try {
                        renderReflection(cam, root, lighting);
                    } finally {
                        endTimed(FrameProfiler.RTT_REFLECT);
                    }
                    chkGl("reflect");
                    if (profiler != null) {
                        profiler.setRtt(false);
                    }
                    waterRtt = false;
                    reflectValid = true;
                    reflectRoot = root;
                }
            } else if (seeReflect) {
                // ensureReflectSize failed: do not trust old contents next frame.
                reflectValid = false;
            }
            prevSeeReflect = seeReflect;
            if (!seeReflect) {
                reflectValid = false;
            }
            // Main view. Clip plane off; water cameras used it to hide the other side of the surface.
            // Set the clear color explicitly: bindMainTarget clears with
            // whatever an earlier pass left behind (black from the avatar
            // preview, dark from a loading reflection), and the sky dome's
            // faded bottom rows blend over it — looking up with no water
            // reflection that frame showed a black horizon.
            if (underwater && lighting != null) {
                lighting.underwaterFogColor(uwFog);
                Gdx.gl.glClearColor(uwFog[0], uwFog[1], uwFog[2], 1f);
            } else if (lighting != null) {
                Gdx.gl.glClearColor(lighting.fogColor[0], lighting.fogColor[1], lighting.fogColor[2], 1f);
            } else {
                Gdx.gl.glClearColor(0.08f, 0.09f, 0.12f, 1f);
            }
            bindMainTarget();
            refreshDrawCombined(cam);
            Gdx.gl.glDisable(GL_CLIP_DISTANCE0);
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
            Gdx.gl.glDepthMask(true);
            Gdx.gl.glEnable(GL20.GL_CULL_FACE);
            Gdx.gl.glCullFace(GL20.GL_BACK);
            if (water || (lighting != null && lighting.exterior)) {
                beginTimed(FrameProfiler.SKY);
                try {
                    drawSky(cam, false, underwater ? lighting : null);
                } finally {
                    endTimed(FrameProfiler.SKY);
                }
                chkGl("sky");
            }
            dumpStep("01-sky");
            prepareWorldPrograms(cam, lighting, false, underwater, 0f, 0f, 0f, 1f, frameShadows);
            // The engine cull frustum only refreshes here and in the reflection pass;
            // without this it goes stale on frames where no reflection ran (looking
            // up, away from water), which culled body parts and passed everything else.
            syncFrustum(cam);
            // One walk for land, solid meshes, and leaves. Pass 1 draws first.
            beginTimed(FrameProfiler.TERRAIN);
            try {
                collectVisible(cam, root, false);
                // SSAO prepass over the just-collected opaque subset. It
                // rebinds the scene target before returning, so the terrain
                // draws below see the same state as without SSAO.
                ssaoPrimed = prepareSsaoFrame(cam);
                if (steps.anyArmed(DebugVars.dumpSteps, "02a-terrain-nofog", "02b-terrain-fog",
                        "02c-terrain-nolights", "02d-terrain-albedo", "02e-terrain-weightsum",
                        "02f-terrain-tiles", "02g-terrain-layers")) {
                    // Before/after fog pair: draw terrain with the fog
                    // mix off, snapshot, clear depth (sky colour stays),
                    // then draw it again with fog on.
                    useWorld(progLand);
                    bindLighting(lighting, true, false);
                    drawCollected(cam, 1, lighting, false);
                    dumpStep("02a-terrain-nofog");
                    Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
                    Gdx.gl30.glClearBufferfv(GL30.GL_DEPTH, 0, depthClear);
                    useWorld(progLand);
                    bindLighting(lighting, false, underwater);
                    drawCollected(cam, 1, lighting, false);
                    dumpStep("02b-terrain-fog");
                    // Shading isolation: same terrain with point lights
                    // off, then with flat ambient and no sun (albedo).
                    Gdx.gl30.glClearBufferfv(GL30.GL_DEPTH, 0, depthClear);
                    suppressPointLights = true;
                    useWorld(progLand);
                    Gdx.gl.glUniform1i(uPointCount, 0);
                    useWorld(progSolid);
                    Gdx.gl.glUniform1i(uPointCount, 0);
                    drawCollected(cam, 1, lighting, false);
                    dumpStep("02c-terrain-nolights");
                    Gdx.gl30.glClearBufferfv(GL30.GL_DEPTH, 0, depthClear);
                    flatAlbedo = true;
                    prepareWorldPrograms(cam, lighting, false, underwater, 0f, 0f, 0f, 1f, frameShadows);
                    useWorld(progLand);
                    Gdx.gl.glUniform1i(uPointCount, 0);
                    useWorld(progSolid);
                    Gdx.gl.glUniform1i(uPointCount, 0);
                    drawCollected(cam, 1, lighting, false);
                    dumpStep("02d-terrain-albedo");
                    flatAlbedo = false;
                    suppressPointLights = false;
                    // Weight-sum visualization: additive chunks add their
                    // own sum, so the final image shows the per-pixel total.
                    Gdx.gl30.glClearBufferfv(GL30.GL_DEPTH, 0, depthClear);
                    landWeightDebug = true;
                    prepareWorldPrograms(cam, lighting, true, underwater, 0f, 0f, 0f, 1f, frameShadows);
                    drawCollected(cam, 1, lighting, false);
                    dumpStep("02e-terrain-weightsum");
                    landWeightDebug = false;
                    // Tile-extents view: flat per-tile colors, no lights.
                    Gdx.gl30.glClearBufferfv(GL30.GL_DEPTH, 0, depthClear);
                    landTileDebug = true;
                    flatAlbedo = true;
                    suppressPointLights = true;
                    prepareWorldPrograms(cam, lighting, true, underwater, 0f, 0f, 0f, 1f, frameShadows);
                    useWorld(progLand);
                    Gdx.gl.glUniform1i(uPointCount, 0);
                    useWorld(progSolid);
                    Gdx.gl.glUniform1i(uPointCount, 0);
                    drawCollected(cam, 1, lighting, false);
                    dumpStep("02f-terrain-tiles");
                    landTileDebug = false;
                    flatAlbedo = false;
                    suppressPointLights = false;
                    // Per-layer colors: blend zones mix, broken weights stand out.
                    Gdx.gl30.glClearBufferfv(GL30.GL_DEPTH, 0, depthClear);
                    landLayerDebug = true;
                    flatAlbedo = true;
                    suppressPointLights = true;
                    prepareWorldPrograms(cam, lighting, true, underwater, 0f, 0f, 0f, 1f, frameShadows);
                    useWorld(progLand);
                    Gdx.gl.glUniform1i(uPointCount, 0);
                    useWorld(progSolid);
                    Gdx.gl.glUniform1i(uPointCount, 0);
                    drawCollected(cam, 1, lighting, false);
                    dumpStep("02g-terrain-layers");
                    landLayerDebug = false;
                    flatAlbedo = false;
                    suppressPointLights = false;
                    Gdx.gl30.glClearBufferfv(GL30.GL_DEPTH, 0, depthClear);
                    prepareWorldPrograms(cam, lighting, false, underwater, 0f, 0f, 0f, 1f, frameShadows);
                    drawCollected(cam, 1, lighting, false);
                } else {
                    drawCollected(cam, 1, lighting, false);
                }
            } finally {
                endTimed(FrameProfiler.TERRAIN);
            }
            chkGl("terrain");
            beginTimed(FrameProfiler.OPAQUE);
            try {
                if (steps.anyArmed(DebugVars.dumpSteps, "03a-opaque-nofog", "03b-opaque-fog")) {
                    // Before/after fog pair like terrain: the opaque
                    // pass with fog off, then depth cleared and terrain
                    // plus opaque redrawn with fog on (the normal look).
                    prepareWorldPrograms(cam, lighting, true, underwater, 0f, 0f, 0f, 1f, frameShadows);
                    drawCollected(cam, 0, lighting, false);
                    dumpStep("03a-opaque-nofog");
                    Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
                    Gdx.gl30.glClearBufferfv(GL30.GL_DEPTH, 0, depthClear);
                    prepareWorldPrograms(cam, lighting, false, underwater, 0f, 0f, 0f, 1f, frameShadows);
                    drawCollected(cam, 1, lighting, false);
                    drawCollected(cam, 0, lighting, false);
                    dumpStep("03b-opaque-fog");
                } else {
                    drawCollected(cam, 0, lighting, false);
                    dumpStep("03-opaque");
                }
            } finally {
                endTimed(FrameProfiler.OPAQUE);
            }
            chkGl("opaque");
            // Depth is land and buildings. Ask whether the water quad is in front
            // of that, without writing color or depth. The answer is used next frames.
            if (plane) {
                PerfTrace.begin("water.occlude");
                try {
                    queryWater(root);
                } finally {
                    PerfTrace.end();
                }
            }
            if (!underwater) {
                PerfTrace.begin("sun.occlude");
                try {
                    querySun(cam);
                } finally {
                    PerfTrace.end();
                }
            }
            // The seafloor is in the window now. Copy it before the water plane
            // covers those pixels. The plane still draws when the copy is skipped.
            // Underwater still copies: the shader samples that picture, not the mirror.
            if (seeSurface) {
                beginTimed(FrameProfiler.RTT_REFRACT);
                try {
                    copyMainToRefraction();
                } finally {
                    endTimed(FrameProfiler.RTT_REFRACT);
                }
            }
            if (water) {
                beginTimed(FrameProfiler.WATER);
                try {
                    drawWater(cam, root, lighting, underwater);
                } finally {
                    endTimed(FrameProfiler.WATER);
                }
                chkGl("water");
            }
            dumpStep("04-water");
            prepareWorldPrograms(cam, lighting, false, underwater, 0f, 0f, 0f, 1f, frameShadows);
            // Pass 2 last: alpha blend (leaves, glass). Depth is already filled.
            beginTimed(FrameProfiler.ALPHA);
            try {
                drawCollected(cam, 2, lighting, false);
            } finally {
                endTimed(FrameProfiler.ALPHA);
            }
            chkGl("alpha");
            dumpStep("05-alpha");
            // First-person pass: depth-cleared draw into the still-bound
            // scene target after every main draw. Before runSsaoPass on
            // purpose: the framebuffer is still the scene target and the
            // world programs are still prepared, so no rebind/re-prepare
            // is needed; the MSAA resolve inside runSsaoPass then carries
            // FP pixels into the composite exactly like upstream, where
            // FBO_FirstPerson shares the scene colour target.
            if (fpPooled > 0 && FirstPersonRules.shouldSeparate(
                    DebugVars.firstPersonPass && !firstPersonBroken, false)) {
                drawFirstPersonPass(cam, lighting);
            }
            dumpStep("05b-firstperson");
            if (ssaoPrimed) {
                runSsaoPass(cam);
            }
            dumpStep("06-ssao-ao");
            dumpStep("06b-ssao-prepass");
            Gdx.gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL);
            Gdx.gl.glFrontFace(GL20.GL_CCW);
            if (glCache.bindProgram(0)) {
                Gdx.gl.glUseProgram(0);
            }
            Gdx.gl30.glBindVertexArray(0);
            // Bloom taps the finished scene color before present, so
            // every present path (SSAO composite, MSAA blit, plain blit)
            // carries it; fail-open inside, like runSsaoPass.
            runBloomPass();
            runEyeAdaptationPass(frameDt);
            presentScene();
            // Sunglare wash: over the presented frame, under any UI the
            // app draws next. Runs on every present path (SSAO composite,
            // MSAA blit, plain blit), so no SSAO/MSAA branch is missed.
            drawSunglareWash();
        } finally {
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            clipTo(GL_NEGATIVE_ONE_TO_ONE);
            if (gpuTimer != null) gpuTimer.finishFrame();
        }
    }

    private static boolean shadowWantedDefault() {
        String v = System.getProperty("jvmmw.debug.shadows");
        if (v == null) {
            return true;
        }
        v = v.trim();
        return !(v.equals("0") || v.equalsIgnoreCase("false") || v.equalsIgnoreCase("off")
            || v.equalsIgnoreCase("no"));
    }

    private static float floatProp(String key, float fallback) {
        String v = System.getProperty(key);
        if (v == null) {
            return fallback;
        }
        try {
            float f = Float.parseFloat(v.trim());
            return Float.isFinite(f) ? f : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int intProp(String key, int fallback) {
        String v = System.getProperty(key);
        if (v == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Sun contributes light: a real direction and a non-black diffuse. */
    private static boolean sunIsUp(CellLighting lighting) {
        float dx = lighting.sunDir[0];
        float dy = lighting.sunDir[1];
        float dz = lighting.sunDir[2];
        if (dx * dx + dy * dy + dz * dz < 1e-4f) {
            return false;
        }
        return lighting.sunDiffuse[0] + lighting.sunDiffuse[1] + lighting.sunDiffuse[2] > 0.06f;
    }

    private float shadowHalf() {
        float half = shadowBoxHalf;
        return half > 1f ? half : 2500f;
    }

    /**
     * Compile the SHADOWS variants and depth programs and make the shadow
     * target, once. Lazy so a shadows-off start pays nothing. A failure
     * latches off for the session; the plain programs keep drawing.
     */
    private boolean ensureShadowPrograms() {
        if (shadowProgsReady) {
            return true;
        }
        if (shadowBroken) {
            return false;
        }
        int solidProg = 0;
        int cutoutProg = 0;
        int landProg = 0;
        int solidSkinProg = 0;
        int cutoutSkinProg = 0;
        int depthSolid = 0;
        int depthCut = 0;
        int depthSolidSkin = 0;
        int depthCutSkin = 0;
        try {
            int w = Gdx.graphics.getWidth();
            int h = Gdx.graphics.getHeight();
            if (w >= 1 && h >= 1) {
                // Sizes the scene target so floatDepth is known before the shadow depth texture.
                ensureScene(w, h);
            }
            WorldProg sSh = new WorldProg(false, false, true, false);
            sSh.ensure();
            solidProg = sSh.program;
            WorldProg cSh = new WorldProg(true, false, true, false);
            cSh.ensure();
            cutoutProg = cSh.program;
            WorldProg lSh = new WorldProg(false, true, true, false);
            lSh.ensure();
            landProg = lSh.program;
            WorldProg ssSh = new WorldProg(false, false, true, true);
            ssSh.ensure();
            solidSkinProg = ssSh.program;
            WorldProg csSh = new WorldProg(true, false, true, true);
            csSh.ensure();
            cutoutSkinProg = csSh.program;
            WorldProg ciSh = new WorldProg(true, false, true, false, true);
            ciSh.ensure();
            WorldProg siSh = new WorldProg(false, false, true, false, true, true);
            siSh.ensure();
            WorldProg cpSh = new WorldProg(true, false, true, false, true, true);
            cpSh.ensure();
            depthSolid = compile(VERT, DEPTH_FRAG);
            depthSolidInstancedProg = compile(GrassInstancedMesh.VERT_INSTANCED_PLACED, DEPTH_FRAG);
            depthCutoutInstancedProg = compile(GrassInstancedMesh.VERT_INSTANCED_PLACED, DEPTH_FRAG_CUTOUT);
            depthCut = compile(VERT, DEPTH_FRAG_CUTOUT);
            depthSolidSkin = compile(VERT_SKIN, DEPTH_FRAG);
            depthCutSkin = compile(VERT_SKIN, DEPTH_FRAG_CUTOUT);
            if (!shadowMap.ensureTarget(fboBackend)) {
                throw new IllegalStateException("shadow target");
            }
            solidSh = sSh;
            cutoutSh = cSh;
            landSh = lSh;
            solidSkinSh = ssSh;
            cutoutSkinSh = csSh;
            cutoutInstancedSh = ciSh;
            solidInstancedSh = siSh;
            cutoutPlacedInstancedSh = cpSh;
            depthSolidProg = depthSolid;
            depthCutoutProg = depthCut;
            depthSolidSkinProg = depthSolidSkin;
            depthCutoutSkinProg = depthCutSkin;
            dSolidSkinBones = Gdx.gl.glGetUniformLocation(depthSolidSkinProg, "u_bones[0]");
            dCutSkinBones = Gdx.gl.glGetUniformLocation(depthCutoutSkinProg, "u_bones[0]");
            dSolidSkinMvp = Gdx.gl.glGetUniformLocation(depthSolidSkinProg, "u_mvp");
            dSolidSkinModel = Gdx.gl.glGetUniformLocation(depthSolidSkinProg, "u_model");
            dSolidSkinView = Gdx.gl.glGetUniformLocation(depthSolidSkinProg, "u_view");
            dCutSkinMvp = Gdx.gl.glGetUniformLocation(depthCutoutSkinProg, "u_mvp");
            dCutSkinModel = Gdx.gl.glGetUniformLocation(depthCutoutSkinProg, "u_model");
            dCutSkinView = Gdx.gl.glGetUniformLocation(depthCutoutSkinProg, "u_view");
            dCutSkinBase = Gdx.gl.glGetUniformLocation(depthCutoutSkinProg, "u_base");
            dCutSkinUvScale = Gdx.gl.glGetUniformLocation(depthCutoutSkinProg, "u_uvScale");
            dCutSkinMatAlpha = Gdx.gl.glGetUniformLocation(depthCutoutSkinProg, "u_matAlpha");
            dCutSkinAlphaFunc = Gdx.gl.glGetUniformLocation(depthCutoutSkinProg, "u_alphaFunc");
            dCutSkinAlphaRef = Gdx.gl.glGetUniformLocation(depthCutoutSkinProg, "u_alphaRef");
            dCutSkinColorMode = Gdx.gl.glGetUniformLocation(depthCutoutSkinProg, "u_colorMode");
            dSolidInstMvp = Gdx.gl.glGetUniformLocation(depthSolidInstancedProg, "u_mvp");
            dSolidInstModel = Gdx.gl.glGetUniformLocation(depthSolidInstancedProg, "u_model");
            dSolidInstView = Gdx.gl.glGetUniformLocation(depthSolidInstancedProg, "u_view");
            dCutInstMvp = Gdx.gl.glGetUniformLocation(depthCutoutInstancedProg, "u_mvp");
            dCutInstModel = Gdx.gl.glGetUniformLocation(depthCutoutInstancedProg, "u_model");
            dCutInstView = Gdx.gl.glGetUniformLocation(depthCutoutInstancedProg, "u_view");
            dCutInstBase = Gdx.gl.glGetUniformLocation(depthCutoutInstancedProg, "u_base");
            dCutInstUvScale = Gdx.gl.glGetUniformLocation(depthCutoutInstancedProg, "u_uvScale");
            dCutInstMatAlpha = Gdx.gl.glGetUniformLocation(depthCutoutInstancedProg, "u_matAlpha");
            dCutInstAlphaFunc = Gdx.gl.glGetUniformLocation(depthCutoutInstancedProg, "u_alphaFunc");
            dCutInstAlphaRef = Gdx.gl.glGetUniformLocation(depthCutoutInstancedProg, "u_alphaRef");
            dCutInstColorMode = Gdx.gl.glGetUniformLocation(depthCutoutInstancedProg, "u_colorMode");
            dSolidMvp = Gdx.gl.glGetUniformLocation(depthSolidProg, "u_mvp");
            dSolidModel = Gdx.gl.glGetUniformLocation(depthSolidProg, "u_model");
            dSolidView = Gdx.gl.glGetUniformLocation(depthSolidProg, "u_view");
            dCutMvp = Gdx.gl.glGetUniformLocation(depthCutoutProg, "u_mvp");
            dCutModel = Gdx.gl.glGetUniformLocation(depthCutoutProg, "u_model");
            dCutView = Gdx.gl.glGetUniformLocation(depthCutoutProg, "u_view");
            dCutBase = Gdx.gl.glGetUniformLocation(depthCutoutProg, "u_base");
            dCutUvScale = Gdx.gl.glGetUniformLocation(depthCutoutProg, "u_uvScale");
            dCutMatAlpha = Gdx.gl.glGetUniformLocation(depthCutoutProg, "u_matAlpha");
            dCutAlphaFunc = Gdx.gl.glGetUniformLocation(depthCutoutProg, "u_alphaFunc");
            dCutAlphaRef = Gdx.gl.glGetUniformLocation(depthCutoutProg, "u_alphaRef");
            dCutColorMode = Gdx.gl.glGetUniformLocation(depthCutoutProg, "u_colorMode");
            shadowProgsReady = true;
            return true;
        } catch (RuntimeException e) {
            shadowBroken = true;
            Gdx.app.log("ForwardRenderer", "shadows unavailable", e);
            if (solidProg != 0) {
                Gdx.gl.glDeleteProgram(solidProg);
            }
            if (cutoutProg != 0) {
                Gdx.gl.glDeleteProgram(cutoutProg);
            }
            if (landProg != 0) {
                Gdx.gl.glDeleteProgram(landProg);
            }
            if (solidSkinProg != 0) {
                Gdx.gl.glDeleteProgram(solidSkinProg);
            }
            if (cutoutSkinProg != 0) {
                Gdx.gl.glDeleteProgram(cutoutSkinProg);
            }
            if (depthSolidSkin != 0) {
                Gdx.gl.glDeleteProgram(depthSolidSkin);
            }
            if (depthCutSkin != 0) {
                Gdx.gl.glDeleteProgram(depthCutSkin);
            }
            if (depthSolid != 0) {
                Gdx.gl.glDeleteProgram(depthSolid);
            }
            if (depthCut != 0) {
                Gdx.gl.glDeleteProgram(depthCut);
            }
            return false;
        }
    }

    /**
     * Depth-only pass into the shadow target. Standard depth state under
     * NEGATIVE_ONE_TO_ONE clip: less-than test, clear to 1. The reversed-Z
     * main state is restored before returning.
     */
    private void renderShadowPass(PerspectiveCamera cam, SceneNode root, CellLighting lighting) {
        computeShadowCamera(cam, lighting);
        shadowDraws = 0;
        shadowTris = 0;
        shadowMap.beginPass(shadowPassState);
        castShadowNode(root);
        shadowMap.endPass(shadowPassState);
        pipeline.recordDraws(FramePasses.SHADOW, shadowDraws);
        ShadowProbe.recordFrame(true, shadowDraws, shadowTris);
    }

    /**
     * Feeds the sun direction and the ground-under-eye center to the engine
     * shadow cascade, then copies its matrices into the libGDX holders the
     * uploads below use. Centering on the ground keeps the terrain inside
     * the fixed near/far span at any eye height.
     */
    private void computeShadowCamera(PerspectiveCamera cam, CellLighting lighting) {
        float centerY = cam.position.y;
        if (lighting != null && lighting.horizonHeights != null) {
            float groundY = lighting.horizonAt(cam.position.x, -cam.position.z);
            if (Float.isFinite(groundY)) {
                centerY = Math.min(groundY, cam.position.y);
            }
        }
        shadowMap.compute(lighting.sunDir[0], lighting.sunDir[1], lighting.sunDir[2],
            cam.position.x, centerY, cam.position.z, shadowHalf());
        shadowView.set(shadowMap.viewMatrix());
        shadowCombined.set(shadowMap.combinedMatrix());
        shadowMatrix.set(shadowMap.biasMatrix());
    }

    /** True when the world box overlaps the shadow ortho box in light view space. */
    private boolean inShadowViewBox(BoundingBox box) {
        return RedrawCull.worldBoxInShadowView(shadowMap.viewMatrix(),
            box.min.x, box.min.y, box.min.z, box.max.x, box.max.y, box.max.z,
            shadowMap.halfSize(), shadowMap.near(), shadowMap.far());
    }

    /**
     * Caster walk: terrain (near and far chunks) and opaque meshes whose
     * world box meets the shadow box, plus alpha-tested cutouts drawn with
     * the cutout depth program. Water, sky, blended, and debug draws skip.
     * Hidden subtrees skip too, matching the main walk. A mesh with no
     * indices draws nothing, and a repeat terrain layer on one node (the
     * same shared geometry under another texture) writes the same depths
     * again, so both skip. The per-mesh box is the instance's posed-vertex
     * box, which sits inside the rest-pose corner box.
     */
    private void castShadowNode(SceneNode node) {
        if (!node.visible || node.debugDraw) {
            return;
        }
        if ("pathgrid-debug".equals(node.name) && !PathgridDebug.visible) {
            return;
        }
        if ("navmesh-debug".equals(node.name) && !NavmeshDebug.visible) {
            return;
        }
        if ("bullet-debug".equals(node.name) && !BulletColliderDebug.visible) {
            return;
        }
        if (node.chunk && node.boundReady) {
            aabbMin.set(node.bMinX - CHUNK_PAD, node.bMinY - CHUNK_PAD, node.bMinZ - CHUNK_PAD);
            aabbMax.set(node.bMaxX + CHUNK_PAD, node.bMaxY + CHUNK_PAD, node.bMaxZ + CHUNK_PAD);
            cullBox.set(aabbMin, aabbMax);
            if (!inShadowViewBox(cullBox)) {
                return;
            }
        }
        if (node.placedBatchNode) {
            if (!node.meshes.isEmpty()) {
                MeshInstance bi = node.meshes.get(0);
                if (bi.placedBatch != null) {
                    drawDepthBatch(node, bi);
                }
            }
            return;
        }
        if (!node.skipMeshes) {
            float[] castTerrainVerts = null;
            short[] castTerrainIndices = null;
            int castTerrainPrimitive = 0;
            boolean castTerrainCull = true;
            for (int i = 0; i < node.meshes.size(); i++) {
                MeshInstance inst = node.meshes.get(i);
                MeshGpu mesh = inst.mesh;
                // Groundcover casts no shadow in v1 (batch next25).
                if (mesh.waterShader || mesh.skyShader || mesh.groundcover) {
                    continue;
                }
                // Covered instances cast via their tile batch node instead.
                if (inst.placedBatch != null) {
                    continue;
                }
                // True blends cast no depth. Alpha-tested meshes
                // (blend plus test, common on apparel NIFs) are
                // depth-opaque and must cast via the cutout branch
                // in drawDepthMesh, or the torso shadow vanishes
                // while limbs (test-only) still cast.
                if (mesh.alphaBlend && !mesh.alphaTest && !mesh.terrainPass) {
                    continue;
                }
                if (mesh.terrainPass && castTerrainVerts == mesh.verts
                        && castTerrainIndices == mesh.indices
                        && mesh.primitive == castTerrainPrimitive && mesh.cull == castTerrainCull) {
                    continue;
                }
                cullBox.inf();
                inst.expandWorldAabb(node.world, cullBox);
                boolean boxValid = cullBox.isValid();
                boolean overlaps = boxValid && inShadowViewBox(cullBox);
                if (!RedrawCull.casterKept(boxValid, overlaps, mesh.indexCount)) {
                    continue;
                }
                drawDepthMesh(node, inst);
                if (mesh.terrainPass) {
                    castTerrainVerts = mesh.verts;
                    castTerrainIndices = mesh.indices;
                    castTerrainPrimitive = mesh.primitive;
                    castTerrainCull = mesh.cull;
                }
            }
        }
        for (int i = 0; i < node.children.size(); i++) {
            castShadowNode(node.children.get(i));
        }
    }

    private void drawDepthMesh(SceneNode node, MeshInstance inst) {
        MeshGpu mesh = inst.mesh;
        // Discard only where the main pass discards: test-only meshes
        // draw with the cutout program. Blend-plus-test meshes draw
        // solid in the main pass, so they must cast solid here too —
        // cutout depth would punch a texture-alpha hole in the shadow.
        boolean cut = mesh.alphaTest && !mesh.alphaBlend && !mesh.terrainPass;
        // Skinning casters use the VERT_SKIN depth variants so the shadow
        // matches the posed GPU body, not the bind pose in the VBO.
        boolean skin = gpuSkinActive(inst)
            && (cut ? depthCutoutSkinProg != 0 : depthSolidSkinProg != 0);
        int prog = cut ? (skin ? depthCutoutSkinProg : depthCutoutProg)
            : (skin ? depthSolidSkinProg : depthSolidProg);
        if (glCache.bindProgram(prog)) {
            Gdx.gl.glUseProgram(prog);
        }
        mvp.set(shadowCombined).mul(node.world);
        // Locations belong to one program each; pick the set matching
        // the program bound above (skin or not, cutout or not).
        int locMvp = skin ? (cut ? dCutSkinMvp : dSolidSkinMvp) : (cut ? dCutMvp : dSolidMvp);
        int locModel = skin ? (cut ? dCutSkinModel : dSolidSkinModel) : (cut ? dCutModel : dSolidModel);
        int locView = skin ? (cut ? dCutSkinView : dSolidSkinView) : (cut ? dCutView : dSolidView);
        if (cut) {
            upload(locMvp, mvp);
            upload(locModel, node.world);
            upload(locView, shadowView);
            Gdx.gl.glUniform1i(skin ? dCutSkinBase : dCutBase, 0);
            Gdx.gl.glUniform1f(skin ? dCutSkinUvScale : dCutUvScale, mesh.uvScale);
            Gdx.gl.glUniform1f(skin ? dCutSkinMatAlpha : dCutMatAlpha, mesh.matAlpha);
            Gdx.gl.glUniform1i(skin ? dCutSkinAlphaFunc : dCutAlphaFunc, mesh.alphaFunc);
            Gdx.gl.glUniform1f(skin ? dCutSkinAlphaRef : dCutAlphaRef, mesh.alphaRef);
            Gdx.gl.glUniform1i(skin ? dCutSkinColorMode : dCutColorMode, mesh.colorMode);
            if (skin) {
                uploadSkinBones(dCutSkinBones, inst.skinBones16);
            }
            tickFlipTexture(mesh);
            bindUnit(GL20.GL_TEXTURE0, mesh.baseTex, mesh.baseWrapS, mesh.baseWrapT);
        } else {
            upload(locMvp, mvp);
            upload(locModel, node.world);
            upload(locView, shadowView);
            if (skin) {
                uploadSkinBones(dSolidSkinBones, inst.skinBones16);
            }
        }
        if (mesh.cull) {
            Gdx.gl.glEnable(GL20.GL_CULL_FACE);
            Gdx.gl.glCullFace(GL20.GL_BACK);
        } else {
            Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        }
        // Match the main pass: flipped-winding instances (some torso
        // bones) need CW front faces or every triangle is culled as a
        // back face from the sun and the part casts no shadow.
        Gdx.gl.glFrontFace(inst.frontClockwise ? GL20.GL_CW : GL20.GL_CCW);
        Gdx.gl30.glBindVertexArray(mesh.vao);
        Gdx.gl.glDrawElements(mesh.primitive, mesh.indexCount, GL20.GL_UNSIGNED_SHORT, 0);
        shadowDraws++;
        shadowTris += mesh.indexCount / 3;
        if (RenderInspectProbe.isTraced(node)) {
            RenderInspectProbe.recordDrawTraced(FramePasses.SHADOW, mesh.indexCount, node.name,
                "prog=" + (cut ? "depth-cutout" : "depth-solid") + (skin ? "-skin" : "")
                    + " tris=" + (mesh.indexCount / 3)
                    + " tex0=" + mesh.baseTex + " cull=" + (mesh.cull ? 1 : 0));
        }
    }

    /** Instanced depth draw for a placed batch node; covered instances skip per-mesh casting. */
    private void drawDepthBatch(SceneNode node, MeshInstance inst) {
        MeshGpu mesh = inst.mesh;
        // Batches are never alpha-blended, so alphaTest means cutout depth.
        boolean cut = mesh.alphaTest && depthCutoutInstancedProg != 0;
        int prog = cut ? depthCutoutInstancedProg : depthSolidInstancedProg;
        if (prog == 0) {
            return;
        }
        if (glCache.bindProgram(prog)) {
            Gdx.gl.glUseProgram(prog);
        }
        mvp.set(shadowCombined).mul(node.world);
        if (cut) {
            upload(dCutInstMvp, mvp);
            upload(dCutInstModel, node.world);
            upload(dCutInstView, shadowView);
            Gdx.gl.glUniform1i(dCutInstBase, 0);
            Gdx.gl.glUniform1f(dCutInstUvScale, mesh.uvScale);
            Gdx.gl.glUniform1f(dCutInstMatAlpha, mesh.matAlpha);
            Gdx.gl.glUniform1i(dCutInstAlphaFunc, mesh.alphaFunc);
            Gdx.gl.glUniform1f(dCutInstAlphaRef, mesh.alphaRef);
            Gdx.gl.glUniform1i(dCutInstColorMode, mesh.colorMode);
            tickFlipTexture(mesh);
            bindUnit(GL20.GL_TEXTURE0, mesh.baseTex, mesh.baseWrapS, mesh.baseWrapT);
        } else {
            upload(dSolidInstMvp, mvp);
            upload(dSolidInstModel, node.world);
            upload(dSolidInstView, shadowView);
        }
        if (mesh.cull) {
            Gdx.gl.glEnable(GL20.GL_CULL_FACE);
            Gdx.gl.glCullFace(GL20.GL_BACK);
        } else {
            Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        }
        Gdx.gl.glFrontFace(inst.frontClockwise ? GL20.GL_CW : GL20.GL_CCW);
        inst.placedBatch.drawInstanced(mesh.primitive);
        shadowDraws++;
        shadowTris += mesh.indexCount / 3 * inst.placedBatch.instanceCount;
        if (RenderInspectProbe.isTraced(node)) {
            RenderInspectProbe.recordDrawTraced(FramePasses.SHADOW, mesh.indexCount, node.name,
                "prog=" + (cut ? "depth-cutout-instanced" : "depth-solid-instanced")
                    + " tris=" + (mesh.indexCount / 3 * inst.placedBatch.instanceCount));
        }
    }

    private void beginTimed(int section) {
        if (profiler != null) {
            profiler.begin(section);
        }
        if (gpuTimer != null) {
            gpuTimer.begin(section);
        }
    }

    private void endTimed(int section) {
        if (gpuTimer != null) {
            gpuTimer.end(section);
        }
        if (profiler != null) {
            profiler.end(section);
        }
    }

    /** View, fog, and samplers on the world programs. Mesh uniforms follow per draw. */
    private void prepareWorldPrograms(PerspectiveCamera cam, CellLighting lighting, boolean fogOff,
        boolean underwater, float cx, float cy, float cz, float cw, boolean shadows) {
        prepareOne(progSolid, cam, lighting, fogOff, underwater, cx, cy, cz, cw, shadows);
        prepareOne(progCutout, cam, lighting, fogOff, underwater, cx, cy, cz, cw, shadows);
        prepareOne(progLand, cam, lighting, fogOff, underwater, cx, cy, cz, cw, shadows);
        // Skinning variants get the same view/fog/lighting setup; submitMesh
        // switches to them per mesh, and useWorld alone does not re-prepare.
        prepareOne(progSolidSkin, cam, lighting, fogOff, underwater, cx, cy, cz, cw, shadows);
        prepareOne(progCutoutSkin, cam, lighting, fogOff, underwater, cx, cy, cz, cw, shadows);
        prepareOne(progCutoutInstanced, cam, lighting, fogOff, underwater, cx, cy, cz, cw, shadows);
        prepareOne(progSolidInstanced, cam, lighting, fogOff, underwater, cx, cy, cz, cw, shadows);
        prepareOne(progCutoutPlacedInstanced, cam, lighting, fogOff, underwater, cx, cy, cz, cw, shadows);
    }

    private void prepareOne(WorldProg prog, PerspectiveCamera cam, CellLighting lighting, boolean fogOff,
        boolean underwater, float cx, float cy, float cz, float cw, boolean shadows) {
        bindLocations(prog);
        if (glCache.bindProgram(prog.program)) {
            Gdx.gl.glUseProgram(prog.program);
        }
        meshUniformValid = false;
        lastModelNode = null;
        lightSelector.resetPick();
        upload(uView, cam.view);
        if (prog.uGrassTime >= 0) {
            Gdx.gl.glUniform1f(prog.uGrassTime, waterTime);
            Gdx.gl.glUniform1f(prog.uGrassWindSpeed, cycle.windSpeed);
            Gdx.gl.glUniform3f(prog.uGrassPlayerPos, cam.position.x, -cam.position.z, cam.position.y);
            Gdx.gl.glUniform1f(prog.uGrassStompRange, GrassWindRules.stompRangeFor(DebugVars.groundcoverStompMode, DebugVars.groundcoverStompIntensity));
            Gdx.gl.glUniform1f(prog.uGrassStompDistance, GrassWindRules.stompDistanceFor(DebugVars.groundcoverStompMode, DebugVars.groundcoverStompIntensity));
            Gdx.gl.glUniform1f(prog.uGrassStompHeight, GrassWindRules.stompHeightSensitive(DebugVars.groundcoverStompMode) ? 1f : 0f);
            Gdx.gl.glUniform1f(prog.uGrassFadeEnd, DebugVars.groundcoverRenderingDistance);
            Gdx.gl.glUniform1f(prog.uGrassFadeStart, GrassWindRules.fadeStartFor(DebugVars.groundcoverRenderingDistance));
        }
        Gdx.gl.glUniform4f(uClipPlane, cx, cy, cz, cw);
        bindLighting(lighting, fogOff, underwater);
        if (DebugVars.dumpSteps && fogUniformLog < 9 && lighting != null) {
            fogUniformLog++;
            Gdx.app.log("JVM-MW", "fogUniform land=" + prog.landBlend
                + " colorLoc=" + uFogColor + " startLoc=" + uFogStart
                + " color=" + lighting.fogColor[0] + "," + lighting.fogColor[1] + "," + lighting.fogColor[2]
                + " start=" + lighting.fogStart + " scale=" + lighting.fogScale
                + " density=" + lighting.fogDensity + " hour=" + cycle.hour
                + " thunder=" + cycle.thunderFlash);
        }
        Gdx.gl.glUniform1i(uBase, 0);
        Gdx.gl.glUniform1i(uDark, 1);
        Gdx.gl.glUniform1i(uDetail, 2);
        Gdx.gl.glUniform1i(uGlow, 3);
        Gdx.gl.glUniform1i(uBlendMap, 4);
        if (prog.landBlend) {
            for (int i = 0; i < prog.uLandLayers.length; i++) {
                Gdx.gl.glUniform1i(prog.uLandLayers[i], 5 + i);
            }
            Gdx.gl.glUniform1i(prog.uLandWeights0, 4);
            Gdx.gl.glUniform1i(prog.uLandWeights1, 13);
        }
        if (prog.uShadowMap >= 0) {
            Gdx.gl.glUniform1i(uShadowMap, SHADOW_UNIT);
            upload(uShadowMatrix, shadowMatrix);
            Gdx.gl.glUniform3f(uShadowBias, shadowBias, shadowNormalBias, 1f / shadowMap.size());
            Gdx.gl.glUniform1f(uShadowEnabled, shadows ? 1f : 0f);
            if (shadowMap.target() != null) {
                bindUnit(GL20.GL_TEXTURE0 + SHADOW_UNIT, fboBackend.depth(shadowMap.target().handle()),
                    GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
            }
        }
    }

    private void useWorld(WorldProg prog) {
        if (world == prog) {
            return;
        }
        bindLocations(prog);
        if (glCache.bindProgram(prog.program)) {
            Gdx.gl.glUseProgram(prog.program);
        }
        meshUniformValid = false;
        lastModelNode = null;
        lightSelector.resetPick();
    }

    private void bindLocations(WorldProg prog) {
        world = prog;
        uMvp = prog.uMvp;
        uModel = prog.uModel;
        uView = prog.uView;
        uLightDir = prog.uLightDir;
        uWhiteOut = prog.uWhiteOut;
        uWhiteShadow = prog.uWhiteShadow;
        uAmbientLight = prog.uAmbientLight;
        uSunDiffuse = prog.uSunDiffuse;
        uFogEnabled = prog.uFogEnabled;
        uFogStart = prog.uFogStart;
        uFogScale = prog.uFogScale;
        uFogColor = prog.uFogColor;
        uFogAdditive = prog.uFogAdditive;
        uLandWeightDebug = prog.uLandWeightDebug;
        uLandTileDebug = prog.uLandTileDebug;
        uLandTileColor = prog.uLandTileColor;
        uLandLayerDebug = prog.uLandLayerDebug;
        uLandLayerColors = prog.uLandLayerColors;
        uPointCount = prog.uPointCount;
        uPointPos = prog.uPointPos;
        uPointDiffuse = prog.uPointDiffuse;
        uPointAtten = prog.uPointAtten;
        uBase = prog.uBase;
        uDark = prog.uDark;
        uDetail = prog.uDetail;
        uGlow = prog.uGlow;
        uUseDark = prog.uUseDark;
        uUseDetail = prog.uUseDetail;
        uUseGlow = prog.uUseGlow;
        uAmbient = prog.uAmbient;
        uDiffuse = prog.uDiffuse;
        uEmissive = prog.uEmissive;
        uMatAlpha = prog.uMatAlpha;
        uColorMode = prog.uColorMode;
        uAlphaTest = prog.uAlphaTest;
        uAlphaFunc = prog.uAlphaFunc;
        uAlphaRef = prog.uAlphaRef;
        uBlendMap = prog.uBlendMap;
        uUseBlendMap = prog.uUseBlendMap;
        uLandLayers = prog.uLandLayers;
        uLandWeights0 = prog.uLandWeights0;
        uLandWeights1 = prog.uLandWeights1;
        uLandCount = prog.uLandCount;
        uUvScale = prog.uUvScale;
        uAdjustCoverage = prog.uAdjustCoverage;
        uClipPlane = prog.uClipPlane;
        uShadowMap = prog.uShadowMap;
        uShadowMatrix = prog.uShadowMatrix;
        uShadowBias = prog.uShadowBias;
        uShadowEnabled = prog.uShadowEnabled;
        uBones = prog.uBones;
    }

    /** Sun + ambient on the world program. Point lights are bound per mesh. */
    private void bindLighting(CellLighting lighting, boolean fogOff, boolean underwater) {
        if (lighting == null) {
            Gdx.gl.glUniform3f(uLightDir, 0.35f, 0.8f, 0.45f);
            Gdx.gl.glUniform3f(uAmbientLight, 0.35f, 0.35f, 0.35f);
            Gdx.gl.glUniform3f(uSunDiffuse, 1f, 1f, 1f);
            Gdx.gl.glUniform1i(uPointCount, 0);
        } else if (flatAlbedo) {
            Gdx.gl.glUniform3f(uLightDir, lighting.sunDir[0], lighting.sunDir[1], lighting.sunDir[2]);
            Gdx.gl.glUniform3f(uAmbientLight, 1f, 1f, 1f);
            Gdx.gl.glUniform3f(uSunDiffuse, 0f, 0f, 0f);
        } else {
            Gdx.gl.glUniform3f(uLightDir, lighting.sunDir[0], lighting.sunDir[1], lighting.sunDir[2]);
            Gdx.gl.glUniform3f(uAmbientLight, lighting.ambient[0], lighting.ambient[1], lighting.ambient[2]);
            Gdx.gl.glUniform3f(uSunDiffuse, lighting.sunDiffuse[0], lighting.sunDiffuse[1], lighting.sunDiffuse[2]);
        }
        bindFog(uFogEnabled, uFogStart, uFogScale, uFogColor, lighting,
            fogOff || DebugVars.whiteBackground, underwater);
        Gdx.gl.glUniform1f(uWhiteOut, DebugVars.whiteBackground ? 1f : 0f);
        Gdx.gl.glUniform1f(uWhiteShadow, DebugVars.whiteShadows ? 1f : 0f);
    }

    /**
     * Fog on interiors (and underwater). Exterior Clear weather often has density 0,
     * so {@code fogEnabled} stays false even in Town.
     */
    private void bindFog(int enabledLoc, int startLoc, int scaleLoc, int colorLoc, CellLighting lighting,
        boolean fogOff, boolean underwater) {
        if (fogOff) {
            Gdx.gl.glUniform1i(enabledLoc, 0);
            return;
        }
        if (underwater) {
            if (lighting != null) {
                lighting.underwaterFogColor(uwFog);
            } else {
                float[] uwc = CellLighting.underwaterColor();
                float uww = CellLighting.underwaterWeight();
                uwFog[0] = uwc[0] * uww + 0.08f * (1f - uww);
                uwFog[1] = uwc[1] * uww + 0.09f * (1f - uww);
                uwFog[2] = uwc[2] * uww + 0.12f * (1f - uww);
            }
            Gdx.gl.glUniform1i(enabledLoc, 1);
            Gdx.gl.glUniform1f(startLoc, CellLighting.underwaterFogStart());
            Gdx.gl.glUniform1f(scaleLoc, CellLighting.underwaterFogScale());
            Gdx.gl.glUniform3f(colorLoc, uwFog[0], uwFog[1], uwFog[2]);
            return;
        }
        if (lighting == null || !lighting.fogEnabled) {
            Gdx.gl.glUniform1i(enabledLoc, 0);
            return;
        }
        Gdx.gl.glUniform1i(enabledLoc, 1);
        Gdx.gl.glUniform1f(startLoc, lighting.fogStart);
        Gdx.gl.glUniform1f(scaleLoc, lighting.fogScale);
        Gdx.gl.glUniform3f(colorLoc, lighting.fogColor[0], lighting.fogColor[1], lighting.fogColor[2]);
    }

    /**
     * Draw the world as seen from under the water, looking up. Vertices are multiplied
     * by {@link #reflectMat} so docks appear inverted. Clip discards anything below
     * the plane (the seafloor would otherwise show in the mirror). People are skipped
     * (OpenMW reflection detail 2).
     */
    private void renderReflection(PerspectiveCamera cam, SceneNode root, CellLighting lighting) {
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboBackend.fbo(reflectTarget.handle()));
        Gdx.gl.glViewport(0, 0, reflectTarget.width(), reflectTarget.height());
        // The mirror flips up and down, so this view looks out the open bottom of the
        // sky dome. The clear color is what that hole shows. Day fog is nearly white.
        boolean below = WaterMesh.eyeBelow(cam.position.y);
        if (below && lighting != null) {
            lighting.underwaterFogColor(uwFog);
            Gdx.gl.glClearColor(uwFog[0], uwFog[1], uwFog[2], 1f);
        } else if (lighting != null) {
            Gdx.gl.glClearColor(lighting.fogColor[0], lighting.fogColor[1], lighting.fogColor[2], 1f);
        } else {
            Gdx.gl.glClearColor(0.08f, 0.09f, 0.12f, 1f);
        }
        Gdx.gl.glDepthMask(true);
        clearColorAndDepth();
        origCombined.set(cam.combined);
        origView.set(cam.view);
        cam.view.mul(reflectMat);
        // Keep the player frustum. Rebuilding it from a mirrored matrix
        // inverts the clip planes, so every mesh fails the cull and only sky remains.
        // cam.combined stays the normal projection so the frustum rebuild below is safe.
        refreshDrawCombined(cam);
        Gdx.gl.glDisable(GL_CLIP_DISTANCE0);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glEnable(GL20.GL_CULL_FACE);
        Gdx.gl.glCullFace(GL20.GL_BACK);
        // Same fog dome as the main view. A clear-day sky here is the bright ring.
        drawSky(cam, true, below ? lighting : null);
        dumpReflectStep("06-reflect-sky");
        Gdx.gl.glEnable(GL_CLIP_DISTANCE0);
        // Keep fragments with world.y >= water height (the side that should appear in the mirror).
        // The mirror draws with shadows off: sampling there doubles the PCF cost for a blurry map.
        prepareWorldPrograms(cam, lighting, false, below, 0f, 1f, 0f, -WaterMesh.HEIGHT, false);
        // cam.combined is still the player matrix here (only cam.view was mirrored),
        // so this refreshes the cull frustum the mirror walk tests against.
        syncFrustum(cam);
        collectVisible(cam, root, true);
        drawCollected(cam, 1, lighting, true);
        dumpReflectStep("07-reflect-terrain");
        drawCollected(cam, 0, lighting, true);
        dumpReflectStep("08-reflect-opaque");
        cam.combined.set(origCombined);
        cam.view.set(origView);
        refreshDrawCombined(cam);
        syncFrustum(cam);
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        Gdx.gl.glDisable(GL_CLIP_DISTANCE0);
        Gdx.gl.glFrontFace(GL20.GL_CCW);
    }

    /**
     * Inventory avatar preview: draw one small scene (the worn player
     * body on its own root) into a fixed target for the UI box. Black
     * clear, no sky/water/shadows; the caller poses the body first.
     * Mirrors the reflection pass's target setup without the mirror.
     */
    public void renderPreviewTarget(PerspectiveCamera cam, SceneNode root) {
        if (root == null) {
            return;
        }
        ensurePreviewFbo();
        previewFbo.begin();
        try {
            Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
            Gdx.gl.glDepthMask(true);
            clearColorAndDepth();
            Gdx.gl.glDisable(GL_CLIP_DISTANCE0);
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
            Gdx.gl.glEnable(GL20.GL_CULL_FACE);
            Gdx.gl.glCullFace(GL20.GL_BACK);
            clipTo(GL_ZERO_TO_ONE);
            prepareWorldPrograms(cam, null, false, false, 0f, 0f, 0f, 1f, false);
            syncFrustum(cam);
            // Draws transform by drawCombined, which the main render
            // leaves holding the main camera; without this the preview
            // body projects through the wrong camera and lands off-frame.
            refreshDrawCombined(cam);
            previewCollect = true;
            collectVisible(cam, root, false);
            drawCollected(cam, 1, null, false);
            drawCollected(cam, 0, null, false);
            drawCollected(cam, 2, null, false);
        } finally {
            previewCollect = false;
            previewFbo.end();
            Gdx.gl.glDisable(GL_CLIP_DISTANCE0);
            Gdx.gl.glFrontFace(GL20.GL_CCW);
        }
    }

    /** Preview color region for Scene2D (framebuffer rows flipped for UI). */
    public TextureRegion previewTextureRegion() {
        ensurePreviewFbo();
        if (previewRegion == null) {
            previewRegion = new TextureRegion(previewFbo.getColorBufferTexture());
            previewRegion.flip(false, true);
        }
        return previewRegion;
    }

    /** Readback dump of the preview target (step-dump debugging). */
    public void dumpPreviewTarget(String path) {
        ensurePreviewFbo();
        int prev = previewFbo.getFramebufferHandle();
        Gdx.gl30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prev);
        Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, PREVIEW_W, PREVIEW_H);
        Gdx.gl30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
        try {
            com.badlogic.gdx.graphics.PixmapIO.writePNG(new com.badlogic.gdx.files.FileHandle(path), pm);
        } catch (Exception e) {
            Gdx.app.log("JVM-MW", "preview dump failed: " + e);
        }
        pm.dispose();
    }

    private void ensurePreviewFbo() {
        if (previewFbo == null) {
            previewFbo = new FrameBuffer(Pixmap.Format.RGBA8888, PREVIEW_W, PREVIEW_H, true);
        }
    }

    /**
     * Copy the window after land and solid meshes into the refraction textures.
     * The water shader reads that picture. It is not a second scene.
     */
    private void copyMainToRefraction() {
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        if (w < 1 || h < 1 || !ensureRefractSize(w, h)) {
            return;
        }
        int read = floatDepth && sceneTarget != null ? fboBackend.fbo(sceneTarget.handle()) : 0;
        Gdx.gl30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        Gdx.gl30.glReadBuffer(read == 0 ? GL20.GL_BACK : GL30.GL_COLOR_ATTACHMENT0);
        Gdx.gl30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fboBackend.fbo(refractTarget.handle()));
        // COLOR|DEPTH blit: an MSAA scene target resolves into these
        // single-sample textures (color averages samples; depth takes the
        // nearest sample, there is no depth average).
        Gdx.gl30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h,
            GL30.GL_COLOR_BUFFER_BIT | GL30.GL_DEPTH_BUFFER_BIT, GL30.GL_NEAREST);
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER,
                floatDepth && sceneTarget != null ? fboBackend.fbo(sceneTarget.handle()) : 0);
    }

    /**
     * Half the window, same aspect as the screen (quarter with
     * {@code DebugVars.reflectionQuarter}, fps-improvement lever 2;
     * ReflectionSizeRules). The reflection camera uses the window
     * projection, so a screen UV lands on the same place in this map.
     */
    private boolean ensureReflectSize() {
        boolean quarter = DebugVars.reflectionQuarter;
        int w = ReflectionSizeRules.dimension(Gdx.graphics.getWidth(), quarter);
        int h = ReflectionSizeRules.dimension(Gdx.graphics.getHeight(), quarter);
        boolean changed = w != reflectTarget.width() || h != reflectTarget.height();
        reflectSizeChanged = false;
        try {
            reflectTarget.resize(w, h);
        } catch (RuntimeException e) {
            Gdx.app.log("ForwardRenderer", "reflection FBO: " + e.getMessage());
            return false;
        }
        // Cadence forced refresh reads this: a resize (or quarter toggle) invalidates reuse.
        reflectSizeChanged = changed;
        if (changed) {
            dirtyTextureUnits();
        }
        return true;
    }

    /** Grow the refraction textures to the window. A failed FBO leaves the old size. */
    private boolean ensureRefractSize(int w, int h) {
        boolean changed = w != refractTarget.width() || h != refractTarget.height();
        try {
            refractTarget.resize(w, h);
        } catch (RuntimeException e) {
            Gdx.app.log("ForwardRenderer", "refraction copy FBO: " + e.getMessage());
            return false;
        }
        if (changed) {
            dirtyTextureUnits();
        }
        return true;
    }

    /** Half-angle tangent for the feature-size test. Filled once per walk. */
    private float tanHalfFov = 1f;

    /**
     * One tree walk. Land, solid meshes, and leaves fill the pool, then the
     * engine-3d flat list by pass bucket. Draws select from there.
     * A chunk box outside the frustum is not opened. The reflection walk
     * skips people, leaves, chunks entirely under the water, and chunks
     * whose mirrored box misses the player frustum.
     */
    private void collectVisible(PerspectiveCamera cam, SceneNode root, boolean reflection) {
        pooled = 0;
        fpPooled = 0;
        sortEye.set(cam.position);
        if (reflection) {
            sortEye.y = 2f * WaterMesh.HEIGHT - sortEye.y;
        }
        tanHalfFov = (float) Math.tan(Math.toRadians(cam.fieldOfView) * 0.5);
        if (tanHalfFov < 1e-4f) {
            tanHalfFov = 1e-4f;
        }
        // FP routing: separate into fpPool only for the main-view collect
        // while the pass is on (never reflection or preview). A latched
        // FP failure turns the split off, restoring today's main-pool draw.
        boolean passOn = DebugVars.firstPersonPass && !firstPersonBroken;
        boolean splitFp = FirstPersonRules.shouldSeparate(passOn, reflection) && !previewCollect;
        boolean skipFp = passOn && (reflection || previewCollect);
        collectRoots(cam, root, reflection, splitFp, skipFp);
        fillFlatList();
        // Lazy world-program compile: frames with nothing to draw (menu
        // over a still-loading cell) skip the shader compiles entirely.
        if (pooled > 0 || fpPooled > 0) {
            solid.ensure();
            cutout.ensure();
            land.ensure();
            solidSkin.ensure();
            cutoutSkin.ensure();
            cutoutInstanced.ensure();
        }
    }

    /**
     * Collect every root child. Subtrees are independent and collect is
     * pure CPU (no GL), so with enough roots each runs on the common pool
     * with its own scratch, then merges in root order (pool order stays
     * walk order). Any worker failure replays the whole collect serially;
     * collect writes nothing to the scene, so replay is safe.
     */
    private void collectRoots(PerspectiveCamera cam, SceneNode root, boolean reflection,
            boolean splitFp, boolean skipFp) {
        java.util.List<SceneNode> kids = root.children;
        if (kids.size() >= 8) {
            while (collectWorkers.size() < kids.size()) {
                collectWorkers.add(new CollectCtx());
            }
            java.util.List<java.util.concurrent.Callable<Void>> tasks =
                new java.util.ArrayList<>(kids.size());
            for (int i = 0; i < kids.size(); i++) {
                CollectCtx ctx = collectWorkers.get(i);
                SceneNode kid = kids.get(i);
                ctx.reset();
                tasks.add(() -> {
                    collectNode(cam, kid, reflection, false, splitFp, skipFp, ctx);
                    return null;
                });
            }
            try {
                for (java.util.concurrent.Future<Void> f
                        : java.util.concurrent.ForkJoinPool.commonPool().invokeAll(tasks)) {
                    f.get();
                }
                mergeCollected(collectWorkers.subList(0, kids.size()));
                return;
            } catch (Exception e) {
                Gdx.app.log("JVM-MW", "parallel collect failed, serial retry", e);
            }
        }
        CollectCtx ctx = serialCollectCtx;
        ctx.reset();
        collectNode(cam, root, reflection, false, splitFp, skipFp, ctx);
        mergeCollected(java.util.List.of(ctx));
    }

    /** Copy worker outputs into the draw pools in order; add merged cull counts. */
    private void mergeCollected(java.util.List<CollectCtx> ctxs) {
        pooled = 0;
        fpPooled = 0;
        for (CollectCtx ctx : ctxs) {
            for (int i = 0; i < ctx.mainCount; i++) {
                Visible src = ctx.main.get(i);
                Visible dst;
                if (pooled < pool.size) {
                    dst = pool.get(pooled);
                } else {
                    dst = new Visible();
                    pool.add(dst);
                }
                pooled++;
                dst.node = src.node;
                dst.inst = src.inst;
                dst.batch = src.batch;
                dst.sortKey = src.sortKey;
            }
            for (int i = 0; i < ctx.fpCount; i++) {
                Visible src = ctx.fp.get(i);
                Visible dst;
                if (fpPooled < fpPool.size) {
                    dst = fpPool.get(fpPooled);
                } else {
                    dst = new Visible();
                    fpPool.add(dst);
                }
                fpPooled++;
                dst.node = src.node;
                dst.inst = src.inst;
                dst.batch = null;
                dst.sortKey = src.sortKey;
            }
            if (profiler != null) {
                profiler.addCulledCount(ctx.culled);
                profiler.addCulledChunkCount(ctx.culledChunks);
                profiler.addCulledFrustumCount(ctx.culledFrustum);
                profiler.addCulledHorizonCount(ctx.culledHorizon);
                profiler.addCulledFeatureCount(ctx.culledFeature);
                profiler.addCoveredSkipCount(ctx.covered);
            }
        }
    }

    /**
     * Pool order is walk order. Material is the mesh pass bucket, shader 1
     * marks cutout (alpha-tested, non-terrain) so the pass ordering draws it
     * after solids, and depth carries the closest-point distance squared.
     */
    private void fillFlatList() {
        flatList.clear();
        flatList.ensureCapacity(pooled);
        if (passOrder.length < pooled) {
            passOrder = new int[pooled];
        }
        for (int i = 0; i < pooled; i++) {
            Visible vis = pool.get(i);
            MeshGpu mesh = vis.inst.mesh;
            int bucket = mesh.terrainPass ? FramePasses.BUCKET_TERRAIN
                    : mesh.alphaBlend ? FramePasses.BUCKET_ALPHA : FramePasses.BUCKET_OPAQUE;
            int shader = mesh.alphaTest && !mesh.terrainPass ? 1 : 0;
            flatList.submit(i, bucket, shader, 0, vis.sortKey);
        }
    }

    private void collectNode(PerspectiveCamera cam, SceneNode node, boolean reflection,
                             boolean inFp, boolean splitFp, boolean skipFp, CollectCtx ctx) {
        if (!node.visible) {
            return;
        }
        if (reflection && node.actor) {
            return;
        }
        if (node.debugDraw && (reflection || waterRtt)) {
            return;
        }
        if ("pathgrid-debug".equals(node.name) && !PathgridDebug.visible) {
            return;
        }
        if ("navmesh-debug".equals(node.name) && !NavmeshDebug.visible) {
            return;
        }
        if ("bullet-debug".equals(node.name) && !BulletColliderDebug.visible) {
            return;
        }
        // First-person routing, before any culling: the FP camera has its
        // own FOV, so main-frustum and chunk tests must not drop hands.
        // The subtree is small and camera-bound, so collect it whole.
        boolean fp = inFp || node.firstPerson;
        if (fp && skipFp) {
            return;
        }
        if (fp && splitFp) {
            if (!node.skipMeshes) {
                for (MeshInstance inst : node.meshes) {
                    MeshGpu mesh = inst.mesh;
                    if (mesh.waterShader || mesh.skyShader) {
                        continue;
                    }
                    Visible vis = ctx.take(true);
                    vis.node = node;
                    vis.inst = inst;
                    vis.sortKey = 0f;
                }
            }
            for (SceneNode child : node.children) {
                collectNode(cam, child, reflection, true, splitFp, skipFp, ctx);
            }
            return;
        }
        if (chunkCulled(cam, node, reflection, ctx)) {
            ctx.culledChunks++;
            return;
        }
        if (node.placedBatchNode) {
            // One instanced draw for the tile batch (main pass only);
            // reflection never pools the dummy (covered instances draw per-mesh).
            if (!reflection && !node.meshes.isEmpty()) {
                MeshInstance bi = node.meshes.get(0);
                if (bi.placedBatch != null) {
                    ctx.aabbMin.set(node.bMinX, node.bMinY, node.bMinZ);
                    ctx.aabbMax.set(node.bMaxX, node.bMaxY, node.bMaxZ);
                    ctx.cullBox.set(ctx.aabbMin, ctx.aabbMax);
                    Visible vis = ctx.take(false);
                    vis.node = node;
                    vis.inst = bi;
                    vis.batch = bi.placedBatch;
                    vis.sortKey = sortKeyFor(bi.mesh, ctx);
                }
            }
            return;
        }
        if (!node.skipMeshes) {
            for (MeshInstance inst : node.meshes) {
                MeshGpu mesh = inst.mesh;
                if (mesh.waterShader || mesh.skyShader) {
                    continue;
                }
                // Batched instances draw once via their tile batch in the main pass.
                if (!reflection && inst.placedBatch != null) {
                    ctx.covered++;
                    continue;
                }
                int meshPass = mesh.terrainPass ? 1 : mesh.alphaBlend ? 2 : 0;
                if (reflection && GrassReflectionRules.shouldSkipInReflection(
                        mesh.farChunk, mesh.groundcover, meshPass, DebugVars.reflectionDetail)) {
                    continue;
                }
                if (frustumCulled(cam, node, mesh, reflection, ctx)) {
                    ctx.culled++;
                    continue;
                }
                Visible vis = ctx.take(false);
                vis.node = node;
                vis.inst = inst;
                vis.sortKey = sortKeyFor(mesh, ctx);
            }
        }
        for (SceneNode child : node.children) {
            collectNode(cam, child, reflection, false, splitFp, skipFp, ctx);
        }
    }

    /** Draw one bucket, in the order the pipeline pass selects from the flat list. */
    private void drawCollected(PerspectiveCamera cam, int pass, CellLighting lighting, boolean reflection) {
        int passIndex = reflection
                ? (pass == 1 ? FramePasses.REFLECTION_TERRAIN : FramePasses.REFLECTION_OPAQUE)
                : pass == 1 ? FramePasses.TERRAIN : pass == 2 ? FramePasses.ALPHA : FramePasses.OPAQUE;
        int n = pipeline.select(passIndex, flatList, passOrder);
        meshUniformValid = false;
        lastModelNode = null;
        lightSelector.resetPick();
        world = null;
        dirtyTextureUnits();
        for (int i = 0; i < n; i++) {
            Visible vis = pool.get(flatList.mesh(passOrder[i]));
            submitMesh(cam, vis.node, vis.inst, pass, lighting, reflection);
        }
    }

    /**
     * First-person pass (OpenMW FBO_FirstPerson, postprocessor.cpp:495-534
     * @ f4bec41): the FP list draws into the still-bound scene target with
     * depth cleared (reversed-Z far is 0), so hands and weapons never clip
     * walls, through the same world programs and lighting as the opaque
     * draws (skinned FP meshes keep GPU skinning via submitMesh). Only the
     * projection differs: a scratch camera sharing the main camera's
     * position, direction, up, near, and far, with the clamped FP FOV.
     * Runs after the alpha pass and before runSsaoPass (see the call site):
     * framebuffer and prepared programs are already right, and the SSAO
     * prepass never saw these meshes because they are not in the main pool.
     * Any failure latches {@link #firstPersonBroken} and restores the main
     * combined matrix; collectVisible then falls back to today's draw.
     */
    private void drawFirstPersonPass(PerspectiveCamera cam, CellLighting lighting) {
        firstPersonDraws = 0;
        fpSavedCombined.set(drawCombined);
        try {
            fpCam.position.set(cam.position);
            fpCam.direction.set(cam.direction);
            fpCam.up.set(cam.up);
            fpCam.near = cam.near;
            fpCam.far = cam.far;
            fpCam.fieldOfView = FirstPersonRules.clampFov(DebugVars.firstPersonFov);
            fpCam.viewportWidth = Math.max(cam.viewportWidth, 1f);
            fpCam.viewportHeight = Math.max(cam.viewportHeight, 1f);
            fpCam.update();
            refreshDrawCombined(fpCam);
            Gdx.gl.glDepthMask(true);
            Gdx.gl.glClearDepthf(0f);
            Gdx.gl.glClear(GL20.GL_DEPTH_BUFFER_BIT);
            // Opaque/cutout first, alpha-blended last, mirroring the main passes.
            meshUniformValid = false;
            lastModelNode = null;
            lightSelector.resetPick();
            world = null;
            dirtyTextureUnits();
            for (int sweep = 0; sweep < 2; sweep++) {
                for (int i = 0; i < fpPooled; i++) {
                    Visible vis = fpPool.get(i);
                    MeshGpu mesh = vis.inst.mesh;
                    boolean alpha = !mesh.terrainPass && mesh.alphaBlend;
                    if ((sweep == 1) != alpha) {
                        continue;
                    }
                    int pass = mesh.terrainPass ? 1 : alpha ? 2 : 0;
                    submitMesh(cam, vis.node, vis.inst, pass, lighting, false);
                    firstPersonDraws++;
                }
            }
        } catch (RuntimeException e) {
            firstPersonBroken = true;
            Gdx.app.log("ForwardRenderer", "first-person pass: " + e.getMessage());
        } finally {
            drawCombined.set(fpSavedCombined);
            lastModelNode = null;
            meshUniformValid = false;
        }
    }

    /**
     * GPU skinning gate for one instance: debug flag on, bone buffers
     * uploaded (MeshGpu.hasSkinBones, 1..64 bones), and the per-instance
     * final bone matrices present (64*16 column-major, skinT*boneWorld*
     * invBind per bone). Anything missing keeps today's CPU-path programs.
     */
    private boolean gpuSkinActive(MeshInstance inst) {
        float[] bones = inst.skinBones16;
        return DebugVars.gpuSkinning && inst.mesh.hasSkinBones()
            && bones != null && bones.length == MeshGpu.MAX_SKIN_BONES * 16;
    }

    /** True when the node sits inside an actor subtree (worn/body mesh). */
    private static boolean inActorSubtree(SceneNode node) {
        for (SceneNode n = node; n != null; n = n.parent) {
            if (n.actor) {
                return true;
            }
        }
        return false;
    }

    private void submitMesh(PerspectiveCamera cam, SceneNode node, MeshInstance inst, int pass,
        CellLighting lighting, boolean reflection) {
        MeshGpu mesh = inst.mesh;
        // Land isolation (renderer debugging): skip meshes the active
        // land filters exclude. Applies to every pass submitMesh feeds.
        if (DebugVars.landOnly && !mesh.terrainPass) {
            return;
        }
        if (mesh.terrainPass) {
            if (DebugVars.landCoarseOnly && !mesh.landCoarse) {
                return;
            }
            if (DebugVars.landFullOnly && mesh.landCoarse) {
                return;
            }
            if (DebugVars.landNoAdditive && mesh.landAdditive) {
                return;
            }
            if (DebugVars.landTileGx != 99999 && DebugVars.landTileGy != 99999) {
                long want = ((long) DebugVars.landTileGx << 32)
                    ^ (DebugVars.landTileGy & 0xffffffffL);
                if (mesh.landTileKey != want) {
                    return;
                }
            }
        }
        boolean skin = !mesh.landBlend && gpuSkinActive(inst);
        boolean instancedGrass = !mesh.landBlend && !skin && mesh.grass != null
            && mesh.grass.vao != 0
            && GrassInstancedMesh.useInstancing(
                mesh.grass.verts.length / MeshGpu.STRIDE_FLOATS, mesh.grass.indexCount,
                mesh.grass.instanceCount, GrassInstancedMesh.instancingAvailable());
        boolean placedBatch = node.placedBatchNode && inst.placedBatch != null;
        useWorld(mesh.landBlend ? progLand
            : instancedGrass ? progCutoutInstanced
            : placedBatch ? (mesh.alphaTest ? progCutoutPlacedInstanced : progSolidInstanced)
            : skin ? (mesh.alphaTest ? progCutoutSkin : progSolidSkin)
            : mesh.alphaTest ? progCutout : progSolid);
        if (skin) {
            uploadSkinBones(uBones, inst.skinBones16);
        }
        if (lighting != null && !suppressPointLights) {
            if (placedBatch) {
                bindLightsForBox(node.bMinX, node.bMinY, node.bMinZ,
                    node.bMaxX, node.bMaxY, node.bMaxZ, mesh);
            } else {
                bindClosestLights(node, mesh, lighting.lights);
            }
        }
        if (node != lastModelNode) {
            mvp.set(drawCombined).mul(node.world);
            upload(uMvp, mvp);
            upload(uModel, node.world);
            lastModelNode = node;
        }
        tickFlipTexture(mesh);
        bindUnit(GL20.GL_TEXTURE0, mesh.baseTex, mesh.baseWrapS, mesh.baseWrapT);
        bindUnit(GL20.GL_TEXTURE1, mesh.darkTex, mesh.darkWrapS, mesh.darkWrapT);
        bindUnit(GL20.GL_TEXTURE2, mesh.detailTex, mesh.detailWrapS, mesh.detailWrapT);
        bindUnit(GL20.GL_TEXTURE3, mesh.glowTex, mesh.glowWrapS, mesh.glowWrapT);
        if (mesh.useBlendMap) {
            bindUnit(GL20.GL_TEXTURE4, mesh.blendMapTex, mesh.blendMapWrapS, mesh.blendMapWrapT);
        }
        if (mesh.landBlend) {
            bindUnit(GL20.GL_TEXTURE4, mesh.landWeight0, mesh.blendMapWrapS, mesh.blendMapWrapT);
            bindUnit(GL20.GL_TEXTURE13, mesh.landWeight1, mesh.blendMapWrapS, mesh.blendMapWrapT);
            int[] layerTex = mesh.landLayerTex;
            for (int i = 0; i < layerTex.length; i++) {
                bindUnit(GL20.GL_TEXTURE0 + 5 + i, layerTex[i], mesh.baseWrapS, mesh.baseWrapT);
            }
            uniform1i(uLandCount, layerTex.length, 8);
        }
        uniform1i(uUseDark, mesh.useDark ? 1 : 0, 0);
        uniform1i(uUseDetail, mesh.useDetail ? 1 : 0, 1);
        uniform1i(uUseGlow, mesh.useGlow ? 1 : 0, 2);
        uniform1i(uUseBlendMap, mesh.useBlendMap ? 1 : 0, 3);
        uniform1f(uUvScale, mesh.uvScale, 0);
        uniform1f(uFogAdditive,
            mesh.terrainPass && mesh.alphaBlend && mesh.blendDst == GL20.GL_ONE ? 1f : 0f, 13);
        uniform1f(uLandWeightDebug, landWeightDebug ? 1f : 0f, 14);
        uniform1f(uLandTileDebug, landTileDebug ? 1f : 0f, 15);
        if (landTileDebug) {
            int h = (int) (mesh.landTileKey * 0x9E3779B97F4A7C15L >>> 32);
            uniform3f(uLandTileColor,
                0.4f + 0.6f * ((h >> 16) & 255) / 255f,
                0.4f + 0.6f * ((h >> 8) & 255) / 255f,
                0.4f + 0.6f * (h & 255) / 255f, 16);
        }
        uniform1f(uLandLayerDebug, landLayerDebug ? 1f : 0f, 19);
        if (landLayerDebug && mesh.landBlend) {
            for (int i = 0; i < mesh.landLayerTex.length && i < 8; i++) {
                int hh = (int) (mesh.landLayerTex[i] * 2654435761L);
                // vec3 array: element i is at base + i (one location each).
                Gdx.gl.glUniform3f(uLandLayerColors + i,
                    0.25f + 0.75f * ((hh >>> 16) & 255) / 255f,
                    0.25f + 0.75f * ((hh >>> 8) & 255) / 255f,
                    0.25f + 0.75f * (hh & 255) / 255f);
            }
        }
        uniform3f(uAmbient, mesh.ambient[0], mesh.ambient[1], mesh.ambient[2], 4);
        uniform3f(uDiffuse, mesh.diffuse[0], mesh.diffuse[1], mesh.diffuse[2], 7);
        uniform3f(uEmissive, mesh.emissive[0], mesh.emissive[1], mesh.emissive[2], 10);
        uniform1f(uMatAlpha, mesh.matAlpha, 1);
        uniform1i(uColorMode, mesh.colorMode, 4);
        uniform1i(uAlphaTest, mesh.alphaTest ? 1 : 0, 5);
        uniform1i(uAlphaFunc, mesh.alphaFunc, 6);
        uniform1f(uAlphaRef, mesh.alphaRef, 2);
        uniform1i(uAdjustCoverage, mesh.alphaTest && !mesh.alphaBlend ? 1 : 0, 7);
        meshUniformValid = true;
        if (mesh.cull && !DebugVars.noCullFace) {
            Gdx.gl.glEnable(GL20.GL_CULL_FACE);
        } else {
            Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        }
        boolean cw = inst.frontClockwise;
        if (reflection) {
            cw = !cw;
        }
        Gdx.gl.glFrontFace(cw ? GL20.GL_CW : GL20.GL_CCW);
        if (DebugVars.noDepth || (DebugVars.bodiesOnTop && inst.skinNif != null)) {
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
            Gdx.gl.glDepthFunc(GL20.GL_ALWAYS);
        } else if (mesh.depthTest || mesh.depthWrite) {
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
            Gdx.gl.glDepthFunc(mesh.depthTest ? mesh.depthFunc : GL20.GL_ALWAYS);
        } else {
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        }
        if (mesh.alphaBlend) {
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(mesh.blendSrc, mesh.blendDst);
            Gdx.gl.glDepthMask(mesh.terrainPass ? mesh.depthWrite : mesh.noSorter && mesh.depthWrite);
        } else {
            Gdx.gl.glDisable(GL20.GL_BLEND);
            Gdx.gl.glDepthMask(mesh.depthWrite);
        }
        if (mesh.terrainPass) {
            Gdx.gl.glEnable(GL20.GL_POLYGON_OFFSET_FILL);
            // Reversed-Z: a negative offset pushes land toward 0 (farther) so
            // buildings sitting on it win the greater-or-equal test.
            Gdx.gl.glPolygonOffset(-1f, -1f);
        } else if (node.debugDraw) {
            // Debug overlays (colliders, pathgrid) copy surface geometry, so
            // their depths tie with the world and shimmer. Reversed-Z: a
            // positive offset pulls overlay depth toward the camera.
            Gdx.gl.glEnable(GL20.GL_POLYGON_OFFSET_FILL);
            Gdx.gl.glPolygonOffset(2f, 2f);
        } else {
            Gdx.gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL);
        }
        if (instancedGrass) {
            mesh.grass.drawInstanced(mesh.primitive);
        } else if (placedBatch) {
            inst.placedBatch.drawInstanced(mesh.primitive);
        } else {
            Gdx.gl30.glBindVertexArray(mesh.vao);
            Gdx.gl.glDrawElements(mesh.primitive, mesh.indexCount, GL20.GL_UNSIGNED_SHORT, 0);
        }
        if (!reflection) {
            mesh.drawStamp = MeshGpu.drawClock;
        }
        if (profiler != null) {
            profiler.addDraw(pass,
                placedBatch ? mesh.indexCount * inst.placedBatch.instanceCount : mesh.indexCount,
                mesh.farChunk);
            if (placedBatch) {
                profiler.addBatchDraw();
            }
            if (mesh.groundcover) {
                profiler.addGroundcoverDraw(mesh.indexCount);
            }
        }
        // render.inspect tracing: detail line only for the traced object.
        if (RenderInspectProbe.isTraced(node)) {
            int slot = reflection
                ? (pass == 1 ? FramePasses.REFLECTION_TERRAIN : FramePasses.REFLECTION_OPAQUE)
                : pass == 1 ? FramePasses.TERRAIN : pass == 2 ? FramePasses.ALPHA : FramePasses.OPAQUE;
            String detail = "prog=" + (mesh.landBlend ? "land" : mesh.alphaTest ? "cutout" : "solid")
                + (skin ? "-skin" : "")
                + " tris=" + (mesh.indexCount / 3)
                + " tex=[" + mesh.baseTex + "," + mesh.darkTex + "," + mesh.detailTex
                + "," + mesh.glowTex + "]"
                + (mesh.useBlendMap ? " blendMap=" + mesh.blendMapTex : "")
                + (mesh.landBlend ? " landLayers=" + mesh.landLayerTex.length
                    + " w0=" + mesh.landWeight0 + " w1=" + mesh.landWeight1 : "")
                + " alphaTest=" + (mesh.alphaTest ? 1 : 0) + " alphaRef=" + mesh.alphaRef
                + " blend=" + (mesh.alphaBlend ? mesh.blendSrc + "," + mesh.blendDst : "off")
                + " depthTest=" + (mesh.depthTest ? 1 : 0)
                + " depthWrite=" + (mesh.depthWrite ? 1 : 0)
                + " cull=" + (mesh.cull ? 1 : 0) + " colorMode=" + mesh.colorMode
                + " uvScale=" + mesh.uvScale + (mesh.farChunk ? " farChunk=1" : "");
            RenderInspectProbe.recordDrawTraced(slot, mesh.indexCount, node.name, detail);
            if (!reflection && pass == 0 && mesh.alphaTest && !mesh.terrainPass) {
                RenderInspectProbe.record(RenderInspectProbe.CUTOUT, mesh.indexCount, node);
            }
        }
    }

    private void uniform1i(int loc, int value, int slot) {
        if (meshUniformValid && iCache[slot] == value) {
            return;
        }
        iCache[slot] = value;
        Gdx.gl.glUniform1i(loc, value);
    }

    private void uniform1f(int loc, float value, int slot) {
        if (meshUniformValid && fCache[slot] == value) {
            return;
        }
        fCache[slot] = value;
        Gdx.gl.glUniform1f(loc, value);
    }

    private void uniform3f(int loc, float x, float y, float z, int slot) {
        if (meshUniformValid && fCache[slot] == x && fCache[slot + 1] == y && fCache[slot + 2] == z) {
            return;
        }
        fCache[slot] = x;
        fCache[slot + 1] = y;
        fCache[slot + 2] = z;
        Gdx.gl.glUniform3f(loc, x, y, z);
    }


    /**
     * Shot-mode debug (DebugVars.dumpTargets): write the reflection,
     * refraction, scene, and shadow render targets to PNGs under build/
     * so pass contents can be inspected outside the game. Color targets
     * are read back from their framebuffers; depth targets are read as
     * float and normalized to grayscale. Failures log and skip.
     */
    public void dumpRenderTargets() {
        dumpColorTarget(reflectTarget, "build/target-reflection.png");
        dumpColorTarget(refractTarget, "build/target-refraction.png");
        dumpDepthTarget(refractTarget, "build/target-refraction-depth.png");
        dumpColorTarget(sceneTarget, "build/target-scene.png");
        try {
            var shadowTarget = shadowMap.target();
            if (shadowTarget != null) {
                dumpDepthTarget(shadowTarget, "build/target-shadow-depth.png");
            }
        } catch (RuntimeException e) {
            Gdx.app.log("JVM-MW", "dumpTargets shadow skipped: " + e.getMessage());
        }
    }

    private int fogUniformLog;

    /** Step registry: this renderer's own step names, latch at the alpha step. Fires once until reset. */
    private final io.github.sosgames.engine.threed.StepRegistry steps = createSteps();

    private static io.github.sosgames.engine.threed.StepRegistry createSteps() {
        io.github.sosgames.engine.threed.StepRegistry registry = new io.github.sosgames.engine.threed.StepRegistry();
        registry.register("00-shadow-depth", "shadow", "depth");
        registry.register("01-sky", "scene", "color");
        registry.register("02a-terrain-nofog", "scene", "color");
        registry.register("02b-terrain-fog", "scene", "color");
        registry.register("02c-terrain-nolights", "scene", "color");
        registry.register("02d-terrain-albedo", "scene", "color");
        registry.register("02e-terrain-weightsum", "scene", "color");
        registry.register("02f-terrain-tiles", "scene", "color");
        registry.register("02g-terrain-layers", "scene", "color");
        registry.register("03a-opaque-nofog", "scene", "color");
        registry.register("03b-opaque-fog", "scene", "color");
        registry.register("03-opaque", "scene", "color");
        registry.register("04-water", "scene", "color");
        registry.register("05-alpha", "scene", "color");
        registry.register("05b-firstperson", "scene", "color");
        registry.register("06-ssao-ao", "ssao-ao", "color");
        registry.register("06b-ssao-prepass", "ssao-prepass", "color");
        registry.register("06-reflect-sky", "reflect", "color");
        registry.register("07-reflect-terrain", "reflect", "color");
        registry.register("08-reflect-opaque", "reflect", "color");
        registry.setLatchStep("06b-ssao-prepass");
        return registry;
    }

    /** Step-debug only: skip per-mesh point lights (02c step). */
    private boolean suppressPointLights;


    /** Step-debug only: flat ambient, no sun (02d albedo step). */
    private boolean flatAlbedo;

    /** Step-debug only: terrain shows blend weight sum (02e step). */
    private boolean landWeightDebug;

    /** Step-debug only: terrain tile extents as flat colors (02f step). */
    private boolean landTileDebug;

    /** Step-debug only: terrain layers as flat colors (02g step). */
    private boolean landLayerDebug;

    /** Re-arm the one-shot step dumps (render.dumpTargets does this). */
    public void resetStepLatch() {
        steps.resetLatch();
    }

    /**
     * Step dump (DebugVars.dumpSteps): snapshot the scene target after
     * one main-view pass to build/step-&lt;name&gt;.png, then rebind the
     * scene target (dumpColorTarget unbinds it) without clearing.
     */
    private void dumpStep(String name) {
        steps.report(name, DebugVars.dumpSteps);
    }

    /** Step dump variant for the reflection target; rebinds it after readback. */
    private void dumpReflectStep(String name) {
        if (reflectTarget == null) {
            return;
        }
        steps.report(name, DebugVars.dumpSteps);
    }

    /** Listener capture for one fired step. The PNG writer stays in this renderer. */
    /** Restore the scene FBO + viewport after a step dump read another target. */
    private void rebindSceneAfterStepDump() {
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER,
            floatDepth && sceneTarget != null ? fboBackend.fbo(sceneTarget.handle()) : 0);
        Gdx.gl.glViewport(0, 0, Math.max(w, 1), Math.max(h, 1));
    }

    private void captureStep(io.github.sosgames.engine.threed.StepRegistry.Step step) {
        String name = step.name();
        if ("00-shadow-depth".equals(name)) {
            if (shadowMap.target() != null) {
                dumpDepthTarget(shadowMap.target(), "build/step-00-shadow-depth.png");
            }
            return;
        }
        if ("reflect".equals(step.target())) {
            if (reflectTarget == null) {
                return;
            }
            dumpColorTarget(reflectTarget, "build/step-" + name + ".png");
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboBackend.fbo(reflectTarget.handle()));
            Gdx.gl.glViewport(0, 0, reflectTarget.width(), reflectTarget.height());
            return;
        }
        if ("ssao-ao".equals(step.target())) {
            if (aoTarget == null) {
                return;
            }
            dumpColorTarget(aoTarget, "build/step-" + name + ".png");
            rebindSceneAfterStepDump();
            return;
        }
        if ("ssao-prepass".equals(step.target())) {
            if (prepassTarget == null) {
                return;
            }
            dumpColorTarget(prepassTarget, "build/step-" + name + ".png");
            rebindSceneAfterStepDump();
            return;
        }
        dumpColorTarget(sceneTarget, "build/step-" + name + ".png");
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER,
            floatDepth && sceneTarget != null ? fboBackend.fbo(sceneTarget.handle()) : 0);
        Gdx.gl.glViewport(0, 0, Math.max(w, 1), Math.max(h, 1));
    }

    /** Blit a multisample target into the single-sample scratch for readback. Plain targets read directly. */
    private int resolveForDump(io.github.sosgames.engine.gl.RenderTarget target, int fbo, boolean color) {
        if (target.desc().samples() <= 1) {
            return fbo;
        }
        if (dumpResolveTarget == null) {
            dumpResolveTarget = RenderTargetFactory.create(fboBackend,
                RenderTargetDesc.rgba("dump-resolve", 1, 1).depthTexture(true));
        }
        dumpResolveTarget.resize(target.width(), target.height());
        int scratch = fboBackend.fbo(dumpResolveTarget.handle());
        Gdx.gl30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fbo);
        Gdx.gl30.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
        Gdx.gl30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, scratch);
        int mask = color ? GL30.GL_COLOR_BUFFER_BIT : GL30.GL_DEPTH_BUFFER_BIT;
        Gdx.gl30.glBlitFramebuffer(0, 0, target.width(), target.height(),
            0, 0, target.width(), target.height(), mask, GL30.GL_NEAREST);
        return scratch;
    }

    private void dumpColorTarget(io.github.sosgames.engine.gl.RenderTarget target, String path) {
        if (target == null) {
            return;
        }
        try {
            int handle = target.handle();
            int fbo = fboBackend.fbo(handle);
            if (fbo == 0 || target.width() <= 0 || target.height() <= 0) {
                return;
            }
            int w = target.width();
            int h = target.height();
            java.nio.ByteBuffer pixels = java.nio.ByteBuffer.allocateDirect(w * h * 4)
                .order(java.nio.ByteOrder.nativeOrder());
            int readFbo = resolveForDump(target, fbo, true);
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, readFbo);
            Gdx.gl30.glReadPixels(0, 0, w, h, GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, pixels);
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            Pixmap pixmap = new Pixmap(w, h, Pixmap.Format.RGBA8888);
            java.nio.ByteBuffer out = pixmap.getPixels();
            for (int row = 0; row < h; row++) {
                int src = (h - 1 - row) * w * 4;
                int dst = row * w * 4;
                for (int i = 0; i < w * 4; i++) {
                    out.put(dst + i, pixels.get(src + i));
                }
            }
            com.badlogic.gdx.graphics.PixmapIO.writePNG(Gdx.files.local(path), pixmap);
            pixmap.dispose();
            Gdx.app.log("JVM-MW", "dumpTargets wrote " + path);
        } catch (RuntimeException e) {
            Gdx.app.log("JVM-MW", "dumpTargets " + path + " skipped: " + e.getMessage());
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }
    }

    private void dumpDepthTarget(io.github.sosgames.engine.gl.RenderTarget target, String path) {
        if (target == null) {
            return;
        }
        dumpDepthHandle(target, path);
    }

    private void dumpDepthHandle(io.github.sosgames.engine.gl.RenderTarget target, String path) {
        try {
            int fbo = fboBackend.fbo(target.handle());
            if (fbo == 0 || target.width() <= 0 || target.height() <= 0) {
                return;
            }
            int w = target.width();
            int h = target.height();
            FloatBuffer pixels = java.nio.ByteBuffer.allocateDirect(w * h * 4)
                .order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
            int readFbo = resolveForDump(target, fbo, false);
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, readFbo);
            Gdx.gl30.glReadPixels(0, 0, w, h, GL30.GL_DEPTH_COMPONENT, GL30.GL_FLOAT, pixels);
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            float min = Float.POSITIVE_INFINITY;
            float max = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < w * h; i++) {
                float v = pixels.get(i);
                min = Math.min(min, v);
                max = Math.max(max, v);
            }
            Pixmap pixmap = new Pixmap(w, h, Pixmap.Format.RGBA8888);
            java.nio.ByteBuffer out = pixmap.getPixels();
            float range = Math.max(max - min, 1e-9f);
            for (int row = 0; row < h; row++) {
                int srcRow = h - 1 - row;
                for (int x = 0; x < w; x++) {
                    float v = pixels.get(srcRow * w + x);
                    byte gray = (byte) Math.round(255f * (v - min) / range);
                    int dst = (row * w + x) * 4;
                    out.put(dst, gray).put(dst + 1, gray).put(dst + 2, gray).put(dst + 3, (byte) 255);
                }
            }
            com.badlogic.gdx.graphics.PixmapIO.writePNG(Gdx.files.local(path), pixmap);
            pixmap.dispose();
            Gdx.app.log("JVM-MW", "dumpTargets wrote " + path);
        } catch (RuntimeException e) {
            Gdx.app.log("JVM-MW", "dumpTargets " + path + " skipped: " + e.getMessage());
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }
    }

    private void syncFrustum(PerspectiveCamera cam) {
        frustumInv.set(cam.combined).inv();
        cam.frustum.update(frustumInv);
        cullFrustum.set(cam.combined.val);
    }

    /**
     * True means skip this chunk and every mesh under it. The box is the one
     * stored at load (or the loose sphere on a moving actor). Reflection
     * mirrors it over the water and also drops a chunk that is fully below
     * the surface. Meshes inside a rejected chunk are not counted in drawsCulled.
     */
    private boolean chunkCulled(PerspectiveCamera cam, SceneNode node, boolean reflection, CollectCtx ctx) {
        if (!node.chunk || !node.boundReady) {
            return false;
        }
        // Bisect aid: with any debug cull toggle on, draw only
        // the chunk holding the camera, to keep the uncull passes playable.
        if ((DebugVars.noCull || DebugVars.noDepth || DebugVars.noCullFace) && !node.actor
            && (cam.position.x < node.bMinX || cam.position.x > node.bMaxX
                || cam.position.y < node.bMinY || cam.position.y > node.bMaxY
                || cam.position.z < node.bMinZ || cam.position.z > node.bMaxZ)) {
            return true;
        }
        if (reflection && node.bMaxY < WaterMesh.HEIGHT) {
            return true;
        }
        float minX = node.bMinX - CHUNK_PAD;
        float minY = node.bMinY - CHUNK_PAD;
        float minZ = node.bMinZ - CHUNK_PAD;
        float maxX = node.bMaxX + CHUNK_PAD;
        float maxY = node.bMaxY + CHUNK_PAD;
        float maxZ = node.bMaxZ + CHUNK_PAD;
        if (reflection) {
            float lo = 2f * WaterMesh.HEIGHT - maxY;
            float hi = 2f * WaterMesh.HEIGHT - minY;
            minY = lo;
            maxY = hi;
            ctx.aabbMin.set(minX, minY, minZ);
            ctx.aabbMax.set(maxX, maxY, maxZ);
            ctx.cullBox.set(ctx.aabbMin, ctx.aabbMax);
            return !cullFrustum.intersectsAabb(ctx.cullBox.min.x, ctx.cullBox.min.y, ctx.cullBox.min.z,
                ctx.cullBox.max.x, ctx.cullBox.max.y, ctx.cullBox.max.z);
        }
        ctx.aabbMin.set(minX, minY, minZ);
        ctx.aabbMax.set(maxX, maxY, maxZ);
        ctx.cullBox.set(ctx.aabbMin, ctx.aabbMax);
        if (!cullFrustum.intersectsAabb(ctx.cullBox.min.x, ctx.cullBox.min.y, ctx.cullBox.min.z,
            ctx.cullBox.max.x, ctx.cullBox.max.y, ctx.cullBox.max.z)) {
            return true;
        }
        if (node.debugDraw || terrainChunk(node)) {
            return false;
        }
        if (!landmarkMesh(ctx) && beyondViewDistance(cam, ctx)) {
            return true;
        }
        return featureCulled(cam, Gdx.graphics.getHeight(), CAMERA_FEATURE_PIXELS, ctx);
    }

    private static boolean terrainChunk(SceneNode node) {
        for (int i = 0; i < node.meshes.size(); i++) {
            if (node.meshes.get(i).mesh.terrainPass) {
                return true;
            }
        }
        return false;
    }

    /**
     * True means skip this draw. Invalid AABB always draws. Order: tiny-on-screen,
     * then far clutter, then frustum (with the box mirrored for the reflection pass).
     */
    private boolean frustumCulled(PerspectiveCamera cam, SceneNode node, MeshGpu mesh, boolean reflection,
            CollectCtx ctx) {
        if (DebugVars.noCull) {
            return false;
        }
        // Actor worn/body meshes: bind-space bounds times the attach
        // node's world does not bracket the posed mesh, so the tests
        // below can cull garments center-frame at close range.
        // Actors are few; collect them whole like the FP subtree.
        if (inActorSubtree(node)) {
            return false;
        }
        if (mesh.localMin[0] > mesh.localMax[0]) {
            return false;
        }
        ctx.cullBox.inf();
        mesh.expandWorldAabb(node.world, ctx.cullBox);
        if (node.debugDraw) {
            return !cullFrustum.intersectsAabb(ctx.cullBox.min.x, ctx.cullBox.min.y, ctx.cullBox.min.z,
                ctx.cullBox.max.x, ctx.cullBox.max.y, ctx.cullBox.max.z);
        }
        if (reflection && waterPlaneClipped(ctx)) {
            return true;
        }
        boolean tiny;
        if (waterRtt) {
            tiny = !mesh.terrainPass && featureCulled(cam, reflectTarget.height(), WaterMesh.RTT_FEATURE_PIXELS, ctx);
        } else {
            tiny = featureCulled(cam, Gdx.graphics.getHeight(), CAMERA_FEATURE_PIXELS, ctx);
        }
        boolean tooFar = !mesh.terrainPass && !landmarkMesh(ctx) && beyondViewDistance(cam, ctx);
        // Groundcover rendering-distance cap (batch next25; upstream
        // default 6144, settings-default.cfg:1165 @ f4bec41): no landmark
        // exemption, and never in the mirrored reflection pass.
        boolean grassFar = mesh.groundcover && !reflection && beyondGroundcoverDistance(cam, ctx);
        // Reflection range cap (long-view speed): far land in the mirror is
        // half-res and wobble-distorted, so tiles past reflectionDistance
        // from the eye skip the mirror pass only. Main view unaffected.
        boolean reflFar = reflection && mesh.terrainPass
            && beyondDistance(cam, DebugVars.reflectionDistance, ctx);
        if (reflection) {
            reflectCullBoxOverWater(ctx);
        }
        if (!cullFrustum.intersectsAabb(ctx.cullBox.min.x, ctx.cullBox.min.y, ctx.cullBox.min.z,
            ctx.cullBox.max.x, ctx.cullBox.max.y, ctx.cullBox.max.z)) {
            ctx.culledFrustum++;
            return true;
        }
        if (!reflection && horizonWanted && frameLighting != null && frameLighting.horizonHeights != null
            && horizonBlockedMesh(cam.position, mesh, ctx)) {
            ctx.culledHorizon++;
            return true;
        }
        // Horizon culling inside the mirror (fps-improvement lever 5,
        // gated off by default): cullBox is mirrored by now, so the test
        // un-mirrors it and runs the real eye-to-real-box sight lines
        // (mirror invariance; ReflectionHorizonRules). The main view's
        // debounce state is not touched.
        if (reflection && DebugVars.reflectionHorizon && horizonWanted && frameLighting != null
            && frameLighting.horizonHeights != null
            && ReflectionHorizonRules.mirroredBoxBlocked(frameLighting, cam.position.x, cam.position.y,
                cam.position.z, ctx.cullBox.min.x, ctx.cullBox.min.y, ctx.cullBox.min.z, ctx.cullBox.max.x,
                ctx.cullBox.max.y, ctx.cullBox.max.z, WaterMesh.HEIGHT, ReflectionHorizonRules.BLOCK_MARGIN)) {
            ctx.culledHorizon++;
            return true;
        }
        if (tiny || tooFar || grassFar || reflFar) {
            ctx.culledFeature++;
        }
        boolean skip = tiny || tooFar || grassFar || reflFar;
        return skip;
    }

    /**
     * Far mesh hidden behind a terrain ridge along the eye-to-box sight line.
     * Two guards against flicker where the sight line grazes a crest: a wide
     * margin band (block past +384, release past -384) and a debounce — a
     * newly blocked mesh draws for 12 more frames before it actually culls.
     * Release is immediate once the line clears by the release margin.
     */
    private boolean horizonBlockedMesh(Vector3 eye, MeshGpu mesh, CollectCtx ctx) {
        // Test the nearest top point first, then the other top corners and the
        // center: a tile-sized box culls only when every point is blocked. One
        // point let a ridge hide whole tiles that were visible from above.
        float margin = mesh.horizonBlocked ? -384f : 384f;
        float topY = ctx.cullBox.max.y;
        float tx = Math.max(ctx.cullBox.min.x, Math.min(eye.x, ctx.cullBox.max.x));
        float tz = Math.max(ctx.cullBox.min.z, Math.min(eye.z, ctx.cullBox.max.z));
        boolean blockedNow = frameLighting.horizonBlocked(eye.x, eye.y, eye.z, tx, topY, tz, margin);
        if (blockedNow) {
            float cx = (ctx.cullBox.min.x + ctx.cullBox.max.x) * 0.5f;
            float cz = (ctx.cullBox.min.z + ctx.cullBox.max.z) * 0.5f;
            blockedNow = frameLighting.horizonBlocked(eye.x, eye.y, eye.z, ctx.cullBox.min.x, topY, ctx.cullBox.min.z, margin)
                && frameLighting.horizonBlocked(eye.x, eye.y, eye.z, ctx.cullBox.min.x, topY, ctx.cullBox.max.z, margin)
                && frameLighting.horizonBlocked(eye.x, eye.y, eye.z, ctx.cullBox.max.x, topY, ctx.cullBox.min.z, margin)
                && frameLighting.horizonBlocked(eye.x, eye.y, eye.z, ctx.cullBox.max.x, topY, ctx.cullBox.max.z, margin)
                && frameLighting.horizonBlocked(eye.x, eye.y, eye.z, cx, topY, cz, margin);
        }
        // Debounce state lives on the shared template; workers may test the
        // same mesh concurrently, so only the state update is serialized.
        synchronized (mesh) {
            if (!blockedNow) {
                mesh.horizonBlocked = false;
                mesh.horizonBlockedFrames = 0;
                return false;
            }
            if (mesh.horizonBlocked) {
                return true;
            }
            if (++mesh.horizonBlockedFrames >= 12) {
                mesh.horizonBlocked = true;
                return true;
            }
            return false;
        }
    }

    /**
     * The mirror clip keeps {@code y >= HEIGHT} from either side of the surface.
     * A box entirely below that is thrown away after submit. Flipping this when
     * the eye is underwater drops the docks and leaves the clear sky, which the
     * fresnel ring then paints around the dark window.
     */
    private boolean waterPlaneClipped(CollectCtx ctx) {
        return ctx.cullBox.max.y < WaterMesh.HEIGHT;
    }

    /** Mirror the world AABB over the water plane so it can be tested against the player frustum. */
    private void reflectCullBoxOverWater(CollectCtx ctx) {
        ctx.aabbMin.set(ctx.cullBox.min);
        ctx.aabbMax.set(ctx.cullBox.max);
        float minY = 2f * WaterMesh.HEIGHT - ctx.aabbMax.y;
        float maxY = 2f * WaterMesh.HEIGHT - ctx.aabbMin.y;
        ctx.aabbMin.y = minY;
        ctx.aabbMax.y = maxY;
        ctx.cullBox.set(ctx.aabbMin, ctx.aabbMax);
    }

    /**
     * How many pixels the mesh's bounding sphere covers. OpenMW uses viewport height.
     * The reflection map passes its own height and 20 px; the main view passes window height and 2 px.
     */
    private boolean featureCulled(PerspectiveCamera cam, float viewportPx, float pixelSize, CollectCtx ctx) {
        if (viewportPx < 1f) {
            return false;
        }
        ctx.cullBox.getCenter(ctx.meshCenter);
        float dx = ctx.cullBox.max.x - ctx.cullBox.min.x;
        float dy = ctx.cullBox.max.y - ctx.cullBox.min.y;
        float dz = ctx.cullBox.max.z - ctx.cullBox.min.z;
        float radius = 0.5f * (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        ctx.meshCenter.mul(cam.view);
        float dist = Math.abs(ctx.meshCenter.z);
        if (dist <= radius) {
            return false;
        }
        float pixels = radius * viewportPx / (dist * 2f * tanHalfFov);
        return pixels < pixelSize;
    }

    /** Trees/shacks: longest world-axis ≥ 128, so distant hills are not empty. */
    private boolean landmarkMesh(CollectCtx ctx) {
        float dx = ctx.cullBox.max.x - ctx.cullBox.min.x;
        float dy = ctx.cullBox.max.y - ctx.cullBox.min.y;
        float dz = ctx.cullBox.max.z - ctx.cullBox.min.z;
        return Math.max(dx, Math.max(dy, dz)) >= LANDMARK_EXTENT;
    }

    /** Small clutter past OpenMW viewing distance. Landmarks still draw. */
    private boolean beyondViewDistance(PerspectiveCamera cam, CollectCtx ctx) {
        return beyondDistance(cam, DebugVars.exteriorViewDistance, ctx);
    }

    /**
     * Groundcover cap (batch next25): min(view distance, groundcover
     * rendering distance) with no landmark exemption; a zero cap hides
     * grass everywhere.
     */
    private boolean beyondGroundcoverDistance(PerspectiveCamera cam, CollectCtx ctx) {
        float limit = Math.min(DebugVars.exteriorViewDistance, DebugVars.groundcoverRenderingDistance);
        return limit <= 0f || beyondDistance(cam, limit, ctx);
    }

    private boolean beyondDistance(PerspectiveCamera cam, float limit, CollectCtx ctx) {
        float d2 = 0f;
        if (cam.position.x < ctx.cullBox.min.x) {
            float d = ctx.cullBox.min.x - cam.position.x;
            d2 += d * d;
        } else if (cam.position.x > ctx.cullBox.max.x) {
            float d = cam.position.x - ctx.cullBox.max.x;
            d2 += d * d;
        }
        if (cam.position.y < ctx.cullBox.min.y) {
            float d = ctx.cullBox.min.y - cam.position.y;
            d2 += d * d;
        } else if (cam.position.y > ctx.cullBox.max.y) {
            float d = cam.position.y - ctx.cullBox.max.y;
            d2 += d * d;
        }
        if (cam.position.z < ctx.cullBox.min.z) {
            float d = ctx.cullBox.min.z - cam.position.z;
            d2 += d * d;
        } else if (cam.position.z > ctx.cullBox.max.z) {
            float d = cam.position.z - ctx.cullBox.max.z;
            d2 += d * d;
        }
        return d2 > limit * limit;
    }

    /**
     * Draw the water plane using the two maps filled earlier. Screen UVs sample those
     * maps; the normal map wobbles the UVs so the reflection looks wavy.
     */
    private boolean waterReady;

    /** Lazy water program + normal-map load on first full-shader draw. */
    private void ensureWater() {
        if (waterReady) {
            return;
        }
        waterReady = true;
        waterProgram = compile(WATER_VERT, WATER_FRAG);
        uWaterMvp = Gdx.gl.glGetUniformLocation(waterProgram, "u_mvp");
        uWaterModel = Gdx.gl.glGetUniformLocation(waterProgram, "u_model");
        uWaterView = Gdx.gl.glGetUniformLocation(waterProgram, "u_view");
        uWaterNormal = Gdx.gl.glGetUniformLocation(waterProgram, "u_normalMap");
        uWaterReflection = Gdx.gl.glGetUniformLocation(waterProgram, "u_reflectionMap");
        uWaterTime = Gdx.gl.glGetUniformLocation(waterProgram, "u_time");
        uWaterCamTes = Gdx.gl.glGetUniformLocation(waterProgram, "u_cameraTes");
        uWaterHeight = Gdx.gl.glGetUniformLocation(waterProgram, "u_waterHeight");
        uWaterSunDir = Gdx.gl.glGetUniformLocation(waterProgram, "u_sunDirTes");
        uWaterSunDiffuse = Gdx.gl.glGetUniformLocation(waterProgram, "u_sunDiffuse");
        uWaterSunVis = Gdx.gl.glGetUniformLocation(waterProgram, "u_sunVis");
        uWaterAmbient = Gdx.gl.glGetUniformLocation(waterProgram, "u_ambientLight");
        uWaterNear = Gdx.gl.glGetUniformLocation(waterProgram, "u_cameraNear");
        uWaterFar = Gdx.gl.glGetUniformLocation(waterProgram, "u_cameraFar");
        uWaterScreen = Gdx.gl.glGetUniformLocation(waterProgram, "u_screenRes");
        uWaterRefraction = Gdx.gl.glGetUniformLocation(waterProgram, "u_refractionMap");
        uWaterRefractionDepth = Gdx.gl.glGetUniformLocation(waterProgram, "u_refractionDepthMap");
        uWaterFogEnabled = Gdx.gl.glGetUniformLocation(waterProgram, "u_fogEnabled");
        uWaterFogStart = Gdx.gl.glGetUniformLocation(waterProgram, "u_fogStart");
        uWaterFogScale = Gdx.gl.glGetUniformLocation(waterProgram, "u_fogScale");
        uWaterFogColor = Gdx.gl.glGetUniformLocation(waterProgram, "u_fogColor");
        uWaterRainIntensity = Gdx.gl.glGetUniformLocation(waterProgram, "u_rainIntensity");
        uWaterRainRippleDetail = Gdx.gl.glGetUniformLocation(waterProgram, "u_rainRippleDetail");
        uWaterActorRipples = Gdx.gl.glGetUniformLocation(waterProgram, "u_actorRipples[0]");
        uWaterActorRippleCount = Gdx.gl.glGetUniformLocation(waterProgram, "u_actorRippleCount");
        Pixmap nmPix = new Pixmap(Gdx.files.internal("textures/omw/water_nm.png"));
        waterNm = new Texture(nmPix);
        nmPix.dispose();
        waterNm.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        waterNm.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
    }

    private void drawWater(PerspectiveCamera cam, SceneNode root, CellLighting lighting, boolean underwater) {
        waterDraws = 0;
        // Simple-water fallback ([Water] shader = false upstream,
        // settings-default.cfg:665 @ f4bec41): flat unlit transparent
        // plane instead of WATER_FRAG + its reflection/refraction maps.
        // Read live like u_rainRippleDetail below; off (default) never
        // reaches the lazy compile, so the full-shader draw under this
        // gate is unchanged. Any fallback failure latches off and this
        // same call falls through to the full path (fail-open).
        if (WaterRipples.useSimpleWater(DebugVars.simpleWater) && ensureSimpleWaterProgram()) {
            drawSimpleWater(cam, root, lighting, underwater);
            return;
        }
        ensureWater();
        if (glCache.bindProgram(waterProgram)) {
            Gdx.gl.glUseProgram(waterProgram);
        }
        upload(uWaterView, cam.view);
        Gdx.gl.glUniform1i(uWaterNormal, 0);
        Gdx.gl.glUniform1i(uWaterReflection, 1);
        Gdx.gl.glUniform1i(uWaterRefraction, 2);
        Gdx.gl.glUniform1i(uWaterRefractionDepth, 3);
        Gdx.gl.glUniform1f(uWaterTime, waterTime);
        // Water shader is TES3 Z-up: GL (x,y,z) → TES (x, −z, y). u_cameraTes.z is GL eye Y.
        Gdx.gl.glUniform3f(uWaterCamTes, cam.position.x, -cam.position.z, cam.position.y);
        Gdx.gl.glUniform1f(uWaterHeight, WaterMesh.HEIGHT);
        if (lighting == null) {
            Gdx.gl.glUniform3f(uWaterSunDir, 0.35f, -0.45f, 0.8f);
            Gdx.gl.glUniform3f(uWaterSunDiffuse, 1f, 1f, 1f);
            Gdx.gl.glUniform1f(uWaterSunVis, 1f);
            Gdx.gl.glUniform3f(uWaterAmbient, 0.35f, 0.35f, 0.35f);
        } else {
            Gdx.gl.glUniform3f(uWaterSunDir, lighting.sunDir[0], -lighting.sunDir[2], lighting.sunDir[1]);
            Gdx.gl.glUniform3f(uWaterSunDiffuse, lighting.sunDiffuse[0], lighting.sunDiffuse[1], lighting.sunDiffuse[2]);
            Gdx.gl.glUniform1f(uWaterSunVis, lighting.exterior ? cycle.sunVis : 1f);
            Gdx.gl.glUniform3f(uWaterAmbient, lighting.ambient[0], lighting.ambient[1], lighting.ambient[2]);
        }
        Gdx.gl.glUniform1f(uWaterNear, cam.near);
        Gdx.gl.glUniform1f(uWaterFar, cam.far);
        // Rain ripples (renderingmanager.cpp:657 @ f4bec41): precip alpha of the
        // supplying weather, only exterior with the eye above the plane.
        Gdx.gl.glUniform1f(uWaterRainIntensity, RainRipples.intensity(cycle.precipAlpha,
                RainRipples.enabledFor(cycle.weather().precipSource()),
                lighting != null && lighting.exterior, underwater));
        // Rain ripple detail (water.cpp:683-684 @ f4bec41): upstream a
        // compile-time define, here a runtime uniform so the dense
        // detail-2 layers can toggle live. Clamped like the upstream
        // sanitizer (water.hpp:25 @ f4bec41); missing location skips.
        if (uWaterRainRippleDetail >= 0) {
            Gdx.gl.glUniform1i(uWaterRainRippleDetail,
                    WaterRipples.clampRainRippleDetail(DebugVars.rainRippleDetail));
        }
        // Actor ripple impulses (player + seam actors wading): pure CPU
        // feed into WaterRipples, then the last tick's parked triples are
        // packed to world TES and uploaded for the shader rings. A missing
        // uniform location (compiler kept neither input) skips the upload;
        // the draw proceeds either way. Fail-open, never blocks the draw.
        feedWaterRipples(cam);
        int actorRippleCount = waterRipples != null
            ? waterRipples.packShaderImpulses(actorRippleScratch, WaterRipples.SHADER_IMPULSE_CAP)
            : 0;
        if (uWaterActorRipples >= 0 && actorRippleCount > 0) {
            actorRippleBuf.clear();
            actorRippleBuf.put(actorRippleScratch, 0, actorRippleCount * 3);
            actorRippleBuf.flip();
            Gdx.gl.glUniform3fv(uWaterActorRipples, actorRippleCount, actorRippleBuf);
        }
        if (uWaterActorRippleCount >= 0) {
            Gdx.gl.glUniform1i(uWaterActorRippleCount, actorRippleCount);
        }
        Gdx.gl.glUniform2f(uWaterScreen, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        bindFog(uWaterFogEnabled, uWaterFogStart, uWaterFogScale, uWaterFogColor, lighting, false, underwater);
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
        int nmTex = waterNm.getTextureObjectHandle();
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, nmTex);
        if (glCache.setTextureWrap(nmTex, GL20.GL_REPEAT, GL20.GL_REPEAT)) {
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_REPEAT);
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_REPEAT);
        }
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE1);
        int reflectTex = fboBackend.color(reflectTarget.handle());
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, reflectTex);
        if (glCache.setTextureWrap(reflectTex, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE)) {
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
        }
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE2);
        int refractTex = fboBackend.color(refractTarget.handle());
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, refractTex);
        if (glCache.setTextureWrap(refractTex, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE)) {
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
        }
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE3);
        int refractDepthTex = fboBackend.depth(refractTarget.handle());
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, refractDepthTex);
        if (glCache.setTextureWrap(refractDepthTex, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE)) {
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
        }
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_COMPARE_MODE, GL20.GL_NONE);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthFunc(GL20.GL_GEQUAL);
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glFrontFace(GL20.GL_CCW);
        drawWaterNode(cam, root);
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
        pipeline.recordDraws(FramePasses.WATER, waterDraws);
    }

    private void drawWaterNode(PerspectiveCamera cam, SceneNode node) {
        if (!node.skipMeshes) {
            for (MeshInstance inst : node.meshes) {
                MeshGpu mesh = inst.mesh;
                if (!mesh.waterShader) {
                    continue;
                }
                mvp.set(drawCombined).mul(node.world);
                upload(uWaterMvp, mvp);
                upload(uWaterModel, node.world);
                Gdx.gl30.glBindVertexArray(mesh.vao);
                Gdx.gl.glDrawElements(GL20.GL_TRIANGLES, mesh.indexCount, GL20.GL_UNSIGNED_SHORT, 0);
                waterDraws++;
                if (profiler != null) {
                    profiler.addDraw(-1, mesh.indexCount, mesh.farChunk);
                }
            }
        }
        for (SceneNode child : node.children) {
            drawWaterNode(cam, child);
        }
    }

    /**
     * Simple-water fallback program, compiled once lazily (sunglare
     * pattern). No VAO of its own: the draw reuses the water mesh VAOs,
     * whose attribute locations the vertex shader mirrors. A failure
     * latches the fallback off for the session; the full shader stands.
     */
    private boolean ensureSimpleWaterProgram() {
        if (simpleWaterProgsReady) {
            return true;
        }
        if (simpleWaterBroken) {
            return false;
        }
        int prog = 0;
        try {
            prog = compile(SIMPLE_WATER_VERT, SIMPLE_WATER_FRAG);
            simpleWaterProgram = prog;
            uSimpleMvp = Gdx.gl.glGetUniformLocation(prog, "u_mvp");
            uSimpleModel = Gdx.gl.glGetUniformLocation(prog, "u_model");
            uSimpleView = Gdx.gl.glGetUniformLocation(prog, "u_view");
            uSimpleColor = Gdx.gl.glGetUniformLocation(prog, "u_simpleColor");
            uSimpleFogEnabled = Gdx.gl.glGetUniformLocation(prog, "u_fogEnabled");
            uSimpleFogStart = Gdx.gl.glGetUniformLocation(prog, "u_fogStart");
            uSimpleFogScale = Gdx.gl.glGetUniformLocation(prog, "u_fogScale");
            uSimpleFogColor = Gdx.gl.glGetUniformLocation(prog, "u_fogColor");
            simpleWaterProgsReady = true;
            return true;
        } catch (RuntimeException e) {
            simpleWaterBroken = true;
            Gdx.app.log("ForwardRenderer", "simple water unavailable: " + e.getMessage());
            if (prog != 0) {
                Gdx.gl.glDeleteProgram(prog);
            }
            simpleWaterProgram = 0;
            return false;
        }
    }

    /**
     * Simple-water draw: the same water meshes through a flat unlit
     * transparent program, mirroring upstream's simple state set
     * (waterutil.cpp:68-89 @ f4bec41: blend on, cull off, depth write
     * off) at alpha {@link WaterRipples#SIMPLE_WATER_ALPHA}, with the
     * same per-pixel fog tail as {@link #WATER_FRAG} (upstream recreates
     * the simple material through its scene shaders for exactly that,
     * water.cpp:603-606 @ f4bec41). DIFFERS: no animated surface
     * flipbook texture (water.cpp:576-601 @ f4bec41) and the caller
     * still fills the reflection/refraction maps this frame; both are
     * cost, not correctness. Fail-open: a draw failure latches the
     * fallback off and the next frame uses the full shader.
     */
    private void drawSimpleWater(PerspectiveCamera cam, SceneNode root, CellLighting lighting,
                                 boolean underwater) {
        if (glCache.bindProgram(simpleWaterProgram)) {
            Gdx.gl.glUseProgram(simpleWaterProgram);
        }
        upload(uSimpleView, cam.view);
        float ambientR = 0.35f;
        float ambientG = 0.35f;
        float ambientB = 0.35f;
        if (lighting != null) {
            ambientR = lighting.ambient[0];
            ambientG = lighting.ambient[1];
            ambientB = lighting.ambient[2];
        }
        WaterRipples.simpleWaterRgb(ambientR, ambientG, ambientB, simpleWaterRgb);
        Gdx.gl.glUniform4f(uSimpleColor, simpleWaterRgb[0], simpleWaterRgb[1], simpleWaterRgb[2],
                WaterRipples.SIMPLE_WATER_ALPHA);
        bindFog(uSimpleFogEnabled, uSimpleFogStart, uSimpleFogScale, uSimpleFogColor, lighting, false,
                underwater);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthFunc(GL20.GL_GEQUAL);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glFrontFace(GL20.GL_CCW);
        try {
            drawSimpleWaterNode(cam, root);
        } catch (RuntimeException e) {
            simpleWaterBroken = true;
            Gdx.app.log("ForwardRenderer", "simple water: " + e.getMessage());
        }
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
        pipeline.recordDraws(FramePasses.WATER, waterDraws);
    }

    private void drawSimpleWaterNode(PerspectiveCamera cam, SceneNode node) {
        if (!node.skipMeshes) {
            for (MeshInstance inst : node.meshes) {
                MeshGpu mesh = inst.mesh;
                if (!mesh.waterShader) {
                    continue;
                }
                mvp.set(drawCombined).mul(node.world);
                upload(uSimpleMvp, mvp);
                upload(uSimpleModel, node.world);
                Gdx.gl30.glBindVertexArray(mesh.vao);
                Gdx.gl.glDrawElements(GL20.GL_TRIANGLES, mesh.indexCount, GL20.GL_UNSIGNED_SHORT, 0);
                waterDraws++;
                if (profiler != null) {
                    profiler.addDraw(-1, mesh.indexCount, mesh.farChunk);
                }
            }
        }
        for (SceneNode child : node.children) {
            drawSimpleWaterNode(cam, child);
        }
    }

    /** True when this cell has a water plane. Fills {@link #waterBox}. */
    private boolean collectWater(SceneNode node) {
        waterBox.inf();
        return expandWater(node, waterBox);
    }

    private boolean expandWater(SceneNode node, BoundingBox box) {
        boolean any = false;
        if (!node.skipMeshes) {
            for (MeshInstance inst : node.meshes) {
                if (inst.mesh.waterShader) {
                    inst.mesh.expandWorldAabb(node.world, box);
                    any = true;
                }
            }
        }
        for (SceneNode child : node.children) {
            if (expandWater(child, box)) {
                any = true;
            }
        }
        return any;
    }

    /** A ready occlusion answer. Visible refreshes the hold. Hidden starts it counting down. */
    private void noteOcclusion(WaterOcclusion.Result result) {
        if (result == WaterOcclusion.Result.VISIBLE) {
            occlusionKnown = true;
            waterHold = 45;
            waterShown = true;
        } else if (result == WaterOcclusion.Result.HIDDEN) {
            occlusionKnown = true;
            holdWater(false);
        }
    }

    /**
     * Draw the water quad into the current depth buffer with color and depth
     * writes off. Samples that pass are water in front of land. The result is
     * not read this frame.
     */
    private void queryWater(SceneNode root) {
        if (!occlusion.begin()) {
            return;
        }
        Gdx.gl.glColorMask(false, false, false, false);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthFunc(GL20.GL_GEQUAL);
        if (glCache.bindProgram(occProgram)) {
            Gdx.gl.glUseProgram(occProgram);
        }
        try {
            drawOccWater(root);
        } finally {
            occlusion.end();
            Gdx.gl.glColorMask(true, true, true, true);
            Gdx.gl.glDepthMask(true);
        }
    }

    /**
     * Measures how much of the sun disc is visible (visible/total
     * sample counts over the disc quad, mirroring {@link #queryWater}).
     * Fail-open: without query support the ratio stays 1.
     */
    private void querySun(PerspectiveCamera cam) {
        if (!DebugVars.sunglare || sun == null || sun.root == null || cycle.sunAlpha <= 0.01f) {
            return;
        }
        if (!sun.sunQuadWorldCorners(sunCorners)) {
            return;
        }
        if (!sunVisibility.beginFrame(sunCorners)) {
            return;
        }
        sunSkyView.set(cam.view);
        sunSkyView.val[12] = 0f;
        sunSkyView.val[13] = 0f;
        sunSkyView.val[14] = 0f;
        Gdx.gl.glColorMask(false, false, false, false);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthFunc(GL20.GL_GEQUAL);
        if (glCache.bindProgram(occProgram)) {
            Gdx.gl.glUseProgram(occProgram);
        }
        try {
            try {
                drawSunQueryQuad();
            } finally {
                sunVisibility.endFrameVisible();
            }
            if (sunVisibility.beginTotalFrame()) {
                try {
                    Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
                    drawSunQueryQuad();
                } finally {
                    sunVisibility.endTotalFrame();
                }
            }
        } finally {
            Gdx.gl.glColorMask(true, true, true, true);
            Gdx.gl.glDepthMask(true);
        }
    }

    private void drawSunQueryQuad() {
        mvp.set(drawProj).mul(sunSkyView).mul(sun.discWorldMatrix(sunDiscWorld));
        upload(uOccMvp, mvp);
        Gdx.gl30.glBindVertexArray(sun.discMesh().vao);
        Gdx.gl.glDrawElements(GL20.GL_TRIANGLES, sun.discMesh().indexCount,
            GL20.GL_UNSIGNED_SHORT, 0);
    }

    private void drawOccWater(SceneNode node) {
        if (!node.skipMeshes) {
            for (MeshInstance inst : node.meshes) {
                MeshGpu mesh = inst.mesh;
                if (!mesh.waterShader) {
                    continue;
                }
                mvp.set(drawCombined).mul(node.world);
                upload(uOccMvp, mvp);
                Gdx.gl30.glBindVertexArray(mesh.vao);
                Gdx.gl.glDrawElements(GL20.GL_TRIANGLES, mesh.indexCount, GL20.GL_UNSIGNED_SHORT, 0);
            }
        }
        for (SceneNode child : node.children) {
            drawOccWater(child);
        }
    }

    /** Keep the reflection maps for a few frames after water leaves the view. */
    private boolean holdWater(boolean saw) {
        if (saw) {
            waterHold = 45;
            waterShown = true;
            return true;
        }
        if (waterHold > 0) {
            waterHold--;
            return waterShown;
        }
        waterShown = false;
        return false;
    }

    /**
     * True when the water rectangle crosses the view volume. The flat 80000 box
     * still overlaps a look straight up, so the box test cannot decide this.
     */
    private boolean waterPlaneInFrustum(PerspectiveCamera cam) {
        Vector3[] pts = cam.frustum.planePoints;
        float h = WaterMesh.HEIGHT;
        for (int i = 0; i < FRUSTUM_EDGE.length; i += 2) {
            Vector3 a = pts[FRUSTUM_EDGE[i]];
            Vector3 b = pts[FRUSTUM_EDGE[i + 1]];
            float da = a.y - h;
            float db = b.y - h;
            if (da == 0f && inWaterRect(a.x, a.z)) {
                return true;
            }
            if (db == 0f && inWaterRect(b.x, b.z)) {
                return true;
            }
            if ((da > 0f && db < 0f) || (da < 0f && db > 0f)) {
                float t = da / (da - db);
                float x = a.x + (b.x - a.x) * t;
                float z = a.z + (b.z - a.z) * t;
                if (inWaterRect(x, z)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean inWaterRect(float x, float z) {
        return x >= waterBox.min.x - 1f && x <= waterBox.max.x + 1f
            && z >= waterBox.min.z - 1f && z <= waterBox.max.z + 1f;
    }

    /**
     * Sky NIFs sit at the origin. Zeroing the view translation makes them follow the
     * camera so they never look like a painted lid over Seyda Neen. Depth writes off
     * so world meshes always win. Sun is skipped in the reflection map. Underwater,
     * the dome is the fog color and the sun and clouds stay off, on the main view
     * and in the mirror, so the sea floor does not open onto a clear day.
     */
    private boolean skyReady;

    /** Lazy sky program + atmosphere/cloud/sun/star/moon assets. */
    private void ensureSky() {
        if (skyReady) {
            return;
        }
        skyReady = true;
        skyProgram = compile(SKY_VERT, SKY_FRAG);
        uSkyMvp = Gdx.gl.glGetUniformLocation(skyProgram, "u_mvp");
        uSkyModel = Gdx.gl.glGetUniformLocation(skyProgram, "u_model");
        uSkyView = Gdx.gl.glGetUniformLocation(skyProgram, "u_view");
        uSkyFar = Gdx.gl.glGetUniformLocation(skyProgram, "u_farClip");
        uSkyEmission = Gdx.gl.glGetUniformLocation(skyProgram, "u_emission");
        uSkyPass = Gdx.gl.glGetUniformLocation(skyProgram, "u_pass");
        uSkyDiffuse = Gdx.gl.glGetUniformLocation(skyProgram, "u_diffuse");
        uSkyOpacity = Gdx.gl.glGetUniformLocation(skyProgram, "u_opacity");
        uSkyFog = Gdx.gl.glGetUniformLocation(skyProgram, "u_fogColor");
        uSkyScroll = Gdx.gl.glGetUniformLocation(skyProgram, "u_scroll");
        uSkyMask = Gdx.gl.glGetUniformLocation(skyProgram, "u_mask");
        uSkyMoonBlend = Gdx.gl.glGetUniformLocation(skyProgram, "u_moonBlend");
        uSkyAtmoFade = Gdx.gl.glGetUniformLocation(skyProgram, "u_atmoFade");
        try {
            sky = new SkyAtmosphere();
            sky.load();
        } catch (Exception e) {
            Gdx.app.error("ForwardRenderer", "sky atmosphere", e);
            if (sky != null) {
                sky.dispose();
                sky = null;
            }
        }
        try {
            clouds = new SkyClouds();
            clouds.load();
        } catch (Exception e) {
            Gdx.app.error("ForwardRenderer", "sky clouds", e);
            if (clouds != null) {
                clouds.dispose();
                clouds = null;
            }
        }
        try {
            sun = new SkySun();
            sun.load();
        } catch (Exception e) {
            Gdx.app.error("ForwardRenderer", "sky sun", e);
            if (sun != null) {
                sun.dispose();
                sun = null;
            }
        }
        try {
            stars = new SkyStars();
            stars.load();
        } catch (Exception e) {
            Gdx.app.error("ForwardRenderer", "sky stars", e);
            if (stars != null) {
                stars.dispose();
                stars = null;
            }
        }
        try {
            masser = new SkyMoon(true);
            masser.load(MoonModel.Phase.Full);
        } catch (Exception e) {
            Gdx.app.error("ForwardRenderer", "sky masser", e);
            if (masser != null) {
                masser.dispose();
                masser = null;
            }
        }
        try {
            secunda = new SkyMoon(false);
            secunda.load(MoonModel.Phase.Full);
        } catch (Exception e) {
            Gdx.app.error("ForwardRenderer", "sky secunda", e);
            if (secunda != null) {
                secunda.dispose();
                secunda = null;
            }
        }
    }

    private void drawSky(PerspectiveCamera cam, boolean reflection, CellLighting underwater) {
        if (!skyReady && underwater == null) {
            ensureSky();
        }
        boolean haveSky = sky != null && sky.root != null;
        boolean haveClouds = underwater == null && clouds != null && clouds.root != null;
        boolean haveSun = underwater == null && !reflection && sun != null && sun.root != null
            && cycle.sunAlpha > 0.01f;
        boolean haveStars = underwater == null && stars != null && stars.root != null
            && cycle.night && cycle.nightFade > 0.01f;
        boolean haveMasser = underwater == null && masser != null && masser.root != null && masser.available
            && masser.state != null && masser.state.moonAlpha > 0.01f;
        boolean haveSecunda = underwater == null && secunda != null && secunda.root != null && secunda.available
            && secunda.state != null && secunda.state.moonAlpha > 0.01f;
        if (!reflection) {
            // Fresh fade this frame; the sun branch below fills it, every
            // other path (underwater, night, no sun, early-out) leaves 0.
            sunglareFadeNow = 0f;
        }
        skyDraws = 0;
        if (!haveSky && !haveClouds && !haveSun && !haveStars && !haveMasser && !haveSecunda) {
            pipeline.recordDraws(reflection ? FramePasses.REFLECTION_SKY : FramePasses.SKY, 0);
            return;
        }
        skyView.set(cam.view);
        skyView.val[12] = 0f;
        skyView.val[13] = 0f;
        skyView.val[14] = 0f;
        skyCombined.set(drawProj).mul(skyView);
        if (glCache.bindProgram(skyProgram)) {
            Gdx.gl.glUseProgram(skyProgram);
        }
        upload(uSkyView, skyView);
        Gdx.gl.glUniform1f(uSkyFar, clipZeroToOne ? 0f : -1f);
        Gdx.gl.glUniform1i(uSkyDiffuse, 0);
        Gdx.gl.glUniform1i(uSkyMask, 1);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthFunc(GL20.GL_GEQUAL);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        if (haveSky) {
            Gdx.gl.glUniform1i(uSkyPass, 0);
            if (underwater != null) {
                underwater.underwaterFogColor(uwFog);
                Gdx.gl.glUniform3f(uSkyEmission, uwFog[0], uwFog[1], uwFog[2]);
            } else {
                Gdx.gl.glUniform3f(uSkyEmission, cycle.sky[0], cycle.sky[1], cycle.sky[2]);
            }
            drawSkyNode(sky.root, reflection);
        }
        if (haveStars) {
            Gdx.gl.glUniform1i(uSkyPass, SkyStars.PASS);
            Gdx.gl.glUniform1f(uSkyOpacity, cycle.nightFade * cycle.glareView);
            drawSkyNode(stars.root, reflection);
        }
        if (haveMasser) {
            drawMoon(masser, false, reflection);
        }
        if (haveSecunda) {
            drawMoon(secunda, secundaRed, reflection);
        }
        if (haveSun) {
            float ratio = sunVisibility.pollRatio();
            sun.setFlashVisibleRatio(ratio);
            float angle = SkyGlareRules.angleBetween(cam.direction.x, cam.direction.y,
                cam.direction.z, cycle.sunPosTes[0], cycle.sunPosTes[2],
                -cycle.sunPosTes[1]);
            float fade = DebugVars.sunglare
                ? SkyGlareRules.glareFade(angle, ClearCycle.glareFade(cycle.hour),
                    cycle.glareView, ratio)
                : 0f;
            sun.setGlareFade(fade);
            // Same fade drives the post-present sunglare wash (drawSunglareWash).
            sunglareFadeNow = fade;
            Gdx.gl.glUniform1i(uSkyPass, SkySun.PASS);
            Gdx.gl.glUniform1f(uSkyOpacity, cycle.sunAlpha * cycle.glareView);
            SceneNode flashNode = sun.flashNode();
            boolean flashSkipped = flashNode != null && flashNode.skipMeshes;
            if (flashNode != null) {
                flashNode.skipMeshes = true;
            }
            drawSkyNode(sun.root, reflection);
            if (flashNode != null) {
                flashNode.skipMeshes = flashSkipped;
                if (!flashSkipped && sun.hasFlash() && fade > 0f) {
                    Gdx.gl.glUniform1f(uSkyOpacity,
                        cycle.sunAlpha * cycle.glareView * sun.flashMesh().matAlpha);
                    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
                    Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
                    drawSkyNode(flashNode, reflection);
                    Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
                    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
                }
            }
        }
        if (haveClouds) {
            Gdx.gl.glUniform1i(uSkyPass, SkyClouds.PASS);
            Gdx.gl.glUniform3f(uSkyEmission, cycle.cloudEmission[0], cycle.cloudEmission[1], cycle.cloudEmission[2]);
            Gdx.gl.glUniform3f(uSkyFog, cycle.fog[0], cycle.fog[1], cycle.fog[2]);
            Gdx.gl.glUniform1f(uSkyOpacity, clouds.alpha * cycle.cloudOpacity);
            Gdx.gl.glUniform1f(uSkyScroll, clouds.timer);
            drawSkyNode(clouds.root, reflection);
            if (clouds.nextVisible()) {
                Gdx.gl.glUniform1f(uSkyOpacity, clouds.alpha2 * cycle.cloudOpacity);
                Gdx.gl.glUniform1f(uSkyScroll, clouds.timer2);
                drawSkyNode(clouds.root2, reflection);
            }
        }
        Gdx.gl.glDisable(GL20.GL_BLEND);
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glEnable(GL20.GL_CULL_FACE);
        Gdx.gl.glFrontFace(GL20.GL_CCW);
        pipeline.recordDraws(reflection ? FramePasses.REFLECTION_SKY : FramePasses.SKY, skyDraws);
    }

    /** Moon pass 3 uniforms (sky.frag paintMoon @ f4bec41). Effective alpha
     *  is assigned, never accumulated (skyutil.cpp:897-900 adjustTransparency). */
    private void drawMoon(SkyMoon moon, boolean red, boolean reflection) {
        MoonModel.MoonState state = moon.state;
        float effectiveAlpha = state.moonAlpha * cycle.glareView;
        float sb = state.shadowBlend;
        Gdx.gl.glUniform1i(uSkyPass, SkyMoon.PASS);
        Gdx.gl.glUniform3f(uSkyEmission, cycle.sky[0], cycle.sky[1], cycle.sky[2]);
        Gdx.gl.glUniform1f(uSkyOpacity, effectiveAlpha);
        Gdx.gl.glUniform4f(uSkyAtmoFade, cycle.sky[0], cycle.sky[1], cycle.sky[2], effectiveAlpha);
        if (red) {
            Gdx.gl.glUniform4f(uSkyMoonBlend, sb, 20f / 255f * sb, 20f / 255f * sb, 1f);
        } else {
            Gdx.gl.glUniform4f(uSkyMoonBlend, sb, sb, sb, 1f);
        }
        drawSkyNode(moon.root, reflection);
    }

    private void drawSkyNode(SceneNode node, boolean reflection) {
        if (!node.skipMeshes) {
            for (MeshInstance inst : node.meshes) {
                MeshGpu mesh = inst.mesh;
                if (!mesh.skyShader) {
                    continue;
                }
                if (mesh.skyPass == SkyClouds.PASS || mesh.skyPass == SkySun.PASS
                    || mesh.skyPass == SkyStars.PASS || mesh.skyPass == SkyMoon.PASS) {
                    bindUnit(GL20.GL_TEXTURE0, mesh.baseTex, mesh.baseWrapS, mesh.baseWrapT);
                }
                if (mesh.skyPass == SkyMoon.PASS) {
                    bindUnit(GL20.GL_TEXTURE1, mesh.baseTex2, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
                }
                mvp.set(skyCombined).mul(node.world);
                upload(uSkyMvp, mvp);
                upload(uSkyModel, node.world);
                boolean cw = inst.frontClockwise;
                if (reflection) {
                    cw = !cw;
                }
                Gdx.gl.glFrontFace(cw ? GL20.GL_CW : GL20.GL_CCW);
                Gdx.gl30.glBindVertexArray(mesh.vao);
                Gdx.gl.glDrawElements(GL20.GL_TRIANGLES, mesh.indexCount, GL20.GL_UNSIGNED_SHORT, 0);
                skyDraws++;
            }
        }
        for (SceneNode child : node.children) {
            drawSkyNode(child, reflection);
        }
    }

    /** Copies this frame's cell lights into the engine selector's structs. */
    private void fillEngineLights(List<CellLight> lights) {
        if (engineLights.length < lights.size()) {
            Light[] grown = new Light[Math.max(16, lights.size())];
            for (int i = 0; i < grown.length; i++) {
                grown[i] = new Light();
            }
            engineLights = grown;
        }
        int count = 0;
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        float maxReach = 0f;
        for (int i = 0; i < lights.size(); i++) {
            CellLight l = lights.get(i);
            if (!l.enabled) {
                continue;
            }
            engineLights[count].set(l.pos[0], l.pos[1], l.pos[2],
                l.diffuse[0], l.diffuse[1], l.diffuse[2],
                l.radius, l.constant, l.linear, l.quadratic);
            minX = Math.min(minX, l.pos[0]);
            minY = Math.min(minY, l.pos[1]);
            minZ = Math.min(minZ, l.pos[2]);
            maxX = Math.max(maxX, l.pos[0]);
            maxY = Math.max(maxY, l.pos[1]);
            maxZ = Math.max(maxZ, l.pos[2]);
            maxReach = Math.max(maxReach, l.radius * 2f);
            count++;
        }
        engineLightsCount = count;
        lightBoundsMin[0] = minX;
        lightBoundsMin[1] = minY;
        lightBoundsMin[2] = minZ;
        lightBoundsMax[0] = maxX;
        lightBoundsMax[1] = maxY;
        lightBoundsMax[2] = maxZ;
        lightMaxReach = maxReach;
        LightProbe.setCellLights(count);
    }

    /** Squared gap between two AABBs; 0 when they overlap or touch. */
    static float boxSeparationSq(float aMinX, float aMinY, float aMinZ,
                                 float aMaxX, float aMaxY, float aMaxZ,
                                 float bMinX, float bMinY, float bMinZ,
                                 float bMaxX, float bMaxY, float bMaxZ) {
        float dx = 0f;
        if (aMaxX < bMinX) {
            dx = bMinX - aMaxX;
        } else if (bMaxX < aMinX) {
            dx = aMinX - bMaxX;
        }
        float dy = 0f;
        if (aMaxY < bMinY) {
            dy = bMinY - aMaxY;
        } else if (bMaxY < aMinY) {
            dy = aMinY - bMaxY;
        }
        float dz = 0f;
        if (aMaxZ < bMinZ) {
            dz = bMinZ - aMaxZ;
        } else if (bMaxZ < aMinZ) {
            dz = aMinZ - bMaxZ;
        }
        return dx * dx + dy * dy + dz * dz;
    }

    /** Up to eight lights whose radius reaches this mesh. The shader fades out to twice that radius. */
    private void bindClosestLights(SceneNode node, MeshGpu mesh, List<CellLight> lights) {
        boolean haveBox = mesh.localMin[0] <= mesh.localMax[0];
        boolean changed;
        if (haveBox) {
            lightBox.inf();
            mesh.expandWorldAabb(node.world, lightBox);
            if (engineLightsCount > 0 && lightMaxReach > 0 && boxSeparationSq(
                    lightBox.min.x, lightBox.min.y, lightBox.min.z,
                    lightBox.max.x, lightBox.max.y, lightBox.max.z,
                    lightBoundsMin[0], lightBoundsMin[1], lightBoundsMin[2],
                    lightBoundsMax[0], lightBoundsMax[1], lightBoundsMax[2])
                > lightMaxReach * lightMaxReach) {
                // No light reaches this box: every reach is at most
                // lightMaxReach and every light sits inside the bounds
                // box, past that gap. The empty pick is exactly what the
                // full loop returns, without looping over all lights
                // (the long-view terrain case: hundreds of far tiles).
                changed = lightSelector.select(engineLights, 0, true,
                    0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
            } else {
                changed = lightSelector.select(engineLights, engineLightsCount, true,
                    lightBox.min.x, lightBox.min.y, lightBox.min.z,
                    lightBox.max.x, lightBox.max.y, lightBox.max.z, 0f, 0f, 0f);
            }
        } else {
            node.world.getTranslation(meshCenter);
            if (engineLightsCount > 0 && lightMaxReach > 0 && boxSeparationSq(
                    meshCenter.x, meshCenter.y, meshCenter.z,
                    meshCenter.x, meshCenter.y, meshCenter.z,
                    lightBoundsMin[0], lightBoundsMin[1], lightBoundsMin[2],
                    lightBoundsMax[0], lightBoundsMax[1], lightBoundsMax[2])
                > lightMaxReach * lightMaxReach) {
                changed = lightSelector.select(engineLights, 0,
                    meshCenter.x, meshCenter.y, meshCenter.z);
            } else {
                changed = lightSelector.select(engineLights, engineLightsCount,
                    meshCenter.x, meshCenter.y, meshCenter.z);
            }
        }
        if (!changed) {
            return;
        }
        finishLightBind(mesh);
    }

    /** Box variant for placed batches: the batch node world is identity, so the caller passes the union bounds. */
    private void bindLightsForBox(float minX, float minY, float minZ, float maxX, float maxY, float maxZ,
            MeshGpu mesh) {
        boolean changed;
        if (engineLightsCount > 0 && lightMaxReach > 0 && boxSeparationSq(
                minX, minY, minZ, maxX, maxY, maxZ,
                lightBoundsMin[0], lightBoundsMin[1], lightBoundsMin[2],
                lightBoundsMax[0], lightBoundsMax[1], lightBoundsMax[2])
            > lightMaxReach * lightMaxReach) {
            changed = lightSelector.select(engineLights, 0, true,
                0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
        } else {
            changed = lightSelector.select(engineLights, engineLightsCount, true,
                minX, minY, minZ, maxX, maxY, maxZ, 0f, 0f, 0f);
        }
        if (!changed) {
            return;
        }
        finishLightBind(mesh);
    }

    /** Shared tail of the point-light binds: fill the pick arrays and upload them. */
    private void finishLightBind(MeshGpu mesh) {
        int count = lightSelector.fillArrays(engineLights, pointPosArr, pointDiffArr, pointAttenArr);
        if (steps.anyArmed(DebugVars.dumpSteps) && mesh.terrainPass) {
            StringBuilder sb = new StringBuilder("lightPick tile=")
                .append((int) (mesh.landTileKey >> 32)).append(",").append((int) mesh.landTileKey)
                .append(" count=").append(count);
            for (int s = 0; s < lightSelector.maxLights(); s++) {
                int idx = lightSelector.pickedIndex(s);
                if (idx >= 0) {
                    var l = engineLights[idx];
                    sb.append(" [").append(Math.round(l.x)).append(",").append(Math.round(l.y))
                        .append(",").append(Math.round(l.z))
                        .append(" rgb=").append(l.red).append(",").append(l.green).append(",").append(l.blue)
                        .append(" r=").append(l.radius).append("]");
                }
            }
            Gdx.app.log("JVM-MW", sb.toString());
        }
        Gdx.gl.glUniform1i(uPointCount, count);
        if (count > 0) {
            pointPosBuf.clear();
            pointPosBuf.put(pointPosArr, 0, count * 3);
            pointPosBuf.flip();
            pointDiffBuf.clear();
            pointDiffBuf.put(pointDiffArr, 0, count * 3);
            pointDiffBuf.flip();
            pointAttenBuf.clear();
            pointAttenBuf.put(pointAttenArr, 0, count * 4);
            pointAttenBuf.flip();
            Gdx.gl.glUniform3fv(uPointPos, count, pointPosBuf);
            Gdx.gl.glUniform3fv(uPointDiffuse, count, pointDiffBuf);
            Gdx.gl.glUniform4fv(uPointAtten, count, pointAttenBuf);
        }
    }

    /**
     * NiFlipController diffuse swap for this draw (batch BJ W2):
     * repoints baseTex from the injected flipTime clock. Idempotent
     * within a frame, and a no-op (via FlipTextureRules -1) when the
     * mesh carries no flip data, leaving the bind-time texture
     * byte-identical. Called at every baseTex bind site except the
     * sky pass, whose meshes never flip.
     */
    private void tickFlipTexture(MeshGpu mesh) {
        int tex = FlipTextureRules.textureFor(mesh.flipTex, mesh.flip, flipTime, mesh.flipInterp);
        if (tex >= 0) {
            mesh.baseTex = tex;
        }
    }

    /** Bind when the unit changed. Set wrap when this texture is not already in that mode. */
    private void bindUnit(int unit, int tex, int wrapS, int wrapT) {
        int slot = unit - GL20.GL_TEXTURE0;
        boolean bound = slot >= 0 && slot < unitTex.length && unitTex[slot] == tex;
        boolean setWrap = glCache.setTextureWrap(tex, wrapS, wrapT);
        if (bound && !setWrap) {
            return;
        }
        Gdx.gl.glActiveTexture(unit);
        if (!bound) {
            Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, tex);
            if (slot >= 0 && slot < unitTex.length) {
                unitTex[slot] = tex;
            }
        }
        if (setWrap) {
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, wrapS);
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, wrapT);
        }
    }

    private void dirtyTextureUnits() {
        for (int i = 0; i < unitTex.length; i++) {
            unitTex[i] = -1;
        }
    }

    private void upload(int loc, Matrix4 m) {
        matBuf.clear();
        matBuf.put(m.val);
        matBuf.flip();
        Gdx.gl.glUniformMatrix4fv(loc, 1, false, matBuf);
    }

    /**
     * Uploads all 64 final bone matrices for one GPU-skinned draw.
     * bones is the per-instance 64*16 column-major array (already in
     * skinT*boneWorld*invBind form); no mat4-array upload pattern
     * existed before, so this wraps the array in the scratch buffer.
     */
    private void uploadSkinBones(int loc, float[] bones) {
        if (loc < 0) {
            return;
        }
        boneBuf.clear();
        boneBuf.put(bones);
        boneBuf.flip();
        Gdx.gl.glUniformMatrix4fv(loc, MeshGpu.MAX_SKIN_BONES, false, boneBuf);
    }

    /**
     * Binds retained-data definitions from the weather effect
     * NIFs (settings-default.cfg:1144-1150 @ f4bec41 models) on
     * first use; a missing or unparsable effect NIF keeps that
     * effect on its provisional constants.
     */
    private void bindWeatherEmitters() {
        if (weatherEmittersBound) {
            return;
        }
        weatherEmittersBound = true;
        bindWeatherEmitter(WeatherParticles.EFFECT_ASH, WeatherParticles.EFFECT_ASH);
        bindWeatherEmitter(WeatherParticles.EFFECT_BLIGHT, WeatherParticles.EFFECT_BLIGHT);
        bindWeatherEmitter(WeatherParticles.EFFECT_BLIZZARD, "meshes/snow.nif");
    }

    private void bindWeatherEmitter(String effect, String path) {
        try {
            io.github.jvmmw.nif.NifFile nf = GpuCache.nifFile(path);
            for (io.github.jvmmw.nif.NifRecord rec : nf.records) {
                if (rec instanceof io.github.jvmmw.nif.NiParticleNode pn) {
                    NifParticleRules.Definition def = NifParticleRules.bind(nf.records, pn);
                    if (def != null) {
                        weatherParticles.bindEmitter(effect, def);
                    }
                    break;
                }
            }
        } catch (Exception e) {
            // Provisional weather constants stay for this effect.
        }
    }

    public void dispose() {
        if (sky != null) {
            sky.dispose();
            sky = null;
        }
        if (sun != null) {
            sun.dispose();
            sun = null;
        }
        if (stars != null) {
            stars.dispose();
            stars = null;
        }
        if (masser != null) {
            masser.dispose();
            masser = null;
        }
        if (secunda != null) {
            secunda.dispose();
            secunda = null;
        }
        if (clouds != null) {
            clouds.dispose();
            clouds = null;
        }
        rain.dispose();
        weatherParticles.dispose();
        if (gpuTimer != null) {
            gpuTimer.dispose();
        }
        occlusion.dispose();
        sunVisibility.dispose();
        Gdx.gl.glDeleteProgram(solid.program);
        Gdx.gl.glDeleteProgram(cutout.program);
        Gdx.gl.glDeleteProgram(land.program);
        Gdx.gl.glDeleteProgram(solidSkin.program);
        Gdx.gl.glDeleteProgram(cutoutSkin.program);
        if (solidSh != null) {
            Gdx.gl.glDeleteProgram(solidSh.program);
        }
        if (cutoutSh != null) {
            Gdx.gl.glDeleteProgram(cutoutSh.program);
        }
        if (landSh != null) {
            Gdx.gl.glDeleteProgram(landSh.program);
        }
        if (solidSkinSh != null) {
            Gdx.gl.glDeleteProgram(solidSkinSh.program);
        }
        if (cutoutSkinSh != null) {
            Gdx.gl.glDeleteProgram(cutoutSkinSh.program);
        }
        if (depthSolidProg != 0) {
            Gdx.gl.glDeleteProgram(depthSolidProg);
        }
        if (depthCutoutProg != 0) {
            Gdx.gl.glDeleteProgram(depthCutoutProg);
        }
        if (depthSolidSkinProg != 0) {
            Gdx.gl.glDeleteProgram(depthSolidSkinProg);
        }
        if (depthCutoutSkinProg != 0) {
            Gdx.gl.glDeleteProgram(depthCutoutSkinProg);
        }
        shadowMap.dispose();
        Gdx.gl.glDeleteProgram(waterProgram);
        if (simpleWaterProgram != 0) {
            Gdx.gl.glDeleteProgram(simpleWaterProgram);
        }
        Gdx.gl.glDeleteProgram(skyProgram);
        Gdx.gl.glDeleteProgram(occProgram);
        if (waterNm != null) {
            waterNm.dispose();
        }
        if (reflectTarget != null) {
            reflectTarget.dispose();
        }
        if (refractTarget != null) {
            refractTarget.dispose();
        }
        if (sceneTarget != null) {
            sceneTarget.dispose();
        }
        if (dumpResolveTarget != null) {
            dumpResolveTarget.dispose();
            dumpResolveTarget = null;
        }
        if (nSolid != null) {
            Gdx.gl.glDeleteProgram(nSolid.program);
        }
        if (nCutout != null) {
            Gdx.gl.glDeleteProgram(nCutout.program);
        }
        if (nSolidSkin != null) {
            Gdx.gl.glDeleteProgram(nSolidSkin.program);
        }
        if (nCutoutSkin != null) {
            Gdx.gl.glDeleteProgram(nCutoutSkin.program);
        }
        if (ssaoProgram != 0) {
            Gdx.gl.glDeleteProgram(ssaoProgram);
        }
        if (ssaoBlurProgram != 0) {
            Gdx.gl.glDeleteProgram(ssaoBlurProgram);
        }
        if (compositeProgram != 0) {
            Gdx.gl.glDeleteProgram(compositeProgram);
        }
        if (fsVao != 0) {
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            ids.put(0, fsVao);
            Gdx.gl30.glDeleteVertexArrays(1, ids);
        }
        if (fsVbo != 0) {
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            ids.put(0, fsVbo);
            Gdx.gl.glDeleteBuffers(1, ids);
        }
        if (sunglareProgram != 0) {
            Gdx.gl.glDeleteProgram(sunglareProgram);
        }
        if (bloomBrightProgram != 0) {
            Gdx.gl.glDeleteProgram(bloomBrightProgram);
        }
        if (bloomBlurProgram != 0) {
            Gdx.gl.glDeleteProgram(bloomBlurProgram);
        }
        if (bloomAddProgram != 0) {
            Gdx.gl.glDeleteProgram(bloomAddProgram);
        }
        if (eyeLumProgram != 0) {
            Gdx.gl.glDeleteProgram(eyeLumProgram);
        }
        if (eyePresentProgram != 0) {
            Gdx.gl.glDeleteProgram(eyePresentProgram);
        }
        if (eyeVao != 0) {
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            ids.put(0, eyeVao);
            Gdx.gl30.glDeleteVertexArrays(1, ids);
        }
        if (eyeVbo != 0) {
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            ids.put(0, eyeVbo);
            Gdx.gl.glDeleteBuffers(1, ids);
        }
        if (bloomVao != 0) {
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            ids.put(0, bloomVao);
            Gdx.gl30.glDeleteVertexArrays(1, ids);
        }
        if (bloomVbo != 0) {
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            ids.put(0, bloomVbo);
            Gdx.gl.glDeleteBuffers(1, ids);
        }
        if (sunglareVao != 0) {
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            ids.put(0, sunglareVao);
            Gdx.gl30.glDeleteVertexArrays(1, ids);
        }
        if (sunglareVbo != 0) {
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            ids.put(0, sunglareVbo);
            Gdx.gl.glDeleteBuffers(1, ids);
        }
        if (prepassTarget != null) {
            prepassTarget.dispose();
        }
        if (aoTarget != null) {
            aoTarget.dispose();
        }
        if (blurTarget != null) {
            blurTarget.dispose();
        }
        if (resolveTarget != null) {
            resolveTarget.dispose();
        }
        if (bloomSourceTarget != null) {
            bloomSourceTarget.dispose();
        }
        if (bloomBrightTarget != null) {
            bloomBrightTarget.dispose();
        }
        if (bloomBlurATarget != null) {
            bloomBlurATarget.dispose();
        }
        if (bloomBlurBTarget != null) {
            bloomBlurBTarget.dispose();
        }
        if (eyeSourceTarget != null) {
            eyeSourceTarget.dispose();
        }
        if (eyeLumTarget != null) {
            eyeLumTarget.dispose();
        }
        if (previewFbo != null) {
            previewFbo.dispose();
            previewFbo = null;
            previewRegion = null;
        }
        // Interned DDS / static NIF templates live until the renderer dies.
        GpuCache.dispose();
    }

    /** Clear GL state so Scene2D HUD can draw after the 3D pass. */
    public static void resetForScene2d() {
        Gdx.gl.glDisable(GL_CLIP_DISTANCE0);
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        Gdx.gl.glFrontFace(GL20.GL_CCW);
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
        Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
        Gdx.gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, 0);
        if (Gdx.gl30 != null) {
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            Gdx.gl30.glBindVertexArray(0);
        }
        clipTo(GL_NEGATIVE_ONE_TO_ONE);
    }

    /**
     * Use clip control when the context has it. Otherwise the projection itself
     * maps near to window 1 and far to window 0 inside the default clip volume.
     */
    private void initClipControl() {
        IntBuffer buf = BufferUtils.newIntBuffer(1);
        Gdx.gl30.glGetIntegerv(GL30.GL_MAJOR_VERSION, buf);
        int major = buf.get(0);
        buf.clear();
        Gdx.gl30.glGetIntegerv(GL30.GL_MINOR_VERSION, buf);
        int minor = buf.get(0);
        boolean core = major > 4 || (major == 4 && minor >= 5);
        boolean arb = false;
        if (!core) {
            buf.clear();
            Gdx.gl30.glGetIntegerv(GL30.GL_NUM_EXTENSIONS, buf);
            int n = buf.get(0);
            for (int i = 0; i < n; i++) {
                if ("GL_ARB_clip_control".equals(Gdx.gl30.glGetStringi(GL20.GL_EXTENSIONS, i))) {
                    arb = true;
                    break;
                }
            }
        }
        if (!core && !arb) {
            return;
        }
        try {
            String cls = core ? "org.lwjgl.opengl.GL45" : "org.lwjgl.opengl.ARBClipControl";
            clipControlFn = Class.forName(cls).getMethod("glClipControl", int.class, int.class);
            clipControlFn.invoke(null, GL_LOWER_LEFT, GL_ZERO_TO_ONE);
            clipZeroToOne = true;
        } catch (ReflectiveOperationException e) {
            clipZeroToOne = false;
            clipControlFn = null;
            Gdx.app.log("ForwardRenderer", "clip control unavailable", e);
            for (int i = 0; i < 8 && Gdx.gl.glGetError() != GL20.GL_NO_ERROR; i++) {
                // Drop the error from a missing entry point so the first frame stays clean.
            }
        }
    }

    private static void setClearDepthZero() {
        try {
            Class.forName("org.lwjgl.opengl.GL11")
                .getMethod("glClearDepth", double.class)
                .invoke(null, 0.0d);
        } catch (ReflectiveOperationException e) {
            Gdx.app.log("ForwardRenderer", "glClearDepth", e);
        }
    }

    private static void clipTo(int depthMode) {
        if (!clipZeroToOne || clipControlFn == null) {
            return;
        }
        try {
            clipControlFn.invoke(null, GL_LOWER_LEFT, depthMode);
        } catch (ReflectiveOperationException e) {
            clipZeroToOne = false;
        }
    }

    private void clearColorAndDepth() {
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        depthClear.clear();
        depthClear.put(0f);
        depthClear.flip();
        Gdx.gl30.glClearBufferfv(GL_DEPTH, 0, depthClear);
    }

    /** Draw the main view into a float depth target. Fall back to the window if that FBO fails. */
    private void bindMainTarget() {
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        floatDepth = w >= 1 && h >= 1 && ensureScene(w, h);
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER,
                floatDepth && sceneTarget != null ? fboBackend.fbo(sceneTarget.handle()) : 0);
        Gdx.gl.glViewport(0, 0, Math.max(w, 1), Math.max(h, 1));
        clearColorAndDepth();
        dirtyTextureUnits();
        if (!depthLogged) {
            depthLogged = true;
            String clip = clipZeroToOne ? "clip control" : "clip fallback";
            String buf = floatDepth ? "float32" : "window";
            Gdx.app.log("ForwardRenderer", "depth " + buf + " reversed-Z (" + clip + ")");
        }
    }

    /** DebugVars.msaa snapped to the accepted steps: <=1 off, then 2/4/8. */
    private static int effectiveMsaa() {
        int msaa = DebugVars.msaa;
        if (msaa <= 1) {
            return 1;
        }
        if (msaa <= 3) {
            return 2;
        }
        if (msaa <= 7) {
            return 4;
        }
        return 8;
    }

    private boolean ensureScene(int w, int h) {
        if (sceneBroken) {
            return false;
        }
        int samples = effectiveMsaa();
        try {
            if (sceneTarget == null || samples != lastMsaa) {
                if (sceneTarget != null) {
                    sceneTarget.dispose();
                    sceneTarget = null;
                }
                RenderTargetDesc desc = RenderTargetDesc.rgba("scene", w, h);
                if (samples > 1) {
                    desc = desc.samples(samples);
                }
                sceneTarget = RenderTargetFactory.create(fboBackend, desc);
                lastMsaa = samples;
            } else {
                sceneTarget.resize(w, h);
            }
        } catch (RuntimeException e) {
            sceneBroken = true;
            Gdx.app.log("ForwardRenderer", "float depth FBO: " + e.getMessage());
            return false;
        }
        return true;
    }

    private void presentScene() {
        boolean primed = ssaoPrimed;
        ssaoPrimed = false;
        boolean bloom = bloomPrimed;
        bloomPrimed = false;
        boolean eye = eyePrimed;
        eyePrimed = false;
        if (!floatDepth || sceneTarget == null || sceneTarget.handle() < 0) {
            return;
        }
        float exposure = eye && !eyeAdaptBroken
            ? EyeAdaptationRules.sanitizeExposure(eyeExposure, DebugVars.eyeExposureMin, DebugVars.eyeExposureMax)
            : 1f;
        if (primed && !ssaoBroken && aoTarget != null && compositeProgram != 0 && fsVao != 0) {
            presentComposite(bloom, exposure);
            return;
        }
        // Eye adaptation on the blit path multiplies the resolved
        // scene color through its own present instead of the plain
        // blit; exposure exactly 1.0 (off, broken, or settled at
        // unity) keeps the blit bit-for-bit. The bloom add below
        // still draws over either result.
        if (exposure != 1f && eyePresentProgram != 0 && eyeVao != 0 && eyePresentTex >= 0) {
            drawEyePresent(exposure);
        } else {
            Gdx.gl30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fboBackend.fbo(sceneTarget.handle()));
            Gdx.gl30.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
            Gdx.gl30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
            // The COLOR blit resolves MSAA samples into the single-sample window.
            Gdx.gl30.glBlitFramebuffer(0, 0, sceneTarget.width(), sceneTarget.height(),
                    0, 0, sceneTarget.width(), sceneTarget.height(), GL20.GL_COLOR_BUFFER_BIT, GL20.GL_NEAREST);
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }
        if (bloom && !bloomBroken && bloomBlurBTarget != null && bloomAddProgram != 0 && bloomVao != 0) {
            drawBloomAdd();
        }
    }

    /**
     * Composite present: scene color times SSAO, one fullscreen triangle to
     * the window. Scene color comes from the MSAA resolve target when the
     * scene target is multisample, else straight from its color texture.
     * AO lives in every channel of the AO target; this reads the red one.
     * Bloom, when primed, is added on unit 2 (see COMPOSITE_FRAG).
     */
    private void presentComposite(boolean bloom, float exposure) {
        int w = Math.max(Gdx.graphics.getWidth(), 1);
        int h = Math.max(Gdx.graphics.getHeight(), 1);
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        Gdx.gl.glViewport(0, 0, w, h);
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        if (glCache.bindProgram(compositeProgram)) {
            Gdx.gl.glUseProgram(compositeProgram);
        }
        dirtyTextureUnits();
        int sceneTex = sceneTarget.desc().samples() > 1 && resolveTarget != null
            ? fboBackend.color(resolveTarget.handle())
            : fboBackend.color(sceneTarget.handle());
        bindUnit(GL20.GL_TEXTURE0, sceneTex, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
        bindUnit(GL20.GL_TEXTURE1, fboBackend.color(aoTarget.handle()),
            GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
        Gdx.gl.glUniform1i(uCompositeScene, 0);
        Gdx.gl.glUniform1i(uCompositeAo, 1);
        if (bloom && bloomBlurBTarget != null) {
            bindUnit(GL20.GL_TEXTURE2, fboBackend.color(bloomBlurBTarget.handle()),
                GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
        }
        Gdx.gl.glUniform1i(uCompositeBloom, 2);
        Gdx.gl.glUniform1f(uCompositeBloomStrength,
            bloom ? BloomRules.clampStrength(DebugVars.bloomStrength) : 0f);
        Gdx.gl.glUniform1f(uCompositeBloomClamp, BloomRules.clampClamp(DebugVars.bloomClamp));
        Gdx.gl.glUniform1f(uCompositeBloomGamma, BloomRules.GAMMA);
        Gdx.gl.glUniform1f(uCompositeExposure, exposure);
        Gdx.gl30.glBindVertexArray(fsVao);
        Gdx.gl.glDrawArrays(GL20.GL_TRIANGLES, 0, 3);
        Gdx.gl30.glBindVertexArray(0);
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    /**
     * Sunglare full-screen wash program + NDC triangle, compiled once,
     * lazily like the SSAO set. A failure latches the wash off for the
     * session; the scene present is untouched either way.
     */
    private boolean ensureSunglareProgram() {
        if (sunglareProgsReady) {
            return true;
        }
        if (sunglareBroken) {
            return false;
        }
        int prog = 0;
        int vao = 0;
        int vbo = 0;
        try {
            prog = compile(FS_VERT, SUNGLARE_FRAG);
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            Gdx.gl30.glGenVertexArrays(1, ids);
            vao = ids.get(0);
            Gdx.gl30.glBindVertexArray(vao);
            Gdx.gl.glGenBuffers(1, ids);
            vbo = ids.get(0);
            Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
            FloatBuffer verts = BufferUtils.newFloatBuffer(6);
            verts.put(new float[] {-1f, -1f, 3f, -1f, -1f, 3f});
            verts.flip();
            Gdx.gl.glBufferData(GL20.GL_ARRAY_BUFFER, 24, verts, GL20.GL_STATIC_DRAW);
            Gdx.gl.glEnableVertexAttribArray(0);
            Gdx.gl.glVertexAttribPointer(0, 2, GL20.GL_FLOAT, false, 0, 0);
            Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
            Gdx.gl30.glBindVertexArray(0);
            sunglareProgram = prog;
            sunglareVao = vao;
            sunglareVbo = vbo;
            uSunglareColor = Gdx.gl.glGetUniformLocation(sunglareProgram, "u_glare");
            sunglareProgsReady = true;
            return true;
        } catch (RuntimeException e) {
            sunglareBroken = true;
            Gdx.app.log("ForwardRenderer", "sunglare wash unavailable: " + e.getMessage());
            if (prog != 0) {
                Gdx.gl.glDeleteProgram(prog);
            }
            if (vao != 0) {
                IntBuffer ids = BufferUtils.newIntBuffer(1);
                ids.put(0, vao);
                Gdx.gl30.glDeleteVertexArrays(1, ids);
            }
            if (vbo != 0) {
                IntBuffer ids = BufferUtils.newIntBuffer(1);
                ids.put(0, vbo);
                Gdx.gl.glDeleteBuffers(1, ids);
            }
            Gdx.gl30.glBindVertexArray(0);
            return false;
        }
    }

    /**
     * Full-screen sun-glare wash, mirroring {@code Sun::createSunGlare}
     * (apps/openmw/mwrender/skyutil.cpp:833-869 @ f4bec41) and
     * {@code paintSunglare} (files/shaders/compatibility/sky.frag:69-73
     * @ f4bec41, pass {@code PASS_SUNGLARE} 6).
     *
     * <p>Draw point: called in {@code render()} immediately after
     * {@link #presentScene()}, still inside the frame try-block. Every
     * present path lands here — SSAO composite present, MSAA blit, plain
     * blit, and the no-scene-target early-out — so the wash always
     * blends over the finished frame (upstream draws it in the
     * RenderBin_SunGlare bin over the scene) and always under any UI the
     * app draws after {@code render()} returns.
     *
     * <p>Upstream shape: identity-projection camera (skyutil.cpp:835-838)
     * and an NDC quad spanning (-1,-1)..(1,1) (skyutil.cpp:846-847),
     * depth test off (skyutil.cpp:854), additive SRC_ALPHA/ONE
     * (skyutil.cpp:858-861), and no texture at all — the fragment colour
     * is the material emission with alpha equal to the fade
     * (sky.frag:71-72). The FS triangle covers the same screen area for a
     * uniform fragment colour, so it draws identically. Fade is
     * {@link #sunglareFadeNow}, the {@code SunGlareCallback} value
     * (skyutil.cpp:260-268 @ f4bec41) already computed in drawSky via
     * {@code SkyGlareRules.glareFade}; colour is
     * {@code SkyGlareRules.glareColor()}. Gated on
     * {@code DebugVars.sunglare} and fade &gt; 0 (upstream culls the quad
     * at fade exactly 0, skyutil.cpp:270-274). Fail-open: any GL failure
     * latches the wash off and the presented frame stands.
     */
    private void drawSunglareWash() {
        if (!DebugVars.sunglare || sunglareFadeNow <= 0f || sunglareBroken) {
            return;
        }
        if (!ensureSunglareProgram()) {
            return;
        }
        if (!sunglareColorReady) {
            float[] rgb = SkyGlareRules.glareColor();
            sunglareRgb[0] = rgb[0];
            sunglareRgb[1] = rgb[1];
            sunglareRgb[2] = rgb[2];
            sunglareColorReady = true;
        }
        int w = Math.max(Gdx.graphics.getWidth(), 1);
        int h = Math.max(Gdx.graphics.getHeight(), 1);
        try {
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            Gdx.gl.glViewport(0, 0, w, h);
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
            Gdx.gl.glDepthMask(false);
            Gdx.gl.glDisable(GL20.GL_CULL_FACE);
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
            if (glCache.bindProgram(sunglareProgram)) {
                Gdx.gl.glUseProgram(sunglareProgram);
            }
            Gdx.gl.glUniform4f(uSunglareColor, sunglareRgb[0], sunglareRgb[1], sunglareRgb[2],
                sunglareFadeNow);
            Gdx.gl30.glBindVertexArray(sunglareVao);
            Gdx.gl.glDrawArrays(GL20.GL_TRIANGLES, 0, 3);
            Gdx.gl30.glBindVertexArray(0);
            Gdx.gl.glDisable(GL20.GL_BLEND);
            Gdx.gl.glDepthMask(true);
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        } catch (RuntimeException e) {
            sunglareBroken = true;
            Gdx.app.log("ForwardRenderer", "sunglare wash: " + e.getMessage());
            Gdx.gl30.glBindVertexArray(0);
            Gdx.gl.glDisable(GL20.GL_BLEND);
            Gdx.gl.glDepthMask(true);
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        }
    }

    /**
     * Compile the bloom bright/blur/add programs and the fullscreen
     * triangle, once. Lazy like the sunglare set (own VAO, so bloom
     * works when SSAO is off and fsVao never exists): a failure latches
     * bloom off for the session and the plain present keeps running.
     */
    private boolean ensureBloomPrograms() {
        if (bloomProgsReady) {
            return true;
        }
        if (bloomBroken) {
            return false;
        }
        int brightP = 0;
        int blurP = 0;
        int addP = 0;
        int vao = 0;
        int vbo = 0;
        try {
            brightP = compile(FS_VERT, BLOOM_BRIGHT_FRAG);
            blurP = compile(FS_VERT, BLOOM_BLUR_FRAG);
            addP = compile(FS_VERT, BLOOM_ADD_FRAG);
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            Gdx.gl30.glGenVertexArrays(1, ids);
            vao = ids.get(0);
            Gdx.gl30.glBindVertexArray(vao);
            Gdx.gl.glGenBuffers(1, ids);
            vbo = ids.get(0);
            Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
            FloatBuffer verts = BufferUtils.newFloatBuffer(6);
            verts.put(new float[] {-1f, -1f, 3f, -1f, -1f, 3f});
            verts.flip();
            Gdx.gl.glBufferData(GL20.GL_ARRAY_BUFFER, 24, verts, GL20.GL_STATIC_DRAW);
            Gdx.gl.glEnableVertexAttribArray(0);
            Gdx.gl.glVertexAttribPointer(0, 2, GL20.GL_FLOAT, false, 0, 0);
            Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
            Gdx.gl30.glBindVertexArray(0);
            bloomBrightProgram = brightP;
            bloomBlurProgram = blurP;
            bloomAddProgram = addP;
            bloomVao = vao;
            bloomVbo = vbo;
            uBloomBrightScene = Gdx.gl.glGetUniformLocation(bloomBrightProgram, "u_scene");
            uBloomBrightThreshold = Gdx.gl.glGetUniformLocation(bloomBrightProgram, "u_threshold");
            uBloomBrightGamma = Gdx.gl.glGetUniformLocation(bloomBrightProgram, "u_gamma");
            uBloomBlurTex = Gdx.gl.glGetUniformLocation(bloomBlurProgram, "u_tex");
            uBloomBlurDir = Gdx.gl.glGetUniformLocation(bloomBlurProgram, "u_dir");
            uBloomBlurWeights = Gdx.gl.glGetUniformLocation(bloomBlurProgram, "u_weights[0]");
            uBloomAddTex = Gdx.gl.glGetUniformLocation(bloomAddProgram, "u_bloom");
            uBloomAddStrength = Gdx.gl.glGetUniformLocation(bloomAddProgram, "u_strength");
            uBloomAddClamp = Gdx.gl.glGetUniformLocation(bloomAddProgram, "u_clamp");
            uBloomAddGamma = Gdx.gl.glGetUniformLocation(bloomAddProgram, "u_gamma");
            bloomProgsReady = true;
            return true;
        } catch (RuntimeException e) {
            bloomBroken = true;
            Gdx.app.log("ForwardRenderer", "bloom programs unavailable: " + e.getMessage());
            if (brightP != 0) {
                Gdx.gl.glDeleteProgram(brightP);
            }
            if (blurP != 0) {
                Gdx.gl.glDeleteProgram(blurP);
            }
            if (addP != 0) {
                Gdx.gl.glDeleteProgram(addP);
            }
            if (vao != 0) {
                IntBuffer ids = BufferUtils.newIntBuffer(1);
                ids.put(0, vao);
                Gdx.gl30.glDeleteVertexArrays(1, ids);
            }
            if (vbo != 0) {
                IntBuffer ids = BufferUtils.newIntBuffer(1);
                ids.put(0, vbo);
                Gdx.gl.glDeleteBuffers(1, ids);
            }
            Gdx.gl30.glBindVertexArray(0);
            return false;
        }
    }

    /**
     * Half-res bright and blur ping-pong targets, plus the full-res
     * single-sample resolve the bright pass reads while the scene
     * target is multisample (created only then). Created/resized like
     * the SSAO targets; a failure latches bloom off.
     */
    private boolean ensureBloomSize(int w, int h) {
        if (bloomBroken) {
            return false;
        }
        try {
            int hw = BloomRules.halfSize(w);
            int hh = BloomRules.halfSize(h);
            if (bloomBrightTarget == null) {
                bloomBrightTarget = RenderTargetFactory.create(fboBackend,
                    RenderTargetDesc.rgba("bloom-bright", hw, hh));
            } else {
                bloomBrightTarget.resize(hw, hh);
            }
            if (bloomBlurATarget == null) {
                bloomBlurATarget = RenderTargetFactory.create(fboBackend,
                    RenderTargetDesc.rgba("bloom-blur-a", hw, hh));
            } else {
                bloomBlurATarget.resize(hw, hh);
            }
            if (bloomBlurBTarget == null) {
                bloomBlurBTarget = RenderTargetFactory.create(fboBackend,
                    RenderTargetDesc.rgba("bloom-blur-b", hw, hh));
            } else {
                bloomBlurBTarget.resize(hw, hh);
            }
            if (sceneTarget != null && sceneTarget.desc().samples() > 1) {
                if (bloomSourceTarget == null) {
                    bloomSourceTarget = RenderTargetFactory.create(fboBackend,
                        RenderTargetDesc.rgba("bloom-source", w, h));
                } else {
                    bloomSourceTarget.resize(w, h);
                }
            }
        } catch (RuntimeException e) {
            bloomBroken = true;
            Gdx.app.log("ForwardRenderer", "bloom targets: " + e.getMessage());
            return false;
        }
        return true;
    }

    /** Bind one bloom target with plain fullscreen-pass GL state. */
    private void bindBloomTarget(RenderTarget target) {
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboBackend.fbo(target.handle()));
        Gdx.gl.glViewport(0, 0, target.width(), target.height());
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL);
    }

    /**
     * Bloom gate and chain for this frame: resolved scene color into
     * the half-res bright pass, separable blur A then B (the sampled
     * result), leaving {@link #bloomPrimed} set for presentScene. Runs
     * right before presentScene, after runSsaoPass, so the scene target
     * still holds the finished frame. Any failure latches bloom off
     * and clears the primed flag; the plain present then runs this
     * same frame.
     */
    private void runBloomPass() {
        bloomPrimed = false;
        if (!DebugVars.bloom || bloomBroken || !floatDepth || sceneTarget == null) {
            return;
        }
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        if (w < 1 || h < 1) {
            return;
        }
        if (!ensureBloomPrograms() || !ensureBloomSize(w, h)) {
            return;
        }
        try {
            int srcTex;
            if (sceneTarget.desc().samples() > 1 && bloomSourceTarget != null) {
                Gdx.gl30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fboBackend.fbo(sceneTarget.handle()));
                Gdx.gl30.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
                Gdx.gl30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fboBackend.fbo(bloomSourceTarget.handle()));
                Gdx.gl30.glBlitFramebuffer(0, 0, sceneTarget.width(), sceneTarget.height(),
                    0, 0, bloomSourceTarget.width(), bloomSourceTarget.height(),
                    GL20.GL_COLOR_BUFFER_BIT, GL20.GL_NEAREST);
                srcTex = fboBackend.color(bloomSourceTarget.handle());
            } else {
                srcTex = fboBackend.color(sceneTarget.handle());
            }
            bloomDraws = 0;
            bindBloomTarget(bloomBrightTarget);
            if (glCache.bindProgram(bloomBrightProgram)) {
                Gdx.gl.glUseProgram(bloomBrightProgram);
            }
            dirtyTextureUnits();
            bindUnit(GL20.GL_TEXTURE0, srcTex, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
            Gdx.gl.glUniform1i(uBloomBrightScene, 0);
            Gdx.gl.glUniform1f(uBloomBrightThreshold,
                BloomRules.clampThreshold(DebugVars.bloomThreshold));
            Gdx.gl.glUniform1f(uBloomBrightGamma, BloomRules.GAMMA);
            Gdx.gl30.glBindVertexArray(bloomVao);
            Gdx.gl.glDrawArrays(GL20.GL_TRIANGLES, 0, 3);
            bloomDraws++;
            int hw = Math.max(1, bloomBrightTarget.width());
            int hh = Math.max(1, bloomBrightTarget.height());
            bloomWeightsBuf.clear();
            bloomWeightsBuf.put(BloomRules.blurWeights());
            bloomWeightsBuf.flip();
            if (glCache.bindProgram(bloomBlurProgram)) {
                Gdx.gl.glUseProgram(bloomBlurProgram);
            }
            Gdx.gl.glUniform1i(uBloomBlurTex, 0);
            Gdx.gl.glUniform1fv(uBloomBlurWeights, BloomRules.BLUR_TAPS, bloomWeightsBuf);
            bindBloomTarget(bloomBlurATarget);
            dirtyTextureUnits();
            bindUnit(GL20.GL_TEXTURE0, fboBackend.color(bloomBrightTarget.handle()),
                GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
            Gdx.gl.glUniform2f(uBloomBlurDir, 1f / hw, 0f);
            Gdx.gl.glDrawArrays(GL20.GL_TRIANGLES, 0, 3);
            bloomDraws++;
            bindBloomTarget(bloomBlurBTarget);
            dirtyTextureUnits();
            bindUnit(GL20.GL_TEXTURE0, fboBackend.color(bloomBlurATarget.handle()),
                GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
            Gdx.gl.glUniform2f(uBloomBlurDir, 0f, 1f / hh);
            Gdx.gl.glDrawArrays(GL20.GL_TRIANGLES, 0, 3);
            bloomDraws++;
            Gdx.gl30.glBindVertexArray(0);
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            bloomPrimed = true;
        } catch (RuntimeException e) {
            bloomBroken = true;
            bloomPrimed = false;
            Gdx.app.log("ForwardRenderer", "bloom pass: " + e.getMessage());
            Gdx.gl30.glBindVertexArray(0);
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }
    }

    /**
     * Additive bloom onto the blitted window frame (the present path
     * with no composite shader to carry it). Same encode/clamp/scale
     * math as the composite branch. Fail-open: any GL failure latches
     * bloom off; the blitted frame stands.
     */
    private void drawBloomAdd() {
        int w = Math.max(Gdx.graphics.getWidth(), 1);
        int h = Math.max(Gdx.graphics.getHeight(), 1);
        try {
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            Gdx.gl.glViewport(0, 0, w, h);
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
            Gdx.gl.glDepthMask(false);
            Gdx.gl.glDisable(GL20.GL_CULL_FACE);
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_ONE, GL20.GL_ONE);
            if (glCache.bindProgram(bloomAddProgram)) {
                Gdx.gl.glUseProgram(bloomAddProgram);
            }
            dirtyTextureUnits();
            bindUnit(GL20.GL_TEXTURE0, fboBackend.color(bloomBlurBTarget.handle()),
                GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
            Gdx.gl.glUniform1i(uBloomAddTex, 0);
            Gdx.gl.glUniform1f(uBloomAddStrength, BloomRules.clampStrength(DebugVars.bloomStrength));
            Gdx.gl.glUniform1f(uBloomAddClamp, BloomRules.clampClamp(DebugVars.bloomClamp));
            Gdx.gl.glUniform1f(uBloomAddGamma, BloomRules.GAMMA);
            Gdx.gl30.glBindVertexArray(bloomVao);
            Gdx.gl.glDrawArrays(GL20.GL_TRIANGLES, 0, 3);
            Gdx.gl30.glBindVertexArray(0);
            Gdx.gl.glDisable(GL20.GL_BLEND);
            Gdx.gl.glDepthMask(true);
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        } catch (RuntimeException e) {
            bloomBroken = true;
            Gdx.app.log("ForwardRenderer", "bloom add: " + e.getMessage());
            Gdx.gl30.glBindVertexArray(0);
            Gdx.gl.glDisable(GL20.GL_BLEND);
            Gdx.gl.glDepthMask(true);
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        }
    }

    /**
     * Compile the eye-adaptation luminance/present programs and the
     * fullscreen triangle, once. Lazy like the bloom set (own VAO,
     * so adaptation works when SSAO and bloom are both off): a
     * failure latches eyeAdaptBroken and exposure pins to 1.0.
     */
    private boolean ensureEyePrograms() {
        if (eyeProgsReady) {
            return true;
        }
        if (eyeAdaptBroken) {
            return false;
        }
        int lumP = 0;
        int presentP = 0;
        int vao = 0;
        int vbo = 0;
        try {
            lumP = compile(FS_VERT, EYE_LUM_FRAG);
            presentP = compile(FS_VERT, EYE_PRESENT_FRAG);
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            Gdx.gl30.glGenVertexArrays(1, ids);
            vao = ids.get(0);
            Gdx.gl30.glBindVertexArray(vao);
            Gdx.gl.glGenBuffers(1, ids);
            vbo = ids.get(0);
            Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
            FloatBuffer verts = BufferUtils.newFloatBuffer(6);
            verts.put(new float[] {-1f, -1f, 3f, -1f, -1f, 3f});
            verts.flip();
            Gdx.gl.glBufferData(GL20.GL_ARRAY_BUFFER, 24, verts, GL20.GL_STATIC_DRAW);
            Gdx.gl.glEnableVertexAttribArray(0);
            Gdx.gl.glVertexAttribPointer(0, 2, GL20.GL_FLOAT, false, 0, 0);
            Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
            Gdx.gl30.glBindVertexArray(0);
            eyeLumProgram = lumP;
            eyePresentProgram = presentP;
            eyeVao = vao;
            eyeVbo = vbo;
            uEyeLumScene = Gdx.gl.glGetUniformLocation(eyeLumProgram, "u_scene");
            uEyePresentScene = Gdx.gl.glGetUniformLocation(eyePresentProgram, "u_scene");
            uEyePresentExposure = Gdx.gl.glGetUniformLocation(eyePresentProgram, "u_exposure");
            eyeProgsReady = true;
            return true;
        } catch (RuntimeException e) {
            eyeAdaptBroken = true;
            eyeExposure = 1f;
            Gdx.app.log("ForwardRenderer", "eye adaptation programs unavailable: " + e.getMessage());
            if (lumP != 0) {
                Gdx.gl.glDeleteProgram(lumP);
            }
            if (presentP != 0) {
                Gdx.gl.glDeleteProgram(presentP);
            }
            if (vao != 0) {
                IntBuffer ids = BufferUtils.newIntBuffer(1);
                ids.put(0, vao);
                Gdx.gl30.glDeleteVertexArrays(1, ids);
            }
            if (vbo != 0) {
                IntBuffer ids = BufferUtils.newIntBuffer(1);
                ids.put(0, vbo);
                Gdx.gl.glDeleteBuffers(1, ids);
            }
            Gdx.gl30.glBindVertexArray(0);
            return false;
        }
    }

    /**
     * The 16x16 tile luminance target, plus the full-res
     * single-sample resolve the reduction reads while the scene
     * target is multisample (created only then, like bloom's).
     * A failure latches eyeAdaptBroken.
     */
    private boolean ensureEyeSize(int w, int h) {
        if (eyeAdaptBroken) {
            return false;
        }
        try {
            int tiles = EyeAdaptationRules.LUM_TILES;
            if (eyeLumTarget == null) {
                eyeLumTarget = RenderTargetFactory.create(fboBackend,
                    RenderTargetDesc.rgba("eye-lum", tiles, tiles));
            } else {
                eyeLumTarget.resize(tiles, tiles);
            }
            if (sceneTarget != null && sceneTarget.desc().samples() > 1) {
                if (eyeSourceTarget == null) {
                    eyeSourceTarget = RenderTargetFactory.create(fboBackend,
                        RenderTargetDesc.rgba("eye-source", w, h));
                } else {
                    eyeSourceTarget.resize(w, h);
                }
            }
        } catch (RuntimeException e) {
            eyeAdaptBroken = true;
            eyeExposure = 1f;
            Gdx.app.log("ForwardRenderer", "eye adaptation targets: " + e.getMessage());
            return false;
        }
        return true;
    }

    /**
     * Eye-adaptation gate and reduction for this frame: resolved
     * scene color (pre-AO, pre-bloom, same tap point as
     * runBloomPass) into the 16x16 tile luminance target, a 256px
     * readback, then the CPU exposure curve and dt smoothing from
     * EyeAdaptationRules, leaving {@link #eyePrimed} set and
     * {@link #eyeExposure} holding this frame's multiplier for
     * presentScene. Runs right before presentScene, after
     * runBloomPass, so the scene target still holds the finished
     * frame and the MSAA resolve this pass makes is the texture
     * the blit-path multiply present samples. The first sampled
     * frame warms straight to its target (upstream copies current
     * into previous on a blank calculator,
     * luminancecalculator.cpp:121-129 @ f4bec41) so boot does not
     * fade in from exposure 1. Any failure latches
     * eyeAdaptBroken, pins exposure to 1.0, and clears the primed
     * flag; the plain present then runs this same frame.
     */
    private void runEyeAdaptationPass(float dt) {
        eyePrimed = false;
        eyePresentTex = -1;
        if (!DebugVars.eyeAdaptation || eyeAdaptBroken) {
            eyeExposure = 1f;
            return;
        }
        if (!floatDepth || sceneTarget == null) {
            return;
        }
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        if (w < 1 || h < 1) {
            return;
        }
        if (!ensureEyePrograms() || !ensureEyeSize(w, h)) {
            eyeExposure = 1f;
            return;
        }
        try {
            int srcTex;
            if (sceneTarget.desc().samples() > 1 && eyeSourceTarget != null) {
                Gdx.gl30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fboBackend.fbo(sceneTarget.handle()));
                Gdx.gl30.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
                Gdx.gl30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fboBackend.fbo(eyeSourceTarget.handle()));
                Gdx.gl30.glBlitFramebuffer(0, 0, sceneTarget.width(), sceneTarget.height(),
                    0, 0, eyeSourceTarget.width(), eyeSourceTarget.height(),
                    GL20.GL_COLOR_BUFFER_BIT, GL20.GL_NEAREST);
                srcTex = fboBackend.color(eyeSourceTarget.handle());
            } else {
                srcTex = fboBackend.color(sceneTarget.handle());
            }
            eyePresentTex = srcTex;
            eyeDraws = 0;
            // bindBloomTarget sets the plain fullscreen-pass state this draw needs too.
            bindBloomTarget(eyeLumTarget);
            if (glCache.bindProgram(eyeLumProgram)) {
                Gdx.gl.glUseProgram(eyeLumProgram);
            }
            dirtyTextureUnits();
            bindUnit(GL20.GL_TEXTURE0, srcTex, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
            Gdx.gl.glUniform1i(uEyeLumScene, 0);
            Gdx.gl30.glBindVertexArray(eyeVao);
            Gdx.gl.glDrawArrays(GL20.GL_TRIANGLES, 0, 3);
            eyeDraws++;
            int tiles = EyeAdaptationRules.LUM_TILES;
            Gdx.gl30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fboBackend.fbo(eyeLumTarget.handle()));
            Gdx.gl30.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
            eyeLumBuf.clear();
            Gdx.gl.glReadPixels(0, 0, tiles, tiles, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, eyeLumBuf);
            float[] tileLums = new float[tiles * tiles];
            for (int i = 0; i < tiles * tiles; i++) {
                tileLums[i] = (eyeLumBuf.get(i * 4) & 0xff) / 255f;
            }
            float avg = EyeAdaptationRules.averageTiles(tileLums);
            float target = EyeAdaptationRules.targetExposure(avg, DebugVars.eyeAdaptationKey,
                DebugVars.eyeAdaptationStrength, DebugVars.eyeExposureMin, DebugVars.eyeExposureMax);
            float speed = EyeAdaptationRules.clampSpeed(DebugVars.eyeAdaptationSpeed);
            if (!eyeWarm) {
                eyeExposure = target;
                eyeWarm = true;
            } else {
                eyeExposure = EyeAdaptationRules.smoothExposure(eyeExposure, target, dt, speed, speed,
                    DebugVars.eyeExposureMin, DebugVars.eyeExposureMax);
            }
            eyePrimed = true;
            Gdx.gl30.glBindVertexArray(0);
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        } catch (RuntimeException e) {
            eyeAdaptBroken = true;
            eyePrimed = false;
            eyePresentTex = -1;
            eyeExposure = 1f;
            eyeWarm = false;
            Gdx.app.log("ForwardRenderer", "eye adaptation pass: " + e.getMessage());
            Gdx.gl30.glBindVertexArray(0);
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }
    }

    /**
     * Exposure multiply present for the blit path (no composite
     * shader to carry u_exposure): the resolved scene color this
     * frame multiplied by the smoothed exposure, drawn over the
     * window in place of the plain blit. Fail-open: any GL failure
     * latches eyeAdaptBroken, pins exposure to 1.0, and falls back
     * to the plain blit for this frame.
     */
    private void drawEyePresent(float exposure) {
        int w = Math.max(Gdx.graphics.getWidth(), 1);
        int h = Math.max(Gdx.graphics.getHeight(), 1);
        try {
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            Gdx.gl.glViewport(0, 0, w, h);
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
            Gdx.gl.glDepthMask(false);
            Gdx.gl.glDisable(GL20.GL_CULL_FACE);
            Gdx.gl.glDisable(GL20.GL_BLEND);
            if (glCache.bindProgram(eyePresentProgram)) {
                Gdx.gl.glUseProgram(eyePresentProgram);
            }
            dirtyTextureUnits();
            bindUnit(GL20.GL_TEXTURE0, eyePresentTex, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
            Gdx.gl.glUniform1i(uEyePresentScene, 0);
            Gdx.gl.glUniform1f(uEyePresentExposure, exposure);
            Gdx.gl30.glBindVertexArray(eyeVao);
            Gdx.gl.glDrawArrays(GL20.GL_TRIANGLES, 0, 3);
            eyeDraws++;
            Gdx.gl30.glBindVertexArray(0);
            Gdx.gl.glDepthMask(true);
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        } catch (RuntimeException e) {
            eyeAdaptBroken = true;
            eyeExposure = 1f;
            eyeWarm = false;
            Gdx.app.log("ForwardRenderer", "eye adaptation present: " + e.getMessage());
            Gdx.gl30.glBindVertexArray(0);
            Gdx.gl.glDepthMask(true);
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
            try {
                Gdx.gl30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fboBackend.fbo(sceneTarget.handle()));
                Gdx.gl30.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
                Gdx.gl30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
                Gdx.gl30.glBlitFramebuffer(0, 0, sceneTarget.width(), sceneTarget.height(),
                    0, 0, w, h, GL20.GL_COLOR_BUFFER_BIT, GL20.GL_NEAREST);
                Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            } catch (RuntimeException ignored) {
                // The window keeps whatever this frame managed to present.
            }
        }
    }

    /**
     * Actor water-ripple impulses for this frame's water draw: the player
     * (from the camera) and every seam actor whose feet are under the
     * plane feed one impulse each at their surface position, then the
     * 60 Hz wave tick runs ({@code WaterRipples.updateState}).
     *
     * <p>Cadence mirrors the surface-mode emitter path upstream:
     * continuous per-frame impulses while wading, z snapped to the water
     * height, 12-unit size, 20-unit height epsilon
     * (apps/openmw/mwrender/ripplesimulation.cpp:168-174,235-242
     * @ f4bec41; registration at renderingmanager.cpp:1072-1073,1103-1106).
     * DIFFERS: upstream gates on {@code isUnderwater && !isSubmerged}
     * world queries; here {@link WaterRipples#feetInWater} stands in, and
     * the player feeds from the camera TES position (eye height) rather
     * than the actor position, so shallow wading with the eye above the
     * plane feeds nothing until the seam supplies true feet positions.
     *
     * <p>Consumption: the capturing Sink parks each tick in
     * {@link #rippleTickCount} / {@code rippleTickOffsetX/Y} with the
     * transformed triples in {@code waterRipples.uniformPositions()};
     * {@code drawWater} then packs the latest tick to world TES via
     * {@code WaterRipples.packShaderImpulses} and uploads
     * {@code u_actorRipples} / {@code u_actorRippleCount}, where the
     * fragment shader draws u_time-phased expanding rings around each
     * impulse. DIFFERS from upstream, which seeds a persistent wave RTT
     * (RipplesSurface, mwrender/water.cpp:647 @ f4bec41): here only the
     * latest tick is visible (actors re-emit every frame while wading, so
     * rings stay lit) and at most {@code SHADER_IMPULSE_CAP} impulses
     * upload. Procedural rain ripples are unaffected. Fail-open and
     * allocation-light after the first frame: reusable scratch only.
     */
    private void feedWaterRipples(PerspectiveCamera cam) {
        if (waterRipples == null) {
            waterRipples = new WaterRipples();
            waterRipples.setSink((count, offsetX, offsetY, positions) -> {
                rippleTickCount = count;
                rippleTickOffsetX = offsetX;
                rippleTickOffsetY = offsetY;
            });
        }
        waterRipples.setWaterHeight(WaterMesh.HEIGHT);
        // Player: camera in TES axes (x, -z, y) like uWaterCamTes.
        float playerX = cam.position.x;
        float playerY = -cam.position.z;
        float playerZ = cam.position.y;
        if (WaterRipples.feetInWater(playerZ, WaterMesh.HEIGHT)) {
            waterRipples.emitRipple(playerX, playerY, playerZ);
        }
        ActorPositions actors = actorPositions;
        if (actors != null) {
            try {
                // Cap guards a broken seam asking for a huge walk; the
                // seam itself decides which actors count as nearby.
                int n = Math.min(actors.count(), 512);
                for (int i = 0; i < n; i++) {
                    actors.positionTes(i, rippleActorScratch);
                    float feetZ = rippleActorScratch[2];
                    if (WaterRipples.feetInWater(feetZ, WaterMesh.HEIGHT)) {
                        waterRipples.emitRipple(rippleActorScratch[0], rippleActorScratch[1], feetZ);
                    }
                }
            } catch (RuntimeException e) {
                // Broken seam: drop it (player still feeds) instead of
                // logging every frame.
                Gdx.app.log("ForwardRenderer", "actor ripple seam: " + e.getMessage());
                actorPositions = null;
            }
        }
        waterRipples.updateState(waterTime, playerX, playerY);
    }

    /**
     * SSAO gate for this frame: flag on, float-depth scene path live, and
     * programs plus targets ready, then the prepass draw. Any failure
     * latches SSAO off (see {@link #ensureSsaoPrograms} /
     * {@link #ensureSsaoSize}) and today's blit present runs unchanged.
     * Runs right after the main visible walk, so the pool still holds the
     * main-view list; the reflection walk already finished earlier.
     */
    private boolean prepareSsaoFrame(PerspectiveCamera cam) {
        // Underwater the 120u hemisphere fans read as spreading shadows under
        // floating actors and around posts (step-06-ssao-ao), so SSAO rests
        // below the surface like shadow receiving does.
        if (!DebugVars.ssao || fogUnder || ssaoBroken || !floatDepth || sceneTarget == null) {
            return false;
        }
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        if (w < 1 || h < 1) {
            return false;
        }
        if (!ensureSsaoPrograms() || !ensureSsaoSize(w, h)) {
            return false;
        }
        try {
            runSsaoPrepass(cam);
        } catch (RuntimeException e) {
            ssaoBroken = true;
            Gdx.app.log("ForwardRenderer", "ssao prepass: " + e.getMessage());
            rebindSceneTarget();
            return false;
        }
        return true;
    }

    /**
     * Compile the prepass variants, the SSAO and composite programs, and
     * the fullscreen triangle, once. Lazy like the shadow set: a failure
     * latches SSAO off for the session and the blit present keeps running.
     */
    private boolean ensureSsaoPrograms() {
        if (ssaoProgsReady) {
            return true;
        }
        if (ssaoBroken) {
            return false;
        }
        NormalProg solidN = null;
        NormalProg cutN = null;
        NormalProg solidSkinN = null;
        NormalProg cutSkinN = null;
        int ssaoP = 0;
        int blurP = 0;
        int compP = 0;
        int vao = 0;
        int vbo = 0;
        try {
            solidN = new NormalProg(false, false);
            cutN = new NormalProg(true, false);
            solidSkinN = new NormalProg(false, true);
            cutSkinN = new NormalProg(true, true);
            ssaoP = compile(FS_VERT, SSAO_FRAG);
            blurP = compile(FS_VERT, SSAO_BLUR_FRAG);
            compP = compile(FS_VERT, COMPOSITE_FRAG);
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            Gdx.gl30.glGenVertexArrays(1, ids);
            vao = ids.get(0);
            Gdx.gl30.glBindVertexArray(vao);
            Gdx.gl.glGenBuffers(1, ids);
            vbo = ids.get(0);
            Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
            FloatBuffer verts = BufferUtils.newFloatBuffer(6);
            verts.put(new float[] {-1f, -1f, 3f, -1f, -1f, 3f});
            verts.flip();
            Gdx.gl.glBufferData(GL20.GL_ARRAY_BUFFER, 24, verts, GL20.GL_STATIC_DRAW);
            Gdx.gl.glEnableVertexAttribArray(0);
            Gdx.gl.glVertexAttribPointer(0, 2, GL20.GL_FLOAT, false, 0, 0);
            Gdx.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
            Gdx.gl30.glBindVertexArray(0);
            nSolid = solidN;
            nCutout = cutN;
            nSolidSkin = solidSkinN;
            nCutoutSkin = cutSkinN;
            ssaoProgram = ssaoP;
            ssaoBlurProgram = blurP;
            compositeProgram = compP;
            fsVao = vao;
            fsVbo = vbo;
            uSsaoGNormal = Gdx.gl.glGetUniformLocation(ssaoProgram, "u_gNormal");
            uSsaoGDepth = Gdx.gl.glGetUniformLocation(ssaoProgram, "u_gDepth");
            uSsaoKernel = Gdx.gl.glGetUniformLocation(ssaoProgram, "u_kernel[0]");
            uSsaoNearFar = Gdx.gl.glGetUniformLocation(ssaoProgram, "u_nearFar");
            uSsaoTanAspect = Gdx.gl.glGetUniformLocation(ssaoProgram, "u_tanAspect");
            uSsaoRadius = Gdx.gl.glGetUniformLocation(ssaoProgram, "u_radius");
            uSsaoStrength = Gdx.gl.glGetUniformLocation(ssaoProgram, "u_strength");
            uSsaoBias = Gdx.gl.glGetUniformLocation(ssaoProgram, "u_bias");
            uSsaoFade = Gdx.gl.glGetUniformLocation(ssaoProgram, "u_fade");
            uSsaoBiasK = Gdx.gl.glGetUniformLocation(ssaoProgram, "u_biasK");
            uBlurAo = Gdx.gl.glGetUniformLocation(ssaoBlurProgram, "u_ao");
            uBlurDepth = Gdx.gl.glGetUniformLocation(ssaoBlurProgram, "u_depth");
            uBlurDir = Gdx.gl.glGetUniformLocation(ssaoBlurProgram, "u_dir");
            uBlurTexel = Gdx.gl.glGetUniformLocation(ssaoBlurProgram, "u_texel");
            uBlurNearFar = Gdx.gl.glGetUniformLocation(ssaoBlurProgram, "u_nearFar");
            uBlurRadius = Gdx.gl.glGetUniformLocation(ssaoBlurProgram, "u_radius");
            uCompositeScene = Gdx.gl.glGetUniformLocation(compositeProgram, "u_scene");
            uCompositeAo = Gdx.gl.glGetUniformLocation(compositeProgram, "u_ao");
            uCompositeBloom = Gdx.gl.glGetUniformLocation(compositeProgram, "u_bloom");
            uCompositeBloomStrength = Gdx.gl.glGetUniformLocation(compositeProgram, "u_bloomStrength");
            uCompositeBloomClamp = Gdx.gl.glGetUniformLocation(compositeProgram, "u_bloomClamp");
            uCompositeBloomGamma = Gdx.gl.glGetUniformLocation(compositeProgram, "u_bloomGamma");
            uCompositeExposure = Gdx.gl.glGetUniformLocation(compositeProgram, "u_exposure");
            ssaoProgsReady = true;
            return true;
        } catch (RuntimeException e) {
            ssaoBroken = true;
            Gdx.app.log("ForwardRenderer", "ssao programs unavailable", e);
            if (solidN != null) {
                Gdx.gl.glDeleteProgram(solidN.program);
            }
            if (cutN != null) {
                Gdx.gl.glDeleteProgram(cutN.program);
            }
            if (solidSkinN != null) {
                Gdx.gl.glDeleteProgram(solidSkinN.program);
            }
            if (cutSkinN != null) {
                Gdx.gl.glDeleteProgram(cutSkinN.program);
            }
            if (ssaoP != 0) {
                Gdx.gl.glDeleteProgram(ssaoP);
            }
            if (blurP != 0) {
                Gdx.gl.glDeleteProgram(blurP);
            }
            if (compP != 0) {
                Gdx.gl.glDeleteProgram(compP);
            }
            if (vao != 0) {
                IntBuffer ids = BufferUtils.newIntBuffer(1);
                ids.put(0, vao);
                Gdx.gl30.glDeleteVertexArrays(1, ids);
            }
            if (vbo != 0) {
                IntBuffer ids = BufferUtils.newIntBuffer(1);
                ids.put(0, vbo);
                Gdx.gl.glDeleteBuffers(1, ids);
            }
            return false;
        }
    }

    /**
     * Prepass (normal color + depth texture), AO, and — only while the
     * scene target is multisample — the single-sample resolve target,
     * each at window size. Created/resized like the scene target; a
     * failure latches SSAO off. Called after bindMainTarget, so
     * {@link #floatDepth} already picks the 32F depth texture format.
     */
    private boolean ensureSsaoSize(int w, int h) {
        if (ssaoBroken) {
            return false;
        }
        try {
            if (prepassTarget == null) {
                prepassTarget = RenderTargetFactory.create(fboBackend,
                    RenderTargetDesc.rgba("ssao-prepass", w, h).depthTexture(true));
            } else {
                prepassTarget.resize(w, h);
            }
            if (aoTarget == null) {
                aoTarget = RenderTargetFactory.create(fboBackend,
                    RenderTargetDesc.rgba("ssao-ao", w, h));
            } else {
                aoTarget.resize(w, h);
            }
            if (blurTarget == null) {
                blurTarget = RenderTargetFactory.create(fboBackend,
                    RenderTargetDesc.rgba("ssao-blur", w, h));
            } else {
                blurTarget.resize(w, h);
            }
            if (sceneTarget != null && sceneTarget.desc().samples() > 1) {
                if (resolveTarget == null) {
                    resolveTarget = RenderTargetFactory.create(fboBackend,
                        RenderTargetDesc.rgba("ssao-resolve", w, h));
                } else {
                    resolveTarget.resize(w, h);
                }
            }
        } catch (RuntimeException e) {
            ssaoBroken = true;
            Gdx.app.log("ForwardRenderer", "ssao targets: " + e.getMessage());
            return false;
        }
        return true;
    }

    /** Rebind the scene target and window viewport after a pass that borrowed the framebuffer. */
    private void rebindSceneTarget() {
        int w = Math.max(Gdx.graphics.getWidth(), 1);
        int h = Math.max(Gdx.graphics.getHeight(), 1);
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER,
            floatDepth && sceneTarget != null ? fboBackend.fbo(sceneTarget.handle()) : 0);
        Gdx.gl.glViewport(0, 0, w, h);
        dirtyTextureUnits();
    }

    /**
     * Opaque normal+depth prepass into {@link #prepassTarget}. Subjects are
     * the pooled visible list minus blended meshes: terrain base chunks and
     * the opaque bucket, cutouts alpha-tested, skinned actors through the
     * skin variants when GPU skinning is active. Sky, water, and alpha
     * meshes never reach the pool subset, matching the opaque-depth rule.
     * Cleared depth is 0 (reversed-Z far), so sky pixels read as far away
     * and the SSAO pass leaves them unoccluded. Restores the scene target
     * binding, viewport, and texture-unit cache before returning.
     */
    private void runSsaoPrepass(PerspectiveCamera cam) {
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboBackend.fbo(prepassTarget.handle()));
        Gdx.gl.glViewport(0, 0, prepassTarget.width(), prepassTarget.height());
        // Encoded (0,0,1) view normal; the depth clear to 0 does the rest.
        Gdx.gl.glClearColor(0.5f, 0.5f, 1f, 1f);
        clearColorAndDepth();
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthFunc(GL20.GL_GEQUAL);
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        Gdx.gl.glEnable(GL20.GL_CULL_FACE);
        Gdx.gl.glCullFace(GL20.GL_BACK);
        ssaoDraws = 0;
        for (int i = 0; i < pooled; i++) {
            Visible vis = pool.get(i);
            MeshGpu mesh = vis.inst.mesh;
            // True blends write no depth and stay out. Alpha-tested meshes
            // (blend plus test, common in NIF materials) are depth-opaque
            // in the main pass, so they belong here drawn solid; excluding
            // them would leave AO=1 holes sliced at material boundaries.
            if (mesh.alphaBlend && !mesh.alphaTest) {
                continue;
            }
            // Land isolation filters, mirroring submitMesh.
            if (DebugVars.landOnly && !mesh.terrainPass) {
                continue;
            }
            if (mesh.terrainPass) {
                if (DebugVars.landCoarseOnly && !mesh.landCoarse) {
                    continue;
                }
                if (DebugVars.landFullOnly && mesh.landCoarse) {
                    continue;
                }
                if (DebugVars.landNoAdditive && mesh.landAdditive) {
                    continue;
                }
                if (DebugVars.landTileGx != 99999 && DebugVars.landTileGy != 99999) {
                    long want = ((long) DebugVars.landTileGx << 32)
                        ^ (DebugVars.landTileGy & 0xffffffffL);
                    if (mesh.landTileKey != want) {
                        continue;
                    }
                }
            }
            boolean land = mesh.landBlend;
            // Discard only where the main pass discards (test-only);
            // blend-plus-test meshes enter the prepass solid, matching
            // their undiscarded main-pass draw.
            boolean cut = mesh.alphaTest && !mesh.alphaBlend && !land;
            boolean skin = !land && gpuSkinActive(vis.inst);
            NormalProg prog = land ? nSolid
                : cut ? (skin ? nCutoutSkin : nCutout)
                : (skin ? nSolidSkin : nSolid);
            if (glCache.bindProgram(prog.program)) {
                Gdx.gl.glUseProgram(prog.program);
            }
            mvp.set(drawCombined).mul(vis.node.world);
            upload(prog.uMvp, mvp);
            upload(prog.uModel, vis.node.world);
            upload(prog.uView, cam.view);
            if (prog.uClipPlane >= 0) {
                Gdx.gl.glUniform4f(prog.uClipPlane, 0f, 0f, 0f, 1f);
            }
            if (skin) {
                uploadSkinBones(prog.uBones, vis.inst.skinBones16);
            }
            if (cut) {
                Gdx.gl.glUniform1i(prog.uBase, 0);
                Gdx.gl.glUniform1f(prog.uUvScale, mesh.uvScale);
                Gdx.gl.glUniform1f(prog.uMatAlpha, mesh.matAlpha);
                Gdx.gl.glUniform1i(prog.uAlphaFunc, mesh.alphaFunc);
                Gdx.gl.glUniform1f(prog.uAlphaRef, mesh.alphaRef);
                Gdx.gl.glUniform1i(prog.uColorMode, mesh.colorMode);
                tickFlipTexture(mesh);
                bindUnit(GL20.GL_TEXTURE0, mesh.baseTex, mesh.baseWrapS, mesh.baseWrapT);
            }
            if (mesh.cull && !DebugVars.noCullFace) {
                Gdx.gl.glEnable(GL20.GL_CULL_FACE);
            } else {
                Gdx.gl.glDisable(GL20.GL_CULL_FACE);
            }
            Gdx.gl.glFrontFace(vis.inst.frontClockwise ? GL20.GL_CW : GL20.GL_CCW);
            if (mesh.terrainPass) {
                Gdx.gl.glEnable(GL20.GL_POLYGON_OFFSET_FILL);
                Gdx.gl.glPolygonOffset(-1f, -1f);
            } else {
                Gdx.gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL);
            }
            Gdx.gl30.glBindVertexArray(mesh.vao);
            Gdx.gl.glDrawElements(mesh.primitive, mesh.indexCount, GL20.GL_UNSIGNED_SHORT, 0);
            ssaoDraws++;
        }
        Gdx.gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL);
        Gdx.gl.glFrontFace(GL20.GL_CCW);
        rebindSceneTarget();
    }

    /**
     * Hemisphere SSAO into {@link #aoTarget} from the prepass normal and
     * depth, then the MSAA scene resolve when needed. View positions are
     * reconstructed analytically from near/far plus the camera half-FOV
     * (reversed-Z linearization, same form as the water shader). On any
     * failure SSAO latches off and {@link #ssaoPrimed} clears, so present
     * falls back to the blit this same frame.
     */
    private void runSsaoPass(PerspectiveCamera cam) {
        if (prepassTarget == null || aoTarget == null || ssaoProgram == 0 || fsVao == 0) {
            ssaoPrimed = false;
            return;
        }
        try {
            int w = aoTarget.width();
            int h = aoTarget.height();
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboBackend.fbo(aoTarget.handle()));
            Gdx.gl.glViewport(0, 0, w, h);
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
            Gdx.gl.glDepthMask(false);
            Gdx.gl.glDisable(GL20.GL_BLEND);
            Gdx.gl.glDisable(GL20.GL_CULL_FACE);
            if (glCache.bindProgram(ssaoProgram)) {
                Gdx.gl.glUseProgram(ssaoProgram);
            }
            dirtyTextureUnits();
            bindUnit(GL20.GL_TEXTURE0, fboBackend.color(prepassTarget.handle()),
                GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
            bindUnit(GL20.GL_TEXTURE1, fboBackend.depth(prepassTarget.handle()),
                GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
            Gdx.gl.glUniform1i(uSsaoGNormal, 0);
            Gdx.gl.glUniform1i(uSsaoGDepth, 1);
            ssaoKernelBuf.clear();
            ssaoKernelBuf.put(SsaoRules.kernel());
            ssaoKernelBuf.flip();
            Gdx.gl.glUniform3fv(uSsaoKernel, SsaoRules.KERNEL_TAPS, ssaoKernelBuf);
            Gdx.gl.glUniform2f(uSsaoNearFar, cam.near, cam.far);
            float tanHalf = (float) Math.tan(Math.toRadians(cam.fieldOfView) * 0.5);
            float aspect = h > 0 ? (float) w / h : 1f;
            Gdx.gl.glUniform2f(uSsaoTanAspect, tanHalf * aspect, tanHalf);
            Gdx.gl.glUniform1f(uSsaoRadius, SsaoRules.clampRadius(DebugVars.ssaoRadius, DebugVars.ssaoRadiusMax));
            Gdx.gl.glUniform1f(uSsaoStrength, SsaoRules.clampStrength(DebugVars.ssaoStrength, DebugVars.ssaoStrengthMax));
            Gdx.gl.glUniform1f(uSsaoBias, SsaoRules.BIAS);
            Gdx.gl.glUniform1f(uSsaoFade, SsaoRules.clampFade(DebugVars.ssaoFade));
            Gdx.gl.glUniform1f(uSsaoBiasK, DebugVars.ssaoBiasK);
            Gdx.gl30.glBindVertexArray(fsVao);
            Gdx.gl.glDrawArrays(GL20.GL_TRIANGLES, 0, 3);
            Gdx.gl30.glBindVertexArray(0);
            // Separable bilateral blur (H then V, depth-edged) so the 16-tap
            // kernel fans round off instead of reading as spiky shadows.
            if (blurTarget != null && ssaoBlurProgram != 0) {
                runSsaoBlur(aoTarget, blurTarget, 1f, 0f, cam);
                runSsaoBlur(blurTarget, aoTarget, 0f, 1f, cam);
            }
            if (sceneTarget != null && sceneTarget.desc().samples() > 1 && resolveTarget != null) {
                Gdx.gl30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fboBackend.fbo(sceneTarget.handle()));
                Gdx.gl30.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
                Gdx.gl30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fboBackend.fbo(resolveTarget.handle()));
                Gdx.gl30.glBlitFramebuffer(0, 0, sceneTarget.width(), sceneTarget.height(),
                    0, 0, resolveTarget.width(), resolveTarget.height(),
                    GL20.GL_COLOR_BUFFER_BIT, GL20.GL_NEAREST);
            }
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        } catch (RuntimeException e) {
            ssaoBroken = true;
            ssaoPrimed = false;
            Gdx.app.log("ForwardRenderer", "ssao pass: " + e.getMessage());
            Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }
    }

    /** One separable bilateral blur sweep of the AO target into {@code dst}. */
    private void runSsaoBlur(RenderTarget src, RenderTarget dst, float dirX, float dirY, PerspectiveCamera cam) {
        int w = dst.width();
        int h = dst.height();
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboBackend.fbo(dst.handle()));
        Gdx.gl.glViewport(0, 0, w, h);
        if (glCache.bindProgram(ssaoBlurProgram)) {
            Gdx.gl.glUseProgram(ssaoBlurProgram);
        }
        dirtyTextureUnits();
        bindUnit(GL20.GL_TEXTURE0, fboBackend.color(src.handle()),
            GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
        bindUnit(GL20.GL_TEXTURE1, fboBackend.depth(prepassTarget.handle()),
            GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
        Gdx.gl.glUniform1i(uBlurAo, 0);
        Gdx.gl.glUniform1i(uBlurDepth, 1);
        Gdx.gl.glUniform2f(uBlurDir, dirX, dirY);
        Gdx.gl.glUniform2f(uBlurTexel, w > 0 ? 1f / w : 0f, h > 0 ? 1f / h : 0f);
        Gdx.gl.glUniform2f(uBlurNearFar, cam.near, cam.far);
        Gdx.gl.glUniform1f(uBlurRadius, SsaoRules.clampRadius(DebugVars.ssaoRadius, DebugVars.ssaoRadiusMax));
        Gdx.gl30.glBindVertexArray(fsVao);
        Gdx.gl.glDrawArrays(GL20.GL_TRIANGLES, 0, 3);
        Gdx.gl30.glBindVertexArray(0);
    }

    /** Near is window depth 1, far is 0. The camera matrix itself is left alone for culling. */
    private void refreshDrawCombined(PerspectiveCamera cam) {
        drawProj.set(cam.projection);
        ReversedZProjection.applyReversedZ(drawProj.val, cam.near, cam.far, clipZeroToOne);
        drawCombined.set(drawProj).mul(cam.view);
    }

    private float sortKeyFor(MeshGpu mesh, CollectCtx ctx) {
        if (mesh.localMin[0] > mesh.localMax[0]) {
            return 0f;
        }
        return boxDistSq(sortEye.x, sortEye.y, sortEye.z, ctx.cullBox);
    }

    private static float boxDistSq(float x, float y, float z, BoundingBox box) {
        float d2 = 0f;
        if (x < box.min.x) {
            float d = box.min.x - x;
            d2 += d * d;
        } else if (x > box.max.x) {
            float d = x - box.max.x;
            d2 += d * d;
        }
        if (y < box.min.y) {
            float d = box.min.y - y;
            d2 += d * d;
        } else if (y > box.max.y) {
            float d = y - box.max.y;
            d2 += d * d;
        }
        if (z < box.min.z) {
            float d = box.min.z - z;
            d2 += d * d;
        } else if (z > box.max.z) {
            float d = z - box.max.z;
            d2 += d * d;
        }
        return d2;
    }

    /** Color texture for a frame target. The scene target keeps NEAREST; water maps sample LINEAR. */
    private int allocTargetColor(RenderTargetDesc desc, int w, int h) {
        int tex = Gdx.gl.glGenTexture();
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, tex);
        Gdx.gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL20.GL_RGBA, w, h, 0, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE,
            null);
        int filter = "scene".equals(desc.name()) ? GL20.GL_NEAREST : GL20.GL_LINEAR;
        // A fresh GL object starts at default params (mipmap min filter, no
        // mipmaps = incomplete = black). Always set, then record for the
        // per-bind guards. The cache alone cannot be trusted here: a recycled
        // id may still hold a deleted texture's entry.
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, filter);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, filter);
        glCache.setTextureFilter(tex, filter, filter);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
        glCache.setTextureWrap(tex, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
        return tex;
    }

    /** Depth renderbuffer for the reflection map (not sampled later). */
    private static int allocDepth(int w, int h) {
        IntBuffer ids = BufferUtils.newIntBuffer(1);
        Gdx.gl30.glGenRenderbuffers(1, ids);
        int rb = ids.get(0);
        Gdx.gl30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, rb);
        Gdx.gl30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL30.GL_DEPTH_COMPONENT32F, w, h);
        Gdx.gl30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, 0);
        return rb;
    }

    /** MSAA sample count clamped to what the context offers (1 = plain target). */
    private static int clampSamples(int samples) {
        if (samples <= 1) {
            return 1;
        }
        IntBuffer buf = BufferUtils.newIntBuffer(1);
        Gdx.gl30.glGetIntegerv(GL30.GL_MAX_SAMPLES, buf);
        int max = buf.get(0);
        return max >= 1 ? Math.min(samples, max) : samples;
    }

    /** Multisample color renderbuffer for an MSAA frame target (resolved by blit). */
    private static int allocMsaaColor(int w, int h, int samples) {
        IntBuffer ids = BufferUtils.newIntBuffer(1);
        Gdx.gl30.glGenRenderbuffers(1, ids);
        int rb = ids.get(0);
        Gdx.gl30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, rb);
        Gdx.gl30.glRenderbufferStorageMultisample(GL30.GL_RENDERBUFFER, samples, GL30.GL_RGBA8, w, h);
        Gdx.gl30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, 0);
        return rb;
    }

    /** Multisample depth renderbuffer; same 32F format as the plain depth buffer. */
    private static int allocMsaaDepth(int w, int h, int samples) {
        IntBuffer ids = BufferUtils.newIntBuffer(1);
        Gdx.gl30.glGenRenderbuffers(1, ids);
        int rb = ids.get(0);
        Gdx.gl30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, rb);
        Gdx.gl30.glRenderbufferStorageMultisample(GL30.GL_RENDERBUFFER, samples,
            GL30.GL_DEPTH_COMPONENT32F, w, h);
        Gdx.gl30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, 0);
        return rb;
    }

    private static void deleteRenderbuffer(int rb) {
        IntBuffer ids = BufferUtils.newIntBuffer(1);
        ids.put(0, rb);
        Gdx.gl30.glDeleteRenderbuffers(1, ids);
    }

    /** Depth texture for refraction so the water shader can read seafloor distance. */
    private int allocTargetDepthTex(int w, int h) {
        int tex = Gdx.gl.glGenTexture();
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, tex);
        int internal = floatDepth ? GL30.GL_DEPTH_COMPONENT32F : GL30.GL_DEPTH_COMPONENT24;
        int type = floatDepth ? GL20.GL_FLOAT : GL20.GL_UNSIGNED_INT;
        Gdx.gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, internal, w, h, 0, GL20.GL_DEPTH_COMPONENT, type, null);
        // Always set on the fresh object, then record (see allocTargetColor).
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_NEAREST);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);
        glCache.setTextureFilter(tex, GL20.GL_NEAREST, GL20.GL_NEAREST);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
        glCache.setTextureWrap(tex, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_COMPARE_MODE, GL20.GL_NONE);
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
        return tex;
    }

    /**
     * GL backend for the frame targets. A handle indexes a slot holding the
     * framebuffer, color texture, depth object, and depth-kind flag. Resize
     * recreates every id; callers read ids through the accessors each frame.
     * A multisample slot (samples > 1) holds color and depth renderbuffers
     * instead of textures; its ids must not be bound as textures. Resolve
     * it with a blit (presentScene, the refraction copy, the shot dumps).
     */
    private final class FboBackend implements RenderTargetBackend {
        private final ArrayList<int[]> slots = new ArrayList<>();
        private int[] freeSlots = new int[8];
        private int freeCount;

        @Override
        public int create(RenderTargetDesc desc, int w, int h) {
            int samples = clampSamples(desc.samples());
            boolean msaa = samples > 1;
            boolean depthTexture = !msaa && desc.depthTexture();
            int color = msaa ? allocMsaaColor(w, h, samples) : allocTargetColor(desc, w, h);
            // Multisample depth cannot back a sampled texture, so a
            // multisample target always stores depth in a renderbuffer.
            int depth = msaa ? allocMsaaDepth(w, h, samples)
                : depthTexture ? allocTargetDepthTex(w, h) : allocDepth(w, h);
            int fbo;
            try {
                fbo = allocFbo(color, depth, msaa, depthTexture);
            } catch (RuntimeException e) {
                if (msaa) {
                    deleteRenderbuffer(color);
                } else {
                    Gdx.gl.glDeleteTexture(color);
                    glCache.forgetTexture(color);
                }
                deleteDepth(depth, depthTexture);
                if (depthTexture) {
                    glCache.forgetTexture(depth);
                }
                throw e;
            }
            int[] slot = new int[] {fbo, color, depth, depthTexture ? 1 : 0, samples};
            int index;
            if (freeCount > 0) {
                index = freeSlots[--freeCount];
                slots.set(index, slot);
            } else {
                slots.add(slot);
                index = slots.size() - 1;
            }
            return index + 1;
        }

        @Override
        public void dispose(int handle) {
            int[] slot = slot(handle);
            if (slot == null) {
                return;
            }
            slots.set(handle - 1, null);
            if (freeCount == freeSlots.length) {
                freeSlots = Arrays.copyOf(freeSlots, freeSlots.length << 1);
            }
            freeSlots[freeCount++] = handle - 1;
            IntBuffer ids = BufferUtils.newIntBuffer(1);
            ids.put(0, slot[0]);
            Gdx.gl30.glDeleteFramebuffers(1, ids);
            if (slot[4] > 1) {
                // Multisample slots hold color and depth renderbuffers.
                deleteRenderbuffer(slot[1]);
                deleteRenderbuffer(slot[2]);
            } else {
                Gdx.gl.glDeleteTexture(slot[1]);
                glCache.forgetTexture(slot[1]);
                deleteDepth(slot[2], slot[3] == 1);
                if (slot[3] == 1) {
                    glCache.forgetTexture(slot[2]);
                }
            }
        }

        int fbo(int handle) {
            int[] slot = slot(handle);
            return slot == null ? 0 : slot[0];
        }

        int color(int handle) {
            int[] slot = slot(handle);
            return slot == null ? 0 : slot[1];
        }

        int depth(int handle) {
            int[] slot = slot(handle);
            return slot == null ? 0 : slot[2];
        }

        private int[] slot(int handle) {
            return handle >= 1 && handle <= slots.size() ? slots.get(handle - 1) : null;
        }

        private void deleteDepth(int depth, boolean isTexture) {
            if (isTexture) {
                Gdx.gl.glDeleteTexture(depth);
            } else {
                deleteRenderbuffer(depth);
            }
        }
    }

    private static int allocFbo(int color, int depth, boolean msaa, boolean depthIsTexture) {
        IntBuffer ids = BufferUtils.newIntBuffer(1);
        Gdx.gl30.glGenFramebuffers(1, ids);
        int fbo = ids.get(0);
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        if (msaa) {
            Gdx.gl30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL30.GL_RENDERBUFFER, color);
            Gdx.gl30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
                GL30.GL_RENDERBUFFER, depth);
        } else {
            Gdx.gl30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D, color, 0);
            if (depthIsTexture) {
                Gdx.gl30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL20.GL_TEXTURE_2D, depth, 0);
            } else {
                Gdx.gl30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_RENDERBUFFER,
                    depth);
            }
        }
        int status = Gdx.gl30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        Gdx.gl30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            ids.put(0, fbo);
            Gdx.gl30.glDeleteFramebuffers(1, ids);
            throw new IllegalStateException("water RTT FBO: " + status);
        }
        return fbo;
    }

    /**
     * World fragment source for one variant. The shadows-off text is
     * byte-identical to the pre-shadow program: injectDefines inserts the
     * define lines after #version and touches nothing else. The SHADOWS
     * variant splices its declarations in before main and rewrites the one
     * lighting line to scale the sun term by {@code shadowFactor(...)}.
     */
    static String worldFrag(boolean alphaTest, boolean landBlend, boolean shadows) {
        String[] defines;
        if (alphaTest) {
            defines = shadows ? new String[] {"ALPHA_TEST", "SHADOWS"} : new String[] {"ALPHA_TEST"};
        } else if (landBlend) {
            defines = shadows ? new String[] {"LAND_BLEND", "SHADOWS"} : new String[] {"LAND_BLEND"};
        } else {
            defines = shadows ? new String[] {"SHADOWS"} : new String[0];
        }
        String src = "#version 330\n" + FRAG;
        if (!shadows) {
            return ShaderVariants.injectDefines(src, defines);
        }
        int mainIdx = src.indexOf("void main() {");
        if (mainIdx < 0) {
            throw new IllegalStateException("world frag: no main");
        }
        src = src.substring(0, mainIdx) + SHADOW_GLSL + src.substring(mainIdx);
        String litOld = "vec3 lighting = amb * u_ambientLight + diff * ndl * u_sunDiffuse + emi;";
        String litNew = "vec3 lighting = amb * u_ambientLight + diff * ndl * u_sunDiffuse"
            + " * (shadowF = shadowFactor(n, v_worldPos)) + emi;";
        int litIdx = src.indexOf(litOld);
        if (litIdx < 0) {
            throw new IllegalStateException("world frag: no lighting line");
        }
        src = src.substring(0, litIdx) + litNew + src.substring(litIdx + litOld.length());
        return ShaderVariants.injectDefines(src, defines);
    }

    private static int compile(String vert, String frag) {
        int vs = Gdx.gl.glCreateShader(GL20.GL_VERTEX_SHADER);
        Gdx.gl.glShaderSource(vs, vert);
        Gdx.gl.glCompileShader(vs);
        checkShader(vs, "vertex");
        int fs = Gdx.gl.glCreateShader(GL20.GL_FRAGMENT_SHADER);
        Gdx.gl.glShaderSource(fs, frag);
        Gdx.gl.glCompileShader(fs);
        checkShader(fs, "fragment");
        int p = Gdx.gl.glCreateProgram();
        Gdx.gl.glAttachShader(p, vs);
        Gdx.gl.glAttachShader(p, fs);
        Gdx.gl.glLinkProgram(p);
        checkProgram(p);
        Gdx.gl.glDeleteShader(vs);
        Gdx.gl.glDeleteShader(fs);
        return p;
    }

    private static void checkShader(int sh, String kind) {
        IntBuffer status = BufferUtils.newIntBuffer(1);
        Gdx.gl.glGetShaderiv(sh, GL20.GL_COMPILE_STATUS, status);
        if (status.get(0) == GL20.GL_FALSE) {
            throw new IllegalStateException(kind + " shader: " + Gdx.gl.glGetShaderInfoLog(sh));
        }
    }

    private static void checkProgram(int p) {
        IntBuffer status = BufferUtils.newIntBuffer(1);
        Gdx.gl.glGetProgramiv(p, GL20.GL_LINK_STATUS, status);
        if (status.get(0) == GL20.GL_FALSE) {
            throw new IllegalStateException("program: " + Gdx.gl.glGetProgramInfoLog(p));
        }
    }

    private static final String VERT = """
        #version 330
        // World-mesh vertex. Clip plane is in world space (water cameras only).
        layout(location = 0) in vec3 a_pos;
        layout(location = 1) in vec3 a_normal;
        layout(location = 2) in vec2 a_uv;
        layout(location = 3) in vec4 a_color;
        uniform mat4 u_mvp;
        uniform mat4 u_model;
        uniform mat4 u_view;
        uniform vec4 u_clipPlane;
        out vec3 v_normal;
        out vec3 v_worldPos;
        out float v_viewZ;
        out float v_euclideanDepth;
        out vec2 v_uv;
        out vec4 v_color;
        void main() {
            v_uv = a_uv;
            v_color = a_color;
            vec4 world = u_model * vec4(a_pos, 1.0);
            v_worldPos = world.xyz;
            v_viewZ = (u_view * world).z;
            v_euclideanDepth = length((u_view * world).xyz);
            v_normal = mat3(u_model) * a_normal;
            gl_Position = u_mvp * vec4(a_pos, 1.0);
            // Zero clip plane (main view) always passes. Water cameras pass ax+by+cz+d.
            gl_ClipDistance[0] = length(u_clipPlane.xyz) < 1e-6 ? 1.0 : dot(vec4(world.xyz, 1.0), u_clipPlane);
        }
        """;

    /**
     * Skinning variant of VERT: same outputs and model stage, with the
     * bind pose blended by u_bones[64] first. Bone indices (location 5)
     * and renormalized weights (location 6) are vec4 floats from the
     * separate MeshGpu bone VBOs. The normal blend uses mat3 of each
     * bone with no renormalization, matching CPU Skinning.apply (the
     * fragment shader normalizes v_normal).
     */
    private static final String VERT_SKIN = """
        #version 330
        // World-mesh vertex, GPU skinned. Clip plane is in world space (water cameras only).
        layout(location = 0) in vec3 a_pos;
        layout(location = 1) in vec3 a_normal;
        layout(location = 2) in vec2 a_uv;
        layout(location = 3) in vec4 a_color;
        layout(location = 5) in vec4 a_boneIndex;
        layout(location = 6) in vec4 a_boneWeight;
        uniform mat4 u_mvp;
        uniform mat4 u_model;
        uniform mat4 u_view;
        uniform mat4 u_bones[64];
        uniform vec4 u_clipPlane;
        out vec3 v_normal;
        out vec3 v_worldPos;
        out float v_viewZ;
        out float v_euclideanDepth;
        out vec2 v_uv;
        out vec4 v_color;
        void main() {
            v_uv = a_uv;
            v_color = a_color;
            vec4 pos4 = vec4(a_pos, 1.0);
            vec3 skinPos = vec3(0.0);
            vec3 skinNormal = vec3(0.0);
            for (int i = 0; i < 4; i++) {
                int bi = int(a_boneIndex[i] + 0.5);
                float w = a_boneWeight[i];
                skinPos += w * (u_bones[bi] * pos4).xyz;
                skinNormal += w * (mat3(u_bones[bi]) * a_normal);
            }
            vec4 skinned = vec4(skinPos, 1.0);
            vec4 world = u_model * skinned;
            v_worldPos = world.xyz;
            v_viewZ = (u_view * world).z;
            v_euclideanDepth = length((u_view * world).xyz);
            v_normal = mat3(u_model) * skinNormal;
            gl_Position = u_mvp * skinned;
            // Zero clip plane (main view) always passes. Water cameras pass ax+by+cz+d.
            gl_ClipDistance[0] = length(u_clipPlane.xyz) < 1e-6 ? 1.0 : dot(vec4(world.xyz, 1.0), u_clipPlane);
        }
        """;

    // Package-private so WorldFragTest can pin the shadows-off text.
    static final String FRAG = """
        // Land, statics, actors. NiTexture slots: base, dark, detail, glow.
        // ALPHA_TEST is set only on the cutout program. Solid meshes have no discard,
        // so the GPU can run the early depth test.
        in vec3 v_normal;
        in vec3 v_worldPos;
        in float v_viewZ;
        in float v_euclideanDepth;
        in vec2 v_uv;
        in vec4 v_color;
        uniform sampler2D u_base;
        uniform sampler2D u_dark;
        uniform sampler2D u_detail;
        uniform sampler2D u_glow;
        uniform int u_useDark;
        uniform int u_useDetail;
        uniform int u_useGlow;
        uniform vec3 u_lightDir;
        uniform float u_whiteOut;
        uniform float u_whiteShadow;
        uniform vec3 u_ambientLight;
        uniform vec3 u_sunDiffuse;
        uniform int u_pointCount;
        uniform vec3 u_pointPos[16];
        uniform vec3 u_pointDiffuse[16];
        uniform vec4 u_pointAtten[16];
        uniform int u_fogEnabled;
        uniform float u_fogStart;
        uniform float u_fogScale;
        uniform vec3 u_fogColor;
        uniform float u_fogAdditive;
        uniform vec3 u_ambient;
        uniform vec3 u_diffuse;
        uniform vec3 u_emissive;
        uniform float u_matAlpha;
        uniform int u_colorMode;
        uniform int u_alphaTest;
        uniform int u_alphaFunc;
        uniform float u_alphaRef;
        uniform sampler2D u_blendMap;
        uniform int u_useBlendMap;
        uniform sampler2D u_landLayers[8];
        uniform sampler2D u_landWeights0;
        uniform sampler2D u_landWeights1;
        uniform int u_landCount;
        uniform float u_landWeightDebug;
        uniform float u_landTileDebug;
        uniform vec3 u_landTileColor;
        uniform float u_landLayerDebug;
        uniform vec3 u_landLayerColors[8];
        uniform float u_uvScale;
        uniform int u_adjustCoverage;
        uniform float u_grassFadeStart;
        uniform float u_grassFadeEnd;
        out vec4 frag;
        float quickstep(float x) {
            x = clamp(x, 0.0, 1.0);
            x = 1.0 - x * x;
            x = 1.0 - x * x;
            return x;
        }
        bool alphaPass(float a, float r, int f) {
            if (f == 0) return true;
            if (f == 1) return a < r;
            if (f == 2) return abs(a - r) < 1e-5;
            if (f == 3) return a <= r;
            if (f == 4) return a > r;
            if (f == 5) return abs(a - r) >= 1e-5;
            if (f == 6) return a >= r;
            if (f == 7) return false;
            return a <= r;
        }
        float mipmapLevel(vec2 scaleduv) {
            vec2 dUVdx = dFdx(scaleduv);
            vec2 dUVdy = dFdy(scaleduv);
            float maxDUVSquared = max(dot(dUVdx, dUVdx), dot(dUVdy, dUVdy));
            return max(0.0, 0.5 * log2(maxDUVSquared));
        }
        void main() {
            vec2 baseUV = v_uv * u_uvScale;
            vec4 tex;
            #ifdef LAND_BLEND
            vec2 buv = v_uv * (16.0 / 17.0) + vec2(0.5 / 17.0);
            vec4 w0 = texture(u_landWeights0, buv);
            vec4 w1 = texture(u_landWeights1, buv);
            float w[8];
            w[0] = w0.r; w[1] = w0.g; w[2] = w0.b; w[3] = w0.a;
            w[4] = w1.r; w[5] = w1.g; w[6] = w1.b; w[7] = w1.a;
            vec3 acc = vec3(0.0);
            float accA = 0.0;
            if (u_landLayerDebug != 0.0) {
                for (int i = 0; i < 8; i++) {
                    if (i >= u_landCount) { break; }
                    acc += w[i] * u_landLayerColors[i];
                    accA += w[i];
                }
            } else {
                for (int i = 0; i < 8; i++) {
                    if (i >= u_landCount) { break; }
                    vec4 lt = texture(u_landLayers[i], baseUV);
                    acc += w[i] * lt.rgb * lt.a;
                    accA += w[i] * lt.a;
                }
            }
            tex = vec4(acc, accA);
            if (u_landWeightDebug != 0.0) {
                tex = vec4(vec3(accA), 1.0);
            }
            if (u_landTileDebug != 0.0) {
                tex = vec4(u_landTileColor, 1.0);
            }
            #else
            tex = texture(u_base, baseUV);
            #endif
            vec3 amb = u_ambient;
            vec3 diff = u_diffuse;
            vec3 emi = u_emissive;
            float matA = u_matAlpha;
            if (u_colorMode == 1) {
                emi = v_color.rgb;
            } else if (u_colorMode == 2) {
                amb = v_color.rgb;
                diff = v_color.rgb;
                matA = v_color.a;
            }
            tex.a *= matA;
            // 17 VTEX samples across the cell. Half-texel so linear mix sits on square edges.
            if (u_useBlendMap != 0) {
                vec2 buv = v_uv * (16.0 / 17.0) + vec2(0.5 / 17.0);
                tex.a *= texture(u_blendMap, buv).r;
            }
            if (u_useDark != 0) {
                tex *= texture(u_dark, baseUV);
            }
            if (u_adjustCoverage != 0) {
                vec2 ts = vec2(textureSize(u_base, 0));
                tex.a *= 1.0 + mipmapLevel(baseUV * ts) * 0.25;
            }
            #ifdef ALPHA_TEST
            if (!alphaPass(tex.a, u_alphaRef, u_alphaFunc)) discard;
            #endif
            if (u_grassFadeEnd > 0.0 && v_euclideanDepth > u_grassFadeStart) {
                tex.a *= 1.0 - smoothstep(u_grassFadeStart, u_grassFadeEnd, v_euclideanDepth);
            }
            if (u_useDetail != 0) {
                tex.rgb *= texture(u_detail, baseUV).rgb * 2.0;
            }
            vec3 n = normalize(v_normal);
            vec3 sunDir = normalize(u_lightDir);
            float ndl = max(dot(n, sunDir), 0.0);
            float shadowF = 1.0;
            vec3 lighting = amb * u_ambientLight + diff * ndl * u_sunDiffuse + emi;
            for (int i = 0; i < u_pointCount; ++i) {
                vec3 lightPos = u_pointPos[i] - v_worldPos;
                float dist = length(lightPos);
                float radius = u_pointAtten[i].w;
                if (dist > radius * 2.0) {
                    continue;
                }
                vec3 lightDir = lightPos / max(dist, 1e-5);
                float illumination = 1.0 / (u_pointAtten[i].x + u_pointAtten[i].y * dist
                    + u_pointAtten[i].z * dist * dist);
                illumination *= 1.0 - quickstep(dist / radius - 1.0);
                lighting += diff * max(dot(n, lightDir), 0.0) * u_pointDiffuse[i] * illumination;
            }
            lighting = max(lighting, vec3(0.0));
            tex.rgb *= lighting;
            if (u_useGlow != 0) {
                tex.rgb += texture(u_glow, baseUV).rgb;
            }
            if (u_fogEnabled != 0) {
                float fogValue = clamp((abs(v_viewZ) - u_fogStart) * u_fogScale, 0.0, 1.0);
                if (u_fogAdditive != 0.0) {
                    // Additive terrain layer over an already-fogged base:
                    // fade out with fog instead of adding fog colour again.
                    tex.rgb *= (1.0 - fogValue);
                } else {
                    tex.rgb = mix(tex.rgb, u_fogColor, fogValue);
                }
            }
            if (u_whiteOut != 0.0) {
                // White test mode: flat white, or shadow-only shading
                // (white lit, grey where the shadow factor blocks the
                // sun) when u_whiteShadow is set.
                tex.rgb = u_whiteShadow != 0.0 ? vec3(shadowF) : vec3(1.0);
            }
            frag = tex;
        }
        """;

    /**
     * Receiver declarations spliced into the SHADOWS variant only. The
     * snippet lives in engine-3d ({@link ShadowGlsl}) and stays
     * byte-identical to the text that used to be spliced by hand here.
     */
    private static final String SHADOW_GLSL = ShadowGlsl.text();

    /** Depth-only fragment for solid casters. The world vertex shader does the work. */
    private static final String DEPTH_FRAG = """
        #version 330
        void main() {
        }
        """;

    /** Depth fragment for alpha-tested casters: cutout shapes, not boxes. */
    private static final String DEPTH_FRAG_CUTOUT = """
        #version 330
        in vec2 v_uv;
        in vec4 v_color;
        uniform sampler2D u_base;
        uniform float u_uvScale;
        uniform float u_matAlpha;
        uniform int u_alphaFunc;
        uniform float u_alphaRef;
        uniform int u_colorMode;
        bool depthAlphaPass(float a, float r, int f) {
            if (f == 0) return true;
            if (f == 1) return a < r;
            if (f == 2) return abs(a - r) < 1e-5;
            if (f == 3) return a <= r;
            if (f == 4) return a > r;
            if (f == 5) return abs(a - r) >= 1e-5;
            if (f == 6) return a >= r;
            if (f == 7) return false;
            return a <= r;
        }
        void main() {
            float a = texture(u_base, v_uv * u_uvScale).a * u_matAlpha;
            if (u_colorMode == 2) {
                a *= v_color.a;
            }
            if (!depthAlphaPass(a, u_alphaRef, u_alphaFunc)) discard;
        }
        """;

    /** SSAO prepass fragment, solid meshes: view-space normal, encoded 0..1. Depth lands in the depth texture. */
    private static final String NORMAL_FRAG = """
        #version 330
        in vec3 v_normal;
        uniform mat4 u_view;
        out vec4 frag;
        void main() {
            vec3 worldNormal = normalize(v_normal);
            vec3 viewNormal = normalize((u_view * vec4(worldNormal, 0.0)).xyz);
            frag = vec4(viewNormal * 0.5 + 0.5, 1.0);
        }
        """;

    /** SSAO prepass fragment, alpha-tested meshes: same output, cutout shapes only. */
    private static final String NORMAL_FRAG_CUTOUT = """
        #version 330
        in vec3 v_normal;
        in vec2 v_uv;
        in vec4 v_color;
        uniform mat4 u_view;
        uniform sampler2D u_base;
        uniform float u_uvScale;
        uniform float u_matAlpha;
        uniform int u_alphaFunc;
        uniform float u_alphaRef;
        uniform int u_colorMode;
        out vec4 frag;
        bool normalAlphaPass(float a, float r, int f) {
            if (f == 0) return true;
            if (f == 1) return a < r;
            if (f == 2) return abs(a - r) < 1e-5;
            if (f == 3) return a <= r;
            if (f == 4) return a > r;
            if (f == 5) return abs(a - r) >= 1e-5;
            if (f == 6) return a >= r;
            if (f == 7) return false;
            return a <= r;
        }
        void main() {
            float a = texture(u_base, v_uv * u_uvScale).a * u_matAlpha;
            if (u_colorMode == 2) {
                a *= v_color.a;
            }
            if (!normalAlphaPass(a, u_alphaRef, u_alphaFunc)) discard;
            vec3 worldNormal = normalize(v_normal);
            vec3 viewNormal = normalize((u_view * vec4(worldNormal, 0.0)).xyz);
            frag = vec4(viewNormal * 0.5 + 0.5, 1.0);
        }
        """;

    /** Fullscreen triangle vertex: clip position in, screen UV out. Shared by SSAO and composite. */
    private static final String FS_VERT = """
        #version 330
        layout(location = 0) in vec2 a_pos;
        out vec2 v_uv;
        void main() {
            v_uv = a_pos * 0.5 + 0.5;
            gl_Position = vec4(a_pos, 0.0, 1.0);
        }
        """;

    /**
     * Hemisphere SSAO. View positions are rebuilt analytically: the
     * reversed-Z depth linearizes with near/far (same form as the water
     * depthToView), and x/y scale by tan(half FOV) times aspect. Far
     * pixels (depth 0 in reversed-Z: sky and background) stay at AO 1.
     * Output is greyscale AO in every channel; the composite reads red.
     */
    private static final String SSAO_FRAG = """
        #version 330
        in vec2 v_uv;
        uniform sampler2D u_gNormal;
        uniform sampler2D u_gDepth;
        uniform vec3 u_kernel[16];
        uniform vec2 u_nearFar;
        uniform vec2 u_tanAspect;
        uniform float u_radius;
        uniform float u_strength;
        uniform float u_bias;
        uniform float u_fade;
        uniform float u_biasK;
        out vec4 frag;
        float linearDepth(float d) {
            float n = max(u_nearFar.x, 1e-4);
            float f = max(u_nearFar.y, n + 1e-4);
            return (n * f) / max(d * (f - n) + n, 1e-6);
        }
        void main() {
            float centerDepth = texture(u_gDepth, v_uv).x;
            float ao = 1.0;
            // Background gate in world units, not raw depth: with the
            // 32768 far plane, raw depth 0.001 sits at ~970 units, so a
            // depth-space threshold skipped every pixel beyond a
            // view-perpendicular plane there (the bridge slice).
            // Cleared background linearizes to exactly the far plane.
            float centerDist = linearDepth(centerDepth);
            if (centerDist < u_nearFar.y) {
                vec2 ndc = v_uv * 2.0 - 1.0;
                vec3 centerPos = vec3(ndc.x * u_tanAspect.x * centerDist,
                    ndc.y * u_tanAspect.y * centerDist, -centerDist);
                vec3 normal = normalize(texture(u_gNormal, v_uv).rgb * 2.0 - 1.0);
                vec3 tangent = normalize(abs(normal.z) > 0.99
                    ? vec3(1.0, 0.0, 0.0) : cross(vec3(0.0, 0.0, 1.0), normal));
                vec3 bitangent = cross(normal, tangent);
                // Per-pixel kernel rotation (screen-space hash) so the fixed
                // 16 taps do not stamp coherent streak fans everywhere.
                float hash = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
                float ang = hash * 6.2831853;
                float ca = cos(ang);
                float sa = sin(ang);
                float occluded = 0.0;
                float wsum = 0.0;
                for (int i = 0; i < 16; i++) {
                    // Reach-weighted taps: taps extend radius*fade into
                    // the scene. Credit is full within one radius of the
                    // point (the solidly covered band) and eases to zero
                    // at the reach (the semi-covered band beyond it), so
                    // radius sets how far occlusion reaches at full
                    // strength and fade stretches the falloff past it —
                    // more planks covered at large settings, only the
                    // nearest at small ones, with no hard contour. Tap
                    // lengths remap quadratically (tapLen^2 * reach) so
                    // stretching the reach keeps several taps inside the
                    // solid band instead of thinning all sixteen out.
                    float tapLen = length(u_kernel[i]);
                    float reach = u_radius * max(u_fade, 1.0);
                    float worldDist = tapLen * tapLen * reach;
                    float tapW = 1.0 - smoothstep(u_radius,
                        max(reach, u_radius * 1.05), worldDist);
                    wsum += tapW;
                    vec2 kx = vec2(u_kernel[i].x * ca - u_kernel[i].y * sa,
                        u_kernel[i].x * sa + u_kernel[i].y * ca);
                    vec3 offset = (tangent * kx.x + bitangent * kx.y
                        + normal * u_kernel[i].z) * reach * tapLen;
                    vec3 samplePos = centerPos + offset;
                    if (samplePos.z >= -1e-4) {
                        continue;
                    }
                    vec2 sampleUv = (samplePos.xy / (-samplePos.z * u_tanAspect)) * 0.5 + 0.5;
                    if (sampleUv.x < 0.0 || sampleUv.x > 1.0 || sampleUv.y < 0.0 || sampleUv.y > 1.0) {
                        continue;
                    }
                    float sampleDist = linearDepth(texture(u_gDepth, sampleUv).x);
                    // Range credit: full while the tap depth is within one
                    // radius of the center, fading smoothly to zero at
                    // u_fade radii (menu "ssao fade"), so occlusion eases
                    // out over metres instead of cutting at a contour
                    // (the bridge slice).
                    float rangeCheck = 1.0 - smoothstep(1.0, max(u_fade, 1.05),
                        abs(centerDist - sampleDist) / max(u_radius, 1e-5));
                    // Bias grows with distance: depth reconstruction and
                    // filtering error at long range otherwise exceeds the
                    // flat bias, every tap fails, and AO cuts to 1.0 along
                    // a straight distance contour (the bridge slice).
                    float bias = u_bias + centerDist * u_biasK;
                    if (sampleDist < -samplePos.z - bias) {
                        occluded += rangeCheck * tapW;
                    }
                }
                ao = clamp(1.0 - u_strength * (occluded / max(wsum, 1e-5)), 0.0, 1.0);
            }
            frag = vec4(ao);
        }
        """;

    /**
     * Separable bilateral blur for the AO target: 9-tap gaussian along
     * {@code u_dir}, edge-stopped by linear-depth difference so contact
     * occlusion does not bleed across silhouettes. Two sweeps (H, V)
     * round off the 16-tap kernel fans.
     */
    private static final String SSAO_BLUR_FRAG = """
        #version 330
        in vec2 v_uv;
        uniform sampler2D u_ao;
        uniform sampler2D u_depth;
        uniform vec2 u_dir;
        uniform vec2 u_texel;
        uniform vec2 u_nearFar;
        uniform float u_radius;
        out vec4 frag;
        float linearDepth(float d) {
            float n = max(u_nearFar.x, 1e-4);
            float f = max(u_nearFar.y, n + 1e-4);
            return (n * f) / max(d * (f - n) + n, 1e-6);
        }
        void main() {
            float centerDist = linearDepth(texture(u_depth, v_uv).x);
            float range = max(u_radius * 0.25, 1e-4);
            float sum = texture(u_ao, v_uv).x * 0.227027;
            float wsum = 0.227027;
            const float gw[4] = float[4](0.194594, 0.121622, 0.054054, 0.016216);
            for (int i = 1; i <= 4; i++) {
                vec2 off = u_dir * u_texel * float(i);
                vec2 uvA = v_uv + off;
                vec2 uvB = v_uv - off;
                float wA = gw[i - 1] * clamp(1.0 - abs(centerDist - linearDepth(texture(u_depth, uvA).x)) / range, 0.0, 1.0);
                float wB = gw[i - 1] * clamp(1.0 - abs(centerDist - linearDepth(texture(u_depth, uvB).x)) / range, 0.0, 1.0);
                sum += (texture(u_ao, uvA).x * wA + texture(u_ao, uvB).x * wB);
                wsum += wA + wB;
            }
            frag = vec4(sum / wsum);
        }
        """;

    /**
     * Composite present: resolved scene color times AO (red channel)
     * times eye-adaptation exposure (u_exposure, 1.0 when adaptation
     * is off/broken/unprimed, so the unadapted output is exactly
     * scene * ao), plus bloom when primed (u_bloomStrength 0 skips
     * the tap). Bloom math mirrors
     * BLOOM_ADD_FRAG and the upstream final pass
     * (bloomlinear.omwfx:192-214 @ f4bec41): re-encode, luma-clamp,
     * scale by strength * 0.5.
     */
    private static final String COMPOSITE_FRAG = """
        #version 330
        in vec2 v_uv;
        uniform sampler2D u_scene;
        uniform sampler2D u_ao;
        uniform sampler2D u_bloom;
        uniform float u_bloomStrength;
        uniform float u_bloomClamp;
        uniform float u_bloomGamma;
        uniform float u_exposure;
        out vec4 frag;
        void main() {
            vec3 scene = texture(u_scene, v_uv).rgb;
            float ao = texture(u_ao, v_uv).r;
            vec3 color = scene * ao * u_exposure;
            if (u_bloomStrength > 0.0) {
                vec3 bloom = pow(texture(u_bloom, v_uv).rgb,
                    vec3(1.0 / max(u_bloomGamma, 1e-4)));
                float lum = dot(bloom, vec3(1.0 / 3.0));
                if (u_bloomClamp <= 0.0) {
                    bloom = vec3(0.0);
                } else if (lum > u_bloomClamp) {
                    bloom *= u_bloomClamp / lum;
                }
                color += bloom * u_bloomStrength * 0.5;
            }
            frag = vec4(color, 1.0);
        }
        """;

    /**
     * Bloom bright pass (upstream nomipmap pass, bloomlinear.omwfx:
     * 127-142 @ f4bec41): mean-luminance threshold cutoff, then gamma
     * expansion. The upstream sky factor (0.5 for sky pixels) is
     * omitted: this path has no depth tap to detect sky with.
     */
    private static final String BLOOM_BRIGHT_FRAG = """
        #version 330
        in vec2 v_uv;
        uniform sampler2D u_scene;
        uniform float u_threshold;
        uniform float u_gamma;
        out vec4 frag;
        void main() {
            vec3 color = texture(u_scene, v_uv).rgb;
            float mean = dot(color, vec3(1.0 / 3.0));
            if (mean < u_threshold) {
                color = vec3(0.0);
            }
            frag = vec4(pow(color, vec3(u_gamma)), 1.0);
        }
        """;

    /**
     * Bloom separable blur step (upstream horizontal/vertical passes,
     * bloomlinear.omwfx:144-190 @ f4bec41): fixed 5-tap gaussian along
     * u_dir (one texel step), renormalized by the tap sum. Weights
     * come from BloomRules.blurWeights; tap count matches
     * BloomRules.BLUR_TAPS.
     */
    private static final String BLOOM_BLUR_FRAG = """
        #version 330
        in vec2 v_uv;
        uniform sampler2D u_tex;
        uniform vec2 u_dir;
        uniform float u_weights[5];
        out vec4 frag;
        void main() {
            vec3 sum = vec3(0.0);
            float wsum = 0.0;
            for (int i = -2; i <= 2; i++) {
                float w = u_weights[i + 2];
                sum += texture(u_tex, v_uv + u_dir * float(i)).rgb * w;
                wsum += w;
            }
            frag = vec4(sum / max(wsum, 1e-6), 1.0);
        }
        """;

    /**
     * Bloom add for the blit present: same encode/clamp/scale math as
     * the composite branch, drawn additively (ONE/ONE) over the
     * presented frame. Upstream adds in linear light and re-encodes
     * (bloomlinear.omwfx:210-213 @ f4bec41); this LDR port encodes the
     * bloom term and adds it in gamma space.
     */
    private static final String BLOOM_ADD_FRAG = """
        #version 330
        in vec2 v_uv;
        uniform sampler2D u_bloom;
        uniform float u_strength;
        uniform float u_clamp;
        uniform float u_gamma;
        out vec4 frag;
        void main() {
            vec3 bloom = pow(texture(u_bloom, v_uv).rgb,
                vec3(1.0 / max(u_gamma, 1e-4)));
            float lum = dot(bloom, vec3(1.0 / 3.0));
            if (u_clamp <= 0.0) {
                bloom = vec3(0.0);
            } else if (lum > u_clamp) {
                bloom *= u_clamp / lum;
            }
            frag = vec4(bloom * u_strength * 0.5, 1.0);
        }
        """;

    /**
     * Eye-adaptation tile luminance reduction: one 16x16 target
     * fragment per tile, a 4x4 sample grid inside the tile, Rec.709
     * luma per sample (weights hardcode EyeAdaptationRules.LUM_*,
     * mirroring upstream luminance.frag:10 @ f4bec41; the port
     * averages linear LDR luminance instead of upstream's log
     * encoding over mipmaps, luminancecalculator.cpp:107-119
     * @ f4bec41). CPU averages the 256 tile values.
     */
    private static final String EYE_LUM_FRAG = """
        #version 330
        in vec2 v_uv;
        uniform sampler2D u_scene;
        out vec4 frag;
        void main() {
            vec2 origin = floor(v_uv * 16.0) / 16.0;
            float sum = 0.0;
            for (int i = 0; i < 4; i++) {
                for (int j = 0; j < 4; j++) {
                    vec2 uv = origin + (vec2(float(i), float(j)) + 0.5) / 64.0;
                    sum += dot(texture(u_scene, uv).rgb, vec3(0.2126, 0.7152, 0.0722));
                }
            }
            float lum = sum / 16.0;
            frag = vec4(lum, lum, lum, 1.0);
        }
        """;

    /**
     * Eye-adaptation multiply present for the blit path: resolved
     * scene color times the smoothed exposure. The composite path
     * carries the same multiplier as a uniform instead (see
     * COMPOSITE_FRAG); upstream feeds the adapted luminance to
     * post passes as a texture (pingpongcanvas.cpp:240-242
     * @ f4bec41), which this LDR port folds into the present.
     */
    private static final String EYE_PRESENT_FRAG = """
        #version 330
        in vec2 v_uv;
        uniform sampler2D u_scene;
        uniform float u_exposure;
        out vec4 frag;
        void main() {
            frag = vec4(texture(u_scene, v_uv).rgb * u_exposure, 1.0);
        }
        """;

    private static final String OCC_VERT = """
        #version 330
        layout(location = 0) in vec3 a_pos;
        uniform mat4 u_mvp;
        void main() {
            gl_Position = u_mvp * vec4(a_pos, 1.0);
        }
        """;

    private static final String OCC_FRAG = """
        #version 330
        out vec4 frag;
        void main() {
            frag = vec4(1.0);
        }
        """;

    // paintSunglare (files/shaders/compatibility/sky.frag:69-73 @
    // f4bec41): emission colour, alpha = fade. No texture is sampled;
    // upstream binds none (skyutil.cpp:833-869 @ f4bec41). Paired with
    // FS_VERT; drawn additively (SRC_ALPHA/ONE) after the present.
    private static final String SUNGLARE_FRAG = """
        #version 330
        uniform vec4 u_glare;
        out vec4 frag;
        void main() {
            frag = u_glare;
        }
        """;

    private static final String WATER_VERT = """
        #version 330
        layout(location = 0) in vec3 a_pos;
        layout(location = 1) in vec3 a_normal;
        layout(location = 2) in vec2 a_uv;
        layout(location = 3) in vec4 a_color;
        uniform mat4 u_mvp;
        uniform mat4 u_model;
        uniform mat4 u_view;
        out vec3 v_tesPos;
        out float v_viewZ;
        void main() {
            vec4 world = u_model * vec4(a_pos, 1.0);
            // OpenMW water.frag is TES3 Z-up. GL Y-up world → (x, −z, y).
            v_tesPos = vec3(world.x, -world.z, world.y);
            v_viewZ = (u_view * world).z;
            gl_Position = u_mvp * vec4(a_pos, 1.0);
        }
        """;

    static final String WATER_FRAG = """
        #version 330
        // OpenMW compatibility/water.frag (refraction on). Mix seafloor vs mirror by fresnel.
        in vec3 v_tesPos;
        in float v_viewZ;
        uniform sampler2D u_normalMap;
        uniform sampler2D u_reflectionMap;
        uniform sampler2D u_refractionMap;
        uniform sampler2D u_refractionDepthMap;
        uniform float u_time;
        uniform vec3 u_cameraTes;
        uniform float u_waterHeight;
        uniform vec3 u_sunDirTes;
        uniform vec3 u_sunDiffuse;
        uniform float u_sunVis;
        uniform vec3 u_ambientLight;
        uniform float u_cameraNear;
        uniform float u_cameraFar;
        uniform vec2 u_screenRes;
        uniform int u_fogEnabled;
        uniform float u_fogStart;
        uniform float u_fogScale;
        uniform vec3 u_fogColor;
        uniform float u_rainIntensity;
        // Rain ripple detail: upstream the compile-time @rainRippleDetail
        // define (water.cpp:683-684 @ f4bec41), here a runtime uniform
        // uploaded clamped to 0..2. == 2 enables the dense layers.
        uniform int u_rainRippleDetail;
        // Actor impulse rings: world TES xy + impulse size per entry,
        // packed from the last ripple tick (count clamped to the array).
        uniform vec3 u_actorRipples[32];
        uniform int u_actorRippleCount;
        out vec4 frag;

        const vec2 BIG_WAVES = vec2(0.1, 0.1);
        const vec2 MID_WAVES = vec2(0.1, 0.1);
        const vec2 MID_WAVES_RAIN = vec2(0.2, 0.2);
        const vec2 SMALL_WAVES = vec2(0.1, 0.1);
        const vec2 SMALL_WAVES_RAIN = vec2(0.3, 0.3);
        const float WAVE_CHOPPYNESS = 0.05;
        const float WAVE_SCALE = 75.0;
        const float BUMP = 0.5;
        const float BUMP_RAIN = 2.5;
        const float REFL_BUMP = 0.10;
        const float REFR_BUMP = 0.07;
        const float SPEC_HARDNESS = 256.0;
        const float SPEC_BUMPINESS = 5.0;
        const float SPEC_BRIGHTNESS = 1.5;
        const float SUN_SPEC_FADING_THRESHOLD = 0.15;
        const vec2 WIND_DIR = vec2(0.5, -0.8);
        const float WIND_SPEED = 0.2;
        const vec3 WATER_COLOR = vec3(0.090195, 0.115685, 0.12745);
        const float VISIBILITY = 2500.0;
        const float VISIBILITY_DEPTH = VISIBILITY * 1.5;
        const float DEPTH_FADE = 0.15;
        const float BUMP_SUPPRESS_DEPTH = 300.0;
        const float REFR_FOG_DISTORT_DISTANCE = 3000.0;

        vec2 normalCoords(vec2 uv, float scale, float speed, float time, float timer1, float timer2, vec3 previousNormal) {
            return uv * (WAVE_SCALE * scale) + WIND_DIR * time * (WIND_SPEED * speed)
                - (previousNormal.xy / previousNormal.zz) * WAVE_CHOPPYNESS + vec2(time * timer1, time * timer2);
        }

        float fresnel_dielectric(vec3 incoming, vec3 normal, float eta) {
            float c = abs(dot(incoming, normal));
            float g = eta * eta - 1.0 + c * c;
            if (g > 0.0) {
                g = sqrt(g);
                float A = (g - c) / (g + c);
                float B = (c * (g + c) - 1.0) / (c * (g - c) + 1.0);
                return 0.5 * A * A * (1.0 + B * B);
            }
            return 1.0;
        }

        // Reversed-Z window depth: 1 at the near plane, 0 at the far plane.
        float depthToView(float d) {
            d = clamp(d, 0.0, 1.0);
            float n = max(u_cameraNear, 1e-4);
            float f = max(u_cameraFar, n + 1e-4);
            return (n * f) / (d * (f - n) + n);
        }

        // Rain ripples: lib/water/rain_ripples.glsl @ f4bec41. Base is
        // detail 1 (settings-default.cfg rain ripple detail = 1):
        // normal-mapped rings, two rainCombined layers. Detail 2 adds
        // the three dense layers behind u_rainRippleDetail == 2 below.
        const float RAIN_RIPPLE_GAPS = 10.0;
        const float RAIN_RIPPLE_RADIUS = 0.2;
        const float RAIN_RING_TIME_OFFSET = 1.0 / 6.0;

        float scramble(float x, float z) {
            return fract(pow(fract(x) * 3.0 + 1.0, z));
        }

        vec2 randOffset(vec2 c, float time) {
            time = fract(time / 1000.0);
            c = vec2(c.x * c.y / 8.0 + c.y * 0.3 + c.x * 0.2,
                     c.x * c.y / 14.0 + c.y * 0.5 + c.x * 0.7);
            c.x *= scramble(scramble(time + c.x / 1000.0, 4.0), 3.0) + 1.0;
            c.y *= scramble(scramble(time + c.y / 1000.0, 3.5), 3.0) + 1.0;
            return fract(c);
        }

        float randPhase(vec2 c) {
            return fract((c.x * c.y) / (c.x + c.y + 0.1));
        }

        float blip(float x) {
            x = max(0.0, 1.0 - x * x);
            return x * x * x;
        }

        float blipDerivative(float x) {
            x = clamp(x, -1.0, 1.0);
            float n = x * x - 1.0;
            return -6.0 * x * n * n;
        }

        vec4 rainCircle(vec2 coords, vec2 corner, float adjusted_time) {
            vec2 center = vec2(0.5, 0.5) + (0.5 - RAIN_RIPPLE_RADIUS) * (2.0 * randOffset(corner, floor(adjusted_time)) - 1.0);
            float phase = fract(adjusted_time);
            vec2 toCenter = coords - center;
            float r = RAIN_RIPPLE_RADIUS;
            float d = length(toCenter);
            float ringfollower = (phase - d / r) / RAIN_RING_TIME_OFFSET - 1.0;
            if (ringfollower < -1.0 || ringfollower > 1.0) {
                return vec4(0.0);
            }
            if (d > 1.0) {
                toCenter /= d;
            }
            float height = blip(ringfollower * 2.0 + 0.5);
            float range_limit = blip(min(0.0, ringfollower));
            float energy = 1.0 - phase;
            vec2 normal2d = -toCenter * blipDerivative(ringfollower) * 5.0;
            vec3 normal = vec3(normal2d, 0.5);
            vec4 ret = vec4(normal, height);
            ret.xyw *= energy * energy;
            ret.xyz = normalize(ret.xyz) * energy * range_limit;
            ret.z *= range_limit;
            return ret;
        }

        vec4 rainLayer(vec2 uv, float time) {
            uv *= RAIN_RIPPLE_GAPS;
            vec2 f_part = fract(uv);
            vec2 i_part = floor(uv);
            float adjusted_time = time * 1.2 + randPhase(i_part);
            vec4 a = rainCircle(f_part, i_part, adjusted_time);
            vec4 b = rainCircle(f_part, i_part, adjusted_time - RAIN_RING_TIME_OFFSET);
            vec4 c = rainCircle(f_part, i_part, adjusted_time - RAIN_RING_TIME_OFFSET * 2.0);
            vec4 d = rainCircle(f_part, i_part, adjusted_time - RAIN_RING_TIME_OFFSET * 3.0);
            vec4 ret;
            ret.xy = a.xy - b.xy / 2.0 + c.xy / 4.0 - d.xy / 8.0;
            ret.z = a.z + b.z / 2.0 + c.z / 4.0 + d.z / 8.0;
            ret.w = (a.w + c.w / 8.0) * 1.5;
            return ret;
        }

        vec2 complexMult(vec2 a, vec2 b) {
            return vec2(a.x * b.x - a.y * b.y, a.x * b.y + a.y * b.x);
        }

        vec4 rainCombined(vec2 uv, float time) {
            vec4 combined = rainLayer(uv, time)
                + rainLayer(complexMult(uv, vec2(0.4, 0.7)) + vec2(1.2, 3.0), time);
            // Dense detail 2 (rain_ripples.glsl:116-120 @ f4bec41): three
            // extra layers. Gate off (detail 1 default) leaves the base
            // two-layer sum above byte-identical in behavior.
            if (u_rainRippleDetail == 2) {
                combined += rainLayer(uv * 0.75 + vec2(3.7, 18.9), time);
                combined += rainLayer(uv * 0.9 + vec2(5.7, 30.1), time);
                combined += rainLayer(uv * 1.0 + vec2(10.5, 5.7), time);
            }
            return combined;
        }

        // Actor impulses (player + wading actors): expanding rings around
        // each packed tick position, phased by u_time. Upstream instead
        // simulates waves in a RipplesSurface RTT (mwrender/water.cpp:647
        // @ f4bec41); wading actors re-emit every frame here, so the cycle
        // reads as continuous. Returns normal tilt in xyz (z stays 0) and
        // ring height in w for fake specular, like rainCircle.
        const int ACTOR_RIPPLE_MAX = 32;
        const float ACTOR_RIPPLE_SPEED = 0.45;
        const float ACTOR_RIPPLE_WIDTH = 0.5;
        const float ACTOR_RIPPLE_BUMP = 6.0;

        vec4 actorRing(vec3 imp, float index, float time) {
            vec2 toImpulse = v_tesPos.xy - imp.xy;
            float maxRadius = max(imp.z * 3.0, 1.0);
            float dist = length(toImpulse);
            if (dist > maxRadius || dist < 0.001) {
                return vec4(0.0);
            }
            float phase = fract(time * ACTOR_RIPPLE_SPEED + index * 0.37);
            float width = max(imp.z * ACTOR_RIPPLE_WIDTH, 1.0);
            float x = clamp((dist - phase * maxRadius) / width, -1.0, 1.0);
            float energy = (1.0 - phase) * (1.0 - phase);
            vec2 normal2d = (toImpulse / dist) * blipDerivative(x) * ACTOR_RIPPLE_BUMP / width * energy;
            return vec4(normal2d, 0.0, blip(x) * energy);
        }

        void main() {
            vec2 UV = v_tesPos.xy / (8192.0 * 5.0) * 3.0;
            vec2 screenCoords = gl_FragCoord.xy / u_screenRes;
            float waterTimer = u_time;
            vec3 normal0 = 2.0 * texture(u_normalMap, normalCoords(UV, 0.05, 0.04, waterTimer, -0.015, -0.005, vec3(0.0, 0.0, 0.0))).rgb - 1.0;
            vec3 normal1 = 2.0 * texture(u_normalMap, normalCoords(UV, 0.1, 0.08, waterTimer, 0.02, 0.015, normal0)).rgb - 1.0;
            vec3 normal2 = 2.0 * texture(u_normalMap, normalCoords(UV, 0.25, 0.07, waterTimer, -0.04, -0.03, normal1)).rgb - 1.0;
            vec3 normal3 = 2.0 * texture(u_normalMap, normalCoords(UV, 0.5, 0.09, waterTimer, 0.03, 0.04, normal2)).rgb - 1.0;
            vec3 normal4 = 2.0 * texture(u_normalMap, normalCoords(UV, 1.0, 0.4, waterTimer, -0.02, 0.1, normal3)).rgb - 1.0;
            vec3 normal5 = 2.0 * texture(u_normalMap, normalCoords(UV, 2.0, 0.7, waterTimer, 0.1, -0.06, normal4)).rgb - 1.0;
            // Rain ripples (water.frag:114-134 @ f4bec41): procedural rings
            // scaled by the clamped intensity, plus the rain wave/bump mixes.
            // Upstream samples position.xy; here v_tesPos is the world XY.
            vec4 rainRipple;
            if (u_rainIntensity > 0.01) {
                rainRipple = rainCombined(v_tesPos.xy / 1000.0, waterTimer) * clamp(u_rainIntensity, 0.0, 1.0);
            } else {
                rainRipple = vec4(0.0);
            }
            // Actor rings: additive alongside the rain term above; zero
            // when the count uniform is 0, so dry frames are unchanged.
            vec4 actorRipple = vec4(0.0);
            int actorCount = clamp(u_actorRippleCount, 0, ACTOR_RIPPLE_MAX);
            for (int i = 0; i < ACTOR_RIPPLE_MAX; i++) {
                if (i >= actorCount) {
                    break;
                }
                actorRipple += actorRing(u_actorRipples[i], float(i), waterTimer);
            }
            vec3 rippleAdd = rainRipple.xyz * 10.0;
            vec3 actorRippleAdd = actorRipple.xyz;
            vec2 midWaves = mix(MID_WAVES, MID_WAVES_RAIN, u_rainIntensity);
            vec2 smallWaves = mix(SMALL_WAVES, SMALL_WAVES_RAIN, u_rainIntensity);
            float bump = mix(BUMP, BUMP_RAIN, u_rainIntensity);
            vec3 normal = (normal0 * BIG_WAVES.x + normal1 * BIG_WAVES.y + normal2 * midWaves.x
                + normal3 * midWaves.y + normal4 * smallWaves.x + normal5 * smallWaves.y + rippleAdd + actorRippleAdd);
            normal = normalize(vec3(-normal.x * bump, -normal.y * bump, normal.z));
            vec3 sunWorldDir = normalize(u_sunDirTes);
            vec3 cameraPos = u_cameraTes;
            vec3 viewDir = normalize(v_tesPos - cameraPos);
            float sunFade = length(u_ambientLight);
            // Same cut as WaterMesh.eyeBelow: strictly under the plane.
            bool underWater = cameraPos.z < u_waterHeight;
            float ior = underWater ? (1.0 / 1.333) : (1.333 / 1.0);
            // Looking down → fresnel ~0 (see the bottom). Grazing → ~1 (see the sky/docks).
            float fresnel = clamp(fresnel_dielectric(viewDir, normal, ior), 0.0, 1.0);
            vec2 reflOffset = normal.xy * REFL_BUMP;
            vec2 refrOffset = normal.xy * REFR_BUMP;
            float surfaceDepth = abs(v_viewZ);
            float depthSample = depthToView(texture(u_refractionDepthMap, screenCoords).x);
            float realWaterDepth = depthSample - surfaceDepth;
            float depthSampleDistorted = depthToView(texture(u_refractionDepthMap, screenCoords - refrOffset).x);
            float waterDepthDistorted = max(depthSampleDistorted - surfaceDepth, 0.0);
            refrOffset *= clamp(realWaterDepth / BUMP_SUPPRESS_DEPTH, 0.0, 1.0);
            // Reflection bump stays on; only refraction is calmed in shallow water (shores).
            // The mirror is half the window and the same aspect, drawn with the window
            // projection, so this screen UV is the mirror's UV.
            vec3 reflection = texture(u_reflectionMap, screenCoords + reflOffset).rgb;
            // Underwater the mirror is the sunlit shore. Wave offsets turn that into
            // the rippled ceiling. The murk is the reflection from down here.
            if (underWater && u_fogEnabled != 0) {
                reflection = u_fogColor;
            }
            vec3 waterColor = WATER_COLOR * sunFade;
            const float SPEC_MAGIC = 1.55;
            vec3 specNormal = normalize(vec3(normal.x * SPEC_BUMPINESS, normal.y * SPEC_BUMPINESS, normal.z));
            vec3 viewReflectDir = reflect(viewDir, specNormal);
            float phongTerm = max(dot(viewReflectDir, sunWorldDir), 0.0);
            float specular = pow(atan(phongTerm * SPEC_MAGIC), SPEC_HARDNESS) * SPEC_BRIGHTNESS;
            specular = clamp(specular, 0.0, 1.0) * min(1.0, u_sunVis / SUN_SPEC_FADING_THRESHOLD);
            // Any glint left on the underside is a rippled sheet after the fog.
            if (underWater) {
                specular = 0.0;
            }
            // Fake specularity so the rain rings read (water.frag:173-176,218,224 @ f4bec41).
            vec3 skyColorEstimate = vec3(max(0.0, mix(-0.3, 1.0, sunFade)));
            vec3 rainSpecular = abs(rainRipple.w) * mix(skyColorEstimate, vec3(1.0), 0.05) * 0.5;
            rainSpecular *= clamp(fresnel * 6.0 + specular, 0.0, 1.0);
            float actorSpecular = abs(actorRipple.w) * 0.35 * clamp(fresnel * 6.0 + specular, 0.0, 1.0);
            if (!underWater && realWaterDepth <= VISIBILITY_DEPTH && waterDepthDistorted > VISIBILITY_DEPTH) {
                refrOffset = vec2(0.0);
            }
            // The copy includes the shore. A sample nearer than this water pixel slid onto it.
            if (depthToView(texture(u_refractionDepthMap, screenCoords - refrOffset).x) < surfaceDepth) {
                refrOffset = vec2(0.0);
            }
            depthSampleDistorted = depthToView(texture(u_refractionDepthMap, screenCoords - refrOffset).x);
            waterDepthDistorted = max(depthSampleDistorted - surfaceDepth, 0.0);
            waterDepthDistorted = mix(waterDepthDistorted, realWaterDepth, min(surfaceDepth / REFR_FOG_DISTORT_DISTANCE, 1.0));
            vec3 refraction = texture(u_refractionMap, screenCoords - refrOffset).rgb;
            if (underWater) {
                // The copy is already the fog. Brightening it, then mixing by the
                // wave normal, draws the rippled ceiling.
                refraction = u_fogColor;
            } else {
                float depthCorrection = sqrt(1.0 + 4.0 * DEPTH_FADE * DEPTH_FADE);
                float factor = DEPTH_FADE * DEPTH_FADE / (-0.5 * depthCorrection + 0.5 - waterDepthDistorted / VISIBILITY)
                    + 0.5 * depthCorrection + 0.5;
                refraction = mix(refraction, waterColor, clamp(factor, 0.0, 1.0));
            }
            vec3 rgb = mix(refraction, reflection, fresnel);
            rgb += specular * u_sunDiffuse + rainSpecular + actorSpecular;
            // The ring outside the dark window is this reflection. It is not in the
            // copied frame, so it still needs the underwater fog. The window itself
            // is already that fog color, and mixing toward it again stays dark.
            if (u_fogEnabled != 0) {
                float fogValue = clamp((abs(v_viewZ) - u_fogStart) * u_fogScale, 0.0, 1.0);
                rgb = mix(rgb, u_fogColor, fogValue);
            }
            frag = vec4(rgb, 1.0);
        }
        """;

    // Simple-water fallback vertex shader: same attribute locations and
    // view-Z varying as WATER_VERT, minus the TES position the flat
    // fragment shader never reads. Package-visible for the source-pin
    // tests, like WATER_FRAG.
    static final String SIMPLE_WATER_VERT = """
        #version 330
        layout(location = 0) in vec3 a_pos;
        layout(location = 1) in vec3 a_normal;
        layout(location = 2) in vec2 a_uv;
        layout(location = 3) in vec4 a_color;
        uniform mat4 u_mvp;
        uniform mat4 u_model;
        uniform mat4 u_view;
        out float v_viewZ;
        void main() {
            vec4 world = u_model * vec4(a_pos, 1.0);
            v_viewZ = (u_view * world).z;
            gl_Position = u_mvp * vec4(a_pos, 1.0);
        }
        """;

    // Simple-water fallback fragment shader ([Water] shader = false
    // upstream, settings-default.cfg:665 @ f4bec41): flat colour at
    // Water_World_Alpha (files/openmw.cfg:37 @ f4bec41) with the same
    // per-pixel fog tail as WATER_FRAG. No normal/reflection/refraction
    // sampling, so weak hardware skips the wave loops and the RTT maps
    // the full shader reads.
    static final String SIMPLE_WATER_FRAG = """
        #version 330
        in float v_viewZ;
        uniform vec4 u_simpleColor;
        uniform int u_fogEnabled;
        uniform float u_fogStart;
        uniform float u_fogScale;
        uniform vec3 u_fogColor;
        out vec4 frag;
        void main() {
            vec3 rgb = u_simpleColor.rgb;
            if (u_fogEnabled != 0) {
                float fogValue = clamp((abs(v_viewZ) - u_fogStart) * u_fogScale, 0.0, 1.0);
                rgb = mix(rgb, u_fogColor, fogValue);
            }
            frag = vec4(rgb, u_simpleColor.a);
        }
        """;

    private static final String SKY_VERT = """
        #version 330
        layout(location = 0) in vec3 a_pos;
        layout(location = 2) in vec2 a_uv;
        layout(location = 3) in vec4 a_color;
        uniform mat4 u_mvp;
        uniform mat4 u_model;
        uniform mat4 u_view;
        uniform int u_pass;
        uniform float u_scroll;
        uniform float u_farClip;
        out float v_alpha;
        out vec2 v_uv;
        void main() {
            v_alpha = a_color.a;
            v_uv = a_uv;
            if (u_pass == 2) {
                // Clouds: OpenMW scrolls V so they drift.
                v_uv.y += u_scroll;
            }
            gl_Position = u_mvp * vec4(a_pos, 1.0);
            // Far plane. Window depth 0, behind every reversed-Z mesh. Depth write stays off.
            gl_Position.z = u_farClip * gl_Position.w;
        }
        """;

    private static final String SKY_FRAG = """
        #version 330
        in float v_alpha;
        in vec2 v_uv;
        uniform vec3 u_emission;
        uniform vec3 u_fogColor;
        uniform float u_opacity;
        uniform int u_pass;
        uniform sampler2D u_diffuse;
        uniform sampler2D u_mask;
        uniform vec4 u_moonBlend;
        uniform vec4 u_atmoFade;
        out vec4 frag;
        void main() {
            vec4 color;
            // 0 atmosphere, 1 stars, 2 clouds, 3 moon, 4 sun disc.
            if (u_pass == 0) {
                color = vec4(u_emission, v_alpha);
            } else if (u_pass == 3) {
                // paintMoon (sky.frag:37-61 @ f4bec41), premultiplied form.
                vec4 phase = texture(u_diffuse, v_uv);
                vec4 mask = texture(u_mask, v_uv);
                vec3 maskTinted = mask.rgb * u_atmoFade.rgb;
                float maskAlpha = mask.a * u_atmoFade.a;
                vec3 phaseTinted = phase.rgb * u_moonBlend.rgb;
                float phaseAlpha = phase.a * u_atmoFade.a;
                color.rgb = maskTinted * maskAlpha + phaseTinted * phaseAlpha;
                color.a = maskAlpha;
            } else if (u_pass == 1) {
                color = texture(u_diffuse, v_uv);
                color.a *= v_alpha * u_opacity;
            } else if (u_pass == 4) {
                color = texture(u_diffuse, v_uv);
                color.a *= u_opacity;
            } else {
                color = texture(u_diffuse, v_uv);
                color.a *= v_alpha * u_opacity;
                color.xyz = clamp(color.xyz * u_emission, 0.0, 1.0);
                color = mix(vec4(u_fogColor, color.a), color, v_alpha);
            }
            frag = color;
        }
        """;
}



