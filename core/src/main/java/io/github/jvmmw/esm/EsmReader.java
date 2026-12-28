/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Byte stream over Morrowind.esm: record headers, leftover counts,
 * little-endian strings. EsmFile is the only caller. The file bytes are
 * kept after the first open so a later cell parse does not read the
 * plugin from disk again. Each open still has its own cursor.
 */
public final class EsmReader {
    private final ByteBuffer buf;
    private int leftFile;
    private int leftRec;
    private int leftSub;
    private boolean subCached;
    private String recName = "";
    private String subName = "";
    /** Flags of the most recent record header (upstream {@code mRecordFlags}, esmreader.hpp:380 @ f4bec41). */
    private int recordFlags;
    /** String decoding for this reader; WINDOWS_1252 until the app threads the data encoding. */
    private TextEncoding encoding = TextEncoding.WINDOWS_1252;
    /**
     * Strict unknown-subrecord tracking, off by default. Lenient mode
     * ({@code false}) is byte-identical to the historical behavior:
     * reader sites skip unrecognized subrecords silently. Strict mode
     * only records; it never throws, so a strict parse still yields
     * the same partial result a lenient parse would.
     */
    private boolean strictSubrecords;
    /** First unknown subrecord tag per record, in encounter order; see {@link #noteUnknownSubrecord()}. */
    private final List<String> unknownSubrecords = new ArrayList<>();
    /** Whether the current record already contributed its first unknown tag. */
    private boolean unknownNotedInCurrentRecord;

    /** Set the text encoding used by string reads (null keeps the current one). */
    public void setEncoding(TextEncoding encoding) {
        if (encoding != null) {
            this.encoding = encoding;
        }
    }

    /** Enable or disable strict unknown-subrecord tracking (default {@code false}, lenient). */
    public void setStrictSubrecords(boolean strict) {
        strictSubrecords = strict;
    }

    public boolean isStrictSubrecords() {
        return strictSubrecords;
    }

    /**
     * Record the current subrecord ({@link #getSubName()}) as unknown.
     * Reader sites call this from their default/else arm, mirroring
     * upstream {@code esm.fail("Unknown subrecord")}
     * (loadsndg.cpp:39-41, loaddoor.cpp:42-44, loadland.cpp:127-129
     * @ f4bec41) without failing the load. Only the first unknown tag
     * of each record is kept, so {@link #getUnknownSubrecordCount()}
     * counts records with at least one unknown subrecord and always
     * equals {@code getUnknownSubrecords().size()}. No-op unless
     * strict mode is on.
     */
    public void noteUnknownSubrecord() {
        if (strictSubrecords && !unknownNotedInCurrentRecord) {
            unknownSubrecords.add(subName);
            unknownNotedInCurrentRecord = true;
        }
    }

    /** Number of records that carried at least one unknown subrecord (strict mode only). */
    public int getUnknownSubrecordCount() {
        return unknownSubrecords.size();
    }

    /** First unknown subrecord tag per offending record, in encounter order (unmodifiable copy). */
    public List<String> getUnknownSubrecords() {
        return Collections.unmodifiableList(new ArrayList<>(unknownSubrecords));
    }

    public EsmReader(byte[] data) {
        buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        leftFile = data.length;
    }

    private static final Object FILE_LOCK = new Object();
    private static volatile byte[] fileBytes;
    private static volatile String filePath = "";

    public static EsmReader open(Path path) throws Exception {
        byte[] data = fileBytes;
        String key = path.toAbsolutePath().normalize().toString();
        if (data == null || !key.equals(filePath)) {
            synchronized (FILE_LOCK) {
                data = fileBytes;
                if (data == null || !key.equals(filePath)) {
                    data = Files.readAllBytes(path);
                    filePath = key;
                    fileBytes = data;
                }
            }
        }
        EsmReader esm = new EsmReader(data);
        if (!"TES3".equals(esm.getRecName())) {
            throw new IllegalArgumentException("Not a Morrowind ESM: " + path);
        }
        esm.getRecHeader();
        esm.skipRecord();
        return esm;
    }

