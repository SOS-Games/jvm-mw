package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chargen vote table, question shuffle, stage flow, body parts, custom validity. */
class ChargenRulesTest {
    // charactercreation.cpp:550-561 @ f4bec41: any count over 7 wins,
    // combat checked first.
    @Test
    void overSevenBranches() {
        assertEquals("Warrior", ChargenRules.generatedClassId(8, 1, 1));
        assertEquals("Mage", ChargenRules.generatedClassId(1, 8, 1));
        assertEquals("Thief", ChargenRules.generatedClassId(1, 1, 8));
        assertEquals("Warrior", ChargenRules.generatedClassId(8, 8, 8));
        assertEquals("Warrior", ChargenRules.generatedClassId(10, 0, 0));
    }

    // charactercreation.cpp:564-585 @ f4bec41 (combat switch).
    // (4,3,3) is Rogue, not the stealth-3 Bard arm at :611: the
    // combat switch takes it first and the vote table is if/else.
    @Test
    void combatBranches() {
        assertEquals("Rogue", ChargenRules.generatedClassId(4, 3, 3));
        assertEquals("Rogue", ChargenRules.generatedClassId(4, 0, 6));
        assertEquals("Scout", ChargenRules.generatedClassId(5, 2, 3));
        assertEquals("Archer", ChargenRules.generatedClassId(5, 3, 2));
        assertEquals("Archer", ChargenRules.generatedClassId(5, 1, 4));
        assertEquals("Barbarian", ChargenRules.generatedClassId(6, 3, 1));
        assertEquals("Crusader", ChargenRules.generatedClassId(6, 1, 3));
        assertEquals("Knight", ChargenRules.generatedClassId(6, 2, 2));
        assertEquals("Knight", ChargenRules.generatedClassId(6, 0, 4));
        assertEquals("Warrior", ChargenRules.generatedClassId(7, 1, 2));
    }

    // charactercreation.cpp:587-605 @ f4bec41 (magic switch, reached
    // only when combat is outside 4..7).
    @Test
    void magicBranches() {
        assertEquals("Spellsword", ChargenRules.generatedClassId(0, 4, 6));
        assertEquals("Spellsword", ChargenRules.generatedClassId(2, 4, 4));
        assertEquals("Witchhunter", ChargenRules.generatedClassId(1, 5, 4));
        assertEquals("Sorcerer", ChargenRules.generatedClassId(2, 6, 2));
        assertEquals("Healer", ChargenRules.generatedClassId(3, 6, 1));
        assertEquals("Battlemage", ChargenRules.generatedClassId(1, 6, 3));
        assertEquals("Battlemage", ChargenRules.generatedClassId(0, 6, 4));
        assertEquals("Mage", ChargenRules.generatedClassId(1, 7, 2));
    }

    // charactercreation.cpp:607-634 @ f4bec41 (stealth switch, reached
    // when combat and magic both fall to default).
    @Test
    void stealthBranches() {
        assertEquals("Warrior", ChargenRules.generatedClassId(3, 1, 3));
        assertEquals("Warrior", ChargenRules.generatedClassId(2, 2, 3));
        assertEquals("Monk", ChargenRules.generatedClassId(2, 3, 5));
        assertEquals("Pilgrim", ChargenRules.generatedClassId(1, 2, 5));
        assertEquals("Agent", ChargenRules.generatedClassId(3, 1, 6));
        assertEquals("Assassin", ChargenRules.generatedClassId(1, 3, 6));
        assertEquals("Acrobat", ChargenRules.generatedClassId(2, 2, 6));
        assertEquals("Thief", ChargenRules.generatedClassId(1, 2, 7));
        assertEquals("Warrior", ChargenRules.generatedClassId(1, 1, 1));
    }

