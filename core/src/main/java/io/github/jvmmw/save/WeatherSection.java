/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.save;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Save v11 tail: weather transition state, per-region picks and
 * chances, and the shared expiry timer. Upstream persists the same
 * state inside REC_WTHR records (weather.cpp:1022-1077 @ f4bec41);
 * Java keeps one flat tail because its weather table is session
 * built. Flash values ride along so a mid-storm save keeps its
 * lightning envelope.
 */
public final class WeatherSection {

    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;
    private static final int WEATHER_COUNT = 10;

    private WeatherSection() {
    }

    /** One region's stored pick (-1 unset) and ten chances. */
    public record RegionRow(String id, int weather, List<Integer> chances) {
        public RegionRow {
            id = id == null ? "" : id;
            chances = chances == null ? List.of() : List.copyOf(chances);
        }
    }

    /** A read v11 tail: transition state + regional table. */
    public record Tail(int current, int next, int queued, float factor,
                       float currentWind, float nextWind, List<Float> thunderFlash,
                       String currentRegion, float updateTimerHours,
                       List<RegionRow> regions) {
        public Tail {
            thunderFlash = thunderFlash == null ? List.of() : List.copyOf(thunderFlash);
            currentRegion = currentRegion == null ? "" : currentRegion;
            regions = regions == null ? List.of() : List.copyOf(regions);
        }

        /** Defaults for saves older than v11 (or a missing tail). */
        public static Tail defaults() {
            return new Tail(0, -1, -1, 0f, 0f, 0f, List.of(), "", 20f, List.of());
        }
    }

    /** Writes transition state, timer, then region rows. */
    public static void write(DataOutput out, Tail tail) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(tail, "tail");
        out.writeInt(tail.current());
        out.writeInt(tail.next());
        out.writeInt(tail.queued());
        out.writeFloat(tail.factor());
        out.writeFloat(tail.currentWind());
        out.writeFloat(tail.nextWind());
        out.writeInt(tail.thunderFlash().size());
        for (Float flash : tail.thunderFlash()) {
            out.writeFloat(flash == null ? 0f : flash);
        }
        writeString(out, tail.currentRegion());
        out.writeFloat(tail.updateTimerHours());
        out.writeInt(tail.regions().size());
        for (RegionRow row : tail.regions()) {
            writeString(out, row.id());
            out.writeInt(row.weather());
            out.writeInt(row.chances().size());
            for (Integer chance : row.chances()) {
                out.writeInt(chance == null ? 0 : chance);
            }
        }
    }

    public static Tail read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        int current = in.readInt();
        int next = in.readInt();
        int queued = in.readInt();
        float factor = in.readFloat();
        float currentWind = in.readFloat();
        float nextWind = in.readFloat();
        int flashCount = readCount(in, "thunder flashes");
        List<Float> flashes = new ArrayList<>(flashCount);
        for (int i = 0; i < flashCount; i++) {
            flashes.add(in.readFloat());
        }
        String currentRegion = readString(in);
        float timer = in.readFloat();
        int regionCount = readCount(in, "weather regions");
        List<RegionRow> regions = new ArrayList<>(regionCount);
        for (int i = 0; i < regionCount; i++) {
            String id = readString(in);
            int weather = in.readInt();
            int chanceCount = readCount(in, "region chances");
            List<Integer> chances = new ArrayList<>(chanceCount);
            for (int j = 0; j < chanceCount; j++) {
                chances.add(in.readInt());
            }
            regions.add(new RegionRow(id, weather, chances));
        }
        return new Tail(current, next, queued, factor, currentWind, nextWind,
                flashes, currentRegion, timer, regions);
    }

    private static int readCount(DataInput in, String what) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException("Implausible " + what + " count " + count);
        }
        return count;
    }

    // Byte-identical to SaveFormat.writeString (int32 UTF-8 byte
    // length + bytes), as in ScriptStateSection.
    private static void writeString(DataOutput out, String value) throws IOException {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    // Byte-identical to SaveFormat.readString (length cap 16 MiB).
    private static String readString(DataInput in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_STRING_BYTES) {
            throw new SaveFormat.CorruptSaveException("Implausible string length " + length);
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    /** Pads/truncates a flash list to the weather count. */
    public static List<Float> flashList(float[] flashes) {
        List<Float> out = new ArrayList<>(WEATHER_COUNT);
        for (int i = 0; i < WEATHER_COUNT; i++) {
            out.add(flashes != null && i < flashes.length ? flashes[i] : 0f);
        }
        return out;
    }
}
