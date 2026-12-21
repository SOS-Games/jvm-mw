package io.github.jvmmw.render;

import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;

/**
 * One moon (Masser or Secunda) in the sky, mirroring {@link SkySun}.
 * Phase and circle-mask textures reload only when the phase changes.
 * Direction derives from the upstream OSG vector through the same
 * axis swap {@code ClearCycle.orbit} uses; azimuth sign is
 * DIFFERS-verified in GL (batch next23 slice 2, decision D-S2-2).
 */
public final class SkyMoon {
    public static final int PASS = 3;
    public static final float DISTANCE = 1000f;

    private final boolean masser;
    private final float scale;
    private int phaseTex;
    private int maskTex;
    private MoonModel.Phase loadedPhase;
    private MeshGpu mesh;
    private SceneNode body;
    public SceneNode root;
    /** Last placed state, or null before the first place. */
    public MoonModel.MoonState state;
    /** False when a needed texture is missing; the moon then stays hidden. */
    public boolean available = true;

    private final Vector3 dir = new Vector3();
    private final Vector3 fromZ = new Vector3(0f, 0f, 1f);
    private final Quaternion rot = new Quaternion();
    private final Matrix4 ident = new Matrix4();
    private final Matrix4 twist = new Matrix4();

    public SkyMoon(boolean masser) {
        this.masser = masser;
        float size = MoonModel.sizeFromFallback(masser ? "Masser" : "Secunda", masser ? 55f : 20f);
        this.scale = 450f * size / 125f;
    }

    public void load(MoonModel.Phase phase) throws Exception {
        loadTextures(phase);
        mesh = uploadQuad();
        mesh.skyShader = true;
        mesh.skyPass = PASS;
        mesh.alphaBlend = true;
        mesh.depthWrite = false;
        mesh.cull = false;
        mesh.baseTex = phaseTex;
        mesh.baseTex2 = maskTex;
        mesh.baseWrapS = GL20.GL_CLAMP_TO_EDGE;
        mesh.baseWrapT = GL20.GL_CLAMP_TO_EDGE;

        root = new SceneNode();
        root.name = masser ? "sky-masser" : "sky-secunda";
        root.local.setToRotation(1, 0, 0, -90);
        body = new SceneNode();
        body.name = masser ? "masser" : "secunda";
        body.meshes.add(new MeshInstance(mesh));
        placeDirTes(1f, 0f, 0f, 0f);
        root.addChild(body);
        Gdx.app.log("SkyMoon", "loaded " + MoonModel.phaseTextureName(masser, phase));
    }

    private void loadTextures(MoonModel.Phase phase) {
        String phaseVfs = TexturePaths.correctTexturePath(
            MoonModel.phaseTextureName(masser, phase), TestData::vfsExists);
        String maskVfs = TexturePaths.correctTexturePath(
            MoonModel.circleMaskTextureName(masser), TestData::vfsExists);
        int p = GpuCache.texture(phaseVfs);
        int m = GpuCache.texture(maskVfs);
        if (p == 0 || m == 0) {
            available = false;
            phaseTex = 0;
            maskTex = 0;
            loadedPhase = null;
            Gdx.app.log("SkyMoon", "missing moon texture phase=" + phaseVfs + " mask=" + maskVfs);
            return;
        }
        phaseTex = p;
        maskTex = m;
        loadedPhase = phase;
        available = true;
        if (mesh != null) {
            mesh.baseTex = p;
            mesh.baseTex2 = m;
        }
    }

    /**
     * Place from model state. Upstream OSG direction is
     * RotX(radsX) * RotZ(radsZ) * (0,1,0) (skyutil.cpp:902-916
     * @ f4bec41); TES swaps x and y signs like the sun orbit.
     * DIFFERS: azimuth/twist signs verify in GL on the same save;
     * flip {@code twistAngleDeg} sign here only if mirrored.
     */
    public void place(MoonModel.MoonState newState) {
        if (body == null || newState == null) {
            return;
        }
        state = newState;
        if (newState.phase != loadedPhase) {
            loadTextures(newState.phase);
        }
        if (!available) {
            return;
        }
        float radsX = (float) Math.toRadians(newState.rotationFromHorizon);
        float radsZ = (float) Math.toRadians(newState.rotationFromNorth);
        float sinZ = (float) Math.sin(radsZ);
        float cosZ = (float) Math.cos(radsZ);
        float cosX = (float) Math.cos(radsX);
        float sinX = (float) Math.sin(radsX);
        // OSG dir (-sinZ, cosZ*cosX, cosZ*sinX) -> TES (-x, -y, z).
        placeDirTes(sinZ, -cosZ * cosX, cosZ * sinX, newState.rotationFromNorth);
    }

    private void placeDirTes(float x, float y, float z, float twistAngleDeg) {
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
        if (twistAngleDeg != 0f) {
            body.local.mul(twist.setToRotation(0f, 0f, 1f, twistAngleDeg));
        }
        body.local.scale(scale, scale, scale);
        root.updateWorld(ident.idt());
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
        phaseTex = 0;
        maskTex = 0;
        root = null;
        body = null;
        state = null;
    }
}
