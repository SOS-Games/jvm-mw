package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Save v13 Lua state tail: nested plain data written by
 * LuaGameHost.saveAll round-trips through SaveFormat.
 */
class LuaStateSaveTest {

    private static SaveFormat.Header header(String description) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName("Test Hero")
                .playerLevel(3)
                .build();
    }

    @Test
    void luaStateRoundTrips() throws IOException {
        Map<String, Object> local = new LinkedHashMap<>();
        local.put("count", 7L);
        local.put("rate", 2.5);
        local.put("name", "mudcrab");
        local.put("flags", List.of(true, false));
        local.put("nested", Map.of("deep", List.of(1L, 2L)));
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("global", Map.of("mod.lua", local));
        state.put("local", Map.of("player", Map.of("p.lua", "saved-text")));
        SaveSnapshot snapshot = SaveSnapshot.builder(header("Lua"))
                .usedBooks(new ArrayList<>(List.of("bookx")))
                .luaState(state)
                .build();
        byte[] bytes = SaveFormat.serialize(snapshot);
        assertEquals(15, bytes[7]);
        SaveSnapshot loaded = SaveFormat.deserialize(bytes);
        assertEquals(state, loaded.luaState());
        assertEquals(List.of("bookx"), loaded.usedBooks());
    }

    @Test
    void emptyLuaStateReadsBackEmpty() throws IOException {
        SaveSnapshot loaded = SaveFormat.deserialize(
                SaveFormat.serialize(SaveSnapshot.builder(header("Empty")).build()));
        assertTrue(loaded.luaState().isEmpty());
    }
}
