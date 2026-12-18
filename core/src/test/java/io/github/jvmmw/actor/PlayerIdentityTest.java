package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmBirthSign;
import io.github.jvmmw.esm.EsmClass;
import io.github.jvmmw.esm.EsmRace;
import io.github.jvmmw.esm.EsmSkill;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Major/minor derivation and display names for the chosen class, race, and sign. */
class PlayerIdentityTest {
    private static EsmClass stockClass() {
        EsmClass clazz = new EsmClass();
        clazz.id = "Warrior";
        clazz.displayName = "Warrior";
        clazz.specialization = 0;
        int[][] pairs = {{6, 5}, {8, 4}, {11, 10}, {19, 23}, {20, 9}};
        for (int i = 0; i < pairs.length; i++) {
            clazz.skillPairs[i][0] = pairs[i][0]; // minor
            clazz.skillPairs[i][1] = pairs[i][1]; // major
        }
        return clazz;
    }

    // mechanicsmanagerimp.cpp:199-209 @ f4bec41: pair slot 0 is
    // minor (+10), slot 1 is major (+25). LongBlade 5 is major,
    // Axe 6 is minor; Armorer 1 is in neither list.
    @Test
    void stockClassFlags() {
        PlayerIdentity identity = new PlayerIdentity();
        identity.clazz = stockClass();
        assertTrue(identity.isMajor(5));
        assertFalse(identity.isMinor(5));
        assertTrue(identity.isMinor(6));
        assertFalse(identity.isMajor(6));
        assertFalse(identity.isMajor(1));
        assertFalse(identity.isMinor(1));
        assertEquals(List.of(5, 4, 10, 23, 9), identity.majorSkillIndices());
        assertEquals(List.of(6, 8, 11, 19, 20), identity.minorSkillIndices());
    }

    // Same-spec derives from the class specialization (:211-215
    // comparison): Combat skill matches, Magic skill and a null
    // row do not.
    @Test
    void sameSpecialization() {
        PlayerIdentity identity = new PlayerIdentity();
        identity.clazz = stockClass();
        EsmSkill combat = new EsmSkill();
        combat.specialization = 0;
        EsmSkill magic = new EsmSkill();
        magic.specialization = 1;
        assertTrue(identity.isSameSpecialization(combat));
        assertFalse(identity.isSameSpecialization(magic));
        assertFalse(identity.isSameSpecialization(null));
    }

    // charactercreation.cpp:488-492 @ f4bec41: built slot i
    // takes [1]=major[i], [0]=minor[i]. Majors {2,4,6,8,10} and
    // minors {1,3,5,7,9} therefore derive exactly those lists.
    @Test
    void customClassFlags() {
        EsmClass built = ChargenController.buildCreatedClass("Custom", "desc", 2,
            new int[] {1, 6}, new int[] {2, 4, 6, 8, 10}, new int[] {1, 3, 5, 7, 9});
        assertEquals(2, built.skillPairs[0][1]);
        assertEquals(1, built.skillPairs[0][0]);
        PlayerIdentity identity = new PlayerIdentity();
        identity.clazz = built;
        assertEquals(List.of(2, 4, 6, 8, 10), identity.majorSkillIndices());
        assertEquals(List.of(1, 3, 5, 7, 9), identity.minorSkillIndices());
        assertTrue(identity.isMajor(10));
        assertTrue(identity.isMinor(9));
        assertFalse(identity.isMajor(9));
        assertEquals(1, built.playable);
        assertEquals(2, built.specialization);
        assertEquals(1, built.favoredAttributes[0]);
        assertEquals(6, built.favoredAttributes[1]);
    }

    // No class chosen: nothing is major, minor, or same-spec.
    @Test
    void nullClassDefaults() {
        PlayerIdentity identity = new PlayerIdentity();
        assertFalse(identity.isMajor(5));
        assertFalse(identity.isMinor(5));
        assertTrue(identity.majorSkillIndices().isEmpty());
        assertTrue(identity.minorSkillIndices().isEmpty());
        EsmSkill skill = new EsmSkill();
        assertFalse(identity.isSameSpecialization(skill));
        assertEquals("", identity.classDisplayName(Map.of()));
    }

    // Indices outside the 27-skill table match no pair slot
    // (mechanicsmanagerimp.cpp:199-209 @ f4bec41 pairs name
    // stored skill indices only).
    @Test
    void outOfRangeIndices() {
        PlayerIdentity identity = new PlayerIdentity();
        identity.clazz = stockClass();
        assertFalse(identity.isMajor(-1));
        assertFalse(identity.isMinor(-1));
        assertFalse(identity.isMajor(27));
        assertFalse(identity.isMinor(99));
    }

    // Empty chosen ids and empty record names fall back without
    // a map: an untouched identity displays "" everywhere, and
    // a record with an empty FNAM displays its own id.
    @Test
    void emptyDisplayNameFallbacks() {
        PlayerIdentity identity = new PlayerIdentity();
        assertEquals("", identity.raceDisplayName(Map.of()));
        assertEquals("", identity.birthSignDisplayName(Map.of()));
        assertEquals("", identity.classDisplayName(Map.of()));
        assertEquals("", identity.raceDisplayName(null));

        identity.raceId = "Nord";
        assertEquals("Nord", identity.raceDisplayName(null));
        EsmBirthSign sign = new EsmBirthSign();
        sign.id = "The Lady";
        identity.birthsignId = "The Lady";
        assertEquals("The Lady", identity.birthSignDisplayName(Map.of("the lady", sign)));
        EsmClass clazz = new EsmClass();
        clazz.id = "Warrior";
        identity.clazz = clazz;
        assertEquals("Warrior", identity.classDisplayName(Map.of()));
        assertEquals("Warrior", identity.classDisplayName(Map.of("warrior", clazz)));
    }

    // Display names resolve case-insensitively (dialog ids keep
    // file case, maps key lowercase) and fall back to the id.
    @Test
    void displayNames() {
        PlayerIdentity identity = new PlayerIdentity();
        identity.raceId = "Nord";
        identity.birthsignId = "The Warrior";
        identity.clazz = stockClass();
        EsmRace race = new EsmRace();
        race.id = "nord";
        race.displayName = "Nord";
        EsmBirthSign sign = new EsmBirthSign();
        sign.id = "the warrior";
        sign.name = "The Warrior";
        assertEquals("Nord", identity.raceDisplayName(Map.of("nord", race)));
        assertEquals("The Warrior", identity.birthSignDisplayName(Map.of("the warrior", sign)));
        // Map hit by clazz.id wins over the snapshot's own name.
        EsmClass mapWarrior = stockClass();
        mapWarrior.displayName = "Warrior (map)";
        assertEquals("Warrior (map)", identity.classDisplayName(Map.of("warrior", mapWarrior)));
        // Misses fall back: race/sign to their ids, class to the
        // snapshot name (custom classes sit in no map).
        assertEquals("Nord", identity.raceDisplayName(Map.of()));
        assertEquals("The Warrior", identity.birthSignDisplayName(Map.of()));
        assertEquals("Warrior", identity.classDisplayName(Map.of()));
        // Empty FNAM falls back to the record id.
        race.displayName = "";
        assertEquals("nord", identity.raceDisplayName(Map.of("nord", race)));
    }
}
