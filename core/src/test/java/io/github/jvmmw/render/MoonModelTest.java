package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch next23 Slice 2A — pure moon math port rows.
 *
 * <p>Written against the contract API in
 * {@code uitest/batch_next23_contract.md} Slice 2A, which does not exist
 * yet: parent lands {@code render/MoonModel.java} first (compile failure
 * until then is expected, never run gradle in worker steps). Assumed
 * shape, all from the contract's parent-edit list: explicit-params ctor
 * {@code MoonModel(fadeInStart, fadeInFinish, fadeOutStart, fadeOutFinish,
 * axisOffset, speed, dailyIncrement, fadeStartAngle, fadeEndAngle,
 * moonShadowEarlyFadeAngle)}; nested {@code enum Phase} and nested
 * {@code MoonState} with fields {@code rotationFromHorizon,
 * rotationFromNorth, phase, shadowBlend, moonAlpha}; instance helpers
 * {@code calculateState(int,float)}, {@code angle(int,float)},
 * {@code moonRiseHour(int)}, {@code moonPhaseHour(int)},
 * {@code phase(int,float)}, {@code rotation(float)},
 * {@code shadowBlend(float)}, {@code hourlyAlpha(float)},
 * {@code earlyMoonShadowAlpha(float)}, {@code isVisible(int,float)}
 * (package-visible at least, same package as this test); statics
 * {@code phaseInt(Phase)}, {@code phaseTextureName(boolean,Phase)} and
 * {@code circleMaskTextureName(boolean)} (mask-helper name chosen here —
 * the contract names the values but no method; parent to match or rename
 * this one call site). {@code fromFallback(String)} baked defaults are
 * deliberately not pinned: the contract test list names no row for it and
 * it reads the process-global fallback map.
 *
 * <p>Upstream anchors @ f4bec41:
 * // OpenMW apps/openmw/mwworld/weather.hpp:263-294 @ f4bec41 — MoonModel
 * fields and helper set.
 * // OpenMW apps/openmw/mwworld/weather.cpp:359-403 @ f4bec41 — explicit
 * ctor (parameter order) plus clamps speed >= 180/23/15 (:376,398) and
 * dailyIncrement fmod 24 (:380,402).
 * // OpenMW apps/openmw/mwworld/weather.cpp:405-414 @ f4bec41 —
 * calculateState composition order.
 * // OpenMW apps/openmw/mwworld/weather.cpp:416-463 @ f4bec41 — angle,
 * reset to 0 at >= 180 (:456-460).
 * // OpenMW apps/openmw/mwworld/weather.cpp:465-482 @ f4bec41 —
 * moonPhaseHour; :484-503 moonRiseHour (startDay 16, :491);
 * :505-511 rotation 15*speed*h; :513-523 phase ((day/3)%8 /
 * ((day+1)/3)%8); :525-529 isVisible; :531-552 shadowBlend;
 * :554-575 hourlyAlpha (oneMinute 0.0167, :557-558);
 * :577-596 earlyMoonShadowAlpha.
 * // OpenMW apps/openmw/mwrender/skyutil.hpp:88-99 @ f4bec41 — Phase
 * enum order Full=0 .. WaxingGibbous=7 (upstream also has
 * Unspecified=8 at :98; ordinals 0..7 pinned here, length not pinned).
 * // OpenMW apps/openmw/mwrender/skyutil.cpp:933-956 @ f4bec41 —
 * getPhaseInt mapping; :958-1016 setPhase texture names and masks.
 * // OpenMW apps/openmw_tests/mwworld/testweather.cpp:14-284 @ f4bec41 —
 * Masser 8 transitions; :288-558 Secunda 8 transitions; :560-730 the 5
 * OFFSETS alpha-sign rows. Ctor params at :34-35 (Masser) and the
 * Secunda blocks (e.g. :290-299). Inputs transcribed verbatim as
 * (gameDay, gameHour) pairs: upstream TimeStamp += total hours
 * (timestamp.hpp:20-21 hour [0,23), day >= 0), so 24*2+11+56/60 is
 * day 2, hour 11+56/60 here.
 * // OpenMW files/openmw.cfg:499-521 @ f4bec41 — baked defaults the
 * upstream test params mirror (Secunda :499-509, Masser :510-520).
 *
 * <p>Hand-computation anchors used below (Masser speed 0.5 clamps to
 * 180/23/15 = 0.52173913, so rotation(1) = 15*speed = 180/23 =
 * 7.826087 deg/h; Secunda speed 0.6 is above the floor, rotation(1) =
 * 9.0): Masser moonPhaseHour(2) = ((140.5 - 54.782609) / 7.826087) + 1
 * = 10.952778 + 1 = 11.952778 (11:57.167), which is why the upstream
 * asserts straddle 11:56 -> 11:58; Secunda moonPhaseHour(2) =
 * ((150.5 - 32.4) / 9) + 1.2 = 13.122222 + 1.2 = 14.322222 (14:19.333),
 * straddled by 14:18 -> 14:20.
 *
 * <p>GL-only (not covered here, per contract): placement azimuth /
 * smoothness (D-S2-2), mask+phase blending look, reflection inclusion
 * (D-S2-3), installed-data texture presence, sunglare (deferred whole).
 */
