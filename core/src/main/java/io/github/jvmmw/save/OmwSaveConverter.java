package io.github.jvmmw.save;

import io.github.jvmmw.esm.InventoryStateCodec;
import io.github.jvmmw.esm.ItemRefNum;
import io.github.jvmmw.esm.JournalEntry;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Read-only import of an OpenMW {@code .omwsave} (TES3 stream, format
 * version 37 {@code @ f4bec41}) into a Java {@link SaveSnapshot}.
 * The source bytes are only ever read; nothing here writes files.
 *
 * <p>Format-version gate: upstream loads saves 5..37
 * ({@code formatversion.hpp:34,36} +
 * {@code statemanagerimp.cpp:462-466 @ f4bec41}), but the converted
 * families' layouts vary below 31 (int stats at {@code <=10},
 * {@code statstate.cpp:22-35}; packed flags at {@code <=7},
 * {@code creaturestats.cpp:43-57}; no {@code WWAT}/{@code WWSK} at
 * {@code <=18}, {@code player.cpp:41-80}; plain-string RefIds at
 * {@code <=23}, {@code esmreader.cpp:215-218}; {@code PLCE} as RefId
 * at {@code <=24}, {@code savedgame.cpp:25-28}; cell ids as
 * {@code SPAC}/{@code CIDX} at {@code <=26},
 * {@code esmreader.cpp:104-117} + {@code cellid.cpp:16-31}; object
 * {@code COUN} at {@code <=30}, {@code objectstate.cpp:33-38}), so
 * only 31..37 converts; anything else is refused with an
 * {@link IOException} before a snapshot is built (callers fail open
 * to a normal boot). Within 31..37 no converted family varies: the
 * 31/34/35 thresholds touch active spells/effects this converter
 * does not read, 32 only rebuilds the id index
 * ({@code worldimp.cpp:448-452 @ f4bec41}), and the 36
 * {@code LUAS} path-vs-id branch is handled by the {@code LUAM}
 * reader's version gate ({@code luascripts.cpp:169-176} +
 * {@code formatversion.hpp:33-34 @ f4bec41}).
 *
 * <p>Converted: the {@code SavedGame} header block
 * ({@code savedgame.cpp:17-45}), the {@code PLAY} player record
 * (position, inventory with worn links, attributes, skills, vitals,
 * factions, crime, known spells, birthsign, player cell), changed
 * {@code GLOB} globals, {@code JOUR} journal/topic entries, the
 * {@code WTHR} weather state, per-faction reputation
 * ({@code FARE}, {@code npcstats.cpp:32,93-94 @ f4bec41}), and
 * quest journal stages ({@code QUES},
 * {@code queststate.cpp:9-21 @ f4bec41}) into
 * {@link SaveSnapshot#journalStages()}, and dialogue state
 * ({@code DIAS}, {@code dialoguestate.cpp:9-26 @ f4bec41}) into
 * {@link SaveSnapshot#knownTopics()} /
 * {@link SaveSnapshot#changedFactionReactions()}, and global script
 * state ({@code GSCR},
 * {@code globalscripts.cpp:225-241} +
 * {@code globalscript.cpp:11-44 @ f4bec41}) into
 * {@link SaveSnapshot#globalScripts()}, and changed-cell state
 * ({@code CSTA}, {@code worldmodel.cpp:170-186} +
 * {@code cellstore.cpp:146-175,1029-1044} +
 * {@code objectstate.cpp:53-80 @ f4bec41}): per-ref disabled
 * ({@code ENAB}) and lock/trap ({@code FLTV/KNAM/TNAM/UNAM}) slices
 * into {@link SaveSnapshot#placedEnabledByCell()} /
 * {@link SaveSnapshot#placedLocksByCell()}, keyed by cellKey +
 * {@code CellRef.takeKey()} form. The remaining pieces (deleted
 * count 0 / {@code DELE}, spawned no-content-file refs, moved
 * {@code MVRF} tags, water level, fog flag/textures, respawn
 * stamp) have no snapshot sink yet and are parsed verbatim into
 * {@link Result#cellRemainders()} ({@link CellStateRemainders});
 * the conversion notes counts are unchanged. Per-ref script
 * locals ({@code HLOC} + {@code LOCA} rows,
 * {@code objectstate.cpp:22-26} + {@code locals.cpp:9-20 @ f4bec41})
 * on {@code CSTA} refs are likewise parsed verbatim into
 * {@link Result#refScriptLocals()} ({@link CellRefScriptLocals});
 * the save carries no script id (upstream resolves it from the
 * ref's class at load, {@code livecellref.cpp:71-83 @ f4bec41}),
 * so the integrator resolves it from the ESM. The {@code PLAY}
 * record's own ref ({@code player.cpp:11-12 @ f4bec41}: the player
 * {@code NpcState} ObjectState, {@code npcstate.cpp:8}) and each
 * inventory item ({@code inventorystate.cpp:37-40}) are
 * ObjectStates too ({@code objectstate.cpp:20-26}), so their
 * {@code HLOC} blocks are parsed by the same verbatim path into
 * the same holder under cellKey {@code PLAY}: the player self
 * entry keys on the CSTA takeKey form from its wide {@code FRMR}
 * and {@code DATA} pose, while inventory items key on
 * {@code inv<keptIndex>:refId} (kept index into the converted
 * inventory list, the {@code openToKept} keying the worn links
 * already use) because an in-inventory ref saves no {@code DATA}
 * pose at all ({@code cellref.cpp:247-249 @ f4bec41}). A valid
 * block whose entry cannot be formed (non-string refId, short
 * player {@code FRMR}, or an inventory entry the converter drops)
 * discards its rows and counts once in {@code hlocSkipped}; an
 * absent block never touches the notes.
 * Inventory and spell entries whose RefId is not a plain string
 * (FormId / Generated / Index forms) are dropped and counted in the
 * notes, because resolving them needs a content-file index map.
 * World state (actors {@code NPC_}/ {@code CREA}, active
 * spells/effects) is not converted: cells reload from the ESM like
 * they do for native Java saves (see {@link SaveSnapshot}
 * omissions). The {@code LUAM} Lua-manager record (simulation
 * time, last-generated ref, {@code LUAP} script paths, global
 * script saved data and timers, pending {@code LUAE} events;
 * {@code luamanagerimp.cpp:728-771 @ f4bec41}) is parsed verbatim
 * into {@link Result#luaInputWindow()}
 * ({@link LuaInputWindowSaveState}); the {@code INPU} input record
 * (control toggles only — key/controller bindings save to user
 * config, not the save) and the {@code GMAP}/{@code KEYS}/
 * {@code ASPL}/{@code MARK} window records are captured verbatim
 * raw there too. (The {@code PLAY}-internal {@code MARK} recalled
 * position is a different record: {@code Player::load} reads it
 * after {@code LKEP} into the snapshot's
 * {@code markedPosition} tail, and per-marker creature-levlist
 * {@code SPAW}/{@code RESP} state ({@code creaturelevliststate.cpp:9-23
 * @ f4bec41}) is captured into
 * {@link CellStateRemainders#levListStates()}.) Per-ref local Lua script state inside
 * {@code ObjectState} tails ({@code LUAS} blocks,
 * {@code objectstate.cpp:63 @ f4bec41}) is likewise captured
 * verbatim into the same holder's {@code refScripts} list, keyed
 * like the {@code HLOC} locals above; the {@code CSTA} {@code HLOC}
 * path itself is unchanged.
 *
 * <p>Rotation mapping: OpenMW {@code POS_} euler radians
 * (x=pitch, z=yaw about the TES up axis) map to this port's degrees
 * as {@code yaw = degrees(z) + 180}, {@code pitch = degrees(x)}
 * (forward (cosP*sinY, -cosP*cosY, sinP) in TES coordinates matches
 * a +Y-facing OpenMW actor rotated by z then flipped half a turn).
 */
public final class OmwSaveConverter {

    /** Oldest converted save format (first version whose converted-family layouts match v37). */
    public static final int MIN_SUPPORTED_FORMAT_VERSION = 31;

    /** Newest converted save format ({@code CurrentSaveGameFormatVersion}, formatversion.hpp:34 @ f4bec41). */
    public static final int MAX_SUPPORTED_FORMAT_VERSION = 37;

    /** Last format whose {@code LuaScripts} {@code LUAS} payload is a script-path string, not an int32 id ({@code MaxLuaScriptPathFormatVersion}, formatversion.hpp:33 @ f4bec41). */
    private static final int MAX_LUA_SCRIPT_PATH_FORMAT_VERSION = 36;

    /** Last format whose creature-levlist {@code SPAW} payload is a bare int32 actor index, not a wide FormId ({@code MaxActorIdSaveGameFormatVersion}, formatversion.hpp:31 @ f4bec41). */
    private static final int MAX_ACTOR_ID_SAVE_GAME_FORMAT_VERSION = 34;

    /** Player base identity scanned from an ESM {@code NPC_} record. */
    public record PlayerBase(String raceId, String birthsignId, boolean female,
                             String headId, String hairId, String classId) {
        public static PlayerBase empty() {
            return new PlayerBase("", "", false, "", "", "");
        }
    }

    /** Converted snapshot plus human-readable conversion notes. */
    public record Result(SaveSnapshot snapshot, List<String> notes,
                         CellStateRemainders cellRemainders,
                         CellRefScriptLocals refScriptLocals,
                         LuaInputWindowSaveState luaInputWindow) {

        public Result(SaveSnapshot snapshot, List<String> notes) {
            this(snapshot, notes, CellStateRemainders.empty());
        }

        public Result(SaveSnapshot snapshot, List<String> notes,
                      CellStateRemainders cellRemainders) {
            this(snapshot, notes, cellRemainders, CellRefScriptLocals.empty());
        }

        public Result(SaveSnapshot snapshot, List<String> notes,
                      CellStateRemainders cellRemainders,
                      CellRefScriptLocals refScriptLocals) {
            this(snapshot, notes, cellRemainders, refScriptLocals,
                LuaInputWindowSaveState.empty());
        }

        public Result {
            notes = notes == null ? List.of() : List.copyOf(notes);
            cellRemainders = cellRemainders == null
                ? CellStateRemainders.empty() : cellRemainders;
            refScriptLocals = refScriptLocals == null
                ? CellRefScriptLocals.empty() : refScriptLocals;
            luaInputWindow = luaInputWindow == null
                ? LuaInputWindowSaveState.empty() : luaInputWindow;
        }
    }

    private OmwSaveConverter() {
    }

    /** Converts save bytes with an already-scanned (or empty) base. */
    public static Result convert(byte[] saveBytes, PlayerBase base) throws IOException {
        return convert(saveBytes, base, null);
    }

    // ===== Batch AW W3 (AW3-GSCR-REMAP): local-order overload =====
    /**
     * Converts save bytes, remapping {@code GSCR} {@code FRMR} target
     * content-file indices from the save's master order
     * ({@code statemanagerimp.cpp:80-99,468-470 @ f4bec41}) into
     * {@code localContentFiles} (the current load order, names or
     * paths) via {@link GscrRemapRules}. A null or empty list gates
     * the remap off and keeps the raw save indices byte-identical,
     * which is what the two-arg overload above does.
     */
    public static Result convert(byte[] saveBytes, PlayerBase base,
                                 List<String> localContentFiles) throws IOException {
        return new Parser(saveBytes, base == null ? PlayerBase.empty() : base,
            localContentFiles).run();
    }
    // ===== end Batch AW W3 overload =====

    /** Reads a save file (never writes it) and scans the base record. */
    public static Result convert(Path omwSave, Path esmForBase) throws IOException {
        return convert(omwSave, esmForBase, null);
    }

    /** Path form of the {@link #GscrRemapRules} local-order overload. */
    public static Result convert(Path omwSave, Path esmForBase,
                                 List<String> localContentFiles) throws IOException {
        byte[] bytes = Files.readAllBytes(omwSave);
        PlayerBase base = PlayerBase.empty();
        List<String> scanNotes = new ArrayList<>();
        if (esmForBase != null) {
            try {
                base = scanPlayerBase(esmForBase);
            } catch (Exception e) {
                scanNotes.add("player base scan failed: " + e.getMessage());
            }
        }
        Result result = convert(bytes, base, localContentFiles);
        List<String> notes = new ArrayList<>(result.notes());
        notes.addAll(scanNotes);
        return new Result(result.snapshot(), List.copyOf(notes),
            result.cellRemainders(), result.refScriptLocals(), result.luaInputWindow());
    }

    /**
     * Scans a plugin ESM stream for the {@code NPC_} record named
     * {@code player} and reads race/head/hair/class/sex from it
     * ({@code loadnpc.cpp} subrecords RNAM/BNAM/KNAM/CNAM/ANAM,
     * {@code Female = 0x01}).
     */
    public static PlayerBase scanPlayerBase(Path esm) throws IOException {
        String race = "", head = "", hair = "", clazz = "";
        boolean female = false;
        try (InputStream in = Files.newInputStream(esm)) {
            // Plugin records carry the same 16-byte header as saves
            // (name, size, unused, flags; esmwriter.cpp startRecord).
            byte[] header = new byte[16];
            while (readFully(in, header)) {
                String type = new String(header, 0, 4, StandardCharsets.US_ASCII);
                long size = u32(header, 4);
                if (!type.equals("NPC_") || size > 16L * 1024 * 1024) {
                    skipFully(in, size);
                    continue;
                }
                byte[] rec = in.readNBytes((int) size);
                if (rec.length < size) {
                    break;
                }
                String name = "", rnam = "", bnam = "", knam = "", cnam = "";
                boolean fem = false;
                int p = 0;
                while (p + 8 <= rec.length) {
                    String sub = new String(rec, p, 4, StandardCharsets.US_ASCII);
                    int sz = (int) u32(rec, p + 4);
                    if (sz < 0 || p + 8 + sz > rec.length) {
                        break;
                    }
                    String value = plain(new String(rec, p + 8, sz, StandardCharsets.UTF_8));
                    switch (sub) {
                        case "NAME" -> name = value;
                        case "RNAM" -> rnam = value;
                        case "BNAM" -> bnam = value;
                        case "KNAM" -> knam = value;
                        case "CNAM" -> cnam = value;
                        case "ANAM" -> fem = sz > 0 && (rec[p + 8] & 1) != 0;
                        default -> {
                        }
                    }
                    p += 8 + sz;
                }
                if (name.equalsIgnoreCase("player")) {
                    race = rnam;
                    head = bnam;
                    hair = knam;
                    clazz = cnam;
                    female = fem;
                    break;
                }
            }
        }
        return new PlayerBase(race, "", female, head, hair, clazz);
    }

    private static boolean readFully(InputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int read = in.read(buf, off, buf.length - off);
            if (read < 0) {
                return false;
            }
            off += read;
        }
        return true;
    }

    private static void skipFully(InputStream in, long size) throws IOException {
        long remaining = size;
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped <= 0) {
                if (in.read() < 0) {
                    return;
                }
                skipped = 1;
            }
            remaining -= skipped;
        }
    }

    private static long u32(byte[] b, int off) {
        return (b[off] & 0xffL) | ((b[off + 1] & 0xffL) << 8)
            | ((b[off + 2] & 0xffL) << 16) | ((b[off + 3] & 0xffL) << 24);
    }

    private static String plain(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '\0') {
            end--;
        }
        return value.substring(0, end);
    }

    /** One subrecord view into the save bytes. */
    private record Sub(String name, int off, int size) {
    }

    /** Decoded RefId ({@code esmreader.cpp getRefIdImpl @ f4bec41}). */
    private record RefVal(int kind, String text, int index, int content,
                          long generated, int x, int y) {
        static final int EMPTY = 0;
        static final int STRING = 1;
        static final int FORMID = 2;
        static final int GENERATED = 3;
        static final int INDEX = 4;
        static final int EXTCELL = 5;

        static RefVal empty() {
            return new RefVal(EMPTY, "", 0, -1, 0, 0, 0);
        }

        boolean isString() {
            return kind == STRING && !text.isEmpty();
        }
    }

    /** Ordered subrecord cursor with OpenMW-style optional reads. */
    private static final class Cursor {
        private final List<Sub> subs;
        private int i;

        Cursor(List<Sub> subs) {
            this.subs = subs;
        }

        boolean hasMore() {
            return i < subs.size();
        }

        Sub peek() {
            return hasMore() ? subs.get(i) : null;
        }

        boolean at(String name) {
            Sub p = peek();
            return p != null && p.name().equals(name);
        }

        Sub next() {
            return subs.get(i++);
        }

        Sub take(String name) {
            return at(name) ? next() : null;
        }

        boolean takeOpt(String name) {
            return take(name) != null;
        }

        Sub expect(String name) throws IOException {
            Sub taken = take(name);
            if (taken == null) {
                throw new IOException("Expected subrecord " + name + " at index " + i + " of " + subs.size());
            }
            return taken;
        }

        int find(String name) {
            for (int j = 0; j < subs.size(); j++) {
                if (subs.get(j).name().equals(name)) {
                    return j;
                }
            }
            return -1;
        }
    }

    private static final class Parser {
        private final byte[] b;
        private final PlayerBase base;
        // Batch AW W3 (AW3-GSCR-REMAP): current load order for the
        // GSCR FRMR remap; null = gated off (raw save indices kept).
        private final List<String> localContentFiles;
        private final List<String> notes = new ArrayList<>();

        // SAVE header fields.
        private String playerName = "";
        private int playerLevel = 1;
        private String classId = "";
        private String className = "";
        private String cellName = "";
        private float gameHour;
        private int epochDay;
        private int epochMonth;
        private int epochYear;
        private double timePlayed;
        private String description = "";
        private int currentDay;
        private float headerHealth;
        private float headerMaxHealth;
        private int formatVersion;
        private final List<String> masters = new ArrayList<>();

        // PLAY fields.
        private final float[] pos = new float[3];
        private final float[] rot = new float[3];
        private boolean havePos;
        private final List<InventoryStateCodec.ItemRecord> items = new ArrayList<>();
        private final Map<Integer, Integer> openToKept = new LinkedHashMap<>();
        private final Map<Integer, Integer> wornByIndex = new LinkedHashMap<>();
        private Integer selectedEnchant;
        private final Map<String, Integer> factionRanks = new LinkedHashMap<>();
        private final Map<String, Integer> factionReputations = new LinkedHashMap<>();
        private final Set<String> expelled = new LinkedHashSet<>();
        private final List<SaveSnapshot.SkillPool> skills = new ArrayList<>();
        private final List<SaveSnapshot.AttributePool> attributes = new ArrayList<>();
        private final float[] dynBase = new float[3];
        private final float[] dynMod = new float[3];
        private final float[] dynCurrent = new float[3];
        private int bounty;
        private int reputation;
        private int levelProgress;
        private final List<Integer> skillIncreases = new ArrayList<>();
        private final List<Integer> specIncreases = new ArrayList<>();
        private final List<String> usedBooks = new ArrayList<>();
        private int npcCrimeId = -1;
        private boolean werewolf;
        private int werewolfKills;
        private final List<String> spells = new ArrayList<>();
        private int skippedItems;
        private int skippedSpells;

        // Tail-scan fields.
        private String birthsign = "";
        private Integer tailCrimeId;
        private Integer paidCrimeId;
        private final float[] werewolfAttrs = new float[8];
        private final float[] werewolfSkills = new float[27];
        private String selectedSpell = "";
        private SaveSnapshot.CellDescriptor cellDescriptor;

        // Other records.
        private WeatherSection.Tail weatherTail;
        private final Map<String, Float> globals = new LinkedHashMap<>();
        private final List<JournalEntry> journal = new ArrayList<>();
        private final Map<String, Integer> journalStages = new LinkedHashMap<>();
        private final Set<String> knownTopics = new LinkedHashSet<>();
        private final Map<String, Map<String, Integer>> changedFactionReactions =
            new LinkedHashMap<>();
        private final Map<String, ScriptStateSection.SavedGlobal> globalScriptsById =
            new LinkedHashMap<>();
        private int globalScriptSkipped;
        private final List<PlacedEnabledByCellSection.PlacedEnabledByCell> cellDisabled =
            new ArrayList<>();
        private final List<PlacedLockByCellSection.PlacedLockByCell> cellLocks =
            new ArrayList<>();
        private int cstaCells;
        private int cellSkipped;
        private int cellDeleted;
        private int cellSpawned;
        private int cellMoved;
        private int cellFog;
        private final List<CellStateRemainders.DeletedRef> deletedRefs =
            new ArrayList<>();
        private final List<CellStateRemainders.SpawnedRef> spawnedRefs =
            new ArrayList<>();
        private final List<CellStateRemainders.MovedRef> movedRefs =
            new ArrayList<>();
        private final List<CellStateRemainders.CellScalars> cellScalars =
            new ArrayList<>();
        private final List<CellStateRemainders.MovedBody> movedBodies =
            new ArrayList<>();
        private final List<CellStateRemainders.DeadStamp> deadStamps =
            new ArrayList<>();
        private final List<CellStateRemainders.LevListState> levListStates =
            new ArrayList<>();
        // PLAY MARK capture (player.cpp:18-20 load @ f4bec41): null
        // = absent (snapshot reads the no-mark default).
        private MarkedPositionSection.Tail markedTail;
        private int markSkipped;
        // Per-CSTA source bodies awaiting their MVRF tag (tags
        // follow bodies in the same record, cellstore.cpp:1034-1043
        // @ f4bec41); cleared at each CSTA start.
        private final List<MovedCandidate> movedCandidates = new ArrayList<>();
        private final List<CellRefScriptLocals.Entry> refLocals =
            new ArrayList<>();
        private int hlocSkipped;
        // Batch AY W2: LUAM + INPU/window verbatim capture.
        private boolean luaSeen;
        private boolean luaHasSimulationTime;
        private double luaSimulationTime;
        private boolean luaHasLastGenerated;
        private int luaLastGeneratedIndex;
        private int luaLastGeneratedContentFile;
        private final List<String> luaScriptPaths = new ArrayList<>();
        private final List<LuaInputWindowSaveState.GlobalScript> luaGlobalScripts = new ArrayList<>();
        private final List<LuaInputWindowSaveState.LuaEvent> luaEvents = new ArrayList<>();
        private final List<LuaInputWindowSaveState.RawRecord> luaInputRecords = new ArrayList<>();
        private final List<LuaInputWindowSaveState.RawRecord> luaWindowRecords = new ArrayList<>();
        private final List<LuaInputWindowSaveState.RefScripts> luaRefScripts = new ArrayList<>();
        private int luaSkipped;
        private int journalSkipped;
        private int questSkipped;
        private int questsFinished;
        private int dialogueSkipped;

        Parser(byte[] bytes, PlayerBase base, List<String> localContentFiles) {
            this.b = bytes;
            this.base = base;
            this.localContentFiles =
                localContentFiles == null ? null : List.copyOf(localContentFiles);
        }

        Result run() throws IOException {
            if (b.length < 16 || !"TES3".equals(str(0, 4))) {
                throw new IOException("Not an OpenMW save (missing TES3 record)");
            }
            int off = 0;
            while (off + 16 <= b.length) {
                String type = str(off, 4);
                int size = i32(off + 4);
                if (size < 0 || off + 16L + size > b.length) {
                    throw new IOException("Truncated record " + type + " at " + off);
                }
                List<Sub> subs = subs(off + 16, size);
                switch (type) {
                    case "TES3" -> readHeader(subs);
                    case "SAVE" -> readSavedGame(subs);
                    case "PLAY" -> readPlayer(subs);
                    case "GLOB" -> readGlobal(subs);
                    case "JOUR" -> readJournal(subs);
                    case "QUES" -> readQuest(subs);
                    case "DIAS" -> readDialogueState(subs);
                    case "GSCR" -> readGlobalScript(subs);
                    case "CSTA" -> readCellState(subs);
                    case "WTHR" -> readWeather(subs);
                    case "LUAM" -> readLuaManager(subs);
                    case "INPU" -> captureRawRecord("INPU", subs, luaInputRecords);
                    case "GMAP", "KEYS", "ASPL", "MARK" -> captureRawRecord(type, subs, luaWindowRecords);
                    default -> {
                    }
                }
                off += 16 + size;
            }
            if (formatVersion < MIN_SUPPORTED_FORMAT_VERSION
                    || formatVersion > MAX_SUPPORTED_FORMAT_VERSION) {
                throw new IOException("Unsupported OpenMW save format version " + formatVersion
                    + " (supported " + MIN_SUPPORTED_FORMAT_VERSION + ".."
                    + MAX_SUPPORTED_FORMAT_VERSION + ")");
            }
            return new Result(buildSnapshot(), List.copyOf(notes),
                buildRemainders(), buildRefLocals(), buildLuaInputWindow());
        }

        // ---- byte helpers ----

        private String str(int off, int len) {
            return new String(b, off, len, StandardCharsets.US_ASCII);
        }

        private String text(int off, int len) {
            return plain(new String(b, off, len, StandardCharsets.UTF_8));
        }

        private int i32(int off) {
            return (int) u32(b, off);
        }

        private float f32(int off) {
            return Float.intBitsToFloat(i32(off));
        }

        private double f64(int off) {
            long bits = (u32(b, off)) | (u32(b, off + 4) << 32);
            return Double.longBitsToDouble(bits);
        }

        private String plainSub(Sub sub) {
            return text(sub.off(), sub.size());
        }

        private int intSub(Sub sub) {
            return sub.size() >= 4 ? i32(sub.off()) : 0;
        }

        private float floatSub(Sub sub) {
            return sub.size() >= 4 ? f32(sub.off()) : 0f;
        }

        private byte[] bytesSub(Sub sub) {
            return Arrays.copyOfRange(b, sub.off(), sub.off() + sub.size());
        }

        private List<Sub> subs(int dataOff, int size) {
            List<Sub> out = new ArrayList<>();
            int p = dataOff;
            int end = dataOff + size;
            while (p + 8 <= end) {
                String name = str(p, 4);
                int sz = i32(p + 4);
                if (sz < 0 || p + 8 + sz > end) {
                    break;
                }
                out.add(new Sub(name, p + 8, sz));
                p += 8 + sz;
            }
            return out;
        }

        private RefVal refid(Sub sub) {
            if (sub.size() < 1) {
                return RefVal.empty();
            }
            int tag = b[sub.off()] & 0xff;
            return switch (tag) {
                case 0 -> RefVal.empty();
                case 1 -> {
                    int stored = sub.size() >= 5 ? i32(sub.off() + 1) : 0;
                    int len = Math.max(0, Math.min(stored, sub.size() - 5));
                    yield new RefVal(RefVal.STRING, text(sub.off() + 5, len), 0, -1, 0, 0, 0);
                }
                case 2 -> new RefVal(RefVal.STRING, text(sub.off() + 1, sub.size() - 1), 0, -1, 0, 0, 0);
                case 3 -> sub.size() >= 9
                    ? new RefVal(RefVal.FORMID, "", i32(sub.off() + 1), i32(sub.off() + 5), 0, 0, 0)
                    : RefVal.empty();
                case 4 -> sub.size() >= 9
                    ? new RefVal(RefVal.GENERATED, "", 0, -1,
                        (u32(b, sub.off() + 1)) | (u32(b, sub.off() + 5) << 32), 0, 0)
                    : RefVal.empty();
                case 5 -> sub.size() >= 9
                    ? new RefVal(RefVal.INDEX, str(sub.off() + 1, 4), i32(sub.off() + 5), -1, 0, 0, 0)
                    : RefVal.empty();
                case 6 -> sub.size() >= 9
                    ? new RefVal(RefVal.EXTCELL, "", 0, -1, 0, i32(sub.off() + 1), i32(sub.off() + 5))
                    : RefVal.empty();
                default -> RefVal.empty();
            };
        }

        private String refidString(Sub sub) {
            RefVal value = refid(sub);
            return value.isString() ? value.text() : "";
        }

        // ---- TES3 / SAVE / GLOB / JOUR records ----

        private void readHeader(List<Sub> subs) {
            for (Sub sub : subs) {
                switch (sub.name()) {
                    case "FORM" -> formatVersion = intSub(sub);
                    case "MAST" -> masters.add(plainSub(sub));
                    default -> {
                    }
                }
            }
        }

        private void readSavedGame(List<Sub> subs) {
            for (Sub sub : subs) {
                switch (sub.name()) {
                    case "PLNA" -> playerName = plainSub(sub);
                    case "PLLE" -> playerLevel = intSub(sub);
                    case "PLCL" -> classId = refidString(sub);
                    case "PLCN" -> className = plainSub(sub);
                    case "PLCE" -> cellName = plainSub(sub);
                    case "DESC" -> description = plainSub(sub);
                    case "CDAY" -> currentDay = intSub(sub);
                    case "CHLT" -> headerHealth = floatSub(sub);
                    case "MHLT" -> headerMaxHealth = floatSub(sub);
                    case "TIME" -> timePlayed = sub.size() >= 8 ? f64(sub.off()) : floatSub(sub);
                    case "TSTM" -> {
                        if (sub.size() >= 16) {
                            gameHour = f32(sub.off());
                            epochDay = i32(sub.off() + 4);
                            epochMonth = i32(sub.off() + 8);
                            epochYear = i32(sub.off() + 12);
                        }
                    }
                    default -> {
                    }
                }
            }
        }

        private void readGlobal(List<Sub> subs) {
            String name = "";
            Float value = null;
            for (Sub sub : subs) {
                switch (sub.name()) {
                    case "NAME" -> name = refidString(sub);
                    case "FLTV" -> value = floatSub(sub);
                    case "SHRT" -> value = sub.size() >= 2
                        ? (float) (short) ((b[sub.off()] & 0xff) | ((b[sub.off() + 1] & 0xff) << 8))
                        : null;
                    case "LNGV" -> value = (float) intSub(sub);
                    default -> {
                    }
                }
            }
            if (!name.isEmpty() && value != null) {
                globals.put(name, value);
            }
        }

        private void readJournal(List<Sub> subs) {
            // JournalEntry::load (journalentry.cpp:11-14 @ f4bec41):
            // JETY type (0 journal, 1 topic, 2 quest), YETO topic,
            // YEIN info, TEXT, optional JEDA/JEMO/JEDM stamps.
            int type = 0;
            String topic = "";
            String info = "";
            String text = "";
            int day = 0;
            int month = 0;
            int dayOfMonth = 0;
            for (Sub sub : subs) {
                switch (sub.name()) {
                    case "JETY" -> type = intSub(sub);
                    case "YETO" -> topic = refidString(sub);
                    case "YEIN" -> info = refidString(sub);
                    case "TEXT" -> text = plainSub(sub);
                    case "JEDA" -> day = intSub(sub);
                    case "JEMO" -> month = intSub(sub);
                    case "JEDM" -> dayOfMonth = intSub(sub);
                    default -> {
                    }
                }
            }
            if (type == 1) {
                if (!topic.isEmpty()) {
                    // Native knownTopics are lowercase ids; match
                    // so JOUR and DIAS topics merge into one entry.
                    knownTopics.add(topic.toLowerCase(java.util.Locale.ROOT));
                }
            } else if (type == 2 && !topic.isEmpty()) {
                journal.add(new JournalEntry(topic, 0, text, info, dayOfMonth, month, day));
            } else {
                journalSkipped++;
            }
        }

        private void readQuest(List<Sub> subs) {
            // QuestState::load (queststate.cpp:9-21 @ f4bec41):
            // YETO topic RefId, QSTA int32 index, QFIN uchar finished.
            // Written once per quest before its JOUR entries
            // (journalimp.cpp:171-188); a duplicate applies its index
            // over the earlier state (journalimp.cpp:249-253), so the
            // last record wins here too. Keys lowercase to match the
            // native journalStages convention. The finished flag has
            // no snapshot sink (native saves drop it the same way);
            // it is only counted. Fail-open: a missing topic or a
            // missing/short QSTA drops the record like other families.
            String topic = "";
            Integer state = null;
            int finished = 0;
            for (Sub sub : subs) {
                switch (sub.name()) {
                    case "YETO" -> topic = refidString(sub);
                    case "QSTA" -> state = sub.size() >= 4 ? intSub(sub) : null;
                    case "QFIN" -> finished = sub.size() >= 1 ? b[sub.off()] & 0xff : 0;
                    default -> {
                    }
                }
            }
            if (topic.isEmpty() || state == null) {
                questSkipped++;
                return;
            }
            journalStages.put(topic.toLowerCase(java.util.Locale.ROOT), state);
            if (finished != 0) {
                questsFinished++;
            }
        }

        private void readDialogueState(List<Sub> subs) {
            // DialogueState::load (dialoguestate.cpp:9-26 @ f4bec41):
            // TOPI topic RefIds, then FACT{REA2 RefId + INTV int32}
            // groups. Written once after the JOUR/QUES records
            // (statemanagerimp.cpp:313-314 @ f4bec41), so file-order
            // insertion merges DIAS topics after JOUR-derived ones.
            // Ids lowercase to the native sink convention
            // (dialoguestate.hpp:18,22), as with QUES keys. Fail-open:
            // an unusable TOPI and each incomplete/invalid reaction
            // pair (no FACT/REA2, short INTV) drops and counts; a
            // repeated pair (or DIAS record) overwrites per pair,
            // like QUES duplicates, instead of upstream's wholesale
            // map replace (dialoguemanagerimp.cpp:698 @ f4bec41).
            String faction = "";
            String faction2 = null;
            for (Sub sub : subs) {
                switch (sub.name()) {
                    case "TOPI" -> {
                        String topic = refidString(sub);
                        if (topic.isEmpty()) {
                            dialogueSkipped++;
                        } else {
                            knownTopics.add(topic.toLowerCase(java.util.Locale.ROOT));
                        }
                    }
                    case "FACT" -> {
                        if (faction2 != null) {
                            dialogueSkipped++;
                            faction2 = null;
                        }
                        faction = refidString(sub).toLowerCase(java.util.Locale.ROOT);
                    }
                    case "REA2" -> {
                        if (faction2 != null) {
                            dialogueSkipped++;
                        }
                        faction2 = refidString(sub).toLowerCase(java.util.Locale.ROOT);
                    }
                    case "INTV" -> {
                        if (faction2 == null || faction.isEmpty()
                                || faction2.isEmpty() || sub.size() < 4) {
                            dialogueSkipped++;
                        } else {
                            changedFactionReactions
                                .computeIfAbsent(faction, k -> new LinkedHashMap<>())
                                .put(faction2, intSub(sub));
                        }
                        faction2 = null;
                    }
                    default -> {
                    }
                }
            }
            if (faction2 != null) {
                dialogueSkipped++;
            }
        }

        private void readGlobalScript(List<Sub> subs) {
            // GlobalScript::load (globalscript.cpp:11-30 @ f4bec41):
            // NAME RefId, LOCA locals (locals.cpp:9-20; one Format_Local
            // Variant value sub per name: INTV int32, FLTV float,
            // STTV int16; variant.cpp:132-151, variantimp.cpp:93-107
            // @ f4bec41), optional RUN_ int32, optional TARG RefId,
            // optional wide FRMR FormId (index + contentFile). One
            // record per registered script (globalscripts.cpp:225-241
            // @ f4bec41). Ids lowercase to the native sink convention
            // (globalscript.hpp:17 "must be lowercase"), as with QUES
            // keys; LOCA names stay verbatim (plain strings, not
            // RefIds; the apply side matches declarations). Fail-open
            // like DIAS: a missing/non-string NAME drops the record;
            // each malformed local or tail piece (unknown/short value
            // sub, short RUN_/FRMR, non-string TARG) drops and counts
            // while the rest survives. Duplicates last-wins per id
            // (QUES map idiom). Raw index/content are kept here; the
            // save-to-local content-file remap
            // (esmreader.cpp:90-100 @ f4bec41) runs in buildSnapshot
            // via GscrRemapRules when a local load order is supplied
            // (Batch AW W3, AW3-GSCR-REMAP).
            String id = "";
            boolean running = false;
            String targetId = "";
            int targetRefIndex = 0;
            int targetRefContentFile = -1;
            List<ScriptStateSection.SavedVar> variables = new ArrayList<>();
            for (int k = 0; k < subs.size(); k++) {
                Sub sub = subs.get(k);
                switch (sub.name()) {
                    case "NAME" -> id = refidString(sub);
                    case "LOCA" -> {
                        String varName = plainSub(sub);
                        Sub valueSub = k + 1 < subs.size() ? subs.get(++k) : null;
                        if (valueSub != null && valueSub.name().equals("INTV")
                                && valueSub.size() >= 4) {
                            variables.add(new ScriptStateSection.SavedVar(
                                varName, (byte) 1, intSub(valueSub), 0f));
                        } else if (valueSub != null && valueSub.name().equals("FLTV")
                                && valueSub.size() >= 4) {
                            variables.add(new ScriptStateSection.SavedVar(
                                varName, (byte) 2, 0, floatSub(valueSub)));
                        } else if (valueSub != null && valueSub.name().equals("STTV")
                                && valueSub.size() >= 2) {
                            int shortValue = (short) ((b[valueSub.off()] & 0xff)
                                | ((b[valueSub.off() + 1] & 0xff) << 8));
                            variables.add(new ScriptStateSection.SavedVar(
                                varName, (byte) 0, shortValue, 0f));
                        } else {
                            globalScriptSkipped++;
                        }
                    }
                    case "RUN_" -> {
                        if (sub.size() >= 4) {
                            running = intSub(sub) != 0;
                        } else {
                            globalScriptSkipped++;
                        }
                    }
                    case "TARG" -> {
                        RefVal target = refid(sub);
                        if (target.isString()) {
                            targetId = target.text().toLowerCase(java.util.Locale.ROOT);
                        } else if (target.kind() != RefVal.EMPTY) {
                            globalScriptSkipped++;
                        }
                    }
                    case "FRMR" -> {
                        if (sub.size() >= 8) {
                            targetRefIndex = i32(sub.off());
                            targetRefContentFile = i32(sub.off() + 4);
                        } else {
                            globalScriptSkipped++;
                        }
                    }
                    default -> {
                    }
                }
            }
            if (id.isEmpty()) {
                globalScriptSkipped++;
                return;
            }
            String key = id.toLowerCase(java.util.Locale.ROOT);
            globalScriptsById.put(key, new ScriptStateSection.SavedGlobal(
                key, running, targetId, targetRefIndex, targetRefContentFile, variables));
        }

        private String cellKeyOf(RefVal cell) {
            if (cell.kind() == RefVal.EXTCELL) {
                return "E:" + cell.x() + "," + cell.y();
            }
            if (cell.isString()) {
                return "I:" + cell.text();
            }
            return null;
        }

        private void readCellState(List<Sub> subs) {
            movedCandidates.clear();
            // WorldModel::writeCell (worldmodel.cpp:170-186 @ f4bec41):
            // NAME cellId (writeCellId; interior string / exterior grid
            // at format 37), CellState subs (WLVL float, HFOW int32,
            // RESP TimeStamp hour+day; cellstate.cpp:9-31 +
            // timestamp.cpp:9), optional fog (BOUN/ANGL/CNTR/FTEX,
            // fogstate.cpp:59-87; read only when HFOW != 0,
            // worldmodel.cpp:514-515), then OBJE ref groups
            // (cellstore.cpp:146-175) and MVRF tags
            // (cellstore.cpp:1029-1044). The disabled (ENAB,
            // objectstate.cpp:65-66) and lock (FLTV/KNAM/TNAM/UNAM,
            // cellref.cpp:231-245) slices keep their snapshot sinks;
            // deleted (NAM9 count 0 / DELE, cellref.cpp:109-111,144-148),
            // spawned (wide FRMR content file -1, formid.hpp:18),
            // moved, fog, water and respawn pieces are parsed
            // verbatim into CellStateRemainders at the same points
            // the AS counts increment, so the notes counts are
            // unchanged. Fail-open like DIAS/GSCR: an undecodable
            // cell NAME drops the record; a malformed ref drops to
            // the next OBJE/MVRF boundary; each malformed scalar/fog/
            // MVRF piece drops and counts as skipped while the rest
            // of the cell survives. Refs key on the DATA pose (the
            // ESM start pose for an unmoved ref), matching
            // CellRef.takeKey(). Duplicate scalar subs: last wins,
            // like QUES duplicates.
            cstaCells++;
            Cursor cursor = new Cursor(subs);
            Sub cellSub = cursor.take("NAME");
            if (cellSub == null) {
                cellSkipped++;
                return;
            }
            String cellKey = cellKeyOf(refid(cellSub));
            if (cellKey == null) {
                cellSkipped++;
                return;
            }
            boolean hasWater = false;
            float water = 0f;
            boolean hasFogFlag = false;
            int fogFlag = 0;
            boolean hasRespawn = false;
            float respawnHour = 0f;
            int respawnDay = 0;
            boolean hasBounds = false;
            float bMinX = 0f;
            float bMinY = 0f;
            float bMaxX = 0f;
            float bMaxY = 0f;
            boolean hasAngle = false;
            float angle = 0f;
            boolean hasCenter = false;
            float centerX = 0f;
            float centerY = 0f;
            List<CellStateRemainders.FogTexture> fogTextures = new ArrayList<>();
            boolean anyScalar = false;
            while (cursor.hasMore()) {
                if (cursor.at("OBJE")) {
                    cursor.next();
                    readCellRef(cursor, cellKey);
                } else if (cursor.at("MVRF")) {
                    Sub mvrf = cursor.next();
                    Sub targetSub = cursor.take("NAME");
                    cellMoved++;
                    String targetKey = targetSub == null ? null
                        : cellKeyOf(refid(targetSub));
                    if (mvrf.size() >= 8 && targetKey != null) {
                        int movedIndex = i32(mvrf.off());
                        int movedContent = i32(mvrf.off() + 4);
                        movedRefs.add(new CellStateRemainders.MovedRef(
                            cellKey, targetKey, movedIndex, movedContent));
                        // A changed moved ref saved its body as an
                        // ordinary OBJE earlier in this same CSTA
                        // (cellstore.cpp:146-175 @ f4bec41); retain
                        // it keyed to this tag. No body = unchanged
                        // move, rebuilt from ESM downstream.
                        for (MovedCandidate candidate : movedCandidates) {
                            if (candidate.refIndex() == movedIndex
                                    && candidate.refContentFile() == movedContent) {
                                movedBodies.add(new CellStateRemainders.MovedBody(
                                    cellKey, targetKey, movedIndex, movedContent,
                                    candidate.refId(), candidate.takeKey(),
                                    candidate.posX(), candidate.posY(), candidate.posZ(),
                                    candidate.rotX(), candidate.rotY(), candidate.rotZ(),
                                    candidate.scale(), candidate.count()));
                                break;
                            }
                        }
                    } else {
                        cellSkipped++;
                    }
                } else if (cursor.at("WLVL")) {
                    Sub s = cursor.next();
                    if (s.size() >= 4) {
                        hasWater = true;
                        water = floatSub(s);
                        anyScalar = true;
                    } else {
                        cellSkipped++;
                    }
                } else if (cursor.at("HFOW")) {
                    Sub fog = cursor.next();
                    if (fog.size() >= 4) {
                        hasFogFlag = true;
                        fogFlag = intSub(fog);
                        anyScalar = true;
                        if (fogFlag != 0) {
                            cellFog++;
                        }
                    } else {
                        cellSkipped++;
                    }
                } else if (cursor.at("RESP")) {
                    Sub s = cursor.next();
                    if (s.size() >= 8) {
                        hasRespawn = true;
                        respawnHour = f32(s.off());
                        respawnDay = i32(s.off() + 4);
                        anyScalar = true;
                    } else {
                        cellSkipped++;
                    }
                } else if (cursor.at("BOUN")) {
                    Sub s = cursor.next();
                    if (s.size() >= 16) {
                        hasBounds = true;
                        bMinX = f32(s.off());
                        bMinY = f32(s.off() + 4);
                        bMaxX = f32(s.off() + 8);
                        bMaxY = f32(s.off() + 12);
                        anyScalar = true;
                    } else {
                        cellSkipped++;
                    }
                } else if (cursor.at("ANGL")) {
                    Sub s = cursor.next();
                    if (s.size() >= 4) {
                        hasAngle = true;
                        angle = floatSub(s);
                        anyScalar = true;
                    } else {
                        cellSkipped++;
                    }
                } else if (cursor.at("CNTR")) {
                    Sub s = cursor.next();
                    if (s.size() >= 8) {
                        hasCenter = true;
                        centerX = f32(s.off());
                        centerY = f32(s.off() + 4);
                        anyScalar = true;
                    } else {
                        cellSkipped++;
                    }
                } else if (cursor.at("FTEX")) {
                    Sub s = cursor.next();
                    if (s.size() >= 8) {
                        fogTextures.add(new CellStateRemainders.FogTexture(
                            i32(s.off()), i32(s.off() + 4),
                            Arrays.copyOfRange(b, s.off() + 8, s.off() + s.size())));
                        anyScalar = true;
                    } else {
                        cellSkipped++;
                    }
                } else {
                    cursor.next();
                }
            }
            if (anyScalar) {
                cellScalars.add(new CellStateRemainders.CellScalars(
                    cellKey, hasWater, water, hasFogFlag, fogFlag,
                    hasRespawn, respawnHour, respawnDay,
                    hasBounds, bMinX, bMinY, bMaxX, bMaxY,
                    hasAngle, angle, hasCenter, centerX, centerY,
                    fogTextures));
            }
        }

        private void skipToRefBoundary(Cursor cursor) {
            while (cursor.hasMore() && !cursor.at("OBJE") && !cursor.at("MVRF")) {
                cursor.next();
            }
        }

        private void readCellRef(Cursor cursor, String cellKey) {
            // ObjectState::load order (objectstate.cpp:14-51): wide
            // FRMR + NAME (loadIdImpl, cellref.cpp:20-45), loadData
            // subs, HLOC locals (parsed verbatim into
            // CellRefScriptLocals, see readHlocLocals), Lua scripts
            // (parsed verbatim into the holder's refScripts, see
            // readRefLuaScripts), ENAB,
            // POS_, FLAG, animation, HCUS, then a type-specific
            // tail this converter skips apart from the dead-state
            // capture below (CreatureStats AFLG/DTIM).
            cursor.takeOpt("NAM0");
            Sub frmr = cursor.take("FRMR");
            if (frmr == null || frmr.size() < 8) {
                cellSkipped++;
                skipToRefBoundary(cursor);
                return;
            }
            int refIndex = i32(frmr.off());
            int refContent = i32(frmr.off() + 4);
            if (!cursor.at("NAME")) {
                cellSkipped++;
                skipToRefBoundary(cursor);
                return;
            }
            RefVal id = refid(cursor.next());
            if (!id.isString()) {
                cellSkipped++;
                skipToRefBoundary(cursor);
                return;
            }
            EntryData data = readLoadData(cursor);
            List<ScriptStateSection.SavedVar> hlocVars = readHlocLocals(cursor);
            List<LuaInputWindowSaveState.LocalScript> luaScripts = readRefLuaScripts(cursor);
            boolean disabled = false;
            Sub enab = cursor.take("ENAB");
            if (enab != null) {
                if (enab.size() >= 4) {
                    disabled = intSub(enab) == 0;
                } else {
                    cellSkipped++;
                }
            }
            // POS_ live-pose override (objectstate.cpp:40-41):
            // the effective pose of this ref, replacing DATA when
            // a well-formed composite is present. takeKey below
            // stays DATA-based (the save identity).
            float effPosX = data.pos[0];
            float effPosY = data.pos[1];
            float effPosZ = data.pos[2];
            float effRotX = data.pos[3];
            float effRotY = data.pos[4];
            float effRotZ = data.pos[5];
            Sub posSub = cursor.take("POS_");
            if (posSub != null && posSub.size() >= 24) {
                effPosX = f32(posSub.off());
                effPosY = f32(posSub.off() + 4);
                effPosZ = f32(posSub.off() + 8);
                effRotX = f32(posSub.off() + 12);
                effRotY = f32(posSub.off() + 16);
                effRotZ = f32(posSub.off() + 20);
            }
            cursor.takeOpt("FLAG");
            while (cursor.at("ANIS")) {
                cursor.next();
                cursor.takeOpt("TIME");
                cursor.takeOpt("ABST");
                cursor.takeOpt("COUN");
            }
            cursor.takeOpt("HCUS");
            // Per-ref CreatureStats tail dead-state capture: the
            // AFLG Dead bit (0x0001, creaturestats.hpp:55 @ f4bec41)
            // and the DTIM mTimeOfDeath TimeStamp (float hour +
            // int32 day, timestamp.cpp:9; load defaults 0/0,
            // creaturestats.cpp:101-104). Everything else in the
            // tail keeps skipping to the next ref boundary;
            // duplicate AFLG/DTIM subs read last-wins, like the
            // CSTA scalars above.
            //
            // Per-ref CreatureLevListState tail capture (after
            // ObjectState::load, creaturelevliststate.cpp:18-22
            // load / :29-33 save @ f4bec41): SPAW spawned-actor
            // FormId (wide index+content at format >34, bare
            // int32 index with content -1 at <=34,
            // formatversion.hpp:31) and RESP mSpawn bool (1 byte;
            // absent reads false). Well-formed SPAW/RESP only;
            // duplicate subs read last-wins like AFLG/DTIM.
            boolean refDead = false;
            boolean refHasDeathTime = false;
            float refDeathHour = 0f;
            int refDeathDay = 0;
            boolean refHasSpawnedActor = false;
            int refSpawnedIndex = 0;
            int refSpawnedContent = -1;
            boolean refSpawnPending = false;
            boolean refHasLevList = false;
            while (cursor.hasMore() && !cursor.at("OBJE") && !cursor.at("MVRF")) {
                Sub tailSub = cursor.next();
                if (tailSub.name().equals("AFLG") && tailSub.size() >= 4) {
                    refDead = (intSub(tailSub) & 0x0001) != 0;
                } else if (tailSub.name().equals("DTIM") && tailSub.size() >= 8) {
                    refHasDeathTime = true;
                    refDeathHour = f32(tailSub.off());
                    refDeathDay = i32(tailSub.off() + 4);
                } else if (tailSub.name().equals("SPAW")) {
                    if (formatVersion <= MAX_ACTOR_ID_SAVE_GAME_FORMAT_VERSION) {
                        if (tailSub.size() >= 4) {
                            refHasSpawnedActor = true;
                            refSpawnedIndex = i32(tailSub.off());
                            refSpawnedContent = -1;
                            refHasLevList = true;
                        }
                    } else if (tailSub.size() >= 8) {
                        refHasSpawnedActor = true;
                        refSpawnedIndex = i32(tailSub.off());
                        refSpawnedContent = i32(tailSub.off() + 4);
                        refHasLevList = true;
                    }
                } else if (tailSub.name().equals("RESP") && tailSub.size() >= 1) {
                    refSpawnPending = b[tailSub.off()] != 0;
                    refHasLevList = true;
                }
            }
            String takeKey = refIndex + ":" + id.text() + ":"
                + data.pos[0] + ":" + data.pos[1] + ":" + data.pos[2];
            if (hlocVars != null) {
                refLocals.add(new CellRefScriptLocals.Entry(
                    cellKey, takeKey, refIndex, refContent, id.text(), hlocVars));
            }
            if (luaScripts != null) {
                luaRefScripts.add(new LuaInputWindowSaveState.RefScripts(
                    cellKey, takeKey, refIndex, refContent, id.text(), luaScripts));
            }
            if (refDead || refHasDeathTime) {
                deadStamps.add(new CellStateRemainders.DeadStamp(
                    cellKey, takeKey, refIndex, refContent, id.text(),
                    refDead, refHasDeathTime, refDeathHour, refDeathDay));
            }
            if (refHasLevList) {
                levListStates.add(new CellStateRemainders.LevListState(
                    cellKey, takeKey, refIndex, refContent, id.text(),
                    refHasSpawnedActor, refSpawnedIndex, refSpawnedContent,
                    refSpawnPending));
            }
            if (data.deleted || data.count == 0) {
                cellDeleted++;
                deletedRefs.add(new CellStateRemainders.DeletedRef(
                    cellKey, takeKey, refIndex, refContent, id.text(),
                    data.pos[0], data.pos[1], data.pos[2],
                    data.deleted, data.count));
                return;
            }
            if (refContent == -1) {
                cellSpawned++;
                spawnedRefs.add(new CellStateRemainders.SpawnedRef(
                    cellKey, takeKey, refIndex, refContent, id.text(),
                    effPosX, effPosY, effPosZ, effRotX, effRotY, effRotZ,
                    data.scale, data.count));
                return;
            }
            if (disabled) {
                cellDisabled.add(new PlacedEnabledByCellSection.PlacedEnabledByCell(
                    cellKey, takeKey));
            }
            // Changed content-file body: candidate for a later
            // MVRF tag in this CSTA (retained only on a tag match).
            movedCandidates.add(new MovedCandidate(refIndex, refContent, id.text(), takeKey,
                effPosX, effPosY, effPosZ, effRotX, effRotY, effRotZ,
                data.scale, data.count));
            int rawLevel = data.lockLevelRaw == null ? 0 : data.lockLevelRaw;
            boolean locked = rawLevel > 0;
            if (locked || rawLevel != 0 || !data.lockKey.isEmpty()
                    || !data.lockTrap.isEmpty() || data.referenceBlocked != -1) {
                cellLocks.add(new PlacedLockByCellSection.PlacedLockByCell(cellKey, takeKey,
                    rawLevel, locked, data.lockKey, data.lockTrap, data.referenceBlocked));
            }
        }

        private List<PlacedEnabledByCellSection.PlacedEnabledByCell> sortedDisabled() {
            List<PlacedEnabledByCellSection.PlacedEnabledByCell> out =
                new ArrayList<>(cellDisabled);
            out.sort(Comparator.comparing(PlacedEnabledByCellSection.PlacedEnabledByCell::cellKey)
                .thenComparing(PlacedEnabledByCellSection.PlacedEnabledByCell::takeKey));
            return out;
        }

        private List<PlacedLockByCellSection.PlacedLockByCell> sortedLocks() {
            List<PlacedLockByCellSection.PlacedLockByCell> out = new ArrayList<>(cellLocks);
            out.sort(Comparator.comparing(PlacedLockByCellSection.PlacedLockByCell::cellKey)
                .thenComparing(PlacedLockByCellSection.PlacedLockByCell::takeKey));
            return out;
        }

        private CellStateRemainders buildRemainders() {
            List<CellStateRemainders.DeletedRef> deleted = new ArrayList<>(deletedRefs);
            deleted.sort(Comparator.comparing(CellStateRemainders.DeletedRef::cellKey)
                .thenComparing(CellStateRemainders.DeletedRef::takeKey));
            List<CellStateRemainders.SpawnedRef> spawned = new ArrayList<>(spawnedRefs);
            spawned.sort(Comparator.comparing(CellStateRemainders.SpawnedRef::cellKey)
                .thenComparing(CellStateRemainders.SpawnedRef::takeKey));
            List<CellStateRemainders.MovedRef> moved = new ArrayList<>(movedRefs);
            moved.sort(Comparator.comparing(CellStateRemainders.MovedRef::sourceCellKey)
                .thenComparing(CellStateRemainders.MovedRef::targetCellKey)
                .thenComparingInt(CellStateRemainders.MovedRef::refIndex)
                .thenComparingInt(CellStateRemainders.MovedRef::refContentFile));
            List<CellStateRemainders.CellScalars> scalars = new ArrayList<>(cellScalars);
            scalars.sort(Comparator.comparing(CellStateRemainders.CellScalars::cellKey));
            List<CellStateRemainders.MovedBody> bodies = new ArrayList<>(movedBodies);
            bodies.sort(Comparator.comparing(CellStateRemainders.MovedBody::sourceCellKey)
                .thenComparingInt(CellStateRemainders.MovedBody::refIndex)
                .thenComparingInt(CellStateRemainders.MovedBody::refContentFile)
                .thenComparing(CellStateRemainders.MovedBody::refId));
            List<CellStateRemainders.DeadStamp> stamps = new ArrayList<>(deadStamps);
            stamps.sort(Comparator.comparing(CellStateRemainders.DeadStamp::cellKey)
                .thenComparing(CellStateRemainders.DeadStamp::takeKey));
            List<CellStateRemainders.LevListState> levlists = new ArrayList<>(levListStates);
            levlists.sort(Comparator.comparing(CellStateRemainders.LevListState::cellKey)
                .thenComparing(CellStateRemainders.LevListState::takeKey));
            return new CellStateRemainders(deleted, spawned, moved, scalars, bodies, stamps,
                levlists);
        }

        private CellRefScriptLocals buildRefLocals() {
            List<CellRefScriptLocals.Entry> entries = new ArrayList<>(refLocals);
            entries.sort(Comparator.comparing(CellRefScriptLocals.Entry::cellKey)
                .thenComparing(CellRefScriptLocals.Entry::takeKey));
            return new CellRefScriptLocals(entries);
        }

        // WeatherState::load (weatherstate.cpp:26-51 @ f4bec41):
        // CREG region, TMPS/FAST (no Tail fields), WUPD timer, TRFC
        // factor, CWTH/NWTH/QWTH picks, then RGNN/RGNW/RGNC rows.
        // Wind walks and thunder flashes are not persisted upstream
        // in WTHR at this pin, so they stay at Tail defaults.
        private void readWeather(List<Sub> subs) {
            String region = "";
            float timer = 20f;
            float factor = 0f;
            int current = 0;
            int next = -1;
            int queued = -1;
            List<WeatherSection.RegionRow> rows = new ArrayList<>();
            Cursor cursor = new Cursor(subs);
            Sub sub;
            if ((sub = cursor.take("CREG")) != null) {
                region = refidString(sub);
            }
            cursor.takeOpt("TMPS");
            cursor.takeOpt("FAST");
            if ((sub = cursor.take("WUPD")) != null) {
                timer = floatSub(sub);
            }
            if ((sub = cursor.take("TRFC")) != null) {
                factor = floatSub(sub);
            }
            if ((sub = cursor.take("CWTH")) != null) {
                current = intSub(sub);
            }
            if ((sub = cursor.take("NWTH")) != null) {
                next = intSub(sub);
            }
            if ((sub = cursor.take("QWTH")) != null) {
                queued = intSub(sub);
            }
            while (cursor.at("RGNN")) {
                String id = refidString(cursor.next());
                int pick = -1;
                if ((sub = cursor.take("RGNW")) != null) {
                    pick = intSub(sub);
                }
                List<Integer> chances = new ArrayList<>();
                while (cursor.at("RGNC")) {
                    Sub chance = cursor.next();
                    chances.add(chance.size() >= 1 ? b[chance.off()] & 0xff : 0);
                }
                rows.add(new WeatherSection.RegionRow(id, pick, chances));
            }
            weatherTail = new WeatherSection.Tail(
                current, next, queued, factor, 0f, 0f, List.of(), region, timer, rows);
        }

        // ---- PLAY record ----

        /** Holder cellKey for PLAY-record refs (player self + inventory items). */
        private static final String PLAY_CELL_KEY = "PLAY";

        private static final Set<String> LOAD_DATA = Set.of(
            "UNAM", "XSCL", "ANAM", "BNAM", "XSOL", "CNAM", "INDX", "XCHG",
            "INTV", "NAM9", "DODT", "DNAM", "FLTV", "KNAM", "TNAM", "DATA", "NAM0", "DELE");

        /** CellRef fields captured from one loadData loop. */
        private static final class EntryData {
            int count = 1;
            int chargeInt;
            float enchantCharge;
            String soul = "";
            String owner = "";
            String faction = "";
            int factionRank = -1;
            String globalVariable = "";
            final float[] pos = new float[6];
            float scale = 1f;
            boolean deleted;
            Integer lockLevelRaw;
            String lockKey = "";
            String lockTrap = "";
            int referenceBlocked = -1;
        }

        /** One CSTA content-file body buffered for a following MVRF tag. */
        private record MovedCandidate(int refIndex, int refContentFile, String refId,
                                      String takeKey, float posX, float posY, float posZ,
                                      float rotX, float rotY, float rotZ, float scale,
                                      int count) {
        }

        private EntryData readLoadData(Cursor cursor) {
            EntryData data = new EntryData();
            Sub peek;
            while ((peek = cursor.peek()) != null && LOAD_DATA.contains(peek.name())) {
                Sub sub = cursor.next();
                switch (sub.name()) {
                    case "NAM9" -> data.count = intSub(sub);
                    case "XSCL" -> {
                        if (sub.size() >= 4) {
                            data.scale = CellStateRemainders.clampScale(floatSub(sub));
                        }
                    }
                    case "INTV" -> data.chargeInt = intSub(sub);
                    case "XCHG" -> data.enchantCharge = floatSub(sub);
                    case "XSOL" -> data.soul = refidString(sub);
                    case "ANAM" -> data.owner = refidString(sub);
                    case "CNAM" -> data.faction = refidString(sub);
                    case "INDX" -> data.factionRank = intSub(sub);
                    case "BNAM" -> data.globalVariable = plainSub(sub);
                    case "DELE" -> data.deleted = true;
                    case "FLTV" -> data.lockLevelRaw = sub.size() >= 4 ? intSub(sub) : null;
                    case "KNAM" -> data.lockKey = refidString(sub);
                    case "TNAM" -> data.lockTrap = refidString(sub);
                    case "UNAM" -> data.referenceBlocked = sub.size() >= 1
                        ? (int) (byte) b[sub.off()] : -1;
                    case "DATA" -> {
                        for (int k = 0; k < 6 && sub.size() >= 4 * (k + 1); k++) {
                            data.pos[k] = f32(sub.off() + 4 * k);
                        }
                    }
                    default -> {
                    }
                }
            }
            return data;
        }

        // ---- LUAM record (Batch AY W2): verbatim Lua-manager state ----
        // Layout (luamanagerimp.cpp:728-741 write, :743-771 read
        // @ f4bec41): LUAW simulation-time double, wide FRMR
        // last-generated FormId (esmwriter.cpp:343-349), LUAP
        // script-path strings (configuration.cpp:208-212), global
        // LuaScripts (LUAS + opt LUAD + LUAT/LUAC/LUAD timer groups;
        // luascripts.cpp:193-210), LUAE events (name + wide FRMR +
        // opt LUAD; luaevents.cpp:64-70,101-114). The LUAS payload
        // branches on the save format version: path string at
        // <=36, int32 id at 37 (luascripts.cpp:169-176). LUAD blobs
        // stay raw bytes (LuaUtil serialization; decode is the
        // integrator's seam). Fail-open like HLOC: a short
        // LUAW/FRMR/LUAT/LUAS-id drops that piece and counts
        // luaSkipped; an absent LUAM never touches the notes.
        private void readLuaManager(List<Sub> subs) {
            luaSeen = true;
            Cursor cursor = new Cursor(subs);
            Sub luaw = cursor.take("LUAW");
            if (luaw != null) {
                if (luaw.size() >= 8) {
                    luaHasSimulationTime = true;
                    luaSimulationTime = f64(luaw.off());
                } else {
                    luaSkipped++;
                }
            }
            Sub frmr = cursor.take("FRMR");
            if (frmr != null) {
                if (frmr.size() >= 8) {
                    luaHasLastGenerated = true;
                    luaLastGeneratedIndex = i32(frmr.off());
                    luaLastGeneratedContentFile = i32(frmr.off() + 4);
                } else {
                    luaSkipped++;
                }
            }
            while (cursor.at("LUAP")) {
                luaScriptPaths.add(plainSub(cursor.next()));
            }
            while (cursor.at("LUAS")) {
                Sub luas = cursor.next();
                String path = null;
                Integer id = null;
                if (formatVersion <= MAX_LUA_SCRIPT_PATH_FORMAT_VERSION) {
                    path = plainSub(luas);
                } else if (luas.size() >= 4) {
                    id = i32(luas.off());
                } else {
                    luaSkipped++;
                }
                byte[] data = new byte[0];
                Sub luad = cursor.take("LUAD");
                if (luad != null) {
                    data = bytesSub(luad);
                }
                List<LuaInputWindowSaveState.Timer> timers = new ArrayList<>();
                while (cursor.at("LUAT")) {
                    Sub luat = cursor.next();
                    int timerType = 0;
                    double timerTime = 0.0;
                    if (luat.size() >= 9) {
                        timerType = b[luat.off()] & 0xff;
                        timerTime = f64(luat.off() + 1);
                    } else {
                        luaSkipped++;
                    }
                    String callback = "";
                    Sub luac = cursor.take("LUAC");
                    if (luac != null) {
                        callback = plainSub(luac);
                    } else {
                        luaSkipped++;
                    }
                    byte[] argument = new byte[0];
                    Sub arg = cursor.take("LUAD");
                    if (arg != null) {
                        argument = bytesSub(arg);
                    }
                    timers.add(new LuaInputWindowSaveState.Timer(
                        timerType, timerTime, callback, argument));
                }
                luaGlobalScripts.add(new LuaInputWindowSaveState.GlobalScript(
                    path, id, data, timers));
            }
            while (cursor.at("LUAE")) {
                String name = plainSub(cursor.next());
                boolean hasDest = false;
                int destIndex = 0;
                int destContent = 0;
                Sub dest = cursor.take("FRMR");
                if (dest != null) {
                    if (dest.size() >= 8) {
                        hasDest = true;
                        destIndex = i32(dest.off());
                        destContent = i32(dest.off() + 4);
                    } else {
                        luaSkipped++;
                    }
                } else {
                    luaSkipped++;
                }
                byte[] data = new byte[0];
                Sub luad = cursor.take("LUAD");
                if (luad != null) {
                    data = bytesSub(luad);
                }
                luaEvents.add(new LuaInputWindowSaveState.LuaEvent(
                    name, hasDest, destIndex, destContent, data));
            }
        }

        // INPU / GMAP / KEYS / ASPL / MARK verbatim capture (Batch
        // AY W2): record type plus raw sub payloads, no decoding.
        private void captureRawRecord(String type, List<Sub> subs,
                                      List<LuaInputWindowSaveState.RawRecord> sink) {
            List<LuaInputWindowSaveState.RawSub> rawSubs = new ArrayList<>();
            for (Sub sub : subs) {
                rawSubs.add(new LuaInputWindowSaveState.RawSub(sub.name(), bytesSub(sub)));
            }
            sink.add(new LuaInputWindowSaveState.RawRecord(type, rawSubs));
        }

        // Per-ref LuaScripts block of one ObjectState (objectstate.cpp:63
        // + luascripts.cpp:164-210 @ f4bec41): LUAS + opt LUAD +
        // LUAT/LUAC/opt-LUAD timer groups, captured verbatim into the
        // holder (Batch AZ W2). Cursor movement is exactly the old
        // skip's (LUAS, opt LUAD, per timer LUAT + opt LUAC + opt
        // LUAD), so the ENAB/POS_ tail stays synced; timer groups left
        // unconsumed before desynced it. Fail-open like the LUAM
        // reader: a short LUAS id at 37 drops that script block and
        // counts luaSkipped (its LUAD/timers are still consumed); a
        // short LUAT keeps a placeholder timer and counts, as in
        // readLuaManager. Returns null when no LUAS block was present
        // or none survived.
        private List<LuaInputWindowSaveState.LocalScript> readRefLuaScripts(Cursor cursor) {
            List<LuaInputWindowSaveState.LocalScript> scripts = null;
            while (cursor.at("LUAS")) {
                Sub luas = cursor.next();
                String path = null;
                Integer id = null;
                boolean usable = true;
                if (formatVersion <= MAX_LUA_SCRIPT_PATH_FORMAT_VERSION) {
                    path = plainSub(luas);
                } else if (luas.size() >= 4) {
                    id = i32(luas.off());
                } else {
                    luaSkipped++;
                    usable = false;
                }
                byte[] data = new byte[0];
                Sub luad = cursor.take("LUAD");
                if (luad != null) {
                    data = bytesSub(luad);
                }
                List<LuaInputWindowSaveState.Timer> timers = new ArrayList<>();
                while (cursor.at("LUAT")) {
                    Sub luat = cursor.next();
                    int timerType = 0;
                    double timerTime = 0.0;
                    if (luat.size() >= 9) {
                        timerType = b[luat.off()] & 0xff;
                        timerTime = f64(luat.off() + 1);
                    } else {
                        luaSkipped++;
                    }
                    String callback = "";
                    Sub luac = cursor.take("LUAC");
                    if (luac != null) {
                        callback = plainSub(luac);
                    } else {
                        luaSkipped++;
                    }
                    byte[] argument = new byte[0];
                    Sub arg = cursor.take("LUAD");
                    if (arg != null) {
                        argument = bytesSub(arg);
                    }
                    timers.add(new LuaInputWindowSaveState.Timer(
                        timerType, timerTime, callback, argument));
                }
                if (usable) {
                    if (scripts == null) {
                        scripts = new ArrayList<>();
                    }
                    scripts.add(new LuaInputWindowSaveState.LocalScript(
                        path, id, data, timers));
                }
            }
            return scripts;
        }

        // HLOC block of one CSTA ref (objectstate.cpp:22-26 +
        // locals.cpp:9-20 @ f4bec41): the HLOC sub is a 1-byte flag
        // (written only when nonzero, objectstate.cpp:57-61), then
        // LOCA name + one Format_Local value sub per variable
        // (INTV/FLTV/STTV, variant.cpp:132-151). Returns the
        // verbatim vars (GSCR type tags 0/1/2), or null when no
        // usable block was present. Fail-open like GSCR: an unknown
        // or short value sub drops that row and counts hlocSkipped;
        // a short value sub is still consumed to stay in sync,
        // while a non-value sub is left for the caller (a dangling
        // LOCA must not eat ENAB). A zero/short flag counts once
        // and its rows are consumed and discarded, matching the
        // pre-existing skip's cursor movement. Names stay verbatim
        // (incl. empty legacy rows, mwscript/locals.cpp:201-219).
        private List<ScriptStateSection.SavedVar> readHlocLocals(Cursor cursor) {
            Sub hloc = cursor.take("HLOC");
            if (hloc == null) {
                return null;
            }
            boolean valid = hloc.size() >= 1 && b[hloc.off()] != 0;
            List<ScriptStateSection.SavedVar> vars = new ArrayList<>();
            while (cursor.at("LOCA")) {
                String varName = plainSub(cursor.next());
                Sub value = cursor.peek();
                if (value != null && value.name().equals("INTV") && value.size() >= 4) {
                    cursor.next();
                    vars.add(new ScriptStateSection.SavedVar(
                        varName, (byte) 1, intSub(value), 0f));
                } else if (value != null && value.name().equals("FLTV") && value.size() >= 4) {
                    cursor.next();
                    vars.add(new ScriptStateSection.SavedVar(
                        varName, (byte) 2, 0, floatSub(value)));
                } else if (value != null && value.name().equals("STTV") && value.size() >= 2) {
                    cursor.next();
                    int shortValue = (short) ((b[value.off()] & 0xff)
                        | ((b[value.off() + 1] & 0xff) << 8));
                    vars.add(new ScriptStateSection.SavedVar(
                        varName, (byte) 0, shortValue, 0f));
                } else {
                    hlocSkipped++;
                    if (value != null && (value.name().equals("INTV")
                            || value.name().equals("FLTV")
                            || value.name().equals("STTV"))) {
                        cursor.next();
                    }
                }
            }
            if (!valid) {
                hlocSkipped++;
                return null;
            }
            return vars;
        }

        /** ObjectState tail result: captured POS_ floats plus verbatim HLOC vars and per-ref Lua scripts. */
        private record ObjectTail(float[] pos,
                                  List<ScriptStateSection.SavedVar> hlocVars,
                                  List<LuaInputWindowSaveState.LocalScript> luaScripts) {
        }

        /**
         * ObjectState tail after loadData (objectstate.cpp:14-51):
         * HLOC + locals, Lua scripts, ENAB, POS_, FLAG, animation
         * states, HCUS, then the exact SPAW/RESP skip documented
         * inline (no row captured). The HLOC block is parsed
         * verbatim by the CSTA path ({@link #readHlocLocals})
         * instead of skipped; callers decide whether its vars form
         * a holder entry. The Lua block is captured verbatim the
         * same way (Batch AZ W2: {@link #readRefLuaScripts});
         * callers key it like the HLOC vars. Returns the POS_
         * floats when captured, plus the HLOC vars (null when no
         * valid block was present) and the Lua scripts (null when
         * no block was present or none survived).
         */
        private ObjectTail readObjectStateTail(Cursor cursor, boolean capturePos) {
            List<ScriptStateSection.SavedVar> hlocVars = readHlocLocals(cursor);
            List<LuaInputWindowSaveState.LocalScript> luaScripts = readRefLuaScripts(cursor);
            cursor.takeOpt("ENAB");
            float[] captured = null;
            Sub posSub = cursor.take("POS_");
            if (posSub != null && posSub.size() >= 24 && capturePos) {
                captured = new float[6];
                for (int k = 0; k < 6; k++) {
                    captured[k] = f32(posSub.off() + 4 * k);
                }
            }
            cursor.takeOpt("FLAG");
            while (cursor.at("ANIS")) {
                cursor.next();
                cursor.takeOpt("TIME");
                cursor.takeOpt("ABST");
                cursor.takeOpt("COUN");
            }
            cursor.takeOpt("HCUS");
            // CreatureLevListState tail subs (SPAW/RESP) are exact-
            // skipped here, never captured: upstream inventory items
            // load as plain ObjectState (inventorystate.cpp:37-40
            // @ f4bec41; InventoryState::mItems is a
            // vector<ObjectState>, inventorystate.hpp:20, so a
            // marker sliced in saves via ObjectState::save,
            // inventorystate.cpp:132-135) and the player self loads
            // as NpcState (player.cpp:11-12 + npcstate.cpp:6-18
            // @ f4bec41); the SPAW/RESP tail
            // (creaturelevliststate.cpp:18-22 load / :29-33 save
            // @ f4bec41) runs only for CSTA placed markers
            // (cellstore.cpp:120-124,221-224 @ f4bec41), and markers
            // are non-storable (containerstore.hpp:252-258
            // @ f4bec41), so no well-formed save carries them here.
            // A LevListState row would also have no consumer: rows
            // key on the DATA-pose takeKey of a placed ref, and an
            // in-inventory ref saves no DATA (cellref.cpp:247-249
            // @ f4bec41), so the PLAY/invN keying the HLOC/LUAS
            // holders use could never be looked up by the respawn
            // pass (spawnPendingFor cell+takeKey). Consume in load
            // order (SPAW peek, then RESP) by subrecord size so wide
            // SPAW (8 bytes, format >34) and narrow SPAW (4 bytes,
            // <=34) both keep the following boundary exact; notes
            // and counts are untouched.
            cursor.takeOpt("SPAW");
            cursor.takeOpt("RESP");
            return new ObjectTail(captured, hlocVars, luaScripts);
        }

        /** StatState&lt;float&gt; (statstate.cpp:39-57): returns [base, mod, currentOrNaN, damage, progress]. */
        private float[] readStat(Cursor cursor) throws IOException {
            float base = floatSub(cursor.expect("STBA"));
            Float mod = optFloat(cursor, "STMO");
            Float current = optFloat(cursor, "STCU");
            Float damage = optFloat(cursor, "STDF");
            Float damageAgain = optFloat(cursor, "STDF");
            if (damageAgain != null) {
                damage = damageAgain;
            }
            Float progress = optFloat(cursor, "STPR");
            return new float[] {
                base,
                mod == null ? 0f : mod,
                current == null ? Float.NaN : current,
                damage == null ? 0f : damage,
                progress == null ? 0f : progress
            };
        }

        private Float optFloat(Cursor cursor, String name) {
            Sub sub = cursor.take(name);
            return sub == null ? null : floatSub(sub);
        }

        private Integer optInt(Cursor cursor, String name) {
            Sub sub = cursor.take(name);
            return sub == null ? null : intSub(sub);
        }

        private void readPlayer(List<Sub> subs) throws IOException {
            Cursor cursor = new Cursor(subs);
            cursor.takeOpt("NAM0");
            Sub frmr = cursor.expect("FRMR");
            RefVal selfId = cursor.at("NAME") ? refid(cursor.next()) : RefVal.empty();
            EntryData self = readLoadData(cursor);
            ObjectTail tail = readObjectStateTail(cursor, true);
            float[] captured = tail.pos();
            float[] source = captured != null ? captured : self.pos;
            System.arraycopy(source, 0, pos, 0, 3);
            System.arraycopy(source, 3, rot, 0, 3);
            havePos = true;
            // Player-self HLOC (player.cpp:11-12 + objectstate.cpp:
            // 20-26 @ f4bec41): same holder as CSTA refs, under the
            // PLAY cellKey and the CSTA takeKey form (wide FRMR +
            // DATA pose). A valid block without a usable identity
            // (non-string NAME, short FRMR) drops and counts once;
            // the player record itself converts either way.
            if (tail.hlocVars() != null) {
                if (selfId.isString() && frmr.size() >= 8) {
                    int refIndex = i32(frmr.off());
                    int refContent = i32(frmr.off() + 4);
                    String takeKey = refIndex + ":" + selfId.text() + ":"
                        + self.pos[0] + ":" + self.pos[1] + ":" + self.pos[2];
                    refLocals.add(new CellRefScriptLocals.Entry(
                        PLAY_CELL_KEY, takeKey, refIndex, refContent,
                        selfId.text(), tail.hlocVars()));
                } else {
                    hlocSkipped++;
                }
            }
            // Player-self per-ref Lua scripts: same PLAY keying as
            // the HLOC entry above; a valid block without a usable
            // identity drops and counts once in luaSkipped.
            if (tail.luaScripts() != null) {
                if (selfId.isString() && frmr.size() >= 8) {
                    int refIndex = i32(frmr.off());
                    int refContent = i32(frmr.off() + 4);
                    String takeKey = refIndex + ":" + selfId.text() + ":"
                        + self.pos[0] + ":" + self.pos[1] + ":" + self.pos[2];
                    luaRefScripts.add(new LuaInputWindowSaveState.RefScripts(
                        PLAY_CELL_KEY, takeKey, refIndex, refContent,
                        selfId.text(), tail.luaScripts()));
                } else {
                    luaSkipped++;
                }
            }
            readInventory(cursor);
            readNpcStats(cursor);
            readCreatureStats(cursor);
            readPlayerTail(subs);
        }

        private void readInventory(Cursor cursor) throws IOException {
            int count = 0;
            Integer icnt = optInt(cursor, "ICNT");
            if (icnt != null) {
                count = icnt;
            }
            List<int[]> rawWorn = new ArrayList<>();
            for (int open = 0; open < count; open++) {
                cursor.takeOpt("NAM0");
                Sub frmr = cursor.expect("FRMR");
                RefVal id = cursor.at("NAME") ? refid(cursor.next()) : RefVal.empty();
                EntryData data = readLoadData(cursor);
                ObjectTail tail = readObjectStateTail(cursor, false);
                if (id.isString() && data.count != 0 && !data.deleted) {
                    int keptIndex = items.size();
                    openToKept.put(open, keptIndex);
                    items.add(new InventoryStateCodec.ItemRecord(
                        id.text(), data.count, data.chargeInt, 0f, 0f,
                        data.enchantCharge, data.soul, data.owner, data.faction,
                        data.factionRank, data.globalVariable, ItemRefNum.UNSET));
                    // Inventory-item HLOC (inventorystate.cpp:37-40 +
                    // objectstate.cpp:20-26 @ f4bec41): same holder
                    // under PLAY, keyed inv<keptIndex>:refId because
                    // an in-inventory ref saves no DATA pose
                    // (cellref.cpp:247-249). refIndex/refContentFile
                    // still carry the wide FRMR when present.
                    if (tail.hlocVars() != null) {
                        int refIndex = frmr.size() >= 4 ? i32(frmr.off()) : 0;
                        int refContent = frmr.size() >= 8 ? i32(frmr.off() + 4) : -1;
                        refLocals.add(new CellRefScriptLocals.Entry(
                            PLAY_CELL_KEY, "inv" + keptIndex + ":" + id.text(),
                            refIndex, refContent, id.text(), tail.hlocVars()));
                    }
                    // Inventory-item per-ref Lua scripts: same PLAY
                    // inv<keptIndex>:refId keying as its HLOC entry.
                    if (tail.luaScripts() != null) {
                        int refIndex = frmr.size() >= 4 ? i32(frmr.off()) : 0;
                        int refContent = frmr.size() >= 8 ? i32(frmr.off() + 4) : -1;
                        luaRefScripts.add(new LuaInputWindowSaveState.RefScripts(
                            PLAY_CELL_KEY, "inv" + keptIndex + ":" + id.text(),
                            refIndex, refContent, id.text(), tail.luaScripts()));
                    }
                } else {
                    skippedItems++;
                    if (tail.hlocVars() != null) {
                        hlocSkipped++;
                    }
                    if (tail.luaScripts() != null) {
                        luaSkipped++;
                    }
                }
            }
            while (cursor.at("LEVM")) {
                cursor.next();
                cursor.takeOpt("COUN");
                cursor.takeOpt("LGRP");
            }
            while (cursor.at("MAGI")) {
                cursor.next();
                while (cursor.at("RAND")) {
                    cursor.next();
                    cursor.takeOpt("MULT");
                }
            }
            while (cursor.at("EQUI")) {
                Sub sub = cursor.next();
                if (sub.size() >= 8) {
                    rawWorn.add(new int[] {i32(sub.off()), i32(sub.off() + 4)});
                }
            }
            Sub eqip = cursor.take("EQIP");
            if (eqip != null && eqip.size() >= 4) {
                int pairs = i32(eqip.off());
                for (int k = 0; k < pairs && eqip.size() >= 4 + 8 * (k + 1); k++) {
                    rawWorn.add(new int[] {
                        i32(eqip.off() + 4 + 8 * k), i32(eqip.off() + 8 + 8 * k)});
                }
            }
            Integer selected = optInt(cursor, "SELE");
            for (int[] pair : rawWorn) {
                Integer kept = openToKept.get(pair[0]);
                if (kept != null) {
                    wornByIndex.put(pair[1], kept);
                }
            }
            if (selected != null && selected != -1) {
                selectedEnchant = openToKept.get(selected);
            }
        }

        private void readNpcStats(Cursor cursor) throws IOException {
            while (cursor.at("FACT")) {
                String id = refidString(cursor.next());
                Integer expelledFlag = optInt(cursor, "FAEX");
                Integer rank = optInt(cursor, "FARA");
                // FARE is int32 reputation (npcstats.hpp:27 @ f4bec41),
                // written only when nonzero (npcstats.cpp:93-94).
                Integer rep = optInt(cursor, "FARE");
                if (!id.isEmpty()) {
                    if (rank != null) {
                        factionRanks.put(id, rank);
                    }
                    if (rep != null && rep != 0) {
                        factionReputations.put(id, rep);
                    }
                    if (expelledFlag != null && expelledFlag != 0) {
                        expelled.add(id);
                    }
                }
            }
            cursor.takeOpt("DISP");
            cursor.takeOpt("DISM");
            for (int s = 0; s < 27; s++) {
                float[] r = readStat(cursor);
                skills.add(new SaveSnapshot.SkillPool(r[0], r[1], r[3], r[4]));
            }
            Integer wolf = optInt(cursor, "WOLF");
            werewolf = wolf != null && wolf != 0;
            Integer bountyValue = optInt(cursor, "BOUN");
            if (bountyValue != null) {
                bounty = bountyValue;
            }
            Integer reputationValue = optInt(cursor, "REPU");
            if (reputationValue != null) {
                reputation = reputationValue;
            }
            Integer kills = optInt(cursor, "WKIL");
            if (kills != null) {
                werewolfKills = kills;
            }
            Integer progress = optInt(cursor, "LPRO");
            if (progress != null) {
                levelProgress = progress;
            }
            readIntComposite(cursor, "INCR", skillIncreases, 8);
            readIntComposite(cursor, "SPEC", specIncreases, 3);
            while (cursor.at("USED")) {
                String id = refidString(cursor.next());
                if (!id.isEmpty()) {
                    usedBooks.add(id);
                }
            }
            cursor.takeOpt("DRTI");
            Integer crime = optInt(cursor, "CRID");
            if (crime != null) {
                npcCrimeId = crime;
            }
        }

        private void readIntComposite(Cursor cursor, String name, List<Integer> out, int expected) {
            Sub sub = cursor.take(name);
            if (sub == null) {
                return;
            }
            for (int k = 0; k < expected && sub.size() >= 4 * (k + 1); k++) {
                out.add(i32(sub.off() + 4 * k));
            }
            while (out.size() < expected) {
                out.add(0);
            }
        }

        private void readCreatureStats(Cursor cursor) throws IOException {
            for (int a = 0; a < 8; a++) {
                float[] r = readStat(cursor);
                attributes.add(new SaveSnapshot.AttributePool(r[0], r[1], r[3]));
            }
            for (int d = 0; d < 3; d++) {
                float[] r = readStat(cursor);
                dynBase[d] = r[0];
                dynMod[d] = r[1];
                dynCurrent[d] = Float.isNaN(r[2]) ? r[0] + r[1] - r[3] : r[2];
            }
            optInt(cursor, "GOLD");
            cursor.takeOpt("TIME");
            optInt(cursor, "AFLG");
            optInt(cursor, "MOVE");
            optFloat(cursor, "FALL");
            cursor.takeOpt("LHIT");
            cursor.takeOpt("LHAT");
            optInt(cursor, "DRAW");
            optInt(cursor, "LEVL");
            optInt(cursor, "ACID");
            optInt(cursor, "DANM");
            cursor.takeOpt("DTIM");
            while (cursor.at("SPEL")) {
                RefVal id = refid(cursor.next());
                if (id.isString()) {
                    spells.add(id.text());
                } else {
                    skippedSpells++;
                }
            }
        }

        private void readPlayerTail(List<Sub> subs) {
            // Player::load tail (player.cpp:14-80): the cell id sits
            // right before LKEP; SIGN/CURD/PAYD/WWAT/WWSK are unique
            // names, so scan for them instead of walking the active
            // spell/AI/effect middle.
            Cursor scan = new Cursor(subs);
            int sign = scan.find("SIGN");
            if (sign >= 0) {
                birthsign = refidString(subs.get(sign));
            }
            int curd = scan.find("CURD");
            if (curd >= 0) {
                tailCrimeId = intSub(subs.get(curd));
            }
            int payd = scan.find("PAYD");
            if (payd >= 0) {
                paidCrimeId = intSub(subs.get(payd));
            }
            int slct = scan.find("SLCT");
            if (slct >= 0) {
                selectedSpell = refidString(subs.get(slct));
            }
            readFloatComposite(subs, scan.find("WWAT"), werewolfAttrs);
            readFloatComposite(subs, scan.find("WWSK"), werewolfSkills);
            int lkep = scan.find("LKEP");
            if (lkep > 0) {
                Sub before = subs.get(lkep - 1);
                if (before.name().equals("NAME")) {
                    RefVal cell = refid(before);
                    if (cell.kind() == RefVal.EXTCELL) {
                        cellDescriptor = SaveSnapshot.CellDescriptor.exterior(cell.x(), cell.y());
                    } else if (cell.isString()) {
                        cellDescriptor = SaveSnapshot.CellDescriptor.interior(cell.text());
                    }
                }
            }
            // Mark-spell recalled position (Player::load,
            // player.cpp:18-20 @ f4bec41): optional MARK composite
            // (Position pos[3]+rot[3] floats, position.hpp:13-16)
            // immediately after LKEP, followed by the marked cell
            // id (getCellId: NAME RefId at format >26,
            // esmreader.cpp:102-118; save player.cpp:91-95).
            // Stored verbatim into the snapshot markedPosition
            // tail; cell-existence validation stays with the
            // integrator (Tail.validated at load,
            // mwworld/player.cpp:393-407). An absent MARK writes
            // no mark and touches no notes. A present but
            // malformed MARK (short composite, missing/mistyped
            // cell NAME) drops to the no-mark default and counts
            // once in markSkipped, fail-open like the other
            // families. Exterior worldspace is not stored
            // upstream; it rides empty and is re-derived from
            // content at load.
            int markIdx = -1;
            if (lkep >= 0 && lkep + 1 < subs.size()
                    && subs.get(lkep + 1).name().equals("MARK")) {
                markIdx = lkep + 1;
            } else {
                markIdx = scan.find("MARK");
            }
            if (markIdx >= 0) {
                Sub markSub = subs.get(markIdx);
                RefVal markedCell = markIdx + 1 < subs.size()
                        && subs.get(markIdx + 1).name().equals("NAME")
                    ? refid(subs.get(markIdx + 1)) : null;
                boolean cellOk = markedCell != null
                    && (markedCell.kind() == RefVal.EXTCELL || markedCell.isString());
                if (markSub.size() >= 24 && cellOk) {
                    float mx = f32(markSub.off());
                    float my = f32(markSub.off() + 4);
                    float mz = f32(markSub.off() + 8);
                    float mrotZ = f32(markSub.off() + 20);
                    if (markedCell.kind() == RefVal.EXTCELL) {
                        markedTail = new MarkedPositionSection.Tail(true, mx, my, mz, mrotZ,
                            "", "", false, markedCell.x(), markedCell.y());
                    } else {
                        markedTail = new MarkedPositionSection.Tail(true, mx, my, mz, mrotZ,
                            markedCell.text(), "", true, 0, 0);
                    }
                } else {
                    markSkipped++;
                }
            }
            if (cellDescriptor == null) {
                if (!havePos && !cellName.isEmpty()) {
                    cellDescriptor = SaveSnapshot.CellDescriptor.interior(cellName);
                } else {
                    cellDescriptor = SaveSnapshot.CellDescriptor.exterior(
                        (int) Math.floor(pos[0] / 8192.0), (int) Math.floor(pos[1] / 8192.0));
                }
            }
        }

        private void readFloatComposite(List<Sub> subs, int index, float[] out) {
            if (index < 0) {
                return;
            }
            Sub sub = subs.get(index);
            for (int k = 0; k < out.length && sub.size() >= 4 * (k + 1); k++) {
                out[k] = f32(sub.off() + 4 * k);
            }
        }

        private LuaInputWindowSaveState buildLuaInputWindow() {
            List<LuaInputWindowSaveState.RefScripts> refScripts =
                new ArrayList<>(luaRefScripts);
            refScripts.sort(Comparator.comparing(LuaInputWindowSaveState.RefScripts::cellKey)
                .thenComparing(LuaInputWindowSaveState.RefScripts::takeKey));
            return new LuaInputWindowSaveState(luaHasSimulationTime, luaSimulationTime,
                luaHasLastGenerated, luaLastGeneratedIndex, luaLastGeneratedContentFile,
                luaScriptPaths, luaGlobalScripts, luaEvents, luaInputRecords, luaWindowRecords,
                refScripts);
        }

        private SaveSnapshot buildSnapshot() {
            SaveSnapshot.Vitals vitals = new SaveSnapshot.Vitals(
                dynCurrent[0], dynCurrent[1], dynCurrent[2],
                dynBase[0], dynBase[1], dynBase[2],
                dynMod[0], dynMod[1], dynMod[2]);
            float currentHealth = headerHealth > 0f ? headerHealth : dynCurrent[0];
            float maximumHealth = headerMaxHealth > 0f ? headerMaxHealth : dynBase[0] + dynMod[0];
            String resolvedClassId = !classId.isEmpty() ? classId : base.classId();
            String resolvedClassName = !className.isEmpty() ? className : resolvedClassId;
            String resolvedBirthsign = !birthsign.isEmpty() ? birthsign : base.birthsignId();
            SaveFormat.Header header = new SaveFormat.Header.Builder()
                .description(description.isEmpty() ? "OpenMW import" : description)
                .playerName(playerName)
                .playerLevel(playerLevel)
                .playerClassId(resolvedClassId)
                .playerClassName(resolvedClassName)
                .playerCellName(cellName)
                .gameHour(gameHour)
                .epochDay(epochDay)
                .epochMonth(epochMonth)
                .epochYear(epochYear)
                .timePlayedSeconds(timePlayed)
                .currentDay(currentDay)
                .currentHealth(currentHealth)
                .maximumHealth(maximumHealth)
                .contentFiles(List.copyOf(masters))
                .playerRaceId(base.raceId())
                .playerBirthsignId(resolvedBirthsign == null ? "" : resolvedBirthsign)
                .playerFemale(base.female())
                .playerHeadId(base.headId())
                .playerHairId(base.hairId())
                .build();
            float yawDeg = norm180((float) Math.toDegrees(rot[2]) + 180f);
            float pitchDeg = (float) Math.toDegrees(rot[0]);
            // ===== Batch AW W3 (AW3-GSCR-REMAP): GSCR FRMR remap =====
            // Integrator: this block + the aw3Globals builder line +
            // the conditional notes line below are the whole hook;
            // the logic lives in GscrRemapRules. Gated off (no local
            // load order) the rows and notes stay byte-identical.
            GscrRemapRules.RemapResult aw3Remap = GscrRemapRules.remapGlobals(
                new ArrayList<>(globalScriptsById.values()), masters, localContentFiles);
            List<ScriptStateSection.SavedGlobal> aw3Globals = aw3Remap.globals();
            int aw3Remapped = aw3Remap.remapped();
            int aw3Unmapped = aw3Remap.unmapped();
            boolean aw3GatedOff = aw3Remap.gatedOff();
            // ===== end Batch AW W3 remap block =====
            SaveSnapshot.Builder builder = SaveSnapshot.builder(header)
                .levelProgress(levelProgress)
                .skillIncreasesForAttribute(padInts(skillIncreases, 8))
                .skillIncreasesForSpecialization(padInts(specIncreases, 3))
                .attributes(attributes)
                .skills(skills)
                .vitals(vitals)
                .spells(spells)
                .selectedSpell(selectedSpell)
                .journalEntries(journal)
                .journalStages(journalStages)
                .scriptGlobals(globals)
                .playerReputation(reputation)
                .factionRanks(factionRanks)
                .factionReputations(factionReputations)
                .expelledFactions(expelled)
                .bounty(bounty)
                .currentCrimeId(tailCrimeId != null ? tailCrimeId : npcCrimeId)
                .paidCrimeId(paidCrimeId != null ? paidCrimeId : -1)
                .usedBooks(usedBooks)
                .werewolf(new WerewolfSection.Tail(werewolf, werewolfKills, werewolfAttrs, werewolfSkills))
                .globalScripts(aw3Globals) // Batch AW W3 (AW3-GSCR-REMAP)
                .placedEnabledByCell(sortedDisabled())
                .placedLocksByCell(sortedLocks())
                .knownTopics(new ArrayList<>(knownTopics))
                .changedFactionReactions(changedFactionReactions)
                .feet(pos[0], pos[1], pos[2])
                .yaw(yawDeg)
                .pitch(pitchDeg)
                .cell(cellDescriptor)
                .inventory(new InventoryStateCodec.InventoryData(List.copyOf(items), selectedEnchant))
                .wornByInventoryIndex(wornByIndex)
                .markedPosition(markedTail != null
                    ? markedTail : MarkedPositionSection.Tail.defaults());
            if (weatherTail != null) {
                builder.weather(weatherTail);
            }
            SaveSnapshot snapshot = builder.build();
            notes.add("formatVersion=" + formatVersion + " masters=" + masters.size());
            notes.add("player=" + playerName + " level=" + playerLevel + " class=" + resolvedClassName);
            notes.add("cell=" + (cellDescriptor.interior()
                ? "interior:" + cellDescriptor.name()
                : "exterior:" + cellDescriptor.gridX() + "," + cellDescriptor.gridY())
                + " pos=(" + pos[0] + "," + pos[1] + "," + pos[2] + ")"
                + " yaw=" + yawDeg + " pitch=" + pitchDeg);
            notes.add("items kept=" + items.size() + " skipped=" + skippedItems
                + " worn=" + wornByIndex.size());
            notes.add("spells kept=" + spells.size() + " skipped=" + skippedSpells);
            int reactionPairs = 0;
            for (Map<String, Integer> inner : changedFactionReactions.values()) {
                reactionPairs += inner.size();
            }
            notes.add("globals=" + globals.size() + " journal=" + journal.size()
                + " topics=" + knownTopics.size() + " journalSkipped=" + journalSkipped
                + " factionReps=" + factionReputations.size()
                + " quests=" + journalStages.size() + " questSkipped=" + questSkipped
                + " questsFinished=" + questsFinished
                + " factionReactions=" + reactionPairs
                + " dialogueSkipped=" + dialogueSkipped
                + " globalScripts=" + globalScriptsById.size()
                + " globalScriptSkipped=" + globalScriptSkipped);
            // Batch AW W3 (AW3-GSCR-REMAP): counts only when a local
            // load order was supplied; gated-off notes stay identical.
            if (!aw3GatedOff) {
                notes.add("globalScriptRemapped=" + aw3Remapped
                    + " globalScriptUnmapped=" + aw3Unmapped);
            }
            notes.add("cells=" + cstaCells + " disabledRefs=" + cellDisabled.size()
                + " placedLocks=" + cellLocks.size() + " cellSkipped=" + cellSkipped
                + " cellDeleted=" + cellDeleted + " cellSpawned=" + cellSpawned
                + " cellMoved=" + cellMoved + " cellFog=" + cellFog);
            if (hlocSkipped > 0) {
                notes.add("hlocSkipped=" + hlocSkipped);
            }
            if (markSkipped > 0) {
                notes.add("markSkipped=" + markSkipped);
            }
            if (!levListStates.isEmpty()) {
                notes.add("levListStates=" + levListStates.size());
            }
            if (luaSeen) {
                notes.add("luaManager paths=" + luaScriptPaths.size()
                    + " scripts=" + luaGlobalScripts.size() + " events=" + luaEvents.size()
                    + " inputRecords=" + luaInputRecords.size()
                    + " windowRecords=" + luaWindowRecords.size());
            }
            if (luaSkipped > 0) {
                notes.add("luaManagerSkipped=" + luaSkipped);
            }
            if (weatherTail != null) {
                notes.add("weather current=" + weatherTail.current()
                    + " region=" + weatherTail.currentRegion()
                    + " regions=" + weatherTail.regions().size());
            }
            return snapshot;
        }

        private static List<Integer> padInts(List<Integer> values, int count) {
            List<Integer> out = new ArrayList<>(values);
            while (out.size() < count) {
                out.add(0);
            }
            return out.size() > count ? new ArrayList<>(out.subList(0, count)) : out;
        }

        private static float norm180(float degrees) {
            float wrapped = degrees % 360f;
            if (wrapped > 180f) {
                wrapped -= 360f;
            } else if (wrapped <= -180f) {
                wrapped += 360f;
            }
            return wrapped;
        }
    }
}
