package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.utils.BufferUtils;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.IntBuffer;

/**
 * Asks the GPU what fraction of the sun disc quad survives the depth
 * test against the world already drawn. The answer arrives a few
 * frames later, smoothed like upstream, and is consumed through
 * {@link #pollRatio()}.
 *
 * <p>Two queries per frame, mirroring upstream
 * {@code OcclusionCallback::getVisibleRatio}
 * (apps/openmw/mwrender/skyutil.cpp:136-158 @ f4bec41): a
 * {@code GL_SAMPLES_PASSED} query over the sun quad with the depth
 * test on counts the visible samples, and the same quad with the
 * depth test off counts every rasterized sample; the ratio is
 * visible over total (skyutil.cpp:138-143). Upstream builds the pair
 * in the {@code Sun} constructor (skyutil.cpp:689-690 @ f4bec41) with
 * the depth states from {@code createOcclusionQueryNode}
 * (skyutil.cpp:770-786 @ f4bec41). A single any-samples query like
 * {@link WaterOcclusion} would only answer visible-or-not, which
 * cannot drive the graduated glare and flash fades
 * (skyutil.cpp:180-225 and 260-268 @ f4bec41), so both counts are
 * queried here.
 *
 * <p>Fail-open throughout: with no GL, no GL 3.3, or a driver without
 * occlusion queries, {@link #supported()} is false,
 * {@link #beginFrame(float[])} and {@link #beginTotalFrame()} return
 * false, and {@link #pollRatio()} returns 1 so the sunglare behaves
 * unoccluded. No method throws.
 *
 * <p>Integrator wiring (ForwardRenderer, mirroring its water query):
 * call {@link #init()} once, {@link #advanceFrame(float)} and
 * {@link #pollRatio()} once per frame, and after the opaque world is
 * drawn but before the sky pass, draw the sun quad twice between
 * {@link #beginFrame(float[])} / {@link #endFrameVisible()} and
 * {@link #beginTotalFrame()} / {@link #endTotalFrame()} — colour and
 * depth writes off both times, depth test GEQUAL for the visible
 * pass (upstream forces the query depth to the far value,
 * skyutil.cpp:773-781 @ f4bec41) and depth test off for the total
 * pass (skyutil.cpp:783-786 @ f4bec41). {@link SkySun} supplies the
 * quad corners.
 */
public final class SunVisibility {
    /** GL 3.3 {@code GL_SAMPLES_PASSED}: fragments that passed the depth test. */
    private static final int GL_SAMPLES_PASSED = 0x8914;
    private static final int SLOTS = 4;
    /** Do not touch a query younger than this. Polling a fresh one can stall. */
    private static final int MIN_AGE = 3;
    /** A query still pending this long is discarded so it cannot block a later one. */
    private static final int DROP_AGE = 8;

    private static final int FREE = 0;
    private static final int VIS_OPEN = 1;
    private static final int VIS_DONE = 2;
    private static final int TOT_OPEN = 3;
    private static final int COMPLETE = 4;

    private final int[] visIds = new int[SLOTS];
    private final int[] totIds = new int[SLOTS];
    private final int[] stage = new int[SLOTS];
    private final int[] serial = new int[SLOTS];
    private final float[] corners = new float[12];
    private MethodHandle queryUi;
    private int frame;
    private float lastDt = 1f / 60f;
    private float lastRatio = 1f;
    private int openVis = -1;
    private int openTot = -1;
    private int awaitTotal = -1;
    private boolean hasCorners;
    private boolean failed;

