package io.github.jvmmw.save;

import io.github.jvmmw.esm.InventoryStateCodec;
import io.github.jvmmw.esm.JournalEntry;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Detached present-state snapshot: the {@link SaveFormat.Header}
 * plus the body groups the integrator collects from the live game
 * and applies on load. No {@code JvmMwApp} types are referenced, so
 * the format stays headless-testable; the integrator converts
 * between live state ({@code PlayerStats} pools, vitals, loot,
 * worn map, spells, journal, globals, position, cell, quickkeys)
 * and these plain values.
 *
 * <p>{@code inventory} is the per-unit store body
 * ({@link InventoryStateCodec#writeState} over the player
 * {@code ContainerStore}: per-entry count, both charges, soul,
 * owner/faction/rank, global variable, refnum, plus the selected
 * enchant item index). {@code wornByInventoryIndex} links an
 * equipment slot to the exact written entry (index into
 * {@code inventory.items()}), because worn units are entries of
 * that same store, not a second store; the legacy
 * {@code lootIds}/{@code wornBySlot} id-only lists stay as the
 * fallback surface for collectors that have no store body yet.
 * When {@code inventory} is non-empty it supersedes them.
 *
 * <p>{@code cellRemainders} (v18) carries the CSTA deleted/spawned
 * refs, moved-ref tags, and per-cell scalars parsed from an OpenMW
 * save ({@link CellStateRemainders}); empty means no suppression,
 * spawn, or retarget is applied. See {@link CellStateRemainderSection}
 * for the apply rules.
 *
 * <p>{@code merchants} (v17) carries per-merchant gold pool,
 * last-restock hours, and stock entries (see
 * {@link MerchantSection}); upstream keeps the first two on
 * creature stats, outside the inventory (creaturestats.cpp:
 * 514-515 @ f4bec41).
 *
 * <p>Excluded (disclosed omissions): talked-to set, effect
 * instances, active spells on actors, and world/cell object
 * state beyond {@code placedLocks} (v2: current-cell
 * door/container lock state by takeKey; other placed-object
 * changes reset on load because cells reload from ESM).
 * {@code attributes} holds 8 pools
 * and {@code skills} 27 in live use; the serializer is
 * size-agnostic and round-trips any count. Pool bases carry the
 * {@code PlayerStats} base arrays and {@code header.playerLevel()}
 * carries the level, so the five stat groups are: attribute pools,
 * skill pools (with progress), level (header), level progress, and
 * the two skill-increase counter lists. Feet position is TES feet
 * (integrator converts from eye: {@code (eye.x, -eye.z, eye.y - 96)}).
 */
public record SaveSnapshot(
        SaveFormat.Header header,
        int levelProgress,
        List<Integer> skillIncreasesForAttribute,
        List<Integer> skillIncreasesForSpecialization,
        List<AttributePool> attributes,
        List<SkillPool> skills,
        Vitals vitals,
        List<String> lootIds,
        Map<Integer, String> wornBySlot,
        List<String> spells,
        String selectedSpell,
        Map<String, Double> usedPowers,
        List<JournalEntry> journalEntries,
        Map<String, Integer> journalStages,
        Map<String, Float> scriptGlobals,
        Map<String, Integer> actorDispositions,
        float feetX,
        float feetY,
        float feetZ,
        float yaw,
        float pitch,
        boolean thirdPerson,
        float cameraDistance,
        CellDescriptor cell,
        List<QuickKey> quickKeys,
        InventoryStateCodec.InventoryData inventory,
        Map<Integer, Integer> wornByInventoryIndex,
        List<PlacedLockSection.PlacedLock> placedLocks,
        Map<String, Integer> actorReputations,
        int playerReputation,
        Map<String, Integer> factionRanks,
        Map<String, Integer> factionReputations,
        Set<String> expelledFactions,
        List<PlacedEnabledSection.PlacedEnabled> placedEnabled,
        List<PlacedEnabledByCellSection.PlacedEnabledByCell> placedEnabledByCell,
        List<PlacedLockByCellSection.PlacedLockByCell> placedLocksByCell,
        int bounty,
        int currentCrimeId,
        int paidCrimeId,
        List<WitnessSection.Witness> witnesses,
        List<ScriptStateSection.ScriptLocals> scriptLocals,
        List<ScriptStateSection.SavedGlobal> globalScripts,
        WeatherSection.Tail weather,
        List<String> usedBooks,
        Map<String, Object> luaState,
        WerewolfSection.Tail werewolf,
        MapSection.Tail mapState,
        List<String> knownTopics,
        Map<String, Map<String, Integer>> changedFactionReactions,
        List<MerchantSection.MerchantState> merchants,
        CellStateRemainders cellRemainders,
        MarkedPositionSection.Tail markedPosition) {

    /** One attribute pool: base, modifier, damage (stat.cpp @ f4bec41). */
    public record AttributePool(float base, float modifier, float damage) {
    }

    /** One skill pool plus use progress (stat.cpp @ f4bec41). */
    public record SkillPool(float base, float modifier, float damage, float progress) {
    }

    /** Current/base/bonus triples for health, magicka, fatigue. */
    public record Vitals(float health, float magicka, float fatigue,
                         float baseHealth, float baseMagicka, float baseFatigue,
                         float bonusHealth, float bonusMagicka, float bonusFatigue) {
        public static Vitals zero() {
            return new Vitals(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
        }
    }

    /**
     * Current cell: interior flag + name (interior) or grid
     * (exterior). Exterior reloads by grid, interior by name.
     */
    public record CellDescriptor(boolean interior, String name, int gridX, int gridY) {
        public CellDescriptor {
            name = name == null ? "" : name;
        }

        public static CellDescriptor exterior(int gridX, int gridY) {
            return new CellDescriptor(false, "", gridX, gridY);
        }

        public static CellDescriptor interior(String name) {
            return new CellDescriptor(true, name, 0, 0);
        }
    }

    /**
     * Saved-form quickkey slot: {@code QuickKeys.Type} saved value
     * (quickkeys.hpp:16-23 @ f4bec41) plus recorded id. Empty list
     * means the optional section is absent.
     */
    public record QuickKey(int typeValue, String id) {
        public QuickKey {
            id = id == null ? "" : id;
        }
    }

    public SaveSnapshot {
        Objects.requireNonNull(header, "header");
        skillIncreasesForAttribute = copyInts(skillIncreasesForAttribute);
        skillIncreasesForSpecialization = copyInts(skillIncreasesForSpecialization);
        attributes = attributes == null ? List.of() : List.copyOf(attributes);
        skills = skills == null ? List.of() : List.copyOf(skills);
        vitals = vitals == null ? Vitals.zero() : vitals;
        lootIds = lootIds == null ? List.of() : List.copyOf(lootIds);
        wornBySlot = wornBySlot == null ? Map.of() : Map.copyOf(wornBySlot);
        spells = spells == null ? List.of() : List.copyOf(spells);
        selectedSpell = selectedSpell == null ? "" : selectedSpell;
        usedPowers = usedPowers == null ? Map.of() : Map.copyOf(usedPowers);
        journalEntries = journalEntries == null ? List.of() : List.copyOf(journalEntries);
        journalStages = journalStages == null ? Map.of() : Map.copyOf(journalStages);
        scriptGlobals = scriptGlobals == null ? Map.of() : Map.copyOf(scriptGlobals);
        actorDispositions = actorDispositions == null ? Map.of() : Map.copyOf(actorDispositions);
        cell = cell == null ? CellDescriptor.exterior(0, 0) : cell;
        quickKeys = quickKeys == null ? List.of() : List.copyOf(quickKeys);
        inventory = inventory == null
                ? new InventoryStateCodec.InventoryData(List.of(), null)
                : new InventoryStateCodec.InventoryData(
                        inventory.items() == null ? List.of() : List.copyOf(inventory.items()),
                        inventory.selectedEnchantItem());
        wornByInventoryIndex = wornByInventoryIndex == null
                ? Map.of() : Map.copyOf(wornByInventoryIndex);
        placedLocks = placedLocks == null ? List.of() : List.copyOf(placedLocks);
        actorReputations = actorReputations == null ? Map.of() : Map.copyOf(actorReputations);
        factionRanks = factionRanks == null ? Map.of() : Map.copyOf(factionRanks);
        factionReputations = factionReputations == null ? Map.of() : Map.copyOf(factionReputations);
        expelledFactions = expelledFactions == null ? Set.of() : Set.copyOf(expelledFactions);
        placedEnabled = placedEnabled == null ? List.of() : List.copyOf(placedEnabled);
        placedEnabledByCell = placedEnabledByCell == null ? List.of() : List.copyOf(placedEnabledByCell);
        placedLocksByCell = placedLocksByCell == null ? List.of() : List.copyOf(placedLocksByCell);
        witnesses = witnesses == null ? List.of() : List.copyOf(witnesses);
        scriptLocals = scriptLocals == null ? List.of() : List.copyOf(scriptLocals);
        globalScripts = globalScripts == null ? List.of() : List.copyOf(globalScripts);
        weather = weather == null ? WeatherSection.Tail.defaults() : weather;
        usedBooks = usedBooks == null ? List.of() : List.copyOf(usedBooks);
        luaState = luaState == null ? Map.of() : new java.util.LinkedHashMap<>(luaState);
        werewolf = werewolf == null ? WerewolfSection.Tail.defaults() : werewolf;
        mapState = mapState == null ? MapSection.Tail.defaults() : mapState;
        knownTopics = knownTopics == null ? List.of() : List.copyOf(knownTopics);
        changedFactionReactions = changedFactionReactions == null ? Map.of()
            : copyReactions(changedFactionReactions);
        merchants = merchants == null ? List.of() : List.copyOf(merchants);
        cellRemainders = cellRemainders == null ? CellStateRemainders.empty() : cellRemainders;
        markedPosition = markedPosition == null ? MarkedPositionSection.Tail.defaults()
            : markedPosition;
    }

    /** Snapshot with only a header (empty body); test/collect default. */
    public static SaveSnapshot headerOnly(SaveFormat.Header header) {
        return builder(header).build();
    }

    /** Copy carrying the given CSTA remainders (null reads empty). */
    public SaveSnapshot withCellRemainders(CellStateRemainders remainders) {
        return new SaveSnapshot(header, levelProgress, skillIncreasesForAttribute,
                skillIncreasesForSpecialization, attributes, skills, vitals, lootIds,
                wornBySlot, spells, selectedSpell, usedPowers, journalEntries,
                journalStages, scriptGlobals, actorDispositions, feetX, feetY, feetZ,
                yaw, pitch, thirdPerson, cameraDistance, cell, quickKeys,
                inventory, wornByInventoryIndex, placedLocks, actorReputations,
                playerReputation, factionRanks, factionReputations,
                expelledFactions, placedEnabled, placedEnabledByCell, placedLocksByCell,
                bounty, currentCrimeId, paidCrimeId, witnesses, scriptLocals, globalScripts,
                weather, usedBooks, luaState, werewolf, mapState, knownTopics,
                changedFactionReactions, merchants,
                remainders == null ? CellStateRemainders.empty() : remainders,
                markedPosition);
    }

    /** Copy carrying the given per-ref script locals (null reads empty). */
    public SaveSnapshot withScriptLocals(List<ScriptStateSection.ScriptLocals> locals) {
        return new SaveSnapshot(header, levelProgress, skillIncreasesForAttribute,
                skillIncreasesForSpecialization, attributes, skills, vitals, lootIds,
                wornBySlot, spells, selectedSpell, usedPowers, journalEntries,
                journalStages, scriptGlobals, actorDispositions, feetX, feetY, feetZ,
                yaw, pitch, thirdPerson, cameraDistance, cell, quickKeys,
                inventory, wornByInventoryIndex, placedLocks, actorReputations,
                playerReputation, factionRanks, factionReputations,
                expelledFactions, placedEnabled, placedEnabledByCell, placedLocksByCell,
                bounty, currentCrimeId, paidCrimeId, witnesses,
                locals == null ? List.of() : locals, globalScripts,
                weather, usedBooks, luaState, werewolf, mapState, knownTopics,
                changedFactionReactions, merchants, cellRemainders, markedPosition);
    }

    /** Copy carrying the given Lua state map (null reads empty). */
    public SaveSnapshot withLuaState(Map<String, Object> state) {
        return new SaveSnapshot(header, levelProgress, skillIncreasesForAttribute,
                skillIncreasesForSpecialization, attributes, skills, vitals, lootIds,
                wornBySlot, spells, selectedSpell, usedPowers, journalEntries,
                journalStages, scriptGlobals, actorDispositions, feetX, feetY, feetZ,
                yaw, pitch, thirdPerson, cameraDistance, cell, quickKeys,
                inventory, wornByInventoryIndex, placedLocks, actorReputations,
                playerReputation, factionRanks, factionReputations,
                expelledFactions, placedEnabled, placedEnabledByCell, placedLocksByCell,
                bounty, currentCrimeId, paidCrimeId, witnesses, scriptLocals, globalScripts,
                weather, usedBooks,
                state == null ? Map.of() : state, werewolf, mapState, knownTopics,
                changedFactionReactions, merchants, cellRemainders, markedPosition);
    }

    /** Copy carrying the given Mark-spell recalled position (null reads no mark). */
    public SaveSnapshot withMarkedPosition(MarkedPositionSection.Tail marked) {
        return new SaveSnapshot(header, levelProgress, skillIncreasesForAttribute,
                skillIncreasesForSpecialization, attributes, skills, vitals, lootIds,
                wornBySlot, spells, selectedSpell, usedPowers, journalEntries,
                journalStages, scriptGlobals, actorDispositions, feetX, feetY, feetZ,
                yaw, pitch, thirdPerson, cameraDistance, cell, quickKeys,
                inventory, wornByInventoryIndex, placedLocks, actorReputations,
                playerReputation, factionRanks, factionReputations,
                expelledFactions, placedEnabled, placedEnabledByCell, placedLocksByCell,
                bounty, currentCrimeId, paidCrimeId, witnesses, scriptLocals, globalScripts,
                weather, usedBooks, luaState, werewolf, mapState, knownTopics,
                changedFactionReactions, merchants, cellRemainders,
                marked == null ? MarkedPositionSection.Tail.defaults() : marked);
    }

    /** Fluent construction over a required header. */
    public static Builder builder(SaveFormat.Header header) {
        return new Builder(header);
    }

    public static final class Builder {
        private final SaveFormat.Header header;
        private int levelProgress;
        private List<Integer> skillIncreasesForAttribute = List.of();
        private List<Integer> skillIncreasesForSpecialization = List.of();
        private List<AttributePool> attributes = List.of();
        private List<SkillPool> skills = List.of();
        private Vitals vitals = Vitals.zero();
        private List<String> lootIds = List.of();
        private Map<Integer, String> wornBySlot = Map.of();
        private List<String> spells = List.of();
        private String selectedSpell = "";
        private Map<String, Double> usedPowers = Map.of();
        private List<JournalEntry> journalEntries = List.of();
        private Map<String, Integer> journalStages = Map.of();
        private Map<String, Float> scriptGlobals = Map.of();
        private Map<String, Integer> actorDispositions = Map.of();
        private float feetX;
        private float feetY;
        private float feetZ;
        private float yaw;
        private float pitch;
        private boolean thirdPerson;
        private float cameraDistance;
        private CellDescriptor cell = CellDescriptor.exterior(0, 0);
        private List<QuickKey> quickKeys = List.of();
        private InventoryStateCodec.InventoryData inventory =
                new InventoryStateCodec.InventoryData(List.of(), null);
        private Map<Integer, Integer> wornByInventoryIndex = Map.of();
        private List<PlacedLockSection.PlacedLock> placedLocks = List.of();
        private Map<String, Integer> actorReputations = Map.of();
        private int playerReputation;
        private Map<String, Integer> factionRanks = Map.of();
        private Map<String, Integer> factionReputations = Map.of();
        private Set<String> expelledFactions = Set.of();
        private List<PlacedEnabledSection.PlacedEnabled> placedEnabled = List.of();
        private List<PlacedEnabledByCellSection.PlacedEnabledByCell> placedEnabledByCell = List.of();
        private List<PlacedLockByCellSection.PlacedLockByCell> placedLocksByCell = List.of();
        private int bounty;
        private int currentCrimeId;
        private int paidCrimeId = -1;
        private List<WitnessSection.Witness> witnesses = List.of();
        private List<ScriptStateSection.ScriptLocals> scriptLocals = List.of();
        private List<ScriptStateSection.SavedGlobal> globalScripts = List.of();
        private WeatherSection.Tail weather = WeatherSection.Tail.defaults();
        private List<String> usedBooks = List.of();
        private Map<String, Object> luaState = Map.of();
        private WerewolfSection.Tail werewolf = WerewolfSection.Tail.defaults();
        private MapSection.Tail mapState = MapSection.Tail.defaults();
        private List<String> knownTopics = List.of();
        private Map<String, Map<String, Integer>> changedFactionReactions = Map.of();
        private List<MerchantSection.MerchantState> merchants = List.of();
        private CellStateRemainders cellRemainders = CellStateRemainders.empty();
        private MarkedPositionSection.Tail markedPosition = MarkedPositionSection.Tail.defaults();

        private Builder(SaveFormat.Header header) {
            this.header = Objects.requireNonNull(header, "header");
        }

        public Builder levelProgress(int value) { levelProgress = value; return this; }
        public Builder skillIncreasesForAttribute(List<Integer> value) {
            skillIncreasesForAttribute = value; return this;
        }
        public Builder skillIncreasesForSpecialization(List<Integer> value) {
            skillIncreasesForSpecialization = value; return this;
        }
        public Builder attributes(List<AttributePool> value) { attributes = value; return this; }
        public Builder skills(List<SkillPool> value) { skills = value; return this; }
        public Builder vitals(Vitals value) { vitals = value; return this; }
        public Builder lootIds(List<String> value) { lootIds = value; return this; }
        public Builder wornBySlot(Map<Integer, String> value) { wornBySlot = value; return this; }
        public Builder spells(List<String> value) { spells = value; return this; }
        public Builder selectedSpell(String value) { selectedSpell = value; return this; }
        public Builder usedPowers(Map<String, Double> value) { usedPowers = value; return this; }
        public Builder journalEntries(List<JournalEntry> value) { journalEntries = value; return this; }
        public Builder journalStages(Map<String, Integer> value) { journalStages = value; return this; }
        public Builder scriptGlobals(Map<String, Float> value) { scriptGlobals = value; return this; }
        public Builder actorDispositions(Map<String, Integer> value) {
            actorDispositions = value; return this;
        }
        public Builder feet(float x, float y, float z) { feetX = x; feetY = y; feetZ = z; return this; }
        public Builder yaw(float value) { yaw = value; return this; }
        public Builder pitch(float value) { pitch = value; return this; }
        public Builder thirdPerson(boolean value) { thirdPerson = value; return this; }
        public Builder cameraDistance(float value) { cameraDistance = value; return this; }
        public Builder cell(CellDescriptor value) { cell = value; return this; }
        public Builder quickKeys(List<QuickKey> value) { quickKeys = value; return this; }
        public Builder inventory(InventoryStateCodec.InventoryData value) {
            inventory = value; return this;
        }
        public Builder wornByInventoryIndex(Map<Integer, Integer> value) {
            wornByInventoryIndex = value; return this;
        }
        public Builder placedLocks(List<PlacedLockSection.PlacedLock> value) {
            placedLocks = value; return this;
        }
        public Builder actorReputations(Map<String, Integer> value) {
            actorReputations = value; return this;
        }
        public Builder playerReputation(int value) {
            playerReputation = value; return this;
        }
        public Builder factionRanks(Map<String, Integer> value) {
            factionRanks = value; return this;
        }
        public Builder factionReputations(Map<String, Integer> value) {
            factionReputations = value; return this;
        }
        public Builder expelledFactions(Set<String> value) {
            expelledFactions = value; return this;
        }
        public Builder placedEnabled(List<PlacedEnabledSection.PlacedEnabled> value) {
            placedEnabled = value; return this;
        }
        public Builder placedEnabledByCell(List<PlacedEnabledByCellSection.PlacedEnabledByCell> value) {
            placedEnabledByCell = value; return this;
        }
        public Builder placedLocksByCell(List<PlacedLockByCellSection.PlacedLockByCell> value) {
            placedLocksByCell = value; return this;
        }
        public Builder bounty(int value) { bounty = value; return this; }
        public Builder currentCrimeId(int value) { currentCrimeId = value; return this; }
        public Builder paidCrimeId(int value) { paidCrimeId = value; return this; }
        public Builder witnesses(List<WitnessSection.Witness> value) {
            witnesses = value; return this;
        }
        public Builder scriptLocals(List<ScriptStateSection.ScriptLocals> value) {
            scriptLocals = value; return this;
        }
        public Builder globalScripts(List<ScriptStateSection.SavedGlobal> value) {
            globalScripts = value; return this;
        }
        public Builder weather(WeatherSection.Tail value) {
            weather = value; return this;
        }
        public Builder usedBooks(List<String> value) {
            usedBooks = value; return this;
        }
        public Builder luaState(Map<String, Object> value) {
            luaState = value; return this;
        }
        public Builder werewolf(WerewolfSection.Tail value) {
            werewolf = value; return this;
        }
        public Builder mapState(MapSection.Tail value) {
            mapState = value; return this;
        }
        public Builder knownTopics(List<String> value) {
            knownTopics = value; return this;
        }
        public Builder changedFactionReactions(Map<String, Map<String, Integer>> value) {
            changedFactionReactions = value; return this;
        }
        public Builder merchants(List<MerchantSection.MerchantState> value) {
            merchants = value; return this;
        }
        public Builder cellRemainders(CellStateRemainders value) {
            cellRemainders = value; return this;
        }
        public Builder markedPosition(MarkedPositionSection.Tail value) {
            markedPosition = value; return this;
        }

        public SaveSnapshot build() {
            return new SaveSnapshot(header, levelProgress, skillIncreasesForAttribute,
                    skillIncreasesForSpecialization, attributes, skills, vitals, lootIds,
                    wornBySlot, spells, selectedSpell, usedPowers, journalEntries,
                    journalStages, scriptGlobals, actorDispositions, feetX, feetY, feetZ,
                    yaw, pitch, thirdPerson, cameraDistance, cell, quickKeys,
                    inventory, wornByInventoryIndex, placedLocks, actorReputations,
                    playerReputation, factionRanks, factionReputations,
                    expelledFactions, placedEnabled, placedEnabledByCell, placedLocksByCell,
                    bounty, currentCrimeId, paidCrimeId, witnesses, scriptLocals, globalScripts, weather, usedBooks, luaState, werewolf, mapState, knownTopics, changedFactionReactions, merchants, cellRemainders, markedPosition);
        }
    }

    private static List<Integer> copyInts(List<Integer> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    private static Map<String, Map<String, Integer>> copyReactions(
            Map<String, Map<String, Integer>> source) {
        Map<String, Map<String, Integer>> copy = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, Map<String, Integer>> entry : source.entrySet()) {
            copy.put(entry.getKey(), entry.getValue() == null
                ? Map.of() : new java.util.LinkedHashMap<>(entry.getValue()));
        }
        return java.util.Collections.unmodifiableMap(copy);
    }
}
