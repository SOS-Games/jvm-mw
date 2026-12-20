package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** RestGate: WaitDialog::setPtr gate (waitdialog.cpp:87-116 @ f4bec41). Hand-computed; no upstream test exists. */
class RestGateTest {

    // waitdialog.cpp:95-100: !solidGround alone -> sNotifyMessage1 only.
    // solidGround = !underwater = false; enemiesNearby = false.
    @Test
    void underwaterBlocksWithMessage1Only() {
        RestGate.Decision d = RestGate.decide(true, false, false, false, true);
        assertFalse(d.allowed());
        assertFalse(d.sleeping());
        assertEquals(List.of("#{sNotifyMessage1}"), d.messages());
    }

    // A bed does not clear underwater: inAir already unblocked, but
    // solidGround = !underwater && !inAirBlocked is still false (:95).
    @Test
    void underwaterBlocksEvenWithBed() {
        RestGate.Decision d = RestGate.decide(true, false, true, false, false);
        assertFalse(d.allowed());
        assertEquals(List.of("#{sNotifyMessage1}"), d.messages());
    }

    // waitdialog.cpp:97,102-103: enemies alone -> sNotifyMessage2 only.
    @Test
    void enemiesNearbyBlocksWithMessage2Only() {
        RestGate.Decision d = RestGate.decide(false, false, false, true, true);
        assertFalse(d.allowed());
        assertFalse(d.sleeping());
        assertEquals(List.of("#{sNotifyMessage2}"), d.messages());
    }

    // waitdialog.cpp:97-103: both conditions fire, message1 before message2.
    // solidGround = !true = false; enemiesNearby = true.
    @Test
    void underwaterAndEnemiesBothMessagesInOrder() {
        RestGate.Decision d = RestGate.decide(true, false, false, true, true);
        assertFalse(d.allowed());
        assertEquals(List.of("#{sNotifyMessage1}", "#{sNotifyMessage2}"), d.messages());
    }

    // waitdialog.cpp:92-95: inAir without a bed -> inAirBlocked = true,
    // solidGround = false -> sNotifyMessage1 only.
    @Test
    void inAirWithoutBedBlocksWithMessage1() {
        RestGate.Decision d = RestGate.decide(false, true, false, false, true);
        assertFalse(d.allowed());
        assertEquals(List.of("#{sNotifyMessage1}"), d.messages());
    }

    // In-air blocked plus enemies: both messages, message1 first (:99-103).
    @Test
    void inAirWithoutBedAndEnemiesBothMessagesInOrder() {
        RestGate.Decision d = RestGate.decide(false, true, false, true, false);
        assertFalse(d.allowed());
        assertEquals(List.of("#{sNotifyMessage1}", "#{sNotifyMessage2}"), d.messages());
    }

    // waitdialog.cpp:92-93,109: inAir with a bed -> inAirBlocked = false,
    // solidGround = true; sleeping = hasBed || canSleepFlag = true.
    @Test
    void inAirWithBedAllowedAndSleeping() {
        RestGate.Decision d = RestGate.decide(false, true, true, false, false);
        assertTrue(d.allowed());
        assertTrue(d.sleeping());
        assertEquals(List.of(), d.messages());
    }

    // waitdialog.cpp:109: ok ground, no bed, Rest_CanSleep clear -> waiting, not sleeping.
    @Test
    void okNoBedNoSleepAllowedNotSleeping() {
        RestGate.Decision d = RestGate.decide(false, false, false, false, false);
        assertTrue(d.allowed());
        assertFalse(d.sleeping());
        assertEquals(List.of(), d.messages());
    }

    // waitdialog.cpp:109: ok ground, no bed, Rest_CanSleep set -> sleeping.
    @Test
    void okNoBedCanSleepAllowedSleeping() {
        RestGate.Decision d = RestGate.decide(false, false, false, false, true);
        assertTrue(d.allowed());
        assertTrue(d.sleeping());
        assertEquals(List.of(), d.messages());
    }

    // waitdialog.cpp:109: bed alone forces sleeping even when Rest_CanSleep is clear.
    @Test
    void bedForcesSleeping() {
        RestGate.Decision d = RestGate.decide(false, false, true, false, false);
        assertTrue(d.allowed());
        assertTrue(d.sleeping());
        assertEquals(List.of(), d.messages());
    }
}
