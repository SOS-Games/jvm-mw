/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.nif.NifFile;
import io.github.sosgames.engine.gl.GlStateCache;
import io.github.sosgames.engine.gl.DdsImage;
import io.github.sosgames.engine.gl.DdsParser;
import io.github.sosgames.engine.gl.TextureCache;
import io.github.sosgames.engine.gl.TextureProbe;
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

    // Decoded images and uploaded textures live in the engine TextureCache
    // below; this class keeps only the Morrowind path rules around it.
    private static final Map<String, NifFile> parsed = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Object> parseLocks = new ConcurrentHashMap<>();
    private static final Map<String, NifSceneBuilder> nifs = new ConcurrentHashMap<>();
    private static final Map<String, SceneNode> meshTemplates = new ConcurrentHashMap<>();
    private static final Map<String, SceneNode> boneTemplates = new ConcurrentHashMap<>();
    /** Grass instanced batches by caller key (model + tile + submesh); see grassBatch. */
    private static final Map<String, GrassInstancedMesh> grassBatches = new ConcurrentHashMap<>();
    /**
     * Merged-content generation last bound by the app (the
     * {@code ProbeContent.bind} idiom). Recorded only: binding never
     * clears the caches. Every key here is a VFS path and the VFS is
     * built once in fixed config order ({@code TestData.vfs()},
     * BSA + cfg data dirs + extra dirs, later wins), independent of
     * the esm/esp load order, so the bytes behind a path do not
     * change when the load order changes; which path a record selects
     * is re-read from the merged content at build time. Clearing
     * instead would orphan GL handles live scenes still reference.
     * {@link #dispose()} at exit stays the only teardown.
     */
    private static volatile EsmFile contentStamp;

    /** Record the current merged-content generation; clears nothing. */
    public static void bindContent(EsmFile content) {
        contentStamp = content;
    }

    /** The last bound merged content, or null when never bound. */
    public static EsmFile contentStamp() {
        return contentStamp;
    }

    /**
     * True only when bound to a different non-null generation than
     * {@code current}; either side null reads as current (fail-open).
     * Informational until a consumer needs the generation: no cache
     * entry is dropped on a mismatch, per the field note above.
     */
    public static boolean isContentStaleFor(EsmFile current) {
        return contentStamp != null && current != null && contentStamp != current;
    }
    private static int whiteTex;
    /** Upload-time filter/wrap memory for the white texture. Invalidated when it is deleted. */
    private static final GlStateCache UPLOAD_CACHE = new GlStateCache(1);

    /**
     * Shared bind-time state cache. The renderer binds through this one cache,
     * so every texture deletion must forget its id here first (see
     * {@link GlStateCache#forgetTexture}) or a recycled id can skip setup.
     */
    public static final GlStateCache TEXTURE_CACHE = new GlStateCache(5);

    /**
     * Decoded DDS images and uploaded textures by VFS path. Disposal
     * forgets each handle in {@link #TEXTURE_CACHE} before deleting it.
     */
    private static final TextureCache TEXTURES =
        new TextureCache(new LwjglTextureBackend(), TEXTURE_CACHE);

    static {
        TextureProbe.bind(TEXTURES);
    }

    public static int texGpu() {
        return TEXTURES.count();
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
        if (vfs == null || vfs.isEmpty() || TEXTURES.handle(vfs) != 0 || TEXTURES.hasImage(vfs)) {
            return;
        }
        Object lock = parseLocks.computeIfAbsent("tex:" + vfs, k -> new Object());
        synchronized (lock) {
            if (TEXTURES.handle(vfs) != 0 || TEXTURES.hasImage(vfs)) {
                return;
            }
            TEXTURES.image(vfs, () -> decodeQuiet(vfs));
        }
    }

    private static DdsImage decodeQuiet(String vfs) {
        try {
            return DdsParser.parse(TestData.readBytes(vfs), vfs);
        } catch (Exception e) {
            return null;
        }
    }

    /** Uploaded texture id for a VFS path, or 0 when missing or unreadable. */
    public static int texture(String vfs) {
        if (vfs == null || vfs.isEmpty()) {
            return 0;
        }
        try {
            int hit = TEXTURES.handle(vfs);
            if (hit != 0) {
                return hit;
            }
            DdsImage image = TEXTURES.image(vfs, () -> decodeLogged(vfs));
            if (image == null || !image.usable()) {
                return 0;
            }
            return TEXTURES.texture(vfs, image);
        } catch (Exception e) {
            Gdx.app.error("GpuCache", "Texture failed: " + vfs + " " + e.getMessage());
            return 0;
        }
    }

    /**
     * Uploaded texture id for an already-decoded image under a caller
     * key (embedded NIF textures), or 0 when the image is unusable or
     * the upload fails. The first image stored for a key wins.
     */
    public static int textureImage(String key, DdsImage image) {
        if (key == null || key.isEmpty() || image == null || !image.usable()) {
            return 0;
        }
        try {
            int hit = TEXTURES.handle(key);
            if (hit != 0) {
                return hit;
            }
            return TEXTURES.texture(key, image);
        } catch (Exception e) {
            Gdx.app.error("GpuCache", "Embedded texture failed: " + key + " " + e.getMessage());
            return 0;
        }
    }

    private static DdsImage decodeLogged(String vfs) {
        try {
            return DdsParser.parse(TestData.readBytes(vfs), vfs);
        } catch (Exception e) {
            Gdx.app.error("GpuCache", "Texture failed: " + vfs + " " + e.getMessage());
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
        builder.setGpuSkinBonesEnabled(DebugVars.gpuSkinning);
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

    // ---- Grass instanced batches (batch AH W2) ----
    // One uploaded batch per key (caller builds model+tile+submesh keys);
    // first publish wins and the loser batch is disposed, mirroring the
    // nifs/meshTemplates putIfAbsent idiom above. Null when instancing
    // is gated out or upload fails: the caller keeps the merged draw.

    /** Cached instanced batch for key, uploading on first use; null falls back to merged. */
    public static GrassInstancedMesh grassBatch(String key, float[] baseVerts,
            short[] baseIndices, float[] packedInstances) {
        if (key == null || key.isEmpty()) {
            return null;
        }
        GrassInstancedMesh hit = grassBatches.get(key);
        if (hit != null) {
            return hit;
        }
        GrassInstancedMesh batch = GrassInstancedMesh.upload(baseVerts, baseIndices, packedInstances);
        if (batch == null) {
            return null;
        }
        GrassInstancedMesh prev = grassBatches.putIfAbsent(key, batch);
        if (prev != null) {
            batch.dispose();
            return prev;
        }
        return batch;
    }

    /** Cached batch for key without uploading, or null (pure lookup; headless-safe). */
    public static GrassInstancedMesh grassBatch(String key) {
        return key == null ? null : grassBatches.get(key);
    }

    /** Drop and dispose one grass batch (cell unload); missing keys no-op. */
    public static void evictGrassBatch(String key) {
        if (key == null) {
            return;
        }
        GrassInstancedMesh batch = grassBatches.remove(key);
        if (batch != null) {
            batch.dispose();
        }
    }

    /**
     * Drop and dispose every grass batch whose key starts with
     * {@code prefix} (cell unload: batch keys are
     * model|tileKey|submesh|signature, so "model|tileKey|" evicts one
     * tile's batches for that model); returns how many were evicted.
     * Null, empty, or unmatched prefixes evict nothing. Callers keep
     * the trailing "|" so tileKey 1 cannot match tileKey 12.
     */
    public static int evictGrassBatchesWithPrefix(String prefix) {
        if (prefix == null || prefix.isEmpty()) {
            return 0;
        }
        int evicted = 0;
        for (String key : grassBatches.keySet()) {
            if (!key.startsWith(prefix)) {
                continue;
            }
            GrassInstancedMesh batch = grassBatches.remove(key);
            if (batch != null) {
                batch.dispose();
                evicted++;
            }
        }
        return evicted;
    }

    /** Live grass instanced batches held by this cache. */
    public static int grassBatchCount() {
        return grassBatches.size();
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
        for (GrassInstancedMesh batch : grassBatches.values()) {
            batch.dispose();
        }
        grassBatches.clear();
        TEXTURES.disposeAll();
        if (whiteTex != 0) {
            TEXTURE_CACHE.forgetTexture(whiteTex);
            Gdx.gl.glDeleteTexture(whiteTex);
            whiteTex = 0;
            UPLOAD_CACHE.invalidate();
        }
        TEXTURE_CACHE.invalidate();
    }
}
