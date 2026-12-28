package io.github.jvmmw.actor;

import io.github.jvmmw.esm.MagicRules;

import java.util.Locale;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * The player's Mark-spell position (Player::markPosition /
 * getMarkedPosition, mwworld/player.cpp:240-251 @ f4bec41) and the
 * local-map plotting decision for it (LocalMapBase::updateMagicMarkers,
 * mwgui/mapwindow.cpp:737-752 @ f4bec41). Upstream stores the marked
 * cell plus the full ESM position; a null marked cell reads as no mark
 * (:246-251), Player::clear drops both (:262,273-278 @ f4bec41), and a
 * save with no mark writes {@code mHasMark = false} (:297-304).
 *
 * <p>The Mark effect itself (spelleffects.cpp:497-505 @ f4bec41)
 * marks only the player, only while teleporting is enabled; the
 * {@code sTeleportDisabled} message for a disabled teleport stays
 * with the cast-site caller, as upstream shows it there (:503-504).
 * The Recall effect (:506-530) teleports the player to the marked
 * cell and position under the same gates; {@link #decideRecall} is
 * that pure decision, and the save tail is
 * {@code save.MarkedPositionSection} (esm3/player.cpp MARK composite
 * @ f4bec41, load-drop at mwworld/player.cpp:393-407).
 */
public final class PlayerMarkedPosition {
    /**
     * One recalled position: world (TES) coordinates plus rotation,
     * the cell it was marked in, that cell's parent worldspace id
     * (empty for the main Morrowind worldspace), and whether the cell
     * is an interior.
     */
    public record MarkedPosition(float x, float y, float z, float rotZ,
                                 String cellId, String worldSpaceId, boolean interior) {
    }

    // Local-map glyph and widget size (mapwindow.cpp:745,748 @ f4bec41):
    // an 8px ImageBox over textures\menu_map_smark.dds.
    public static final String ICON_TEXTURE = "textures\\menu_map_smark.dds";
    public static final int MARKER_SIZE = 8;

    /** Exterior cell edge in TES units (CreatureTravelRules grid derivation). */
    public static final int EXTERIOR_CELL_SIZE = 8192;

    /** Outcome of one Recall-effect application (spelleffects.cpp:506-530 @ f4bec41). */
    public enum RecallOutcome {
        /** The effect line is not Recall; nothing happens. */
        NOT_RECALL,
        /** Target is not the player: upstream returns Flag_Invalid (:508-509). */
        INVALID_TARGET,
        /** Teleporting disabled; the sTeleportDisabled message stays with the cast-site caller (:528-529). */
        TELEPORT_DISABLED,
        /** Teleporting enabled but no mark is set: upstream does nothing (:515-526). */
        NO_MARK,
        /** Teleport the player to {@link RecallDecision#target()}. */
        TELEPORT
    }

    /**
     * Pure Recall landing decision: {@code target} is the marked
     * position on {@link RecallOutcome#TELEPORT}, null otherwise.
     */
    public record RecallDecision(RecallOutcome outcome, MarkedPosition target) {
        public boolean teleports() {
            return outcome == RecallOutcome.TELEPORT;
        }
    }

    private MarkedPosition marked;

    /** Player::markPosition (:240-244 @ f4bec41); a null position clears, as a null marked cell does. */
    public void markPosition(MarkedPosition position) {
        marked = position;
    }

    /** Player::getMarkedPosition (:246-251 @ f4bec41): the stored position, or null when no mark is set. */
    public MarkedPosition getMarkedPosition() {
        return marked;
    }

    /** True when a mark is set (upstream: the marked cell is non-null). */
    public boolean hasMarkedPosition() {
        return marked != null;
    }

    /** Drops the mark (Player::clear, player.cpp:262,273-278 @ f4bec41). */
    public void clearMarkedPosition() {
        marked = null;
    }

    /**
     * Lands one Mark-effect application (spelleffects.cpp:497-505
     * @ f4bec41): the effect must be Mark, the target must be the
     * player (other targets are invalid upstream), and teleporting
     * must be enabled. Stores {@code candidate} and returns true only
     * when all three hold; otherwise nothing is stored.
     */
    public boolean tryMark(int effectId, boolean targetIsPlayer, boolean teleportEnabled,
                           MarkedPosition candidate) {
        if (effectId != MagicRules.EFFECT_MARK || candidate == null) {
            return false;
        }
        if (!targetIsPlayer || !teleportEnabled) {
            return false;
        }
        marked = candidate;
        return true;
    }

    /**
     * Lands one Recall-effect application (spelleffects.cpp:506-530
     * @ f4bec41) against the stored mark: only the player is a valid
     * target, only while teleporting is enabled, and only an
     * existing mark teleports (to that mark's cell and position,
     * :518-520). Applying the teleport itself stays with the
     * cast-site caller.
     */
    public RecallDecision decideRecall(int effectId, boolean targetIsPlayer, boolean teleportEnabled) {
        return decideRecall(marked, effectId, targetIsPlayer, teleportEnabled);
    }

    /** Pure form of {@link #decideRecall(int, boolean, boolean)} over an explicit mark. */
    public static RecallDecision decideRecall(MarkedPosition marked, int effectId,
                                              boolean targetIsPlayer, boolean teleportEnabled) {
        if (effectId != MagicRules.EFFECT_RECALL) {
            return new RecallDecision(RecallOutcome.NOT_RECALL, null);
        }
        if (!targetIsPlayer) {
            return new RecallDecision(RecallOutcome.INVALID_TARGET, null);
        }
        if (!teleportEnabled) {
            return new RecallDecision(RecallOutcome.TELEPORT_DISABLED, null);
        }
        if (marked == null) {
            return new RecallDecision(RecallOutcome.NO_MARK, null);
        }
        return new RecallDecision(RecallOutcome.TELEPORT, marked);
    }

    /** Exterior grid X of a world X (floorDiv((int) x, 8192), as CreatureTravelRules). */
    public static int exteriorGridX(float x) {
        return Math.floorDiv((int) x, EXTERIOR_CELL_SIZE);
    }

    /** Exterior grid Y of a world Y (floorDiv((int) y, 8192), as CreatureTravelRules). */
    public static int exteriorGridY(float y) {
        return Math.floorDiv((int) y, EXTERIOR_CELL_SIZE);
    }

    /**
     * Save-load validity of a decoded mark (esm3/player.cpp MARK
     * composite read @ f4bec41, applied at mwworld/player.cpp:393-397:
     * a mark whose cell no longer exists is dropped silently). An
     * interior mark is valid when its cell name exists in content; an
     * exterior mark when its grid (derived from x/y) exists. A null
     * mark or a null lookup fail-closed reads invalid. Lookup
     * comparison is the caller's; content RefIds compare
     * case-insensitively upstream.
     */
    public static boolean isValidForLoad(MarkedPosition marked,
                                         Predicate<String> interiorCellExists,
                                         BiPredicate<Integer, Integer> exteriorGridExists) {
        if (marked == null) {
            return false;
        }
        if (marked.interior()) {
            return interiorCellExists != null && interiorCellExists.test(marked.cellId());
        }
        return exteriorGridExists != null
            && exteriorGridExists.test(exteriorGridX(marked.x()), exteriorGridY(marked.y()));
    }

    /** The mark when {@link #isValidForLoad} passes, empty (dropped silently) otherwise. */
    public static Optional<MarkedPosition> validatedForLoad(MarkedPosition marked,
                                                            Predicate<String> interiorCellExists,
                                                            BiPredicate<Integer, Integer> exteriorGridExists) {
        return isValidForLoad(marked, interiorCellExists, exteriorGridExists)
            ? Optional.of(marked) : Optional.empty();
    }

    /**
     * Cell::getWorldSpace (mwworld/cell.hpp:51 @ f4bec41): an exterior
     * cell's worldspace is its parent id; an interior cell's is its
     * own cell id. Null ids read as the empty id; comparison is
     * case-insensitive, as RefIds compare.
     */
    public static String worldSpaceOf(String cellId, String worldSpaceId, boolean interior) {
        return normalize(interior ? cellId : worldSpaceId);
    }

    /**
     * Whether the marked position plots on the active local map
     * (mapwindow.cpp:741 @ f4bec41): a mark exists and its cell's
     * worldspace equals the active cell's worldspace. So two exterior
     * cells plot together only in the same parent worldspace, two
     * interiors only in the same cell, and an interior mark never
     * plots on an exterior map (or the reverse).
     */
    public static boolean shouldPlot(MarkedPosition marked, String activeCellId,
                                     String activeWorldSpaceId, boolean activeInterior) {
        if (marked == null) {
            return false;
        }
        return worldSpaceOf(marked.cellId(), marked.worldSpaceId(), marked.interior())
            .equals(worldSpaceOf(activeCellId, activeWorldSpaceId, activeInterior));
    }

    private static String normalize(String id) {
        return id == null ? "" : id.toLowerCase(Locale.ROOT);
    }
}
