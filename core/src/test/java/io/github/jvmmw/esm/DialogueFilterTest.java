package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DialogueFilter first-match selection (filter.cpp:737-780 @ f4bec41)
 * against a fake live Conditions supplier.
 */
class DialogueFilterTest {
    private static final class Fake implements DialogueFilter.Conditions {
        boolean creature;
        String actorId = "Aldred";
        String actorRace = "Nord";
        String actorClass = "Warrior";
        String actorFaction = "Fighters Guild";
        int actorRank = 3;
        int genderCode = 1;
        int derived = 50;
        String playerCell = "Balmora";
        Map<String, Integer> ranks = Map.of();
        Map<String, EsmDial> dials = Map.of();
        boolean hasScript;
        char localType = ' ';

        @Override public boolean isCreature() { return creature; }
        @Override public String actorId() { return actorId; }
        @Override public String actorRace() { return actorRace; }
        @Override public String actorClass() { return actorClass; }
        @Override public String actorFaction() { return actorFaction; }
        @Override public int actorRank() { return actorRank; }
        @Override public int actorGenderCode() { return genderCode; }
        @Override public int derivedDisposition() { return derived; }
        @Override public String playerCellName() { return playerCell; }
        @Override public Map<String, Integer> playerFactionRanks() { return ranks; }
        @Override public EsmDial findDialogue(String id) { return dials.get(id); }
        @Override public boolean actorHasScript() { return hasScript; }
        @Override public char actorLocalType(String name) { return localType; }
    }

    private static EsmDialInfo info(String id, String response) {
        EsmDialInfo info = new EsmDialInfo();
        info.id = id;
        info.response = response;
        return info;
    }

    private static EsmDial dial(String id, EsmDialInfo... infos) {
        EsmDial dial = new EsmDial();
        dial.id = id;
        dial.type = EsmDial.TYPE_TOPIC;
        for (EsmDialInfo info : infos) {
            dial.infos.add(info);
        }
        return dial;
    }

    private static EsmDialCondition condition(int function, char comparison, String variable, float value) {
        EsmDialCondition condition = new EsmDialCondition();
        condition.function = function;
        condition.comparison = comparison;
        condition.variable = variable;
        condition.value = value;
        return condition;
    }

    @Test
    void firstMatchWinsOverLaterSpecificInfo() {
        // filter.cpp:747-757: file order decides. DialogueSelect.best
        // would pick the actor-specific line; the filter must not.
        EsmDialInfo generic = info("generic", "generic answer");
        EsmDialInfo specific = info("specific", "specific answer");
        specific.actor = "aldred";
        Fake fake = new Fake();
        DialogueFilter filter = new DialogueFilter(fake, -1, false);
        EsmDial topic = dial("topic", generic, specific);
        DialogueFilter.Response result = filter.search(topic, false);
        assertEquals("generic", result.info().id);
        assertEquals(2, filter.list(topic, false, true).size());
        assertEquals("specific", filter.list(topic, false, true).get(1).info().id);
    }

    @Test
    void dispositionGateAndInfoRefusalFallback() {
        EsmDialInfo needy = info("needy", "hello");
        needy.disposition = 80;
        Fake fake = new Fake();
        fake.derived = 30;
        EsmDial refusal = dial("Info Refusal", info("refusal", "I have nothing to say"));
        fake.dials = Map.of("info refusal", refusal);
        DialogueFilter filter = new DialogueFilter(fake, -1, false);
        EsmDial topic = dial("topic", needy);
        assertNull(filter.search(topic, false));
        DialogueFilter.Response fallback = filter.search(topic, true);
        assertEquals("refusal", fallback.info().id);
        assertEquals(refusal, fallback.dialogue());
    }

    @Test
    void invertedDispositionForServiceRefusal() {
        // filter.cpp:226: invert passes when derived < required, and
        // a required 0 always passes.
        EsmDialInfo needy = info("needy", "hello");
        needy.disposition = 80;
        Fake fake = new Fake();
        DialogueFilter filter = new DialogueFilter(fake, 1, false);
        EsmDial topic = dial("Service Refusal", needy);
        fake.derived = 30;
        assertEquals(1, filter.list(topic, false, false, true).size());
        fake.derived = 90;
        assertEquals(0, filter.list(topic, false, false, true).size());
        needy.disposition = 0;
        assertEquals(1, filter.list(topic, false, false, true).size());
    }

