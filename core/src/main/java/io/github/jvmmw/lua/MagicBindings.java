package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Magic table: OpenMW {@code openmw.core.magic} (magicbindings.cpp
 * initCoreMagicBindings 198-431, exposed at corebindings.cpp:101-102) plus
 * the Actor spell functions (magicbindings.cpp:505-915, attached to
 * types.Actor in OpenMW). Register with {@code "openmw.magic"} (engine
 * adaptation; the core slice can nest {@link #install} as its magic table).
 * Actor functions live in the nested {@code Actor} table here.
 */
public final class MagicBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.magic";

    /** Live-magic operations. Every default is the empty result. */
    public interface Callbacks {
        // magicbindings.cpp:229-235 EFFECT_TYPE source: name -> ref-id text
        // pairs in index order. Wiring: esm.EsmMagicEffect + esm.MagicRules (143).
        default List<String[]> effectTypes() { return List.of(); }

        // Record stores (magicbindings.cpp:238-252). Return field maps or null.
        // Wiring: esm.EsmSpell / EsmEnchantment / EsmMagicEffect parsed records.
        default Map<String, Object> spellRecord(String id) { return null; }
        default List<Map<String, Object>> spellRecords() { return List.of(); }
        default Map<String, Object> spellDraft(Map<String, Object> fields) { return null; }
        default Map<String, Object> enchantmentRecord(String id) { return null; }
        default List<Map<String, Object>> enchantmentRecords() { return List.of(); }
        default Map<String, Object> enchantmentDraft(Map<String, Object> fields) { return null; }
        default Map<String, Object> effectRecord(String id) { return null; }
        default List<Map<String, Object>> effectRecords() { return List.of(); }

        // Actor checks (magicbindings.cpp:60,512,532,547,592,640).
        // Wiring: actor live state (render.NpcMannequin actors, player).
        default boolean isActor(long handle) { return false; }
        default boolean isLocal(long handle) { return false; }

        // ActorSpells (magicbindings.cpp:607-678). Wiring: actor.Spells.
        default List<Map<String, Object>> actorSpells(long handle) { return List.of(); }
        default void spellsAdd(long handle, String spellId) { }
        default void spellsRemove(long handle, String spellId) { }
        default void spellsClear(long handle) { }
        default boolean spellsCanUsePower(long handle, String spellId) { return false; }

        // Selected spell (magicbindings.cpp:529-604).
        // Wiring: actor.Spells selection; spellType is esm.EsmSpell type (0 spell, 5 power).
        default Map<String, Object> selectedSpell(long handle) { return null; }
        default int spellType(String spellId) { return 0; }
        default void setSelectedSpell(long handle, String spellId) { }
        default void clearSelectedSpell(long handle) { }

        // Active spells (magicbindings.cpp:680-800). Wiring: actor.EffectInstances.
        // Spell maps may carry an "effects" list whose entries carry "applied";
        // bindings drop unapplied entries (magicbindings.cpp:377-378).
        default List<Map<String, Object>> activeSpells(long handle) { return List.of(); }
        default boolean isSpellActive(long handle, String recordId) { return false; }
        default void removeActiveSpell(long handle, String id) { }
        default void addActiveSpell(long handle, Map<String, Object> options) { }

        // Active effects (magicbindings.cpp:802-914). Wiring: actor.EffectInstances.
        default List<Map<String, Object>> activeEffects(long handle) { return List.of(); }
        default Map<String, Object> effect(long handle, String id, String arg) { return null; }
        default int effectMagnitude(long handle, String id, String arg) { return 0; }
        default void removeEffect(long handle, String id, String arg) { }
        default void modifyEffectBase(long handle, String id, String arg, int delta) { }
    }

    private final Callbacks callbacks;

    public MagicBindings() {
        this(new Callbacks() { });
    }

    public MagicBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // magicbindings.cpp:198-252 constants and stores @ f4bec41.
    // Ranges: components/esm/defs.hpp:27-29. Spell types: loadspel.hpp:25-30.
    // Enchant types: loadench.hpp:30-33.
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.table("RANGE", table -> {
            table.number("Self", 0);
            table.number("Touch", 1);
            table.number("Target", 2);
        });
        api.table("SPELL_TYPE", table -> {
            table.number("Spell", 0);
            table.number("Ability", 1);
            table.number("Blight", 2);
            table.number("Disease", 3);
            table.number("Curse", 4);
            table.number("Power", 5);
        });
        api.table("ENCHANTMENT_TYPE", table -> {
            table.number("CastOnce", 0);
            table.number("CastOnStrike", 1);
            table.number("CastOnUse", 2);
            table.number("ConstantEffect", 3);
        });
        api.table("EFFECT_TYPE", table -> {
            for (String[] pair : callbacks.effectTypes()) {
                table.string(pair[0], pair[1]);
            }
        });
        api.table("spells", spells -> {
            spells.function("record", args -> callbacks.spellRecord(args.string(1)));
            spells.function("records", args -> callbacks.spellRecords());
            spells.function("createRecordDraft", args -> callbacks.spellDraft(ObjectBindings.mapValue(args, 1)));
        });
        api.table("enchantments", enchantments -> {
            enchantments.function("record", args -> callbacks.enchantmentRecord(args.string(1)));
            enchantments.function("records", args -> callbacks.enchantmentRecords());
            enchantments.function("createRecordDraft",
                    args -> callbacks.enchantmentDraft(ObjectBindings.mapValue(args, 1)));
        });
        api.table("effects", effects -> {
            effects.function("record", args -> callbacks.effectRecord(args.string(1)));
            effects.function("records", args -> callbacks.effectRecords());
        });
        api.table("Actor", actor -> installActor(actor, callbacks));
    }

    // magicbindings.cpp:505-915 addActorMagicBindings @ f4bec41.
    private static void installActor(LuaBindings api, Callbacks callbacks) {
        api.function("spells", args -> callbacks.actorSpells(ObjectBindings.handleId(args, 1)));
        api.function("spellsAdd", args -> {
            long handle = requireMutableActor(callbacks, ObjectBindings.handleId(args, 1));
            callbacks.spellsAdd(handle, spellIdArg(args, 2));
            return null;
        });
        api.function("spellsRemove", args -> {
            long handle = requireMutableActor(callbacks, ObjectBindings.handleId(args, 1));
            callbacks.spellsRemove(handle, spellIdArg(args, 2));
            return null;
        });
        api.function("spellsClear", args -> {
            long handle = requireMutableActor(callbacks, ObjectBindings.handleId(args, 1));
            callbacks.spellsClear(handle);
            return null;
        });
        api.function("canUsePower", args -> {
            long handle = requireMutableActor(callbacks, ObjectBindings.handleId(args, 1));
            return callbacks.spellsCanUsePower(handle, spellIdArg(args, 2));
        });
        api.function("getSelectedSpell", args -> {
            long handle = ObjectBindings.handleId(args, 1);
            requireActor(callbacks, handle);
            return callbacks.selectedSpell(handle);
        });
        api.function("setSelectedSpell", args -> {
            long handle = ObjectBindings.handleId(args, 1);
            requireActor(callbacks, handle);
            String spellId = args.isNil(2) ? null : spellIdArg(args, 2);
            // magicbindings.cpp:554-555: only ST_Spell (0) and ST_Power (5) can be cast.
            if (spellId != null) {
                int type = callbacks.spellType(spellId);
                if (type != 0 && type != 5) {
                    throw new IllegalArgumentException("Ability or disease can not be casted: " + spellId);
                }
            }
            callbacks.setSelectedSpell(handle, spellId);
            return null;
        });
        api.function("clearSelectedSpell", args -> {
            long handle = ObjectBindings.handleId(args, 1);
            requireActor(callbacks, handle);
            callbacks.clearSelectedSpell(handle);
            return null;
        });
        installActiveSpells(api, callbacks);
        installActiveEffects(api, callbacks);
    }

    private static void requireActor(Callbacks callbacks, long handle) {
        if (!callbacks.isActor(handle)) {
            throw new IllegalArgumentException("Actor expected");
        }
    }

    // magicbindings.cpp:640,651,662,672 local-script spell restriction.
    private static long requireMutableActor(Callbacks callbacks, long handle) {
        if (callbacks.isLocal(handle)) {
            throw new IllegalArgumentException(
                    "Local scripts can modify only spells of the actor they are attached to.");
        }
        return handle;
    }

    // magicbindings.cpp:157-163 toSpellId: a record table gives its id, else a string.
    private static String spellIdArg(io.github.sosgames.engine.lua.LuaArgs args, int index) {
        String fromField = ObjectBindings.stringField(args, index, "id");
        return fromField != null ? fromField : args.string(index);
    }

    // magicbindings.cpp:371-382 applied-effects filter @ f4bec41.
    static List<Map<String, Object>> appliedEffects(List<Map<String, Object>> spells) {
        List<Map<String, Object>> result = new ArrayList<>(spells.size());
        for (Map<String, Object> spell : spells) {
            Map<String, Object> copy = new LinkedHashMap<>(spell);
            if (copy.get("effects") instanceof List<?> effects) {
                List<Object> kept = new ArrayList<>();
                for (Object effect : effects) {
                    if (effect instanceof Map<?, ?> map && Boolean.FALSE.equals(map.get("applied"))) {
                        continue;
                    }
                    kept.add(effect);
                }
                copy.put("effects", kept);
            }
            result.add(copy);
        }
        return result;
    }

    // magicbindings.cpp:699-800 activeSpells @ f4bec41.
    private static void installActiveSpells(LuaBindings api, Callbacks callbacks) {
        api.function("activeSpells", args -> appliedEffects(callbacks.activeSpells(ObjectBindings.handleId(args, 1))));
        api.function("isSpellActive", args -> callbacks.isSpellActive(
                ObjectBindings.handleId(args, 1), spellIdArg(args, 2)));
        api.function("removeActiveSpell", args -> {
            long handle = ObjectBindings.handleId(args, 1);
            // magicbindings.cpp:712-713.
            if (callbacks.isLocal(handle)) {
                throw new IllegalArgumentException(
                        "Local scripts can modify effect only on the actor they are attached to.");
            }
            callbacks.removeActiveSpell(handle, args.string(2));
            return null;
        });
        api.function("addActiveSpell", args -> {
            long handle = ObjectBindings.handleId(args, 1);
            if (callbacks.isLocal(handle)) {
                throw new IllegalArgumentException(
                        "Local scripts can modify effect only on the actor they are attached to.");
            }
            Map<String, Object> options = ObjectBindings.mapValue(args, 2);
            // magicbindings.cpp:747-750: effects must be a non-empty list.
            Object effects = options == null ? null : options.get("effects");
            if (!(effects instanceof List<?> list) || list.isEmpty()) {
                throw new IllegalArgumentException("Error:  Parameter 'effects': cannot be an empty list/table");
            }
            callbacks.addActiveSpell(handle, options);
            return null;
        });
    }

    // magicbindings.cpp:854-914 activeEffects get/remove/set/modify @ f4bec41.
    private static void installActiveEffects(LuaBindings api, Callbacks callbacks) {
        api.function("activeEffects", args -> callbacks.activeEffects(ObjectBindings.handleId(args, 1)));
        api.function("getEffect", args -> callbacks.effect(ObjectBindings.handleId(args, 1),
                args.string(2), args.isNil(3) ? null : args.string(3)));
        api.function("removeEffect", args -> {
            long handle = ObjectBindings.handleId(args, 1);
            if (!callbacks.isActor(handle)) {
                return null;
            }
            if (callbacks.isLocal(handle)) {
                throw new IllegalArgumentException(
                        "Local scripts can modify effect only on the actor they are attached to.");
            }
            callbacks.removeEffect(handle, args.string(2), args.isNil(3) ? null : args.string(3));
            return null;
        });
        api.function("setEffect", args -> {
            long handle = ObjectBindings.handleId(args, 1);
            if (!callbacks.isActor(handle)) {
                return null;
            }
            if (callbacks.isLocal(handle)) {
                throw new IllegalArgumentException(
                        "Local scripts can modify effect only on the actor they are attached to.");
            }
            int value = (int) args.number(2);
            String id = args.string(3);
            String effectArg = args.isNil(4) ? null : args.string(4);
            // magicbindings.cpp:899-900: set is modifyBase(value - currentMagnitude).
            int current = callbacks.effectMagnitude(handle, id, effectArg);
            callbacks.modifyEffectBase(handle, id, effectArg, value - current);
            return null;
        });
        api.function("modifyEffect", args -> {
            long handle = ObjectBindings.handleId(args, 1);
            if (!callbacks.isActor(handle)) {
                return null;
            }
            if (callbacks.isLocal(handle)) {
                throw new IllegalArgumentException(
                        "Local scripts can modify effect only on the actor they are attached to.");
            }
            callbacks.modifyEffectBase(handle, args.string(3), args.isNil(4) ? null : args.string(4),
                    (int) args.number(2));
            return null;
        });
    }
}

