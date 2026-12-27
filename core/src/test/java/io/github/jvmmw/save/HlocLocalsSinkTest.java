package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch AX W1 pins for {@link HlocLocalsSink}: holder entries map
 * to {@link ScriptStateSection.ScriptLocals} in holder order with
 * variable rows verbatim; deleted takeKeys drop, unresolvable
 * script ids (null/blank/throwing resolver) skip fail-open, and
 * null/empty inputs are no-ops. Script resolution stands in for
 * upstream {@code Class::getScript} at load
 * ({@code livecellref.cpp:71-83 @ f4bec41}) via the integrator
 * resolver, since no script id lives in an {@code HLOC} block.
 */
class HlocLocalsSinkTest {

    private static CellRefScriptLocals.Entry entry(
            String cellKey, String takeKey, String refId,
            List<ScriptStateSection.SavedVar> variables) {
        return new CellRefScriptLocals.Entry(cellKey, takeKey, 1, 0, refId, variables);
    }

    private static ScriptStateSection.SavedVar var(String name, byte type, int i, float f) {
        return new ScriptStateSection.SavedVar(name, type, i, f);
    }

    @Test
    void happyPathPreservesHolderOrderAndVariablesVerbatim() {
        // Deliberately unsorted holder order: the sink must not re-sort.
        var holder = new CellRefScriptLocals(List.of(
            entry("I:beta", "5:scripted_door:1.0:2.0:3.0", "scripted_door",
                List.of(var("count", (byte) 0, -3, 0f), var("rate", (byte) 2, 0, 2.5f))),
            entry("I:alpha", "9:scripted_chest:4.0:5.0:6.0", "scripted_chest",
                List.of(var("stage", (byte) 1, 11, 0f))),
            entry("I:empty", "3:plain_ref:0.0:0.0:0.0", "plain_ref", List.of())));
        Map<String, String> scripts = Map.of(
            "scripted_door", "door_script",
            "scripted_chest", "chest_script",
            "plain_ref", "plain_script");

        var mapped = HlocLocalsSink.map(holder, e -> scripts.get(e.refId()));

        assertEquals(List.of(
                new ScriptStateSection.ScriptLocals("5:scripted_door:1.0:2.0:3.0",
                    "door_script",
                    List.of(var("count", (byte) 0, -3, 0f), var("rate", (byte) 2, 0, 2.5f))),
                new ScriptStateSection.ScriptLocals("9:scripted_chest:4.0:5.0:6.0",
                    "chest_script",
                    List.of(var("stage", (byte) 1, 11, 0f))),
                new ScriptStateSection.ScriptLocals("3:plain_ref:0.0:0.0:0.0",
                    "plain_script", List.of())),
            mapped);
        assertThrows(UnsupportedOperationException.class,
            () -> mapped.add(new ScriptStateSection.ScriptLocals("k", "s", List.of())));
    }

    @Test
    void deletedTakeKeysAreDropped() {
        var holder = new CellRefScriptLocals(List.of(
            entry("I:vault", "7:gone_chest:4.0:5.0:6.0", "gone_chest",
                List.of(var("x", (byte) 1, 1, 0f))),
            entry("I:vault", "8:kept_chest:1.0:2.0:3.0", "kept_chest",
                List.of(var("y", (byte) 1, 2, 0f)))));

        var bySet = HlocLocalsSink.map(holder, e -> "s_" + e.refId(),
            Set.of("7:gone_chest:4.0:5.0:6.0"));
        assertEquals(List.of(new ScriptStateSection.ScriptLocals(
                "8:kept_chest:1.0:2.0:3.0", "s_kept_chest",
                List.of(var("y", (byte) 1, 2, 0f)))),
            bySet);

        // Null deleted set drops nothing.
        assertEquals(2, HlocLocalsSink.map(holder, e -> "s", (Set<String>) null).size());
        assertEquals(2, HlocLocalsSink.map(holder, e -> "s").size());
    }

