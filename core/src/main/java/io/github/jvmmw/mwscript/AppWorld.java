/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.Locale;
import java.util.function.Supplier;

import io.github.jvmmw.actor.PlayerIdentity;
import io.github.jvmmw.actor.PlayerStats;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmClass;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmFaction;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmRace;

/**
 * App-backed {@link InterpreterContextImpl.World} (apps/openmw/mwscript/interpretercontext.cpp:253-438
 * @ f4bec41): resolves explicit references against the live cell, reads actor
 * names/race/class from the ESM records the cell shares with its {@link EsmFile},
 * and answers PC identity from {@link PlayerIdentity}.
 *
 * <p>DIFFERS-by-design: upstream reaches World/ESMStore/InputManager through
 * Environment singletons; Java injects a cell supplier, the player identity,
 * and a locals supplier (same precedent as {@link MwScriptHost}). Returned
 * strings may be null; the context then applies the OpenMW empty-branch
 * fallbacks ("None", "%", "", 0). References are {@link CellRef} handles.
 *
 * <p>UNBACKED, honestly: action bindings (no input registry in the app)
 * return null, and bounty returns 0 (no bounty state exists). Faction and
 * rank names resolve through the optional FACT/player-stats suppliers;
 * a null supplier keeps the old null answers. Activation stays
 * parent-owned (null callback).
 */
public final class AppWorld implements InterpreterContextImpl.World {

    /** Per-reference locals (interpretercontext.cpp:59-61 @ f4bec41); parent late-binds the host slot. */
    public interface LocalsSupplier {
        Locals localsOf(Object ref);
    }

    private final Supplier<EsmFile.LoadedCell> mCellNow;
    private final PlayerIdentity mPlayer;
    private final LocalsSupplier mLocals;
    private final Supplier<java.util.Map<String, EsmFaction>> mFactions;
    private final Supplier<PlayerStats> mPlayerStats;

    public AppWorld(Supplier<EsmFile.LoadedCell> cellNow, PlayerIdentity player, LocalsSupplier locals) {
        this(cellNow, player, locals, null, null);
    }

    public AppWorld(Supplier<EsmFile.LoadedCell> cellNow, PlayerIdentity player, LocalsSupplier locals,
                    Supplier<java.util.Map<String, EsmFaction>> factions,
                    Supplier<PlayerStats> playerStats) {
        mCellNow = cellNow;
        mPlayer = player;
        mLocals = locals;
        mFactions = factions;
        mPlayerStats = playerStats;
    }

    private EsmFaction factionOf(String factionId) {
        String key = lower(factionId);
        if (key == null || mFactions == null) {
            return null;
        }
        java.util.Map<String, EsmFaction> factions = mFactions.get();
        return factions == null ? null : factions.get(key);
    }

    private PlayerStats playerStats() {
        return mPlayerStats == null ? null : mPlayerStats.get();
    }

    private EsmFile.LoadedCell cell() {
        return mCellNow == null ? null : mCellNow.get();
    }

    private static String lower(String id) {
        return id == null ? null : id.toLowerCase(Locale.ROOT);
    }

    private EsmNpc npcOf(Object ptr) {
        if (!(ptr instanceof CellRef ref)) {
            return null;
        }
        EsmFile.LoadedCell cell = cell();
        String key = lower(ref.refId);
        if (cell == null || key == null || cell.npcs == null) {
            return null;
        }
        return cell.npcs.get(key);
    }

    private EsmRace raceOf(String raceId) {
        EsmFile.LoadedCell cell = cell();
        String key = lower(raceId);
        if (cell == null || key == null || cell.races == null) {
            return null;
        }
        return cell.races.get(key);
    }

    private EsmClass classOf(String classId) {
        EsmFile.LoadedCell cell = cell();
        String key = lower(classId);
        if (cell == null || key == null || cell.classes == null) {
            return null;
        }
        return cell.classes.get(key);
    }

    private static String displayOrId(String displayName, String id) {
        return displayName != null && !displayName.isEmpty() ? displayName : id;
    }

    /** Incremental refId index per loaded cell (refs only append). */
    private static final class RefIndex {
        final java.util.Map<String, java.util.List<CellRef>> byId = new java.util.HashMap<>();
        int indexed;
    }

