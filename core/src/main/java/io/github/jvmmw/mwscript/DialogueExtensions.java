/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Dialogue/journal opcodes (apps/openmw/mwscript/dialogueextensions.cpp:318-344
 * @ f4bec41) and their compiler keywords (components/compiler/extensions0.cpp:159-181
 * @ f4bec41). Opcode ids are components/compiler/opcodes.hpp:160-185 @ f4bec41.
 *
 * <p>Journal, dialogue-manager and window-manager services with no Java source yet sit
 * behind {@link Callbacks} (default no-op/zero); wiring replaces that one install call.
 */
public final class DialogueExtensions {

    // OpenMW components/compiler/opcodes.hpp:162-184 @ f4bec41
    public static final int OPCODE_JOURNAL = 0x2000133;
    public static final int OPCODE_JOURNAL_EXPLICIT = 0x200030b;
    public static final int OPCODE_SET_JOURNAL_INDEX = 0x2000134;
    public static final int OPCODE_GET_JOURNAL_INDEX = 0x2000135;
    public static final int OPCODE_FILL_JOURNAL = 0x2000326;
    public static final int OPCODE_ADD_TOPIC = 0x200013a;
    public static final int OPCODE_CHOICE = 0x2000a;
    public static final int OPCODE_FORCE_GREETING = 0x200014f;
    public static final int OPCODE_FORCE_GREETING_EXPLICIT = 0x2000150;
    public static final int OPCODE_GOODBYE = 0x2000152;
    public static final int OPCODE_SET_REPUTATION = 0x20001ad;
    public static final int OPCODE_MOD_REPUTATION = 0x20001ae;
    public static final int OPCODE_SET_REPUTATION_EXPLICIT = 0x20001af;
    public static final int OPCODE_MOD_REPUTATION_EXPLICIT = 0x20001b0;
    public static final int OPCODE_GET_REPUTATION = 0x20001b1;
    public static final int OPCODE_GET_REPUTATION_EXPLICIT = 0x20001b2;
    public static final int OPCODE_SAME_FACTION = 0x20001b5;
    public static final int OPCODE_SAME_FACTION_EXPLICIT = 0x20001b6;
    public static final int OPCODE_MOD_FACTION_REACTION = 0x2000242;
    public static final int OPCODE_SET_FACTION_REACTION = 0x20002ff;
    public static final int OPCODE_GET_FACTION_REACTION = 0x2000243;
    public static final int OPCODE_CLEAR_INFO_ACTOR = 0x2000245;
    public static final int OPCODE_CLEAR_INFO_ACTOR_EXPLICIT = 0x2000246;

    /** One FillJournal dialogue row (dialogueextensions.cpp:96-114 @ f4bec41). */
    public static final class FillDialogue {
        public final boolean journal;
        public final String dialogueId;
        /** Journal entries carry the index; topic entries carry the info id. */
        public final List<String> knownInfoIds = new ArrayList<>();
        public final List<Integer> journalIndexes = new ArrayList<>();
        public final List<Boolean> journalIsName = new ArrayList<>();

        public FillDialogue(boolean journal, String dialogueId) {
            this.journal = journal;
            this.dialogueId = dialogueId;
        }
    }

    /** Journal/dialogue services (no Java source yet). Ids are RefId strings. */
    public interface Callbacks {
        default String getPlayerId() {
            return "player";
        }

        // dialogueextensions.cpp:46: Journal::addEntry(quest, index, ptr); may throw (C++ catch-all at :48).
        default void addJournalEntry(String quest, String actorId, int index) {
        }

        default int getJournalIndex(String quest) {
            return 0;
        }

        default void setJournalIndex(String quest, int index) {
        }

        // dialogueextensions.cpp:90-112: the ESM dialogue store rows FillJournal walks.
        default List<FillDialogue> getDialogues() {
            return List.of();
        }

        default void addJournalTopic(String dialogueId, String infoId, String actorId) {
        }

        default boolean topicExists(String topic) {
            return false;
        }

        default void addTopic(String topic) {
        }

        default void addChoice(String question, int choice) {
        }

        // dialogueextensions.cpp:168-188: forcegreeting guards and pushGuiMode(GM_Dialogue, ptr).
        default boolean isEnabled(String id) {
            return false;
        }

