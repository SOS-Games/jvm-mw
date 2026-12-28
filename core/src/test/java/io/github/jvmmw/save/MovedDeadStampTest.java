package io.github.jvmmw.save;

import io.github.jvmmw.save.CellStateRemainders.DeadStamp;
import io.github.jvmmw.save.CellStateRemainders.MovedBody;
import io.github.jvmmw.save.CellStateRemainders.MovedRef;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BU: a moved-in ref's captured dead stamp restores
 * through {@link MovedRefBodies.Appearance#deadStamp} /
 * {@code restoredDeadState}, keyed by the SOURCE cell + the
 * DATA-pose takeKey the stamp was captured under
 * ({@code cellstore.cpp:1050-1087,1089-1131 @ f4bec41}: the
 * source {@code OBJE} loads, then the {@code MVRF} loop
 * {@code moveTo}s the same live object -- stats included --
 * into the target). The placed-ref restore keys by the cell
 * being loaded, so a target-cell row must never match here.
 */
class MovedDeadStampTest {

    private static final String DATA_KEY = "42:dead_guard:1.0:2.0:3.0";

    private static DeadStamp stamp(String cellKey, String takeKey,
                                   boolean dead, boolean hasTime, float hour, int day) {
        return new DeadStamp(cellKey, takeKey, 42, 0, "dead_guard",
                dead, hasTime, hour, day);
    }

    /** Tag I:vault -> I:crypt (42/0) + retained body at its effective (POS_) pose. */
    private static CellStateRemainders withBodyAndStamps(DeadStamp... stamps) {
        var tag = new MovedRef("I:vault", "I:crypt", 42, 0);
        var body = new MovedBody("I:vault", "I:crypt", 42, 0,
            "dead_guard", DATA_KEY, 7f, 8f, 9f, 0f, 0f, 0f, 1f, 1);
        return new CellStateRemainders(List.of(), List.of(), List.of(tag), List.of(),
            List.of(body), List.of(stamps));
    }

    private static MovedRefBodies.Appearance onlyAppearance(CellStateRemainders r) {
        List<MovedRefBodies.Appearance> all = MovedRefBodies.forRefInCell("I:crypt", r);
        assertEquals(1, all.size());
        return all.get(0);
    }

    @Test
    void retainedMovedBodyRestoresDeadWithStamp() {
        DeadStamp death = stamp("I:vault", DATA_KEY, true, true, 7.5f, 1234);
        CellStateRemainders r = withBodyAndStamps(death);
        MovedRefBodies.Appearance a = onlyAppearance(r);

        // The synthesized ref keys on its effective pose; the stamp
        // keys on the DATA pose -- the appearance takeKey is the
        // identity both stored records share.
        assertEquals("42:dead_guard:7.0:8.0:9.0", a.toRef(id -> true).orElseThrow().takeKey());
        assertEquals(Optional.of(death), a.deadStamp(r));
        assertEquals(Optional.of(death), MovedRefBodies.deadStampFor(a, r));
        MovedRefBodies.RestoredDeadState state = a.restoredDeadState(r).orElseThrow();
        assertTrue(state.dead());
        assertEquals(new CellRespawnState.Stamp(7.5f, 1234), state.timeOfDeath());
        assertEquals(a.restoredDeadState(r), MovedRefBodies.restoredDeadStateFor(a, r));
    }

    @Test
    void esmResolvedAppearanceRestoresFromEsmTakeKey() {
        var tag = new MovedRef("I:vault", "I:crypt", 42, 0);
        DeadStamp death = stamp("I:vault", "42:dead_guard:11.0:12.0:13.0",
            true, true, 3f, 44);
        var r = new CellStateRemainders(List.of(), List.of(), List.of(tag), List.of(),
            List.of(), List.of(death));
        MovedRefBodies.EsmResolver resolver = (src, frmr, cf) -> Optional.of(
            new MovedRefBodies.EsmPlacement("dead_guard",
                11f, 12f, 13f, 0f, 0f, 0f, 1f, 1));

        // Unresolved descriptor carries no takeKey: nothing to match yet.
        MovedRefBodies.Appearance owed = onlyAppearance(r);
        assertTrue(owed.deadStamp(r).isEmpty());
        assertTrue(owed.restoredDeadState(r).isEmpty());

        MovedRefBodies.Appearance a =
            MovedRefBodies.forRefInCell("I:crypt", r, resolver).get(0);
        assertEquals(Optional.of(death), a.deadStamp(r));
        MovedRefBodies.RestoredDeadState state = a.restoredDeadState(r).orElseThrow();
        assertTrue(state.dead());
        assertEquals(new CellRespawnState.Stamp(3f, 44), state.timeOfDeath());
    }

    @Test
    void spawnedBodyResolutionRestoresStamp() {
        var tag = new MovedRef("I:vault", "I:crypt", 42, 0);
        var spawned = new CellStateRemainders.SpawnedRef("I:vault", DATA_KEY, 42, 0,
            "dead_guard", 7f, 8f, 9f, 0f, 0f, 0f, 1f, 1);
        DeadStamp death = stamp("I:vault", DATA_KEY, true, true, 1f, 2);
        var r = new CellStateRemainders(List.of(), List.of(spawned), List.of(tag),
            List.of(), List.of(), List.of(death));

        assertEquals(Optional.of(death), onlyAppearance(r).deadStamp(r));
        assertTrue(onlyAppearance(r).restoredDeadState(r).orElseThrow().dead());
    }

    @Test
    void liveMovedRefWithoutStampRowRestoresNothing() {
        CellStateRemainders r = withBodyAndStamps();
        MovedRefBodies.Appearance a = onlyAppearance(r);
        assertTrue(a.appearsLive());
        assertTrue(a.deadStamp(r).isEmpty());
        assertTrue(a.restoredDeadState(r).isEmpty());

        // A stamp for a different ref in the source cell is not this ref's.
        CellStateRemainders other = withBodyAndStamps(
            stamp("I:vault", "43:someone_else:1.0:2.0:3.0", true, true, 7.5f, 1234));
        assertTrue(onlyAppearance(other).restoredDeadState(other).isEmpty());
    }

    @Test
    void targetCellStampNeverMatches() {
        // Same takeKey recorded under the TARGET cell (the BS key):
        // moved stamps live under the source cell only.
        CellStateRemainders r = withBodyAndStamps(
            stamp("I:crypt", DATA_KEY, true, true, 7.5f, 1234));
        assertTrue(onlyAppearance(r).deadStamp(r).isEmpty());
        assertTrue(onlyAppearance(r).restoredDeadState(r).isEmpty());
    }

    @Test
    void deadWithoutDtimRestoresZeroStamp() {
        // Upstream writes DTIM only for a nonzero stamp
        // (components/esm3/creaturestats.cpp:251-252 @ f4bec41);
        // load defaults 0/0 (:101-102), so dead-without-DTIM is 0/0.
        CellStateRemainders r = withBodyAndStamps(
            stamp("I:vault", DATA_KEY, true, false, 0f, 0));
        MovedRefBodies.RestoredDeadState state =
            onlyAppearance(r).restoredDeadState(r).orElseThrow();
        assertTrue(state.dead());
        assertEquals(new CellRespawnState.Stamp(0f, 0), state.timeOfDeath());
    }

    @Test
    void stampedAliveAndUnstampedAliveMirrorBsBranches() {
        // DTIM-carrying alive row: stamps the time, does not kill.
        CellStateRemainders stamped = withBodyAndStamps(
            stamp("I:vault", DATA_KEY, false, true, 9f, 40));
        MovedRefBodies.RestoredDeadState aliveStamped =
            onlyAppearance(stamped).restoredDeadState(stamped).orElseThrow();
        assertFalse(aliveStamped.dead());
        assertEquals(new CellRespawnState.Stamp(9f, 40), aliveStamped.timeOfDeath());

        // Alive row without DTIM: matched (BS counts it) but writes nothing.
        CellStateRemainders plain = withBodyAndStamps(
            stamp("I:vault", DATA_KEY, false, false, 0f, 0));
        MovedRefBodies.RestoredDeadState plainState =
            onlyAppearance(plain).restoredDeadState(plain).orElseThrow();
        assertFalse(plainState.dead());
        assertNull(plainState.timeOfDeath());
    }

    @Test
    void restoreDeadStampBranchesAndNull() {
        assertTrue(MovedRefBodies.restoreDeadStamp(null).isEmpty());
        assertEquals(new MovedRefBodies.RestoredDeadState(true,
                new CellRespawnState.Stamp(7.5f, 1234)),
            MovedRefBodies.restoreDeadStamp(stamp("I:vault", DATA_KEY, true, true, 7.5f, 1234))
                .orElseThrow());
        assertEquals(new MovedRefBodies.RestoredDeadState(true,
                new CellRespawnState.Stamp(0f, 0)),
            MovedRefBodies.restoreDeadStamp(stamp("I:vault", DATA_KEY, true, false, 0f, 0))
                .orElseThrow());
        assertEquals(new MovedRefBodies.RestoredDeadState(false, null),
            MovedRefBodies.restoreDeadStamp(stamp("I:vault", DATA_KEY, false, false, 0f, 0))
                .orElseThrow());
    }

    @Test
    void deletedBodyAndSelfMoveRestoreNothing() {
        DeadStamp death = stamp("I:vault", DATA_KEY, true, true, 7.5f, 1234);
        var tag = new MovedRef("I:vault", "I:crypt", 42, 0);
        var deleted = new CellStateRemainders.DeletedRef("I:vault", DATA_KEY, 42, 0,
            "dead_guard", 1f, 2f, 3f, true, 0);
        var deletedR = new CellStateRemainders(List.of(deleted), List.of(), List.of(tag),
            List.of(), List.of(), List.of(death));
        MovedRefBodies.Appearance gone = onlyAppearance(deletedR);
        assertTrue(gone.bodyDeleted());
        assertTrue(gone.deadStamp(deletedR).isEmpty());
        assertTrue(gone.restoredDeadState(deletedR).isEmpty());

        var selfTag = new MovedRef("I:crypt", "I:crypt", 42, 0);
        var selfBody = new MovedBody("I:crypt", "I:crypt", 42, 0,
            "dead_guard", DATA_KEY, 7f, 8f, 9f, 0f, 0f, 0f, 1f, 1);
        var selfStamp = stamp("I:crypt", DATA_KEY, true, true, 7.5f, 1234);
        var selfR = new CellStateRemainders(List.of(), List.of(), List.of(selfTag),
            List.of(), List.of(selfBody), List.of(selfStamp));
        MovedRefBodies.Appearance self =
            MovedRefBodies.forRefInCell("I:crypt", selfR).get(0);
        assertTrue(self.selfMove());
        assertTrue(self.restoredDeadState(selfR).isEmpty());
    }

    @Test
    void malformedRowsAndNullsFailOpen() {
        // Null-takeKey / null-cell rows never match and never throw.
        CellStateRemainders r = withBodyAndStamps(
            stamp("I:vault", null, true, true, 7.5f, 1234),
            stamp(null, DATA_KEY, true, true, 7.5f, 1234));
        assertTrue(onlyAppearance(r).restoredDeadState(r).isEmpty());

        // Null remainders / null appearance fail open everywhere.
        var tag = new MovedRef("I:vault", "I:crypt", 42, 0);
        MovedRefBodies.Appearance bare = MovedRefBodies.appearanceFor(tag, null);
        assertTrue(bare.deadStamp(null).isEmpty());
        assertTrue(bare.restoredDeadState(null).isEmpty());
        assertTrue(MovedRefBodies.deadStampFor(null, r).isEmpty());
        assertTrue(MovedRefBodies.restoredDeadStateFor(null, r).isEmpty());
        assertTrue(MovedRefBodies.deadStampFor(bare, null).isEmpty());
    }

    @Test
    void firstStoredStampWins() {
        CellStateRemainders r = withBodyAndStamps(
            stamp("I:vault", DATA_KEY, true, true, 1f, 10),
            stamp("I:vault", DATA_KEY, true, true, 2f, 20));
        assertEquals(new CellRespawnState.Stamp(1f, 10),
            onlyAppearance(r).restoredDeadState(r).orElseThrow().timeOfDeath());
    }
}