class MoonModelTest {
    private static final float EPS = 1e-4f;

    /** Upstream test params, testweather.cpp:16-25,34-35; openmw.cfg:510-520. */
    private static MoonModel masser() {
        return new MoonModel(14.0f, 15.0f, 7.0f, 10.0f, 35.0f, 0.5f, 1.0f, 50.0f, 40.0f, 0.5f);
    }

    /** Upstream test params, testweather.cpp:290-299,308-309; openmw.cfg:499-509. */
    private static MoonModel secunda() {
        return new MoonModel(14.0f, 15.0f, 7.0f, 10.0f, 50.0f, 0.6f, 1.2f, 50.0f, 30.0f, 0.5f);
    }

    private static void assertPhase(MoonModel moon, int day, float hour, MoonModel.Phase expected) {
        assertEquals(expected, moon.calculateState(day, hour).phase,
            "day " + day + " hour " + hour);
    }

    // ---- Masser transitions, transcribed from testweather.cpp:14-284 ----

    @Test
    void masserFullToWaningGibbous() {
        // testweather.cpp:27-45. Days 2 and 26, 11:56 -> 0, 11:58 -> 1.
        // Hand check: moonPhaseHour(2) = 11.952778 (header), so 11:56
        // takes (2/3)%8 = 0 and 11:58 takes ((2+1)/3)%8 = 1 (weather.cpp:520-522).
        MoonModel moon = masser();
        assertPhase(moon, 2, 11f + 56f / 60f, MoonModel.Phase.Full);
        assertPhase(moon, 2, 11f + 58f / 60f, MoonModel.Phase.WaningGibbous);
        assertPhase(moon, 26, 11f + 56f / 60f, MoonModel.Phase.Full);
        assertPhase(moon, 26, 11f + 58f / 60f, MoonModel.Phase.WaningGibbous);
    }

    @Test
    void masserWaningGibbousToThirdQuarter() {
        // testweather.cpp:61-79. Day 4 23:59 -> 1; day 5 00:01 -> 2 (+24d repeat).
        // Midnight rows: moon invisible at midnight on both days
        // (earlyMoonShadowAlpha(angle(day,0)) = 0), so moonPhaseHour = 0
        // (weather.cpp:470-471) and phase() is the bare day formula:
        // day 4 -> ((4+1)/3)%8 = 1; day 5 -> ((5+1)/3)%8 = 2.
        MoonModel moon = masser();
        assertPhase(moon, 4, 23f + 59f / 60f, MoonModel.Phase.WaningGibbous);
        assertPhase(moon, 5, 1f / 60f, MoonModel.Phase.ThirdQuarter);
        assertPhase(moon, 28, 23f + 59f / 60f, MoonModel.Phase.WaningGibbous);
        assertPhase(moon, 29, 1f / 60f, MoonModel.Phase.ThirdQuarter);
    }

    @Test
    void masserThirdQuarterToWaningCrescent() {
        // testweather.cpp:95-113. Day 7 23:59 -> 2; day 8 00:01 -> 3 (+24d).
        // Midnight formula as above: ((7+1)/3)%8 = 2; ((8+1)/3)%8 = 3.
        MoonModel moon = masser();
        assertPhase(moon, 7, 23f + 59f / 60f, MoonModel.Phase.ThirdQuarter);
        assertPhase(moon, 8, 1f / 60f, MoonModel.Phase.WaningCrescent);
        assertPhase(moon, 31, 23f + 59f / 60f, MoonModel.Phase.ThirdQuarter);
        assertPhase(moon, 32, 1f / 60f, MoonModel.Phase.WaningCrescent);
    }

    @Test
    void masserWaningCrescentToNew() {
        // testweather.cpp:129-147. Day 10 23:59 -> 3; day 11 00:01 -> 4 (+24d).
        // ((10+1)/3)%8 = 3 (int division 11/3 = 3); ((11+1)/3)%8 = 4.
        MoonModel moon = masser();
        assertPhase(moon, 10, 23f + 59f / 60f, MoonModel.Phase.WaningCrescent);
        assertPhase(moon, 11, 1f / 60f, MoonModel.Phase.New);
        assertPhase(moon, 34, 23f + 59f / 60f, MoonModel.Phase.WaningCrescent);
        assertPhase(moon, 35, 1f / 60f, MoonModel.Phase.New);
    }

    @Test
    void masserNewToWaxingCrescent() {
        // testweather.cpp:163-181. Day 13 23:59 -> 4; day 14 00:01 -> 5 (+24d).
        // ((13+1)/3)%8 = 4 (14/3 = 4); ((14+1)/3)%8 = 5.
        MoonModel moon = masser();
        assertPhase(moon, 13, 23f + 59f / 60f, MoonModel.Phase.New);
        assertPhase(moon, 14, 1f / 60f, MoonModel.Phase.WaxingCrescent);
        assertPhase(moon, 37, 23f + 59f / 60f, MoonModel.Phase.New);
        assertPhase(moon, 38, 1f / 60f, MoonModel.Phase.WaxingCrescent);
    }