    @Test
    void creatureGenericTopicsRejectedButRaceEarlyTrue() {
        Fake fake = new Fake();
        fake.creature = true;
        DialogueFilter filter = new DialogueFilter(fake, -1, false);
        EsmDialInfo generic = info("generic", "hello");
        assertFalse(filter.testActor(generic));
        EsmDialInfo raced = info("raced", "hello");
        raced.race = "Nord";
        // filter.cpp:92-96 rejects a creature topic with no actor id
        // before the race branch; with the matching actor id,
        // filter.cpp:101-102 (creature + race) returns true at once.
        raced.actor = "Aldred";
        assertTrue(filter.testActor(raced));
        EsmDialInfo own = info("own", "hello");
        own.actor = "Aldred";
        assertTrue(filter.testActor(own));
    }

    @Test
    void genderRuleIsLiteralFilterCpp158() {
        // Reject when DATA gender == (female ? 0 : 1).
        Fake fake = new Fake();
        DialogueFilter filter = new DialogueFilter(fake, -1, false);
        EsmDialInfo info = info("g", "hello");
        fake.genderCode = 0; // female
        info.gender = 0;
        assertFalse(filter.testActor(info));
        info.gender = 1;
        assertTrue(filter.testActor(info));
        fake.genderCode = 1; // male
        assertFalse(filter.testActor(info));
        info.gender = 0;
        assertTrue(filter.testActor(info));
    }

    @Test
    void choiceGateRejectsWhenNotInChoice() {
        // filter.cpp:268-270: any Choice condition fails outright at
        // mChoice == -1; otherwise the digit comparison decides.
        EsmDialInfo info = info("c", "picked");
        info.conditions.add(condition(50, '0', "", 2));
        Fake fake = new Fake();
        assertFalse(new DialogueFilter(fake, -1, false).testSelectStructs(info));
        assertTrue(new DialogueFilter(fake, 2, false).testSelectStructs(info));
        assertFalse(new DialogueFilter(fake, 3, false).testSelectStructs(info));
    }

    @Test
    void missingGlobalPassesExistingGlobalCompares() {
        // filter.cpp:306-307: unknown global ignores the filter.
        EsmDialInfo info = info("g", "hello");
        info.conditions.add(condition(74, '2', "NoSuchGlobal", 100));
        Fake fake = new Fake();
        assertTrue(new DialogueFilter(fake, -1, false).testSelectStructs(info));
    }

    @Test
    void cellFilterIsPrefixMatch() {
        // filter.cpp:201: ciStartsWith(playerCell, infoCell).
        Fake fake = new Fake();
        DialogueFilter filter = new DialogueFilter(fake, -1, false);
        EsmDialInfo info = info("cell", "hello");
        info.cell = "Bal";
        assertTrue(filter.testPlayer(info));
        info.cell = "mora";
        assertFalse(filter.testPlayer(info));
    }

    @Test
    void pcRankWithoutFactionUsesSpeakerFaction() {
        // filter.cpp:182-194.
        Fake fake = new Fake();
        DialogueFilter filter = new DialogueFilter(fake, -1, false);
        EsmDialInfo info = info("rank", "hello");
        info.pcRank = 2;
        fake.ranks = Map.of();
        assertFalse(filter.testPlayer(info));
        fake.ranks = Map.of("fighters guild", 1);
        assertFalse(filter.testPlayer(info));
        fake.ranks = Map.of("fighters guild", 3);
        assertTrue(filter.testPlayer(info));
    }

    @Test
    void notIdInvertedIgnoresComparisonDigit() {
        // filter.cpp:292-293: inverted types return the boolean raw.
        Fake fake = new Fake();
        DialogueFilter filter = new DialogueFilter(fake, -1, false);
        EsmDialCondition ownId = condition(79, '0', "Aldred", 1);
        assertFalse(filter.testSelectStruct(ownId));
        EsmDialCondition otherId = condition(79, '0', "Someone Else", 1);
        assertTrue(filter.testSelectStruct(otherId));
    }

    @Test
    void couldPotentiallyMatchFailsOnMissingLocalScript() {
        // filter.cpp:63-75 static Local pre-check.
        EsmDialInfo info = info("local", "hello");
        info.conditions.add(condition(75, '0', "someVar", 1));
        Fake fake = new Fake();
        fake.hasScript = false;
        assertFalse(new DialogueFilter(fake, -1, false).couldPotentiallyMatch(info));
        fake.hasScript = true;
        fake.localType = 's';
        assertTrue(new DialogueFilter(fake, -1, false).couldPotentiallyMatch(info));
    }

    @Test
    void factionRankFilterUsesPrimaryFactionRank() {
        // filter.cpp:139-152: info faction + rank, and rank-only form.
        Fake fake = new Fake();
        fake.actorRank = 3;
        DialogueFilter filter = new DialogueFilter(fake, -1, false);
        EsmDialInfo info = info("f", "hello");
        info.faction = "Fighters Guild";
        info.rank = 5;
        assertFalse(filter.testActor(info));
        info.rank = 2;
        assertTrue(filter.testActor(info));
        info.faction = "";
        assertTrue(filter.testActor(info));
    }
}
