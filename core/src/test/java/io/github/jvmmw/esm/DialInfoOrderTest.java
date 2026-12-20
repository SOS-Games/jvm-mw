package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Batch-next9 slice 1 (C): FillJournal INFO chain order +
 * attribution storage half.
 *
 * <p>Upstream anchors @ f4bec41: loadinfo.cpp:19,26-27,89-92;
 * infoorder.hpp:20-59,72-91; loaddial.cpp:59-63,110-122;
 * store.cpp:1007-1012,1062-1085 (mwworld/store.cpp);
 * dialogueextensions.cpp:85-116 (OpFillJournal);
 * journalimp.cpp:125-132.
 *
 * <p>Parent-owned wiring this file targets (does not compile
 * until it lands): EsmDialInfo prev/next/deleted fields;
 * EsmDial.insertInfo(EsmDialInfo, boolean) + removeDeleted()
 * over a lowercase byId map; EsmFile PNAM/NNAM/DELE in
 * readInfo, find-or-reuse + DELE in readDial, removeDeleted()
 * at every loader end; JvmMwApp attribution mapping
 * ('player' -> playerIdentity.name, JournalSink source
 * threading). The JvmMwApp mapping is app-class code and is
 * NOT headless-tested here; the attribution pin covers the
 * DialogueJournal storage half only. Parse fixtures reuse
 * the DialParseTest builders verbatim.
 */
class DialInfoOrderTest {

