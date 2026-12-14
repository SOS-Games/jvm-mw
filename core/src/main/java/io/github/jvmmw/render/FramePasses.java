package io.github.jvmmw.render;

import io.github.sosgames.engine.threed.RenderOrdering;
import io.github.sosgames.engine.threed.RenderPass;
import io.github.sosgames.engine.threed.RenderPipeline;

/**
 * The frame as ordered engine-3d passes, in draw order. Terrain, opaque, and
 * alpha passes select from the flat render list by material bucket (the mesh
 * pass the walk assigned). Sky, water, the refraction copy, and the shadow
 * depth pass draw no flat items through this list, so their passes record the
 * order and target only; the drawing code stays in {@link ForwardRenderer}.
 *
 * Sorting matches what the renderer did before the list existed. Land and
 * opaque draw front-to-back, with cutout (alpha-tested, non-terrain) meshes
 * after solids in the opaque bucket, ties in walk order. Alpha draws in walk
 * order with no distance sort, exactly as the old alpha list did. Do not
 * "fix" alpha to back-to-front here without checking the frame in-game:
 * blend order is visible.
 */
public final class FramePasses {
    /** Material buckets in the flat list: the mesh pass from the walk. */
    public static final int BUCKET_OPAQUE = 0;
    public static final int BUCKET_TERRAIN = 1;
    public static final int BUCKET_ALPHA = 2;

    /** Indexes into the pipeline from {@link #create}. */
    public static final int SHADOW = 0;
    public static final int REFLECTION_SKY = 1;
    public static final int REFLECTION_TERRAIN = 2;
    public static final int REFLECTION_OPAQUE = 3;
    public static final int SKY = 4;
    public static final int TERRAIN = 5;
    public static final int OPAQUE = 6;
    public static final int REFRACTION = 7;
    public static final int WATER = 8;
    public static final int ALPHA = 9;

    /** Cutout shader id 1 draws after solid shader id 0, then nearer first, then walk order. */
    public static final RenderOrdering FRONT_TO_BACK = (list, a, b) -> {
        int byShader = Integer.compare(list.shader(a), list.shader(b));
        if (byShader != 0) {
            return byShader;
        }
        int byDepth = Float.compare(list.depth(a), list.depth(b));
        return byDepth != 0 ? byDepth : Integer.compare(a, b);
    };

    /** Walk order, no distance sort. This is the old alpha bucket. */
    public static final RenderOrdering WALK_ORDER = (list, a, b) -> Integer.compare(a, b);

    private FramePasses() {
    }

    public static RenderPipeline create() {
        return new RenderPipeline()
                .add(RenderPass.named("shadow").target("shadow").shader("depth").build())
                .add(RenderPass.named("reflection-sky").target("reflection").shader("sky").build())
                .add(bucket("reflection-terrain", "reflection", BUCKET_TERRAIN))
                .add(bucket("reflection-opaque", "reflection", BUCKET_OPAQUE))
                .add(RenderPass.named("sky").target("screen").shader("sky").build())
                .add(bucket("terrain", "screen", BUCKET_TERRAIN))
                .add(bucket("opaque", "screen", BUCKET_OPAQUE))
                .add(RenderPass.named("rtt-refraction").target("refraction").build())
                .add(RenderPass.named("water").target("screen").shader("water").build())
                .add(RenderPass.named("alpha").target("screen").shader("world")
                        .material(BUCKET_ALPHA)
                        .filter((list, index) -> list.material(index) == BUCKET_ALPHA)
                        .ordering(WALK_ORDER)
                        .build());
    }

    private static RenderPass bucket(String name, String target, int bucket) {
        return RenderPass.named(name).target(target).shader("world")
                .material(bucket)
                .filter((list, index) -> list.material(index) == bucket)
                .ordering(FRONT_TO_BACK)
                .build();
    }
}
