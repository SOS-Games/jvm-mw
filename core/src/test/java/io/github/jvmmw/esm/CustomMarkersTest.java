package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CustomMarkers add/list/delete/update/clear, false-on-miss deviation. */
class CustomMarkersTest {
    private static final CustomMarkers.Marker FIRST =
        new CustomMarkers.Marker(10f, 20f, "Balmora", "note one");
    private static final CustomMarkers.Marker SECOND =
        new CustomMarkers.Marker(30f, 40f, "Balmora", "note two");
    private static final CustomMarkers.Marker OTHER_CELL =
        new CustomMarkers.Marker(10f, 20f, "Seyda Neen", "note one");

    // mapwindow.cpp:116-121, 171-179 @ f4bec41: multimap by cell,
    // insertion order inside a cell, size over all cells.
    @Test
    void addAndListByCell() {
        CustomMarkers markers = new CustomMarkers();
        markers.addMarker(FIRST);
        markers.addMarker(OTHER_CELL);
        markers.addMarker(SECOND);
        assertEquals(3, markers.size());
        assertEquals(List.of(FIRST, SECOND), markers.getMarkers("balmora"));
        assertEquals(List.of(OTHER_CELL), markers.getMarkers("Seyda Neen"));
        assertEquals(List.of(), markers.getMarkers("Nowhere"));
        assertEquals(List.of(FIRST, OTHER_CELL, SECOND), markers.markers());
    }

    // mapwindow.cpp:123-153 @ f4bec41 finds by full marker equality;
    // Java returns false on a miss where OpenMW throws.
    @Test
    void deleteAndUpdateHitAndMiss() {
        CustomMarkers markers = new CustomMarkers();
        markers.addMarker(FIRST);
        markers.addMarker(SECOND);
        assertTrue(markers.deleteMarker(FIRST));
        assertEquals(1, markers.size());
        assertFalse(markers.deleteMarker(FIRST));
        assertTrue(markers.updateMarker(SECOND, "edited"));
        assertEquals("edited", markers.getMarkers("Balmora").get(0).note());
        assertFalse(markers.updateMarker(FIRST, "ghost"));
        assertEquals(1, markers.size());
    }

    // mapwindow.cpp:119-120, 132, 148, 158 @ f4bec41: the changed
    // event fires on add (unless suppressed), delete hit, update
    // hit, and clear, but not on misses.
    @Test
    void eventsAndClear() {
        CustomMarkers markers = new CustomMarkers();
        AtomicInteger fired = new AtomicInteger();
        markers.addMarkersChangedListener(fired::incrementAndGet);
        markers.addMarker(FIRST, false);
        assertEquals(0, fired.get());
        markers.addMarker(SECOND);
        assertEquals(1, fired.get());
        assertFalse(markers.deleteMarker(OTHER_CELL));
        assertEquals(1, fired.get());
        assertTrue(markers.deleteMarker(FIRST));
        assertEquals(2, fired.get());
        markers.clear();
        assertEquals(0, markers.size());
        assertEquals(List.of(), markers.getMarkers("Balmora"));
        assertEquals(3, fired.get());
    }
}
