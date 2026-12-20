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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Player extras (types/player.cpp @ f4bec41) over fake callbacks. */
class PlayerBindingsTest {
    private int counter;
    private final List<String> calls = new ArrayList<>();

    private final PlayerBindings.Callbacks fake = new PlayerBindings.Callbacks() {
        @Override public boolean isPlayer(long h) { return h == 1; }
        @Override public boolean isGlobalOrSelf(long h) { return h == 1; }
        @Override public boolean isGlobal(long h) { return h == 1; }
        @Override public List<Map<String, Object>> journalEntries(long h) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", "info1");
            entry.put("month", 0);
            return List.of(entry);
        }
        @Override public int crimeLevel(long h) { return 250; }
        @Override public void setCrimeLevel(long h, int amount) { calls.add("crime=" + amount); }
        @Override public void recordCrimeId(long h) { calls.add("recordCrimeId"); }
        @Override public double charGenState() { return -1; }
        @Override public boolean factionExists(String f) { return "guild fighters".equals(f); }
        @Override public boolean birthSignExists(String id) { return "the steed".equals(id); }
        @Override public void setBirthSign(long h, String id) { calls.add("sign=" + id); }
    };

    private List<Object> eval(String source) {
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new PlayerBindings(fake).register(host);
        return host.load("t" + (++counter) + ".lua", source).returns();
    }

    @Test
    void nonPlayerHandleThrows() {
        // player.cpp:116-120 verifyPlayer.
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("return openmw.player.journal({handle=2})"));
        assertTrue(ex.getMessage().contains("The argument must be a player!"), ex.getMessage());
    }

    @Test
    void journalMonthIsOneBased() {
        // Raw month 0 -> Lua month 0 + 1 = 1 (player.cpp:264).
        Object journal = eval("return openmw.player.journal({handle=1})").get(0);
        List<?> entries = (List<?>) ((Map<?, ?>) journal).get("entries");
        assertEquals(1L, ((Number) ((Map<?, ?>) entries.get(0)).get("month")).longValue());
    }

    @Test
    void clearingCrimeRecordsCrimeId() {
        // player.cpp:435-436: amount 0 also records.
        eval("openmw.player.setCrimeLevel({handle=1}, 0)");
        assertEquals(List.of("crime=0", "recordCrimeId"), calls);
        assertEquals(250L, ((Number) eval("return openmw.player.getCrimeLevel({handle=1})").get(0)).longValue());
    }

    @Test
    void birthSignChecksExistence() {
        // player.cpp:86-95: unknown id is an error; record table gives its id.
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.player.setBirthSign({handle=1}, 'nope')"));
        assertTrue(ex.getMessage().contains("Failed to find birth sign: nope"), ex.getMessage());
        eval("openmw.player.setBirthSign({handle=1}, {id='the steed'})");
        assertEquals(List.of("sign=the steed"), calls);
    }

    @Test
    void offenseTypeRangeIsZeroToFive() {
        // player.cpp:457-458 with OT_Pickpocket = 5 (mechanicsmanager.hpp:119-125).
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.player._runStandardCommitCrime({handle=1}, nil, 6, '')"));
        assertTrue(ex.getMessage().contains("Invalid offense type"), ex.getMessage());
        // Unknown faction with global player: player.cpp:460-463.
        LuaScriptException faction = assertThrows(LuaScriptException.class,
                () -> eval("openmw.player._runStandardCommitCrime({handle=1}, nil, 0, 'nope')"));
        assertTrue(faction.getMessage().contains("Faction does not exist"), faction.getMessage());
    }

    @Test
    void charGenFinishedWhenStateIsMinusOne() {
        // player.cpp:438-440: fake returns -1.
        assertEquals(true, eval("return openmw.player.isCharGenFinished({handle=1})").get(0));
        assertEquals(5L, ((Number) eval("return openmw.player.OFFENSE_TYPE.Pickpocket").get(0)).longValue());
    }

    @Test
    void defaultsRejectNonPlayer() {
        // Default-backed: isPlayer false, so journal throws.
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new PlayerBindings().register(host);
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> host.load("d1.lua", "return openmw.player.journal({handle=1})"));
        assertTrue(ex.getMessage().contains("a player"), ex.getMessage());
        assertEquals(false, host.load("d2.lua", "return openmw.player.isCharGenFinished({handle=1})")
                .returns().get(0));
    }
}
