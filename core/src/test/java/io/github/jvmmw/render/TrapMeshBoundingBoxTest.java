package io.github.jvmmw.render;

import io.github.jvmmw.JvmMwApp;
import io.github.jvmmw.nif.NiAvObject;
import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.nif.NifStream;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Batch-next14 slice 2 (Area B) — trap aim from the mesh {@code Bounding Box}
 * halfZ (Option A): {@code NiAvObject} stores the BOX bounding volume,
 * {@code NifFile.findBoundingBoxExtents} mirrors upstream's first-match
 * finder, and {@code JvmMwApp.halfZForAim} scales the mesh halfZ with the
 * decided capsule-64 fallback.
 *
 * <p>Upstream anchors @ f4bec41:
 * // OpenMW components/nif/node.hpp:20-29,56 @ f4bec41 — bound types with
 * BASE_BV = 0xFFFFFFFF default (:56) and BOX_BV = 1 (:24); the box holds
 * center, axes, extents (:31-36).
 * // OpenMW components/nif/node.cpp:88-93 @ f4bec41 — BOX_BV reads center,
 * then axes, then extents (the 60-byte layout the parser must consume
 * byte-identically).
 * // OpenMW components/nifbullet/bulletnifloader.cpp:60-62 @ f4bec41 —
 * roots are walked in order and the loop breaks on the first find.
 * // OpenMW components/nifbullet/bulletnifloader.cpp:84-107 @ f4bec41 —
 * the first node named "Bounding Box" (case-insensitive) stops the search:
 * valid only as BOX_BV with every extent &gt; 0, an invalid match still
 * stops (warns, returns true); recursing happens only through NiNode
 * children, in order.
 * // OpenMW apps/openmw/mwmechanics/spellcasting.cpp:131-132 @ f4bec41 —
 * the bolt aims at feet + getHalfExtents(target).z for actor targets.
 * // OpenMW apps/openmw/mwphysics/actor.cpp:28-29,250-257 @ f4bec41 —
 * collision extents come from the shape's collision box, scaled by the
 * CellRef scale.
 * // OpenMW apps/openmw/mwclass/npc.cpp:1139-1141 @ f4bec41 — collision
 * meshes are not scaled by race height, so the aim quantity excludes it.
 *
 * <p>Java bodies today (pre-edit): {@code nif/NiAvObject.java:15-22} stores
 * no bounds; {@code nif/NifFile.java:350-352} reads the bounding volume
 * only when the bool is set and discards it ({@code readBoundingVolume}
 * case 1 is {@code skip(12 + 36 + 12)} at {@code :371});
 * {@code JvmMwApp.java:448-449} hardcodes {@code BulletWorld.HEIGHT * 0.5f}
 * (128 * 0.5 = 64, {@code render/BulletWorld.java:53}) into
 * {@code trapAimPointGl} ({@code JvmMwApp.java:385-388}).
 *
 * <p>Parent wiring under test (post-edit APIs, compile failure until it
 * lands is expected): {@code NiAvObject.boundsType} (default
 * {@code 0xFFFFFFFF}), {@code boxCenter}, {@code boxExtents};
 * {@code NifFile.findBoundingBoxExtents(NifFile)} next to {@code get()}
 * ({@code nif/NifFile.java:58}), first hit wins over {@code roots}
 * ({@code :18-19}), clone returned;
 * {@code JvmMwApp.halfZForAim(Float meshHalfZ, float refScale)} beside
 * {@code trapAimPointGl}: null / non-positive / NaN (either input, the
 * {@code !(x > 0)} form) falls back to {@code BulletWorld.HEIGHT * 0.5f}
 * (documented deviation: upstream absent box yields zero extents; Java
 * keeps capsule 64), else {@code meshHalfZ * refScale}.
 *
 * <p>Stated limitations (deferred halves): the sink wiring
 * ({@code halfZForAim(trapMeshHalfZ(), 1f)} lazily in the range-2 arm,
 * {@code playerSkeletonPath} via {@code NpcMannequin.java:6202}
 * {@code skeletonPath}) needs Gdx, a loaded cell, and {@code GpuCache}
 * data, so it stays GL-manual — same limitation as
 * {@code TrapAimHalfZTest.java:63-69}; it is not exercised here. Whether
 * the shipped skeletons ({@code base_anim.nif} et al.) carry a valid
 * {@code Bounding Box} needs installed game data plus a {@code DebugCli
 * nif} dump ({@code debug/DebugCli.java:180-199}), including the new
 * {@code bboxExtents=} dump line ({@code debug/NifDump.java:101-131} av
 * block) whose exact float formatting this suite deliberately does not
 * pin. In-game bolt aim delta vs 64 stays unknown until that dump; the
 * fallback-64 default makes the wiring behavior-invisible if the
 * skeletons lack the node.
 */
