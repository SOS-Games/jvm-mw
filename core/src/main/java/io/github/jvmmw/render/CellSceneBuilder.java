package io.github.jvmmw.render;

import io.github.jvmmw.debug.PerfTrace;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmLevc;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.LandRecord;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.LevelledCreatures;
import io.github.jvmmw.nif.NiParticleNode;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Puts one cell on screen: land, water, furniture, doors, chests, pickups,
 * NPCs, and creatures. Wilderness spawn markers are leveled lists — we
 * roll a creature at chargen level and stand it there. Actors with a wander
 * radius shuffle around that spawn along the cell’s pathgrid when it has
 * one. Walking outdoors parses the next grid in the background, then moves
 * the overlapping tile subtrees into the new builder (actors, doors, lights,
 * Bullet bodies, and recast chunks stay live) and builds only the entering
 * strip. Wanderers in cells that stay loaded keep where they stood; only
 * the new ring starts at spawn. F5 shows the cell’s pathgrid as spheres and lines. F6 shows the
 * Recast walkable carpet for the loaded cells (OpenMW navmesh.db when present).
 * F7 shows orange Bullet dock/kit colliders.
 * Parsing the plugin, .nif files, textures, and land arrays happens on a
 * worker. This builder only uploads to the GPU and inserts Bullet bodies,
 * and it stops when the frame budget runs out. Sqlite and Recast run on a
 * worker. Already-fetched tiles stay when the
 * walk grid moves; only the new ring is loaded. After sqlite is in, a
 * second thread rebakes Recast tiles that fail coverage at TES cell edges
 * (the thinner/fatter cracks). Those patches stay too. Random wander dests
 * follow that carpet when Detour has a path; pathgrid NPCs stay on F5.
 *
 * Refs with no mesh are skipped. Invisible markers (prison, divine, temple,
 * north) stay out. Static world poses are computed once when the cell
 * finishes loading. Each frame only actors in view, the water plane, and
 * a door or chest that is moving get a new world pose.
 */
public final class CellSceneBuilder {
    public final StringBuilder log = new StringBuilder();
    public int placed;
    public int skippedUnknown;
    public int skippedEmpty;
    public int skippedActor;
    public int placedNpc;
    public int placedCrea;
    public int placedLevc;
    public int skippedLevcNone;
    public int skippedDeleted;
    public int skippedNif;
    public int skippedDisabled;
    public int placedStat;
    /** Far-tile STATs placed (phase 66) and those dropped by the size cull. */
    public int farStatPlaced;
    public int farStatCulled;
    /** Merged far chunk meshes built this load (phase 67). */
    public int farChunks;
    private final List<FarPlacement> farPending = new ArrayList<>();
    private long farPendingTileKey = Long.MIN_VALUE;
    private SceneNode farPendingNode;
    // Batch BK W1 resumable far-flush state (hitchSmooth gate on only):
    // non-null groups mean a budgeted flush is mid-flight between
    // placements; callers yield instead of appending to farPending
    // until it completes (see flushFarChunkBudgeted).
    private Map<String, FarGroup> farFlushGroups;
    private int farFlushCursor;
    /** Groundcover tile whose appended placements await flush completion; latch keeps bake retry exactly-once. */
    private long groundcoverFlushTileKey = Long.MIN_VALUE;
    /** Groundcover registry (lowercase STAT id -> mesh path); empty keeps the bake off. */
    private Map<String, String> groundcoverRegistry = Map.of();
    private int groundcoverTileIndex;
    private final Map<String, Float> groundcoverRadiusByModel = new HashMap<>();
    private final List<MeshGpu> farChunkMeshes = new ArrayList<>();
    /** Grass batch key prefixes baked by this builder (Batch AI eviction). */
    private final java.util.Set<String> grassBatchPrefixes = new java.util.HashSet<>();
    /** Stage 2 retained far records by tile key and by ref identity (no GL held). */
    private final Map<Long, List<FarPlacement>> farRetainedByTile = new HashMap<>();
    private final IdentityHashMap<CellRef, FarPlacement> farRetainedByRef = new IdentityHashMap<>();
    /** Tile keys awaiting a far rebuild, drained at the update() head. */
    private final ArrayDeque<Long> pendingFarRebuild = new ArrayDeque<>();
    public int navPolys;
    public int navTiles;
    public String navSource = "none";
    public int navPath;
    public int navPatch;
    public String cellName = "";
    public final CellLighting lighting = new CellLighting();
    public final DoorSwing doors = new DoorSwing();
    public final ContainerOpen containers = new ContainerOpen();
    /** Near ACTI placements for scripted activation picks (activator.cpp @ f4bec41). */
    public static final class ActiPlaced {
        public final SceneNode node;
        public final io.github.jvmmw.esm.CellRef cellRef;
        /** Distance filled by {@link #nearestActi} on each pick. */
        public float dist = Float.POSITIVE_INFINITY;

        ActiPlaced(SceneNode node, io.github.jvmmw.esm.CellRef cellRef) {
            this.node = node;
            this.cellRef = cellRef;
        }
    }

    /**
     * One E-press arbitration pass (worldimp.cpp:1703-1727 @ f4bec41:
     * a single center raycast, the nearest hit is the focus). Batch
     * next20 slice 1: every E consumer reads this one scan instead of
     * re-scanning per site; living NPCs and corpses are both Actor
     * hits there, so the corpse is a distinct 6th candidate here
     * instead of reusing the actor slot. Dists are {@code +INF} for
     * absent picks.
     */
    public static final class EPick {
        public final int winner;
        public final DoorSwing.Hit door;
        public final ContainerOpen.Hit cont;
        public final ItemTake.Hit item;
        public final NpcMannequin.ActorPick actor;
        public final NpcMannequin.CorpsePick corpse;
        public final ActiPlaced acti;
        public final float doorDist;
        public final float contDist;
        public final float itemDist;
        public final float actorDist;
        public final float actiDist;
        public final float corpseDist;
        /**
         * Scripted-activation offer ref (winner's CellRef): null on
         * winner 0, an unstamped corpse (winner 6), or the beyond-base
         * door reject (worldimp.cpp:918-920 @ f4bec41). Batch-next21
         * slice 1: winner 6 yields the corpse ref so corpses join the
         * winners 1-5 scripted offer; loot-after-scripted is the E
         * dispatch's job. The door reject applies ONLY here — the
         * stored door hit keeps its post-gate re-read in
         * {@link #activateFromEPick}.
         */
        public final io.github.jvmmw.esm.CellRef ref;
        /** Winning living NPC record (winner 1), or null; creatures yield null. */
        public final EsmNpc npc;
        /** Winning book placement (winner 4 with the book flag only), or null. */
        public final ItemTake.Placed book;
        /** Winning corpse loot placement (winner 6 only), or null. */
        public final ContainerOpen.Placed corpsePlaced;

        EPick(DoorSwing.Hit door, ContainerOpen.Hit cont, ItemTake.Hit item,
                NpcMannequin.ActorPick actor, NpcMannequin.CorpsePick corpse,
                ActiPlaced acti, float baseDist) {
            this.door = door;
            this.cont = cont;
            this.item = item;
            this.actor = actor;
            this.corpse = corpse;
            this.acti = acti;
            this.doorDist = door == null ? Float.POSITIVE_INFINITY : door.dist;
            this.contDist = cont == null ? Float.POSITIVE_INFINITY : cont.dist;
            this.itemDist = item == null ? Float.POSITIVE_INFINITY : item.dist;
            this.actorDist = actor == null ? Float.POSITIVE_INFINITY : actor.dist;
            this.actiDist = acti == null ? Float.POSITIVE_INFINITY : acti.dist;
            this.corpseDist = corpse == null ? Float.POSITIVE_INFINITY : corpse.dist;
            int w = pickWinner(doorDist, contDist, itemDist, actorDist, actiDist, corpseDist);
            // OpenMW worldimp.cpp:918-920 @ f4bec41: a beyond-base
            // actor/corpse focus is rejected outright (no re-pick);
            // actors never allow telekinesis (actor.cpp:60-63).
            if ((w == 1 && actorDist > baseDist && !DoorSwing.allowTelekinesisActor())
                    || (w == 6 && corpseDist > baseDist && !DoorSwing.allowTelekinesisActor())) {
                w = 0;
            }
            this.winner = w;
            io.github.jvmmw.esm.CellRef r = null;
            switch (winner) {
                case 1 -> r = actor.cellRef;
                case 2 -> {
                    if (!(doorDist > baseDist && door.door.cellRef != null
                            && !DoorSwing.allowTelekinesisDoor(door.door.teleport,
                                door.door.cellRef.locked, door.door.cellRef.trap))) {
                        r = door.door.cellRef;
                    }
                }
                case 3 -> r = cont.container.cellRef;
                case 4 -> r = item.item.cellRef;
                case 5 -> r = acti.cellRef;
                case 6 -> r = corpse.cellRef;
                default -> r = null;
            }
            this.ref = r;
            this.npc = winner == 1 && actor != null ? actor.npc : null;
            this.book = winner == 4 && item != null && item.item.book ? item.item : null;
            this.corpsePlaced = winner == 6 && corpse != null ? corpse.placed : null;
        }
    }

    public final java.util.List<ActiPlaced> activators = new java.util.ArrayList<>();
    /** App-supplied lock context: key presence by key id. Null = ungated. */
    public java.util.function.Predicate<String> lockKeyProvider;
    /** App-supplied key display name by key id. */
    public java.util.function.Function<String, String> lockKeyName;
    /** App-supplied message sink for the key-used line. */
    public java.util.function.Consumer<String> lockMessageSink;
    /**
     * App-supplied trap-fire delivery sink (actiontrap.cpp:20-34
     * @ f4bec41), invoked on TRAP_FIRE before the trap clears:
     * decision + trapped ref (bolt origin and spell lookup) + the
     * resolved touch target + the activator ref (null when the
     * player activated). The touch target is the activator except
     * on the beyond-range player self arm
     * (TrapTouchRules.decideTrapTouch); the app must not substitute
     * a looked-at actor for it.
     */
    @FunctionalInterface
    public interface TrapFireSink {
        void accept(io.github.jvmmw.actor.LockTrapGate.Decision decision,
                    io.github.jvmmw.esm.CellRef trapRef,
                    io.github.jvmmw.actor.TrapTouchRules.TrapTouch touch,
                    io.github.jvmmw.esm.CellRef activatorRef);
    }

    /** Trap-fire delivery to the activator target (actiontrap.cpp:28-33 @ f4bec41); null = trap clears undelivered. */
    public TrapFireSink trapFireSink;
    /** Beyond-range player self trap sink (actiontrap.cpp:20-27 @ f4bec41); same shape as trapFireSink. */
    public TrapFireSink trapSelfFireSink;
    /** App-supplied gate sound sink (decision + ref); fired on every arm whose Decision carries a sound (door.cpp/container.cpp @ f4bec41). */
    public java.util.function.BiConsumer<io.github.jvmmw.actor.LockTrapGate.Decision, io.github.jvmmw.esm.CellRef> soundSink;
    /** App-supplied door sound sink (sound id + ref); fired at activation before the swing/teleport (door.cpp:112-113,197,213-228 @ f4bec41 via action.cpp:29-58). Null = silent. */
    public java.util.function.BiConsumer<String, io.github.jvmmw.esm.CellRef> doorSoundSink;
    /** App-supplied positional combat sound sink (resolved play); receives NPC swing/hit/block plays from the mannequin (soundmanagerimp.cpp:518-570 @ f4bec41). Null = silent. */
    public java.util.function.Consumer<io.github.jvmmw.esm.CombatSoundRules.PositionalPlay> positionalCombatSoundSink;
    /** App-supplied keyed loop sink (WolfRun); receives loop wants incl. stops. Null = silent. */
    public java.util.function.Consumer<NpcMannequin.LoopPlay> loopSoundSink;
    /** App-supplied bolt hit-sound sink (GL hit point + slot effects); null = silent. */
    public ProjectilePool.ImpactSoundSink boltHitSoundSink;
    /** App-supplied werewolf flag for the bed-activation decision (activator.cpp:118-129, mechanicsmanagerimp.cpp:939-943 @ f4bec41). Null = not a werewolf. */
    public java.util.function.BooleanSupplier bedPlayerWerewolf;
    /** App-supplied enemies-nearby flag for the bed decision (mechanicsmanagerimp.cpp:945-949 @ f4bec41). Null = none nearby. */
    public java.util.function.BooleanSupplier bedEnemiesNearby;
    /** App-supplied player faction rank by faction id for owned-bed gating (mechanicsmanagerimp.cpp:95-103 @ f4bec41); null result = not a member. Null = unknown. */
    public java.util.function.Function<String, Integer> bedFactionRank;
    /** App-supplied global-variable-set test for owned-bed gating (mechanicsmanagerimp.cpp:105-110 @ f4bec41). Null = no global set. */
    public java.util.function.Predicate<String> bedGlobalSet;
    private BedActivation.Decision lastBedSleep;
    private ContainerOpen.Placed lastOpenedContainer;

    /** The container opened by the last activation, or null. Clears on read. */
    public ContainerOpen.Placed consumeOpenedContainer() {
        ContainerOpen.Placed opened = lastOpenedContainer;
        lastOpenedContainer = null;
        return opened;
    }

    /**
     * Batch BE W1 cell-load container respawn pass over this
     * cell's placed containers ({@link ContainerOpen#runRespawnPass}).
     *
     * <p>Integrator seam (JvmMwApp supplies; this builder holds no
     * calendar/GMST/state inputs of its own): call once per cell
     * load after placement finishes. {@code state} is the app's
     * Batch BA {@code CellRespawnState} (seeded at snapshot
     * apply); {@code cellKey} is that cell's key as seeded;
     * {@code nowHour}/{@code nowDay} are
     * {@code calendar.getGameHour()} / {@code calendar.getDaysPassed()};
     * {@code monthsToRespawn} is
     * {@code (int) gmstFloatOr("iMonthsToRespawn", 4)};
     * {@code resolver}/{@code maxChargeOf} are the loot-open fill
     * pair ({@code id -> barterObject(id)}, {@code playerMaxCharge()}),
     * so a reset refills exactly as the first open did. Null
     * state/cellKey or a not-due cell resets and stamps nothing.
     */
    public int runContainerRespawnPass(io.github.jvmmw.save.CellRespawnState state, String cellKey,
                                       float nowHour, int nowDay, int monthsToRespawn,
                                       java.util.function.Function<String, EsmObject> resolver,
                                       ContainerStore.EnchantChargeOf maxChargeOf) {
        return ContainerOpen.runRespawnPass(containers.containers, state, cellKey,
            nowHour, nowDay, monthsToRespawn, resolver, maxChargeOf);
    }

    /**
     * Slice A (Batch BP finding) cell-load actor respawn pass over
     * this cell's live actors ({@link #runActorRespawnPassOver}).
     * The ungated sibling of {@link #runContainerRespawnPass}:
     * upstream runs the creature/NPC passes on every
     * {@code CellStore::respawn} call, outside the
     * {@code iMonthsToRespawn} gate that wraps only containers
     * ({@code cellstore.cpp:1225-1254} @ f4bec41), so this seam
     * takes <em>no</em> cell state and <em>no</em> months count --
     * nothing here may read {@code CellRespawnState.isDue}.
     *
     * <p>Integrator seam (JvmMwApp supplies; this builder holds no
     * clock/GMST inputs of its own): call once per cell load next
     * to {@link #runContainerRespawnPass}, after placement.
     * {@code nowHour}/{@code nowDay} are
     * {@code calendar.getGameHour()} / {@code calendar.getDaysPassed()};
     * {@code fCorpseRespawnDelay}/{@code fCorpseClearDelay} are
     * {@code gmstFloatOr("fCorpseRespawnDelay", 72)} /
     * {@code gmstFloatOr("fCorpseClearDelay", 72)} (vanilla 72h,
     * {@code defaultgmsts.cpp:1666-1667} @ f4bec41);
     * Death stamps come first from the actor itself
     * ({@code NpcActor.timeOfDeath}, stamped by
     * {@code NpcMannequin.kill} from the clock wired through
     * {@link #setDeathStampSupplier}); {@code timeOfDeathOf} is the
     * fallback for refs whose actor carries no stamp (e.g.
     * integrator-restored stamps) and may be null when every actor
     * stamps itself. An actor with no stamp from either source
     * decides {@code NONE}. Persistence reads the record-header
     * {@code FLAG_Persistent} ({@code recordFlags},
     * {@code npc.cpp:431-435} / {@code creature.cpp:615-619} @
     * f4bec41) carried since the record-flag plumbing slice.
     */
    public int runActorRespawnPass(float nowHour, int nowDay,
                                   float fCorpseRespawnDelay, float fCorpseClearDelay,
                                   java.util.function.Function<io.github.jvmmw.esm.CellRef,
                                       io.github.jvmmw.save.CellRespawnState.Stamp> timeOfDeathOf) {
        return runActorRespawnPass(nowHour, nowDay, fCorpseRespawnDelay, fCorpseClearDelay,
            timeOfDeathOf, null);
    }

    /**
     * Slice B completion: {@link #runActorRespawnPass(float, int,
     * float, float, java.util.function.Function)} plus the
     * {@code onRespawnReset} hook. Feeds the builder's loaded
     * cell and leveled-roll rng to the core, so a respawn also
     * re-seeds the NPC inventory store from the template
     * ({@code NpcMannequin.reseedActorStoreForRespawn}) and
     * resets the pose to the ref origin; both halves run on the
     * hook-less form above as well. {@code onRespawnReset} is the
     * app-side script eviction (upstream container-script
     * removal, {@code creature.cpp:864} / {@code npc.cpp:1365}
     * @ f4bec41): see the nine-argument core doc for the exact
     * JvmMwApp wiring. Null reads as the hook-less form.
     */
    public int runActorRespawnPass(float nowHour, int nowDay,
                                   float fCorpseRespawnDelay, float fCorpseClearDelay,
                                   java.util.function.Function<io.github.jvmmw.esm.CellRef,
                                       io.github.jvmmw.save.CellRespawnState.Stamp> timeOfDeathOf,
                                   java.util.function.Consumer<io.github.jvmmw.esm.CellRef> onRespawnReset) {
        return runActorRespawnPassOver(mannequin.actors(), nowHour, nowDay,
            fCorpseRespawnDelay, fCorpseClearDelay, timeOfDeathOf, null, onRespawnReset,
            cell, levcRng != null ? levcRng : new Random(),
            levListRemainders == null ? null
                : ref -> io.github.jvmmw.save.CellStateRemainderSection.spawnPendingFor(
                    levListRemainders, levListCellKey, ref.takeKey()));
    }

    /** Pure core of {@link #runActorRespawnPass}; see its doc for the seam. */
    static int runActorRespawnPassOver(List<NpcMannequin.NpcActor> actors,
                                       float nowHour, int nowDay,
                                       float fCorpseRespawnDelay, float fCorpseClearDelay,
                                       java.util.function.Function<io.github.jvmmw.esm.CellRef,
                                           io.github.jvmmw.save.CellRespawnState.Stamp> timeOfDeathOf) {
        return runActorRespawnPassOver(actors, nowHour, nowDay,
            fCorpseRespawnDelay, fCorpseClearDelay, timeOfDeathOf, null, null, null, null, null);
    }

    /**
     * Slice B: {@link #runActorRespawnPassOver} plus the two
     * upstream branches its seam cannot feed yet.
     *
     * <p>Leveled spawns (no extra input): an actor whose ref
     * names a leveled list while its record is the concrete
     * creature ({@code ActorRespawnRules.isLevListSpawned}, the
     * fused {@code placeLevc} shape) takes the marker decision
     * instead of the actor decision -- upstream runs both, but
     * the marker's fresh spawn replaces the creature outright
     * ({@code creaturelevlist.cpp:119-121} @ f4bec41 deletes the
     * previous spawn first), and its delay never fires after
     * the actor branch's, so one fate suffices here. A due
     * spawn leaves the live list with the ref <em>not</em>
     * deleted (the marker persists upstream); the fresh pick
     * itself is placement's -- the next {@code placeLevc} for
     * the marker, still landing on the remembered pick until
     * placement evicts it (no eviction surface exists).
     *
     * <p>Integrator seam (JvmMwApp supplies; nulls read exactly
     * as the six-argument form): {@code movedHereFrmrs} is the
     * set of {@code frmr} values whose {@code MVRF} tags target
     * this cell ({@code MovedRefBodies.forRefInCell} appearances
     * that {@code appearsLive()}, via {@code refIndex}; matching
     * is {@code frmr} only, the {@code movedTargetForRef}
     * convention, as {@code CellRef} carries no content file).
     * Supplying it routes those actors to clear-only --
     * upstream's target loop ({@code cellstore.cpp:1255-1277}
     * @ f4bec41) assumes the origin loop already respawned them
     * via {@code getCurrentPtr}; Java's single-cell pass has no
     * origin loop over a moved-in actor, so leave it null until
     * origin coverage exists (the full decision on a moved-in
     * actor is that origin loop's net effect). {@code
     * onRespawnReset} is the script half with no builder
     * surface -- container-script removal and the window hook
     * ({@code creature.cpp:864-865} / {@code npc.cpp:1365-1366}
     * @ f4bec41; {@code World::removeContainerScripts},
     * worldimp.cpp:740-756 @ f4bec41, evicts the local scripts
     * of the items inside the ref's container store). The
     * inventory re-seed and the pose reset are builder-side in
     * the nine-argument core below ({@code cell}/{@code rng}
     * params; the six/seven-argument forms pass no cell and
     * skip the re-seed -- the pose still resets). A throwing
     * hook is contained per actor.
     *
     * <p>Integrator seam (JvmMwApp supplies; the hook overload
     * {@link #runActorRespawnPass(float, int, float, float,
     * java.util.function.Function,
     * java.util.function.Consumer)}): verbatim hookup in
     * {@code runRespawnPassForLoadedCell} --
     * {@code ref -> { if (mwHost != null) mwHost.forgetRef(ref, mwCellKey()); }}
     * as {@code onRespawnReset} ({@code MwScriptHost.forgetRef(Object,
     * String)}, MwScriptHost.java:562-566; {@code mwHost} is the
     * app's {@code MwScriptHost} field, null until
     * {@code initMwScriptHost}, {@code mwCellKey()} the app's
     * current-cell key). Upstream additionally evicts each
     * contained item's local script (worldimp.cpp:746-754);
     * Java item units inside the actor store are not retained
     * as CellRefs, so the actor-ref forget is the wired
     * equivalent until item-ref retention exists.
     */
    static int runActorRespawnPassOver(List<NpcMannequin.NpcActor> actors,
                                       float nowHour, int nowDay,
                                       float fCorpseRespawnDelay, float fCorpseClearDelay,
                                       java.util.function.Function<io.github.jvmmw.esm.CellRef,
                                           io.github.jvmmw.save.CellRespawnState.Stamp> timeOfDeathOf,
                                       Set<Integer> movedHereFrmrs,
                                       java.util.function.Consumer<io.github.jvmmw.esm.CellRef> onRespawnReset) {
        return runActorRespawnPassOver(actors, nowHour, nowDay,
            fCorpseRespawnDelay, fCorpseClearDelay, timeOfDeathOf,
            movedHereFrmrs, onRespawnReset, null, null, null);
    }

    /**
     * Nine-argument core: the seven-argument form plus
     * {@code cell}/{@code rng} for the builder-side halves of
     * upstream's custom-data drop. On RESPAWN the pass resets
     * the pose to the ref origin ({@link #resetActorPoseToOrigin},
     * {@code creature.cpp:868-872} / {@code npc.cpp:1369-1373}
     * @ f4bec41) and, when {@code cell} is non-null, re-seeds
     * the NPC inventory store from the template
     * ({@code NpcMannequin.reseedActorStoreForRespawn},
     * {@code creature.cpp:866} / {@code npc.cpp:1367} custom-data
     * drop; {@code rng} rolls leveled template entries, null
     * reads a fresh {@code Random} inside the re-seed).
     */
    static int runActorRespawnPassOver(List<NpcMannequin.NpcActor> actors,
                                       float nowHour, int nowDay,
                                       float fCorpseRespawnDelay, float fCorpseClearDelay,
                                       java.util.function.Function<io.github.jvmmw.esm.CellRef,
                                           io.github.jvmmw.save.CellRespawnState.Stamp> timeOfDeathOf,
                                       Set<Integer> movedHereFrmrs,
                                       java.util.function.Consumer<io.github.jvmmw.esm.CellRef> onRespawnReset,
                                       EsmFile.LoadedCell cell, Random rng) {
        return runActorRespawnPassOver(actors, nowHour, nowDay,
            fCorpseRespawnDelay, fCorpseClearDelay, timeOfDeathOf,
            movedHereFrmrs, onRespawnReset, cell, rng, null);
    }

    /**
     * Ten-argument core: the nine-argument form plus
     * {@code spawnPendingOf} (Batch BT: saved SPAW/RESP feeding
     * {@code decideLevList}'s mSpawn arm; null reads
     * not-pending, the pre-BT behavior).
     */
    static int runActorRespawnPassOver(List<NpcMannequin.NpcActor> actors,
                                       float nowHour, int nowDay,
                                       float fCorpseRespawnDelay, float fCorpseClearDelay,
                                       java.util.function.Function<io.github.jvmmw.esm.CellRef,
                                           io.github.jvmmw.save.CellRespawnState.Stamp> timeOfDeathOf,
                                       Set<Integer> movedHereFrmrs,
                                       java.util.function.Consumer<io.github.jvmmw.esm.CellRef> onRespawnReset,
                                       EsmFile.LoadedCell cell, Random rng,
                                       java.util.function.Predicate<io.github.jvmmw.esm.CellRef>
                                           spawnPendingOf) {
        if (actors == null) {
            return 0;
        }
        int changed = 0;
        List<NpcMannequin.NpcActor> leaving = null;
        for (NpcMannequin.NpcActor actor : actors) {
            if (actor == null || actor.cellRef == null || actor.cellRef.deleted) {
                continue;
            }
            // Kill-time stamp on the actor wins; the ref supplier is
            // only the fallback for unstamped actors (null supplier
            // with stamped actors still respawns/clears).
            io.github.jvmmw.save.CellRespawnState.Stamp death = actor.timeOfDeath != null
                ? actor.timeOfDeath
                : (timeOfDeathOf == null ? null : timeOfDeathOf.apply(actor.cellRef));
            boolean dead = actor.dead || (actor.vitals != null && actor.vitals.dead());
            // Leveled spawn: the marker branch replaces the
            // actor branch (see overload doc). Its count-0 case
            // decides on no clock, so an absent stamp still
            // routes here; a NaN hour reads not-due below.
            if (actor.creature && io.github.jvmmw.save.ActorRespawnRules.isLevListSpawned(
                    actor.creaRecord, actor.cellRef.refId)) {
                if (io.github.jvmmw.save.ActorRespawnRules.decideLevList(
                        spawnPendingOf != null && spawnPendingOf.test(actor.cellRef), true,
                        actor.cellRef.count, dead,
                        death == null ? Float.NaN : death.hour(),
                        death == null ? 0 : death.day(),
                        nowHour, nowDay, fCorpseRespawnDelay, fCorpseClearDelay)
                        == io.github.jvmmw.save.ActorRespawnRules.LevListDecision.SPAWN) {
                    if (leaving == null) {
                        leaving = new ArrayList<>();
                    }
                    leaving.add(actor);
                    changed++;
                }
                continue;
            }
            if (death == null) {
                continue;
            }
            boolean flagged = actor.creature
                ? io.github.jvmmw.save.ActorRespawnRules.isCreatureRespawnFlagged(actor.creaRecord)
                : io.github.jvmmw.save.ActorRespawnRules.isNpcRespawnFlagged(actor.npcRecord);
            boolean persistent = actor.creature
                ? io.github.jvmmw.save.ActorRespawnRules.isCreaturePersistent(actor.creaRecord)
                : io.github.jvmmw.save.ActorRespawnRules.isNpcPersistent(actor.npcRecord);
            // Java plays the death clip one-shot with no completion
            // flag, so dead reads finished (the same equivalence as
            // NpcMannequin.actorDeathAnimFinishedByRefId).
            boolean animFinished = actor.dead;
            if (movedHereFrmrs != null && movedHereFrmrs.contains(actor.cellRef.frmr)) {
                if (io.github.jvmmw.save.ActorRespawnRules.decideMovedHere(persistent, dead,
                        animFinished, death.hour(), death.day(), nowHour, nowDay,
                        fCorpseClearDelay)
                        == io.github.jvmmw.save.ActorRespawnRules.Decision.CLEAR_CORPSE) {
                    actor.cellRef.deleted = true;
                    if (leaving == null) {
                        leaving = new ArrayList<>();
                    }
                    leaving.add(actor);
                    changed++;
                }
                continue;
            }
            io.github.jvmmw.save.ActorRespawnRules.Decision decision =
                io.github.jvmmw.save.ActorRespawnRules.decide(flagged, persistent, true,
                    actor.cellRef.count, dead, animFinished,
                    death.hour(), death.day(), nowHour, nowDay,
                    fCorpseRespawnDelay, fCorpseClearDelay);
            switch (decision) {
                case RESPAWN -> {
                    // Upstream reset (creature.cpp:856-872 /
                    // npc.cpp:1357-1373 @ f4bec41): count 0 -> 1,
                    // custom data discarded, back to the origin
                    // pose. Java surface here: the dead flag, the
                    // vitals pools, the lazy corpse holder, the
                    // stats pools re-based from the record, live
                    // effects lapsed, the pose reset to the ref
                    // origin, and the NPC inventory re-seed (all
                    // ride the discarded custom data upstream).
                    // Script eviction has no builder surface --
                    // see the reset hook in the overload doc.
                    if (actor.cellRef.count == 0) {
                        actor.cellRef.count = 1;
                    }
                    actor.dead = false;
                    actor.timeOfDeath = null;
                    if (actor.vitals != null) {
                        actor.vitals.restore();
                    }
                    resetActorStatsFromRecord(actor);
                    if (actor.effects != null) {
                        actor.effects.clear();
                    }
                    resetActorPoseToOrigin(actor);
                    if (cell != null) {
                        NpcMannequin.reseedActorStoreForRespawn(actor, cell, rng);
                    }
                    if (onRespawnReset != null) {
                        try {
                            onRespawnReset.accept(actor.cellRef);
                        } catch (RuntimeException hookFailed) {
                            // Contained per actor, as the
                            // MovedRefBodies resolver seam: one bad
                            // hook must not abort the pass.
                        }
                    }
                    actor.corpse = null;
                    changed++;
                }
                case CLEAR_CORPSE -> {
                    // clearCorpse deletes the object
                    // (cellstore.cpp:1155 @ f4bec41): the ref reads
                    // deleted and the live actor leaves the list.
                    actor.cellRef.deleted = true;
                    if (leaving == null) {
                        leaving = new ArrayList<>();
                    }
                    leaving.add(actor);
                    changed++;
                }
                default -> {
                }
            }
        }
        if (leaving != null) {
            actors.removeAll(leaving);
        }
        return changed;
    }

    /**
     * The stats half of upstream's custom-data drop
     * ({@code setCustomData(nullptr)}, {@code creature.cpp:866}
     * / {@code npc.cpp:1367} @ f4bec41; fresh stats re-derive
     * from the record on next access): every attribute/skill
     * pool re-bases to its record value with damage and modifier
     * cleared, skill progress zeroed. In place, so holders of
     * the pools object keep their reference; a missing record
     * or pools object leaves the actor untouched.
     */
    private static void resetActorStatsFromRecord(NpcMannequin.NpcActor actor) {
        if (actor.stats == null) {
            return;
        }
        io.github.jvmmw.actor.ActorStats fresh = actor.creature
            ? (actor.creaRecord == null ? null
                : io.github.jvmmw.actor.ActorStats.fromCreature(actor.creaRecord))
            : (actor.npcRecord == null ? null
                : io.github.jvmmw.actor.ActorStats.fromNpc(actor.npcRecord));
        if (fresh == null) {
            return;
        }
        for (int i = 0; i < actor.stats.attributes.length && i < fresh.attributes.length; i++) {
            actor.stats.attributes[i].setBase(fresh.attributes[i].getBase(), true);
        }
        for (int i = 0; i < actor.stats.skills.length && i < fresh.skills.length; i++) {
            actor.stats.skills[i].setBase(fresh.skills[i].getBase(), true);
            actor.stats.skills[i].setProgress(0f);
        }
    }

    /**
     * The pose half of upstream's custom-data drop: move/rotate
     * back to the CellRef placement ({@code creature.cpp:868-872}
     * / {@code npc.cpp:1369-1373} @ f4bec41: {@code moveObject} to
     * the origin cell at {@code getPosition()}, {@code rotateObject}
     * to the placement rotation). Java's never-mutated placement
     * is {@code CellRef.startPos}/{@code startRot} (snapshotted at
     * DATA load, EsmFile.java:3459-3462; live {@code pos}/{@code rot}
     * move under scripts). Restores {@code tesPos}/{@code yaw}
     * (the mannequin's live pose), the wander center
     * ({@code spawnX/Y/Z}, set from the same placement at build),
     * the ref's live {@code pos}/{@code rot}, and the placed
     * node's local; clears movement state and re-copies the
     * record package stack with its timer re-armed (mirrors
     * {@code NpcMannequin.beginWander}/{@code armPackageTimer}/
     * {@code copyPackages}, which are mannequin-private). The
     * pathgrid graph is left stale: mannequin updates rebuild
     * it from {@code tesPos} when a walk actually starts.
     */
    private static void resetActorPoseToOrigin(NpcMannequin.NpcActor actor) {
        io.github.jvmmw.esm.CellRef ref = actor.cellRef;
        actor.tesPos[0] = ref.startPos[0];
        actor.tesPos[1] = ref.startPos[1];
        actor.tesPos[2] = ref.startPos[2];
        actor.spawnX = ref.startPos[0];
        actor.spawnY = ref.startPos[1];
        actor.spawnZ = ref.startPos[2];
        actor.yaw = ref.startRot[2];
        ref.pos[0] = ref.startPos[0];
        ref.pos[1] = ref.startPos[1];
        ref.pos[2] = ref.startPos[2];
        ref.rot[2] = ref.startRot[2];
        if (actor.placed != null) {
            EsmTransforms.setActorLocal(actor.placed.local, actor.tesPos, actor.yaw,
                actor.sx, actor.sy, actor.sz);
        }
        actor.walking = false;
        actor.moving = false;
        actor.travelWalk = false;
        actor.travelSettled = false;
        actor.followHeld = false;
        actor.escortTight = false;
        actor.escortWait = false;
        actor.escortHeld = false;
        actor.activateHeld = false;
        actor.waypoints.clear();
        java.util.List<io.github.jvmmw.esm.AiPackage> source = actor.creature
            ? (actor.creaRecord == null ? null : actor.creaRecord.packages)
            : (actor.npcRecord == null ? null : actor.npcRecord.packages);
        if (source != null) {
            actor.packages.clear();
            for (io.github.jvmmw.esm.AiPackage pack : source) {
                actor.packages.add(pack.copy());
            }
        }
        actor.badIdles = 0;
        actor.specialIdle = false;
        actor.idleChosen = false;
        actor.hoursLeft = 0f;
        actor.wanderDistance = 0;
        if (!actor.packages.isEmpty()) {
            io.github.jvmmw.esm.AiPackage front = actor.packages.get(0);
            if (front.kind == io.github.jvmmw.esm.AiPackage.Kind.WANDER) {
                actor.wanderDistance = front.distance;
                actor.hoursLeft = front.duration;
            } else if (front.kind == io.github.jvmmw.esm.AiPackage.Kind.FOLLOW
                    || front.kind == io.github.jvmmw.esm.AiPackage.Kind.ESCORT) {
                actor.hoursLeft = front.duration;
            }
        }
    }

