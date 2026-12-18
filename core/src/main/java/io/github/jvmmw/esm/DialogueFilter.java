package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Faithful port of OpenMW MWDialogue::Filter (filter.cpp:82-780
 * @ f4bec41) plus the SelectWrapper type dispatch it relies on
 * (selectwrapper.cpp:52-278 @ f4bec41). Selection is first-match in
 * INFO file order (filter.cpp:747-757), never DialogueSelect's
 * highest-specificity score; {@code DialogueSelect} stays untouched
 * for compatibility and callers migrate to this class.
 *
 * <p>Every live runtime read OpenMW makes through the world,
 * actors, journal and mechanics manager arrives through the
 * injected {@link Conditions} supplier, read fresh on each test so
 * script writes mid-conversation are visible immediately. Condition
 * function codes are the ESM::DialogueCondition enum values
 * (dialoguecondition.hpp:18-108 @ f4bec41) carried by
 * {@link EsmDialCondition#function}. Unknown typed functions throw
 * {@link IllegalStateException}, mirroring OpenMW's
 * std::runtime_error; Type_None conditions pass (filter.cpp:282-283).
 */
public final class DialogueFilter {
    /** One matching INFO plus the dialogue it came from (filter.hpp:56). */
    public record Response(EsmDial dialogue, EsmDialInfo info) {
    }

    /**
     * Live per-actor runtime reads. Defaults are neutral (empty ids,
     * rank -1, missing locals/globals) so test fakes override only
     * what a case exercises; the integrator must override every read
     * the shipped data needs. Ids are compared case-insensitively
     * (OpenMW RefId normalization) except where a method notes the
     * OpenMW prefix rule.
     */
    public interface Conditions {
        default boolean isCreature() { return false; }
        default boolean isNpc() { return !isCreature(); }
        default String actorId() { return ""; }
        default String actorRace() { return ""; }
        default String actorClass() { return ""; }
        /** Primary faction, "" when factionless. */
        default String actorFaction() { return ""; }
        /** Primary faction rank; -1 when factionless. */
        default int actorRank() { return -1; }
        /** (female ? 0 : 1) exactly as filter.cpp:158 computes it; -1 = unset. */
        default int actorGenderCode() { return -1; }
        /** Female flag behind actorGenderCode(); overridable directly. */
        default boolean actorFemale() { return actorGenderCode() == 0; }
        default int actorLevel() { return 0; }
        default int actorReputation() { return 0; }
        default boolean actorWerewolf() { return false; }
        /** AI setting by argument (Hello 0, Fight 1, Flee 2, Alarm 3), base value. */
        default int aiSetting(int argument) { return 0; }
        default int friendlyHits() { return 0; }
        default int actorHealthPercent() { return 100; }
        /** 0 no target, 1 creature target, 2 werewolf NPC target (filter.cpp:553-566). */
        default int creatureTarget() { return 0; }
        default boolean alarmed() { return false; }
        default boolean attacked() { return false; }
        default boolean detected() { return false; }
        default boolean shouldAttack() { return false; }
        default String actorCellName() { return ""; }
        default boolean actorHasScript() { return false; }
        /** Local variable type 's'/'l'/'f', or ' ' when absent. */
        default char actorLocalType(String name) { return ' '; }
        default int actorLocalIndex(String name) { return -1; }
        default boolean actorLocalsEmpty() { return true; }
        default int actorLocalShort(int index) { return 0; }
        default long actorLocalLong(int index) { return 0; }
        default float actorLocalFloat(int index) { return 0f; }

        default String playerCellName() { return ""; }
        default String playerRace() { return ""; }
        /** Player faction ranks by lowercase faction id. */
        default Map<String, Integer> playerFactionRanks() { return Map.of(); }
        /** getFactionRank(player, faction); -1 when not a member. */
        default int playerFactionRank(String factionId) { return -1; }
        default boolean playerInFaction(String factionId) { return false; }
        default boolean playerExpelled(String factionId) { return false; }
        default int playerReputation() { return 0; }
        default int playerLevel() { return 1; }
        /** 0 male, 1 female (filter.cpp:449). */
        default int playerGender() { return 0; }
        default int playerBounty() { return 0; }
        default int playerWerewolfKills() { return 0; }
        default boolean playerCommonDisease() { return false; }
        default boolean playerBlightDisease() { return false; }
        default boolean playerCorprus() { return false; }
        default boolean playerVampire() { return false; }
        /** Modified attribute value by argument index 0..7. */
        default int playerAttribute(int argument) { return 0; }
        /** Modified skill value by argument index 0..26. */
        default int playerSkill(int argument) { return 0; }
        default float playerHealth() { return 0f; }
        default float playerMagicka() { return 0f; }
        default float playerFatigue() { return 0f; }
        default int playerHealthPercent() { return 0; }
        default int playerClothingModifier() { return 0; }

        default int journalIndex(String topicId) { return 0; }
        default int inventoryCount(String itemId) { return 0; }
        default int countDeaths(String refId) { return 0; }
        /** Global type 's'/'l'/'f', or ' ' when missing (filter.cpp:306). */
        default char globalType(String name) { return ' '; }
        default float globalFloat(String name) { return 0f; }
        default int currentWeather() { return 0; }
        default boolean inExteriorOrQuasiExterior() { return false; }
        /** Clamped derived disposition of the actor (filter.cpp:224). */
        default int derivedDisposition() { return 50; }
        default int factionReaction(String faction1, String faction2) { return 0; }
        default boolean hasFactionRankSkillRequirements(String factionId, int rank) { return false; }
        default boolean hasFactionRankReputationRequirements(String factionId, int rank) { return false; }
        /** Dialogue by lowercase id, or null (used for "Info Refusal"). */
        default EsmDial findDialogue(String id) { return null; }
    }

    private final Conditions conditions;
    private final int choice;
    private final boolean talkedToPlayer;

    // OpenMW filter.cpp:714-719 @ f4bec41.
    public DialogueFilter(Conditions conditions, int choice, boolean talkedToPlayer) {
        this.conditions = conditions;
        this.choice = choice;
        this.talkedToPlayer = talkedToPlayer;
    }

    // OpenMW filter.cpp:82-163 @ f4bec41. The creature early-true
    // returns at :102, :114, :126, :134, :146 skip every later check
    // (including gender) exactly as in OpenMW.
    public boolean testActor(EsmDialInfo info) {
        boolean isCreature = conditions.isCreature();

        if (!isEmpty(info.actor)) {
            if (!ciEqual(info.actor, conditions.actorId())) {
                return false;
            }
        } else if (isCreature) {
            return false;
        }

        if (!isEmpty(info.race)) {
            if (isCreature) {
                return true;
            }
            if (!ciEqual(info.race, conditions.actorRace())) {
                return false;
            }
        }

        if (!isEmpty(info.classId)) {
            if (isCreature) {
                return true;
            }
            if (!ciEqual(info.classId, conditions.actorClass())) {
                return false;
            }
        }

        if (info.factionLess) {
            if (isCreature) {
                return true;
            }
            if (!isEmpty(conditions.actorFaction())) {
                return false;
            }
        } else if (!isEmpty(info.faction)) {
            if (isCreature) {
                return true;
            }
            if (!ciEqual(conditions.actorFaction(), info.faction)) {
                return false;
            }
            if (conditions.actorRank() < info.rank) {
                return false;
            }
        } else if (info.rank != -1) {
            if (isCreature) {
                return true;
            }
            if (conditions.actorRank() < info.rank) {
                return false;
            }
        }

        // filter.cpp:155-160: reject when DATA gender equals
        // (female ? 0 : 1); the supplier folds the female flag into
        // actorGenderCode() exactly that way. DATA gender NA (-1)
        // never equals 0/1 upstream, so it passes; an unset supplier
        // (-1) likewise never rejects.
        if (!isCreature) {
            if (info.gender != -1 && info.gender == conditions.actorGenderCode()) {
                return false;
            }
        }

        return true;
    }

    // OpenMW filter.cpp:165-206 @ f4bec41.
    public boolean testPlayer(EsmDialInfo info) {
        if (!isEmpty(info.pcFaction)) {
            Integer rank = conditions.playerFactionRanks().get(lower(info.pcFaction));
            if (rank == null) {
                return false;
            }
            if (rank < info.pcRank) {
                return false;
            }
        } else if (info.pcRank != -1) {
            Integer rank = conditions.playerFactionRanks().get(lower(conditions.actorFaction()));
            if (rank == null) {
                return false;
            }
            if (rank < info.pcRank) {
                return false;
            }
        }

        if (!isEmpty(info.cell)) {
            String playerCell = conditions.playerCellName() == null ? "" : conditions.playerCellName();
            if (!ciStartsWith(playerCell, info.cell)) {
                return false;
            }
        }

        return true;
    }

    // OpenMW filter.cpp:208-215 @ f4bec41.
    public boolean testSelectStructs(EsmDialInfo info) {
        for (EsmDialCondition select : info.conditions) {
            if (!testSelectStruct(select)) {
                return false;
            }
        }
        return true;
    }

    // OpenMW filter.cpp:217-228 @ f4bec41.
    public boolean testDisposition(EsmDialInfo info, boolean invert) {
        if (conditions.isCreature()) {
            return true;
        }
        int actorDisposition = conditions.derivedDisposition();
        return invert
            ? (info.disposition == 0 || actorDisposition < info.disposition)
            : (actorDisposition >= info.disposition);
    }

    public boolean testDisposition(EsmDialInfo info) {
        return testDisposition(info, false);
    }

    // OpenMW filter.cpp:230-264 @ f4bec41.
    public boolean testFunctionLocal(EsmDialCondition select) {
        if (!conditions.actorHasScript()) {
            return false;
        }
        String name = getName(select);
        char type = conditions.actorLocalType(name);
        if (type == ' ') {
            return false;
        }
        int index = conditions.actorLocalIndex(name);
        if (index < 0) {
            return false;
        }
        if (conditions.actorLocalsEmpty()) {
            return selectCompareInt(select, 0);
        }
        switch (type) {
            case 's':
                return selectCompareInt(select, conditions.actorLocalShort(index));
            case 'l':
                return selectCompareLong(select, conditions.actorLocalLong(index));
            case 'f':
                return selectCompareFloat(select, conditions.actorLocalFloat(index));
            default:
                throw new IllegalStateException("unknown local variable type in dialogue filter");
        }
    }

    // OpenMW filter.cpp:266-297 @ f4bec41.
    public boolean testSelectStruct(EsmDialCondition select) {
        // Function_Choice = 50 (dialoguecondition.hpp:70).
        if (select.function == 50 && choice == -1) {
            return false;
        }
        // Function_Weather = 59 (dialoguecondition.hpp:79).
        if (select.function == 59 && !conditions.inExteriorOrQuasiExterior()) {
            return false;
        }
        switch (getType(select)) {
            case NONE:
                return true;
            case INTEGER:
                return selectCompareInt(select, getSelectStructInteger(select));
            case NUMERIC:
                return testSelectStructNumeric(select);
            case BOOLEAN:
                return selectCompareBool(select, getSelectStructBoolean(select));
            case INVERTED:
                return getSelectStructBoolean(select);
            default:
                return true;
        }
    }

    // OpenMW filter.cpp:299-350 @ f4bec41.
    public boolean testSelectStructNumeric(EsmDialCondition select) {
        switch (select.function) {
            case 74: { // Function_Global
                String name = getName(select);
                if (conditions.globalType(name) == ' ') {
                    return true;
                }
                return selectCompareFloat(select, conditions.globalFloat(name));
            }
            case 75: // Function_Local
                return testFunctionLocal(select);
            case 84: // Function_NotLocal
                return !testFunctionLocal(select);
            case 7: // Function_PcHealthPercent: int(ratio * 100)
                return selectCompareInt(select, conditions.playerHealthPercent());
            case 8: // Function_PcMagicka
                return selectCompareFloat(select, conditions.playerMagicka());
            case 9: // Function_PcFatigue
                return selectCompareFloat(select, conditions.playerFatigue());
            case 64: // Function_PcHealth
                return selectCompareFloat(select, conditions.playerHealth());
            case 4: // Function_Health_Percent
                return selectCompareInt(select, conditions.actorHealthPercent());
            default:
                throw new IllegalStateException("unknown numeric select function");
        }
    }

    // OpenMW filter.cpp:352-572 @ f4bec41 (first half).
    public int getSelectStructInteger(EsmDialCondition select) {
        switch (select.function) {
            case 76: // Function_Journal
                return conditions.journalIndex(getId(select));
            case 77: // Function_Item
                return conditions.inventoryCount(getId(select));
            case 78: // Function_Dead
                return conditions.countDeaths(getId(select));
            case 50: // Function_Choice
                return choice;
            case 67: // Function_Fight
            case 68: // Function_Hello
            case 69: // Function_Alarm
            case 70: { // Function_Flee
                int argument = getArgument(select);
                if (argument < 0 || argument > 3) {
                    throw new IllegalStateException("AiSetting index is out of range");
                }
                return conditions.aiSetting(argument);
            }
            case 10: case 51: case 52: case 53: case 54: case 55: case 56: case 57:
                // PcStrength/PcIntelligence/.../PcLuck attributes
                return conditions.playerAttribute(getArgument(select));
            case 11: case 12: case 13: case 14: case 15: case 16: case 17: case 18:
            case 19: case 20: case 21: case 22: case 23: case 24: case 25: case 26:
            case 27: case 28: case 29: case 30: case 31: case 32: case 33: case 34:
            case 35: case 36: case 37:
                // PcBlock ... PcHandToHand skills
                return conditions.playerSkill(getArgument(select));
            case 66: { // Function_FriendHit: min(hits, 4)
                int hits = conditions.friendlyHits();
                return hits > 4 ? 4 : hits;
            }
            case 6: // Function_PcLevel
                return conditions.playerLevel();
            case 38: // Function_PcGender
                return conditions.playerGender();
            case 42: // Function_PcClothingModifier (supplier sums worn slots)
                return conditions.playerClothingModifier();
            case 43: // Function_PcCrimeLevel
                return conditions.playerBounty();
            case 61: // Function_Level
                return conditions.actorLevel();
            case 5: // Function_PcReputation
                return conditions.playerReputation();
            case 59: // Function_Weather
                return conditions.currentWeather();
            case 3: // Function_Reputation
                if (!conditions.isNpc()) {
                    return 0;
                }
                return conditions.actorReputation();
            case 73: // Function_PcWerewolfKills
                return conditions.playerWerewolfKills();
            case 65: // Function_CreatureTarget (supplier folds target test)
                return conditions.creatureTarget();
            default:
                break;
        }
        return getSelectStructIntegerRest(select);
    }

    // OpenMW filter.cpp:472-551 @ f4bec41 (second half).
    private int getSelectStructIntegerRest(EsmDialCondition select) {
        switch (select.function) {
            case 2: { // Function_RankRequirement
                String faction = conditions.actorFaction();
                if (isEmpty(faction)) {
                    return 0;
                }
                int rank = getFactionRank(faction);
                if (rank >= 9) {
                    return 0;
                }
                int result = 0;
                if (hasFactionRankSkillRequirements(faction, rank + 1)) {
                    result += 1;
                }
                if (hasFactionRankReputationRequirements(faction, rank + 1)) {
                    result += 2;
                }
                return result;
            }
            case 47: { // Function_FactionRankDifference
                String faction = conditions.actorFaction();
                if (isEmpty(faction)) {
                    return 0;
                }
                int rank = getFactionRank(faction);
                int npcRank = conditions.actorRank();
                return rank - npcRank;
            }
            case 0: // Function_FacReactionLowest
            case 1: { // Function_FacReactionHighest
                boolean low = select.function == 0;
                String factionId = conditions.actorFaction();
                if (isEmpty(factionId)) {
                    return 0;
                }
                int value = 0;
                for (String playerFaction : conditions.playerFactionRanks().keySet()) {
                    int reaction = conditions.factionReaction(factionId, playerFaction);
                    if (low ? reaction < value : reaction > value) {
                        value = reaction;
                    }
                }
                return value;
            }
            default:
                throw new IllegalStateException("unknown integer select function");
        }
    }

    // OpenMW filter.cpp:574-680 @ f4bec41.
    public boolean getSelectStructBoolean(EsmDialCondition select) {
        switch (select.function) {
            case 79: // Function_NotId
                return !ciEqual(conditions.actorId(), getId(select));
            case 80: // Function_NotFaction
                return !ciEqual(conditions.actorFaction(), getId(select));
            case 81: // Function_NotClass
                return !conditions.isNpc() || !ciEqual(conditions.actorClass(), getId(select));
            case 82: // Function_NotRace
                return !conditions.isNpc() || !ciEqual(conditions.actorRace(), getId(select));
            case 83: { // Function_NotCell: prefix rule on the actor cell
                String actorCell = conditions.actorCellName() == null ? "" : conditions.actorCellName();
                return !ciStartsWith(actorCell, getCellName(select));
            }
            case 44: // Function_SameSex: Female-flag equality (filter.cpp:604-605)
                if (!conditions.isNpc()) {
                    return false;
                }
                return conditions.actorFemale() == (conditions.playerGender() == 1);
            case 45: // Function_SameRace
                if (!conditions.isNpc()) {
                    return false;
                }
                return ciEqual(conditions.actorRace(), conditions.playerRace());
            case 46: // Function_SameFaction
                return conditions.playerInFaction(conditions.actorFaction());
            case 40: // Function_PcCommonDisease
                return conditions.playerCommonDisease();
            case 41: // Function_PcBlightDisease
                return conditions.playerBlightDisease();
            case 58: // Function_PcCorprus
                return conditions.playerCorprus();
            case 39: { // Function_PcExpelled
                String faction = conditions.actorFaction();
                if (isEmpty(faction)) {
                    return false;
                }
                return conditions.playerExpelled(faction);
            }
            case 60: // Function_PcVampire
                return conditions.playerVampire();
            case 63: // Function_TalkedToPc
                return talkedToPlayer;
            case 49: // Function_Alarmed
                return conditions.alarmed();
            case 48: // Function_Detected
                return conditions.detected();
            case 62: // Function_Attacked
                return conditions.attacked();
            case 71: // Function_ShouldAttack
                return conditions.shouldAttack();
            case 72: // Function_Werewolf
                return conditions.isNpc() && conditions.actorWerewolf();
            default:
                throw new IllegalStateException("unknown boolean select function");
        }
    }

    // OpenMW filter.cpp:682-686 @ f4bec41 (player faction rank).
    public int getFactionRank(String factionId) {
        return conditions.playerFactionRank(factionId);
    }

    // OpenMW filter.cpp:688-702 @ f4bec41; FACTION rank data arrives
    // through the supplier until the Phase 1 parse lands.
    public boolean hasFactionRankSkillRequirements(String factionId, int rank) {
        return conditions.hasFactionRankSkillRequirements(factionId, rank);
    }

    // OpenMW filter.cpp:704-712 @ f4bec41.
    public boolean hasFactionRankReputationRequirements(String factionId, int rank) {
        return conditions.hasFactionRankReputationRequirements(factionId, rank);
    }

    // OpenMW filter.cpp:721-730 @ f4bec41. Java returns null for the
    // empty pair OpenMW returns as {}.
    public Response search(EsmDial dialogue, boolean fallbackToInfoRefusal) {
        List<Response> suitableInfos = list(dialogue, fallbackToInfoRefusal, false);
        if (suitableInfos.isEmpty()) {
            return null;
        }
        return suitableInfos.get(0);
    }

    // OpenMW filter.cpp:732-735 @ f4bec41.
    public boolean couldPotentiallyMatch(EsmDialInfo info) {
        return testActor(info) && matchesStaticFilters(info, conditions);
    }

    // OpenMW filter.cpp:737-780 @ f4bec41. First match wins unless
    // searchAll; the Info Refusal fallback (:760-777) fires only
    // when some INFO passed every test except disposition. OpenMW
    // dereferences the "Info Refusal" store lookup; Java treats a
    // missing dialogue as no fallback.
    public List<Response> list(EsmDial dialogue, boolean fallbackToInfoRefusal, boolean searchAll,
                               boolean invertDisposition) {
        List<Response> infos = new ArrayList<>();
        boolean infoRefusal = false;

        for (EsmDialInfo info : dialogue.infos) {
            if (testActor(info) && testPlayer(info) && testSelectStructs(info)) {
                if (testDisposition(info, invertDisposition)) {
                    infos.add(new Response(dialogue, info));
                    if (!searchAll) {
                        break;
                    }
                } else {
                    infoRefusal = true;
                }
            }
        }

        if (infos.isEmpty() && infoRefusal && fallbackToInfoRefusal) {
            EsmDial infoRefusalDialogue = conditions.findDialogue("info refusal");
            if (infoRefusalDialogue != null) {
                for (EsmDialInfo info : infoRefusalDialogue.infos) {
                    if (testActor(info) && testPlayer(info) && testSelectStructs(info)
                            && testDisposition(info, invertDisposition)) {
                        infos.add(new Response(infoRefusalDialogue, info));
                        if (!searchAll) {
                            break;
                        }
                    }
                }
            }
        }

        return infos;
    }

    public List<Response> list(EsmDial dialogue, boolean fallbackToInfoRefusal, boolean searchAll) {
        return list(dialogue, fallbackToInfoRefusal, searchAll, false);
    }

    // OpenMW filter.cpp:31-46 @ f4bec41 (per-select static filter).
    private static boolean matchesStaticFilters(EsmDialCondition select, Conditions conditions) {
        String selectId = getId(select);
        if (select.function == 79) { // Function_NotId
            return !ciEqual(conditions.actorId(), selectId);
        }
        if (conditions.isNpc()) {
            if (select.function == 80) { // Function_NotFaction
                return !ciEqual(conditions.actorFaction(), selectId);
            } else if (select.function == 81) { // Function_NotClass
                return !ciEqual(conditions.actorClass(), selectId);
            } else if (select.function == 82) { // Function_NotRace
                return !ciEqual(conditions.actorRace(), selectId);
            }
        }
        return true;
    }

    // OpenMW filter.cpp:48-79 @ f4bec41 (per-INFO static filter).
    private static boolean matchesStaticFilters(EsmDialInfo info, Conditions conditions) {
        for (EsmDialCondition select : info.conditions) {
            Type type = getType(select);
            if (type == Type.BOOLEAN) {
                if (!selectCompareBool(select, matchesStaticFilters(select, conditions))) {
                    return false;
                }
            } else if (type == Type.INVERTED) {
                if (!matchesStaticFilters(select, conditions)) {
                    return false;
                }
            } else if (type == Type.NUMERIC && select.function == 75) { // Function_Local
                if (!conditions.actorHasScript()) {
                    return false;
                }
                if (conditions.actorLocalType(getName(select)) == ' ') {
                    return false;
                }
            }
        }
        return true;
    }

    // SelectWrapper::Type (selectwrapper.hpp) via selectwrapper.cpp:152-248 @ f4bec41.
    private enum Type {
        NONE, INTEGER, NUMERIC, BOOLEAN, INVERTED
    }

    // OpenMW selectwrapper.cpp:152-248 @ f4bec41.
    private static Type getType(EsmDialCondition select) {
        switch (select.function) {
            case 76: case 77: case 78: case 50: case 67: case 68: case 69: case 70:
            case 10: case 51: case 52: case 53: case 54: case 55: case 56: case 57:
            case 11: case 12: case 13: case 14: case 15: case 16: case 17: case 18:
            case 19: case 20: case 21: case 22: case 23: case 24: case 25: case 26:
            case 27: case 28: case 29: case 30: case 31: case 32: case 33: case 34:
            case 35: case 36: case 37: case 66: case 6: case 38: case 42: case 43:
            case 2: case 61: case 5: case 59: case 3: case 47: case 73:
            case 0: case 1: case 65:
                return Type.INTEGER;
            case 74: case 75: case 84: case 64: case 8: case 9: case 7: case 4:
                return Type.NUMERIC;
            case 44: case 45: case 46: case 40: case 41: case 58: case 39: case 60:
            case 63: case 49: case 48: case 62: case 71: case 72:
                return Type.BOOLEAN;
            case 79: case 80: case 81: case 82: case 83:
                return Type.INVERTED;
            default:
                return Type.NONE;
        }
    }

    // OpenMW selectwrapper.cpp:52-150 @ f4bec41.
    private static int getArgument(EsmDialCondition select) {
        switch (select.function) {
            case 67: return 1; // Fight
            case 68: return 0; // Hello
            case 69: return 3; // Alarm
            case 70: return 2; // Flee
            case 10: return 0; // PcStrength
            case 51: return 1; // PcIntelligence
            case 52: return 2; // PcWillpower
            case 53: return 3; // PcAgility
            case 54: return 4; // PcSpeed
            case 55: return 5; // PcEndurance
            case 56: return 6; // PcPersonality
            case 57: return 7; // PcLuck
            case 11: return 0; // PcBlock
            case 12: return 1; // PcArmorer
            case 13: return 2; // PcMediumArmor
            case 14: return 3; // PcHeavyArmor
            case 15: return 4; // PcBluntWeapon
            case 16: return 5; // PcLongBlade
            case 17: return 6; // PcAxe
            case 18: return 7; // PcSpear
            case 19: return 8; // PcAthletics
            case 20: return 9; // PcEnchant
            case 21: return 10; // PcDestruction
            case 22: return 11; // PcAlteration
            case 23: return 12; // PcIllusion
            case 24: return 13; // PcConjuration
            case 25: return 14; // PcMysticism
            case 26: return 15; // PcRestoration
            case 27: return 16; // PcAlchemy
            case 28: return 17; // PcUnarmored
            case 29: return 18; // PcSecurity
            case 30: return 19; // PcSneak
            case 31: return 20; // PcAcrobatics
            case 32: return 21; // PcLightArmor
            case 33: return 22; // PcShortBlade
            case 34: return 23; // PcMarksman
            case 35: return 24; // PcMercantile
            case 36: return 25; // PcSpeechcraft
            case 37: return 26; // PcHandToHand
            case 8: return 1; // PcMagicka
            case 9: return 2; // PcFatigue
            case 64: return 0; // PcHealth
            default: return 0;
        }
    }

    // OpenMW selectwrapper.cpp:265-268 @ f4bec41 (lowercased name).
    private static String getName(EsmDialCondition select) {
        return lower(select.variable);
    }

    // OpenMW selectwrapper.cpp:270-273 @ f4bec41 (raw variable).
    private static String getCellName(EsmDialCondition select) {
        return select.variable == null ? "" : select.variable;
    }

    // OpenMW selectwrapper.cpp:275-278 @ f4bec41.
    private static String getId(EsmDialCondition select) {
        return select.variable == null ? "" : select.variable;
    }

    // OpenMW selectwrapper.cpp:250-263 + :13-39 @ f4bec41. The stored
    // variant decides int vs float comparison; EsmDialCondition
    // carries that as floatValue ('0'..'5' digits, dialoguecondition.hpp:110-120).
    private static boolean selectCompareInt(EsmDialCondition select, int value) {
        if (select.floatValue) {
            return selectCompareFloat(select, value);
        }
        int expected = (int) select.value;
        switch (select.comparison) {
            case '0': return value == expected;
            case '1': return value != expected;
            case '2': return value > expected;
            case '3': return value >= expected;
            case '4': return value < expected;
            case '5': return value <= expected;
            default: throw new IllegalStateException("unknown compare type in dialogue info select");
        }
    }

    private static boolean selectCompareLong(EsmDialCondition select, long value) {
        if (select.floatValue) {
            return selectCompareFloat(select, value);
        }
        long expected = (long) select.value;
        switch (select.comparison) {
            case '0': return value == expected;
            case '1': return value != expected;
            case '2': return value > expected;
            case '3': return value >= expected;
            case '4': return value < expected;
            case '5': return value <= expected;
            default: throw new IllegalStateException("unknown compare type in dialogue info select");
        }
    }

    private static boolean selectCompareFloat(EsmDialCondition select, float value) {
        float expected = select.value;
        switch (select.comparison) {
            case '0': return value == expected;
            case '1': return value != expected;
            case '2': return value > expected;
            case '3': return value >= expected;
            case '4': return value < expected;
            case '5': return value <= expected;
            default: throw new IllegalStateException("unknown compare type in dialogue info select");
        }
    }

    // OpenMW selectwrapper.cpp:260-263 @ f4bec41.
    private static boolean selectCompareBool(EsmDialCondition select, boolean value) {
        return selectCompareInt(select, value ? 1 : 0);
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    private static boolean ciEqual(String left, String right) {
        String a = left == null ? "" : left;
        String b = right == null ? "" : right;
        return a.equalsIgnoreCase(b);
    }

    // Misc::StringUtils::ciStartsWith (ASCII lowering, as in DialogueKeywords).
    private static boolean ciStartsWith(String text, String prefix) {
        if (prefix == null || prefix.length() > text.length()) {
            return false;
        }
        for (int i = 0; i < prefix.length(); i++) {
            if (BookTextParser.lowerAscii(text.charAt(i)) != BookTextParser.lowerAscii(prefix.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
