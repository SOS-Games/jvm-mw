package io.github.jvmmw.nif;

/**
 * Pure upstream body-routing decisions over parsed NIF data, with no
 * GL or Bullet types, so the rules pin headless beside the parser.
 * {@code render/CollisionMesh} collects triangles into the channels
 * these decisions name; body creation (filter groups) lives
 * downstream, mirroring upstream's split between the loader here
 * and {@code PhysicsSystem.addObject} at application time.
 *
 * <p>{@link #resolveVisualCollision} mirrors the pre-Gamebryo branch
 * of {@code handleRoot} in components/nifbullet/bulletnifloader.cpp
 * @ f4bec41. Roots are handled in order (:71-72), NiAVObject roots
 * only (:49-51), and later writes win. Per root, the root's own
 * extra-data chain is scanned in order (:156-179): a string starting
 * with "NC" (case-insensitive prefix, :167) routes to Camera only
 * when a third character exists and is uppercase 'C' (:172, comment
 * :169), else to Default (:176). An empty RootCollisionNode among
 * the root's direct children (:143-150) then overwrites the result
 * to Camera (:182-186). The values are
 * {@code Resource::VisualCollisionType} (resource/bulletshape.hpp:
 * 38-43,63 @ f4bec41); upstream applies them at body creation
 * (apps/openmw/mwphysics/physicssystem.cpp:423-433 @ f4bec41:
 * Default -&gt; CollisionType_VisualOnly, Camera -&gt;
 * CollisionType_CameraOnly; collisiontype.hpp:19-20 @ f4bec41).
 * This parser accepts VER_MW files only, so the Gamebryo BSXFlags
 * branch (:112-135) never applies.
 *
 * <p>{@link #isAvoidNode} mirrors the AvoidNode test at
 * bulletnifloader.cpp:237-239 @ f4bec41: record type RC_AvoidNode
 * (components/nif/niffile.cpp:62 @ f4bec41) marks its whole subtree
 * avoid. Upstream still collects that geometry, into the separate
 * avoid compound (bulletnifloader.cpp:311-325 @ f4bec41,
 * resource/bulletshape.hpp:48 @ f4bec41), which the navigator adds
 * as AreaType_null (components/detournavigator/navigatorimpl.cpp:
 * 54-63 @ f4bec41) instead of the normal collision shape. The flag
 * is sticky down the subtree and never resets.
 */
public final class NifCollisionRouting {

    /** Upstream bulletshape.hpp:38-43 VisualCollisionType @ f4bec41. */
    public enum VisualCollision {
        NONE,
        DEFAULT,
        CAMERA
    }

    private NifCollisionRouting() {
    }

    /**
     * The file's visual collision routing. Last write wins across
     * roots, extras, and the empty-RootCollisionNode overwrite, in
     * upstream handleRoot order. Null and rootless files read NONE.
     */
    public static VisualCollision resolveVisualCollision(NifFile nif) {
        if (nif == null) {
            return VisualCollision.NONE;
        }
        VisualCollision result = VisualCollision.NONE;
        for (int rootIdx : nif.roots) {
            NifRecord rec = nif.get(rootIdx);
            if (!(rec instanceof NiAvObject root)) {
                continue;
            }
            int extra = root.extra;
            while (extra >= 0) {
                NifRecord e = nif.get(extra);
                if (e == null) {
                    break;
                }
                if (e instanceof NiStringExtraData str && str.data != null
                        && str.data.regionMatches(true, 0, "NC", 0, 2)) {
                    // bulletnifloader.cpp:172 @ f4bec41: length > 2
                    // and third char exactly 'C' (uppercase only).
                    result = str.data.length() > 2 && str.data.charAt(2) == 'C'
                        ? VisualCollision.CAMERA
                        : VisualCollision.DEFAULT;
                }
                extra = e.extra;
            }
            if (root instanceof NiNode node) {
                NiNode colNode = firstRootCollisionChild(nif, node);
                if (colNode != null && colNode.children.isEmpty()) {
                    result = VisualCollision.CAMERA;
                }
            }
        }
        return result;
    }

    /**
     * Whether {@code av} is an AvoidNode record (RC_AvoidNode):
     * exact record-name match, null-safe. Its subtree routes to the
     * avoid channel, never the normal collision shape.
     */
    public static boolean isAvoidNode(NiAvObject av) {
        return av != null && "AvoidNode".equals(av.recordName);
    }

    /**
     * Whether {@code av} is a RootCollisionNode (RC_RootCollisionNode).
     * The parser sets {@code rootCollision} from this record type
     * (NifFile.create), so either signal identifies the same nodes
     * in parsed files; hand-built records may carry either.
     */
    public static boolean isRootCollisionNode(NiAvObject av) {
        return av instanceof NiNode node
            && (node.rootCollision || "RootCollisionNode".equals(av.recordName));
    }

    /** First direct child that is a RootCollisionNode, or null. */
    private static NiNode firstRootCollisionChild(NifFile nif, NiNode root) {
        for (int childIdx : root.children) {
            NifRecord child = nif.get(childIdx);
            if (child instanceof NiNode node && isRootCollisionNode(node)) {
                return node;
            }
        }
        return null;
    }
}