    private final java.util.Map<EsmFile.LoadedCell, RefIndex> refIndexes =
        java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private RefIndex refIndex(EsmFile.LoadedCell cell) {
        synchronized (refIndexes) {
            RefIndex index = refIndexes.get(cell);
            if (index == null) {
                index = new RefIndex();
                refIndexes.put(cell, index);
            }
            while (index.indexed < cell.refs.size()) {
                CellRef ref = cell.refs.get(index.indexed++);
                if (ref != null && ref.refId != null) {
                    index.byId.computeIfAbsent(lower(ref.refId), k -> new java.util.ArrayList<>()).add(ref);
                }
            }
            return index;
        }
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:29-34 @ f4bec41 (World::getPtr over the live cell)
    @Override
    public Object resolveExplicit(String id, boolean activeOnly) {
        EsmFile.LoadedCell cell = cell();
        if (cell == null || id == null) {
            return null;
        }
        if (activeOnly) {
            boolean[] mask = cell.refActiveMask();
            for (int i = 0; i < cell.refs.size(); i++) {
                CellRef ref = cell.refs.get(i);
                if (ref == null || ref.deleted || ref.refId == null || !ref.refId.equalsIgnoreCase(id)) {
                    continue;
                }
                if (i >= mask.length || !mask[i]) {
                    continue;
                }
                return ref;
            }
            return null;
        }
        // Hot path (scripted transforms resolve their own ref every
        // tick): indexed lookup preserving first-match scan order.
        // The scan over ~14k refs per call cost ~50us per SignRotate
        // instance per frame in dense cells.
        java.util.List<CellRef> candidates = refIndex(cell).byId.get(lower(id));
        if (candidates == null) {
            return null;
        }
        for (CellRef ref : candidates) {
            if (!ref.deleted) {
                return ref;
            }
        }
        return null;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:136-143 @ f4bec41 (getTarget ref id)
    @Override
    public String idOf(Object ptr) {
        if (ptr instanceof CellRef ref) {
            return ref.refId;
        }
        // Container-held item Ptrs answer their record id (Class identity,
        // interpretercontext.cpp:136-143 @ f4bec41).
        return ptr instanceof io.github.jvmmw.esm.ItemUnit unit ? unit.recordId : null;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:47-63 @ f4bec41 (Class::getScript at :57)
    // Ref-attached script wins; else the record script (objects/npcs/creatures by
    // lowered ref id; batch-next21 slice 1 added the creature SCRI field);
    // empty is safe (MwScriptHost checks it).
    @Override
    public String scriptOf(Object ptr) {
        if (!(ptr instanceof CellRef ref)) {
            return "";
        }
        if (ref.scriptId != null && !ref.scriptId.isEmpty()) {
            return ref.scriptId;
        }
        EsmFile.LoadedCell cell = cell();
        String key = lower(ref.refId);
        if (cell == null || key == null) {
            return "";
        }
        if (cell.objects != null) {
            EsmObject obj = cell.objects.get(key);
            if (obj != null && obj.scriptId != null && !obj.scriptId.isEmpty()) {
                return obj.scriptId;
            }
        }
        if (cell.npcs != null) {
            EsmNpc npc = cell.npcs.get(key);
            if (npc != null && npc.scriptId != null && !npc.scriptId.isEmpty()) {
                return npc.scriptId;
            }
        }
        // Batch-next21 slice 1 (B9): creature record script (loadcrea.cpp:54 SCRI @ f4bec41).
        if (cell.creatures != null) {
            io.github.jvmmw.esm.EsmCreature crea = cell.creatures.get(key);
            if (crea != null && crea.scriptId != null && !crea.scriptId.isEmpty()) {
                return crea.scriptId;
            }
        }
        return "";
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:59-61 @ f4bec41 (RefData locals)
    // Before the parent fills the host slot (or with no supplier at all) this throws
    // the same shape MwScriptHost.localsForRef uses for a null world.
    @Override
    public Locals memberLocals(Object ptr) {
        if (mLocals == null) {
            throw new IllegalStateException("world not available in this context");
        }
        return mLocals.localsOf(ptr);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:253-273 @ f4bec41 ("None" fallback at :272)
    // UNBACKED: the app has no InputManager/action registry, so every binding is
    // unknown and the context yields "None".
    @Override
    public String getActionBinding(String action) {
        return null;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:275-286 @ f4bec41
    @Override
    public String getActorName(Object ptr) {
        if (!(ptr instanceof CellRef ref)) {
            return null;
        }
        EsmFile.LoadedCell cell = cell();
        String key = lower(ref.refId);
        if (cell == null || key == null) {
            return null;
        }
        if (cell.npcs != null) {
            EsmNpc npc = cell.npcs.get(key);
            if (npc != null) {
                return npc.name;
            }
        }
        if (cell.creatures != null) {
            EsmCreature creature = cell.creatures.get(key);
            if (creature != null) {
                return creature.name;
            }
        }
        if (cell.objects != null) {
            EsmObject obj = cell.objects.get(key);
            if (obj != null) {
                return obj.name;
            }
        }
        return null;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:288-293 @ f4bec41 (Race mName at :292)
    @Override
    public String getNPCRace(Object ptr) {
        EsmNpc npc = npcOf(ptr);
        if (npc == null || npc.race == null) {
            return null;
        }
        EsmRace race = raceOf(npc.race);
        return race != null ? displayOrId(race.displayName, race.id) : npc.race;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:295-300 @ f4bec41 (Class mName at :299)
    @Override
    public String getNPCClass(Object ptr) {
        EsmNpc npc = npcOf(ptr);
        if (npc == null || npc.classId == null) {
            return null;
        }
        EsmClass clazz = classOf(npc.classId);
        return clazz != null ? displayOrId(clazz.displayName, clazz.id) : npc.classId;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:302-316 @ f4bec41 ("%" at :309)
    @Override
    public String getNPCFaction(Object ptr) {
        EsmNpc npc = npcOf(ptr);
        if (npc == null || npc.factionId == null || npc.factionId.isEmpty()) {
            return null;
        }
        EsmFaction faction = factionOf(npc.factionId);
        return faction != null ? displayOrId(faction.name, faction.id) : npc.factionId;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:318-341 @ f4bec41 ("%" at :326,338; mRanks at :340)
    @Override
    public String getNPCRank(Object ptr) {
        EsmNpc npc = npcOf(ptr);
        if (npc == null || npc.factionId == null || npc.factionId.isEmpty()) {
            return null;
        }
        if (npc.rank < 0 || npc.rank > 9) {
            return null;
        }
        EsmFaction faction = factionOf(npc.factionId);
        return faction == null ? null : faction.ranks[npc.rank];
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:343-347 @ f4bec41
    @Override
    public String getPCName() {
        return mPlayer == null ? null : mPlayer.name;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:349-354 @ f4bec41 (Race mName at :353)
    @Override
    public String getPCRace() {
        if (mPlayer == null || mPlayer.raceId == null) {
            return null;
        }
        EsmRace race = raceOf(mPlayer.raceId);
        return race != null ? displayOrId(race.displayName, race.id) : mPlayer.raceId;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:356-361 @ f4bec41 (Class mName at :360)
    @Override
    public String getPCClass() {
        if (mPlayer == null || mPlayer.clazz == null) {
            return null;
        }
        return displayOrId(mPlayer.clazz.displayName, mPlayer.clazz.id);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:363-393 @ f4bec41 ("%" at :370)
    @Override
    public String getPCRank(Object ptr) {
        EsmNpc npc = npcOf(ptr);
        if (npc == null || npc.factionId == null || npc.factionId.isEmpty()) {
            return null;
        }
        EsmFaction faction = factionOf(npc.factionId);
        if (faction == null) {
            return null;
        }
        PlayerStats stats = playerStats();
        int rank = stats == null ? -1 : stats.getFactionRank(npc.factionId);
        // Not a member reads rank 0, for whatever reason (:381-384).
        if (rank == -1) {
            rank = 0;
        }
        if (rank < 0 || rank > 9) {
            return "";
        }
        return faction.ranks[rank];
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:395-426 @ f4bec41 ("%" at :402)
    @Override
    public String getPCNextRank(Object ptr) {
        EsmNpc npc = npcOf(ptr);
        if (npc == null || npc.factionId == null || npc.factionId.isEmpty()) {
            return null;
        }
        EsmFaction faction = factionOf(npc.factionId);
        if (faction == null) {
            return null;
        }
        PlayerStats stats = playerStats();
        int rank = stats == null ? -1 : stats.getFactionRank(npc.factionId);
        rank++;
        if (rank > 9) {
            rank = 9;
        }
        if (rank < 0) {
            return "";
        }
        return faction.ranks[rank];
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:428-433 @ f4bec41
    @Override
    public int getPCBounty() {
        PlayerStats stats = playerStats();
        return stats == null ? 0 : stats.getBounty();
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:435-438 @ f4bec41
    @Override
    public String getCurrentCellName() {
        EsmFile.LoadedCell cell = cell();
        return cell == null ? null : cell.name;
    }
}
