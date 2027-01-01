/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.render.LandMesh;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Everything we care about from Morrowind.esm: objects, NPCs, interiors,
 * land textures, pathgrids, and who sits where in a cell. Not a full game
 * simulation. Wander still walks a straight line; the graph is dump-only.
 *
 * Walking outdoors keeps a 5×5 of cells with the corners cut (21 cells).
 * When you enter an interior, you arrive at the inbound door, not the
 * room’s center.
 */
public final class EsmFile {
    public static final int CELL_INTERIOR = 0x01;
    /** Cell DATA flag: sleeping is not allowed here (loadcell.hpp @ f4bec41). */
    public static final int CELL_NO_SLEEP = 0x04;
    /** Bounding half-size of the active exterior grid (5×5). Corners are cut in {@link #inCellGrid}. */
    public static final int CELL_GRID_RADIUS = 2;
    public static final String CENSUS_CELL = "Seyda Neen, Census and Excise Office";
    public static final String CENSUS_EXIT = "chargen door exit";

    public final Map<String, EsmObject> objects = new LinkedHashMap<>();
    public final Map<String, EsmNpc> npcs = new LinkedHashMap<>();
    public final Map<String, EsmCreature> creatures = new LinkedHashMap<>();
    public final Map<String, EsmLevc> levc = new LinkedHashMap<>();
    public final Map<String, EsmLevi> levi = new LinkedHashMap<>();
    /** {@code SPEL} id (lowercase) → spell record. */
    public final Map<String, EsmSpell> spells = new LinkedHashMap<>();
    /** {@code SOUN} id (lowercase) → sound record (loadsoun.cpp @ f4bec41). */
    public final Map<String, EsmSound> sounds = new LinkedHashMap<>();
    /** {@code SNDG} id (lowercase) -> sound-generator row (loadsndg.cpp @ f4bec41). */
    public final Map<String, CombatSoundRules.SoundGen> soundGens = new LinkedHashMap<>();
    /** {@code REGN} id (lowercase) → region record (loadregn.cpp @ f4bec41). */
    public final Map<String, RegionData> regions = new LinkedHashMap<>();
    /** {@code FACT} id (lowercase) → faction record (loadfact.cpp @ f4bec41). */
    public final Map<String, EsmFaction> factions = new LinkedHashMap<>();
    /** {@code ENCH} id (lowercase) → enchantment record. */
    public final Map<String, EsmEnchantment> enchants = new LinkedHashMap<>();
    /** {@code MGEF} id (lowercase) → effect row. */
    public final Map<String, EsmMagicEffect> magicEffects = new LinkedHashMap<>();
    /**
     * {@code MGEF} INDX → effect row, sized to the largest index loaded so
     * far (grown on demand, later record wins per index; OpenMW
     * {@code IndexedStore::load} insert_or_assign, store.cpp:73-81
     * @ f4bec41). Not final: growth replaces the array.
     */
    public EsmMagicEffect[] magicEffectsByIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
    public final Map<String, EsmRace> races = new LinkedHashMap<>();
    /** {@code BSGN} id (lowercase) → birthsign record. */
    public final Map<String, EsmBirthSign> birthSigns = new LinkedHashMap<>();
    /** {@code SKIL} id (lowercase) → skill record. */
    public final Map<String, EsmSkill> skills = new LinkedHashMap<>();
    /** {@code SKIL} INDX → skill record. Null until that record loads. */
    public final EsmSkill[] skillsByIndex = new EsmSkill[27];
    /** {@code CLAS} id (lowercase) → class record. */
    public final Map<String, EsmClass> classes = new LinkedHashMap<>();
    public final Map<String, EsmBodyPart> bodies = new LinkedHashMap<>();
    public final Set<String> actorIds = new HashSet<>();
    public final List<String> interiorNames = new ArrayList<>();
    public final Set<String> interiorNameSet = new HashSet<>();
    /** Exterior CELL NAME by packed grid, retained during cell scans (travel labels). */
    public final Map<Long, String> exteriorNames = new LinkedHashMap<>();
    /** Exterior CELL RGNN string by packed grid, retained during cell scans. */
    public final Map<Long, String> exteriorRegions = new LinkedHashMap<>();
    /**
     * Merged CELL winners by lowercase interior name, filled by
     * {@link #loadAll}: cell identity/data/name come from the last file
     * defining the cell, while refs union across files in load order
     * ({@code Store<ESM::Cell>::load} context merge, store.cpp:643-724
     * and loadcell.cpp:180-184 @ f4bec41). See {@link #mergedCellRefs}.
     */
    public final Map<String, LoadedCell> interiorCells = new LinkedHashMap<>();
    /** Merged CELL winners by packed exterior grid ({@link #gridKey}); see {@link #interiorCells}. */
    public final Map<Long, LoadedCell> exteriorCells = new LinkedHashMap<>();

    /** Merged exterior cell at a grid, or null (void/interior). */
    public LoadedCell exteriorCellAt(int gridX, int gridY) {
        return exteriorCells.get(gridKey(gridX, gridY));
    }
    /** Merged LAND winners by packed grid; last plugin wins (Store&lt;Land&gt;::load, store.cpp:455-474 @ f4bec41). */
    public final Map<Long, LandRecord> lands = new LinkedHashMap<>();
    public final Map<String, CellRef> inboundSpawns = new LinkedHashMap<>();
    /** All teleport doors into a cell (lowercase destCell), in file order. */
    private final Map<String, List<CellRef>> inboundCandidates = new HashMap<>();
    /**
     * Moved refs leased into a target cell (OpenMW store.cpp:515-530
     * @ f4bec41): target key ("i:name" / "x:gx,gy") → origin+FRMR →
     * ref, in first-lease order with later leases replacing earlier
     * ones for the same origin ref.
     */
    private final Map<String, LinkedHashMap<String, CellRef>> leasedByTarget = new HashMap<>();
    /**
     * Content-file index (load order) currently being merged; -1 outside
     * {@link #readMergedFile}. Single-file scans resolve as file 0.
     */
    private int currentFileIndex = -1;
    /**
     * Merged plain CELL refs by origin key → adjusted refnum key → ref,
     * in load order. A later file's ref with the same adjusted key
     * (upstream {@code adjustRefNum}, loadcell.cpp:19-37 @ f4bec41)
     * replaces the earlier instance in place (LinkedHashMap put);
     * assembled into winners by {@link #assembleMergedCellRefs}.
     */
    private final Map<String, LinkedHashMap<String, CellRef>> mergedCellRefs = new HashMap<>();
    /**
     * Adjusted {@link ItemRefNum} per merged ref, identity-keyed: parsed
     * from the {@code owner:index} key of {@link #adjustedRefKey} at
     * merge time (never re-derived later — a cell-wide file index would
     * mis-own inherited refs whose zero parent byte keeps their defining
     * file; upstream {@code adjustRefNum}, loadcell.cpp:19-37 @ f4bec41).
     * Populated for plain refs in {@link #mergeCell} and moved refs in
     * {@code readMovedRef}; entries are dropped by {@link #forgetRef}
     * when a ref is replaced or its cell is erased. On a merged load
     * this map is the retention; the static single-file scans
     * ({@link #readAllExteriorCells}, {@link #loadInterior(EsmReader, String...)},
     * {@link #loadExterior(EsmReader, int, int)}) run on a throwaway
     * instance, so their single-file owners (file 0) are snapshotted
     * onto each returned {@link LoadedCell} instead (see
     * {@link LoadedCell#adjustedRefNums}). Read the merged-load map
     * via {@link #adjustedRefNumOf} / {@link #adjustedRefNumsSnapshot}.
     */
    private final IdentityHashMap<CellRef, ItemRefNum> adjustedRefNumsByRef = new IdentityHashMap<>();
    /**
     * Moved refs by origin key → adjusted refnum key → target origin
     * key. Newer target wins; a target change wipes the old lease
     * (store.cpp:696-718 @ f4bec41).
     */
    private final Map<String, LinkedHashMap<String, String>> movedByOrigin = new HashMap<>();
    /**
     * {@code LTEX} INTV index → DATA path, later records win by index,
     * DELE erases by index.
     * Flat compatibility view for existing consumers; per-file
     * resolution uses {@link #landTextureIdsByFile} (upstream
     * {@code Store<LandTexture>::load}, store.cpp:399-415 @ f4bec41).
     */
    public final Map<Integer, String> landTextures = new HashMap<>();
    /**
     * Per-content-file LTEX tables: file index → INTV → LTEX NAME
     * (lowercase). Emplace semantics: first record wins per
     * (file, index) within one file (store.cpp:411 @ f4bec41).
     */
    public final Map<Integer, Map<Integer, String>> landTextureIdsByFile = new HashMap<>();
    /** LTEX NAME (lowercase) → DATA path; later record wins by name (upstream {@code mStatic}). */
    private final Map<String, String> landTexturePathsById = new HashMap<>();
    /** LAND packed grid → owning content-file index, for per-file LTEX resolution. */
    private final Map<Long, Integer> landFileByGrid = new HashMap<>();
    /** {@code DIAL} string id (lowercase) → dialogue record with its INFO lines. */
    public final Map<String, EsmDial> dials = new LinkedHashMap<>();
    /** {@code SCPT} script id (lowercase) → parsed script header/text (loadscpt.cpp @ f4bec41). */
    public final Map<String, EsmScript> scripts = new LinkedHashMap<>();
    /**
     * {@code SSCR} start-script ids in file order (loadsscr.cpp:8-42 @ f4bec41:
     * NAME is the script RefId; DELE removes). Fed to startup registration
     * (globalscripts.cpp:199-203 @ f4bec41).
     */
    public final List<String> startupScripts = new ArrayList<>();
    /** {@code GLOB} name (lowercase) → default value. */
    public final Map<String, Float> globals = new LinkedHashMap<>();
    /** {@code GLOB} name (lowercase) → type letter ('f' FLTV, 's' SHRT, 'l' LNGV), beside {@link #globals}. */
    public final Map<String, Character> globalTypes = new LinkedHashMap<>();
    /** {@code GMST} name (lowercase) → typed value (Float FLTV, Integer INTV, String STRV). */
    public final Map<String, Object> gmsts = new LinkedHashMap<>();
    private EsmDial currentDial;
    private CellRef censusExit;
    private final List<PendingPgrd> pendingPgrd = new ArrayList<>();
    private final Map<String, EsmPathgrid> pathgridByInterior = new HashMap<>();
    private final Map<Long, EsmPathgrid> pathgridByGrid = new HashMap<>();

    public static boolean isHiddenMarker(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        return s.equals("prisonmarker") || s.equals("divinemarker") || s.equals("templemarker")
            || s.equals("northmarker");
    }

    public static boolean isPlaceable(String rec) {
        return switch (rec) {
            case "STAT", "DOOR", "CONT", "MISC", "BOOK", "LIGH", "ACTI", "ALCH", "INGR", "WEAP", "APPA", "ARMO", "CLOT",
                 "LOCK", "PROB", "REPA" -> true;
            default -> false;
        };
    }

    /** Single-file load; delegates to {@link #loadAll} of one reader. */
    public static EsmFile load(EsmReader esm) {
        return loadAll(List.of(esm));
    }

    /**
     * Merged load of ordered content files in saved load order: every
     * record map is later-wins by key (OpenMW
     * {@code TypedDynamicStore::load} insert_or_assign,
     * store.cpp:205-215 @ f4bec41), a DELE record erases the earlier
     * same-id record instead of storing (esmstore.cpp:450-455,
     * {@code eraseStatic}), CELL identity/data come from the last file
     * defining the cell while refs union across files (moved refs
     * newer-wins), and LAND winners are retained by grid
     * for {@link #loadInterior(String...)} / {@link #loadExterior(int, int)},
     * and {@code MGEF} rows win per INDX with the index array grown to
     * the largest index seen. Each reader is consumed in order; a parse
     * failure aborts the load naming the file. DIAL/INFO keep OpenMW
     * semantics across files: a repeated DIAL reuses its entry and INFO
     * records append to the current dialogue even across a file boundary
     * (esmloader.cpp:25-26, esmstore.cpp:411-464 @ f4bec41).
     */
    public static EsmFile loadAll(List<? extends EsmReader> readers) {
        EsmFile file = new EsmFile();
        for (int i = 0; i < readers.size(); i++) {
            file.readMergedFile(readers.get(i), "content file #" + (i + 1) + " of " + readers.size(), i);
        }
        file.finishMergedLoad();
        return file;
    }

    /**
     * {@link #loadAll} over content-file paths ({@code .esm} /
     * {@code .esp} / {@code .omwaddon} / {@code .omwgame}): each path is
     * opened and TES3-checked via {@link EsmReader#open} in list order,
     * and any open or parse failure aborts naming the path.
     */
    /** First unknown subrecord tag per record from strict tracking (Batch AS). */
    public final java.util.List<String> unknownSubrecords = new java.util.ArrayList<>();

    /** Content-parse progress for the boot loading indicator (worker-written). */
    public static volatile int contentParseDone;
    public static volatile int contentParseTotal;

    public static EsmFile loadAllPaths(List<Path> paths) {
        EsmFile file = new EsmFile();
        contentParseTotal = paths.size();
        contentParseDone = 0;
        // Prefetch file bytes ahead of the sequential parse: reading the
        // next plugins (hundreds of MB on a full mod load) overlaps the
        // current file's record walk instead of serializing behind it.
        final int window = 3;
        java.util.concurrent.ExecutorService prefetchPool = paths.size() > 1
            ? java.util.concurrent.Executors.newFixedThreadPool(Math.min(4, paths.size())) : null;
        java.util.Map<Integer, java.util.concurrent.Future<byte[]>> pending = new java.util.HashMap<>();
        try {
            for (int k = 0; k < Math.min(window, paths.size()); k++) {
                Path pk = paths.get(k);
                if (prefetchPool == null) {
                    break;
                }
                pending.put(k, prefetchPool.submit(() -> java.nio.file.Files.readAllBytes(pk)));
            }
            for (int i = 0; i < paths.size(); i++) {
                Path path = paths.get(i);
                EsmReader reader;
                try {
                    byte[] data;
                    java.util.concurrent.Future<byte[]> fut = pending.remove(i);
                    if (fut != null) {
                        try {
                            data = fut.get();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException("Cannot open content file " + path + ": interrupted", e);
                        } catch (java.util.concurrent.ExecutionException e) {
                            throw new IllegalStateException("Cannot open content file " + path + ": "
                                + e.getCause().getMessage(), e.getCause());
                        }
                    } else {
                        data = java.nio.file.Files.readAllBytes(path);
                    }
                    reader = new EsmReader(data);
                    if (!"TES3".equals(reader.getRecName())) {
                        throw new IllegalStateException("Not a Morrowind ESM: " + path);
                    }
                    reader.getRecHeader();
                    reader.skipRecord();
                } catch (IllegalStateException e) {
                    throw e;
                } catch (Exception e) {
                    throw new IllegalStateException("Cannot open content file " + path + ": " + e.getMessage(), e);
                }
                if (prefetchPool != null && i + window < paths.size()) {
                    Path pk = paths.get(i + window);
                    pending.put(i + window, prefetchPool.submit(() -> java.nio.file.Files.readAllBytes(pk)));
                }
                reader.setStrictSubrecords(true);
                file.readMergedFile(reader, "content file " + path, i);
                contentParseDone = i + 1;
                file.unknownSubrecords.addAll(reader.getUnknownSubrecords());
            }
        } finally {
            if (prefetchPool != null) {
                prefetchPool.shutdownNow();
            }
        }
        file.finishMergedLoad();
        return file;
    }

    /** One content file into the merged maps; CELL refs union, LAND later-wins by grid. */
    private void readMergedFile(EsmReader esm, String label, int fileIndex) {
        currentFileIndex = fileIndex;
        try {
            while (esm.hasMoreRecs()) {
                String rec = esm.getRecName();
                esm.getRecHeader();
                if (isPlaceable(rec)) {
                    readObject(esm, rec);
                } else if ("SCPT".equals(rec)) {
                    readScript(esm);
                } else if ("SSCR".equals(rec)) {
                    readSscr(esm);
                } else if ("DIAL".equals(rec)) {
                    readDial(esm);
                } else if ("INFO".equals(rec)) {
                    readInfo(esm);
                } else if ("GLOB".equals(rec)) {
                    readGlob(esm);
                } else if ("GMST".equals(rec)) {
                    readGmst(esm);
                } else if ("SKIL".equals(rec)) {
                    readSkill(esm);
                } else if ("CLAS".equals(rec)) {
                    readClass(esm);
                } else if ("BSGN".equals(rec)) {
                    readBirthSign(esm);
                } else if ("RACE".equals(rec)) {
                    readRace(esm);
                } else if ("LEVC".equals(rec)) {
                    readLevc(esm);
                } else if ("LEVI".equals(rec)) {
                    readLevi(esm);
                } else if ("SPEL".equals(rec)) {
                    readSpell(esm);
                } else if ("SOUN".equals(rec)) {
                    readSound(esm);
                } else if ("SNDG".equals(rec)) {
                    readSoundGen(esm);
                } else if ("REGN".equals(rec)) {
                    readRegion(esm);
                } else if ("FACT".equals(rec)) {
                    readFaction(esm);
                } else if ("ENCH".equals(rec)) {
                    readEnchantment(esm);
                } else if ("MGEF".equals(rec)) {
                    readMagicEffect(esm);
                } else if ("NPC_".equals(rec)) {
                    readNpc(esm);
                } else if ("CREA".equals(rec)) {
                    readCreature(esm);
                } else if ("BODY".equals(rec)) {
                    readBody(esm);
                } else if ("LTEX".equals(rec)) {
                    readLandTexture(esm);
                } else if ("PGRD".equals(rec)) {
                    readPathgrid(esm);
                } else if ("CELL".equals(rec)) {
                    LoadedCell cell = readCell(esm, null, 0, 0, 0, 0, true);
                    if (cell != null) {
                        mergeCell(cell);
                    }
                } else if ("LAND".equals(rec)) {
                    LandRecord parsed = readLand(esm, 0, 0, Integer.MAX_VALUE);
                    if (parsed != null) {
                        lands.put(gridKey(parsed.gridX, parsed.gridY), parsed);
                    }
                } else {
                    esm.skipRecord();
                }
            }
            currentFileIndex = -1;
        } catch (RuntimeException e) {
            throw new IllegalStateException("Failed to load " + label + ": " + e.getMessage(), e);
        }
    }

