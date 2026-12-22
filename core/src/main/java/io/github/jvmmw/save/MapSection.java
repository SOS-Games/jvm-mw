/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.save;

import io.github.jvmmw.esm.CustomMarkers;
import io.github.jvmmw.esm.MapFog;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * v15 tail: map state (mwrender/localmap.cpp fog + MapWindow
 * markers/explored cells @ f4bec41). Upstream stores 32x32 fog
 * PNGs per cell (esm3/fogstate.hpp) and the global overlay PNG
 * plus visited markers in REC_GMAP (esm3/globalmap.hpp); this
 * tail stores the raw fog alpha grids instead, and the global
 * overlay is rebuilt from the explored set on load. Custom
 * markers (world position, owning cell, note) ride along.
 * Pre-v15 saves read the empty defaults.
 */
public final class MapSection {

    /** One exterior cell's fog grid. */
    public record ExteriorFog(int gridX, int gridY, byte[] alpha) {
    }

    /** Saved map state; sorted lists so bytes are stable. */
    public record Tail(List<CustomMarkers.Marker> markers, List<MapFog.Explored> explored,
                       List<ExteriorFog> exteriorFog, List<MapFog.InteriorState> interiorFogs) {
        public static Tail defaults() {
            return new Tail(List.of(), List.of(), List.of(), List.of());
        }

        // byte[] components compare by value so snapshot equality
        // holds across a round trip.
        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Tail tail)) {
                return false;
            }
            if (!markers.equals(tail.markers) || !explored.equals(tail.explored)) {
                return false;
            }
            if (exteriorFog.size() != tail.exteriorFog.size()) {
                return false;
            }
            for (int i = 0; i < exteriorFog.size(); i++) {
                ExteriorFog a = exteriorFog.get(i);
                ExteriorFog b = tail.exteriorFog.get(i);
                if (a.gridX() != b.gridX() || a.gridY() != b.gridY()
                    || !Arrays.equals(a.alpha(), b.alpha())) {
                    return false;
                }
            }
            if (interiorFogs.size() != tail.interiorFogs.size()) {
                return false;
            }
            for (int i = 0; i < interiorFogs.size(); i++) {
                if (!interiorEquals(interiorFogs.get(i), tail.interiorFogs.get(i))) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public int hashCode() {
            int result = Objects.hash(markers, explored);
            for (ExteriorFog fog : exteriorFog) {
                result = 31 * result + Objects.hash(fog.gridX(), fog.gridY(), Arrays.hashCode(fog.alpha()));
            }
            for (MapFog.InteriorState state : interiorFogs) {
                result = 31 * result + interiorHash(state);
            }
            return result;
        }

        private static boolean interiorEquals(MapFog.InteriorState a, MapFog.InteriorState b) {
            if (!a.cellId().equals(b.cellId())
                || Float.compare(a.northAngle(), b.northAngle()) != 0
                || Float.compare(a.minX(), b.minX()) != 0 || Float.compare(a.minY(), b.minY()) != 0
                || Float.compare(a.maxX(), b.maxX()) != 0 || Float.compare(a.maxY(), b.maxY()) != 0
                || Float.compare(a.centerX(), b.centerX()) != 0
                || Float.compare(a.centerY(), b.centerY()) != 0
                || a.segments().size() != b.segments().size()) {
                return false;
            }
            for (int i = 0; i < a.segments().size(); i++) {
                MapFog.SegFog sa = a.segments().get(i);
                MapFog.SegFog sb = b.segments().get(i);
                if (sa.segX() != sb.segX() || sa.segY() != sb.segY()
                    || !Arrays.equals(sa.alpha(), sb.alpha())) {
                    return false;
                }
            }
            return true;
        }

        private static int interiorHash(MapFog.InteriorState state) {
            int result = Objects.hash(state.cellId(), state.northAngle(), state.minX(), state.minY(),
                state.maxX(), state.maxY(), state.centerX(), state.centerY());
            for (MapFog.SegFog seg : state.segments()) {
                result = 31 * result + Objects.hash(seg.segX(), seg.segY(), Arrays.hashCode(seg.alpha()));
            }
            return result;
        }
    }

    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;
    private static final int MAX_FOG_BYTES = 64 * 1024;

    private MapSection() {
    }

    static void write(DataOutput out, Tail tail) throws IOException {
        Tail value = tail == null ? Tail.defaults() : tail;
        out.writeInt(value.markers().size());
        for (CustomMarkers.Marker marker : value.markers()) {
            out.writeFloat(marker.worldX());
            out.writeFloat(marker.worldY());
            writeString(out, marker.cellId());
            writeString(out, marker.note());
        }
        out.writeInt(value.explored().size());
        for (MapFog.Explored cell : value.explored()) {
            out.writeInt(cell.gridX());
            out.writeInt(cell.gridY());
            writeString(out, cell.name());
        }
        out.writeInt(value.exteriorFog().size());
        for (ExteriorFog fog : value.exteriorFog()) {
            out.writeInt(fog.gridX());
            out.writeInt(fog.gridY());
            writeBytes(out, fog.alpha());
        }
        out.writeInt(value.interiorFogs().size());
        for (MapFog.InteriorState state : value.interiorFogs()) {
            writeString(out, state.cellId());
            out.writeFloat(state.northAngle());
            out.writeFloat(state.minX());
            out.writeFloat(state.minY());
            out.writeFloat(state.maxX());
            out.writeFloat(state.maxY());
            out.writeFloat(state.centerX());
            out.writeFloat(state.centerY());
            out.writeInt(state.segments().size());
            for (MapFog.SegFog seg : state.segments()) {
                out.writeInt(seg.segX());
                out.writeInt(seg.segY());
                writeBytes(out, seg.alpha());
            }
        }
    }

    static Tail read(DataInput in) throws IOException {
        int markerCount = readCount(in, "map markers");
        List<CustomMarkers.Marker> markers = new ArrayList<>(markerCount);
        for (int i = 0; i < markerCount; i++) {
            float x = in.readFloat();
            float y = in.readFloat();
            markers.add(new CustomMarkers.Marker(x, y, readString(in), readString(in)));
        }
        int exploredCount = readCount(in, "explored cells");
        List<MapFog.Explored> explored = new ArrayList<>(exploredCount);
        for (int i = 0; i < exploredCount; i++) {
            explored.add(new MapFog.Explored(in.readInt(), in.readInt(), readString(in)));
        }
        int exteriorCount = readCount(in, "exterior fog cells");
        List<ExteriorFog> exteriorFog = new ArrayList<>(exteriorCount);
        for (int i = 0; i < exteriorCount; i++) {
            exteriorFog.add(new ExteriorFog(in.readInt(), in.readInt(), readFogBytes(in)));
        }
        int interiorCount = readCount(in, "interior fogs");
        List<MapFog.InteriorState> interiorFogs = new ArrayList<>(interiorCount);
        for (int i = 0; i < interiorCount; i++) {
            String cellId = readString(in);
            float angle = in.readFloat();
            float minX = in.readFloat();
            float minY = in.readFloat();
            float maxX = in.readFloat();
            float maxY = in.readFloat();
            float centerX = in.readFloat();
            float centerY = in.readFloat();
            int segCount = readCount(in, "interior fog segments");
            List<MapFog.SegFog> segs = new ArrayList<>(segCount);
            for (int s = 0; s < segCount; s++) {
                segs.add(new MapFog.SegFog(in.readInt(), in.readInt(), readFogBytes(in)));
            }
            interiorFogs.add(new MapFog.InteriorState(cellId, angle, minX, minY, maxX, maxY,
                centerX, centerY, segs));
        }
        return new Tail(markers, explored, exteriorFog, interiorFogs);
    }

    // Byte-identical to SaveFormat.writeString (int32 UTF-8 byte
    // length + bytes), as in UsedBooksSection.
    private static void writeString(DataOutput out, String value) throws IOException {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static String readString(DataInput in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_STRING_BYTES) {
            throw new SaveFormat.CorruptSaveException("Implausible string length " + length);
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void writeBytes(DataOutput out, byte[] value) throws IOException {
        byte[] bytes = value == null ? new byte[0] : value;
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static byte[] readFogBytes(DataInput in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_FOG_BYTES) {
            throw new SaveFormat.CorruptSaveException("Implausible fog grid length " + length);
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return bytes;
    }

    private static int readCount(DataInput in, String what) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException("Implausible " + what + " count " + count);
        }
        return count;
    }

    /** Fog/explored snapshot from a saved tail (inverse of {@link #of}). */
    public static MapFog.Snapshot fogSnapshot(Tail tail) {
        Tail value = tail == null ? Tail.defaults() : tail;
        java.util.TreeMap<Long, byte[]> exterior = new java.util.TreeMap<>();
        for (ExteriorFog fog : value.exteriorFog()) {
            exterior.put(MapFog.packCell(fog.gridX(), fog.gridY()), fog.alpha());
        }
        return new MapFog.Snapshot(value.explored(), exterior, value.interiorFogs());
    }

    /** Build a Tail from live map state (sorted for stable bytes). */
    public static Tail of(CustomMarkers markers, MapFog fog) {
        List<CustomMarkers.Marker> markerList = markers == null ? List.of() : markers.markers();
        if (fog == null) {
            return new Tail(markerList, List.of(), List.of(), List.of());
        }
        MapFog.Snapshot snapshot = fog.snapshot();
        List<ExteriorFog> exterior = new ArrayList<>();
        for (Map.Entry<Long, byte[]> entry : snapshot.exteriorFog().entrySet()) {
            exterior.add(new ExteriorFog(MapFog.unpackX(entry.getKey()), MapFog.unpackY(entry.getKey()),
                entry.getValue()));
        }
        return new Tail(markerList, snapshot.explored(), exterior, snapshot.interiorFogs());
    }
}