    // charactercreation.cpp:60-77 @ f4bec41: rollDice(6) shuffle order.
    @Test
    void questionShuffle() {
        int[][] expected = {
            {0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}
        };
        for (int roll = 0; roll < 6; roll++) {
            ChargenRules.QuestionStep step = ChargenRules.generateClassStep(0, "Q?", "One", "Two", "Three", roll);
            assertEquals("Q?", step.text());
            assertEquals("vo\\misc\\chargen qa1.wav", step.soundPath());
            for (int i = 0; i < 3; i++) {
                assertEquals(expected[roll][i], step.responses().get(i).specialization(),
                    "roll " + roll + " slot " + i);
            }
        }
        // Step numbers increment before the sound/key lookup (:47, :54).
        assertEquals("vo\\misc\\chargen qa10.wav",
            ChargenRules.generateClassStep(9, "Q", "A", "B", "C", 0).soundPath());
    }

    // charactercreation.cpp:531-537 @ f4bec41: chosen specialization ticks.
    @Test
    void tallyAnswer() {
        ChargenRules.QuestionStep step = ChargenRules.generateClassStep(0, "Q", "One", "Two", "Three", 0);
        int[] counts = new int[3];
        ChargenRules.tallyAnswer(counts, step.responses(), 0);
        ChargenRules.tallyAnswer(counts, step.responses(), 1);
        ChargenRules.tallyAnswer(counts, step.responses(), 2);
        ChargenRules.tallyAnswer(counts, step.responses(), 2);
        assertEquals(1, counts[0]);
        assertEquals(1, counts[1]);
        assertEquals(2, counts[2]);
        ChargenRules.tallyAnswer(counts, step.responses(), 3);
        assertEquals(2, counts[2]);
    }

    // charactercreation.cpp:154-292 @ f4bec41: spawn floors by dialog.
    @Test
    void stageFloors() {
        assertEquals(ChargenRules.CreationStage.CSE_NOT_STARTED,
            ChargenRules.stageFloorFor(ChargenRules.GuiMode.GM_NAME));
        assertEquals(ChargenRules.CreationStage.CSE_NAME_CHOSEN,
            ChargenRules.stageFloorFor(ChargenRules.GuiMode.GM_RACE));
        assertEquals(ChargenRules.CreationStage.CSE_RACE_CHOSEN,
            ChargenRules.stageFloorFor(ChargenRules.GuiMode.GM_CLASS));
        assertEquals(ChargenRules.CreationStage.CSE_RACE_CHOSEN,
            ChargenRules.stageFloorFor(ChargenRules.GuiMode.GM_CLASS_GENERATE));
        assertEquals(ChargenRules.CreationStage.CSE_CLASS_CHOSEN,
            ChargenRules.stageFloorFor(ChargenRules.GuiMode.GM_BIRTH));
        assertEquals(ChargenRules.CreationStage.CSE_BIRTH_SIGN_CHOSEN,
            ChargenRules.stageFloorFor(ChargenRules.GuiMode.GM_REVIEW));
        assertEquals(ChargenRules.CreationStage.CSE_BIRTH_SIGN_CHOSEN,
            ChargenRules.stageAfterSpawn(ChargenRules.CreationStage.CSE_NAME_CHOSEN,
                ChargenRules.GuiMode.GM_REVIEW));
        assertEquals(ChargenRules.CreationStage.CSE_REVIEW_NEXT,
            ChargenRules.stageAfterSpawn(ChargenRules.CreationStage.CSE_REVIEW_NEXT,
                ChargenRules.GuiMode.GM_BIRTH));
    }

