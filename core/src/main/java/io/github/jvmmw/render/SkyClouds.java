package io.github.jvmmw.render;

import io.github.jvmmw.fallback.FallbackMap;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Day cloud domes. Move with the camera. Two layers crossfade
 * between weathers: layer one shows the current weather's cloud
 * texture, layer two the next weather's, faded in by the cloud
 * blend (see {@link CloudBlend}). Until the renderer draws layer
 * two, layer one alone keeps the shipped Clear look.
 * <p>
 * Each dome also carries its own storm attitude (see
 * {@link CloudStormRotation}): upstream rotates each cloud mesh
 * independently from the default direction toward its weather's
 * storm direction (sky.cpp:562-568 @ f4bec41), which deviates
 * from identity only for Ashstorm/Blight. The shared UV drift
 * timer is untouched by that rotation (sky.cpp:548-558).
 */
public final class SkyClouds {
    public static final String MODEL = "meshes/sky_clouds_01.nif";
    public static final String TEXTURE = "Tx_Sky_Clear.dds";
    public static final int PASS = 2;
    /** {@code Weather_Clear_Fog_Day_Color} 206,227,255 / 255. */
    public static final float[] CLEAR_FOG = {206f / 255f, 227f / 255f, 255f / 255f};
    /** Fog + {@code (0.13, 0.13, 0.13)} as in {@code SkyManager::setWeather}. */
    public static final float[] EMISSION = {CLEAR_FOG[0] + 0.13f, CLEAR_FOG[1] + 0.13f, CLEAR_FOG[2] + 0.13f};
    /** {@code Weather_Clear_Cloud_Speed}. */
    public static final float SPEED = 1.25f;

    private NifSceneBuilder builder;
    private int texture;
    private int texture2;
    private String currentTextureName = TEXTURE;
    private String nextTextureName = "";
    public SceneNode root;
    /**
     * Next-weather dome: the same model built a second time
     * (sky.cpp:340-350 @ f4bec41). Drawn only while
     * {@link #nextVisible()} holds.
     */
    public SceneNode root2;
    public float timer;
    /** Same V scroll as {@link #timer}: upstream scrolls both layers together (sky.cpp:557-558). */
    public float timer2;
    /** Layer-one opacity 0..1 from the last {@link #setWeatherLayers} call. */
    public float alpha = 1f;
    /** Layer-two opacity 0..1 from the last {@link #setWeatherLayers} call. */
    public float alpha2;
    /** Layer-one storm rotation in radians (TES3 about +Z) from the last call. */
    public float stormAngle;
    /** Layer-two storm rotation in radians (TES3 about +Z) from the last call. */
    public float stormAngle2;
    /** Builder Z-up roots (Rx -90) captured at load; attitudes premultiply these. */
    private final Matrix4 baseLocal = new Matrix4();
    private final Matrix4 baseLocal2 = new Matrix4();
    private final Matrix4 rotScratch = new Matrix4();
    private final Matrix4 identScratch = new Matrix4();
    private float appliedAngle;
    private float appliedAngle2;

    public void load() throws Exception {
        Path nifPath = TestData.ensureNif(MODEL);
        NifFile nif = NifFile.parse(Files.readAllBytes(nifPath), MODEL);
        builder = new NifSceneBuilder(nif, TestData.testdataRoot(), TestData::vfsExists);
        root = builder.build(true);
        root2 = builder.build(true);
        String vfs = TexturePaths.correctTexturePath(TEXTURE, TestData::vfsExists);
        texture = GpuCache.texture(vfs);
        if (texture == 0) {
            throw new IllegalStateException("cloud texture " + vfs);
        }
        texture2 = texture;
        currentTextureName = TEXTURE;
        nextTextureName = "";
        mark(root, texture);
        mark(root2, texture2);
        baseLocal.set(root.local);
        baseLocal2.set(root2.local);
        appliedAngle = 0f;
        appliedAngle2 = 0f;
        root.updateWorld(new Matrix4());
        root2.updateWorld(new Matrix4());
        root2.visible = false;
        Gdx.app.log("SkyClouds", "loaded " + MODEL + " tex=" + vfs + " layers=2");
    }

    /** {@code Weather_Clear_Cloud_Speed} from fallback defaults (files/openmw.cfg:288 @ f4bec41). */
    public static float cloudSpeed() {
        return FallbackMap.f("Weather_Clear_Cloud_Speed", SPEED);
    }

    /** UV offset from game hour so the HUD slider / Play / [ ] scrub the dome. One wrap per 24h. */
    public void setFromHour(float hour) {
        timer = CloudBlend.timerForHour(hour, cloudSpeed());
        timer2 = timer;
    }

    /** True when layer two should draw: a next texture is blended in (sky.cpp:796 @ f4bec41). */
    public boolean nextVisible() {
        return root2 != null && alpha2 > 0f;
    }