    public void init() {
        try {
            if (Gdx.gl30 == null || Gdx.graphics == null) {
                return;
            }
            drainErrors();
            GLVersion ver = Gdx.graphics.getGLVersion();
            if (ver == null || !ver.isVersionEqualToOrHigher(3, 3)) {
                return;
            }
            try {
                queryUi = MethodHandles.publicLookup().findStatic(
                    Class.forName("org.lwjgl.opengl.GL15"),
                    "glGetQueryObjectui",
                    MethodType.methodType(int.class, int.class, int.class));
            } catch (ReflectiveOperationException e) {
                log("sun occlusion queries unavailable");
                return;
            }
            if (!probe()) {
                return;
            }
            IntBuffer idsBuf = BufferUtils.newIntBuffer(SLOTS * 2);
            Gdx.gl30.glGenQueries(SLOTS * 2, idsBuf);
            for (int i = 0; i < SLOTS; i++) {
                visIds[i] = idsBuf.get(i * 2);
                totIds[i] = idsBuf.get(i * 2 + 1);
            }
            if (Gdx.gl != null && Gdx.gl.glGetError() != GL20.GL_NO_ERROR) {
                drainErrors();
                dispose();
                log("sun occlusion queries unavailable");
            }
        } catch (Throwable t) {
            failed = true;
            log("sun occlusion queries unavailable");
        }
    }

    public boolean supported() {
        return !failed && queryUi != null && visIds[0] != 0 && totIds[0] != 0;
    }

    public void advanceFrame() {
        frame++;
    }

    /** Frame tick carrying the real frame seconds for the upstream smoothing rate. */
    public void advanceFrame(float dtSeconds) {
        frame++;
        if (dtSeconds > 0f && !Float.isNaN(dtSeconds) && !Float.isInfinite(dtSeconds)) {
            lastDt = dtSeconds;
        }
    }

