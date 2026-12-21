package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/**
 * Swim-aware animation-group selection (batch next24 Slice 2): pure
 * state-to-group mapping over {@code NpcMannequin.swimAwareGroups(
 * swimming, moving, running)}, parent edit 1 beside {@code needsBaseClip}
 * (NpcMannequin.java:6209). That helper does not exist yet in the working
 * tree (syncWalkAnim at :6180-6202 still hardcodes "walkforward"/"idle");
 * these rows are written against the contract signature ahead of the
 * parent-only production edit.
 *
 * <p>Upstream @ f4bec41: movement groups character.cpp:125-186
 * ("swimwalkforward" :139-140, "swimrunforward" :157-158), idle groups
 * :248-263 ("idleswim" :253-254), selection :2296-2329 (swim forward
 * :2310-2312) and idle override :2374-2388 (:2382-2383 inwater ->
 * IdleSwim). Fallback strips "swim" first (:658-666), then run->walk
 * (:697-701); idle falls back to "idle" (:790-797). No swimup/swimdown
 * groups exist upstream (procedural pitch :2332-2343).
 *
 * <p>Truth table, (swimming, moving, running) -> candidate[0] -> list:
 * (T,T,T) -> swimrunforward -> [swimrunforward, runforward, walkforward, idle]
 * (T,T,F) -> swimwalkforward -> [swimwalkforward, walkforward, idle]
 * (T,F,T) -> idleswim -> [idleswim, idle]
 * (T,F,F) -> idleswim -> [idleswim, idle]
 * (F,T,T) -> runforward -> [runforward, walkforward, idle]
 * (F,T,F) -> walkforward -> [walkforward, idle]
 * (F,F,T) -> idle -> [idle]
 * (F,F,F) -> idle -> [idle]
 * Running without moving selects no movement group (idle override
 * wins upstream), so the two (T,F,*) rows ignore the running flag.
 *
 * <p>Row (b) of the contract (feet boundary -116.2 dry / -116.21
 * swimming at level -1, halfZ 64) is skipped: the anim predicate seam
 * {@code actorSwimmingForAnim} is a private instance method (parent
 * edit 2), not an extracted pure static, so there is no pure seam to
 * row-test here. WaterRulesTest.swimmingCases already asserts that
 * boundary against WaterRules.isSwimming (WaterRules.java:38-40).
 * Actual pose/blend and whether shipped base_anim kf files contain
 * the swim groups are not headless-verifiable (GL-manual close-out).
 */
class NpcSwimAnimTest {

    // (T,T,T): swimrunforward, then strip "swim" -> runforward, then
    // run->walk -> walkforward, then idle (character.cpp:658-666,697-701).
    // (T,T,F): swimwalkforward, then strip "swim" -> walkforward, then idle.
    @Test
    void swimmingMovingCandidates() {
        assertArrayEquals(new String[]{"swimrunforward", "runforward", "walkforward", "idle"},
            NpcMannequin.swimAwareGroups(true, true, true));
        assertArrayEquals(new String[]{"swimwalkforward", "walkforward", "idle"},
            NpcMannequin.swimAwareGroups(true, true, false));
    }

    // (T,F,T) and (T,F,F): idleswim, then idle fallback
    // (character.cpp:790-797); running is ignored when not moving.
    @Test
    void swimmingStillCandidates() {
        assertArrayEquals(new String[]{"idleswim", "idle"},
            NpcMannequin.swimAwareGroups(true, false, true));
        assertArrayEquals(new String[]{"idleswim", "idle"},
            NpcMannequin.swimAwareGroups(true, false, false));
    }

    // Dry rows keep the pre-slice order: (F,T,T) runforward -> walkforward
    // -> idle (run->walk, :697-701); (F,T,F) walkforward -> idle;
    // (F,F,*) idle only.
    @Test
    void dryCandidates() {
        assertArrayEquals(new String[]{"runforward", "walkforward", "idle"},
            NpcMannequin.swimAwareGroups(false, true, true));
        assertArrayEquals(new String[]{"walkforward", "idle"},
            NpcMannequin.swimAwareGroups(false, true, false));
        assertArrayEquals(new String[]{"idle"},
            NpcMannequin.swimAwareGroups(false, false, true));
        assertArrayEquals(new String[]{"idle"},
            NpcMannequin.swimAwareGroups(false, false, false));
    }
}