    /**
     * Sets both layers for one frame from the weather transition.
     * Textures swap only when their names change (sky.cpp:750-788
     * @ f4bec41), opacities crossfade by {@code cloudBlend}, and both
     * layers scroll at the blended speed. An empty current texture
     * or a non-positive current speed keeps the shipped Clear dome.
     * Render thread only: a texture swap uploads on this thread.
     */
    public CloudBlend.Result setWeatherLayers(float hour, String currentTex, float currentSpeed,
            String nextTex, float nextSpeed, float cloudBlend, float blendFactor) {
        return setWeatherLayers(hour, currentTex, currentSpeed, nextTex, nextSpeed,
                cloudBlend, blendFactor, "", "", 0f, 0f);
    }

    /**
     * Same crossfade as {@link #setWeatherLayers(float, String, float, String, float, float, float)}
     * plus each layer's storm attitude from its weather's particle
     * effect against the player position in TES ground axes
     * (weather.cpp:48-61,1348-1349 and sky.cpp:562-568 @ f4bec41).
     * The classic overload passes no effects, so both angles stay
     * at the identity the shipped Clear dome uses.
     */
    public CloudBlend.Result setWeatherLayers(float hour, String currentTex, float currentSpeed,
            String nextTex, float nextSpeed, float cloudBlend, float blendFactor,
            String currentEffect, String nextEffect, float playerTesX, float playerTesY) {
        String curName = currentTex == null || currentTex.isEmpty() ? TEXTURE : currentTex;
        float curSpd = Float.isFinite(currentSpeed) && currentSpeed > 0f ? currentSpeed : cloudSpeed();
        CloudBlend.Result result =
                CloudBlend.compute(curName, nextTex, curSpd, nextSpeed, cloudBlend, blendFactor);
        if (root != null && !curName.equalsIgnoreCase(currentTextureName)) {
            int id = loadTexture(curName);
            if (id != 0) {
                texture = id;
                currentTextureName = curName;
                mark(root, texture);
            }
        }
        if (root2 != null && nextTex != null && !nextTex.isEmpty()
                && !nextTex.equalsIgnoreCase(nextTextureName)) {
            int id = loadTexture(nextTex);
            if (id != 0) {
                texture2 = id;
                nextTextureName = nextTex;
                mark(root2, texture2);
            }
        }
        alpha = result.currentAlpha;
        alpha2 = result.nextAlpha;
        timer = CloudBlend.timerForHour(hour, result.blendedSpeed);
        timer2 = timer;
        if (root2 != null) {
            root2.visible = result.nextVisible;
        }
        CloudStormRotation.Result rotation =
                CloudStormRotation.compute(currentEffect, nextEffect, playerTesX, playerTesY);
        stormAngle = rotation.currentAngle;
        stormAngle2 = rotation.nextAngle;
        applyRotation(root, baseLocal, stormAngle, true);
        applyRotation(root2, baseLocal2, stormAngle2, false);
        return result;
    }

    /**
     * Premultiplies the storm attitude onto one dome root. The
     * TES3 angle about +Z conjugates through the builder's Rx -90
     * Z-up root to the same angle about GL +Y, so the local pose
     * becomes Ry(angle) * base; at angle 0 that is the base pose
     * byte for byte. Skipped while the angle is unchanged, which
     * keeps every non-storm frame on the shipped transform.
     */
    private void applyRotation(SceneNode node, Matrix4 base, float angle, boolean first) {
        if (node == null) {
            return;
        }
        if (first ? angle == appliedAngle : angle == appliedAngle2) {
            return;
        }
        if (first) {
            appliedAngle = angle;
        } else {
            appliedAngle2 = angle;
        }
        rotScratch.setToRotation(0f, 1f, 0f, (float) Math.toDegrees(angle));
        node.local.set(rotScratch).mul(base);
        node.updateWorld(identScratch.idt());
    }

    private static int loadTexture(String name) {
        String vfs = TexturePaths.correctTexturePath(name, TestData::vfsExists);
        return GpuCache.texture(vfs);
    }

    private static void mark(SceneNode node, int tex) {
        for (MeshInstance inst : node.meshes) {
            MeshGpu mesh = inst.mesh;
            mesh.skyShader = true;
            mesh.skyPass = PASS;
            mesh.alphaBlend = true;
            mesh.depthWrite = false;
            mesh.cull = false;
            mesh.baseTex = tex;
            mesh.baseWrapS = GL20.GL_REPEAT;
            mesh.baseWrapT = GL20.GL_REPEAT;
            mesh.applyCloudsVertexAlpha();
        }
        for (SceneNode child : node.children) {
            mark(child, tex);
        }
    }

    public void dispose() {
        if (builder != null) {
            builder.dispose();
            builder = null;
        }
        texture = 0;
        texture2 = 0;
        root = null;
        root2 = null;
    }
}
