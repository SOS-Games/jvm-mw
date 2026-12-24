package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.List;
import java.util.Map;

/**
 * {@code openmw.types} package: OpenMW
 * {@code apps/openmw/mwlua/typebindings.cpp} @ f4bec41 registers the
 * NPC/Creature/Player type tables here. This port provides the record
 * stores mods actually read ({@code types.NPC.classes},
 * {@code types.NPC.races}, {@code types.Creature.races},
 * {@code types.Player.birthSigns}) as pre-populated field tables.
 *
 * <p>DIFFERS: upstream stores are indexable userdata; here each store
 * is a plain table populated at install time with one entry per record
 * id (exact id text, via {@code LuaBindings.entry}). Object type
 * usertypes (Actor/Item/... matchers) are not reproduced; object
 * operations live in {@code openmw.objects} and {@code openmw.self}.</p>
 */
public final class TypesBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.types";

    /** Record-store data. Defaults are empty stores. */
    public interface Callbacks {
        default Map<String, Map<String, Object>> npcClasses() { return Map.of(); }
        default Map<String, Map<String, Object>> npcRaces() { return Map.of(); }
        default Map<String, Map<String, Object>> creatureRaces() { return Map.of(); }
        default Map<String, Map<String, Object>> birthSigns() { return Map.of(); }
        // types/player.cpp @ f4bec41: Player.sendMenuEvent(self, name, data).
        default void sendPlayerMenuEvent(String eventName, Object eventData) { }
        // types/npc.cpp:242-262 @ f4bec41: per-NPC werewolf flag.
        default boolean npcIsWerewolf(long handle) { return false; }
        default void npcSetWerewolf(long handle, boolean werewolf) { }
    }

    private final Callbacks callbacks;

    public TypesBindings() {
        this(new Callbacks() { });
    }

    public TypesBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // typebindings.cpp initTypesPackage @ f4bec41 (NPC/Creature/Player stores).
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.table("NPC", npc -> {
            npc.table("classes", table -> fill(table, callbacks.npcClasses()));
            npc.table("races", table -> fill(table, callbacks.npcRaces()));
            // types/npc.cpp:242-262 @ f4bec41 (object argument first).
            npc.function("isWerewolf", args ->
                callbacks.npcIsWerewolf(ObjectBindings.handleId(args, 1)));
            npc.function("setWerewolf", args -> {
                callbacks.npcSetWerewolf(ObjectBindings.handleId(args, 1), args.bool(2));
                return null;
            });
        });
        api.table("Creature", creature -> creature.table("races", table -> fill(table, callbacks.creatureRaces())));
        api.table("Player", player -> {
            player.table("birthSigns", table -> fill(table, callbacks.birthSigns()));
            player.function("sendMenuEvent", args -> {
                callbacks.sendPlayerMenuEvent(args.string(2), args.value(3));
                return null;
            });
        });
    }

    private static void fill(LuaBindings table, Map<String, Map<String, Object>> records) {
        if (records == null) {
            return;
        }
        for (Map.Entry<String, Map<String, Object>> entry : records.entrySet()) {
            String id = entry.getKey();
            Map<String, Object> record = entry.getValue();
            if (id == null || id.isEmpty() || record == null) {
                continue;
            }
            // Arbitrary string keys (record ids like "Dark Elf") via entry().
            // Repeat installs reuse the engine-side conversion cache.
            table.entry(id, record);
        }
    }
}
