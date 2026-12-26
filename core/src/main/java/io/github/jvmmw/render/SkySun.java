package io.github.jvmmw.render;

import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;

/**
 * Sun disc and sun flash in the sky. Moves with the camera.
 *
 * <p>The flash quad mirrors upstream {@code Sun::createSunFlash}
 * (apps/openmw/mwrender/skyutil.cpp:794-822 @ f4bec41): the grey
 * flash texture at 2.6x the disc quad (skyutil.cpp:805-807), depth
 * test off (skyutil.cpp:813), additive blending, no depth write, no
 * culling. It shares the disc {@link #PASS} like upstream, which
 * puts the flash on {@code Pass::Sun} (skyutil.cpp:816 @ f4bec41).
 * {@code Pass::Sunglare} ({@link #PASS_SUNGLARE}) there belongs to
 * the full-screen glare quad (skyutil.cpp:833-869 @ f4bec41): an
 * identity-projection NDC quad, no texture, additive
 * SRC_ALPHA/ONE, emission colour with the {@link #glareFade()}
 * alpha. This class does not build that quad; the renderer draws
 * it after the scene present ({@code ForwardRenderer} sunglare
 * wash), reusing the fade computed here.
 *
 * <p>Integrator wiring (ForwardRenderer; this class owns no per-frame
 * logic beyond placement and fade state):
 * <ol>
 *   <li>Own a {@link SunVisibility}: {@code init()} at startup,
 *       {@code advanceFrame(frameDt)} plus {@code pollRatio()} once
 *       per frame.</li>
 *   <li>After the opaque world and before the sky pass, draw the
 *       disc quad twice for the queries: {@link #sunQuadWorldCorners}
 *       into a buffer, {@code beginFrame(buf)} then draw with the
 *       sky view-projection, colour and depth writes off and depth
 *       test GEQUAL, then {@code endFrameVisible()}; then
 *       {@code beginTotalFrame()}, draw again with the depth test
 *       off, then {@code endTotalFrame()}.</li>
 *   <li>Per frame: {@code angle = SkyGlareRules.angleBetween(
 *       cam.direction, normalized quad centre)},
 *       {@code fade = SkyGlareRules.glareFade(angle,
 *       ClearCycle.glareFade(cycle.hour), cycle.glareView, ratio)},
 *       then {@link #setGlareFade(float)} and
 *       {@link #setFlashVisibleRatio(float)} with the polled ratio.
 *       The disc draw is unchanged: pass {@link #PASS} with opacity
 *       {@code cycle.sunAlpha * cycle.glareView} (sky.cpp:829-830
 *       @ f4bec41, already wired).</li>
 *   <li>Draw the flash as its own sky draw after the disc: pass
 *       {@link #PASS}, opacity multiplied by {@link #glareFade()}
 *       (held in the flash mesh {@code matAlpha}; the sky shader
 *       reads opacity from its uniform, so the renderer must fold
 *       the fade in), blending SRC_ALPHA / ONE. The sky pass today
 *       sets one blend state for every sky mesh, so the flash needs
 *       its blend switch integrator-side; the mesh fields
 *       {@code blendSrc} / {@code blendDst} already carry the values.</li>
 * </ol>
 * With no {@link SunVisibility} support the ratio stays 1 and the
 * flash fades by angle alone, matching the fail-open query.
 */
public final class SkySun {
    public static final String TEXTURE = "textures/tx_sun_05.dds";
    /** Sun flash texture ({@code Sun::createSunFlash}, skyutil.cpp:796 @ f4bec41). */
    public static final String FLASH_TEXTURE = "textures/tx_sun_flash_grey_05.dds";
    public static final int PASS = 4;
    /** {@code PASS_SUNGLARE} (files/shaders/lib/sky/passes.glsl:10 @ f4bec41), for the full-screen wash quad. */
    public static final int PASS_SUNGLARE = 6;
    public static final float DISTANCE = 1000f;
    public static final float SCALE = 450f;
    /** Flash quad size relative to the disc quad (skyutil.cpp:805 @ f4bec41). */
    public static final float FLASH_SCALE = 2.6f;

    private int texture;
    private int flashTexture;
    private MeshGpu mesh;
    private MeshGpu flashMesh;
    private SceneNode body;
    private SceneNode flashBody;
    private float glareFade;
    private float flashVisibleRatio = 1f;
    private float flashScale = 1f;
    private float flashAlphaFactor = 1f;
    private final Vector3 tmp = new Vector3();
    public SceneNode root;
    private final Vector3 dir = new Vector3();
    private final Vector3 fromZ = new Vector3(0f, 0f, 1f);
    private final Quaternion rot = new Quaternion();
    private final Matrix4 ident = new Matrix4();

