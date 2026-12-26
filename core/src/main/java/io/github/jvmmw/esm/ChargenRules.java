package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Character-creation pure rules: the generated-class vote table, the
 * 10-question step model, the creation-stage flow, the race body-part
 * filter, and custom-class selection validity. Question and answer
 * texts arrive as parameters because Java has no Fallback store.
 */
public final class ChargenRules {
    /** Specialization indices (loadclas.hpp:27-31 @ f4bec41). */
    public static final int SPEC_COMBAT = 0;
    public static final int SPEC_MAGIC = 1;
    public static final int SPEC_STEALTH = 2;

    /** Questions in one generation run (charactercreation.cpp:544 @ f4bec41). */
    public static final int GENERATE_CLASS_QUESTIONS = 10;

    /** Creation stages in OpenMW enum order (charactercreation.hpp:120-129 @ f4bec41). */
    public enum CreationStage {
        CSE_NOT_STARTED,
        CSE_NAME_CHOSEN,
        CSE_RACE_CHOSEN,
        CSE_CLASS_CHOSEN,
        CSE_BIRTH_SIGN_CHOSEN,
        CSE_REVIEW_BACK,
        CSE_REVIEW_NEXT
    }

    /** Chargen dialogs used by the stage flow (charactercreation.cpp:154-292 @ f4bec41). */
    public enum GuiMode {
        GM_NAME,
        GM_RACE,
        GM_CLASS,
        GM_CLASS_PICK,
        GM_CLASS_CREATE,
        GM_CLASS_GENERATE,
        GM_BIRTH,
        GM_REVIEW
    }

    /** One answer choice of a generation question (charactercreation.cpp:32-36 @ f4bec41). */
    public record Response(String text, int specialization) {
    }

    /** One generation question with its shuffled responses (charactercreation.cpp:38-43 @ f4bec41). */
    public record QuestionStep(String text, List<Response> responses, String soundPath) {
    }

    /** Outcome of handleDialogDone: the mode to push, or null to stay (charactercreation.cpp:707-722 @ f4bec41). */
    public record NextDialog(GuiMode mode, CreationStage stage) {
    }

    private ChargenRules() {
    }

    // charactercreation.cpp:45-78 @ f4bec41 (sGenerateClassSteps). The
    // step number is incremented first, so step 0 reads Question_1_*;
    // the shuffle roll runs 0..5 (rollDice(6)) and case 0 keeps the
    // Combat/Magic/Stealth order. Texts are injected by the caller.
    public static QuestionStep generateClassStep(int number, String question,
                                                 String answerOne, String answerTwo, String answerThree,
                                                 int roll) {
        int stepNumber = number + 1;
        Response r0 = new Response(answerOne, SPEC_COMBAT);
        Response r1 = new Response(answerTwo, SPEC_MAGIC);
        Response r2 = new Response(answerThree, SPEC_STEALTH);
        List<Response> responses;
        switch (roll) {
            case 0:
                responses = List.of(r0, r1, r2);
                break;
            case 1:
                responses = List.of(r0, r2, r1);
                break;
            case 2:
                responses = List.of(r1, r0, r2);
                break;
            case 3:
                responses = List.of(r1, r2, r0);
                break;
            case 4:
                responses = List.of(r2, r0, r1);
                break;
            default:
                responses = List.of(r2, r1, r0);
                break;
        }
        return new QuestionStep(question, responses, soundPathFor(stepNumber));
    }

    // charactercreation.cpp:660, 61 @ f4bec41 (showClassQuestionDialog
    // calls sGenerateClassSteps(mGenerateClassStep) only when a
    // question is shown; the shuffle roll runs inside that call):
    // roll exactly one question from the shared source, when
    // reached. Steps at or past GENERATE_CLASS_QUESTIONS (:544,
    // :649) and negative steps return null and consume no roll.
    // A null Random rolls 0, as in ChargenQuestionTexts.buildSteps.
    public static QuestionStep nextQuestion(int step, String question,
                                            String answerOne, String answerTwo, String answerThree,
                                            Random random) {
        if (step < 0 || step >= GENERATE_CLASS_QUESTIONS) {
            return null;
        }
        int roll = random == null ? 0 : random.nextInt(6);
        return generateClassStep(step, question, answerOne, answerTwo, answerThree, roll);
    }

    /** True while {@code step} still names a question to roll (charactercreation.cpp:544 @ f4bec41). */
    public static boolean hasNextQuestion(int step) {
        return step >= 0 && step < GENERATE_CLASS_QUESTIONS;
    }

