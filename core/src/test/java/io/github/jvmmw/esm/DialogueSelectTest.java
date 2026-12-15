package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DialogueSelect eligibility, scoring, and topic selection on synthetic lines. */
class DialogueSelectTest {
    private static DialogueSelect.Snapshot snapshot() {
        return new DialogueSelect.Snapshot();
    }

    private static EsmDialInfo info(String id) {
        EsmDialInfo info = new EsmDialInfo();
        info.id = id;
        return info;
    }

    private static EsmDialCondition condition(int function, char comparison, String variable, float value) {
        EsmDialCondition condition = new EsmDialCondition();
        condition.function = function;
        condition.comparison = comparison;
        condition.variable = variable;
        condition.value = value;
        return condition;
    }

    private static EsmDial dial(String id, int type, EsmDialInfo... infos) {
        EsmDial dial = new EsmDial();
        dial.id = id;
        dial.type = type;
        for (EsmDialInfo info : infos) {
            dial.infos.add(info);
        }
        return dial;
    }

    @Test
    void actorFilterMatchesCaseInsensitive() {
        EsmDialInfo line = info("actor");
        line.actor = "Aldred";
        DialogueSelect.Snapshot s = snapshot();
        s.actorId = "ALDRED";
        assertTrue(DialogueSelect.eligible(line, s));
        s.actorId = "Someone Else";
        assertFalse(DialogueSelect.eligible(line, s));
    }

    @Test
    void raceFilterMatchesAndMismatches() {
        EsmDialInfo line = info("race");
        line.race = "Nord";
        DialogueSelect.Snapshot s = snapshot();
        s.actorRace = "nord";
        assertTrue(DialogueSelect.eligible(line, s));
        s.actorRace = "Elf";
        assertFalse(DialogueSelect.eligible(line, s));
    }

    @Test
    void factionLessBothWays() {
        EsmDialInfo line = info("factionless");
        line.factionLess = true;
        DialogueSelect.Snapshot s = snapshot();
        assertTrue(DialogueSelect.eligible(line, s));
        assertEquals(1, DialogueSelect.score(line, s));
        s.actorFaction = "Fighters Guild";
        assertFalse(DialogueSelect.eligible(line, s));
    }

    @Test
    void genderFilterMustMatch() {
        EsmDialInfo line = info("female");
        line.gender = 1;
        DialogueSelect.Snapshot s = snapshot();
        s.actorGender = 1;
        assertTrue(DialogueSelect.eligible(line, s));
        s.actorGender = 0;
        assertFalse(DialogueSelect.eligible(line, s));
        s.actorGender = -1;
        assertFalse(DialogueSelect.eligible(line, s));
    }

    @Test
    void dispositionBoundaryEqualPassesBelowFails() {
        EsmDialInfo line = info("liked");
        line.disposition = 60;
        DialogueSelect.Snapshot s = snapshot();
        s.actorDisposition = 60;
        assertTrue(DialogueSelect.eligible(line, s));
        s.actorDisposition = 59;
        assertFalse(DialogueSelect.eligible(line, s));
        assertEquals(-1, DialogueSelect.score(line, s));
    }

    @Test
    void pcFactionFilterWithEmptyPlayerFactionFails() {
        EsmDialInfo line = info("guild");
        line.pcFaction = "Fighters Guild";
        DialogueSelect.Snapshot s = snapshot();
        assertFalse(DialogueSelect.eligible(line, s));
        s.playerFaction = "fighters guild";
        assertTrue(DialogueSelect.eligible(line, s));
    }

    @Test
    void journalConditionGreaterOrEqualStage() {
        EsmDialInfo line = info("quest");
        line.conditions.add(condition(76, '3', "Quest_A", 20));
        DialogueSelect.Snapshot s = snapshot();
        s.journal.put("quest_a", 20);
        assertTrue(DialogueSelect.eligible(line, s));
        assertEquals(1, DialogueSelect.score(line, s));
        s.journal.put("quest_a", 19);
        assertFalse(DialogueSelect.eligible(line, s));
        assertEquals(-1, DialogueSelect.score(line, s));
    }

    @Test
    void globalConditionFloatCompare() {
        EsmDialInfo line = info("global");
        line.conditions.add(condition(74, '2', "GlobalVar", 1.5f));
        DialogueSelect.Snapshot s = snapshot();
        s.globals.put("globalvar", 2.5f);
        assertTrue(DialogueSelect.eligible(line, s));
        s.globals.put("globalvar", 1.5f);
        assertFalse(DialogueSelect.eligible(line, s));
    }

    @Test
    void itemConditionCount() {
        EsmDialInfo line = info("item");
        line.conditions.add(condition(77, '3', "Iron Dagger", 2));
        DialogueSelect.Snapshot s = snapshot();
        s.inventory.put("iron dagger", 2);
        assertTrue(DialogueSelect.eligible(line, s));
        s.inventory.put("iron dagger", 1);
        assertFalse(DialogueSelect.eligible(line, s));
    }