    public void load() throws Exception {
        String vfs = TexturePaths.correctTexturePath(TEXTURE, TestData::vfsExists);
        texture = GpuCache.texture(vfs);
        if (texture == 0) {
            throw new IllegalStateException("sun texture " + vfs);
        }
        mesh = uploadQuad();
        mesh.skyShader = true;
        mesh.skyPass = PASS;
        mesh.alphaBlend = true;
        mesh.depthWrite = false;
        mesh.cull = false;
        mesh.baseTex = texture;
        mesh.baseWrapS = GL20.GL_CLAMP_TO_EDGE;
        mesh.baseWrapT = GL20.GL_CLAMP_TO_EDGE;

        root = new SceneNode();
        root.name = "sky-sun";
        root.local.setToRotation(1, 0, 0, -90);
        body = new SceneNode();
        body.name = "sun";
        body.meshes.add(new MeshInstance(mesh));
        placeTes(0f, -75f, 400f);
        root.addChild(body);
        loadFlash();
        Gdx.app.log("SkySun", "loaded " + vfs);
    }

    /** {@code Sun::setDirection} in TES3, parent already has −90° X. */
    public void placeTes(float x, float y, float z) {
        if (body == null) {
            return;
        }
        dir.set(x, y, z);
        if (dir.len2() < 1e-8f) {
            dir.set(0f, 0f, 1f);
        } else {
            dir.nor();
        }
        rot.setFromCross(fromZ, dir);
        body.local.idt();
        body.local.translate(dir.x * DISTANCE, dir.y * DISTANCE, dir.z * DISTANCE);
        body.local.mul(ident.set(rot));
        body.local.scale(SCALE, SCALE, SCALE);
        if (flashBody != null) {
            layoutFlash();
        }
        root.updateWorld(ident.idt());
    }

    /** Flash texture and quad (skyutil.cpp:794-822 @ f4bec41). Fail-soft: no flash, disc still loads. */
    private void loadFlash() {
        try {
            String vfs = TexturePaths.correctTexturePath(FLASH_TEXTURE, TestData::vfsExists);
            flashTexture = GpuCache.texture(vfs);
            if (flashTexture == 0) {
                Gdx.app.log("SkySun", "sun flash texture missing: " + vfs);
                return;
            }
            flashMesh = uploadQuad();
            flashMesh.skyShader = true;
            flashMesh.skyPass = PASS;
            flashMesh.alphaBlend = true;
            flashMesh.blendSrc = GL20.GL_SRC_ALPHA;
            flashMesh.blendDst = GL20.GL_ONE;
            flashMesh.depthTest = false;
            flashMesh.depthWrite = false;
            flashMesh.cull = false;
            flashMesh.baseTex = flashTexture;
            flashMesh.baseWrapS = GL20.GL_CLAMP_TO_EDGE;
            flashMesh.baseWrapT = GL20.GL_CLAMP_TO_EDGE;
            flashBody = new SceneNode();
            flashBody.name = "sun-flash";
            flashBody.meshes.add(new MeshInstance(flashMesh));
            layoutFlash();
            root.addChild(flashBody);
            root.updateWorld(ident.idt());
            applyFlashAlpha();
        } catch (Throwable t) {
            flashMesh = null;
            flashTexture = 0;
            flashBody = null;
            Gdx.app.log("SkySun", "sun flash unavailable");
        }
    }

    /** Flash pose from the last {@link #placeTes} direction, scaled by the visible ratio. */
    private void layoutFlash() {
        flashBody.local.idt();
        flashBody.local.translate(dir.x * DISTANCE, dir.y * DISTANCE, dir.z * DISTANCE);
        flashBody.local.mul(ident.set(rot));
        float s = SCALE * FLASH_SCALE * flashScale;
        flashBody.local.scale(s, s, s);
    }

    /**
     * Sunglare fade for the flash (skyutil.cpp:265-268 @ f4bec41).
     * Held in the flash mesh {@code matAlpha}, folded with the
     * below-0.1 flash dimming; the renderer multiplies it into the
     * flash draw opacity. NaN reads as 0. No-op without a flash mesh.
     */
    public void setGlareFade(float fade) {
        glareFade = Float.isNaN(fade) ? 0f : Math.max(0f, Math.min(1f, fade));
        applyFlashAlpha();
    }