class TrapMeshBoundingBoxTest {

    // ---- Records-level fixtures: hand-built trees over real classes ----

    /** A {@code Bounding Box} node with the given bound type and extents. */
    private static NiNode bboxNode(String name, int boundsType, float ex, float ey, float ez) {
        NiNode node = new NiNode();
        node.name = name;
        node.boundsType = boundsType;
        node.boxExtents[0] = ex;
        node.boxExtents[1] = ey;
        node.boxExtents[2] = ez;
        return node;
    }

    private static NiNode validBbox(float ex, float ey, float ez) {
        return bboxNode("Bounding Box", 1, ex, ey, ez);
    }

    private static NiNode plainNode(String name, int... children) {
        NiNode node = new NiNode();
        node.name = name;
        for (int child : children) {
            node.children.add(child);
        }
        return node;
    }

    /** Registers records in order (index = position) and roots the file. */
    private static NifFile file(int[] roots, NifRecord... records) {
        NifFile file = new NifFile();
        for (int i = 0; i < records.length; i++) {
            records[i].recordIndex = i;
            file.records.add(records[i]);
        }
        for (int root : roots) {
            file.roots.add(root);
        }
        return file;
    }

    private static void assertExtents(float[] actual, float ex, float ey, float ez) {
        assertArrayEquals(new float[]{ex, ey, ez}, actual, 1e-6f);
    }

    // ---- Finder: first Bounding Box match, upstream stop semantics ----

    @Test
    void validDirectChildReturnsExtentsClone() {
        // bulletnifloader.cpp:84-93 @ f4bec41: BOX type with all extents
        // > 0 copies extents out. The finder returns a clone, so mutating
        // the result must not corrupt the stored record.
        NiNode box = validBbox(30f, 31f, 32f);
        box.boxCenter[0] = 1f;
        box.boxCenter[1] = 2f;
        box.boxCenter[2] = 3f;
        NifFile file = file(new int[]{0}, plainNode("root", 1), box);

        float[] found = NifFile.findBoundingBoxExtents(file);
        assertExtents(found, 30f, 31f, 32f);
        assertNotSame(box.boxExtents, found);

        found[0] = -1f;
        assertExtents(NifFile.findBoundingBoxExtents(file), 30f, 31f, 32f);
    }

    @Test
    void rootItselfNamedBoundingBoxMatchesBeforeChildren() {
        // The name check runs on the node itself before any recursion
        // (bulletnifloader.cpp:86 @ f4bec41): a Bounding Box root hits
        // even though it also has children.
        NifFile file = file(new int[]{0},
            validBbox(30f, 31f, 32f), validBbox(9f, 9f, 9f));
        ((NiNode) file.records.get(0)).children.add(1);
        assertExtents(NifFile.findBoundingBoxExtents(file), 30f, 31f, 32f);
    }

    @Test
    void absentReturnsNull() {
        // No Bounding Box anywhere (and the empty file) reads as a miss:
        // upstream leaves the collision box zeroed (bulletnifloader.cpp:60-62).
        NifFile file = file(new int[]{0}, plainNode("root", 1), plainNode("leaf"));
        assertNull(NifFile.findBoundingBoxExtents(file));
        assertNull(NifFile.findBoundingBoxExtents(file(new int[]{})));
    }