    @Test
    void talkedToPcFalseVsTrue() {
        EsmDialInfo line = info("met");
        line.conditions.add(condition(63, '0', "", 1));
        DialogueSelect.Snapshot s = snapshot();
        assertFalse(DialogueSelect.eligible(line, s));
        s.talkedToActor = true;
        assertTrue(DialogueSelect.eligible(line, s));
    }

    @Test
    void sameRaceCondition() {
        EsmDialInfo line = info("kin");
        line.conditions.add(condition(45, '0', "", 1));
        DialogueSelect.Snapshot s = snapshot();
        s.playerRace = "Nord";
        s.actorRace = "nord";
        assertTrue(DialogueSelect.eligible(line, s));
        s.actorRace = "Elf";
        assertFalse(DialogueSelect.eligible(line, s));
    }

    @Test
    void pcLevelCondition() {
        EsmDialInfo line = info("level");
        line.conditions.add(condition(6, '3', "", 5));
        DialogueSelect.Snapshot s = snapshot();
        s.playerLevel = 5;
        assertTrue(DialogueSelect.eligible(line, s));
        s.playerLevel = 4;
        assertFalse(DialogueSelect.eligible(line, s));
    }

    @Test
    void unevaluableWeatherPassesButAddsNoScore() {
        EsmDialInfo line = info("weather");
        line.conditions.add(condition(59, '0', "", 1));
        DialogueSelect.Snapshot s = snapshot();
        assertTrue(DialogueSelect.eligible(line, s));
        assertEquals(0, DialogueSelect.score(line, s));
    }

    @Test
    void specificLineBeatsGeneric() {
        EsmDialInfo generic = info("generic");
        EsmDialInfo specific = info("specific");
        specific.race = "Nord";
        specific.conditions.add(condition(76, '3', "quest_a", 10));
        EsmDial topic = dial("topic", EsmDial.TYPE_TOPIC, generic, specific);
        DialogueSelect.Snapshot s = snapshot();
        s.actorRace = "Nord";
        s.journal.put("quest_a", 10);
        assertEquals(0, DialogueSelect.score(generic, s));
        assertEquals(2, DialogueSelect.score(specific, s));
        assertSame(specific, DialogueSelect.best(topic, s));
    }

    @Test
    void tieKeepsFirst() {
        EsmDialInfo first = info("first");
        EsmDialInfo second = info("second");
        EsmDial topic = dial("topic", EsmDial.TYPE_TOPIC, first, second);
        assertSame(first, DialogueSelect.best(topic, snapshot()));
    }

    @Test
    void bestReturnsNullWhenNothingEligible() {
        EsmDialInfo line = info("nord only");
        line.race = "Nord";
        EsmDial topic = dial("topic", EsmDial.TYPE_TOPIC, line);
        DialogueSelect.Snapshot s = snapshot();
        s.actorRace = "Elf";
        assertNull(DialogueSelect.best(topic, s));
    }

    @Test
    void greetingFindsGreetingDial() {
        EsmDialInfo line = info("hello");
        Map<String, EsmDial> dials = new LinkedHashMap<>();
        dials.put("greeting", dial("Greeting", EsmDial.TYPE_GREETING, line));
        assertSame(line, DialogueSelect.greeting(dials, snapshot()));
    }

    @Test
    void greetingFallsBackToGreetingType() {
        EsmDialInfo blocked = info("blocked");
        blocked.race = "Nord";
        EsmDialInfo line = info("hello");
        Map<String, EsmDial> dials = new LinkedHashMap<>();
        dials.put("first greeting", dial("First Greeting", EsmDial.TYPE_GREETING, blocked));
        dials.put("second greeting", dial("Second Greeting", EsmDial.TYPE_GREETING, line));
        DialogueSelect.Snapshot s = snapshot();
        s.actorRace = "Elf";
        assertSame(line, DialogueSelect.greeting(dials, s));
    }

    @Test
    void offeredTopicsExcludesIneligibleAndNonTopics() {
        EsmDial topic = dial("offered", EsmDial.TYPE_TOPIC, info("yes"));
        EsmDialInfo blockedLine = info("blocked");
        blockedLine.race = "Nord";
        EsmDial blocked = dial("blocked topic", EsmDial.TYPE_TOPIC, blockedLine);
        EsmDial greetingDial = dial("Greeting", EsmDial.TYPE_GREETING, info("hi"));
        EsmDial persuasion = dial("persuasion", EsmDial.TYPE_PERSUASION, info("talk"));
        Map<String, EsmDial> dials = new LinkedHashMap<>();
        dials.put("offered", topic);
        dials.put("blocked topic", blocked);
        dials.put("greeting", greetingDial);
        dials.put("persuasion", persuasion);
        DialogueSelect.Snapshot s = snapshot();
        s.actorRace = "Elf";
        assertEquals(List.of(topic), DialogueSelect.offeredTopics(dials, s));
    }
}
