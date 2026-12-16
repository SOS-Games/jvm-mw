/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import io.github.jvmmw.nif.NifFile;
import io.github.sosgames.engine.gl.GlStateCache;
import io.github.jvmmw.resource.DdsTexture;
import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared GPU copies of textures and static meshes, keyed by file path.
 * They live for the whole process — swapping cells must not delete them.
 * Skinned copies and land blend maps are per-cell and do go away.
 *
 * A worker may publish a parsed .nif or a decoded .dds. Creating the
 * GL texture or the mesh template stays on the thread that calls
 * texture / meshTemplate, which is the main thread.
 */
public final class GpuCache {
    private GpuCache() {
    }

    private static final DdsTexture.Cpu MISSING = new DdsTexture.Cpu(0, 0, 0, false, 0, 0, java.util.List.of());
    private static final Map<String, DdsTexture> textures = new ConcurrentHashMap<>();
    private static final Map<String, DdsTexture.Cpu> decoded = new ConcurrentHashMap<>();
    private static final Map<String, NifFile> parsed = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Object> parseLocks = new ConcurrentHashMap<>();
    private static final Map<String, NifSceneBuilder> nifs = new ConcurrentHashMap<>();
    private static final Map<String, SceneNode> meshTemplates = new ConcurrentHashMap<>();
    private static final Map<String, SceneNode> boneTemplates = new ConcurrentHashMap<>();
    private static int whiteTex;
    /** Upload-time filter/wrap memory for the white texture. Invalidated when it is deleted. */
    private static final GlStateCache UPLOAD_CACHE = new GlStateCache(1);

    /**
     * Shared bind-time state cache. The renderer binds through this one cache,
     * so every texture deletion must forget its id here first (see
     * {@link GlStateCache#forgetTexture}) or a recycled id can skip setup.
     */
    public static final GlStateCache TEXTURE_CACHE = new GlStateCache(5);

    public static int texGpu() {
        return textures.size();
    }

    public static int nifGpu() {
        return meshTemplates.size();
    }

    public static int whiteId() {
        if (whiteTex != 0) {
            return whiteTex;
        }
        whiteTex = Gdx.gl.glGenTexture();
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, whiteTex);
        java.nio.ByteBuffer px = java.nio.ByteBuffer.allocateDirect(4);
        px.put((byte) -1).put((byte) -1).put((byte) -1).put((byte) -1).flip();
        Gdx.gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL20.GL_RGBA, 1, 1, 0, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, px);
        if (UPLOAD_CACHE.setTextureFilter(whiteTex, GL20.GL_NEAREST, GL20.GL_NEAREST)) {
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_NEAREST);
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);
        }
        if (UPLOAD_CACHE.setTextureWrap(whiteTex, GL20.GL_REPEAT, GL20.GL_REPEAT)) {
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_REPEAT);
            Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_REPEAT);
        }
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
        return whiteTex;
    }

    /** True when a worker (or an earlier load) has already parsed this file. */
    public static boolean isParsed(String vfs) {
        if (vfs == null || vfs.isEmpty()) {
            return true;
        }
        String key = TexturePaths.normalizeMeshPath(vfs);
        return parsed.containsKey(key) || nifs.containsKey(key);
    }

    /** Hand a parsed file to the cache. The worker calls this; no GL. */
    public static void publishNif(String vfs, NifFile file) {
        if (vfs == null || vfs.isEmpty() || file == null) {
            return;
        }
        parsed.putIfAbsent(TexturePaths.normalizeMeshPath(vfs), file);
    }

    /** Decode a texture on a worker. Upload happens later on the main thread. */
    public static void prefetchTexture(String vfs) {
        if (vfs == null || vfs.isEmpty() || textures.containsKey(vfs) || decoded.containsKey(vfs)) {
            return;
        }
        Object lock = parseLocks.computeIfAbsent("tex:" + vfs, k -> new Object());
        synchronized (lock) {
            if (textures.containsKey(vfs) || decoded.containsKey(vfs)) {
                return;
            }
            try {
                decoded.put(vfs, DdsTexture.decode(TestData.readBytes(vfs), vfs));
            } catch (Exception e) {
                decoded.put(vfs, MISSING);
            }
        }
    }

    public static DdsTexture texture(String vfs) {
        if (vfs == null || vfs.isEmpty()) {
            return null;
        }
        DdsTexture hit = textures.get(vfs);
        if (hit != null) {
            return hit;
        }
        try {
            DdsTexture.Cpu cpu = decoded.get(vfs);
            if (cpu == MISSING) {
                return null;
            }
            if (cpu == null) {
                cpu = DdsTexture.decode(TestData.readBytes(vfs), vfs);
                decoded.put(vfs, cpu);
            }
            if (cpu.width <= 0 || cpu.levels.isEmpty()) {
                return null;
            }
            DdsTexture dds = DdsTexture.upload(cpu);
            textures.put(vfs, dds);
            return dds;
        } catch (Exception e) {
            Gdx.app.error("GpuCache", "Texture failed: " + vfs + " " + e.getMessage());
            decoded.put(vfs, MISSING);
            return null;
        }
    }

    /** Parsed file, reading it if a worker has not published it yet. No GL. One parse per path. */
    public static NifFile nifFile(String vfs) throws Exception {
        String key = TexturePaths.normalizeMeshPath(vfs);
        NifFile hit = parsed.get(key);
        if (hit != null) {
            return hit;
        }
        Object lock = parseLocks.computeIfAbsent(key, k -> new Object());
        synchronized (lock) {
            hit = parsed.get(key);
            if (hit != null) {
                return hit;
            }
            NifFile file = NifFile.parse(TestData.readBytes(key), key);
            NifFile prev = parsed.putIfAbsent(key, file);
            return prev != null ? prev : file;
        }
    }

    public static NifSceneBuilder nif(String vfs) throws Exception {
        String key = TexturePaths.normalizeMeshPath(vfs);
        NifSceneBuilder hit = nifs.get(key);
        if (hit != null) {
            return hit;
        }
        NifFile file = nifFile(key);
        NifSceneBuilder builder = new NifSceneBuilder(file, TestData.testdataRoot(), TestData::vfsExists);
        builder.shared = true;
        NifSceneBuilder prev = nifs.putIfAbsent(key, builder);
        return prev != null ? prev : builder;
    }

    public static SceneNode meshTemplate(String vfs) throws Exception {
        SceneNode hit = meshTemplates.get(vfs);
        if (hit != null) {
            return hit;
        }
        SceneNode template = nif(vfs).build(false);
        meshTemplates.put(vfs, template);
        return template;
    }

    public static SceneNode boneTemplate(String vfs) throws Exception {
        SceneNode hit = boneTemplates.get(vfs);
        if (hit != null) {
            return hit;
        }
        SceneNode template = nif(vfs).buildBones();
        boneTemplates.put(vfs, template);
        return template;
    }

    public static void dispose() {
        for (NifSceneBuilder builder : nifs.values()) {
            builder.dispose();
        }
        nifs.clear();
        parsed.clear();
        meshTemplates.clear();
        boneTemplates.clear();
        for (DdsTexture dds : textures.values()) {
            TEXTURE_CACHE.forgetTexture(dds.textureId);
            dds.dispose();
        }
        textures.clear();
        decoded.clear();
        if (whiteTex != 0) {
            TEXTURE_CACHE.forgetTexture(whiteTex);
            Gdx.gl.glDeleteTexture(whiteTex);
            whiteTex = 0;
            UPLOAD_CACHE.invalidate();
        }
        TEXTURE_CACHE.invalidate();
    }
}
