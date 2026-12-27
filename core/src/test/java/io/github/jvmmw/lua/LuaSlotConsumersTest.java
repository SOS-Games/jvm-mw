package io.github.jvmmw.lua;

import io.github.jvmmw.esm.ItemRefNum;
import io.github.sosgames.engine.lua.LuaOutput;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BC slot consumers: {@code LuaGameHost.loadAll} applies the
 * {@code _simulationTime} slot to the registered clock setter and
 * seeds the registered last-generated-ref seeder (upstream
 * {@code luamanagerimp.cpp:748-754 @ f4bec41}); {@code saveAll}
 * re-emits live-or-held slots and emits nothing when absent (the
 * pre-slot {@code global}/{@code local} shape). Fail-open per slot.
 */
class LuaSlotConsumersTest {

    private static LuaGameHost hostWithNoPackages() {
        LuaGameHost game = new LuaGameHost(List.of());
        game.setOutput(LuaOutput.discard());
        game.init();
        return game;
    }

    private static Map<String, Object> stateWithSlots(Object simTime, Object ref) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("global", Map.of());
        state.put("local", Map.of());
        if (simTime != null) {
            state.put(LuaGameHost.KEY_SIMULATION_TIME, simTime);
        }
        if (ref != null) {
            state.put(LuaGameHost.KEY_LAST_GENERATED_REF, ref);
        }
        return state;
    }

    @Test
    void loadAllAppliesSimTimeAndSeedsRef() {
        LuaGameHost game = hostWithNoPackages();
        List<Double> applied = new ArrayList<>();
        AtomicReference<ItemRefNum> seeded = new AtomicReference<>();
        game.setSimulationTimeSetter(applied::add);
        game.setLastGeneratedRefSeeder(seeded::set);

        game.loadAll(stateWithSlots(123.5, Map.of("index", 42L, "contentFile", -1L)));

        assertEquals(List.of(123.5), applied);
        assertEquals(new ItemRefNum(42, -1), seeded.get());

        Map<String, Object> saved = game.saveAll();
        assertEquals(123.5, saved.get(LuaGameHost.KEY_SIMULATION_TIME));
        assertEquals(Map.of("index", 42L, "contentFile", -1L),
            saved.get(LuaGameHost.KEY_LAST_GENERATED_REF));
        game.dispose();
    }

    @Test
    void saveAllRoundTripsHeldSlotsWithoutSeamsAndAbsentIsByteIdenticalShape() {
        LuaGameHost game = hostWithNoPackages();
        // Absent: exactly the pre-slot shape, no slot keys.
        Map<String, Object> plain = game.saveAll();
        assertEquals(Set.of("global", "local"), plain.keySet());

        // No setter/seeder wired: slots are still held and re-emitted,
        // so converted (.omwsave) slots survive a native re-save.
        game.loadAll(stateWithSlots(9.25, Map.of("index", 7L, "contentFile", -3L)));
        Map<String, Object> saved = game.saveAll();
        assertEquals(9.25, saved.get(LuaGameHost.KEY_SIMULATION_TIME));
        assertEquals(Map.of("index", 7L, "contentFile", -3L),
            saved.get(LuaGameHost.KEY_LAST_GENERATED_REF));

        // A later slot-less restore clears the held values.
        game.loadAll(Map.of("global", Map.of(), "local", Map.of()));
        assertEquals(Set.of("global", "local"), game.saveAll().keySet());
        game.dispose();
    }

    @Test
    void liveSuppliersWinOverHeldSlots() {
        LuaGameHost game = hostWithNoPackages();
        game.setSimulationTimeSupplier(() -> 999.5);
        game.setLastGeneratedRefSupplier(() -> new ItemRefNum(7, -2));
        game.loadAll(stateWithSlots(1.0, Map.of("index", 42L, "contentFile", -1L)));

        Map<String, Object> saved = game.saveAll();
        assertEquals(999.5, saved.get(LuaGameHost.KEY_SIMULATION_TIME));
        assertEquals(Map.of("index", 7L, "contentFile", -2L),
            saved.get(LuaGameHost.KEY_LAST_GENERATED_REF));
        game.dispose();
    }

    @Test
    void contentFileRefIsRefusedButSimSlotStillApplies() {
        LuaGameHost game = hostWithNoPackages();
        List<Double> applied = new ArrayList<>();
        AtomicReference<ItemRefNum> seeded = new AtomicReference<>();
        game.setSimulationTimeSetter(applied::add);
        game.setLastGeneratedRefSeeder(seeded::set);

        // contentFile >= 0: upstream throws (luamanagerimp.cpp:752-753);
        // here it fails open per slot (luamanagerimp.cpp:752-754 @ f4bec41).
        game.loadAll(stateWithSlots(5.0, Map.of("index", 5L, "contentFile", 0L)));

        assertEquals(List.of(5.0), applied);
        assertNull(seeded.get());
        Map<String, Object> saved = game.saveAll();
        assertEquals(5.0, saved.get(LuaGameHost.KEY_SIMULATION_TIME));
        assertFalse(saved.containsKey(LuaGameHost.KEY_LAST_GENERATED_REF));
        game.dispose();
    }

    @Test
    void malformedSlotsFailOpenPerSlot() {
        LuaGameHost game = hostWithNoPackages();
        List<Double> applied = new ArrayList<>();
        AtomicReference<ItemRefNum> seeded = new AtomicReference<>();
        game.setSimulationTimeSetter(applied::add);
        game.setLastGeneratedRefSeeder(seeded::set);

        game.loadAll(stateWithSlots("soon", Map.of("index", 42L, "contentFile", -1L)));
        assertTrue(applied.isEmpty());
        assertEquals(new ItemRefNum(42, -1), seeded.get());
        Map<String, Object> saved = game.saveAll();
        assertFalse(saved.containsKey(LuaGameHost.KEY_SIMULATION_TIME));
        assertTrue(saved.containsKey(LuaGameHost.KEY_LAST_GENERATED_REF));

        // Non-finite sim time and a fractional ref index: both absent.
        applied.clear();
        seeded.set(null);
        game.loadAll(stateWithSlots(Double.NaN, Map.of("index", 1.5, "contentFile", -1L)));
        assertTrue(applied.isEmpty());
        assertNull(seeded.get());
        assertEquals(Set.of("global", "local"), game.saveAll().keySet());
        game.dispose();
    }

    @Test
    void throwingSeamsDoNotBreakLoadOrSave() {
        LuaGameHost game = hostWithNoPackages();
        game.setSimulationTimeSetter(t -> {
            throw new IllegalStateException("boom");
        });
        game.setLastGeneratedRefSeeder(r -> {
            throw new IllegalStateException("boom");
        });
        game.setSimulationTimeSupplier(() -> {
            throw new IllegalStateException("boom");
        });
        game.setLastGeneratedRefSupplier(() -> {
            throw new IllegalStateException("boom");
        });

        game.loadAll(stateWithSlots(3.0, Map.of("index", 2L, "contentFile", -1L)));
        // Held slots still emit despite every seam throwing.
        Map<String, Object> saved = game.saveAll();
        assertEquals(3.0, saved.get(LuaGameHost.KEY_SIMULATION_TIME));
        assertEquals(Map.of("index", 2L, "contentFile", -1L),
            saved.get(LuaGameHost.KEY_LAST_GENERATED_REF));
        game.dispose();
    }

    @Test
    void coreSeamSetterDelegation() {
        List<Double> applied = new ArrayList<>();
        CoreBindings.CoreSeam fake = new CoreBindings.CoreSeam() {
            @Override
            public void setSimulationTime(double seconds) {
                applied.add(seconds);
            }
        };
        new CoreBindings(fake).setSimulationTime(44.5);
        // withSettingsStore wrapper must not swallow the setter.
        CoreBindings.withSettingsStore(null, fake).setSimulationTime(45.5);
        assertEquals(List.of(44.5, 45.5), applied);
        // Default seam ignores the setter (fail-open, no throw).
        new CoreBindings().setSimulationTime(1.0);
    }
}
