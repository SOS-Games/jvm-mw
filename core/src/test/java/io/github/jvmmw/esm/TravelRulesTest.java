package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Travel prices (GMST fMagesGuildTravel 10, fTravelMult 4000) and hours (fTravelTimeMult 16000). */
class TravelRulesTest {
    // travelwindow.cpp:59-82 @ f4bec41: interior fare is the flat
    // GMST, distance ignored; followers scale by (1 + n).
    @Test
    void interiorPrice() {
        assertEquals(10, TravelRules.basePrice(true, 999999, 0, 0, 0));
        assertEquals(30, TravelRules.basePrice(true, 0, 0, 0, 2));
        assertEquals(10, TravelRules.basePrice(true, 5000, 5000, 5000, 0));
    }

    // travelwindow.cpp:63-82 @ f4bec41: (int)(3D dist / 4000), times
    // (1 + followers), floored at 1.
    @Test
    void exteriorPrice() {
        // 8000 / 4000 = 2.
        assertEquals(2, TravelRules.basePrice(false, 8000, 0, 0, 0));
        // 3D: sqrt(4000^2 + 3000^2) = 5000; 5000 / 4000 = 1.25 -> 1.
        assertEquals(1, TravelRules.basePrice(false, 4000, 3000, 0, 0));
        // Z counts toward price distance (:66-67).
        assertEquals(2, TravelRules.basePrice(false, 0, 0, 8000, 0));
        // One follower doubles: 2 * (1 + 1) = 4.
        assertEquals(4, TravelRules.basePrice(false, 8000, 0, 0, 1));
        // Short hop: (int)(100 / 4000) = 0, floored to 1.
        assertEquals(1, TravelRules.basePrice(false, 100, 0, 0, 0));
    }

    // travelwindow.cpp:83 @ f4bec41 via BarterRules.buyPrice: a
    // creature merchant returns the base price; neutral NPC terms
    // give buyTerm 1.0, so 100 stays 100 over the 75 cap.
    @Test
    void offerPrice() {
        assertEquals(100, TravelRules.offerPrice(100, 0, 0, 50, 0, 0, 0, 0, 1f, 1f, true));
        assertEquals(100, TravelRules.offerPrice(100, 0, 0, 50, 0, 0, 0, 0, 1f, 1f, false));
    }

    // travelwindow.cpp:203-214 @ f4bec41: (int)(2D dist / 16000),
    // exterior merchant cells only.
    @Test
    void travelHours() {
        assertEquals(1, TravelRules.travelHours(false, 16000, 0));
        assertEquals(0, TravelRules.travelHours(false, 15999, 0));
        // sqrt(12000^2 + 16000^2) = 20000; 20000 / 16000 = 1.25 -> 1.
        assertEquals(1, TravelRules.travelHours(false, 12000, 16000));
        assertEquals(0, TravelRules.travelHours(true, 999999, 0));
    }

    // travelwindow.cpp:89, 182-183 @ f4bec41: price == gold affords.
    @Test
    void affordabilityEdge() {
        assertTrue(TravelRules.canAfford(100, 100));
        assertFalse(TravelRules.canAfford(99, 100));
        assertTrue(TravelRules.canAfford(101, 100));
    }

    // Live GMST reads (travelwindow.cpp:61, :68, :210 @ f4bec41):
    // modded settings move prices, hours, and the flat fare.
    @Test
    void gmstOverrides() {
        TravelRules.Gmsts modded = new TravelRules.Gmsts(25, 1000f, 8000f);
        // Interior flat fare reads the GMST (:61).
        assertEquals(25, TravelRules.basePrice(modded, true, 999999, 0, 0, 0));
        // Exterior: 8000 / 1000 = 8 (:68-70).
        assertEquals(8, TravelRules.basePrice(modded, false, 8000, 0, 0, 0));
        // Zero mult falls back to the raw truncated distance (:71-72).
        TravelRules.Gmsts zeroMult = new TravelRules.Gmsts(10, 0f, 16000f);
        assertEquals(8000, TravelRules.basePrice(zeroMult, false, 8000.7, 0, 0, 0));
        // Hours: 16000 / 8000 = 2 (:212).
        assertEquals(2, TravelRules.travelHours(modded, false, 16000, 0));
        // Vanilla record matches the legacy constants path.
        assertEquals(2, TravelRules.basePrice(TravelRules.Gmsts.VANILLA, false, 8000, 0, 0, 0));
        assertEquals(1, TravelRules.travelHours(TravelRules.Gmsts.VANILLA, false, 16000, 0));
    }

    // World::getCellName + travelwindow.cpp:134-155 @ f4bec41:
    // interior destinations keep their cell name; exterior cells
    // show their NAME, else the region display name, else the
    // RGNN string, else the grid.
    @Test
    void destinationLabels() {
        assertEquals("Vivec, Arena Holding Cell",
            TravelRules.destinationLabel("Vivec, Arena Holding Cell", "", "", "", 3, -8));
        assertEquals("Bitter Coast",
            TravelRules.destinationLabel("", "Bitter Coast", "Bitter Coast Region", "bitter coast region", 3, -8));
        assertEquals("Bitter Coast Region",
            TravelRules.destinationLabel("", "", "Bitter Coast Region", "bitter coast region", 3, -8));
        assertEquals("bitter coast region",
            TravelRules.destinationLabel("", "", "", "bitter coast region", 3, -8));
        assertEquals("3,-8",
            TravelRules.destinationLabel("", "", "", "", 3, -8));
    }
}
