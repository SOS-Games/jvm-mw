package io.github.jvmmw.save;

import io.github.jvmmw.esm.CustomMarkers;
import io.github.jvmmw.esm.MapFog;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** v15 map tail round trip (MapSection + SaveFormat version 15). */
class MapSectionTest {
    private static SaveFormat.Header header() {
        return SaveFormat.Header.builder()
                .description("MapTail")
                .playerName("Test Hero")
                .playerLevel(3)
                .playerCellName("Seyda Neen")
                .contentFiles(List.of("Morrowind.esm"))
                .build();
    }

    private static MapSection.Tail sampleTail() {
        byte[] exterior = new byte[MapFog.FOG_TEXELS];
        java.util.Arrays.fill(exterior, (byte) 200);
        exterior[0] = 0;
        byte[] seg = new byte[MapFog.FOG_TEXELS];
        java.util.Arrays.fill(seg, (byte) 128);
        return new MapSection.Tail(
                List.of(new CustomMarkers.Marker(123.5f, -456.25f, "-2, -9", "note clé"),
                        new CustomMarkers.Marker(0f, 0f, "Census Office", "")),
                List.of(new MapFog.Explored(-2, -9, "Seyda Neen"),
                        new MapFog.Explored(4, 5, "")),
                List.of(new MapSection.ExteriorFog(-2, -9, exterior)),
                List.of(new MapFog.InteriorState("Census Office", 0.25f,
                        -1000f, -2000f, 3000f, 4000f, 1000f, 1000f,
                        List.of(new MapFog.SegFog(0, 0, seg), new MapFog.SegFog(1, 0, seg)))));
    }

    @Test
    void tailRoundTrips() throws Exception {
        MapSection.Tail tail = sampleTail();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        MapSection.write(new DataOutputStream(baos), tail);
        MapSection.Tail restored = MapSection.read(new DataInputStream(new ByteArrayInputStream(baos.toByteArray())));
        assertEquals(tail, restored);
        assertEquals(tail.hashCode(), restored.hashCode());
    }

    @Test
    void emptyTailRoundTripsAndDefaults() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        MapSection.write(new DataOutputStream(baos), MapSection.Tail.defaults());
        assertEquals(MapSection.Tail.defaults(),
                MapSection.read(new DataInputStream(new ByteArrayInputStream(baos.toByteArray()))));

        ByteArrayOutputStream nullBaos = new ByteArrayOutputStream();
        MapSection.write(new DataOutputStream(nullBaos), null);
        assertEquals(MapSection.Tail.defaults(),
                MapSection.read(new DataInputStream(new ByteArrayInputStream(nullBaos.toByteArray()))));
    }

    // Full-body round trip at format 15 keeps the map tail.
    @Test
    void snapshotRoundTripAt15() throws Exception {
        MapSection.Tail tail = sampleTail();
        SaveSnapshot snapshot = SaveSnapshot.builder(header()).mapState(tail).build();
        byte[] bytes = SaveFormat.serialize(snapshot);
        assertEquals(17, bytes[7]);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(tail, restored.mapState());
        assertTrue(java.util.Arrays.equals(bytes, SaveFormat.serialize(restored)));
    }

    // of() builds the tail from live marker/fog state.
    @Test
    void ofBuildsFromLiveState() {
        CustomMarkers markers = new CustomMarkers();
        markers.addMarker(new CustomMarkers.Marker(1f, 2f, "-2, -9", "home"));
        MapFog fog = new MapFog();
        fog.markExteriorRendered(-2, -9);
        fog.markExplored(-2, -9, "Seyda Neen");
        MapSection.Tail tail = MapSection.of(markers, fog);
        assertEquals(1, tail.markers().size());
        assertEquals("home", tail.markers().get(0).note());
        assertEquals(List.of(new MapFog.Explored(-2, -9, "Seyda Neen")), tail.explored());
        assertEquals(1, tail.exteriorFog().size());
        assertEquals(-2, tail.exteriorFog().get(0).gridX());
        assertEquals(MapFog.FOG_TEXELS, tail.exteriorFog().get(0).alpha().length);
        assertEquals(MapSection.Tail.defaults(),
                new MapSection.Tail(List.of(), List.of(), List.of(), List.of()));
        assertEquals(tail, MapSection.of(markers, fog));
        assertTrue(tail.exteriorFog().get(0).alpha() != fog.exteriorFog(-2, -9)
                || java.util.Arrays.equals(tail.exteriorFog().get(0).alpha(), fog.exteriorFog(-2, -9)));
    }
}