    /** Last fade from {@link #setGlareFade(float)}. */
    public float glareFade() {
        return glareFade;
    }

    /**
     * Occlusion ratio for the flash node ({@code SunFlashCallback},
     * skyutil.cpp:174-225 @ f4bec41): shrinks the flash quad and,
     * below the 0.1 threshold, dims it as well. Ratio 0 hides the
     * flash. NaN reads as 1 (unoccluded, fail-open).
     */
    public void setFlashVisibleRatio(float visibleRatio) {
        flashVisibleRatio = Float.isNaN(visibleRatio) ? 1f : visibleRatio;
        flashScale = SkyGlareRules.flashScale(flashVisibleRatio);
        flashAlphaFactor = SkyGlareRules.flashAlphaFactor(flashVisibleRatio);
        if (flashBody != null) {
            flashBody.skipMeshes = flashScale <= 0f;
            layoutFlash();
            root.updateWorld(ident.idt());
        }
        applyFlashAlpha();
    }

    /** Last ratio from {@link #setFlashVisibleRatio(float)}. */
    public float flashVisibleRatio() {
        return flashVisibleRatio;
    }

    /** Flash mesh, or null when its texture was unavailable. */
    public MeshGpu flashMesh() {
        return flashMesh;
    }

    /** Flash node (drawn separately by the renderer), or null without a flash. */
    public SceneNode flashNode() {
        return flashBody;
    }

    /** Disc mesh (the visibility query draw reuses its VAO). */
    public MeshGpu discMesh() {
        return mesh;
    }

    /** Disc world matrix into {@code out} (query draw model matrix). */
    public Matrix4 discWorldMatrix(Matrix4 out) {
        if (out == null || body == null) {
            return out;
        }
        return out.set(body.world);
    }

    /** True when the flash texture loaded and the flash quad exists. */
    public boolean hasFlash() {
        return flashMesh != null;
    }

    private void applyFlashAlpha() {
        if (flashMesh != null) {
            flashMesh.matAlpha = glareFade * flashAlphaFactor;
        }
    }

    /**
     * Disc quad corners in sky-root space (four x,y,z triples, the
     * upload order), for the {@link SunVisibility} query draws. The
     * quad centre direction is the sun direction for
     * {@link SkyGlareRules#angleBetween}. False before {@link #load()}.
     */
    public boolean sunQuadWorldCorners(float[] out) {
        if (body == null || out == null || out.length < 12) {
            return false;
        }
        float[][] corners = {
            {-0.5f, -0.5f, 0f},
            {-0.5f, 0.5f, 0f},
            {0.5f, 0.5f, 0f},
            {0.5f, -0.5f, 0f}
        };
        for (int i = 0; i < 4; i++) {
            tmp.set(corners[i][0], corners[i][1], corners[i][2]).mul(body.world);
            out[i * 3] = tmp.x;
            out[i * 3 + 1] = tmp.y;
            out[i * 3 + 2] = tmp.z;
        }
        return true;
    }

    private static MeshGpu uploadQuad() {
        float[] v = new float[4 * MeshGpu.STRIDE_FLOATS];
        pack(v, 0, -0.5f, -0.5f, 0f, 0f, 0f);
        pack(v, 1, -0.5f, 0.5f, 0f, 0f, 1f);
        pack(v, 2, 0.5f, 0.5f, 0f, 1f, 1f);
        pack(v, 3, 0.5f, -0.5f, 0f, 1f, 0f);
        short[] idx = {0, 1, 2, 0, 2, 3};
        return new MeshGpu(v, idx);
    }

    private static void pack(float[] v, int i, float x, float y, float z, float u, float vv) {
        int o = i * MeshGpu.STRIDE_FLOATS;
        v[o] = x;
        v[o + 1] = y;
        v[o + 2] = z;
        v[o + 5] = 1f;
        v[o + 6] = u;
        v[o + 7] = vv;
        v[o + 8] = 1f;
        v[o + 9] = 1f;
        v[o + 10] = 1f;
        v[o + 11] = 1f;
    }

    public void dispose() {
        if (mesh != null) {
            mesh.dispose();
            mesh = null;
        }
        if (flashMesh != null) {
            flashMesh.dispose();
            flashMesh = null;
        }
        texture = 0;
        flashTexture = 0;
        root = null;
        body = null;
        flashBody = null;
    }
}