    @Test
    void masserWaxingCrescentToFirstQuarter() {
        // testweather.cpp:197-215. Day 17, 2:56 -> 5; 2:58 -> 6 (+24d).
        MoonModel moon = masser();
        assertPhase(moon, 17, 2f + 56f / 60f, MoonModel.Phase.WaxingCrescent);
        assertPhase(moon, 17, 2f + 58f / 60f, MoonModel.Phase.FirstQuarter);
        assertPhase(moon, 41, 2f + 56f / 60f, MoonModel.Phase.WaxingCrescent);
        assertPhase(moon, 41, 2f + 58f / 60f, MoonModel.Phase.FirstQuarter);
    }

    @Test
    void masserFirstQuarterToWaxingGibbous() {
        // testweather.cpp:231-249. Day 20, 5:56 -> 6; 5:58 -> 7 (+24d).
        MoonModel moon = masser();
        assertPhase(moon, 20, 5f + 56f / 60f, MoonModel.Phase.FirstQuarter);
        assertPhase(moon, 20, 5f + 58f / 60f, MoonModel.Phase.WaxingGibbous);
        assertPhase(moon, 44, 5f + 56f / 60f, MoonModel.Phase.FirstQuarter);
        assertPhase(moon, 44, 5f + 58f / 60f, MoonModel.Phase.WaxingGibbous);
    }

    @Test
    void masserWaxingGibbousToFull() {
        // testweather.cpp:265-283. Day 23, 8:56 -> 7; 8:58 -> 0 (+24d).
        // Wrap: ((23+1)/3)%8 = 8%8 = 0 after moonPhaseHour(23).
        MoonModel moon = masser();
        assertPhase(moon, 23, 8f + 56f / 60f, MoonModel.Phase.WaxingGibbous);
        assertPhase(moon, 23, 8f + 58f / 60f, MoonModel.Phase.Full);
        assertPhase(moon, 47, 8f + 56f / 60f, MoonModel.Phase.WaxingGibbous);
        assertPhase(moon, 47, 8f + 58f / 60f, MoonModel.Phase.Full);
    }

    // ---- Secunda transitions, transcribed from testweather.cpp:288-558 ----

    @Test
    void secundaFullToWaningGibbous() {
        // testweather.cpp:301-319. Days 2 and 26, 14:18 -> 0; 14:20 -> 1.
        // Hand check: moonPhaseHour(2) = 14.322222 (header), so 14:18
        // takes (2/3)%8 = 0 and 14:20 takes ((2+1)/3)%8 = 1.
        MoonModel moon = secunda();
        assertPhase(moon, 2, 14f + 18f / 60f, MoonModel.Phase.Full);
        assertPhase(moon, 2, 14f + 20f / 60f, MoonModel.Phase.WaningGibbous);
        assertPhase(moon, 26, 14f + 18f / 60f, MoonModel.Phase.Full);
        assertPhase(moon, 26, 14f + 20f / 60f, MoonModel.Phase.WaningGibbous);
        // Direct phase() helper, same boundary (weather.cpp:513-523).
        assertEquals(MoonModel.Phase.Full, moon.phase(2, 14f + 18f / 60f));
        assertEquals(MoonModel.Phase.WaningGibbous, moon.phase(2, 14f + 20f / 60f));
    }

    @Test
    void secundaWaningGibbousToThirdQuarter() {
        // testweather.cpp:335-353. Day 4 23:59 -> 1; day 5 00:01 -> 2 (+24d).
        assertPhase(secunda(), 4, 23f + 59f / 60f, MoonModel.Phase.WaningGibbous);
        assertPhase(secunda(), 5, 1f / 60f, MoonModel.Phase.ThirdQuarter);
        assertPhase(secunda(), 28, 23f + 59f / 60f, MoonModel.Phase.WaningGibbous);
        assertPhase(secunda(), 29, 1f / 60f, MoonModel.Phase.ThirdQuarter);
    }

    @Test
    void secundaThirdQuarterToWaningCrescent() {
        // testweather.cpp:369-387. Day 7 23:59 -> 2; day 8 00:01 -> 3 (+24d).
        assertPhase(secunda(), 7, 23f + 59f / 60f, MoonModel.Phase.ThirdQuarter);
        assertPhase(secunda(), 8, 1f / 60f, MoonModel.Phase.WaningCrescent);
        assertPhase(secunda(), 31, 23f + 59f / 60f, MoonModel.Phase.ThirdQuarter);
        assertPhase(secunda(), 32, 1f / 60f, MoonModel.Phase.WaningCrescent);
    }

    @Test
    void secundaWaningCrescentToNew() {
        // testweather.cpp:403-421. Day 10 23:59 -> 3; day 11 00:01 -> 4 (+24d).
        assertPhase(secunda(), 10, 23f + 59f / 60f, MoonModel.Phase.WaningCrescent);
        assertPhase(secunda(), 11, 1f / 60f, MoonModel.Phase.New);
        assertPhase(secunda(), 34, 23f + 59f / 60f, MoonModel.Phase.WaningCrescent);
        assertPhase(secunda(), 35, 1f / 60f, MoonModel.Phase.New);
    }

