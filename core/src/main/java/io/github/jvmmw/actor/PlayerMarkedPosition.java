package io.github.jvmmw.actor;

import io.github.jvmmw.esm.MagicRules;

import java.util.Locale;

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