    /**
     * The newest completed visible ratio, rate-limited toward each new
     * raw ratio by {@code dt * 10} like upstream
     * (skyutil.cpp:145-158 @ f4bec41). Returns 1 when queries are
     * unsupported or nothing has completed yet, so the glare behaves
     * unoccluded (fail-open). A completed pair whose total is 0
     * (sun off-screen) reads as ratio 0, as upstream does
     * (skyutil.cpp:141-143 @ f4bec41).
     */
    public float pollRatio() {
        if (!supported()) {
            return 1f;
        }
        float newest = Float.NaN;
        int newestSerial = Integer.MIN_VALUE;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (stage[slot] == VIS_DONE && frame - serial[slot] >= DROP_AGE) {
                // The total pass never came; free the slot for reuse.
                retire(slot, true);
                continue;
            }
            if (stage[slot] != COMPLETE) {
                continue;
            }
            int age = frame - serial[slot];
            if (age < MIN_AGE) {
                continue;
            }
            if (!available(visIds[slot]) || !available(totIds[slot])) {
                if (age >= DROP_AGE) {
                    retire(slot, false);
                }
                continue;
            }
            int visible = read(visIds[slot]);
            int total = read(totIds[slot]);
            stage[slot] = FREE;
            if (serial[slot] >= newestSerial) {
                newestSerial = serial[slot];
                newest = total > 0 ? (float) visible / (float) total : 0f;
            }
        }
        if (failed || Float.isNaN(newest)) {
            return failed ? 1f : lastRatio;
        }
        if (newest < 0f) {
            newest = 0f;
        } else if (newest > 1f) {
            newest = 1f;
        }
        float change = lastDt * 10f;
        if (newest > lastRatio) {
            newest = Math.min(newest, lastRatio + change);
        } else {
            newest = Math.max(newest, lastRatio - change);
        }
        lastRatio = newest;
        return lastRatio;
    }

    /**
     * Opens the visible-samples query on the next free slot. True
     * when the caller should draw the sun quad (colour and depth
     * writes off, depth test on), then call {@link #endFrameVisible()}.
     * {@code quadWorldCorners} holds the quad's four corners as x,y,z
     * triples (see {@link #quadCorners}); a copy is kept for
     * {@link #frameCorners(float[])} so the world draw and the total
     * draw use the same geometry the query measured.
     */
    public boolean beginFrame(float[] quadWorldCorners) {
        if (!supported() || quadWorldCorners == null || quadWorldCorners.length < 12
                || openVis >= 0) {
            return false;
        }
        int slot = -1;
        for (int i = 0; i < SLOTS; i++) {
            if (stage[i] == FREE && visIds[i] != 0) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            return false;
        }
        try {
            Gdx.gl30.glBeginQuery(GL_SAMPLES_PASSED, visIds[slot]);
        } catch (Throwable t) {
            failed = true;
            log("sun occlusion queries stopped");
            return false;
        }
        System.arraycopy(quadWorldCorners, 0, corners, 0, 12);
        hasCorners = true;
        stage[slot] = VIS_OPEN;
        openVis = slot;
        return true;
    }

    /** Ends the visible query opened by {@link #beginFrame(float[])}. */
    public void endFrameVisible() {
        if (openVis < 0 || !supported()) {
            openVis = -1;
            return;
        }
        try {
            Gdx.gl30.glEndQuery(GL_SAMPLES_PASSED);
        } catch (Throwable t) {
            failed = true;
            log("sun occlusion queries stopped");
        }
        stage[openVis] = VIS_DONE;
        serial[openVis] = frame;
        awaitTotal = openVis;
        openVis = -1;
    }

    /**
     * Opens the total-samples query for the slot the visible pass
     * just finished. True when the caller should draw the same quad
     * again with the depth test off, then call
     * {@link #endTotalFrame()}.
     */
    public boolean beginTotalFrame() {
        if (!supported() || openTot >= 0 || awaitTotal < 0
                || stage[awaitTotal] != VIS_DONE) {
            return false;
        }
        try {
            Gdx.gl30.glBeginQuery(GL_SAMPLES_PASSED, totIds[awaitTotal]);
        } catch (Throwable t) {
            failed = true;
            log("sun occlusion queries stopped");
            return false;
        }
        stage[awaitTotal] = TOT_OPEN;
        openTot = awaitTotal;
        awaitTotal = -1;
        return true;
    }

    /** Ends the total query opened by {@link #beginTotalFrame()}. */
    public void endTotalFrame() {
        if (openTot < 0 || !supported()) {
            openTot = -1;
            return;
        }
        try {
            Gdx.gl30.glEndQuery(GL_SAMPLES_PASSED);
        } catch (Throwable t) {
            failed = true;
            log("sun occlusion queries stopped");
        }
        stage[openTot] = COMPLETE;
        openTot = -1;
    }

    /** Copy of the corners from the latest {@link #beginFrame(float[])}; false when none yet. */
    public boolean frameCorners(float[] out) {
        if (!hasCorners || out == null || out.length < 12) {
            return false;
        }
        System.arraycopy(corners, 0, out, 0, 12);
        return true;
    }

    /** Sun quad corners from centre, billboard right/up axes, and half size. */
    public static void quadCorners(float cx, float cy, float cz,
            float rx, float ry, float rz,
            float ux, float uy, float uz,
            float halfSize, float[] out) {
        if (out == null || out.length < 12) {
            return;
        }
        corner(out, 0, cx, cy, cz, rx, ry, rz, ux, uy, uz, -halfSize, -halfSize);
        corner(out, 1, cx, cy, cz, rx, ry, rz, ux, uy, uz, -halfSize, halfSize);
        corner(out, 2, cx, cy, cz, rx, ry, rz, ux, uy, uz, halfSize, halfSize);
        corner(out, 3, cx, cy, cz, rx, ry, rz, ux, uy, uz, halfSize, -halfSize);
    }

    private static void corner(float[] out, int i, float cx, float cy, float cz,
            float rx, float ry, float rz, float ux, float uy, float uz,
            float alongRight, float alongUp) {
        int o = i * 3;
        out[o] = cx + rx * alongRight + ux * alongUp;
        out[o + 1] = cy + ry * alongRight + uy * alongUp;
        out[o + 2] = cz + rz * alongRight + uz * alongUp;
    }

    public void dispose() {
        try {
            if (Gdx.gl30 != null) {
                IntBuffer idsBuf = BufferUtils.newIntBuffer(SLOTS * 2);
                int n = 0;
                for (int i = 0; i < SLOTS; i++) {
                    if (visIds[i] != 0) {
                        idsBuf.put(visIds[i]);
                        n++;
                    }
                    if (totIds[i] != 0) {
                        idsBuf.put(totIds[i]);
                        n++;
                    }
                }
                if (n > 0) {
                    idsBuf.flip();
                    Gdx.gl30.glDeleteQueries(n, idsBuf);
                }
            }
        } catch (Throwable t) {
            // Disposal must stay silent on a dead context; slots reset below.
        }
        for (int i = 0; i < SLOTS; i++) {
            visIds[i] = 0;
            totIds[i] = 0;
            stage[i] = FREE;
        }
        openVis = -1;
        openTot = -1;
        awaitTotal = -1;
        queryUi = null;
    }

    /** Empty begin/end. False leaves the object unsupported. Does not read the result. */
    private boolean probe() {
        IntBuffer one = BufferUtils.newIntBuffer(1);
        Gdx.gl30.glGenQueries(1, one);
        int id = one.get(0);
        if (id == 0) {
            return false;
        }
        drainErrors();
        Gdx.gl30.glBeginQuery(GL_SAMPLES_PASSED, id);
        Gdx.gl30.glEndQuery(GL_SAMPLES_PASSED);
        int err = Gdx.gl != null ? Gdx.gl.glGetError() : GL20.GL_NO_ERROR;
        one.position(0);
        one.limit(1);
        one.put(0, id);
        one.position(0);
        Gdx.gl30.glDeleteQueries(1, one);
        drainErrors();
        return err == GL20.GL_NO_ERROR;
    }

    private boolean available(int id) {
        if (failed) {
            return false;
        }
        try {
            return (int) queryUi.invokeExact(id, GL30.GL_QUERY_RESULT_AVAILABLE) != 0;
        } catch (Throwable t) {
            failed = true;
            log("sun occlusion queries stopped");
            return false;
        }
    }

    private int read(int id) {
        try {
            return (int) queryUi.invokeExact(id, GL30.GL_QUERY_RESULT);
        } catch (Throwable t) {
            failed = true;
            log("sun occlusion queries stopped");
            return 0;
        }
    }

    /**
     * Forget a pair that never completed. {@code visibleOnly} frees a
     * slot whose total pass never ran; a new id so the slot can be
     * used again, as in {@link WaterOcclusion}.
     */
    private void retire(int slot, boolean visibleOnly) {
        stage[slot] = FREE;
        if (awaitTotal == slot) {
            awaitTotal = -1;
        }
        if (Gdx.gl30 == null) {
            return;
        }
        try {
            retireId(slot, true);
            if (!visibleOnly) {
                retireId(slot, false);
            }
        } catch (Throwable t) {
            log("sun occlusion queries stopped");
        }
    }

    private void retireId(int slot, boolean visible) {
        int old = visible ? visIds[slot] : totIds[slot];
        if (old == 0) {
            return;
        }
        if (visible) {
            visIds[slot] = 0;
        } else {
            totIds[slot] = 0;
        }
        IntBuffer one = BufferUtils.newIntBuffer(1);
        one.put(0, old);
        one.position(0);
        Gdx.gl30.glDeleteQueries(1, one);
        one.position(0);
        Gdx.gl30.glGenQueries(1, one);
        int fresh = one.get(0);
        if (visible) {
            visIds[slot] = fresh;
        } else {
            totIds[slot] = fresh;
        }
    }

    private static void drainErrors() {
        if (Gdx.gl == null) {
            return;
        }
        for (int i = 0; i < 8; i++) {
            if (Gdx.gl.glGetError() == GL20.GL_NO_ERROR) {
                return;
            }
        }
    }

    private static void log(String message) {
        try {
            if (Gdx.app != null) {
                Gdx.app.log("SunVisibility", message);
            }
        } catch (Throwable t) {
            // Logging must never break the fail-open path.
        }
    }
}
