package io.github.jvmmw.save;

import io.github.jvmmw.esm.InventoryStateCodec;
import io.github.jvmmw.esm.ItemRefNum;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * The {@code .jvmsave} v1 binary layout: magic, format version, a
 * header block readable without the body, then the snapshot body.
 * Strings are length-prefixed UTF-8 (int32 byte length + bytes), so
 * journal text with any Unicode survives (no 64K writeUTF cap).
 *
 * <p>Deviation, disclosed in the format itself: files are
 * {@code .jvmsave}, not {@code .omwsave}. A Java v1 file is not an
 * OpenMW v37 {@code TES3}+{@code REC_SAVE} stream and OpenMW must
 * never be handed one (it would ignore it as invalid per
 * {@code character.cpp:51-52}). The header mirrors the
 * {@code SavedGame} fields Java actually has; there is no
 * screenshot (OpenMW tolerates its absence,
 * {@code savegamedialog.cpp:492-497}).
 */
public final class SaveFormat {
    /** File magic {@code JVMS}. */
    public static final byte[] MAGIC = {'J', 'V', 'M', 'S'};
    /** Java format written by this class (v21: v20 + levlist-state tail; older bodies still read). */
    public static final int CURRENT_FORMAT_VERSION = 21;
    /** Oldest Java format read; v1 bodies read with empty placed-lock/reputation sections. */
    public static final int MIN_FORMAT_VERSION = 1;
    // OpenMW components/esm3/formatversion.hpp:34-36 @ f4bec41.
    /** OpenMW current save version (37); documentation only. */
    public static final int OPENMW_CURRENT_FORMAT_VERSION = 37;
    /** OpenMW minimum supported save version (5); documentation only. */
    public static final int OPENMW_MIN_FORMAT_VERSION = 5;
    /** Save file extension (deviation from upstream {@code .omwsave}). */
    public static final String EXTENSION = ".jvmsave";

    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;

    private SaveFormat() {
    }

    /** Bytes do not start with the {@code JVMS} magic. */
    public static final class BadMagicException extends IOException {
        public BadMagicException(String message) {
            super(message);
        }
    }

    /** File version is newer than {@link #CURRENT_FORMAT_VERSION}. */
    public static final class TooNewException extends IOException {
        public final int version;

        public TooNewException(int version) {
            super("Save file format version " + version + " is too new (supported up to "
                    + CURRENT_FORMAT_VERSION + ")");
            this.version = version;
        }
    }

    /** File version is older than {@link #MIN_FORMAT_VERSION}. */
    public static final class TooOldException extends IOException {
        public final int version;

        public TooOldException(int version) {
            super("Save file format version " + version + " is too old (supported from "
                    + MIN_FORMAT_VERSION + ")");
            this.version = version;
        }
    }

    /** Truncated or implausible lengths inside the file. */
    public static final class CorruptSaveException extends IOException {
        public CorruptSaveException(String message) {
            super(message);
        }
    }

