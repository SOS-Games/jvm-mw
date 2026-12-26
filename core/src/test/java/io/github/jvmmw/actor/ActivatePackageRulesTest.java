package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Hand-computed from mwmechanics/aiactivate.cpp:23-51 and
// mwworld/worldimp.cpp:883-891 @ f4bec41. No OpenMW unit tests cover
// AiActivate (searched components_tests/openmw_tests).
class ActivatePackageRulesTest {
    private static final float MAX = 192f;

    @Test
    void missingTargetEndsPackage() {
        // aiactivate.cpp:26-34: searchPtr misses, execute returns true.
        assertTrue(ActivatePackageRules.endsPackage(false, true, 1));
        assertEquals(ActivatePackageRules.Decision.END_PACKAGE,
            ActivatePackageRules.decide(false, true, 1, 0f, 0f, 0f, MAX));
    }

    @Test
    void disabledTargetEndsPackage() {
        // aiactivate.cpp:33: !target.getRefData().isEnabled() ends it.
        assertTrue(ActivatePackageRules.endsPackage(true, false, 1));
        assertEquals(ActivatePackageRules.Decision.END_PACKAGE,
            ActivatePackageRules.decide(true, false, 1, 10f, 0f, 0f, MAX));
    }

    @Test
    void zeroCountEndsPackage() {
        // aiactivate.cpp:33: !target.getCellRef().getCount() ends it.
        assertTrue(ActivatePackageRules.endsPackage(true, true, 0));
        assertEquals(ActivatePackageRules.Decision.END_PACKAGE,
            ActivatePackageRules.decide(true, true, 0, 10f, 0f, 0f, MAX));
    }

    @Test
    void liveTargetNeverEndsOnItsOwn() {
        // aiactivate.cpp:44-50: activating returns false, so a found,
        // enabled, counted target keeps the package in front.
        assertFalse(ActivatePackageRules.endsPackage(true, true, 1));
        assertFalse(ActivatePackageRules.endsPackage(true, true, 7));
        assertEquals(ActivatePackageRules.Decision.ACTIVATE,
            ActivatePackageRules.decide(true, true, 1, 0f, 0f, 0f, MAX));
    }

    @Test
    void exactMaxDistanceIsInRange() {
        // aiactivate.cpp:44 uses >=: exactly iMaxActivateDist activates.
        assertTrue(ActivatePackageRules.inRange(192f, 0f, 0f, MAX));
        assertEquals(ActivatePackageRules.Decision.ACTIVATE,
            ActivatePackageRules.decide(true, true, 1, 192f, 0f, 0f, MAX));
        assertFalse(ActivatePackageRules.inRange(193f, 0f, 0f, MAX));
        assertEquals(ActivatePackageRules.Decision.APPROACH,
            ActivatePackageRules.decide(true, true, 1, 193f, 0f, 0f, MAX));
    }

    @Test
    void rangeIsThreeDimensional() {
        // targetDir.length() at aiactivate.cpp:44 is 3D: (100,100,100)
        // has length sqrt(30000) ~= 173.205.
        assertTrue(ActivatePackageRules.inRange(100f, 100f, 100f, 174f));
        assertFalse(ActivatePackageRules.inRange(100f, 100f, 100f, 173f));
        // A target overhead at ground distance 0 is still out of range.
        assertEquals(ActivatePackageRules.Decision.APPROACH,
            ActivatePackageRules.decide(true, true, 1, 0f, 0f, 500f, MAX));
    }

    @Test
    void repeatedDecideRefiresWhileInRange() {
        // Per-frame cadence: AiSequence::update calls execute every
        // update (aisequence.cpp:337 @ f4bec41) and an in-range
        // execute activates then returns false (aiactivate.cpp:44-50),
        // so consecutive in-range updates each decide ACTIVATE.
        assertEquals(ActivatePackageRules.Decision.ACTIVATE,
            ActivatePackageRules.decide(true, true, 1, 0f, 0f, 0f, MAX));
        assertEquals(ActivatePackageRules.Decision.ACTIVATE,
            ActivatePackageRules.decide(true, true, 1, 0f, 0f, 0f, MAX));
    }

    @Test
    void headlessCheckPasses() {
        ActivatePackageRules.checkDecide();
    }
}
