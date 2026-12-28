package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dead-stamp tail: per-ref stamps ({@code AFLG} Dead bit +
 * {@code DTIM} {@code mTimeOfDeath},
 * {@code creaturestats.cpp:60-61,101-104 @ f4bec41}) appended
 * after the v19 tail the way spawned pose extras and moved
 * bodies were appended after v18. Section-level round-trip
 * only: the {@code SaveFormat} wiring is the integrator seam
 * (format v20 already carries the marked-position tail after
 * v19, so the integrator orders {@code writeV20}/
 * {@code readV20} after it at the end of the v20 body); reads
 * without the tail keep {@code deadStamps} empty.
 */
class CellStateRemainderV20Test {

    private static CellStateRemainders sample() {
        return new CellStateRemainders(
            List.of(new CellStateRemainders.DeletedRef("I:alpha",
                "11:gone_chest:1.0:-2.0:3.0", 11, 2, "gone_chest", 1f, -2f, 3f, false, 0)),
            List.of(new CellStateRemainders.SpawnedRef("I:crypt",
                "900:spawned_rat:1.0:2.0:3.0", 900, -1, "spawned_rat",
                1f, 2f, 3f, 0.1f, 0.2f, 0.3f, 1.5f, 3)),
            List.of(new CellStateRemainders.MovedRef("I:some interior", "E:5,-2", 42, 3)),
            List.of(),
            List.of(new CellStateRemainders.MovedBody("I:some interior", "E:5,-2", 42, 3,
                "wanderer", "42:wanderer:4.0:5.0:6.0",
                9f, 9f, 9f, 0f, 0f, 2.5f, 0.75f, 1)),
            List.of(
                new CellStateRemainders.DeadStamp("I:crypt",
                    "700:dead_guard:1.0:2.0:3.0", 700, 2, "dead_guard",
                    true, true, 7.5f, 1234),
                new CellStateRemainders.DeadStamp("I:crypt",
                    "702:dead_no_stamp:7.0:8.0:9.0", 702, 2, "dead_no_stamp",
                    true, false, 0f, 0)));
    }

    private static byte[] writeAll(CellStateRemainders remainders, boolean v20)
            throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        CellStateRemainderSection.write(out, remainders);
        CellStateRemainderSection.writeV19(out, remainders);
        if (v20) {
            CellStateRemainderSection.writeV20(out, remainders);
        }
        out.flush();
        return baos.toByteArray();
    }

    private static CellStateRemainders readAll(byte[] bytes, boolean v20)
            throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        CellStateRemainders remainders = CellStateRemainderSection.read(in);
        remainders = CellStateRemainderSection.readV19(in, remainders);
        if (v20) {
            remainders = CellStateRemainderSection.readV20(in, remainders);
        }
        return remainders;
    }

    @Test
    void v20RoundTripPreservesDeadStampsAndEverythingElse() throws IOException {
        byte[] bytes = writeAll(sample(), true);
        CellStateRemainders restored = readAll(bytes, true);
        assertEquals(sample(), restored);
        assertTrue(Arrays.equals(bytes, writeAll(restored, true)));
        assertTrue(CellStateRemainderSection.deadStampFor(
            restored, "I:crypt", "700:dead_guard:1.0:2.0:3.0").isPresent());
        assertTrue(CellStateRemainderSection.deadStampFor(
            restored, "I:crypt", "999:nope:0.0:0.0:0.0").isEmpty());
        assertTrue(CellStateRemainderSection.deadStampFor(
            restored, "E:1,2", "700:dead_guard:1.0:2.0:3.0").isEmpty());
        assertEquals(2, CellStateRemainderSection.deadStampsFor(restored, "I:crypt").size());
        assertTrue(CellStateRemainderSection.deadStampsFor(restored, "E:1,2").isEmpty());
    }

    @Test
    void preV20ReadsKeepDeadStampsEmpty() throws IOException {
        // Section-level: the v18+v19 body alone carries no stamps.
        CellStateRemainders legacy = readAll(writeAll(sample(), false), false);
        assertTrue(legacy.deadStamps().isEmpty());
        assertEquals(sample().spawnedRefs(), legacy.spawnedRefs());
        assertEquals(sample().movedBodies(), legacy.movedBodies());
        assertEquals(sample().deletedRefs(), legacy.deletedRefs());
    }

    @Test
    void lookupsFailOpenOnNulls() {
        assertTrue(CellStateRemainderSection.deadStampFor(
            null, "I:crypt", "700:x:1.0:2.0:3.0").isEmpty());
        assertTrue(CellStateRemainderSection.deadStampFor(
            sample(), "I:crypt", null).isEmpty());
        // Null cellKey reads as "" (the scalarsFor convention):
        // no row carries it, so empty rather than a match.
        assertTrue(CellStateRemainderSection.deadStampFor(
            sample(), null, "700:dead_guard:1.0:2.0:3.0").isEmpty());
        assertTrue(CellStateRemainderSection.deadStampsFor(null, "I:crypt").isEmpty());
    }

    @Test
    void emptyStampsWriteOneZeroCount() throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        CellStateRemainderSection.writeV20(out, CellStateRemainders.empty());
        out.flush();
        assertArrayEquals(new byte[] {0, 0, 0, 0}, baos.toByteArray());
        CellStateRemainders restored = CellStateRemainderSection.readV20(
            new DataInputStream(new ByteArrayInputStream(baos.toByteArray())),
            CellStateRemainders.empty());
        assertEquals(CellStateRemainders.empty(), restored);
    }
}
