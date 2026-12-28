package io.github.jvmmw.actor;

import io.github.jvmmw.esm.ChargenQuestionTexts;
import io.github.jvmmw.esm.ChargenRules;
import io.github.jvmmw.esm.EsmBirthSign;
import io.github.jvmmw.esm.EsmBodyPart;
import io.github.jvmmw.esm.EsmClass;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmRace;
import io.github.jvmmw.esm.EsmSkill;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.PlayerBuildRules;
import io.github.jvmmw.esm.SkillRules;
import io.github.jvmmw.ui.BirthDialogScreen;
import io.github.jvmmw.ui.ChargenNameScreen;
import io.github.jvmmw.ui.ClassChoiceScreen;
import io.github.jvmmw.ui.ClassQuestionScreen;
import io.github.jvmmw.ui.CreateClassScreen;
import io.github.jvmmw.ui.MainMenuScreen;
import io.github.jvmmw.ui.PickClassScreen;
import io.github.jvmmw.ui.RaceDialogScreen;
import io.github.jvmmw.ui.ReviewScreen;
import io.github.jvmmw.ui.StatsSheetModel;
import io.github.sosgames.engine.ui.UiScreen;
import io.github.sosgames.engine.ui.UiStack;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Chargen stage machine and screen seating: the Java form of
 * {@code CharacterCreation} (charactercreation.cpp @ f4bec41)
 * driving the nine landed screens over {@link UiStack}. The
 * integrator constructs the screens and this controller, seats
 * the main menu, and implements {@link ApplyCallback} in
 * JvmMwApp (identity writes already happen here; stats, spells,
 * vitals, and avatar rebuilds happen there from the build
 * result).
 *
 * <p>Disclosed deviations from upstream: while script
 * sequencing is off (the default) the first pass pushes the
 * next dialog itself where upstream banks the stage for the
 * script's next Enable*Menu (R-1); the integrator-seated
 * script path turns banking on through
 * {@link #setScriptSequencingEnabled} and advances with
 * {@link #showScriptMode}; the quiz tallies inside
 * ClassQuestionScreen where upstream counts in
 * onClassQuestionChosen; review rows render through
 * StatsSheetModel snapshots instead of live setters. Menu
 * video, voice lines, and sounds have no surface here.
 */
public final class ChargenController {

    /** Integrator side effects for each apply; see the upstream setPlayer* calls cited per method. */
    public interface ApplyCallback {
        /** Name chosen (mechanicsmanagerimp.cpp:414-424 @ f4bec41; no rebuild upstream). */
        void onName(String name);

        /** Race/sex/head/hair chosen (:426-447 @ f4bec41; includes the avatar rebuild). */
        void onRace(String raceId, boolean female, String headId, String hairId);

        /** Stock or custom class chosen (:456-484 @ f4bec41). */
        void onClass(EsmClass clazz);

        /** Birthsign chosen (:449-454 @ f4bec41). */
        void onBirthsign(String birthsignId);

        /** Rebuilt player after a race/class/birthsign apply (buildPlayer :121-247 @ f4bec41). */
        void onBuild(PlayerIdentity identity, PlayerBuildRules.BuildResult result);

        /** Creation finished from the review; pop every chargen screen and enable play. */
        void onFinished();

        /** Race preview changed (race dialog cycling); avatar preview only, nothing applies. */
        default void onPreview(String raceId, boolean female, String headId, String hairId) {
        }

        /** Main-menu Load pressed; the integrator pushes its shell. */
        default void onLoadGame() {
        }

        /** Main-menu Save pressed (in-game only); the integrator pushes its shell. */
        default void onSaveGame() {
        }

        /** Main-menu Return pressed (in-game only); the integrator closes the menu. */
        default void onReturnGame() {
        }

        /** Main-menu Options pressed; the integrator pushes its shell. */
        default void onOptions() {
        }

        /** Main-menu Credits pressed. */
        default void onCredits() {
        }

        /** Main-menu Exit pressed. */
        default void onExit() {
        }
    }

    private final UiStack uiStack;
    private final PlayerIdentity identity;
    private final ChargenNameScreen nameScreen;
    private final RaceDialogScreen raceScreen;
    private final ClassChoiceScreen classChoiceScreen;
    private final PickClassScreen pickClassScreen;
    private final CreateClassScreen createClassScreen;
    private final ClassQuestionScreen questionScreen;
    private final BirthDialogScreen birthScreen;
    private final ReviewScreen reviewScreen;
    private final MainMenuScreen mainMenuScreen;
    private List<EsmRace> races;
    private List<EsmClass> classes;
    private List<EsmBodyPart> bodies;
    private List<EsmBirthSign> birthSigns;
    private Map<String, EsmSpell> spellsById;
    private List<EsmSpell> spells;
    private EsmSkill[] skillsByIndex;
    private List<ChargenRules.QuestionStep> questionSteps;
    private Random quizRandom;
    private final ApplyCallback callback;
    private final Map<String, EsmRace> racesById = new LinkedHashMap<>();
    private final Map<String, EsmClass> classesById = new LinkedHashMap<>();
    private final Map<String, EsmBirthSign> birthSignsById = new LinkedHashMap<>();

    private ChargenRules.CreationStage stage = ChargenRules.CreationStage.CSE_NOT_STARTED;
    private EsmNpc playerRecord;
    private PlayerBuildRules.BuildResult lastBuild;
    private String previewRaceId = "";
    private boolean previewFemale;
    private String previewHeadId = "";
    private String previewHairId = "";
    private boolean hasPreview;
    private String generatedClassId;
    private boolean quizResultShown;
    private boolean scriptSequencingEnabled;
    private EsmMagicEffect[] effectsByIndex;

    /**
     * Seat every screen listener and snapshot the stores. Null
     * screens are tolerated (a missing dialog simply never
     * shows); null store lists read as empty. Stores that load
     * later are reseated through {@link #setStores}. The Player NPC
     * record for the NPDT seed arrives through
     * {@link #setPlayerRecord(EsmNpc)} once the integrator has
     * loaded it; until then the seed reads as zeros at level 1.
     */
    public ChargenController(UiStack uiStack, PlayerIdentity identity,
                             ChargenNameScreen nameScreen, RaceDialogScreen raceScreen,
                             ClassChoiceScreen classChoiceScreen, PickClassScreen pickClassScreen,
                             CreateClassScreen createClassScreen, ClassQuestionScreen questionScreen,
                             BirthDialogScreen birthScreen, ReviewScreen reviewScreen,
                             MainMenuScreen mainMenuScreen,
                             List<EsmRace> races, List<EsmClass> classes, List<EsmBodyPart> bodies,
                             List<EsmBirthSign> birthSigns, Map<String, EsmSpell> spellsById,
                             List<EsmSpell> spells, EsmSkill[] skillsByIndex,
                             List<ChargenRules.QuestionStep> questionSteps, ApplyCallback callback) {
        this.uiStack = uiStack;
        this.identity = identity == null ? new PlayerIdentity() : identity;
        this.nameScreen = nameScreen;
        this.raceScreen = raceScreen;
        this.classChoiceScreen = classChoiceScreen;
        this.pickClassScreen = pickClassScreen;
        this.createClassScreen = createClassScreen;
        this.questionScreen = questionScreen;
        this.birthScreen = birthScreen;
        this.reviewScreen = reviewScreen;
        this.mainMenuScreen = mainMenuScreen;
        this.callback = callback;
        setStores(races, classes, bodies, birthSigns, spellsById, spells, skillsByIndex, questionSteps);
        // One small adapter per screen: several Listener
        // interfaces share the onDone(String) / onBack()
        // signatures, so this class cannot implement them all
        // with distinct bodies. Each adapter delegates to the
        // handle* methods below.
        if (nameScreen != null) {
            nameScreen.setListener(nameListener);
        }
        if (raceScreen != null) {
            raceScreen.setListener(raceListener);
            raceScreen.setPreviewCallback(raceListener);
        }
        if (classChoiceScreen != null) {
            classChoiceScreen.setListener(classChoiceListener);
        }
        if (pickClassScreen != null) {
            pickClassScreen.setListener(pickClassListener);
        }
        if (createClassScreen != null) {
            createClassScreen.setListener(createClassListener);
        }
        if (questionScreen != null) {
            questionScreen.setListener(questionListener);
        }
        if (birthScreen != null) {
            birthScreen.setListener(birthListener);
        }
        if (reviewScreen != null) {
            reviewScreen.setListener(reviewListener);
        }
        if (mainMenuScreen != null) {
            mainMenuScreen.setListener(mainMenuListener);
        }
    }

    /**
     * Seat the store snapshots and rebuild the id maps. The
     * integrator calls this after the first load pump (J-5)
     * when the stores were not ready at construction; dialog
     * {@code show*} calls happen only afterwards. Null lists
     * read as empty, as in the constructor.
     */
    public void setStores(List<EsmRace> races, List<EsmClass> classes, List<EsmBodyPart> bodies,
                          List<EsmBirthSign> birthSigns, Map<String, EsmSpell> spellsById,
                          List<EsmSpell> spells, EsmSkill[] skillsByIndex,
                          List<ChargenRules.QuestionStep> questionSteps) {
        this.races = races == null ? List.of() : races;
        this.classes = classes == null ? List.of() : classes;
        this.bodies = bodies == null ? List.of() : bodies;
        this.birthSigns = birthSigns == null ? List.of() : birthSigns;
        this.spellsById = spellsById == null ? Map.of() : spellsById;
        this.spells = spells == null ? List.of() : spells;
        this.skillsByIndex = skillsByIndex;
        this.questionSteps = questionSteps;
        racesById.clear();
        for (EsmRace race : this.races) {
            if (race != null) {
                racesById.put(lower(race.id), race);
            }
        }
        classesById.clear();
        for (EsmClass clazz : this.classes) {
            if (clazz != null) {
                classesById.put(lower(clazz.id), clazz);
            }
        }
        birthSignsById.clear();
        for (EsmBirthSign sign : this.birthSigns) {
            if (sign != null) {
                birthSignsById.put(lower(sign.id), sign);
            }
        }
    }

    /** The Player NPC record seeding rebuilds (its NPDT arrays and level). */
    public void setPlayerRecord(EsmNpc playerRecord) {
        this.playerRecord = playerRecord;
    }

    public PlayerIdentity identity() {
        return identity;
    }

    public ChargenRules.CreationStage stage() {
        return stage;
    }

    public PlayerBuildRules.BuildResult lastBuild() {
        return lastBuild;
    }

    /**
     * Integrator seam for script-driven sequencing: when
     * enabled, a banked dialog completion pushes nothing
     * (upstream handleDialogDone :718-721 @ f4bec41) and the
     * chargen script's Enable*Menu advances creation through
     * {@link #showScriptMode}. Off by default: completions push
     * the next dialog directly, as before.
     */
    public void setScriptSequencingEnabled(boolean enabled) {
        scriptSequencingEnabled = enabled;
    }

    public boolean isScriptSequencingEnabled() {
        return scriptSequencingEnabled;
    }

    /**
     * Shared quiz roll source (the integrator's eRandom analogue,
     * Misc::Rng upstream): when set, each generation question
     * rolls only when reached (charactercreation.cpp:660 @
     * f4bec41), interleaving with other draws on the same
     * source. Null keeps the pre-rolled {@code questionSteps}
     * list path. Passing the source itself (seed only) replaces
     * the old buildSteps(..., rng) pre-roll at the call site.
     */
    public void setQuizRandom(Random quizRandom) {
        this.quizRandom = quizRandom;
    }

    public Random quizRandom() {
        return quizRandom;
    }

    /** Script-driven advance (pushGuiMode -> spawnDialog, windowmanagerimp.cpp:726-735 @ f4bec41): floors the stage and shows {@code mode}; null is a no-op. */
    public void showScriptMode(ChargenRules.GuiMode mode) {
        pushMode(mode);
    }

    // OpenMW mainmenu.cpp:150-154 @ f4bec41 (onNewGameConfirmed:
    // remove the menu, then StateManager::newGame) with
    // charactercreation.cpp:84-104 @ f4bec41 (fresh stage). The
    // world placement, chargenstate global, script ticks, and
    // video behind newGame have no controller surface (J-1/J-2).
    public void start() {
        if (mainMenuScreen != null && uiStack != null) {
            uiStack.removeMode(mainMenuScreen.name());
        }
        stage = ChargenRules.CreationStage.CSE_NOT_STARTED;
        generatedClassId = null;
        quizResultShown = false;
        hasPreview = false;
        previewRaceId = "";
        previewFemale = false;
        previewHeadId = "";
        previewHairId = "";
        lastBuild = null;
        // Fresh identity for the new run (the Player record
        // reset behind StateManager::newGame), on the same
        // holder the integrator reads.
        identity.name = "";
        identity.raceId = "";
        identity.female = false;
        identity.headId = "";
        identity.hairId = "";
        identity.birthsignId = "";
        identity.clazz = null;
        pushMode(ChargenRules.GuiMode.GM_NAME);
    }

    /**
     * Effect table by effect index for spell costs in rebuilds.
     * The integrator supplies it with the other store snapshots
     * (J-5); until then line costs read zero and stored SPDT
     * costs stand.
     */
    public void setEffectsByIndex(EsmMagicEffect[] effectsByIndex) {
        this.effectsByIndex = effectsByIndex;
    }

    // OpenMW charactercreation.cpp:154-303 @ f4bec41
    // (spawnDialog): show the one dialog for the mode and floor
    // the stage. Dialog construction, Next-caption text, and
    // voice lines have no Java surface; the screens' own show
    // methods carry the preselection each spawn sets upstream
    // where the screen API offers it.
    private void pushMode(ChargenRules.GuiMode mode) {
        if (uiStack == null || mode == null) {
            return;
        }
        stage = ChargenRules.stageAfterSpawn(stage, mode);
        switch (mode) {
            case GM_NAME -> {
                if (nameScreen != null) {
                    nameScreen.show(identity.name);
                    uiStack.push(nameScreen);
                }
            }
            case GM_RACE -> {
                if (raceScreen != null) {
                    raceScreen.show(races, bodies, identity.raceId, identity.female);
                    uiStack.push(raceScreen);
                }
            }
            case GM_CLASS -> {
                if (classChoiceScreen != null) {
                    classChoiceScreen.show();
                    uiStack.push(classChoiceScreen);
                }
            }
            case GM_CLASS_PICK -> {
                if (pickClassScreen != null) {
                    pickClassScreen.show(classes, attributeNames(), skillNames());
                    // charactercreation.cpp:201 @ f4bec41 (setClassId)
                    pickClassScreen.setClassId(identity.clazz != null ? identity.clazz.id : "");
                    uiStack.push(pickClassScreen);
                }
            }
            case GM_CLASS_CREATE -> {
                // Upstream keeps this dialog alive across visits
                // (:497-499); the Java show resets the editor, so
                // returning here starts a fresh custom class.
                if (createClassScreen != null) {
                    createClassScreen.show(attributeNames(), skillNames());
                    uiStack.push(createClassScreen);
                }
            }
            case GM_CLASS_GENERATE -> {
                // charactercreation.cpp:238-249 @ f4bec41: step
                // and tallies reset, first question shows. With a
                // quizRandom seated the feed is lazy: a fresh list
                // whose step rolls on first reach (:660), so
                // re-entry re-rolls per question from the source's
                // current state.
                generatedClassId = null;
                quizResultShown = false;
                if (questionScreen != null) {
                    List<ChargenRules.QuestionStep> steps;
                    if (quizRandom != null) {
                        steps = new LazyQuestionSteps(quizRandom);
                    } else if (questionSteps != null && !questionSteps.isEmpty()) {
                        steps = questionSteps;
                    } else {
                        steps = ChargenQuestionTexts.buildSteps(
                            io.github.jvmmw.fallback.FallbackMap.shared(), new Random());
                    }
                    questionScreen.showQuiz(steps);
                    uiStack.push(questionScreen);
                }
            }
            case GM_BIRTH -> {
                if (birthScreen != null) {
                    birthScreen.show(birthSigns, spellsById);
                    // charactercreation.cpp:214 @ f4bec41 (setBirthId)
                    birthScreen.setBirthId(identity.birthsignId);
                    uiStack.push(birthScreen);
                }
            }
            case GM_REVIEW -> {
                if (reviewScreen != null) {
                    reviewScreen.show(identity.name, identity.raceDisplayName(racesById),
                        identity.classDisplayName(classesById),
                        identity.birthSignDisplayName(birthSignsById),
                        StatsSheetModel.toSheetData(reviewInput()));
                    uiStack.push(reviewScreen);
                }
            }
        }
    }

    // OpenMW charactercreation.cpp:707-722 @ f4bec41
    // (handleDialogDone). Deviation (R-1) while script
    // sequencing is off: when upstream banks the stage and
    // pushes nothing for the chargen script's next
    // Enable*Menu, this controller pushes the next dialog
    // itself. With sequencing on, the banked case pops only
    // (:718-721) and the script advance shows the next dialog.
    private void handleDialogDone(ChargenRules.CreationStage completed, ChargenRules.GuiMode nextMode) {
        ChargenRules.NextDialog next = ChargenRules.nextAfterDone(stage, completed, nextMode);
        if (uiStack != null) {
            uiStack.pop();
        }
        stage = next.stage();
        if (next.mode() == null && scriptSequencingEnabled) {
            return;
        }
        pushMode(next.mode() != null ? next.mode() : nextMode);
    }

    /** Pop the top screen and push {@code mode}; the back-handler navigation shape. */
    private void backTo(ChargenRules.GuiMode mode) {
        if (uiStack != null) {
            uiStack.pop();
        }
        pushMode(mode);
    }

    private List<String> attributeNames() {
        return Arrays.asList(PlayerStats.ATTRIBUTE_NAMES);
    }

    private List<String> skillNames() {
        return Arrays.asList(PlayerStats.SKILL_NAMES);
    }

    private static String lower(String id) {
        return id == null ? "" : id.toLowerCase(Locale.ROOT);
    }

    private EsmRace findRace(String raceId) {
        return raceId == null ? null : racesById.get(lower(raceId));
    }

    private EsmClass findClass(String classId) {
        return classId == null ? null : classesById.get(lower(classId));
    }

    private EsmBirthSign findBirthSign(String signId) {
        return signId == null ? null : birthSignsById.get(lower(signId));
    }

    // Rebuild from the identity and the NPDT seed, then hand the
    // result to the integrator (buildPlayer :121-247 @ f4bec41
    // apply tail; J-3 writes stats, spells, vitals, and avatar).
    private void buildAndNotify() {
        PlayerBuildRules.BuildInputs inputs = new PlayerBuildRules.BuildInputs();
        if (playerRecord != null) {
            inputs.npdtAttributes = playerRecord.attributes;
            inputs.npdtSkills = playerRecord.skills;
            inputs.level = playerRecord.level;
        }
        inputs.race = findRace(identity.raceId);
        inputs.female = identity.female;
        inputs.clazz = identity.clazz;
        inputs.birthSign = findBirthSign(identity.birthsignId);
        inputs.spells = spells;
        inputs.effectsByIndex = effectsByIndex;
        inputs.skillsByIndex = skillsByIndex;
        lastBuild = PlayerBuildRules.buildPlayer(inputs);
        if (callback != null) {
            callback.onBuild(identity, lastBuild);
        }
    }

    // charactercreation.cpp:410-425 @ f4bec41 (selectRace): cache
    // the choice, apply only when a race id is present.
    private void selectRace(String raceId, boolean female, String headId, String hairId) {
        identity.raceId = raceId == null ? "" : raceId;
        identity.female = female;
        identity.headId = headId == null ? "" : headId;
        identity.hairId = hairId == null ? "" : hairId;
        if (!identity.raceId.isEmpty()) {
            if (callback != null) {
                callback.onRace(identity.raceId, identity.female, identity.headId, identity.hairId);
            }
            buildAndNotify();
        }
    }

    // charactercreation.cpp:343-358 @ f4bec41 (selectPickedClass).
    private void selectPickedClass(String classId) {
        EsmClass found = findClass(classId);
        if (found != null) {
            identity.clazz = found;
        }
        if (classId != null && !classId.isEmpty() && found != null) {
            if (callback != null) {
                callback.onClass(found);
            }
            buildAndNotify();
        }
    }

    // charactercreation.cpp:468-500 @ f4bec41 (selectCreatedClass
    // apply half): the built record becomes the identity class.
    private void selectCreatedClass(EsmClass built) {
        identity.clazz = built;
        if (built != null) {
            if (callback != null) {
                callback.onClass(built);
            }
            buildAndNotify();
        }
    }

    // charactercreation.cpp:678-688 @ f4bec41 (selectGeneratedClass).
    private void selectGeneratedClass() {
        EsmClass found = findClass(generatedClassId);
        if (found != null) {
            identity.clazz = found;
            if (callback != null) {
                callback.onClass(found);
            }
            buildAndNotify();
        }
    }

    // charactercreation.cpp:442-451 @ f4bec41 (selectBirthSign).
    private void selectBirthSign(String birthsignId) {
        identity.birthsignId = birthsignId == null ? "" : birthsignId;
        if (!identity.birthsignId.isEmpty()) {
            if (callback != null) {
                callback.onBirthsign(identity.birthsignId);
            }
            buildAndNotify();
        }
    }

    // charactercreation.cpp:398-408 @ f4bec41 (onNameDialogDone):
    // cache the name, apply it, advance. setPlayerName builds
    // nothing upstream, so no rebuild fires here.
    private void handleNameDone(String name) {
        identity.name = name == null ? "" : name;
        if (callback != null) {
            callback.onName(identity.name);
        }
        handleDialogDone(ChargenRules.CreationStage.CSE_NAME_CHOSEN, ChargenRules.GuiMode.GM_RACE);
    }

    // ChargenNameScreen's Back button has no upstream counterpart
    // (the name dialog is a text input with Done only). Java
    // seam: leave creation without applying, back to the menu.
    private void handleNameBack() {
        if (uiStack != null) {
            uiStack.pop();
            if (mainMenuScreen != null) {
                uiStack.push(mainMenuScreen);
            }
        }
    }

    // Race preview cycling only rebuilds the preview avatar
    // upstream; it applies nothing. The last previewed selection
    // is cached as a fallback for the back-also-selects path
    // when the race screen itself is absent.
    private void handlePreview(String raceId, boolean female, String headId, String hairId) {
        previewRaceId = raceId == null ? "" : raceId;
        previewFemale = female;
        previewHeadId = headId == null ? "" : headId;
        previewHairId = hairId == null ? "" : hairId;
        hasPreview = true;
        if (callback != null) {
            callback.onPreview(raceId, female, headId, hairId);
        }
    }

    // charactercreation.cpp:435-440 @ f4bec41 (onRaceDialogDone).
    private void handleRaceDone(String raceId, boolean female, String headId, String hairId) {
        selectRace(raceId, female, headId, hairId);
        handleDialogDone(ChargenRules.CreationStage.CSE_RACE_CHOSEN, ChargenRules.GuiMode.GM_CLASS);
    }

    // charactercreation.cpp:427-433 @ f4bec41 (onRaceDialogBack):
    // back also selects, then pops to the name dialog.
    private void handleRaceBack() {
        String raceId = raceScreen != null && raceScreen.getRaceId() != null
            ? raceScreen.getRaceId() : previewRaceId;
        boolean female = raceScreen != null ? raceScreen.isFemale() : previewFemale;
        String headId = raceScreen != null ? raceScreen.getHeadId()
            : (hasPreview ? previewHeadId : "");
        String hairId = raceScreen != null ? raceScreen.getHairId()
            : (hasPreview ? previewHairId : "");
        selectRace(raceId, female, headId, hairId);
        backTo(ChargenRules.GuiMode.GM_NAME);
    }

    // charactercreation.cpp:375-396 @ f4bec41 (onClassChoice):
    // pop the choice dialog, push the picked branch (Back goes
    // to the race dialog without applying any class).
    private void handleClassGenerateChoice() {
        backTo(ChargenRules.GuiMode.GM_CLASS_GENERATE);
    }

    private void handleClassPickChoice() {
        backTo(ChargenRules.GuiMode.GM_CLASS_PICK);
    }

    private void handleClassCreateChoice() {
        backTo(ChargenRules.GuiMode.GM_CLASS_CREATE);
    }

    private void handleClassChoiceBack() {
        backTo(ChargenRules.GuiMode.GM_RACE);
    }

    // charactercreation.cpp:360-365 @ f4bec41 (onPickClassDialogDone).
    private void handlePickDone(String classId) {
        selectPickedClass(classId);
        handleDialogDone(ChargenRules.CreationStage.CSE_CLASS_CHOSEN, ChargenRules.GuiMode.GM_BIRTH);
    }

    // charactercreation.cpp:367-373 @ f4bec41 (onPickClassDialogBack).
    private void handlePickBack() {
        selectPickedClass(pickClassScreen != null ? pickClassScreen.getClassId() : null);
        backTo(ChargenRules.GuiMode.GM_CLASS);
    }

    // CreateClassScreen picker sub-dialogs push as nested modals
    // (class.cpp:850, :930, :1019 @ f4bec41) and pop through
    // handleHidePicker when the screen hides itself on pick/cancel.
    private void handleShowPicker(UiScreen picker) {
        if (uiStack != null && picker != null) {
            uiStack.push(picker);
        }
    }

    private void handleHidePicker(UiScreen picker) {
        if (uiStack != null && picker != null && uiStack.topScreen() == picker) {
            uiStack.forcePop();
        }
    }

    // charactercreation.cpp:502-507 @ f4bec41 (onCreateClassDialogDone).
    private void handleCreateDone(String name, String description, int specialization,
                                  int[] favoredAttributes, int[] majorSkills, int[] minorSkills) {
        EsmClass built = buildCreatedClass(name, description, specialization,
            favoredAttributes, majorSkills, minorSkills);
        selectCreatedClass(built);
        handleDialogDone(ChargenRules.CreationStage.CSE_CLASS_CHOSEN, ChargenRules.GuiMode.GM_BIRTH);
    }

    // charactercreation.cpp:509-516 @ f4bec41 (onCreateClassDialogBack):
    // selects for consistency upstream, then pops to the class
    // choice. The record builds from the screen's current
    // selections (-1 while unpicked; PlayerBuildRules guards the
    // ranges), exactly as selectCreatedClass (:468-500) reads them.
    private void handleCreateBack() {
        if (createClassScreen != null) {
            EsmClass built = buildCreatedClass(createClassScreen.getName(), createClassScreen.getDescription(),
                createClassScreen.getSpecialization(), createClassScreen.getFavoredAttributes(),
                createClassScreen.getMajorSkills(), createClassScreen.getMinorSkills());
            selectCreatedClass(built);
        }
        backTo(ChargenRules.GuiMode.GM_CLASS);
    }

    // charactercreation.cpp:518-540 @ f4bec41 (onClassQuestionChosen):
    // an out-of-range answer leaves for the class choice. Valid
    // answers are tallied inside ClassQuestionScreen.choose
    // (ChargenRules.tallyAnswer) before this call, where upstream
    // counts here; the stopSay call has no Java surface.
    private void handleQuestionAnswer(int step, int responseIndex) {
        if (responseIndex < 0 || responseIndex >= 3) {
            backTo(ChargenRules.GuiMode.GM_CLASS);
        }
    }

    // charactercreation.cpp:542-676 @ f4bec41
    // (showClassQuestionDialog result split) then :698-703
    // (onGenerateClassDone). ClassQuestionScreen fires this one
    // callback twice: at the last answer (show the result,
    // :641-645 upstream) and from the result Next button (apply
    // and advance). quizResultShown tells the two apart.
    private void handleGenerated(String classId) {
        if (quizResultShown) {
            if (classId != null && !classId.isEmpty()) {
                generatedClassId = classId;
            }
            selectGeneratedClass();
            handleDialogDone(ChargenRules.CreationStage.CSE_CLASS_CHOSEN, ChargenRules.GuiMode.GM_BIRTH);
            return;
        }
        generatedClassId = classId;
        quizResultShown = true;
        if (questionScreen != null) {
            EsmClass found = findClass(classId);
            String shownName = found != null && !found.displayName.isEmpty() ? found.displayName : classId;
            questionScreen.showResult(classId, shownName, found != null ? found.description : "");
        }
    }

    // charactercreation.cpp:690-696 @ f4bec41 (onGenerateClassBack)
    // applies the generated class, then pops to the class choice.
    // Mid-quiz Back is a Java-screen button with no upstream
    // counterpart (the question InfoBox has buttons only); it
    // leaves for the class choice without applying.
    private void handleQuestionBack() {
        if (quizResultShown) {
            selectGeneratedClass();
        }
        backTo(ChargenRules.GuiMode.GM_CLASS);
    }

    // charactercreation.cpp:453-458 @ f4bec41 (onBirthSignDialogDone).
    private void handleBirthDone(String birthsignId) {
        selectBirthSign(birthsignId);
        handleDialogDone(ChargenRules.CreationStage.CSE_BIRTH_SIGN_CHOSEN, ChargenRules.GuiMode.GM_REVIEW);
    }

    // charactercreation.cpp:460-466 @ f4bec41 (onBirthSignDialogBack).
    private void handleBirthBack() {
        selectBirthSign(birthScreen != null ? birthScreen.getBirthId() : null);
        backTo(ChargenRules.GuiMode.GM_CLASS);
    }

    // charactercreation.cpp:320-341 @ f4bec41
    // (onReviewActivateDialog): mark the review return, remove
    // the review dialog (its Esc veto does not block programmatic
    // removal upstream; UiStack.removeMode likewise bypasses
    // canExit), and push the jumped-to dialog.
    private void handleReviewJump(ReviewScreen.Section section) {
        stage = ChargenRules.CreationStage.CSE_REVIEW_NEXT;
        removeReview();
        ChargenRules.GuiMode target = switch (section) {
            case NAME -> ChargenRules.GuiMode.GM_NAME;
            case RACE -> ChargenRules.GuiMode.GM_RACE;
            case CLASS -> ChargenRules.GuiMode.GM_CLASS;
            case BIRTHSIGN -> ChargenRules.GuiMode.GM_BIRTH;
        };
        pushMode(target);
    }

    // charactercreation.cpp:305-309 @ f4bec41 (onReviewDialogDone):
    // creation ends. Java pops every chargen screen, then the
    // integrator enables normal play (J-3 onFinished).
    private void handleReviewBegin() {
        removeAllChargenScreens();
        if (callback != null) {
            callback.onFinished();
        }
    }

    // charactercreation.cpp:311-318 @ f4bec41 (onReviewDialogBack).
    private void handleReviewBack() {
        stage = ChargenRules.CreationStage.CSE_REVIEW_BACK;
        removeReview();
        pushMode(ChargenRules.GuiMode.GM_BIRTH);
    }

    private void removeReview() {
        if (uiStack != null && reviewScreen != null) {
            uiStack.removeMode(reviewScreen.name());
        }
    }

    private void removeAllChargenScreens() {
        if (uiStack == null) {
            return;
        }
        List<UiScreen> screens = new ArrayList<>(Arrays.asList(reviewScreen, birthScreen, questionScreen,
            createClassScreen, pickClassScreen, classChoiceScreen, raceScreen, nameScreen));
        if (createClassScreen != null) {
            screens.add(createClassScreen.picker());
        }
        for (UiScreen screen : screens) {
            if (screen != null) {
                uiStack.removeMode(screen.name());
            }
        }
    }

    // OpenMW mainmenu.cpp:150-209 @ f4bec41 button routing. New
    // starts creation (onNewGameConfirmed :150-154); Load,
    // Options, Credits, and Exit pass to the integrator, which
    // owns their shells and quit (J-2). Sounds and in-game
    // confirmation dialogs have no surface here.
    private void handleNewGame() {
        start();
    }

    private void handleLoadGame() {
        if (callback != null) {
            callback.onLoadGame();
        }
    }

    private void handleSaveGame() {
        if (callback != null) {
            callback.onSaveGame();
        }
    }

    private void handleReturnGame() {
        if (callback != null) {
            callback.onReturnGame();
        }
    }

    private void handleOptions() {
        if (callback != null) {
            callback.onOptions();
        }
    }

    private void handleCredits() {
        if (callback != null) {
            callback.onCredits();
        }
    }

    private void handleExit() {
        if (callback != null) {
            callback.onExit();
        }
    }

    // OpenMW charactercreation.cpp:468-500 @ f4bec41
    // (selectCreatedClass record build): name, description,
    // specialization, playable 0x1, favored attributes, then per
    // slot [1]=major and [0]=minor (:490-491). Short or null
    // arrays keep the record defaults where upstream asserts.
    // Upstream sets no RefId on the value (:472); Java records
    // key by id, so the typed name rides as the id.
    public static EsmClass buildCreatedClass(String name, String description, int specialization,
                                             int[] favoredAttributes, int[] majorSkills, int[] minorSkills) {
        EsmClass created = new EsmClass();
        created.displayName = name == null ? "" : name;
        created.id = created.displayName;
        created.description = description == null ? "" : description;
        created.specialization = specialization;
        created.playable = 0x1;
        if (favoredAttributes != null) {
            for (int i = 0; i < created.favoredAttributes.length && i < favoredAttributes.length; i++) {
                created.favoredAttributes[i] = favoredAttributes[i];
            }
        }
        for (int i = 0; i < created.skillPairs.length; i++) {
            if (majorSkills != null && i < majorSkills.length) {
                created.skillPairs[i][1] = majorSkills[i];
            }
            if (minorSkills != null && i < minorSkills.length) {
                created.skillPairs[i][0] = minorSkills[i];
            }
        }
        return created;
    }

    /**
     * Safety net: pop the create-class picker when its root is
     * hidden without the onHidePicker callback (the screen now
     * reports pick/cancel hides through its listener, which the
     * controller pops immediately). The integrator may still
     * call this once per frame while creation is open; it is a
     * no-op when the picker is not the hidden top screen.
     */
    public void closeHiddenPicker() {
        if (uiStack == null || createClassScreen == null) {
            return;
        }
        UiScreen top = uiStack.topScreen();
        if (top == createClassScreen.picker() && top.root() != null && !top.root().isVisible()) {
            uiStack.forcePop();
        }
    }

    // Review snapshot (mwgui/review.cpp:134 @ f4bec41 onOpen
    // feed): identity names plus the last rebuild's bases as
    // modified values, derived pools as maxima, and skill rows
    // grouped by the identity class flags. Progress is 0 and
    // fatigue reads the Player NPDT pool when a record was
    // seated, 0 otherwise.
    private StatsSheetModel.Input reviewInput() {
        StatsSheetModel.Input input = new StatsSheetModel.Input();
        input.playerName = identity.name;
        input.raceName = identity.raceDisplayName(racesById);
        input.className = identity.classDisplayName(classesById);
        input.birthSignName = identity.birthSignDisplayName(birthSignsById);
        if (lastBuild != null) {
            input.health = lastBuild.healthBase;
            input.maxHealth = lastBuild.healthBase;
            input.magicka = lastBuild.magickaBase;
            input.maxMagicka = lastBuild.magickaBase;
            input.attributeModified = lastBuild.attributeBases.clone();
            input.attributeBases = lastBuild.attributeBases.clone();
        }
        input.fatigue = playerRecord != null ? playerRecord.fatigue : 0f;
        input.maxFatigue = input.fatigue;
        List<String> majorIds = new ArrayList<>();
        List<String> minorIds = new ArrayList<>();
        List<String> miscIds = new ArrayList<>();
        int count = skillsByIndex == null ? 0 : Math.min(skillsByIndex.length, PlayerStats.SKILL_NAMES.length);
        for (int i = 0; i < count; i++) {
            EsmSkill skill = skillsByIndex[i];
            if (skill == null) {
                continue;
            }
            int base = lastBuild != null && i < lastBuild.skillBases.length ? lastBuild.skillBases[i] : 0;
            boolean major = identity.isMajor(i);
            boolean minor = identity.isMinor(i);
            float requirement = SkillRules.progressRequirement(base, major, minor,
                identity.isSameSpecialization(skill));
            input.skillValues.put(skill.id,
                new StatsSheetModel.SkillRow(skill.id, PlayerStats.SKILL_NAMES[i], base, base, 0f, requirement, true));
            if (major) {
                majorIds.add(skill.id);
            } else if (minor) {
                minorIds.add(skill.id);
            } else {
                miscIds.add(skill.id);
            }
        }
        input.majorSkillIds = majorIds;
        input.minorSkillIds = minorIds;
        input.miscSkillIds = miscIds;
        return input;
    }

    // charactercreation.cpp:660 @ f4bec41: one sGenerateClassSteps
    // call per question shown. This list rolls step i on first
    // get(i) (the question screen reads steps in order as each is
    // reached) and caches it, so interleaved draws on the shared
    // source between questions shift only questions not yet
    // rolled. size() is the fixed question count and rolls
    // nothing; texts resolve per field exactly as
    // ChargenQuestionTexts.buildSteps does (map value, else the
    // shipped fallback text).
    private static final class LazyQuestionSteps extends AbstractList<ChargenRules.QuestionStep> {
        private final Random random;
        private final ChargenRules.QuestionStep[] cache =
            new ChargenRules.QuestionStep[ChargenRules.GENERATE_CLASS_QUESTIONS];

        LazyQuestionSteps(Random random) {
            this.random = random;
        }

        @Override
        public ChargenRules.QuestionStep get(int index) {
            if (index < 0 || index >= cache.length) {
                throw new IndexOutOfBoundsException(index);
            }
            if (cache[index] == null) {
                cache[index] = rollStep(index);
            }
            return cache[index];
        }

        @Override
        public int size() {
            return cache.length;
        }

        private ChargenRules.QuestionStep rollStep(int step) {
            ChargenQuestionTexts.QuestionText text = ChargenQuestionTexts.textForStep(step);
            String prefix = "Question_" + (step + 1) + "_";
            io.github.jvmmw.fallback.FallbackMap map =
                io.github.jvmmw.fallback.FallbackMap.shared();
            String question = map.getString(prefix + "Question");
            String answerOne = map.getString(prefix + "AnswerOne");
            String answerTwo = map.getString(prefix + "AnswerTwo");
            String answerThree = map.getString(prefix + "AnswerThree");
            return ChargenRules.nextQuestion(step,
                question.isEmpty() ? text.question() : question,
                answerOne.isEmpty() ? text.answerOne() : answerOne,
                answerTwo.isEmpty() ? text.answerTwo() : answerTwo,
                answerThree.isEmpty() ? text.answerThree() : answerThree, random);
        }
    }

    // Screen listener adapters; see the seating note in the
    // constructor for why they are separate objects.
    private final ChargenNameScreen.Listener nameListener = new ChargenNameScreen.Listener() {
        @Override
        public void onDone(String name) {
            handleNameDone(name);
        }

        @Override
        public void onBack() {
            handleNameBack();
        }
    };

    private final class RaceListener implements RaceDialogScreen.Listener, RaceDialogScreen.PreviewCallback {
        @Override
        public void onDone(String raceId, boolean female, String headId, String hairId) {
            handleRaceDone(raceId, female, headId, hairId);
        }

        @Override
        public void onBack() {
            handleRaceBack();
        }

        @Override
        public void onPreview(String raceId, boolean female, String headId, String hairId) {
            handlePreview(raceId, female, headId, hairId);
        }
    }

    private final RaceListener raceListener = new RaceListener();

    private final ClassChoiceScreen.Listener classChoiceListener = new ClassChoiceScreen.Listener() {
        @Override
        public void onGenerate() {
            handleClassGenerateChoice();
        }

        @Override
        public void onPick() {
            handleClassPickChoice();
        }

        @Override
        public void onCreate() {
            handleClassCreateChoice();
        }

        @Override
        public void onBack() {
            handleClassChoiceBack();
        }
    };

    private final PickClassScreen.Listener pickClassListener = new PickClassScreen.Listener() {
        @Override
        public void onDone(String classId) {
            handlePickDone(classId);
        }

        @Override
        public void onBack() {
            handlePickBack();
        }
    };

    private final CreateClassScreen.Listener createClassListener = new CreateClassScreen.Listener() {
        @Override
        public void onShowPicker(UiScreen picker) {
            handleShowPicker(picker);
        }

        @Override
        public void onDone(String name, String description, int specialization,
                           int[] favoredAttributes, int[] majorSkills, int[] minorSkills) {
            handleCreateDone(name, description, specialization, favoredAttributes, majorSkills, minorSkills);
        }

        @Override
        public void onBack() {
            handleCreateBack();
        }

        @Override
        public void onHidePicker(UiScreen picker) {
            handleHidePicker(picker);
        }
    };

    private final ClassQuestionScreen.Listener questionListener = new ClassQuestionScreen.Listener() {
        @Override
        public void onAnswer(int step, int responseIndex) {
            handleQuestionAnswer(step, responseIndex);
        }

        @Override
        public void onGenerated(String classId) {
            handleGenerated(classId);
        }

        @Override
        public void onBack() {
            handleQuestionBack();
        }
    };

    private final BirthDialogScreen.Listener birthListener = new BirthDialogScreen.Listener() {
        @Override
        public void onDone(String birthsignId) {
            handleBirthDone(birthsignId);
        }

        @Override
        public void onBack() {
            handleBirthBack();
        }
    };

    private final ReviewScreen.Listener reviewListener = new ReviewScreen.Listener() {
        @Override
        public void onJumpTo(ReviewScreen.Section section) {
            handleReviewJump(section);
        }

        @Override
        public void onBegin() {
            handleReviewBegin();
        }

        @Override
        public void onBack() {
            handleReviewBack();
        }
    };

    private final MainMenuScreen.Listener mainMenuListener = new MainMenuScreen.Listener() {
        @Override
        public void onNewGame() {
            handleNewGame();
        }

        @Override
        public void onLoad() {
            handleLoadGame();
        }

        @Override
        public void onSave() {
            handleSaveGame();
        }

        @Override
        public void onReturn() {
            handleReturnGame();
        }

        @Override
        public void onOptions() {
            handleOptions();
        }

        @Override
        public void onCredits() {
            handleCredits();
        }

        @Override
        public void onExit() {
            handleExit();
        }
    };
}