    /** End-of-load merges: assemble union refs, bind pathgrids, lease moved refs into winners, prune dials. */
    private void finishMergedLoad() {
        assembleMergedCellRefs();
        bindPathgrids();
        for (LoadedCell cell : interiorCells.values()) {
            appendLeasedRefs(cell);
        }
        for (LoadedCell cell : exteriorCells.values()) {
            appendLeasedRefs(cell);
        }
        for (LoadedCell cell : interiorCells.values()) {
            attachAdjustedRefNums(cell);
        }
        for (LoadedCell cell : exteriorCells.values()) {
            attachAdjustedRefNums(cell);
        }
        finishDials();
    }

    /**
     * Adjusted refnum key (upstream {@code adjustRefNum},
     * loadcell.cpp:19-37 @ f4bec41): FRMR high byte is a 1-based slot
     * into earlier content files; 0/absent means the current file.
     * Parents here are all earlier files in load order. The parent-slot
     * branch masks the index to its low 24 bits (upstream deletes the
     * old plugin id, loadcell.cpp:29); the addition branch — including
     * a faulty addition whose slot byte exceeds the parent count —
     * keeps the index verbatim, top byte included (upstream sets only
     * the content file, loadcell.cpp:32-36), so two additions sharing
     * a low 24 bits under different top bytes stay distinct refs.
     */
    private static String adjustedRefKey(int frmr, int fileIndex) {
        int local = (frmr >>> 24) & 0xFF;
        if (local >= 1 && local <= fileIndex) {
            return (local - 1) + ":" + (frmr & 0xFFFFFF);
        }
        return fileIndex + ":" + frmr;
    }

    private boolean merging() {
        return currentFileIndex >= 0;
    }

    /** Retains the {@code owner:index} adjusted key as an {@link ItemRefNum}(index, owner) for one ref identity. */
    private void retainAdjustedRefNum(CellRef ref, String adjustedKey) {
        int sep = adjustedKey.indexOf(':');
        int owner = Integer.parseInt(adjustedKey.substring(0, sep));
        int index = Integer.parseInt(adjustedKey.substring(sep + 1));
        adjustedRefNumsByRef.put(ref, new ItemRefNum(index, owner));
    }

    /**
     * Adjusted RefNum retained for this exact ref instance during the
     * merged load (identity lookup), or null when the instance carries
     * none: refs superseded by a later file's replacement and refs of
     * erased cells. The integrator sweeps assembled winners with this
     * value ({@code LuaHandleRegistry.indexRefNum(adjustedRefNumOf(ref), …)});
     * a null means skip the live-index row — never re-derive the owner
     * from the winner cell's defining file, which mis-owns inherited
     * refs. Extraction copies ({@link #loadInterior(String...)},
     * {@link #loadExterior(int, int)}) share ref identities with the
     * winners, so retained values apply to their refs unchanged, and
     * every {@link LoadedCell} handed out also carries the same values
     * in {@link LoadedCell#adjustedRefNums}; refs from the static
     * single-file scans reach their owners only through that
     * cell-local snapshot (their throwaway loader is gone).
     */
    public ItemRefNum adjustedRefNumOf(CellRef ref) {
        return ref == null ? null : adjustedRefNumsByRef.get(ref);
    }

    /**
     * Retains the single-file adjusted RefNum (owner 0, the exact
     * {@link #adjustedRefKey(int, int)} translation a one-file
     * {@link #loadAll} computes) for every ref currently in
     * {@code cell}. Static-scan helper: the scan's throwaway instance
     * is discarded, so {@link #attachAdjustedRefNums} snapshots the
     * result onto the cell before it is returned.
     */
    private void retainSingleFileAdjustedRefs(LoadedCell cell) {
        for (CellRef ref : cell.refs) {
            if (ref != null) {
                retainAdjustedRefNum(ref, adjustedRefKey(ref.frmr, 0));
            }
        }
    }

    /**
     * Snapshots this loader's retained adjusted RefNums for the refs
     * currently in {@code cell} onto {@link LoadedCell#adjustedRefNums}
     * (identity-keyed, unmodifiable, scoped to {@code cell.refs} at
     * this moment). Refs appended later carry no row until re-attached.
     */
    private void attachAdjustedRefNums(LoadedCell cell) {
        Map<CellRef, ItemRefNum> scoped = new IdentityHashMap<>();
        for (CellRef ref : cell.refs) {
            ItemRefNum retained = ref == null ? null : adjustedRefNumsByRef.get(ref);
            if (retained != null) {
                scoped.put(ref, retained);
            }
        }
        cell.adjustedRefNums = Collections.unmodifiableMap(scoped);
    }

    /**
     * Snapshot copy (identity-keyed) of every retained adjusted RefNum:
     * plain union refs and currently-leased moved refs, minus replaced
     * and erased instances. Mutating the returned map does not affect
     * the loader, and retained {@link ItemRefNum}s are immutable. Note
     * a plain ref moved out of its origin cell stays in the snapshot
     * (it remains in the union map) even though assembly excludes it
     * from the origin winner — its leased instance in the target cell
     * is a distinct ref identity with its own entry; sweep winners by
     * identity via {@link #adjustedRefNumOf} rather than by snapshot
     * membership alone.
     */
    public Map<CellRef, ItemRefNum> adjustedRefNumsSnapshot() {
        return Collections.unmodifiableMap(new IdentityHashMap<>(adjustedRefNumsByRef));
    }

    /** Effective LTEX/LAND owner file: merged index, or 0 for single-file scans. */
    private int ownerFileIndex() {
        return merging() ? currentFileIndex : 0;
    }

    /**
     * Merged CELL ingest: identity/data from this (latest) version;
     * plain refs union by adjusted key with in-place replace. A DELE
     * head erases the cell instead (task semantics; upstream
     * {@code Store<Cell>} has no {@code eraseStatic} override,
     * store.hpp:357-415 @ f4bec41, so upstream keeps the cell).
     */
    private void mergeCell(LoadedCell cell) {
        String origin = originKey(cell.interior, cell.name, cell.gridX, cell.gridY);
        if (cell.deletedRecord) {
            eraseCell(cell, origin);
            return;
        }
        LinkedHashMap<String, CellRef> merged =
            mergedCellRefs.computeIfAbsent(origin, k -> new LinkedHashMap<>());
        for (CellRef ref : cell.refs) {
            String key = adjustedRefKey(ref.frmr, currentFileIndex);
            CellRef replaced = merged.put(key, ref);
            retainAdjustedRefNum(ref, key);
            if (replaced != null && replaced != ref) {
                forgetRef(replaced);
            }
        }
        if (cell.interior) {
            interiorCells.put(cell.name.toLowerCase(Locale.ROOT), cell);
        } else {
            exteriorCells.put(gridKey(cell.gridX, cell.gridY), cell);
        }
    }

