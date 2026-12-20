package io.github.jvmmw.mwscript;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.jvmmw.actor.PlayerIdentity;
import io.github.jvmmw.actor.PlayerStats;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFaction;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmNpc;

/**
 * Batch-next10 slice 3: AppWorld faction/rank name answers.
 *
 * <p>Upstream anchors @ f4bec41: apps/openmw/mwscript/interpretercontext.cpp
 * :302-316 (getNPCFaction, "%" fallback), :318-341 (getNPCRank guard
 * 0..9), :363-393 (getPCRank: not-a-member reads rank 0), :395-426
 * (getPCNextRank); apps/openmw/mwmechanics/npcstats.cpp:91-98
 * (absent rank reads -1). Fixtures are plain-field records copied
 * from AppWorldTest's shape (unmodified). Limitation: a missing
 * FACT record yields null here, where upstream's
 * {@code find()} throws; the context turns null into "%".
 */
class AppWorldFactionTest {

    private static final class Fixture {
        final EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        final PlayerStats stats = new PlayerStats();
        final AppWorld world;

        Fixture() {
            EsmFaction faction = new EsmFaction();
            faction.id = "Fighters Guild";
            faction.name = "Fighters Guild";
            faction.ranks[0] = "Recruit";
            faction.ranks[1] = "Associate";
            faction.ranks[2] = "Defender";
            cell.factions = Map.of("fighters guild", faction);
            EsmNpc npc = new EsmNpc();
            npc.id = "guildmaster";
            npc.factionId = "Fighters Guild";
            npc.rank = 1;
            cell.npcs = Map.of("guildmaster", npc);
            world = new AppWorld(() -> cell, new PlayerIdentity(), null,
                () -> cell.factions, () -> stats);
        }

        CellRef ptrTo(String npcId) {
            CellRef ref = new CellRef();
            ref.refId = npcId;
            cell.refs.add(ref);
            return ref;
        }
    }

    @Test
    void npcFactionAndRankNames() {
        Fixture f = new Fixture();
        CellRef ptr = f.ptrTo("guildmaster");
        assertEquals("Fighters Guild", f.world.getNPCFaction(ptr));
        assertEquals("Associate", f.world.getNPCRank(ptr));
    }

    @Test
    void npcRankGuards() {
        Fixture f = new Fixture();
        CellRef ptr = f.ptrTo("guildmaster");
        EsmNpc npc = f.cell.npcs.get("guildmaster");
        npc.rank = -1;
        assertNull(f.world.getNPCRank(ptr));
        npc.rank = 10;
        assertNull(f.world.getNPCRank(ptr));
        npc.rank = 9;
        assertEquals("", f.world.getNPCRank(ptr));
    }

    @Test
    void noFactionNpcAnswersNull() {
        Fixture f = new Fixture();
        EsmNpc loner = new EsmNpc();
        loner.id = "loner";
        f.cell.npcs = Map.of("loner", loner);
        CellRef ptr = f.ptrTo("loner");
        assertNull(f.world.getNPCFaction(ptr));
        assertNull(f.world.getNPCRank(ptr));
        assertNull(f.world.getPCRank(ptr));
        assertNull(f.world.getPCNextRank(ptr));
    }

    @Test
    void pcRankAbsentRemapsToZeroAndNextIsOne() {
        Fixture f = new Fixture();
        CellRef ptr = f.ptrTo("guildmaster");
        // Not a member: getPCRank reads rank 0; getPCNextRank bumps
        // the absent -1 to 0 as well (interpretercontext.cpp:395-426).
        assertEquals("Recruit", f.world.getPCRank(ptr));
        assertEquals("Recruit", f.world.getPCNextRank(ptr));
        f.stats.joinFaction("Fighters Guild");
        f.stats.setFactionRank("Fighters Guild", 2, r -> true);
        assertEquals("Defender", f.world.getPCRank(ptr));
        assertEquals("", f.world.getPCNextRank(ptr));
    }

    @Test
    void pcNextRankCapsAtNine() {
        Fixture f = new Fixture();
        CellRef ptr = f.ptrTo("guildmaster");
        EsmFaction faction = f.cell.factions.get("fighters guild");
        faction.ranks[9] = "Master";
        f.stats.joinFaction("Fighters Guild");
        f.stats.restoreFactionRanks(Map.of("fighters guild", 9));
        assertEquals("Master", f.world.getPCRank(ptr));
        assertEquals("Master", f.world.getPCNextRank(ptr));
    }

    @Test
    void nullSuppliersKeepOldNullAnswers() {
        Fixture f = new Fixture();
        CellRef ptr = f.ptrTo("guildmaster");
        AppWorld bare = new AppWorld(() -> f.cell, new PlayerIdentity(), null);
        // Faction name falls back to the record id without a FACT map.
        assertEquals("Fighters Guild", bare.getNPCFaction(ptr));
        assertNull(bare.getNPCRank(ptr));
        assertNull(bare.getPCRank(ptr));
        assertNull(bare.getPCNextRank(ptr));
    }
}
