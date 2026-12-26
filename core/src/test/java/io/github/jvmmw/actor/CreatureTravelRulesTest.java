package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmNpc;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Carrier travel gates and destination normalization (dialogue.cpp:588-590, travelwindow.cpp:126-156 @ f4bec41). */
class CreatureTravelRulesTest {

    private static EsmNpc.TransportDest npcDest(float x, float y, float z, String cellName) {
        EsmNpc.TransportDest dest = new EsmNpc.TransportDest();
        dest.pos[0] = x;
        dest.pos[1] = y;
        dest.pos[2] = z;
        dest.rot[2] = 1.5f;
        dest.cellName = cellName;
        return dest;
    }

    private static EsmCreature.TransportDest creatureDest(float x, float y, float z, String cellName) {
        EsmCreature.TransportDest dest = new EsmCreature.TransportDest();
        dest.pos[0] = x;
        dest.pos[1] = y;
        dest.pos[2] = z;
        dest.rot[2] = 1.5f;
        dest.cellName = cellName;
        return dest;
    }

    // dialogue.cpp:588 @ f4bec41: NPC transport non-empty offers Travel.
    @Test
    void npcWithTransportOffersTravel() {
        EsmNpc npc = new EsmNpc();
        npc.transport.add(npcDest(8192f, -1f, 100f, ""));
        npc.transport.add(npcDest(0f, 16384f, 0f, "Vivec, Arena Holding Cell"));

        assertTrue(CreatureTravelRules.canOfferTravel(npc));
        assertEquals(CreatureTravelRules.Refusal.NONE, CreatureTravelRules.refusalFor(npc));

        Set<String> known = Set.of("vivec, arena holding cell");
        assertTrue(CreatureTravelRules.canOfferTravel(npc, known));
        assertEquals(CreatureTravelRules.Refusal.NONE, CreatureTravelRules.refusalFor(npc, known));

        List<CreatureTravelRules.NormalizedDest> rows = CreatureTravelRules.normalize(npc, known);
        assertEquals(2, rows.size());
        // Unnamed row: exterior destination at its grid cell.
        assertFalse(rows.get(0).namedCell());
        assertEquals("", rows.get(0).cellName());
        assertArrayEquals(new float[]{8192f, -1f, 100f}, rows.get(0).pos());
        assertEquals(1, rows.get(0).gridX());
        assertEquals(-1, rows.get(0).gridY());
        assertEquals("0", rows.get(0).screenId(0));
        // Named row: interior destination, file order preserved.
        assertTrue(rows.get(1).namedCell());
        assertEquals("Vivec, Arena Holding Cell", rows.get(1).cellName());
        assertArrayEquals(new float[]{0f, 0f, 1.5f}, rows.get(1).rot(), 0f);
        assertEquals(0, rows.get(1).gridX());
        assertEquals(2, rows.get(1).gridY());
        assertEquals("1", rows.get(1).screenId(1));

        // Defensive copies: mutating the source afterwards cannot move the row.
        npc.transport.get(0).pos[0] = -99999f;
        assertEquals(8192f, rows.get(0).pos()[0]);
    }

    @Test
    void npcWithoutTransportRefuses() {
        EsmNpc npc = new EsmNpc();
        assertFalse(CreatureTravelRules.canOfferTravel(npc));
        assertEquals(CreatureTravelRules.Refusal.EMPTY_TRANSPORT, CreatureTravelRules.refusalFor(npc));
        assertEquals(CreatureTravelRules.Refusal.EMPTY_TRANSPORT,
            CreatureTravelRules.refusalFor(npc, Set.of("vivec, arena holding cell")));
        assertTrue(CreatureTravelRules.normalize(npc).isEmpty());
        assertFalse(CreatureTravelRules.canOfferTravel((EsmNpc) null));
        assertEquals(CreatureTravelRules.Refusal.NO_ACTOR, CreatureTravelRules.refusalFor((EsmNpc) null));
        assertEquals(CreatureTravelRules.Refusal.NO_ACTOR,
            CreatureTravelRules.refusalFor((EsmNpc) null, Set.of()));
    }

