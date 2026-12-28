package io.github.jvmmw.render;

import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifKeyMap;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Batch BK W3: NiFlipController state across far/active merges.
 * {@code copyFarMaterial} must carry the flip fields the renderer ticks
 * (ForwardRenderer.tickFlipTexture), and {@code farSignature} must keep
 * unlike flip animations out of one merged chunk (upstream groups by
 * StateSet identity, optimizer.cpp:967-968 @ f4bec41, and the
 * FlipController rides that StateSet, nifloader.cpp:1162-1164 @
 * f4bec41). Meshes are allocated without the GL constructor, as in
 * MeshGpuSkinTest.
 */
class FarMergeFlipTest {

    /** FlipControllerStub via reflection: its constructor is package-private to io.github.jvmmw.nif. */
    private static NifFile.FlipControllerStub flip(float delta, float flipStart, float timeStop, int flags) {
        try {
            var ctor = NifFile.FlipControllerStub.class.getDeclaredConstructor(String.class);
            ctor.setAccessible(true);
            NifFile.FlipControllerStub f = ctor.newInstance("NiFlipController");
            f.recordName = "NiFlipController";
            f.delta = delta;
            f.flipStart = flipStart;
            f.timeStop = timeStop;
            f.flags = flags;
            f.frequency = 1f;
            f.phase = 0f;
            return f;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static MeshGpu bareMesh() throws Exception {
        Field theUnsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) theUnsafe.get(null);
        MeshGpu mesh = (MeshGpu) unsafe.allocateInstance(MeshGpu.class);
        for (String name : new String[] {"ambient", "diffuse", "emissive"}) {
            Field f = MeshGpu.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(mesh, new float[] {1f, 1f, 1f});
        }
        mesh.baseTex = 7;
        return mesh;
    }

    private static MeshGpu flippingMesh(int[] flipTex, NifFile.FlipControllerStub flip,
            NifKeyMap interp) throws Exception {
        MeshGpu mesh = bareMesh();
        mesh.flipTex = flipTex;
        mesh.flip = flip;
        mesh.flipInterp = interp;
        return mesh;
    }

    @Test
    void copyPreservesFlipFields() throws Exception {
        int[] tex = {10, 11, 12};
        NifFile.FlipControllerStub f = flip(0.5f, 0f, 10f, 0x8);
        NifKeyMap interp = new NifKeyMap();
        MeshGpu src = flippingMesh(tex, f, interp);
        src.alphaRef = 0.25f;

        MeshGpu dst = bareMesh();
        CellSceneBuilder.copyFarMaterial(dst, src);

        assertSame(tex, dst.flipTex);
        assertSame(f, dst.flip);
        assertSame(interp, dst.flipInterp);
        assertEquals(7, dst.baseTex);
        assertEquals(0.25f, dst.alphaRef, 0f);
        // The copied state drives the renderer's per-frame swap.
        assertEquals(10, FlipTextureRules.textureFor(dst.flipTex, dst.flip, 0f, dst.flipInterp));
        assertEquals(11, FlipTextureRules.textureFor(dst.flipTex, dst.flip, 0.5f, dst.flipInterp));
    }

    @Test
    void absentFlipCopyStaysAbsent() throws Exception {
        MeshGpu src = bareMesh();
        MeshGpu dst = bareMesh();
        CellSceneBuilder.copyFarMaterial(dst, src);
        assertNull(dst.flipTex);
        assertNull(dst.flip);
        assertNull(dst.flipInterp);
        assertEquals(-1, FlipTextureRules.textureFor(dst.flipTex, dst.flip, 1f, dst.flipInterp));
    }

    @Test
    void mixedFlipSourcesDoNotShareSignature() throws Exception {
        MeshGpu plain = bareMesh();
        MeshGpu plainTwin = bareMesh();
        NifFile.FlipControllerStub f = flip(0.5f, 0f, 10f, 0x8);
        MeshGpu flipping = flippingMesh(new int[] {10, 11}, f, null);
        // Same animation, distinct instances/arrays: must still merge.
        MeshGpu flippingTwin = flippingMesh(new int[] {10, 11}, flip(0.5f, 0f, 10f, 0x8), null);
        MeshGpu otherTex = flippingMesh(new int[] {10, 12}, f, null);
        MeshGpu otherDelta = flippingMesh(new int[] {10, 11}, flip(1f, 0f, 10f, 0x8), null);

        String plainSig = CellSceneBuilder.farSignature(plain);
        String flipSig = CellSceneBuilder.farSignature(flipping);
        assertEquals(plainSig, CellSceneBuilder.farSignature(plainTwin));
        assertEquals(flipSig, CellSceneBuilder.farSignature(flippingTwin));
        assertNotEquals(plainSig, flipSig);
        assertNotEquals(flipSig, CellSceneBuilder.farSignature(otherTex));
        assertNotEquals(flipSig, CellSceneBuilder.farSignature(otherDelta));
    }

    @Test
    void partialFlipSharesAbsentToken() {
        NifFile.FlipControllerStub f = flip(0.5f, 0f, 10f, 0x8);
        String absent = CellSceneBuilder.flipSignature(null, null, null);
        assertEquals(absent, CellSceneBuilder.flipSignature(null, f, null));
        assertEquals(absent, CellSceneBuilder.flipSignature(new int[0], f, null));
        assertEquals(absent, CellSceneBuilder.flipSignature(new int[] {10, 11}, null, null));
    }

    @Test
    void interpIdentitySegregates() {
        int[] tex = {10, 11};
        NifFile.FlipControllerStub f = flip(0f, 0f, 10f, 0x8);
        NifKeyMap interp = new NifKeyMap();
        String withInterp = CellSceneBuilder.flipSignature(tex, f, interp);
        assertEquals(withInterp, CellSceneBuilder.flipSignature(tex, f, interp));
        assertNotEquals(withInterp, CellSceneBuilder.flipSignature(tex, f, new NifKeyMap()));
        assertNotEquals(withInterp, CellSceneBuilder.flipSignature(tex, f, null));
    }
}