    // charactercreation.cpp:54 @ f4bec41: the voice line for a 1-based
    // question number.
    public static String soundPathFor(int stepNumber) {
        return "vo\\misc\\chargen qa" + stepNumber + ".wav";
    }

    // charactercreation.cpp:518-540 @ f4bec41 (onClassQuestionChosen
    // counting half): the chosen response's specialization increments
    // its counter. An out-of-range response index changes nothing.
    public static void tallyAnswer(int[] specializations, List<Response> responses, int index) {
        if (specializations == null || specializations.length < 3 || responses == null
            || index < 0 || index >= 3 || index >= responses.size()) {
            return;
        }
        int specialization = responses.get(index).specialization();
        if (specialization == SPEC_COMBAT) {
            specializations[0]++;
        } else if (specialization == SPEC_MAGIC) {
            specializations[1]++;
        } else if (specialization == SPEC_STEALTH) {
            specializations[2]++;
        }
    }

    // charactercreation.cpp:544-637 @ f4bec41 (showClassQuestionDialog
    // vote table). Branch order is literal, including the unreachable
    // Bard arm at :611 (combat 4 takes the Rogue arm first).
    public static String generatedClassId(int combat, int magic, int stealth) {
        String className;
        if (combat > 7) {
            className = "Warrior";
        } else if (magic > 7) {
            className = "Mage";
        } else if (stealth > 7) {
            className = "Thief";
        } else {
            switch (combat) {
                case 4:
                    className = "Rogue";
                    break;
                case 5:
                    if (stealth == 3) {
                        className = "Scout";
                    } else {
                        className = "Archer";
                    }
                    break;
                case 6:
                    if (stealth == 1) {
                        className = "Barbarian";
                    } else if (stealth == 3) {
                        className = "Crusader";
                    } else {
                        className = "Knight";
                    }
                    break;
                case 7:
                    className = "Warrior";
                    break;
                default:
                    switch (magic) {
                        case 4:
                            className = "Spellsword";
                            break;
                        case 5:
                            className = "Witchhunter";
                            break;
                        case 6:
                            if (combat == 2) {
                                className = "Sorcerer";
                            } else if (combat == 3) {
                                className = "Healer";
                            } else {
                                className = "Battlemage";
                            }
                            break;
                        case 7:
                            className = "Mage";
                            break;
                        default:
                            switch (stealth) {
                                case 3:
                                    if (magic == 3) {
                                        className = "Bard"; // unreachable
                                    } else {
                                        className = "Warrior";
                                    }
                                    break;
                                case 5:
                                    if (magic == 3) {
                                        className = "Monk";
                                    } else {
                                        className = "Pilgrim";
                                    }
                                    break;
                                case 6:
                                    if (magic == 1) {
                                        className = "Agent";
                                    } else if (magic == 3) {
                                        className = "Assassin";
                                    } else {
                                        className = "Acrobat";
                                    }
                                    break;
                                case 7:
                                    className = "Thief";
                                    break;
                                default:
                                    className = "Warrior";
                            }
                    }
            }
        }
        return className;
    }

    // charactercreation.cpp:167, 176, 192-193, 200, 205-206, 213,
    // 218-219, 232, 234-235, 246-247, 289-290 @ f4bec41 (spawnDialog):
    // entering a dialog floors the creation stage. GM_Name sets no
    // floor; GM_Class and the class sub-dialogs floor at CSE_RaceChosen.
    public static CreationStage stageFloorFor(GuiMode mode) {
        if (mode == null) {
            return CreationStage.CSE_NOT_STARTED;
        }
        switch (mode) {
            case GM_RACE:
                return CreationStage.CSE_NAME_CHOSEN;
            case GM_CLASS:
            case GM_CLASS_PICK:
            case GM_CLASS_CREATE:
            case GM_CLASS_GENERATE:
                return CreationStage.CSE_RACE_CHOSEN;
            case GM_BIRTH:
                return CreationStage.CSE_CLASS_CHOSEN;
            case GM_REVIEW:
                return CreationStage.CSE_BIRTH_SIGN_CHOSEN;
            default:
                return CreationStage.CSE_NOT_STARTED;
        }
    }

    /** The stage after entering {@code mode}: max(current, floor). */
    public static CreationStage stageAfterSpawn(CreationStage current, GuiMode mode) {
        CreationStage floor = stageFloorFor(mode);
        if (current == null || current.ordinal() < floor.ordinal()) {
            return floor;
        }
        return current;
    }