    @Test
    void secundaNewToWaxingCrescent() {
        // testweather.cpp:437-455. Day 13 23:59 -> 4; day 14 00:01 -> 5 (+24d).
        assertPhase(secunda(), 13, 23f + 59f / 60f, MoonModel.Phase.New);
        assertPhase(secunda(), 14, 1f / 60f, MoonModel.Phase.WaxingCrescent);
        assertPhase(secunda(), 37, 23f + 59f / 60f, MoonModel.Phase.New);
        assertPhase(secunda(), 38, 1f / 60f, MoonModel.Phase.WaxingCrescent);
    }

    @Test
    void secundaWaxingCrescentToFirstQuarter() {
        // testweather.cpp:471-489. Day 17, 3:30 -> 5; 3:32 -> 6 (+24d).
        assertPhase(secunda(), 17, 3f + 30f / 60f, MoonModel.Phase.WaxingCrescent);
        assertPhase(secunda(), 17, 3f + 32f / 60f, MoonModel.Phase.FirstQuarter);
        assertPhase(secunda(), 41, 3f + 30f / 60f, MoonModel.Phase.WaxingCrescent);
        assertPhase(secunda(), 41, 3f + 32f / 60f, MoonModel.Phase.FirstQuarter);
    }

    @Test
    void secundaFirstQuarterToWaxingGibbous() {
        // testweather.cpp:505-523. Day 20, 7:06 -> 6; 7:08 -> 7 (+24d).
        assertPhase(secunda(), 20, 7f + 6f / 60f, MoonModel.Phase.FirstQuarter);
        assertPhase(secunda(), 20, 7f + 8f / 60f, MoonModel.Phase.WaxingGibbous);
        assertPhase(secunda(), 44, 7f + 6f / 60f, MoonModel.Phase.FirstQuarter);
        assertPhase(secunda(), 44, 7f + 8f / 60f, MoonModel.Phase.WaxingGibbous);
    }

    @Test
    void secundaWaxingGibbousToFull() {
        // testweather.cpp:539-557. Day 23, 10:42 -> 7; 10:44 -> 0 (+24d).
        assertPhase(secunda(), 23, 10f + 42f / 60f, MoonModel.Phase.WaxingGibbous);
        assertPhase(secunda(), 23, 10f + 44f / 60f, MoonModel.Phase.Full);
        assertPhase(secunda(), 47, 10f + 42f / 60f, MoonModel.Phase.WaxingGibbous);
        assertPhase(secunda(), 47, 10f + 44f / 60f, MoonModel.Phase.Full);
    }

    // ---- OFFSETS rows, transcribed from testweather.cpp:560-730 ----
    // Upstream asserts alpha sign only (EXPECT_LE 0 before, EXPECT_GT 0
    // after, calculateState.mMoonAlpha = early(angle) * hourly(hour),
    // weather.cpp:411). Before-rows sit < Fade_End_Angle on the early
    // ramp (or before it); after-rows cross it. E.g. O1 day 8: angle
    // 29.25 at 3:15 (early (29.25-29.5)/0.5 clamped by branch order to
    // the else-0 region, angle < 29.5) vs 29.55 at 3:17 -> early 0.1,
    // hourly(3.2833) = 1 (else branch), alpha = 0.1 > 0.

    private static void assertAlphaSign(MoonModel moon, int day, float hour, boolean expectPositive) {
        float alpha = moon.calculateState(day, hour).moonAlpha;
        if (expectPositive) {
            assertTrue(alpha > 0f, "day " + day + " hour " + hour + " alpha=" + alpha);
        } else {
            assertTrue(alpha <= 0f, "day " + day + " hour " + hour + " alpha=" + alpha);
        }
    }

    @Test
    void secundaAppliesIncrementOffsetAfterFirstLoop() {
        // testweather.cpp:562-594. Standard Secunda params; day 8 and 32, 3:15 -> <=0, 3:17 -> >0.
        MoonModel moon = secunda();
        assertAlphaSign(moon, 8, 3f + 15f / 60f, false);
        assertAlphaSign(moon, 8, 3f + 17f / 60f, true);
        assertAlphaSign(moon, 32, 3f + 15f / 60f, false);
        assertAlphaSign(moon, 32, 3f + 17f / 60f, true);
    }

    @Test
    void lowIncrementAppliesOffsetAfterCycle() {
        // testweather.cpp:596-628. dailyIncrement 0.9, speed 0.5, fadeIn/Out all 0,
        // axis 35, fadeStart 50, fadeEnd 40. Day 7 and 31, 1:43 -> <=0, 1:45 -> >0.
        MoonModel moon = new MoonModel(0f, 0f, 0f, 0f, 35f, 0.5f, 0.9f, 50f, 40f, 0.5f);
        assertAlphaSign(moon, 7, 1f + 43f / 60f, false);
        assertAlphaSign(moon, 7, 1f + 45f / 60f, true);
        assertAlphaSign(moon, 31, 1f + 43f / 60f, false);
        assertAlphaSign(moon, 31, 1f + 45f / 60f, true);
    }

