package io.github.jvmmw.save;

import io.github.jvmmw.actor.PlayerMarkedPosition;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Batch BV slice D: exterior Mark worldspace re-derivation.
 * Upstream stores no worldspace on the mark (esm3/player.cpp:91-95
 * writes the MARK pos/rot composite plus the cell NAME RefId;
 * components/esm/position.hpp:11-16 @ f4bec41) and re-derives it
 * from the resolved content cell at load
 * (mwworld/player.cpp:399-402 @ f4bec41; Cell::getWorldSpace,
 * mwworld/cell.hpp:51 @ f4bec41). A converted exterior tail rides
 * with an empty worldspace; {@code withWorldSpaceDerivedFrom}
 * fills it from a grid resolver and fails open otherwise.
 * {@code Tail.validated} neither rejects nor fills on
 * worldspace (mwworld/player.cpp:393-407 @ f4bec41).
 */
class MarkedPositionWorldSpaceTest {

    private static MarkedPositionSection.Tail exteriorEmptyWorldSpace() {
        // Grid (1, -1) at 8192 units per cell; converted shape (empty worldspace).
        return new MarkedPositionSection.Tail(true, 9000f, -100f, 64f, -0.5f, "", "", false, 1, -1);
    }

    private static MarkedPositionSection.Tail interiorTail() {
        return new MarkedPositionSection.Tail(true, 10f, 20f, 30f, 1.25f,
            "Balmora, Crown Office", "", true, 0, 0);
    }

    @Test
    void resolverHitFillsWorldSpaceAndPreservesGridAndPose() {
        MarkedPositionSection.Tail tail = exteriorEmptyWorldSpace();
        BiFunction<Integer, Integer, Optional<String>> resolver =
            (gx, gy) -> gx == 1 && gy == -1 ? Optional.of("Tribunal") : Optional.empty();
        MarkedPositionSection.Tail filled = tail.withWorldSpaceDerivedFrom(resolver);
        assertEquals(new MarkedPositionSection.Tail(
            true, 9000f, -100f, 64f, -0.5f, "", "Tribunal", false, 1, -1), filled);
        assertEquals("Tribunal", filled.toMarkedPosition().worldSpaceId());
        assertEquals(1, filled.gridX());
        assertEquals(-1, filled.gridY());
    }

    @Test
    void resolverMissFailsOpen() {
        MarkedPositionSection.Tail tail = exteriorEmptyWorldSpace();
        assertSame(tail, tail.withWorldSpaceDerivedFrom((gx, gy) -> Optional.empty()));
        assertSame(tail, tail.withWorldSpaceDerivedFrom((gx, gy) -> Optional.of("")));
        assertSame(tail, tail.withWorldSpaceDerivedFrom((gx, gy) -> Optional.of("  ")));
        assertSame(tail, tail.withWorldSpaceDerivedFrom((gx, gy) -> Optional.ofNullable(null)));
    }

    @Test
    void nullAndThrowingResolversFailOpen() {
        MarkedPositionSection.Tail tail = exteriorEmptyWorldSpace();
        assertSame(tail, tail.withWorldSpaceDerivedFrom(null));
        assertSame(tail, tail.withWorldSpaceDerivedFrom((gx, gy) -> null));
        assertSame(tail, tail.withWorldSpaceDerivedFrom((gx, gy) -> {
            throw new IllegalStateException("no content");
        }));
    }

    @Test
    void interiorTailPassesThroughUnconsulted() {
        MarkedPositionSection.Tail tail = interiorTail();
        AtomicBoolean consulted = new AtomicBoolean(false);
        MarkedPositionSection.Tail out = tail.withWorldSpaceDerivedFrom((gx, gy) -> {
            consulted.set(true);
            return Optional.of("Tribunal");
        });
        assertSame(tail, out);
        assertEquals(false, consulted.get());
    }

    @Test
    void alreadyFilledAndNoMarkPassThrough() {
        MarkedPositionSection.Tail filled = new MarkedPositionSection.Tail(
            true, 9000f, -100f, 64f, -0.5f, "", "Morrowind", false, 1, -1);
        assertSame(filled, filled.withWorldSpaceDerivedFrom((gx, gy) -> Optional.of("Tribunal")));
        MarkedPositionSection.Tail noMark = MarkedPositionSection.Tail.defaults();
        assertSame(noMark, noMark.withWorldSpaceDerivedFrom(
            (gx, gy) -> Optional.of("Tribunal")));
        // A live mark carrying its worldspace keeps it through Tail.of + re-derivation.
        PlayerMarkedPosition.MarkedPosition live = new PlayerMarkedPosition.MarkedPosition(
            9000f, -100f, 64f, -0.5f, "", "Tribunal", false);
        MarkedPositionSection.Tail fromLive = MarkedPositionSection.Tail.of(live);
        assertSame(fromLive, fromLive.withWorldSpaceDerivedFrom((gx, gy) -> Optional.of("Other")));
    }
}