    // charactercreation.cpp:707-722 @ f4bec41 (handleDialogDone): a
    // review-jump (CSE_ReviewNext) returns to the review; a stage at
    // or past the completed stage advances to the next mode; otherwise
    // the completed stage is banked and no dialog is pushed.
    public static NextDialog nextAfterDone(CreationStage current, CreationStage completed, GuiMode nextMode) {
        if (current == CreationStage.CSE_REVIEW_NEXT) {
            return new NextDialog(GuiMode.GM_REVIEW, current);
        }
        if (current != null && completed != null && current.ordinal() >= completed.ordinal()) {
            return new NextDialog(nextMode, current);
        }
        return new NextDialog(null, completed);
    }

    // charactercreation.cpp:167, 176, 200, 213, 232 @ f4bec41
    // (setNextButtonShow): the Next button shows once the named stage
    // is reached.
    public static boolean showNextButton(CreationStage current, CreationStage chosen) {
        return current != null && chosen != null && current.ordinal() >= chosen.ordinal();
    }

    // apps/openmw/mwscript/guiextensions.cpp:215-220 @ f4bec41
    // (OpShowDialogue installs): EnableNameMenu -> GM_Name,
    // EnableRaceMenu -> GM_Race, EnableClassMenu -> GM_Class,
    // EnableBirthMenu -> GM_Birth, EnableStatsReviewMenu ->
    // GM_Review. The GM_* spellings are the mode names the Java
    // GuiExtensions opcodes carry to pushGuiMode; the class
    // sub-dialogs ride the class-choice dialog and have no
    // Enable* opcode upstream. Unknown input (null, empty,
    // EnableLevelupMenu) is null: no chargen dialog.
    public static GuiMode modeForEnableMenu(String menu) {
        if (menu == null) {
            return null;
        }
        switch (menu.trim().toLowerCase(Locale.ROOT)) {
            case "enablenamemenu":
            case "gm_name":
                return GuiMode.GM_NAME;
            case "enableracemenu":
            case "gm_race":
                return GuiMode.GM_RACE;
            case "enableclassmenu":
            case "gm_class":
                return GuiMode.GM_CLASS;
            case "gm_classpick":
                return GuiMode.GM_CLASS_PICK;
            case "gm_classcreate":
                return GuiMode.GM_CLASS_CREATE;
            case "gm_classgenerate":
                return GuiMode.GM_CLASS_GENERATE;
            case "enablebirthmenu":
            case "gm_birth":
                return GuiMode.GM_BIRTH;
            case "enablestatreviewmenu":
            case "gm_review":
                return GuiMode.GM_REVIEW;
            default:
                return null;
        }
    }

    // race.cpp:324-344 @ f4bec41 (RaceDialog::getBodyParts): playable
    // skin parts of one mesh part, gender, and race, excluding
    // first-person parts. Race ids compare case-insensitively, as
    // OpenMW RefIds do. Returns body-part ids in store order.
    public static List<String> bodyPartsFor(List<EsmBodyPart> bodies, String raceId, boolean female, int part) {
        List<String> out = new ArrayList<>();
        if (bodies == null) {
            return out;
        }
        for (EsmBodyPart bodyPart : bodies) {
            if (bodyPart == null || bodyPart.notPlayable()) {
                continue;
            }
            if (bodyPart.type != EsmBodyPart.MT_SKIN) {
                continue;
            }
            if (bodyPart.part != part) {
                continue;
            }
            if (female != bodyPart.female()) {
                continue;
            }
            if (bodyPart.firstPerson()) {
                continue;
            }
            if (bodyPart.race != null && raceId != null && bodyPart.race.equalsIgnoreCase(raceId)) {
                out.add(bodyPart.id);
            }
        }
        return out;
    }

    /**
     * Custom-class selection validity (class.cpp CreateClassDialog
     * selection model): exactly 2 distinct favored attributes, 5
     * distinct major skills, 5 distinct minor skills, and no skill in
     * both lists. Null lists and null entries fail.
     */
    public static boolean isValidCustomClass(int[] favoredAttributes, int[] majorSkills, int[] minorSkills) {
        if (!hasDistinctCount(favoredAttributes, 2) || !hasDistinctCount(majorSkills, 5)
            || !hasDistinctCount(minorSkills, 5)) {
            return false;
        }
        Set<Integer> majors = new HashSet<>();
        for (int skill : majorSkills) {
            majors.add(skill);
        }
        for (int skill : minorSkills) {
            if (majors.contains(skill)) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasDistinctCount(int[] values, int count) {
        if (values == null || values.length != count) {
            return false;
        }
        Set<Integer> seen = new HashSet<>();
        for (int value : values) {
            if (!seen.add(value)) {
                return false;
            }
        }
        return true;
    }
}