    @Test
    void firstMatchInvalidStopsSearchWithinRoot() {
        // bulletnifloader.cpp:86-98 @ f4bec41: the first name match stops
        // the search even when invalid (type 0 here, extents set but
        // ignored); the valid sibling behind it is never reached.
        NifFile file = file(new int[]{0}, plainNode("root", 1, 2),
            bboxNode("Bounding Box", 0, 9f, 9f, 9f), validBbox(30f, 31f, 32f));
        assertNull(NifFile.findBoundingBoxExtents(file));
    }

    @Test
    void firstMatchInvalidStopsAcrossRoots() {
        // Roots loop breaks on true (bulletnifloader.cpp:60-62 @ f4bec41)
        // and an invalid match returns true, so a valid box in the second
        // root is not consulted after an invalid match in the first.
        NifFile file = file(new int[]{0, 2}, plainNode("root1", 1),
            bboxNode("Bounding Box", 0, 9f, 9f, 9f),
            plainNode("root2", 3), validBbox(30f, 31f, 32f));
        assertNull(NifFile.findBoundingBoxExtents(file));
    }

    @Test
    void zeroOrNegativeExtentIsInvalidAndStops() {
        // Validity needs every extent > 0 (bulletnifloader.cpp:88-89
        // @ f4bec41): one zero extent invalidates the match and stops.
        NifFile zero = file(new int[]{0}, plainNode("root", 1, 2),
            bboxNode("Bounding Box", 1, 30f, 0f, 32f), validBbox(30f, 31f, 32f));
        assertNull(NifFile.findBoundingBoxExtents(zero));

        NifFile negative = file(new int[]{0}, plainNode("root", 1, 2),
            bboxNode("Bounding Box", 1, 30f, -1f, 32f), validBbox(30f, 31f, 32f));
        assertNull(NifFile.findBoundingBoxExtents(negative));
    }

    @Test
    void nanExtentIsInvalidAndStops() {
        // NaN > 0 is false, so a NaN extent fails the all-extents->0
        // validity check (bulletnifloader.cpp:89 @ f4bec41) and stops.
        NifFile file = file(new int[]{0}, plainNode("root", 1, 2),
            bboxNode("Bounding Box", 1, 30f, Float.NaN, 32f), validBbox(30f, 31f, 32f));
        assertNull(NifFile.findBoundingBoxExtents(file));
    }

    @Test
    void caseInsensitiveNameMatches() {
        // Misc::StringUtils::ciEqual (bulletnifloader.cpp:86 @ f4bec41):
        // "bounding box" (and any case) matches.
        NifFile lower = file(new int[]{0}, plainNode("root", 1),
            bboxNode("bounding box", 1, 30f, 31f, 32f));
        assertExtents(NifFile.findBoundingBoxExtents(lower), 30f, 31f, 32f);

        NifFile upper = file(new int[]{0}, plainNode("root", 1),
            bboxNode("BOUNDING BOX", 1, 30f, 31f, 32f));
        assertExtents(NifFile.findBoundingBoxExtents(upper), 30f, 31f, 32f);
    }

    @Test
    void nonNiNodeAvObjectMatches() {
        // The name check applies to any NiAVObject (bulletnifloader.cpp:86
        // @ f4bec41), not only NiNode: a plain NiAvObject leaf hits.
        NiAvObject leaf = new NiAvObject();
        leaf.name = "Bounding Box";
        leaf.boundsType = 1;
        leaf.boxExtents[0] = 30f;
        leaf.boxExtents[1] = 31f;
        leaf.boxExtents[2] = 32f;
        NifFile file = file(new int[]{0}, plainNode("root", 1), leaf);
        assertExtents(NifFile.findBoundingBoxExtents(file), 30f, 31f, 32f);
    }

