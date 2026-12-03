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
 * Asks the GPU whether the water plane is in front of the land already drawn.
 * The answer arrives a few frames later. Reading it early can stall the
 * picture, so a query is touched only once it is old enough and the driver
 * says the result is ready. If the driver has no occlusion query, the caller
 * keeps the mirror whenever the plane is inside the camera.
 */
public final class WaterOcclusion {
    /** GL 3.3. True when any sample of the quad passed the depth test. */
    private static final int GL_ANY_SAMPLES_PASSED = 0x8C2F;
    /** GL 4.3. Same answer, allowed to say yes when the quad is only nearly visible. */
    private static final int GL_ANY_SAMPLES_PASSED_CONSERVATIVE = 0x8D6A;
    private static final int SLOTS = 4;
    /** Do not touch a query younger than this. Polling a fresh one can stall. */
    private static final int MIN_AGE = 3;
    /** A query still pending this long is discarded so it cannot block a later one. */
    private static final int DROP_AGE = 8;

    public enum Result {
        NONE, VISIBLE, HIDDEN
    }

    private final int[] ids = new int[SLOTS];
    private final boolean[] live = new boolean[SLOTS];
    private final int[] serial = new int[SLOTS];
    private MethodHandle queryUi;
    private int target;
    private int frame;
    private int open = -1;
    private boolean failed;

    public void init() {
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
            Gdx.app.log("WaterOcclusion", "occlusion queries unavailable");
            return;
        }
        int chosen = ver.isVersionEqualToOrHigher(4, 3)
            ? GL_ANY_SAMPLES_PASSED_CONSERVATIVE : GL_ANY_SAMPLES_PASSED;
        if (!probe(chosen) && chosen != GL_ANY_SAMPLES_PASSED && probe(GL_ANY_SAMPLES_PASSED)) {
            chosen = GL_ANY_SAMPLES_PASSED;
        } else if (target == 0) {
            return;
        }
        target = chosen;
        IntBuffer idsBuf = BufferUtils.newIntBuffer(SLOTS);
        Gdx.gl30.glGenQueries(SLOTS, idsBuf);
        for (int i = 0; i < SLOTS; i++) {
            ids[i] = idsBuf.get(i);
        }
        if (Gdx.gl.glGetError() != GL20.GL_NO_ERROR) {
            drainErrors();
            dispose();
            target = 0;
            Gdx.app.log("WaterOcclusion", "occlusion queries unavailable");
        }
    }

    public boolean supported() {
        return target != 0 && !failed && queryUi != null;
    }

    public void advanceFrame() {
        frame++;
    }

    /**
     * The newest result that is safe to read. Older ready slots are consumed
     * too, so the ring does not fill up. NONE means nothing was ready.
     */
    public Result poll() {
        if (!supported()) {
            return Result.NONE;
        }
        Result newest = Result.NONE;
        int newestSerial = Integer.MIN_VALUE;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (!live[slot]) {
                continue;
            }
            int age = frame - serial[slot];
            if (age < MIN_AGE) {
                continue;
            }
            if (!available(ids[slot])) {
                if (age >= DROP_AGE) {
                    retire(slot);
                }
                continue;
            }
            int passed = read(ids[slot]);
            live[slot] = false;
            if (serial[slot] >= newestSerial) {
                newestSerial = serial[slot];
                newest = passed != 0 ? Result.VISIBLE : Result.HIDDEN;
            }
        }
        return newest;
    }

    /** True when the caller should draw the water quad, then call {@link #end()}. */
    public boolean begin() {
        if (!supported() || open >= 0) {
            return false;
        }
        int slot = -1;
        for (int i = 0; i < SLOTS; i++) {
            if (!live[i] && ids[i] != 0) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            return false;
        }
        Gdx.gl30.glBeginQuery(target, ids[slot]);
        open = slot;
        return true;
    }

    public void end() {
        if (open < 0) {
            return;
        }
        Gdx.gl30.glEndQuery(target);
        live[open] = true;
        serial[open] = frame;
        open = -1;
    }

    public void dispose() {
        if (Gdx.gl30 == null) {
            target = 0;
            return;
        }
        IntBuffer idsBuf = BufferUtils.newIntBuffer(SLOTS);
        int n = 0;
        for (int id : ids) {
            if (id != 0) {
                idsBuf.put(id);
                n++;
            }
        }
        if (n > 0) {
            idsBuf.flip();
            Gdx.gl30.glDeleteQueries(n, idsBuf);
        }
        for (int i = 0; i < SLOTS; i++) {
            ids[i] = 0;
            live[i] = false;
        }
        target = 0;
        open = -1;
    }

    /** Empty begin/end. A failure leaves {@link #target} at 0. Does not read the result. */
    private boolean probe(int queryTarget) {
        IntBuffer one = BufferUtils.newIntBuffer(1);
        Gdx.gl30.glGenQueries(1, one);
        int id = one.get(0);
        if (id == 0) {
            return false;
        }
        drainErrors();
        Gdx.gl30.glBeginQuery(queryTarget, id);
        Gdx.gl30.glEndQuery(queryTarget);
        int err = Gdx.gl.glGetError();
        one.position(0);
        one.limit(1);
        one.put(0, id);
        one.position(0);
        Gdx.gl30.glDeleteQueries(1, one);
        drainErrors();
        if (err != GL20.GL_NO_ERROR) {
            return false;
        }
        target = queryTarget;
        return true;
    }

    private boolean available(int id) {
        if (failed) {
            return false;
        }
        try {
            return (int) queryUi.invokeExact(id, GL30.GL_QUERY_RESULT_AVAILABLE) != 0;
        } catch (Throwable t) {
            failed = true;
            Gdx.app.log("WaterOcclusion", "occlusion queries stopped");
            return false;
        }
    }

    private int read(int id) {
        try {
            return (int) queryUi.invokeExact(id, GL30.GL_QUERY_RESULT);
        } catch (Throwable t) {
            failed = true;
            Gdx.app.log("WaterOcclusion", "occlusion queries stopped");
            return 0;
        }
    }

    /** Forget a query that never became ready. A new id so the slot can be used again. */
    private void retire(int slot) {
        int old = ids[slot];
        live[slot] = false;
        ids[slot] = 0;
        if (old == 0 || Gdx.gl30 == null) {
            return;
        }
        IntBuffer one = BufferUtils.newIntBuffer(1);
        one.put(0, old);
        one.position(0);
        Gdx.gl30.glDeleteQueries(1, one);
        one.position(0);
        Gdx.gl30.glGenQueries(1, one);
        ids[slot] = one.get(0);
    }

    private static void drainErrors() {
        for (int i = 0; i < 8; i++) {
            if (Gdx.gl.glGetError() == GL20.GL_NO_ERROR) {
                return;
            }
        }
    }
}
