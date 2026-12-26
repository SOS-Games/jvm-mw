package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmNpc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Creature/NPC carrier travel eligibility and destination-list
 * normalization over the shipped ESM transport parse.
 *
 * <p>Upstream gates the dialogue Travel topic on the base record's
 * transport list alone, for both record kinds
 * (mwgui/dialogue.cpp:588-590 @ f4bec41): an NPC_ with a non-empty
 * Transport, or a CREA with a non-empty Transport. The services
 * bitfield plays no part in that gate (dialogue.cpp:586-620 tests
 * services for the other topics only; a creature's services come
 * from its AIDT, mwclass/creature.cpp:610-613 @ f4bec41), and there
 * is no price-list gate: prices are computed per destination when
 * the travel window opens (mwgui/travelwindow.cpp:49-106 @ f4bec41).
 * {@link EsmNpc#transport} / {@link EsmCreature#transport} carry the
 * DODT/DNAM pairs (components/esm3/transport.hpp:15-25,
 * transport.cpp:11-27 @ f4bec41; Transport is shared by CREA and
 * NPC_ records).
 *
 * <p>When the travel window is populated, a destination naming a
 * cell the world does not know is skipped
 * (travelwindow.cpp:147-152 @ f4bec41) and an unnamed destination
 * resolves as the exterior cell at its position
 * (travelwindow.cpp:139-144 @ f4bec41). The shipped Java service
 * mirrors both: {@code JvmMwApp.travelEntries} skips named cells
 * absent from {@code loadedCell.interiorNameSet} and keeps unnamed
 * ones, then prices each kept row into
 * {@code TravelScreen.Destination(String id, String name, int price,
 * int hours)} with the filtered-list index as id. This class
 * supplies the same kept/dropped list, unified across the two
 * record kinds, with defensive copies of the shipped
 * {@code TransportDest} fields ({@code pos[3]}, {@code rot[3]},
 * {@code cellName}); pricing, labeling, gold, and the teleport stay
 * with the integrator exactly as shipped.
 */
public final class CreatureTravelRules {

    /** Why travel is not offered; {@link #NONE} when it is. */
    public enum Refusal {
        NONE,
        NO_ACTOR,
        EMPTY_TRANSPORT,
        NO_USABLE_DESTINATIONS
    }

    /**
     * One normalized destination mirroring the shipped
     * {@code TransportDest} fields, copied defensively:
     * {@code pos}/{@code rot} padded to length 3, {@code cellName}
     * trimmed (blank reads as unnamed/exterior), {@code namedCell}
     * true when the trimmed cell name is non-empty.
     */
    public record NormalizedDest(float[] pos, float[] rot, String cellName, boolean namedCell) {
        /** Exterior grid X of the landing position (travelLabel: floorDiv((int) pos[0], 8192)). */
        public int gridX() {
            return grid(pos, 0);
        }

        /** Exterior grid Y of the landing position (travelLabel: floorDiv((int) pos[1], 8192)). */
        public int gridY() {
            return grid(pos, 1);
        }

        /**
         * TravelScreen id for this row: the index inside the filtered
         * destination list, as {@code openTravel} assigns
         * {@code String.valueOf(i)} over the priced rows.
         */
        public String screenId(int filteredIndex) {
            return String.valueOf(filteredIndex);
        }

        private static int grid(float[] pos, int axis) {
            float v = pos != null && pos.length > axis ? pos[axis] : 0f;
            return Math.floorDiv((int) v, 8192);
        }
    }

    private CreatureTravelRules() {
    }

    /**
     * Dialogue-level gate for an NPC record (dialogue.cpp:588-590
     * @ f4bec41): true when the transport list is non-empty.
     */
    public static boolean canOfferTravel(EsmNpc npc) {
        return npc != null && npc.transport != null && !npc.transport.isEmpty();
    }

    /**
     * Dialogue-level gate for a creature record
     * (dialogue.cpp:589-590 @ f4bec41): true when the transport
     * list is non-empty.
     */
    public static boolean canOfferTravel(EsmCreature creature) {
        return creature != null && creature.transport != null && !creature.transport.isEmpty();
    }

    /**
     * Window-level gate for an NPC record: true when normalization
     * against the known interior names keeps at least one
     * destination (travelwindow.cpp:132-156 @ f4bec41).
     * {@code knownInteriorNamesLower} is the lowercase interior-name
     * set (shipped {@code loadedCell.interiorNameSet}); null reads
     * as an empty set, so every named destination drops and only
     * unnamed (exterior) ones remain.
     */
    public static boolean canOfferTravel(EsmNpc npc, Set<String> knownInteriorNamesLower) {
        return !normalize(npc, knownInteriorNamesLower).isEmpty();
    }

    /** Window-level gate for a creature record; see the NPC overload. */
    public static boolean canOfferTravel(EsmCreature creature, Set<String> knownInteriorNamesLower) {
        return !normalize(creature, knownInteriorNamesLower).isEmpty();
    }

    /** Dialogue-level refusal for an NPC record. */
    public static Refusal refusalFor(EsmNpc npc) {
        if (npc == null) {
            return Refusal.NO_ACTOR;
        }
        return canOfferTravel(npc) ? Refusal.NONE : Refusal.EMPTY_TRANSPORT;
    }

    /** Dialogue-level refusal for a creature record. */
    public static Refusal refusalFor(EsmCreature creature) {
        if (creature == null) {
            return Refusal.NO_ACTOR;
        }
        return canOfferTravel(creature) ? Refusal.NONE : Refusal.EMPTY_TRANSPORT;
    }

    /**
     * Window-level refusal for an NPC record: dialogue refusals
     * first, then {@link Refusal#NO_USABLE_DESTINATIONS} when every
     * destination drops during normalization (unknown interior
     * cells, travelwindow.cpp:147-152 @ f4bec41).
     */
    public static Refusal refusalFor(EsmNpc npc, Set<String> knownInteriorNamesLower) {
        Refusal base = refusalFor(npc);
        if (base != Refusal.NONE) {
            return base;
        }
        return canOfferTravel(npc, knownInteriorNamesLower)
            ? Refusal.NONE : Refusal.NO_USABLE_DESTINATIONS;
    }

    /** Window-level refusal for a creature record; see the NPC overload. */
    public static Refusal refusalFor(EsmCreature creature, Set<String> knownInteriorNamesLower) {
        Refusal base = refusalFor(creature);
        if (base != Refusal.NONE) {
            return base;
        }
        return canOfferTravel(creature, knownInteriorNamesLower)
            ? Refusal.NONE : Refusal.NO_USABLE_DESTINATIONS;
    }

    /**
     * Normalized NPC destinations in file order, without interior
     * filtering: named destinations keep even when their cell is
     * unknown. Null actor/list reads as an empty list; null entries
     * drop. Use the two-argument overload for the shipped
     * travel-service filtering.
     */
    public static List<NormalizedDest> normalize(EsmNpc npc) {
        List<NormalizedDest> raw = new ArrayList<>();
        if (npc != null && npc.transport != null) {
            for (EsmNpc.TransportDest dest : npc.transport) {
                NormalizedDest copy = copyOf(dest == null ? null : dest.pos,
                    dest == null ? null : dest.rot, dest == null ? null : dest.cellName);
                if (copy != null) {
                    raw.add(copy);
                }
            }
        }
        return raw;
    }

    /** Normalized creature destinations in file order; see the NPC overload. */
    public static List<NormalizedDest> normalize(EsmCreature creature) {
        List<NormalizedDest> raw = new ArrayList<>();
        if (creature != null && creature.transport != null) {
            for (EsmCreature.TransportDest dest : creature.transport) {
                NormalizedDest copy = copyOf(dest == null ? null : dest.pos,
                    dest == null ? null : dest.rot, dest == null ? null : dest.cellName);
                if (copy != null) {
                    raw.add(copy);
                }
            }
        }
        return raw;
    }

    /**
     * Normalized NPC destinations filtered as the shipped travel
     * service filters: a named destination whose lowercase cell
     * name is absent from {@code knownInteriorNamesLower} drops
     * (travelwindow.cpp:147-152 @ f4bec41); unnamed destinations
     * always keep as exterior rows (travelwindow.cpp:139-144
     * @ f4bec41). Null set reads as empty.
     */
    public static List<NormalizedDest> normalize(EsmNpc npc, Set<String> knownInteriorNamesLower) {
        return filterNamed(npc == null ? null : normalize(npc), knownInteriorNamesLower);
    }

    /** Normalized creature destinations filtered as the shipped travel service filters; see NPC overload. */
    public static List<NormalizedDest> normalize(EsmCreature creature, Set<String> knownInteriorNamesLower) {
        return filterNamed(creature == null ? null : normalize(creature), knownInteriorNamesLower);
    }

    private static List<NormalizedDest> filterNamed(List<NormalizedDest> raw,
                                                    Set<String> knownInteriorNamesLower) {
        List<NormalizedDest> kept = new ArrayList<>();
        if (raw == null) {
            return kept;
        }
        for (NormalizedDest dest : raw) {
            if (dest.namedCell()
                && (knownInteriorNamesLower == null
                    || !knownInteriorNamesLower.contains(dest.cellName().toLowerCase(Locale.ROOT)))) {
                continue;
            }
            kept.add(dest);
        }
        return kept;
    }

    private static NormalizedDest copyOf(float[] pos, float[] rot, String cellName) {
        if (pos == null && rot == null && cellName == null) {
            return null;
        }
        String cell = cellName == null ? "" : cellName.trim();
        return new NormalizedDest(copy3(pos), copy3(rot), cell, !cell.isEmpty());
    }

    private static float[] copy3(float[] src) {
        float[] out = new float[3];
        if (src != null) {
            System.arraycopy(src, 0, out, 0, Math.min(3, src.length));
        }
        return out;
    }
}