    @Test
    void nonAvObjectNamedBoundingBoxIsMissAndSearchContinues() {
        // Recursion only descends NiNode children and only NiAvObject
        // names are checked (bulletnifloader.cpp:101-104 @ f4bec41): a
        // plain record carrying the name is skipped, not a stop.
        NifRecord impostor = new NifRecord();
        impostor.name = "Bounding Box";
        NifFile file = file(new int[]{0}, plainNode("root", 1, 2),
            impostor, validBbox(30f, 31f, 32f));
        assertExtents(NifFile.findBoundingBoxExtents(file), 30f, 31f, 32f);
    }

    @Test
    void depthFirstGrandchildWinsOverLaterSibling() {
        // Children recurse in order, depth-first (bulletnifloader.cpp:101-104
        // @ f4bec41): the grandchild under the first child beats the
        // direct Bounding Box sibling that follows it.
        NifFile file = file(new int[]{0}, plainNode("root", 1, 3),
            plainNode("mid", 2), validBbox(1f, 2f, 3f), validBbox(9f, 9f, 9f));
        assertExtents(NifFile.findBoundingBoxExtents(file), 1f, 2f, 3f);
    }

    @Test
    void firstValidMatchWinsOverLaterValidSibling() {
        NifFile file = file(new int[]{0}, plainNode("root", 1, 2),
            validBbox(1f, 1f, 1f), validBbox(2f, 2f, 2f));
        assertExtents(NifFile.findBoundingBoxExtents(file), 1f, 1f, 1f);
    }

    @Test
    void secondRootHitAfterFirstRootMiss() {
        // bulletnifloader.cpp:60-62 @ f4bec41: roots walk in order until
        // a find; a miss in the first root falls through to the second.
        NifFile file = file(new int[]{0, 2}, plainNode("root1", 1),
            plainNode("leaf"), plainNode("root2", 3), validBbox(30f, 31f, 32f));
        assertExtents(NifFile.findBoundingBoxExtents(file), 30f, 31f, 32f);
    }

    @Test
    void nullAndOutOfRangeRecordsAreMissNotStop() {
        // A null record is a miss, not a stop (upstream guards empty
        // children at bulletnifloader.cpp:103 @ f4bec41; Java
        // NifFile.get returns null out of range at nif/NifFile.java:58-63):
        // bad child indices before a valid sibling must not hide it.
        NifFile file = file(new int[]{0}, plainNode("root", -1, 999, 1),
            validBbox(30f, 31f, 32f));
        assertExtents(NifFile.findBoundingBoxExtents(file), 30f, 31f, 32f);
        assertNull(NifFile.findBoundingBoxExtents(file(new int[]{999}, plainNode("root"))));
    }

    // ---- Parse level: minimal LE streams through NifFile.parse ----
    // Layout follows nif/NifFile.java:22-56 (header line, version, record
    // count, sized record types, roots trailer) and the NiNode arm of
    // readRecord (:129-144): readAvObject (:344-356) is name, extra,
    // controller, flags u16, NiTransform.read (nif/NiTransform.java:60-66:
    // translation 3f, rotation 9f, scale f), velocity 3f, properties list,
    // bounding-bool; then children and effects lists. At VER_MW
    // (nif/NifStream.java:23) the bool reads as i32 (:69-75, version
    // < 4.1.0.0), so the builder writes int32 bools. BOX body follows
    // node.cpp:88-93 @ f4bec41: center 3f, axes 36 B, extents 3f.

    private static void sizedString(ByteBuffer buf, String value) {
        byte[] raw = value.getBytes(StandardCharsets.ISO_8859_1);
        buf.putInt(raw.length);
        buf.put(raw);
    }

    private static void indexList(ByteBuffer buf, int... indices) {
        buf.putInt(indices.length);
        for (int index : indices) {
            buf.putInt(index);
        }
    }

    /** One NiNode record body ending in empty children/effects lists. */
    private static void nodeRecord(ByteBuffer buf, String name, Consumer<ByteBuffer> bounding) {
        sizedString(buf, name);
        buf.putInt(-1); // extra
        buf.putInt(-1); // controller
        buf.putShort((short) 0); // flags (u16)
        buf.putFloat(0f).putFloat(0f).putFloat(0f); // translation
        for (int i = 0; i < 9; i++) {
            buf.putFloat(i % 4 == 0 ? 1f : 0f); // rotation
        }
        buf.putFloat(1f); // scale
        buf.putFloat(0f).putFloat(0f).putFloat(0f); // velocity
        indexList(buf); // properties
        bounding.accept(buf); // bool + bounding volume when present
        indexList(buf); // children
        indexList(buf); // effects
    }

