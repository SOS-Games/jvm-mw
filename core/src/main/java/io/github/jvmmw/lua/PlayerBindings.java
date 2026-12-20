package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Player extras: OpenMW player-object bindings (types/player.cpp @ f4bec41,
 * addPlayerBindings 285-483) on the engine host. OpenMW attaches these to
 * the Player object type; here they are functions taking the player handle
 * map as argument 1. Register with {@code "openmw.player"} (engine
 * adaptation; the core slice can nest {@link #install} under its own table).
 */
public final class PlayerBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.player";

    /** Live-player operations. Every default is the empty result. */
    public interface Callbacks {
        // player.cpp:116-120 verifyPlayer. Wiring: handle is the player object.
        default boolean isPlayer(long handle) { return false; }

        // Mutability gates: player.cpp:294 (quests), 388-392, 400-402, 479-481.
        // Wiring: script context kind (global/player vs local) in LuaGameHost.
        default boolean isGlobalOrSelf(long handle) { return false; }
        default boolean isGlobal(long handle) { return false; }
        default boolean isLocalNonSelf(long handle) { return false; }

        // Journal block, player.cpp:269-283 and the www usertypes 128-267.
        // Entries carry raw fields; month is 0-based here (bindings add 1,
        // player.cpp:264). Wiring: esm.DialogueJournal.
        default List<Map<String, Object>> journalTopics(long handle) { return List.of(); }
        default Map<String, Object> journalTopic(long handle, String topicId) { return null; }
        default List<Map<String, Object>> journalEntries(long handle) { return List.of(); }
        default List<Map<String, Object>> journalTopicEntries(long handle, String topicId) { return List.of(); }

        // Quest block, player.cpp:292-369. Wiring: esm.DialogueJournal quests.
        default List<Map<String, Object>> quests(long handle) { return List.of(); }
        default int questStage(long handle, String questId) { return 0; }
        default void setQuestStage(long handle, String questId, int stage) { }
        default void setQuestFinished(long handle, String questId, boolean finished) { }
        default void addJournalEntry(long handle, String questId, int stage, Long actorHandle) { }

        // Control switches, player.cpp:371-393. Wiring: JvmMwApp control switches.
        default boolean getControlSwitch(long handle, String key) { return false; }
        default void setControlSwitch(long handle, String key, boolean value) { }

        // Teleport toggle, player.cpp:394-403. Wiring: app teleport-enabled state.
        default boolean isTeleportingEnabled(long handle) { return false; }
        default void setTeleportingEnabled(long handle, boolean enabled) { }

        // player.cpp:404-419 addTopic (record checks stay in the callback).
        // Wiring: dialogue topic activation (esm.DialogueManager).
        default void addTopic(long handle, String topicId) { }

        // player.cpp:420-423 sendMenuEvent. Wiring: LuaGameHost menu event queue.
        default void sendMenuEvent(long handle, String eventName, Object eventData) { }

        // player.cpp:425-437 crime level/bounty. Wiring: actor.PlayerStats bounty.
        default int crimeLevel(long handle) { return 0; }
        default void setCrimeLevel(long handle, int amount) { }
        default void recordCrimeId(long handle) { }

        // player.cpp:438-440 isCharGenFinished: sCharGenState global == -1.
        // Wiring: chargen state (actor.ChargenController).
        default double charGenState() { return 0; }

        // player.cpp:450-470 _runStandardCommitCrime.
        // Wiring: crime commit (actor crime rules / PlayerStats).
        default boolean isNpc(long handle) { return false; }
        default boolean factionExists(String factionId) { return false; }
        default boolean commitCrime(long handle, Long victimHandle, int type, String faction,
                                    int arg, boolean victimAware) { return false; }

        // Birthsign block, player.cpp:86-95,472-482. Wiring: esm.EsmBirthSign store.
        default List<Map<String, Object>> birthSigns() { return List.of(); }
        default String birthSign(long handle) { return ""; }
        default boolean birthSignExists(String id) { return false; }
        default void setBirthSign(long handle, String id) { }
    }

    private final Callbacks callbacks;

    public PlayerBindings() {
        this(new Callbacks() { });
    }

    public PlayerBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // player.cpp:116-126 verifyPlayer/verifyNpc @ f4bec41.
    private static long requirePlayer(Callbacks callbacks, long handle) {
        if (!callbacks.isPlayer(handle)) {
            throw new IllegalArgumentException("The argument must be a player!");
        }
        return handle;
    }

    // types/player.cpp:285-483 addPlayerBindings @ f4bec41.
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.function("journal", args -> {
            long handle = requirePlayer(callbacks, ObjectBindings.handleId(args, 1));
            Map<String, Object> journal = new LinkedHashMap<>();
            journal.put("topics", callbacks.journalTopics(handle));
            journal.put("entries", withMonthPlusOne(callbacks.journalEntries(handle)));
            return journal;
        });
        api.function("journalTopic", args -> callbacks.journalTopic(
                requirePlayer(callbacks, ObjectBindings.handleId(args, 1)), args.string(2)));
        api.function("journalTopicEntries", args -> callbacks.journalTopicEntries(
                requirePlayer(callbacks, ObjectBindings.handleId(args, 1)), args.string(2)));
        api.function("quests", args -> callbacks.quests(
                requirePlayer(callbacks, ObjectBindings.handleId(args, 1))));
        api.function("questStage", args -> {
            long handle = requirePlayer(callbacks, ObjectBindings.handleId(args, 1));
            return callbacks.questStage(handle, args.string(2));
        });
        api.function("setQuestStage", args -> {
            long handle = requirePlayer(callbacks, ObjectBindings.handleId(args, 1));
            // player.cpp:331-332.
            if (!callbacks.isGlobalOrSelf(handle)) {
                throw new IllegalArgumentException("Value can only be changed in global or player scripts!");
            }
            callbacks.setQuestStage(handle, args.string(2), (int) args.number(3));
            return null;
        });
        api.function("setQuestFinished", args -> {
            long handle = requirePlayer(callbacks, ObjectBindings.handleId(args, 1));
            if (!callbacks.isGlobalOrSelf(handle)) {
                throw new IllegalArgumentException("Value can only be changed in global or player scripts!");
            }
            callbacks.setQuestFinished(handle, args.string(2), args.bool(3));
            return null;
        });
        api.function("addJournalEntry", args -> {
            long handle = requirePlayer(callbacks, ObjectBindings.handleId(args, 1));
            // player.cpp:357-358.
            if (!callbacks.isGlobalOrSelf(handle)) {
                throw new IllegalArgumentException("Can only be used in global or player scripts!");
            }
            Long actor = args.isNil(4) ? null : ObjectBindings.handleId(args, 4);
            callbacks.addJournalEntry(handle, args.string(2), (int) args.number(3), actor);
            return null;
        });
        api.table("CONTROL_SWITCH", table -> {
            table.string("Controls", "playercontrols");
            table.string("Fighting", "playerfighting");
            table.string("Jumping", "playerjumping");
            table.string("Looking", "playerlooking");
            table.string("Magic", "playermagic");
            table.string("ViewMode", "playerviewswitch");
            table.string("VanityMode", "vanitymode");
        });
        api.function("getControlSwitch", args -> callbacks.getControlSwitch(
                requirePlayer(callbacks, ObjectBindings.handleId(args, 1)), args.string(2)));
        api.function("setControlSwitch", args -> {
            long handle = requirePlayer(callbacks, ObjectBindings.handleId(args, 1));
            // player.cpp:390-391.
            if (callbacks.isLocalNonSelf(handle)) {
                throw new IllegalArgumentException("Only player and global scripts can toggle control switches.");
            }
            callbacks.setControlSwitch(handle, args.string(2), args.bool(3));
            return null;
        });
        api.function("isTeleportingEnabled", args -> callbacks.isTeleportingEnabled(
                requirePlayer(callbacks, ObjectBindings.handleId(args, 1))));
        api.function("setTeleportingEnabled", args -> {
            long handle = requirePlayer(callbacks, ObjectBindings.handleId(args, 1));
            // player.cpp:400-401.
            if (callbacks.isLocalNonSelf(handle)) {
                throw new IllegalArgumentException("Only player and global scripts can toggle teleportation.");
            }
            callbacks.setTeleportingEnabled(handle, args.bool(2));
            return null;
        });
        api.function("addTopic", args -> {
            callbacks.addTopic(requirePlayer(callbacks, ObjectBindings.handleId(args, 1)), args.string(2));
            return null;
        });
        api.function("sendMenuEvent", args -> {
            callbacks.sendMenuEvent(requirePlayer(callbacks, ObjectBindings.handleId(args, 1)),
                    args.string(2), args.value(3));
            return null;
        });
        installCrimeAndBirthSign(api, callbacks);
    }

    // player.cpp:263-264 month field: Lua month = mMonth + 1 @ f4bec41.
    static List<Map<String, Object>> withMonthPlusOne(List<Map<String, Object>> entries) {
        List<Map<String, Object>> result = new ArrayList<>(entries.size());
        for (Map<String, Object> entry : entries) {
            Map<String, Object> copy = new LinkedHashMap<>(entry);
            if (copy.get("month") instanceof Number number) {
                copy.put("month", number.longValue() + 1);
            }
            result.add(copy);
        }
        return result;
    }

    // player.cpp:425-482 crime, chargen and birthsign @ f4bec41.
    private static void installCrimeAndBirthSign(LuaBindings api, Callbacks callbacks) {
        // player.cpp:425-428 getCrimeLevel has no verifyPlayer in OpenMW.
        api.function("getCrimeLevel", args -> callbacks.crimeLevel(ObjectBindings.handleId(args, 1)));
        api.function("setCrimeLevel", args -> {
            long handle = requirePlayer(callbacks, ObjectBindings.handleId(args, 1));
            // player.cpp:431-432.
            if (!callbacks.isGlobal(handle)) {
                throw new IllegalArgumentException("Only global scripts can change crime level");
            }
            int amount = (int) args.number(2);
            callbacks.setCrimeLevel(handle, amount);
            // player.cpp:435-436: clearing bounty records the crime id.
            if (amount == 0) {
                callbacks.recordCrimeId(handle);
            }
            return null;
        });
        api.function("isCharGenFinished", args ->
                // player.cpp:438-440: finished when sCharGenState == -1.
                callbacks.charGenState() == -1);
        api.table("OFFENSE_TYPE", table -> {
            // mwbase/mechanicsmanager.hpp:119-125 OT_Theft..OT_Pickpocket in order.
            table.number("Theft", 0);
            table.number("Assault", 1);
            table.number("Murder", 2);
            table.number("Trespassing", 3);
            table.number("SleepingInOwnedBed", 4);
            table.number("Pickpocket", 5);
        });
        api.function("_runStandardCommitCrime", args -> {
            long handle = requirePlayer(callbacks, ObjectBindings.handleId(args, 1));
            Long victim = args.isNil(2) ? null : ObjectBindings.handleId(args, 2);
            // player.cpp:453-454 verifyNpc.
            if (victim != null && !callbacks.isNpc(victim)) {
                throw new IllegalArgumentException("The argument must be a NPC!");
            }
            // player.cpp:455-456.
            if (!callbacks.isGlobal(handle)) {
                throw new IllegalArgumentException("Only global scripts can commit crime");
            }
            int type = (int) args.number(3);
            // player.cpp:457-458: valid range is OT_Theft .. OT_Pickpocket (0..5).
            if (type < 0 || type > 5) {
                throw new IllegalArgumentException("Invalid offense type");
            }
            String faction = args.isNil(4) ? "" : args.string(4);
            // player.cpp:460-463 via parseFactionId (97-103): unknown faction is an error.
            if (!faction.isEmpty() && !callbacks.factionExists(faction)) {
                throw new IllegalArgumentException("Faction does not exist");
            }
            int arg = (int) args.number(5);
            boolean victimAware = args.bool(6);
            return callbacks.commitCrime(handle, victim, type, faction, arg, victimAware);
        });
        api.function("birthSigns", args -> callbacks.birthSigns());
        api.function("getBirthSign", args -> callbacks.birthSign(
                requirePlayer(callbacks, ObjectBindings.handleId(args, 1))));
        api.function("setBirthSign", args -> {
            long handle = requirePlayer(callbacks, ObjectBindings.handleId(args, 1));
            // player.cpp:479-480.
            if (!callbacks.isGlobal(handle)) {
                throw new IllegalArgumentException("Only global scripts can change birth signs");
            }
            String id = birthSignId(args);
            // player.cpp:86-95 toBirthSignId: unknown birthsign is an error.
            if (!callbacks.birthSignExists(id)) {
                throw new IllegalArgumentException("Failed to find birth sign: " + id);
            }
            callbacks.setBirthSign(handle, id);
            return null;
        });
    }

    // player.cpp:86-95: a record table contributes its id field, else the string is the id.
    private static String birthSignId(io.github.sosgames.engine.lua.LuaArgs args) {
        String fromField = ObjectBindings.stringField(args, 2, "id");
        return fromField != null ? fromField : args.string(2);
    }
}