        default boolean isActor(String id) {
            return false;
        }

        default String getScript(String id) {
            return "";
        }

        default boolean scriptHasVar(String script, String name) {
            return false;
        }

        default boolean playerIsWerewolf() {
            return false;
        }

        default void startDialogue(String id) {
        }

        default void goodbye() {
        }

        // dialogueextensions.cpp:211,225,237: NpcStats reputation of the target.
        default int getReputation(String id) {
            return 0;
        }

        default void setReputation(String id, int value) {
        }

        // dialogueextensions.cpp:249-251: player NpcStats::isInFaction(primary faction of target).
        default String getPrimaryFaction(String id) {
            return "";
        }

        default boolean playerInFaction(String factionId) {
            return false;
        }

        // dialogueextensions.cpp:269,284,302: DialogueManager faction reactions.
        default void modFactionReaction(String faction1, String faction2, int value) {
        }

        default int getFactionReaction(String faction1, String faction2) {
            return 0;
        }

        default void setFactionReaction(String faction1, String faction2, int value) {
        }

        default void clearInfoActor(String id) {
        }
    }

    /** One compiler keyword row (components/compiler/extensions.hpp:42-57 @ f4bec41). */
    public static final class Keyword {
        public final String name;
        public final boolean function;
        public final char returnType;
        public final String args;
        public final int code;
        public final int codeExplicit;

        public Keyword(String name, boolean function, char returnType, String args, int code, int codeExplicit) {
            this.name = name;
            this.function = function;
            this.returnType = returnType;
            this.args = args;
            this.code = code;
            this.codeExplicit = codeExplicit;
        }
    }