    private static void boxVolume(ByteBuffer buf, float[] center, float[] extents) {
        buf.putInt(1); // BOX_BV
        for (float v : center) {
            buf.putFloat(v);
        }
        for (int i = 0; i < 9; i++) {
            buf.putFloat(100f + i); // axes: 36 B sentinel, never stored
        }
        for (float v : extents) {
            buf.putFloat(v);
        }
    }

    private static byte[] finish(ByteBuffer buf, int rootsCount, int... roots) {
        buf.putInt(rootsCount);
        for (int root : roots) {
            buf.putInt(root);
        }
        buf.flip();
        byte[] data = new byte[buf.remaining()];
        buf.get(data);
        return data;
    }

    @Test
    void parseBoxStoresCenterAndExtentsAndKeepsAlignment() {
        // BOX stream (node.cpp:88-93 @ f4bec41): center {1,2,3} and
        // extents {31,32,33} are stored; the following record and the
        // roots trailer parse clean, proving the 60-byte consumption
        // matches the old skip. The second record writes bool=false, so
        // its boundsType must keep the BASE_BV default 0xFFFFFFFF
        // (node.hpp:56 @ f4bec41).
        ByteBuffer buf = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("NetImmerse File Format\n".getBytes(StandardCharsets.ISO_8859_1));
        buf.putInt(NifStream.VER_MW);
        buf.putInt(2); // records
        sizedString(buf, "NiNode");
        nodeRecord(buf, "Bounding Box", b -> {
            b.putInt(1); // has bounding volume (i32 bool at VER_MW)
            boxVolume(b, new float[]{1f, 2f, 3f}, new float[]{31f, 32f, 33f});
        });
        sizedString(buf, "NiNode");
        nodeRecord(buf, "after", b -> b.putInt(0)); // no bounding volume
        NifFile parsed = NifFile.parse(finish(buf, 1, 0), "bbox-box.nif");

        assertEquals(2, parsed.records.size());
        assertEquals(List.of(0), parsed.roots);
        NiAvObject box = (NiAvObject) parsed.records.get(0);
        assertEquals("Bounding Box", box.name);
        assertEquals(1, box.boundsType);
        assertArrayEquals(new float[]{1f, 2f, 3f}, box.boxCenter, 1e-6f);
        assertArrayEquals(new float[]{31f, 32f, 33f}, box.boxExtents, 1e-6f);

        NiAvObject after = (NiAvObject) parsed.records.get(1);
        assertEquals("after", after.name);
        assertEquals(0xFFFFFFFF, after.boundsType);
        assertArrayEquals(new float[]{0f, 0f, 0f}, after.boxExtents, 1e-6f);

        // Parsed records feed the real finder unchanged.
        assertExtents(NifFile.findBoundingBoxExtents(parsed), 31f, 32f, 33f);
    }

