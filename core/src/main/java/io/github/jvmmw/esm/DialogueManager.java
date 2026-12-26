package io.github.jvmmw.esm;

import io.github.jvmmw.ui.DialogueWindowScreen;
import io.github.jvmmw.ui.PersuasionScreen;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Dialogue manager: the stateful owner of one conversation —
 * known topics, actor-known topics with Specific/Exhausted flags,
 * choice/goodbye state, the original/current/permanent disposition
 * triple, and faction-reaction overrides (delegated to
 * {@link FactionReactionStore}). Literal port of OpenMW
 * dialoguemanagerimp.cpp @ f4bec41, seating
 * {@link DialogueWindowScreen.Provider} for the landed window.
 * Selection goes through {@link DialogueFilter} (first-match);
 * frozen {@code DialogueSelect} is not used here (plan C-3).
 *
 * <p>Everything Java cannot supply yet arrives through injected
 * seams, read live on each call (no open-time snapshot): the actor
 * runtime ({@link ActorState}), result-script execution
 * ({@link ScriptRunner}, backed today by the DialogueScripts
 * subset), journal writes ({@link JournalSink}), persuasion stats
 * and gold ({@link PersuasionStats}), translation keywords
 * ({@link Translation}), GMST strings ({@link GmstStrings}), and
 * the barter-permanence setting flag. Save persistence rides the
 * integrator's save layer: {@link #knownTopics()} /
 * {@link #restoreKnownTopics} carry the DIAS topic set
 * (dialoguemanagerimp.cpp:667-698 @ f4bec41), and changed faction
 * reactions ride the same tail through {@link FactionReactionStore}.
 */
public final class DialogueManager implements DialogueWindowScreen.Provider, DialogueScripts.Sink {
    /** TopicType flags (dialoguemanager.hpp:75-79 @ f4bec41). */
    public static final int TOPIC_SPECIFIC = 1;
    public static final int TOPIC_EXHAUSTED = 2;

    /** ServiceType codes (dialoguemanager.hpp:81-91 @ f4bec41). */
    public enum ServiceType {
        ANY(-1), BARTER(1), REPAIR(2), SPELLS(3), TRAINING(4), TRAVEL(5),
        SPELLMAKING(6), ENCHANTING(7);
        public final int code;
        ServiceType(int code) { this.code = code; }
    }

    /** ResponseCallback analogue (dialogue.cpp:39-47 @ f4bec41). */
    public interface ResponseSink {
        void addResponse(String title, String text, boolean needMargin);
    }

    /** Translation::Storage stand-in (topicKeyword/topicStandardForm). */
    public interface Translation {
        default String topicKeyword(String stringId) { return stringId; }
        default Function<String, String> topicStandardForm() { return s -> s; }
    }

    /** GMST string lookup; null or empty when the GMST is absent. */
    public interface GmstStrings {
        String gmstString(String name);
    }

    /** Result-script execution backed by DialogueScripts today. */
    public interface ScriptRunner {
        DialogueScripts.Result run(String script, String speakerId, DialogueScripts.Sink sink);
    }

    /** Script side effects with no manager state of their own. */
    public interface ScriptEffects {
        void setJournalStage(String questId, int stage);
        void addItem(String itemId, int count);
        void removeItem(String itemId, int count);
        void setGlobal(String name, float value);
        boolean isGlobal(String name);
    }

    /** Journal topic-entry surface (addTopic/inJournal/clearInfoActor). */
    public interface JournalSink {
        boolean hasJournalEntry(String topicId, String infoId);
        void addTopic(String topicId, String infoId);

        /** Attribution-carrying form (journalimp.cpp:125-132 @ f4bec41). */
        default void addTopic(String topicId, String infoId, String actorName) {
            addTopic(topicId, infoId);
        }

        void removeLastAddedTopicResponse(String topicId, String actorName);
    }

    /** Persuasion inputs/outputs the manager cannot read itself. */
    public interface PersuasionStats {
        PersuasionRules.Result persuade(PersuasionRules.Type type, int roll);
        void setAiSettings(int flee, int fight);
        void skillUsageSucceeded(boolean success);
        void transferGold(int gold);
        int playerGold();
    }

    /** Per-conversation actor runtime, supplied by the integrator. */
    public interface ActorState {
        String actorId();
        default boolean isNpc() { return true; }
        default boolean isDead() { return false; }
        default boolean hasTalkedToPlayer() { return false; }
        default void markTalkedToPlayer() { }
        int getBaseDisposition();
        void setBaseDisposition(int value);
        default String actorName() { return actorId(); }
        DialogueFilter.Conditions conditions();
        default DialogueDefines.Context definesContext() { return new DialogueDefines.Context() { }; }
        /** Derived disposition (unclamped) minus charm magnitude, read live. */
        int derivedMinusCharm();
    }

    /** Say-path actor extras (dialoguemanagerimp.cpp:625-664 guards). */
    public interface SayActor extends ActorState {
        boolean sayActive();
        boolean isSwimming();
        boolean knockedDown();
    }

    /** Subtitle/sound outputs for say(). Sound path arrives raw. */
    public interface SayEffects {
        boolean subtitlesEnabled();
        void messageBox(String text);
        void saySound(String actorId, String soundPath);
    }

    private static final class KnownTopicInfo {
        int flags;
        final EsmDialInfo info;
        final EsmDial dial;
        KnownTopicInfo(int flags, EsmDialInfo info, EsmDial dial) {
            this.flags = flags;
            this.info = info;
            this.dial = dial;
        }
    }

    private static final ScriptRunner DEFAULT_SCRIPTS = new ScriptRunner() {
        @Override
        public DialogueScripts.Result run(String script, String speakerId, DialogueScripts.Sink sink) {
            return DialogueScripts.run(script, speakerId, sink);
        }
    };

    private static final ScriptEffects NOOP_EFFECTS = new ScriptEffects() {
        @Override public void setJournalStage(String questId, int stage) { }
        @Override public void addItem(String itemId, int count) { }
        @Override public void removeItem(String itemId, int count) { }
        @Override public void setGlobal(String name, float value) { }
        @Override public boolean isGlobal(String name) { return false; }
    };

    private static final JournalSink NOOP_JOURNAL = new JournalSink() {
        @Override public boolean hasJournalEntry(String topicId, String infoId) { return false; }
        @Override public void addTopic(String topicId, String infoId) { }
        @Override public void removeLastAddedTopicResponse(String topicId, String actorName) { }
    };

    private final Map<String, EsmDial> dials;
    private final FactionReactionStore factions;
    private final Translation translation;
    private final BooleanSupplier keywordSearchModFlag;
    private final Supplier<DialogueDefines.Context> definesContext;
    private final GmstStrings gmsts;
    private final ScriptRunner scripts;
    private final ScriptEffects effects;
    private final JournalSink journal;
    private final PersuasionStats persuasion;
    private final IntSupplier roll0to99;
    private final BooleanSupplier barterDispositionChangeIsPermanent;
    private final SayEffects sayEffects;

    private final Set<String> knownTopics = new LinkedHashSet<>();
    private final Map<String, KnownTopicInfo> actorKnownTopics = new LinkedHashMap<>();
    private final DialogueKeywords keywordSearch = new DialogueKeywords();
    private boolean keywordSearchInitialized;

    private ActorState actorState;
    private boolean talkedTo;
    private int choice = -1;
    private String lastTopic = "";
    private boolean inChoice;
    private boolean goodbye;
    private final List<DialogueWindowScreen.Choice> choices = new ArrayList<>();
    private int originalDisposition;
    private int currentDisposition;
    private int permanentDispositionChange;

    // OpenMW dialoguemanagerimp.cpp:57-71 @ f4bec41 (ctor state).
    // dials keys are lowercase ids in file order (EsmFile.dials).
    public DialogueManager(Map<String, EsmDial> dials, FactionReactionStore factions,
                           Translation translation, BooleanSupplier keywordSearchModFlag,
                           Supplier<DialogueDefines.Context> definesContext, GmstStrings gmsts,
                           ScriptRunner scripts, ScriptEffects effects, JournalSink journal,
                           PersuasionStats persuasion, IntSupplier roll0to99,
                           BooleanSupplier barterDispositionChangeIsPermanent, SayEffects sayEffects) {
        this.dials = Objects.requireNonNull(dials, "dials");
        this.factions = Objects.requireNonNull(factions, "factions");
        this.translation = translation != null ? translation : new Translation() { };
        this.keywordSearchModFlag = keywordSearchModFlag != null ? keywordSearchModFlag : () -> false;
        this.definesContext = definesContext != null ? definesContext
            : () -> new DialogueDefines.Context() { };
        this.gmsts = gmsts;
        this.scripts = scripts != null ? scripts : DEFAULT_SCRIPTS;
        this.effects = effects != null ? effects : NOOP_EFFECTS;
        this.journal = journal != null ? journal : NOOP_JOURNAL;
        this.persuasion = persuasion;
        this.roll0to99 = roll0to99 != null ? roll0to99 : () -> 0;
        this.barterDispositionChangeIsPermanent = barterDispositionChangeIsPermanent != null
            ? barterDispositionChangeIsPermanent : () -> false;
        this.sayEffects = sayEffects;
    }

    public DialogueManager(Map<String, EsmDial> dials, FactionReactionStore factions,
                           PersuasionStats persuasion) {
        this(dials, factions, null, null, null, null, null, null, null, persuasion, null, null, null);
    }

    // OpenMW dialoguemanagerimp.cpp:73-82 @ f4bec41. Literal: choice,
    // goodbye, lastTopic and actorKnownTopics are NOT reset here.
    public void clear() {
        knownTopics.clear();
        talkedTo = false;
        originalDisposition = 0;
        currentDisposition = 0;
        permanentDispositionChange = 0;
        keywordSearch.clear();
        keywordSearchInitialized = false;
    }

    // OpenMW dialoguemanagerimp.cpp:84-87 @ f4bec41.
    public void addTopic(String topic) {
        knownTopics.add(lower(topic));
    }

    public boolean knowsTopic(String topic) {
        return knownTopics.contains(lower(topic));
    }

    /** Saved-game copy of the known-topic set (dialoguemanagerimp.cpp:675-676 @ f4bec41). */
    public java.util.Set<String> knownTopics() {
        return java.util.Set.copyOf(knownTopics);
    }

    /**
     * Save-load restore (dialoguemanagerimp.cpp:689-697 @ f4bec41):
     * only topics still present in the dialogue store come back.
     */
    public void restoreKnownTopics(java.util.Collection<String> saved) {
        if (saved == null) {
            return;
        }
        for (String topic : saved) {
            if (topic != null && dials.containsKey(lower(topic))) {
                knownTopics.add(lower(topic));
            }
        }
    }

    // OpenMW dialoguemanagerimp.cpp:89-103 @ f4bec41 (lazy seed).
    private DialogueKeywords getKeywordSearch() {
        if (keywordSearchModFlag.getAsBoolean() || !keywordSearchInitialized) {
            keywordSearch.clear();
            for (EsmDial topic : dials.values()) {
                keywordSearch.seed(translation.topicKeyword(topic.id), topic.id);
            }
            keywordSearchInitialized = true;
        }
        return keywordSearch;
    }

    // OpenMW dialoguemanagerimp.cpp:105-115 @ f4bec41.
    public List<String> parseTopicIdsFromText(String text) {
        List<String> topicIdList = new ArrayList<>();
        List<DialogueKeywords.Match> matches =
            getKeywordSearch().parseHyperText(text == null ? "" : text, translation.topicStandardForm());
        for (DialogueKeywords.Match match : matches) {
            topicIdList.add(match.topicId);
        }
        return topicIdList;
    }

    // OpenMW dialoguemanagerimp.cpp:117-126 @ f4bec41.
    public void addTopicsFromText(String text) {
        updateActorKnownTopics();
        for (String topicId : parseTopicIdsFromText(text)) {
            if (actorKnownTopics.containsKey(lower(topicId))) {
                knownTopics.add(lower(topicId));
            }
        }
    }

    // OpenMW dialoguemanagerimp.cpp:128-140 @ f4bec41. Script writes
    // to base disposition are picked up by comparing against the
    // tracked current value.
    public void updateOriginalDisposition() {
        if (actorState != null && actorState.isNpc()) {
            int base = actorState.getBaseDisposition();
            if (base != currentDisposition) {
                currentDisposition = base;
                originalDisposition = currentDisposition;
            }
        }
    }

    // Crime dialogue globals (mwworld/worldimp.cpp:3445-3472 @
    // f4bec41), fed by injected suppliers: bounty and player gold in,
    // the five globals written through the sink. Unwired (tests
    // without suppliers) updateGlobals stays a no-op.
    private IntSupplier crimeBountySupplier;
    private IntSupplier crimeGoldSupplier;
    private java.util.function.BiConsumer<String, Float> crimeGlobalsSink;

    public void setCrimeGlobals(IntSupplier bounty, IntSupplier gold,
                                java.util.function.BiConsumer<String, Float> sink) {
        crimeBountySupplier = bounty;
        crimeGoldSupplier = gold;
        crimeGlobalsSink = sink;
    }

    /** Live crime GMSTs for the dialogue globals (worldimp.cpp:3456-3471 @ f4bec41). */
    private java.util.function.Supplier<io.github.jvmmw.actor.CrimeRules.Gmsts> crimeGmstsSupplier;

    public void setCrimeGmsts(java.util.function.Supplier<io.github.jvmmw.actor.CrimeRules.Gmsts> supplier) {
        crimeGmstsSupplier = supplier;
    }

    // OpenMW dialoguemanagerimp.cpp:339-342 @ f4bec41 (call sites).
    private void updateGlobals() {
        if (crimeBountySupplier == null || crimeGoldSupplier == null
                || crimeGlobalsSink == null) {
            return;
        }
        int[] values = io.github.jvmmw.actor.CrimeRules.dialogueGlobals(
            crimeGmstsSupplier == null ? io.github.jvmmw.actor.CrimeRules.Gmsts.VANILLA
                : crimeGmstsSupplier.get(),
            crimeBountySupplier.getAsInt(), crimeGoldSupplier.getAsInt());
        String[] names = {"pchascrimegold", "pchasgolddiscount", "crimegolddiscount",
            "crimegoldturnin", "pchasturnin"};
        for (int i = 0; i < names.length; i++) {
            crimeGlobalsSink.accept(names[i], (float) values[i]);
        }
    }

    // OpenMW dialoguemanagerimp.cpp:142-197 @ f4bec41.
    public boolean startDialogue(ActorState actor, ResponseSink sink) {
        updateGlobals();
        if (actor == null || actor.isDead()) {
            return false;
        }
        lastTopic = "";
        choice = -1;
        inChoice = false;
        goodbye = false;
        choices.clear();

        actorState = actor;
        talkedTo = actor.hasTalkedToPlayer();
        actorKnownTopics.clear();

        DialogueFilter filter = newFilter(choice);
        for (EsmDial dialogue : dials.values()) {
            if (dialogue.type == EsmDial.TYPE_GREETING) {
                DialogueFilter.Response response = filter.search(dialogue, false);
                if (response != null && response.info() != null) {
                    EsmDialInfo info = response.info();
                    // OpenMW flags the actor stats only (:177); the
                    // mTalkedTo member keeps its startDialogue value
                    // for later searches in this conversation.
                    actor.markTalkedToPlayer();
                    sink.addResponse("", fixDefines(info.response), true);
                    executeScript(info.resultScript);
                    lastTopic = dialogue.id;
                    addTopicsFromText(info.response);
                    return true;
                }
            }
        }
        return false;
    }

    // OpenMW dialoguemanagerimp.cpp:271-282 @ f4bec41.
    public boolean inJournal(String topicId, String infoId) {
        return journal.hasJournalEntry(lower(topicId), infoId);
    }

    // OpenMW dialoguemanagerimp.cpp:334-337 @ f4bec41.
    public EsmDial searchDialogue(String id) {
        return id == null ? null : dials.get(lower(id));
    }

    // OpenMW dialoguemanagerimp.cpp:284-332 @ f4bec41. Java returns
    // quietly on a missing dialogue where OpenMW dereferences the
    // store find (:290).
    private void executeTopic(String topic, ResponseSink sink) {
        DialogueFilter filter = newFilter(choice);
        EsmDial dialogue = searchDialogue(topic);
        if (dialogue == null) {
            return;
        }
        DialogueFilter.Response response = filter.search(dialogue, true);
        if (response == null || response.info() == null) {
            return;
        }
        EsmDialInfo info = response.info();
        String title;
        if (dialogue.type == EsmDial.TYPE_PERSUASION) {
            String modifiedTopic = "s" + topic.replace(" ", "");
            title = gmstString(modifiedTopic);
        } else {
            title = dialogue.id;
        }
        sink.addResponse(title, fixDefines(info.response), true);
        if (dialogue.type == EsmDial.TYPE_TOPIC && response.dialogue() == dialogue) {
            journal.addTopic(lower(topic), info.id);
        }
        lastTopic = topic;
        executeScript(info.resultScript);
        addTopicsFromText(info.response);
    }

    // OpenMW dialoguemanagerimp.cpp:344-396 @ f4bec41.
    private void updateActorKnownTopics() {
        updateGlobals();
        actorKnownTopics.clear();
        DialogueFilter filter = new DialogueFilter(conditionsOrEmpty(), -1, talkedTo);
        for (EsmDial dialog : dials.values()) {
            if (dialog.type == EsmDial.TYPE_TOPIC) {
                DialogueFilter.Response response = filter.search(dialog, true);
                EsmDialInfo answer = response == null ? null : response.info();
                if (answer != null) {
                    int topicFlags = 0;
                    if (!inJournal(dialog.id, answer.id)) {
                        if (actorState != null && answer.actor != null
                                && answer.actor.equalsIgnoreCase(actorState.actorId())) {
                            topicFlags |= TOPIC_SPECIFIC;
                        }
                    } else {
                        topicFlags |= TOPIC_EXHAUSTED;
                    }
                    actorKnownTopics.put(lower(dialog.id), new KnownTopicInfo(topicFlags, answer, dialog));
                }
            }
        }

        // Unexhaustion pass (:377-395): a known exhausted topic whose
        // answer leads to an unknown known-to-actor topic clears.
        for (Map.Entry<String, KnownTopicInfo> entry : actorKnownTopics.entrySet()) {
            KnownTopicInfo topicInfo = entry.getValue();
            String dialogId = entry.getKey();
            if ((topicInfo.flags & TOPIC_EXHAUSTED) == 0 || !knownTopics.contains(dialogId)) {
                continue;
            }
            for (String topicId : parseTopicIdsFromText(topicInfo.info.response)) {
                if (actorKnownTopics.containsKey(lower(topicId)) && !knownTopics.contains(lower(topicId))) {
                    topicInfo.flags &= ~TOPIC_EXHAUSTED;
                    break;
                }
            }
        }
    }

    // OpenMW dialoguemanagerimp.cpp:398-414 @ f4bec41 (Provider).
    @Override
    public List<String> availableTopics() {
        updateActorKnownTopics();
        List<String> keywordList = new ArrayList<>();
        for (Map.Entry<String, KnownTopicInfo> entry : actorKnownTopics.entrySet()) {
            if (knownTopics.contains(entry.getKey())) {
                keywordList.add(entry.getValue().dial.id);
            }
        }
        // dialoguemanagerimp.cpp:411-412 @ f4bec41: sort again with
        // ciLess (the map order above is case-sensitive).
        keywordList.sort(DialogueManager::ciLess);
        return keywordList;
    }

    // OpenMW dialoguemanagerimp.cpp:416-422 @ f4bec41 (Provider).
    @Override
    public int topicFlag(String topicId) {
        KnownTopicInfo known = actorKnownTopics.get(lower(topicId));
        return known != null ? known.flags : 0;
    }

    // OpenMW dialoguemanagerimp.cpp:424-434 @ f4bec41.
    public void keywordSelected(String keyword, ResponseSink sink) {
        if (!inChoice) {
            EsmDial dialogue = searchDialogue(keyword);
            if (dialogue != null && dialogue.type == EsmDial.TYPE_TOPIC) {
                executeTopic(dialogue.id, sink);
            }
        }
    }

    // OpenMW dialoguemanagerimp.cpp:436-439 @ f4bec41 (Provider).
    @Override
    public boolean inChoice() {
        return inChoice;
    }

    public boolean isInChoice() {
        return inChoice;
    }

    // OpenMW dialoguemanagerimp.cpp:441-462 @ f4bec41.
    public void goodbyeSelected() {
        if ((permanentDispositionChange != 0 || originalDisposition != currentDisposition)
                && actorState != null && actorState.isNpc()) {
            updateOriginalDisposition();
            actorState.setBaseDisposition(0);
            int zero = actorState.derivedMinusCharm();
            int disposition = Math.max(-zero, Math.min(100 - zero,
                originalDisposition + permanentDispositionChange));
            actorState.setBaseDisposition(disposition);
        }
        permanentDispositionChange = 0;
        originalDisposition = 0;
        currentDisposition = 0;
    }

    // OpenMW dialoguemanagerimp.cpp:464-509 @ f4bec41: re-filter by the
    // answer, clear choice state (:481-483), then executeScript (:497)
    // runs the follow-up BNAM to completion; nothing resumes.
    public void questionAnswered(int answer, ResponseSink sink) {
        choice = answer;
        EsmDial dialogue = searchDialogue(lastTopic);
        if (dialogue != null) {
            if (dialogue.type == EsmDial.TYPE_TOPIC || dialogue.type == EsmDial.TYPE_GREETING) {
                DialogueFilter filter = newFilter(choice);
                DialogueFilter.Response response = filter.search(dialogue, true);
                if (response != null && response.info() != null) {
                    EsmDialInfo info = response.info();
                    String text = info.response;
                    addTopicsFromText(text);

                    choice = -1;
                    inChoice = false;
                    choices.clear();

                    sink.addResponse("", fixDefines(text), true);

                    if (dialogue.type == EsmDial.TYPE_TOPIC && response.dialogue() == dialogue) {
                        journal.addTopic(lower(lastTopic), info.id);
                    }

                    executeScript(info.resultScript);
                } else {
                    choice = -1;
                    inChoice = false;
                    choices.clear();
                }
            }
        }
        updateActorKnownTopics();
    }

    // OpenMW dialoguemanagerimp.cpp:511-515 @ f4bec41.
    public void addChoice(String text, int choiceId) {
        inChoice = true;
        choices.add(new DialogueWindowScreen.Choice(text, choiceId));
    }

    // OpenMW dialoguemanagerimp.cpp:517-520 @ f4bec41 (Provider).
    @Override
    public List<DialogueWindowScreen.Choice> choices() {
        return new ArrayList<>(choices);
    }

    public List<DialogueWindowScreen.Choice> getChoices() {
        return choices();
    }

    // OpenMW dialoguemanagerimp.cpp:522-525 @ f4bec41 (Provider).
    @Override
    public boolean isGoodbye() {
        return goodbye;
    }

    // OpenMW dialoguemanagerimp.cpp:527-531 @ f4bec41.
    public void goodbye() {
        inChoice = false;
        goodbye = true;
    }

    // OpenMW dialoguemanagerimp.cpp:533-581 @ f4bec41.
    public void persuade(PersuasionScreen.Action action, ResponseSink sink) {
        if (actorState == null || persuasion == null || action == null) {
            return;
        }
        PersuasionRules.Type type = PersuasionRules.Type.valueOf(action.name());
        PersuasionRules.Result result = persuasion.persuade(type, roll0to99.getAsInt());
        boolean success = result.success();
        int temp = result.tempChange();
        int perm = result.permChange();
        updateOriginalDisposition();
        if (temp > 0 && perm > 0 && originalDisposition + perm + permanentDispositionChange < 0) {
            perm = -(originalDisposition + permanentDispositionChange);
        }
        currentDisposition += temp;
        actorState.setBaseDisposition(currentDisposition);
        permanentDispositionChange += perm;

        persuasion.setAiSettings(result.fleeSetting(), result.fightSetting());
        persuasion.skillUsageSucceeded(success);

        if (success) {
            int gold = 0;
            if (type == PersuasionRules.Type.BRIBE_10) {
                gold = 10;
            } else if (type == PersuasionRules.Type.BRIBE_100) {
                gold = 100;
            } else if (type == PersuasionRules.Type.BRIBE_1000) {
                gold = 1000;
            }
            if (gold != 0) {
                persuasion.transferGold(gold);
            }
        }

        String text;
        if (type == PersuasionRules.Type.ADMIRE) {
            text = "Admire";
        } else if (type == PersuasionRules.Type.TAUNT) {
            text = "Taunt";
        } else if (type == PersuasionRules.Type.INTIMIDATE) {
            text = "Intimidate";
        } else {
            text = "Bribe";
        }
        executeTopic(text + (success ? " Success" : " Fail"), sink);
    }

    // OpenMW persuade(int type, ...) index form (:533): enum order
    // matches PersuasionType (mechanicsmanager.hpp:155-163).
    public void persuade(int type, ResponseSink sink) {
        PersuasionScreen.Action[] actions = PersuasionScreen.Action.values();
        if (type < 0 || type >= actions.length) {
            return;
        }
        persuade(actions[type], sink);
    }

    // OpenMW dialoguemanagerimp.cpp:583-593 @ f4bec41.
    public void applyBarterDispositionChange(int delta) {
        if (actorState != null && actorState.isNpc()) {
            updateOriginalDisposition();
            currentDisposition += delta;
            actorState.setBaseDisposition(currentDisposition);
            if (barterDispositionChangeIsPermanent.getAsBoolean()) {
                permanentDispositionChange += delta;
            }
        }
    }

    // OpenMW dialoguemanagerimp.cpp:595-623 @ f4bec41.
    public boolean checkServiceRefused(ResponseSink sink, ServiceType service) {
        DialogueFilter filter = new DialogueFilter(conditionsOrEmpty(),
            service == null ? ServiceType.ANY.code : service.code, talkedTo);
        EsmDial dialogue = searchDialogue("Service Refusal");
        if (dialogue == null) {
            return false;
        }
        List<DialogueFilter.Response> infos = filter.list(dialogue, false, false, true);
        if (!infos.isEmpty()) {
            EsmDialInfo info = infos.get(0).info();
            addTopicsFromText(info.response);
            sink.addResponse(gmstString("sServiceRefusal"), fixDefines(info.response), true);
            executeScript(info.resultScript);
            return true;
        }
        return false;
    }

    public boolean checkServiceRefused(ResponseSink sink) {
        return checkServiceRefused(sink, ServiceType.ANY);
    }

    // OpenMW dialoguemanagerimp.cpp:625-664 @ f4bec41. No defines
    // substitution on this path, exactly as in OpenMW (:656). Java
    // returns false on a missing dialogue where OpenMW dereferences
    // the store find (:647-651).
    public boolean say(SayActor actor, String topic) {
        if (actor == null || sayEffects == null) {
            return false;
        }
        if (actor.sayActive()) {
            return false;
        }
        if (actor.isNpc() && actor.isSwimming()) {
            return false;
        }
        if (actor.knockedDown()) {
            return false;
        }
        EsmDial dial = searchDialogue(topic);
        if (dial == null) {
            return false;
        }
        DialogueFilter filter = new DialogueFilter(actor.conditions(), 0, actor.hasTalkedToPlayer());
        DialogueFilter.Response response = filter.search(dial, false);
        EsmDialInfo info = response == null ? null : response.info();
        if (info != null) {
            if (sayEffects.subtitlesEnabled()) {
                sayEffects.messageBox(info.response);
            }
            if (info.sound != null && !info.sound.isEmpty()) {
                sayEffects.saySound(actor.actorId(), info.sound);
            }
            if (info.resultScript != null && !info.resultScript.isEmpty()) {
                executeScriptFor(info.resultScript, actor.actorId());
            }
        }
        return info != null;
    }

    // OpenMW dialoguemanagerimp.cpp:702-712 @ f4bec41 (delegated).
    public void modFactionReaction(String faction1, String faction2, int diff) {
        factions.modFactionReaction(faction1, faction2, diff);
    }

    // OpenMW dialoguemanagerimp.cpp:714-722 @ f4bec41 (delegated).
    public void setFactionReaction(String faction1, String faction2, int absolute) {
        factions.setFactionReaction(faction1, faction2, absolute);
    }

    // OpenMW dialoguemanagerimp.cpp:724-743 @ f4bec41 (delegated).
    public int getFactionReaction(String faction1, String faction2) {
        return factions.getFactionReaction(faction1, faction2);
    }

    // OpenMW dialoguemanagerimp.cpp:745-754 @ f4bec41 (delegated).
    public Map<String, Integer> getFactionReactionOverrides(String faction) {
        return factions.getFactionReactionOverrides(faction);
    }

    // OpenMW dialoguemanagerimp.cpp:756-763 @ f4bec41.
    public void clearInfoActor(String actorId) {
        if (actorState != null && (actorId == null ? "" : actorId).equalsIgnoreCase(actorState.actorId())
                && !lastTopic.isEmpty()) {
            journal.removeLastAddedTopicResponse(lastTopic, actorState.actorName());
        }
    }

    // Provider: derived disposition (mechanicsmanagerimp.cpp:486-572
    // via the live Conditions supplier); -1 hides the bar. The calc
    // is NPC-only upstream and the bar shows for NPCs only
    // (dialogue.cpp:792 @ f4bec41), so a creature actor reads -1.
    @Override
    public int derivedDisposition() {
        if (actorState == null || !actorState.isNpc()) {
            return -1;
        }
        return conditionsOrEmpty().derivedDisposition();
    }

    // Provider: reference availability stand-in (dead actors refuse
    // at startDialogue; see dialoguemanagerimp.cpp:146-148).
    @Override
    public boolean referenceAvailable() {
        return actorState != null && !actorState.isDead();
    }

    // Provider: Translation topicKeyword (translation.cpp @ f4bec41).
    @Override
    public String topicKeyword(String topicName) {
        return translation.topicKeyword(topicName);
    }

    // Provider: Translation topicStandardForm.
    @Override
    public Function<String, String> topicStandardForm() {
        return translation.topicStandardForm();
    }

    // Provider: player gold for bribe enablement (dialogue.cpp:137).
    @Override
    public int playerGold() {
        return persuasion == null ? 0 : persuasion.playerGold();
    }

    // Provider restock hook (dialogue.cpp:525-541 @ f4bec41): the
    // gold pool and world clock are integrator-owned (plan C-6/C-10);
    // no-op here until that surface lands.
    @Override
    public void restock() {
    }

    public int getOriginalDisposition() { return originalDisposition; }
    public int getCurrentDisposition() { return currentDisposition; }
    public int getPermanentDispositionChange() { return permanentDispositionChange; }
    public String getLastTopic() { return lastTopic; }

    // DialogueScripts.Sink: disposition writes land on the tracked
    // base disposition (OpenMW script opcodes write npc stats
    // directly; updateOriginalDisposition resyncs the triple).
    @Override
    public void journal(String questId, int stage) {
        effects.setJournalStage(questId, stage);
    }

    @Override
    public void modDisposition(int delta) {
        if (actorState != null) {
            actorState.setBaseDisposition(actorState.getBaseDisposition() + delta);
        }
    }

    @Override
    public void setDisposition(int value) {
        if (actorState != null) {
            actorState.setBaseDisposition(value);
        }
    }

    @Override
    public void addItem(String itemId, int count) {
        effects.addItem(itemId, count);
    }

    @Override
    public void removeItem(String itemId, int count) {
        effects.removeItem(itemId, count);
    }

    @Override
    public void setGlobal(String name, float value) {
        effects.setGlobal(name, value);
    }

    @Override
    public boolean isGlobal(String name) {
        return effects.isGlobal(name);
    }

    // OpenMW dialoguemanagerimp.cpp:253-269 @ f4bec41 (executeScript):
    // compile + run to completion. Choice options arrive live through
    // addChoice (the VM bridge, or the DialogueScripts fallback sink);
    // the returned Result is not consumed (its pause lists serve direct
    // DialogueScripts callers only).
    private void executeScript(String script) {
        executeScriptFor(script, actorState == null ? "" : actorState.actorId());
    }

    private void executeScriptFor(String script, String speakerId) {
        if (script == null || script.isEmpty()) {
            return;
        }
        scripts.run(script, speakerId, this);
    }

    /** Current conversation actor, or null between conversations (Java accessor for opcode bridges). */
    public ActorState actorState() {
        return actorState;
    }

    private DialogueFilter newFilter(int forChoice) {
        return new DialogueFilter(conditionsOrEmpty(), forChoice, talkedTo);
    }

    private DialogueFilter.Conditions conditionsOrEmpty() {
        if (actorState != null && actorState.conditions() != null) {
            return actorState.conditions();
        }
        return new DialogueFilter.Conditions() { };
    }

    private String fixDefines(String text) {
        if (text == null) {
            return "";
        }
        DialogueDefines.Context context = definesContext.get();
        if (context == null) {
            context = new DialogueDefines.Context() { };
        }
        if (actorState != null && actorState.definesContext() != null) {
            context = actorState.definesContext();
        }
        return DialogueDefines.fixDefinesDialog(text, context);
    }

    private String gmstString(String name) {
        String value = gmsts == null ? null : gmsts.gmstString(name);
        if (value != null) {
            return value;
        }
        // Vanilla GMST sServiceRefusal = "Service Refusal"
        // (Morrowind.esm STRV, dialoguemanagerimp.cpp:615 @ f4bec41).
        return "sServiceRefusal".equals(name) ? "Service Refusal" : "";
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    // Misc::StringUtils::ciLess (algorithm.hpp) @ f4bec41:
    // lexicographical compare over ASCII-lowered chars (lower.hpp
    // toLower table: 'A'-'Z' fold, all else unchanged).
    private static int ciLess(String left, String right) {
        int common = Math.min(left.length(), right.length());
        for (int i = 0; i < common; i++) {
            char a = BookTextParser.lowerAscii(left.charAt(i));
            char b = BookTextParser.lowerAscii(right.charAt(i));
            if (a != b) {
                return a - b;
            }
        }
        return left.length() - right.length();
    }
}