    /**
     * Batch BF W1: append this cell's synthesized spawned refs to
     * {@code target.refs} so the placement loop in {@link #step}
     * (stage 1: {@code cell.refs.get(refIndex)} dispatched to
     * {@link #place}) places them exactly like ESM refs. Bodies come
     * from {@code SpawnedRefBodies} over the Batch AV/BB remainders;
     * this method only joins them to the placed list.
     *
     * <p>Integrator seam (JvmMwApp supplies; this builder holds no
     * save state of its own): call at the cell-load seeding sites,
     * alongside {@code applyPlacedDisabledByCell} and the AW
     * {@code cstaKey} suppression block -- after the LoadedCell is
     * in hand but BEFORE {@link #begin}/{@link #build} (or, at the
     * latest, before the first {@link #step} call reaches the
     * appended indices; refs appended after the loop has passed
     * them are never placed). {@code remainders} is the snapshot's
     * {@code cellRemainders()}; {@code cellKey} is that cell's key
     * as seeded there ({@code "I:"+name} interior,
     * {@code "E:"+gridX+","+gridY} exterior -- the loaded center
     * cell's key, while the ref's own tile is resolved from its
     * start pose);
     * {@code resolvable} is
     * {@code SpawnedRefBodies.presenceIn(cell.objects, cell.npcs,
     * cell.creatures, cell.levc)}, so an unresolvable refId skips fail-open
     * exactly as upstream drops it. Returns how many refs appended.
     *
     * <p>Interior loads have no tiles: {@link #tileParentForRef}
     * returns the building root, {@code LoadedCell.refActiveMask}
     * reads every ref active, and the kept-tile/far dispatch in
     * {@link #step} never engages, so an appended ref places
     * identically to an ESM ref (unchanged by Batch BH W1).
     * Exterior loads (Batch BH W1): an appended ref's index sits
     * past every tile-owned range, so it is parented by its
     * start-pose tile instead -- {@link #tileParentForRef} resolves
     * the owner tile via {@code LoadedCell.ownerTileForAppendedRef}
     * and returns that tile's node (an active owner places fully
     * via {@link #place}; a far owner keeps the current far
     * behavior, routing to the visual-only {@link #placeFarStat}
     * under its own far tile), and {@code refActiveMask} reads it
     * active exactly when the owner tile is active. A kept owner
     * tile skips it in {@code step} exactly like its ESM refs (the
     * transferred subtree already carries it when the previous
     * load appended it too). An exterior ref whose start grid no
     * loaded tile covers (outside the built grid, or a tile-less
     * exterior cell) never appends here -- fail-open absent, as
     * before. Upstream has no appended-ref index-range concept
     * (a moved ref joins the target store's merged list by
     * pointer, {@code updateMergedRefs}, cellstore.cpp:576-583
     * @ f4bec41); this parenting is Java-side correctness, not
     * upstream parity. A deleted-referenced spawned duplicate
     * never appends: the tag-level AW check below uses the
     * DATA-pose takeKey both tags carry, so it holds in either
     * suppression call order and under a {@code POS_} override
     * (which moves the synthesized ref's start-pose key off the
     * tag key). Null remainders/resolver, an uncovered exterior
     * ref, or no tags for the cell appends nothing and mutates
     * nothing -- placement stays byte-identical.
     */
    public int appendSpawnedRefs(EsmFile.LoadedCell target,
                                 io.github.jvmmw.save.CellStateRemainders remainders, String cellKey,
                                 java.util.function.Predicate<String> resolvable) {
        return appendSpawnedRefsTo(target, remainders, cellKey, resolvable);
    }

    /** Pure core of {@link #appendSpawnedRefs}; see its doc for the seam. */
    static int appendSpawnedRefsTo(EsmFile.LoadedCell target,
                                   io.github.jvmmw.save.CellStateRemainders remainders, String cellKey,
                                   java.util.function.Predicate<String> resolvable) {
        if (target == null || remainders == null || resolvable == null) {
            return 0;
        }
        List<io.github.jvmmw.save.CellStateRemainders.SpawnedRef> tags = new ArrayList<>();
        for (io.github.jvmmw.save.CellStateRemainders.SpawnedRef tag :
                io.github.jvmmw.save.CellStateRemainderSection.spawnedFor(remainders, cellKey)) {
            if (!io.github.jvmmw.save.CellStateRemainderSection.shouldSuppress(
                    remainders, cellKey, tag.takeKey())) {
                tags.add(tag);
            }
        }
        io.github.jvmmw.save.SpawnedRefBodies.Synthesis synthesis =
            io.github.jvmmw.save.SpawnedRefBodies.synthesizeAll(tags, resolvable);
        int appended = 0;
        for (io.github.jvmmw.save.SpawnedRefBodies.Synthesized body : synthesis.refs()) {
            CellRef ref = body.ref();
            if (hasRefWithKey(target, ref.takeKey())) {
                continue;
            }
            // Batch BH W1: exterior refs append only when a loaded
            // tile covers their start grid (active owners place
            // fully, far owners keep far visual-only routing);
            // uncovered refs stay absent, byte-identical to the
            // interior-gated form. Interior refs append unchanged.
            if (!target.interior && target.ownerTileForAppendedRef(ref) == null) {
                continue;
            }
            target.refs.add(ref);
            appended++;
        }
        return appended;
    }

