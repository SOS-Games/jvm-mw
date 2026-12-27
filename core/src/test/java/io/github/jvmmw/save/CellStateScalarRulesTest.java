package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch AY W1: pure live-application rules for the CSTA cell
 * scalars in {@link CellStateRemainderSection} (effective water
 * level, respawn age/due, fog presence). Every rule is
 * fail-open: null remainders, an absent cell, an absent sub, or
 * the upstream application gate reads as a no-op. AW suppression
 * regression lives in {@link CellStateRemainderSectionTest}.
 */
class CellStateScalarRulesTest {

    private static CellStateRemainders.CellScalars scalars(
            boolean hasWater, float water, boolean hasFog, int fog,
            boolean hasRespawn, float respawnHour, int respawnDay,
            List<CellStateRemainders.FogTexture> textures) {
        return new CellStateRemainders.CellScalars("I:vault",
            hasWater, water, hasFog, fog, hasRespawn, respawnHour, respawnDay,
            true, -10f, -20f, 30f, 40f, true, 1.25f, true, 3.5f, -4.5f, textures);
    }

    private static CellStateRemainders.CellScalars vault() {
        return scalars(true, -123.5f, true, 1, true, 7.5f, 1234,
            List.of(new CellStateRemainders.FogTexture(2, -3, new byte[] {1, 2, 3, 4})));
    }

    private static CellStateRemainders remainders(CellStateRemainders.CellScalars... cells) {
        return new CellStateRemainders(List.of(), List.of(), List.of(), List.of(cells));
    }

    // ---- effectiveWaterLevel ----

    @Test
    void savedWaterWinsForInteriorWaterCarrier() {
        assertEquals(-123.5f,
            CellStateRemainderSection.effectiveWaterLevel(10f, true, true, vault()), 0f);
        // A stored 0 is a real level, distinct from an absent WLVL.
        CellStateRemainders.CellScalars zero =
            scalars(true, 0f, false, 0, false, 0f, 0, List.of());
        assertEquals(0f,
            CellStateRemainderSection.effectiveWaterLevel(10f, true, true, zero), 0f);
        assertEquals(-123.5f, CellStateRemainderSection.effectiveWaterLevel(
            10f, true, true, remainders(vault()), "I:vault"), 0f);
    }

    @Test
    void waterRuleNoOpsWhenAbsentOrGatedOff() {
        CellStateRemainders.CellScalars absent =
            scalars(false, 0f, false, 0, false, 0f, 0, List.of());
        // Absent WLVL / null scalars keep the loaded level.
        assertEquals(10f,
            CellStateRemainderSection.effectiveWaterLevel(10f, true, true, absent), 0f);
        assertEquals(10f,
            CellStateRemainderSection.effectiveWaterLevel(10f, true, true, (CellStateRemainders.CellScalars) null), 0f);
        // Exterior: upstream never applies saved water there.
        assertEquals(-1f,
            CellStateRemainderSection.effectiveWaterLevel(-1f, false, true, vault()), 0f);
        // Interior without water: never invent water over the -1 sentinel.
        assertEquals(-1f,
            CellStateRemainderSection.effectiveWaterLevel(-1f, true, false, vault()), 0f);
        // Remainders overload: absent cell, null remainders, null key.
        CellStateRemainders r = remainders(vault());
        assertEquals(10f, CellStateRemainderSection.effectiveWaterLevel(
            10f, true, true, r, "I:absent"), 0f);
        assertEquals(10f, CellStateRemainderSection.effectiveWaterLevel(
            10f, true, true, (CellStateRemainders) null, "I:vault"), 0f);
        assertEquals(10f, CellStateRemainderSection.effectiveWaterLevel(
            10f, true, true, r, null), 0f);
        assertEquals(10f, CellStateRemainderSection.effectiveWaterLevel(
            10f, true, true, CellStateRemainders.empty(), "I:vault"), 0f);
    }

    // ---- respawnAgeHours / respawnDue ----

    @Test
    void respawnAgeMatchesTimestampSubtraction() {
        // Same instant: zero.
        assertEquals(0.0,
            CellStateRemainderSection.respawnAgeHours(vault(), 7.5f, 1234).getAsDouble(), 0.0);
        // Hour borrow across a day: day 1234 07:30 -> day 1235 01:30 is 18h.
        assertEquals(18.0,
            CellStateRemainderSection.respawnAgeHours(vault(), 1.5f, 1235).getAsDouble(), 0.0);
        // Whole days plus hours, and a future timestamp ages negative.
        assertEquals(720.0,
            CellStateRemainderSection.respawnAgeHours(vault(), 7.5f, 1264).getAsDouble(), 0.0);
        assertEquals(-24.0,
            CellStateRemainderSection.respawnAgeHours(vault(), 7.5f, 1233).getAsDouble(), 0.0);
        assertEquals(720.0, CellStateRemainderSection.respawnAgeHours(
            remainders(vault()), "I:vault", 7.5f, 1264).getAsDouble(), 0.0);
    }

