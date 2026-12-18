package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Per-cell custom map markers (CustomMarkerCollection,
 * mapwindow.cpp:116-179 @ f4bec41). DEVIATION: OpenMW throws
 * RuntimeError when delete/update miss (mapwindow.cpp:136, 152);
 * Java returns false instead, flagged here for integrator review.
 * Cell ids compare case-insensitively, as OpenMW RefIds do.
 */
public final class CustomMarkers {
    /**
     * One saved marker (custommarkerstate.hpp:12-24 @ f4bec41):
     * world position, owning cell, and note text. Equality compares
     * all four fields, with primitive float equality on position.
     */
    public record Marker(float worldX, float worldY, String cellId, String note) {
        public Marker withNote(String newNote) {
            return new Marker(worldX, worldY, cellId, newNote);
        }

        public boolean sameMarker(Marker other) {
            return other != null
                && worldX == other.worldX
                && worldY == other.worldY
                && sameCell(cellId, other.cellId)
                && (note == null ? other.note == null : note.equals(other.note));
        }
    }

    private final List<Marker> markers = new ArrayList<>();
    private final List<Runnable> changedListeners = new ArrayList<>();

    public void addMarkersChangedListener(Runnable listener) {
        if (listener != null) {
            changedListeners.add(listener);
        }
    }

    public void removeMarkersChangedListener(Runnable listener) {
        changedListeners.remove(listener);
    }

    private void fireMarkersChanged() {
        for (Runnable listener : List.copyOf(changedListeners)) {
            listener.run();
        }
    }

    // mapwindow.cpp:116-121 @ f4bec41 (addMarker).
    public void addMarker(Marker marker) {
        addMarker(marker, true);
    }

    public void addMarker(Marker marker, boolean triggerEvent) {
        if (marker == null) {
            return;
        }
        markers.add(marker);
        if (triggerEvent) {
            fireMarkersChanged();
        }
    }

    // mapwindow.cpp:123-137 @ f4bec41 (deleteMarker), false on miss
    // instead of OpenMW's throw (see class comment).
    public boolean deleteMarker(Marker marker) {
        if (marker == null) {
            return false;
        }
        for (int i = 0; i < markers.size(); i++) {
            if (marker.sameMarker(markers.get(i))) {
                markers.remove(i);
                fireMarkersChanged();
                return true;
            }
        }
        return false;
    }

    // mapwindow.cpp:139-153 @ f4bec41 (updateMarker), false on miss
    // instead of OpenMW's throw (see class comment).
    public boolean updateMarker(Marker marker, String newNote) {
        if (marker == null) {
            return false;
        }
        for (int i = 0; i < markers.size(); i++) {
            if (marker.sameMarker(markers.get(i))) {
                markers.set(i, markers.get(i).withNote(newNote));
                fireMarkersChanged();
                return true;
            }
        }
        return false;
    }

    // mapwindow.cpp:155-159 @ f4bec41 (clear).
    public void clear() {
        markers.clear();
        fireMarkersChanged();
    }

    // mapwindow.cpp:176-179 @ f4bec41 (size).
    public int size() {
        return markers.size();
    }

    // mapwindow.cpp:171-174 @ f4bec41 (getMarkers): the markers of
    // one cell in insertion order, as a copy.
    public List<Marker> getMarkers(String cellId) {
        List<Marker> result = new ArrayList<>();
        for (Marker marker : markers) {
            if (sameCell(marker.cellId(), cellId)) {
                result.add(marker);
            }
        }
        return result;
    }

    /** All markers in insertion order, as a copy (begin/end range). */
    public List<Marker> markers() {
        return List.copyOf(markers);
    }

    private static boolean sameCell(String first, String second) {
        if (first == null || second == null) {
            return first == second;
        }
        return first.toLowerCase(Locale.ROOT).equals(second.toLowerCase(Locale.ROOT));
    }
}