    @Test
    void parseUnionStoresType4ZeroExtentsAndKeepsAlignment() {
        // UNION_BV (type 4): boundsType records 4, extents stay zero, and
        // the child volume stores nothing on the parent (recursion passes
        // no av) even though the child is a BOX with sentinel extents.
        // Trailer parsing clean proves the nested consumption aligns.
        ByteBuffer buf = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("NetImmerse File Format\n".getBytes(StandardCharsets.ISO_8859_1));
        buf.putInt(NifStream.VER_MW);
        buf.putInt(1); // records
        sizedString(buf, "NiNode");
        nodeRecord(buf, "Bounding Box", b -> {
            b.putInt(1); // has bounding volume
            b.putInt(4); // UNION_BV
            b.putInt(1); // one child volume
            boxVolume(b, new float[]{9f, 9f, 9f}, new float[]{77f, 78f, 79f});
        });
        NifFile parsed = NifFile.parse(finish(buf, 1, 0), "bbox-union.nif");

        assertEquals(1, parsed.records.size());
        assertEquals(List.of(0), parsed.roots);
        NiAvObject node = (NiAvObject) parsed.records.get(0);
        assertEquals(4, node.boundsType);
        assertArrayEquals(new float[]{0f, 0f, 0f}, node.boxCenter, 1e-6f);
        assertArrayEquals(new float[]{0f, 0f, 0f}, node.boxExtents, 1e-6f);
        // Type != BOX_BV: the finder stops on the name and returns null
        // (bulletnifloader.cpp:88-98 @ f4bec41).
        assertNull(NifFile.findBoundingBoxExtents(parsed));
    }

    // ---- Seam: JvmMwApp.halfZForAim (post-edit API) ----

    @Test
    void halfZForAimTable() {
        // Contract seam table: mesh halfZ x scale passes through when both
        // inputs are > 0; null, zero, negative, or NaN on either input
        // falls back to the capsule half BulletWorld.HEIGHT * 0.5f = 64
        // (render/BulletWorld.java:53). Upstream would yield zero extents
        // for an absent box (spellcasting.cpp:131-132 @ f4bec41 aims at
        // getHalfExtents.z); capsule-64 is the decided documented
        // deviation, not re-litigated here.
        float fallback = BulletWorld.HEIGHT * 0.5f;
        assertEquals(64f, fallback, 1e-6f);

        assertEquals(fallback, JvmMwApp.halfZForAim(null, 1f), 1e-6f);
        assertEquals(70f, JvmMwApp.halfZForAim(70f, 1f), 1e-6f);
        assertEquals(35f, JvmMwApp.halfZForAim(70f, 0.5f), 1e-6f);

        assertEquals(fallback, JvmMwApp.halfZForAim(0f, 1f), 1e-6f);
        assertEquals(fallback, JvmMwApp.halfZForAim(-5f, 1f), 1e-6f);
        assertEquals(fallback, JvmMwApp.halfZForAim(Float.NaN, 1f), 1e-6f);
        assertEquals(fallback, JvmMwApp.halfZForAim(70f, 0f), 1e-6f);
        assertEquals(fallback, JvmMwApp.halfZForAim(70f, Float.NaN), 1e-6f);
    }

    @Test
    void finderExtentsFeedHalfZForAim() {
        // End of the headless chain: finder extents[2] is the mesh halfZ
        // (actor.cpp:28-29 @ f4bec41 collision box, x CellRef scale at
        // :250-257 with race height excluded per npc.cpp:1139-1141);
        // an absent box yields null and therefore the capsule fallback.
        NifFile withBox = file(new int[]{0}, plainNode("root", 1),
            validBbox(30f, 31f, 32f));
        float[] extents = NifFile.findBoundingBoxExtents(withBox);
        assertEquals(32f, JvmMwApp.halfZForAim(extents[2], 1f), 1e-6f);
        assertEquals(16f, JvmMwApp.halfZForAim(extents[2], 0.5f), 1e-6f);

        NifFile withoutBox = file(new int[]{0}, plainNode("root"));
        assertNull(NifFile.findBoundingBoxExtents(withoutBox));
        assertEquals(BulletWorld.HEIGHT * 0.5f,
            JvmMwApp.halfZForAim(null, 1f), 1e-6f);

        // The seam value plugs straight into the existing aim helper
        // (JvmMwApp.java:385-388): halfZ 32 lifts the aim point to
        // feet + 32, eye (0,196,0) - EYE_HEIGHT (96) + 32 = 132.
        float halfZ = JvmMwApp.halfZForAim(extents[2], 1f);
        float[] aim = JvmMwApp.trapAimPointGl(0f, 196f, 0f, BulletWorld.EYE_HEIGHT, halfZ);
        assertArrayEquals(new float[]{0f, 132f, 0f}, aim, 1e-6f);
    }
}