    /** DELE CELL: drop winner, union refs, moved/lease state, and name retention for this cell. */
    private void eraseCell(LoadedCell deletedCell, String origin) {
        Set<CellRef> refs = Collections.newSetFromMap(new IdentityHashMap<>());
        LinkedHashMap<String, CellRef> merged = mergedCellRefs.remove(origin);
        if (merged != null) {
            refs.addAll(merged.values());
        }
        refs.addAll(deletedCell.refs);
        LoadedCell winner = deletedCell.interior
            ? interiorCells.remove(deletedCell.name.toLowerCase(Locale.ROOT))
            : exteriorCells.remove(gridKey(deletedCell.gridX, deletedCell.gridY));
        if (winner != null) {
            refs.addAll(winner.refs);
        }
        String prefix = origin + "#";
        for (LinkedHashMap<String, CellRef> leases : leasedByTarget.values()) {
            Iterator<Map.Entry<String, CellRef>> it = leases.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, CellRef> entry = it.next();
                if (entry.getKey().startsWith(prefix)) {
                    refs.add(entry.getValue());
                    it.remove();
                }
            }
        }
        LinkedHashMap<String, CellRef> ownLeases = leasedByTarget.remove(origin);
        if (ownLeases != null) {
            refs.addAll(ownLeases.values());
        }
        for (CellRef ref : refs) {
            forgetRef(ref);
        }
        movedByOrigin.remove(origin);
        if (deletedCell.interior) {
            interiorNameSet.remove(deletedCell.name.toLowerCase(Locale.ROOT));
            interiorNames.removeIf(name -> name.equalsIgnoreCase(deletedCell.name));
        } else {
            long key = GlobalMapImage.cellKey(deletedCell.gridX, deletedCell.gridY);
            exteriorNames.remove(key);
            exteriorRegions.remove(key);
        }
    }

    /**
     * Builds each winner's own refs from the union map in load order,
     * excluding refs moved out of the cell in any file (upstream
     * {@code mMovedRefs} exclusion, cellstore.cpp:854-860 @ f4bec41).
     * Leased refs append afterwards in {@link #finishMergedLoad}.
     */
    private void assembleMergedCellRefs() {
        List<LoadedCell> winners = new ArrayList<>(interiorCells.values());
        winners.addAll(exteriorCells.values());
        for (LoadedCell cell : winners) {
            String origin = originKey(cell.interior, cell.name, cell.gridX, cell.gridY);
            LinkedHashMap<String, CellRef> merged = mergedCellRefs.get(origin);
            if (merged == null) {
                continue;
            }
            LinkedHashMap<String, String> moved = movedByOrigin.get(origin);
            cell.refs.clear();
            for (Map.Entry<String, CellRef> entry : merged.entrySet()) {
                if (moved == null || !moved.containsKey(entry.getKey())) {
                    cell.refs.add(entry.getValue());
                }
            }
            cell.mergedOwnRefs = cell.refs.size();
        }
    }

    /** Drops one superseded ref object from inbound-spawn/census state and retained adjusted RefNums. */
    private void forgetRef(CellRef ref) {
        adjustedRefNumsByRef.remove(ref);
        if (censusExit == ref) {
            censusExit = null;
        }
        // Only teleport refs with a destination ever entered the
        // inbound maps (noteInbound), and only under their own
        // destCell key: touching just that key keeps this O(1)-ish
        // per forgotten ref instead of rescanning every candidate
        // list (the merged groundcover load replaces ~10^5 refs
        // and each full scan made the load quadratic).
        if (!ref.teleport || ref.destCell.isEmpty()) {
            return;
        }
        String key = ref.destCell.toLowerCase(Locale.ROOT);
        List<CellRef> candidates = inboundCandidates.get(key);
        if (candidates != null) {
            candidates.remove(ref);
            if (candidates.isEmpty()) {
                inboundCandidates.remove(key);
            }
        }
        if (inboundSpawns.get(key) == ref) {
            inboundSpawns.remove(key);
            if (candidates != null && !candidates.isEmpty()) {
                inboundSpawns.putIfAbsent(key, candidates.get(0));
            }
        }
    }

    /**
     * Every exterior CELL in the stream, in file order, with no grid-range
     * filtering (interiors are consumed and dropped). Groundcover content
     * files carry one CELL per tile across the whole map
     * (groundcoverstore.cpp:44-50 @ f4bec41), so the viewer loaders'
     * radius window cannot be used. Leased (MVRF) refs never enter a
     * returned cell's refs, exactly as in loadExterior. Every returned
     * cell carries its refs' single-file adjusted RefNums (owner 0) in
     * {@link LoadedCell#adjustedRefNums}.
     */
    public static List<LoadedCell> readAllExteriorCells(EsmReader esm) {
        EsmFile file = new EsmFile();
        List<LoadedCell> out = new ArrayList<>();
        while (esm.hasMoreRecs()) {
            String rec = esm.getRecName();
            esm.getRecHeader();
            if ("CELL".equals(rec)) {
                LoadedCell cell = file.readCell(esm, null, 0, 0,
                    Integer.MAX_VALUE / 2, Integer.MAX_VALUE / 2);
                if (cell != null) {
                    out.add(cell);
                }
            } else {
                esm.skipRecord();
            }
        }
        for (LoadedCell cell : out) {
            file.retainSingleFileAdjustedRefs(cell);
            file.attachAdjustedRefNums(cell);
        }
        return out;
    }

    /** Points a loaded cell at this file's merged record maps (shared references, not copies). */
    private void attachTo(LoadedCell cell) {
        cell.objects = objects;
        cell.npcs = npcs;
        cell.creatures = creatures;
        cell.levc = levc;
        cell.levi = levi;
        cell.spells = spells;
        cell.sounds = sounds;
        cell.soundGens = List.copyOf(soundGens.values());
        cell.regions = regions;
        cell.exteriorNames = exteriorNames;
        cell.exteriorRegions = exteriorRegions;
        cell.interiorNameSet = interiorNameSet;
        cell.factions = factions;
        cell.enchants = enchants;
        cell.magicEffects = magicEffects;
        cell.magicEffectsByIndex = magicEffectsByIndex;
        cell.races = races;
        cell.birthSigns = birthSigns;
        cell.skills = skills;
        cell.skillsByIndex = skillsByIndex;
        cell.classes = classes;
        cell.bodies = bodies;
        cell.actorIds = actorIds;
        cell.landTextures = landTextures;
        cell.dials = dials;
        cell.scripts = scripts;
        cell.globals = globals;
        cell.globalTypes = globalTypes;
        cell.gmsts = gmsts;
    }

    public static LoadedCell loadInterior(EsmReader esm, String... wanted) {
        EsmFile file = new EsmFile();
        LoadedCell[] hits = new LoadedCell[wanted.length];
        while (esm.hasMoreRecs()) {
            String rec = esm.getRecName();
            esm.getRecHeader();
            if (isPlaceable(rec)) {
                file.readObject(esm, rec);
            } else if ("NPC_".equals(rec)) {
                file.readNpc(esm);
            } else if ("CREA".equals(rec)) {
                file.readCreature(esm);
            } else if ("LEVC".equals(rec)) {
                file.readLevc(esm);
            } else if ("LEVI".equals(rec)) {
                file.readLevi(esm);
            } else if ("SPEL".equals(rec)) {
                file.readSpell(esm);
            } else if ("SOUN".equals(rec)) {
                file.readSound(esm);
            } else if ("SNDG".equals(rec)) {
                file.readSoundGen(esm);
            } else if ("REGN".equals(rec)) {
                file.readRegion(esm);
            } else if ("FACT".equals(rec)) {
                file.readFaction(esm);
            } else if ("ENCH".equals(rec)) {
                file.readEnchantment(esm);
            } else if ("MGEF".equals(rec)) {
                file.readMagicEffect(esm);
            } else if ("RACE".equals(rec)) {
                file.readRace(esm);
            } else if ("BSGN".equals(rec)) {
                file.readBirthSign(esm);
            } else if ("SKIL".equals(rec)) {
                file.readSkill(esm);
            } else if ("CLAS".equals(rec)) {
                file.readClass(esm);
            } else if ("BODY".equals(rec)) {
                file.readBody(esm);
            } else if ("CELL".equals(rec)) {
                LoadedCell cell = file.readCell(esm, wanted, Integer.MIN_VALUE, Integer.MIN_VALUE, 0, 0);
                if (cell != null) {
                    for (int i = 0; i < wanted.length; i++) {
                        if (wanted[i].equalsIgnoreCase(cell.name)) {
                            hits[i] = cell;
                            break;
                        }
                    }
                }
            } else if ("PGRD".equals(rec)) {
                file.readPathgrid(esm);
            } else if ("SCPT".equals(rec)) {
                file.readScript(esm);
            } else if ("DIAL".equals(rec)) {
                file.readDial(esm);
            } else if ("INFO".equals(rec)) {
                file.readInfo(esm);
            } else if ("GLOB".equals(rec)) {
                file.readGlob(esm);
            } else if ("GMST".equals(rec)) {
                file.readGmst(esm);
            } else {
                esm.skipRecord();
            }
        }
        LoadedCell found = null;
        for (LoadedCell hit : hits) {
            if (hit != null) {
                found = hit;
                break;
            }
        }
        if (found == null) {
            throw new IllegalStateException("No interior CELL matching " + java.util.Arrays.toString(wanted)
                + ". Interiors matching Census/Prison: " + file.hintNames());
        }
        file.attachTo(found);
        file.appendLeasedRefs(found);
        file.retainSingleFileAdjustedRefs(found);
        file.attachAdjustedRefNums(found);
        file.bindPathgrids();
        found.pathgrid = file.pathgridForInterior(found.name);
        file.applySpawn(found);
        file.finishDials();
        return found;
    }

    public static LoadedCell loadExterior(EsmReader esm, int gridX, int gridY) {
        return loadExterior(esm, gridX, gridY, CELL_GRID_RADIUS);
    }

    /** Far ring cap: distant tiles reach at most this many cells out. */
    static final int FAR_RADIUS_CAP = 5;

    static int farRadiusFor(int radius, double viewDistance) {
        int computed = Math.min(radius + 12, Math.max(radius + 1,
            (int) Math.ceil(viewDistance / (double) LandRecord.CELL_SIZE)));
        return Math.min(computed, Math.max(FAR_RADIUS_CAP, radius + 1));
    }

    public static LoadedCell loadExterior(EsmReader esm, int gridX, int gridY, int radius) {
        int farRadius = farRadiusFor(radius, DebugVars.exteriorViewDistance);
        EsmFile file = new EsmFile();
        Map<Long, LoadedCell> cells = new HashMap<>();
        Map<Long, LoadedCell> farCells = new HashMap<>();
        Map<Long, LandRecord> lands = new HashMap<>();
        while (esm.hasMoreRecs()) {
            String rec = esm.getRecName();
            esm.getRecHeader();
            if (isPlaceable(rec)) {
                file.readObject(esm, rec);
            } else if ("NPC_".equals(rec)) {
                file.readNpc(esm);
            } else if ("CREA".equals(rec)) {
                file.readCreature(esm);
            } else if ("LEVC".equals(rec)) {
                file.readLevc(esm);
            } else if ("LEVI".equals(rec)) {
                file.readLevi(esm);
            } else if ("SPEL".equals(rec)) {
                file.readSpell(esm);
            } else if ("SOUN".equals(rec)) {
                file.readSound(esm);
            } else if ("SNDG".equals(rec)) {
                file.readSoundGen(esm);
            } else if ("REGN".equals(rec)) {
                file.readRegion(esm);
            } else if ("FACT".equals(rec)) {
                file.readFaction(esm);
            } else if ("ENCH".equals(rec)) {
                file.readEnchantment(esm);
            } else if ("MGEF".equals(rec)) {
                file.readMagicEffect(esm);
            } else if ("RACE".equals(rec)) {
                file.readRace(esm);
            } else if ("BSGN".equals(rec)) {
                file.readBirthSign(esm);
            } else if ("SKIL".equals(rec)) {
                file.readSkill(esm);
            } else if ("CLAS".equals(rec)) {
                file.readClass(esm);
            } else if ("BODY".equals(rec)) {
                file.readBody(esm);
            } else if ("LTEX".equals(rec)) {
                file.readLandTexture(esm);
            } else if ("CELL".equals(rec)) {
                LoadedCell cell = file.readCell(esm, null, gridX, gridY, radius, farRadius);
                if (cell != null) {
                    if (inCellGrid(cell.gridX, cell.gridY, gridX, gridY, radius)) {
                        cells.put(gridKey(cell.gridX, cell.gridY), cell);
                    } else {
                        farCells.put(gridKey(cell.gridX, cell.gridY), cell);
                    }
                }
            } else if ("LAND".equals(rec)) {
                LandRecord parsed = file.readLand(esm, gridX, gridY, farRadius);
                if (parsed != null) {
                    lands.put(gridKey(parsed.gridX, parsed.gridY), parsed);
                }
            } else if ("PGRD".equals(rec)) {
                file.readPathgrid(esm);
            } else if ("SCPT".equals(rec)) {
                file.readScript(esm);
            } else if ("DIAL".equals(rec)) {
                file.readDial(esm);
            } else if ("INFO".equals(rec)) {
                file.readInfo(esm);
            } else if ("GLOB".equals(rec)) {
                file.readGlob(esm);
            } else if ("GMST".equals(rec)) {
                file.readGmst(esm);
            } else {
                esm.skipRecord();
            }
        }
        LoadedCell center = cells.get(gridKey(gridX, gridY));
        if (center == null) {
            throw new IllegalStateException("No exterior CELL at (" + gridX + ", " + gridY + ")");
        }
        for (LoadedCell part : cells.values()) {
            file.appendLeasedRefs(part);
        }
        for (LoadedCell part : farCells.values()) {
            file.appendLeasedRefs(part);
        }
        file.attachTo(center);
        Map<Long, LoadedCell> allCells = new HashMap<>(cells);
        allCells.putAll(farCells);
        file.buildExteriorGrid(center, gridX, gridY, radius, farRadius, allCells, lands);
        file.retainSingleFileAdjustedRefs(center);
        file.attachAdjustedRefNums(center);
        file.finishDials();
        return center;
    }

    /**
     * Builds the exterior tile grid on {@code center} from per-grid cell
     * and land winners: near tiles take winner refs, far tiles are
     * land-gated visual rings, then coarse/edge flags and pathgrids.
     */
    private void buildExteriorGrid(LoadedCell center, int gridX, int gridY, int radius, int farRadius,
                                   Map<Long, LoadedCell> cellsByKey, Map<Long, LandRecord> landsByKey) {
        List<CellRef> ordered = new ArrayList<>();
        for (int x = gridX - farRadius; x <= gridX + farRadius; x++) {
            for (int y = gridY - farRadius; y <= gridY + farRadius; y++) {
                long key = gridKey(x, y);
                LandRecord land = landsByKey.get(key);
                if (!inCellGrid(x, y, gridX, gridY, radius)) {
                    if (land == null) {
                        continue;
                    }
                    GridTile farTile = new GridTile();
                    farTile.gridX = x;
                    farTile.gridY = y;
                    farTile.far = true;
                    farTile.refStart = ordered.size();
                    LoadedCell farPart = cellsByKey.get(key);
                    if (farPart != null) {
                        farTile.refs = farPart.refs.size();
                        ordered.addAll(farPart.refs);
                    }
                    farTile.land = land;
                    farTile.landTextures = landTexturesForLand(x, y);
                    center.tiles.add(farTile);
                    center.lands.add(land);
                    continue;
                }
                if (land == null) {
                    land = LandRecord.flat(x, y);
                }
                LoadedCell part = cellsByKey.get(key);
                GridTile tile = new GridTile();
                tile.gridX = x;
                tile.gridY = y;
                tile.name = part != null ? part.name : "";
                tile.refStart = ordered.size();
                if (part != null) {
                    ordered.addAll(part.refs);
                    tile.refs = part.refs.size();
                }
                tile.land = land;
                tile.landTextures = landTexturesForLand(x, y);
                center.tiles.add(tile);
                center.lands.add(land);
                if (x == gridX && y == gridY) {
                    center.land = land;
                }
            }
        }
        assignTiers(center.tiles, gridX, gridY, radius);
        center.refs.clear();
        center.refs.addAll(ordered);
        bindPathgrids();
        for (GridTile tile : center.tiles) {
            tile.pathgrid = pathgridForGrid(tile.gridX, tile.gridY);
        }
        center.pathgrid = pathgridForGrid(center.gridX, center.gridY);
        applyCensusExitSpawn(center);
    }

    /**
     * Assigns land detail tiers by Chebyshev ring around the active centre
     * ({@link LandMesh#tierForChebyshev}: fine, then coarse-4 from
     * {@code radius + 2}, then coarse-8 from {@code radius + 6}), derives
     * the legacy {@code coarse} flag ({@code tier != FINE}), and flags each
     * coarse tile edge facing a strictly finer neighbour so LandMesh can
     * stitch it (phase 63, widened to the coarse-8/coarse-4 border in
     * batch BG W1). Ring adjacency differs by at most one tier step, so a
     * coarse-8 tile never faces a fine tile here. At the default radius
     * (2) and default view distance the far ring reaches only
     * {@code radius + 1}, so every tile stays FINE exactly as before.
     */
    static void assignTiers(List<GridTile> tiles, int centerX, int centerY, int radius) {
        Map<Long, GridTile> tileByKey = new HashMap<>();
        for (GridTile tile : tiles) {
            tileByKey.put(gridKey(tile.gridX, tile.gridY), tile);
            int cheb = Math.max(Math.abs(tile.gridX - centerX), Math.abs(tile.gridY - centerY));
            tile.tier = LandMesh.tierForChebyshev(cheb, radius);
            tile.coarse = tile.tier != LandMesh.Tier.FINE;
            tile.fineEdges = 0;
        }
        for (GridTile tile : tiles) {
            if (tile.tier == LandMesh.Tier.FINE) {
                continue;
            }
            GridTile east = tileByKey.get(gridKey(tile.gridX + 1, tile.gridY));
            if (east != null && east.effectiveTier().ordinal() < tile.tier.ordinal()) {
                tile.fineEdges |= 1;
            }
            GridTile west = tileByKey.get(gridKey(tile.gridX - 1, tile.gridY));
            if (west != null && west.effectiveTier().ordinal() < tile.tier.ordinal()) {
                tile.fineEdges |= 2;
            }
            GridTile north = tileByKey.get(gridKey(tile.gridX, tile.gridY + 1));
            if (north != null && north.effectiveTier().ordinal() < tile.tier.ordinal()) {
                tile.fineEdges |= 4;
            }
            GridTile south = tileByKey.get(gridKey(tile.gridX, tile.gridY - 1));
            if (south != null && south.effectiveTier().ordinal() < tile.tier.ordinal()) {
                tile.fineEdges |= 8;
            }
        }
    }

    /**
     * Merged interior extraction: the winner CELL for the first wanted
     * name present, as a fresh {@link LoadedCell} sharing this file's
     * merged maps (refs are the winner's own plus leased moved refs).
     */
    public LoadedCell loadInterior(String... wanted) {
        LoadedCell found = null;
        if (wanted != null) {
            for (String name : wanted) {
                if (name != null) {
                    found = interiorCells.get(name.toLowerCase(Locale.ROOT));
                    if (found != null) {
                        break;
                    }
                }
            }
        }
        if (found == null) {
            throw new IllegalStateException("No interior CELL matching " + java.util.Arrays.toString(wanted)
                + ". Interiors matching Census/Prison: " + hintNames());
        }
        LoadedCell cell = copyCell(found);
        attachTo(cell);
        attachAdjustedRefNums(cell);
        bindPathgrids();
        cell.pathgrid = pathgridForInterior(cell.name);
        applySpawn(cell);
        return cell;
    }

    /** Merged exterior extraction at {@link #CELL_GRID_RADIUS}; see {@link #loadExterior(int, int, int)}. */
    public LoadedCell loadExterior(int gridX, int gridY) {
        return loadExterior(gridX, gridY, CELL_GRID_RADIUS);
    }

    /**
     * Merged exterior extraction: a fresh center cell built from the
     * per-grid CELL/LAND winners around ({@code gridX}, {@code gridY}),
     * sharing this file's merged maps. Throws when the center grid has
     * no winner CELL.
     */
    public LoadedCell loadExterior(int gridX, int gridY, int radius) {
        LoadedCell winner = exteriorCells.get(gridKey(gridX, gridY));
        if (winner == null) {
            throw new IllegalStateException("No exterior CELL at (" + gridX + ", " + gridY + ")");
        }
        int farRadius = farRadiusFor(radius, DebugVars.exteriorViewDistance);
        LoadedCell center = copyCell(winner);
        attachTo(center);
        buildExteriorGrid(center, gridX, gridY, radius, farRadius, exteriorCells, lands);
        attachAdjustedRefNums(center);
        return center;
    }

    /** Merged interior listing: one summary per winner interior, first-appearance order, spawn applied. */
    public List<InteriorSummary> listInteriors() {
        List<InteriorSummary> out = new ArrayList<>();
        for (LoadedCell cell : interiorCells.values()) {
            InteriorSummary summary = new InteriorSummary();
            summary.name = cell.name;
            summary.fogDensity = cell.fogDensity;
            System.arraycopy(cell.fogColor, 0, summary.fogColor, 0, 3);
            int own = cell.mergedOwnRefs >= 0 ? cell.mergedOwnRefs : cell.refs.size();
            summary.refs = own;
            float minX = Float.POSITIVE_INFINITY;
            float minY = Float.POSITIVE_INFINITY;
            float minZ = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY;
            float maxY = Float.NEGATIVE_INFINITY;
            float maxZ = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < own && i < cell.refs.size(); i++) {
                CellRef ref = cell.refs.get(i);
                minX = Math.min(minX, ref.pos[0]);
                minY = Math.min(minY, ref.pos[1]);
                minZ = Math.min(minZ, ref.pos[2]);
                maxX = Math.max(maxX, ref.pos[0]);
                maxY = Math.max(maxY, ref.pos[1]);
                maxZ = Math.max(maxZ, ref.pos[2]);
            }
            if (summary.refs > 0 && minX <= maxX) {
                summary.dx = maxX - minX;
                summary.dy = maxY - minY;
                summary.dz = maxZ - minZ;
                summary.span = Math.max(summary.dx, Math.max(summary.dy, summary.dz));
            }
            out.add(summary);
        }
        for (InteriorSummary summary : out) {
            applySpawn(summary);
        }
        return out;
    }

    /** Shallow extraction copy: scalar/array/list fields cloned, record maps attached by the caller. */
    private static LoadedCell copyCell(LoadedCell src) {
        LoadedCell cell = new LoadedCell();
        cell.name = src.name;
        cell.interior = src.interior;
        cell.gridX = src.gridX;
        cell.gridY = src.gridY;
        cell.waterLevel = src.waterLevel;
        cell.hasWater = src.hasWater;
        cell.noSleep = src.noSleep;
        cell.region = src.region;
        cell.hasSpawn = src.hasSpawn;
        cell.spawnCandidates.addAll(src.spawnCandidates);
        cell.fogDensity = src.fogDensity;
        cell.pathgrid = src.pathgrid;
        cell.mergedOwnRefs = src.mergedOwnRefs;
        System.arraycopy(src.ambient, 0, cell.ambient, 0, 3);
        System.arraycopy(src.sunlight, 0, cell.sunlight, 0, 3);
        System.arraycopy(src.fogColor, 0, cell.fogColor, 0, 3);
        System.arraycopy(src.spawnPos, 0, cell.spawnPos, 0, 3);
        System.arraycopy(src.spawnRot, 0, cell.spawnRot, 0, 3);
        cell.refs.addAll(src.refs);
        return cell;
    }

    /**
     * Chebyshev disk of {@code radius}, with the four square corners dropped when
     * {@code radius >= 2} (a 5×5 with corners cut).
     */
    public static boolean inCellGrid(int x, int y, int cx, int cy, int radius) {
        int dx = Math.abs(x - cx);
        int dy = Math.abs(y - cy);
        if (dx > radius || dy > radius) {
            return false;
        }
        return radius < 2 || dx != radius || dy != radius;
    }

    static long gridKey(int x, int y) {
        return ((long) x << 32) ^ (y & 0xffffffffL);
    }

    private void readPathgrid(EsmReader esm) {
        EsmPathgrid g = new EsmPathgrid();
        boolean deleted = false;
        int declaredPoints = 0;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> g.name = esm.getHString();
                case "DATA" -> {
                    esm.getSubHeader();
                    g.gridX = esm.getI32();
                    g.gridY = esm.getI32();
                    g.granularity = esm.getI16();
                    declaredPoints = esm.getU16();
                }
                case "PGRP" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() != 16 * declaredPoints) {
                        System.err.println("PGRD skip PGRP size name=" + g.name);
                        esm.skipRestOfSub();
                        skipRestOfRecord(esm);
                        return;
                    }
                    for (int i = 0; i < declaredPoints; i++) {
                        EsmPathgrid.Point p = new EsmPathgrid.Point();
                        p.x = esm.getI32();
                        p.y = esm.getI32();
                        p.z = esm.getI32();
                        p.autogenerated = esm.getU8();
                        p.connections = esm.getU8();
                        esm.skip(2);
                        g.points.add(p);
                    }
                }
                case "PGRC" -> {
                    esm.getSubHeader();
                    int size = esm.leftSub();
                    if (size < 0 || size % 4 != 0) {
                        System.err.println("PGRD skip PGRC size name=" + g.name);
                        esm.skipRestOfSub();
                        skipRestOfRecord(esm);
                        return;
                    }
                    int n = size / 4;
                    int[] raw = new int[n];
                    for (int i = 0; i < n; i++) {
                        raw[i] = esm.getU32();
                    }
                    int at = 0;
                    for (int i = 0; i < g.points.size(); i++) {
                        int conn = g.points.get(i).connections;
                        if (at + conn > n) {
                            System.err.println("PGRD skip connections name=" + g.name);
                            esm.skipRestOfSub();
                            skipRestOfRecord(esm);
                            return;
                        }
                        for (int k = 0; k < conn; k++) {
                            EsmPathgrid.Edge e = new EsmPathgrid.Edge();
                            e.v0 = i;
                            e.v1 = raw[at++];
                            g.edges.add(e);
                        }
                    }
                }
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        pendingPgrd.add(new PendingPgrd(g, deleted));
    }

    private static void skipRestOfRecord(EsmReader esm) {
        while (esm.hasMoreSubs()) {
            esm.getSubName();
            esm.skipHSub();
        }
    }

    private void bindPathgrids() {
        for (PendingPgrd pending : pendingPgrd) {
            EsmPathgrid g = pending.grid;
            boolean interior = g.gridX == 0 && g.gridY == 0
                && interiorNameSet.contains(g.name.toLowerCase(Locale.ROOT));
            if (pending.deleted || g.points.isEmpty() || g.edges.isEmpty()) {
                if (interior) {
                    pathgridByInterior.remove(g.name.toLowerCase(Locale.ROOT));
                } else {
                    pathgridByGrid.remove(gridKey(g.gridX, g.gridY));
                }
            } else if (interior) {
                pathgridByInterior.put(g.name.toLowerCase(Locale.ROOT), g);
            } else {
                pathgridByGrid.put(gridKey(g.gridX, g.gridY), g);
            }
        }
    }

    private EsmPathgrid pathgridForInterior(String name) {
        EsmPathgrid g = pathgridByInterior.get(name.toLowerCase(Locale.ROOT));
        return g != null ? g : EsmPathgrid.NONE;
    }

    private EsmPathgrid pathgridForGrid(int x, int y) {
        EsmPathgrid g = pathgridByGrid.get(gridKey(x, y));
        return g != null ? g : EsmPathgrid.NONE;
    }

    private static final class PendingPgrd {
        final EsmPathgrid grid;
        final boolean deleted;

        PendingPgrd(EsmPathgrid grid, boolean deleted) {
            this.grid = grid;
            this.deleted = deleted;
        }
    }

    /**
     * CELL-only pass: interior size, fog, inbound door spawn. Skips STAT/DOOR object records.
     * Use from the debug CLI; {@link #loadInterior} is still required to place a cell.
     */
    public static List<InteriorSummary> listInteriors(EsmReader esm) {
        EsmFile file = new EsmFile();
        List<InteriorSummary> list = new ArrayList<>();
        while (esm.hasMoreRecs()) {
            String rec = esm.getRecName();
            esm.getRecHeader();
            if (!"CELL".equals(rec)) {
                esm.skipRecord();
                continue;
            }
            InteriorSummary summary = file.readInteriorSummary(esm);
            if (summary != null) {
                list.add(summary);
            }
        }
        for (InteriorSummary summary : list) {
            file.applySpawn(summary);
        }
        return list;
    }

    private void applySpawn(LoadedCell cell) {
        String key = cell.name.toLowerCase(Locale.ROOT);
        CellRef inbound = inboundSpawns.get(key);
        if (inbound == null) {
            return;
        }
        System.arraycopy(inbound.destPos, 0, cell.spawnPos, 0, 3);
        System.arraycopy(inbound.destRot, 0, cell.spawnRot, 0, 3);
        cell.hasSpawn = true;
        List<CellRef> candidates = inboundCandidates.get(key);
        if (candidates != null) {
            cell.spawnCandidates.addAll(candidates);
        }
    }

    private void applySpawn(InteriorSummary cell) {
        CellRef inbound = inboundSpawns.get(cell.name.toLowerCase(Locale.ROOT));
        if (inbound == null) {
            return;
        }
        System.arraycopy(inbound.destPos, 0, cell.spawnPos, 0, 3);
        System.arraycopy(inbound.destRot, 0, cell.spawnRot, 0, 3);
        cell.hasSpawn = true;
    }

    private static boolean matchWanted(String[] wanted, String name) {
        for (String w : wanted) {
            if (w.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    private String hintNames() {
        List<String> hints = new ArrayList<>();
        for (String n : interiorNames) {
            String lower = n.toLowerCase(Locale.ROOT);
            if (lower.contains("census") || lower.contains("prison ship")) {
                hints.add(n);
            }
        }
        return hints.toString();
    }

    /**
     * One 24-byte ENAM effect line: effect id (i16), skill (i8),
     * attribute (i8), then range, area, duration, magnitude low and
     * high (i32 each). The sub header is already read; potions,
     * spells, and enchantments all repeat this shape.
     */
    private static EsmEffect readEffectLine(EsmReader esm) {
        int effectId = esm.getI16();
        int skill = esm.getI8();
        int attribute = esm.getI8();
        int range = esm.getI32();
        int area = esm.getI32();
        int duration = esm.getI32();
        int magnMin = esm.getI32();
        int magnMax = esm.getI32();
        return new EsmEffect(effectId, skill, attribute, range, area, duration, magnMin, magnMax);
    }

    private void readObject(EsmReader esm, String rec) {
        EsmObject obj = new EsmObject();
        obj.rec = rec;
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> obj.id = esm.getHString();
                case "FNAM" -> obj.name = esm.getHString();
                case "MODL" -> obj.model = esm.getHString();
                case "ITEX" -> obj.icon = esm.getHString();
                case "SCRI" -> obj.scriptId = esm.getHString();
                case "NPCO" -> {
                    // Container inventory entry: count, then item id (same
                    // layout the NPC inventory parser reads).
                    esm.getSubHeader();
                    int count = esm.getI32();
                    int n = Math.min(esm.leftSub(), 32);
                    String item = n > 0 ? esm.takeString(n) : "";
                    esm.skipRestOfSub();
                    if (!item.isEmpty()) {
                        obj.contents.add(new EsmObject.ContItem(item, Math.max(1, count)));
                    }
                }
                case "CNDT" -> {
                    // Container data: max weight (f32), flags (i32)
                    // (loadcont.hpp:55-56 @ f4bec41).
                    esm.getSubHeader();
                    if ("CONT".equals(rec)) {
                        if (esm.leftSub() >= 4) {
                            obj.containerMaxWeight = esm.getF32();
                        }
                        if (esm.leftSub() >= 4) {
                            obj.containerFlags = esm.getI32();
                        }
                    }
                    esm.skipRestOfSub();
                }
                case "LHDT" -> {
                    esm.getSubHeader();
                    if ("LIGH".equals(rec)) {
                        esm.getF32();
                        esm.getI32();
                        if (esm.leftSub() >= 4) {
                            obj.lightUsageTime = esm.getI32();
                        }
                        obj.lightRadius = esm.getI32();
                        obj.lightColor = esm.getI32();
                        obj.lightFlags = esm.getI32();
                        obj.hasLight = true;
                    }
                    esm.skipRestOfSub();
                }
                case "CTDT" -> {
                    esm.getSubHeader();
                    if ("CLOT".equals(rec)) {
                        obj.clothType = esm.getI32();
                        obj.weight = esm.getF32();
                        obj.value = esm.getU16();
                        if (esm.leftSub() >= 2) {
                            // CTDT mEnchant u16 (loadclot.hpp:42-48 @ f4bec41).
                            obj.enchantPoints = esm.getU16();
                        }
                    }
                    esm.skipRestOfSub();
                }
                case "AODT" -> {
                    // type i32, weight f32, value i32, health i32, enchant i32,
                    // armor rating i32. Short records read what fits.
                    esm.getSubHeader();
                    if ("ARMO".equals(rec)) {
                        if (esm.leftSub() >= 4) {
                            obj.armorType = esm.getI32();
                        }
                        if (esm.leftSub() >= 4) {
                            obj.weight = esm.getF32();
                        }
                        if (esm.leftSub() >= 4) {
                            obj.value = esm.getI32();
                        }
                        if (esm.leftSub() >= 4) {
                            obj.armorHealth = esm.getI32();
                        }
                        if (esm.leftSub() >= 4) {
                            // AODT mEnchant i32 (loadarmo.hpp @ f4bec41).
                            obj.enchantPoints = esm.getI32();
                        }
                        if (esm.leftSub() >= 4) {
                            obj.armorRating = esm.getI32();
                        }
                    }
                    esm.skipRestOfSub();
                }
                case "WPDT", "BKDT", "MCDT", "ALDT", "LKDT", "PBDT", "RIDT" -> {
                    // weight (f32), value (i32): same head in all six.
                    // WEAP WPDT then carries type (i16), health (u16), speed
                    // and reach (f32), enchant (u16), chop, slash and thrust
                    // min/max byte pairs, and flags (i32), 32 bytes in all.
                    // Short records read what fits.
                    esm.getSubHeader();
                    if (esm.leftSub() >= 8) {
                        obj.weight = esm.getF32();
                        obj.value = esm.getI32();
                        if ("WEAP".equals(rec)) {
                            if (esm.leftSub() >= 2) {
                                obj.weaponType = esm.getI16();
                            }
                            if (esm.leftSub() >= 2) {
                                obj.weaponHealth = esm.getU16();
                            }
                            if (esm.leftSub() >= 4) {
                                obj.weaponSpeed = esm.getF32();
                            }
                            if (esm.leftSub() >= 4) {
                                obj.weaponReach = esm.getF32();
                            }
                            if (esm.leftSub() >= 2) {
                                // WPDT mEnchant u16 (loadweap.hpp @ f4bec41).
                                obj.enchantPoints = esm.getU16();
                            }
                            if (esm.leftSub() >= 2) {
                                obj.chopMin = esm.getU8();
                                obj.chopMax = esm.getU8();
                            }
                            if (esm.leftSub() >= 2) {
                                obj.slashMin = esm.getU8();
                                obj.slashMax = esm.getU8();
                            }
                            if (esm.leftSub() >= 2) {
                                obj.thrustMin = esm.getU8();
                                obj.thrustMax = esm.getU8();
                            }
                            if (esm.leftSub() >= 4) {
                                obj.weaponFlags = esm.getI32();
                            }
                        }
                        if ("ALCH".equals(rec) && esm.leftSub() >= 4) {
                            // ALDT flags after weight and value (loadalch.hpp:33-38 @ f4bec41).
                            obj.potionFlags = esm.getI32();
                        }
                        if ("BOOK".equals(rec)) {
                            // BKDT: scroll flag, skill id, enchant (loadbook.hpp:26-30 @ f4bec41).
                            if (esm.leftSub() >= 4) {
                                obj.isScroll = esm.getI32() != 0;
                            }
                            if (esm.leftSub() >= 4) {
                                obj.bookSkillId = esm.getI32();
                            }
                            if (esm.leftSub() >= 4) {
                                obj.enchantPoints = esm.getI32();
                            }
                        }
                        if ("MISC".equals(rec) && esm.leftSub() >= 4) {
                            // MCDT flags after weight and value (loadmisc.hpp:27-37 @ f4bec41).
                            obj.miscFlags = esm.getI32();
                        }
                        if ("REPA".equals(rec)) {
                            // RIDT: uses (i32), quality (f32) (loadrepa.hpp:22-28 @ f4bec41).
                            if (esm.leftSub() >= 4) {
                                obj.toolUses = esm.getI32();
                            }
                            if (esm.leftSub() >= 4) {
                                obj.toolQuality = esm.getF32();
                            }
                        }
                        if (("LOCK".equals(rec) || "PROB".equals(rec)) && esm.leftSub() >= 4) {
                            // LKDT/PBDT: quality (f32), uses (i32) (loadlock.hpp:22-28 @ f4bec41).
                            obj.toolQuality = esm.getF32();
                            if (esm.leftSub() >= 4) {
                                obj.toolUses = esm.getI32();
                            }
                        }
                    }
                    esm.skipRestOfSub();
                }
                case "IRDT" -> {
                    // weight (f32), value (i32), effects, skills, attributes:
                    // four i32 ids in each group, 56 bytes in all.
                    esm.getSubHeader();
                    if (esm.leftSub() >= 8) {
                        obj.weight = esm.getF32();
                        obj.value = esm.getI32();
                        for (int i = 0; i < obj.ingredientEffects.length && esm.leftSub() >= 4; i++) {
                            obj.ingredientEffects[i] = esm.getI32();
                        }
                        for (int i = 0; i < obj.ingredientSkills.length && esm.leftSub() >= 4; i++) {
                            obj.ingredientSkills[i] = esm.getI32();
                        }
                        for (int i = 0; i < obj.ingredientAttributes.length && esm.leftSub() >= 4; i++) {
                            obj.ingredientAttributes[i] = esm.getI32();
                        }
                    }
                    esm.skipRestOfSub();
                }
                case "AADT" -> {
                    // type (i32), quality (f32), weight (f32), value (i32).
                    esm.getSubHeader();
                    if (esm.leftSub() >= 16) {
                        obj.apparatusType = esm.getI32();
                        obj.apparatusQuality = esm.getF32();
                        obj.weight = esm.getF32();
                        obj.value = esm.getI32();
                    }
                    esm.skipRestOfSub();
                }
                case "ENAM" -> {
                    if ("ALCH".equals(rec)) {
                        // Potion effect line, 24 bytes (see readEffectLine).
                        // Potions repeat this subrecord.
                        esm.getSubHeader();
                        if (esm.leftSub() >= 24) {
                            obj.effects.add(readEffectLine(esm));
                        }
                        esm.skipRestOfSub();
                    } else if ("WEAP".equals(rec) || "ARMO".equals(rec)
                        || "CLOT".equals(rec) || "BOOK".equals(rec)) {
                        // Enchantment id as a string. The numeric enchantment
                        // points parse with WPDT/AODT/CTDT/BKDT above.
                        obj.enchantId = esm.getHString();
                    } else {
                        esm.skipHSub();
                    }
                }
                case "BNAM" -> {
                    // Book text at the top level. Body part BNAM entries are
                    // read inside the INDX case and never reach this branch.
                    if ("BOOK".equals(rec)) {
                        obj.bookText = esm.getHString();
                    } else {
                        esm.skipHSub();
                    }
                }
                case "SNAM" -> {
                    // DOOR open sound (loaddoor.cpp:32-34 @ f4bec41).
                    if ("DOOR".equals(rec)) {
                        obj.doorOpenSound = esm.getHString();
                    } else {
                        esm.skipHSub();
                    }
                }
                case "ANAM" -> {
                    // DOOR close sound (loaddoor.cpp:35-37 @ f4bec41).
                    if ("DOOR".equals(rec)) {
                        obj.doorCloseSound = esm.getHString();
                    } else {
                        esm.skipHSub();
                    }
                }
                case "INDX" -> {
                    EsmPartRef part = new EsmPartRef();
                    esm.getSubHeader();
                    part.part = esm.getU8();
                    esm.skipRestOfSub();
                    if (esm.isNextSub("BNAM")) {
                        part.male = esm.getHString();
                    }
                    if (esm.isNextSub("CNAM")) {
                        part.female = esm.getHString();
                    }
                    obj.parts.add(part);
                }
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!obj.id.isEmpty()) {
            String key = obj.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                objects.remove(key);
            } else {
                objects.put(key, obj);
            }
        }
    }

    public static void colourFromRgb(int clr, float[] rgb) {
        rgb[0] = (clr & 0xFF) / 255f;
        rgb[1] = ((clr >> 8) & 0xFF) / 255f;
        rgb[2] = ((clr >> 16) & 0xFF) / 255f;
    }

    /**
     * One AI subrecord. A short record is skipped and logged. {@code CNDT} is
     * handled by the caller. The placed actor walks the front row.
     */
    private static AiPackage readOnePackage(EsmReader esm, String sub, String owner) {
        esm.getSubHeader();
        int need = switch (sub) {
            case "AI_W" -> 14;
            case "AI_T" -> 16;
            case "AI_F", "AI_E" -> 48;
            case "AI_A" -> 33;
            default -> 0;
        };
        if (need == 0 || esm.leftSub() < need) {
            System.err.println("JVM-MW short " + sub + " on " + owner + " bytes=" + esm.leftSub());
            esm.skipRestOfSub();
            return null;
        }
        AiPackage pack = new AiPackage();
        switch (sub) {
            case "AI_W" -> {
                pack.kind = AiPackage.Kind.WANDER;
                int dist = esm.getI16();
                pack.distance = dist < 0 ? 0 : dist;
                pack.duration = esm.getI16();
                pack.timeOfDay = esm.getU8();
                for (int i = 0; i < pack.idle.length; i++) {
                    pack.idle[i] = esm.getU8();
                }
                pack.repeat = esm.getU8() != 0;
            }
            case "AI_T" -> {
                pack.kind = AiPackage.Kind.TRAVEL;
                pack.x = esm.getF32();
                pack.y = esm.getF32();
                pack.z = esm.getF32();
                pack.repeat = esm.getU8() != 0;
                esm.skip(3);
            }
            case "AI_F", "AI_E" -> {
                pack.kind = "AI_F".equals(sub) ? AiPackage.Kind.FOLLOW : AiPackage.Kind.ESCORT;
                pack.x = esm.getF32();
                pack.y = esm.getF32();
                pack.z = esm.getF32();
                pack.duration = esm.getI16();
                pack.targetId = esm.takeString(32);
                pack.repeat = esm.getU8() != 0;
                esm.skip(1);
            }
            case "AI_A" -> {
                pack.kind = AiPackage.Kind.ACTIVATE;
                pack.targetId = esm.takeString(32);
                pack.repeat = esm.getU8() != 0;
            }
            default -> {
                esm.skipRestOfSub();
                return null;
            }
        }
        esm.skipRestOfSub();
        return pack;
    }

    private static void readPackageCell(EsmReader esm, String owner, List<AiPackage> packages) {
        String cell = esm.getHString();
        if (packages.isEmpty()) {
            System.err.println("JVM-MW CNDT with no package on " + owner);
            return;
        }
        packages.get(packages.size() - 1).cellName = cell;
    }


    private void readCreature(EsmReader esm) {
        EsmCreature crea = new EsmCreature();
        crea.recordFlags = esm.getRecordFlags();
        boolean hasWander = false;
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> crea.id = esm.getHString();
                case "FNAM" -> crea.name = esm.getHString();
                case "MODL" -> crea.model = esm.getHString();
                // OpenMW components/esm3/loadcrea.cpp:54 @ f4bec41 (SCRI, mirroring NPC).
                case "SCRI" -> crea.scriptId = esm.getHString();
                case "FLAG" -> {
                    esm.getSubHeader();
                    crea.flags = esm.getI32() & 0xFF;
                    esm.skipRestOfSub();
                }
                case "XSCL" -> {
                    esm.getSubHeader();
                    crea.scale = esm.getF32();
                    esm.skipRestOfSub();
                }
                case "NPDT" -> {
                    // Creature NPDT, 96 bytes: type, level, 8 attribute ints,
                    // health/magicka/fatigue, soul, combat, magic, stealth,
                    // 6 attack ints, gold. Records under 96 bytes read the
                    // pools only, as before.
                    esm.getSubHeader();
                    if (esm.leftSub() >= 96) {
                        esm.skip(4);
                        crea.level = esm.getI32();
                        for (int i = 0; i < crea.attributes.length; i++) {
                            crea.attributes[i] = esm.getI32();
                        }
                        crea.health = esm.getI32();
                        crea.magicka = esm.getI32();
                        crea.fatigue = esm.getI32();
                        crea.soul = esm.getI32();
                        crea.combat = esm.getI32();
                        crea.magic = esm.getI32();
                        crea.stealth = esm.getI32();
                        for (int i = 0; i < crea.attacks.length; i++) {
                            crea.attacks[i] = esm.getI32();
                        }
                        crea.gold = esm.getI32();
                        crea.hasStats = true;
                    } else if (esm.leftSub() >= 52) {
                        esm.skip(40);
                        crea.health = esm.getI32();
                        crea.magicka = esm.getI32();
                        crea.fatigue = esm.getI32();
                        crea.hasStats = true;
                    }
                    esm.skipRestOfSub();
                }
                case "AIDT" -> {
                    // hello (u16), fight, flee, alarm (u8 each), padding,
                    // services (i32 bitfield); same layout as NPC AIDT.
                    // OpenMW components/esm3/loadcrea.cpp:77-79 @ f4bec41
                    esm.getSubHeader();
                    crea.hasAidData = true;
                    if (esm.leftSub() >= 5) {
                        crea.aiHello = esm.getU16();
                        crea.aiFight = esm.getU8();
                        crea.aiFlee = esm.getU8();
                        crea.aiAlarm = esm.getU8();
                    }
                    if (esm.leftSub() >= 7) {
                        esm.skip(3);
                        crea.services = esm.getI32();
                    }
                    esm.skipRestOfSub();
                }
                case "AI_W", "AI_T", "AI_F", "AI_E", "AI_A" -> {
                    AiPackage pack = readOnePackage(esm, sub, crea.id);
                    if (pack != null) {
                        crea.packages.add(pack);
                        if (pack.kind == AiPackage.Kind.WANDER && !hasWander) {
                            crea.wanderDistance = pack.distance;
                            hasWander = true;
                        }
                    }
                }
                case "NPCS" -> {
                    String spellId = esm.getHString();
                    if (!spellId.isEmpty()) {
                        crea.spells.add(spellId.toLowerCase(Locale.ROOT));
                    }
                }
                case "DODT" -> {
                    // OpenMW components/esm3/transport.cpp:13-18 @ f4bec41
                    EsmCreature.TransportDest dest = new EsmCreature.TransportDest();
                    esm.getSubHeader();
                    for (int i = 0; i < 3 && esm.leftSub() >= 4; i++) {
                        dest.pos[i] = esm.getF32();
                    }
                    for (int i = 0; i < 3 && esm.leftSub() >= 4; i++) {
                        dest.rot[i] = esm.getF32();
                    }
                    esm.skipRestOfSub();
                    crea.transport.add(dest);
                }
                case "DNAM" -> {
                    // OpenMW components/esm3/transport.cpp:19-26 @ f4bec41
                    String cell = esm.getHString();
                    if (crea.transport.isEmpty()) {
                        System.err.println("JVM-MW DNAM with no DODT on " + crea.id);
                    } else {
                        crea.transport.get(crea.transport.size() - 1).cellName = cell;
                    }
                }
                case "CNDT" -> readPackageCell(esm, crea.id, crea.packages);
                case "NPCO" -> {
                    // OpenMW components/esm3/loadcrea.cpp:71-73 @ f4bec41
                    // (mirroring the NPC parse minus the inventory list:
                    // EsmCreature carries counts only).
                    esm.getSubHeader();
                    int count = esm.getI32();
                    int n = Math.min(esm.leftSub(), 32);
                    String item = n > 0 ? esm.takeString(n) : "";
                    esm.skipRestOfSub();
                    if (!item.isEmpty()) {
                        crea.inventoryCounts.merge(item.trim().toLowerCase(Locale.ROOT), count, Integer::sum);
                    }
                }
                // loadcrea.cpp:48-50 (CNAM mOriginal), :96-101 (INDX, .ESS only)
                // @ f4bec41: known tags not stored here; skip without noting.
                case "CNAM", "INDX" -> esm.skipHSub();
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!crea.id.isEmpty()) {
            String key = crea.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                creatures.remove(key);
                actorIds.remove(key);
            } else {
                creatures.put(key, crea);
                actorIds.add(key);
            }
        }
    }

    private void readLevc(EsmReader esm) {
        EsmLevc list = new EsmLevc();
        boolean hasList = false;
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> list.id = esm.getHString();
                case "DATA" -> {
                    esm.getSubHeader();
                    list.flags = esm.getI32();
                    esm.skipRestOfSub();
                }
                case "NNAM" -> {
                    esm.getSubHeader();
                    list.chanceNone = esm.getU8();
                    esm.skipRestOfSub();
                }
                case "INDX" -> {
                    esm.getSubHeader();
                    int count = esm.getI32();
                    esm.skipRestOfSub();
                    hasList = true;
                    for (int i = 0; i < count; i++) {
                        if (!esm.hasMoreSubs()) {
                            break;
                        }
                        String cn = esm.getSubName();
                        if (!"CNAM".equals(cn)) {
                            list.entries.clear();
                            esm.cacheSubName();
                            esm.skipRecord();
                            break;
                        }
                        EsmLevc.Entry entry = new EsmLevc.Entry();
                        entry.id = esm.getHString();
                        if (esm.hasMoreSubs()) {
                            String iv = esm.getSubName();
                            if ("INTV".equals(iv)) {
                                esm.getSubHeader();
                                entry.level = esm.getU16();
                                esm.skipRestOfSub();
                            } else {
                                esm.cacheSubName();
                            }
                        }
                        list.entries.add(entry);
                    }
                }
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    if (!hasList) {
                        list.entries.clear();
                        esm.skipRecord();
                    } else {
                        // loadlevlist.cpp:67 @ f4bec41 fails here; the !hasList
                        // arm above mirrors upstream ignore-rest (:59-63), unnoted.
                        esm.noteUnknownSubrecord();
                        esm.skipHSub();
                    }
                }
            }
        }
        if (!list.id.isEmpty()) {
            String key = list.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                levc.remove(key);
            } else {
                levc.put(key, list);
            }
        }
    }

    /** Item twin of {@link #readLevc}: same layout, INAM entries instead of CNAM. */
    private void readLevi(EsmReader esm) {
        EsmLevi list = new EsmLevi();
        boolean hasList = false;
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> list.id = esm.getHString();
                case "DATA" -> {
                    esm.getSubHeader();
                    list.flags = esm.getI32();
                    esm.skipRestOfSub();
                }
                case "NNAM" -> {
                    esm.getSubHeader();
                    list.chanceNone = esm.getU8();
                    esm.skipRestOfSub();
                }
                case "INDX" -> {
                    esm.getSubHeader();
                    int count = esm.getI32();
                    esm.skipRestOfSub();
                    hasList = true;
                    for (int i = 0; i < count; i++) {
                        if (!esm.hasMoreSubs()) {
                            break;
                        }
                        String in = esm.getSubName();
                        if (!"INAM".equals(in)) {
                            list.entries.clear();
                            esm.cacheSubName();
                            esm.skipRecord();
                            break;
                        }
                        EsmLevi.Entry entry = new EsmLevi.Entry();
                        entry.id = esm.getHString();
                        if (esm.hasMoreSubs()) {
                            String iv = esm.getSubName();
                            if ("INTV".equals(iv)) {
                                esm.getSubHeader();
                                entry.level = esm.getU16();
                                esm.skipRestOfSub();
                            } else {
                                esm.cacheSubName();
                            }
                        }
                        list.entries.add(entry);
                    }
                }
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    if (!hasList) {
                        list.entries.clear();
                        esm.skipRecord();
                    } else {
                        // loadlevlist.cpp:67 @ f4bec41 fails here; the !hasList
                        // arm above mirrors upstream ignore-rest (:59-63), unnoted.
                        esm.noteUnknownSubrecord();
                        esm.skipHSub();
                    }
                }
            }
        }
        if (!list.id.isEmpty()) {
            String key = list.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                levi.remove(key);
            } else {
                levi.put(key, list);
            }
        }
    }

    private void readMagicEffect(EsmReader esm) {
        EsmMagicEffect effect = new EsmMagicEffect();
        int storedFlags = 0;
        int rawRed = 0;
        int rawGreen = 0;
        int rawBlue = 0;
        boolean hasIndex = false;
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> effect.id = esm.getHString();
                case "ITEX" -> effect.icon = esm.getHString();
                // OpenMW components/esm3/loadmgef.cpp:217-246 @ f4bec41.
                case "PTEX" -> effect.particle = esm.getHString();
                case "CVFX" -> effect.casting = esm.getHString();
                case "HVFX" -> effect.hit = esm.getHString();
                case "AVFX" -> effect.area = esm.getHString();
                case "BVFX" -> effect.bolt = esm.getHString();
                case "CSND" -> effect.castSound = esm.getHString();
                case "BSND" -> effect.boltSound = esm.getHString();
                case "HSND" -> effect.hitSound = esm.getHString();
                case "ASND" -> effect.areaSound = esm.getHString();
                case "INDX" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() >= 4) {
                        effect.index = esm.getI32();
                        hasIndex = true;
                    }
                    esm.skipRestOfSub();
                }
                case "MEDT" -> {
                    // School (i32), base cost (f32), flags (i32), red/
                    // green/blue (i32 each), size X (f32), speed (f32),
                    // size cap (f32); 36 bytes in all.
                    // OpenMW loadmgef.cpp:190-200 @ f4bec41.
                    esm.getSubHeader();
                    if (esm.leftSub() >= 4) {
                        effect.school = esm.getI32();
                    }
                    if (esm.leftSub() >= 4) {
                        effect.baseCost = esm.getF32();
                    }
                    if (esm.leftSub() >= 4) {
                        storedFlags = esm.getI32();
                    }
                    if (esm.leftSub() >= 4) {
                        rawRed = esm.getI32();
                    }
                    if (esm.leftSub() >= 4) {
                        rawGreen = esm.getI32();
                    }
                    if (esm.leftSub() >= 4) {
                        rawBlue = esm.getI32();
                    }
                    if (esm.leftSub() >= 4) {
                        effect.sizeX = esm.getF32();
                    }
                    if (esm.leftSub() >= 4) {
                        effect.speed = esm.getF32();
                    }
                    if (esm.leftSub() >= 4) {
                        effect.sizeCap = esm.getF32();
                    }
                    esm.skipRestOfSub();
                }
                // loadmgef.cpp:247-249 @ f4bec41: DESC not stored; known-tag skip.
                case "DESC" -> esm.skipHSub();
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        // DELE erases by id and index (slot nulled, length kept). Divergence:
        // upstream routes MGEF outside the deleted check (esmstore.cpp:423-430
        // @ f4bec41) and IndexedStore::load stores regardless (store.cpp:73-81).
        if (!hasIndex || effect.index < 0) {
            if (deleted && !effect.id.isEmpty()) {
                magicEffects.remove(effect.id.toLowerCase(Locale.ROOT));
            }
            return;
        }
        // Legacy format: only the modifiable bits survive the record,
        // the rest is the fixed per-effect table (indexes past the
        // vanilla table are mod-added effects with no hardcoded bits).
        effect.flags = (storedFlags & MagicRules.FLAG_MODIFIABLE_MASK)
            | (effect.index < MagicRules.HARDCODED_FLAGS.length
                ? MagicRules.HARDCODED_FLAGS[effect.index] : 0);
        // OpenMW loadmgef.cpp:793-799 @ f4bec41 (getColor): int32
        // channels over 255; NegativeLight (0x800) inverts.
        effect.red = rawRed / 255f;
        effect.green = rawGreen / 255f;
        effect.blue = rawBlue / 255f;
        if ((effect.flags & 0x800) != 0) {
            effect.red = 1f - effect.red;
            effect.green = 1f - effect.green;
            effect.blue = 1f - effect.blue;
        }
        if (effect.id.isEmpty()) {
            String canonical = MagicRules.effectName(effect.index);
            if (canonical != null) {
                effect.id = canonical;
            }
        }
        if (deleted) {
            if (!effect.id.isEmpty()) {
                String key = effect.id.toLowerCase(Locale.ROOT);
                EsmMagicEffect previous = magicEffects.remove(key);
                if (previous != null && previous.index >= 0 && previous.index < magicEffectsByIndex.length
                    && magicEffectsByIndex[previous.index] == previous) {
                    magicEffectsByIndex[previous.index] = null;
                }
            }
            if (effect.index < magicEffectsByIndex.length && magicEffectsByIndex[effect.index] != null) {
                EsmMagicEffect occupant = magicEffectsByIndex[effect.index];
                magicEffectsByIndex[effect.index] = null;
                if (!occupant.id.isEmpty()) {
                    magicEffects.remove(occupant.id.toLowerCase(Locale.ROOT));
                }
            }
            return;
        }
        if (effect.index >= magicEffectsByIndex.length) {
            magicEffectsByIndex = java.util.Arrays.copyOf(magicEffectsByIndex, effect.index + 1);
        }
        magicEffectsByIndex[effect.index] = effect;
        if (!effect.id.isEmpty()) {
            magicEffects.put(effect.id.toLowerCase(Locale.ROOT), effect);
        }
    }

    private void readSpell(EsmReader esm) {
        EsmSpell spell = new EsmSpell();
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> spell.id = esm.getHString();
                case "FNAM" -> spell.name = esm.getHString();
                case "SPDT" -> {
                    // Type, cost, flags (i32 each), 12 bytes in all.
                    esm.getSubHeader();
                    if (esm.leftSub() >= 4) {
                        spell.type = esm.getI32();
                    }
                    if (esm.leftSub() >= 4) {
                        spell.storedCost = esm.getI32();
                    }
                    if (esm.leftSub() >= 4) {
                        spell.flags = esm.getI32();
                    }
                    esm.skipRestOfSub();
                }
                case "ENAM" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() >= 24) {
                        spell.effects.add(readEffectLine(esm));
                    }
                    esm.skipRestOfSub();
                }
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!spell.id.isEmpty()) {
            String key = spell.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                spells.remove(key);
            } else {
                spells.put(key, spell);
            }
        }
    }

    // OpenMW components/esm3/loadsoun.cpp:16-53 @ f4bec41. Java house
    // style tolerates missing NAME/DATA (no load failure); DELE removes
    // any earlier same-id record, as the upstream store erase does.
    private void readSound(EsmReader esm) {
        EsmSound sound = new EsmSound();
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> sound.id = esm.getHString();
                case "FNAM" -> sound.sound = esm.getHString();
                case "DATA" -> {
                    // Volume, min range, max range (u8 each), 3 bytes in all.
                    esm.getSubHeader();
                    if (esm.leftSub() >= 1) {
                        sound.volume = esm.getU8();
                    }
                    if (esm.leftSub() >= 1) {
                        sound.minRange = esm.getU8();
                    }
                    if (esm.leftSub() >= 1) {
                        sound.maxRange = esm.getU8();
                    }
                    esm.skipRestOfSub();
                }
                case "DELE" -> {
                    deleted = true;
                    esm.skipHSub();
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!sound.id.isEmpty()) {
            String key = sound.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                sounds.remove(key);
            } else {
                sounds.put(key, sound);
            }
        }
    }

    // OpenMW components/esm3/loadsndg.cpp:9-49 @ f4bec41 (NAME/DATA/CNAM/SNAM/DELE).
    // DATA is the type i32 (loadsndg.hpp:39); CNAM/SNAM are RefId strings.
    // House style tolerates missing NAME/DATA (upstream fails both,
    // loadsndg.cpp:45-48): a row without DATA is not stored.
    private void readSoundGen(EsmReader esm) {
        String id = "";
        String creature = "";
        String sound = "";
        int type = 0;
        boolean hasData = false;
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> id = esm.getHString();
                case "DATA" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() >= 4) {
                        type = esm.getI32();
                        hasData = true;
                    }
                    esm.skipRestOfSub();
                }
                case "CNAM" -> creature = esm.getHString();
                case "SNAM" -> sound = esm.getHString();
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                // loadsndg.cpp:39-41 @ f4bec41 fails here; house style
                // skips, and strict mode records instead (see EsmReader).
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!id.isEmpty()) {
            String key = id.toLowerCase(Locale.ROOT);
            if (deleted) {
                soundGens.remove(key);
            } else if (hasData) {
                soundGens.put(key, new CombatSoundRules.SoundGen(id, creature, type, sound));
            }
        }
    }

    // OpenMW components/esm3/loadregn.cpp:9-73 @ f4bec41. WEAT is a
    // 10-byte probability array; the pre-1.3 8-byte form zero-fills
    // Snow/Blizzard (:35-39). BNAM/CNAM/SNAM are read past (sleep list,
    // map colour, region sounds are not consumed yet).
    private void readRegion(EsmReader esm) {
        RegionData region = new RegionData();
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> region.id = esm.getHString();
                case "FNAM" -> region.name = esm.getHString();
                case "BNAM" -> region.sleepList = esm.getHString();
                case "SNAM" -> {
                    // Region sound (loadregn.cpp:52-60 @ f4bec41): 32-byte
                    // null-padded sound id, then a chance byte.
                    esm.getSubHeader();
                    int nameBytes = Math.min(32, esm.leftSub());
                    StringBuilder sb = new StringBuilder(nameBytes);
                    for (int i = 0; i < nameBytes; i++) {
                        int b = esm.getU8();
                        if (b != 0) {
                            sb.append((char) b);
                        }
                    }
                    int chance = esm.leftSub() > 0 ? esm.getU8() : 0;
                    region.sounds.add(new AmbientMixRules.SoundRef(sb.toString().trim(), chance));
                    esm.skipRestOfSub();
                }
                case "WEAT" -> {
                    esm.getSubHeader();
                    int size = esm.leftSub();
                    if (size == region.chances.length) {
                        for (int i = 0; i < size; i++) {
                            region.chances[i] = esm.getU8();
                        }
                    } else if (size == region.chances.length - 2) {
                        for (int i = 0; i < size; i++) {
                            region.chances[i] = esm.getU8();
                        }
                    } else {
                        esm.skipRestOfSub();
                    }
                }
                // loadregn.cpp:49-51 @ f4bec41: CNAM map colour not stored; known-tag skip.
                case "CNAM" -> esm.skipHSub();
                case "DELE" -> {
                    deleted = true;
                    esm.skipHSub();
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!region.id.isEmpty()) {
            String key = region.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                regions.remove(key);
            } else {
                regions.put(key, region);
            }
        }
    }

    // OpenMW components/esm3/loadfact.cpp:61-121 @ f4bec41. Java house
    // style never fails the load: RNAM beyond the 10th is consumed and
    // ignored, FADT ints read guarded by leftSub like SPDT, ANAM keeps
    // the lowest duplicate reaction, DELE removes any earlier record.
    private void readFaction(EsmReader esm) {
        EsmFaction faction = new EsmFaction();
        boolean deleted = false;
        int rankCounter = 0;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> faction.id = esm.getHString();
                case "FNAM" -> faction.name = esm.getHString();
                case "RNAM" -> {
                    String rank = esm.getHString();
                    if (rankCounter < faction.ranks.length) {
                        faction.ranks[rankCounter++] = rank;
                    }
                }
                case "FADT" -> {
                    // 2 attributes, 10x5 rank data, 7 skills, hidden: 240 bytes.
                    esm.getSubHeader();
                    for (int i = 0; i < faction.attributes.length; i++) {
                        if (esm.leftSub() >= 4) {
                            faction.attributes[i] = esm.getI32();
                        }
                    }
                    for (EsmFaction.RankData row : faction.rankData) {
                        if (esm.leftSub() >= 4) {
                            row.attribute1 = esm.getI32();
                        }
                        if (esm.leftSub() >= 4) {
                            row.attribute2 = esm.getI32();
                        }
                        if (esm.leftSub() >= 4) {
                            row.primarySkill = esm.getI32();
                        }
                        if (esm.leftSub() >= 4) {
                            row.favouredSkill = esm.getI32();
                        }
                        if (esm.leftSub() >= 4) {
                            row.factReputation = esm.getI32();
                        }
                    }
                    for (int i = 0; i < faction.skills.length; i++) {
                        if (esm.leftSub() >= 4) {
                            faction.skills[i] = esm.getI32();
                        }
                    }
                    if (esm.leftSub() >= 4) {
                        faction.hidden = esm.getI32() != 0;
                    }
                    esm.skipRestOfSub();
                }
                case "ANAM" -> {
                    String other = esm.getHString();
                    int reaction = esm.getHNTInt("INTV");
                    faction.putReaction(other, reaction);
                }
                case "DELE" -> {
                    deleted = true;
                    esm.skipHSub();
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!faction.id.isEmpty()) {
            String key = faction.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                factions.remove(key);
            } else {
                factions.put(key, faction);
            }
        }
    }

    private void readEnchantment(EsmReader esm) {
        EsmEnchantment enchantment = new EsmEnchantment();
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> enchantment.id = esm.getHString();
                case "ENDT" -> {
                    // Type, cost, charge, flags (i32 each), 16 bytes in all.
                    esm.getSubHeader();
                    if (esm.leftSub() >= 4) {
                        enchantment.type = esm.getI32();
                    }
                    if (esm.leftSub() >= 4) {
                        enchantment.cost = esm.getI32();
                    }
                    if (esm.leftSub() >= 4) {
                        enchantment.charge = esm.getI32();
                    }
                    if (esm.leftSub() >= 4) {
                        enchantment.flags = esm.getI32();
                    }
                    esm.skipRestOfSub();
                }
                case "ENAM" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() >= 24) {
                        enchantment.effects.add(readEffectLine(esm));
                    }
                    esm.skipRestOfSub();
                }
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!enchantment.id.isEmpty()) {
            String key = enchantment.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                enchants.remove(key);
            } else {
                enchants.put(key, enchantment);
            }
        }
    }

    private void readNpc(EsmReader esm) {
        EsmNpc npc = new EsmNpc();
        npc.recordFlags = esm.getRecordFlags();
        boolean hasWander = false;
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> npc.id = esm.getHString();
                case "FNAM" -> npc.name = esm.getHString();
                case "MODL" -> npc.model = esm.getHString();
                case "RNAM" -> npc.race = esm.getHString();
                case "CNAM" -> npc.classId = esm.getHString();
                case "SCRI" -> npc.scriptId = esm.getHString();
                case "ANAM" -> npc.factionId = esm.getHString();
                case "BNAM" -> npc.head = esm.getHString();
                case "KNAM" -> npc.hair = esm.getHString();
                case "FLAG" -> {
                    esm.getSubHeader();
                    npc.flags = esm.getI32() & 0xFF;
                    esm.skipRestOfSub();
                }
                case "NPDT" -> {
                    // 52-byte form: level, 8 attribute bytes, 27 skill bytes,
                    // 1 padding byte, then pools, then disposition,
                    // reputation, rank bytes (OpenMW NPDTstruct52). The
                    // 12-byte autocalculated form carries level plus those
                    // three bytes up front and no pools.
                    esm.getSubHeader();
                    int size = esm.leftSub();
                    if (size == 52) {
                        npc.level = esm.getI16();
                        for (int i = 0; i < npc.attributes.length; i++) {
                            npc.attributes[i] = esm.getU8();
                        }
                        for (int i = 0; i < npc.skills.length; i++) {
                            npc.skills[i] = esm.getU8();
                        }
                        esm.skip(1);
                        npc.health = esm.getU16();
                        npc.magicka = esm.getU16();
                        npc.fatigue = esm.getU16();
                        npc.disposition = esm.getU8();
                        npc.reputation = esm.getU8();
                        npc.rank = esm.getU8();
                        esm.skip(1);
                        npc.gold = esm.getI32();
                        npc.personality = npc.attributes[6];
                        npc.luck = npc.attributes[7];
                        npc.mercantile = npc.skills[24];
                        npc.hasStats = true;
                    } else if (size >= 12) {
                        npc.level = esm.getI16();
                        npc.disposition = esm.getU8();
                        npc.reputation = esm.getU8();
                        npc.rank = esm.getU8();
                        esm.skip(3);
                        npc.gold = esm.getI32();
                        npc.autocalc = true;
                    } else if (size >= 5) {
                        npc.level = esm.getI16();
                        npc.disposition = esm.getU8();
                        npc.reputation = esm.getU8();
                        npc.rank = esm.getU8();
                        npc.autocalc = true;
                    }
                    esm.skipRestOfSub();
                }
                case "AIDT" -> {
                    // hello (u16), fight, flee, alarm (u8 each), padding,
                    // services (i32 bitfield).
                    esm.getSubHeader();
                    if (esm.leftSub() >= 5) {
                        npc.aiHello = esm.getU16();
                        npc.aiFight = esm.getU8();
                        npc.aiFlee = esm.getU8();
                        npc.aiAlarm = esm.getU8();
                    }
                    if (esm.leftSub() >= 7) {
                        esm.skip(3);
                        npc.services = esm.getI32();
                    }
                    esm.skipRestOfSub();
                }
                case "NPCO" -> {
                    esm.getSubHeader();
                    int count = esm.getI32();
                    int n = Math.min(esm.leftSub(), 32);
                    String item = n > 0 ? esm.takeString(n) : "";
                    esm.skipRestOfSub();
                    if (!item.isEmpty()) {
                        npc.inventory.add(item);
                        npc.inventoryCounts.merge(item.trim().toLowerCase(Locale.ROOT), count, Integer::sum);
                    }
                }
                case "AI_W", "AI_T", "AI_F", "AI_E", "AI_A" -> {
                    AiPackage pack = readOnePackage(esm, sub, npc.id);
                    if (pack != null) {
                        npc.packages.add(pack);
                        if (pack.kind == AiPackage.Kind.WANDER && !hasWander) {
                            npc.wanderDistance = pack.distance;
                            hasWander = true;
                        }
                    }
                }
                case "NPCS" -> {
                    String spellId = esm.getHString();
                    if (!spellId.isEmpty()) {
                        npc.spells.add(spellId.toLowerCase(Locale.ROOT));
                    }
                }
                case "DODT" -> {
                    // OpenMW components/esm3/transport.cpp:13-18 @ f4bec41
                    EsmNpc.TransportDest dest = new EsmNpc.TransportDest();
                    esm.getSubHeader();
                    for (int i = 0; i < 3 && esm.leftSub() >= 4; i++) {
                        dest.pos[i] = esm.getF32();
                    }
                    for (int i = 0; i < 3 && esm.leftSub() >= 4; i++) {
                        dest.rot[i] = esm.getF32();
                    }
                    esm.skipRestOfSub();
                    npc.transport.add(dest);
                }
                case "DNAM" -> {
                    // OpenMW components/esm3/transport.cpp:19-26 @ f4bec41
                    String cell = esm.getHString();
                    if (npc.transport.isEmpty()) {
                        System.err.println("JVM-MW DNAM with no DODT on " + npc.id);
                    } else {
                        npc.transport.get(npc.transport.size() - 1).cellName = cell;
                    }
                }
                case "CNDT" -> readPackageCell(esm, npc.id, npc.packages);
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!npc.id.isEmpty()) {
            String key = npc.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                npcs.remove(key);
                actorIds.remove(key);
            } else {
                npcs.put(key, npc);
                actorIds.add(key);
            }
        }
    }

    // OpenMW components/esm3/loadscpt.cpp:19-80 @ f4bec41 (SCHD/SCVR/SCTX; SCDT skipped until the VM lands).
    private void readScript(EsmReader esm) {
        EsmScript script = new EsmScript();
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "SCHD" -> {
                    esm.getSubHeader();
                    script.id = esm.takeString(32);
                    script.numShorts = (int) esm.getU32();
                    script.numLongs = (int) esm.getU32();
                    script.numFloats = (int) esm.getU32();
                    esm.skipRestOfSub();
                }
                case "SCVR" -> {
                    esm.getSubHeader();
                    // NUL-separated names; read raw (takeString would stop at the first NUL).
                    StringBuilder names = new StringBuilder();
                    while (esm.leftSub() > 0) {
                        int b = esm.getU8();
                        names.append(b == 0 ? '\0' : (char) b);
                    }
                    for (String name : names.toString().split("\0")) {
                        String var = name.trim();
                        if (!var.isEmpty()) {
                            script.varNames.add(var);
                        }
                    }
                }
                case "SCTX" -> script.text = esm.getHString();
                case "SCDT" -> esm.skipHSub();
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!script.id.isEmpty()) {
            if (deleted) {
                scripts.remove(script.lowerId());
            } else {
                scripts.put(script.lowerId(), script);
            }
        }
    }

    // OpenMW components/esm3/loadsscr.cpp:8-42 @ f4bec41 (NAME/DATA/DELE;
    // DATA is the record payload, unused by startup registration).
    private void readSscr(EsmReader esm) {
        String name = "";
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> name = esm.getHString();
                case "DATA" -> esm.getHString();
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!name.isEmpty()) {
            startupScripts.removeIf(name::equalsIgnoreCase);
            if (!deleted) {
                startupScripts.add(name);
            }
        }
    }

    private void readDial(EsmReader esm) {
        EsmDial dial = new EsmDial();
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> dial.id = esm.getHString();
                case "DATA" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() == 1) {
                        dial.type = esm.getI8();
                    }
                    esm.skipRestOfSub();
                }
                // OpenMW loaddial.cpp:59-63 @ f4bec41
                case "DELE" -> {
                    deleted = true;
                    esm.skipHSub();
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (deleted) {
            if (!dial.id.isEmpty()) {
                dials.remove(dial.id.toLowerCase(Locale.ROOT));
            }
            currentDial = null;
            return;
        }
        // Find-or-reuse: a repeated DIAL keeps its INFOs and
        // overwrites only its type (store.cpp:1070-1080 @ f4bec41).
        EsmDial existing = dial.id.isEmpty() ? null
            : dials.get(dial.id.toLowerCase(Locale.ROOT));
        if (existing != null) {
            existing.type = dial.type;
            currentDial = existing;
        } else {
            currentDial = dial;
            if (!dial.id.isEmpty()) {
                dials.put(dial.id.toLowerCase(Locale.ROOT), dial);
            }
        }
    }

    /**
     * Prunes deleted INFOs from every dial (the Java
     * {@code setUp} equivalent, store.cpp:1007-1012 @ f4bec41).
     */
    private void finishDials() {
        for (EsmDial dial : dials.values()) {
            dial.removeDeleted();
        }
    }

    private void readInfo(EsmReader esm) {
        EsmDialInfo info = new EsmDialInfo();
        EsmDialCondition pending = null;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "INAM" -> info.id = esm.getHString();
                // OpenMW loadinfo.cpp:26-27 @ f4bec41
                case "PNAM" -> info.prev = esm.getHString();
                case "NNAM" -> info.next = esm.getHString();
                // OpenMW loadinfo.cpp:89-92 @ f4bec41
                case "DELE" -> {
                    info.deleted = true;
                    esm.skipHSub();
                }
                case "ONAM" -> info.actor = esm.getHString();
                case "RNAM" -> info.race = esm.getHString();
                case "CNAM" -> info.classId = esm.getHString();
                case "FNAM" -> {
                    String faction = esm.getHString();
                    if (faction.equalsIgnoreCase("FFFF")) {
                        info.factionLess = true;
                    } else {
                        info.faction = faction;
                    }
                }
                case "DNAM" -> info.pcFaction = esm.getHString();
                case "ANAM" -> info.cell = esm.getHString();
                case "NAME" -> info.response = esm.getHString();
                case "BNAM" -> info.resultScript = esm.getHString();
                case "QSTN" -> {
                    info.questStatus = EsmDialInfo.QS_NAME;
                    esm.skipHSub();
                }
                case "QSTF" -> {
                    info.questStatus = EsmDialInfo.QS_FINISHED;
                    esm.skipHSub();
                }
                case "QSTR" -> {
                    info.questStatus = EsmDialInfo.QS_RESTART;
                    esm.skipHSub();
                }
                case "SNAM" -> info.sound = esm.getHString();
                case "DATA" -> {
                    // type (i32, unused here), disposition or journal
                    // index (i32), rank, gender, pc rank (i8 each).
                    esm.getSubHeader();
                    if (esm.leftSub() >= 11) {
                        esm.skip(4);
                        info.disposition = esm.getI32();
                        info.rank = esm.getI8();
                        info.gender = esm.getI8();
                        info.pcRank = esm.getI8();
                    }
                    esm.skipRestOfSub();
                }
                case "SCVR" -> {
                    pending = parseCondition(esm.getHString());
                    if (pending != null) {
                        info.conditions.add(pending);
                    }
                }
                case "INTV" -> {
                    esm.getSubHeader();
                    if (pending != null) {
                        pending.value = esm.getI32();
                        pending.floatValue = false;
                    }
                    esm.skipRestOfSub();
                }
                case "FLTV" -> {
                    esm.getSubHeader();
                    if (pending != null) {
                        pending.value = esm.getF32();
                        pending.floatValue = true;
                    }
                    esm.skipRestOfSub();
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (currentDial != null) {
            currentDial.insertInfo(info, info.deleted);
        }
    }

    /**
     * SCVR rule string: index digit, function kind, comparison
     * digit, then the variable. Kind '1' carries a two-digit
     * function code (0-73); '2'-'9' and 'A'-'C' are the variable
     * functions (74-84). Malformed rules return null (OpenMW logs
     * and drops them the same way).
     */
    private static EsmDialCondition parseCondition(String rule) {
        if (rule == null || rule.length() < 5) {
            return null;
        }
        char comparison = rule.charAt(4);
        if (comparison < '0' || comparison > '5') {
            return null;
        }
        EsmDialCondition condition = new EsmDialCondition();
        char index = rule.charAt(0);
        condition.index = index >= '0' && index <= '9' ? index - '0' : 0;
        char kind = rule.charAt(1);
        if (kind == '1') {
            int function;
            try {
                function = Integer.parseInt(rule.substring(2, 4));
            } catch (NumberFormatException e) {
                return null;
            }
            if (function < 0 || function > 73) {
                return null;
            }
            condition.function = function;
        } else {
            condition.function = switch (kind) {
                case '2' -> 74;
                case '3' -> 75;
                case '4' -> 76;
                case '5' -> 77;
                case '6' -> 78;
                case '7' -> 79;
                case '8' -> 80;
                case '9' -> 81;
                case 'A' -> 82;
                case 'B' -> 83;
                case 'C' -> 84;
                default -> -1;
            };
            if (condition.function < 0) {
                return null;
            }
        }
        condition.comparison = comparison;
        condition.variable = rule.substring(5);
        return condition;
    }

    private void readGlob(EsmReader esm) {
        String name = "";
        float value = 0f;
        char type = 'f';
        boolean seen = false;
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> name = esm.getHString();
                case "FLTV" -> {
                    esm.getSubHeader();
                    value = esm.getF32();
                    type = 'f';
                    seen = true;
                    esm.skipRestOfSub();
                }
                case "SHRT" -> {
                    esm.getSubHeader();
                    value = esm.getI16();
                    type = 's';
                    seen = true;
                    esm.skipRestOfSub();
                }
                case "LNGV" -> {
                    esm.getSubHeader();
                    value = esm.getI32();
                    type = 'l';
                    seen = true;
                    esm.skipRestOfSub();
                }
                // variant.cpp:78 @ f4bec41: FNAM type string; type here derives
                // from the value tag below. Known-tag skip, never noted.
                case "FNAM" -> esm.skipHSub();
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!name.isEmpty()) {
            String key = name.toLowerCase(Locale.ROOT);
            if (deleted) {
                globals.remove(key);
                globalTypes.remove(key);
            } else if (seen) {
                globals.put(key, value);
                globalTypes.put(key, type);
            }
        }
    }

    // OpenMW components/esm3/loadgmst.cpp:8-15 + variant.cpp:89-115 (Format_Gmst) @ f4bec41
    private void readGmst(EsmReader esm) {
        String name = "";
        Object value = null;
        boolean seen = false;
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> name = esm.getHString();
                case "FLTV" -> {
                    esm.getSubHeader();
                    value = esm.getF32();
                    seen = true;
                    esm.skipRestOfSub();
                }
                case "INTV" -> {
                    esm.getSubHeader();
                    value = esm.getI32();
                    seen = true;
                    esm.skipRestOfSub();
                }
                case "STRV" -> {
                    value = esm.getHString();
                    seen = true;
                }
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!name.isEmpty()) {
            String key = name.toLowerCase(Locale.ROOT);
            if (deleted) {
                gmsts.remove(key);
            } else if (seen) {
                gmsts.put(key, value);
            }
        }
    }

    private void readRace(EsmReader esm) {
        EsmRace race = new EsmRace();
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> race.id = esm.getHString();
                case "FNAM" -> race.displayName = esm.getHString();
                case "DESC" -> race.description = esm.getHString();
                case "RADT" -> {
                    // Seven skill bonuses (skill i32, bonus i32), sixteen
                    // attribute values, heights, weights, flags
                    // (loadrace.hpp:40-60 @ f4bec41).
                    esm.getSubHeader();
                    for (int i = 0; i < race.skillBonuses.length && esm.leftSub() >= 8; i++) {
                        race.skillBonuses[i][0] = esm.getI32();
                        race.skillBonuses[i][1] = esm.getI32();
                    }
                    for (int i = 0; i < race.attributeValues.length && esm.leftSub() >= 4; i++) {
                        race.attributeValues[i] = esm.getI32();
                    }
                    race.maleHeight = esm.getF32();
                    race.femaleHeight = esm.getF32();
                    race.maleWeight = esm.getF32();
                    race.femaleWeight = esm.getF32();
                    race.flags = esm.getI32();
                    esm.skipRestOfSub();
                }
                case "NPCS" -> {
                    String spellId = esm.getHString();
                    if (!spellId.isEmpty()) {
                        race.powers.add(spellId.toLowerCase(Locale.ROOT));
                    }
                }
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!race.id.isEmpty()) {
            String key = race.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                races.remove(key);
            } else {
                races.put(key, race);
            }
        }
    }

    /** BSGN record (loadbsgn.cpp:17-51 @ f4bec41): NAME, FNAM, TNAM, DESC, NPCS powers. */
    private void readBirthSign(EsmReader esm) {
        EsmBirthSign sign = new EsmBirthSign();
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> sign.id = esm.getHString();
                case "FNAM" -> sign.name = esm.getHString();
                case "TNAM" -> sign.texture = esm.getHString();
                case "DESC" -> sign.description = esm.getHString();
                case "NPCS" -> {
                    String spellId = esm.getHString();
                    if (!spellId.isEmpty()) {
                        sign.powers.add(spellId.toLowerCase(Locale.ROOT));
                    }
                }
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!sign.id.isEmpty()) {
            String key = sign.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                birthSigns.remove(key);
            } else {
                birthSigns.put(key, sign);
            }
        }
    }

    private void readSkill(EsmReader esm) {
        EsmSkill skill = new EsmSkill();
        boolean hasIndex = false;
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> skill.id = esm.getHString();
                case "INDX" -> {
                    esm.getSubHeader();
                    skill.index = esm.getI32();
                    hasIndex = true;
                    esm.skipRestOfSub();
                }
                case "SKDT" -> {
                    // Governing attribute (i32), specialization (i32), then
                    // the four use values (f32 each), 24 bytes in all.
                    esm.getSubHeader();
                    if (esm.leftSub() >= 8) {
                        skill.attribute = esm.getI32();
                        skill.specialization = esm.getI32();
                    }
                    if (esm.leftSub() >= 16) {
                        for (int i = 0; i < skill.useValue.length; i++) {
                            skill.useValue[i] = esm.getF32();
                        }
                    }
                    esm.skipRestOfSub();
                }
                // loadskil.cpp:68-70 @ f4bec41: DESC not stored; known-tag skip.
                case "DESC" -> esm.skipHSub();
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        // DELE erases by id and by index. Divergence: upstream routes
        // SKIL outside the deleted check (esmstore.cpp:427-430 @ f4bec41).
        if (deleted) {
            if (!skill.id.isEmpty()) {
                EsmSkill previous = skills.remove(skill.id.toLowerCase(Locale.ROOT));
                if (previous != null && previous.index >= 0 && previous.index < skillsByIndex.length
                    && skillsByIndex[previous.index] == previous) {
                    skillsByIndex[previous.index] = null;
                }
            }
            if (hasIndex && skill.index >= 0 && skill.index < skillsByIndex.length) {
                skillsByIndex[skill.index] = null;
            }
            return;
        }
        if (!skill.id.isEmpty()) {
            skills.put(skill.id.toLowerCase(Locale.ROOT), skill);
        }
        if (hasIndex && skill.index >= 0 && skill.index < skillsByIndex.length) {
            skillsByIndex[skill.index] = skill;
        }
    }

    private void readClass(EsmReader esm) {
        EsmClass cls = new EsmClass();
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> cls.id = esm.getHString();
                case "FNAM" -> cls.displayName = esm.getHString();
                case "DESC" -> cls.description = esm.getHString();
                case "CLDT" -> {
                    // 2 favored attributes, specialization, 5 [minor, major]
                    // skill pairs, playable, services: 15 i32s in all.
                    esm.getSubHeader();
                    if (esm.leftSub() >= 60) {
                        for (int i = 0; i < cls.favoredAttributes.length; i++) {
                            cls.favoredAttributes[i] = esm.getI32();
                        }
                        cls.specialization = esm.getI32();
                        for (int slot = 0; slot < cls.skillPairs.length; slot++) {
                            cls.skillPairs[slot][0] = esm.getI32();
                            cls.skillPairs[slot][1] = esm.getI32();
                        }
                        cls.playable = esm.getI32();
                        cls.services = esm.getI32();
                    }
                    esm.skipRestOfSub();
                }
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!cls.id.isEmpty()) {
            String key = cls.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                classes.remove(key);
            } else {
                classes.put(key, cls);
            }
        }
    }

    private void readBody(EsmReader esm) {
        EsmBodyPart body = new EsmBodyPart();
        boolean deleted = false;
        while (esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "NAME" -> body.id = esm.getHString();
                case "MODL" -> body.model = esm.getHString();
                case "FNAM" -> body.race = esm.getHString();
                case "BYDT" -> {
                    esm.getSubHeader();
                    body.part = esm.getU8();
                    body.vampire = esm.getU8();
                    body.flags = esm.getU8();
                    body.type = esm.getU8();
                    esm.skipRestOfSub();
                }
                case "DELE" -> {
                    esm.skipHSub();
                    deleted = true;
                }
                default -> {
                    esm.noteUnknownSubrecord();
                    esm.skipHSub();
                }
            }
        }
        if (!body.id.isEmpty()) {
            String key = body.id.toLowerCase(Locale.ROOT);
            if (deleted) {
                bodies.remove(key);
            } else {
                bodies.put(key, body);
            }
        }
    }

    private LoadedCell readCell(EsmReader esm, String[] wanted, int gridX, int gridY, int radius, int farRadius) {
        return readCell(esm, wanted, gridX, gridY, radius, farRadius, false);
    }

    private LoadedCell readCell(EsmReader esm, String[] wanted, int gridX, int gridY, int radius, int farRadius,
                                 boolean takeAll) {
        CellHead head = readCellHead(esm);
        boolean interior = (head.flags & CELL_INTERIOR) != 0;
        if (interior && !head.name.isEmpty() && !head.deleted) {
            interiorNames.add(head.name);
            interiorNameSet.add(head.name.toLowerCase(Locale.ROOT));
        }
        if (!interior) {
            // Travel-window labels (World::getCellName): retain the
            // exterior NAME and RGNN per packed grid for every cell
            // this scan passes, taken or not.
            long gridKey = GlobalMapImage.cellKey(head.gridX, head.gridY);
            if (!head.name.isEmpty() && !head.deleted) {
                exteriorNames.put(gridKey, head.name);
            }
            if (!head.region.isEmpty() && !head.deleted) {
                exteriorRegions.put(gridKey, head.region);
            }
        }
        boolean takeInterior = interior && (takeAll ? !head.name.isEmpty()
            : wanted != null && matchWanted(wanted, head.name));
        boolean takeExterior = !interior && (takeAll || (wanted == null
            && (inCellGrid(head.gridX, head.gridY, gridX, gridY, radius)
                || (farRadius > radius && Math.abs(head.gridX - gridX) <= farRadius
                    && Math.abs(head.gridY - gridY) <= farRadius))));
        if (!takeInterior && !takeExterior) {
            harvestRefs(esm, head.name, interior, originKey(interior, head.name, head.gridX, head.gridY));
            return null;
        }
        LoadedCell cell = new LoadedCell();
        cell.name = head.name;
        cell.interior = interior;
        cell.gridX = head.gridX;
        cell.gridY = head.gridY;
        cell.waterLevel = head.waterLevel;
        cell.region = head.region;
        cell.hasWater = !interior || (head.flags & CELL_HAS_WATER) != 0;
        cell.deletedRecord = head.deleted;
        cell.noSleep = (head.flags & CELL_NO_SLEEP) != 0;
        if (interior) {
            colourFromRgb(head.ambiAmbient, cell.ambient);
            colourFromRgb(head.ambiSun, cell.sunlight);
            colourFromRgb(head.ambiFog, cell.fogColor);
            cell.fogDensity = head.fogDensity;
        }
        while (esm.hasMoreSubs()) {
            while (esm.isNextSub("MVRF")) {
                readMovedRef(esm, head.name, interior,
                    originKey(interior, head.name, head.gridX, head.gridY));
            }
            if (!esm.peekNextSub("FRMR")) {
                if (esm.hasMoreSubs()) {
                    esm.getSubName();
                    esm.skipHSub();
                    continue;
                }
                break;
            }
            CellRef ref = readRef(esm);
            cell.refs.add(ref);
            noteRef(head.name, interior, ref);
        }
        cell.mergedOwnRefs = cell.refs.size();
        return cell;
    }

    private InteriorSummary readInteriorSummary(EsmReader esm) {
        CellHead head = readCellHead(esm);
        boolean interior = (head.flags & CELL_INTERIOR) != 0;
        if (!interior || head.name.isEmpty()) {
            harvestRefs(esm, head.name, interior, originKey(interior, head.name, head.gridX, head.gridY));
            return null;
        }
        InteriorSummary summary = new InteriorSummary();
        summary.name = head.name;
        summary.fogDensity = head.fogDensity;
        colourFromRgb(head.ambiFog, summary.fogColor);
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        while (esm.hasMoreSubs()) {
            while (esm.isNextSub("MVRF")) {
                readMovedRef(esm, head.name, true, originKey(true, head.name, 0, 0));
            }
            if (!esm.peekNextSub("FRMR")) {
                if (esm.hasMoreSubs()) {
                    esm.getSubName();
                    esm.skipHSub();
                    continue;
                }
                break;
            }
            CellRef ref = readRef(esm);
            noteRef(head.name, true, ref);
            summary.refs++;
            minX = Math.min(minX, ref.pos[0]);
            minY = Math.min(minY, ref.pos[1]);
            minZ = Math.min(minZ, ref.pos[2]);
            maxX = Math.max(maxX, ref.pos[0]);
            maxY = Math.max(maxY, ref.pos[1]);
            maxZ = Math.max(maxZ, ref.pos[2]);
        }
        if (summary.refs > 0 && minX <= maxX) {
            summary.dx = maxX - minX;
            summary.dy = maxY - minY;
            summary.dz = maxZ - minZ;
            summary.span = Math.max(summary.dx, Math.max(summary.dy, summary.dz));
        }
        return summary;
    }

    /**
     * One-pass world index for the global map: every exterior CELL
     * grid (with its display name) and every LAND record's WNAM
     * colors, keyed by packed grid (see {@link GlobalMapImage}).
     * Mirrors the ESM-store extent OpenMW's GlobalMap renders from
     * (globalmap.cpp:270-282 @ f4bec41); the reader is consumed.
     */
    public record GlobalMapScan(int[][] exteriorCells, java.util.Map<Long, byte[]> wnamByCell,
                                java.util.Map<Long, String> exteriorNames) {
    }

    public static GlobalMapScan scanGlobalMap(EsmReader esm) {
        java.util.List<int[]> cells = new java.util.ArrayList<>();
        java.util.Map<Long, byte[]> wnamByCell = new java.util.HashMap<>();
        java.util.Map<Long, String> names = new java.util.HashMap<>();
        while (esm.hasMoreRecs()) {
            String rec = esm.getRecName();
            esm.getRecHeader();
            if ("CELL".equals(rec)) {
                CellHead head = new EsmFile().readCellHead(esm);
                skipRestOfRecord(esm);
                if ((head.flags & CELL_INTERIOR) == 0) {
                    cells.add(new int[] {head.gridX, head.gridY});
                    if (head.name != null && !head.name.isEmpty()) {
                        names.put(GlobalMapImage.cellKey(head.gridX, head.gridY), head.name);
                    }
                }
            } else if ("LAND".equals(rec)) {
                Integer gridX = null;
                Integer gridY = null;
                byte[] wnam = null;
                while (esm.hasMoreSubs()) {
                    if (esm.isNextSub("INTV")) {
                        esm.getSubHeader();
                        gridX = esm.getI32();
                        gridY = esm.getI32();
                        esm.skipRestOfSub();
                    } else if (esm.isNextSub("WNAM")) {
                        esm.getSubHeader();
                        wnam = new byte[LandRecord.NUM_WNAM];
                        for (int i = 0; i < wnam.length; i++) {
                            wnam[i] = esm.getI8();
                        }
                        esm.skipRestOfSub();
                    } else {
                        // VHGT/VTEX and anything else: consume the
                        // cached name first, exactly like readLand's
                        // unknown-subrecord arm (getSubName clears the
                        // isNextSub cache so the next sub reads fresh).
                        esm.getSubName();
                        esm.skipHSub();
                    }
                }
                if (gridX != null && wnam != null) {
                    wnamByCell.put(GlobalMapImage.cellKey(gridX, gridY), wnam);
                }
            } else {
                esm.skipRecord();
            }
        }
        return new GlobalMapScan(cells.toArray(new int[0][]), wnamByCell, names);
    }

    private CellHead readCellHead(EsmReader esm) {
        CellHead head = new CellHead();
        boolean headerDone = false;
        while (!headerDone && esm.hasMoreSubs()) {
            if (esm.isNextSub("NAME")) {
                head.name = esm.getHString();
            } else if (esm.isNextSub("DATA")) {
                esm.getSubHeader();
                head.flags = esm.getI32();
                head.gridX = esm.getI32();
                head.gridY = esm.getI32();
            } else if (esm.isNextSub("DELE")) {
                head.deleted = true;
                esm.skipHSub();
            } else {
                headerDone = true;
            }
        }
        boolean cellHeaderDone = false;
        while (!cellHeaderDone && esm.hasMoreSubs()) {
            if (esm.isNextSub("AMBI")) {
                esm.getSubHeader();
                head.ambiAmbient = esm.getI32();
                head.ambiSun = esm.getI32();
                head.ambiFog = esm.getI32();
                head.fogDensity = esm.getF32();
                esm.skipRestOfSub();
            } else if (esm.isNextSub("WHGT")) {
                // Exterior water level (loadcell.cpp @ f4bec41).
                esm.getSubHeader();
                if (esm.leftSub() >= 4) {
                    head.waterLevel = esm.getF32();
                }
                esm.skipRestOfSub();
            } else if (esm.isNextSub("INTV")) {
                // Interior water level (loadcell.cpp @ f4bec41).
                esm.getSubHeader();
                if (esm.leftSub() >= 4) {
                    head.waterLevel = esm.getI32();
                }
                esm.skipRestOfSub();
            } else if (esm.isNextSub("RGNN")) {
                // Cell region (loadcell.cpp:164-166 @ f4bec41).
                head.region = esm.getHString();
            } else if (esm.isNextSub("NAM5") || esm.isNextSub("NAM0")) {
                esm.skipHSub();
            } else {
                cellHeaderDone = true;
            }
        }
        return head;
    }

    private static CellRef readRef(EsmReader esm) {
        if (esm.isNextSub("NAM0")) {
            esm.skipHSub();
        }
        CellRef ref = new CellRef();
        ref.frmr = esm.getHNTInt("FRMR");
        if (esm.isNextSub("NAME")) {
            ref.refId = esm.getHString();
        }
        boolean done = false;
        while (!done && esm.hasMoreSubs()) {
            String sub = esm.getSubName();
            switch (sub) {
                case "XSCL" -> {
                    esm.getSubHeader();
                    ref.scale = Math.max(0.5f, Math.min(2f, esm.getF32()));
                }
                case "DATA" -> {
                    esm.getSubHeader();
                    ref.pos[0] = esm.getF32();
                    ref.pos[1] = esm.getF32();
                    ref.pos[2] = esm.getF32();
                    ref.rot[0] = esm.getF32();
                    ref.rot[1] = esm.getF32();
                    ref.rot[2] = esm.getF32();
                    // Start pose snapshot (batch next26): live pos/rot may be
                    // script-mutated later; start* and takeKey() must not move.
                    System.arraycopy(ref.pos, 0, ref.startPos, 0, 3);
                    System.arraycopy(ref.rot, 0, ref.startRot, 0, 3);
                }
                case "DODT" -> {
                    esm.getSubHeader();
                    ref.destPos[0] = esm.getF32();
                    ref.destPos[1] = esm.getF32();
                    ref.destPos[2] = esm.getF32();
                    ref.destRot[0] = esm.getF32();
                    ref.destRot[1] = esm.getF32();
                    ref.destRot[2] = esm.getF32();
                    ref.teleport = true;
                    esm.skipRestOfSub();
                }
                case "DNAM" -> ref.destCell = esm.getHString();
                case "DELE" -> {
                    esm.skipHSub();
                    ref.deleted = true;
                }
                case "NAM0" -> esm.skipHSub();
                // Per-unit fields (cellref.cpp:88-111 @ f4bec41).
                case "ANAM" -> ref.owner = esm.getHString().toLowerCase(Locale.ROOT);
                case "BNAM" -> ref.globalVariable = esm.getHString();
                case "XSOL" -> ref.soul = esm.getHString().toLowerCase(Locale.ROOT);
                case "CNAM" -> ref.faction = esm.getHString().toLowerCase(Locale.ROOT);
                case "INDX" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() >= 4) {
                        ref.factionRank = esm.getI32();
                    }
                    esm.skipRestOfSub();
                }
                case "XCHG" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() >= 4) {
                        ref.enchantmentCharge = esm.getF32();
                    }
                    esm.skipRestOfSub();
                }
                case "INTV" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() >= 4) {
                        ref.chargeInt = esm.getI32();
                    }
                    esm.skipRestOfSub();
                }
                case "NAM9" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() >= 4) {
                        ref.count = esm.getI32();
                    }
                    esm.skipRestOfSub();
                }
                case "SCRI" -> ref.scriptId = esm.getHString();
                case "FLTV" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() >= 4) {
                        ref.lockLevel = esm.getI32();
                    }
                    esm.skipRestOfSub();
                }
                case "KNAM" -> ref.key = esm.getHString().toLowerCase(Locale.ROOT);
                case "TNAM" -> ref.trap = esm.getHString().toLowerCase(Locale.ROOT);
                case "UNAM" -> {
                    esm.getSubHeader();
                    if (esm.leftSub() >= 1) {
                        ref.referenceBlocked = esm.getI8();
                    }
                    esm.skipRestOfSub();
                }
                default -> {
                    esm.cacheSubName();
                    done = true;
                }
            }
        }
        // Content-file load derivation (cellref.cpp:158-163 @ f4bec41).
        ref.locked = CellRefLock.deriveLockedAfterLoad(ref.key.isEmpty(), ref.lockLevel, true);
        ref.lockLevel = CellRefLock.lockLevelAfterLoad(ref.lockLevel);
        return ref;
    }

    private void harvestRefs(EsmReader esm, String cellName, boolean interior, String originKey) {
        while (esm.hasMoreSubs()) {
            while (esm.isNextSub("MVRF")) {
                readMovedRef(esm, cellName, interior, originKey);
            }
            if (!esm.peekNextSub("FRMR")) {
                if (esm.hasMoreSubs()) {
                    esm.getSubName();
                    esm.skipHSub();
                    continue;
                }
                break;
            }
            noteRef(cellName, interior, readRef(esm));
        }
    }

    private static String originKey(boolean interior, String name, int gridX, int gridY) {
        return interior ? "i:" + (name == null ? "" : name.toLowerCase(Locale.ROOT))
            : "x:" + gridX + "," + gridY;
    }

    /**
     * One MVRF pair (OpenMW components/esm3/loadcell.cpp:259-271 and
     * apps/openmw/mwworld/store.cpp:515-530 @ f4bec41): the following
     * FRMR describes a ref moved into the CNDT target cell. The origin
     * cell never lists it; the target cell leases it (its DATA is in
     * target-cell coordinates). Skipping the lease dropped whole
     * floors: the Census and Excise Office west column is leased in.
     */
    private void readMovedRef(EsmReader esm, String originName, boolean originInterior, String originKey) {
        esm.skipHSub();
        String targetKey = null;
        if (esm.isNextSub("CNDT")) {
            esm.getSubHeader();
            if (esm.leftSub() == 8) {
                int gx = esm.getI32();
                int gy = esm.getI32();
                targetKey = "x:" + gx + "," + gy;
            } else {
                targetKey = "i:" + esm.takeString(esm.leftSub()).toLowerCase(Locale.ROOT);
            }
            esm.skipRestOfSub();
        }
        if (esm.peekNextSub("FRMR")) {
            CellRef moved = readRef(esm);
            noteRef(originName, originInterior, moved);
            String refKey = merging()
                ? adjustedRefKey(moved.frmr, currentFileIndex) : String.valueOf(moved.frmr);
            if (merging()) {
                retainAdjustedRefNum(moved, refKey);
                // Newer moved-ref wins; target change wipes the old lease
                // (store.cpp:696-718 @ f4bec41). Lease itself replaces in
                // place below via LinkedHashMap put (store.cpp:527-532).
                String target = targetKey == null ? "" : targetKey;
                LinkedHashMap<String, String> movedRefs =
                    movedByOrigin.computeIfAbsent(originKey, k -> new LinkedHashMap<>());
                String previousTarget = movedRefs.put(refKey, target);
                if (previousTarget != null && !previousTarget.equals(target)) {
                    LinkedHashMap<String, CellRef> oldLeases = leasedByTarget.get(previousTarget);
                    if (oldLeases != null) {
                        CellRef removedLease = oldLeases.remove(originKey + "#" + refKey);
                        if (removedLease != null && removedLease != moved) {
                            forgetRef(removedLease);
                        }
                    }
                }
            }
            if (targetKey != null) {
                CellRef replacedLease = leasedByTarget.computeIfAbsent(targetKey, k -> new LinkedHashMap<>())
                    .put(originKey + "#" + refKey, moved);
                if (merging() && replacedLease != null && replacedLease != moved) {
                    forgetRef(replacedLease);
                }
            }
        }
    }

    /** Append this cell's leased moved refs (store.cpp:522-532 @ f4bec41). */
    private void appendLeasedRefs(LoadedCell cell) {
        LinkedHashMap<String, CellRef> leased = leasedByTarget.get(
            originKey(cell.interior, cell.name, cell.gridX, cell.gridY));
        if (leased != null) {
            cell.refs.addAll(leased.values());
        }
    }

    private void noteRef(String cellName, boolean interior, CellRef ref) {
        noteInbound(ref);
        if (interior && CENSUS_CELL.equalsIgnoreCase(cellName) && ref.teleport && ref.destCell.isEmpty()) {
            if (censusExit == null || CENSUS_EXIT.equalsIgnoreCase(ref.refId)) {
                censusExit = ref;
            }
        }
    }

    private void noteInbound(CellRef ref) {
        if (!ref.teleport || ref.destCell.isEmpty()) {
            return;
        }
        String key = ref.destCell.toLowerCase(Locale.ROOT);
        inboundSpawns.putIfAbsent(key, ref);
        // Every arrival door, in file order: the first candidate can
        // hang over a void in the data (Census and Excise Office:
        // PrisonMarker dest has no floor under it), so the viewer
        // walks this list to the first spawn with ground below.
        List<CellRef> candidates = inboundCandidates.computeIfAbsent(key, k -> new ArrayList<>());
        if (!candidates.contains(ref)) {
            candidates.add(ref);
        }
    }

    private void applyCensusExitSpawn(LoadedCell cell) {
        if (censusExit == null) {
            return;
        }
        if (LandRecord.cellGrid(censusExit.destPos[0]) != cell.gridX
            || LandRecord.cellGrid(censusExit.destPos[1]) != cell.gridY) {
            return;
        }
        System.arraycopy(censusExit.destPos, 0, cell.spawnPos, 0, 3);
        System.arraycopy(censusExit.destRot, 0, cell.spawnRot, 0, 3);
        cell.hasSpawn = true;
    }

    private LandRecord readLand(EsmReader esm, int gridX, int gridY, int radius) {
        int x = 0;
        int y = 0;
        int flags = 0;
        boolean hasLocation = false;
        while (esm.hasMoreSubs()) {
            if (esm.isNextSub("INTV")) {
                esm.getSubHeader();
                x = esm.getI32();
                y = esm.getI32();
                hasLocation = true;
            } else if (esm.isNextSub("DATA")) {
                // loadland.cpp:74-76 @ f4bec41: mFlags; retained here, not gated on.
                esm.getSubHeader();
                if (esm.leftSub() >= 4) {
                    flags = esm.getI32();
                }
                esm.skipRestOfSub();
            } else if (esm.isNextSub("DELE")) {
                esm.skipHSub();
            } else {
                break;
            }
        }
        if (!hasLocation || Math.abs(x - gridX) > radius || Math.abs(y - gridY) > radius) {
            while (esm.hasMoreSubs()) {
                esm.getSubName();
                esm.skipHSub();
            }
            return null;
        }
        LandRecord land = LandRecord.flat(x, y);
        land.flags = flags;
        while (esm.hasMoreSubs()) {
            if (esm.isNextSub("VNML")) {
                decodeVnml(esm, land);
            } else if (esm.isNextSub("VHGT")) {
                decodeVhgt(esm, land);
            } else if (esm.isNextSub("VTEX")) {
                decodeVtex(esm, land);
            } else if (esm.isNextSub("WNAM")) {
                decodeWnam(esm, land);
            } else if (esm.isNextSub("VCLR")) {
                decodeVclr(esm, land);
            } else {
                esm.getSubName();
                esm.noteUnknownSubrecord();
                esm.skipHSub();
            }
        }
        landFileByGrid.put(gridKey(x, y), ownerFileIndex());
        return land;
    }

    private static void decodeVhgt(EsmReader esm, LandRecord land) {
        esm.getSubHeader();
        float rowOffset = esm.getF32();
        land.minHeight = Float.POSITIVE_INFINITY;
        land.maxHeight = Float.NEGATIVE_INFINITY;
        for (int row = 0; row < LandRecord.SIZE; row++) {
            rowOffset += esm.getI8();
            float h = rowOffset * LandRecord.HEIGHT_SCALE;
            land.heights[row * LandRecord.SIZE] = h;
            land.minHeight = Math.min(land.minHeight, h);
            land.maxHeight = Math.max(land.maxHeight, h);
            float colOffset = rowOffset;
            for (int col = 1; col < LandRecord.SIZE; col++) {
                colOffset += esm.getI8();
                h = colOffset * LandRecord.HEIGHT_SCALE;
                land.heights[col + row * LandRecord.SIZE] = h;
                land.minHeight = Math.min(land.minHeight, h);
                land.maxHeight = Math.max(land.maxHeight, h);
            }
        }
        esm.skipRestOfSub();
    }

    // loadland.cpp:112-116 @ f4bec41 (WNAM arm): 81 signed worldmap colors.
    private static void decodeWnam(EsmReader esm, LandRecord land) {
        esm.getSubHeader();
        byte[] wnam = new byte[LandRecord.NUM_WNAM];
        for (int i = 0; i < wnam.length; i++) {
            wnam[i] = esm.getI8();
        }
        esm.skipRestOfSub();
        land.wnam = wnam;
    }

    // loadland.cpp:312-313 @ f4bec41 (VNML arm): 65x65x3 signed normal bytes
    // (landrecorddata.hpp:28-29). Short data drops the field and keeps the land.
    private static void decodeVnml(EsmReader esm, LandRecord land) {
        esm.getSubHeader();
        if (esm.leftSub() < LandRecord.NUM_NORMALS) {
            esm.skipRestOfSub();
            return;
        }
        byte[] normals = new byte[LandRecord.NUM_NORMALS];
        for (int i = 0; i < normals.length; i++) {
            normals[i] = esm.getI8();
        }
        esm.skipRestOfSub();
        land.normals = normals;
    }

    // loadland.cpp:351-352 @ f4bec41 (VCLR arm): 65x65x3 unsigned color bytes
    // (landrecorddata.hpp:36-37), stored raw. Short data drops the field.
    private static void decodeVclr(EsmReader esm, LandRecord land) {
        esm.getSubHeader();
        if (esm.leftSub() < LandRecord.NUM_COLORS) {
            esm.skipRestOfSub();
            return;
        }
        byte[] colors = new byte[LandRecord.NUM_COLORS];
        for (int i = 0; i < colors.length; i++) {
            colors[i] = (byte) esm.getU8();
        }
        esm.skipRestOfSub();
        land.colors = colors;
    }

    private static void decodeVtex(EsmReader esm, LandRecord land) {
        esm.getSubHeader();
        int[] raw = new int[LandRecord.NUM_TEXTURES];
        for (int i = 0; i < raw.length; i++) {
            raw[i] = esm.getU16();
        }
        esm.skipRestOfSub();
        int readPos = 0;
        for (int y1 = 0; y1 < 4; y1++) {
            for (int x1 = 0; x1 < 4; x1++) {
                for (int y2 = 0; y2 < 4; y2++) {
                    for (int x2 = 0; x2 < 4; x2++) {
                        land.textures[(y1 * 4 + y2) * 16 + (x1 * 4 + x2)] = raw[readPos++];
                    }
                }
            }
        }
    }

    /**
     * Resolves one content file's LTEX table: INTV → DATA path via
     * that file's INTV→NAME mapping into the by-name paths (upstream
     * {@code Store<LandTexture>::search}, store.cpp:383-392 @ f4bec41).
     * Files with no table (or unknown index) fall back to the flat
     * later-wins {@link #landTextures} map.
     */
    public Map<Integer, String> landTexturesForFile(int fileIndex) {
        Map<Integer, String> byIndex = landTextureIdsByFile.get(fileIndex);
        if (byIndex == null) {
            return landTextures;
        }
        Map<Integer, String> resolved = new HashMap<>();
        for (Map.Entry<Integer, String> entry : byIndex.entrySet()) {
            String path = landTexturePathsById.get(entry.getValue());
            if (path != null) {
                resolved.put(entry.getKey(), path);
            }
        }
        return resolved;
    }

    private Map<Integer, String> landTexturesForLand(int gridX, int gridY) {
        Integer owner = landFileByGrid.get(gridKey(gridX, gridY));
        return owner == null ? landTextures : landTexturesForFile(owner);
    }

    private void readLandTexture(EsmReader esm) {
        LandTexture lt = new LandTexture();
        boolean deleted = false;
        boolean hasIndex = false;
        while (esm.hasMoreSubs()) {
            if (esm.isNextSub("NAME")) {
                lt.id = esm.getHString();
            } else if (esm.isNextSub("INTV")) {
                esm.getSubHeader();
                lt.index = esm.getI32();
                hasIndex = true;
                esm.skipRestOfSub();
            } else if (esm.isNextSub("DATA")) {
                lt.texture = esm.getHString();
            } else if (esm.isNextSub("DELE")) {
                esm.skipHSub();
                deleted = true;
            } else {
                esm.getSubName();
                esm.noteUnknownSubrecord();
                esm.skipHSub();
            }
        }
        String idKey = (lt.id.isEmpty() ? "#index" + lt.index : lt.id).toLowerCase(Locale.ROOT);
        if (deleted) {
            // Upstream: not stored, and eraseStatic drops mStatic[id]
            // (store.cpp:404-421 @ f4bec41); (plugin,index) mappings stay.
            // The flat compat map has no upstream analog, so its index
            // entry is erased per index here, mirroring SKIL/MGEF DELE
            // (erase by id and by the record's own index).
            landTexturePathsById.remove(idKey);
            if (hasIndex) {
                landTextures.remove(lt.index);
            }
            return;
        }
        landTexturePathsById.put(idKey, lt.texture);
        landTextureIdsByFile.computeIfAbsent(ownerFileIndex(), k -> new HashMap<>())
            .putIfAbsent(lt.index, idKey);
        landTextures.put(lt.index, lt.texture);
    }

    /** CELL DATA flag: the cell carries a water surface (loadcell.hpp:91 @ f4bec41). */
    public static final int CELL_HAS_WATER = 0x02;

    public static final class LoadedCell {
        public String name = "";
        public boolean interior;
        public int gridX;
        public int gridY;
        /** Cell water level in TES z (WHGT or INTV); -1 when the record carries none. */
        public float waterLevel = -1f;
        /** OpenMW loadcell.hpp:164 @ f4bec41: HasWater flag, or exterior. */
        public boolean hasWater;
        /** DATA flags bit 0x04: the rest gate reads it (waitdialog.cpp:87-116 @ f4bec41). */
        public boolean noSleep;
        /** RGNN region name (loadcell.cpp:164-166 @ f4bec41); empty when regionless. */
        public String region = "";
        public boolean hasSpawn;
        /** Every arrival door into this cell, in file order (first is spawnPos). */
        public final List<CellRef> spawnCandidates = new ArrayList<>();
        public LandRecord land;
        public final List<LandRecord> lands = new ArrayList<>();
        public final List<GridTile> tiles = new ArrayList<>();
        public final List<CellRef> refs = new ArrayList<>();
        /**
         * Adjusted RefNum per ref identity in {@link #refs} at hand-out
         * time: the merged loader's retained owner+index (upstream
         * {@code adjustRefNum}, loadcell.cpp:19-37 @ f4bec41), or the
         * single-file owner 0 for cells from the static scans. This is
         * how addressed resolution (<code>LuaHandleRegistry.indexRefNum</code>
         * rows) reaches refs whose loader instance is gone or
         * unmerged. Identity-keyed and unmodifiable; empty on bare or
         * hand-built cells, and refs appended after hand-out have no
         * row. Read via {@link #adjustedRefNumOf(CellRef)}.
         */
        public Map<CellRef, ItemRefNum> adjustedRefNums = Map.of();

        /** Adjusted RefNum retained for this exact ref instance, or null when none was retained. */
        public ItemRefNum adjustedRefNumOf(CellRef ref) {
            return ref == null ? null : adjustedRefNums.get(ref);
        }

        /** Own (non-leased) ref count when parsed by the merged loader; -1 otherwise. */
        int mergedOwnRefs = -1;
        /** True when parsed from a DELE CELL head; the merged loader erases instead of storing. */
        boolean deletedRecord;
        /**
         * Groundcover instances by grid key, from separate content files
         * (GroundcoverStore). Empty unless the caller attaches a store;
         * instances never enter {@link #refs} (no collision/nav/pickup).
         */
        public Map<Long, List<CellRef>> groundcoverByGrid = Map.of();

        /** The tile built for grid ({@code gridX}, {@code gridY}), or null when no tile covers it. */
        public GridTile tileForGrid(int gridX, int gridY) {
            for (GridTile tile : tiles) {
                if (tile.gridX == gridX && tile.gridY == gridY) {
                    return tile;
                }
            }
            return null;
        }

        /**
         * First index past every tile-owned ref range. Tile ranges are
         * assigned contiguously in build order ({@code buildExteriorGrid}:
         * each tile's {@code refStart} is the running total), so real
         * exterior loads own {@code [0, tileOwnedRefEnd())} and refs
         * appended past it (spawned/moved synthesis at cell load) are
         * the ones this returns the bound for. Zero when no tile owns
         * any ref.
         */
        public int tileOwnedRefEnd() {
            int end = 0;
            for (GridTile tile : tiles) {
                end = Math.max(end, tile.refStart + tile.refs);
            }
            return end;
        }

        /**
         * Batch BH W1: the tile a past-range appended ref belongs to,
         * by its start pose ({@link CellRef#startPos}, the identity
         * {@code takeKey()} keys on; synthesized spawned/moved refs
         * carry start == live pose). Null when the ref is null, the
         * cell has no tiles, or no loaded tile covers the start grid.
         * Upstream has no appended-ref index ranges to match (a moved
         * ref joins the target store's merged list by pointer,
         * {@code updateMergedRefs}, cellstore.cpp:576-583 @ f4bec41);
         * this is Java-side placement correctness, not upstream parity.
         */
        public GridTile ownerTileForAppendedRef(CellRef ref) {
            if (ref == null || tiles.isEmpty()) {
                return null;
            }
            return tileForGrid(LandRecord.cellGrid(ref.startPos[0]),
                LandRecord.cellGrid(ref.startPos[1]));
        }

        /**
         * Per-ref flags: true when the ref belongs to an active tile (phase 66).
         * Far-tile refs (visual-only statics) are false. Interior loads have no
         * tiles, so every ref counts as active there. Batch BH W1: refs at
         * indices past {@link #tileOwnedRefEnd()} (appended spawned/moved
         * refs) read active exactly when their start-pose owner tile
         * ({@link #ownerTileForAppendedRef}) exists and is not far; a far
         * owner keeps the far reading (inactive), and no owner reads
         * inactive. Owned-range readings are unchanged.
         */
        public boolean[] refActiveMask() {
            boolean[] mask = new boolean[refs.size()];
            if (tiles.isEmpty()) {
                java.util.Arrays.fill(mask, true);
                return mask;
            }
            for (GridTile tile : tiles) {
                if (tile.far) {
                    continue;
                }
                for (int i = tile.refStart; i < tile.refStart + tile.refs && i < mask.length; i++) {
                    mask[i] = true;
                }
            }
            for (int i = tileOwnedRefEnd(); i < mask.length; i++) {
                GridTile owner = ownerTileForAppendedRef(refs.get(i));
                if (owner != null && !owner.far) {
                    mask[i] = true;
                }
            }
            return mask;
        }
        public Map<String, EsmObject> objects = Map.of();
        public Map<String, EsmNpc> npcs = Map.of();
        public Map<String, EsmCreature> creatures = Map.of();
        public Map<String, EsmLevc> levc = Map.of();
        public Map<String, EsmLevi> levi = Map.of();
        public Map<String, EsmSpell> spells = Map.of();
        public Map<String, EsmSound> sounds = Map.of();
        /** {@code SNDG} rows in file order (loadsndg.cpp @ f4bec41); empty until attached. */
        public List<CombatSoundRules.SoundGen> soundGens = List.of();
        public Map<String, RegionData> regions = Map.of();
        /** Exterior CELL NAME by packed grid (travel-window labels). */
        public Map<Long, String> exteriorNames = Map.of();
        /** Exterior CELL RGNN region string by packed grid. */
        public Map<Long, String> exteriorRegions = Map.of();
        /** Lowercase interior cell names in the loaded data (destination filter). */
        public Set<String> interiorNameSet = Set.of();
        public Map<String, EsmFaction> factions = Map.of();
        public Map<String, EsmEnchantment> enchants = Map.of();
        public Map<String, EsmMagicEffect> magicEffects = Map.of();
        public EsmMagicEffect[] magicEffectsByIndex = new EsmMagicEffect[0];
        public Map<String, EsmRace> races = Map.of();
        public Map<String, EsmBirthSign> birthSigns = Map.of();
        public Map<String, EsmSkill> skills = Map.of();
        public EsmSkill[] skillsByIndex = new EsmSkill[0];
        public Map<String, EsmClass> classes = Map.of();
        public Map<String, EsmBodyPart> bodies = Map.of();
        public Set<String> actorIds = Set.of();
        public Map<Integer, String> landTextures = Map.of();
        public Map<String, EsmDial> dials = Map.of();
        public Map<String, EsmScript> scripts = Map.of();
        public Map<String, Float> globals = Map.of();
        public Map<String, Character> globalTypes = Map.of();
        public Map<String, Object> gmsts = Map.of();
        public EsmPathgrid pathgrid = EsmPathgrid.NONE;
        public final float[] ambient = {0.35f, 0.35f, 0.35f};
        public final float[] sunlight = {1f, 1f, 1f};
        public final float[] fogColor = {0.08f, 0.09f, 0.12f};
        public float fogDensity;
        public final float[] spawnPos = new float[3];
        public final float[] spawnRot = new float[3];
    }

    public static final class GridTile {
        public int gridX;
        public int gridY;
        /** Land-only ring tile outside the active grid. No refs, collision, or nav. */
        public boolean far;
        /**
         * Coarse land (any tier past FINE). Derived from {@link #tier} at
         * tile build and kept for legacy readers; new consumers use
         * {@link #effectiveTier()}.
         */
        public boolean coarse;
        /**
         * Land detail tier by Chebyshev ring (batch BG W1 wiring of the
         * batch BD tier API). Null on tiles built outside
         * {@code buildExteriorGrid}; {@link #effectiveTier()} then falls
         * back to {@link #coarse}.
         */
        public LandMesh.Tier tier;
        /** LAND-mesh edge bits (E=1, W=2, N=4, S=8) facing a finer-tier neighbour. */
        public int fineEdges;

        /** Tier consumers must use: the explicit tier when set, else COARSE4/FINE from the legacy coarse flag. */
        public LandMesh.Tier effectiveTier() {
            if (tier != null) {
                return tier;
            }
            return coarse ? LandMesh.Tier.COARSE4 : LandMesh.Tier.FINE;
        }
        public String name = "";
        public int refStart;
        public int refs;
        public LandRecord land;
        /**
         * VTEX palette resolved against this tile's LAND owning file
         * ({@link #landTexturesForFile(int)}); the flat
         * {@link LoadedCell#landTextures} when the owner is unknown.
         */
        public Map<Integer, String> landTextures = Map.of();
        public EsmPathgrid pathgrid = EsmPathgrid.NONE;
    }

    /** CELL scan row for the debug CLI. Not a placed scene. */
    public static final class InteriorSummary {
        public String name = "";
        public int refs;
        public float fogDensity;
        public final float[] fogColor = new float[3];
        public float dx;
        public float dy;
        public float dz;
        public float span;
        public boolean hasSpawn;
        public final float[] spawnPos = new float[3];
        public final float[] spawnRot = new float[3];
    }

    private static final class CellHead {
        String name = "";
        int flags;
        int gridX;
        int gridY;
        int ambiAmbient;
        int ambiSun;
        int ambiFog;
        float fogDensity;
        /** WHGT water level (exterior) or INTV water height (interior). */
        float waterLevel = -1f;
        /** RGNN region name; empty for regionless cells. */
        String region = "";
        /** DELE subrecord present in the CELL head (merged loader erases the cell). */
        boolean deleted;
    }
}
