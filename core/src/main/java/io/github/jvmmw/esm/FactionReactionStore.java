package io.github.jvmmw.esm;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Directive faction-reaction base values plus the runtime override
 * map the dialogue manager writes through script commands:
 * {@code ModFactionReaction} (additive) and
 * {@code SetFactionReaction} (absolute). Port of the pure map logic
 * in OpenMW dialoguemanagerimp.cpp:702-754 @ f4bec41, split out so
 * the FACTION record parse (integrator-owned, Phase 1) can supply
 * the base reactions through the constructor without this class
 * knowing the record layout.
 *
 * <p>Keys are faction ids normalized to lowercase, matching OpenMW
 * {@code ESM::RefId} lowercase normalization. Overrides survive
 * {@code DialogueManager.clear()} in OpenMW (dialoguemanagerimp.cpp
 * :73-82 never touches the map), so this store has no clear method.
 * OpenMW also verifies both factions exist in the store before
 * mod/set (:705-706, :717-718); Java has no faction store to check
 * against yet, so unknown ids simply key the maps. The integrator
 * validates ids at the script-command seam if strictness is wanted.
 */
public final class FactionReactionStore {
    private final Map<String, Map<String, Integer>> baseReactions = new LinkedHashMap<>();
    private final Map<String, Map<String, Integer>> overrides = new LinkedHashMap<>();

    /**
     * @param baseReactions faction1 (any case) to faction2 (any case)
     *                      to directed base reaction; copied, keys
     *                      lowercased. {@code null} means no base data.
     */
    public FactionReactionStore(Map<String, Map<String, Integer>> baseReactions) {
        if (baseReactions != null) {
            for (Map.Entry<String, Map<String, Integer>> entry : baseReactions.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                Map<String, Integer> inner = new LinkedHashMap<>();
                for (Map.Entry<String, Integer> reaction : entry.getValue().entrySet()) {
                    if (reaction.getKey() != null && reaction.getValue() != null) {
                        inner.put(normalize(reaction.getKey()), reaction.getValue());
                    }
                }
                this.baseReactions.put(normalize(entry.getKey()), inner);
            }
        }
    }

    // OpenMW dialoguemanagerimp.cpp:702-712 @ f4bec41.
    public void modFactionReaction(String faction1, String faction2, int diff) {
        int newValue = getFactionReaction(faction1, faction2) + diff;
        overrideMap(faction1).put(normalize(faction2), newValue);
    }

    // OpenMW dialoguemanagerimp.cpp:714-722 @ f4bec41.
    public void setFactionReaction(String faction1, String faction2, int absolute) {
        overrideMap(faction1).put(normalize(faction2), absolute);
    }

    // OpenMW dialoguemanagerimp.cpp:724-743 @ f4bec41: an override
    // wins, then the base reaction, else 0.
    public int getFactionReaction(String faction1, String faction2) {
        String first = normalize(faction1);
        String second = normalize(faction2);
        Map<String, Integer> overridden = overrides.get(first);
        if (overridden != null) {
            Integer value = overridden.get(second);
            if (value != null) {
                return value;
            }
        }
        Map<String, Integer> base = baseReactions.get(first);
        if (base != null) {
            Integer value = base.get(second);
            if (value != null) {
                return value;
            }
        }
        return 0;
    }

    /**
     * OpenMW dialoguemanagerimp.cpp:745-754 @ f4bec41 returns a
     * pointer to the override sub-map, or null when the faction has
     * no overrides. Java returns an unmodifiable copy (empty when
     * there are none) so callers cannot mutate the live map.
     */
    public Map<String, Integer> getFactionReactionOverrides(String faction) {
        Map<String, Integer> overridden = overrides.get(normalize(faction));
        if (overridden == null) {
            return Map.of();
        }
        return Map.copyOf(overridden);
    }

    /**
     * Deep copy of the override map for save writing (OpenMW
     * {@code DialogueState::mChangedFactionReaction},
     * dialoguemanagerimp.cpp:678 @ f4bec41). Keys are normalized.
     */
    public Map<String, Map<String, Integer>> exportOverrides() {
        Map<String, Map<String, Integer>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, Integer>> entry : overrides.entrySet()) {
            copy.put(entry.getKey(), new LinkedHashMap<>(entry.getValue()));
        }
        return copy;
    }

    /**
     * Replaces the whole override map from save state (OpenMW
     * readRecord assigns {@code mChangedFactionReaction} wholesale,
     * dialoguemanagerimp.cpp:697 @ f4bec41). Null clears.
     */
    public void importOverrides(Map<String, Map<String, Integer>> saved) {
        overrides.clear();
        if (saved == null) {
            return;
        }
        for (Map.Entry<String, Map<String, Integer>> entry : saved.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            Map<String, Integer> inner = new LinkedHashMap<>();
            for (Map.Entry<String, Integer> reaction : entry.getValue().entrySet()) {
                if (reaction.getKey() != null && reaction.getValue() != null) {
                    inner.put(normalize(reaction.getKey()), reaction.getValue());
                }
            }
            overrides.put(normalize(entry.getKey()), inner);
        }
    }

    private Map<String, Integer> overrideMap(String faction1) {
        return overrides.computeIfAbsent(normalize(faction1), key -> new LinkedHashMap<>());
    }

    private static String normalize(String factionId) {
        return factionId == null ? "" : factionId.toLowerCase(Locale.ROOT);
    }
}