    private static boolean hasRefWithKey(EsmFile.LoadedCell target, String takeKey) {
        for (CellRef existing : target.refs) {
            if (existing != null && existing.takeKey().equals(takeKey)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Slice C: append this cell's moved-in refs to {@code target.refs}
     * so the placement loop places them exactly like ESM refs. The
     * moved analogue of {@link #appendSpawnedRefs}: bodies come from
     * {@code MovedRefBodies.forRefInCell} (retained source body, or
     * the ESM source placement through {@code resolver}), each
     * descriptor materialized by {@code Appearance.toRef}.
     *
     * <p>Skips, mirroring upstream's tag handling
     * ({@code cellstore.cpp:1089-1131} @ f4bec41): self-move tags
     * (:1123-1128, {@code appearsLive} false), deleted bodies
     * ({@code bodyDeleted}), still-ESM-owed descriptors (resolver
     * miss/throw, or a null resolver), and unresolvable refIds
     * ({@code toRef} empty, :1102-1108). A descriptor whose
     * synthesized takeKey already sits in the list never appends
     * twice (re-load idempotence, as spawned). Exterior refs append
     * only when a loaded tile covers their start grid -- the same
     * {@code ownerTileForAppendedRef} gate as
     * {@link #appendSpawnedRefsTo} -- so an uncovered moved ref
     * stays absent instead of parenting to the building root; the
     * integrator's previous direct-append loop had no such gate.
     * Null target/remainders/resolvable appends nothing and mutates
     * nothing; a null {@code resolver} leaves every descriptor
     * ESM-owed and appends only retained-body ones.
     *
     * <p>Integrator seam (replaces the direct-append loop in
     * {@code JvmMwApp.appendConvertedCellRefs}):
     * {@code builder.appendMovedRefs(loadedCell, remainders, key,
     * SpawnedRefBodies.presenceIn(loadedCell.objects,
     * loadedCell.npcs, loadedCell.creatures, loadedCell.levc),
     * resolver)} at the same cell-load seeding sites as
     * {@link #appendSpawnedRefs}, before {@link #begin}. Returns how
     * many refs appended.
     */
    public int appendMovedRefs(EsmFile.LoadedCell target,
                               io.github.jvmmw.save.CellStateRemainders remainders, String cellKey,
                               java.util.function.Predicate<String> resolvable,
                               io.github.jvmmw.save.MovedRefBodies.EsmResolver resolver) {
        return appendMovedRefsTo(target, remainders, cellKey, resolvable, resolver);
    }

    /** Pure core of {@link #appendMovedRefs}; see its doc for the seam. */
    static int appendMovedRefsTo(EsmFile.LoadedCell target,
                                 io.github.jvmmw.save.CellStateRemainders remainders, String cellKey,
                                 java.util.function.Predicate<String> resolvable,
                                 io.github.jvmmw.save.MovedRefBodies.EsmResolver resolver) {
        if (target == null || remainders == null || resolvable == null) {
            return 0;
        }
        int appended = 0;
        for (io.github.jvmmw.save.MovedRefBodies.Appearance appearance :
                io.github.jvmmw.save.MovedRefBodies.forRefInCell(cellKey, remainders, resolver)) {
            if (!appearance.appearsLive() || appearance.needsEsmResolution()) {
                continue;
            }
            java.util.Optional<CellRef> moved = appearance.toRef(resolvable);
            if (moved.isEmpty()) {
                continue;
            }
            CellRef ref = moved.get();
            if (hasRefWithKey(target, ref.takeKey())) {
                continue;
            }
            if (!target.interior && target.ownerTileForAppendedRef(ref) == null) {
                continue;
            }
            target.refs.add(ref);
            appended++;
        }
        return appended;
    }

    /**
     * Slice C: apply this cell's CSTA deleted/moved suppression to
     * {@code target.refs} at cell load: {@code CellStateRemainderSection
     * .applySuppression} plus {@code applyMovedSuppression} for
     * {@code cellKey}, returning how many refs flipped
     * false-to-true. Upstream applies the source cell's deleted
     * state and excludes moved-out refs whenever the store loads
     * ({@code cellstore.cpp:768-774, 998-1001} @ f4bec41), not only
     * for the cell loaded when a snapshot applies; the snapshot-apply
     * seeding covers just that one cell, so a cell first entered
     * later (door teleport, exterior walk-in) needs this pass before
     * {@link #begin} or its deleted/moved-out ESM refs place live.
     * Idempotent: already-deleted refs never recount, so calling it
     * alongside the snapshot-apply seeding is safe. Null
     * target/remainders flips nothing.
     *
     * <p>Integrator seam: call at every cell load next to
     * {@code applySavedCellWater}/{@code appendConvertedCellRefs}
     * ({@code JvmMwApp.loadCell}/{@code loadExterior}, before
     * {@code begin}), with the cell's {@code "I:"+name} /
     * {@code "E:"+gridX+","+gridY} key. Suppression sets {@code
     * deleted} on the shared ESM {@link CellRef} objects (loaded
     * cells copy the winner's list but share its refs), so the flags
     * persist across loads of the same cell.
     */
    public int applyCstaSuppression(EsmFile.LoadedCell target,
                                    io.github.jvmmw.save.CellStateRemainders remainders,
                                    String cellKey) {
        return applyCstaSuppressionTo(target, remainders, cellKey);
    }

    /** Pure core of {@link #applyCstaSuppression}; see its doc for the seam. */
    static int applyCstaSuppressionTo(EsmFile.LoadedCell target,
                                      io.github.jvmmw.save.CellStateRemainders remainders,
                                      String cellKey) {
        if (target == null || remainders == null) {
            return 0;
        }
        return io.github.jvmmw.save.CellStateRemainderSection.applySuppression(
                remainders, cellKey, target.refs)
            + io.github.jvmmw.save.CellStateRemainderSection.applyMovedSuppression(
                remainders, cellKey, target.refs);
    }

    /**
     * Restore saved dead state onto this cell's freshly placed
     * actors: for each actor whose {@code cellKey}+takeKey carries
     * a captured dead stamp (the {@code AFLG} Dead bit plus the
     * {@code DTIM} {@code mTimeOfDeath} from its CSTA CreatureStats
     * tail, {@code creaturestats.hpp:55} / {@code creaturestats.cpp:
     * 60-61,101-104 @ f4bec41}), set {@code actor.dead} and stamp
     * {@code actor.timeOfDeath}. A dead row without {@code DTIM}
     * stamps 0/0, the upstream load default
     * ({@code creaturestats.cpp:101-102}); upstream writes a
     * {@code DTIM} sub only for a nonzero stamp
     * ({@code creaturestats.cpp:251-252}), so that case is a death
     * at day 0 hour 0, not a missing stamp. Actors with no row, a
     * null/deleted ref, or a different cell are untouched, so a
     * corpse in a cell the save left unloaded no longer re-places
     * alive when the cell later loads. Returns how many actors a
     * row matched.
     *
     * <p>Integrator seam (JvmMwApp supplies; this builder holds no
     * save state of its own): call once per cell load after
     * placement has created this cell's actors and before
     * {@link #runActorRespawnPass}, at the same cell-load seeding
     * sites as {@link #applyCstaSuppression} ({@code JvmMwApp
     * .loadCell}/{@code loadExterior}), with the snapshot's
     * {@code cellRemainders()} and that cell's {@code "I:"+name} /
     * {@code "E:"+gridX+","+gridY} key. Only then can the actor
     * respawn pass fire on save-loaded corpses: it reads the
     * actor's own stamp first, so restored stamps need no ref
     * supplier. Null remainders/actors restore nothing.
     */
    public int applySavedDeadStamps(io.github.jvmmw.save.CellStateRemainders remainders,
                                     String cellKey) {
        return applySavedDeadStampsOver(mannequin.actors(), remainders, cellKey);
    }

    /** Pure core of {@link #applySavedDeadStamps}; see its doc for the seam. */
    static int applySavedDeadStampsOver(List<NpcMannequin.NpcActor> actors,
                                        io.github.jvmmw.save.CellStateRemainders remainders,
                                        String cellKey) {
        if (actors == null || remainders == null || remainders.deadStamps().isEmpty()) {
            return 0;
        }
        int restored = 0;
        for (NpcMannequin.NpcActor actor : actors) {
            if (actor == null || actor.cellRef == null || actor.cellRef.deleted) {
                continue;
            }
            java.util.Optional<io.github.jvmmw.save.CellStateRemainders.DeadStamp> row =
                io.github.jvmmw.save.CellStateRemainderSection.deadStampFor(
                    remainders, cellKey, actor.cellRef.takeKey());
            if (row.isEmpty()) {
                continue;
            }
            io.github.jvmmw.save.CellStateRemainders.DeadStamp stamp = row.get();
            if (stamp.dead()) {
                actor.dead = true;
            }
            if (stamp.hasTimeOfDeath()) {
                actor.timeOfDeath = new io.github.jvmmw.save.CellRespawnState.Stamp(
                    stamp.timeOfDeathHour(), stamp.timeOfDeathDay());
            } else if (stamp.dead()) {
                actor.timeOfDeath = new io.github.jvmmw.save.CellRespawnState.Stamp(0f, 0);
            }
            restored++;
        }
        return restored;
    }

    /**
     * Batch BU: moved-in dead stamps. A dead actor whose ref
     * moved cells carries its stamp under the SOURCE cell key +
     * DATA-pose takeKey (Batch BT capture), so the BS target-cell
     * lookup above cannot see it. Appearance descriptors
     * ({@link io.github.jvmmw.save.MovedRefBodies#forRefInCell})
     * supply the restored state; actors match by refIndex.
     * Fail-open: nulls/no rows restore nothing.
     */
    public int applyMovedDeadStamps(io.github.jvmmw.save.CellStateRemainders remainders,
                                     String cellKey,
                                     io.github.jvmmw.save.MovedRefBodies.EsmResolver resolver) {
        return applyMovedDeadStampsOver(mannequin.actors(), remainders, cellKey, resolver);
    }

    /** Pure core of {@link #applyMovedDeadStamps}; see its doc for the seam. */
    static int applyMovedDeadStampsOver(List<NpcMannequin.NpcActor> actors,
                                        io.github.jvmmw.save.CellStateRemainders remainders,
                                        String cellKey,
                                        io.github.jvmmw.save.MovedRefBodies.EsmResolver resolver) {
        if (actors == null || remainders == null || remainders.deadStamps().isEmpty()) {
            return 0;
        }
        int restored = 0;
        for (io.github.jvmmw.save.MovedRefBodies.Appearance appearance :
                io.github.jvmmw.save.MovedRefBodies.forRefInCell(cellKey, remainders, resolver)) {
            java.util.Optional<io.github.jvmmw.save.MovedRefBodies.RestoredDeadState> state =
                appearance.restoredDeadState(remainders);
            if (state.isEmpty()) {
                continue;
            }
            for (NpcMannequin.NpcActor actor : actors) {
                if (actor == null || actor.cellRef == null || actor.cellRef.deleted
                        || actor.cellRef.frmr != appearance.refIndex()) {
                    continue;
                }
                if (state.get().dead()) {
                    actor.dead = true;
                }
                if (state.get().timeOfDeath() != null) {
                    actor.timeOfDeath = state.get().timeOfDeath();
                }
                restored++;
            }
        }
        return restored;
    }

    /** The bed sleep decision from the last standard activation, or null. Clears on read. */
    public BedActivation.Decision consumeBedSleep() {
        BedActivation.Decision bed = lastBedSleep;
        lastBedSleep = null;
        return bed;
    }

    private ItemTake.Placed lastOpenedBook;

    /** The book opened by the last scripted activation, or null. Clears on read. */
    public ItemTake.Placed consumeOpenedBook() {
        ItemTake.Placed opened = lastOpenedBook;
        lastOpenedBook = null;
        return opened;
    }

    private String lastTakenItem;
    private ItemUnit lastTakenUnit;

    /** Item id taken off the ground by the last activation, or null. Clears on read (and drops the paired unit). */
    public String consumeTakenItem() {
        String taken = lastTakenItem;
        lastTakenItem = null;
        lastTakenUnit = null;
        return taken;
    }

    /** Unit taken off the ground by the last activation, or null. Clears on read (and drops the paired id). */
    public ItemUnit consumeTakenItemUnit() {
        ItemUnit taken = lastTakenUnit;
        lastTakenUnit = null;
        lastTakenItem = null;
        return taken;
    }
    public final ItemTake items = new ItemTake();
    public final CollisionTris recastTris = new CollisionTris();
    public Set<String> takenKeys = new HashSet<>();
    private final LandMesh landMesh = new LandMesh();
    private final WaterMesh waterMesh = new WaterMesh();
    /** Gate-on only: exterior water attach deferred from {@link #begin} to the first step slice. */
    private boolean waterPending;
    private final PathgridDebug pathgridDebug = new PathgridDebug();
    private final BulletColliderDebug colliderDebug = new BulletColliderDebug();
    private NavmeshDebug navmeshDebug;
    private String navWorld = "";
    private boolean navDebugShown;
    private final ArrayDeque<NavmeshCache.Tile> navPending = new ArrayDeque<>();

    private final NpcMannequin mannequin = new NpcMannequin(TestData.testdataRoot());
    /** Arrows and bolts in flight for this cell; stepped beside the mannequin update. */
    private final ProjectilePool projectiles = new ProjectilePool();
    /** Spell-hit burst pool (batch-next28); stepped and drawn beside the projectiles. */
    private final ParticleBursts bursts = new ParticleBursts();

    /** CPU precipitation occluder for the loaded cell (rebuilt per load). */
    private PrecipOccluder precipOccluder = new PrecipOccluder();

    /** The loaded cell's precipitation occluder (terrain + roof spawn test). */
    public PrecipOccluder precipOccluder() {
        return precipOccluder;
    }

    /** Per-cell cap on ambient emitter players (each owns a small node pool). */
    private static final int MAX_AMBIENT_PLAYERS = 96;

    /** Hit-NIF emitter definitions by statics key (null value: no particle node found). */
    private final Map<String, NifParticleRules.Definition> hitEmitterCache = new HashMap<>();
    private final List<PendingAmbient> ambientPlayers = new ArrayList<>();
    private final List<PendingAmbient> pendingAmbient = new ArrayList<>();
    private final Matrix4 ambientWorld = new Matrix4();
    private final float[] ambientBasis = new float[9];

    /** Player plus its holder node, retained so emission can follow animated placements. */
    private static final class PendingAmbient {
        final NifParticlePlayer player;
        final SceneNode node;

        PendingAmbient(NifParticlePlayer player, SceneNode node) {
            this.player = player;
            this.node = node;
        }
    }

    /** Live particle count for the F3 dump. */
    public int liveParticles() {
        return bursts.liveParticleCount();
    }
    /** App combat rolls handed in before each update; projectile impacts roll from it. */
    private Random shotRng;
    private EsmFile.LoadedCell cell;
    private SceneNode buildingRoot;
    private Map<String, Integer> byRec;
    private int refIndex;
    private int landIndex;
    private int gpu;
    private int colTile;
    private int colObj;
    private boolean colLandDone;
    private boolean bulletLive;
    /** Walk-grid builds must not wipe the live Bullet world until swap. */
    public boolean deferBullet;
    private final Matrix4 worldId = new Matrix4();
    private final AtomicInteger bakeGen = new AtomicInteger();
    private int prepStage;
    private int boundIndex;
    /** Gate-on prep stage 2 lights cursor (see {@link #finishPrepBudget}). */
    private int prepLightIndex;
    private int adoptIndex;
    private boolean bulletRebuilt;
    private volatile boolean navBakeDone;
    private boolean navStarted;
    private final List<BulletWorld.Staged> staged = new ArrayList<>();
    private final List<EsmFile.GridTile> colOrder = new ArrayList<>();
    private boolean finished;
    private Random levcRng;
    private final List<PendingLight> pendingLights = new ArrayList<>();
    private final List<CollisionMesh.Pending> pendingCol = new ArrayList<>();
    /** Live toggle stage 1 (worldimp.cpp:718-738/758-785 @ f4bec41): placed node by ref identity. */
    private final IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
    /** Placed-static instancing master switch (jvmmw.debug.placedInstancing, default on). */
    private static final boolean PLACED_INSTANCING =
        !"0".equals(System.getProperty("jvmmw.debug.placedInstancing", "1"));
    /** Placed-static instanced batches per tile/chunk root; disposed on prune and cell dispose. */
    private final IdentityHashMap<SceneNode, java.util.List<GrassInstancedMesh>> placedBatchesByTile =
        new IdentityHashMap<>();
    /** Tile/chunk roots whose batches were already built (weak keys: streamed-out roots GC away). */
    private final java.util.Set<SceneNode> placedBatchBuilt =
        java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    /** Removed placements by ref identity; stash presence is the disable source of truth. */
    private final IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
    /**
     * Batch-next20 slice 2: refs whose recast chunks a disable
     * actually removed. Stash-enable re-appends exactly for these
     * (consumed on use, so it cannot double-append); cleared in
     * {@link #begin} and transferred in {@link #commitKeptTiles}.
     */
    private final java.util.Set<CellRef> recastRemoved =
        java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    /** Stage 1.5: never-placed refs queued by a live Enable; drained at update() head. */
    private final ArrayDeque<CellRef> pendingLivePlace = new ArrayDeque<>();
    private final Vector3 tmpPos = new Vector3();

    /** Walk swap only: previous builder whose kept tile subtrees move into this one. */
    CellSceneBuilder keepFrom;
    /** Active-to-active transfers: subtrees, registries, actors, bodies, recast. */
    Set<Long> keptTileKeys = Set.of();
    /** Land-only transfers (far-to-far and active/far transitions): superset of keptTileKeys. */
    Set<Long> landKeptTileKeys = Set.of();
    Set<Long> leavingTileKeys = Set.of();
    private final Map<Long, SceneNode> tileNodes = new HashMap<>();
    private final Map<Long, EsmFile.GridTile> tileByKey = new HashMap<>();
    private int placeTileIndex;
    private SceneNode placeParent;
    // Walk-swap spread state (hitchSmooth gate on only; see
    // commitKeptTilesBudgeted / removeLeavingCollisionBudgeted):
    // retained cursors so the swap commit and the leaving-collision
    // removal resume across slices exactly where they yielded.
    // Gate off never touches these.
    private int commitStage;
    private int commitCursor;
    private List<Long> commitTileOrder;
    private List<Long> commitLandOrder;
    private List<CellRef> commitRefOrder;
    private int leaveStage;
    private int leaveCursor;
    private boolean leaveDone;

    public static long gridKeyOf(int gx, int gy) {
        return ((long) gx << 32) ^ (gy & 0xffffffffL);
    }

    private boolean isKept(int gx, int gy) {
        return keepFrom != null && keptTileKeys.contains(gridKeyOf(gx, gy));
    }

    private boolean isKeptLand(int gx, int gy) {
        return keepFrom != null && landKeptTileKeys.contains(gridKeyOf(gx, gy));
    }

    /** Walk swap only. Call before {@link #begin} so kept tiles move in during it. */
    public void keepTilesFrom(CellSceneBuilder old, Set<Long> kept, Set<Long> leaving, Set<Long> landKept) {
        keepFrom = old;
        keptTileKeys = kept;
        leavingTileKeys = leaving;
        landKeptTileKeys = landKept;
        resetWalkSwapSpread();
    }

    private void resetWalkSwapSpread() {
        commitStage = 0;
        commitCursor = 0;
        commitTileOrder = null;
        commitLandOrder = null;
        commitRefOrder = null;
        leaveStage = 0;
        leaveCursor = 0;
        leaveDone = false;
    }

    public SceneNode build(EsmFile.LoadedCell cell) {
        begin(cell);
        while (!step(Long.MAX_VALUE)) {
            // place remaining refs
        }
        return end();
    }

    public void begin(EsmFile.LoadedCell cell) {
        this.cell = cell;
        cellName = cell.name;
        cancelNavmesh();
        navWorld = NavmeshDb.worldspace(cell);
        navmeshDebug = NavmeshDebug.of(navWorld);
        mannequin.setNavWorld(navWorld);
        navPath = 0;
        navPolys = NavmeshCache.polys(navWorld);
        navTiles = NavmeshCache.tiles(navWorld);
        navSource = navTiles > 0 ? "db" : "none";
        placed = skippedUnknown = skippedEmpty = skippedActor = skippedDeleted = skippedNif = skippedDisabled
            = placedStat = placedNpc
            = placedCrea = placedLevc = skippedLevcNone = farStatPlaced = farStatCulled = farChunks = 0;
        farPending.clear();
        farPendingTileKey = Long.MIN_VALUE;
        farPendingNode = null;
        farFlushGroups = null;
        farFlushCursor = 0;
        groundcoverFlushTileKey = Long.MIN_VALUE;
        activePending.clear();
        activeFlushByTile = null;
        activeFlushTileNodes = null;
        activeFlushDone = null;
        activeFlushCursor = 0;
        farRetainedByTile.clear();
        farRetainedByRef.clear();
        pendingFarRebuild.clear();
        groundcoverTileIndex = 0;
        groundcoverRadiusByModel.clear();
        levcRng = new Random();
        log.setLength(0);
        byRec = new TreeMap<>();
        buildingRoot = new SceneNode();
        buildingRoot.name = "cell-root:" + cell.name;
        buildingRoot.local.setToRotation(1, 0, 0, -90);
        projectiles.clear();
        bursts.clear();
        clearAmbientParticles();
        precipOccluder = PrecipOccluder.fromLands(cell.lands.isEmpty()
            ? (cell.land == null ? List.of() : List.of(cell.land)) : cell.lands);
        mannequin.clearPlayerEffects();
        mannequin.pendingShotCount = 0;
        projectiles.attach(buildingRoot);
        projectiles.setBursts(bursts);
        projectiles.setImpactSoundSink((px, py, pz, element, mgefs) -> {
            if (boltHitSoundSink != null) {
                boltHitSoundSink.onImpact(px, py, pz, element, mgefs);
            }
        });
        projectiles.setEmitterResolver(this::hitEmitter);
        mannequin.setParticleBursts(bursts);
        mannequin.setPositionalCombatSoundSink(this::playPositionalCombatSound);
        mannequin.setLoopSoundSink(this::playLoopSound);
        bursts.attach(projectiles.holderNode());
        tileNodes.clear();
        tileByKey.clear();
        placeTileIndex = 0;
        placeParent = buildingRoot;
        resetWalkSwapSpread();
        if (!cell.interior) {
            for (EsmFile.GridTile tile : cell.tiles) {
                SceneNode tileNode = new SceneNode();
                tileNode.name = "tile " + tile.gridX + "," + tile.gridY;
                tileNode.tile = true;
                tileNode.tileGx = tile.gridX;
                tileNode.tileGy = tile.gridY;
                buildingRoot.addChild(tileNode);
                tileNodes.put(gridKeyOf(tile.gridX, tile.gridY), tileNode);
                tileByKey.put(gridKeyOf(tile.gridX, tile.gridY), tile);
            }
        }
        refIndex = 0;
        landIndex = 0;
        gpu = 0;
        colTile = 0;
        colObj = 0;
        colLandDone = false;
        bulletLive = false;
        disposeStaged();
        colOrder.clear();
        finished = false;
        pendingLights.clear();
        doors.clear();
        containers.clear();
        activators.clear();
        items.clear();
        pendingCol.clear();
        nodeByRef.clear();
        disabledStash.clear();
        recastRemoved.clear();
        pendingLivePlace.clear();
        pathgridDebug.dispose();
        colliderDebug.dispose();
        recastTris.clear();
        lighting.lights.clear();
        lighting.resetTime();
        lighting.exterior = !cell.interior;
        System.arraycopy(cell.ambient, 0, lighting.ambient, 0, 3);
        System.arraycopy(cell.sunlight, 0, lighting.sunDiffuse, 0, 3);
        if (cell.interior) {
            lighting.configureFog(cell.fogColor, cell.fogDensity);
        } else {
            lighting.configureFog(cell.fogColor, 0f);
            lighting.ambient[0] = 0.55f;
            lighting.ambient[1] = 0.58f;
            lighting.ambient[2] = 0.62f;
            lighting.sunDiffuse[0] = 1f;
            lighting.sunDiffuse[1] = 0.98f;
            lighting.sunDiffuse[2] = 0.9f;
            buildHorizon(cell);
        }
        if (keepFrom != null && !cell.interior) {
            // Data-only copy, safe if this build later fails and is disposed.
            // Subtree and ownership transfer waits for commitKeptTiles() at the
            // swap, so a failed build cannot hollow the live scene.
            recastTris.copyRetainedFrom(keepFrom.recastTris, keptTileKeys);
        }
        if (!cell.interior) {
            // Batch BJ W1: gate-on defers the water GL upload to the gpu=0
            // head of the first step slice; tile nodes already exist, so
            // root child order and prep-stage visibility are unchanged.
            waterPending = HITCH_SMOOTH;
            if (!HITCH_SMOOTH) {
                waterMesh.attach(buildingRoot, cell.gridX, cell.gridY);
            }
        }
    }

    /** Fill the lighting horizon grid: land heights every 1024 units, far tiles included. */
    private void buildHorizon(EsmFile.LoadedCell cell) {
        if (cell.lands == null || cell.lands.isEmpty()) {
            lighting.horizonHeights = null;
            return;
        }
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (LandRecord land : cell.lands) {
            minX = Math.min(minX, land.gridX);
            minY = Math.min(minY, land.gridY);
            maxX = Math.max(maxX, land.gridX);
            maxY = Math.max(maxY, land.gridY);
        }
        // Land samples are 65x65 at 128 spacing; every 8th sample is 1024 apart,
        // 9 points per tile side with edges shared between neighbors.
        int widthPts = (maxX - minX + 1) * 8 + 1;
        int heightPts = (maxY - minY + 1) * 8 + 1;
        float[] grid = new float[widthPts * heightPts];
        java.util.Arrays.fill(grid, Float.NEGATIVE_INFINITY);
        for (LandRecord land : cell.lands) {
            int baseX = (land.gridX - minX) * 8;
            int baseY = (land.gridY - minY) * 8;
            for (int sy = 0; sy <= 8; sy++) {
                for (int sx = 0; sx <= 8; sx++) {
                    grid[(baseY + sy) * widthPts + baseX + sx] = land.height(sx * 8, sy * 8);
                }
            }
        }
        lighting.horizonHeights = grid;
        lighting.horizonOriginX = minX * (float) LandRecord.CELL_SIZE;
        lighting.horizonOriginY = minY * (float) LandRecord.CELL_SIZE;
        lighting.horizonWidthPts = widthPts;
        lighting.horizonHeightPts = heightPts;
    }

    /**
     * Move kept tile subtrees and their registrations from the previous builder.
     * Called at the swap, after {@link #end}, never inside {@link #begin}: until
     * the build has succeeded the live scene still owns everything below, so a
     * failed build can be disposed without hollowing the visible cell.
     */
    public void commitKeptTiles() {
        if (keepFrom == null || cell == null || cell.interior) {
            return;
        }
        java.util.List<SceneNode> movedChildren = new java.util.ArrayList<>();
        for (Long key : keptTileKeys) {
            SceneNode oldTile = keepFrom.tileNodes.get(key);
            SceneNode mine = tileNodes.get(key);
            if (oldTile == null || mine == null) {
                continue;
            }
            while (!oldTile.children.isEmpty()) {
                SceneNode child = oldTile.children.get(0);
                child.removeFromParent();
                mine.addChild(child);
                movedChildren.add(child);
            }
            // Prep built bounds for the empty shell; rebuild over the moved children.
            mine.rebuildChunkBounds();
        }
        transferKeptChunkOwnership(movedChildren);
        // Land-only transfers: far-to-far and active/far transitions keep just
        // the land node. Everything else in the old tile dies with the old root.
        for (Long key : landKeptTileKeys) {
            if (keptTileKeys.contains(key)) {
                continue;
            }
            SceneNode oldTile = keepFrom.tileNodes.get(key);
            SceneNode mine = tileNodes.get(key);
            if (oldTile == null || mine == null) {
                continue;
            }
            for (SceneNode child : oldTile.children) {
                if (child.name != null && child.name.startsWith("land:")) {
                    child.removeFromParent();
                    mine.addChild(child);
                    mine.rebuildChunkBounds();
                    break;
                }
            }
        }
        moveKept(keepFrom.doors.doors, doors.doors, placed -> placed.node);
        moveKept(keepFrom.containers.containers, containers.containers, placed -> placed.node);
        moveKept(keepFrom.items.items, items.items, placed -> placed.node);
        for (CellLight light : keepFrom.lighting.lights) {
            long key = gridKeyOf(LandRecord.cellGrid(light.pos[0]), LandRecord.cellGrid(-light.pos[2]));
            if (keptTileKeys.contains(key)) {
                lighting.lights.add(light);
            }
        }
        // Kept tiles' collision entries carry forward too: the next swap's
        // leaving-tile removal reads them from this builder. Without this the
        // second swap leaks the bodies of tiles kept through the first.
        Iterator<CollisionMesh.Pending> pit = keepFrom.pendingCol.iterator();
        while (pit.hasNext()) {
            CollisionMesh.Pending pnd = pit.next();
            if (keptTileKeys.contains(gridKeyOf(pnd.gridX, pnd.gridY))) {
                pendingCol.add(pnd);
                pit.remove();
            }
        }
        landMesh.takeTilesFrom(keepFrom.landMesh, landKeptTileKeys);
        mannequin.takeActorsFrom(keepFrom.mannequin, keptTileKeys);
        // Live-toggle maps follow kept tiles by node tileKey, like moveKept:
        // a stashed (disabled) node's placement rides along untouched
        // because it never left its registry-stripped subtree.
        Iterator<Map.Entry<CellRef, SceneNode>> nit = keepFrom.nodeByRef.entrySet().iterator();
        while (nit.hasNext()) {
            Map.Entry<CellRef, SceneNode> e = nit.next();
            if (e.getValue() != null && keptTileKeys.contains(e.getValue().tileKey())) {
                nodeByRef.put(e.getKey(), e.getValue());
                nit.remove();
            }
        }
        Iterator<CellRef> sit = keepFrom.disabledStash.keySet().iterator();
        while (sit.hasNext()) {
            CellRef r = sit.next();
            if (nodeByRef.containsKey(r)) {
                disabledStash.put(r, keepFrom.disabledStash.get(r));
                sit.remove();
            }
        }
        // Batch-next20 slice 2: the recast-removed guard rides along
        // with the stash, so disable -> walk-swap -> enable still
        // re-appends exactly once on the new builder.
        Iterator<CellRef> rit = keepFrom.recastRemoved.iterator();
        while (rit.hasNext()) {
            CellRef r = rit.next();
            if (nodeByRef.containsKey(r)) {
                recastRemoved.add(r);
                rit.remove();
            }
        }
    }

    // Walk-swap spread substages for commitKeptTilesBudgeted, in the
    // legacy commitKeptTiles order.
    private static final int COMMIT_KEPT_TILES = 0;
    private static final int COMMIT_LAND_TILES = 1;
    private static final int COMMIT_DOORS = 2;
    private static final int COMMIT_CONTAINERS = 3;
    private static final int COMMIT_ITEMS = 4;
    private static final int COMMIT_LIGHTS = 5;
    private static final int COMMIT_PENDING_COL = 6;
    private static final int COMMIT_TAKES = 7;
    private static final int COMMIT_ACTORS = 8;
    private static final int COMMIT_NODE_BY_REF = 9;
    private static final int COMMIT_STASH = 10;
    private static final int COMMIT_RECAST_REMOVED = 11;
    private static final int COMMIT_DONE = 12;

    /**
     * Walk-swap spread behind {@code HITCH_SMOOTH}: resumable twin of
     * {@link #commitKeptTiles}. Gate off delegates to the legacy
     * single-shot commit unchanged. Gate on moves kept-tile subtrees,
     * land-only tiles, registries, lights, pending collision, land and
     * actor takes, and the live-toggle maps in the same substage order,
     * yielding between units once {@code budgetNs} elapses from
     * {@code sliceStartNs}; retained cursors resume exactly where the
     * last slice stopped, so the final state matches the legacy commit
     * (per-tile child order, registry order, and map contents). The
     * caller pumps this until it returns true and must not run the
     * legacy commit, {@code update()} on either builder, or old-builder
     * disposal concurrently: mid-flight children sit in the new
     * builder, so root-install timing is the caller's visual decision.
     * Returns true when the commit is fully applied (idempotent after).
     */
    public boolean commitKeptTilesBudgeted(long sliceStartNs, long budgetNs) {
        if (!HITCH_SMOOTH) {
            commitKeptTiles();
            return true;
        }
        if (commitStage == COMMIT_DONE) {
            return true;
        }
        if (keepFrom == null || cell == null || cell.interior) {
            commitStage = COMMIT_DONE;
            return true;
        }
        if (commitTileOrder == null) {
            commitTileOrder = new ArrayList<>(keptTileKeys);
            commitLandOrder = new ArrayList<>(landKeptTileKeys);
        }
        if (commitStage == COMMIT_KEPT_TILES) {
            // Bulk drain per tile, never budgeted mid-tile or
            // mid-stage: the old root keeps rendering until install,
            // so spreading this move across frames empties the live
            // world tile by tile (only water left on screen) while
            // the commit crawls at the play budget. The move itself
            // is pointer work; one bounds rebuild per tile follows.
            java.util.List<SceneNode> movedChildren = new java.util.ArrayList<>();
            for (long key : commitTileOrder) {
                SceneNode oldTile = keepFrom.tileNodes.get(key);
                SceneNode mine = tileNodes.get(key);
                if (oldTile == null || mine == null || oldTile.children.isEmpty()) {
                    continue;
                }
                java.util.List<SceneNode> moving = new java.util.ArrayList<>(oldTile.children);
                oldTile.children.clear();
                for (SceneNode child : moving) {
                    mine.addChild(child);
                }
                movedChildren.addAll(moving);
                mine.rebuildChunkBounds();
            }
            transferKeptChunkOwnership(movedChildren);
            commitStage = COMMIT_LAND_TILES;
            commitCursor = 0;
        }
        if (commitStage == COMMIT_LAND_TILES) {
            while (commitCursor < commitLandOrder.size()) {
                long key = commitLandOrder.get(commitCursor++);
                if (keptTileKeys.contains(key)) {
                    continue;
                }
                SceneNode oldTile = keepFrom.tileNodes.get(key);
                SceneNode mine = tileNodes.get(key);
                if (oldTile == null || mine == null) {
                    continue;
                }
                for (SceneNode child : oldTile.children) {
                    if (child.name != null && child.name.startsWith("land:")) {
                        child.removeFromParent();
                        mine.addChild(child);
                        mine.rebuildChunkBounds();
                        break;
                    }
                }
                // No budget return here either: a half-moved land
                // set leaves the live old root terrain-less for as
                // long as the commit crawls (see kept-tiles note).
            }
            commitStage = COMMIT_DOORS;
            commitCursor = 0;
        }
        if (commitStage == COMMIT_DOORS) {
            if (!moveKeptBudgeted(keepFrom.doors.doors, doors.doors,
                    placed -> placed.node, sliceStartNs, budgetNs)) {
                return false;
            }
            commitStage = COMMIT_CONTAINERS;
        }
        if (commitStage == COMMIT_CONTAINERS) {
            if (!moveKeptBudgeted(keepFrom.containers.containers, containers.containers,
                    placed -> placed.node, sliceStartNs, budgetNs)) {
                return false;
            }
            commitStage = COMMIT_ITEMS;
        }
        if (commitStage == COMMIT_ITEMS) {
            if (!moveKeptBudgeted(keepFrom.items.items, items.items,
                    placed -> placed.node, sliceStartNs, budgetNs)) {
                return false;
            }
            commitStage = COMMIT_LIGHTS;
            commitCursor = 0;
        }
        if (commitStage == COMMIT_LIGHTS) {
            while (commitCursor < keepFrom.lighting.lights.size()) {
                CellLight light = keepFrom.lighting.lights.get(commitCursor++);
                long key = gridKeyOf(LandRecord.cellGrid(light.pos[0]), LandRecord.cellGrid(-light.pos[2]));
                if (keptTileKeys.contains(key)) {
                    lighting.lights.add(light);
                }
                if (commitCursor < keepFrom.lighting.lights.size()
                        && System.nanoTime() - sliceStartNs >= budgetNs) {
                    return false;
                }
            }
            commitStage = COMMIT_PENDING_COL;
            commitCursor = 0;
        }
        if (commitStage == COMMIT_PENDING_COL) {
            while (commitCursor < keepFrom.pendingCol.size()) {
                CollisionMesh.Pending pnd = keepFrom.pendingCol.get(commitCursor);
                if (keptTileKeys.contains(gridKeyOf(pnd.gridX, pnd.gridY))) {
                    pendingCol.add(pnd);
                    keepFrom.pendingCol.remove(commitCursor);
                } else {
                    commitCursor++;
                }
                if (commitCursor < keepFrom.pendingCol.size()
                        && System.nanoTime() - sliceStartNs >= budgetNs) {
                    return false;
                }
            }
            commitStage = COMMIT_TAKES;
            commitCursor = 0;
        }
        if (commitStage == COMMIT_TAKES) {
            landMesh.takeTilesFrom(keepFrom.landMesh, landKeptTileKeys);
            commitStage = COMMIT_ACTORS;
            if (System.nanoTime() - sliceStartNs >= budgetNs) {
                return false;
            }
        }
        if (commitStage == COMMIT_ACTORS) {
            mannequin.takeActorsFrom(keepFrom.mannequin, keptTileKeys);
            commitStage = COMMIT_NODE_BY_REF;
            commitCursor = 0;
            if (System.nanoTime() - sliceStartNs >= budgetNs) {
                return false;
            }
        }
        if (commitStage == COMMIT_NODE_BY_REF) {
            if (commitRefOrder == null) {
                commitRefOrder = new ArrayList<>(keepFrom.nodeByRef.keySet());
            }
            while (commitCursor < commitRefOrder.size()) {
                CellRef ref = commitRefOrder.get(commitCursor++);
                SceneNode node = keepFrom.nodeByRef.get(ref);
                if (node != null && keptTileKeys.contains(node.tileKey())) {
                    nodeByRef.put(ref, node);
                    keepFrom.nodeByRef.remove(ref);
                }
                if (commitCursor < commitRefOrder.size()
                        && System.nanoTime() - sliceStartNs >= budgetNs) {
                    return false;
                }
            }
            commitStage = COMMIT_STASH;
            commitCursor = 0;
            commitRefOrder = null;
        }
        if (commitStage == COMMIT_STASH) {
            if (commitRefOrder == null) {
                commitRefOrder = new ArrayList<>(keepFrom.disabledStash.keySet());
            }
            while (commitCursor < commitRefOrder.size()) {
                CellRef ref = commitRefOrder.get(commitCursor++);
                if (nodeByRef.containsKey(ref)) {
                    disabledStash.put(ref, keepFrom.disabledStash.get(ref));
                    keepFrom.disabledStash.remove(ref);
                }
                if (commitCursor < commitRefOrder.size()
                        && System.nanoTime() - sliceStartNs >= budgetNs) {
                    return false;
                }
            }
            commitStage = COMMIT_RECAST_REMOVED;
            commitCursor = 0;
            commitRefOrder = null;
        }
        if (commitStage == COMMIT_RECAST_REMOVED) {
            if (commitRefOrder == null) {
                commitRefOrder = new ArrayList<>(keepFrom.recastRemoved);
            }
            while (commitCursor < commitRefOrder.size()) {
                CellRef ref = commitRefOrder.get(commitCursor++);
                if (nodeByRef.containsKey(ref)) {
                    recastRemoved.add(ref);
                    keepFrom.recastRemoved.remove(ref);
                }
                if (commitCursor < commitRefOrder.size()
                        && System.nanoTime() - sliceStartNs >= budgetNs) {
                    return false;
                }
            }
            commitStage = COMMIT_DONE;
        }
        return commitStage == COMMIT_DONE;
    }

    /** Resumable {@link #moveKept}: index cursor, removal shifts the next entry in. */
    private <T> boolean moveKeptBudgeted(List<T> from, List<T> to,
            java.util.function.Function<T, SceneNode> nodeOf,
            long sliceStartNs, long budgetNs) {
        while (commitCursor < from.size()) {
            T entry = from.get(commitCursor);
            SceneNode node = nodeOf.apply(entry);
            if (node != null && keptTileKeys.contains(node.tileKey())) {
                to.add(entry);
                from.remove(commitCursor);
            } else {
                commitCursor++;
            }
            if (commitCursor < from.size()
                    && System.nanoTime() - sliceStartNs >= budgetNs) {
                return false;
            }
        }
        commitCursor = 0;
        return true;
    }

    private <T> void moveKept(List<T> from, List<T> to, java.util.function.Function<T, SceneNode> nodeOf) {
        Iterator<T> it = from.iterator();
        while (it.hasNext()) {
            T entry = it.next();
            SceneNode node = nodeOf.apply(entry);
            if (node != null && keptTileKeys.contains(node.tileKey())) {
                to.add(entry);
                it.remove();
            }
        }
    }

    private SceneNode tileParentForRef(int index) {
        if (cell == null || cell.interior || cell.tiles.isEmpty()) {
            return buildingRoot;
        }
        while (placeTileIndex < cell.tiles.size() - 1
                && index >= cell.tiles.get(placeTileIndex).refStart + cell.tiles.get(placeTileIndex).refs) {
            placeTileIndex++;
        }
        EsmFile.GridTile tile = cell.tiles.get(placeTileIndex);
        // Batch BH W1: an index past the last tile's owned range is
        // an appended spawned/moved ref (owned indices never reach
        // here past their tile, and the cursor only stops short of
        // the range end on the last tile). Parent it by its
        // start-pose owner tile instead of the last tile: an active
        // owner places fully under its own node, a far owner keeps
        // the far visual-only routing under its own far node, and
        // no owner falls back to the building root as before.
        if (placeTileIndex == cell.tiles.size() - 1
                && index >= tile.refStart + tile.refs) {
            CellRef ref = index >= 0 && index < cell.refs.size() ? cell.refs.get(index) : null;
            EsmFile.GridTile owner = cell.ownerTileForAppendedRef(ref);
            if (owner == null) {
                return buildingRoot;
            }
            return tileNodes.getOrDefault(gridKeyOf(owner.gridX, owner.gridY), buildingRoot);
        }
        if (index < tile.refStart) {
            return buildingRoot;
        }
        return tileNodes.getOrDefault(gridKeyOf(tile.gridX, tile.gridY), buildingRoot);
    }

    /** Place refs until {@code budgetNanos} elapses. Returns true when the cell is done. */
    public boolean step(long budgetNanos) {
        if (finished) {
            return true;
        }
        pollNav();
        long start = System.nanoTime();
        boolean progressMade = false;
        long predictedNs = 0;
        if (gpu == 0) {
            if (waterPending) {
                waterPending = false;
                waterMesh.attach(buildingRoot, cell.gridX, cell.gridY);
            }
            if (!cell.interior) {
                while (landIndex < landCount()) {
                    LandRecord land = cell.lands.isEmpty() ? cell.land : cell.lands.get(landIndex);
                    if (isKeptLand(land.gridX, land.gridY)) {
                        landIndex++;
                        continue;
                    }
                    EsmFile.GridTile landTile = tileByKey.get(gridKeyOf(land.gridX, land.gridY));
                    LandMesh.Tier tier = landTile != null ? landTile.effectiveTier() : LandMesh.Tier.FINE;
                    int fineEdges = landTile != null ? landTile.fineEdges : 0;
                    if (!LandMesh.ready(land, tier, fineEdges) && AssetPrep.pending()) {
                        return false;
                    }
                    if (!HitchBudgetRules.admitUnit(HITCH_SMOOTH, progressMade,
                            System.nanoTime() - start, budgetNanos, predictedNs)) {
                        return false;
                    }
                    long unitStart = System.nanoTime();
                    PerfTrace.begin("load.land");
                    List<LandRecord> neighbors = cell.lands.isEmpty() ? List.of(land) : cell.lands;
                    SceneNode landParent = tileNodes.getOrDefault(gridKeyOf(land.gridX, land.gridY), buildingRoot);
                    landMesh.attach(landParent, land,
                        landTile != null && !landTile.landTextures.isEmpty()
                            ? landTile.landTextures : cell.landTextures,
                        neighbors, tier, fineEdges);
                    PerfTrace.end();
                    predictedNs = System.nanoTime() - unitStart;
                    progressMade = true;
                    landIndex++;
                    if (System.nanoTime() - start >= budgetNanos) {
                        return false;
                    }
                }
            }
            gpu = 1;
        }
        if (gpu == 1) {
            while (refIndex < cell.refs.size()) {
                placeParent = tileParentForRef(refIndex);
                EsmFile.GridTile refTile = placeParent.tile
                    ? tileByKey.get(gridKeyOf(placeParent.tileGx, placeParent.tileGy)) : null;
                // Batch BJ W1: admit-once flushes; denial leaves the pending
                // tile intact and the same ref re-evaluates next slice.
                // Batch BK W1: the far flush is chunked/resumable between
                // placements; a yielded flush also leaves the pending tile
                // intact (groups+cursor retained) for the next slice. W1:
                // the active-merge flush chunks the same way (retained
                // byTile+done+cursor); a yield leaves activePending intact
                // and this ref re-evaluates next slice.
                if (!farPending.isEmpty() && (refTile == null || !refTile.far
                        || gridKeyOf(refTile.gridX, refTile.gridY) != farPendingTileKey)) {
                    if (!HitchBudgetRules.admitUnit(HITCH_SMOOTH, progressMade,
                            System.nanoTime() - start, budgetNanos, predictedNs)) {
                        return false;
                    }
                    long flushStart = System.nanoTime();
                    if (!flushFarChunkBudgeted(start, budgetNanos)) {
                        return false;
                    }
                    predictedNs = System.nanoTime() - flushStart;
                    progressMade = true;
                }
                if (!activePending.isEmpty()
                        && !HitchBudgetRules.admitUnit(HITCH_SMOOTH, progressMade,
                            System.nanoTime() - start, budgetNanos, predictedNs)) {
                    return false;
                }
                if (!flushActiveMergeIfTileChanged(start, budgetNanos)) {
                    return false;
                }
                if (placeParent.tile && isKept(placeParent.tileGx, placeParent.tileGy)) {
                    refIndex++;
                    if (System.nanoTime() - start >= budgetNanos) {
                        return false;
                    }
                    continue;
                }
                CellRef ref = cell.refs.get(refIndex);
                if (!HitchBudgetRules.admitUnit(HITCH_SMOOTH, progressMade,
                        System.nanoTime() - start, budgetNanos, predictedNs)) {
                    return false;
                }
                long unitStart = System.nanoTime();
                PerfTrace.begin("load.place");
                PerfTrace.detail(ref.refId);
                boolean took = refTile != null && refTile.far
                    ? placeFarStat(ref, start, budgetNanos) : place(ref);
                PerfTrace.end();
                predictedNs = System.nanoTime() - unitStart;
                progressMade = true;
                if (!took) {
                    return false;
                }
                refIndex++;
                if (System.nanoTime() - start >= budgetNanos) {
                    return false;
                }
            }
            if (!farPending.isEmpty()
                    && !HitchBudgetRules.admitUnit(HITCH_SMOOTH, progressMade,
                        System.nanoTime() - start, budgetNanos, predictedNs)) {
                return false;
            }
            {
                long flushStart = System.nanoTime();
                if (!flushFarChunkBudgeted(start, budgetNanos)) {
                    return false;
                }
                predictedNs = System.nanoTime() - flushStart;
                progressMade = true;
            }
            if (!activePending.isEmpty()
                    && !HitchBudgetRules.admitUnit(HITCH_SMOOTH, progressMade,
                        System.nanoTime() - start, budgetNanos, predictedNs)) {
                return false;
            }
            if (!flushActiveMergeBudgeted(start, budgetNanos)) {
                return false;
            }
            if (!bakeGroundcover(start, budgetNanos)) {
                return false;
            }
            gpu = 2;
        }
        if (gpu == 2) {
            if (!finishPrepBudget(start, budgetNanos)) {
                return false;
            }
            gpu = 3;
            return false;
        }
        if (gpu == 3) {
            if (deferBullet) {
                if (!fillCurrentCollision(start, budgetNanos, false, true)) {
                    return false;
                }
                finishLog();
                finished = true;
                return true;
            }
            if (colTile == 0) {
                if (!fillCurrentCollision(start, budgetNanos, false, false)) {
                    return false;
                }
                bulletLive = true;
                colTile = Math.min(1, colOrder.size());
                colObj = 0;
                colLandDone = false;
                if (System.nanoTime() - start >= budgetNanos) {
                    return false;
                }
            }
            if (!cell.interior && !cookPendingTiles(start, budgetNanos)) {
                return false;
            }
            finishLog();
            finished = true;
            return true;
        }
        return true;
    }

    /**
     * After a walk-grid swap: replace the live Bullet world with this cell’s pre-cooked bodies.
     * With kept tiles the live bodies for kept tiles stay; only entering staged bodies adopt.
     */
    public void attachLiveCollision() {
        if (bulletLive || cell == null) {
            return;
        }
        if (!bulletRebuilt && keepFrom == null) {
            BulletWorld.rebuild();
        }
        bulletRebuilt = true;
        PerfTrace.begin("load.adopt");
        boolean done = false;
        try {
            if (staged.isEmpty() && adoptIndex == 0) {
                if (HITCH_SMOOTH) {
                    // Batch BJ W1: capped resumable fill on the colObj/
                    // colLandDone cursors, ADOPT budget like the adopt loop
                    // below; update() retries while !bulletLive.
                    if (!fillCurrentCollision(System.nanoTime(),
                            HitchBudgetRules.ADOPT_BUDGET_NS, false, false)) {
                        return;
                    }
                } else {
                    fillCurrentCollision(System.nanoTime(), Long.MAX_VALUE, true, false);
                }
                done = true;
            } else {
                long start = System.nanoTime();
                while (adoptIndex < staged.size()) {
                    BulletWorld.adopt(staged.get(adoptIndex++));
                    if (System.nanoTime() - start >= 3_000_000L) {
                        return;
                    }
                }
                staged.clear();
                adoptIndex = 0;
                if (cell.interior) {
                    BulletWorld.markInteriorReady();
                } else {
                    BulletWorld.markReady(cell.gridX, cell.gridY);
                }
                done = true;
            }
        } finally {
            PerfTrace.end();
        }
        if (!done) {
            return;
        }
        bulletLive = true;
        colTile = Math.min(1, colOrder.size());
        colObj = 0;
        colLandDone = false;
    }

    public boolean bulletLive() {
        return bulletLive;
    }

    /** Remove the previous builder's leaving-tile bodies from the live world. Call before attach. */
    public void removeLeavingCollision(CellSceneBuilder old) {
        if (old == null || leavingTileKeys.isEmpty()) {
            return;
        }
        PerfTrace.begin("load.drop");
        try {
            for (CollisionMesh.Pending pnd : old.pendingCol) {
                if (leavingTileKeys.contains(gridKeyOf(pnd.gridX, pnd.gridY))) {
                    BulletWorld.remove(pnd.node);
                }
            }
            if (old.cell != null && !old.cell.interior) {
                List<LandRecord> lands = old.cell.lands.isEmpty()
                    ? (old.cell.land == null ? List.of() : List.of(old.cell.land)) : old.cell.lands;
                for (LandRecord land : lands) {
                    if (leavingTileKeys.contains(gridKeyOf(land.gridX, land.gridY))) {
                        BulletWorld.removeLandTile(land.gridX, land.gridY);
                    }
                }
            }
            BulletWorld.forgetTiles(leavingTileKeys);
        } finally {
            PerfTrace.end();
        }
    }

    /**
     * Walk-swap spread behind {@code HITCH_SMOOTH}: resumable twin of
     * {@link #removeLeavingCollision}. Gate off delegates to the legacy
     * single-shot removal unchanged. Gate on scans the old builder's
     * pending collision, then its land tiles, then forgets the leaving
     * keys, yielding between entries once {@code budgetNs} elapses from
     * {@code sliceStartNs}; retained cursors resume exactly where the
     * last slice stopped. The {@code load.drop} trace wraps each slice
     * (the legacy path wraps the whole removal once). The caller pumps
     * this until it returns true, after the kept-tile commit and before
     * live-collision attach, matching the legacy call order. Returns
     * true when the removal is fully applied (idempotent after).
     */
    public boolean removeLeavingCollisionBudgeted(CellSceneBuilder old, long sliceStartNs, long budgetNs) {
        if (!HITCH_SMOOTH) {
            removeLeavingCollision(old);
            return true;
        }
        if (old == null || leavingTileKeys.isEmpty() || leaveDone) {
            return true;
        }
        PerfTrace.begin("load.drop");
        try {
            if (leaveStage == 0) {
                while (leaveCursor < old.pendingCol.size()) {
                    CollisionMesh.Pending pnd = old.pendingCol.get(leaveCursor++);
                    if (leavingTileKeys.contains(gridKeyOf(pnd.gridX, pnd.gridY))) {
                        BulletWorld.remove(pnd.node);
                    }
                    if (leaveCursor < old.pendingCol.size()
                            && System.nanoTime() - sliceStartNs >= budgetNs) {
                        return false;
                    }
                }
                leaveStage = 1;
                leaveCursor = 0;
            }
            if (leaveStage == 1) {
                if (old.cell != null && !old.cell.interior) {
                    List<LandRecord> lands = old.cell.lands.isEmpty()
                        ? (old.cell.land == null ? List.of() : List.of(old.cell.land)) : old.cell.lands;
                    while (leaveCursor < lands.size()) {
                        LandRecord land = lands.get(leaveCursor++);
                        if (leavingTileKeys.contains(gridKeyOf(land.gridX, land.gridY))) {
                            BulletWorld.removeLandTile(land.gridX, land.gridY);
                        }
                        if (leaveCursor < lands.size()
                                && System.nanoTime() - sliceStartNs >= budgetNs) {
                            return false;
                        }
                    }
                }
                leaveStage = 2;
            }
            if (leaveStage == 2) {
                BulletWorld.forgetTiles(leavingTileKeys);
                leaveDone = true;
            }
            return true;
        } finally {
            PerfTrace.end();
        }
    }

    public SceneNode end() {
        return buildingRoot;
    }

    /** Overlapping NPCs/creatures keep the live TES pose; new ring cells spawn as placed. */
    /**
     * Kept-tile children keep drawing after the swap, so their chunk meshes
     * must leave the old builder's dispose lists: membership (not identity)
     * transfers, so shared template meshes stay unowned here. Without this
     * the old builder disposed buffers the new scene still draws.
     */
    private void transferKeptChunkOwnership(java.util.List<SceneNode> movedChildren) {
        if (keepFrom == null || movedChildren.isEmpty()) {
            return;
        }
        java.util.Set<MeshGpu> owned = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (SceneNode child : movedChildren) {
            NpcMannequin.collectSubtreeMeshes(child, owned);
        }
        transferMeshOwnership(keepFrom.farChunkMeshes, farChunkMeshes, owned);
        transferMeshOwnership(keepFrom.activeChunkMeshes, activeChunkMeshes, owned);
    }

    /** Move list membership for every mesh in {@code owned} from {@code from} to {@code to}. */
    static void transferMeshOwnership(java.util.List<MeshGpu> from, java.util.List<MeshGpu> to,
                                      java.util.Set<MeshGpu> owned) {
        java.util.Iterator<MeshGpu> it = from.iterator();
        while (it.hasNext()) {
            MeshGpu mesh = it.next();
            if (owned.contains(mesh)) {
                to.add(mesh);
                it.remove();
            }
        }
    }

    public void takeWanderFrom(CellSceneBuilder live) {
        if (live == null || live == this) {
            return;
        }
        mannequin.copyWanderFrom(live.mannequin, cell);
    }

    public void update(float dt, Vector3 eye, float hoursPassed, PerspectiveCamera cam) {
        pollNav();
        drainLivePlace();
        drainFarRebuild();
        if (finished) {
            buildPlacedBatches();
            prunePlacedBatches();
        }
        if (deferBullet && finished && !bulletLive) {
            attachLiveCollision();
        }
        syncDebugOverlays();
        PerfTrace.begin("update.col");
        pumpCollision(4_000_000L);
        PerfTrace.end();
        PerfTrace.begin("update.f7");
        ensureColliderDebug();
        PerfTrace.end();
        PerfTrace.begin("update.nav");
        pumpNavmesh();
        PerfTrace.end();
        PerfTrace.begin("update.npc");
        mannequin.setPlayer(eye.x, -eye.z, eye.y - BulletWorld.EYE_HEIGHT);
        mannequin.update(dt, hoursPassed, cell, cam);
        drainPendingShots();
        if (shotRng != null) {
            projectiles.step(dt, mannequin, shotRng);
        }
        bursts.setCameraForward(cam.direction.x, cam.direction.y, cam.direction.z,
            cam.up.x, cam.up.y, cam.up.z);
        bursts.step(dt);
        PerfTrace.end();
        navPath = NavmeshQuery.lastPath(navWorld);
        waterMesh.follow(eye);
        PerfTrace.begin("update.doors");
        doors.process(dt);
        containers.process(dt);
        PerfTrace.end();
        // After doors/containers: ambient anchors read this frame's poses.
        tickAmbientParticles(dt);

        if (buildingRoot != null) {
            PerfTrace.begin("update.xform");
            refreshMoved();
            BulletWorld.syncFollowers();
            if (doors.blockOnPlayer(eye)) {
                refreshMoved();
                BulletWorld.syncFollowers();
            }
            PerfTrace.end();
        }
    }

    /**
     * World pose of chunks whose local pose changed. Static children stay as loaded.
     * Root subtrees are independent (the root world is static here), so with
     * enough roots the compose runs on the common pool; bounds rebuilds are
     * per-root and idempotent, so a worker failure just replays serially.
     */
    private void refreshMoved() {
        java.util.List<SceneNode> kids = buildingRoot.children;
        if (kids.size() >= 8) {
            java.util.List<java.util.concurrent.Callable<SceneNode>> tasks =
                new java.util.ArrayList<>(kids.size());
            for (int i = 0; i < kids.size(); i++) {
                SceneNode child = kids.get(i);
                tasks.add(() -> {
                    if (refreshNode(child, buildingRoot.world) && !child.actor) {
                        child.rebuildChunkBounds();
                    }
                    return child;
                });
            }
            try {
                for (java.util.concurrent.Future<SceneNode> f
                        : java.util.concurrent.ForkJoinPool.commonPool().invokeAll(tasks)) {
                    f.get();
                }
                return;
            } catch (Exception e) {
                com.badlogic.gdx.Gdx.app.log("JVM-MW", "parallel refreshMoved failed, serial retry", e);
            }
        }
        for (int i = 0; i < kids.size(); i++) {
            SceneNode child = kids.get(i);
            if (refreshNode(child, buildingRoot.world) && !child.actor) {
                child.rebuildChunkBounds();
            }
        }
    }

    /** Returns true when a non-actor node in this subtree moved and root-child bounds need a rebuild. */
    private boolean refreshNode(SceneNode node, Matrix4 parentWorld) {
        boolean any = false;
        if (node.moved) {
            node.updateWorld(parentWorld);
            node.moved = false;
            any = !node.actor;
        }
        for (int i = 0; i < node.children.size(); i++) {
            any |= refreshNode(node.children.get(i), node.world);
        }
        return any;
    }

    private void startNavmesh() {
        NavmeshCache.request(cell, recastTris);
        navPolys = NavmeshCache.polys(navWorld);
        navTiles = NavmeshCache.tiles(navWorld);
        navSource = "load";
        navPatch = NavmeshCache.patches(navWorld);
    }

    private void pumpNavmesh() {
        if (buildingRoot == null) {
            return;
        }
        boolean show = NavmeshDebug.visible && finished && navmeshDebug != null;
        if (show && !navDebugShown) {
            navmeshDebug.attachTo(buildingRoot);
            navmeshDebug.clearMeshes();
            navPending.clear();
            NavmeshCache.discardReady(navWorld);
            navPending.addAll(NavmeshCache.storedTiles(navWorld));
            navDebugShown = true;
        } else if (!show && navDebugShown && navmeshDebug != null) {
            navmeshDebug.clearMeshes();
            navmeshDebug.detachFrom(buildingRoot);
            navPending.clear();
            navDebugShown = false;
        }
        if (!show) {
            NavmeshCache.discardReady(navWorld);
        } else {
            navmeshDebug.attachTo(buildingRoot);
            NavmeshCache.Tile tile;
            while ((tile = NavmeshCache.poll(navWorld)) != null) {
                navPending.add(tile);
            }
            long start = System.nanoTime();
            while (System.nanoTime() - start < 4_000_000L && !navPending.isEmpty()) {
                navmeshDebug.addTile(navPending.poll());
            }
        }
        navPolys = NavmeshCache.polys(navWorld);
        navTiles = NavmeshCache.tiles(navWorld);
        navSource = NavmeshCache.source(navWorld);
        navPath = NavmeshQuery.lastPath(navWorld);
        navPatch = NavmeshCache.patches(navWorld);
    }

    private void cancelNavmesh() {
        if (navmeshDebug != null) {
            navmeshDebug.detachFrom(buildingRoot);
        }
    }

    /**
     * World matrices, chunk boxes, then a background triangle bake. False
     * means the budget ran out. Batch BJ W1: gate-on splits the old stage 2
     * into substages 2-5 (bake, rebuild, lights cursor, colOrder) with a
     * budget check between each; gate-off runs it in one pass as before.
     */
    private boolean finishPrepBudget(long start, long budgetNanos) {
        PerfTrace.begin("load.prep");
        try {
            if (prepStage == 0) {
                worldId.idt();
                buildingRoot.updateWorld(worldId);
                prepStage = 1;
                boundIndex = 0;
                if (System.nanoTime() - start >= budgetNanos) {
                    return false;
                }
            }
            if (prepStage == 1) {
                List<SceneNode> kids = buildingRoot.children;
                while (boundIndex < kids.size()) {
                    kids.get(boundIndex++).rebuildChunkBounds();
                    if (System.nanoTime() - start >= budgetNanos) {
                        return false;
                    }
                }
                prepStage = 2;
            }
            if (prepStage == 2 && !HITCH_SMOOTH) {
                int gen = bakeGen.incrementAndGet();
                if (keepFrom != null) {
                    AssetPrep.bake(recastTris, AssetPrep.snapshot(pendingCol), keptTileKeys, gen, bakeGen,
                            () -> navBakeDone = true);
                } else {
                    AssetPrep.bake(recastTris, AssetPrep.snapshot(pendingCol), gen, bakeGen,
                            () -> navBakeDone = true);
                }
                if (!deferBullet) {
                    BulletWorld.rebuild();
                    bulletRebuilt = true;
                }
                PerfTrace.begin("prep.lights");
                finishLights();
                PerfTrace.end();
                buildColOrder();
                colTile = 0;
                colObj = 0;
                colLandDone = false;
                prepStage = 3;
            }
            if (prepStage == 2) {
                int gen = bakeGen.incrementAndGet();
                if (keepFrom != null) {
                    AssetPrep.bake(recastTris, AssetPrep.snapshot(pendingCol), keptTileKeys, gen, bakeGen,
                            () -> navBakeDone = true);
                } else {
                    AssetPrep.bake(recastTris, AssetPrep.snapshot(pendingCol), gen, bakeGen,
                            () -> navBakeDone = true);
                }
                prepStage = 3;
                if (System.nanoTime() - start >= budgetNanos) {
                    return false;
                }
            }
            if (prepStage == 3 && HITCH_SMOOTH) {
                if (!deferBullet) {
                    BulletWorld.rebuild();
                    bulletRebuilt = true;
                }
                prepStage = 4;
                prepLightIndex = 0;
                if (System.nanoTime() - start >= budgetNanos) {
                    return false;
                }
            }
            if (prepStage == 4 && HITCH_SMOOTH) {
                PerfTrace.begin("prep.lights");
                try {
                    finishSunDir();
                    while (prepLightIndex < pendingLights.size()) {
                        finishLight(pendingLights.get(prepLightIndex++));
                        if (System.nanoTime() - start >= budgetNanos) {
                            return false;
                        }
                    }
                } finally {
                    PerfTrace.end();
                }
                prepStage = 5;
                if (System.nanoTime() - start >= budgetNanos) {
                    return false;
                }
            }
            if (prepStage == 5 && HITCH_SMOOTH) {
                buildColOrder();
                colTile = 0;
                colObj = 0;
                colLandDone = false;
                prepStage = 6;
            }
            return true;
        } finally {
            PerfTrace.end();
        }
    }

    private void pollNav() {
        if (!navBakeDone || navStarted || cell == null) {
            return;
        }
        PerfTrace.begin("prep.nav");
        startNavmesh();
        PerfTrace.end();
        navStarted = true;
    }

    private void finishLog() {
        int farTiles = 0;
        for (EsmFile.GridTile tile : cell.tiles) {
            if (tile.far) {
                farTiles++;
            }
        }
        log.insert(0, "cell=" + cell.name + " refs=" + cell.refs.size() + " placed=" + placed
            + " npc=" + placedNpc + " crea=" + placedCrea + " levc=" + placedLevc + " levcNone=" + skippedLevcNone
            + " byRec=" + byRec + " empty=" + skippedEmpty
            + " actor=" + skippedActor
            + " unknown=" + skippedUnknown + " deleted=" + skippedDeleted + " nifFail=" + skippedNif
            + " disabled=" + skippedDisabled
            + " lights=" + lighting.lights.size() + " fog=" + lighting.fogDensity
            + " doors=" + doors.swingCount() + "+" + doors.teleportCount()
            + " cont=" + containers.withOpen() + "/" + containers.containers.size()
            + " take=" + items.takeCount()
            + " farTiles=" + farTiles + " farStat=" + farStatPlaced + "/" + farStatCulled
            + " farChunks=" + farChunks
            + (keepFrom == null ? "" : " keptTiles=" + keptTileKeys.size() + " droppedTiles=" + leavingTileKeys.size()
                + " landKeptTiles=" + landKeptTileKeys.size())
            + " nav=" + navPolys + " tiles=" + navTiles + " navSrc=" + navSource
            + (cell.interior ? "" : " land=" + (int) cell.land.minHeight + ".." + (int) cell.land.maxHeight
                + " vtex=" + cell.land.uniqueVtex() + " ltex=" + cell.landTextures.size())
            + '\n');
    }

    private void buildColOrder() {
        colOrder.clear();
        if (cell.interior || cell.tiles.isEmpty()) {
            return;
        }
        EsmFile.GridTile center = null;
        List<EsmFile.GridTile> rest = new ArrayList<>();
        for (EsmFile.GridTile tile : cell.tiles) {
            if (tile.far) {
                continue;
            }
            if (tile.gridX == cell.gridX && tile.gridY == cell.gridY) {
                center = tile;
            } else {
                rest.add(tile);
            }
        }
        if (center != null) {
            colOrder.add(center);
        }
        int cx = cell.gridX;
        int cy = cell.gridY;
        rest.sort((a, b) -> {
            int da = Math.max(Math.abs(a.gridX - cx), Math.abs(a.gridY - cy));
            int db = Math.max(Math.abs(b.gridX - cx), Math.abs(b.gridY - cy));
            return Integer.compare(da, db);
        });
        colOrder.addAll(rest);
        if (keepFrom != null) {
            // A kept tile keeps its live bodies, so it needs no re-cook — but only when
            // it actually finished cooking in the old build. A swap can interrupt the
            // old pump before a tile is marked ready; without its mark the movement
            // gate would wall that tile off forever. Re-cook those instead.
            colOrder.removeIf(tile -> keptTileKeys.contains(gridKeyOf(tile.gridX, tile.gridY))
                && BulletWorld.readyAtGrid(tile.gridX, tile.gridY));
        }
    }

    private boolean fillCurrentCollision(long start, long budgetNanos, boolean all, boolean stage) {
        if (cell.interior) {
            while (colObj < pendingCol.size()) {
                addCollisionObject(pendingCol.get(colObj++), stage);
                if (!all && System.nanoTime() - start >= budgetNanos) {
                    return false;
                }
            }
            if (!stage) {
                BulletWorld.markInteriorReady();
            }
            return true;
        }
        if (colOrder.isEmpty()) {
            if (!colLandDone) {
                List<LandRecord> lands = cell.land == null ? List.of()
                    : cell.lands.isEmpty() ? List.of(cell.land) : cell.lands;
                if (keepFrom != null) {
                    List<LandRecord> entering = new ArrayList<>();
                    for (LandRecord land : lands) {
                        if (!isKept(land.gridX, land.gridY)) {
                            entering.add(land);
                        }
                    }
                    lands = entering;
                }
                addCollisionLand(lands, stage);
                colLandDone = true;
                if (!all && System.nanoTime() - start >= budgetNanos) {
                    return false;
                }
            }
            while (colObj < pendingCol.size()) {
                addCollisionObject(pendingCol.get(colObj++), stage);
                if (!all && System.nanoTime() - start >= budgetNanos) {
                    return false;
                }
            }
            if (!stage) {
                BulletWorld.markReady(cell.gridX, cell.gridY);
            }
            return true;
        }
        return addTileCollision(colOrder.get(0), start, budgetNanos, all, stage);
    }

    private boolean addTileCollision(EsmFile.GridTile tile, long start, long budgetNanos, boolean all) {
        return addTileCollision(tile, start, budgetNanos, all, false);
    }

    private boolean addTileCollision(EsmFile.GridTile tile, long start, long budgetNanos, boolean all, boolean stage) {
        if (!colLandDone) {
            if (tile.land != null) {
                addCollisionLand(List.of(tile.land), stage);
            }
            colLandDone = true;
            if (!all && System.nanoTime() - start >= budgetNanos) {
                return false;
            }
        }
        while (colObj < pendingCol.size()) {
            CollisionMesh.Pending pnd = pendingCol.get(colObj);
            if (pnd.gridX != tile.gridX || pnd.gridY != tile.gridY) {
                colObj++;
                continue;
            }
            addCollisionObject(pnd, stage);
            colObj++;
            if (!all && System.nanoTime() - start >= budgetNanos) {
                return false;
            }
        }
        if (!stage) {
            BulletWorld.markReady(tile.gridX, tile.gridY);
        }
        return true;
    }

    private void addCollisionLand(List<LandRecord> lands, boolean stage) {
        if (stage) {
            if (lands == null) {
                return;
            }
            for (LandRecord land : lands) {
                BulletWorld.Staged body = BulletWorld.cookLand(land);
                if (body != null) {
                    staged.add(body);
                }
            }
            return;
        }
        BulletWorld.addLand(lands);
    }

    private void addCollisionObject(CollisionMesh.Pending pnd, boolean stage) {
        if (stage) {
            BulletWorld.Staged body = BulletWorld.cookObject(pnd);
            if (body != null) {
                staged.add(body);
            }
            return;
        }
        BulletWorld.addObject(pnd);
    }

    /** Collision pump state for the F3 dump: progress, current tile, gates. */
    public String colDebug() {
        if (cell == null || cell.interior) {
            return "-";
        }
        String cur = colTile < colOrder.size()
            ? colOrder.get(colTile).gridX + "," + colOrder.get(colTile).gridY : "done";
        return colTile + "/" + colOrder.size() + " cur=" + cur + " fin=" + finished + " live=" + bulletLive;
    }

    private void pumpCollision(long budgetNanos) {
        if (!finished || !bulletLive || cell == null || cell.interior || colTile >= colOrder.size()) {
            return;
        }
        cookPendingTiles(System.nanoTime(), budgetNanos);
    }

    /** Cook the tiles still waiting. False when the frame budget ran out first. */
    private boolean cookPendingTiles(long start, long budgetNanos) {
        while (colTile < colOrder.size()) {
            if (addTileCollision(colOrder.get(colTile), start, budgetNanos, false)) {
                colTile++;
                colObj = 0;
                colLandDone = false;
            }
            if (System.nanoTime() - start >= budgetNanos) {
                return false;
            }
        }
        return true;
    }

    // OpenMW door.cpp:158-239 / container.cpp:177-217 @ f4bec41 (lock/trap gate, actor.LockTrapGate).
    // Returns null to proceed, "" when the action is spent (locked without
    // key, or trap fired). No message on either spent path: FailedAction
    // carries an empty message upstream, and the trap spell itself is the
    // feedback. TRAP_FIRE delivers its spell through trapFireSink when the
    // app wires one (JvmMwApp.wireLockGate); unwired, only the clear runs.
    private String applyLockGate(io.github.jvmmw.esm.CellRef ref, String lockedSound) {
        return applyLockGate(ref, lockedSound, false, true, null);
    }

    // Beyond-range is the strict-> comparison against MAX_ACTIVATE
    // (actiontrap.cpp:20-22 @ f4bec41): the telekinesis extension only
    // widens the pick (worldimp.cpp:916), never the trap range. The
    // player E picks below are player activations (activatorIsPlayer,
    // no activator ref); scripted activation threads its actor
    // through activateRef(ref, activatorRef).
    private String applyLockGate(io.github.jvmmw.esm.CellRef ref, String lockedSound,
                                 boolean beyondRange) {
        return applyLockGate(ref, lockedSound, beyondRange, true, null);
    }

    private String applyLockGate(io.github.jvmmw.esm.CellRef ref, String lockedSound,
                                 boolean beyondRange, boolean activatorIsPlayer,
                                 io.github.jvmmw.esm.CellRef activatorRef) {
        if (ref == null || lockKeyProvider == null) {
            return null;
        }
        boolean hasKey = ref.key != null && !ref.key.isEmpty() && lockKeyProvider.test(ref.key);
        boolean trapped = ref.trap != null && !ref.trap.isEmpty();
        io.github.jvmmw.actor.LockTrapGate.Decision decision = io.github.jvmmw.actor.LockTrapGate.decide(
            ref.locked, hasKey, trapped, ref.trap, lockedSound);
        switch (decision.outcome()) {
            case LOCKED_NO_KEY -> {
                fireGateSound(decision, ref);
                return "";
            }
            case KEY_USED_PROCEED -> {
                io.github.jvmmw.actor.LockTrapGate.applyUnlock(ref);
                io.github.jvmmw.actor.LockTrapGate.clearTrap(ref);
                fireGateSound(decision, ref);
                if (lockMessageSink != null) {
                    String keyName = lockKeyName != null ? lockKeyName.apply(ref.key) : ref.key;
                    lockMessageSink.accept(keyName + " " + decision.message());
                }
                return null;
            }
            case TRAP_FIRE -> {
                // ActionTrap casts from the trap source first, then clears
                // (actiontrap.cpp:26-34 @ f4bec41): deliver through the sink
                // while the ref still carries its trap spell. The touch
                // target is the activating actor, except the beyond-range
                // player arm casts on the trap source (:20-27 vs :28-33);
                // both arms still clear.
                io.github.jvmmw.actor.TrapTouchRules.TrapTouch touch =
                    io.github.jvmmw.actor.TrapTouchRules.decideTrapTouch(
                        activatorIsPlayer, beyondRange);
                if (touch.targetKind() == io.github.jvmmw.actor.TrapTouchRules.TargetKind.TRAP_SOURCE) {
                    if (trapSelfFireSink != null) {
                        trapSelfFireSink.accept(decision, ref, touch, activatorRef);
                    }
                } else if (trapFireSink != null) {
                    trapFireSink.accept(decision, ref, touch, activatorRef);
                }
                fireGateSound(decision, ref);
                io.github.jvmmw.actor.LockTrapGate.clearTrap(ref);
                return "";
            }
            default -> {
                return null;
            }
        }
    }

    /** Fires the gate sound sink when the Decision carries a sound id (PROCEED never does). */
    private void fireGateSound(io.github.jvmmw.actor.LockTrapGate.Decision decision,
                               io.github.jvmmw.esm.CellRef ref) {
        if (decision.sound() != null && soundSink != null) {
            soundSink.accept(decision, ref);
        }
    }

    /** Door open/close sound at activation (door.cpp:197,213-228 + action.cpp:29-58 @ f4bec41). */
    private void fireDoorSound(DoorSwing.Placed door) {
        if (doorSoundSink == null || door.cellRef == null || cell == null) {
            return;
        }
        EsmObject obj = cell.objects.get(door.refId.toLowerCase(Locale.ROOT));
        if (obj == null) {
            return;
        }
        boolean opening = door.state == DoorSwing.State.Closing
            || (door.state == DoorSwing.State.Idle && door.liveRot[2] == door.closedRot[2]);
        String soundId = obj.doorSoundId(door.teleport, opening);
        if (soundId != null && !soundId.isEmpty()) {
            doorSoundSink.accept(soundId, door.cellRef);
        }
    }

    /** Forwards one resolved positional combat play to the app sink when wired and audible (soundmanagerimp.cpp:518-570 @ f4bec41). */
    public void playPositionalCombatSound(io.github.jvmmw.esm.CombatSoundRules.PositionalPlay play) {
        if (play != null && play.audible() && positionalCombatSoundSink != null) {
            positionalCombatSoundSink.accept(play);
        }
    }

    /** Forwards one keyed loop want (incl. empty-path stops) to the app sink. */
    public void playLoopSound(NpcMannequin.LoopPlay play) {
        if (play != null && loopSoundSink != null) {
            loopSoundSink.accept(play);
        }
    }

    // OpenMW apps/openmw/mwworld/worldimp.cpp:883-891 @ f4bec41: the base
    // activation distance is the GMST iMaxActivateDist (192 fallback).
    private float activationBaseDistance() {
        return DoorSwing.maxActivateDistance(io.github.jvmmw.debug.DebugVars.activateDist,
            cell == null ? null : cell.gmsts.get("imaxactivatedist"));
    }

    // OpenMW apps/openmw/mwworld/worldimp.cpp:911-916 @ f4bec41 (aggregated
    // telekinesis magnitude from the player effect store).
    private float activationMaxDistance() {
        return DoorSwing.telekinesisMaxDistance(activationBaseDistance(),
            playerEffectAggregate(MagicRules.EFFECT_TELEKINESIS));
    }

    private ActiPlaced nearestActi(Vector3 origin, Vector3 direction, float maxDist) {
        com.badlogic.gdx.math.collision.Ray ray = new com.badlogic.gdx.math.collision.Ray();
        ray.set(origin, direction);
        com.badlogic.gdx.math.collision.BoundingBox box = new com.badlogic.gdx.math.collision.BoundingBox();
        Vector3 hit = new Vector3();
        ActiPlaced best = null;
        for (ActiPlaced acti : activators) {
            box.inf();
            acti.node.collectAabb(box);
            if (!box.isValid() || !com.badlogic.gdx.math.Intersector.intersectRayBounds(ray, box, hit)) {
                continue;
            }
            float dist = origin.dst(hit);
            if (dist <= maxDist && (best == null || dist < best.dist)) {
                acti.dist = dist;
                best = acti;
            }
        }
        return best;
    }

    /**
     * Batch next20 slice 1: the single E arbitration pass
     * (worldimp.cpp:1703-1727 @ f4bec41). All six scans take the
     * telekinesis cap (batch next22 slice 1); the EPick constructor
     * rejects beyond-base actor/corpse winners outright.
     */
    public EPick scanE(Vector3 origin, Vector3 direction) {
        float maxDist = activationMaxDistance();
        DoorSwing.Hit door = doors.nearest(origin, direction, maxDist);
        ContainerOpen.Hit cont = containers.nearest(origin, direction, maxDist);
        ItemTake.Hit item = items.nearest(origin, direction, maxDist);
        NpcMannequin.ActorPick actor = mannequin.nearestPackages(origin, direction, cell, maxDist);
        NpcMannequin.CorpsePick corpse = mannequin.nearestCorpse(origin, direction, cell, maxDist);
        ActiPlaced acti = nearestActi(origin, direction, maxDist);
        return new EPick(door, cont, item, actor, corpse, acti, activationBaseDistance());
    }

    public String activateLooking(Vector3 origin, Vector3 direction) {
        return activateFromEPick(scanE(origin, direction));
    }

    /** Default activation dispatch over one {@link #scanE} pass (batch next20 slice 1). */
    public String activateFromEPick(EPick pick) {
        float baseDist = activationBaseDistance();
        DoorSwing.Hit door = pick.door;
        ContainerOpen.Hit cont = pick.cont;
        ItemTake.Hit item = pick.item;
        float doorDist = pick.doorDist;
        float contDist = pick.contDist;
        // Batch-next18 slice 1: one arbitration (worldimp.cpp:1703-1727
        // single-nearest analogue). A winning activator is NullAction
        // (activator.cpp:116-131 @ f4bec41) and blocks fallback: "".
        // Bed slice: case 5 records a BedActivation SLEEP for the app
        // to open the rest dialog from (scripted beds never reach here:
        // the app tries the script first), or a refusal message.
        // Case 6 (corpse) also yields "": batch-next21 slice 1 moved
        // the E dispatch's loot arm below the scripted offer, so this
        // is unreachable via E (the loot arm returns first).
        return switch (pick.winner) {
            case 1 -> pick.actor.text;
            case 2 -> {
                String gated = applyLockGate(door.door.cellRef, "LockedDoor",
                    doorDist > baseDist);
                if (gated != null) {
                    yield gated;
                }
                // OpenMW mwclass/door.cpp:186-192,247-253 @ f4bec41: an
                // unlocked untrapped beyond-range teleport door must not
                // teleport. Re-read POST-gate (the gate unlocks/disarms).
                if (doorDist > baseDist && door.door.cellRef != null
                        && !DoorSwing.allowTelekinesisDoor(door.door.teleport,
                            door.door.cellRef.locked, door.door.cellRef.trap)) {
                    yield "";
                }
                fireDoorSound(door.door);
                yield doors.activate(door);
            }
            case 3 -> {
                if (!cont.container.opened && !cont.container.moving) {
                    String gated = applyLockGate(cont.container.cellRef, "LockedChest",
                        contDist > baseDist);
                    if (gated != null) {
                        yield gated;
                    }
                }
                lastOpenedContainer = cont.container;
                yield containers.activate(cont);
            }
            case 4 -> {
                String msg = items.activate(item, lighting);
                if (!item.item.book && item.item.takeKey != null) {
                    takenKeys.add(item.item.takeKey);
                    lastTakenItem = item.item.refId;
                    lastTakenUnit = item.item.unit;
                }
                yield msg;
            }
            case 5 -> pick.acti == null || pick.acti.cellRef == null
                ? "" : bedMessageFor(pick.acti.cellRef);
            case 6 -> "";
            default -> null;
        };
    }

    /** R: the NPC under the crosshair leads the player. Same pick as E. */
    public String commandEscort(Vector3 origin, Vector3 direction) {
        return mannequin.commandEscort(origin, direction, cell);
    }

    /** Display name for an item id (FNAM), falling back to the id itself. */
    public String itemName(String itemId) {
        if (itemId == null) {
            return "";
        }
        if (cell != null) {
            EsmObject obj = cell.objects.get(itemId.toLowerCase(Locale.ROOT));
            if (obj != null && !obj.name.isEmpty()) {
                return obj.name;
            }
        }
        return itemId;
    }

    /**
     * Name under the crosshair, or empty when the pick has no
     * caption. Batch-next21 slice 2: rides the same single
     * {@link #scanE} pass as activation (worldimp.cpp:893-922
     * @ f4bec41), so a nearer door/container/item/activator/corpse
     * captions (or blanks, for an unnamed activator) instead of the
     * NPC name behind it. Full scan per frame, matching upstream's
     * once-per-frame focus update (engine.cpp:345-349 @ f4bec41).
     */
    public String aimName(Vector3 origin, Vector3 direction) {
        return tooltipText(scanE(origin, direction), this::fnamOf);
    }

    /** FNAM lookup for captions: empty when the cell or record is absent. */
    private String fnamOf(String id) {
        if (id == null || cell == null) {
            return "";
        }
        EsmObject obj = cell.objects.get(id.toLowerCase(Locale.ROOT));
        return obj != null && !obj.name.isEmpty() ? obj.name : "";
    }

    /**
     * NPC record under the crosshair when a person is the nearest
     * E target (same pick as {@link #activateLooking}), else null.
     * Creatures pick as null so their package log still wins.
     */
    public EsmNpc lookedNpc(Vector3 origin, Vector3 direction) {
        // Batch-next20 slice 1: wrapper over the single scanE pass.
        // The creature fall-through is preserved: a creature winner
        // has npc == null, so its package log still wins downstream.
        EPick pick = scanE(origin, direction);
        return pick.winner == 1 && pick.npc != null ? pick.npc : null;
    }

    /**
     * Book under the crosshair when it wins the usual E arbitration
     * (a nearer door, container, or person still beats it), else null.
     * Checked before activation so world books open reading instead
     * of being taken silently (bookwindow.cpp take button @ f4bec41).
     */
    public ItemTake.Placed lookedBookItem(Vector3 origin, Vector3 direction) {
        // Batch-next20 slice 1: wrapper over the single scanE pass.
        // EPick.book is set only on a winner-4 book-flagged item, so
        // the old item/book guards are subsumed by the derivation.
        EPick pick = scanE(origin, direction);
        return pick.winner == 4 ? pick.book : null;
    }

    /**
     * Same arbitration {@link #lookedRef} ran inline (actor wins strict
     * &lt;, then door &lt;= container &lt;= item &lt;= acti), extracted as
     * a pure helper so it is headless-testable. Absent picks arrive as
     * {@code +INF}: 0 = none, 1 = actor, 2 = door, 3 = container,
     * 4 = item, 5 = activator. The 5-arg form delegates with
     * {@code corpseDist = +INF} (batch next20 slice 1), so every
     * pre-existing row is unchanged.
     */
    static int pickWinner(float doorDist, float contDist, float itemDist,
            float actorDist, float actiDist) {
        return pickWinner(doorDist, contDist, itemDist, actorDist, actiDist,
            Float.POSITIVE_INFINITY);
    }

    /**
     * Six-candidate form (batch next20 slice 1): corpse is 6. The
     * cascade extends the 5-arg order — actor strict {@code <} all
     * five rivals, door/cont/item {@code <= corpse}, acti finite
     * {@code <= corpse}, then finite corpse — so every current tie
     * is preserved and exactly one new tie appears: living
     * {@code ==} corpse goes to the corpse (actor strict
     * {@code < corpse} fails; practically unreachable).
     * OpenMW apps/openmw/mwworld/worldimp.cpp:1703-1727 @ f4bec41.
     */
    static int pickWinner(float doorDist, float contDist, float itemDist,
            float actorDist, float actiDist, float corpseDist) {
        if (Float.isFinite(actorDist) && actorDist < doorDist && actorDist < contDist
                && actorDist < itemDist && actorDist < actiDist && actorDist < corpseDist) {
            return 1;
        }
        if (Float.isFinite(doorDist) && doorDist <= contDist && doorDist <= itemDist
                && doorDist <= actiDist && doorDist <= corpseDist) {
            return 2;
        }
        if (Float.isFinite(contDist) && contDist <= itemDist && contDist <= actiDist
                && contDist <= corpseDist) {
            return 3;
        }
        if (Float.isFinite(itemDist) && itemDist <= actiDist && itemDist <= corpseDist) {
            return 4;
        }
        if (Float.isFinite(actiDist) && actiDist <= corpseDist) {
            return 5;
        }
        if (Float.isFinite(corpseDist)) {
            return 6;
        }
        return 0;
    }

    /**
     * Batch-next21 slice 2: crosshair caption for one pick pass —
     * the same single focus drives activation and tooltip upstream
     * (worldimp.cpp:893-922 @ f4bec41; mwgui/tooltips.cpp:353-383:
     * no tooltip hides the whole caption). Doors/containers/items
     * caption by FNAM-or-id (nameorid.hpp:14-22 @ f4bec41), actors by
     * their stamped display name, corpses by their loot title, and
     * activators by FNAM-or-nothing with NO id fallback (mwclass/
     * activator.cpp:80-114, gate :94-97 @ f4bec41).
     */
    static String tooltipText(EPick pick, java.util.function.Function<String, String> fnam) {
        return switch (pick.winner) {
            case 1 -> pick.actor == null || pick.actor.displayName == null
                ? "" : pick.actor.displayName;
            case 2 -> pick.door == null ? "" : nameOrId(pick.door.door.refId, fnam);
            case 3 -> pick.cont == null ? "" : nameOrId(pick.cont.container.refId, fnam);
            case 4 -> pick.item == null ? "" : nameOrId(pick.item.item.refId, fnam);
            case 5 -> {
                if (pick.acti == null || pick.acti.cellRef == null) {
                    yield "";
                }
                String named = fnam.apply(pick.acti.cellRef.refId);
                yield named == null ? "" : named;
            }
            case 6 -> pick.corpse == null || pick.corpse.placed == null
                || pick.corpse.placed.title == null ? "" : pick.corpse.placed.title;
            default -> "";
        };
    }

    /** FNAM-or-id caption fallback (nameorid.hpp:14-22 @ f4bec41). */
    private static String nameOrId(String refId, java.util.function.Function<String, String> fnam) {
        String named = fnam == null ? null : fnam.apply(refId);
        return named == null || named.isEmpty() ? refId : named;
    }

    /**
     * CellRef under the crosshair with the same arbitration as
     * {@link #activateLooking} (actor wins strict &lt;, then door &lt;=
     * container &lt;= item &lt;= activator), for scripted activation
     * (interpretercontext.cpp:440-459 @ f4bec41). ACTI refs are
     * included via {@link #nearestActi}.
     */
    public io.github.jvmmw.esm.CellRef lookedRef(Vector3 origin, Vector3 direction) {
        // Batch-next20 slice 1: wrapper over the single scanE pass.
        // EPick.ref carries the winner's ref with the beyond-base door
        // reject applied (worldimp.cpp:918-920 @ f4bec41). Batch
        // next21 slice 1: winner 6 (corpse) yields its ref too;
        // loot-after-scripted ordering is the E dispatch's job.
        return scanE(origin, direction).ref;
    }

    /**
     * Default activation of a retained placement by its CellRef
     * (interpretercontext.cpp:440-459 @ f4bec41): the same activate()
     * paths {@link #activateLooking} dispatches to. Returns the action
     * message, or null when the ref is not a door, container, or
     * takeable placement in this cell.
     */
    public String activateRef(io.github.jvmmw.esm.CellRef ref) {
        return activateRef(ref, null);
    }

    /**
     * As {@link #activateRef(io.github.jvmmw.esm.CellRef)} with the
     * activating actor's ref threaded to the trap sink (null = the
     * player activated, actiontrap.cpp:28-33 @ f4bec41): a fired
     * trap's touch lines target this actor, not a looked-at bystander.
     */
    public String activateRef(io.github.jvmmw.esm.CellRef ref,
                              io.github.jvmmw.esm.CellRef activatorRef) {
        if (ref == null) {
            return null;
        }
        for (DoorSwing.Placed p : doors.doors) {
            if (p.cellRef == ref) {
                String gated = applyLockGate(p.cellRef, "LockedDoor", false,
                    activatorRef == null, activatorRef);
                if (gated != null) {
                    return gated;
                }
                fireDoorSound(p);
                return doors.activate(new DoorSwing.Hit(p, 0f));
            }
        }
        for (ContainerOpen.Placed p : containers.containers) {
            if (p.cellRef == ref) {
                if (!p.opened && !p.moving) {
                    String gated = applyLockGate(p.cellRef, "LockedChest", false,
                        activatorRef == null, activatorRef);
                    if (gated != null) {
                        return gated;
                    }
                }
                lastOpenedContainer = p;
                return containers.activate(new ContainerOpen.Hit(p, 0f));
            }
        }
        for (ItemTake.Placed p : items.items) {
            if (p.cellRef == ref) {
                if (p.book) {
                    // Scripted Activate on a book re-enters the read
                    // action; the app opens the pane from
                    // lastOpenedBook like the container arm above.
                    lastOpenedBook = p;
                    return "";
                }
                String msg = items.activate(new ItemTake.Hit(p, 0f), lighting);
                if (!p.book && p.takeKey != null) {
                    takenKeys.add(p.takeKey);
                    lastTakenItem = p.refId;
                    lastTakenUnit = p.unit;
                }
                return msg;
            }
        }
        for (ActiPlaced p : activators) {
            if (p.cellRef == ref) {
                // Upstream Activator::activate is NullAction (activator.cpp:116-131 @ f4bec41).
                // Bed slice: the standard-action bed fallback records a
                // sleep decision for the app (see bedMessageFor); scripted
                // activation already ran first in AppActivation.
                return bedMessageFor(ref);
            }
        }
        // Batch-next21 slice 1 (A4): scripted Activate on a corpse
        // re-enters the standard loot action (interpretercontext.cpp:
        // 440-453 @ f4bec41); the app opens the pane from
        // lastOpenedContainer like the container arm above.
        if (mannequin != null) {
            ContainerOpen.Placed corpse = mannequin.corpseForRef(ref, cell);
            if (corpse != null) {
                lastOpenedContainer = corpse;
                return "";
            }
        }
        return null;
    }

    /**
     * Bed decision for one activator placement on the standard-action
     * path (activateFromEPick case 5, activateRef activator arm).
     * Scripted precedence is the caller's: the app E handler tries the
     * attached script before activateFromEPick, and AppActivation tries
     * it before activateRef, so a scripted bed that handled the
     * activation never reaches this fallback. The effective script id
     * mirrors AppWorld.scriptOf (ref-attached SCRI wins, else record).
     */
    private BedActivation.Decision bedDecisionFor(io.github.jvmmw.esm.CellRef ref) {
        EsmObject obj = null;
        if (ref != null && ref.refId != null && !ref.refId.isEmpty()
                && cell != null && cell.objects != null) {
            obj = cell.objects.get(ref.refId.toLowerCase(Locale.ROOT));
        }
        String scriptId = ref != null && ref.scriptId != null && !ref.scriptId.isEmpty()
            ? ref.scriptId
            : obj != null && obj.scriptId != null ? obj.scriptId : "";
        BedActivation.PlayerContext ctx = new BedActivation.PlayerContext(
            bedPlayerWerewolf != null && bedPlayerWerewolf.getAsBoolean(),
            bedEnemiesNearby != null && bedEnemiesNearby.getAsBoolean(),
            bedFactionRank, bedGlobalSet);
        return BedActivation.decide(
            obj != null && obj.rec != null && !obj.rec.isEmpty() ? obj.rec : "ACTI",
            ref == null ? "" : ref.refId,
            obj != null && obj.name != null ? obj.name : "",
            scriptId,
            ref == null ? "" : ref.owner,
            ref == null ? "" : ref.faction,
            ref == null ? -2 : ref.factionRank,
            ref == null ? "" : ref.globalVariable,
            ctx);
    }

    /** Standard-action result for one activator ref: records a SLEEP decision, else the refusal/empty message. */
    private String bedMessageFor(io.github.jvmmw.esm.CellRef ref) {
        BedActivation.Decision decision = bedDecisionFor(ref);
        if (decision.kind() == BedActivation.Kind.SLEEP) {
            lastBedSleep = decision;
        }
        return bedResultMessage(decision.kind());
    }

    /** Message line for one bed decision kind; SLEEP and fall-through stay "" (NullAction). */
    static String bedResultMessage(BedActivation.Kind kind) {
        return switch (kind) {
            case REFUSE_WEREWOLF -> "#{sWerewolfRefusal}";
            case REFUSE_ENEMIES -> "#{sNotifyMessage2}";
            default -> "";
        };
    }

    /** Remove a placed item the book window just took (same exit as ItemTake.activate). */
    public boolean takePlaced(ItemTake.Placed placed) {
        if (placed == null || !items.items.contains(placed)) {
            return false;
        }
        items.activate(new ItemTake.Hit(placed, 0f), lighting);
        takenKeys.add(placed.takeKey);
        lastTakenItem = placed.refId;
        lastTakenUnit = placed.unit;
        return true;
    }

    /** Dialogue Detected condition (filter.cpp:660-662 @ f4bec41): cached-roll awareness of the player by this NPC. */
    public boolean playerDetectedBy(EsmNpc npc) {
        return mannequin.playerDetectedBy(npc);
    }

    /** Crime witness snapshots near the player (mechanicsmanagerimp.cpp:1164-1170 @ f4bec41). */
    public java.util.List<NpcMannequin.CrimeView> crimeWitnessViews(float radius) {
        return mannequin.crimeWitnessViews(radius);
    }

    /** Crime listener wiring (assault/murder commits), set once per builder. */
    public void setCrimeListener(NpcMannequin.CrimeListener listener) {
        mannequin.setCrimeListener(listener);
    }

    /** Crime guard-reaction supplies (bounty, witness stamp, arrest dialogue). */
    public void setCrimeGuardSeams(java.util.function.IntSupplier bounty,
            java.util.function.Consumer<String> assign,
            java.util.function.Consumer<String> arrest) {
        mannequin.setCrimeBountySupplier(bounty);
        mannequin.setCrimeAssignFn(assign);
        mannequin.setCrimeArrestFn(arrest);
    }

    /** Turns the named NPC hostile (crime fight-engage). */
    public void setActorHostileById(String npcId) {
        mannequin.setActorHostileById(npcId);
    }

    /** Clears crime-driven hostility for the named NPC (paid-calm tick). */
    public void calmActorById(String npcId) {
        mannequin.calmActorById(npcId);
    }

    /** Live crime GMSTs for guard reactions. */
    public void setCrimeGmsts(io.github.jvmmw.actor.CrimeRules.Gmsts gmsts) {
        if (mannequin != null) {
            mannequin.setCrimeGmsts(gmsts);
        }
    }

    /** Live movement GMSTs for actor speeds. */
    public void setMovementGmsts(io.github.jvmmw.esm.MovementRules.Gmsts gmsts) {
        if (mannequin != null) {
            mannequin.setMovementGmsts(gmsts);
        }
    }

    /** Stamps the reported-murder flag on the named NPC (notifyMurder). */
    public void setActorMurderedById(String npcId) {
        if (mannequin != null) {
            mannequin.setActorMurderedById(npcId);
        }
    }

    /** OnMurder read half: the named NPC's murdered flag. */
    public boolean hasBeenMurderedById(String npcId) {
        return mannequin != null && mannequin.hasBeenMurderedById(npcId);
    }

    /** OnMurder clear half. */
    public void clearHasBeenMurderedById(String npcId) {
        if (mannequin != null) {
            mannequin.clearHasBeenMurderedById(npcId);
        }
    }

    /** Spawn-water proxy for the say() swimming guard. */
    public boolean actorSwimmingById(String npcId) {
        return mannequin != null && mannequin.actorSwimmingById(npcId);
    }

    /**
     * Dead NPC corpse under the crosshair when it wins the usual E arbitration
     * (a nearer door, container, living actor, or item still beats it), else
     * null. Checked before dialogue so the dead do not talk. Batch-next20
     * slice 1: wrapper over the single scanE pass — the corpse is now a
     * distinct 6th candidate, so a nearer living NPC beats a farther corpse
     * (before, the corpse reused the actor slot and always won).
     */
    public ContainerOpen.Placed corpseLootLooking(Vector3 origin, Vector3 direction) {
        return scanE(origin, direction).corpsePlaced;
    }

    /** Nearest living actor inside the swing's reach and front arc, or null for an air swing. */
    public SceneNode meleeTarget(float reach, Vector3 eyeGl, float fwdX, float fwdY) {
        return mannequin.meleeTarget(reach, eyeGl, fwdX, fwdY);
    }

    /** Whether the actor behind this placed node is paralyzed (hand-to-hand health damage check). */
    public boolean meleeTargetParalyzed(SceneNode target) {
        return mannequin != null && mannequin.targetParalyzed(target);
    }

    public boolean meleeTargetKnockedDown(SceneNode target) {
        return mannequin != null && mannequin.targetKnockedDown(target);
    }

    /** Live fatigue term for the NPC behind this record id, for barter pricing; full when not found. */
    public float npcFatigueTerm(String recordId) {
        return mannequin == null ? (float) CombatRules.FATIGUE_BASE : mannequin.npcFatigueTerm(recordId);
    }

    /** Resolve the player's swing on one actor. Null when the target is gone or dead. */
    public CombatRules.Strike playerStrike(SceneNode target, CombatRules.Fighter fighter,
                                           double raw, Random rng) {
        return mannequin.playerStrike(target, fighter, raw, rng);
    }

    /** Hand the app combat rolls used for projectile impacts. */
    public void setShotRng(Random rng) {
        shotRng = rng;
    }

    /** Difficulty setting source for elemental-shield scaling (combat.cpp:399 @ f4bec41). */
    /** Groundcover registry from GroundcoverStore (batch next25); null/empty disables the bake. */
    public void setGroundcoverRegistry(Map<String, String> registry) {
        groundcoverRegistry = registry == null ? Map.of() : registry;
    }

    public void setDifficultySupplier(java.util.function.IntSupplier supplier) {
        if (mannequin != null) {
            mannequin.setDifficultySupplier(supplier);
        }
    }

    /** Live processing-range feed for the mannequin (see NpcMannequin). */
    public void setProcessingRangeSupplier(java.util.function.Supplier<Float> supplier) {
        if (mannequin != null) {
            mannequin.setProcessingRangeSupplier(supplier);
        }
    }

    /**
     * Kill-time clock feed for the mannequin (see
     * {@code NpcMannequin.setDeathStampSupplier}): the app wires
     * {@code () -> new CellRespawnState.Stamp(calendar.getGameHour(),
     * calendar.getDaysPassed())} so {@code kill()} stamps
     * {@code mTimeOfDeath} and {@link #runActorRespawnPass} goes live.
     * Null clears it (deaths go unstamped, pass stays inert).
     */
    public void setDeathStampSupplier(
            java.util.function.Supplier<io.github.jvmmw.save.CellRespawnState.Stamp> supplier) {
        if (mannequin != null) {
            mannequin.setDeathStampSupplier(supplier);
        }
    }

    /** Batch BT: saved levlist spawn state feeding the actor
     * pass (SPAW/RESP capture; upstream decideLevList's
     * mSpawn arm). Null remainders clear it (absent rows read
     * not-pending, the pre-BT behavior). */
    private io.github.jvmmw.save.CellStateRemainders levListRemainders;
    private String levListCellKey;

    public void setLevListState(
            io.github.jvmmw.save.CellStateRemainders remainders, String cellKey) {
        levListRemainders = remainders;
        levListCellKey = cellKey;
    }

    private ForwardRenderer.ActorPositions actorPositionsCache;

    /** Cached mannequin-backed actor seam for water-ripple impulses. */
    public ForwardRenderer.ActorPositions actorPositions() {
        if (actorPositionsCache == null) {
            actorPositionsCache = new ForwardRenderer.ActorPositions() {
                @Override
                public int count() {
                    return mannequin.actorCount();
                }

                @Override
                public void positionTes(int i, float[] out) {
                    float[] p = mannequin.actorPositionTes(mannequin.actorRefAt(i));
                    if (p != null) {
                        out[0] = p[0];
                        out[1] = p[1];
                        out[2] = p[2];
                    }
                }
            };
        }
        return actorPositionsCache;
    }

    /** Derived-disposition source for aggro (mechanicsmanagerimp.cpp:1890 @ f4bec41). */
    public void setDerivedDispositionFn(
            java.util.function.Function<io.github.jvmmw.esm.EsmNpc, Integer> fn) {
        if (mannequin != null) {
            mannequin.setDerivedDispositionFn(fn);
        }
    }

    /** Spawn the player's released arrow in GL flight space. False when the pool is full. */
    public boolean spawnPlayerShot(float px, float py, float pz, float vx, float vy, float vz,
                                   double raw, CombatRules.Fighter attacker, EsmObject ammo,
                                   EsmObject weapon) {
        return projectiles.spawn(px, py, pz, vx, vy, vz, raw, attacker.skill, attacker.agility,
            attacker.luck, attacker.strength, (float) attacker.fatigueTerm,
            (float) attacker.weaponWeight, (float) attacker.attackStrength,
            (float) attacker.fortifyAttack, (float) attacker.blind, null, ammo, weapon);
    }

    /** Spawn the player's cast bolt in GL flight space. False when the pool is full. */
    public boolean spawnBolt(float px, float py, float pz, float vx, float vy, float vz,
                             EsmSpell spell, EsmMagicEffect[] mgefs,
                             float casterWillpower, float casterLuck, float casterFatigueTerm,
                             float casterUncappedChance) {
        return projectiles.spawnBolt(px, py, pz, vx, vy, vz, spell, mgefs,
            casterWillpower, casterLuck, casterFatigueTerm, casterUncappedChance, null);
    }

    /**
     * Identity-only non-player shooter for trap bolts (upstream caster =
     * trapSource, spellcasting.cpp:441 @ f4bec41): never in the scene, so
     * it matches no actor box; non-null is what marks the bolt
     * non-player-owned in ProjectilePool. Literal trap origin/direction
     * still needs ref/position plumbing (deferred).
     */
    private static final SceneNode TRAP_SHOOTER = new SceneNode();

    /** Spawn a trap-sourced bolt (non-player-owned). False when the pool is full. */
    public boolean spawnTrapBolt(float px, float py, float pz, float vx, float vy, float vz,
                                 EsmSpell spell, EsmMagicEffect[] mgefs,
                                 float casterWillpower, float casterLuck, float casterFatigueTerm,
                                 float casterUncappedChance) {
        return projectiles.spawnBolt(px, py, pz, vx, vy, vz, spell, mgefs,
            casterWillpower, casterLuck, casterFatigueTerm, casterUncappedChance, TRAP_SHOOTER);
    }

    /** TEMP chase diagnostic for the F3 dump. */
    /** Synthetic frmr counter for dynamically spawned refs (sleep interrupt). */
    private int spawnFrmr = -1000000;

    /**
     * OpenMW World::spawnRandomCreature (worldimp.cpp:3579-3595 @
     * f4bec41): roll {@code count} creatures from the sleep list and
     * place each 220 units ahead of the player, 30 up (safePlaceObject
     * direction 0 before its ground snap; the raycast direction
     * fallbacks are not mirrored). Returns how many landed.
     */
    public int spawnRandomCreature(String listId, int count, float tesX, float tesY, float tesZ,
                                   float dirX, float dirY, int playerLevel, java.util.Random rng) {
        if (cell == null || mannequin == null || listId == null || listId.isEmpty() || rng == null) {
            return 0;
        }
        EsmLevc list = cell.levc.get(listId.toLowerCase(java.util.Locale.ROOT));
        if (list == null) {
            return 0;
        }
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            String pick = LevelledCreatures.pick(list, playerLevel, rng, cell.levc, cell.creatures);
            if (pick == null || pick.isEmpty()) {
                continue;
            }
            EsmCreature crea = cell.creatures.get(pick.toLowerCase(java.util.Locale.ROOT));
            if (crea == null) {
                continue;
            }
            io.github.jvmmw.esm.CellRef ref = new io.github.jvmmw.esm.CellRef();
            ref.refId = crea.id;
            ref.frmr = spawnFrmr--;
            ref.pos[0] = tesX + dirX * 220f;
            ref.pos[1] = tesY + dirY * 220f;
            ref.pos[2] = tesZ + 30f;
            System.arraycopy(ref.pos, 0, ref.startPos, 0, 3);
            ref.rot[2] = (float) Math.atan2(-(tesX - ref.pos[0]), tesY - ref.pos[1]);
            ref.startRot[2] = ref.rot[2];
            try {
                SceneNode inst = mannequin.buildCreature(crea, ref, cell);
                int gx = (int) Math.floor(ref.pos[0] / 8192f);
                int gy = (int) Math.floor(ref.pos[1] / 8192f);
                tileNodes.getOrDefault(gridKeyOf(gx, gy), buildingRoot).addChild(inst);
                nodeByRef.put(ref, inst);
                spawned++;
            } catch (Exception e) {
                log.append("sleep spawn fail ").append(crea.id).append(' ').append(e.getMessage()).append('\n');
            }
        }
        return spawned;
    }

    /** Bulk rest for every loaded actor (batch next31 slice 7). */
    public void restLoadedActors(float hours, boolean sleep, float fRestMagicMult,
                                 float fFatigueReturnBase, float fFatigueReturnMult, float fEndFatigueMult,
                                 double timeScale) {
        if (mannequin != null) {
            mannequin.restLoadedActors(hours, sleep, fRestMagicMult,
                    fFatigueReturnBase, fFatigueReturnMult, fEndFatigueMult, timeScale);
        }
    }

    /** Bulk effect ageing for the instant rest paths (batch next31 slice 7). */
    public void tickActorEffects(float seconds) {
        if (mannequin != null) {
            mannequin.tickActorEffects(seconds);
        }
    }

    /** OpenMW Actors::getEnemiesNearby(player) delegate (actors.cpp:2273-2295 @ f4bec41). */
    public boolean enemiesNearby() {
        return mannequin != null && mannequin.enemiesNearby();
    }

    public String hostileSummary() {
        return mannequin == null ? "-" : mannequin.hostileSummary();
    }

    /** Every actor nearest-first, for the F3 file dump. */
    public String allActorsSummary() {
        return mannequin == null ? "-" : mannequin.allActorsSummary();
    }

    /** Live merchant inventory store for exact-entry barter, or null. */
    public io.github.jvmmw.esm.ContainerStore merchantStoreForNpc(String npcIdLower) {
        return mannequin == null ? null : mannequin.storeForNpc(npcIdLower);
    }

    /** Corpse-loot worn-visual sync after a pane take (see NpcMannequin). */
    public void onCorpseLootTaken(SceneNode placedNode, io.github.jvmmw.esm.EsmObject obj,
            String recordId, int count) {
        if (mannequin != null) {
            mannequin.onCorpseLootTaken(placedNode, obj, recordId, count);
        }
    }

    /** Saved merchant state source for respawned actors (batch 10). */
    public void setMerchantRestorer(
            java.util.function.Function<String, io.github.jvmmw.save.MerchantSection.MerchantState> restorer) {
        if (mannequin != null) {
            mannequin.setMerchantRestorer(restorer);
        }
    }

    /** Actor activation seam for AI Activate packages (batch 12). */
    public void setRefActivator(NpcMannequin.RefActivator activator) {
        if (mannequin != null) {
            mannequin.setRefActivator(activator);
        }
    }

    /** Knockdown GMSTs for actor strikes (batch 13). */
    public void setKnockdownGmsts(io.github.jvmmw.actor.KnockdownRules.Gmsts gmsts) {
        if (mannequin != null) {
            mannequin.setKnockdownGmsts(gmsts);
        }
    }

    // Scripted-AI seams (aiextensions.cpp @ f4bec41; batch next29 slice 2):
    // string ref ids in, mannequin state out. Null-safe throughout.

    /** True when an actor is spawned under this ref id. */
    public boolean hasActorByRefId(String refId) {
        return mannequin != null && mannequin.hasActorByRefId(refId);
    }

    /** Stacks one script package on the named actor (AiSequence::stack appends). */
    public void stackAiPackage(String refId, io.github.jvmmw.esm.AiPackage pack,
                               EsmFile.LoadedCell cell) {
        if (mannequin != null) {
            mannequin.stackAiPackageByRefId(refId, pack, cell);
        }
    }

    /** Front package type id, or -1 (GetCurrentAiPackage). */
    public int frontAiPackageTypeId(String refId) {
        return mannequin == null ? -1 : mannequin.frontAiPackageTypeId(refId);
    }

    /** AiSequence::isPackageDone (GetAIPackageDone). */
    public boolean aiPackageDone(String refId) {
        return mannequin != null && mannequin.aiPackageDoneByRefId(refId);
    }

    /** CreatureStats::isDead over the live actor. */
    public boolean actorDeadByRefId(String refId) {
        return mannequin != null && mannequin.actorDeadByRefId(refId);
    }

    /** Death-animation-finished probe (see mannequin DIFFERS note). */
    public boolean actorDeathAnimFinishedByRefId(String refId) {
        return mannequin != null && mannequin.actorDeathAnimFinishedByRefId(refId);
    }

    /** Script StartCombat engage (player target engages; see mannequin note). */
    public void startCombatByIds(String actorId, String targetId) {
        if (mannequin != null) {
            mannequin.startCombatByRefIds(actorId, targetId);
        }
    }

    /** Script StopCombat. */
    public void stopCombatById(String actorId) {
        if (mannequin != null) {
            mannequin.stopCombatByRefId(actorId);
        }
    }

    /** Combat target id ("player" while hostile-vs-player, else ""). */
    public String combatTargetId(String refId) {
        return mannequin == null ? "" : mannequin.combatTargetByRefId(refId);
    }

    /**
     * Live store for a script container holder: the actor inventory when
     * the id names a spawned actor, else the placed container with that
     * ref id. Null when neither exists (container opcodes stay inert).
     */
    public io.github.jvmmw.esm.ContainerStore containerStoreForHolder(String refId) {
        if (refId == null || refId.isEmpty()) {
            return null;
        }
        if (mannequin != null) {
            io.github.jvmmw.esm.ContainerStore store = mannequin.storeForActorRefId(refId);
            if (store != null) {
                return store;
            }
        }
        for (ContainerOpen.Placed placed : containers.containers) {
            if (refId.equalsIgnoreCase(placed.refId)
                    || placed.cellRef != null && refId.equalsIgnoreCase(placed.cellRef.refId)) {
                return placed.store;
            }
        }
        return null;
    }

    /** Scripted item units across live actor inventories. */
    public java.util.List<io.github.jvmmw.esm.ItemUnit> scriptedActorItems(EsmFile.LoadedCell cell) {
        return mannequin == null ? java.util.List.of() : mannequin.scriptedActorItems(cell);
    }

    /** TEMP wall hunt: nearest actors, for the F3 dump. */
    public String nearActorsSummary() {
        return mannequin == null ? "-" : mannequin.nearActorsSummary();
    }

    /** TEMP diagnostic: actor roots in the scene graph the mannequin does not know. */
    public String unregisteredSummary(com.badlogic.gdx.math.Vector3 eye) {
        java.util.List<SceneNode> roots = new java.util.ArrayList<>();
        if (buildingRoot != null) {
            collectActorRoots(buildingRoot, roots);
        }
        roots.sort((a, b) -> Float.compare(dist2(eye, a), dist2(eye, b)));
        StringBuilder out = new StringBuilder();
        int missing = 0;
        for (SceneNode root : roots) {
            if (mannequin != null && mannequin.hasPlaced(root)) {
                continue;
            }
            missing++;
            out.append(root.name).append(" d=").append((int) Math.sqrt(dist2(eye, root)))
                .append(" w=").append((int) root.world.val[12]).append(',')
                .append((int) root.world.val[13]).append(',').append((int) root.world.val[14])
                .append('\n');
        }
        out.append("count=").append(missing).append('/').append(roots.size()).append('\n');
        return out.toString();
    }

    private static void collectActorRoots(SceneNode node, java.util.List<SceneNode> out) {
        if (node.actor) {
            out.add(node);
            return;
        }
        for (SceneNode child : node.children) {
            collectActorRoots(child, out);
        }
    }

    private static float dist2(com.badlogic.gdx.math.Vector3 eye, SceneNode node) {
        float dx = eye.x - node.world.val[12];
        float dy = eye.y - node.world.val[13];
        float dz = eye.z - node.world.val[14];
        return dx * dx + dy * dy + dz * dz;
    }

    /** Arrows and bolts currently in flight (F3 readout). */
    public int activeShots() {
        return projectiles.activeShots();
    }


    /** Spawn shots NPC archers and casters queued during the mannequin update, then clear the queue. */
    private void drainPendingShots() {
        for (int i = 0; i < mannequin.pendingShotCount; i++) {
            if (mannequin.pendingShotSpell[i] != null) {
                projectiles.spawnBolt(mannequin.pendingShotPos[i * 3], mannequin.pendingShotPos[i * 3 + 1],
                    mannequin.pendingShotPos[i * 3 + 2], mannequin.pendingShotVel[i * 3],
                    mannequin.pendingShotVel[i * 3 + 1], mannequin.pendingShotVel[i * 3 + 2],
                    mannequin.pendingShotSpell[i], mannequin.pendingShotMgefs[i],
                    mannequin.pendingShotCasterWillpower[i], mannequin.pendingShotCasterLuck[i],
                    mannequin.pendingShotCasterFatigue[i], mannequin.pendingShotCasterUncapped[i],
                    mannequin.pendingShotShooter[i]);
                mannequin.pendingShotSpell[i] = null;
                mannequin.pendingShotMgefs[i] = null;
            } else {
                projectiles.spawn(mannequin.pendingShotPos[i * 3], mannequin.pendingShotPos[i * 3 + 1],
                    mannequin.pendingShotPos[i * 3 + 2], mannequin.pendingShotVel[i * 3],
                    mannequin.pendingShotVel[i * 3 + 1], mannequin.pendingShotVel[i * 3 + 2],
                    mannequin.pendingShotRaw[i], mannequin.pendingShotSkill[i],
                    mannequin.pendingShotAgility[i], mannequin.pendingShotLuck[i],
                    mannequin.pendingShotStrength[i], mannequin.pendingShotFatigueTerm[i],
                    mannequin.pendingShotWeaponWeight[i], mannequin.pendingShotDraw[i],
                    mannequin.pendingShotFortifyAttack[i], mannequin.pendingShotBlind[i],
                    mannequin.pendingShotShooter[i], mannequin.pendingShotAmmo[i],
                    mannequin.pendingShotWeapon[i]);
            }
        }
        mannequin.pendingShotCount = 0;
        mannequin.drainFlashes(projectiles);
    }

    /** Show one cast or impact glow flash at a GL point. */
    public void spawnFlash(float px, float py, float pz, int element) {
        projectiles.spawnFlash(px, py, pz, element);
    }

    /** Show one failed-cast fizzle puff at a GL point. */
    public void spawnFizzle(float px, float py, float pz) {
        projectiles.spawnFizzle(px, py, pz);
    }

    /** Take the last player-arrow impact. False when none landed since the last drain. */
    public boolean drainShotResult() {
        return mannequin.drainShotResult();
    }

    /** Placed node of the last drained player-arrow impact. */
    public SceneNode shotResultTarget() {
        return mannequin.shotResultTarget();
    }

    /** Health damage of the last drained player-arrow impact. */
    public float shotResultDamage() {
        return mannequin.shotResultDamage();
    }

    /** Whether the last drained player arrow connected. */
    public boolean shotResultHit() {
        return mannequin.shotResultHit();
    }

    /** Hand this frame's player snapshot and horizontal facing to the actors. */
    public void setPlayerFighter(CombatRules.Fighter fighter, float fwdX, float fwdY) {
        mannequin.setPlayerFighter(fighter, fwdX, fwdY);
    }

    /** Vitals of the actor built on this placed node, or null when not tracked here. */
    public io.github.jvmmw.actor.ActorVitals vitalsOf(SceneNode placed) {
        return mannequin.vitalsOf(placed);
    }

    private boolean avatarTried;

    /** Chosen race/sex feed for the third-person body; null (or an identity without a chosen race) keeps the heuristic template pick. */
    private io.github.jvmmw.actor.PlayerIdentity playerBodyIdentity;

    /**
     * Supplies the chosen race/sex/head/hair the third-person body
     * dresses from (the fields setPlayerRace writes onto the Player
     * record, mechanicsmanagerimp.cpp:426-447 @ f4bec41). While the
     * feed carries a race ({@link io.github.jvmmw.actor.PlayerBodyRules#useIdentity}),
     * the first build and every worn-only re-dress rebuild on that
     * identity instead of the heuristic male template; without a
     * feed the build paths below are exactly today's.
     */
    public void setPlayerBodyIdentity(io.github.jvmmw.actor.PlayerIdentity identity) {
        playerBodyIdentity = identity;
    }

    /** The race/sex feed last supplied, or null when none was. */
    public io.github.jvmmw.actor.PlayerIdentity playerBodyIdentity() {
        return playerBodyIdentity;
    }

    /** Player body at the feet (TES), facing yaw. Built once per cell on first call. */
    public void updatePlayerAvatar(float dt, float feetX, float feetY, float feetZ,
                                   float yaw, float speed, boolean visible,
                                   java.util.Collection<String> wornIds) {
        if (mannequin == null) {
            return;
        }
        if (!avatarTried) {
            avatarTried = true;
            try {
                // A loaded character's first build dresses from its worn
                // set; the template outfit is only the fresh-start stand-in.
                // With a race/sex feed the same two shapes build on the
                // chosen identity (setPlayerRace, mechanicsmanagerimp.cpp:
                // 426-447 @ f4bec41); the worn-set identity build goes
                // through the rebuild overload, whose dispose is a no-op
                // before the first build.
                SceneNode node;
                if (io.github.jvmmw.actor.PlayerBodyRules.useIdentity(playerBodyIdentity)) {
                    node = wornIds != null && !wornIds.isEmpty()
                        ? mannequin.rebuildPlayerAvatar(cell, playerBodyIdentity, wornIds)
                        : mannequin.buildPlayerAvatar(cell, playerBodyIdentity);
                } else {
                    node = wornIds != null && !wornIds.isEmpty()
                        ? mannequin.buildPlayerAvatar(cell, wornIds)
                        : mannequin.buildPlayerAvatar(cell);
                }
                if (node != null) {
                    buildingRoot.addChild(node);
                }
            } catch (Exception e) {
                log.append("player avatar fail ").append(e.getMessage()).append('\n');
            }
        }
        mannequin.updatePlayerAvatar(dt, feetX, feetY, feetZ, yaw, speed, visible);
    }

    /** Re-dress the player body from the worn item ids (equip/unequip). */
    public void rebuildPlayerAvatar(java.util.Collection<String> wornIds) {
        // With a race/sex feed the re-dress stays on the chosen body;
        // the worn-only mannequin path would re-pick the heuristic
        // template and lose the chosen race/sex on every equip.
        if (io.github.jvmmw.actor.PlayerBodyRules.useIdentity(playerBodyIdentity)) {
            rebuildPlayerAvatar(playerBodyIdentity, wornIds);
            return;
        }
        if (mannequin == null) {
            return;
        }
        try {
            SceneNode node = mannequin.rebuildPlayerAvatar(cell, wornIds);
            if (node != null && node.parent == null) {
                buildingRoot.addChild(node);
            }
            avatarTried = true;
        } catch (Exception e) {
            log.append("player avatar rebuild fail ").append(e.getMessage()).append('\n');
        }
    }

    /** Rebuild the player body from a chargen identity's race/head/hair. */
    public void rebuildPlayerAvatar(io.github.jvmmw.actor.PlayerIdentity identity,
                                    java.util.Collection<String> wornIds) {
        if (mannequin == null || identity == null) {
            return;
        }
        // Arm the feed so later worn-only re-dresses and per-cell
        // first builds stay on this identity without another call.
        playerBodyIdentity = identity;
        try {
            SceneNode node = mannequin.rebuildPlayerAvatar(cell, identity, wornIds);
            if (node != null && node.parent == null) {
                buildingRoot.addChild(node);
            }
            avatarTried = true;
        } catch (Exception e) {
            log.append("player avatar identity rebuild fail ").append(e.getMessage()).append('\n');
        }
    }

    private boolean fpAvatarTried;

    /** First-person body at the feet (TES), facing yaw. Built once per cell on first call while FP is on. */
    public void updateFirstPersonAvatar(float dt, float feetX, float feetY, float feetZ,
                                        float yaw, float speed, boolean visible,
                                        java.util.Collection<String> wornIds) {
        if (mannequin == null) {
            return;
        }
        if (!fpAvatarTried && visible) {
            fpAvatarTried = true;
            try {
                SceneNode node = wornIds != null && !wornIds.isEmpty()
                    ? mannequin.buildFirstPersonAvatar(cell, wornIds)
                    : mannequin.buildFirstPersonAvatar(cell);
                if (node != null) {
                    buildingRoot.addChild(node);
                }
            } catch (Exception e) {
                log.append("player fp avatar fail ").append(e.getMessage()).append('\n');
            }
        }
        mannequin.updateFirstPersonAvatar(dt, feetX, feetY, feetZ, yaw, speed, visible);
    }

    /** Re-dresses the first-person body on an identity's race (werewolf swap). */
    public void rebuildFirstPersonAvatar(io.github.jvmmw.actor.PlayerIdentity identity,
                                         java.util.Collection<String> wornIds) {
        if (mannequin == null || identity == null) {
            return;
        }
        try {
            SceneNode node = mannequin.rebuildFirstPersonAvatar(cell, identity, wornIds);
            if (node != null && node.parent == null) {
                buildingRoot.addChild(node);
            }
            fpAvatarTried = true;
        } catch (Exception e) {
            log.append("player fp avatar identity rebuild fail ").append(e.getMessage()).append('\n');
        }
    }

    /** Re-dresses the first-person body from the worn item ids. */
    public void rebuildFirstPersonAvatar(java.util.Collection<String> wornIds) {
        if (mannequin == null) {
            return;
        }
        try {
            SceneNode node = mannequin.rebuildFirstPersonAvatar(cell, wornIds);
            if (node != null && node.parent == null) {
                buildingRoot.addChild(node);
            }
            fpAvatarTried = true;
        } catch (Exception e) {
            log.append("player fp avatar rebuild fail ").append(e.getMessage()).append('\n');
        }
    }

    /** Turns FP animation routing on or off (camera mode lives in the app). */
    public void setFirstPersonActive(boolean active) {
        if (mannequin != null) {
            mannequin.setFirstPersonActive(active);
        }
    }

    /** FP camera anchor in GL space (Camera bone else Head); false when unavailable. */
    public boolean firstPersonCameraAnchor(float[] out) {
        return mannequin != null && mannequin.firstPersonCameraAnchor(out);
    }

    /** True once the player body has been built in this builder. */
    public boolean playerAvatarBuilt() {
        return mannequin != null && mannequin.playerAvatarBuilt();
    }

    /** Starting gear the avatar is dressed in, for seeding the player's carry. */
    public java.util.List<String> avatarSeedItemIds() {
        return mannequin == null ? java.util.List.of() : mannequin.avatarSeedItemIds();
    }

    /** Player swing clip on the avatar body. A null weapon means fists. */
    public void playerSwingAnim(EsmObject weapon, int attackType) {
        if (mannequin != null) {
            mannequin.playerSwingAnim(weapon, attackType);
        }
    }

    /** Player wind-up segment on the avatar (timed swing start). */
    public void playerWindUpAnim(EsmObject weapon, int attackType) {
        if (mannequin != null) {
            mannequin.playerWindUpAnim(weapon, attackType);
        }
    }

    /** Player release segment on the avatar (timed swing release). */
    public void playerReleaseAnim(EsmObject weapon, int attackType, float strength) {
        if (mannequin != null) {
            mannequin.playerReleaseAnim(weapon, attackType, strength);
        }
    }

    /** Player follow segment on the avatar (timed swing follow-through). */
    public void playerFollowAnim(EsmObject weapon, int attackType, float strength) {
        if (mannequin != null) {
            mannequin.playerFollowAnim(weapon, attackType, strength);
        }
    }

    /** Current time inside {@code group} on the player avatar, or -1. */
    public float playerAnimTime(String group) {
        return mannequin == null ? -1f : mannequin.playerAnimTime(group);
    }

    /** Time of {@code <group>: <event>} on the player avatar's kf, or -1. */
    public float playerTextKeyTime(String group, String event) {
        return mannequin == null ? -1f : mannequin.playerTextKeyTime(group, event);
    }

    /** The avatar's current clip reached its stop. */
    public boolean playerSwingAnimFinished() {
        return mannequin != null && mannequin.playerSwingAnimFinished();
    }

    /** Last player swing as weapon id:type:played group, for the F3 dump. */
    public String lastSwing() {
        return mannequin == null ? "-" : mannequin.lastSwing;
    }

    /** Player bow or crossbow clip on the avatar body: draw on begin, follow-through on release. */
    public void playerRangedAnim(EsmObject weapon, boolean release) {
        if (mannequin != null) {
            mannequin.playerRangedAnim(weapon, release);
        }
    }

    /** Player cast clip on the avatar body, by the spell's first line range name. */
    public void playerCastAnim(String firstRange) {
        if (mannequin != null) {
            mannequin.playerCastAnim(firstRange);
        }
    }

    /** Player Willpower hand-in beside the fighter snapshot, for target spell rolls. */
    public void setPlayerWillpower(float willpower) {
        mannequin.setPlayerWillpower(willpower);
    }

    /** Player vertical angle and swim or flight state for hit contact, handed in per frame. */
    public void setPlayerContactState(float verticalAngle, boolean swimmingOrFlying) {
        mannequin.setPlayerContactState(verticalAngle, swimmingOrFlying);
    }

    /** Player swimming state for NPC action ratings, handed in per frame. */
    public void setPlayerSwimming(boolean swimming) {
        if (mannequin != null) {
            mannequin.setPlayerSwimming(swimming);
        }
    }

    /** Proximity greeting dispatch (actors.cpp:541-548 @ f4bec41). */
    public void setGreetingListener(NpcMannequin.GreetingListener listener) {
        if (mannequin != null) {
            mannequin.setGreetingListener(listener);
        }
    }

    /** Player death for the greeting poll, handed in per frame. */
    public void setPlayerDead(boolean dead) {
        if (mannequin != null) {
            mannequin.setPlayerDead(dead);
        }
    }

    /** Player werewolf form and claw multiplier, handed in per frame. */
    public void setPlayerWerewolf(boolean werewolf, float clawMult) {
        if (mannequin != null) {
            mannequin.setPlayerWerewolf(werewolf, clawMult);
        }
    }

    /** Weather sun visibility for sun damage, handed in per frame. */
    public void setSunVisibility(float visibility) {
        if (mannequin != null) {
            mannequin.setSunVisibility(visibility);
        }
    }

    /** Player disease contraction notice (disease.hpp:68-84 @ f4bec41). */
    public void setDiseaseListener(NpcMannequin.DiseaseListener listener) {
        if (mannequin != null) {
            mannequin.setDiseaseListener(listener);
        }
    }

    /** Corpse-loot disease contact (actionopen.cpp:28 @ f4bec41). */
    public void diseaseContactFromCorpse(SceneNode placed) {
        if (mannequin != null) {
            mannequin.diseaseContactFromCorpse(placed);
        }
    }

    /** Whether the spawned NPC under this ref id is a werewolf. */
    public boolean actorWerewolf(String refId) {
        return mannequin != null && mannequin.actorWerewolf(refId);
    }

    /** Sets the werewolf flag on the spawned NPC under this ref id. */
    public void setActorWerewolf(String refId, boolean werewolf) {
        if (mannequin != null) {
            mannequin.setActorWerewolf(refId, werewolf);
        }
    }

    /** Werewolf kill count of the spawned NPC under this ref id. */
    public int actorWerewolfKills(String refId) {
        return mannequin == null ? 0 : mannequin.actorWerewolfKills(refId);
    }

    /** Vitals of the spawned NPC under this record id, or null when untracked. */
    public io.github.jvmmw.actor.ActorVitals actorVitalsByNpcId(String npcId) {
        return mannequin == null ? null : mannequin.vitalsByNpcId(npcId);
    }

    /** Applies the werewolf Acrobatics swap to the spawned NPC under this ref id. */
    public void applyActorWerewolfAcrobatics(String refId, float acrobaticsWerewolfValue) {
        if (mannequin != null) {
            mannequin.applyActorWerewolfAcrobatics(refId, acrobaticsWerewolfValue);
        }
    }

    /** Whether the actor under this scene node is a werewolf NPC. */
    public boolean targetWerewolf(SceneNode placed) {
        return mannequin != null && mannequin.targetWerewolf(placed);
    }

    // Pickpocket victim reads by ref id (npc.cpp:869-898 @ f4bec41).

    public boolean actorKnockedDown(String refId) {
        return mannequin != null && mannequin.actorKnockedDown(refId);
    }

    public boolean actorInCombatWithPlayer(String refId) {
        return mannequin != null && mannequin.actorInCombatWithPlayer(refId);
    }

    public SceneNode actorNodeForRefId(String refId) {
        return mannequin == null ? null : mannequin.actorNodeForRefId(refId);
    }

    public io.github.jvmmw.esm.ContainerStore actorStoreForRefId(String refId) {
        return mannequin == null ? null : mannequin.storeForActorRefId(refId);
    }


    /** Victim roll inputs {agility, luck, sneak, fatigue term}, or null. */
    public float[] actorPickpocketStats(String refId) {
        return mannequin == null ? null : mannequin.actorPickpocketStats(refId);
    }

    /** Transformation purge of temporary player effects. */
    public void purgePlayerTemporaryEffects() {
        if (mannequin != null) {
            mannequin.purgePlayerTemporaryEffects();
        }
    }

    /** Player pooled item instances and worn slots, owned by the app. */
    public void setPlayerItemState(java.util.Map<String, io.github.jvmmw.esm.ItemInstance> items,
                                   java.util.Map<Integer, String> wornSlots) {
        if (mannequin != null) {
            mannequin.setPlayerItemState(items, wornSlots);
        }
    }

    private ContainerStore playerItemStore;
    private java.util.Map<Integer, ItemUnit> playerWornUnits;

    /**
     * Store-based player item state (wire_perunit T20). Retained here
     * until the mannequin grows the matching setter (T19); the legacy
     * pooled-map overload above stays live for current callers.
     */
    public void setPlayerItemState(ContainerStore store,
                                   java.util.Map<Integer, ItemUnit> wornSlots) {
        playerItemStore = store;
        playerWornUnits = wornSlots;
        if (mannequin != null) {
            mannequin.setPlayerItemState(store, wornSlots);
        }
    }

    /** Player store handed in beside the legacy pooled-map overload, or null. */
    public ContainerStore getPlayerItemStore() {
        return playerItemStore;
    }

    /** Worn slot-to-unit map handed in beside the legacy overload, or null. */
    public java.util.Map<Integer, ItemUnit> getPlayerWornUnits() {
        return playerWornUnits;
    }

    /** True once when a worn-slot break changed the app's worn map. */
    public boolean consumePlayerWornChanged() {
        return mannequin != null && mannequin.consumePlayerWornChanged();
    }

    /** Player sneak avoid-notice trains since the last drain. */
    public int drainSneakAvoidNotice() {
        return mannequin == null ? 0 : mannequin.drainSneakAvoidNotice();
    }

    /** Player striking-enchantment trains since the last drain. */
    public int drainEnchantStrikes() {
        return mannequin == null ? 0 : mannequin.drainEnchantStrikes();
    }

    /** Player skills, attributes, pools, and held state for enemy AI ratings, handed in per frame. */
    public void setPlayerRatingState(int[] skills, int[] attributes, float encumbrance, float capacity,
                                     float magickaCurrent, int drawState,
                                     boolean hasArmor, boolean hasWeapon) {
        if (mannequin != null) {
            mannequin.setPlayerRatingState(skills, attributes, encumbrance, capacity,
                magickaCurrent, drawState, hasArmor, hasWeapon);
        }
    }

    /** Airborne state for the avatar jump clip, handed in per frame. */
    public void setPlayerAirborneState(boolean airborne) {
        if (mannequin != null) {
            mannequin.setPlayerAirborne(airborne);
        }
    }

    /** Sneak stance for the avatar idle pose, handed in per frame. */
    public void setPlayerSneakingState(boolean sneaking) {
        if (mannequin != null) {
            mannequin.setPlayerSneaking(sneaking);
        }
    }

    /** Tick the player's effect instances on the player's vitals and stat pools. */
    public void tickPlayerEffects(float dt, io.github.jvmmw.actor.ActorVitals vitals,
                                  io.github.jvmmw.actor.ActorStats stats) {
        if (mannequin != null) {
            mannequin.tickPlayerEffects(dt, vitals, stats);
        }
    }

    /** Worn constant effects and spell-store grants for the player. */
    public void refreshPlayerConstantEffects(java.util.List<io.github.jvmmw.actor.WornConstantEffects.Grant> worn,
                                             java.util.Map<String, EsmSpell> known,
                                             EsmMagicEffect[] mgefs) {
        if (mannequin != null) {
            mannequin.refreshPlayerConstantEffects(worn, known, mgefs);
        }
    }

    /** Live player instances for read-only diagnostics. */
    /** Worldspace key for the navmesh debug publisher (NavmeshDb.worldspace). */
    public String navWorld() {
        return navWorld;
    }

    /** Live actors for the debug path publisher (actorspaths.cpp @ f4bec41). */
    public java.util.List<NpcMannequin.NpcActor> debugActors() {
        return mannequin == null ? java.util.List.of() : mannequin.actors();
    }

    // Lua service pass-throughs (plain data; see NpcMannequin).
    public java.util.List<io.github.jvmmw.esm.CellRef> luaActorCellRefs() {
        return mannequin == null ? java.util.List.of() : mannequin.actorCellRefs();
    }

    public java.util.List<String> luaActorSpellIds(io.github.jvmmw.esm.CellRef ref) {
        return mannequin == null ? java.util.List.of() : mannequin.actorSpellIds(ref);
    }

    public float[] luaActorPositionTes(io.github.jvmmw.esm.CellRef ref) {
        return mannequin == null ? null : mannequin.actorPositionTes(ref);
    }

    public boolean luaActorAlive(io.github.jvmmw.esm.CellRef ref) {
        return mannequin != null && mannequin.actorAlive(ref);
    }

    public boolean luaActorHasAnimationGroup(io.github.jvmmw.esm.CellRef ref, String group) {
        return mannequin != null && mannequin.actorHasAnimationGroup(ref, group);
    }

    public String luaActorCurrentGroup(io.github.jvmmw.esm.CellRef ref) {
        return mannequin == null ? null : mannequin.actorCurrentGroup(ref);
    }

    public io.github.jvmmw.actor.Spells luaActorSpells(io.github.jvmmw.esm.CellRef ref) {
        return mannequin == null ? null : mannequin.actorSpells(ref);
    }

    public float luaActorAnimTime(io.github.jvmmw.esm.CellRef ref, String group) {
        return mannequin == null ? -1f : mannequin.actorAnimTime(ref, group);
    }

    public float luaActorTextKeyTime(io.github.jvmmw.esm.CellRef ref, String key) {
        return mannequin == null ? -1f : mannequin.actorTextKeyTime(ref, key);
    }

    public boolean luaTeleportActorTo(io.github.jvmmw.esm.CellRef ref, float x, float y, float z) {
        return mannequin != null && mannequin.teleportActorTo(ref, x, y, z);
    }

    public void setLuaDeathListener(NpcMannequin.DeathListener listener) {
        if (mannequin != null) {
            mannequin.setDeathListener(listener);
        }
    }

    public void setLuaHitListener(NpcMannequin.HitListener listener) {
        if (mannequin != null) {
            mannequin.setHitListener(listener);
        }
    }

    public java.util.List<io.github.jvmmw.actor.EffectInstance> playerEffectsLive() {
        return mannequin == null ? java.util.List.of() : mannequin.playerEffectsLive();
    }

    /** Live instances on the player (F3 readout). */
    public int playerEffectCount() {
        return mannequin == null ? 0 : mannequin.playerEffectCount();
    }

    /** Drop every player instance (death respawn, cell change). */
    public void clearPlayerEffects() {
        if (mannequin != null) {
            mannequin.clearPlayerEffects();
        }
    }

    /** Whether the player may cast this spell again under the non-recastable rule. */
    public boolean playerCanRecast(EsmSpell spell, EsmMagicEffect[] mgefs) {
        return mannequin != null && mannequin.playerCanRecast(spell, mgefs);
    }

    /** Rolled sum over the player list for one effect kind (cast chance sound and silence). */
    /** Aggregated magnitude of one effect kind on one NPC by record id. */
    public float npcEffectAggregate(String npcIdLower, int effectId) {
        return mannequin == null ? 0f : mannequin.npcEffectAggregate(npcIdLower, effectId);
    }

    public float playerEffectAggregate(int effectId) {
        return mannequin == null ? 0f : mannequin.playerEffectAggregate(effectId);
    }

    /** Spell lines landing on the player list at one range filter. */
    public void applyPlayerSpell(java.util.List<EsmEffect> lines, int rangeFilter,
                                 EsmMagicEffect[] mgefs, String sourceId,
                                 MagicRules.Caster caster, boolean selfCast, boolean stackable) {
        if (mannequin != null) {
            mannequin.applyPlayerSpell(lines, rangeFilter, mgefs, sourceId, caster, selfCast, stackable);
        }
    }

    /** Beyond-range trap splash around the trap feet (TES coords, actiontrap.cpp:20-27 @ f4bec41). */
    public void trapExplodeAt(float tesX, float tesY, float tesZ, EsmSpell spell,
                              EsmMagicEffect[] mgefs, MagicRules.Caster caster) {
        if (mannequin != null) {
            mannequin.trapExplodeAt(tesX, tesY, tesZ, spell, mgefs, caster);
        }
    }

    /** Touch lines delivered into the melee reach arc. False when the victim is gone or dead. */
    public boolean touchStrike(SceneNode target, java.util.List<EsmEffect> lines,
                               EsmMagicEffect[] mgefs, String sourceId, MagicRules.Caster caster) {
        return mannequin != null && mannequin.touchStrike(target, lines, mgefs, sourceId, caster);
    }

    /** Touch strike with resolved caster flags (trap sources: actor.TrapTouchRules). */
    public boolean touchStrike(SceneNode target, java.util.List<EsmEffect> lines,
                               EsmMagicEffect[] mgefs, String sourceId, MagicRules.Caster caster,
                               io.github.jvmmw.actor.TrapTouchRules.Decision flags) {
        return mannequin != null && mannequin.touchStrike(target, lines, mgefs, sourceId, caster, flags);
    }

    /** The player's landed when-strikes weapon enchantment on one victim. */
    public boolean applyWeaponEnchantByPlayer(SceneNode victim, EsmObject weapon, boolean projectileFree) {
        return mannequin != null && mannequin.applyWeaponEnchantByPlayer(victim, weapon, projectileFree);
    }

    /** Take the last landed player bolt. False when none landed since the last drain. */
    public boolean drainSpellResult() {
        return mannequin != null && mannequin.drainSpellResult();
    }

    /** Placed node of the last drained player bolt. */
    public SceneNode spellResultTarget() {
        return mannequin == null ? null : mannequin.spellResultTarget();
    }

    /** Player health damage from actor strikes since the last drain. Clears on read. */
    public float drainPlayerDamage() {
        return mannequin.drainPlayerDamage();
    }

    /** Per-strike player knockdown rolls since the last drain. Clears on read. */
    public java.util.List<float[]> drainPlayerKnockdownStrikes() {
        return mannequin.drainPlayerKnockdownStrikes();
    }

    /** Player magicka restored by spell absorption since the last drain. Clears on read. */
    public float drainPlayerMagicka() {
        return mannequin.drainPlayerMagicka();
    }

    /** Player block fatigue from actor strikes since the last drain. Clears on read. */
    public float drainBlockFatigue() {
        return mannequin.drainBlockFatigue();
    }

    /** Player blocks since the last drain. Clears on read. */
    public int drainBlockHits() {
        return mannequin.drainBlockHits();
    }

    /** Player armor hits since the last drain. Clears on read. */
    public int drainArmorHits() {
        return mannequin.drainArmorHits();
    }

    /** Every actor goes passive and cooldowns clear (player death respawn). */
    public void clearHostiles() {
        mannequin.clearHostiles();
    }

    /** The loaded cell record (dialogue data, spawn names), or null. */
    public EsmFile.LoadedCell loadedCell() {
        return cell;
    }

    public int refCount() {
        return cell == null ? 0 : cell.refs.size();
    }

    public int refIndex() {
        return refIndex;
    }

    public int landCount() {
        if (cell == null || cell.interior) {
            return 0;
        }
        if (!cell.lands.isEmpty()) {
            return cell.lands.size();
        }
        return cell.land == null ? 0 : 1;
    }

    public int landIndex() {
        return landIndex;
    }

    public String gpuPhase() {
        if (cell == null) {
            return "";
        }
        if (!finished) {
            if (!cell.interior && landIndex < landCount()) {
                return "loading land " + landIndex + "/" + landCount();
            }
            if (gpu <= 1 && refIndex < refCount()) {
                return "loading models " + refIndex + "/" + Math.max(1, refCount());
            }
            if (!cell.interior && colOrder.size() > 1) {
                int done = Math.min(colTile, colOrder.size());
                return "loading collision " + done + "/" + colOrder.size();
            }
            return "loading collision";
        }
        if (bulletLive && colTile < colOrder.size()) {
            return "loading collision " + colTile + "/" + colOrder.size();
        }
        return "loading models " + refIndex + "/" + Math.max(1, refCount());
    }

    /**
     * Build-phase fraction for the loading bar: land 0..0.3, models
     * 0.3..0.8, collision 0.8..1 (mirrors the gpuPhase() stages).
     * Interiors skip the land band, so models start at 0.3 there too.
     */
    public float loadFraction() {
        if (cell == null) {
            return 0f;
        }
        if (finished && !(bulletLive && colTile < colOrder.size())) {
            return 1f;
        }
        if (!cell.interior && landIndex < landCount()) {
            return 0.3f * landIndex / Math.max(1, landCount());
        }
        if (refIndex < refCount()) {
            return 0.3f + 0.5f * refIndex / Math.max(1, refCount());
        }
        if (!cell.interior && colOrder.size() > 1) {
            return 0.8f + 0.2f * Math.min(colTile, colOrder.size()) / colOrder.size();
        }
        return 0.85f;
    }

    public float tileProgress(int gx, int gy) {
        if (cell == null || cell.interior || cell.tiles.isEmpty()) {
            return 0f;
        }
        EsmFile.GridTile tile = null;
        int idx = -1;
        for (int i = 0; i < cell.tiles.size(); i++) {
            EsmFile.GridTile candidate = cell.tiles.get(i);
            if (candidate.gridX == gx && candidate.gridY == gy) {
                tile = candidate;
                idx = i;
                break;
            }
        }
        if (tile == null) {
            return 0f;
        }
        if (finished) {
            return 1f;
        }
        if (landIndex <= idx) {
            return 0f;
        }
        if (tile.refs <= 0) {
            return 1f;
        }
        int done = Math.max(0, Math.min(tile.refs, refIndex - tile.refStart));
        return 0.25f + 0.75f * (done / (float) tile.refs);
    }

    /** False means this ref is waiting on the worker. The caller retries it next frame. */
    /** OpenMW object-paging size rule (phase 66): keep objects at least 1% of their distance. */
    static boolean farStatKept(float boundRadius, float dist) {
        return boundRadius >= 0.01f * dist;
    }

    /**
     * Relaxed size rule for groundcover tufts (batch next25): the 1% far
     * rule culls most grass cards beyond ~5k units, so merged grass keeps
     * at 0.1% of its distance from the center cell instead. The hard
     * render-distance cap lives in ForwardRenderer.
     */
    static boolean groundcoverKeep(float boundRadius, float dist) {
        // Multiply form: 0.001f * dist rounds just past exact decimal
        // thresholds at large distances (100f at 100000 breaks >=).
        return boundRadius * 1000f >= dist;
    }

    // OpenMW apps/openmw/mwworld/cellstore.cpp:286-290 @ f4bec41:
    // a restored disabled ref is removed from the scene at load
    // (the store keeps the ref). Pure predicate; place() gates on it.
    static boolean shouldPlace(CellRef ref) {
        return ref != null && !ref.deleted && !ref.refId.isEmpty()
            && !EsmFile.isHiddenMarker(ref.refId) && ref.enabled;
    }

    /** True only when the enabled flag alone is why this ref is skipped. */
    static boolean isDisabledOnlySkip(CellRef ref) {
        return ref != null && !ref.enabled && !ref.deleted && !ref.refId.isEmpty()
            && !EsmFile.isHiddenMarker(ref.refId);
    }

    // OpenMW apps/openmw/mwworld/worldimp.cpp:758-785 @ f4bec41
    // (World::disable): stash the removed placement and hide its
    // node. False with no mutation on null ref/placed/maps, map
    // miss, or already stashed (double-disable guard).
    static boolean stashRefForDisable(IdentityHashMap<CellRef, SceneNode> nodeByRef,
            IdentityHashMap<CellRef, Object> disabledStash, CellRef ref, Object placed) {
        if (ref == null || placed == null || nodeByRef == null || disabledStash == null) {
            return false;
        }
        SceneNode node = nodeByRef.get(ref);
        if (node == null || disabledStash.containsKey(ref)) {
            return false;
        }
        disabledStash.put(ref, placed);
        node.visible = false;
        return true;
    }

    // OpenMW apps/openmw/mwworld/worldimp.cpp:718-738 @ f4bec41
    // (World::enable): consume the stash, show the node, hand back
    // the stashed placement. Null with no mutation on miss.
    static Object consumeRefForEnable(IdentityHashMap<CellRef, SceneNode> nodeByRef,
            IdentityHashMap<CellRef, Object> disabledStash, CellRef ref) {
        if (ref == null || nodeByRef == null || disabledStash == null
                || !disabledStash.containsKey(ref)) {
            return null;
        }
        Object placed = disabledStash.remove(ref);
        SceneNode node = nodeByRef.get(ref);
        if (node != null) {
            node.visible = true;
        }
        return placed;
    }

    /**
     * Flip the enabled flag on every light bound to {@code ref}
     * (identity match; list membership untouched), returning the
     * changed count. Null list/ref -> 0 with no mutation, mirroring
     * the stash-statics guard contract. In-memory analogue of the
     * worldimp.cpp:758-785/718-738 @ f4bec41 scene removal/re-add:
     * membership is detach/reattach's job (item lights); the flag
     * covers lights that stay listed.
     */
    static int setLightsEnabled(List<CellLight> lights, CellRef ref, boolean enable) {
        if (lights == null || ref == null) {
            return 0;
        }
        int changed = 0;
        for (CellLight light : lights) {
            if (light != null && light.cellRef == ref && light.enabled != enable) {
                light.enabled = enable;
                changed++;
            }
        }
        return changed;
    }

    // OpenMW apps/openmw/mwworld/worldimp.cpp:718-738 @ f4bec41
    // (World::enable): a never-placed ref (disabled at load) queues
    // for live placement instead of consuming a stash. Pure
    // predicate mirroring the stash statics: false with no mutation
    // on nulls, on placed/stashed/queued identity hits, or when any
    // shouldPlace factor fails. The caller enqueues; this never does.
    static boolean shouldQueueLivePlace(IdentityHashMap<CellRef, SceneNode> nodeByRef,
            IdentityHashMap<CellRef, Object> disabledStash, Collection<CellRef> queue, CellRef ref) {
        if (ref == null || nodeByRef == null || disabledStash == null || queue == null) {
            return false;
        }
        if (!shouldPlace(ref) || nodeByRef.containsKey(ref) || disabledStash.containsKey(ref)) {
            return false;
        }
        for (CellRef queued : queue) {
            if (queued == ref) {
                return false;
            }
        }
        return true;
    }

    /**
     * Stash keys whose placement is a door or container: the lock
     * harvest reads these CellRefs directly because a stashed
     * placement has left its registry, and the key is the identical
     * loaded ref whose lock fields unlock mutates. Keys are the
     * source of truth, never {@code value.cellRef}. Fresh mutable
     * copy; empty on null/empty stash.
     */
    static List<CellRef> stashedLockRefs(IdentityHashMap<CellRef, Object> stash) {
        List<CellRef> refs = new ArrayList<>();
        if (stash == null) {
            return refs;
        }
        for (Map.Entry<CellRef, Object> e : stash.entrySet()) {
            if (e.getValue() instanceof DoorSwing.Placed
                    || e.getValue() instanceof ContainerOpen.Placed) {
                refs.add(e.getKey());
            }
        }
        return refs;
    }

    /** Stashed door/container refs for the lock harvest (read-only snapshot). */
    public List<CellRef> stashedLockRefs() {
        return stashedLockRefs(disabledStash);
    }

    // OpenMW apps/openmw/mwrender/objectpaging.cpp:1040-1043 @ f4bec41
    // (enableObject known-state miss -> no rebuild): a far toggle
    // needs a rebuild only when chunk membership and the live flag differ.
    static boolean farToggleNeedsRebuild(boolean visualEnabled, boolean enabledNow) {
        return visualEnabled != enabledNow;
    }

    /**
     * Retained far records that render now: in-chunk truth AND
     * live-enabled, in retained order. Null-safe (null list or
     * predicate -> empty; null element or null ref skipped).
     */
    static List<FarPlacement> farRebuildFilter(List<FarPlacement> retained,
            java.util.function.Predicate<CellRef> enabledNow) {
        List<FarPlacement> kept = new ArrayList<>();
        if (retained == null || enabledNow == null) {
            return kept;
        }
        for (FarPlacement p : retained) {
            if (p != null && p.ref != null && p.visualEnabled && enabledNow.test(p.ref)) {
                kept.add(p);
            }
        }
        return kept;
    }

    /**
     * Retain one far record in both maps; the same ref identity
     * replaces its tile-list record (step() mesh-wait retries).
     * False with no mutation on nulls (either map, placement, ref).
     */
    static boolean retainFarPlacement(Map<Long, List<FarPlacement>> byTile,
            IdentityHashMap<CellRef, FarPlacement> byRef, long tileKey, FarPlacement placement) {
        if (byTile == null || byRef == null || placement == null || placement.ref == null) {
            return false;
        }
        FarPlacement previous = byRef.put(placement.ref, placement);
        if (previous == placement) {
            return true;
        }
        List<FarPlacement> tile = byTile.computeIfAbsent(tileKey, k -> new ArrayList<>());
        if (previous != null) {
            tile.remove(previous);
        }
        tile.add(placement);
        return true;
    }

    /**
     * Live in-session Enable/Disable for near (parented-node) refs
     * (worldimp.cpp:718-738/758-785 @ f4bec41; scene.cpp:1056-1079
     * mechanics/physics/render cleanup). Stage 1: the node stays
     * parented with visible=false instead of ItemTake's detach, so
     * kept-tile transfer keeps working; the placement identity-leaves
     * its registry and its Bullet body, and returns on enable.
     * Enable of a never-placed (load-disabled) near ref queues a
     * stage-1.5 live placement drained in update() (worldimp.cpp
     * addObjectToScene analogue). Far refs (stage 2) flip retained
     * chunk membership and queue a one-tile rebuild instead; marker
     * refs stay flag-only until rebuild. Double-disable and enable
     * with neither stash nor queue hit are no-ops. The ref's own
     * CellLights flip their enabled flag with the toggle (dark on
     * disable, lit on enable; flicker frozen while disabled).
     */
    public void setRefEnabled(CellRef ref, boolean enable) {
        if (ref == null) {
            return;
        }
        FarPlacement far = farRetainedByRef.get(ref);
        if (far != null) {
            // Stage 2 (objectpaging.cpp:1040-1043 @ f4bec41): far refs flip
            // chunk membership only; never the near stash/queue paths.
            // Culled/taken/failed records stay out of every rebuild.
            if (farToggleNeedsRebuild(far.visualEnabled, enable)) {
                far.visualEnabled = enable && !far.culled;
                long tileKey = gridKeyOf(LandRecord.cellGrid(ref.pos[0]), LandRecord.cellGrid(ref.pos[1]));
                if (!pendingFarRebuild.contains(tileKey)) {
                    pendingFarRebuild.addLast(tileKey);
                }
            }
            return;
        }
        if (!enable) {
            if (disabledStash.containsKey(ref)) {
                return;
            }
            SceneNode node = nodeByRef.get(ref);
            if (node == null) {
                return;
            }
            Object placed = findStashable(ref, node);
            if (stashRefForDisable(nodeByRef, disabledStash, ref, placed)) {
                detachPlaced(placed);
                setLightsEnabled(lighting.lights, ref, false);
                BulletWorld.remove(node);
                // Batch-next20 slice 2: drop the ref's recast chunks
                // so NPC paths stop detouring around the invisible
                // geometry (worldimp.cpp:758-785 -> scene.cpp:
                // 1056-1079 @ f4bec41). Gate mirrors drainLivePlace's
                // liveAppend; interior/pre-bakeDone converge on reload.
                if (navBakeDone && cell != null && !cell.interior) {
                    String navWorld = NavmeshDb.worldspace(cell);
                    java.util.List<com.badlogic.gdx.math.collision.BoundingBox> boxes =
                        recastTris.removeSnapsByOwner(ref);
                    for (com.badlogic.gdx.math.collision.BoundingBox box : boxes) {
                        enqueueLiveRebake(navWorld, box);
                    }
                    if (!boxes.isEmpty()) {
                        recastRemoved.add(ref);
                    }
                }
            }
            return;
        }
        Object placed = consumeRefForEnable(nodeByRef, disabledStash, ref);
        if (placed == null) {
            // Stage 1.5: never-placed ref queues for live placement in update().
            if (shouldQueueLivePlace(nodeByRef, disabledStash, pendingLivePlace, ref)) {
                pendingLivePlace.addLast(ref);
            }
            return;
        }
        reattachPlaced(placed);
        setLightsEnabled(lighting.lights, ref, true);
        SceneNode node = nodeByRef.get(ref);
        if (node != null) {
            for (CollisionMesh.Pending pnd : pendingCol) {
                if (pnd.node == node) {
                    BulletWorld.adopt(BulletWorld.cookObject(pnd));
                    break;
                }
            }
            // Batch-next20 slice 2: re-append the recast tris only
            // when the disable actually removed them (consumed here,
            // so a second enable cannot double-append; when removal
            // was gated off the chunks are still present).
            if (recastRemoved.remove(ref) && navBakeDone && cell != null && !cell.interior) {
                String navWorld = NavmeshDb.worldspace(cell);
                boolean refreshed = false;
                for (CollisionMesh.Pending pnd : pendingCol) {
                    if (pnd.node == node) {
                        if (!refreshed && node.parent != null) {
                            node.updateWorld(node.parent.world);
                            refreshed = true;
                        }
                        appendRecastForPending(ref, pnd, navWorld);
                    }
                }
            }
            node.moved = true;
        }
    }

    /** The object to stash for a disable: actor, registry placement, or the node itself. */
    private Object findStashable(CellRef ref, SceneNode node) {
        NpcMannequin.NpcActor actor = mannequin.removeActorByRef(ref);
        if (actor != null) {
            return actor;
        }
        for (DoorSwing.Placed d : doors.doors) {
            if (d.cellRef == ref) {
                return d;
            }
        }
        for (ContainerOpen.Placed c : containers.containers) {
            if (c.cellRef == ref) {
                return c;
            }
        }
        for (ItemTake.Placed i : items.items) {
            if (i.cellRef == ref) {
                return i;
            }
        }
        for (ActiPlaced a : activators) {
            if (a.cellRef == ref) {
                return a;
            }
        }
        // STAT / light-stub: nothing registered; the node is the sentinel.
        return node;
    }

    /** Identity-remove a stashed placement from its registry (actor already removed). */
    private void detachPlaced(Object placed) {
        if (placed instanceof DoorSwing.Placed d) {
            identityRemove(doors.doors, d);
        } else if (placed instanceof ContainerOpen.Placed c) {
            identityRemove(containers.containers, c);
            if (lastOpenedContainer == c) {
                lastOpenedContainer = null;
            }
        } else if (placed instanceof ItemTake.Placed i) {
            identityRemove(items.items, i);
            if (i.light != null) {
                lighting.lights.remove(i.light);
            }
        } else if (placed instanceof ActiPlaced a) {
            identityRemove(activators, a);
        }
    }

    /** Identity re-add of the same stashed object to its registry (swing/store/light state kept). */
    private void reattachPlaced(Object placed) {
        if (placed instanceof NpcMannequin.NpcActor actor) {
            mannequin.restoreActor(actor);
        } else if (placed instanceof DoorSwing.Placed d) {
            if (!containsIdentity(doors.doors, d)) {
                doors.doors.add(d);
            }
        } else if (placed instanceof ContainerOpen.Placed c) {
            if (!containsIdentity(containers.containers, c)) {
                containers.containers.add(c);
            }
        } else if (placed instanceof ItemTake.Placed i) {
            if (!containsIdentity(items.items, i)) {
                items.items.add(i);
            }
            if (i.light != null && !lighting.lights.contains(i.light)) {
                lighting.lights.add(i.light);
            }
        } else if (placed instanceof ActiPlaced a) {
            if (!containsIdentity(activators, a)) {
                activators.add(a);
            }
        }
    }

    private static <T> void identityRemove(List<T> list, T entry) {
        Iterator<T> it = list.iterator();
        while (it.hasNext()) {
            if (it.next() == entry) {
                it.remove();
                return;
            }
        }
    }

    private static <T> boolean containsIdentity(List<T> list, T entry) {
        for (T candidate : list) {
            if (candidate == entry) {
                return true;
            }
        }
        return false;
    }

    /** Parent for a live placement: building root interior, the ref's tile node exterior; null when the tile is absent or far. Never touches the step() place cursor. */
    private SceneNode liveTileParentFor(CellRef ref) {
        if (cell == null) {
            return null;
        }
        if (cell.interior) {
            return buildingRoot;
        }
        long key = gridKeyOf(LandRecord.cellGrid(ref.pos[0]), LandRecord.cellGrid(ref.pos[1]));
        EsmFile.GridTile tile = tileByKey.get(key);
        if (tile == null || tile.far) {
            return null;
        }
        return tileNodes.get(key);
    }

    /**
     * Drain the stage-1.5 enable queue (worldimp.cpp:718-738 @ f4bec41,
     * addObjectToScene analogue): replay place() for never-placed
     * refs, one mesh-wait retry per frame. Only the finished live
     * builder drains; walk/snapshot builders never update(). A ref
     * whose tile is not live drops flag-only and converges on
     * rebuild; a taken/unknown ref converges silently. Live tris
     * append to the recast snapshot and rebake their db tiles
     * (enable-side parity, worldimp.cpp:718-729 @ f4bec41). Batch
     * next20 slice 2: appends are owner-tagged with the ref, and
     * setRefEnabled's disable branch removes them again, so the
     * ghost-until-reload asymmetry is gone.
     */
    private void drainLivePlace() {
        if (!finished || cell == null || buildingRoot == null) {
            return;
        }
        while (!pendingLivePlace.isEmpty()) {
            CellRef ref = pendingLivePlace.pollFirst();
            if (ref == null || !shouldPlace(ref) || nodeByRef.containsKey(ref)
                    || disabledStash.containsKey(ref) || !containsIdentity(cell.refs, ref)) {
                continue;
            }
            SceneNode parent = liveTileParentFor(ref);
            if (parent == null) {
                continue;
            }
            int colBefore = pendingCol.size();
            int lightBefore = pendingLights.size();
            SceneNode savedParent = placeParent;
            placeParent = parent;
            boolean done = place(ref);
            placeParent = savedParent;
            if (!done) {
                pendingLivePlace.addFirst(ref);
                return;
            }
            SceneNode node = nodeByRef.get(ref);
            if (node == null) {
                continue;
            }
            node.moved = true;
            parent.rebuildChunkBounds();
            node.updateWorld(parent.world);
            boolean liveAppend = navBakeDone && !cell.interior;
            String navWorld = liveAppend ? NavmeshDb.worldspace(cell) : null;
            for (int i = colBefore; i < pendingCol.size(); i++) {
                CollisionMesh.Pending pnd = pendingCol.get(i);
                BulletWorld.adopt(BulletWorld.cookObject(pnd));
                if (liveAppend) {
                    appendRecastForPending(ref, pnd, navWorld);
                }
            }
            for (int i = pendingLights.size() - 1; i >= lightBefore; i--) {
                finishLight(pendingLights.remove(i));
            }
        }
    }

    /**
     * Batch-next20 slice 2: append one pending collider's tris to the
     * recast store owner-tagged with its placing ref, then enqueue
     * rebakes for the overlapped tiles. Shared by the live drain and
     * the stash-enable re-append. Null-safe; returns the appended
     * chunk AABB copy or null.
     */
    private com.badlogic.gdx.math.collision.BoundingBox appendRecastForPending(
            CellRef ref, CollisionMesh.Pending pnd, String navWorld) {
        if (pnd == null || pnd.mesh == null || pnd.node == null) {
            return null;
        }
        long tileKey = ((long) pnd.gridX << 32) ^ (pnd.gridY & 0xffffffffL);
        com.badlogic.gdx.math.collision.BoundingBox box = recastTris.appendSnap(
            new CollisionTris.Snap(pnd.mesh.tris, new Matrix4(pnd.node.world), tileKey, ref));
        enqueueLiveRebake(navWorld, box);
        if (pnd.mesh.hasAvoid()) {
            com.badlogic.gdx.math.collision.BoundingBox avoidBox = recastTris.appendSnap(
                new CollisionTris.Snap(pnd.mesh.avoidTris, new Matrix4(pnd.node.world),
                    tileKey, ref, true));
            enqueueLiveRebake(navWorld, avoidBox);
        }
        return box;
    }

    /** Enqueue live-enable rebakes for recast tiles overlapped by one appended chunk AABB. */
    private void enqueueLiveRebake(String world, com.badlogic.gdx.math.collision.BoundingBox box) {
        if (box == null || !box.isValid()) {
            return;
        }
        // GL (x, z) -> TES (x, -z), mirroring gatherTesRecast's query box.
        int tx0 = Math.min(NavmeshDb.recastTile(box.min.x), NavmeshDb.recastTile(box.max.x));
        int tx1 = Math.max(NavmeshDb.recastTile(box.min.x), NavmeshDb.recastTile(box.max.x));
        int ty0 = Math.min(NavmeshDb.recastTile(-box.max.z), NavmeshDb.recastTile(-box.min.z));
        int ty1 = Math.max(NavmeshDb.recastTile(-box.max.z), NavmeshDb.recastTile(-box.min.z));
        for (int tx = tx0; tx <= tx1; tx++) {
            for (int ty = ty0; ty <= ty1; ty++) {
                NavmeshCache.rebakeTileLive(world, cell, recastTris, tx, ty);
            }
        }
    }

    /**
     * Drain queued far-tile rebuilds (objectpaging.cpp:1048-1054 @ f4bec41
     * evict + reload analogue): strip one tile's merged chunk and reflush
     * its surviving retained placements. Readiness is checked BEFORE
     * stripping; a mesh still parsing requeues at the head for next frame.
     * Visual-only, like placeFarStat; interiors have no far path.
     */
    private void drainFarRebuild() {
        if (!finished) {
            return;
        }
        long drainStart = System.nanoTime();
        while (!pendingFarRebuild.isEmpty()) {
            long tileKey = pendingFarRebuild.pollFirst();
            // Batch BK W1: a yielded flush for this tile resumes in place;
            // re-stripping here would delete its partially emitted chunk.
            if (farFlushGroups != null && farPendingTileKey == tileKey) {
                if (!flushFarChunkBudgeted(drainStart, HitchBudgetRules.PLAY_BUDGET_NS)) {
                    pendingFarRebuild.addFirst(tileKey);
                    return;
                }
                SceneNode resumedNode = tileNodes.get(tileKey);
                if (resumedNode != null) {
                    resumedNode.rebuildChunkBounds();
                }
                continue;
            }
            List<FarPlacement> retained = farRetainedByTile.get(tileKey);
            if (retained == null || retained.isEmpty()) {
                continue;
            }
            List<FarPlacement> survivors = farRebuildFilter(retained, r -> r.enabled);
            boolean ready = true;
            for (FarPlacement p : survivors) {
                if (waitForMesh(p.mesh)) {
                    ready = false;
                    break;
                }
            }
            if (!ready) {
                pendingFarRebuild.addFirst(tileKey);
                return;
            }
            SceneNode tileNode = tileNodes.get(tileKey);
            if (tileNode == null) {
                continue;
            }
            stripFarChunk(tileNode);
            farFlushGroups = null;
            farFlushCursor = 0;
            farPending.clear();
            farPendingTileKey = tileKey;
            farPendingNode = tileNode;
            farPending.addAll(survivors);
            if (!flushFarChunkBudgeted(drainStart, HitchBudgetRules.PLAY_BUDGET_NS)) {
                pendingFarRebuild.addFirst(tileKey);
                return;
            }
            tileNode.rebuildChunkBounds();
        }
    }

    /** Remove one tile's merged far chunk instances, unlisting and disposing their meshes. */
    private void stripFarChunk(SceneNode tileNode) {
        Iterator<MeshInstance> it = tileNode.meshes.iterator();
        while (it.hasNext()) {
            MeshInstance inst = it.next();
            // Groundcover merges survive far rebuilds untouched (batch next25):
            // they carry no retained placements to reflush.
            if (inst.mesh != null && inst.mesh.farChunk && !inst.mesh.groundcover) {
                it.remove();
                farChunkMeshes.remove(inst.mesh);
                inst.mesh.dispose();
            }
        }
    }

    /**
     * Visual-only far placement (phase 66; STAT/ACTI/DOOR since phase 70). Registers
     * nothing: no collision, lights, doors, containers, or items. Tiny far objects
     * are culled by size. Kept placements merge into per-tile chunks (phase 67).
     */
    private boolean placeFarStat(CellRef ref, long sliceStartNs, long budgetNs) {
        if (ref.deleted || ref.refId.isEmpty() || EsmFile.isHiddenMarker(ref.refId)) {
            return true;
        }
        boolean wasEnabled = ref.enabled;
        if (!wasEnabled) {
            skippedDisabled++;
        }
        EsmObject obj = cell.objects.get(ref.refId.toLowerCase(Locale.ROOT));
        if (obj == null || obj.model.isEmpty()
                || !("STAT".equals(obj.rec) || "ACTI".equals(obj.rec) || "DOOR".equals(obj.rec))) {
            return true;
        }
        // Stage 2 retention above the enabled gate (objectpaging.cpp:793-795
        // @ f4bec41): every far ref leaves a record the live toggle can
        // rebuild from; disabled records parse nothing here.
        String mesh = placeMesh(obj);
        Matrix4 local = new Matrix4();
        EsmTransforms.setLocal(local, ref.pos, ref.rot, ref.scale);
        FarPlacement rec = new FarPlacement(mesh, local, ref);
        retainFarPlacement(farRetainedByTile, farRetainedByRef,
            gridKeyOf(placeParent.tileGx, placeParent.tileGy), rec);
        if (!wasEnabled) {
            return true;
        }
        // A taken item must not reappear as a far visual after its tile goes far (phase 70).
        if ((EsmObject.isTakeable(obj) || EsmObject.isBook(obj)) && takenKeys.contains(ref.takeKey())) {
            rec.culled = true;
            return true;
        }
        if (waitForMesh(mesh)) {
            return false;
        }
        try {
            SceneNode inst = instance(mesh);
            EsmTransforms.setLocal(inst.local, ref.pos, ref.rot, ref.scale);
            inst.name = ref.refId;
            float radius = boundRadiusOf(inst) * Math.abs(ref.scale);
            float cx = (cell.gridX + 0.5f) * LandRecord.CELL_SIZE;
            float cy = (cell.gridY + 0.5f) * LandRecord.CELL_SIZE;
            float dx = ref.pos[0] - cx;
            float dy = ref.pos[1] - cy;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (!farStatKept(radius, dist)) {
                farStatCulled++;
                rec.culled = true;
                return true;
            }
            long tileKey = gridKeyOf(placeParent.tileGx, placeParent.tileGy);
            if (!farPending.isEmpty() && farPendingTileKey != tileKey) {
                // Batch BK W1: yielded flush retries this ref next slice
                // before anything appends; retention above replaces the
                // same-ref record, so the retry stays exactly-once.
                if (!flushFarChunkBudgeted(sliceStartNs, budgetNs)) {
                    return false;
                }
            }
            if (farPending.isEmpty()) {
                farPendingTileKey = tileKey;
                farPendingNode = placeParent;
            }
            farPending.add(rec);
            rec.visualEnabled = true;
            farStatPlaced++;
        } catch (Exception e) {
            rec.culled = true;
            skippedNif++;
            log.append("far stat fail ").append(ref.refId).append(' ').append(e.getMessage()).append('\n');
            Gdx.app.error("CellSceneBuilder", "far STAT " + ref.refId, e);
        }
        return true;
    }

    // --- BH W2 active-stat merge region (lever 1 first slice) ---
    // Gate jvmmw.debug.mergeActiveStatics, default off: with the gate
    // off, tryQueueActiveMerge returns before touching anything and the
    // placed instance keeps its individual meshes byte-identically.
    // When on, benign STAT and benign ACTI placements (BJ W3: script-less,
    // non-bed activators; scripted/bed/door/takeable stay individual)
    // on the outermost active ring are
    // baked per tile at full geometry (same FarMerger/material copy as
    // far chunks, but farChunk stays false so reflection/shadow treat
    // them as ordinary statics). The placed node stays as a meshless
    // carrier, so collision (Pending node world pose), lights, and
    // nodeByRef identity are unchanged. An ACTI carrier instead keeps its
    // meshes and is hidden (visible=false): the activation pick raycasts
    // the carrier AABB (collectAabb ignores visible, both draw walks
    // skip hidden subtrees), so pick and collision survive the merge.
    // Not retained in the far
    // rebuild maps: kept-tile far transitions keep this chunk, and a
    // later live toggle of a merged ref does not hide its baked
    // geometry (documented limitation; gate is opt-in).
    private static final boolean MERGE_ACTIVE_STATICS = ActiveMergeRules.parseGate(
        System.getProperty("jvmmw.debug.mergeActiveStatics"));

    /**
     * Batch BI lever 3: pre-unit admission gate (default off). Batch BJ
     * W1 also gates the step-level flushes, prep stage 2, the water
     * attach, and the attachLiveCollision fill here. Batch BK W1 makes
     * the far flush itself resumable between placements
     * ({@code flushFarChunkBudgeted}: retained groups+cursor, emit order
     * unchanged), so the internal flushes in
     * {@code placeFarStat}/{@code bakeGroundcoverTile}/{@code drainFarRebuild}
     * yield-and-retry instead of duplicating retention/bake side effects.
     * W1 also makes the active-merge flush resumable between placements
     * ({@code flushActiveMergeBudgeted}: retained byTile+done+cursor,
     * carriers strip only after the final emits), so its step sites
     * yield-and-retry the same way.
     */
    private static final boolean HITCH_SMOOTH = HitchBudgetRules.parseGate(
        System.getProperty("jvmmw.debug.hitchSmooth"));

    private record ActivePending(String mesh, Matrix4 local, SceneNode inst,
                                 SceneNode tileNode, long tileKey, boolean hideCarrier) {
    }

    private final List<ActivePending> activePending = new ArrayList<>();
    private final List<MeshGpu> activeChunkMeshes = new ArrayList<>();
    // W1 resumable active-flush state (hitchSmooth gate on only):
    // non-null byTile means a budgeted flush is mid-flight between
    // placements; step() yields instead of placing new refs until it
    // completes (see flushActiveMergeBudgeted).
    private Map<Long, Map<String, FarGroup>> activeFlushByTile;
    private Map<Long, SceneNode> activeFlushTileNodes;
    private List<ActivePending> activeFlushDone;
    private int activeFlushCursor;

    /** Queue a just-placed STAT/ACTI for active-tile merge if every benign gate passes. */
    private void tryQueueActiveMerge(EsmObject obj, CellRef ref, SceneNode inst,
            String mesh, CollisionMesh col) {
        if (!MERGE_ACTIVE_STATICS || cell == null || cell.interior
                || placeParent == null || !placeParent.tile) {
            return;
        }
        int cheb = ActiveMergeRules.chebyshev(
            placeParent.tileGx - cell.gridX, placeParent.tileGy - cell.gridY);
        boolean scripted = (ref != null && ref.scriptId != null && !ref.scriptId.isEmpty())
            || (obj.scriptId != null && !obj.scriptId.isEmpty());
        String scriptId = ref != null && ref.scriptId != null && !ref.scriptId.isEmpty()
            ? ref.scriptId : obj.scriptId != null ? obj.scriptId : "";
        boolean bedRecord = BedActivation.isBed(obj.rec, ref != null ? ref.refId : "", obj.name, scriptId);
        if (!ActiveMergeRules.eligible(MERGE_ACTIVE_STATICS, cell.interior, false,
                cheb, activeRadiusOf(), ActiveMergeRules.mergeableRecord(obj.rec, scripted, bedRecord),
                EsmObject.isTakeable(obj) || EsmObject.isBook(obj), livePose(obj, ref))) {
            return;
        }
        if (col.hasAnimatedGeometry() || col.hasSkinnedGeometry()
                || hasBoundAmbientHolder(inst) || hasMorphOrSkin(inst)) {
            return;
        }
        Matrix4 local = new Matrix4();
        EsmTransforms.setLocal(local, ref.pos, ref.rot, ref.scale);
        activePending.add(new ActivePending(mesh, local, inst, placeParent,
            gridKeyOf(placeParent.tileGx, placeParent.tileGy), "ACTI".equals(obj.rec)));
    }

    private int activeRadiusOf() {
        int radius = 0;
        if (cell != null) {
            for (EsmFile.GridTile tile : cell.tiles) {
                if (!tile.far) {
                    radius = Math.max(radius, ActiveMergeRules.chebyshev(
                        tile.gridX - cell.gridX, tile.gridY - cell.gridY));
                }
            }
        }
        return radius;
    }

    private boolean hasBoundAmbientHolder(SceneNode inst) {
        java.util.Set<SceneNode> subtree = Collections.newSetFromMap(new IdentityHashMap<>());
        collectSubtree(inst, subtree);
        for (PendingAmbient pa : pendingAmbient) {
            if (subtree.contains(pa.node)) {
                return true;
            }
        }
        for (PendingAmbient pa : ambientPlayers) {
            if (subtree.contains(pa.node)) {
                return true;
            }
        }
        return false;
    }

    private static void collectSubtree(SceneNode node, java.util.Set<SceneNode> out) {
        out.add(node);
        for (SceneNode child : node.children) {
            collectSubtree(child, out);
        }
    }

    private static boolean hasMorphOrSkin(SceneNode node) {
        for (MeshInstance mi : node.meshes) {
            if (mi.mesh != null && (mi.mesh.morphTargets != null || mi.mesh.hasSkinBones())) {
                return true;
            }
        }
        for (SceneNode child : node.children) {
            if (hasMorphOrSkin(child)) {
                return true;
            }
        }
        return false;
    }

    private static void stripMeshes(SceneNode node) {
        node.meshes.clear();
        for (SceneNode child : node.children) {
            stripMeshes(child);
        }
    }

    /**
     * Flush only when the step loop has moved past the pending tile.
     * False means the budgeted flush yielded mid-flight; pending and
     * retained state stay intact for the next slice's retry.
     */
    private boolean flushActiveMergeIfTileChanged(long sliceStartNs, long budgetNs) {
        if (activeFlushByTile != null) {
            return flushActiveMergeBudgeted(sliceStartNs, budgetNs);
        }
        if (activePending.isEmpty() || placeParent == null || !placeParent.tile) {
            return flushActiveMergeBudgeted(sliceStartNs, budgetNs);
        }
        long cur = gridKeyOf(placeParent.tileGx, placeParent.tileGy);
        if (cur != activePending.get(0).tileKey()) {
            return flushActiveMergeBudgeted(sliceStartNs, budgetNs);
        }
        return true;
    }

    /**
     * Bake queued active placements per tile; strip a carrier only on per-placement success.
     * W1: behind {@code HITCH_SMOOTH} the budgeted twin
     * {@link #flushActiveMergeBudgeted} retains the byTile+done+cursor
     * state this body keeps in locals and chunks between placements:
     * overflow groups still emit mid-append inside one placement (its
     * cursor advances only after that placement completes) and carriers
     * stay unstripped until the done-strip after the final emits, so a
     * slice yield is exactly-once; a failed placement stays out of done,
     * its carrier is never stripped, and the finally-clear drops it.
     * Gate off always runs this single-shot body unchanged.
     */
    private void flushActiveMerge() {
        if (activePending.isEmpty()) {
            return;
        }
        try {
            Map<Long, Map<String, FarGroup>> byTile = new java.util.LinkedHashMap<>();
            Map<Long, SceneNode> tileNodesByKey = new java.util.LinkedHashMap<>();
            List<ActivePending> done = new ArrayList<>();
            for (ActivePending p : activePending) {
                try {
                    SceneNode template = GpuCache.meshTemplate(
                        TexturePaths.normalizeMeshPath(p.mesh));
                    Map<String, FarGroup> groups = byTile.computeIfAbsent(
                        p.tileKey(), k -> new java.util.LinkedHashMap<>());
                    tileNodesByKey.put(p.tileKey(), p.tileNode());
                    appendActiveTemplate(groups, template, p.local(), true, p.tileNode());
                    done.add(p);
                } catch (Exception e) {
                    skippedNif++;
                    log.append("active merge fail ").append(p.mesh).append(' ')
                        .append(e.getMessage()).append('\n');
                    Gdx.app.error("CellSceneBuilder", "active merge " + p.mesh, e);
                }
            }
            for (Map.Entry<Long, Map<String, FarGroup>> e : byTile.entrySet()) {
                for (FarGroup group : e.getValue().values()) {
                    emitActiveGroup(group, tileNodesByKey.get(e.getKey()));
                }
                SceneNode tileNode = tileNodesByKey.get(e.getKey());
                if (tileNode != null) {
                    tileNode.rebuildChunkBounds();
                }
            }
            for (ActivePending p : done) {
                if (p.hideCarrier()) {
                p.inst().visible = false;
                } else {
                stripMeshes(p.inst());
                }
            }
        } finally {
            activePending.clear();
        }
    }

    /**
     * Budgeted resumable twin of {@link #flushActiveMerge} behind
     * {@code HITCH_SMOOTH}: yields between placements while the slice
     * budget predicts no room, keeping byTile+tileNodes+done+cursor for
     * the next slice; the first placement per call always runs. Gate
     * off delegates to the legacy single shot unchanged. While a
     * chunked flush is in flight callers must not append to
     * {@code activePending} (every caller returns false/yields
     * instead). Emit runs in the legacy per-tile insertion order after
     * the last placement appends, then carriers strip; overflow emits
     * inside one placement complete before its cursor advances, so
     * emission and stripping stay exactly-once and chunk contents are
     * identical to the legacy flush. Returns true when fully flushed
     * and cleared.
     */
    private boolean flushActiveMergeBudgeted(long sliceStartNs, long budgetNs) {
        if (!HITCH_SMOOTH) {
            flushActiveMerge();
            return true;
        }
        if (activeFlushByTile == null && activePending.isEmpty()) {
            return true;
        }
        if (activeFlushByTile == null) {
            activeFlushByTile = new java.util.LinkedHashMap<>();
            activeFlushTileNodes = new java.util.LinkedHashMap<>();
            activeFlushDone = new ArrayList<>();
            activeFlushCursor = 0;
        }
        boolean progressThisCall = false;
        long predictedNs = 0;
        while (activeFlushCursor < activePending.size()) {
            if (progressThisCall
                    && !HitchBudgetRules.admitUnit(true, true,
                        System.nanoTime() - sliceStartNs, budgetNs, predictedNs)) {
                return false;
            }
            long unitStart = System.nanoTime();
            ActivePending p = activePending.get(activeFlushCursor);
            try {
                SceneNode template = GpuCache.meshTemplate(
                    TexturePaths.normalizeMeshPath(p.mesh));
                Map<String, FarGroup> groups = activeFlushByTile.computeIfAbsent(
                    p.tileKey(), k -> new java.util.LinkedHashMap<>());
                activeFlushTileNodes.put(p.tileKey(), p.tileNode());
                appendActiveTemplate(groups, template, p.local(), true, p.tileNode());
                activeFlushDone.add(p);
            } catch (Exception e) {
                skippedNif++;
                log.append("active merge fail ").append(p.mesh).append(' ')
                    .append(e.getMessage()).append('\n');
                Gdx.app.error("CellSceneBuilder", "active merge " + p.mesh, e);
            }
            activeFlushCursor++;
            predictedNs = System.nanoTime() - unitStart;
            progressThisCall = true;
            if (activeFlushCursor < activePending.size()
                    && System.nanoTime() - sliceStartNs >= budgetNs) {
                return false;
            }
        }
        try {
            for (Map.Entry<Long, Map<String, FarGroup>> e : activeFlushByTile.entrySet()) {
                for (FarGroup group : e.getValue().values()) {
                    emitActiveGroup(group, activeFlushTileNodes.get(e.getKey()));
                }
                SceneNode tileNode = activeFlushTileNodes.get(e.getKey());
                if (tileNode != null) {
                    tileNode.rebuildChunkBounds();
                }
            }
            for (ActivePending p : activeFlushDone) {
                if (p.hideCarrier()) {
                    p.inst().visible = false;
                } else {
                    stripMeshes(p.inst());
                }
            }
        } finally {
            activeFlushByTile = null;
            activeFlushTileNodes = null;
            activeFlushDone = null;
            activeFlushCursor = 0;
            activePending.clear();
        }
        return true;
    }

    private void appendActiveTemplate(Map<String, FarGroup> groups, SceneNode node,
            Matrix4 parent, boolean root, SceneNode tileNode) {
        Matrix4 m = root ? new Matrix4(parent) : new Matrix4(parent).mul(node.local);
        if (!node.skipMeshes) {
            for (int i = 0; i < node.meshes.size(); i++) {
                appendActiveMesh(groups, node.meshes.get(i).mesh, m, tileNode);
            }
        }
        for (int i = 0; i < node.children.size(); i++) {
            appendActiveTemplate(groups, node.children.get(i), m, false, tileNode);
        }
    }

    private void appendActiveMesh(Map<String, FarGroup> groups, MeshGpu src,
            Matrix4 m, SceneNode tileNode) {
        if (src.verts == null || src.indices == null) {
            return;
        }
        FarGroup group = groups.computeIfAbsent(farSignature(src), k -> new FarGroup(src));
        if (group.merger.tryAppend(src.verts, src.indices, m)) {
            return;
        }
        emitActiveGroup(group, tileNode);
        if (group.merger.tryAppend(src.verts, src.indices, m)) {
            return;
        }
        int total = src.verts.length / MeshGpu.STRIDE_FLOATS;
        for (int from = 0; from < total; from += 65000) {
            group.merger.appendRange(src.verts, src.indices, m, from, Math.min(total, from + 65000),
                src.primitive == GL20.GL_LINES ? 2 : 3);
            emitActiveGroup(group, tileNode);
        }
    }

    private void emitActiveGroup(FarGroup group, SceneNode tileNode) {
        if (group.merger.vertCount == 0 || tileNode == null) {
            return;
        }
        MeshGpu mesh = new MeshGpu(group.merger.trimVerts(), group.merger.trimIndices());
        copyFarMaterial(mesh, group.src);
        activeChunkMeshes.add(mesh);
        tileNode.meshes.add(new MeshInstance(mesh));
        group.merger.reset();
    }
    // --- end BH W2 active-stat merge region ---

    /**
     * Merge groundcover instances into the far chunks tile by tile (batch
     * next25; collectInstances port in GroundcoverPlacer). Runs after the
     * ref loop, near and far tiles alike; groundcover refs never take the
     * near place() path, so they stay collision-free decoration. Density
     * was already applied by GroundcoverStore (single owner): collect runs
     * at density 1.0 here. False means budget spent or a mesh still
     * parsing; the same tile retries next step with nothing appended.
     */
    private boolean bakeGroundcover(long start, long budgetNanos) {
        if (cell.interior || groundcoverRegistry.isEmpty() || cell.groundcoverByGrid.isEmpty()) {
            return true;
        }
        while (groundcoverTileIndex < cell.tiles.size()) {
            EsmFile.GridTile tile = cell.tiles.get(groundcoverTileIndex);
            if (!bakeGroundcoverTile(tile, start, budgetNanos)) {
                return false;
            }
            groundcoverTileIndex++;
            if (System.nanoTime() - start >= budgetNanos) {
                return false;
            }
        }
        return true;
    }

    private boolean bakeGroundcoverTile(EsmFile.GridTile tile, long sliceStartNs, long budgetNs) {
        // Kept tiles keep their transferred node, grass merges included.
        if (isKept(tile.gridX, tile.gridY)) {
            return true;
        }
        long tileKey = gridKeyOf(tile.gridX, tile.gridY);
        // Batch BK W1: appends for this tile already landed last slice;
        // resume only the flush so instanced carriers/pending recs are
        // not duplicated by the bake retry.
        if (groundcoverFlushTileKey == tileKey) {
            if (!flushFarChunkBudgeted(sliceStartNs, budgetNs)) {
                return false;
            }
            groundcoverFlushTileKey = Long.MIN_VALUE;
            return true;
        }
        List<CellRef> refs = cell.groundcoverByGrid.get(tileKey);
        if (refs == null || refs.isEmpty()) {
            return true;
        }
        Map<String, List<GroundcoverPlacer.Entry>> byModel = GroundcoverPlacer.collect(
            groundcoverRegistry, Map.of(tileKey, refs), 1f, tile.gridX + 0.5f, tile.gridY + 0.5f, 1f);
        if (byModel.isEmpty()) {
            return true;
        }
        for (String mesh : byModel.keySet()) {
            if (waitForMesh(mesh)) {
                return false;
            }
        }
        float cx = (cell.gridX + 0.5f) * LandRecord.CELL_SIZE;
        float cy = (cell.gridY + 0.5f) * LandRecord.CELL_SIZE;
        boolean started = false;
        for (Map.Entry<String, List<GroundcoverPlacer.Entry>> modelEntry : byModel.entrySet()) {
            float baseRadius = groundcoverRadiusByModel.computeIfAbsent(modelEntry.getKey(), mesh -> {
                try {
                    return boundRadiusOf(instance(mesh));
                } catch (Exception e) {
                    return 0f;
                }
            });
            java.util.List<Matrix4> keptLocals = new java.util.ArrayList<>();
            for (GroundcoverPlacer.Entry entry : modelEntry.getValue()) {
                float dx = entry.pos[0] - cx;
                float dy = entry.pos[1] - cy;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (!groundcoverKeep(baseRadius * Math.abs(entry.scale), dist)) {
                    continue;
                }
                // Authored transform verbatim (groundcover.cpp:40-46 @ f4bec41):
                // no height snap, no slope test.
                Matrix4 local = new Matrix4();
                EsmTransforms.setLocal(local, entry.pos, entry.rot, entry.scale);
                keptLocals.add(local);
            }
            // Instanced draw per model when the batch gate passes (Batch AH);
            // any failure keeps the merged FarPlacement path below.
            if (tryInstancedGroundcover(modelEntry.getKey(), tileKey, keptLocals)) {
                continue;
            }
            for (Matrix4 local : keptLocals) {
                FarPlacement rec = new FarPlacement(modelEntry.getKey(), local, null);
                rec.groundcover = true;
                if (!started) {
                    farPendingTileKey = tileKey;
                    farPendingNode = tileNodes.getOrDefault(tileKey, buildingRoot);
                    started = true;
                }
                farPending.add(rec);
            }
        }
        if (!flushFarChunkBudgeted(sliceStartNs, budgetNs)) {
            groundcoverFlushTileKey = tileKey;
            return false;
        }
        return true;
    }

    /**
     * Instanced grass for one model on one tile (Batch AH): one batch per
     * template submesh plus a carrier MeshGpu whose local box is the union
     * of placed instances (the renderer culls from that box, so a
     * template-local box would cull wrong). False on any shape, GL, or
     * morph/skin gate — the caller keeps the merged bake untouched.
     */
    private boolean tryInstancedGroundcover(String model, long tileKey,
            java.util.List<Matrix4> locals) {
        if (locals.size() < GrassInstancedMesh.MIN_INSTANCES
                || !GrassInstancedMesh.instancingAvailable()) {
            return false;
        }
        try {
            SceneNode template = GpuCache.meshTemplate(TexturePaths.normalizeMeshPath(model));
            if (template == null) {
                return false;
            }
            java.util.List<MeshGpu> srcs = new java.util.ArrayList<>();
            java.util.List<Matrix4> chains = new java.util.ArrayList<>();
            collectInstancedSubmeshes(template, new Matrix4(), srcs, chains);
            if (srcs.isEmpty()) {
                return false;
            }
            java.util.List<GrassInstancedMesh> batches = new java.util.ArrayList<>();
            for (int i = 0; i < srcs.size(); i++) {
                MeshGpu src = srcs.get(i);
                if (src.verts == null || src.indices == null || src.morphTargets != null
                        || src.hasSkinBones()
                        || !GrassInstancedMesh.useInstancing(
                            src.verts.length / MeshGpu.STRIDE_FLOATS, src.indices.length,
                            locals.size(), true)) {
                    return false;
                }
                java.util.List<Matrix4> placed = new java.util.ArrayList<>(locals.size());
                for (Matrix4 local : locals) {
                    placed.add(new Matrix4(local).mul(chains.get(i)));
                }
                GrassInstancedMesh batch = GpuCache.grassBatch(
                    model + "|" + tileKey + "|" + i + "|" + farSignature(src),
                    src.verts, src.indices, GrassInstancedMesh.packMatrices(placed));
                if (batch == null) {
                    return false;
                }
                batches.add(batch);
                grassBatchPrefixes.add(model + "|" + tileKey + "|");
            }
            SceneNode host = tileNodes.getOrDefault(tileKey, buildingRoot);
            if (host == null) {
                return false;
            }
            com.badlogic.gdx.math.Vector3 corner = new com.badlogic.gdx.math.Vector3();
            for (int i = 0; i < srcs.size(); i++) {
                MeshGpu src = srcs.get(i);
                MeshGpu carrier = new MeshGpu(src.verts, src.indices);
                carrier.farChunk = true;
                copyFarMaterial(carrier, src);
                // Forced cutout material, as in emitFarGroup (groundcover.cpp:357-360 @ f4bec41).
                carrier.groundcover = true;
                carrier.alphaTest = true;
                carrier.alphaBlend = false;
                carrier.alphaFunc = 6;
                carrier.alphaRef = 128f / 255f;
                carrier.cull = false;
                carrier.depthWrite = true;
                carrier.depthTest = true;
                carrier.grass = batches.get(i);
                carrier.localMin[0] = carrier.localMin[1] = carrier.localMin[2]
                    = Float.POSITIVE_INFINITY;
                carrier.localMax[0] = carrier.localMax[1] = carrier.localMax[2]
                    = Float.NEGATIVE_INFINITY;
                for (Matrix4 local : locals) {
                    Matrix4 m = new Matrix4(local).mul(chains.get(i));
                    for (int x = 0; x < 2; x++) {
                        for (int y = 0; y < 2; y++) {
                            for (int z = 0; z < 2; z++) {
                                corner.set(
                                    x == 0 ? src.localMin[0] : src.localMax[0],
                                    y == 0 ? src.localMin[1] : src.localMax[1],
                                    z == 0 ? src.localMin[2] : src.localMax[2]);
                                corner.mul(m);
                                carrier.localMin[0] = Math.min(carrier.localMin[0], corner.x);
                                carrier.localMin[1] = Math.min(carrier.localMin[1], corner.y);
                                carrier.localMin[2] = Math.min(carrier.localMin[2], corner.z);
                                carrier.localMax[0] = Math.max(carrier.localMax[0], corner.x);
                                carrier.localMax[1] = Math.max(carrier.localMax[1], corner.y);
                                carrier.localMax[2] = Math.max(carrier.localMax[2], corner.z);
                            }
                        }
                    }
                }
                farChunkMeshes.add(carrier);
                farChunks++;
                host.meshes.add(new MeshInstance(carrier));
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Template submeshes with their node-chain matrix, mirroring
     *  appendFarTemplate: the root local never contributes (the placement
     *  overwrites it), child locals multiply down the chain. */
    private static void collectInstancedSubmeshes(SceneNode node, Matrix4 chainOfNode,
            java.util.List<MeshGpu> srcs, java.util.List<Matrix4> chains) {
        if (!node.skipMeshes) {
            for (int i = 0; i < node.meshes.size(); i++) {
                srcs.add(node.meshes.get(i).mesh);
                chains.add(new Matrix4(chainOfNode));
            }
        }
        for (int i = 0; i < node.children.size(); i++) {
            SceneNode child = node.children.get(i);
            collectInstancedSubmeshes(child, new Matrix4(chainOfNode).mul(child.local),
                srcs, chains);
        }
    }

    /** One kept far placement awaiting chunk merge (phase 67). */
    static final class FarPlacement {
        final String mesh;
        final Matrix4 local;
        /** Retained placement identity (stage 2); null on the legacy two-arg shape. */
        final CellRef ref;
        /** In the merged chunk now: the live-toggle membership truth. */
        boolean visualEnabled;
        /** Size-culled (or taken/failed) at build: never enters any rebuild. */
        boolean culled;
        /** Groundcover instance (batch next25): forced cutout material, no retention, no merge with statics. */
        boolean groundcover;

        FarPlacement(String mesh, Matrix4 local) {
            this(mesh, local, null);
        }

        FarPlacement(String mesh, Matrix4 local, CellRef ref) {
            this.mesh = mesh;
            this.local = local;
            this.ref = ref;
        }
    }

    /** Accumulates transformed template geometry for one material group. Pure arrays; no GL. */
    static final class FarMerger {
        float[] verts = new float[8192 * MeshGpu.STRIDE_FLOATS];
        short[] indices = new short[8192];
        int vertCount;
        int indexCount;
        private final Vector3 tmpP = new Vector3();

        void reset() {
            vertCount = 0;
            indexCount = 0;
        }

        /** Append a whole source mesh if it fits under the 65,000-vertex short-index limit. */
        boolean tryAppend(float[] srcVerts, short[] srcIndices, Matrix4 m) {
            int add = srcVerts.length / MeshGpu.STRIDE_FLOATS;
            if (vertCount + add > 65000) {
                return false;
            }
            int base = vertCount;
            appendVerts(srcVerts, 0, add, m);
            ensureIndices(indexCount + srcIndices.length);
            for (int i = 0; i < srcIndices.length; i++) {
                indices[indexCount++] = (short) (base + (srcIndices[i] & 0xffff));
            }
            return true;
        }

        /**
         * Append verts [from,to) compacted, plus only primitives fully
         * inside that range. {@code step} is the index arity: 3 for
         * triangles, 2 for NiLines pairs (GL_LINES).
         */
        void appendRange(float[] srcVerts, short[] srcIndices, Matrix4 m, int from, int to, int step) {
            int base = vertCount;
            appendVerts(srcVerts, from, to - from, m);
            ensureIndices(indexCount + srcIndices.length);
            for (int i = 0; i + step - 1 < srcIndices.length; i += step) {
                boolean inside = true;
                for (int k = 0; k < step; k++) {
                    int a = srcIndices[i + k] & 0xffff;
                    if (a < from || a >= to) {
                        inside = false;
                        break;
                    }
                }
                if (!inside) {
                    continue;
                }
                for (int k = 0; k < step; k++) {
                    indices[indexCount++] = (short) (base + (srcIndices[i + k] & 0xffff) - from);
                }
            }
        }

        private void appendVerts(float[] srcVerts, int from, int count, Matrix4 m) {
            ensureVerts((vertCount + count) * MeshGpu.STRIDE_FLOATS);
            for (int v = 0; v < count; v++) {
                int s = (from + v) * MeshGpu.STRIDE_FLOATS;
                int d = (vertCount + v) * MeshGpu.STRIDE_FLOATS;
                tmpP.set(srcVerts[s], srcVerts[s + 1], srcVerts[s + 2]).mul(m);
                verts[d] = tmpP.x;
                verts[d + 1] = tmpP.y;
                verts[d + 2] = tmpP.z;
                // Normal: upper 3x3 only (column-major val), shader normalizes.
                float nx = srcVerts[s + 3];
                float ny = srcVerts[s + 4];
                float nz = srcVerts[s + 5];
                float[] e = m.val;
                verts[d + 3] = e[0] * nx + e[4] * ny + e[8] * nz;
                verts[d + 4] = e[1] * nx + e[5] * ny + e[9] * nz;
                verts[d + 5] = e[2] * nx + e[6] * ny + e[10] * nz;
                for (int a = 6; a < MeshGpu.STRIDE_FLOATS; a++) {
                    verts[d + a] = srcVerts[s + a];
                }
            }
            vertCount += count;
        }

        private void ensureVerts(int floatsNeeded) {
            if (verts.length < floatsNeeded) {
                verts = java.util.Arrays.copyOf(verts, Math.max(floatsNeeded, verts.length * 2));
            }
        }

        private void ensureIndices(int needed) {
            if (indices.length < needed) {
                indices = java.util.Arrays.copyOf(indices, Math.max(needed, indices.length * 2));
            }
        }

        float[] trimVerts() {
            return java.util.Arrays.copyOf(verts, vertCount * MeshGpu.STRIDE_FLOATS);
        }

        short[] trimIndices() {
            return java.util.Arrays.copyOf(indices, indexCount);
        }
    }

    private static final class FarGroup {
        final MeshGpu src;
        final FarMerger merger = new FarMerger();
        /** Groundcover group (batch next25): no decimation, forced cutout material at emit. */
        boolean groundcover;

        FarGroup(MeshGpu src) {
            this.src = src;
        }
    }

    /** Build merged chunk meshes for the pending far tile, grouped by material signature. */
    private void flushFarChunk() {
        if (farPending.isEmpty()) {
            return;
        }
        try {
            Map<String, FarGroup> groups = new java.util.LinkedHashMap<>();
            for (FarPlacement placement : farPending) {
                try {
                    SceneNode template = GpuCache.meshTemplate(
                        TexturePaths.normalizeMeshPath(placement.mesh));
                    appendFarTemplate(groups, template, placement.local, true, placement.groundcover);
                } catch (Exception e) {
                    skippedNif++;
                    log.append("far chunk fail ").append(placement.mesh).append(' ')
                        .append(e.getMessage()).append('\n');
                    Gdx.app.error("CellSceneBuilder", "far chunk " + placement.mesh, e);
                }
            }
            for (FarGroup group : groups.values()) {
                emitFarGroup(group);
            }
        } finally {
            farPending.clear();
            farPendingTileKey = Long.MIN_VALUE;
            farPendingNode = null;
        }
    }

    /**
     * Batch BK W1 chunked far flush behind {@code HITCH_SMOOTH}: yields
     * between placements while the slice budget predicts no room, keeping
     * {@code farFlushGroups}+{@code farFlushCursor} for the next slice.
     * Gate off delegates to the legacy single-shot {@link #flushFarChunk}
     * unchanged. While a chunked flush is in flight callers must not
     * append to {@code farPending} (every caller returns false/yields
     * instead). Emit runs only after the last placement appends, in the
     * same insertion order as the legacy flush, so chunk contents are
     * identical; overflow emits inside one placement complete before
     * its cursor advances, keeping emission exactly-once. Returns true
     * when the pending tile is fully flushed and cleared.
     */
    private boolean flushFarChunkBudgeted(long sliceStartNs, long budgetNs) {
        if (!HITCH_SMOOTH) {
            flushFarChunk();
            return true;
        }
        if (farFlushGroups == null && farPending.isEmpty()) {
            return true;
        }
        if (farFlushGroups == null) {
            farFlushGroups = new java.util.LinkedHashMap<>();
            farFlushCursor = 0;
        }
        boolean progressThisCall = false;
        long predictedNs = 0;
        while (farFlushCursor < farPending.size()) {
            if (progressThisCall
                    && !HitchBudgetRules.admitUnit(true, true,
                        System.nanoTime() - sliceStartNs, budgetNs, predictedNs)) {
                return false;
            }
            long unitStart = System.nanoTime();
            FarPlacement placement = farPending.get(farFlushCursor);
            try {
                SceneNode template = GpuCache.meshTemplate(
                    TexturePaths.normalizeMeshPath(placement.mesh));
                appendFarTemplate(farFlushGroups, template, placement.local, true,
                    placement.groundcover);
            } catch (Exception e) {
                skippedNif++;
                log.append("far chunk fail ").append(placement.mesh).append(' ')
                    .append(e.getMessage()).append('\n');
                Gdx.app.error("CellSceneBuilder", "far chunk " + placement.mesh, e);
            }
            farFlushCursor++;
            predictedNs = System.nanoTime() - unitStart;
            progressThisCall = true;
            if (farFlushCursor < farPending.size()
                    && System.nanoTime() - sliceStartNs >= budgetNs) {
                return false;
            }
        }
        for (FarGroup group : farFlushGroups.values()) {
            emitFarGroup(group);
        }
        farFlushGroups = null;
        farFlushCursor = 0;
        farPending.clear();
        farPendingTileKey = Long.MIN_VALUE;
        farPendingNode = null;
        return true;
    }

    private void appendFarTemplate(Map<String, FarGroup> groups, SceneNode node, Matrix4 parent,
        boolean root, boolean groundcover) {
        // The instance path overwrites the template root local with the placement
        // transform, so the root local itself never contributes.
        Matrix4 m = root ? new Matrix4(parent) : new Matrix4(parent).mul(node.local);
        if (!node.skipMeshes) {
            for (int i = 0; i < node.meshes.size(); i++) {
                appendFarMesh(groups, node.meshes.get(i).mesh, m, groundcover);
            }
        }
        for (int i = 0; i < node.children.size(); i++) {
            appendFarTemplate(groups, node.children.get(i), m, false, groundcover);
        }
    }

    private void appendFarMesh(Map<String, FarGroup> groups, MeshGpu src, Matrix4 m, boolean groundcover) {
        if (src.verts == null || src.indices == null) {
            return;
        }
        // Groundcover never merges with statics (batch next25): the prefix
        // keeps groups apart even when the material signatures match.
        String key = groundcover ? "gc:" + farSignature(src) : farSignature(src);
        FarGroup group = groups.computeIfAbsent(key, k -> {
            FarGroup g = new FarGroup(src);
            g.groundcover = groundcover;
            return g;
        });
        if (group.merger.tryAppend(src.verts, src.indices, m)) {
            return;
        }
        emitFarGroup(group);
        if (group.merger.tryAppend(src.verts, src.indices, m)) {
            return;
        }
        // One template mesh bigger than the whole chunk: slice it by vertex range.
        int total = src.verts.length / MeshGpu.STRIDE_FLOATS;
        for (int from = 0; from < total; from += 65000) {
            group.merger.appendRange(src.verts, src.indices, m, from, Math.min(total, from + 65000),
                src.primitive == GL20.GL_LINES ? 2 : 3);
            emitFarGroup(group);
        }
    }

    /** Parsed once: jvmmw.debug.farObjectGrid. 0 (or negative) turns coarsening off. */
    private static final float FAR_OBJECT_GRID_BASE = farObjectGridBase();

    private static float farObjectGridBase() {
        String raw = System.getProperty("jvmmw.debug.farObjectGrid");
        if (raw == null || raw.isBlank()) {
            return 24f;
        }
        try {
            return Float.parseFloat(raw.trim());
        } catch (NumberFormatException e) {
            return 24f;
        }
    }

    /** Grid size for the pending far tile by ring distance, or 0 for full geometry. */
    private float farObjectGrid() {
        if (FAR_OBJECT_GRID_BASE <= 0f || cell == null || farPendingTileKey == Long.MIN_VALUE) {
            return 0f;
        }
        int gx = (int) (farPendingTileKey >> 32);
        int gy = (int) farPendingTileKey;
        int ring = Math.max(Math.abs(gx - cell.gridX), Math.abs(gy - cell.gridY));
        if (ring <= 4) {
            return 0f;
        }
        return ring <= 8 ? FAR_OBJECT_GRID_BASE : FAR_OBJECT_GRID_BASE * 2f;
    }

    private void emitFarGroup(FarGroup group) {
        if (group.merger.vertCount == 0 || farPendingNode == null) {
            return;
        }
        float[] verts = group.merger.trimVerts();
        short[] indices = group.merger.trimIndices();
        // Grid decimation collapses alpha cards (batch next25). It steps
        // indices by 3, so NiLines groups (GL_LINES) pass through intact.
        float grid = group.groundcover ? 0f : farObjectGrid();
        if (grid > 0f && group.src.primitive == GL20.GL_TRIANGLES) {
            FarDecimate.Result decimated = FarDecimate.decimate(verts, indices, MeshGpu.STRIDE_FLOATS, grid);
            verts = decimated.verts;
            indices = decimated.indices;
            if (indices.length == 0) {
                group.merger.reset();
                return;
            }
        }
        MeshGpu mesh = new MeshGpu(verts, indices);
        mesh.farChunk = true;
        copyFarMaterial(mesh, group.src);
        if (group.groundcover) {
            // Forced cutout material regardless of per-NIF props
            // (groundcover.cpp:357-360 @ f4bec41): GEQUAL 128/255, blend off.
            mesh.groundcover = true;
            mesh.alphaTest = true;
            mesh.alphaBlend = false;
            mesh.alphaFunc = 6;
            mesh.alphaRef = 128f / 255f;
            mesh.cull = false;
            mesh.depthWrite = true;
            mesh.depthTest = true;
        }
        farChunkMeshes.add(mesh);
        farChunks++;
        farPendingNode.meshes.add(new MeshInstance(mesh));
        group.merger.reset();
    }

    /**
     * Everything the draw binds per mesh; merged groups must never mix
     * these. Flip state rides along: upstream groups merged geometry by
     * StateSet identity (optimizer.cpp:967-968 @ f4bec41) and the
     * FlipController lives on that StateSet (nifloader.cpp:1162-1164 @
     * f4bec41), so only equal flip state may merge into one chunk.
     * Package-private as the test seam.
     */
    static String farSignature(MeshGpu m) {
        StringBuilder sb = new StringBuilder(128);
        sb.append(m.baseTex).append(',').append(m.darkTex).append(',').append(m.detailTex).append(',')
            .append(m.glowTex).append(',').append(m.textureId).append(',')
            .append(m.baseWrapS).append(',').append(m.baseWrapT).append(',')
            .append(m.darkWrapS).append(',').append(m.darkWrapT).append(',')
            .append(m.detailWrapS).append(',').append(m.detailWrapT).append(',')
            .append(m.glowWrapS).append(',').append(m.glowWrapT).append(',')
            .append(m.useDark ? 1 : 0).append(',').append(m.useDetail ? 1 : 0).append(',')
            .append(m.useGlow ? 1 : 0).append(',').append(m.alphaTest ? 1 : 0).append(',')
            .append(m.alphaFunc).append(',').append(Float.floatToIntBits(m.alphaRef)).append(',')
            .append(m.alphaBlend ? 1 : 0).append(',').append(m.blendSrc).append(',')
            .append(m.blendDst).append(',').append(m.colorMode).append(',')
            .append(Float.floatToIntBits(m.uvScale)).append(',').append(m.cull ? 1 : 0).append(',')
            .append(m.depthFunc).append(',').append(m.depthTest ? 1 : 0).append(',')
            .append(m.depthWrite ? 1 : 0).append(',').append(m.noSorter ? 1 : 0).append(',')
            .append(m.primitive).append(',').append(Float.floatToIntBits(m.matAlpha));
        for (int i = 0; i < 3; i++) {
            sb.append(',').append(Float.floatToIntBits(m.ambient[i]))
                .append(',').append(Float.floatToIntBits(m.diffuse[i]))
                .append(',').append(Float.floatToIntBits(m.emissive[i]));
        }
        sb.append('|').append(flipSignature(m.flipTex, m.flip, m.flipInterp));
        return sb.toString();
    }

    /**
     * Flip part of {@link #farSignature}: resolved source ids plus the
     * controller fields {@link FlipTextureRules} reads. Absent or partial
     * flip (textureFor -1, bind-time texture kept) shares one token.
     * Interp keys compare by identity (null on every accepted file today),
     * which can only over-segregate, never merge unlike animations.
     */
    static String flipSignature(int[] flipTex, NifFile.FlipControllerStub flip,
            io.github.jvmmw.nif.NifKeyMap flipInterp) {
        if (flipTex == null || flipTex.length == 0 || flip == null) {
            return "nf";
        }
        StringBuilder sb = new StringBuilder(48);
        sb.append('f');
        for (int id : flipTex) {
            sb.append(',').append(id);
        }
        sb.append('|')
            .append(Float.floatToIntBits(flip.frequency)).append(',')
            .append(Float.floatToIntBits(flip.phase)).append(',')
            .append(Float.floatToIntBits(flip.flipStart)).append(',')
            .append(Float.floatToIntBits(flip.timeStop)).append(',')
            .append(Float.floatToIntBits(flip.delta)).append(',')
            .append(flip.flags).append('|')
            .append(flipInterp == null ? 0 : System.identityHashCode(flipInterp));
        return sb.toString();
    }

    /** Package-private as the test seam. Flip fields copy by reference (read-only after build, like dynamicCopy). */
    static void copyFarMaterial(MeshGpu dst, MeshGpu src) {
        dst.baseTex = src.baseTex;
        dst.darkTex = src.darkTex;
        dst.detailTex = src.detailTex;
        dst.glowTex = src.glowTex;
        dst.textureId = src.textureId;
        dst.baseWrapS = src.baseWrapS;
        dst.baseWrapT = src.baseWrapT;
        dst.darkWrapS = src.darkWrapS;
        dst.darkWrapT = src.darkWrapT;
        dst.detailWrapS = src.detailWrapS;
        dst.detailWrapT = src.detailWrapT;
        dst.glowWrapS = src.glowWrapS;
        dst.glowWrapT = src.glowWrapT;
        dst.useDark = src.useDark;
        dst.useDetail = src.useDetail;
        dst.useGlow = src.useGlow;
        dst.alphaTest = src.alphaTest;
        dst.alphaFunc = src.alphaFunc;
        dst.alphaRef = src.alphaRef;
        dst.alphaBlend = src.alphaBlend;
        dst.blendSrc = src.blendSrc;
        dst.blendDst = src.blendDst;
        dst.colorMode = src.colorMode;
        dst.uvScale = src.uvScale;
        dst.cull = src.cull;
        dst.depthFunc = src.depthFunc;
        dst.depthTest = src.depthTest;
        dst.depthWrite = src.depthWrite;
        dst.noSorter = src.noSorter;
        dst.primitive = src.primitive;
        dst.matAlpha = src.matAlpha;
        System.arraycopy(src.ambient, 0, dst.ambient, 0, 3);
        System.arraycopy(src.diffuse, 0, dst.diffuse, 0, 3);
        System.arraycopy(src.emissive, 0, dst.emissive, 0, 3);
        dst.flipTex = src.flipTex;
        dst.flip = src.flip;
        dst.flipInterp = src.flipInterp;
    }

    /**
     * Half-diagonal of the union of template local boxes under node, shifted by
     * accumulated child translations (child rotations ignored; the root's own
     * placement transform is excluded). Cull heuristic only.
     */
    private static float boundRadiusOf(SceneNode root) {
        float[] box = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        absorbLocalBox(root, box, 0f, 0f, 0f);
        if (box[0] > box[3]) {
            return 0f;
        }
        float dx = box[3] - box[0];
        float dy = box[4] - box[1];
        float dz = box[5] - box[2];
        return 0.5f * (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    static void absorbLocalBox(SceneNode node, float[] box, float ox, float oy, float oz) {
        for (int i = 0; i < node.meshes.size(); i++) {
            MeshGpu mesh = node.meshes.get(i).mesh;
            if (mesh.localMin[0] > mesh.localMax[0]) {
                continue;
            }
            box[0] = Math.min(box[0], mesh.localMin[0] + ox);
            box[1] = Math.min(box[1], mesh.localMin[1] + oy);
            box[2] = Math.min(box[2], mesh.localMin[2] + oz);
            box[3] = Math.max(box[3], mesh.localMax[0] + ox);
            box[4] = Math.max(box[4], mesh.localMax[1] + oy);
            box[5] = Math.max(box[5], mesh.localMax[2] + oz);
        }
        for (int i = 0; i < node.children.size(); i++) {
            SceneNode child = node.children.get(i);
            absorbLocalBox(child, box,
                ox + child.local.val[12], oy + child.local.val[13], oz + child.local.val[14]);
        }
    }

    private boolean place(CellRef ref) {
        if (placeParent == null) {
            placeParent = buildingRoot;
        }
        if (ref.deleted) {
            skippedDeleted++;
            return true;
        }
        if (ref.refId.isEmpty()) {
            skippedUnknown++;
            return true;
        }
        String key = ref.refId.toLowerCase(Locale.ROOT);
        if (EsmFile.isHiddenMarker(ref.refId)) {
            skippedUnknown++;
            log.append("skip marker=").append(ref.refId).append('\n');
            return true;
        }
        if (!ref.enabled) {
            skippedDisabled++;
            return true;
        }
        if (cell.actorIds.contains(key)) {
            EsmNpc npc = cell.npcs.get(key);
            if (npc != null) {
                if (waitForMesh(NpcMannequin.skeletonPath(npc, cell))) {
                    return false;
                }
                try {
                    SceneNode inst = mannequin.build(npc, ref, cell);
                    placeParent.addChild(inst);
                    nodeByRef.put(ref, inst);
                    placed++;
                    placedNpc++;
                    byRec.merge("NPC_", 1, Integer::sum);
                } catch (Exception e) {
                    skippedNif++;
                    log.append("npc fail ").append(ref.refId).append(" ").append(e.getMessage()).append('\n');
                    Gdx.app.error("CellSceneBuilder", "NPC " + ref.refId, e);
                }
                return true;
            }
            EsmCreature crea = cell.creatures.get(key);
            if (crea == null) {
                skippedActor++;
                log.append("skip actor=").append(ref.refId).append('\n');
                return true;
            }
            String creaMesh = TexturePaths.normalizeMeshPath(crea.model);
            if (waitForMesh(TexturePaths.correctActorModelPath(creaMesh, TestData::vfsExists))) {
                return false;
            }
            try {
                SceneNode inst = mannequin.buildCreature(crea, ref, cell);
                placeParent.addChild(inst);
                nodeByRef.put(ref, inst);
                placed++;
                placedCrea++;
                byRec.merge("CREA", 1, Integer::sum);
            } catch (Exception e) {
                skippedNif++;
                log.append("crea fail ").append(ref.refId).append(" ").append(e.getMessage()).append('\n');
                Gdx.app.error("CellSceneBuilder", "CREA " + ref.refId, e);
            }
            return true;
        }
        EsmLevc list = cell.levc.get(key);
        if (list != null) {
            return placeLevc(ref, list);
        }
        EsmObject obj = cell.objects.get(key);
        if (obj == null) {
            skippedUnknown++;
            log.append("skip id=").append(ref.refId).append('\n');
            return true;
        }
        if ((EsmObject.isTakeable(obj) || EsmObject.isBook(obj)) && takenKeys.contains(ref.takeKey())) {
            return true;
        }
        if (obj.model.isEmpty()) {
            skippedEmpty++;
            if (isEmittingLight(obj)) {
                SceneNode inst = new SceneNode();
                inst.name = ref.refId;
                EsmTransforms.setLocal(inst.local, ref.pos, ref.rot, ref.scale);
                placeParent.addChild(inst);
                nodeByRef.put(ref, inst);
                pendingLights.add(new PendingLight(inst, obj, ref));
            }
            return true;
        }
        String mesh = placeMesh(obj);
        if (waitForMesh(mesh)) {
            return false;
        }
        try {
            SceneNode inst = instance(mesh);
            EsmTransforms.setLocal(inst.local, ref.pos, ref.rot, ref.scale);
            inst.name = ref.refId;
            placeParent.addChild(inst);
            nodeByRef.put(ref, inst);
            attachAmbientParticles(mesh, inst);
            CollisionMesh col = CollisionMesh.intern(mesh);
            if (!col.isEmpty() || col.hasSkinnedGeometry()) {
                int gx = cell.interior ? 0 : LandRecord.cellGrid(ref.pos[0]);
                int gy = cell.interior ? 0 : LandRecord.cellGrid(ref.pos[1]);
                pendingCol.add(new CollisionMesh.Pending(col, inst, gx, gy,
                    livePose(obj, ref) || col.hasAnimatedGeometry(), ref,
                    CollisionMesh.resolveAnimatedNodes(inst, col.geometries)));
            }
            tryQueueActiveMerge(obj, ref, inst, mesh, col);
            placed++;
            if ("STAT".equals(obj.rec)) {
                placedStat++;
            }
            if ("DOOR".equals(obj.rec)) {
                doors.add(inst, ref);
            }
            if ("CONT".equals(obj.rec)) {
                ContainerOpen.makeMorphDynamic(inst);
                ContainerOpen.Placed cont = containers.add(inst, ref.refId, obj.model, obj.contents);
                cont.cellRef = ref;
                cont.containerFlags = obj.containerFlags;
            }
            if ("ACTI".equals(obj.rec)) {
                activators.add(new ActiPlaced(inst, ref));
            }
            if (EsmObject.isTakeable(obj) || EsmObject.isBook(obj)) {
                items.add(inst, ref, obj);
            }
            byRec.merge(obj.rec, 1, Integer::sum);
            if (isEmittingLight(obj)) {
                pendingLights.add(new PendingLight(inst, obj, ref));
            }
        } catch (Exception e) {
            skippedNif++;
            log.append("nif fail ").append(obj.rec).append(' ').append(ref.refId).append(' ').append(obj.model)
                .append(" ").append(e.getMessage()).append('\n');
            Gdx.app.error("CellSceneBuilder", obj.rec + " " + ref.refId, e);
            if (isEmittingLight(obj)) {
                SceneNode inst = new SceneNode();
                inst.name = ref.refId;
                EsmTransforms.setLocal(inst.local, ref.pos, ref.rot, ref.scale);
                placeParent.addChild(inst);
                nodeByRef.put(ref, inst);
                pendingLights.add(new PendingLight(inst, obj, ref));
            }
        }
        return true;
    }

    /** True when the worker has not parsed this file yet, so the caller should wait. */
    private static boolean waitForMesh(String mesh) {
        return mesh != null && !mesh.isEmpty() && !GpuCache.isParsed(mesh) && AssetPrep.pending();
    }

    private boolean placeLevc(CellRef ref, EsmLevc list) {
        String id = LevelledCreatures.pickOrRemember(ref, list, EsmLevc.PLAYER_LEVEL, levcRng, cell.levc,
            cell.creatures);
        if (id.isEmpty()) {
            skippedLevcNone++;
            return true;
        }
        EsmCreature crea = cell.creatures.get(id.toLowerCase(Locale.ROOT));
        if (crea == null) {
            skippedLevcNone++;
            log.append("levc miss ").append(ref.refId).append(" -> ").append(id).append('\n');
            return true;
        }
        String creaMesh = TexturePaths.normalizeMeshPath(crea.model);
        if (waitForMesh(TexturePaths.correctActorModelPath(creaMesh, TestData::vfsExists))) {
            return false;
        }
        try {
            SceneNode inst = mannequin.buildCreature(crea, ref, cell);
            placeParent.addChild(inst);
            nodeByRef.put(ref, inst);
            placed++;
            placedCrea++;
            placedLevc++;
            byRec.merge("LEVC", 1, Integer::sum);
        } catch (Exception e) {
            skippedNif++;
            log.append("levc fail ").append(ref.refId).append(" ").append(e.getMessage()).append('\n');
            Gdx.app.error("CellSceneBuilder", "LEVC " + ref.refId, e);
        }
        return true;
    }

    private static boolean isEmittingLight(EsmObject obj) {
        return obj.hasLight && (obj.lightFlags & EsmObject.LIGH_OFF_DEFAULT) == 0;
    }

    private void finishLights() {
        finishSunDir();
        for (PendingLight pending : pendingLights) {
            finishLight(pending);
        }
    }

    private void finishSunDir() {
        tmpPos.set(1f, (float) -Math.toRadians(45), (float) -Math.toRadians(45));
        tmpPos.rot(buildingRoot.world);
        tmpPos.nor();
        lighting.sunDir[0] = tmpPos.x;
        lighting.sunDir[1] = tmpPos.y;
        lighting.sunDir[2] = tmpPos.z;
    }

    /** One pending light finished now (extracted from finishLights for live placement). */
    private void finishLight(PendingLight pending) {
            SceneNode attach = findAttachLight(pending.node);
            if (attach == null) {
                attach = pending.node;
            }
            attach.world.getTranslation(tmpPos);
            CellLight light = new CellLight();
            light.cellRef = pending.ref();
            light.pos[0] = tmpPos.x;
            light.pos[1] = tmpPos.y;
            light.pos[2] = tmpPos.z;
            float radius = Math.max(pending.obj.lightRadius, 16f);
            EsmFile.colourFromRgb(pending.obj.lightColor, light.baseDiffuse);
            if ((pending.obj.lightFlags & EsmObject.LIGH_NEGATIVE) != 0) {
                light.baseDiffuse[0] *= -1f;
                light.baseDiffuse[1] *= -1f;
                light.baseDiffuse[2] *= -1f;
            }
            System.arraycopy(light.baseDiffuse, 0, light.diffuse, 0, 3);
            light.radius = radius;
            light.constant = 0f;
            light.linear = 3f / radius;
            light.quadratic = 0f;
            light.type = CellLight.typeFromFlags(pending.obj.lightFlags);
            if (light.type != CellLight.TYPE_NORMAL) {
                light.phase = lighting.rollPhase();
                light.brightness = 0.675f;
            }
            lighting.lights.add(light);
            items.bindLight(pending.node, light);
    }

    private static SceneNode findAttachLight(SceneNode node) {
        if ("AttachLight".equals(node.name)) {
            return node;
        }
        for (SceneNode child : node.children) {
            SceneNode found = findAttachLight(child);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private record PendingLight(SceneNode node, EsmObject obj, CellRef ref) {
    }

    /** F5 and F7 meshes exist only while those overlays are on. */
    private void syncDebugOverlays() {
        if (buildingRoot == null || cell == null || !finished) {
            return;
        }
        if (PathgridDebug.visible) {
            if (!pathgridDebug.attached()) {
                pathgridDebug.attach(buildingRoot, cell);
            }
        } else if (pathgridDebug.attached()) {
            pathgridDebug.dispose();
        }
        if (!BulletColliderDebug.visible && colliderDebug.attached()) {
            colliderDebug.dispose();
        }
    }

    private void ensureColliderDebug() {
        if (!BulletColliderDebug.visible || colliderDebug.attached() || buildingRoot == null || !finished) {
            return;
        }
        List<LandRecord> lands = cell == null || cell.interior || cell.land == null ? List.of()
            : cell.lands.isEmpty() ? List.of(cell.land) : cell.lands;
        colliderDebug.attach(buildingRoot, pendingCol, lands);
    }

    private void disposeStaged() {
        for (BulletWorld.Staged body : staged) {
            BulletWorld.disposeStaged(body);
        }
        staged.clear();
    }

    /**
     * Live/follow collision bodies (batch next26): doors, containers,
     * takeables — and any scripted ref/record, whose script may Move it;
     * a baked static body would stay behind while the mesh moves.
     */
    static boolean livePose(EsmObject obj, CellRef ref) {
        boolean scripted = (ref != null && ref.scriptId != null && !ref.scriptId.isEmpty())
            || (obj.scriptId != null && !obj.scriptId.isEmpty());
        return KinematicBodyRules.motion("DOOR".equals(obj.rec) || "CONT".equals(obj.rec),
            EsmObject.isTakeable(obj), scripted, false, false, false)
            != KinematicBodyRules.Motion.BAKED_STATIC;
    }

    /** Placed node for a ref, or null (far/none yet). */
    public SceneNode nodeForRef(CellRef ref) {
        return ref == null ? null : nodeByRef.get(ref);
    }

    /**
     * Placed node by refId (render.inspect): exact match first, then
     * the first case-insensitive substring match. Null when no placed
     * ref matches.
     */
    public SceneNode nodeForRefId(String refId) {
        if (refId == null || refId.isBlank()) {
            return null;
        }
        String needle = refId.toLowerCase();
        SceneNode loose = null;
        for (Map.Entry<CellRef, SceneNode> entry : nodeByRef.entrySet()) {
            String id = entry.getKey().refId;
            if (id.equalsIgnoreCase(refId)) {
                return entry.getValue();
            }
            if (loose == null && id.toLowerCase().contains(needle)) {
                loose = entry.getValue();
            }
        }
        return loose;
    }

    /**
     * Commit a script-driven ref move (batch next26): rewrite the node
     * local from live pos/rot/scale, refresh world, and sync followers
     * now (upstream teleports the body in the same call,
     * worldimp.cpp:1123-1132 @ f4bec41) — not next frame's
     * refreshMoved pass. Node-less refs keep their mutated data only.
     */
    public void applyScriptedMove(CellRef ref) {
        SceneNode node = nodeForRef(ref);
        if (node == null) {
            return;
        }
        EsmTransforms.setLocal(node.local, ref.pos, ref.rot, ref.scale);
        node.moved = true;
        if (node.parent != null) {
            // No chunk-bounds rebuild here: the frame-end refreshMoved
            // pass rebuilds bounds for moved roots once per frame.
            // Per-call rebuilds made 119 rotating signs cost a full
            // chunk walk each per frame.
            node.updateWorld(node.parent.world);
        }
        BulletWorld.syncOne(node);
    }

    /**
     * Build placed-static instanced batches for tile/chunk roots that
     * have not been batched yet: rigid solid or alpha-tested meshes shared by at least
     * {@link GrassInstancedMesh#MIN_PLACED_INSTANCES} placements in the
     * same tile become one instanced draw in the main opaque pass.
     * Scripted, animated-compound, actor, and skinned/morph/blended
     * placements stay per-mesh everywhere. The shadow pass casts batches
     * via instanced depth programs; reflection stays per-mesh.
     */
    private void buildPlacedBatches() {
        if (!PLACED_INSTANCING || buildingRoot == null) {
            return;
        }
        boolean anyNew = false;
        for (SceneNode child : buildingRoot.children) {
            if ((child.tile || child.chunk) && !placedBatchBuilt.contains(child)) {
                anyNew = true;
                break;
            }
        }
        if (!anyNew) {
            return;
        }
        IdentityHashMap<SceneNode, CellRef> refForNode = new IdentityHashMap<>();
        for (java.util.Map.Entry<CellRef, SceneNode> e : nodeByRef.entrySet()) {
            refForNode.put(e.getValue(), e.getKey());
        }
        for (SceneNode tile : buildingRoot.children) {
            if (!(tile.tile || tile.chunk) || placedBatchBuilt.contains(tile)) {
                continue;
            }
            placedBatchBuilt.add(tile);
            IdentityHashMap<MeshGpu, java.util.List<SceneNode>> nodesByMesh = new IdentityHashMap<>();
            IdentityHashMap<MeshGpu, java.util.List<MeshInstance>> instsByMesh = new IdentityHashMap<>();
            java.util.ArrayDeque<SceneNode> stack = new java.util.ArrayDeque<>();
            for (SceneNode root : tile.children) {
                if (root.placedBatchNode || root.actor || root.firstPerson || root.debugDraw) {
                    continue;
                }
                CellRef ref = refForNode.get(root);
                if (ref != null && ref.scriptId != null && !ref.scriptId.isEmpty()) {
                    continue;
                }
                if (root.moved || BulletWorld.hasAnimatedChildren(root)) {
                    continue;
                }
                stack.push(root);
                while (!stack.isEmpty()) {
                    SceneNode n = stack.pop();
                    if (!n.visible || n.placedBatchNode || n.actor || n.firstPerson || n.debugDraw) {
                        continue;
                    }
                    if (!n.skipMeshes) {
                        for (MeshInstance inst : n.meshes) {
                            MeshGpu m = inst.mesh;
                            if (m == null || inst.placedBatch != null || m.terrainPass || m.landBlend
                                    || m.waterShader || m.skyShader || m.alphaBlend
                                    || m.farChunk || m.groundcover || m.grass != null
                                    || m.skinWeights != null || m.verts == null || m.indices == null
                                    || (m.morphTargets != null && !m.morphTargets.isEmpty())) {
                                continue;
                            }
                            nodesByMesh.computeIfAbsent(m, k -> new java.util.ArrayList<>()).add(n);
                            instsByMesh.computeIfAbsent(m, k -> new java.util.ArrayList<>()).add(inst);
                        }
                    }
                    for (SceneNode child : n.children) {
                        stack.push(child);
                    }
                }
            }
            com.badlogic.gdx.math.collision.BoundingBox tmpBox =
                new com.badlogic.gdx.math.collision.BoundingBox();
            for (java.util.Map.Entry<MeshGpu, java.util.List<SceneNode>> e : nodesByMesh.entrySet()) {
                java.util.List<SceneNode> nodes = e.getValue();
                if (nodes.size() < GrassInstancedMesh.MIN_PLACED_INSTANCES) {
                    continue;
                }
                MeshGpu mesh = e.getKey();
                java.util.List<MeshInstance> insts = instsByMesh.get(mesh);
                float minX = Float.POSITIVE_INFINITY;
                float minY = Float.POSITIVE_INFINITY;
                float minZ = Float.POSITIVE_INFINITY;
                float maxX = Float.NEGATIVE_INFINITY;
                float maxY = Float.NEGATIVE_INFINITY;
                float maxZ = Float.NEGATIVE_INFINITY;
                java.util.List<com.badlogic.gdx.math.Matrix4> matrices = new java.util.ArrayList<>(nodes.size());
                java.util.List<MeshInstance> tagged = new java.util.ArrayList<>(nodes.size());
                for (int i = 0; i < nodes.size(); i++) {
                    SceneNode n = nodes.get(i);
                    BulletWorld.refreshWorld(n);
                    insts.get(i).expandWorldAabb(n.world, tmpBox);
                    if (tmpBox.min.x > tmpBox.max.x) {
                        continue;
                    }
                    tagged.add(insts.get(i));
                    minX = Math.min(minX, tmpBox.min.x);
                    minY = Math.min(minY, tmpBox.min.y);
                    minZ = Math.min(minZ, tmpBox.min.z);
                    maxX = Math.max(maxX, tmpBox.max.x);
                    maxY = Math.max(maxY, tmpBox.max.y);
                    maxZ = Math.max(maxZ, tmpBox.max.z);
                    matrices.add(new com.badlogic.gdx.math.Matrix4(n.world));
                }
                if (matrices.size() < GrassInstancedMesh.MIN_PLACED_INSTANCES
                        || !lightsFitBatch(minX, minY, minZ, maxX, maxY, maxZ)) {
                    continue;
                }
                GrassInstancedMesh batch;
                try {
                    batch = GrassInstancedMesh.upload(mesh.verts, mesh.indices,
                        GrassInstancedMesh.packMatrices(matrices));
                } catch (RuntimeException ex) {
                    continue;
                }
                if (batch == null) {
                    continue;
                }
                SceneNode batchNode = new SceneNode();
                batchNode.placedBatchNode = true;
                batchNode.chunk = true;
                batchNode.bMinX = minX;
                batchNode.bMinY = minY;
                batchNode.bMinZ = minZ;
                batchNode.bMaxX = maxX;
                batchNode.bMaxY = maxY;
                batchNode.bMaxZ = maxZ;
                batchNode.boundReady = true;
                MeshInstance dummy = new MeshInstance(mesh);
                dummy.frontClockwise = tagged.get(0).frontClockwise;
                dummy.placedBatch = batch;
                batchNode.meshes.add(dummy);
                tile.addChild(batchNode);
                for (MeshInstance inst : tagged) {
                    inst.placedBatch = batch;
                }
                placedBatchesByTile.computeIfAbsent(tile, k -> new java.util.ArrayList<>()).add(batch);
            }
        }
    }

    /** True when at most {@link ForwardRenderer#MAX_LIGHTS} cell lights reach the batch box. */
    private boolean lightsFitBatch(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        if (lighting == null || lighting.lights == null) {
            return true;
        }
        int count = 0;
        for (CellLight light : lighting.lights) {
            if (!light.enabled || light.radius <= 0) {
                continue;
            }
            float dx = 0f;
            if (light.pos[0] < minX) {
                dx = minX - light.pos[0];
            } else if (light.pos[0] > maxX) {
                dx = light.pos[0] - maxX;
            }
            float dy = 0f;
            if (light.pos[1] < minY) {
                dy = minY - light.pos[1];
            } else if (light.pos[1] > maxY) {
                dy = light.pos[1] - maxY;
            }
            float dz = 0f;
            if (light.pos[2] < minZ) {
                dz = minZ - light.pos[2];
            } else if (light.pos[2] > maxZ) {
                dz = light.pos[2] - maxZ;
            }
            if (dx * dx + dy * dy + dz * dz < light.radius * light.radius) {
                count++;
                if (count > ForwardRenderer.MAX_LIGHTS) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Dispose batches whose tile left the root (stream-out) and forget the tile for a rebuild. */
    private void prunePlacedBatches() {
        if (placedBatchesByTile.isEmpty() || buildingRoot == null) {
            return;
        }
        java.util.Iterator<java.util.Map.Entry<SceneNode, java.util.List<GrassInstancedMesh>>> it =
            placedBatchesByTile.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<SceneNode, java.util.List<GrassInstancedMesh>> e = it.next();
            if (!buildingRoot.children.contains(e.getKey())) {
                for (GrassInstancedMesh batch : e.getValue()) {
                    batch.dispose();
                }
                it.remove();
                placedBatchBuilt.remove(e.getKey());
            }
        }
    }

    public void dispose() {
        for (java.util.List<GrassInstancedMesh> batches : placedBatchesByTile.values()) {
            for (GrassInstancedMesh batch : batches) {
                batch.dispose();
            }
        }
        placedBatchesByTile.clear();
        placedBatchBuilt.clear();
        pendingLivePlace.clear();
        farRetainedByTile.clear();
        farRetainedByRef.clear();
        pendingFarRebuild.clear();
        projectiles.clear();
        clearAmbientParticles();
        bakeGen.incrementAndGet();
        cancelNavmesh();
        disposeStaged();
        pathgridDebug.dispose();
        colliderDebug.dispose();
        landMesh.dispose();
        for (String prefix : grassBatchPrefixes) {
            GpuCache.evictGrassBatchesWithPrefix(prefix);
        }
        grassBatchPrefixes.clear();
        for (MeshGpu mesh : farChunkMeshes) {
            mesh.dispose();
        }
        farChunkMeshes.clear();
        for (MeshGpu mesh : activeChunkMeshes) {
            mesh.dispose();
        }
        activeChunkMeshes.clear();
        activePending.clear();
        waterMesh.dispose();
        mannequin.dispose();
    }

    /**
     * Mesh file for a placement (exterior {@code x}-prefixed model
     * wins when it exists, else the record model). Shared with the
     * map rasterizer, which needs the same triangle source.
     */
    public static String placeMesh(EsmObject obj) {
        String mesh = TexturePaths.normalizeMeshPath(obj.model);
        if (!"CONT".equals(obj.rec) && !"DOOR".equals(obj.rec)) {
            return mesh;
        }
        String anim = TexturePaths.correctActorModelPath(mesh, TestData::vfsExists);
        if (anim.equals(mesh) || TestData.vfsExists(anim)) {
            return anim;
        }
        return mesh;
    }

    /**
     * Emitter definition for a magic effect's hit statics
     * ({@code mHit}, else VFX_DefaultHit; spellcasting.cpp:572-591
     * @ f4bec41), parsed from the statics' NIF particle node.
     * Null keeps the provisional burst constants.
     */
    private NifParticleRules.Definition hitEmitter(EsmMagicEffect mgef) {
        String staticId = mgef.hit != null && !mgef.hit.isEmpty()
            ? mgef.hit : "VFX_DefaultHit";
        String key = staticId.toLowerCase(Locale.ROOT);
        if (hitEmitterCache.containsKey(key)) {
            return hitEmitterCache.get(key);
        }
        NifParticleRules.Definition def = null;
        try {
            EsmObject obj = cell.objects.get(key);
            if (obj != null && obj.model != null && !obj.model.isEmpty()) {
                NifFile nf = GpuCache.nifFile(TexturePaths.normalizeMeshPath(obj.model));
                def = firstParticleDefinition(nf);
            }
        } catch (Exception e) {
            log.append("hit emitter fail ").append(staticId).append(' ')
                .append(e.getMessage()).append('\n');
        }
        hitEmitterCache.put(key, def);
        return def;
    }

    private static NifParticleRules.Definition firstParticleDefinition(NifFile nf) {
        for (NifRecord rec : nf.records) {
            if (rec instanceof NiParticleNode pn) {
                NifParticleRules.Definition def = NifParticleRules.bind(nf.records, pn);
                if (def != null) {
                    return def;
                }
            }
        }
        return null;
    }

    /**
     * Attaches a player for every particle node in a placed
     * instance (world emitters: torches, braziers, doors).
     * Spawn is deferred to the next update tick, when the
     * holder's world pose is composed from its local chain;
     * the holder is then retained so {@link #tickAmbientParticles}
     * re-anchors emission every tick (doors and script-driven
     * movers rewrite their holder-chain locals per frame).
     */
    private void attachAmbientParticles(String mesh, SceneNode inst) {
        if (ambientPlayers.size() + pendingAmbient.size() >= MAX_AMBIENT_PLAYERS) {
            return;
        }
        NifFile nf;
        try {
            nf = GpuCache.nifFile(mesh);
        } catch (Exception e) {
            return;
        }
        Set<SceneNode> used = Collections.newSetFromMap(new IdentityHashMap<>());
        for (NifRecord rec : nf.records) {
            if (!(rec instanceof NiParticleNode pn) || pn.name == null || pn.name.isEmpty()) {
                continue;
            }
            NifParticleRules.Definition def = NifParticleRules.bind(nf.records, pn);
            if (def == null
                || (def.rate <= 0f && (def.storedParticles == null
                    || def.storedParticles.isEmpty()))) {
                continue;
            }
            SceneNode holder = findParticleHolder(inst, pn.name, used);
            if (holder == null) {
                continue;
            }
            NifParticlePlayer player = new NifParticlePlayer(def);
            player.attach(projectiles.holderNode());
            pendingAmbient.add(new PendingAmbient(player, holder));
            if (ambientPlayers.size() + pendingAmbient.size() >= MAX_AMBIENT_PLAYERS) {
                return;
            }
        }
    }

    private static SceneNode findParticleHolder(SceneNode node, String name,
                                                Set<SceneNode> used) {
        if (name.equals(node.name) && used.add(node)) {
            return node;
        }
        for (SceneNode child : node.children) {
            SceneNode found = findParticleHolder(child, name, used);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private void tickAmbientParticles(float dt) {
        if (!pendingAmbient.isEmpty()) {
            for (PendingAmbient pa : pendingAmbient) {
                anchorAmbient(pa, true);
                ambientPlayers.add(pa);
            }
            pendingAmbient.clear();
        }
        for (PendingAmbient pa : ambientPlayers) {
            anchorAmbient(pa, false);
            pa.player.update(dt);
        }
    }

    /**
     * Anchors (or re-anchors) one player from its holder's
     * current local chain. Doors rewrite their node local in
     * DoorSwing.rotateDoor and script movers via
     * {@link #applyScriptedMove}; composeWorld reads those locals,
     * so the refresh sees this frame's pose when ticked after
     * doors/containers process. Live particles keep their world
     * trajectory; only emission (and gravity/bomb caches) follow.
     * Unchanged anchors are a no-op in the player (static case).
     */
    private void anchorAmbient(PendingAmbient pa, boolean spawn) {
        composeWorld(pa.node, ambientWorld);
        float[] v = ambientWorld.val;
        float[] basis = ambientBasis;
        for (int row = 0; row < 3; row++) {
            float len = 0f;
            for (int col = 0; col < 3; col++) {
                basis[row * 3 + col] = v[col * 4 + row];
                len += basis[row * 3 + col] * basis[row * 3 + col];
            }
            len = (float) Math.sqrt(len);
            if (len > 1e-6f) {
                for (int col = 0; col < 3; col++) {
                    basis[row * 3 + col] /= len;
                }
            }
        }
        if (spawn) {
            pa.player.spawn(v[12], v[13], v[14], basis);
        } else {
            pa.player.follow(v[12], v[13], v[14], basis);
        }
    }

    /** World pose from the local chain (holder worlds may lag a frame). */
    private static void composeWorld(SceneNode node, Matrix4 out) {
        ArrayDeque<SceneNode> chain = new ArrayDeque<>();
        for (SceneNode n = node; n != null; n = n.parent) {
            chain.push(n);
        }
        out.idt();
        while (!chain.isEmpty()) {
            out.mul(chain.pop().local);
        }
    }

    private void clearAmbientParticles() {
        for (PendingAmbient pa : ambientPlayers) {
            pa.player.dispose();
        }
        ambientPlayers.clear();
        for (PendingAmbient pa : pendingAmbient) {
            pa.player.dispose();
        }
        pendingAmbient.clear();
    }

    private SceneNode instance(String model) throws Exception {
        String vfs = TexturePaths.normalizeMeshPath(model);
        return NpcMannequin.cloneTree(GpuCache.meshTemplate(vfs));
    }
}