    @Test
    void masserAppliesIncrementOffsetAfterCycle() {
        // testweather.cpp:630-662. dailyIncrement 1.0, speed 0.5, fades 0, axis 35.
        // Day 4 and 28, 1:01 -> <=0, 1:03 -> >0.
        MoonModel moon = new MoonModel(0f, 0f, 0f, 0f, 35f, 0.5f, 1.0f, 50f, 40f, 0.5f);
        assertAlphaSign(moon, 4, 1f + 1f / 60f, false);
        assertAlphaSign(moon, 4, 1f + 3f / 60f, true);
        assertAlphaSign(moon, 28, 1f + 1f / 60f, false);
        assertAlphaSign(moon, 28, 1f + 3f / 60f, true);
    }

    @Test
    void secundaAppliesIncrementOffsetAfterCycle() {
        // testweather.cpp:664-696. dailyIncrement 1.2, speed 0.6, fades 0, axis 50,
        // fadeStart 50, fadeEnd 30. Day 3 and 27, 2:03 -> <=0, 2:05 -> >0.
        MoonModel moon = new MoonModel(0f, 0f, 0f, 0f, 50f, 0.6f, 1.2f, 50f, 30f, 0.5f);
        assertAlphaSign(moon, 3, 2f + 3f / 60f, false);
        assertAlphaSign(moon, 3, 2f + 5f / 60f, true);
        assertAlphaSign(moon, 27, 2f + 3f / 60f, false);
        assertAlphaSign(moon, 27, 2f + 5f / 60f, true);
    }

    @Test
    void increasedSpeedAppliesIncrementOffsetAfterCycle() {
        // testweather.cpp:698-730. dailyIncrement 1.2, speed 1.6, fades 0, axis 50.
        // Day 4 and 28, 1:12 -> <=0, 1:14 -> >0.
        MoonModel moon = new MoonModel(0f, 0f, 0f, 0f, 50f, 1.6f, 1.2f, 50f, 30f, 0.5f);
        assertAlphaSign(moon, 4, 1f + 12f / 60f, false);
        assertAlphaSign(moon, 4, 1f + 14f / 60f, true);
        assertAlphaSign(moon, 28, 1f + 12f / 60f, false);
        assertAlphaSign(moon, 28, 1f + 14f / 60f, true);
    }

    // ---- Ctor clamps (weather.cpp:373-380,395-402) ----

    @Test
    void ctorClampsSpeedToFloor() {
        // Floor = 180/23/15 = 0.52173913; rotation(1) = 15*floor = 180/23 = 7.826087.
        // Masser 0.5 and any lower speed clamp up to the same rotation rate;
        // Secunda 0.6 stays: rotation(1) = 15*0.6 = 9.0.
        MoonModel slow = new MoonModel(14f, 15f, 7f, 10f, 35f, 0.1f, 1.0f, 50f, 40f, 0.5f);
        assertEquals(7.826087f, slow.rotation(1f), EPS);
        assertEquals(7.826087f, masser().rotation(1f), EPS);
        assertEquals(9.0f, secunda().rotation(1f), EPS);
        assertEquals(0f, masser().rotation(0f), EPS);
        assertEquals(15.652174f, masser().rotation(2f), EPS);
        assertEquals(216f, secunda().rotation(24f), EPS);
    }

    @Test
    void ctorReducesDailyIncrementMod24() {
        // fmod(increment, 24) (weather.cpp:380). 25 -> 1.0 behaves exactly
        // like Masser 1.0: moonRiseHour(2) = 1 + fmod((2-1+16)*1, 24) = 18.
        // 24 -> 0.0 hits the moonRiseHour ==0 guard (weather.cpp:486-487): rise 0.
        // 48.5 -> 0.5: moonRiseHour(2) = 0.5 + fmod(17*0.5, 24) = 0.5 + 8.5 = 9.
        MoonModel inc25 = new MoonModel(14f, 15f, 7f, 10f, 35f, 0.5f, 25f, 50f, 40f, 0.5f);
        assertEquals(18f, inc25.moonRiseHour(2), EPS);
        assertEquals(masser().moonRiseHour(2), inc25.moonRiseHour(2), EPS);
        MoonModel inc24 = new MoonModel(14f, 15f, 7f, 10f, 35f, 0.5f, 24f, 50f, 40f, 0.5f);
        assertEquals(0f, inc24.moonRiseHour(2), EPS);
        assertEquals(0f, inc24.moonRiseHour(7), EPS);
        MoonModel inc485 = new MoonModel(14f, 15f, 7f, 10f, 35f, 0.5f, 48.5f, 50f, 40f, 0.5f);
        assertEquals(9f, inc485.moonRiseHour(2), EPS);
    }

    // ---- moonRiseHour / angle / moonPhaseHour hand rows ----
    // Masser: incrementOffset = (24-|24/1|)*floor((day+16)/24) = 0 always, so
    // rise(day) = 1 + fmod(day+15, 24) (weather.cpp:495,502). rotation(1) =
    // 180/23 = 7.826087. Secunda: incrementOffset = (24-20)*floor((day+16)/24)
    // = 4*floor((day+16)/24); rise(2) = 1.2 + fmod(17*1.2,24) = 1.2+20.4 = 21.6;
    // rise(26) = 1.2 + fmod((26-1+16-4)*1.2, 24) = 1.2 + fmod(44.4,24) = 21.6.

