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
        return result;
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