    public int position() {
        return buf.position();
    }

    public int leftSub() {
        return leftSub;
    }

    public boolean hasMoreRecs() {
        return leftFile > 0;
    }

    public boolean hasMoreSubs() {
        return leftRec > 0;
    }

    public String getRecName() {
        if (!hasMoreRecs()) {
            throw new IllegalStateException("No more records");
        }
        if (hasMoreSubs()) {
            throw new IllegalStateException("Unread bytes in previous record (" + leftRec + ")");
        }
        if (leftRec < 0) {
            buf.position(buf.position() + leftRec);
            leftRec = 0;
        }
        recName = readName();
        leftFile -= 4;
        subCached = false;
        unknownNotedInCurrentRecord = false;
        return recName;
    }

    public int getRecHeader() {
        int size = buf.getInt();
        buf.getInt(); // unused
        int flags = buf.getInt();
        recordFlags = flags;
        leftRec = size;
        leftFile -= 12;
        leftFile -= leftRec;
        return flags;
    }

    /** Flags of the current record header ({@code getRecordFlags}, esmreader.hpp:362 @ f4bec41). */
    public int getRecordFlags() {
        return recordFlags;
    }

    public void skipRecord() {
        if (leftRec > 0) {
            buf.position(buf.position() + leftRec);
        }
        leftRec = 0;
        subCached = false;
    }

    public String getSubName() {
        if (subCached) {
            subCached = false;
            return subName;
        }
        subName = readName();
        leftRec -= 4;
        return subName;
    }

    public void getSubHeader() {
        leftSub = buf.getInt();
        leftRec -= 4;
        leftRec -= leftSub;
    }

    public boolean isNextSub(String name) {
        if (!hasMoreSubs()) {
            return false;
        }
        getSubName();
        subCached = !subName.equals(name);
        return !subCached;
    }

    public boolean peekNextSub(String name) {
        if (!hasMoreSubs()) {
            return false;
        }
        getSubName();
        subCached = true;
        return subName.equals(name);
    }

    public void skipHSub() {
        getSubHeader();
        skip(leftSub);
    }

    public String getHString() {
        getSubHeader();
        return readString(leftSub);
    }

    public int getU8() {
        int v = buf.get() & 0xFF;
        leftSub -= 1;
        return v;
    }

    public byte getI8() {
        byte v = buf.get();
        leftSub -= 1;
        return v;
    }

    public int getU16() {
        int v = buf.getShort() & 0xFFFF;
        leftSub -= 2;
        return v;
    }

    public int getI16() {
        int v = buf.getShort();
        leftSub -= 2;
        return v;
    }

    public int getI32() {
        int v = buf.getInt();
        leftSub -= 4;
        return v;
    }

    public int getU32() {
        return getI32();
    }

    public float getF32() {
        float v = buf.getFloat();
        leftSub -= 4;
        return v;
    }

    public String takeString(int size) {
        String s = readString(size);
        leftSub -= size;
        return s;
    }

    public int getHNTInt(String name) {
        expectSub(name);
        getSubHeader();
        return getI32();
    }

    public float getHNTFloat(String name) {
        expectSub(name);
        getSubHeader();
        return getF32();
    }

    public void cacheSubName() {
        subCached = true;
    }

    public void skip(int n) {
        if (n > 0) {
            buf.position(buf.position() + n);
        }
        leftSub -= n;
    }

    public void skipRestOfSub() {
        if (leftSub > 0) {
            skip(leftSub);
        }
    }

    private void expectSub(String name) {
        String got = getSubName();
        if (!got.equals(name)) {
            throw new IllegalStateException("Expected " + name + " got " + got);
        }
    }

    private String readName() {
        byte[] n = new byte[4];
        buf.get(n);
        return new String(n, StandardCharsets.US_ASCII);
    }

    private String readString(int size) {
        if (size <= 0) {
            return "";
        }
        byte[] raw = new byte[size];
        buf.get(raw);
        int end = 0;
        while (end < raw.length && raw[end] != 0) {
            end++;
        }
        return encoding.decode(raw, 0, end);
    }
}