    @Test
    void moonRiseHourRows() {
        MoonModel m = masser();
        assertEquals(18f, m.moonRiseHour(2), EPS);
        assertEquals(18f, m.moonRiseHour(26), EPS);
        assertEquals(21f, m.moonRiseHour(5), EPS);
        assertEquals(9f, m.moonRiseHour(17), EPS);
        assertEquals(12f, m.moonRiseHour(20), EPS);
        assertEquals(15f, m.moonRiseHour(23), EPS);
        assertEquals(16f, m.moonRiseHour(0), EPS);
        MoonModel s = secunda();
        assertEquals(21.6f, s.moonRiseHour(2), EPS);
        assertEquals(21.6f, s.moonRiseHour(26), EPS);
    }

    @Test
    void angleRowsMasser() {
        // Day 2 rise = 18 (above). Pre-rise branch (weather.cpp:429-449):
        // yesterday rise 17, timeToVisible = 39.5/7.826087 = 5.047222,
        // 17+5.047222 = 22.047 < 24 so cycleOffset 0; yesterday angle =
        // rotation(24-17) = rotation(7) = 7*180/23 = 54.782609.
        // angle(2,0) = rotation(0)+54.782609 = 54.782609.
        // angle(2,5) = rotation(12) = 12*180/23 = 93.913043.
        // angle(2,15.9) = rotation(22.9) = 22.9*180/23 = 179.217391 (<180, no reset);
        // hour 16 would be rotation(23) = 180 exactly (>=180 reset,
        // weather.cpp:456-460) but float rounding at the exact boundary is
        // not pinned — 15.9/17 bracket it with margin instead.
        // angle(2,17) = rotation(24) = 187.826087 >= 180 -> reset 0.
        // Post-rise: angle(2,18) = rotation(0) = 0; angle(2,19) = rotation(1) = 7.826087.
        MoonModel m = masser();
        assertEquals(54.782609f, m.angle(2, 0f), EPS);
        assertEquals(93.913043f, m.angle(2, 5f), EPS);
        assertEquals(179.217391f, m.angle(2, 15.9f), EPS);
        assertEquals(0f, m.angle(2, 17f), EPS);
        assertEquals(0f, m.angle(2, 18f), EPS);
        assertEquals(7.826087f, m.angle(2, 19f), EPS);
    }

    @Test
    void angleRowsSecunda() {
        // Day 2 rise 21.6 (above), rotation(1) = 9. Pre-rise: yesterday rise
        // 20.4, timeToVisible = 29.5/9 = 3.277778, 20.4+3.278 = 23.678 < 24
        // so cycleOffset 0; yesterday angle = rotation(3.6) = 32.4.
        // angle(2,0) = 32.4; angle(2,21.6) = rotation(0) = 0;
        // angle(2,22.6) = rotation(1) = 9.
        MoonModel s = secunda();
        assertEquals(32.4f, s.angle(2, 0f), EPS);
        assertEquals(0f, s.angle(2, 21.6f), EPS);
        assertEquals(9f, s.angle(2, 22.6f), EPS);
    }

    @Test
    void moonPhaseHourRows() {
        // Masser day 2: visible at midnight (angle 54.782609, early = 1,
        // hourly(0) = 1), so ((180-40)+0.5 - 54.782609)/7.826087 + 1
        // = (85.717391*23/180) + 1 = 10.952778 + 1 = 11.952778.
        assertEquals(11.952778f, masser().moonPhaseHour(2), EPS);
        // Secunda day 2: visible (angle 32.4, early = 1), so
        // ((180-30)+0.5 - 32.4)/9 + 1.2 = (118.1/9) + 1.2 = 13.122222+1.2 = 14.322222.
        assertEquals(14.322222f, secunda().moonPhaseHour(2), EPS);
        // Masser day 5: rise 21, yesterday rise 20; 20+5.047222 > 24 so
        // cycleOffset = 1, yesterday angle = rotation(24-21) = rotation(3)
        // = 23.478261; early(23.478261) = 0 (< 39.5) -> invisible at
        // midnight -> moonPhaseHour = 0 (weather.cpp:470-471).
        assertEquals(0f, masser().moonPhaseHour(5), EPS);
    }

    // ---- shadowBlend / earlyMoonShadowAlpha / hourlyAlpha boundaries (Masser) ----
    // Masser: fadeEnd 40, fadeStart 50, early 0.5. shadowBlend regions
    // (weather.cpp:541-551): fadeAngle 10, fadeEnd2 140, fadeStart2 130.

    @Test
    void shadowBlendBoundaryRows() {
        MoonModel m = masser();
        assertEquals(0f, m.shadowBlend(0f), EPS);
        assertEquals(0f, m.shadowBlend(40f), EPS);
        assertEquals(0.5f, m.shadowBlend(45f), EPS);
        assertEquals(1f, m.shadowBlend(50f), EPS);
        assertEquals(1f, m.shadowBlend(130f), EPS);
        assertEquals(0.5f, m.shadowBlend(135f), EPS);
        assertEquals(0f, m.shadowBlend(140f), EPS);
        assertEquals(0f, m.shadowBlend(180f), EPS);
    }