    private DialogueExtensions() {
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:27-54 @ f4bec41
    public static final class OpJournal implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpJournal(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (ptr == null || ptr.isEmpty()) {
                ptr = callbacks.getPlayerId();
            }
            String quest = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int index = runtime.get(0).intValue;
            runtime.pop();
            try {
                callbacks.addJournalEntry(quest, ptr, index);
            } catch (RuntimeException e) {
                if (callbacks.getJournalIndex(quest) < index) {
                    callbacks.setJournalIndex(quest, index);
                }
            }
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:56-69 @ f4bec41
    public static final class OpSetJournalIndex implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpSetJournalIndex(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String quest = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int index = runtime.get(0).intValue;
            runtime.pop();
            callbacks.setJournalIndex(quest, index);
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:71-83 @ f4bec41
    public static final class OpGetJournalIndex implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetJournalIndex(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String quest = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int index = callbacks.getJournalIndex(quest);
            runtime.push(index);
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:85-116 @ f4bec41
    public static final class OpFillJournal implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpFillJournal(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String playerPtr = callbacks.getPlayerId();
            for (FillDialogue dialogue : callbacks.getDialogues()) {
                if (dialogue.journal) {
                    for (int i = 0; i < dialogue.journalIndexes.size(); i++) {
                        if (!dialogue.journalIsName.get(i)) {
                            callbacks.addJournalEntry(dialogue.dialogueId, playerPtr, dialogue.journalIndexes.get(i));
                        }
                    }
                } else {
                    for (String infoId : dialogue.knownInfoIds) {
                        callbacks.addJournalTopic(dialogue.dialogueId, infoId, playerPtr);
                    }
                    callbacks.addTopic(dialogue.dialogueId);
                }
            }
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:118-135 @ f4bec41
    public static final class OpAddTopic implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpAddTopic(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String topic = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (!callbacks.topicExists(topic)) {
                runtime.getContext().report("Failed to add topic '" + topic + "': topic record not found");
                return;
            }
            callbacks.addTopic(topic);
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:137-158 @ f4bec41
    public static final class OpChoice implements MwOpcode.Opcode1 {
        private final Callbacks callbacks;

        public OpChoice(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            while (arg0 > 0) {
                String question = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
                arg0 = arg0 - 1;
                int choice = 1;
                if (arg0 > 0) {
                    choice = runtime.get(0).intValue;
                    runtime.pop();
                    arg0 = arg0 - 1;
                }
                callbacks.addChoice(question, choice);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:160-190 @ f4bec41
    public static final class OpForceGreeting implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpForceGreeting(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (!callbacks.isEnabled(ptr)) {
                return;
            }
            if (!callbacks.isActor(ptr)) {
                String error = "Warning: \"forcegreeting\" command works only for actors.";
                runtime.getContext().report(error);
                return;
            }
            boolean greetWerewolves = false;
            String script = callbacks.getScript(ptr);
            if (script != null && !script.isEmpty()) {
                greetWerewolves = callbacks.scriptHasVar(script, "allowwerewolfforcegreeting");
            }
            if (callbacks.playerIsWerewolf() && !greetWerewolves) {
                return;
            }
            callbacks.startDialogue(ptr);
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:192-199 @ f4bec41
    public static final class OpGoodbye implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGoodbye(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.goodbye();
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:201-213 @ f4bec41
    public static final class OpModReputation implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpModReputation(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = runtime.get(0).intValue;
            runtime.pop();
            callbacks.setReputation(ptr, callbacks.getReputation(ptr) + value);
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:215-227 @ f4bec41
    public static final class OpSetReputation implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSetReputation(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = runtime.get(0).intValue;
            runtime.pop();
            callbacks.setReputation(ptr, value);
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:229-239 @ f4bec41
    public static final class OpGetReputation implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetReputation(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getReputation(ptr));
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:241-253 @ f4bec41
    public static final class OpSameFaction implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSameFaction(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.playerInFaction(callbacks.getPrimaryFaction(ptr)) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:255-271 @ f4bec41
    public static final class OpModFactionReaction implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpModFactionReaction(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String faction1 = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String faction2 = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int modReaction = runtime.get(0).intValue;
            runtime.pop();
            callbacks.modFactionReaction(faction1, faction2, modReaction);
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:273-286 @ f4bec41
    public static final class OpGetFactionReaction implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetFactionReaction(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String faction1 = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String faction2 = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            runtime.push(callbacks.getFactionReaction(faction1, faction2));
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:288-304 @ f4bec41
    public static final class OpSetFactionReaction implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpSetFactionReaction(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String faction1 = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String faction2 = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int newValue = runtime.get(0).intValue;
            runtime.pop();
            callbacks.setFactionReaction(faction1, faction2, newValue);
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:306-316 @ f4bec41
    public static final class OpClearInfoActor implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpClearInfoActor(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            callbacks.clearInfoActor(ptr);
        }
    }

    // OpenMW apps/openmw/mwscript/dialogueextensions.cpp:318-344 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        put5(segment5, OPCODE_JOURNAL, new OpJournal(false, callbacks));
        put5(segment5, OPCODE_JOURNAL_EXPLICIT, new OpJournal(true, callbacks));
        put5(segment5, OPCODE_SET_JOURNAL_INDEX, new OpSetJournalIndex(callbacks));
        put5(segment5, OPCODE_GET_JOURNAL_INDEX, new OpGetJournalIndex(callbacks));
        put5(segment5, OPCODE_FILL_JOURNAL, new OpFillJournal(callbacks));
        put5(segment5, OPCODE_ADD_TOPIC, new OpAddTopic(callbacks));
        put3(segment3, OPCODE_CHOICE, new OpChoice(callbacks));
        put5(segment5, OPCODE_FORCE_GREETING, new OpForceGreeting(false, callbacks));
        put5(segment5, OPCODE_FORCE_GREETING_EXPLICIT, new OpForceGreeting(true, callbacks));
        put5(segment5, OPCODE_GOODBYE, new OpGoodbye(callbacks));
        put5(segment5, OPCODE_GET_REPUTATION, new OpGetReputation(false, callbacks));
        put5(segment5, OPCODE_SET_REPUTATION, new OpSetReputation(false, callbacks));
        put5(segment5, OPCODE_MOD_REPUTATION, new OpModReputation(false, callbacks));
        put5(segment5, OPCODE_SET_REPUTATION_EXPLICIT, new OpSetReputation(true, callbacks));
        put5(segment5, OPCODE_MOD_REPUTATION_EXPLICIT, new OpModReputation(true, callbacks));
        put5(segment5, OPCODE_GET_REPUTATION_EXPLICIT, new OpGetReputation(true, callbacks));
        put5(segment5, OPCODE_SAME_FACTION, new OpSameFaction(false, callbacks));
        put5(segment5, OPCODE_SAME_FACTION_EXPLICIT, new OpSameFaction(true, callbacks));
        put5(segment5, OPCODE_MOD_FACTION_REACTION, new OpModFactionReaction(callbacks));
        put5(segment5, OPCODE_SET_FACTION_REACTION, new OpSetFactionReaction(callbacks));
        put5(segment5, OPCODE_GET_FACTION_REACTION, new OpGetFactionReaction(callbacks));
        put5(segment5, OPCODE_CLEAR_INFO_ACTOR, new OpClearInfoActor(false, callbacks));
        put5(segment5, OPCODE_CLEAR_INFO_ACTOR_EXPLICIT, new OpClearInfoActor(true, callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:159-181 @ f4bec41
    public static List<Keyword> keywords() {
        List<Keyword> keywords = new ArrayList<>();
        keywords.add(new Keyword("journal", false, '\0', "cl", OPCODE_JOURNAL, OPCODE_JOURNAL_EXPLICIT));
        keywords.add(new Keyword("setjournalindex", false, '\0', "cl", OPCODE_SET_JOURNAL_INDEX, -1));
        keywords.add(new Keyword("getjournalindex", true, 'l', "c", OPCODE_GET_JOURNAL_INDEX, -1));
        keywords.add(new Keyword("filljournal", false, '\0', "", OPCODE_FILL_JOURNAL, -1));
        keywords.add(new Keyword("addtopic", false, '\0', "S", OPCODE_ADD_TOPIC, -1));
        keywords.add(new Keyword("choice", false, '\0',
            "j/SlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSl", OPCODE_CHOICE, -1));
        keywords.add(new Keyword("forcegreeting", false, '\0', "z",
            OPCODE_FORCE_GREETING, OPCODE_FORCE_GREETING_EXPLICIT));
        keywords.add(new Keyword("goodbye", false, '\0', "", OPCODE_GOODBYE, -1));
        keywords.add(new Keyword("setreputation", false, '\0', "l",
            OPCODE_SET_REPUTATION, OPCODE_SET_REPUTATION_EXPLICIT));
        keywords.add(new Keyword("modreputation", false, '\0', "l",
            OPCODE_MOD_REPUTATION, OPCODE_MOD_REPUTATION_EXPLICIT));
        keywords.add(new Keyword("getreputation", true, 'l', "",
            OPCODE_GET_REPUTATION, OPCODE_GET_REPUTATION_EXPLICIT));
        keywords.add(new Keyword("samefaction", true, 'l', "",
            OPCODE_SAME_FACTION, OPCODE_SAME_FACTION_EXPLICIT));
        keywords.add(new Keyword("modfactionreaction", false, '\0', "ccl", OPCODE_MOD_FACTION_REACTION, -1));
        keywords.add(new Keyword("setfactionreaction", false, '\0', "ccl", OPCODE_SET_FACTION_REACTION, -1));
        keywords.add(new Keyword("getfactionreaction", true, 'l', "ccX", OPCODE_GET_FACTION_REACTION, -1));
        keywords.add(new Keyword("clearinfoactor", false, '\0', "",
            OPCODE_CLEAR_INFO_ACTOR, OPCODE_CLEAR_INFO_ACTOR_EXPLICIT));
        return keywords;
    }

    /** Target resolution (apps/openmw/mwscript/ref.cpp:10-26 @ f4bec41); see AnimationExtensions. */
    private static String target(MwRuntime runtime, boolean explicit) {
        if (explicit) {
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            return id;
        }
        return runtime.getContext().getTarget();
    }

    private static void put5(Map<Integer, MwOpcode.Opcode0> segment, int code, MwOpcode.Opcode0 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 5:" + code);
        }
        segment.put(code, opcode);
    }

    private static void put3(Map<Integer, MwOpcode.Opcode1> segment, int code, MwOpcode.Opcode1 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 3:" + code);
        }
        segment.put(code, opcode);
    }
}
