package io.github.jvmmw.save;

import io.github.jvmmw.esm.CellRef;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BB W2: moved-ref target-cell appearance descriptors
 * ({@link MovedRefBodies}) over the AW tags. Enumeration must
 * match {@link CellStateRemainderSection#movedInto} exactly;
 * bodies resolve only from retained source-cell records.
 */
class MovedRefBodiesTest {

    private static CellRef ref(int frmr, String refId) {
        CellRef ref = new CellRef();
        ref.frmr = frmr;
        ref.refId = refId;
        return ref;
    }

    private static CellStateRemainders sample() {
        return new CellStateRemainders(
            List.of(
                // Deleted body for the E:1,1 -> I:target vault tag.
                new CellStateRemainders.DeletedRef("E:1,1", "7:gone:1.0:2.0:3.0",
                    7, 2, "gone", 1f, 2f, 3f, true, 0)),
            List.of(
                // Spawned body for the I:some interior -> I:target vault tag.
                new CellStateRemainders.SpawnedRef("I:some interior",
                    "43:spawned_rat:4.0:5.0:6.0", 43, -1, "spawned_rat", 4f, 5f, 6f, 3),
                // Decoy keyed by the TARGET cell of the frmr-42 tag:
                // upstream bodies save in the source CSTA, so this
                // must never resolve that tag.
                new CellStateRemainders.SpawnedRef("E:5,-2",
                    "42:decoy:9.0:9.0:9.0", 42, 3, "decoy", 9f, 9f, 9f, 1)),
            List.of(
                new CellStateRemainders.MovedRef("I:some interior", "E:5,-2", 42, 3),
                new CellStateRemainders.MovedRef("I:some interior", "I:target vault", 43, -1),
                new CellStateRemainders.MovedRef("E:1,1", "I:target vault", 7, 2),
                new CellStateRemainders.MovedRef("I:loop", "I:loop", 9, 0)),
            List.of());
    }

    @Test
    void targetMatchingInteriorAndExterior() {
        CellStateRemainders r = sample();
        List<MovedRefBodies.Appearance> exterior =
            MovedRefBodies.forRefInCell("E:5,-2", r);
        assertEquals(1, exterior.size());
        assertEquals(42, exterior.get(0).refIndex());
        assertEquals("I:some interior", exterior.get(0).sourceCellKey());
        assertEquals("E:5,-2", exterior.get(0).targetCellKey());

        List<MovedRefBodies.Appearance> interior =
            MovedRefBodies.forRefInCell("I:target vault", r);
        assertEquals(2, interior.size());
        assertEquals(43, interior.get(0).refIndex());
        assertEquals(7, interior.get(1).refIndex());

        // AW argument-order overload agrees exactly.
        assertEquals(exterior, MovedRefBodies.forRefInCell(r, "E:5,-2"));
        assertEquals(interior, MovedRefBodies.forRefInCell(r, "I:target vault"));
        assertTrue(MovedRefBodies.forRefInCell("I:nowhere", r).isEmpty());
        assertTrue(MovedRefBodies.forRefInCell("e:5,-2", r).isEmpty());
    }

    @Test
    void absentEmptyAndNullsFailOpen() {
        CellStateRemainders.MovedRef tag =
            new CellStateRemainders.MovedRef("I:a", "I:b", 5, 1);
        assertTrue(MovedRefBodies.forRefInCell("I:b", null).isEmpty());
        assertTrue(MovedRefBodies.forRefInCell((String) null,
            (CellStateRemainders) null).isEmpty());
        assertTrue(MovedRefBodies.forRefInCell("I:b",
            CellStateRemainders.empty()).isEmpty());
        assertNull(MovedRefBodies.appearanceFor(null, sample()));
        MovedRefBodies.Appearance bare = MovedRefBodies.appearanceFor(tag, null);
        assertFalse(bare.bodyResolved());
        assertTrue(bare.needsEsmResolution());
        assertEquals(5, bare.refIndex());
        assertEquals(1, bare.refContentFile());
        // Null cellKey normalizes to "" exactly as AW movedInto does.
        CellStateRemainders r = new CellStateRemainders(List.of(), List.of(),
            List.of(new CellStateRemainders.MovedRef("I:a", "", 5, 1)), List.of());
        assertEquals(CellStateRemainderSection.movedInto(r, null).size(),
            MovedRefBodies.forRefInCell(null, r).size());
        assertEquals(1, MovedRefBodies.forRefInCell(null, r).size());
    }

    @Test
    void sourceExclusionConsistentWithAwMovedInto() {
        CellStateRemainders r = sample();
        for (String target : List.of("E:5,-2", "I:target vault", "I:loop", "I:nowhere")) {
            List<CellStateRemainders.MovedRef> aw =
                CellStateRemainderSection.movedInto(r, target);
            List<MovedRefBodies.Appearance> mine = MovedRefBodies.forRefInCell(target, r);
            assertEquals(aw.size(), mine.size(), "target=" + target);
            for (int i = 0; i < aw.size(); i++) {
                assertEquals(aw.get(i), mine.get(i).movedRef());
            }
        }
        // Every non-self appearance is exactly a ref AW suppresses
        // in its source cell: same target via movedTargetForRef,
        // and applyMovedSuppression flips the source ref.
        for (MovedRefBodies.Appearance a :
                MovedRefBodies.forRefInCell("I:target vault", r)) {
            assertEquals(Optional.of(a.targetCellKey()),
                CellStateRemainderSection.movedTargetForRef(r, a.sourceCellKey(),
                    ref(a.refIndex(), "x")));
            CellRef sourceRef = ref(a.refIndex(), "x");
            assertEquals(1, CellStateRemainderSection.applyMovedSuppression(
                r, a.sourceCellKey(), List.of(sourceRef)));
            assertTrue(sourceRef.deleted);
        }
        // Target cell never suppresses its incoming refs (AW rule).
        CellRef incoming = ref(43, "spawned_rat");
        assertEquals(0, CellStateRemainderSection.applyMovedSuppression(
            r, "I:target vault", List.of(incoming)));
        assertFalse(incoming.deleted);
    }

    @Test
    void spawnedBodyResolvesFromSourceCell() {
        MovedRefBodies.Appearance a =
            MovedRefBodies.forRefInCell("I:target vault", sample()).get(0);
        assertTrue(a.bodyResolved());
        assertFalse(a.bodyDeleted());
        assertFalse(a.selfMove());
        assertTrue(a.appearsLive());
        assertFalse(a.needsEsmResolution());
        assertEquals("spawned_rat", a.refId());
        assertEquals("43:spawned_rat:4.0:5.0:6.0", a.takeKey());
        assertEquals(4f, a.posX());
        assertEquals(5f, a.posY());
        assertEquals(6f, a.posZ());
        assertEquals(3, a.count());
        assertEquals("spawned_rat", a.spawnedBody().refId());
        assertEquals("I:some interior", a.spawnedBody().cellKey());
        assertNull(a.deletedBody());
        // W1 seam: the matched record synthesizes directly.
        var synth = SpawnedRefBodies.synthesize(a.spawnedBody(), id -> true);
        assertTrue(synth.isPresent());
        assertEquals("spawned_rat", synth.get().ref().refId);
        assertEquals(43, synth.get().ref().frmr);
        assertEquals(4f, synth.get().ref().pos[0]);
    }

    @Test
    void deletedBodyResolvesAsDeleted() {
        MovedRefBodies.Appearance a =
            MovedRefBodies.forRefInCell("I:target vault", sample()).get(1);
        assertTrue(a.bodyResolved());
        assertTrue(a.bodyDeleted());
        assertFalse(a.appearsLive());
        assertEquals("gone", a.refId());
        assertEquals("7:gone:1.0:2.0:3.0", a.takeKey());
        assertEquals(0, a.count());
        assertEquals("gone", a.deletedBody().refId());
        assertNull(a.spawnedBody());
    }

    @Test
    void contentFileTagStaysUnresolvedKeyedToSource() {
        // The frmr-42 tag has no retained body (decoy sits under
        // the target cell and must not resolve it): the
        // descriptor keeps the source identity and names the
        // missing refId/pose as ESM-owed, yet still appears.
        MovedRefBodies.Appearance a =
            MovedRefBodies.forRefInCell("E:5,-2", sample()).get(0);
        assertFalse(a.bodyResolved());
        assertFalse(a.bodyDeleted());
        assertTrue(a.needsEsmResolution());
        assertTrue(a.appearsLive());
        assertNull(a.refId());
        assertNull(a.takeKey());
        assertNull(a.spawnedBody());
        assertNull(a.deletedBody());
        assertEquals(0f, a.posX());
        assertEquals(0, a.count());
        assertEquals("I:some interior", a.sourceCellKey());
        assertEquals(42, a.refIndex());
        assertEquals(3, a.refContentFile());
    }

    @Test
    void selfMoveFlaggedButEnumeratedLikeAw() {
        // Upstream ignores self-move tags (cellstore.cpp:1123-1128);
        // AW movedInto still enumerates them, so the descriptor
        // carries the flag instead of silently dropping the tag.
        MovedRefBodies.Appearance a =
            MovedRefBodies.forRefInCell("I:loop", sample()).get(0);
        assertTrue(a.selfMove());
        assertFalse(a.appearsLive());
        assertTrue(MovedRefBodies.isSelfMove(a.movedRef()));
        assertFalse(MovedRefBodies.isSelfMove(
            new CellStateRemainders.MovedRef("I:a", "I:b", 1, 0)));
        assertFalse(MovedRefBodies.isSelfMove(null));
    }

    @Test
    void deletedBodyWinsOverSpawnedBody() {
        CellStateRemainders r = new CellStateRemainders(
            List.of(new CellStateRemainders.DeletedRef("I:a", "5:x:0.0:0.0:0.0",
                5, -1, "x", 0f, 0f, 0f, true, 0)),
            List.of(new CellStateRemainders.SpawnedRef("I:a", "5:x:0.0:0.0:0.0",
                5, -1, "x", 0f, 0f, 0f, 2)),
            List.of(new CellStateRemainders.MovedRef("I:a", "I:b", 5, -1)),
            List.of());
        MovedRefBodies.Appearance a = MovedRefBodies.forRefInCell("I:b", r).get(0);
        assertTrue(a.bodyResolved());
        assertTrue(a.bodyDeleted());
        assertFalse(a.appearsLive());
    }

    private static MovedRefBodies.EsmPlacement placement(String refId) {
        return new MovedRefBodies.EsmPlacement(refId,
            1f, 2f, 3f, 0.1f, 0.2f, 0.3f, 1.5f, 2);
    }

    @Test
    void esmHitEnrichesUnresolvedAndToRefReady() {
        MovedRefBodies.Appearance base =
            MovedRefBodies.forRefInCell("E:5,-2", sample()).get(0);
        assertTrue(base.needsEsmResolution());
        String[] seenKey = new String[1];
        int[] seenFr = new int[1];
        int[] seenCf = new int[1];
        MovedRefBodies.Appearance a = base.withEsmResolution((src, frmr, cf) -> {
            seenKey[0] = src;
            seenFr[0] = frmr;
            seenCf[0] = cf;
            return Optional.of(placement("armor_pauldron"));
        });
        // Resolver keyed exactly by the tag identity (getPtr shape).
        assertEquals("I:some interior", seenKey[0]);
        assertEquals(42, seenFr[0]);
        assertEquals(3, seenCf[0]);
        assertTrue(a.bodyResolved());
        assertTrue(a.esmResolved());
        assertFalse(a.bodyDeleted());
        assertFalse(a.needsEsmResolution());
        assertTrue(a.appearsLive());
        assertEquals("armor_pauldron", a.refId());
        assertEquals("42:armor_pauldron:1.0:2.0:3.0", a.takeKey());
        assertEquals(1f, a.posX());
        assertEquals(2f, a.posY());
        assertEquals(3f, a.posZ());
        assertEquals(0.1f, a.rotX());
        assertEquals(0.2f, a.rotY());
        assertEquals(0.3f, a.rotZ());
        assertEquals(1.5f, a.scale());
        assertEquals(2, a.count());
        assertNull(a.spawnedBody());
        assertNull(a.deletedBody());
        assertNull(a.movedBody());
        assertEquals(base.movedRef(), a.movedRef());
        // toRef-ready like any resolved body; start == live pose.
        Optional<CellRef> ref = a.toRef(id -> true);
        assertTrue(ref.isPresent());
        assertEquals(42, ref.get().frmr);
        assertEquals("armor_pauldron", ref.get().refId);
        assertEquals(a.takeKey(), ref.get().takeKey());
        assertEquals(1f, ref.get().startPos[0]);
        assertEquals(1.5f, ref.get().scale);
        assertEquals(2, ref.get().count);
        assertTrue(a.toRef(id -> false).isEmpty());
        assertTrue(a.toRef(null).isEmpty());
    }

    @Test
    void esmMissThrowBlankAndNullStayOwed() {
        MovedRefBodies.Appearance base =
            MovedRefBodies.forRefInCell("E:5,-2", sample()).get(0);
        List<MovedRefBodies.EsmResolver> misses = List.of(
            (src, frmr, cf) -> Optional.empty(),
            (src, frmr, cf) -> { throw new IllegalStateException("gone"); },
            (src, frmr, cf) -> null,
            (src, frmr, cf) -> Optional.of(placement(null)),
            (src, frmr, cf) -> Optional.of(placement("  ")));
        for (MovedRefBodies.EsmResolver miss : misses) {
            MovedRefBodies.Appearance a = base.withEsmResolution(miss);
            assertSame(base, a);
            assertTrue(a.needsEsmResolution());
            assertFalse(a.esmResolved());
            assertTrue(a.toRef(id -> true).isEmpty());
        }
    }

    @Test
    void nullResolverByteIdenticalAndNullsFailOpen() {
        CellStateRemainders r = sample();
        assertEquals(MovedRefBodies.forRefInCell("E:5,-2", r),
            MovedRefBodies.forRefInCell("E:5,-2", r, null));
        assertEquals(MovedRefBodies.forRefInCell(r, "E:5,-2"),
            MovedRefBodies.forRefInCell(r, "E:5,-2", null));
        MovedRefBodies.Appearance base =
            MovedRefBodies.forRefInCell("E:5,-2", r).get(0);
        assertSame(base, base.withEsmResolution(null));
        assertEquals(base,
            MovedRefBodies.appearanceFor(base.movedRef(), r, null));
        // Null tag / null remainders fail open; resolver never runs on empty.
        MovedRefBodies.EsmResolver hit =
            (src, frmr, cf) -> Optional.of(placement("helm"));
        assertNull(MovedRefBodies.appearanceFor(null, r, hit));
        assertTrue(MovedRefBodies.forRefInCell("I:b", null, hit).isEmpty());
        int[] calls = {0};
        MovedRefBodies.EsmResolver counting = (src, frmr, cf) -> {
            calls[0]++;
            return Optional.of(placement("helm"));
        };
        assertTrue(MovedRefBodies.forRefInCell("I:nowhere", r, counting).isEmpty());
        assertEquals(0, calls[0]);
        // Null remainders resolve no retained body, but ESM enrichment still applies.
        CellStateRemainders.MovedRef tag =
            new CellStateRemainders.MovedRef("I:a", "I:b", 5, 1);
        MovedRefBodies.Appearance bare =
            MovedRefBodies.appearanceFor(tag, null, hit);
        assertTrue(bare.esmResolved());
        assertEquals("helm", bare.refId());
    }

    @Test
    void resolvedPrecedenceNeverConsultsResolver() {
        int[] calls = {0};
        MovedRefBodies.EsmResolver counting = (src, frmr, cf) -> {
            calls[0]++;
            return Optional.of(placement("esm"));
        };
        // Spawned + deleted bodies (sample target): enriched form identical.
        List<MovedRefBodies.Appearance> plain =
            MovedRefBodies.forRefInCell("I:target vault", sample());
        assertEquals(plain,
            MovedRefBodies.forRefInCell("I:target vault", sample(), counting));
        assertEquals(0, calls[0]);
        for (MovedRefBodies.Appearance a : plain) {
            assertFalse(a.esmResolved());
        }
        // Retained moved body (Batch BC) also wins without consultation.
        CellStateRemainders r = new CellStateRemainders(List.of(), List.of(),
            List.of(new CellStateRemainders.MovedRef("I:a", "I:b", 5, 1)),
            List.of(),
            List.of(new CellStateRemainders.MovedBody("I:a", "I:b", 5, 1,
                "helm", "5:helm:1.0:2.0:3.0", 1f, 2f, 3f, 0f, 0f, 0f, 1.2f, 1)));
        MovedRefBodies.Appearance a =
            MovedRefBodies.forRefInCell("I:b", r, counting).get(0);
        assertTrue(a.bodyResolved());
        assertFalse(a.esmResolved());
        assertEquals("helm", a.refId());
        assertEquals(1.2f, a.scale());
        assertEquals(0, calls[0]);
    }

    @Test
    void selfMoveNeverConsultsResolver() {
        MovedRefBodies.Appearance a =
            MovedRefBodies.forRefInCell("I:loop", sample()).get(0);
        int[] calls = {0};
        MovedRefBodies.Appearance enriched = a.withEsmResolution((src, frmr, cf) -> {
            calls[0]++;
            return Optional.of(placement("looped"));
        });
        assertSame(a, enriched);
        assertEquals(0, calls[0]);
        assertTrue(enriched.needsEsmResolution());
        assertFalse(enriched.appearsLive());
    }

    @Test
    void mixedBatchThrowDoesNotPoisonHit() {
        CellStateRemainders r = new CellStateRemainders(List.of(), List.of(),
            List.of(new CellStateRemainders.MovedRef("I:a", "I:b", 1, 0),
                new CellStateRemainders.MovedRef("I:a", "I:b", 2, 0)),
            List.of());
        MovedRefBodies.EsmResolver resolver = (src, frmr, cf) -> {
            if (frmr == 1) {
                throw new IllegalStateException("gone");
            }
            return Optional.of(placement("helm"));
        };
        List<MovedRefBodies.Appearance> out =
            MovedRefBodies.forRefInCell("I:b", r, resolver);
        assertEquals(2, out.size());
        assertTrue(out.get(0).needsEsmResolution());
        assertEquals(1, out.get(0).refIndex());
        assertTrue(out.get(1).esmResolved());
        assertEquals(2, out.get(1).refIndex());
        assertEquals("helm", out.get(1).refId());
        // AW-order overload agrees exactly.
        assertEquals(out, MovedRefBodies.forRefInCell(r, "I:b", resolver));
    }

    @Test
    void placementScaleClampedLikeRetainedBodies() {
        assertEquals(2.0f, new MovedRefBodies.EsmPlacement("x",
            0f, 0f, 0f, 0f, 0f, 0f, 99f, 1).scale());
        assertEquals(1f, new MovedRefBodies.EsmPlacement("x",
            0f, 0f, 0f, 0f, 0f, 0f, Float.NaN, 1).scale());
    }
}