    @Test
    void earlyMoonShadowAlphaBoundaryRows() {
        // Regions (weather.cpp:585-595): early1 = 40-0.5 = 39.5,
        // fadeEnd2 = 140, early2 = 140.5.
        // 39.75 -> (39.75-39.5)/0.5 = 0.5; 140 -> solid branch (140 < 140) = 1;
        // 140.25 -> (140.5-140.25)/0.5 = 0.5; 140.5 -> else 0.
        MoonModel m = masser();
        assertEquals(0f, m.earlyMoonShadowAlpha(0f), EPS);
        assertEquals(0f, m.earlyMoonShadowAlpha(39.5f), EPS);
        assertEquals(0.5f, m.earlyMoonShadowAlpha(39.75f), EPS);
        assertEquals(1f, m.earlyMoonShadowAlpha(40f), EPS);
        assertEquals(1f, m.earlyMoonShadowAlpha(50f), EPS);
        assertEquals(1f, m.earlyMoonShadowAlpha(130f), EPS);
        assertEquals(1f, m.earlyMoonShadowAlpha(140f), EPS);
        assertEquals(0.5f, m.earlyMoonShadowAlpha(140.25f), EPS);
        assertEquals(0f, m.earlyMoonShadowAlpha(140.5f), EPS);
        assertEquals(0f, m.earlyMoonShadowAlpha(180f), EPS);
    }

    @Test
    void hourlyAlphaBoundaryRows() {
        // Masser fadeOut 7 -> 10 (adjusted finish 10-0.0167 = 9.9833,
        // weather.cpp:557-558), fadeIn 14 -> 15 (weather.cpp:567-574).
        // 8.5 -> (9.9833-8.5)/(9.9833-7) = 1.4833/2.9833 = 0.497201.
        // 9.9 -> (9.9833-9.9)/2.9833 = 0.0833/2.9833 = 0.027922.
        // 9.99 in [9.9833,14) -> 0. 7 is fade-out start -> (9.9833-7)/2.9833 = 1.
        MoonModel m = masser();
        assertEquals(1f, m.hourlyAlpha(0f), EPS);
        assertEquals(1f, m.hourlyAlpha(6.99f), EPS);
        assertEquals(1f, m.hourlyAlpha(7f), EPS);
        assertEquals(0.497201f, m.hourlyAlpha(8.5f), EPS);
        assertEquals(0.027922f, m.hourlyAlpha(9.9f), EPS);
        assertEquals(0f, m.hourlyAlpha(9.99f), EPS);
        assertEquals(0f, m.hourlyAlpha(10f), EPS);
        assertEquals(0f, m.hourlyAlpha(14f), EPS);
        assertEquals(0.5f, m.hourlyAlpha(14.5f), EPS);
        assertEquals(1f, m.hourlyAlpha(15f), EPS);
        assertEquals(1f, m.hourlyAlpha(20f), EPS);
    }

    // ---- calculateState composition (weather.cpp:405-414) ----

    @Test
    void calculateStateCompositionRows() {
        // Masser (2,0): angle 54.782609 (above); shadowBlend(54.782609) = 1
        // ([50,130) solid); early = 1; hourly(0) = 1 -> alpha 1*1 = 1;
        // north = axisOffset 35; 0 < moonPhaseHour 11.952778 -> (2/3)%8 = 0 Full.
        MoonModel.MoonState m0 = masser().calculateState(2, 0f);
        assertEquals(54.782609f, m0.rotationFromHorizon, EPS);
        assertEquals(35f, m0.rotationFromNorth, EPS);
        assertEquals(MoonModel.Phase.Full, m0.phase);
        assertEquals(1f, m0.shadowBlend, EPS);
        assertEquals(1f, m0.moonAlpha, EPS);

        // Masser (2,14.5): angle = rotation(14.5)+rotation(7) = rotation(21.5)
        // = 21.5*180/23 = 168.260870 (<180, no reset); shadowBlend = 0 (>=140
        // else); early = 0 (>=140.5 else) -> alpha 0*hourly(14.5)=0; phase:
        // 14.5 >= 11.952778 -> ((2+1)/3)%8 = 1 WaningGibbous.
        MoonModel.MoonState m1 = masser().calculateState(2, 14.5f);
        assertEquals(168.260870f, m1.rotationFromHorizon, EPS);
        assertEquals(35f, m1.rotationFromNorth, EPS);
        assertEquals(MoonModel.Phase.WaningGibbous, m1.phase);
        assertEquals(0f, m1.shadowBlend, EPS);
        assertEquals(0f, m1.moonAlpha, EPS);

        // Secunda (2,0): angle 32.4; shadowBlend(32.4) = (32.4-30)/(50-30) = 0.12
        // (fadeEnd 30, fadeStart 50); early(32.4) = 1 ([30,150) solid);
        // hourly(0) = 1 -> alpha 1; north = 50; 0 < 14.322222 -> Full.
        MoonModel.MoonState s0 = secunda().calculateState(2, 0f);
        assertEquals(32.4f, s0.rotationFromHorizon, EPS);
        assertEquals(50f, s0.rotationFromNorth, EPS);
        assertEquals(MoonModel.Phase.Full, s0.phase);
        assertEquals(0.12f, s0.shadowBlend, EPS);
        assertEquals(1f, s0.moonAlpha, EPS);
    }