    /**
     * Header block, mirroring {@code SavedGame} fields
     * ({@code components/esm3/savedgame.hpp:17-45} @ f4bec41) that
     * Java has: {@code PLNA PLLE PLCL PLCN PLCE TSTM TIME DESC DEPE*
     * CDAY CHLT MHLT}. {@code gameHour} is a float and the epoch
     * day/month/year are int32 ({@code components/esm/defs.hpp:14-20}
     * @ f4bec41). {@code SCRN} screenshot is omitted in v1.
     * {@code playerClassId} empty means the meaningful class text is
     * {@code playerClassName}, mirroring the save branch at
     * {@code savedgame.cpp:51-54} @ f4bec41; the v1 wire layout
     * writes both strings (fixed layout) instead of branching.
     * The trailing five fields carry the rest of the Java
     * {@code PlayerIdentity} surface the OpenMW header has no
     * subrecord for (race, birthsign, sex, head, hair); they ride
     * at the end of the header block so the upstream-mirroring
     * prefix keeps its byte order.
     */
    public record Header(String description, String playerName, int playerLevel,
                         String playerClassId, String playerClassName, String playerCellName,
                         float gameHour, int epochDay, int epochMonth, int epochYear,
                         double timePlayedSeconds, int currentDay,
                         float currentHealth, float maximumHealth,
                         List<String> contentFiles,
                         String playerRaceId, String playerBirthsignId,
                         boolean playerFemale, String playerHeadId,
                         String playerHairId) {
        public Header {
            description = nullToEmpty(description);
            playerName = nullToEmpty(playerName);
            playerClassId = nullToEmpty(playerClassId);
            playerClassName = nullToEmpty(playerClassName);
            playerCellName = nullToEmpty(playerCellName);
            contentFiles = contentFiles == null ? List.of() : List.copyOf(contentFiles);
            playerRaceId = nullToEmpty(playerRaceId);
            playerBirthsignId = nullToEmpty(playerBirthsignId);
            playerHeadId = nullToEmpty(playerHeadId);
            playerHairId = nullToEmpty(playerHairId);
        }

        /** Fluent construction with blank defaults (tests, empty saves). */
        public static Builder builder() {
            return new Builder();
        }

        public static final class Builder {
            private String description = "";
            private String playerName = "";
            private int playerLevel = 1;
            private String playerClassId = "";
            private String playerClassName = "";
            private String playerCellName = "";
            private float gameHour;
            private int epochDay;
            private int epochMonth;
            private int epochYear;
            private double timePlayedSeconds;
            private int currentDay;
            private float currentHealth;
            private float maximumHealth;
            private List<String> contentFiles = List.of();
            private String playerRaceId = "";
            private String playerBirthsignId = "";
            private boolean playerFemale;
            private String playerHeadId = "";
            private String playerHairId = "";

            public Builder description(String value) { description = value; return this; }
            public Builder playerName(String value) { playerName = value; return this; }
            public Builder playerLevel(int value) { playerLevel = value; return this; }
            public Builder playerClassId(String value) { playerClassId = value; return this; }
            public Builder playerClassName(String value) { playerClassName = value; return this; }
            public Builder playerClassNameAndId(String id, String name) {
                playerClassId = id; playerClassName = name; return this;
            }
            public Builder playerCellName(String value) { playerCellName = value; return this; }
            public Builder gameHour(float value) { gameHour = value; return this; }
            public Builder epochDay(int value) { epochDay = value; return this; }
            public Builder epochMonth(int value) { epochMonth = value; return this; }
            public Builder epochYear(int value) { epochYear = value; return this; }
            public Builder timePlayedSeconds(double value) { timePlayedSeconds = value; return this; }
            public Builder currentDay(int value) { currentDay = value; return this; }
            public Builder currentHealth(float value) { currentHealth = value; return this; }
            public Builder maximumHealth(float value) { maximumHealth = value; return this; }
            public Builder contentFiles(List<String> value) { contentFiles = value; return this; }
            public Builder playerRaceId(String value) { playerRaceId = value; return this; }
            public Builder playerBirthsignId(String value) {
                playerBirthsignId = value; return this;
            }
            public Builder playerFemale(boolean value) { playerFemale = value; return this; }
            public Builder playerHeadId(String value) { playerHeadId = value; return this; }
            public Builder playerHairId(String value) { playerHairId = value; return this; }

            public Header build() {
                return new Header(description, playerName, playerLevel, playerClassId,
                        playerClassName, playerCellName, gameHour, epochDay, epochMonth,
                        epochYear, timePlayedSeconds, currentDay, currentHealth,
                        maximumHealth, contentFiles, playerRaceId, playerBirthsignId,
                        playerFemale, playerHeadId, playerHairId);
            }
        }
    }

    // OpenMW components/esm3/savedgame.cpp:46-71 @ f4bec41 (field order:
    // PLNA PLLE PLCL PLCN PLCE TSTM TIME DESC DEPE* CDAY CHLT MHLT,
    // minus SCRN; both class strings always written, see Header).
    public static void writeHeader(DataOutput out, Header header) throws IOException {
        Objects.requireNonNull(header, "header");
        writeString(out, header.playerName());
        out.writeInt(header.playerLevel());
        writeString(out, header.playerClassId());
        writeString(out, header.playerClassName());
        writeString(out, header.playerCellName());
        out.writeFloat(header.gameHour());
        out.writeInt(header.epochDay());
        out.writeInt(header.epochMonth());
        out.writeInt(header.epochYear());
        out.writeDouble(header.timePlayedSeconds());
        writeString(out, header.description());
        out.writeInt(header.contentFiles().size());
        for (String file : header.contentFiles()) {
            writeString(out, file);
        }
        out.writeInt(header.currentDay());
        out.writeFloat(header.currentHealth());
        out.writeFloat(header.maximumHealth());
        writeString(out, header.playerRaceId());
        writeString(out, header.playerBirthsignId());
        out.writeBoolean(header.playerFemale());
        writeString(out, header.playerHeadId());
        writeString(out, header.playerHairId());
    }