    // dialogue.cpp:589-590 + travelwindow.cpp:129-130 @ f4bec41:
    // CREA transport non-empty offers and populates Travel.
    @Test
    void creatureWithDestinationsOffersTravel() {
        EsmCreature strider = new EsmCreature();
        strider.id = "silt strider";
        strider.transport.add(creatureDest(24576f, -8192f, 200f, ""));
        strider.transport.add(creatureDest(0f, 0f, 0f, "Ald'ruhn, Guild of Mages"));

        assertTrue(CreatureTravelRules.canOfferTravel(strider));
        assertEquals(CreatureTravelRules.Refusal.NONE, CreatureTravelRules.refusalFor(strider));

        Set<String> known = Set.of("ald'ruhn, guild of mages");
        assertTrue(CreatureTravelRules.canOfferTravel(strider, known));
        assertEquals(CreatureTravelRules.Refusal.NONE, CreatureTravelRules.refusalFor(strider, known));

        List<CreatureTravelRules.NormalizedDest> rows = CreatureTravelRules.normalize(strider, known);
        assertEquals(2, rows.size());
        assertEquals(3, rows.get(0).gridX());
        assertEquals(-1, rows.get(0).gridY());
        assertFalse(rows.get(0).namedCell());
        assertTrue(rows.get(1).namedCell());
        assertEquals("Ald'ruhn, Guild of Mages", rows.get(1).cellName());
        assertArrayEquals(new float[]{24576f, -8192f, 200f}, rows.get(0).pos());
    }

    @Test
    void creatureWithoutTransportRefuses() {
        EsmCreature guar = new EsmCreature();
        assertFalse(CreatureTravelRules.canOfferTravel(guar));
        assertEquals(CreatureTravelRules.Refusal.EMPTY_TRANSPORT, CreatureTravelRules.refusalFor(guar));
        assertEquals(CreatureTravelRules.Refusal.EMPTY_TRANSPORT,
            CreatureTravelRules.refusalFor(guar, Set.of()));
        assertTrue(CreatureTravelRules.normalize(guar, Set.of()).isEmpty());
        assertFalse(CreatureTravelRules.canOfferTravel((EsmCreature) null));
        assertEquals(CreatureTravelRules.Refusal.NO_ACTOR,
            CreatureTravelRules.refusalFor((EsmCreature) null));
    }

    // travelwindow.cpp:139-144 @ f4bec41: empty cell name is the
    // exterior destination at the position, not a refusal. Blank
    // (whitespace-only/null) names normalize to that same unnamed
    // row; a null list entry drops without dropping its neighbours.
    @Test
    void emptyAndBlankDestinationsStayExteriorAndNullEntriesDrop() {
        EsmCreature carrier = new EsmCreature();
        carrier.transport.add(creatureDest(0f, 0f, 0f, ""));
        carrier.transport.add(creatureDest(8192f, 0f, 0f, "   "));
        carrier.transport.add(creatureDest(16384f, 0f, 0f, null));
        carrier.transport.add(null);

        assertTrue(CreatureTravelRules.canOfferTravel(carrier));
        List<CreatureTravelRules.NormalizedDest> rows = CreatureTravelRules.normalize(carrier, Set.of());
        assertEquals(3, rows.size());
        for (CreatureTravelRules.NormalizedDest row : rows) {
            assertFalse(row.namedCell());
            assertEquals("", row.cellName());
        }
        assertEquals(0, rows.get(0).gridX());
        assertEquals(1, rows.get(1).gridX());
        assertEquals(2, rows.get(2).gridX());
        assertEquals(CreatureTravelRules.Refusal.NONE,
            CreatureTravelRules.refusalFor(carrier, Set.of()));
    }

    // travelwindow.cpp:147-152 @ f4bec41: named destinations naming
    // unknown cells drop. The dialogue gate still offers Travel on
    // the raw list; the window-level refusal names the empty result.
    @Test
    void unknownInteriorDestinationsDropAtWindowLevelOnly() {
        EsmNpc guildGuide = new EsmNpc();
        guildGuide.transport.add(npcDest(0f, 0f, 0f, "No Such Cell"));

        assertTrue(CreatureTravelRules.canOfferTravel(guildGuide));
        assertEquals(CreatureTravelRules.Refusal.NONE, CreatureTravelRules.refusalFor(guildGuide));

        // Unfiltered normalization keeps the row; filtered drops it.
        assertEquals(1, CreatureTravelRules.normalize(guildGuide).size());
        assertTrue(CreatureTravelRules.normalize(guildGuide, Set.of()).isEmpty());
        assertTrue(CreatureTravelRules.normalize(guildGuide, null).isEmpty());
        assertFalse(CreatureTravelRules.canOfferTravel(guildGuide, Set.of()));
        assertEquals(CreatureTravelRules.Refusal.NO_USABLE_DESTINATIONS,
            CreatureTravelRules.refusalFor(guildGuide, Set.of()));

        // A known mix keeps only the known interior plus exterior rows.
        guildGuide.transport.add(npcDest(8192f, 0f, 0f, ""));
        guildGuide.transport.add(npcDest(0f, 0f, 0f, "Vivec, Arena Holding Cell"));
        List<CreatureTravelRules.NormalizedDest> rows = CreatureTravelRules.normalize(
            guildGuide, Set.of("vivec, arena holding cell"));
        assertEquals(2, rows.size());
        assertFalse(rows.get(0).namedCell());
        assertTrue(rows.get(1).namedCell());
    }
}
