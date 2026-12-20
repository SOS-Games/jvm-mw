package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;
import io.github.sosgames.engine.lua.LuaScriptException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Object handle table (objectbindings.cpp @ f4bec41) over fake callbacks. */
class ObjectBindingsTest {
    private int counter;

    private final List<String> calls = new ArrayList<>();
    private final ObjectBindings.Callbacks fake = new ObjectBindings.Callbacks() {
        @Override public String objectId(long h) { return "obj-" + h; }
        @Override public String recordId(long h) { return "iron candle"; }
        @Override public boolean isValid(long h) { return h == 7; }
        @Override public double[] position(long h) { return new double[]{1, 2, 3}; }
        @Override public int count(long h) { return h == 5 ? 3 : 0; }
        @Override public int rawCount(long h) { return h == 5 ? -3 : 0; }
        @Override public boolean isRemoved(long h) { return h == 9; }
        @Override public Long ownerFactionRank(long h) { return 2L; }
        @Override public void setOwnerFactionRank(long h, long rank) { calls.add("rank=" + rank); }
        @Override public void removeObject(long h, int n) { calls.add("remove=" + n); }
        @Override public void setEnabled(long h, boolean e) { calls.add("enabled=" + e); }
        @Override public boolean scriptKnown(String p) { return p.equals("custom.lua"); }
        @Override public boolean scriptCustom(String p) { return p.equals("custom.lua"); }
        @Override public boolean hasScript(long h, String p) { return p.equals("custom.lua"); }
        @Override public void teleport(long h, Object cell, double[] pos, Object rot, boolean g) {
            calls.add("teleport:" + pos.length + ":" + g + ":" + rot);
        }
        @Override public Map<String, Object> inventoryFind(long h, String id) {
            return Map.of("handle", 42L, "recordId", id);
        }
    };

    private List<Object> eval(String source) {
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new ObjectBindings(fake).register(host);
        return host.load("t" + (++counter) + ".lua", source).returns();
    }

    @Test
    void gettersReadThroughHandle() {
        // Record id and validity come straight from the callback for handle 7.
        assertEquals("iron candle", eval("return openmw.objects.recordId({handle=7})").get(0));
        assertEquals(true, eval("return openmw.objects.isValid({handle=7})").get(0));
        // Position is a 3-element list: 1 + 2 + 3 = 6.
        assertEquals(6L, ((Number) eval(
                "local p = openmw.objects.position({handle=7}) return p[1] + p[2] + p[3]").get(0)).longValue());
    }

    @Test
    void factionRankUsesLuaIndexPlusOne() {
        // Raw rank 2 -> Lua value 2 + 1 = 3 (objectbindings.cpp:266 toLuaIndex).
        assertEquals(3L, ((Number) eval("return openmw.objects.getOwnerFactionRank({handle=7})").get(0)).longValue());
        // Lua passes 5 -> fromLuaIndex(5) = 5 - 1 = 4, clamped at 0 below (line 271).
        eval("openmw.objects.setOwnerFactionRank({handle=7}, 5)");
        assertEquals(List.of("rank=4"), calls);
    }

    @Test
    void removeValidatesAgainstAbsoluteRawCount() {
        // rawCount is -3, so currentCount = abs(-3) = 3 (objectbindings.cpp:444-450).
        eval("openmw.objects.remove({handle=5})");
        assertEquals(List.of("remove=3"), calls);
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.objects.remove({handle=5}, 4)"));
        assertTrue(ex.getMessage().contains("Can't remove 4 of 3 items"), ex.getMessage());
    }

    @Test
    void enableRemovedObjectThrows() {
        // objectbindings.cpp:367-368.
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.objects.setEnabled({handle=9}, true)"));
        assertTrue(ex.getMessage().contains("Object is removed"), ex.getMessage());
        eval("openmw.objects.setEnabled({handle=7}, true)");
        assertTrue(calls.contains("enabled=true"));
    }

    @Test
    void teleportChecksCountAndParsesOptions() {
        // Handle 7 has count 0 in the fake: objectbindings.cpp:515-516.
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.objects.teleport({handle=7}, 'cell', {1,2,3})"));
        assertTrue(ex.getMessage().contains("already in the process of teleporting"), ex.getMessage());
        // Handle 5 has count 3; onGround option passes through.
        eval("openmw.objects.teleport({handle=5}, 'cell', {1,2,3}, {onGround=true})");
        assertTrue(calls.get(calls.size() - 1).startsWith("teleport:3:true"), calls.toString());
    }

    @Test
    void scriptChecksMirrorOpenMwErrors() {
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.objects.addScript({handle=7}, 'nope.lua')"));
        assertTrue(ex.getMessage().contains("Unknown script: nope.lua"), ex.getMessage());
        assertEquals(true, eval("return openmw.objects.hasScript({handle=7}, 'custom.lua')").get(0));
        // Unknown script in hasScript is false, not an error (objectbindings.cpp:419-420).
        assertEquals(false, eval("return openmw.objects.hasScript({handle=7}, 'nope.lua')").get(0));
    }

    @Test
    void inventoryFindReturnsHandleMap() {
        Object found = eval("return openmw.objects.inventory.find({handle=7}, 'iron candle')").get(0);
        assertEquals("iron candle", ((Map<?, ?>) found).get("recordId"));
        assertEquals(42L, ((Number) ((Map<?, ?>) found).get("handle")).longValue());
    }

    @Test
    void defaultsAreEmptyResults() {
        // No callbacks wired: every default-backed method returns zero/false/nil.
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new ObjectBindings().register(host);
        assertEquals("", host.load("d1.lua", "return openmw.objects.recordId({handle=1})").returns().get(0));
        assertEquals(false, host.load("d2.lua", "return openmw.objects.isValid({handle=1})").returns().get(0));
        assertNull(host.load("d3.lua", "return openmw.objects.cell({handle=1})").returns().get(0));
    }
}