    @Test
    void isVisibleRows() {
        // isVisible = hourly > 0 && early(angle) > 0 (weather.cpp:525-529).
        assertTrue(masser().isVisible(2, 0f));
        assertFalse(masser().isVisible(2, 14.5f));
        assertTrue(secunda().isVisible(2, 0f));
    }

    // ---- Phase enum / phaseInt / texture names (skyutil) ----

    @Test
    void phaseEnumOrdinalsMatchSkyutil() {
        // skyutil.hpp:88-97 order Full=0, WaningGibbous=1, ThirdQuarter=2,
        // WaningCrescent=3, New=4, WaxingCrescent=5, FirstQuarter=6,
        // WaxingGibbous=7. Length not pinned (upstream Unspecified at :98).
        assertEquals(0, MoonModel.Phase.Full.ordinal());
        assertEquals(1, MoonModel.Phase.WaningGibbous.ordinal());
        assertEquals(2, MoonModel.Phase.ThirdQuarter.ordinal());
        assertEquals(3, MoonModel.Phase.WaningCrescent.ordinal());
        assertEquals(4, MoonModel.Phase.New.ordinal());
        assertEquals(5, MoonModel.Phase.WaxingCrescent.ordinal());
        assertEquals(6, MoonModel.Phase.FirstQuarter.ordinal());
        assertEquals(7, MoonModel.Phase.WaxingGibbous.ordinal());
    }

    @Test
    void phaseIntAllEightPhases() {
        // skyutil.cpp:933-956: New->0, both crescents->1, both quarters->2,
        // both gibbous->3, Full->4.
        assertEquals(4, MoonModel.phaseInt(MoonModel.Phase.Full));
        assertEquals(3, MoonModel.phaseInt(MoonModel.Phase.WaningGibbous));
        assertEquals(2, MoonModel.phaseInt(MoonModel.Phase.ThirdQuarter));
        assertEquals(1, MoonModel.phaseInt(MoonModel.Phase.WaningCrescent));
        assertEquals(0, MoonModel.phaseInt(MoonModel.Phase.New));
        assertEquals(1, MoonModel.phaseInt(MoonModel.Phase.WaxingCrescent));
        assertEquals(2, MoonModel.phaseInt(MoonModel.Phase.FirstQuarter));
        assertEquals(3, MoonModel.phaseInt(MoonModel.Phase.WaxingGibbous));
    }

    @Test
    void phaseAndMaskTextureNames() {
        // skyutil.cpp:965-1015: "textures/tx_<masser|secunda>_<suffix>.dds",
        // suffixes :974-997; masks :1008 (secunda _s) / :1013 (masser _m).
        MoonModel.Phase[] phases = {
            MoonModel.Phase.Full, MoonModel.Phase.WaningGibbous, MoonModel.Phase.ThirdQuarter,
            MoonModel.Phase.WaningCrescent, MoonModel.Phase.New, MoonModel.Phase.WaxingCrescent,
            MoonModel.Phase.FirstQuarter, MoonModel.Phase.WaxingGibbous
        };
        String[] masserSuffix = {
            "full", "three_wan", "half_wan", "one_wan", "new", "one_wax", "half_wax", "three_wax"
        };
        for (int i = 0; i < phases.length; i++) {
            assertEquals("textures/tx_masser_" + masserSuffix[i] + ".dds",
                MoonModel.phaseTextureName(true, phases[i]));
            assertEquals("textures/tx_secunda_" + masserSuffix[i] + ".dds",
                MoonModel.phaseTextureName(false, phases[i]));
        }
        assertEquals("textures/tx_mooncircle_full_m.dds", MoonModel.circleMaskTextureName(true));
        assertEquals("textures/tx_mooncircle_full_s.dds", MoonModel.circleMaskTextureName(false));
    }

    // ---- ClearCycle.glareFade (real production helper, already landed) ----
    // ClearCycle.java:176-185 with SUNRISE 6, NIGHT_START 20 (:14-21):
    // peak = 6 + (20-6)*0.5 = 13. Branch < peak: 1-(13-h)/7; else 1-(h-13)/7;
    // 0 outside [6,20] (endpoints land on 0 via the formula itself).

    @Test
    void glareFadeRows() {
        assertEquals(0f, ClearCycle.glareFade(5f), EPS);
        assertEquals(0f, ClearCycle.glareFade(6f), EPS);
        assertEquals(2f / 7f, ClearCycle.glareFade(8f), EPS);
        assertEquals(0.5f, ClearCycle.glareFade(9.5f), EPS);
        assertEquals(1f, ClearCycle.glareFade(13f), EPS);
        assertEquals(0.5f, ClearCycle.glareFade(16.5f), EPS);
        assertEquals(2f / 7f, ClearCycle.glareFade(18f), EPS);
        assertEquals(0f, ClearCycle.glareFade(20f), EPS);
        assertEquals(0f, ClearCycle.glareFade(21f), EPS);
    }
}