    @Test
    void respawnDueUsesStrictUpstreamThreshold() {
        // 24*30*1 = 720h; exactly at the threshold is NOT due (strict >).
        assertFalse(CellStateRemainderSection.respawnDue(vault(), 7.5f, 1264, 1));
        assertTrue(CellStateRemainderSection.respawnDue(vault(), 7.6f, 1264, 1));
        assertFalse(CellStateRemainderSection.respawnDue(vault(), 7.5f, 1234, 1));
        assertFalse(CellStateRemainderSection.respawnDue(vault(), 7.5f, 1000, 1));
        // Months scale the threshold: 3 months = 2160h.
        assertFalse(CellStateRemainderSection.respawnDue(vault(), 7.5f, 1264, 3));
        assertFalse(CellStateRemainderSection.respawnDue(vault(), 7.5f, 1324, 3));
        assertTrue(CellStateRemainderSection.respawnDue(vault(), 7.6f, 1324, 3));
        // Zero months: any positive age is due, zero age is not.
        assertFalse(CellStateRemainderSection.respawnDue(vault(), 7.5f, 1234, 0));
        assertTrue(CellStateRemainderSection.respawnDue(vault(), 7.6f, 1234, 0));
        // Remainders overload agrees.
        assertTrue(CellStateRemainderSection.respawnDue(
            remainders(vault()), "I:vault", 7.6f, 1264, 1));
    }

    @Test
    void respawnRulesNoOpWhenAbsent() {
        CellStateRemainders.CellScalars noRespawn =
            scalars(true, 5f, true, 1, false, 0f, 0, List.of());
        assertTrue(CellStateRemainderSection.respawnAgeHours(noRespawn, 0f, 99999).isEmpty());
        assertTrue(CellStateRemainderSection.respawnAgeHours(
            (CellStateRemainders.CellScalars) null, 0f, 99999).isEmpty());
        assertEquals(OptionalDouble.empty(),
            CellStateRemainderSection.respawnAgeHours(
                remainders(noRespawn), "I:vault", 0f, 99999));
        assertEquals(OptionalDouble.empty(), CellStateRemainderSection.respawnAgeHours(
            remainders(vault()), "I:absent", 0f, 99999));
        assertEquals(OptionalDouble.empty(), CellStateRemainderSection.respawnAgeHours(
            (CellStateRemainders) null, "I:vault", 0f, 99999));
        // Absent respawn is never due, even far in the future / zero months.
        assertFalse(CellStateRemainderSection.respawnDue(noRespawn, 0f, 99999, 1));
        assertFalse(CellStateRemainderSection.respawnDue(noRespawn, 0f, 99999, 0));
        assertFalse(CellStateRemainderSection.respawnDue(
            (CellStateRemainders.CellScalars) null, 0f, 99999, 1));
        assertFalse(CellStateRemainderSection.respawnDue(
            remainders(vault()), "I:absent", 0f, 99999, 1));
        assertFalse(CellStateRemainderSection.respawnDue(
            (CellStateRemainders) null, "I:vault", 0f, 99999, 1));
        // A NaN clock never becomes due (fail-open).
        assertFalse(CellStateRemainderSection.respawnDue(vault(), Float.NaN, 99999, 1));
    }

    // ---- fogPresent ----

    @Test
    void fogPresentRequiresStoredNonZeroFlag() {
        assertTrue(CellStateRemainderSection.fogPresent(vault()));
        assertTrue(CellStateRemainderSection.fogPresent(remainders(vault()), "I:vault"));
        // Flag stored as 0: no fog, even with textures attached.
        CellStateRemainders.CellScalars flagZero = scalars(false, 0f, true, 0,
            false, 0f, 0, List.of(new CellStateRemainders.FogTexture(0, 0, new byte[] {9})));
        assertFalse(CellStateRemainderSection.fogPresent(flagZero));
        // Flag absent: the stored int is the zero value and means nothing,
        // even if a foreign record left a non-zero int behind it and
        // textures are present.
        CellStateRemainders.CellScalars flagAbsent = scalars(false, 0f, false, 1,
            false, 0f, 0, List.of(new CellStateRemainders.FogTexture(0, 0, new byte[] {9})));
        assertFalse(CellStateRemainderSection.fogPresent(flagAbsent));
        // Textures alone never imply presence; neither does a bare flag
        // requirement on textures (empty-texture fog still counts).
        CellStateRemainders.CellScalars texturesOnly = scalars(false, 0f, false, 0,
            false, 0f, 0, List.of(new CellStateRemainders.FogTexture(0, 0, new byte[] {9})));
        assertFalse(CellStateRemainderSection.fogPresent(texturesOnly));
        CellStateRemainders.CellScalars flagNoTextures =
            scalars(false, 0f, true, 1, false, 0f, 0, List.of());
        assertTrue(CellStateRemainderSection.fogPresent(flagNoTextures));
        // Any non-zero stored flag counts (converter's own fog test).
        CellStateRemainders.CellScalars flagTwo =
            scalars(false, 0f, true, 2, false, 0f, 0, List.of());
        assertTrue(CellStateRemainderSection.fogPresent(flagTwo));
    }

    @Test
    void fogPresentNoOpsWhenAbsent() {
        assertFalse(CellStateRemainderSection.fogPresent(
            (CellStateRemainders.CellScalars) null));
        assertFalse(CellStateRemainderSection.fogPresent(
            remainders(vault()), "I:absent"));
        assertFalse(CellStateRemainderSection.fogPresent(
            (CellStateRemainders) null, "I:vault"));
        assertFalse(CellStateRemainderSection.fogPresent(
            remainders(vault()), null));
        assertFalse(CellStateRemainderSection.fogPresent(
            CellStateRemainders.empty(), "I:vault"));
    }
}