    // OpenMW components/esm3/savedgame.cpp:17-44 @ f4bec41 (load order;
    // the <=v24 PLCE-as-RefId branch has no Java v1 analog).
    public static Header readHeaderBody(DataInput in) throws IOException {
        String playerName = readString(in);
        int playerLevel = in.readInt();
        String playerClassId = readString(in);
        String playerClassName = readString(in);
        String playerCellName = readString(in);
        float gameHour = in.readFloat();
        int epochDay = in.readInt();
        int epochMonth = in.readInt();
        int epochYear = in.readInt();
        double timePlayedSeconds = in.readDouble();
        String description = readString(in);
        int count = readCount(in, "content files");
        List<String> contentFiles = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            contentFiles.add(readString(in));
        }
        int currentDay = in.readInt();
        float currentHealth = in.readFloat();
        float maximumHealth = in.readFloat();
        String playerRaceId = readString(in);
        String playerBirthsignId = readString(in);
        boolean playerFemale = in.readBoolean();
        String playerHeadId = readString(in);
        String playerHairId = readString(in);
        return new Header(description, playerName, playerLevel, playerClassId,
                playerClassName, playerCellName, gameHour, epochDay, epochMonth,
                epochYear, timePlayedSeconds, currentDay, currentHealth,
                maximumHealth, contentFiles, playerRaceId, playerBirthsignId,
                playerFemale, playerHeadId, playerHairId);
    }

    /** Magic + format version ({@code CURRENT_FORMAT_VERSION}). */
    public static void writePreamble(DataOutput out) throws IOException {
        out.write(MAGIC);
        out.writeInt(CURRENT_FORMAT_VERSION);
    }

    /**
     * Reads magic + version and applies the version gate mirroring
     * {@code statemanagerimp.cpp:462-466} @ f4bec41 ({@code >current}
     * too-new, {@code <min} too-old). Returns the format version.
     */
    public static int readPreamble(DataInput in) throws IOException {
        byte[] magic = new byte[MAGIC.length];
        try {
            in.readFully(magic);
        } catch (EOFException e) {
            throw new BadMagicException("Not a .jvmsave file (bad magic)");
        }
        for (int i = 0; i < MAGIC.length; i++) {
            if (magic[i] != MAGIC[i]) {
                throw new BadMagicException("Not a .jvmsave file (bad magic)");
            }
        }
        int version = in.readInt();
        if (version > CURRENT_FORMAT_VERSION) {
            throw new TooNewException(version);
        } else if (version < MIN_FORMAT_VERSION) {
            throw new TooOldException(version);
        }
        return version;
    }

    /** Reads only preamble + header; the body bytes stay unread. */
    public static Header readHeader(InputStream in) throws IOException {
        DataInputStream din = in instanceof DataInputStream d ? d : new DataInputStream(in);
        readPreamble(din);
        return readHeaderBody(din);
    }

    /** Serializes a full snapshot (preamble + header + body) in memory. */
    public static byte[] serialize(SaveSnapshot snapshot) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        writeSnapshot(out, snapshot);
        out.flush();
        return baos.toByteArray();
    }

    /** Parses a full snapshot from memory bytes. */
    public static SaveSnapshot deserialize(byte[] bytes) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        int version = readPreamble(in);
        Header header = readHeaderBody(in);
        return readBody(in, header, version);
    }

    /** Parses only the header from memory bytes (slot scan path). */
    public static Header parseHeader(byte[] bytes) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        readPreamble(in);
        return readHeaderBody(in);
    }

    /** Writes preamble + header + body. Caller owns flushing/closing. */
    public static void writeSnapshot(DataOutput out, SaveSnapshot snapshot) throws IOException {
        Objects.requireNonNull(snapshot, "snapshot");
        writePreamble(out);
        writeHeader(out, snapshot.header());
        writeBody(out, snapshot);
    }

    /** Reads preamble + header + body. Caller owns closing. */
    public static SaveSnapshot readSnapshot(InputStream in) throws IOException {
        DataInputStream din = in instanceof DataInputStream d ? d : new DataInputStream(in);
        int version = readPreamble(din);
        Header header = readHeaderBody(din);
        return readBody(din, header, version);
    }

    // Body groups mirror the Java present-state surface (wire spec
    // section 4): stats pools, vitals, loot, worn, spells, journal,
    // globals/dispositions, position, cell, quickkeys, then the
    // per-unit inventory store body and its worn-slot index links.
    // Map entries are written sorted by key for deterministic bytes.
    private static void writeBody(DataOutput out, SaveSnapshot s) throws IOException {
        out.writeInt(s.levelProgress());
        writeIntList(out, s.skillIncreasesForAttribute());
        writeIntList(out, s.skillIncreasesForSpecialization());
        out.writeInt(s.attributes().size());
        for (SaveSnapshot.AttributePool a : s.attributes()) {
            out.writeFloat(a.base());
            out.writeFloat(a.modifier());
            out.writeFloat(a.damage());
        }
        out.writeInt(s.skills().size());
        for (SaveSnapshot.SkillPool skill : s.skills()) {
            out.writeFloat(skill.base());
            out.writeFloat(skill.modifier());
            out.writeFloat(skill.damage());
            out.writeFloat(skill.progress());
        }
        SaveSnapshot.Vitals v = s.vitals();
        out.writeFloat(v.health());
        out.writeFloat(v.magicka());
        out.writeFloat(v.fatigue());
        out.writeFloat(v.baseHealth());
        out.writeFloat(v.baseMagicka());
        out.writeFloat(v.baseFatigue());
        out.writeFloat(v.bonusHealth());
        out.writeFloat(v.bonusMagicka());
        out.writeFloat(v.bonusFatigue());
        writeStringList(out, s.lootIds());
        out.writeInt(s.wornBySlot().size());
        for (var e : sortedIntKeys(s.wornBySlot().entrySet())) {
            out.writeInt(e.getKey());
            writeString(out, e.getValue());
        }
        writeStringList(out, s.spells());
        writeString(out, s.selectedSpell());
        out.writeInt(s.usedPowers().size());
        for (var e : sortedStringKeys(s.usedPowers().entrySet())) {
            writeString(out, e.getKey());
            out.writeDouble(e.getValue());
        }
        out.writeInt(s.journalEntries().size());
        for (io.github.jvmmw.esm.JournalEntry e : s.journalEntries()) {
            writeString(out, e.questId);
            out.writeInt(e.stage);
            writeString(out, e.text);
            writeString(out, e.infoId);
            out.writeInt(e.dayOfMonth);
            out.writeInt(e.month);
            out.writeInt(e.day);
        }
        out.writeInt(s.journalStages().size());
        for (var e : sortedStringKeys(s.journalStages().entrySet())) {
            writeString(out, e.getKey());
            out.writeInt(e.getValue());
        }
        out.writeInt(s.scriptGlobals().size());
        for (var e : sortedStringKeys(s.scriptGlobals().entrySet())) {
            writeString(out, e.getKey());
            out.writeFloat(e.getValue());
        }
        out.writeInt(s.actorDispositions().size());
        for (var e : sortedStringKeys(s.actorDispositions().entrySet())) {
            writeString(out, e.getKey());
            out.writeInt(e.getValue());
        }
        out.writeFloat(s.feetX());
        out.writeFloat(s.feetY());
        out.writeFloat(s.feetZ());
        out.writeFloat(s.yaw());
        out.writeFloat(s.pitch());
        out.writeBoolean(s.thirdPerson());
        out.writeFloat(s.cameraDistance());
        SaveSnapshot.CellDescriptor cell = s.cell();
        out.writeBoolean(cell.interior());
        writeString(out, cell.name());
        out.writeInt(cell.gridX());
        out.writeInt(cell.gridY());
        out.writeBoolean(!s.quickKeys().isEmpty());
        out.writeInt(s.quickKeys().size());
        for (SaveSnapshot.QuickKey k : s.quickKeys()) {
            out.writeInt(k.typeValue());
            writeString(out, k.id());
        }
        // Per-unit inventory store body (InventoryStateCodec.ItemRecord
        // fields, containerstore.cpp:1046-1063 @ f4bec41 writeState
        // order) plus the selected enchant index and worn links.
        InventoryStateCodec.InventoryData inv = s.inventory();
        List<InventoryStateCodec.ItemRecord> items =
                inv.items() == null ? List.of() : inv.items();
        out.writeInt(items.size());
        for (InventoryStateCodec.ItemRecord r : items) {
            writeString(out, r.recordId());
            out.writeInt(r.count());
            out.writeInt(r.chargeInt());
            out.writeFloat(r.chargeFloat());
            out.writeFloat(r.chargeIntRemainder());
            out.writeFloat(r.enchantmentCharge());
            writeString(out, r.soul());
            writeString(out, r.owner());
            writeString(out, r.faction());
            out.writeInt(r.factionRank());
            writeString(out, r.globalVariable());
            ItemRefNum refNum = r.refNum() == null ? ItemRefNum.UNSET : r.refNum();
            out.writeInt(refNum.index);
            out.writeInt(refNum.contentFile);
        }
        out.writeBoolean(inv.selectedEnchantItem() != null);
        if (inv.selectedEnchantItem() != null) {
            out.writeInt(inv.selectedEnchantItem());
        }
        out.writeInt(s.wornByInventoryIndex().size());
        for (var e : sortedIntKeys(s.wornByInventoryIndex().entrySet())) {
            out.writeInt(e.getKey());
            out.writeInt(e.getValue());
        }
        PlacedLockSection.write(out, s.placedLocks());
        // v3 tail (per-actor reputation is save state upstream,
        // components/esm3/npcstats.hpp:39 @ f4bec41): count + sorted
        // entries in the actorDispositions inline shape, AFTER the
        // placed-lock tail so v1/v2 bodies stay byte-identical prefixes.
        out.writeInt(s.actorReputations().size());
        for (var e : sortedStringKeys(s.actorReputations().entrySet())) {
            writeString(out, e.getKey());
            out.writeInt(e.getValue());
        }
        // v4 tail (player reputation is ordinary NPCStats state
        // upstream, components/esm3/npcstats.cpp:78-113 @ f4bec41):
        // one int AFTER the v3 tail so v1–v3 bodies stay
        // byte-identical prefixes.
        out.writeInt(s.playerReputation());
        // v5 tail (player faction ranks; upstream NPCStats serializes
        // member ranks in FARA, esm3/npcstats.cpp @ f4bec41): count +
        // sorted entries AFTER the v4 tail so v1–v4 bodies stay
        // byte-identical prefixes.
        out.writeInt(s.factionRanks().size());
        for (var e : sortedStringKeys(s.factionRanks().entrySet())) {
            writeString(out, e.getKey());
            out.writeInt(e.getValue());
        }
        // v6a tail (per-faction reputation; upstream NPCStats writes
        // FARE skipping zero entries, esm3/npcstats.cpp:93 @ f4bec41):
        // count + sorted entries AFTER the v5 tail so v1–v5 bodies
        // stay byte-identical prefixes. Zero entries are omitted, so
        // an in-memory rep==0 does not round-trip (documented).
        java.util.Map<String, Integer> nonzeroReputations = new java.util.LinkedHashMap<>();
        for (var e : s.factionReputations().entrySet()) {
            if (e.getValue() != null && e.getValue() != 0) {
                nonzeroReputations.put(e.getKey(), e.getValue());
            }
        }
        out.writeInt(nonzeroReputations.size());
        for (var e : sortedStringKeys(nonzeroReputations.entrySet())) {
            writeString(out, e.getKey());
            out.writeInt(e.getValue());
        }
        // v6b tail (expelled factions; upstream FAEX list): count +
        // sorted strings after v6a.
        java.util.List<String> expelledSorted = new java.util.ArrayList<>(s.expelledFactions());
        java.util.Collections.sort(expelledSorted);
        out.writeInt(expelledSorted.size());
        for (String factionId : expelledSorted) {
            writeString(out, factionId);
        }
        // v6c tail (script-disabled placed refs, current cell only):
        // PlacedEnabledSection count+strings after v6b.
        PlacedEnabledSection.write(out, s.placedEnabled());
        // v7 tail (script-disabled placed refs, all visited cells):
        // PlacedEnabledByCellSection count + cellKey/takeKey pairs
        // after v6c, so v1–v6 bodies stay byte-identical prefixes.
        PlacedEnabledByCellSection.write(out, s.placedEnabledByCell());
        // v8 tail (placed locks across all visited cells):
        // PlacedLockByCellSection count + cellKey/takeKey records
        // after v7, so v1–v7 bodies stay byte-identical prefixes.
        PlacedLockByCellSection.write(out, s.placedLocksByCell());
        // v9 tail (bounty + crime ids + witness memory) after v8, so
        // v1-v8 bodies stay byte-identical prefixes.
        WitnessSection.write(out, s.bounty(), s.currentCrimeId(), s.paidCrimeId(),
                s.witnesses());
        // v10 tail (per-ref script locals + global-script registry) after
        // v9, so v1-v9 bodies stay byte-identical prefixes.
        ScriptStateSection.write(out, s.scriptLocals(), s.globalScripts());
        // v11 tail (weather transition state + regional picks) after
        // v10, so v1-v10 bodies stay byte-identical prefixes.
        WeatherSection.write(out, s.weather());
        // v12 tail (book ids already read for their skill) after v11,
        // so v1-v11 bodies stay byte-identical prefixes.
        UsedBooksSection.write(out, s.usedBooks());
        // v13 tail (serialized Lua script state) after v12, so
        // v1-v12 bodies stay byte-identical prefixes.
        LuaStateSection.write(out, s.luaState());
        // v14 tail (player werewolf state) after v13, so v1-v13
        // bodies stay byte-identical prefixes.
        WerewolfSection.write(out, s.werewolf());
        // v15 tail (map fog/explored/markers) after v14, so v1-v14
        // bodies stay byte-identical prefixes.
        MapSection.write(out, s.mapState());
        // v16 tail (known topics + changed faction reactions) after
        // v15, so v1-v15 bodies stay byte-identical prefixes.
        DialogueStateSection.write(out, new DialogueStateSection.Tail(
            s.knownTopics(), s.changedFactionReactions()));
        // v17 tail (per-merchant gold pool + trade time + stock;
        // upstream CreatureStats GOLD/TIME over the container-store
        // inventory, creaturestats.cpp:514-515 @ f4bec41) after v16,
        // so v1-v16 bodies stay byte-identical prefixes.
        MerchantSection.write(out, s.merchants());
        // v18 tail (CSTA deleted/spawned/moved refs + per-cell
        // scalars from an OpenMW save, cellstore.cpp:1034-1093
        // @ f4bec41) after v17, so v1-v17 bodies stay
        // byte-identical prefixes. Empty remainders write four
        // zero counts; absent (pre-v18) reads empty = no-op.
        CellStateRemainderSection.write(out, s.cellRemainders());
        // v19 tail (spawned rot/scale extras + retained moved
        // bodies) after v18, so v1-v18 bodies stay byte-identical
        // prefixes. Default-shaped remainders write two zero
        // counts; pre-v19 reads keep rot 0 / scale 1 and no bodies.
        CellStateRemainderSection.writeV19(out, s.cellRemainders());
        // v20 tail (player Mark recalled position; upstream PLAY
        // MARK composite + marked cell, esm3/player.cpp:18-20,91-95
        // @ f4bec41) after v19, so v1-v19 bodies stay byte-identical
        // prefixes. No mark writes one false boolean; pre-v20 reads
        // the no-mark default.
        MarkedPositionSection.write(out, s.markedPosition());
        // v20 dead-stamp tail (DTIM per-ref death stamps; upstream
        // creaturestats.cpp:251-252 @ f4bec41) last, so the marked
        // tail stays the prefix both workers pinned.
        CellStateRemainderSection.writeV20(out, s.cellRemainders());
        // v21 tail (Batch BT): per-marker creature-levlist state
        // (SPAW/RESP, creaturelevliststate.cpp:18-33 @ f4bec41)
        // last, so every earlier tail stays a byte prefix. An
        // empty list writes one zero count; pre-v21 reads the
        // no-levlist-rows default.
        CellStateRemainderSection.writeV21(out, s.cellRemainders());
    }

    private static SaveSnapshot readBody(DataInput in, Header header, int version) throws IOException {
        int levelProgress = in.readInt();
        List<Integer> incAttr = readIntList(in);
        List<Integer> incSpec = readIntList(in);
        int attrCount = readCount(in, "attributes");
        List<SaveSnapshot.AttributePool> attributes = new ArrayList<>(attrCount);
        for (int i = 0; i < attrCount; i++) {
            attributes.add(new SaveSnapshot.AttributePool(
                    in.readFloat(), in.readFloat(), in.readFloat()));
        }
        int skillCount = readCount(in, "skills");
        List<SaveSnapshot.SkillPool> skills = new ArrayList<>(skillCount);
        for (int i = 0; i < skillCount; i++) {
            skills.add(new SaveSnapshot.SkillPool(
                    in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat()));
        }
        SaveSnapshot.Vitals vitals = new SaveSnapshot.Vitals(
                in.readFloat(), in.readFloat(), in.readFloat(),
                in.readFloat(), in.readFloat(), in.readFloat(),
                in.readFloat(), in.readFloat(), in.readFloat());
        List<String> loot = readStringList(in);
        int wornCount = readCount(in, "worn entries");
        java.util.Map<Integer, String> worn = new java.util.LinkedHashMap<>();
        for (int i = 0; i < wornCount; i++) {
            worn.put(in.readInt(), readString(in));
        }
        List<String> spells = readStringList(in);
        String selected = readString(in);
        int usedCount = readCount(in, "used powers");
        java.util.Map<String, Double> used = new java.util.LinkedHashMap<>();
        for (int i = 0; i < usedCount; i++) {
            used.put(readString(in), in.readDouble());
        }
        int journalCount = readCount(in, "journal entries");
        List<io.github.jvmmw.esm.JournalEntry> journal = new ArrayList<>(journalCount);
        for (int i = 0; i < journalCount; i++) {
            journal.add(new io.github.jvmmw.esm.JournalEntry(
                    readString(in), in.readInt(), readString(in), readString(in),
                    in.readInt(), in.readInt(), in.readInt()));
        }
        int stageCount = readCount(in, "journal stages");
        java.util.Map<String, Integer> stages = new java.util.LinkedHashMap<>();
        for (int i = 0; i < stageCount; i++) {
            stages.put(readString(in), in.readInt());
        }
        int globalCount = readCount(in, "script globals");
        java.util.Map<String, Float> globals = new java.util.LinkedHashMap<>();
        for (int i = 0; i < globalCount; i++) {
            globals.put(readString(in), in.readFloat());
        }
        int dispCount = readCount(in, "dispositions");
        java.util.Map<String, Integer> dispositions = new java.util.LinkedHashMap<>();
        for (int i = 0; i < dispCount; i++) {
            dispositions.put(readString(in), in.readInt());
        }
        float feetX = in.readFloat();
        float feetY = in.readFloat();
        float feetZ = in.readFloat();
        float yaw = in.readFloat();
        float pitch = in.readFloat();
        boolean thirdPerson = in.readBoolean();
        float cameraDistance = in.readFloat();
        boolean interior = in.readBoolean();
        String cellName = readString(in);
        int gridX = in.readInt();
        int gridY = in.readInt();
        boolean hasQuickKeys = in.readBoolean();
        int keyCount = readCount(in, "quickkeys");
        List<SaveSnapshot.QuickKey> quickKeys = new ArrayList<>(keyCount);
        for (int i = 0; i < keyCount; i++) {
            quickKeys.add(new SaveSnapshot.QuickKey(in.readInt(), readString(in)));
        }
        if (!hasQuickKeys && !quickKeys.isEmpty()) {
            throw new CorruptSaveException("quickkeys present flag clear with entries");
        }
        int invCount = readCount(in, "inventory entries");
        List<InventoryStateCodec.ItemRecord> invItems = new ArrayList<>(invCount);
        for (int i = 0; i < invCount; i++) {
            invItems.add(new InventoryStateCodec.ItemRecord(
                    readString(in), in.readInt(), in.readInt(), in.readFloat(),
                    in.readFloat(), in.readFloat(), readString(in), readString(in),
                    readString(in), in.readInt(), readString(in),
                    new ItemRefNum(in.readInt(), in.readInt())));
        }
        Integer selectedEnchant = in.readBoolean() ? in.readInt() : null;
        int wornLinkCount = readCount(in, "worn inventory links");
        java.util.Map<Integer, Integer> wornLinks = new java.util.LinkedHashMap<>();
        for (int i = 0; i < wornLinkCount; i++) {
            wornLinks.put(in.readInt(), in.readInt());
        }
        java.util.List<PlacedLockSection.PlacedLock> placedLocks = version >= 2
                ? PlacedLockSection.read(in) : java.util.List.of();
        java.util.Map<String, Integer> reputations = java.util.Map.of();
        if (version >= 3) {
            int repCount = readCount(in, "reputations");
            reputations = new java.util.LinkedHashMap<>();
            for (int i = 0; i < repCount; i++) {
                reputations.put(readString(in), in.readInt());
            }
        }
        int playerReputation = version >= 4 ? in.readInt() : 0;
        java.util.Map<String, Integer> factionRanks = java.util.Map.of();
        if (version >= 5) {
            int rankCount = readCount(in, "faction ranks");
            factionRanks = new java.util.LinkedHashMap<>();
            for (int i = 0; i < rankCount; i++) {
                factionRanks.put(readString(in), in.readInt());
            }
        }
        java.util.Map<String, Integer> factionReputations = java.util.Map.of();
        java.util.Set<String> expelledFactions = java.util.Set.of();
        java.util.List<PlacedEnabledSection.PlacedEnabled> placedEnabled = java.util.List.of();
        if (version >= 6) {
            int repCount = readCount(in, "faction reputations");
            factionReputations = new java.util.LinkedHashMap<>();
            for (int i = 0; i < repCount; i++) {
                factionReputations.put(readString(in), in.readInt());
            }
            int expelledCount = readCount(in, "expelled factions");
            expelledFactions = new java.util.LinkedHashSet<>();
            for (int i = 0; i < expelledCount; i++) {
                expelledFactions.add(readString(in));
            }
            placedEnabled = PlacedEnabledSection.read(in);
        }
        java.util.List<PlacedEnabledByCellSection.PlacedEnabledByCell> placedEnabledByCell =
                version >= 7 ? PlacedEnabledByCellSection.read(in) : java.util.List.of();
        java.util.List<PlacedLockByCellSection.PlacedLockByCell> placedLocksByCell =
                version >= 8 ? PlacedLockByCellSection.read(in) : java.util.List.of();
        WitnessSection.Tail crimeTail = version >= 9
                ? WitnessSection.read(in) : WitnessSection.Tail.defaults();
        ScriptStateSection.Tail scriptTail = version >= 10
                ? ScriptStateSection.read(in) : ScriptStateSection.Tail.defaults();
        WeatherSection.Tail weatherTail = version >= 11
                ? WeatherSection.read(in) : WeatherSection.Tail.defaults();
        java.util.List<String> usedBooks = version >= 12
                ? UsedBooksSection.read(in) : java.util.List.of();
        java.util.Map<String, Object> luaState = version >= 13
                ? LuaStateSection.read(in) : java.util.Map.of();
        WerewolfSection.Tail werewolfTail = version >= 14
                ? WerewolfSection.read(in) : WerewolfSection.Tail.defaults();
        MapSection.Tail mapTail = version >= 15
                ? MapSection.read(in) : MapSection.Tail.defaults();
        DialogueStateSection.Tail dialogueTail = version >= 16
                ? DialogueStateSection.read(in) : DialogueStateSection.Tail.defaults();
        java.util.List<MerchantSection.MerchantState> merchants = version >= 17
                ? MerchantSection.read(in) : java.util.List.of();
        CellStateRemainders cellRemainders = version >= 18
                ? CellStateRemainderSection.read(in) : CellStateRemainders.empty();
        if (version >= 19) {
            cellRemainders = CellStateRemainderSection.readV19(in, cellRemainders);
        }
        MarkedPositionSection.Tail markedTail = version >= 20
                ? MarkedPositionSection.read(in) : MarkedPositionSection.Tail.defaults();
        if (version >= 20) {
            cellRemainders = CellStateRemainderSection.readV20(in, cellRemainders);
        }
        if (version >= 21) {
            cellRemainders = CellStateRemainderSection.readV21(in, cellRemainders);
        }
        return new SaveSnapshot(header, levelProgress, incAttr, incSpec,
                attributes, skills, vitals, loot, worn, spells, selected, used,
                journal, stages, globals, dispositions, feetX, feetY, feetZ,
                yaw, pitch, thirdPerson, cameraDistance,
                new SaveSnapshot.CellDescriptor(interior, cellName, gridX, gridY),
                hasQuickKeys ? quickKeys : List.of(),
                new InventoryStateCodec.InventoryData(invItems, selectedEnchant),
                wornLinks, placedLocks, reputations, playerReputation, factionRanks,
                factionReputations, expelledFactions, placedEnabled, placedEnabledByCell,
                placedLocksByCell, crimeTail.bounty(), crimeTail.currentCrimeId(),
                crimeTail.paidCrimeId(), crimeTail.witnesses(),
                scriptTail.locals(), scriptTail.globals(), weatherTail, usedBooks, luaState, werewolfTail, mapTail,
                dialogueTail.knownTopics(), dialogueTail.changedFactionReactions(), merchants,
                cellRemainders, markedTail);
    }

    // OpenMW apps/openmw/mwstate/character.cpp:71-79 @ f4bec41:
    // keep ASCII [0-9A-Za-z] (c <= 0x7F && isalnum), else '_', over
    // UTF-8 code points (one '_' per code point). Null reads empty.
    public static String sanitizeFileName(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(input.length());
        input.codePoints().forEach(cp -> {
            boolean alnum = (cp >= '0' && cp <= '9') || (cp >= 'A' && cp <= 'Z')
                    || (cp >= 'a' && cp <= 'z');
            out.append(cp <= 0x7F && alnum ? (char) cp : '_');
        });
        return out.toString();
    }

    // OpenMW character.cpp:84-90 @ f4bec41: base + ext, then
    // base + " - 1" + ext, " - 2", ... until the name is free.
    // Extension here is .jvmsave (upstream .omwsave, deviation).
    public static String uniqueSlotFileName(String sanitizedBase, Predicate<String> fileNameExists) {
        Objects.requireNonNull(fileNameExists, "fileNameExists");
        String base = sanitizedBase == null ? "" : sanitizedBase;
        String candidate = base + EXTENSION;
        int i = 0;
        while (fileNameExists.test(candidate)) {
            candidate = base + " - " + (++i) + EXTENSION;
        }
        return candidate;
    }

    // OpenMW character.cpp:32-40 @ f4bec41: first .esm/.omwgame
    // content file (case-insensitive suffix), else "".
    public static String getFirstGameFile(List<String> contentFiles) {
        if (contentFiles != null) {
            for (String c : contentFiles) {
                if (c != null && (ciEndsWith(c, ".esm") || ciEndsWith(c, ".omwgame"))) {
                    return c;
                }
            }
        }
        return "";
    }

    // OpenMW components/esm3/savedgame.cpp:73-88 @ f4bec41:
    // saved files with no case-insensitive match in available.
    public static List<String> getMissingContentFiles(List<String> savedFiles,
                                                       List<String> availableFiles) {
        List<String> missing = new ArrayList<>();
        if (savedFiles == null) {
            return missing;
        }
        for (String contentFile : savedFiles) {
            boolean found = false;
            if (availableFiles != null) {
                for (String available : availableFiles) {
                    if (available != null && available.equalsIgnoreCase(contentFile)) {
                        found = true;
                        break;
                    }
                }
            }
            if (!found) {
                missing.add(contentFile);
            }
        }
        return missing;
    }

    // OpenMW apps/openmw/mwgui/savegamedialog.cpp:395-414 @ f4bec41
    // (formatTimeplayed). English templates from
    // files/data/l10n/Interface/en.yaml:16-23 @ f4bec41:
    // "{hours} h ", "{minutes} min ", "{seconds} s " (trailing
    // space each). Zero/negative reads "0 s ". Integrator localizes.
    public static String formatTimePlayed(double timeInSeconds) {
        int duration = (int) timeInSeconds;
        if (duration <= 0) {
            return "0 s ";
        }
        StringBuilder result = new StringBuilder();
        int hours = duration / 3600;
        int minutes = (duration / 60) % 60;
        int seconds = duration % 60;
        if (hours != 0) {
            result.append(hours).append(" h ");
        }
        if (minutes != 0) {
            result.append(minutes).append(" min ");
        }
        if (seconds != 0) {
            result.append(seconds).append(" s ");
        }
        return result.toString();
    }

    private static boolean ciEndsWith(String value, String suffix) {
        return value.length() >= suffix.length()
                && value.regionMatches(true, value.length() - suffix.length(), suffix, 0, suffix.length());
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static void writeString(DataOutput out, String value) throws IOException {
        byte[] bytes = nullToEmpty(value).getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static String readString(DataInput in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_STRING_BYTES) {
            throw new CorruptSaveException("Implausible string length " + length);
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static int readCount(DataInput in, String what) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new CorruptSaveException("Implausible " + what + " count " + count);
        }
        return count;
    }

    private static void writeStringList(DataOutput out, List<String> values) throws IOException {
        out.writeInt(values.size());
        for (String value : values) {
            writeString(out, value);
        }
    }

    private static List<String> readStringList(DataInput in) throws IOException {
        int count = readCount(in, "strings");
        List<String> values = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            values.add(readString(in));
        }
        return values;
    }

    private static void writeIntList(DataOutput out, List<Integer> values) throws IOException {
        out.writeInt(values.size());
        for (Integer value : values) {
            out.writeInt(value);
        }
    }

    private static List<Integer> readIntList(DataInput in) throws IOException {
        int count = readCount(in, "ints");
        List<Integer> values = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            values.add(in.readInt());
        }
        return values;
    }

    private static <K, V> List<java.util.Map.Entry<K, V>> sortedStringKeys(
            java.util.Set<java.util.Map.Entry<K, V>> entries) {
        List<java.util.Map.Entry<K, V>> sorted = new ArrayList<>(entries);
        sorted.sort((a, b) -> String.valueOf(a.getKey()).compareTo(String.valueOf(b.getKey())));
        return sorted;
    }

    private static <V> List<java.util.Map.Entry<Integer, V>> sortedIntKeys(
            java.util.Set<java.util.Map.Entry<Integer, V>> entries) {
        List<java.util.Map.Entry<Integer, V>> sorted = new ArrayList<>(entries);
        sorted.sort(java.util.Map.Entry.comparingByKey());
        return sorted;
    }
}