    @Test
    void deletedRefsRemainderDropsMatchingEntries() {
        var holder = new CellRefScriptLocals(List.of(
            entry("I:vault", "7:gone_chest:4.0:5.0:6.0", "gone_chest", List.of()),
            entry("I:vault", "8:kept_chest:1.0:2.0:3.0", "kept_chest", List.of())));
        var remainders = new CellStateRemainders(
            List.of(new CellStateRemainders.DeletedRef("I:vault",
                "7:gone_chest:4.0:5.0:6.0", 7, 0, "gone_chest", 4f, 5f, 6f, true, 0)),
            List.of(), List.of(), List.of());

        assertEquals(Set.of("7:gone_chest:4.0:5.0:6.0"),
            HlocLocalsSink.deletedTakeKeys(remainders));
        assertEquals(Set.of(), HlocLocalsSink.deletedTakeKeys(null));
        assertEquals(Set.of(), HlocLocalsSink.deletedTakeKeys(CellStateRemainders.empty()));

        var mapped = HlocLocalsSink.map(holder, e -> "s", remainders);
        assertEquals(List.of(new ScriptStateSection.ScriptLocals(
                "8:kept_chest:1.0:2.0:3.0", "s", List.of())),
            mapped);
        assertEquals(2, HlocLocalsSink.map(holder, e -> "s",
            (CellStateRemainders) null).size());
    }

    @Test
    void unresolvableEntriesAreSkippedFailOpen() {
        var holder = new CellRefScriptLocals(List.of(
            entry("I:a", "1:nullref:0.0:0.0:0.0", "nullref", List.of()),
            entry("I:a", "2:emptyref:0.0:0.0:0.0", "emptyref", List.of()),
            entry("I:a", "3:blankref:0.0:0.0:0.0", "blankref", List.of()),
            entry("I:a", "4:boomref:0.0:0.0:0.0", "boomref", List.of()),
            entry("I:a", "5:goodref:0.0:0.0:0.0", "goodref", List.of())));
        HlocLocalsSink.ScriptIdResolver resolver = entry -> {
            return switch (entry.refId()) {
                case "emptyref" -> "";
                case "blankref" -> "  ";
                case "boomref" -> throw new IllegalStateException("no esm");
                case "goodref" -> "good_script";
                default -> null;
            };
        };

        assertEquals(List.of(new ScriptStateSection.ScriptLocals(
                "5:goodref:0.0:0.0:0.0", "good_script", List.of())),
            HlocLocalsSink.map(holder, resolver));
    }

    @Test
    void nullAndEmptyInputsAreNoOps() {
        HlocLocalsSink.ScriptIdResolver resolver = e -> "s";

        assertTrue(HlocLocalsSink.map(null, resolver).isEmpty());
        assertTrue(HlocLocalsSink.map(null, resolver, Set.of("k")).isEmpty());
        assertTrue(HlocLocalsSink.map(null, resolver,
            CellStateRemainders.empty()).isEmpty());
        assertTrue(HlocLocalsSink.map(CellRefScriptLocals.empty(), resolver).isEmpty());
        assertTrue(HlocLocalsSink.map(new CellRefScriptLocals(List.of()), resolver).isEmpty());
        assertTrue(HlocLocalsSink.map(new CellRefScriptLocals(null), resolver).isEmpty());

        var holder = new CellRefScriptLocals(List.of(
            entry("I:a", "1:r:0.0:0.0:0.0", "r", List.of())));
        assertTrue(HlocLocalsSink.map(holder, null).isEmpty());
        assertTrue(HlocLocalsSink.map(holder, null, Set.of()).isEmpty());
        assertTrue(HlocLocalsSink.map(holder, null, CellStateRemainders.empty()).isEmpty());
    }

    @Test
    void resolverSeesRefIndexAndContentFile() {
        var holder = new CellRefScriptLocals(List.of(
            new CellRefScriptLocals.Entry("E:3,-2", "42:door:0.0:0.0:0.0",
                42, 2, "door", List.of(var("x", (byte) 1, 9, 0f)))));

        var mapped = HlocLocalsSink.map(holder,
            e -> e.refIndex() + ":" + e.refContentFile() + ":" + e.cellKey());

        assertEquals(List.of(new ScriptStateSection.ScriptLocals(
                "42:door:0.0:0.0:0.0", "42:2:E:3,-2",
                List.of(var("x", (byte) 1, 9, 0f)))),
            mapped);
    }
}
