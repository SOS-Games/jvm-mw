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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Save v16 tail: dialogue-manager persistent state (OpenMW
 * {@code ESM::DialogueState} DIAS record,
 * dialoguemanagerimp.cpp:667-698 @ f4bec41): the player-known
 * topics learned from response text, plus the changed
 * faction-reaction overrides written by Mod/SetFactionReaction
 * scripts. Topics and reaction pairs write sorted so equal
 * states serialize byte-identically (manager sets are unordered).
 */
public final class DialogueStateSection {

    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;

    /** Dialogue tail: known topics + changed faction reactions. */
    public record Tail(List<String> knownTopics, Map<String, Map<String, Integer>> changedFactionReactions) {
        public static Tail defaults() {
            return new Tail(List.of(), Map.of());
        }

        public Tail {
            knownTopics = knownTopics == null ? List.of() : List.copyOf(knownTopics);
            changedFactionReactions = changedFactionReactions == null ? Map.of()
                : deepCopy(changedFactionReactions);
        }
    }

    private DialogueStateSection() {
    }

    /** Writes sorted topics, then sorted reaction pairs. */
    public static void write(DataOutput out, Tail tail) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(tail, "tail");
        List<String> topics = new ArrayList<>(tail.knownTopics());
        Collections.sort(topics);
        out.writeInt(topics.size());
        for (String topic : topics) {
            writeString(out, topic);
        }
        List<Map.Entry<String, Map<String, Integer>>> outers =
            new ArrayList<>(tail.changedFactionReactions().entrySet());
        outers.sort(Map.Entry.comparingByKey());
        out.writeInt(outers.size());
        for (Map.Entry<String, Map<String, Integer>> outer : outers) {
            writeString(out, outer.getKey());
            List<Map.Entry<String, Integer>> inners = new ArrayList<>(outer.getValue().entrySet());
            inners.sort(Map.Entry.comparingByKey());
            out.writeInt(inners.size());
            for (Map.Entry<String, Integer> inner : inners) {
                writeString(out, inner.getKey());
                out.writeInt(inner.getValue());
            }
        }
    }

    public static Tail read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        int topicCount = readCount(in, "known topics");
        List<String> topics = new ArrayList<>(topicCount);
        for (int i = 0; i < topicCount; i++) {
            topics.add(readString(in));
        }
        int outerCount = readCount(in, "changed faction reactions");
        Map<String, Map<String, Integer>> reactions = new LinkedHashMap<>();
        for (int i = 0; i < outerCount; i++) {
            String faction1 = readString(in);
            int innerCount = readCount(in, "changed faction reaction entries");
            Map<String, Integer> inner = new LinkedHashMap<>();
            for (int j = 0; j < innerCount; j++) {
                String faction2 = readString(in);
                inner.put(faction2, in.readInt());
            }
            reactions.put(faction1, inner);
        }
        return new Tail(topics, reactions);
    }

    private static int readCount(DataInput in, String what) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException("Implausible " + what + " count " + count);
        }
        return count;
    }

    private static Map<String, Map<String, Integer>> deepCopy(Map<String, Map<String, Integer>> source) {
        Map<String, Map<String, Integer>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, Integer>> entry : source.entrySet()) {
            copy.put(entry.getKey(), entry.getValue() == null
                ? Map.of() : new LinkedHashMap<>(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }

    // Byte-identical to SaveFormat.writeString (int32 UTF-8 byte
    // length + bytes), as in UsedBooksSection.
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
}
