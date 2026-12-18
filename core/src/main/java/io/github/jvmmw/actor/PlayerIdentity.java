package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmBirthSign;
import io.github.jvmmw.esm.EsmClass;
import io.github.jvmmw.esm.EsmRace;
import io.github.jvmmw.esm.EsmSkill;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The player identity chosen during character creation: name,
 * race and sex with head/hair, birthsign, and the class record
 * (stock snapshot or built custom value). This is the Java form
 * of the Player NPC fields the upstream setters write
 * (mechanicsmanagerimp.cpp:414-484 @ f4bec41) plus the
 * CharacterCreation caches (charactercreation.cpp @ f4bec41);
 * the setters themselves live in the chargen controller, which
 * writes these fields and then rebuilds the player.
 */
public final class PlayerIdentity {
    /** Entered name; empty until the name dialog is done (:402). */
    public String name = "";
    /** Chosen race id as handed out by the race dialog; empty until selected. */
    public String raceId = "";
    /** Chosen sex; male is the pre-selection default (:150 isMale()). */
    public boolean female;
    /** Chosen head body-part id; empty until a race is selected. */
    public String headId = "";
    /** Chosen hair body-part id; empty until a race is selected. */
    public String hairId = "";
    /** Chosen birthsign id; empty until the birth dialog is done (:446). */
    public String birthsignId = "";
    /** Chosen class record, stock or custom; null until a class is selected. */
    public EsmClass clazz;

    public PlayerIdentity() {
    }

    // mechanicsmanagerimp.cpp:199-209 @ f4bec41: pair slot 0 is
    // minor (+10), slot 1 is major (+25). No class chosen means
    // no skill is major or minor.
    public boolean isMinor(int skillIndex) {
        return clazz != null && contains(skillIndex, false);
    }

    /** Major-skill test; see {@link #isMinor(int)} for the pair order. */
    public boolean isMajor(int skillIndex) {
        return clazz != null && contains(skillIndex, true);
    }

    private boolean contains(int skillIndex, boolean major) {
        for (int slot = 0; slot < clazz.skillPairs.length; slot++) {
            if (clazz.skillAt(slot, major) == skillIndex) {
                return true;
            }
        }
        return false;
    }

    /** Minor skill indices in class pair-slot order; empty without a class. */
    public List<Integer> minorSkillIndices() {
        return skillIndicesAt(false);
    }

    /** Major skill indices in class pair-slot order; empty without a class. */
    public List<Integer> majorSkillIndices() {
        return skillIndicesAt(true);
    }

    private List<Integer> skillIndicesAt(boolean major) {
        List<Integer> out = new ArrayList<>();
        if (clazz == null) {
            return out;
        }
        for (int slot = 0; slot < clazz.skillPairs.length; slot++) {
            out.add(clazz.skillAt(slot, major));
        }
        return out;
    }

    /**
     * Same-specialization test for skill-use progress: the
     * skill's SKDT specialization against the class
     * specialization, the comparison the buildPlayer
     * specialization pass uses (mechanicsmanagerimp.cpp:211-215
     * @ f4bec41). False without a class or a skill row.
     */
    public boolean isSameSpecialization(EsmSkill skill) {
        return clazz != null && skill != null && skill.specialization == clazz.specialization;
    }

    /**
     * Race display name for the review and the sheet: the FNAM
     * of the race named by {@link #raceId}, looked up
     * case-insensitively because Java maps may key records by
     * lowercase id while dialogs hand out file-case ids. Falls
     * back to the id itself, then to an empty string.
     */
    public String raceDisplayName(Map<String, EsmRace> races) {
        EsmRace race = find(races, raceId);
        if (race == null) {
            return raceId == null ? "" : raceId;
        }
        return race.displayName.isEmpty() ? race.id : race.displayName;
    }

    /**
     * Class display name: the chosen record's own name, which
     * covers stock and custom classes alike (a custom record
     * may not sit in any map). Falls back to the id, then to an
     * empty string without a class.
     */
    public String classDisplayName(Map<String, EsmClass> classes) {
        if (clazz == null) {
            return "";
        }
        EsmClass found = find(classes, clazz.id);
        EsmClass shown = found != null ? found : clazz;
        return shown.displayName.isEmpty() ? shown.id : shown.displayName;
    }

    /** Birthsign display name from the sign map; see {@link #raceDisplayName}. */
    public String birthSignDisplayName(Map<String, EsmBirthSign> birthSigns) {
        EsmBirthSign sign = find(birthSigns, birthsignId);
        if (sign == null) {
            return birthsignId == null ? "" : birthsignId;
        }
        return sign.name.isEmpty() ? sign.id : sign.name;
    }

    private static <T> T find(Map<String, T> byId, String id) {
        if (byId == null || id == null || id.isEmpty()) {
            return null;
        }
        T direct = byId.get(id);
        if (direct != null) {
            return direct;
        }
        String lowered = id.toLowerCase(Locale.ROOT);
        direct = byId.get(lowered);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, T> entry : byId.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(id)) {
                return entry.getValue();
            }
        }
        return null;
    }
}
