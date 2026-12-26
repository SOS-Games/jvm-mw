/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * A Morrowind animation file: named bone tracks plus labels like idle or
 * containeropen. NPCs and chests sample these.
 */
public final class KfFile {
    public final String filename;
    public final List<TextKey> textKeys = new ArrayList<>();
    public final Map<String, BoneTrack> tracks = new LinkedHashMap<>();

    public static final class TextKey {
        public final float time;
        public final String text;

        public TextKey(float time, String text) {
            this.time = time;
            this.text = text;
        }
    }

    public static final class BoneTrack {
        public final String bone;
        public final NiKeyframeController controller;
        public final NiKeyframeData data;

        public BoneTrack(String bone, NiKeyframeController controller, NiKeyframeData data) {
            this.bone = bone;
            this.controller = controller;
            this.data = data;
        }
    }

    public static final class IdleLoop {
        public String group;
        public float startTime;
        public float stopTime;
        public float loopStart;
        public float loopStop;
        public float time;
    }

    private KfFile(String filename) {
        this.filename = filename;
    }

    public static KfFile load(NifFile nif, String filename) {
        KfFile kf = new KfFile(filename);
        NiSequenceStreamHelper seq = null;
        for (int root : nif.roots) {
            NifRecord rec = nif.get(root);
            if (rec instanceof NiSequenceStreamHelper helper) {
                seq = helper;
                break;
            }
        }
        if (seq == null) {
            return kf;
        }
        List<NifRecord> extras = extraList(nif, seq.extra);
        if (extras.isEmpty() || !(extras.get(0) instanceof NiTextKeyExtraData text)) {
            return kf;
        }
        for (NiTextKeyExtraData.Key key : text.keys) {
            for (String line : key.text.split("\\r\\n|\\n|\\r")) {
                String trimmed = line.trim().toLowerCase(Locale.ROOT);
                if (!trimmed.isEmpty()) {
                    kf.textKeys.add(new TextKey(key.time, trimmed));
                }
            }
        }
        int ctrl = seq.controller;
        for (int i = 1; i < extras.size() && ctrl >= 0; i++) {
            NifRecord extra = extras.get(i);
            NifRecord ctrlRec = nif.get(ctrl);
            if (!(ctrlRec instanceof NiKeyframeController keyCtrl)) {
                break;
            }
            ctrl = keyCtrl.next;
            if (!(extra instanceof NiStringExtraData str)) {
                continue;
            }
            NifRecord dataRec = nif.get(keyCtrl.data);
            if (!(dataRec instanceof NiKeyframeData data)) {
                continue;
            }
            kf.tracks.putIfAbsent(str.data.toLowerCase(Locale.ROOT), new BoneTrack(str.data, keyCtrl, data));
        }
        return kf;
    }

    public IdleLoop playIdle() {
        return play("idle", "start", "stop", true);
    }

    /** True when this kf carries the group's start/stop text keys (Lua hasAnimation). */
    public boolean hasGroup(String group) {
        if (group == null) {
            return false;
        }
        boolean groupKey = false;
        boolean start = false;
        boolean stop = false;
        for (TextKey key : textKeys) {
            if (isGroupKey(key.text, group)) {
                groupKey = true;
            }
            if (equalsEvent(key.text, group, "start")) {
                start = true;
            }
            if (equalsEvent(key.text, group, "stop")) {
                stop = true;
            }
        }
        return groupKey && start && stop;
    }