    // charactercreation.cpp:707-722 @ f4bec41 (handleDialogDone).
    @Test
    void nextAfterDone() {
        ChargenRules.NextDialog advance = ChargenRules.nextAfterDone(
            ChargenRules.CreationStage.CSE_RACE_CHOSEN, ChargenRules.CreationStage.CSE_NAME_CHOSEN,
            ChargenRules.GuiMode.GM_CLASS);
        assertEquals(ChargenRules.GuiMode.GM_CLASS, advance.mode());
        ChargenRules.NextDialog banked = ChargenRules.nextAfterDone(
            ChargenRules.CreationStage.CSE_NOT_STARTED, ChargenRules.CreationStage.CSE_NAME_CHOSEN,
            ChargenRules.GuiMode.GM_RACE);
        assertNull(banked.mode());
        assertEquals(ChargenRules.CreationStage.CSE_NAME_CHOSEN, banked.stage());
        ChargenRules.NextDialog review = ChargenRules.nextAfterDone(
            ChargenRules.CreationStage.CSE_REVIEW_NEXT, ChargenRules.CreationStage.CSE_NAME_CHOSEN,
            ChargenRules.GuiMode.GM_RACE);
        assertEquals(ChargenRules.GuiMode.GM_REVIEW, review.mode());
        assertTrue(ChargenRules.showNextButton(
            ChargenRules.CreationStage.CSE_RACE_CHOSEN, ChargenRules.CreationStage.CSE_NAME_CHOSEN));
        assertFalse(ChargenRules.showNextButton(
            ChargenRules.CreationStage.CSE_NAME_CHOSEN, ChargenRules.CreationStage.CSE_RACE_CHOSEN));
    }

    private static EsmBodyPart part(String id, String race, int flags, int type, int part) {
        EsmBodyPart body = new EsmBodyPart();
        body.id = id;
        body.race = race;
        body.flags = flags;
        body.type = type;
        body.part = part;
        return body;
    }

    // race.cpp:324-344 @ f4bec41 (getBodyParts): playable skin only,
    // matching part and gender, not first-person, matching race.
    @Test
    void bodyPartFilter() {
        int female = EsmBodyPart.BPF_FEMALE;
        List<EsmBodyPart> bodies = List.of(
            part("b_head_f", "Nord", female, EsmBodyPart.MT_SKIN, EsmBodyPart.MP_HEAD),
            part("b_head_notplay", "Nord", female | EsmBodyPart.BPF_NOT_PLAYABLE, EsmBodyPart.MT_SKIN, EsmBodyPart.MP_HEAD),
            part("b_head_cloth", "Nord", female, EsmBodyPart.MT_CLOTHING, EsmBodyPart.MP_HEAD),
            part("b_hair_f", "Nord", female, EsmBodyPart.MT_SKIN, EsmBodyPart.MP_HAIR),
            part("b_head_m", "Nord", 0, EsmBodyPart.MT_SKIN, EsmBodyPart.MP_HEAD),
            part("b_head_1st", "Nord", female, EsmBodyPart.MT_SKIN, EsmBodyPart.MP_HEAD),
            part("b_head_elf", "Altmer", female, EsmBodyPart.MT_SKIN, EsmBodyPart.MP_HEAD),
            part("b_head_f2", "nord", female, EsmBodyPart.MT_SKIN, EsmBodyPart.MP_HEAD)
        );
        assertEquals(List.of("b_head_f", "b_head_f2"),
            ChargenRules.bodyPartsFor(bodies, "Nord", true, EsmBodyPart.MP_HEAD));
        assertEquals(List.of("b_head_m"),
            ChargenRules.bodyPartsFor(bodies, "Nord", false, EsmBodyPart.MP_HEAD));
        assertEquals(List.of("b_hair_f"),
            ChargenRules.bodyPartsFor(bodies, "Nord", true, EsmBodyPart.MP_HAIR));
    }

    @Test
    void customClassValidity() {
        int[] favored = {0, 1};
        int[] majors = {1, 2, 3, 4, 5};
        int[] minors = {6, 7, 8, 9, 10};
        assertTrue(ChargenRules.isValidCustomClass(favored, majors, minors));
        assertFalse(ChargenRules.isValidCustomClass(new int[] {1, 1}, majors, minors));
        assertFalse(ChargenRules.isValidCustomClass(new int[] {0}, majors, minors));
        assertFalse(ChargenRules.isValidCustomClass(favored, new int[] {1, 1, 2, 3, 4}, minors));
        assertFalse(ChargenRules.isValidCustomClass(favored, majors, new int[] {6, 7, 8, 9}));
        assertFalse(ChargenRules.isValidCustomClass(favored, majors, new int[] {5, 7, 8, 9, 10}));
        assertFalse(ChargenRules.isValidCustomClass(null, majors, minors));
    }
}
