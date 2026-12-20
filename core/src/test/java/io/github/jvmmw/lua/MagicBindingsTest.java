package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;
import io.github.sosgames.engine.lua.LuaScriptException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Magic table (magicbindings.cpp @ f4bec41) over fake callbacks. */
class MagicBindingsTest {
    private int counter;
    private final List<String> calls = new ArrayList<>();

    private final MagicBindings.Callbacks fake = new MagicBindings.Callbacks() {
        @Override public List<String[]> effectTypes() {
            return List.of(new String[]{"FireDamage", "fire_damage"},
                    new String[]{"RestoreHealth", "restore_health"});
        }
        @Override public Map<String, Object> spellRecord(String id) {
            return Map.of("id", id, "name", "Fireball");
        }
        @Override public boolean isActor(long h) { return h == 1; }
        @Override public boolean isLocal(long h) { return h == 2; }
        @Override public int spellType(String id) { return "power".equals(id) ? 5 : 1; }
        @Override public void setSelectedSpell(long h, String id) { calls.add("select=" + id); }
        @Override public List<Map<String, Object>> activeSpells(long h) {
            Map<String, Object> effectA = new LinkedHashMap<>(Map.of("id", "fire_damage", "applied", true));
            Map<String, Object> effectB = new LinkedHashMap<>(Map.of("id", "frost_damage", "applied", false));
            return List.of(Map.of("id", "spell1", "effects", List.of(effectA, effectB)));
        }
        @Override public int effectMagnitude(long h, String id, String arg) { return 30; }
        @Override public void modifyEffectBase(long h, String id, String arg, int delta) {
            calls.add("delta=" + delta);
        }
    };

    private List<Object> eval(String source) {
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new MagicBindings(fake).register(host);
        return host.load("t" + (++counter) + ".lua", source).returns();
    }

    @Test
    void constantsAndEffectTypeTable() {
        // defs.hpp:27-29 RT_Self=0, RT_Target=2; loadspel.hpp ST_Power=5.
        assertEquals(2L, ((Number) eval("return openmw.magic.RANGE.Target").get(0)).longValue());
        assertEquals(5L, ((Number) eval("return openmw.magic.SPELL_TYPE.Power").get(0)).longValue());
        // EFFECT_TYPE maps effect name to ref-id text (magicbindings.cpp:231-235).
        assertEquals("fire_damage", eval("return openmw.magic.EFFECT_TYPE.FireDamage").get(0));
    }

    @Test
    void spellStoreRecordLookup() {
        Object spell = eval("return openmw.magic.spells.record('fireball')").get(0);
        assertEquals("Fireball", ((Map<?, ?>) spell).get("name"));
    }

    @Test
    void abilityCannotBeSelected() {
        // magicbindings.cpp:554-555: only ST_Spell (0) and ST_Power (5) pass.
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.magic.Actor.setSelectedSpell({handle=1}, 'ability1')"));
        assertTrue(ex.getMessage().contains("Ability or disease can not be casted"), ex.getMessage());
        eval("openmw.magic.Actor.setSelectedSpell({handle=1}, 'power')");
        assertEquals(List.of("select=power"), calls);
        // Actor check (547-548) comes first for non-actors.
        LuaScriptException npc = assertThrows(LuaScriptException.class,
                () -> eval("openmw.magic.Actor.setSelectedSpell({handle=9}, 'power')"));
        assertTrue(npc.getMessage().contains("Actor expected"), npc.getMessage());
    }

    @Test
    void localActorCannotModifySpells() {
        // magicbindings.cpp:640 local restriction.
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.magic.Actor.spellsAdd({handle=2}, 'fireball')"));
        assertTrue(ex.getMessage().contains("Local scripts can modify only spells"), ex.getMessage());
    }

    @Test
    void unappliedEffectsAreDropped() {
        // magicbindings.cpp:377-378 keeps only Flag_Applied effects: 2 - 1 = 1 left.
        Object spells = eval("return openmw.magic.Actor.activeSpells({handle=1})").get(0);
        List<?> effects = (List<?>) ((Map<?, ?>) ((List<?>) spells).get(0)).get("effects");
        assertEquals(1, effects.size());
        assertEquals("fire_damage", ((Map<?, ?>) effects.get(0)).get("id"));
    }

    @Test
    void setEffectIsModifyByDelta() {
        // magicbindings.cpp:899-900: set 50 with current 30 -> delta 50 - 30 = 20.
        eval("openmw.magic.Actor.setEffect({handle=1}, 50, 'fire_damage')");
        assertEquals(List.of("delta=20"), calls);
    }

    @Test
    void defaultsReturnEmptyStores() {
        // Default-backed: no records, no effect types, not an actor.
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new MagicBindings().register(host);
        assertNull(host.load("d1.lua", "return openmw.magic.spells.record('x')").returns().get(0));
        assertNull(host.load("d2.lua", "return openmw.magic.EFFECT_TYPE.FireDamage").returns().get(0));
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> host.load("d3.lua", "openmw.magic.Actor.getSelectedSpell({handle=1})"));
        assertTrue(ex.getMessage().contains("Actor expected"), ex.getMessage());
    }
}