    public IdleLoop play(String group, String start, String stop, boolean loopFallback) {
        int groupEnd = -1;
        for (int i = textKeys.size() - 1; i >= 0; i--) {
            if (isGroupKey(textKeys.get(i).text, group)) {
                groupEnd = i;
                break;
            }
        }
        if (groupEnd < 0) {
            return null;
        }
        int startIdx = -1;
        int stopIdx = -1;
        for (int i = groupEnd; i >= 0; i--) {
            if (startIdx < 0 && equalsEvent(textKeys.get(i).text, group, start)) {
                startIdx = i;
            }
            if (stopIdx < 0 && equalsEvent(textKeys.get(i).text, group, stop)) {
                stopIdx = i;
            }
            if (startIdx >= 0 && stopIdx >= 0) {
                break;
            }
        }
        if (startIdx < 0 || stopIdx < 0 || textKeys.get(startIdx).time > textKeys.get(stopIdx).time) {
            return null;
        }
        IdleLoop loop = new IdleLoop();
        loop.group = group;
        loop.startTime = textKeys.get(startIdx).time;
        loop.stopTime = textKeys.get(stopIdx).time;
        loop.loopStart = loop.startTime;
        loop.loopStop = loopFallback ? loop.stopTime : Float.MAX_VALUE;
        loop.time = loop.startTime;
        // OpenMW picks up Loop Start/Stop while playing. Skipping keys after
        // startTime meant walkforward wrapped at Stop (a plant-foot pose).
        for (int i = startIdx; i <= groupEnd; i++) {
            TextKey key = textKeys.get(i);
            if (equalsEvent(key.text, group, "loop start")) {
                loop.loopStart = key.time;
            } else if (loopFallback && equalsEvent(key.text, group, "loop stop")) {
                loop.loopStop = key.time;
            }
        }
        return loop;
    }

    /**
     * One-shot segment: from the first {@code group: start} key to the first
     * {@code group: stop} key after it. Weapon groups hold one segment per
     * attack type back to back, so the backward search in {@link #play}
     * would run a chop segment out to the last thrust follow stop.
     */
    public IdleLoop playSegment(String group, String start, String stop) {
        return segment(textKeys, group, start, stop);
    }

    static IdleLoop segment(List<TextKey> keys, String group, String start, String stop) {
        int startIdx = -1;
        int stopIdx = -1;
        for (int i = 0; i < keys.size(); i++) {
            if (startIdx < 0 && equalsEvent(keys.get(i).text, group, start)) {
                startIdx = i;
            } else if (startIdx >= 0 && equalsEvent(keys.get(i).text, group, stop)) {
                stopIdx = i;
                break;
            }
        }
        if (startIdx < 0 || stopIdx < 0 || keys.get(startIdx).time > keys.get(stopIdx).time) {
            return null;
        }
        IdleLoop loop = new IdleLoop();
        loop.group = group;
        loop.startTime = keys.get(startIdx).time;
        loop.stopTime = keys.get(stopIdx).time;
        loop.loopStart = loop.startTime;
        loop.loopStop = Float.MAX_VALUE;
        loop.time = loop.startTime;
        return loop;
    }

    public IdleLoop playHold(String group, String start, String stop) {
        return holdSegment(textKeys, group, start, stop);
    }

    /**
     * Like {@link #segment} but the loop window sits at the stop pose and
     * stopTime moves out of reach, so the pose holds until the caller
     * replaces it (a drawn bow held between shots).
     */
    static IdleLoop holdSegment(List<TextKey> keys, String group, String start, String stop) {
        IdleLoop loop = segment(keys, group, start, stop);
        if (loop == null) {
            return null;
        }
        loop.loopStart = Math.max(loop.startTime, loop.stopTime - 0.05f);
        loop.loopStop = loop.stopTime;
        loop.stopTime = Float.MAX_VALUE;
        return loop;
    }

    /**
     * SOUN id carried by one {@code sound: <id>} text key
     * (character.cpp:1017-1021 @ f4bec41), or {@code ""} when the
     * key is not a well-formed sound key. Keys stored by
     * {@link #load} are split per line, trimmed, and lowercased
     * (nifloader.cpp:185-199 @ f4bec41), so ids read here are
     * already lowercase, ready for the lowercase sounds map; the
     * prefix match is case-insensitive so hand-built keys behave
     * the same. Anything else ({@code sound:} with no space or
     * id, {@code soundgen:} keys, group keys) resolves {@code ""}:
     * fail-open silence, matching upstream's prefix check.
     */
    public static String soundIdForKey(String text) {
        if (text == null || text.length() <= 7 || !text.regionMatches(true, 0, "sound: ", 0, 7)) {
            return "";
        }
        return text.substring(7).trim();
    }

