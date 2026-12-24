package io.github.jvmmw.lua;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LuaStageStatsTest {
    @Test
    void configFlagsAndStageCounts() {
        LuaScriptsConfig config = LuaScriptsConfig.parseAll(List.of(
                "GLOBAL: scripts/global.lua",
                "PLAYER: scripts/player.lua",
                "MENU: scripts/menu.lua",
                "LOAD: scripts/load.lua",
                "NPC: scripts/local.lua",
                "CUSTOM CONTAINER: scripts/custom.lua"));
        LuaStageStats stats = new LuaStageStats();
        stats.noteConfig(config, 2_500_000L);

        LuaStageStats.Snapshot snapshot = stats.snapshot(1);
        assertEquals(2, snapshot.configMs());
        assertEquals(1L, snapshot.configByFlag().get("GLOBAL"));
        assertEquals(1L, snapshot.configByFlag().get("CUSTOM"));
        assertEquals(2L, snapshot.configByFlag().get("TYPED"));

        stats.noteLoaded(LuaRuntimeContext.Kind.GLOBAL, "scripts/global.lua");
        stats.noteLoaded(LuaRuntimeContext.Kind.LOCAL, "scripts/local.lua");
        stats.noteLoaded(LuaRuntimeContext.Kind.LOCAL, "scripts/local.lua");
        stats.noteLoaded(LuaRuntimeContext.Kind.LOCAL, "scripts/custom.lua");
        stats.noteLocalType("NPC", 2);
        stats.noteLocalType("CONTAINER", 1);
        stats.noteRequire("scripts/helper.lua", 1_000_000L);
        stats.noteRequire("scripts/helper.lua", 500_000L);
        stats.noteObjectActive("obj-a");

        snapshot = stats.snapshot(2);
        assertEquals(1, snapshot.stages().get("GLOBAL").instances());
        assertEquals(3, snapshot.stages().get("LOCAL").instances());
        assertEquals(2, snapshot.stages().get("LOCAL").uniquePaths());
        assertEquals(Map.of("NPC", 2L, "CONTAINER", 1L), snapshot.localByType());
        assertEquals(2, snapshot.requireReads());
        assertEquals(1, snapshot.requireUniquePaths());
        assertEquals(1_500_000L, snapshot.requireReadNs());
        assertEquals(1, snapshot.activeLocalObjects());
        assertEquals(1, snapshot.inactiveLocalObjects());
    }
}