    private static void recHeader(ByteArrayOutputStream out, String name, int size) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(size).array();
        out.write(h, 0, h.length);
    }

    private static void sub(ByteArrayOutputStream out, String name, byte[] data) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(data.length).array();
        out.write(h, 0, h.length);
        out.write(data, 0, data.length);
    }

    private static byte[] record(String name, byte[] subs) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        recHeader(out, name, subs.length);
        out.write(subs, 0, subs.length);
        return out.toByteArray();
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }

    private static byte[] str(String s) {
        return (s + "\0").getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] infoData(int disposition, int rank, int gender, int pcRank) {
        ByteBuffer buf = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0);
        buf.putInt(disposition);
        buf.put((byte) rank);
        buf.put((byte) gender);
        buf.put((byte) pcRank);
        return buf.array();
    }

    private static byte[] exteriorCell() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", new byte[1]);
        sub(subs, "DATA", new byte[12]);
        return record("CELL", subs.toByteArray());
    }

    private static byte[] dial(String id, int type) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "DATA", new byte[] {(byte) type});
        return record("DIAL", subs.toByteArray());
    }

    /** DIAL carrying only NAME + DELE (loaddial.cpp:59-63 @ f4bec41). */
    private static byte[] deletedDial(String id) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "DELE", new byte[0]);
        return record("DIAL", subs.toByteArray());
    }

    /**
     * INFO writer emitting INAM/PNAM/NNAM(/DELE) in upstream
     * save order (loadinfo.cpp:102-110 @ f4bec41), then NAME
     * and DATA as in DialParseTest.greetingInfo.
     */
    private static byte[] infoRecord(String id, String prev, String next,
                                     String response, int disposition, boolean deleted) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "INAM", str(id));
        sub(subs, "PNAM", str(prev));
        sub(subs, "NNAM", str(next));
        sub(subs, "NAME", str(response));
        sub(subs, "DATA", infoData(disposition, -1, -1, -1));
        if (deleted) {
            sub(subs, "DELE", new byte[0]);
        }
        return record("INFO", subs.toByteArray());
    }

    private static EsmFile.LoadedCell load(byte[] data) {
        return EsmFile.loadExterior(new EsmReader(data), 0, 0);
    }

    private static List<String> ids(EsmDial dial) {
        List<String> ids = new ArrayList<>();
        for (EsmDialInfo info : dial.infos) {
            ids.add(info.id);
        }
        return ids;
    }

    private static EsmDialInfo unitInfo(String id, String prev, String next,
                                        String response, boolean deleted) {
        EsmDialInfo info = new EsmDialInfo();
        info.id = id;
        info.prev = prev;
        info.next = next;
        info.response = response;
        info.deleted = deleted;
        return info;
    }

    /** Chain a(prev='') -> b(prev=a) -> c(prev=b), inserted in order. */
    private static EsmDial chainAbc() {
        EsmDial dial = new EsmDial();
        dial.insertInfo(unitInfo("a", "", "b", "resp-a", false), false);
        dial.insertInfo(unitInfo("b", "a", "c", "resp-b", false), false);
        dial.insertInfo(unitInfo("c", "b", "", "resp-c", false), false);
        return dial;
    }

    @Test
    void parseOutOfOrderChainIsReordered() {
        // File order c(prev=b), a(prev=''), b(prev=a) must land
        // in chain order a,b,c (infoorder.hpp:20-59 @ f4bec41);
        // PNAM/NNAM ride onto prev/next (loadinfo.cpp:26-27).
        byte[] data = concat(
            record("TES3", new byte[0]),
            dial("chain topic", EsmDial.TYPE_TOPIC),
            infoRecord("c", "b", "", "resp-c", 3, false),
            infoRecord("a", "", "b", "resp-a", 1, false),
            infoRecord("b", "a", "c", "resp-b", 2, false),
            exteriorCell());
        EsmDial parsed = load(data).dials.get("chain topic");
        assertNotNull(parsed);
        assertEquals(List.of("a", "b", "c"), ids(parsed));
        assertEquals("", parsed.infos.get(0).prev);
        assertEquals("b", parsed.infos.get(0).next);
        assertEquals("a", parsed.infos.get(1).prev);
        assertEquals("c", parsed.infos.get(1).next);
        assertEquals("b", parsed.infos.get(2).prev);
        assertEquals("", parsed.infos.get(2).next);
        assertEquals("resp-a", parsed.infos.get(0).response);
        assertEquals(1, parsed.infos.get(0).disposition);
        assertEquals(2, parsed.infos.get(1).disposition);
        assertEquals(3, parsed.infos.get(2).disposition);
    }

    @Test
    void parseDeletedInfoDroppedButAnchorsChainDuringLoad() {
        // Deleted INFOs stay as prev anchors while loading and
        // are pruned by removeDeleted at loader end
        // (infoorder.hpp:72-85; store.cpp:1007-1012 @ f4bec41).
        byte[] data = concat(
            record("TES3", new byte[0]),
            dial("chain topic", EsmDial.TYPE_TOPIC),
            infoRecord("a", "", "b", "resp-a", 1, false),
            infoRecord("b", "a", "c", "resp-b", 2, true),
            infoRecord("c", "b", "", "resp-c", 3, false),
            exteriorCell());
        EsmDial parsed = load(data).dials.get("chain topic");
        assertNotNull(parsed);
        assertEquals(List.of("a", "c"), ids(parsed));
    }

    @Test
    void parseDeletedDialRemovesDialAndIgnoresFollowingInfo() {
        // DELE DIAL removes the dial and nulls the current dial,
        // so a following INFO has nowhere to land
        // (loaddial.cpp:59-63 @ f4bec41).
        byte[] data = concat(
            record("TES3", new byte[0]),
            dial("doomed", EsmDial.TYPE_TOPIC),
            infoRecord("i1", "", "", "resp-i1", 1, false),
            deletedDial("doomed"),
            infoRecord("i2", "i1", "", "resp-i2", 2, false),
            exteriorCell());
        EsmFile.LoadedCell cell = load(data);
        assertNull(cell.dials.get("doomed"));
    }

    @Test
    void parseRepeatedDialReusesInfosAndOverwritesType() {
        // Second DIAL with the same id reuses the stored dial
        // (infos kept) and overwrites its type
        // (store.cpp:1070-1080 @ f4bec41).
        byte[] data = concat(
            record("TES3", new byte[0]),
            dial("shared", EsmDial.TYPE_TOPIC),
            infoRecord("i1", "", "i2", "resp-i1", 1, false),
            dial("shared", EsmDial.TYPE_JOURNAL),
            infoRecord("i2", "i1", "", "resp-i2", 2, false),
            exteriorCell());
        EsmDial parsed = load(data).dials.get("shared");
        assertNotNull(parsed);
        assertEquals(EsmDial.TYPE_JOURNAL, parsed.type);
        assertEquals(List.of("i1", "i2"), ids(parsed));
    }

    @Test
    void insertInfoMissingPrevGoesToEnd() {
        // Non-empty prev with no such INFO inserts at the end;
        // a found prev inserts right after it
        // (infoorder.hpp:35-42 @ f4bec41).
        EsmDial dial = new EsmDial();
        dial.insertInfo(unitInfo("a", "", "", "resp-a", false), false);
        dial.insertInfo(unitInfo("x", "ghost", "", "resp-x", false), false);
        assertEquals(List.of("a", "x"), ids(dial));
        dial.insertInfo(unitInfo("y", "a", "", "resp-y", false), false);
        assertEquals(List.of("a", "y", "x"), ids(dial));
    }

    @Test
    void insertInfoEmptyPrevGoesToHead() {
        // Empty prev inserts at the head (infoorder.hpp:34
        // @ f4bec41: before stays begin()).
        EsmDial dial = new EsmDial();
        dial.insertInfo(unitInfo("b", "", "", "resp-b", false), false);
        dial.insertInfo(unitInfo("a", "", "", "resp-a", false), false);
        assertEquals(List.of("a", "b"), ids(dial));
    }

    @Test
    void insertInfoSamePrevReplacesInPlace() {
        // Existing id + same prev replaces the value in place,
        // no move (infoorder.hpp:27-32 @ f4bec41).
        EsmDial dial = chainAbc();
        dial.insertInfo(unitInfo("b", "a", "c", "resp-b2", false), false);
        assertEquals(List.of("a", "b", "c"), ids(dial));
        assertEquals("resp-b2", dial.infos.get(1).response);
    }

    @Test
    void insertInfoDifferentPrevSplicesAfterAnchor() {
        // Existing id + different prev moves after the new
        // anchor and carries the new value
        // (infoorder.hpp:53-58 @ f4bec41).
        EsmDial dial = chainAbc();
        dial.insertInfo(unitInfo("b", "c", "", "resp-b-moved", false), false);
        assertEquals(List.of("a", "c", "b"), ids(dial));
        assertEquals("resp-b-moved", dial.infos.get(2).response);
    }

    @Test
    void insertInfoMoveWithEmptyPrevGoesToHead() {
        // Splice-move with empty prev targets the head
        // (infoorder.hpp:34,57 @ f4bec41).
        EsmDial dial = chainAbc();
        dial.insertInfo(unitInfo("c", "", "a", "resp-c-head", false), false);
        assertEquals(List.of("c", "a", "b"), ids(dial));
        assertEquals("resp-c-head", dial.infos.get(0).response);
    }

    @Test
    void insertInfoDeletedStaysAnchorUntilRemoveDeleted() {
        // A deleted INFO remains a usable prev anchor during
        // load and is pruned only by removeDeleted
        // (infoorder.hpp:72-85 @ f4bec41).
        EsmDial dial = new EsmDial();
        dial.insertInfo(unitInfo("a", "", "b", "resp-a", false), false);
        dial.insertInfo(unitInfo("b", "a", "c", "resp-b", true), true);
        dial.insertInfo(unitInfo("c", "b", "", "resp-c", false), false);
        assertEquals(List.of("a", "b", "c"), ids(dial));
        dial.removeDeleted();
        assertEquals(List.of("a", "c"), ids(dial));
    }

    @Test
    void insertInfoReinsertUndeletes() {
        // Reinserting a deleted id with deleted=false clears
        // the flag (same-prev branch updates it,
        // infoorder.hpp:30 @ f4bec41), so removeDeleted
        // keeps the INFO.
        EsmDial dial = new EsmDial();
        dial.insertInfo(unitInfo("a", "", "b", "resp-a", false), false);
        dial.insertInfo(unitInfo("b", "a", "", "resp-b", true), true);
        dial.insertInfo(unitInfo("b", "a", "", "resp-b-back", false), false);
        dial.removeDeleted();
        assertEquals(List.of("a", "b"), ids(dial));
        assertEquals("resp-b-back", dial.infos.get(1).response);
    }

    @Test
    void insertInfoPrevLookupIsCaseInsensitive() {
        // byId keys are lowercase: prev resolves regardless of
        // case, and reinserting an id under different casing
        // replaces instead of duplicating
        // (infoorder.hpp:37 @ f4bec41 over RefId equality).
        EsmDial dial = new EsmDial();
        dial.insertInfo(unitInfo("InfoA", "", "", "resp-A", false), false);
        dial.insertInfo(unitInfo("InfoC", "InfoB", "", "resp-C", false), false);
        dial.insertInfo(unitInfo("InfoB", "infoa", "", "resp-B", false), false);
        assertEquals(List.of("InfoA", "InfoB", "InfoC"), ids(dial));
        dial.insertInfo(unitInfo("INFOA", "", "", "resp-A2", false), false);
        assertEquals(3, dial.infos.size());
        assertEquals("resp-A2", dial.infos.get(0).response);
    }

    @Test
    void addTopicStoresSuppliedActorName() {
        // Storage half of attribution: addTopic stamps the
        // supplied actor name on the topic entry
        // (journalimp.cpp:125-132 @ f4bec41). The defines
        // context only drives %name% in the text, so a
        // distinct actorName proves the parameter is stored.
        // Hand-built dials mirror DialogueJournalTest
        // (infos.addAll bypasses insertInfo there as here).
        DialogueDefines.Context aldred = new DialogueDefines.Context() {
            @Override
            public String getActorName() {
                return "Aldred";
            }
        };
        EsmDialInfo balmora = new EsmDialInfo();
        balmora.id = "tbalmora";
        balmora.response = "Balmora for %name.";
        EsmDial dial = new EsmDial();
        dial.id = "About Balmora";
        dial.type = EsmDial.TYPE_TOPIC;
        dial.infos.add(balmora);
        Map<String, EsmDial> dials = new LinkedHashMap<>();
        dials.put("about balmora", dial);
        List<String> messages = new ArrayList<>();
        DialogueJournal journal =
            new DialogueJournal(dials, messages::add, () -> 10, () -> 3, () -> 15);
        journal.addTopic("about balmora", "tbalmora", "Guard Captain", aldred);
        DialogueTopic topic = journal.getTopics().get("about balmora");
        assertNotNull(topic);
        assertEquals(1, topic.size());
        assertEquals("Balmora for Aldred.", topic.get(0).text);
        assertEquals("Guard Captain", topic.get(0).actorName);
    }
}