    /**
     * Sound ids for keys in (fromExclusive, toInclusive], in file
     * order: the dispatch one advancing animation step owes
     * (animation.cpp:1378-1382 @ f4bec41 fires every key the new
     * time has reached). An empty or reversed window resolves
     * empty, so a non-advancing caller stays silent here and
     * handles any loop-wrap legs explicitly.
     */
    public List<String> crossedSoundIds(float fromExclusive, float toInclusive) {
        return crossedSoundIds(textKeys, fromExclusive, toInclusive);
    }

    static List<String> crossedSoundIds(List<TextKey> keys, float fromExclusive, float toInclusive) {
        List<String> ids = new ArrayList<>();
        if (keys == null || !(toInclusive > fromExclusive)) {
            return ids;
        }
        for (TextKey key : keys) {
            if (key != null && key.time > fromExclusive && key.time <= toInclusive) {
                String id = soundIdForKey(key.text);
                if (!id.isEmpty()) {
                    ids.add(id);
                }
            }
        }
        return ids;
    }

    /**
     * Sound ids for keys in [startTime, stopTime], in file order:
     * every sound one segment plays from its begin burst
     * (animation.cpp:943-951 @ f4bec41) through its stop. Bow
     * draw versus loose selection needs no bow-specific table:
     * the draw segment's window holds the draw key and the
     * release segment's window holds the loose key, as shipped
     * in the KF.
     */
    public List<String> segmentSoundIds(float startTime, float stopTime) {
        return segmentSoundIds(textKeys, startTime, stopTime);
    }

    static List<String> segmentSoundIds(List<TextKey> keys, float startTime, float stopTime) {
        List<String> ids = new ArrayList<>();
        if (keys == null || !(stopTime >= startTime)) {
            return ids;
        }
        for (TextKey key : keys) {
            if (key != null && key.time >= startTime && key.time <= stopTime) {
                String id = soundIdForKey(key.text);
                if (!id.isEmpty()) {
                    ids.add(id);
                }
            }
        }
        return ids;
    }

    public String describe() {
        StringBuilder sb = new StringBuilder();
        sb.append("kf=").append(filename).append(" tracks=").append(tracks.size()).append('\n');
        Map<String, float[]> groups = new TreeMap<>();
        for (TextKey key : textKeys) {
            int sep = key.text.indexOf(": ");
            String group = sep < 0 ? key.text : key.text.substring(0, sep);
            float[] span = groups.computeIfAbsent(group, g -> new float[] {key.time, key.time});
            span[0] = Math.min(span[0], key.time);
            span[1] = Math.max(span[1], key.time);
        }
        for (Map.Entry<String, float[]> e : groups.entrySet()) {
            sb.append("  group=").append(e.getKey())
                .append(" t=").append(fmt(e.getValue()[0])).append("..").append(fmt(e.getValue()[1]))
                .append('\n');
        }
        int n = 0;
        for (String bone : tracks.keySet()) {
            if (n++ >= 12) {
                sb.append("  ... ").append(tracks.size() - 12).append(" more bones\n");
                break;
            }
            sb.append("  bone=").append(bone).append('\n');
        }
        return sb.toString();
    }

    private static List<NifRecord> extraList(NifFile nif, int first) {
        List<NifRecord> list = new ArrayList<>();
        for (int idx = first; idx >= 0; ) {
            NifRecord rec = nif.get(idx);
            if (rec == null) {
                break;
            }
            list.add(rec);
            idx = rec.extra;
        }
        return list;
    }

    private static boolean isGroupKey(String text, String group) {
        return text.startsWith(group) && text.startsWith(": ", group.length());
    }

    private static boolean equalsEvent(String text, String group, String event) {
        String want = group + ": " + event;
        return text.length() >= want.length() && text.startsWith(want);
    }

    private static String fmt(float v) {
        if (v == (int) v) {
            return Integer.toString((int) v);
        }
        return String.format(Locale.ROOT, "%.3f", v);
    }
}
