package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Per-actor known spells, abilities, powers, and disease entries, plus
 * once-per-24-hours power tracking. OpenMW MWMechanics::Spells
 * (spells.cpp @ f4bec41), minus the shared SpellList base layer: Java
 * seeds each instance list from the actor record instead.
 */
public final class Spells {
    private final List<String> spells = new ArrayList<>();
    private final Map<String, Double> usedPowers = new HashMap<>();
    private String selectedSpell = "";

    public Spells() {
    }

    public Spells(Collection<String> seed) {
        if (seed != null) {
            for (String id : seed) {
                addSpell(id);
            }
        }
    }

    private static String norm(String spellId) {
        return spellId == null ? "" : spellId.toLowerCase(Locale.ROOT);
    }

    // spells.cpp:53-61 @ f4bec41 (hasSpell; Java compares normalized ids)
    public boolean hasSpell(String spellId) {
        return spellId != null && spells.contains(norm(spellId));
    }

    // spells.cpp:76-80 @ f4bec41 (addSpell: dedup append)
    public boolean addSpell(String spellId) {
        String id = norm(spellId);
        if (id.isEmpty() || spells.contains(id)) {
            return false;
        }
        spells.add(id);
        return true;
    }

    /** Adds a spell; adding one already listed is a no-op (spells.cpp:63-74). */
    public boolean add(String spellId) {
        return addSpell(spellId);
    }

    // spells.cpp:96-101 @ f4bec41 (removeSpell)
    public boolean removeSpell(String spellId) {
        return spells.remove(norm(spellId));
    }

    // spells.cpp:87-94 @ f4bec41 (remove): removing the selected spell clears the selection.
    public boolean remove(String spellId) {
        String id = norm(spellId);
        boolean removed = removeSpell(id);
        if (removed && id.equals(selectedSpell)) {
            selectedSpell = "";
        }
        return removed;
    }

    // spells.cpp:103-106 @ f4bec41 (removeAllSpells)
    public void removeAllSpells() {
        spells.clear();
    }

    /** Known spell ids in insertion order (spells.cpp:43-51 iteration). */
    public List<String> getSpells() {
        return new ArrayList<>(spells);
    }

    public int size() {
        return spells.size();
    }

    public boolean isEmpty() {
        return spells.isEmpty();
    }

    // spells.cpp:115-118 @ f4bec41 (setSelectedSpell: does not verify availability)
    public void setSelectedSpell(String spellId) {
        selectedSpell = norm(spellId);
    }

    // spells.cpp:120-123 @ f4bec41 (getSelectedSpell: may be empty)
    public String getSelectedSpell() {
        return selectedSpell;
    }

    /** Index of the selected spell, or -1 when none is selected (Java cycle helper). */
    public int selectedIndex() {
        return spells.indexOf(selectedSpell);
    }

    // spells.cpp:125-130 @ f4bec41 (hasSpellType)
    public boolean hasSpellType(int type, Map<String, EsmSpell> byId) {
        for (String id : spells) {
            EsmSpell spell = byId == null ? null : byId.get(id);
            if (spell != null && spell.type == type) {
                return true;
            }
        }
        return false;
    }

    // spells.cpp:132-135 @ f4bec41 (hasCommonDisease)
    public boolean hasCommonDisease(Map<String, EsmSpell> byId) {
        return hasSpellType(EsmSpell.TYPE_DISEASE, byId);
    }

    // spells.cpp:137-140 @ f4bec41 (hasBlightDisease)
    public boolean hasBlightDisease(Map<String, EsmSpell> byId) {
        return hasSpellType(EsmSpell.TYPE_BLIGHT, byId);
    }

    // spells.cpp:180-190 @ f4bec41 (hasCorprusEffect)
    public static boolean hasCorprusEffect(EsmSpell spell) {
        if (spell == null) {
            return false;
        }
        for (io.github.jvmmw.esm.EsmEffect line : spell.effects) {
            if (line.effectId == MagicRules.EFFECT_CORPRUS) {
                return true;
            }
        }
        return false;
    }

    // spells.cpp:142-158 @ f4bec41 (purge): erases matching entries.
    // OpenMW also scrubs the shared base list; Java lists are instance-only.
    // The selection is deliberately left alone, as in OpenMW.
    public int purge(Map<String, EsmSpell> byId, Predicate<EsmSpell> filter) {
        int purged = 0;
        var iter = spells.listIterator();
        while (iter.hasNext()) {
            EsmSpell spell = byId == null ? null : byId.get(iter.next());
            if (spell != null && filter.test(spell)) {
                iter.remove();
                purged++;
            }
        }
        return purged;
    }

    // spells.cpp:160-163 @ f4bec41 (purgeCommonDisease)
    public int purgeCommonDisease(Map<String, EsmSpell> byId) {
        return purge(byId, spell -> spell.type == EsmSpell.TYPE_DISEASE);
    }

    // spells.cpp:165-168 @ f4bec41 (purgeBlightDisease: blight without corprus stays)
    public int purgeBlightDisease(Map<String, EsmSpell> byId) {
        return purge(byId, spell -> spell.type == EsmSpell.TYPE_BLIGHT && !hasCorprusEffect(spell));
    }

    // spells.cpp:170-173 @ f4bec41 (purgeCorprusDisease)
    public int purgeCorprusDisease(Map<String, EsmSpell> byId) {
        return purge(byId, Spells::hasCorprusEffect);
    }

    // spells.cpp:175-178 @ f4bec41 (purgeCurses)
    public int purgeCurses(Map<String, EsmSpell> byId) {
        return purge(byId, spell -> spell.type == EsmSpell.TYPE_CURSE);
    }

    // spells.cpp:192-197 @ f4bec41 (canUsePower): reusable 24 game hours after use.
    public boolean canUsePower(String spellId, double nowHours) {
        Double used = usedPowers.get(norm(spellId));
        return used == null || used + 24.0 <= nowHours;
    }

    // spells.cpp:199-209 @ f4bec41 (usePower: stamps the current time)
    public void usePower(String spellId, double nowHours) {
        usedPowers.put(norm(spellId), nowHours);
    }

    /** Save collect: copy of the once-per-day power use stamps. */
    public Map<String, Double> usedPowers() {
        return new HashMap<>(usedPowers);
    }

    /** Save-load restore: replaces the use stamps (keys normalized like usePower). */
    public void restoreUsedPowers(Map<String, Double> stamps) {
        usedPowers.clear();
        if (stamps != null) {
            for (Map.Entry<String, Double> e : stamps.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    usedPowers.put(norm(e.getKey()), e.getValue());
                }
            }
        }
    }

    /** New-game reset: every power reads unused again (stamps only; the spell list stands). */
    public void clearUsedPowers() {
        usedPowers.clear();
    }
}
