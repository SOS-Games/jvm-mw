package io.github.jvmmw.debug;

import io.github.jvmmw.render.SceneNode;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Live per-object render-pass tracing for the engine console
 * (render.inspect, render.dumpTargets). ForwardRenderer records the
 * passes that drew meshes under the traced scene node; the console
 * reads the last frame's counts. Bound by JvmMwApp in the viewer;
 * headless the trace stays empty and dump requests queue unused.
 * Pass slots reuse the FramePasses indexes (shadow 0, terrain 5,
 * opaque 6, alpha 9) plus slot 10 for the cutout subset of opaque.
 */
public final class RenderInspectProbe {

    /** FramePasses index of the opaque-cutout subset counter. */
    public static final int CUTOUT = 10;

    public static final int SLOTS = 11;

    /** Slot index to pass name, at FramePasses indexes where they exist. */
    public static final String[] PASS_NAMES = {
        "shadow", "reflection-sky", "reflection-terrain", "reflection-opaque",
        "sky", "terrain", "opaque", "rtt-refraction", "water", "alpha",
        "opaque-cutout"
    };

    /** Render-target PNGs one dump writes, in write order. */
    public static final String[] TARGET_FILES = {
        "target-reflection.png", "target-refraction.png",
        "target-refraction-depth.png", "target-scene.png",
        "target-shadow-depth.png"
    };

    private static volatile SceneNode tracedRoot;
    private static volatile String tracedLabel = "";
    private static volatile long frameStamp;

    private static final int[] draws = new int[SLOTS];
    private static final int[] tris = new int[SLOTS];

    /** Per-draw lines kept for the traced object (last frame). */
    public static final int MAX_EVENTS = 1024;

    private static final List<Event> events = new ArrayList<>();
    private static int droppedEvents;

    /** One recorded draw of the traced object: pass slot plus detail. */
    public record Event(int pass, String node, String detail) {
    }

    private static volatile Function<String, SceneNode> nodeByRefId;
    private static volatile Supplier<SceneNode> crosshairNode;
    private static volatile Supplier<String> crosshairLabel;

    private static final AtomicBoolean dumpRequested = new AtomicBoolean();

    private RenderInspectProbe() {
    }

    public static void bindResolvers(Function<String, SceneNode> byRefId,
                                     Supplier<SceneNode> crosshair,
                                     Supplier<String> crosshairRefId) {
        nodeByRefId = byRefId;
        crosshairNode = crosshair;
        crosshairLabel = crosshairRefId;
    }

    /** Placed node whose refId matches (exact, then substring), or null. */
    public static SceneNode resolveRefId(String refId) {
        Function<String, SceneNode> resolver = nodeByRefId;
        return resolver == null ? null : resolver.apply(refId);
    }

    /** Scene node under the crosshair right now, or null. */
    public static SceneNode resolveCrosshair() {
        Supplier<SceneNode> supplier = crosshairNode;
        return supplier == null ? null : supplier.get();
    }

    public static String resolveCrosshairLabel() {
        Supplier<String> supplier = crosshairLabel;
        String label = supplier == null ? null : supplier.get();
        return label == null ? "" : label;
    }

    public static void trace(SceneNode root, String label) {
        tracedRoot = root;
        tracedLabel = label == null ? "" : label;
    }

    public static void clearTrace() {
        tracedRoot = null;
        tracedLabel = "";
    }

    public static SceneNode tracedRoot() {
        return tracedRoot;
    }

    public static String tracedLabel() {
        return tracedLabel;
    }

    public static boolean tracing() {
        return tracedRoot != null;
    }

    /** Start of a frame: counters and event lines reset, stamp advances. */
    public static void beginFrame() {
        if (tracedRoot == null) {
            return;
        }
        synchronized (draws) {
            java.util.Arrays.fill(draws, 0);
            java.util.Arrays.fill(tris, 0);
            events.clear();
            droppedEvents = 0;
            frameStamp++;
        }
    }

    /** True when the node sits under the traced root (or is the root). */
    public static boolean isTraced(SceneNode node) {
        SceneNode root = tracedRoot;
        if (root == null || node == null) {
            return false;
        }
        for (SceneNode n = node; n != null; n = n.parent) {
            if (n == root) {
                return true;
            }
        }
        return false;
    }

    /**
     * Count one draw and keep its detail line. Callers gate on
     * {@link #isTraced(SceneNode)} so detail text is built only for
     * the traced object.
     */
    public static void recordDrawTraced(int pass, int indexCount, String nodeName, String detail) {
        if (pass < 0 || pass >= SLOTS) {
            return;
        }
        synchronized (draws) {
            draws[pass]++;
            tris[pass] += indexCount / 3;
            if (events.size() < MAX_EVENTS) {
                events.add(new Event(pass, nodeName == null ? "" : nodeName,
                    detail == null ? "" : detail));
            } else {
                droppedEvents++;
            }
        }
    }

    /**
     * One mesh draw in pass slot {@code pass}. Counts only when the
     * mesh's node sits under the traced root. Cheap no-op otherwise.
     */
    public static void record(int pass, int indexCount, SceneNode node) {
        SceneNode root = tracedRoot;
        if (root == null || node == null || pass < 0 || pass >= SLOTS) {
            return;
        }
        for (SceneNode n = node; n != null; n = n.parent) {
            if (n == root) {
                synchronized (draws) {
                    draws[pass]++;
                    tris[pass] += indexCount / 3;
                }
                return;
            }
        }
    }

    public record Snapshot(long frame, int[] draws, int[] tris,
                           List<Event> events, int droppedEvents) {
    }

    public static Snapshot snapshot() {
        synchronized (draws) {
            return new Snapshot(frameStamp, draws.clone(), tris.clone(),
                List.copyOf(events), droppedEvents);
        }
    }

    /** Queue a render-target dump at the end of the next viewer frame. */
    public static void requestDump() {
        dumpRequested.set(true);
    }

    /** True once when a dump was queued since the last frame check. */
    public static boolean consumeDumpRequest() {
        return dumpRequested.getAndSet(false);
    }
}
