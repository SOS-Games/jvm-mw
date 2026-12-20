package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Batch next14 slice 3 (Area D2) — {@code activate-dist} override knob,
 * pure seam only. Headless float table over the real {@link DoorSwing}
 * statics, shape precedent {@code TelekinesisPickTest.java}. No scene
 * nodes and no GL: the four call sites that will pass
 * {@code DebugVars.activateDist} ({@code CellSceneBuilder.java:1101}
 * {@code activationBaseDistance}, verified 1-arg today;
 * {@code NpcMannequin.java:4686} corpse, {@code :6272} R-escort,
 * {@code :6319} NPC-dialogue caps, likewise verified 1-arg) need a
 * loaded cell and live scene to exercise end to end, so the repointed
 * picks get the GL-manual close-out below instead of a mirror here.
 *
 * <p>Parent wiring under test (post-edit API, compile failure until it
 * lands is expected): the pure overload
 * {@code DoorSwing.maxActivateDistance(float override, Object gmstValue)}.
 * {@code override >= 0f} wins verbatim — 0 is legal and means nothing
 * is in range; NaN fails {@code >= 0} and falls through safely. Any
 * negative override delegates to the existing 1-arg logic
 * ({@code DoorSwing.java:34-42} current body: a {@code Number} with
 * value &gt; 0 returns its float value, everything else — null, a
 * numeric-looking String, zero or negative — falls back to
 * {@code MAX_ACTIVATE = 192f} at {@code DoorSwing.java:27}). The 1-arg
 * overload stays for compatibility and is pinned unchanged at the end.
 *
 * <p>Upstream anchors @ f4bec41: {@code World::getMaxActivationDistance}
 * returns the {@code mActivationDistanceOverride} when
 * {@code >= 0} ({@code worldimp.cpp:885-886}, read verbatim at
 * {@code apps/openmw/mwworld/worldimp.cpp:883-891}), else the GMST
 * {@code iMaxActivateDist} int ({@code :888-890}). Provenance: CLI int
 * default −1 ({@code apps/openmw/options.cpp:93}, "activation distance
 * override") → {@code engine.setActivationDistanceOverride}
 * ({@code apps/openmw/main.cpp:157}). Telekinesis composes on the
 * resolved base ({@code worldimp.cpp:916}: base +
 * {@code feetToGameUnits(magnitude)} = base + magnitude × 22;
 * {@code DoorSwing.telekinesisMaxDistance}, {@code DoorSwing.java:48-50}),
 * so an override base extends exactly like a GMST base.
 *
 * <p>Stated limitations / deferred halves (contract slice 3):
 * {@code DebugVars.activateDist} plumbing is the sibling suite
 * {@code ActivateDistDebugVarsTest}; the trap gate reads no helper
 * today and stays unwired in this slice; no {@code SettingsCatalog}
 * entry and no startup-arg flag by design (upstream knob is CLI-only,
 * {@code DebugVars} is the faithful analog); D1 pickWinner
 * unification deferred whole. GL-manual close-out: with
 * {@code -Djvmmw.debug.activateDist=500} a door at ~300 opens without
 * telekinesis; {@code =50} makes a door at 100 report "activate none
 * in range"; {@code =0} activates nothing; unset keeps today's GMST
 * behavior exactly (default −1 preserves it, including a modded GMST
 * 256); a mid-session console set applies on the next E press (reads
 * are per-pick, uncached); corpse/dialogue/R-escort ranges stretch
 * and shrink consistently with doors.
 */
class ActivateDistOverrideTest {

    // ---- (a) Override wins over the GMST value ----
    // Contract table: override -1 + GMST 256 -> 256 (row (b) below for the
    // fall-through side); 0 + 256 -> 0; 300 + 256 -> 300.

    @Test
    void nonNegativeOverrideWinsOverGmst() {
        assertEquals(0f, DoorSwing.maxActivateDistance(0f, Integer.valueOf(256)), 1e-6f);
        assertEquals(300f, DoorSwing.maxActivateDistance(300f, Integer.valueOf(256)), 1e-6f);
        // Any non-negative override is returned verbatim, however small.
        assertEquals(0.5f, DoorSwing.maxActivateDistance(0.5f, Integer.valueOf(256)), 1e-6f);
        // Override 0 also beats a zero GMST (no fallback resurrects range).
        assertEquals(0f, DoorSwing.maxActivateDistance(0f, Integer.valueOf(0)), 1e-6f);
    }

    @Test
    void overrideWinsOverAbsentOrJunkGmst() {
        assertEquals(0f, DoorSwing.maxActivateDistance(0f, null), 1e-6f);
        assertEquals(300f, DoorSwing.maxActivateDistance(300f, "256"), 1e-6f);
        assertEquals(300f, DoorSwing.maxActivateDistance(300f, Boolean.TRUE), 1e-6f);
    }

    // ---- (b) Absent override (-1) falls through to the 1-arg GMST logic ----

    @Test
    void minusOneOverrideFallsThroughToGmstValue() {
        // Contract row: override -1 + GMST 256 -> 256, for every Number type
        // the 1-arg logic accepts (TelekinesisPickTest (g) precedent).
        assertEquals(256f, DoorSwing.maxActivateDistance(-1f, Integer.valueOf(256)), 1e-6f);
        assertEquals(256f, DoorSwing.maxActivateDistance(-1f, Float.valueOf(256f)), 1e-6f);
        assertEquals(256f, DoorSwing.maxActivateDistance(-1f, Double.valueOf(256.0)), 1e-6f);
        assertEquals(256f, DoorSwing.maxActivateDistance(-1f, Long.valueOf(256L)), 1e-6f);
        assertEquals(100f, DoorSwing.maxActivateDistance(-1f, Integer.valueOf(100)), 1e-6f);
    }

    @Test
    void minusOneOverrideFallsThroughToMaxActivateFallback() {
        // Contract rows: -1 + null -> 192; -1 + "256" String -> 192.
        assertEquals(192f, DoorSwing.MAX_ACTIVATE);
        assertEquals(192f, DoorSwing.maxActivateDistance(-1f, null), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance(-1f, "256"), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance(-1f, Boolean.TRUE), 1e-6f);
        // Zero/negative GMST values keep the 1-arg fallback (no override rescue).
        assertEquals(192f, DoorSwing.maxActivateDistance(-1f, Integer.valueOf(0)), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance(-1f, Integer.valueOf(-5)), 1e-6f);
    }

    // ---- (c) Other negative and NaN overrides fall through the same way ----
    // Upstream compares the stored int with >= 0 (worldimp.cpp:885 @ f4bec41);
    // NaN fails that compare in float form and must not win.

    @Test
    void negativeAndNanOverridesFallThrough() {
        assertEquals(256f, DoorSwing.maxActivateDistance(-9f, Integer.valueOf(256)), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance(-9f, null), 1e-6f);
        // Just below the boundary is still absent.
        assertEquals(256f, DoorSwing.maxActivateDistance(-0.5f, Integer.valueOf(256)), 1e-6f);
        // NaN fails >= 0: GMST wins when present, fallback otherwise.
        assertEquals(256f, DoorSwing.maxActivateDistance(Float.NaN, Integer.valueOf(256)), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance(Float.NaN, null), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance(Float.NaN, "256"), 1e-6f);
    }

    // ---- (d) Telekinesis composes unchanged on the resolved base ----
    // worldimp.cpp:916 @ f4bec41: getFocusObject(base + feetToGameUnits(mag));
    // DoorSwing.java:48-50: base + mag * 22.

    @Test
    void telekinesisMaxDistanceComposesOnResolvedBase() {
        // Override base 300 extends like any base: 300 + 10*22.
        assertEquals(520f, DoorSwing.telekinesisMaxDistance(
            DoorSwing.maxActivateDistance(300f, Integer.valueOf(256)), 10f), 1e-6f);
        // Override 0 still extends arithmetically (the pick range is 0+22*mag;
        // the beyond-base gate compares against the 0 base, unchanged).
        assertEquals(220f, DoorSwing.telekinesisMaxDistance(
            DoorSwing.maxActivateDistance(0f, Integer.valueOf(256)), 10f), 1e-6f);
        // Fall-through bases compose exactly as before the knob existed.
        assertEquals(476f, DoorSwing.telekinesisMaxDistance(
            DoorSwing.maxActivateDistance(-1f, Integer.valueOf(256)), 10f), 1e-6f);
        assertEquals(412f, DoorSwing.telekinesisMaxDistance(
            DoorSwing.maxActivateDistance(-1f, null), 10f), 1e-6f);
        assertEquals(300f, DoorSwing.telekinesisMaxDistance(
            DoorSwing.maxActivateDistance(300f, Integer.valueOf(256)), 0f), 1e-6f);
    }

    // ---- (e) 1-arg compatibility: existing pins survive verbatim ----
    // TelekinesisPickTest (g) already pins this table; one row here guards
    // the overload split itself (single-arg calls must keep resolving to
    // the retained 1-arg method, not the new 2-arg one).

    @Test
    void oneArgMaxActivateDistanceUnchanged() {
        assertEquals(256f, DoorSwing.maxActivateDistance(Integer.valueOf(256)), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance(null), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance("256"), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance(Integer.valueOf(0)), 1e-6f);
    }
}
